// Copyright (C) 2026 VINIPTV
// SPDX-License-Identifier: GPL-3.0-only

// Proxy HTTP en 127.0.0.1 para quien abre sus propias conexiones: mpv en
// Windows. Todo lo que recibe sale por el túnel;
// lo que no puede salir por él, falla.
package main

import (
	"bufio"
	"context"
	"errors"
	"io"
	"net"
	"net/http"
	"net/netip"
	"net/url"
	"strconv"
	"strings"
	"time"
)

func (e *engine) proxy() (int, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return 0, err
	}
	e.mu.Lock()
	e.lns = append(e.lns, ln)
	e.mu.Unlock()
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go e.serveProxy(c)
		}
	}()
	return ln.Addr().(*net.TCPAddr).Port, nil
}

// target: a dónde va. Un túnel sin DNS no sabe buscar nombres: se buscan
// fuera, como hace la app, y la conexión va por él.
func (e *engine) proxyDial(host string, port int) (net.Conn, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
	defer cancel()
	c, err := e.dial(ctx, host, port)
	if !errors.Is(err, errNoDNS) {
		return c, err
	}
	l, err := net.DefaultResolver.LookupNetIP(ctx, "ip4", host)
	if err != nil || len(l) == 0 {
		return nil, errors.New("name not found")
	}
	return e.dial(ctx, l[0].Unmap().String(), port)
}

func split(u *url.URL, hostport string) (string, int, bool) {
	host, port := "", 0
	if u != nil {
		host = u.Hostname()
		port, _ = strconv.Atoi(u.Port())
		if u.Port() == "" {
			port = 80
		}
	} else if h, p, err := net.SplitHostPort(hostport); err == nil {
		host = h
		port, _ = strconv.Atoi(p)
	}
	host = strings.ToLower(host)
	// Nada de este aparato: el proxy no es una puerta a sus otros servicios.
	if a, err := netip.ParseAddr(host); err == nil && a.Unmap().IsLoopback() || host == "localhost" {
		return "", 0, false
	}
	return host, port, host != "" && port > 0 && port < 65536
}

func refuse(c net.Conn, code int, text string) {
	_ = c.SetWriteDeadline(time.Now().Add(5 * time.Second))
	_, _ = io.WriteString(c, "HTTP/1.1 "+strconv.Itoa(code)+" "+text+"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
}

func (e *engine) serveProxy(c net.Conn) {
	defer c.Close()
	r := bufio.NewReaderSize(c, 16*1024)
	_ = c.SetReadDeadline(time.Now().Add(15 * time.Second))
	q, err := http.ReadRequest(r)
	if err != nil {
		return
	}
	_ = c.SetReadDeadline(time.Time{})
	if q.Method == http.MethodConnect {
		host, port, ok := split(nil, q.Host)
		if !ok {
			refuse(c, 400, "Bad Request")
			return
		}
		up, err := e.proxyDial(host, port)
		if err != nil {
			logf("proxy: port %d: %v", port, err)
			refuse(c, 502, "Bad Gateway")
			return
		}
		defer up.Close()
		if _, err := io.WriteString(c, "HTTP/1.1 200 Connection established\r\n\r\n"); err != nil {
			return
		}
		e.pipe(c, r, up)
		return
	}
	// Una petición normal lleva la dirección entera. Las de una página web no,
	// así que ninguna puede usarlo.
	if q.URL == nil || q.URL.Scheme != "http" || q.URL.Host == "" {
		refuse(c, 400, "Bad Request")
		return
	}
	host, port, ok := split(q.URL, "")
	if !ok {
		refuse(c, 400, "Bad Request")
		return
	}
	up, err := e.proxyDial(host, port)
	if err != nil {
		logf("proxy: port %d: %v", port, err)
		refuse(c, 502, "Bad Gateway")
		return
	}
	defer up.Close()
	// Una petición por conexión: la siguiente puede ser para otro servidor.
	q.Header.Del("Proxy-Connection")
	q.Header.Del("Proxy-Authorization")
	q.Header.Del("Keep-Alive")
	if _, ok := q.Header["User-Agent"]; !ok {
		q.Header.Set("User-Agent", "") // si no, Go pone el suyo
	}
	q.Close = true
	if err := q.Write(up); err != nil {
		return
	}
	e.pipe(c, r, &oneWay{up})
}

// oneWay: si la app cuelga, se cuelga también con el servidor. Muchos
// proveedores solo admiten una conexión: no puede quedar abierta al cambiar de canal.
type oneWay struct{ net.Conn }

func (o *oneWay) CloseWrite() error { return o.Conn.Close() }
