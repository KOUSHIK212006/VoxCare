# VoxCare — Phase 9 Release Candidate (RC1) & Deployment Readiness Guide

> **Historical Document Notice (Earlier Project Version):** This Phase 9 / Phase 10B record is preserved for historical engineering traceability. It references an earlier project snapshot (`applicationId = com.aistudio.applet.owuhcs`, Firebase project `gen-lang-client-0724282907`). For the **current** application ID (`com.aistudio.applet.akqjns`), Firebase configuration, and Phase 13 test/model status, see the root [`README.md`](../README.md) and [`docs/technical/`](./technical/).

> **Historical Application ID:** `com.aistudio.applet.owuhcs` *(Current: `com.aistudio.applet.akqjns`)*  
> **Namespace:** `com.example` (`minSdk = 24`, `targetSdk = 36`, `versionCode = 1`, `versionName = "1.0"`)  
> **Firestore Database ID:** `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706`  
> **Scope Notice:** This document tracks the historical engineering state of RC1 honestly. Placeholder credentials in `app/google-services.json` (`remixed-project-id`) mean live cloud Firebase/Gemini services are **NOT** connected until provisioned.

---

## 1. Phase 9A — Release Candidate Audit (Ranked by Severity)

### Critical
1. **Firebase & OAuth Provisioning (`app/google-services.json`)** — *Provisioned in Phase 10B / Guardrailed in Phase 9B*  
   - Previously contained remix placeholder values (`remixed-project-id`). In Phase 10B, `app/google-services.json` and `firebase_applet_config.xml` were provisioned for project **`gen-lang-client-0724282907`** (`com.aistudio.applet.owuhcs`) with real OAuth Web Client ID, registered debug SHA-1/SHA-256, named Firestore DB, App Check reCAPTCHA site key, and deployed `firestore.rules`.  
   - **Guardrail Kept:** `VoxConfigValidator` + `IntegrationStatusScreen` continue checking for placeholder/unprovisioned values dynamically at runtime and surface pending release SHA registration & remote ASR/TTS deployment honestly.
2. **Release Signing Credentials Externalized & Unprovisioned in Container (`app/build.gradle.kts`)** — *Documented in Phase 9D*  
   - `signingConfigs.release` reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, and `KEY_PASSWORD`. Because no production upload keystore is committed or injected in CI, `:app:assembleRelease` cannot produce a signed production APK/AAB here.

### High
3. **PEP 563 + FastAPI Local-Scope Route Bug (`backend/main.py`)** — *Fixed in Phase 9C*  
   - `from __future__ import annotations` paired with `UploadFile` / `TtsRequestBody(BaseModel)` imported/defined inside `create_app()` triggered `PydanticUserError` and HTTP `422` when running real FastAPI `TestClient` tests. Moved FastAPI/Pydantic imports and `TtsRequestBody` to module scope. All **9/9** backend tests now execute and pass (0 skipped).
4. **Demo Reset Firestore Rules Parity (`VoxRepository.kt` vs `firestore.rules`)** — *Fixed in Phase 9G*  
   - Resetting an existing demo record must touch only keys permitted by `allow update` `affectedKeys()` in `firestore.rules` (notably `medications` patient updates allow only `patientUnderstood`, `patientUnderstoodAtLabel`, `updatedAt`, and `voiceNotes` updates disallow immutable fields such as `noteId`, `patientId`, `createdAtMillis`, `recordedAtLabel`, `originalLanguageCode`, `originalLanguageLabel`, `translatedLanguageCode`, `usedOfflineFallback`).
5. **Truthful Remote ASR/TTS Runtime Reporting (`VoxVoiceManager.kt`)** — *Fixed in Phase 9F*  
   - Previously, setting a valid-looking remote URL alone could report enhanced/remote capability before verifying `/health/ready`. Remote ASR and TTS are now gated on both non-placeholder HTTPS URL validation **and** verified `READY` status (`asrReady`/`ttsReady`) from `GET /health/ready`, with explicit fallback warnings for HTTP 401/403, 429, 503, 504/timeout, and network failures.

### Medium
6. **Unused Maps Compose / Play Services Maps Dependencies (`app/build.gradle.kts`)** — *Fixed in Phase 9D*  
   - `libs.maps.compose` and `libs.play.services.maps` had zero Kotlin imports because Nearby Care uses `play-services-location` + external Google Maps URI intents. Commented out in `app/build.gradle.kts`.
7. **Example/Test URL Guardrails (`VoxPreferencesStore`)** — *Fixed in Phase 9B*  
   - Tightened URI parsing (rejects `http://`, whitespace, userinfo, `localhost`/`127.0.0.1`, `.example`, `.local`) and flagged `.example.org` / `.example.com` via `isPlaceholderOrTestBackendUrl` while preserving `Phase8ValidationRegressionTest` compatibility.
8. **Release R8 / ProGuard Keep Rules (`app/proguard-rules.pro`)** — *Hardened in Phase 9D*  
   - Added explicit keep rules for `com.example.data.model.**`, `@Keep`, Moshi, Retrofit, OkHttp, Credential Manager, Google Identity, and ZXing.

### Low
9. **Kannada / Devanagari & Small-Tile Label Clipping + Touch Target Sizing** — *Fixed in Phase 9H*  
   - Updated `HomeShortcutTile` (`heightIn(min = 74.dp)`, `maxLines = 2`) in `HomeDashboardScreen.kt` and added `minimumInteractiveComponentSize()` + `testTag` on `CareJournalScreen` share switches.
10. **Physical Device Hardware Verification Pending** — *Open (Hardware Required)*  
    - On-device microphone `SpeechRecognizer`, Android `TextToSpeech` regional language packs (Kannada/Hindi/Tamil/Telugu/Bengali/Marathi), live Google Sign-In UI picker, and live Gemini responses require physical Android hardware verification.

---

## 2. Phase 9C — Reproducible Backend Setup & Verification (`backend/`)

```bash
chmod +x backend/setup_test_env.sh
./backend/setup_test_env.sh
backend/.venv/bin/python -m unittest discover -s backend/tests -v
```

- Verified coverage in `backend/tests/test_backend_api.py` (9 tests, 0 skipped):
  - `GET /health` & `GET /voice/health`
  - `GET /health/ready` (`degraded_unconfigured` when HF credentials absent vs `ready` when mocked engines loaded)
  - `GET /v1/capabilities` (401 unauthenticated, 401 missing App Check, 200 authorized)
  - `POST /voice/transcribe` & `POST /voice/speak` returning `503` when models are unconfigured
  - `POST /v1/asr/transcribe` & `POST /v1/tts/synthesize` handling `504` timeout and mocked `200` output
  - Per-UID token-bucket `429` rate-limit enforcement

---

## 3. Phase 9D — Android Build & Release Signing Procedures

### Artifact Distinction (CRITICAL)
- **Debug Build (`gradle :app:assembleDebug`)**: Signed with `${rootDir}/debug.keystore` (`debugConfig`). Safe only for local development, Robolectric/unit verification, and emulator/preview installation. **Never distribute to Play Store or clinics.**
- **Unsigned / Un-signable Release Build (`gradle :app:assembleRelease`)**: Uses `release` build type (`proguard-rules.pro`, `signingConfigs.release`). Without `KEYSTORE_PATH` (or `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, and `KEY_PASSWORD`, Gradle will **fail release signing** rather than silently shipping an insecure build — **never** label an unsigned build as production-ready.
- **Signed Release Build**: Produced only after injecting external upload keystore credentials via environment variables (never committed to Git):

```bash
export KEYSTORE_PATH="/secure/path/voxcare-upload.jks"
export STORE_PASSWORD="<upload-store-password>"
export KEY_PASSWORD="<upload-key-password>"

gradle :app:assembleRelease
gradle :app:bundleRelease
```

---

## 4. Phase 9E / 10B — Firebase Production Readiness Checklist

Provisioning status for package `com.aistudio.applet.owuhcs`:

1. **Firebase Project & Android App Registration** *(Provisioned in Phase 10B)*
   - Target Firebase project ID: **`gen-lang-client-0724282907`** (`198729117190`), Android package: **`com.aistudio.applet.owuhcs`**.
   - **Debug** SHA-1 (`3E:4E:AC:B8:15:FC:C5:0C:0E:21:1F:23:77:D2:90:10:74:88:A3:86`) is registered in `app/google-services.json`.
   - **Remaining Release Action:** Generate upload keystore outside Git and add **release** SHA-1 and SHA-256 fingerprints in Firebase Console (see `docs/PHASE10_VALIDATION_CHECKLIST.md`).
2. **Google Authentication Provider** *(Provisioned)*
   - Google Sign-In enabled; `default_web_client_id` (`client_type: 3`) populated in `app/google-services.json`; zero anonymous or email/password auth in `app/src/main/`.
3. **Named Cloud Firestore Database & Rules** *(Provisioned & Deployed)*
   - Database ID: **`ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706`**; `firestore.rules` verified on emulator (5/5) and deployed via `DeployRules`.
4. **Firebase App Check & Firebase AI Logic** *(Provisioned)*
   - Provisioned with `ai_logic` (`gemini-3.8-flash`), `recaptcha_site_key` in `res/values/firebase_applet_config.xml`, and `configureAppCheck(this, intent)` in `MainActivity.onCreate()`.
5. **Physical Device Smoke Verification** *(Pending Hardware — see `docs/PHASE10_VALIDATION_CHECKLIST.md`)*

---

## 5. Phase 9G — Demo Walkthrough Script (3–5 Minutes, 8 Steps)

Use this reproducible walkthrough for evaluator or stakeholder demos (works offline-first in Demo Mode without production Firebase):

1. **Launch & Guardrail Transparency (0:00–0:30)**  
   - Open VoxCare; note the Auth / Home configuration notice explaining Demo vs Production status honestly (no fake green cloud claims). Sign in or enter Demo Mode.
2. **Onboarding & Accessibility Setup (0:30–1:00)**  
   - Complete Onboarding or visit **Settings**: switch interface language (e.g., English -> **Kannada** `ಕನ್ನಡ`), test High Contrast / Dark Mode / Large Text, and inspect **Deployment & Integration Status**.
3. **Home Dashboard & Sample Data Reset (1:00–1:30)**  
   - On **Home**, highlight the `"Sample data"` chip, today's Care Plan progress bar, and next reminder card. In **Settings**, trigger **"Reset Plan Only"** or **"Load + 3 Conditions"** to prove clean state restoration.
4. **Bilingual Care Plan & Revoked Safety Gate (1:30–2:10)**  
   - Open **Care Plan**: read/listen to evening sterile dressing step; demonstrate unverified vs clinician-verified spoken prefix behavior.
5. **Voice Assistant & Bilingual Voice Notes (2:10–3:00)**  
   - Open **Voice Notes**: inspect Kannada Patient Note (`ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ`) and Hindi Doctor's Advice (`पट्टी को सूखा रखें`) cards, play or inspect safe translation disclaimers, and filter by **Doctor's Advice** / **Medication Mentions**.
6. **Medication Verification Safety Gate (3:00–3:30)**  
   - Show `"Paracetamol 500mg (Sample Demo — Unverified Mention)"` (`PATIENT_CONFIRMED`): confirm **Approve** / reminder scheduling is gated behind clinician verification so unverified extracted mentions cannot schedule medication alarms.
7. **Clinician Portal Approval & Audit Trail (3:30–4:15)**  
   - Open **Clinician Portal**: review pending condition/plan draft (`v1.0`), approve Plan `v2` (or demonstrate **Revoke Plan** immediately blocking TTS playback), and inspect **Recovery Timeline**.
8. **Caregiver QR Sharing & Nearby Care Redirect (4:15–4:45)**  
   - Open **Caregiver Sharing** to preview caregiver invite QR + share controls; open **Care Journal** (Photo Picker attach + caregiver share switch); open **Nearby Care** to verify coarse-location + safe external Google Maps redirect.
