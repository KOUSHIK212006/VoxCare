# VoxCare Native Android Emulator in Docker with noVNC Web Interface
FROM ubuntu:22.04

LABEL maintainer="VoxCare Team"
LABEL description="Containerized Android Emulator with noVNC browser interface for VoxCare native Kotlin Android app"

ENV DEBIAN_FRONTEND=noninteractive \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    PATH=/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:$PATH \
    DISPLAY=:0 \
    NOVNC_PORT=6080 \
    EMULATOR_NAME=voxcare_avd \
    EMULATOR_IMAGE="system-images;android-30;google_apis;x86_64" \
    PACKAGE_NAME=com.aistudio.applet.akqjns \
    LAUNCH_ACTIVITY=com.example.MainActivity

# 1. Install base dependencies, Xvfb, window manager, VNC, and noVNC
RUN apt-get update && apt-get install -y --no-install-recommends \
    openjdk-17-jdk-headless \
    wget \
    curl \
    unzip \
    git \
    xvfb \
    fluxbox \
    x11vnc \
    novnc \
    websockify \
    pulseaudio \
    socat \
    libgl1-mesa-glx \
    libgl1-mesa-dri \
    libpulse0 \
    libnss3 \
    libasound2 \
    ca-certificates \
    && rm -rf /var/lib/apt/lists/*

# 2. Set up noVNC symlinks for easy browser access
RUN ln -s /usr/share/novnc/vnc.html /usr/share/novnc/index.html

# 3. Download and install Android Command-Line Tools
WORKDIR /opt/android-sdk
RUN mkdir -p cmdline-tools/latest && \
    wget -q https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -O cmdline-tools.zip && \
    unzip -q cmdline-tools.zip && \
    mv cmdline-tools/* cmdline-tools/latest/ 2>/dev/null || true && \
    rm -rf cmdline-tools.zip cmdline-tools/bin cmdline-tools/lib 2>/dev/null || true

# 4. Accept Android SDK licenses and install emulator, platform-tools, and system image
RUN yes | sdkmanager --licenses && \
    sdkmanager --install \
      "platform-tools" \
      "emulator" \
      "platforms;android-30" \
      "system-images;android-30;google_apis;x86_64"

# 5. Create directories for APK mounting and scripts
RUN mkdir -p /apks /docker
COPY docker/entrypoint.sh /docker/entrypoint.sh
COPY docker/install-apk.sh /docker/install-apk.sh
RUN chmod +x /docker/entrypoint.sh /docker/install-apk.sh

# 6. Expose noVNC web interface (6080), ADB (5555), and raw VNC (5900)
EXPOSE 6080 5555 5900

WORKDIR /root
VOLUME ["/apks"]

ENTRYPOINT ["/docker/entrypoint.sh"]
