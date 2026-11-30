#!/usr/bin/env bash
set -e

APK_TARGET="${1:-${APK_PATH:-}}"
PACKAGE="${PACKAGE_NAME:-com.aistudio.applet.akqjns}"
ACTIVITY="${LAUNCH_ACTIVITY:-com.example.MainActivity}"

echo "=========================================================="
echo " VoxCare Native Android APK Auto-Installer"
echo " Target Package: $PACKAGE"
echo " Launcher Activity: $ACTIVITY"
echo "=========================================================="

# Find APK file
if [ -z "$APK_TARGET" ] || [ ! -f "$APK_TARGET" ]; then
  # Auto-search common mounted locations
  for candidate in \
    "/apks/VoxCare-v1.0-release.apk" \
    "/apks/app-release.apk" \
    "/apks/VoxCare-v1.0-debug.apk" \
    "/apks/app-debug.apk" \
    /apks/*.apk; do
    if [ -f "$candidate" ]; then
      APK_TARGET="$candidate"
      break
    fi
  done
fi

if [ -f "$APK_TARGET" ]; then
  echo "Found APK at: $APK_TARGET"
  echo "Installing VoxCare APK into emulator..."
  adb install -r -g "$APK_TARGET"
  echo "Installation complete!"

  echo "Launching native VoxCare interface..."
  adb shell am start -n "$PACKAGE/$ACTIVITY"
  
  echo "Verifying running activity:"
  adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | grep "$PACKAGE" || true
  echo "=========================================================="
  echo " VoxCare native Android application is running!"
  echo " View live in your browser: http://localhost:6080/vnc.html?autoconnect=true"
  echo "=========================================================="
else
  echo "No APK found at '$APK_TARGET' or in /apks directory."
  echo "To install your built APK:"
  echo "  1. Copy your compiled APK to the ./release directory on the host"
  echo "  2. Run: docker compose exec android-emulator /docker/install-apk.sh /apks/<your-apk-name>.apk"
fi
