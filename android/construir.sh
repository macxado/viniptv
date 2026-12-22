#!/bin/sh
# Ejecuta Gradle dentro del contenedor: ./construir.sh assembleRelease | testDebugUnitTest | …
# La firma se lee de fuera del repositorio (VINIPTV_FIRMA_DIR, por defecto ~/viniptv-firma).
set -e
cd "$(dirname "$0")"
F="${VINIPTV_FIRMA_DIR:-$HOME/viniptv-firma}"
docker image inspect viniptv-android >/dev/null 2>&1 || docker build -t viniptv-android herramientas
exec docker run --rm -u "$(id -u):$(id -g)" -e HOME=/cache/home -e ANDROID_USER_HOME=/cache/home/.android -e JAVA_TOOL_OPTIONS=-Duser.home=/cache/home -v viniptv-android-cache:/cache -v "$PWD":/src \
  $( [ -f "$F/keystore.properties" ] && echo "-v $F:/firma:ro -e VINIPTV_FIRMA=/firma/keystore.properties" ) \
  viniptv-android ./gradlew --no-daemon --console=plain "$@"
