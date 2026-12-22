# Compilar y probar VINIPTV para Windows desde Linux: JDK, mpv, pantalla virtual, NSIS (instalador), compilador de C para Windows (lanzador) y Wine (arrancar el .exe).
FROM eclipse-temurin:21-jdk-noble
ENV DEBIAN_FRONTEND=noninteractive GRADLE_USER_HOME=/cache/gradle
RUN dpkg --add-architecture i386 && apt-get update && apt-get install -y --no-install-recommends \
    curl unzip p7zip-full git python3 python3-pil ffmpeg libmpv2 xvfb openbox xdotool x11-utils imagemagick librsvg2-bin python3-fonttools \
    libgl1 libgl1-mesa-dri libfontconfig1 libfreetype6 libxtst6 libxi6 libxrender1 libxext6 libasound2t64 pulseaudio-utils \
    nsis icoutils gcc-mingw-w64-x86-64-win32 fonts-dejavu-core
# El Wine de Ubuntu (9.0) no tiene funciones de red que Java 21 necesita: el del propio proyecto, firmado.
RUN curl -fsSL -o /etc/apt/keyrings/winehq.asc https://dl.winehq.org/wine-builds/winehq.key && \
    echo 'deb [signed-by=/etc/apt/keyrings/winehq.asc arch=amd64,i386] https://dl.winehq.org/wine-builds/ubuntu noble main' > /etc/apt/sources.list.d/winehq.list && \
    apt-get update && apt-get install -y --no-install-recommends winehq-stable && rm -rf /var/lib/apt/lists/*
WORKDIR /src
