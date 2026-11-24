# VoxCare — GitHub Setup & Security Configuration Guide

This guide explains how to clone, configure, build, and run **VoxCare** safely using your own Firebase project, environment variables, and local signing keys without committing sensitive configuration to GitHub.

---

## 1. Prerequisites

- **Android Studio** (Meerkat / Ladybug or newer) or **Gradle 9.x** + **JDK 17+** (`JAVA_HOME` configured)
- **Android SDK** (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **Firebase CLI** (`npm install -g firebase-tools`) for Firestore security rules & emulator testing
- **Node.js 20+** (for `firestore.test.js` security rule verification)
- **Python 3.11+** (only needed if running or testing the optional FastAPI voice backend in `backend/`)
- A **Google / Firebase project** with Billing / Blaze enabled if using Cloud Firestore + Firebase AI Logic (`gemini-3.8-flash`)

---

## 2. Clone the Repository

```bash
git clone <your-github-repo-url>
cd <repo-folder>
```

Confirm `.gitignore` is intact and that local credential files (`app/google-services.json`, `.env`, `backend/.env`, `*.jks`, `debug.keystore`) are **not** tracked by Git.

---

## 3. Configure Firebase (Obtain Your Own Credentials Safely)

`app/google-services.json` is excluded from GitHub via `.gitignore` so project-specific Firebase identifiers, OAuth client IDs, and client API keys stay local to each developer's workspace. *(Never share or commit Firebase Admin SDK service-account JSON files.)*

1. **Create a Firebase Project:** Open [Firebase Console](https://console.firebase.google.com/) -> **Add project**.
2. **Register the Android App:**
   - Package name: `com.aistudio.applet.akqjns` (matches `applicationId` in `app/build.gradle.kts`)
   - Add your local **debug** SHA-1 and SHA-256 fingerprints (`keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`)
   - Download `google-services.json` and place it at **`app/google-services.json`** (stays gitignored).
   - *Note:* `gradle.properties` sets `googleServices.missing.passthrough=true` and `app/build.gradle.kts` uses `MissingGoogleServicesStrategy.WARN`, so unit compilation succeeds even before `app/google-services.json` is added, while live Firebase features require your real `app/google-services.json`.
3. **Enable Google Sign-In Authentication:**
   - In **Authentication -> Sign-in method**, enable **Google** provider (VoxCare uses Credential Manager Google Sign-In only; anonymous and email/password auth are disabled).
   - Ensure the Web Client ID (`client_type: 3`) exists inside your downloaded `app/google-services.json`.
4. **Provision Named Cloud Firestore Database & Rules:**
   - Create a Firestore database (update `R.string.firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml` and `"database"` in `firebase.json` to match your database ID).
   - Deploy security rules from project root:
     ```bash
     firebase deploy --only firestore:rules
     ```
5. **Enable Firebase AI Logic & App Check:**
   - Enable **Firebase AI Logic** (Gemini API) in Firebase Console (`VoxAiRepository` calls `gemini-3.8-flash` via `Firebase.ai`—no `GEMINI_API_KEY` is needed in Android).
   - Configure **Firebase App Check** (Debug provider for local debug builds; reCAPTCHA Enterprise / Play Integrity for release). If using reCAPTCHA App Check, set your site key in `R.string.recaptcha_site_key` inside `app/src/main/res/values/firebase_applet_config.xml`.
6. **Restrict Your Android Client API Key (Recommended):**
   - In **Google Cloud Console -> APIs & Services -> Credentials**, restrict the Firebase Android API key to Android package `com.aistudio.applet.akqjns` + your debug/release SHA fingerprints.

---

## 4. Configure Android & Backend Environment Variables

### Android (`.env.example` -> `.env`)
VoxCare uses the Secrets Gradle Plugin (`app/build.gradle.kts`) reading `.env` (gitignored) with `.env.example` as safe placeholder defaults:
- `MAPS_API_KEY=YOUR_GOOGLE_MAPS_API_KEY` *(Optional: only needed if activating Places API; Nearby Care works out of the box via external Google Maps URI redirect without an API key.)*
- **Do NOT add `GEMINI_API_KEY`:** Gemini requests authenticate through Firebase AI Logic + App Check, not a client-side API key.

To override locally without committing:
```bash
cp .env.example .env
# Edit .env only if supplying an optional Google Maps Places API key
```

### Backend (`backend/.env.example` -> `backend/.env`)
```bash
cp backend/.env.example backend/.env
```
Variables in `backend/.env.example`:
- `HF_TOKEN=` *(Optional: Hugging Face token required only for remote ASR/TTS inference)*
- `GOOGLE_APPLICATION_CREDENTIALS=/secrets/firebase-adminsdk.json` *(Path to Firebase Admin SDK JSON outside Git; on Cloud Run, prefer Workload Identity / ADC)*
- `REQUIRE_APP_CHECK=true` *(Enforce `X-Firebase-AppCheck` header in production)*
- `INFERENCE_TIMEOUT_SECONDS=25.0`
- `PORT=8080`, `WORKERS=1`
- Optional model refs: `INDIC_TRANSCRIBE_MODEL_REF`, `MAYA2_MODEL_REF`

---

## 5. Configure Optional Hugging Face ASR / TTS Credentials

The Android app uses **on-device Android `SpeechRecognizer` + `TextToSpeech` by default** and does **not** require `HF_TOKEN` or the FastAPI server.

If deploying `backend/` for remote `ai4bharat/indic-conformer-600m-multilingual`, `spark-ux/indic-transcribe-core`, or `maya-research/maya2-native`:
1. Create a read-scoped token at Hugging Face and store it **only on the server** (environment variable `HF_TOKEN` or GCP Secret Manager—never in Android code or Git).
2. Ensure GPU runtime dependencies (`torch`, `torchaudio`, `transformers`, `soundfile`) are installed on the host.
3. Without `HF_TOKEN`, the backend transparently returns `HTTP 503` on inference endpoints and Android falls back to on-device voice.

---

## 6. Run & Verify the Android Application

```bash
# Run Android unit & Robolectric tests (81 tests across 10 test classes)
gradle :app:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug

# Run Firestore security rules emulator tests (5 tests)
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

### Release Signing (Never Commit Keystores or Passwords)
`app/build.gradle.kts` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` from environment variables (alias `upload`):
```bash
export KEYSTORE_PATH="$HOME/.android-keystores/voxcare-upload.jks"
export STORE_PASSWORD="<store-password>"
export KEY_PASSWORD="<key-password>"
gradle :app:assembleRelease
gradle :app:bundleRelease
```

---

## 7. Run & Test the FastAPI Backend (Optional)

```bash
# Create isolated test venv and run backend tests (9 tests)
chmod +x backend/setup_test_env.sh
./backend/setup_test_env.sh
backend/.venv/bin/python -m unittest discover -s backend/tests -v

# Start local dev server (requires fastapi + uvicorn)
cd backend
uvicorn main:app --host 0.0.0.0 --port 8080
```

---

## 8. Integration Status Overview

| Integration | Status | Notes |
|---|---|---|
| **Android On-Device Voice (`SpeechRecognizer` / `TextToSpeech`)** | Configured (Primary Default) | Active on supported Android devices; hardware verification pending |
| **Firebase Auth / Firestore / App Check / AI Logic (`gemini-3.8-flash`)** | Configured Locally (`gen-lang-client-0997452419`) | Rules emulator 5/5 verified & deployed; live hardware/device run pending |
| **Nearby Care (`geo:` / Google Maps URI)** | Configured | Works via coarse location or manual locality without a Places key |
| **Google Maps Places SDK (`MAPS_API_KEY`)** | Optional / Disabled by Default | Placeholder in `.env.example`; keeps in-app Places disabled |
| **FastAPI Remote ASR / TTS (`backend/`)** | Optional / Not Deployed | 9/9 unit tests pass locally; not hosted on Cloud Run |
| **Wispr Flow Voice API** | Unprovisioned / Excluded | Partner-gated; explicitly disabled |

---

## 9. Files That Must NEVER Be Committed to GitHub

- `app/google-services.json` (developer/project Firebase config — keep local)
- `.env`, `backend/.env`, and any `.env.*` except `.env.example` / `backend/.env.example`
- `local.properties`
- Firebase Admin SDK / GCP service-account JSON files (`*firebase-adminsdk*.json`, `*service-account*.json`)
- Upload or debug keystores and certificates (`*.jks`, `*.keystore`, `debug.keystore`, `debug.keystore.base64`, `*.p12`, `*.pem`, `*.key`)
- Local databases (`*.db`, `*.sqlite*`), consented patient audio (`consented_note_audio/`, `*.wav`, `*.m4a`), or real wound photos
- Build outputs (`**/build/`, `.build-outputs/`, `*.apk`, `*.aab`) and Python virtualenvs (`**/.venv/`)

---

## 10. Troubleshooting Missing Firebase Config

- If you see `Placeholder Google Services configuration detected` in **Integration Status**, verify your real `app/google-services.json` is present at `app/google-services.json` and rebuild (`gradle :app:assembleDebug`).
- Never commit `app/google-services.json` or replace it with fake keys in Git; keep `.env.example` and `backend/.env.example` as safe templates only.
