# Compilar el motor WireGuard: Go y el compilador del NDK de Android.
FROM golang:1.25-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends unzip && rm -rf /var/lib/apt/lists/* \
 && curl -fsSL -o /tmp/n.zip https://dl.google.com/android/repository/android-ndk-r27c-linux.zip && unzip -q /tmp/n.zip 'android-ndk-r27c/toolchains/llvm/*' -d /opt && rm /tmp/n.zip \
 && mkdir -p /go/pkg && chmod -R a+rwX /go
ENV PATH=$PATH:/opt/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin
