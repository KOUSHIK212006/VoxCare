# VoxCare — Technology Stack

Every dependency and version below is verified directly against `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `backend/requirements*.txt`.

## 1. Android Build & Language Toolchain

| Tool / SDK | Version |
|---|---|
| Android Gradle Plugin (AGP) | `9.1.1` |
| Kotlin & Compose Compiler Plugin | `2.4.21` |
| KSP (Kotlin Symbol Processing) | `2.3.5` |
| Google Services Gradle Plugin | `4.5.0` |
| Maps Secrets Gradle Plugin | `2.0.1` |
| `compileSdk` / `targetSdk` | `36` (`minorApiLevel = 1`) |
| `minSdk` | `24` |
| Java Bytecode Target | `Java 11` |

## 2. Active Android Dependencies (`app/build.gradle.kts`)

### UI & Navigation
- **Jetpack Compose BOM**: `2024.09.00` (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-core`, `material-icons-extended`)
- **Activity Compose**: `1.10.1`
- **Navigation Compose**: `2.8.9`
- **Lifecycle Runtime / ViewModel / Compose**: `2.8.7`
- **Core KTX**: `1.18.0`
- **Coil Compose**: `2.7.0`
- **ZXing Core**: `3.5.3` (QR code matrix generation for zero-PHI care plan sharing)

### Firebase & Authentication
- **Firebase BoM**: `35.1.0`
  - `firebase-ai` (Firebase AI Logic — Gemini `gemini-3.8-flash`)
  - `firebase-firestore` (Cloud Firestore named DB)
  - `firebase-auth` (Firebase Authentication)
  - `firebase-appcheck-recaptcha` & `firebase-appcheck-debug`
- **Jetpack Credential Manager**: `androidx-credentials` & `androidx-credentials-play-services-auth` `1.5.0`, `googleid` `1.1.1`

### Networking, Async & Location
- **Kotlinx Coroutines**: `1.10.2` (`core`, `android`, `test`)
- **OkHttp & Logging Interceptor**: `4.10.0`
- **Retrofit & Moshi Converter**: `2.12.0`
- **Moshi Kotlin & Codegen (KSP)**: `1.15.2`
- **Google Play Services Location**: `21.3.0`

### Testing Stack (Local JVM & Robolectric)
- **JUnit 4**: `4.13.2`
- **Robolectric**: `4.16.1`
- **Compose UI Test JUnit4 / Manifest**: via Compose BOM `2024.09.00`
- **AndroidX Test Core / JUnit**: `1.6.1` / `1.3.0`

### Commented-Out / Unused Dependencies (`app/build.gradle.kts`)
The following libraries remain declared in `libs.versions.toml` but are **commented out** in `app/build.gradle.kts` to minimize APK size:
- `accompanist-permissions` (`0.37.3`)
- `androidx-camera-*` (`1.5.0`)
- `androidx-datastore-preferences` (`1.1.7`)
- `androidx-room-*` (`2.7.0`)
- `maps-compose` (`6.4.1`) & `play-services-maps` (`19.0.0`)

## 3. Optional Python FastAPI Backend (`backend/requirements.txt` — Not Deployed)
- **Web / ASGI**: `fastapi==0.115.8`, `uvicorn[standard]==0.34.0`, `python-multipart==0.0.20`, `pydantic==2.10.6`
- **Firebase Admin**: `firebase-admin==6.7.0`
- **ML / Audio Runtime**: `torch==2.6.0`, `torchaudio==2.6.0`, `transformers==4.49.0`, `huggingface_hub==0.29.1`, `accelerate==1.4.0`, `sentencepiece==0.2.0`, `soundfile==0.13.1`, `numpy==2.2.3`
- **Lightweight Test Dependencies (`backend/requirements-test.txt`)**: `fastapi==0.115.8`, `httpx==0.28.1`, `pydantic==2.10.6`, `python-multipart==0.0.20`
