# VoxCare Containerized Android Emulator & Backend Setup

This Docker setup runs the **native Kotlin Android application** inside a containerized Android Emulator accessible directly in your web browser via **noVNC**, alongside the optional FastAPI multilingual voice backend.

---

## 1. Architecture Overview

```
+------------------------------------------------------------------------+
|                              Docker Host                               |
|                                                                        |
|  [Browser] ---> http://localhost:6080 ---> noVNC (HTML5 Client)       |
|                                              |                         |
|                                              v                         |
|  +------------------------------------------------------------------+  |
|  |                 Container: voxcare-android-emulator              |  |
|  |                                                                  |  |
|  |   websockify (port 6080) ---> x11vnc (port 5900)                 |  |
|  |                                  |                               |  |
|  |                                  v                               |  |
|  |                       Xvfb :0 (1080x1920 Display)                |  |
|  |                                  |                               |  |
|  |                                  v                               |  |
|  |   Android Virtual Device (AVD: voxcare_avd, API 30 x86_64)       |  |
|  |     +---------------------------------------------------------+  |  |
|  |     |  Native Kotlin Android App (com.aistudio.applet.akqjns) |  |  |
|  |     |  Launcher Activity: com.example.MainActivity            |  |  |
|  |     +---------------------------------------------------------+  |  |
|  |                                  ^                               |  |
|  |                                  |                               |  |
|  |   Auto-Installer (/docker/install-apk.sh)                        |  |
|  |     <--- Mounts ./release/*.apk from host                        |  |
|  +------------------------------------------------------------------+  |
|                                                                        |
|  +------------------------------------------------------------------+  |
|  |                 Container: voxcare-backend                       |  |
|  |   FastAPI Microservice (port 8080)                               |  |
|  |   Endpoints: /health, /health/ready, /v1/capabilities, /docs     |  |
|  +------------------------------------------------------------------+  |
+------------------------------------------------------------------------+
```

---

## 2. What the Docker Container Launches

When started with `docker compose up`, the setup launches two dedicated services:

1. **`voxcare-android-emulator` (Native Android runtime with noVNC browser interface):**
   - **Xvfb & Window Manager:** Starts a virtual X11 framebuffer display (`:0`, 1080x1920 resolution, 24-bit depth) managed by Fluxbox.
   - **VNC & noVNC Web Server:** Starts `x11vnc` on port 5900 bridged to `websockify` on port 6080, providing a zero-install HTML5 remote display in any web browser.
   - **Android Virtual Device (AVD):** Boots an Android 11 (API 30, x86_64) virtual device with software rendering (`swiftshader_indirect`) and optional KVM hardware acceleration (`/dev/kvm`).
   - **Automatic APK Installation & Launch:** Once `sys.boot_completed=1` is reported by `adb`, the startup daemon automatically runs `/docker/install-apk.sh` to install `VoxCare-v1.0-release.apk` (mounted from `./release/`) and launches the native `com.example.MainActivity`.

2. **`voxcare-backend` (Optional Speech Intelligence Microservice):**
   - Serves FastAPI endpoints on port 8080 (`/health`, `/health/ready`, `/v1/capabilities`, `/docs`).
   - Verifies Firebase ID tokens and App Check headers.

---

## 3. Quickstart Guide

### Step 1: Place or Build the Native APK
Compile the native Android app using Gradle:
```bash
# Generate the signed release APK
./gradlew :app:assembleRelease
```
Copy the generated APK to the `./release` directory:
```bash
mkdir -p release
cp app/build/outputs/apk/release/app-release.apk release/VoxCare-v1.0-release.apk
```

### Step 2: Start the Containers
```bash
docker compose up --build
```

### Step 3: Access in Web Browser
Open your browser and navigate to:
```
http://localhost:6080/vnc.html?autoconnect=true
```
You will see the Android Emulator boot up, load the home screen, and automatically launch the native VoxCare application interface.

---

## 4. Port Mappings

| Service | Port | Protocol | Description |
|---|---|---|---|
| `android-emulator` | **6080** | HTTP | noVNC Browser Interface (`http://localhost:6080`) |
| `android-emulator` | **5555** | TCP | Android Debug Bridge (ADB) |
| `android-emulator` | **5900** | TCP | Raw VNC Display |
| `voxcare-backend` | **8080** | HTTP | FastAPI Voice Backend (`http://localhost:8080/docs`) |

---

## 5. Host ADB Interaction & Testing

You can interact directly with the containerized Android device using your host ADB:

```bash
# Connect to the container's emulator
adb connect localhost:5555

# Verify connected device
adb devices

# Check running activities (verifies native VoxCare is active)
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"

# Manually trigger APK reinstallation
docker compose exec android-emulator /docker/install-apk.sh /apks/VoxCare-v1.0-release.apk

# View emulator startup logs
docker compose logs -f android-emulator
```

---

## 6. Hardware Acceleration (KVM)

On Linux hosts with KVM enabled (`/dev/kvm`), uncomment the device mapping in `docker-compose.yml`:
```yaml
    devices:
      - /dev/kvm:/dev/kvm
```
On Windows/macOS or hosts without KVM, the container automatically falls back to software rendering (`-gpu swiftshader_indirect -accel off`).
