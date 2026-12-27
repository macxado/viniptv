// Copyright (C) 2026 VesperTV contributors
// SPDX-License-Identifier: GPL-3.0-only
//
// Adaptado para VINIPTV el 26/12/2026 desde android/wireguard de VesperTV
// (https://github.com/NoXqc/VesperTV, 1700a86). Cambios: nombre, cabecera de la
// clave y cuenta de conexiones abiertas, para parar el túnel cuando no se usa.

// Motor WireGuard de VINIPTV: un túnel por proceso, en espacio de usuario
// (wireguard-go y la pila de red de gVisor). Android no pide permiso de VPN y
// por aquí solo pasa lo de la lista que lo usa.
//
// `sys/Tunel.kt` lo arranca, le escribe el túnel en una línea de JSON y lee
// "READY <puerto> <clave> <protocolo> <puerto del proxy>" o "ERROR <motivo>". Se cierra cuando se
// cierra su entrada, también si el sistema mata la app.
//
// Órdenes en 127.0.0.1:<puerto>, con la cabecera X-Tunel: <clave>:
//
//	GET /forward?host=H&port=P  {"port":N}: cada conexión a 127.0.0.1:N va a
//	                            H:P por el túnel; H lo busca el DNS del túnel.
//	                            {"error":"no_dns"}: H es un nombre y el túnel
//	                            no tiene DNS; la app lo busca y repite.
//	GET /check?host=H&port=P    {"ok":true,"ms":N} o {"ok":false,"error":"…"}
//	                            Con &find=1, el nombre lo busca el motor.
//	GET /status                 {"handshake":segundos Unix (0: aún nada),
//	                            "rx":bytes,"tx":bytes,"active":conexiones}
package main

import (
	"bufio"
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/netip"
	"os"
	"strconv"
	"strings"
	"sync"
	"time"

	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"golang.zx2c4.com/wireguard/tun/netstack"
)

// Protocol is what READY means; sys/Tunel.kt lo comprueba.
const Protocol = 1

type peerConfig struct {
	PublicKey    string   `json:"public_key"`
	PresharedKey string   `json:"preshared_key"`
	Endpoint     string   `json:"endpoint"`
	AllowedIPs   []string `json:"allowed_ips"`
	Keepalive    int      `json:"keepalive"`
}

// tunnelConfig is the [Interface] + [Peer] sections of a wg-quick file, as the
// app sends them (data/Tunnel.kt): keys in base64, the
// endpoint already an address (the app looks names up: Go finds no DNS
// settings on Android).
type tunnelConfig struct {
	PrivateKey string       `json:"private_key"`
	Addresses  []string     `json:"addresses"`
	DNS        []string     `json:"dns"`
	MTU        int          `json:"mtu"`
	Peers      []peerConfig `json:"peers"`
}

func keyHex(b64 string) (string, error) {
	raw, err := base64.StdEncoding.DecodeString(strings.TrimSpace(b64))
	if err != nil || len(raw) != 32 {
		return "", errors.New("not a WireGuard key")
	}
	return hex.EncodeToString(raw), nil
}

func parsePrefix(s string) (netip.Prefix, error) {
	s = strings.TrimSpace(s)
	if p, err := netip.ParsePrefix(s); err == nil {
		return p.Masked(), nil
	}
	a, err := netip.ParseAddr(s)
	if err != nil {
		return netip.Prefix{}, err
	}
	return netip.PrefixFrom(a, a.BitLen()), nil
}

// uapi is the config in wireguard-go's own text form.
func (c tunnelConfig) uapi() (string, error) {
	var b strings.Builder
	key, err := keyHex(c.PrivateKey)
	if err != nil {
		return "", fmt.Errorf("private key: %w", err)
	}
	fmt.Fprintf(&b, "private_key=%s\nreplace_peers=true\n", key)
	if len(c.Peers) == 0 {
		return "", errors.New("no [Peer]")
	}
	for i, p := range c.Peers {
		pub, err := keyHex(p.PublicKey)
		if err != nil {
			return "", fmt.Errorf("peer %d public key: %w", i+1, err)
		}
		fmt.Fprintf(&b, "public_key=%s\n", pub)
		if strings.TrimSpace(p.PresharedKey) != "" {
			psk, err := keyHex(p.PresharedKey)
			if err != nil {
				return "", fmt.Errorf("peer %d preshared key: %w", i+1, err)
			}
			fmt.Fprintf(&b, "preshared_key=%s\n", psk)
		}
		if strings.TrimSpace(p.Endpoint) != "" {
			ap, err := netip.ParseAddrPort(strings.TrimSpace(p.Endpoint))
			if err != nil {
				return "", fmt.Errorf("peer %d endpoint: an address and port", i+1)
			}
			fmt.Fprintf(&b, "endpoint=%s\n", ap)
		}
		// A keepalive keeps the box's router mapping open and, set while the
		// device is up, sends the first handshake at once (the health check
		// then sees the tunnel without waiting for traffic).
		keepalive := p.Keepalive
		if keepalive <= 0 {
			keepalive = 25
		}
		fmt.Fprintf(&b, "persistent_keepalive_interval=%d\nreplace_allowed_ips=true\n", keepalive)
		for _, a := range p.AllowedIPs {
			if strings.TrimSpace(a) == "" {
				continue
			}
			pfx, err := parsePrefix(a)
			if err != nil {
				return "", fmt.Errorf("peer %d allowed IP %q", i+1, a)
			}
			fmt.Fprintf(&b, "allowed_ip=%s\n", pfx)
		}
	}
	return b.String(), nil
}

func (c tunnelConfig) localAddresses() ([]netip.Addr, error) {
	var out []netip.Addr
	for _, a := range c.Addresses {
		if strings.TrimSpace(a) == "" {
			continue
		}
		p, err := netip.ParsePrefix(strings.TrimSpace(a))
		if err != nil {
			addr, err2 := netip.ParseAddr(strings.TrimSpace(a))
			if err2 != nil {
				return nil, fmt.Errorf("address %q", a)
			}
			out = append(out, addr)
			continue
		}
		out = append(out, p.Addr())
	}
	if len(out) == 0 {
		return nil, errors.New("no Address in [Interface]")
	}
	return out, nil
}

// dnsServers: the config's DNS, else Cloudflare + Google when everything goes
// through the tunnel (they are reached through it), else none (the app looks
// names up itself).
func (c tunnelConfig) dnsServers() []netip.Addr {
	var out []netip.Addr
	for _, d := range c.DNS {
		if a, err := netip.ParseAddr(strings.TrimSpace(d)); err == nil {
			out = append(out, a)
		}
	}
	if len(out) > 0 {
		return out
	}
	for _, p := range c.Peers {
		for _, a := range p.AllowedIPs {
			if pfx, err := parsePrefix(a); err == nil && pfx.Bits() == 0 && pfx.Addr().Is4() {
				return []netip.Addr{netip.MustParseAddr("1.1.1.1"), netip.MustParseAddr("8.8.8.8")}
			}
		}
	}
	return nil
}

type answer struct {
	addrs []string
	until time.Time
}

type engine struct {
	dev    *device.Device
	tnet   *netstack.Net
	hasDNS bool
	token  string

	mu    sync.Mutex
	fwd   map[string]int
	names map[string]answer
	// started counts relays, for the log line ("N connections").
	relays int64
	// active: las que siguen abiertas ahora.
	active int64
	// lns: los puertos abiertos aquí, para cerrarlos con el túnel.
	lns []net.Listener
	// ups: conexiones abiertas con el servidor de la lista.
	ups map[net.Conn]struct{}
}

func (e *engine) close() {
	e.mu.Lock()
	l := e.lns
	e.lns = nil
	n := e.relays
	ups := make([]net.Conn, 0, len(e.ups))
	for x := range e.ups {
		ups = append(ups, x)
	}
	e.mu.Unlock()
	for _, x := range l {
		_ = x.Close()
	}
	// El proveedor tiene que enterarse: si el túnel se cierra sin decirle nada,
	// da la conexión por ocupada varios minutos.
	for _, x := range ups {
		_ = x.Close()
	}
	if n > 0 {
		time.Sleep(200 * time.Millisecond)
	}
	e.dev.Close()
}

func logf(format string, args ...any) {
	fmt.Fprintf(os.Stderr, format+"\n", args...)
}

func start(c tunnelConfig) (*engine, error) {
	return startWith(c, conn.NewDefaultBind())
}

// startWith takes the UDP side as a parameter: tests pair two devices in memory.
func startWith(c tunnelConfig, bind conn.Bind) (*engine, error) {
	uapi, err := c.uapi()
	if err != nil {
		return nil, err
	}
	local, err := c.localAddresses()
	if err != nil {
		return nil, err
	}
	dns := c.dnsServers()
	mtu := c.MTU
	if mtu <= 0 {
		mtu = 1420
	}
	tunDev, tnet, err := netstack.CreateNetTUN(local, dns, mtu)
	if err != nil {
		return nil, fmt.Errorf("network stack: %w", err)
	}
	logger := &device.Logger{
		Verbosef: device.DiscardLogf,
		Errorf:   func(f string, a ...any) { logf("wg: "+f, a...) },
	}
	dev := device.NewDevice(tunDev, bind, logger)
	// Up first: a keepalive set on a running device starts the handshake.
	if err := dev.Up(); err != nil {
		dev.Close()
		return nil, fmt.Errorf("up: %w", err)
	}
	if err := dev.IpcSet(uapi); err != nil {
		dev.Close()
		return nil, fmt.Errorf("config: %w", err)
	}
	token := make([]byte, 16)
	if _, err := rand.Read(token); err != nil {
		dev.Close()
		return nil, err
	}
	return &engine{
		dev:    dev,
		tnet:   tnet,
		hasDNS: len(dns) > 0,
		token:  hex.EncodeToString(token),
		fwd:    map[string]int{},
		names:  map[string]answer{},
		ups:    map[net.Conn]struct{}{},
	}, nil
}

// lookup finds host's addresses through the tunnel, kept 5 minutes.
func (e *engine) lookup(ctx context.Context, host string) ([]string, error) {
	if _, err := netip.ParseAddr(host); err == nil {
		return []string{host}, nil
	}
	if !e.hasDNS {
		return nil, errNoDNS
	}
	e.mu.Lock()
	a, ok := e.names[host]
	e.mu.Unlock()
	if ok && time.Now().Before(a.until) {
		return a.addrs, nil
	}
	addrs, err := e.tnet.LookupContextHost(ctx, host)
	if err != nil {
		return nil, err
	}
	e.mu.Lock()
	e.names[host] = answer{addrs, time.Now().Add(5 * time.Minute)}
	e.mu.Unlock()
	return addrs, nil
}

var errNoDNS = errors.New("no_dns")

func (e *engine) dial(ctx context.Context, host string, port int) (net.Conn, error) {
	addrs, err := e.lookup(ctx, host)
	if err != nil {
		return nil, err
	}
	var last error
	for _, a := range addrs {
		c, err := e.tnet.DialContext(ctx, "tcp", net.JoinHostPort(a, strconv.Itoa(port)))
		if err == nil {
			return c, nil
		}
		last = err
		if ctx.Err() != nil {
			break
		}
	}
	if last == nil {
		last = errors.New("no address")
	}
	return nil, last
}

func (e *engine) forward(host string, port int) (int, error) {
	if _, err := netip.ParseAddr(host); err != nil && !e.hasDNS {
		return 0, errNoDNS
	}
	key := net.JoinHostPort(host, strconv.Itoa(port))
	e.mu.Lock()
	defer e.mu.Unlock()
	if p, ok := e.fwd[key]; ok {
		return p, nil
	}
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return 0, err
	}
	p := ln.Addr().(*net.TCPAddr).Port
	e.fwd[key] = p
	e.lns = append(e.lns, ln)
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go e.relay(c, host, port)
		}
	}()
	return p, nil
}

type closeWriter interface{ CloseWrite() error }

func halfClose(c net.Conn) {
	if cw, ok := c.(closeWriter); ok {
		_ = cw.CloseWrite()
	}
}

func (e *engine) relay(c net.Conn, host string, port int) {
	defer c.Close()
	ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
	up, err := e.dial(ctx, host, port)
	cancel()
	if err != nil {
		// No host name in the log: Send logs reach the developers.
		logf("relay: couldn't open a playlist server (port %d) through the tunnel: %v", port, err)
		// Cortar en seco: la app lo entiende como «no se pudo conectar».
		if t, ok := c.(*net.TCPConn); ok {
			_ = t.SetLinger(0)
		}
		return
	}
	defer up.Close()
	e.pipe(c, c, up)
}

// pipe junta las dos puntas hasta que acaban. in es lo que llega de c, que
// puede llevar algo ya leído.
func (e *engine) pipe(c net.Conn, in io.Reader, up net.Conn) {
	e.mu.Lock()
	e.relays++
	e.active++
	e.ups[up] = struct{}{}
	e.mu.Unlock()
	defer func() { e.mu.Lock(); e.active--; delete(e.ups, up); e.mu.Unlock() }()
	errc := make(chan error, 2)
	go func() {
		_, err := io.Copy(up, in)
		// Si la app cuelga, se cuelga también con el servidor: quien pide un
		// vídeo nunca cierra solo su mitad.
		_ = up.Close()
		errc <- err
	}()
	go func() {
		_, err := io.Copy(c, up)
		halfClose(c)
		errc <- err
	}()
	if err := <-errc; err != nil {
		return // a reset: the deferred Closes end the other copy
	}
	<-errc
}

type status struct {
	Handshake int64 `json:"handshake"`
	RX        int64 `json:"rx"`
	TX        int64 `json:"tx"`
	Forwards  int   `json:"forwards"`
	Relays    int64 `json:"relays"`
	Active    int64 `json:"active"`
}

func (e *engine) status() status {
	var s status
	text, err := e.dev.IpcGet()
	if err == nil {
		for _, line := range strings.Split(text, "\n") {
			k, v, ok := strings.Cut(line, "=")
			if !ok {
				continue
			}
			n, _ := strconv.ParseInt(v, 10, 64)
			switch k {
			case "last_handshake_time_sec":
				if n > s.Handshake {
					s.Handshake = n
				}
			case "rx_bytes":
				s.RX += n
			case "tx_bytes":
				s.TX += n
			}
		}
	}
	e.mu.Lock()
	s.Forwards = len(e.fwd)
	s.Relays = e.relays
	s.Active = e.active
	e.mu.Unlock()
	return s
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json")
	_ = json.NewEncoder(w).Encode(v)
}

func hostPort(r *http.Request) (string, int, bool) {
	host := strings.TrimSpace(r.URL.Query().Get("host"))
	port, err := strconv.Atoi(r.URL.Query().Get("port"))
	host = strings.TrimSuffix(strings.TrimPrefix(host, "["), "]")
	if host == "" || err != nil || port <= 0 || port > 65535 {
		return "", 0, false
	}
	return strings.ToLower(host), port, true
}

func (e *engine) handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("/forward", func(w http.ResponseWriter, r *http.Request) {
		host, port, ok := hostPort(r)
		if !ok {
			http.Error(w, "host and port", http.StatusBadRequest)
			return
		}
		p, err := e.forward(host, port)
		if err != nil {
			writeJSON(w, map[string]string{"error": err.Error()})
			return
		}
		writeJSON(w, map[string]int{"port": p})
	})
	mux.HandleFunc("/check", func(w http.ResponseWriter, r *http.Request) {
		host, port, ok := hostPort(r)
		if !ok {
			http.Error(w, "host and port", http.StatusBadRequest)
			return
		}
		t0 := time.Now()
		ctx, cancel := context.WithTimeout(r.Context(), 10*time.Second)
		defer cancel()
		dial := e.dial
		if r.URL.Query().Get("find") != "" { // que busque el nombre el motor, si el túnel no sabe
			dial = func(_ context.Context, h string, p int) (net.Conn, error) { return e.proxyDial(h, p) }
		}
		c, err := dial(ctx, host, port)
		if err != nil {
			writeJSON(w, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		c.Close()
		writeJSON(w, map[string]any{"ok": true, "ms": time.Since(t0).Milliseconds()})
	})
	mux.HandleFunc("/status", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, e.status())
	})
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		got := r.Header.Get("X-Tunel")
		if subtle.ConstantTimeCompare([]byte(got), []byte(e.token)) != 1 {
			http.Error(w, "token", http.StatusForbidden)
			return
		}
		mux.ServeHTTP(w, r)
	})
}

// watch logs the tunnel coming up, and once when it hasn't after 30 s.
func (e *engine) watch(stop <-chan struct{}) {
	t0 := time.Now()
	var up, warned bool
	tick := time.NewTicker(2 * time.Second)
	defer tick.Stop()
	for {
		select {
		case <-stop:
			return
		case <-tick.C:
		}
		s := e.status()
		switch {
		case s.Handshake > 0 && !up:
			up = true
			logf("tunnel up after %.1f s", time.Since(t0).Seconds())
		case s.Handshake == 0 && !warned && time.Since(t0) > 30*time.Second:
			warned = true
			logf("no handshake after 30 s: check the endpoint, the keys and the network")
		}
	}
}

// resolve busca los servidores que llegan por su nombre. Android y Windows ya
// los mandan buscados.
func (c *tunnelConfig) resolve() error {
	for i, p := range c.Peers {
		s := strings.TrimSpace(p.Endpoint)
		if _, err := netip.ParseAddrPort(s); err == nil || s == "" {
			continue
		}
		host, port, err := net.SplitHostPort(s)
		if err != nil {
			continue // lo dirá uapi
		}
		ctx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
		l, err := net.DefaultResolver.LookupNetIP(ctx, "ip", host)
		cancel()
		if err != nil || len(l) == 0 {
			return errors.New("name not found")
		}
		at := l[0]
		for _, a := range l {
			if a.Unmap().Is4() {
				at = a
				break
			}
		}
		c.Peers[i].Endpoint = net.JoinHostPort(at.Unmap().String(), port)
	}
	return nil
}

// boot abre el túnel y sus puertos. La respuesta es la línea que espera la app.
func boot(line string) (*engine, *http.Server, string, error) {
	var c tunnelConfig
	if err := json.Unmarshal([]byte(line), &c); err != nil {
		return nil, nil, "", errors.New("config: not JSON")
	}
	if err := c.resolve(); err != nil {
		return nil, nil, "", err
	}
	e, err := start(c)
	if err != nil {
		return nil, nil, "", err
	}
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		e.close()
		return nil, nil, "", fmt.Errorf("control port: %w", err)
	}
	px, err := e.proxy()
	if err != nil {
		_ = ln.Close()
		e.close()
		return nil, nil, "", fmt.Errorf("proxy port: %w", err)
	}
	srv := &http.Server{Handler: e.handler(), ReadHeaderTimeout: 10 * time.Second}
	go srv.Serve(ln)
	logf("engine started (protocol %d, %d peer(s), DNS %v)", Protocol, len(c.Peers), e.hasDNS)
	return e, srv, fmt.Sprintf("READY %d %s %d %d", ln.Addr().(*net.TCPAddr).Port, e.token, Protocol, px), nil
}

func oneLine(err error) string { return "ERROR " + strings.ReplaceAll(err.Error(), "\n", " ") }

func main() {
	in := bufio.NewReaderSize(os.Stdin, 64*1024)
	line, err := in.ReadString('\n')
	if err != nil && line == "" {
		fmt.Println("ERROR no config")
		os.Exit(1)
	}
	e, srv, ready, err := boot(line)
	if err != nil {
		fmt.Println(oneLine(err))
		os.Exit(1)
	}
	stop := make(chan struct{})
	go e.watch(stop)
	fmt.Println(ready)
	// The app holds stdin open for as long as it wants the tunnel.
	_, _ = io.Copy(io.Discard, in)
	close(stop)
	_ = srv.Close()
	e.close()
	logf("engine stopped")
}
