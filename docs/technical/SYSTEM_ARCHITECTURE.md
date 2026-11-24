# VoxCare — System Architecture

## 1. Architectural Overview

VoxCare is a native Android, voice-first, multilingual home wound-care companion built in **Kotlin** and **Jetpack Compose** using an **MVVM + Repository** architecture backed by **Firebase Authentication**, **Cloud Firestore** (named database), **Firebase App Check**, and **Firebase AI Logic (Gemini)**. An optional **Python FastAPI** microservice (`/backend`) exists in the repository for remote GPU-hosted Indic speech models, but it is **NOT DEPLOYED** by default and remains inactive unless an administrator deploys it and enters an HTTPS URL in the app.

All core patient journeys — voice assistant Q&A, structured voice notes, clinician care plan display, reminders, recovery timeline, journal, and caregiver sharing — execute through `MainActivity` → `VoxCareViewModel` → repository/voice/notification layers.

## 2. High-Level System Diagram

```mermaid
flowchart TB
    subgraph Android["Android Client (com.aistudio.applet.akqjns)"]
        UI["Jetpack Compose UI (Material 3)\n14 Screens + Navigation Compose"]
        VM["VoxCareViewModel\nStateFlow & Unidirectional Actions"]
        Voice["Voice Pipeline\nVoxVoiceManager · AndroidSpeechRecognizer\nVoxSpeechPostProcessor · VoxLanguageDetector\nVoxTtsProviders · VoxSpeakerDiarization"]
        Auth["Auth Layer\nCredentialManager (Google Sign-In)\nFirebaseAuth"]
        AiRepo["VoxAiRepository\nCross-Lingual Retrieval + Clause Negation Guard\nFirebase AI Logic (gemini-3.8-flash)"]
        Repo["VoxRepository\nFirestore Listeners & Clinical Writes"]
        Local["Local Persistence & Hardware\nVoxPreferencesStore (SharedPrefs)\nOfflineCarePlanCache · OfflineNoteRetryQueue\nConsentedAudioStorage · CareReminderScheduler"]
        Maps["NearbyCareService\nFusedLocationProvider + External Geo/Maps Intent"]
    end

    subgraph Firebase["Google / Firebase Cloud (gen-lang-client-0997452419)"]
        FAuth["Firebase Auth\nGoogle Identity Provider"]
        FAppCheck["Firebase App Check\nDebug / reCAPTCHA Enterprise"]
        FS["Cloud Firestore\nDB: ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706\nZero-Trust Security Rules"]
        Gemini["Firebase AI Logic\nGemini 3.8 Flash (Streaming Q&A + JSON Voice Notes)"]
    end

    subgraph OptionalBackend["Optional FastAPI Voice Backend (/backend — NOT DEPLOYED)"]
        FastAPI["FastAPI + Uvicorn (HTTPS)\nFirebase ID Token + App Check + Rate Limit"]
        HFModels["Configured (Weights Not Bundled)\nIndicConformer 600M · Indic-Transcribe-Core\nMaya2 Native TTS"]
    end

    UI --> VM
    VM --> Voice
    VM --> Auth
    VM --> AiRepo
    VM --> Repo
    VM --> Local
    VM --> Maps

    Auth --> FAuth
    AiRepo --> FAppCheck
    AiRepo --> Gemini
    Repo --> FAppCheck
    Repo --> FS
    Voice -. "Optional HTTPS + Bearer Token + App Check\n(Disabled when remote URL is blank)" .-> FastAPI
    FastAPI -.-> HFModels
    Maps -. "External ACTION_VIEW Intent" .-> ExternalMaps["Google Maps App / Web"]
```

## 3. Layer Breakdown

### 3.1 Presentation Layer (`com.example.ui.*`, `com.example.auth`, `MainActivity`)
- **Single-Activity Compose Host (`MainActivity.kt`)**: Calls `configureAppCheck(this, intent)` and `enableEdgeToEdge()`, constructs `VoxCareViewModel` via `viewModelFactory { initializer { ... } }`, collects `StateFlow` UI states using `collectAsStateWithLifecycle()`, and configures Navigation Compose `NavHost` using `VoxRoutes` string route constants.
- **Responsive Design**: Uses `VoxCareTheme` (Light, Dark, High-Contrast Light/Dark, System Default), adaptive typography scaled for elder readability across 13 Unicode script families (14 bundled `.ttf` fonts), and `BoxWithConstraints` switching between bottom `NavigationBar` and side `NavigationRail` (`widthIn(max = ...)`).
- **15 Screens (14 in `ui/screens/` + `AuthScreen`)**: `AuthScreen`, `OnboardingScreen`, `HomeDashboardScreen`, `VoiceAssistantScreen`, `CarePlanScreen`, `VoiceNotesScreen`, `CareJournalScreen`, `RemindersScreen`, `ProfileScreen`, `ClinicianPortalScreen`, `PlanSharingAndCaregiverScreen`, `RecoveryTimelineScreen`, `NearbyCareScreen`, `SettingsScreen`, `IntegrationStatusScreen`.

### 3.2 Domain & State Management (`com.example.viewmodel.VoxCareViewModel`)
- Coordinates live Firestore snapshot listeners, offline care-plan fallback (`OfflineCarePlanCache`), offline note retry queueing (`OfflineNoteRetryQueue`), AlarmManager reminder scheduling (`CareReminderScheduler`), speech capture/TTS playback (`VoxVoiceManager`), and AI Q&A / voice note structuring (`VoxAiRepository`).
- Enforces safety invariants in ViewModel actions before storage or playback:
  - Revoked care plans (`PlanStatus.REVOKED`) block normal step TTS playback and non-escalation AI queries.
  - Patient-recorded voice notes and patient-entered medications always default to `clinicianVerified = false` / `UNVERIFIED_MENTION` and never trigger scheduled medication reminders unless clinician-verified.
  - Consented caregiver sharing requires both `consentHealthData == true` and `consentCaregiverShare == true`, and excludes unverified `DOCTOR_ADVICE` / `UNKNOWN` notes unless explicitly patient notes.

### 3.3 AI & Speech Processing Layer (`com.example.data.ai.*`, `com.example.voice.*`)
- **On-Device OS Services**: Android `SpeechRecognizer` (`AndroidSpeechRecognizerAsrProvider`) and Android `TextToSpeech` (`AndroidSystemTtsProvider`).
- **On-Device Deterministic Algorithms**:
  - `VoxSpeechPostProcessor`: Phonetic wound-care repair, dosage/temperature unit normalization (`500mg -> 500 mg`, `98.6f -> 98.6 °F`), filler/stutter cleanup, telecom/culinary homophone guards, n-best ambiguity flagging (never silent overwrite), and raw transcript preservation.
  - `VoxLanguageDetector`: Unicode block + Indic marker + Romanized Kanglish/Hinglish detection across 23 supported languages with low-confidence clarification flags.
  - `VoxSpeakerDiarization`: Pause-segment turn attribution (`Patient`, `Doctor`, `Other`).
  - `VoxAiRepository`: Cross-lingual keyword + concept retrieval (`retrieveRelevantCareContext`), clause-level negated red-flag filtering (`containsConcerningSymptoms`), hallucinated-dosage stripping (`sanitizeMentionedMedication`), and prompt building.
- **Cloud Generative AI**: Firebase AI Logic (`Firebase.ai.generativeModel("gemini-3.8-flash")`) for streaming grounded Q&A and schema-constrained JSON voice-note extraction.

### 3.4 Data, Caching & Security Layer (`com.example.data.*`, `firestore.rules`)
- **Cloud Database**: Cloud Firestore named instance `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706` protected by zero-trust `firestore.rules` (970 lines).
- **Local Files & SharedPreferences**: JSON/SharedPreferences persistence for offline care-plan snapshot (`OfflineCarePlanCache`), pending note sync queue (`OfflineNoteRetryQueue`), user settings (`VoxPreferencesStore`), theme (`VoxThemePrefs`), and app-private audio storage (`ConsentedAudioStorage` under `filesDir/consented_note_audio/`). Room and DataStore dependencies are commented out in `app/build.gradle.kts` and not used.
- **Configuration Validation**: `VoxConfigValidator` inspects runtime Firebase project ID, package ID, named DB ID, OAuth client, App Check site key, remote backend URL, and Wispr Flow partner availability, exposing honest status badges in `IntegrationStatusScreen`.

### 3.5 Optional Remote Speech Service (`/backend` — NOT DEPLOYED)
- Containerized FastAPI application (`backend/main.py`, `asr_service.py`, `tts_service.py`, `security.py`) ready for Cloud Run L4 GPU or GCE GPU deployment. Requires `HF_TOKEN`, Firebase Admin credentials, and GPU compute; currently returns `HTTP 503` when weights/token are absent and is never called when `remoteVoiceBackendUrl` is blank.
