#!/usr/bin/env bash
set -e

echo "=========================================================="
echo " Starting VoxCare Native Android Emulator in Docker"
echo " Package: ${PACKAGE_NAME:-com.aistudio.applet.akqjns}"
echo " Activity: ${LAUNCH_ACTIVITY:-com.example.MainActivity}"
echo "=========================================================="

# 1. Start virtual display (Xvfb)
export DISPLAY=:0
echo "[1/6] Starting Xvfb on display ${DISPLAY} (1080x1920x24)..."
Xvfb :0 -screen 0 1080x1920x24 -listen tcp -ac +extension GLX +render -noreset &
XVFB_PID=$!
sleep 2

# 2. Start lightweight window manager
echo "[2/6] Starting Fluxbox window manager..."
fluxbox &
sleep 1

# 3. Start x11vnc server
echo "[3/6] Starting x11vnc on port 5900..."
x11vnc -display :0 -forever -nopw -shared -rfbport 5900 -bg -o /tmp/x11vnc.log

# 4. Start noVNC web interface via websockify
echo "[4/6] Starting noVNC web client on port ${NOVNC_PORT:-6080}..."
websockify --web /usr/share/novnc/ 6080 localhost:5900 &
sleep 2
echo "==> noVNC is ready! Access in browser at: http://localhost:6080/vnc.html?autoconnect=true"

# 5. Create Android Virtual Device if it does not already exist
AVD_NAME="${EMULATOR_NAME:-voxcare_avd}"
if ! avdmanager list avd | grep -q "$AVD_NAME"; then
  echo "[5/6] Creating AVD '$AVD_NAME'..."
  echo "no" | avdmanager create avd \
    --name "$AVD_NAME" \
    --package "${EMULATOR_IMAGE:-system-images;android-30;google_apis;x86_64}" \
    --device "pixel_4" \
    --force
fi

# Detect KVM acceleration
ACCEL_FLAG="-accel on"
if [ ! -e /dev/kvm ]; then
  echo "WARNING: /dev/kvm not found! Falling back to software acceleration (swiftshader_indirect)."
  ACCEL_FLAG="-accel off"
fi

# 6. Launch the Android Emulator
echo "[6/6] Launching Android emulator '$AVD_NAME'..."
emulator -avd "$AVD_NAME" \
  -no-boot-anim \
  -no-audio \
  -gpu swiftshader_indirect \
  ${ACCEL_FLAG} \
  -ports 5554,5555 \
  -timezone Asia/Kolkata \
  -memory 2048 \
  &
EMU_PID=$!

# Background process: wait for emulator boot and install the native VoxCare APK
(
  echo "Waiting for Android system to boot..."
  adb wait-for-device
  
  BOOT_COMPLETED="0"
  MAX_RETRIES=60
  RETRY=0
  
  while [ "$BOOT_COMPLETED" != "1" ] && [ $RETRY -lt $MAX_RETRIES ]; do
    sleep 5
    BOOT_COMPLETED=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
    RETRY=$((RETRY+1))
    echo "Boot check [$RETRY/$MAX_RETRIES]: sys.boot_completed=$BOOT_COMPLETED"
  done

  if [ "$BOOT_COMPLETED" = "1" ]; then
    echo "=========================================================="
    echo " Android system is fully booted and ready!"
    echo "=========================================================="
    
    # Run automatic APK installation
    /docker/install-apk.sh
  else
    echo "WARNING: Emulator boot timeout reached. Run /docker/install-apk.sh manually once booted."
  fi
) &

# Keep container running and tail logs
wait $EMU_PID
