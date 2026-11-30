# VoxCare Backend and Optional Android Emulator

The default Docker Compose stack runs the optional FastAPI multilingual voice backend. The native Kotlin Android application remains a separate APK; a containerized Android emulator is available only through an explicit Compose profile.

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
|  |   FastAPI Microservice (container port 8000)                    |  |
|  |   Endpoints: /health, /health/ready, /v1/capabilities, /docs     |  |
|  +------------------------------------------------------------------+  |
+------------------------------------------------------------------------+
```

---

## 2. What the Docker Container Launches

By default, `docker compose up --build` starts the FastAPI backend only. The Android emulator is opt-in:

```bash
docker compose --profile android-emulator up --build
```

The backend service:

1. **`voxcare-backend` (optional speech intelligence microservice):**
   - Listens on container port 8000 (`/health`, `/health/ready`, `/v1/capabilities`, `/docs`), published on host port 8000 by default.
   - Verifies Firebase ID tokens on protected endpoints; App Check enforcement is optional and disabled by default for local demo use.
   - Firebase Authentication and Firestore remain cloud services and are not containerized.

The optional `android-emulator` profile:

2. **`android-emulator` (native Android runtime with noVNC browser interface):**
   - **Xvfb & Window Manager:** Starts a virtual X11 framebuffer display (`:0`, 1080x1920 resolution, 24-bit depth) managed by Fluxbox.
   - **VNC & noVNC Web Server:** Starts `x11vnc` on port 5900 bridged to `websockify` on port 6080, providing a zero-install HTML5 remote display in any web browser.
   - **Android Virtual Device (AVD):** Boots an Android 11 (API 30, x86_64) virtual device with software rendering (`swiftshader_indirect`) and optional KVM hardware acceleration (`/dev/kvm`).
   - **Automatic APK Installation & Launch:** Once `sys.boot_completed=1` is reported by `adb`, the startup daemon automatically runs `/docker/install-apk.sh` to install `VoxCare-v1.0-release.apk` (mounted from `./release/`) and launches the native `com.example.MainActivity`.

---

## 3. Quickstart Guide

### Step 1: Configure and start the backend

Copy `.env.example` to `.env` only if you need to override defaults; preserve any existing `.env`. The backend health endpoint does not require credentials:

```bash
docker compose up --build
```

PowerShell equivalent, without overwriting an existing file:
```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build
```

The backend listens on container port `8000`, bound to `0.0.0.0`, and is published as host port `8000` by default (`8000:8000`). It is available at `http://localhost:8000`; API docs are at `http://localhost:8000/docs`. `HOST_PORT` changes the host port and `PORT` changes the container port. `REQUIRE_APP_CHECK` defaults to `false` for local demo use; set it to `true` in production. `HF_TOKEN` is optional and is needed for hosted ASR/TTS model use; without model credentials/configuration, `/health/ready` reports `degraded_unconfigured`, while `/health` reports service liveness. Protected API calls require valid Firebase ID-token credentials and, when App Check is enabled, an App Check token.

### Step 2: Optional Android emulator

Build the Android APK separately, place it in `./release/` as `VoxCare-v1.0-release.apk` (or `app-release.apk`), then start the emulator profile:
```bash
docker compose --profile android-emulator up --build
```

Access the emulator in a browser:
```
http://localhost:6080/vnc.html?autoconnect=true
```
The Android Emulator boots and installs the mounted APK when available.

---

## 4. Port Mappings

| Service | Port | Protocol | Description |
|---|---|---|---|
| `voxcare-backend` | **8000 -> 8000** | HTTP | Host-to-container mapping; VoxCare UI and FastAPI backend |
| `android-emulator` (opt-in profile) | **6080** | HTTP | noVNC browser interface |
| `android-emulator` (opt-in profile) | **5555** | TCP | Android Debug Bridge (ADB) |
| `android-emulator` (opt-in profile) | **5900** | TCP | Raw VNC display |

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
