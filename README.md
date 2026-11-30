# VoxCare

**Multilingual, Voice-First Home Wound-Care Companion for Android**

> **Clinical Scope & Safety Disclaimer:** VoxCare is a patient and caregiver home wound-care companion built around clinician-approved recovery plans. It **does not** diagnose wounds or infections, **does not** independently prescribe medications or dosages, and **is not** a replacement for emergency or in-person medical care.

---

## 1. Project Overview

**VoxCare** is a native Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Firebase** that helps post-procedure and wound-care patients follow clinician-approved instructions safely at home. It combines voice-first interaction, multilingual speech post-processing, cross-lingual retrieval, grounded AI Q&A (`gemini-3.8-flash` via Firebase AI Logic), structured bilingual voice notes, clinician verification workflows, medication reminder safety gates, offline continuity, and zero-PHI caregiver QR sharing.

### Current Project Configuration

| Setting | Current Verified Value | Source |
|---|---|---|
| **Android `applicationId`** | `com.aistudio.applet.akqjns` | `app/build.gradle.kts` |
| **Android `namespace`** | `com.example` | `app/build.gradle.kts` |
| **Android SDK Levels** | `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36` (`minorApiLevel = 1`) | `app/build.gradle.kts` |
| **Version** | `versionCode = 1`, `versionName = "1.0"` | `app/build.gradle.kts` |
| **Named Firestore Database ID** | `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706` | `app/src/main/res/values/firebase_applet_config.xml`, `firebase.json` |
| **Cloud AI Model** | `gemini-3.8-flash` via Firebase AI Logic + App Check | `VoxAiRepository.kt` |
| **Authentication** | Google Sign-In via Jetpack `CredentialManager` + `FirebaseAuth` | `AuthHelpers.kt`, `AuthScreen.kt` |

> **Note on Historical Milestone Docs:** Earlier Phase 9–11 planning and presentation documents in `docs/` (`RELEASE_READINESS.md`, `PHASE10_VALIDATION_CHECKLIST.md`, `PHASE11_FINAL_CLOSURE.md`, `docs/presentation/*`) are preserved as historical records from an earlier build (`com.aistudio.applet.owuhcs`, Firebase project `gen-lang-client-0724282907`, 73-test baseline). This root `README.md`, `docs/GITHUB_SETUP.md`, and `docs/technical/` reflect the current codebase (`com.aistudio.applet.akqjns`, 81 Android tests, Phase 13 optimizations).

---

## 2. Problem Statement

Patients discharged after surgery or wound procedures often leave clinics with dense English paper instructions that older adults and family caregivers struggle to read, translate, or verify at home:
- Verbal clinician tips recorded by patients can be confused with verified prescriptions.
- Unverified medication mentions risk turning into unapproved alarm schedules.
- When clinicians update or revoke care plans, paper handouts become dangerously outdated.
- Intermittent home connectivity and non-English or code-mixed speech (e.g., **Kanglish**, **Hinglish**) create barriers to timely understanding and escalation.

VoxCare addresses these gaps by enforcing strict provenance (`PATIENT_NOTE` vs. unverified `DOCTOR_ADVICE` vs. `CLINICIAN_VERIFIED` prescriptions), plan versioning and revocation locks, offline caching, and voice-first accessibility across Indian languages.

---

## 3. Core Features

- **Grounded Voice Assistant (`VoiceAssistantScreen`, `VoxAiRepository`):**
  - Answers patient questions strictly from saved `CarePlanMeta`, `CareStep`s, verified `MedicationInstruction`s, and journal context using `gemini-3.8-flash` (Firebase AI Logic).
  - Returns an exact fallback (`EXACT_MISSING_PLAN_FALLBACK`) when requested instructions are absent from the plan.
  - Blocks normal AI queries and TTS playback immediately when `PlanStatus == REVOKED`.
  - Runs local multilingual clause-level negation-aware red-flag symptom detection (`[ESCALATION]`) for fever, pus, spreading redness, and heavy bleeding across English, Kannada, Hindi, Kanglish, Hinglish, and Indic terms, surfacing one-tap clinic dialing (`ACTION_DIAL`).
- **Multilingual Voice Pipeline & 23-Language Coverage (`voice/`, `i18n/`):**
  - On-device **Android `SpeechRecognizer`** + **Android `TextToSpeech`** (default primary runtime; zero external server required).
  - Full UI localization in **English**, **Hindi (`हिन्दी`)**, and **Kannada (`ಕನ್ನಡ`)**, with bundled `Inter` and 13 `Noto Sans` font families covering 22 scheduled Indian languages + English and Romanized **Kanglish** / **Hinglish** detection.
  - Deterministic post-processing (`VoxSpeechPostProcessor`) repairs wound-care terms, normalizes dosages/temperatures (`500mg -> 500 mg`, `98.6f -> 98.6 °F`), guards against homophone misfires, flags competing n-best antibiotic terms in `uncertainTerms` without silent overwrite, and preserves `rawTranscript`.
  - Segmented TTS queuing (`speakDirectSegmented`, 360-char boundaries) prevents Android TTS utterance drops on long responses.
- **Structured Voice Notes & Provenance (`VoiceNotesScreen`):**
  - Categorizes notes into `PATIENT_NOTE`, `DOCTOR_ADVICE`, and `UNKNOWN`.
  - Patient-captured `DOCTOR_ADVICE` always starts `clinicianVerified = false` until a linked clinician explicitly verifies it.
  - Optional audio retention (`audioRetainedWithConsent`, default `false`) is confined strictly to app-private `filesDir/consented_note_audio/`.
- **Consent-First Clinician Portal & Versioning (`ClinicianPortalScreen`, `PlanSharingAndCaregiverScreen`):**
  - Patients generate expiring, scope-limited invites (`clinicianInvites/{inviteCode}`) granting granular access (`allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`).
  - Clinicians verify advice, publish versioned Care Plans (`v1.0 -> v2.0`, marking older versions `SUPERSEDED`), revoke unsafe plans, and prescribe `CLINICIAN_VERIFIED` medications—all enforced server-side in `firestore.rules`.
- **Safe Medication & Care Reminders (`RemindersScreen`, `CareReminderScheduler`):**
  - Only `CLINICIAN_VERIFIED`, non-revoked prescriptions can schedule medication alarms; revoking a medication cancels scheduled alarms.
  - Lockscreen notifications default to `VISIBILITY_PRIVATE` (`privacyHideLockscreenDetails = true`).
- **Offline Continuity, Caregiver QR, Journal & Nearby Care:**
  - `OfflineCarePlanCache` (`FRESH`, `>24h`, `>72h` staleness warnings) and `OfflineNoteRetryQueue` (deterministic IDs preventing duplicate syncs).
  - Zero-PHI Caregiver QR snapshots (`sharedCarePlans/{token}` via ZXing).
  - Wound-check `CareJournalScreen` using the zero-permission Android Photo Picker (`PickVisualMedia`).
  - `NearbyCareScreen` using `ACCESS_COARSE_LOCATION` (or manual locality fallback) to open Google Maps via `geo:` / `https://` intents without requiring a Places API key.
- **Accessibility & Demo Isolation:**
  - Light, Dark, High-Contrast modes, Large Text, Reduce Animations, Gentle Speech Pace (`0.75x–1.25x`), and isolated Hackathon Sample Demo Mode visibly tagged `"Sample data"`.

---

## 4. Screenshots

> Live device screenshots are not included in this repository because the cloud build environment has no attached Android emulator/ADB display. Add physical-device captures to `docs/screenshots/` using the slots below prior to release showcase.

| Home & Multilingual Care Plan | Voice Assistant & Escalation | Voice Notes & Clinician Portal | Reminders & Integration Status |
|---|---|---|---|
| *[Placeholder: Home Dashboard in English / Kannada]* | *[Placeholder: Grounded Voice Q&A + Red-Flag Escalation]* | *[Placeholder: Unverified Doctor's Advice & Plan v2.0 Approval]* | *[Placeholder: Verified Rx Gate & Integration Status]* |

Architecture diagram available at [`docs/presentation/VoxCare_Architecture_Diagram.png`](docs/presentation/VoxCare_Architecture_Diagram.png).

---

## 5. Architecture

VoxCare uses an **MVVM + Repository** architecture on Android backed by Firebase cloud services and an optional (not-deployed) Python FastAPI remote speech microservice:

```mermaid
flowchart TB
    subgraph Android["Android App (com.aistudio.applet.akqjns)"]
        UI["Jetpack Compose UI (Material 3 · 15 Screens)"]
        VM["VoxCareViewModel (StateFlow & Unidirectional Actions)"]
        Voice["Voice Pipeline\nAndroid SpeechRecognizer & TextToSpeech\nVoxSpeechPostProcessor · VoxLanguageDetector · VoxSpeakerDiarization"]
        Auth["Google Sign-In (CredentialManager + FirebaseAuth)"]
        AI["VoxAiRepository\nCross-Lingual Retrieval · Clause Negation Guard · Firebase AI Logic"]
        Repo["VoxRepository (Firestore Snapshot Listeners & Clinical Writes)"]
        Local["Local Storage & Notifications\nOfflineCarePlanCache · OfflineNoteRetryQueue\nConsentedAudioStorage · CareReminderScheduler"]
        Maps["NearbyCareService (FusedLocationProvider + Google Maps Intent)"]
    end

    subgraph Firebase["Google / Firebase Cloud"]
        FAuth["Firebase Auth (Google Provider Only)"]
        FAppCheck["Firebase App Check (Debug / reCAPTCHA)"]
        FS["Cloud Firestore (Named DB + Zero-Trust firestore.rules)"]
        Gemini["Firebase AI Logic (gemini-3.8-flash)"]
    end

    subgraph OptionalBackend["Optional FastAPI Voice Backend (/backend — NOT DEPLOYED)"]
        API["FastAPI + Uvicorn (Firebase ID Token + App Check + Rate Limit)"]
        HF["Configured (Weights Not Bundled)\nIndicConformer 600M · Indic-Transcribe-Core · Maya 2 TTS"]
    end

    UI --> VM
    VM --> Voice
    VM --> Auth
    VM --> AI
    VM --> Repo
    VM --> Local
    VM --> Maps
    Auth --> FAuth
    AI --> FAppCheck
    AI --> Gemini
    Repo --> FAppCheck
    Repo --> FS
    Voice -. "Disabled unless HTTPS backend URL configured" .-> API
    API -.-> HF
```

For deep-dive diagrams and flows, see [`docs/technical/SYSTEM_ARCHITECTURE.md`](docs/technical/SYSTEM_ARCHITECTURE.md) and [`docs/technical/DATA_FLOW.md`](docs/technical/DATA_FLOW.md).

---

## 6. Technology Stack

Verified against `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `backend/requirements*.txt`:

| Layer | Technologies & Versions |
|---|---|
| **Android Build** | AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.5`, Java `11` bytecode target, `compileSdk` / `targetSdk = 36`, `minSdk = 24` |
| **UI & Navigation** | Jetpack Compose BOM `2024.09.00`, Material 3, Activity Compose `1.10.1`, Navigation Compose `2.8.9`, Lifecycle `2.8.7`, Coil `2.7.0`, ZXing Core `3.5.3` |
| **Firebase & Auth** | Firebase BoM `35.1.0` (`firebase-ai`, `firebase-firestore`, `firebase-auth`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`), Credential Manager `1.5.0`, Google ID `1.1.1` |
| **Networking & Serialization** | Retrofit `2.12.0`, OkHttp `4.10.0`, Moshi `1.15.2` (KSP codegen), Kotlinx Coroutines `1.10.2` |
| **Location** | Google Play Services Location `21.3.0` (`ACCESS_COARSE_LOCATION` + `geo:` / HTTPS Maps intent; Maps SDK dependencies are commented out) |
| **Local Storage** | `SharedPreferences` JSON stores (`OfflineCarePlanCache`, `OfflineNoteRetryQueue`, `VoxPreferencesStore`) + `filesDir/consented_note_audio/` (Room & DataStore are commented out) |
| **Testing** | JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test JUnit4, Coroutines Test `1.10.2` |
| **Optional Backend (`backend/`)** | Python 3.11+, FastAPI `>=0.115.0,<1.0.0`, Uvicorn `>=0.30.0`, Pydantic `>=2.7.0`, Firebase Admin `>=6.5.0`, PyTorch `>=2.3.0`, Transformers `>=4.44.0` |

---

## 7. AI, Speech & Language-Processing Model Overview

| Component | Exact Model / Engine | Execution Location | Status |
|---|---|---|---|
| **Conversational Q&A AI** | `gemini-3.8-flash` (`Firebase.ai.generativeModel`) | Google Cloud (Firebase AI Logic + App Check) | **Implemented in code**; live API requires provisioned Firebase + network |
| **Voice Note Structuring & Translation** | `gemini-3.8-flash` (JSON Schema mode, `temp = 0.1`) | Google Cloud (Firebase AI Logic + App Check) | **Implemented in code**; deterministic keyword fallback runs offline |
| **Active Live ASR** | Android `SpeechRecognizer` (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`) | Android OS Service | **Active Runtime** (depends on device OEM / installed packs) |
| **Active Runtime TTS** | Android `TextToSpeech` | Android OS Service | **Active Runtime** (per-locale readiness check + English fallback) |
| **Local NLP, Post-Processing, LID & Safety** | `VoxSpeechPostProcessor`, `VoxLanguageDetector`, `VoxSpeakerDiarization`, `VoxAiRepository` retrieval & clause negation filter | Local Android JVM (deterministic rules, `<10 ms`, zero ML weights) | **Fully Implemented & Unit Tested** |
| **Optional Remote ASR** | `ai4bharat/indic-conformer-600m-multilingual` (~600M), `spark-ux/indic-transcribe-core` (~1B) | Optional FastAPI Server (`backend/`) | **Configured in code; NOT DEPLOYED / weights not bundled** |
| **Optional Remote TTS** | `maya-research/maya2-native` | Optional FastAPI Server (`backend/`) | **Configured in code; NOT DEPLOYED / weights not bundled** |
| **Partner Speech Slot** | Wispr Flow Partner Voice Interface API | Cloud (`platform.wisprflow.ai`) | **Unprovisioned interface stub (`configured = false`)** |

See [`docs/technical/AI_MODEL_CATALOG.md`](docs/technical/AI_MODEL_CATALOG.md) for parameter, quantization, latency, and offline details.

---

## 8. Setup Instructions (Fresh Clone)

### Prerequisites
- **JDK 17+** and **Android SDK** (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **Gradle 9.x** (or Android Studio Meerkat / Ladybug+)
- **Optional:** **Firebase CLI** + **Node.js 20+** (for Firestore rules emulator tests), **Python 3.11+** (for optional backend tests)

### 1. Clone & Configure Environment Templates
```bash
git clone <your-github-repo-url>
cd <repo-folder>
```

No `.env` file is required for the Docker browser demo. Copy an environment template only if overriding defaults locally; never commit `.env` or `backend/.env`:
```bash
cp .env.example .env  # optional
```
- `MAPS_API_KEY` in `.env.example` defaults to `YOUR_GOOGLE_MAPS_API_KEY` via the Secrets Gradle Plugin (`app/build.gradle.kts`). Nearby Care works without it via external Google Maps intents.
- **Do not add `GEMINI_API_KEY`:** Android invokes Gemini through Firebase AI Logic + App Check.

### Browser Demo and Optional Voice Backend

Docker Desktop and Docker Compose are required for the judge-facing browser build:

```bash
docker compose up --build
```

Open:

```text
http://localhost:8000
```

The browser application is a clearly identified fictional demo and does not require Firebase, Hugging Face, Maps, or other API credentials. Container port `8000` is published as host port `8000`. A separate `./backend/requirements-ml.txt` file documents optional real speech-model dependencies; it is not installed by the default lightweight Docker image.

### 2. Build the Android Application
> Note: `gradle.properties` sets `googleServices.missing.passthrough=true` and `app/build.gradle.kts` sets `MissingGoogleServicesStrategy.WARN`, so debug compilation and all local unit tests succeed even before adding `app/google-services.json`.

```bash
# Build debug APK (uses local debug.keystore)
./gradlew :app:assembleDebug
```
On Windows PowerShell, run `.\gradlew.bat :app:assembleDebug`.

### 3. Release Signing (Local / CI Only)
`app/build.gradle.kts` reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, and `KEY_PASSWORD` for key alias `upload`. Keep keystores outside the repository:
```bash
export KEYSTORE_PATH="$HOME/.android-keystores/voxcare-upload.jks"
export STORE_PASSWORD="<store-password>"
export KEY_PASSWORD="<key-password>"
gradle :app:assembleRelease
gradle :app:bundleRelease
```

---

## 9. Firebase Configuration

`app/google-services.json` is excluded via `.gitignore` so developer/project Firebase identifiers stay local. To connect live Firebase Auth, Cloud Firestore, App Check, and Gemini:

1. Create a project in [Firebase Console](https://console.firebase.google.com/) and register an Android app with package name **`com.aistudio.applet.akqjns`** and your debug/release SHA-1 & SHA-256 fingerprints.
2. Download `google-services.json` to **`app/google-services.json`** (stays gitignored).
3. Enable **Authentication -> Google** sign-in provider (anonymous and email/password auth are disabled by design).
4. Provision a named **Cloud Firestore** database and update:
   - `R.string.firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml`
   - `"database"` in `firebase.json`
5. Deploy Firestore security rules:
   ```bash
   firebase deploy --only firestore:rules
   ```
6. Enable **Firebase AI Logic** (`gemini-3.8-flash`) and **Firebase App Check** (Debug provider for debug builds; set your public site key in `R.string.recaptcha_site_key` inside `app/src/main/res/values/firebase_applet_config.xml` or Play Integrity for release).

Full step-by-step instructions and key-restriction guidance are in [`docs/GITHUB_SETUP.md`](docs/GITHUB_SETUP.md).

---

## 10. Optional Backend Setup (`backend/`)

The Android app uses on-device Android `SpeechRecognizer` and `TextToSpeech` by default and **does not require** deploying `backend/`. To run or deploy the optional FastAPI remote speech service:

```bash
# Create isolated test venv and run backend tests
chmod +x backend/setup_test_env.sh
./backend/setup_test_env.sh

# Run local FastAPI server (requires fastapi + uvicorn; GPU + HF_TOKEN required for inference)
cd backend
uvicorn main:app --host 0.0.0.0 --port 8000
```
- Without `HF_TOKEN` or GPU model weights (`torch`, `torchaudio`, `transformers`, `soundfile`), `/v1/asr/transcribe` and `/v1/tts/synthesize` fail closed with `HTTP 503` and Android falls back to on-device speech.
- See [`backend/README.md`](backend/README.md) for Cloud Run L4 GPU deployment instructions.

---

## 11. Testing Commands

```bash
# 1. Android local JVM + Robolectric unit tests (works on fresh clone without google-services.json)
gradle :app:testDebugUnitTest

# 2. Optional FastAPI backend isolated venv setup + route/security tests
./backend/setup_test_env.sh
# Or re-run directly after setup:
backend/.venv/bin/python -m unittest discover -s backend/tests -v

# 3. Firestore zero-trust security rules emulator tests (requires Firebase CLI + emulator)
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

---

## 12. Current Implementation Status

| Verification / Component | Current Status | Notes |
|---|---|---|
| **Android Build (`compile_applet` / `:app:assembleDebug`)** | **Verified Passing** | Compiles cleanly with AGP `9.1.1` / Kotlin `2.4.21` |
| **Android JVM & Robolectric Suite** | **81 / 81 Passed** (0 skipped) | Verified across 10 test classes after Phase 13 & fresh-clone test-fixture updates |
| **Python Backend Route & Security Suite** | **9 / 9 Passed** (0 skipped) | Verified via `./backend/setup_test_env.sh` in `backend/.venv` |
| **Firestore Security Rules (`firestore.rules`)** | **970 Lines Deployed** | `5 / 5` emulator tests documented in Phase 10/11 (not re-run in headless container without Firebase emulator) |
| **Firebase AI Logic (`gemini-3.8-flash`)** | **Configured / Hardware Pending** | SDK + App Check + grounding/safety gates verified; live network calls require physical device |
| **Optional FastAPI Remote ASR/TTS (`backend/`)** | **Not Deployed** | Container-ready; disabled in Android when remote URL is blank |
| **Signed Release APK / AAB** | **External Keystore Required** | Release keystore & passwords intentionally omitted from Git |

---

## 13. Known Limitations

1. **No Physical Hardware Run Inside Build Container:** Live microphone ASR (`SpeechRecognizer`), device OEM `TextToSpeech` regional voice packs, live `CredentialManager` Google Sign-In UI, TalkBack audits, and live Gemini network latency require physical Android device QA (see checklist in [`docs/PHASE10_VALIDATION_CHECKLIST.md`](docs/PHASE10_VALIDATION_CHECKLIST.md)).
2. **Static UI Chrome Localization:** Full static UI labels cover **English**, **Hindi**, and **Kannada**; the remaining 20 scheduled Indian languages support AI Q&A, voice notes, translation, and bundled `Noto Sans` scripts while UI menus fall back to English.
3. **Speech Accuracy Benchmarks Are Text-Fixture Based:** `VoxSpeechAccuracyEvaluator` validates deterministic post-processing and language detection on scripted noisy ASR strings rather than raw clinic microphone recordings.
4. **Remote Speech Server Not Hosted:** `ai4bharat/indic-conformer-600m-multilingual`, `spark-ux/indic-transcribe-core`, and `maya-research/maya2-native` require external GPU hosting + `HF_TOKEN` to become active.
5. **Clinical Validation:** VoxCare has not undergone clinical trials or hospital EHR/FHIR integration.

---

## Technical Documentation Index

- [`docs/GITHUB_SETUP.md`](docs/GITHUB_SETUP.md) — Detailed GitHub clone, Firebase provisioning, and security rules guide
- [`docs/technical/SYSTEM_ARCHITECTURE.md`](docs/technical/SYSTEM_ARCHITECTURE.md) — System architecture and module responsibilities
- [`docs/technical/DATA_FLOW.md`](docs/technical/DATA_FLOW.md) — End-to-end voice, AI, offline cache, and clinician sync flows
- [`docs/technical/AI_MODEL_CATALOG.md`](docs/technical/AI_MODEL_CATALOG.md) — Full model & rule-engine audit matrix
- [`docs/technical/BACKEND_AND_API.md`](docs/technical/BACKEND_AND_API.md) — FastAPI endpoints, authentication, and rate-limit specs
- [`docs/technical/FIREBASE_AND_DATABASE.md`](docs/technical/FIREBASE_AND_DATABASE.md) — Firestore collections, zero-trust rules, and local caches
- [`docs/technical/ANDROID_IMPLEMENTATION.md`](docs/technical/ANDROID_IMPLEMENTATION.md) — Compose UI, accessibility, adaptive layouts, and permissions
- [`docs/technical/SECURITY_AND_CLINICAL_SAFETY.md`](docs/technical/SECURITY_AND_CLINICAL_SAFETY.md) — Clinical guardrails, App Check, privacy, and secret hygiene
- [`docs/technical/TESTING_AND_PERFORMANCE.md`](docs/technical/TESTING_AND_PERFORMANCE.md) — Automated test suites and Phase 13 benchmarks
- [`docs/technical/PROJECT_STRUCTURE.md`](docs/technical/PROJECT_STRUCTURE.md) — Repository layout
- [`docs/technical/TECH_STACK.md`](docs/technical/TECH_STACK.md) — Dependency and SDK inventory
