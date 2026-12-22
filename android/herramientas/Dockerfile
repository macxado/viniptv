# Compilar VINIPTV para Android: JDK 17 + SDK 36 + emulador para las pruebas.
FROM eclipse-temurin:17-jdk-jammy
ENV ANDROID_HOME=/opt/android-sdk GRADLE_USER_HOME=/cache/gradle ANDROID_AVD_HOME=/cache/avd
RUN apt-get update && apt-get install -y --no-install-recommends unzip curl git ffmpeg python3 libx11-6 libxcb1 libx11-xcb1 libxcomposite1 libxcursor1 libxdamage1 libxext6 libxi6 libxtst6 libxkbfile1 libnss3 libpulse0 libgl1 libdbus-1-3 libasound2 libxcb-cursor0 && rm -rf /var/lib/apt/lists/*
RUN mkdir -p $ANDROID_HOME/cmdline-tools && cd /tmp && curl -fsSL -o c.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip && unzip -q c.zip -d $ANDROID_HOME/cmdline-tools && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest && rm c.zip
ENV PATH=$PATH:/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:/opt/android-sdk/emulator
RUN yes | sdkmanager --licenses >/dev/null && sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0" >/dev/null
RUN sdkmanager "emulator" "system-images;android-36;google_apis;x86_64" >/dev/null
RUN chmod -R a+rwX $ANDROID_HOME
WORKDIR /src
