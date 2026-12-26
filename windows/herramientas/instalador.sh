#!/bin/sh
# Genera build/VINIPTV-X.Y.Z-windows.exe desde Linux: Java y mpv de Windows, lanzador propio e instalador NSIS. Antes: gradlew reunir.
set -e
cd "$(dirname "$0")/.."; C=/cache/win; mkdir -p $C; V=$(sed -n 's/^val appVersion = "\([0-9.]*\)".*/\1/p' build.gradle.kts)
# Descargas fijadas por su suma: si cambia un solo byte, se para.
baja() { [ -f "$C/$2" ] && echo "$3  $C/$2" | sha256sum -c --quiet 2>/dev/null || { curl -fsSL -o "$C/$2" "$1"; echo "$3  $C/$2" | sha256sum -c --quiet; rm -rf "$C/$4"; }; }
baja 'https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.zip' jdk.zip bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2 jdk &
J=$!
baja 'https://github.com/zhongfly/mpv-winbuild/releases/download/2026-12-21-af4a2cd749/mpv-dev-x86_64-20261221-git-af4a2cd749.7z' mpv.7z 7bf0611052863ca38d99a69773d70e1f2c26d334520d6c2e31df4b282ebbfab8 mpv; wait $J
[ -d $C/jdk ] || { mkdir $C/jdk.t; unzip -q $C/jdk.zip -d $C/jdk.t; mv $C/jdk.t/* $C/jdk; rmdir $C/jdk.t; }
[ -d $C/mpv ] || 7z x -bd -bso0 -o$C/mpv $C/mpv.7z libmpv-2.dll
O=build/VINIPTV; rm -rf $O build/lanzador; mkdir -p $O/app build/lanzador
# Java recortado a lo que usa la app
jlink --module-path $C/jdk/jmods --add-modules java.desktop,java.logging,java.management,java.naming,java.net.http,java.sql,jdk.unsupported,jdk.crypto.ec,jdk.crypto.mscapi,jdk.accessibility,jdk.localedata --include-locales es,en --strip-debug --no-header-files --no-man-pages --compress zip-0 --output $O/runtime
cp build/app/*.jar $O/app/; cp $C/mpv/libmpv-2.dll $O/app/
G=../android/tunel/build/windows/viniptv-wg.exe; [ -f $G ] || { echo "Falta el motor de WireGuard: ejecuta android/tunel/construir.sh windows"; exit 1; }; cp $G $O/app/
convert src/main/resources/icono.png -define icon:auto-resize=256,64,48,32,24,16 build/icono.ico
cp herramientas/lanzador.manifest build/; W=x86_64-w64-mingw32
$W-windres -I build -DVNUM="$(echo $V | tr . ,),0" -DVSTR="\\\"$V\\\"" herramientas/lanzador.rc -O coff -o build/lanzador/r.o
$W-gcc -O2 -s -municode -mwindows -o $O/VINIPTV.exe herramientas/lanzador.c build/lanzador/r.o
makensis -V2 -DVERSION=$V -DORIGEN=../$O -DSALIDA=../build/VINIPTV-$V-windows.exe herramientas/instalador.nsi
ls -la build/VINIPTV-$V-windows.exe
