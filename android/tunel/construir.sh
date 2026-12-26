#!/bin/sh
# Compila el motor de los túneles WireGuard: ./construir.sh [android | windows | prueba]…; sin nada, android.
#   android: los tres procesadores, en app/src/main/jniLibs, que no se sube al repositorio.
#   windows: build/windows/viniptv-wg.exe, que recoge windows/herramientas/instalador.sh.
#   prueba:  pasa las pruebas del motor y prepara lo que necesita WireTest.
set -e
cd "$(dirname "$0")"
docker image inspect viniptv-tunel >/dev/null 2>&1 || docker build -t viniptv-tunel herramientas
go_() { docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp/casa -e GOFLAGS=-mod=readonly -v viniptv-tunel-cache:/go/pkg -v "$PWD/..":/src -w /src/tunel viniptv-tunel sh -ec "$@"; }
for que in "${@:-android}"; do case $que in
  prueba) # También para este equipo: con ellos, WireTest prueba la app contra un servidor WireGuard de verdad.
    go_ 'export CGO_ENABLED=0; mkdir -p build; go build -trimpath -buildvcs=false -o build/libviniptv_wg.so .; go build -trimpath -buildvcs=false -o build/servidor ./servidor-prueba; go vet . ; go test -count=1 .' ;;
  android) go_ 'for x in arm64-v8a:arm64:aarch64-linux-android26 armeabi-v7a:arm:armv7a-linux-androideabi26 x86_64:amd64:x86_64-linux-android26; do
    abi=${x%%:*}; r=${x#*:}; o=../app/src/main/jniLibs/$abi/libviniptv_wg.so; mkdir -p "$(dirname $o)"
    GOOS=android GOARCH=${r%%:*} GOARM=7 CGO_ENABLED=1 CC=${r#*:}-clang go build -trimpath -buildvcs=false -ldflags="-s -w -buildid= -extldflags=-Wl,-z,max-page-size=16384" -o $o .
    ls -l $o
  done' ;;
  windows) # Sin ventana: es un programa de consola y Windows abriría una.
    go_ 'mkdir -p build/windows; GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -buildvcs=false -ldflags="-s -w -buildid= -H=windowsgui" -o build/windows/viniptv-wg.exe .; ls -l build/windows/viniptv-wg.exe' ;;
  *) echo "No conozco «$que»"; exit 1 ;;
esac; done
