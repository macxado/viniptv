#!/bin/sh
# Ejecuta Gradle dentro del contenedor: ./construir.sh test | reunir | … Para el instalador completo: ./construir.sh instalador
set -e
cd "$(dirname "$0")/.."
docker image inspect viniptv-windows >/dev/null 2>&1 || docker build -t viniptv-windows windows/herramientas
run() { docker run --rm -u "$(id -u):$(id -g)" -e HOME=/cache/home -v viniptv-windows-cache:/cache -v "$PWD":/repo -w /repo/windows viniptv-windows "$@"; }
docker run --rm -v viniptv-windows-cache:/cache viniptv-windows sh -c "mkdir -p /cache/home && chown $(id -u):$(id -g) /cache /cache/home"
if [ "$1" = instalador ]; then run ./gradlew --no-daemon --console=plain reunir && run sh herramientas/instalador.sh; else run ./gradlew --no-daemon --console=plain "$@"; fi
