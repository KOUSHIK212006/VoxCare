# VoxCare
### Accessible, Disease-Aware Wound Recovery Platform

> **"Recovery care that adapts to every patient."**

VoxCare is a native Android application that helps patients document and communicate post-surgical wound recovery through voice, text, photographs, and caregiver-assisted input. It connects wound observations, symptoms, prescribed care activities, medical-condition context, and exposure events into a structured recovery record that supports patient-clinician communication.

**VoxCare does not independently diagnose wounds or infections, does not prescribe or modify treatment, and is not a replacement for emergency or in-person medical care.**

---

## Table of Contents

1. [Problem Statement](#1-problem-statement)
2. [Our Solution](#2-our-solution)
3. [What Is Currently Implemented?](#3-what-is-currently-implemented)
4. [System Architecture](#4-system-architecture)
5. [Detailed Module Explanation](#5-detailed-module-explanation)
6. [Patient Workflow](#6-patient-workflow)
7. [Technology Stack](#7-technology-stack)
8. [Future Development Roadmap](#8-future-development-roadmap)
9. [Safety, Privacy and Limitations](#9-safety-privacy-and-limitations)
10. [Differentiation](#10-differentiation)
11. [Installation and Running Instructions](#11-installation-and-running-instructions)
12. [Project Status Summary](#12-project-status-summary)

---

## 1. Problem Statement

Patients discharged after surgery or wound procedures often face a difficult recovery at home:

- Dense English paper instructions are hard to read, translate, or act on — especially for older adults and family caregivers.
- Language and literacy barriers prevent patients from understanding or following care steps.
- Documenting wound changes between hospital visits is difficult without structured tools.
- Clinicians have limited visibility into what actually happens at home between appointments.
- Symptom and care activity records are incomplete or informal.
- Dressing-related incidents and environmental exposures (wet dressings, contact with soil or water, reuse of materials) go undocumented.
- Patients struggle to communicate recovery barriers, concerns, or observed changes to their healthcare team.
- Verbal clinician tips captured by patients can be confused with verified prescriptions.
- When clinicians update or revoke care plans, paper handouts become dangerously outdated.

---

## 2. Our Solution

VoxCare addresses these gaps through seven connected modules:

| Module | Purpose | Status |
|---|---|---|
| **VoxCare Guide** | Voice/text navigation, multilingual interaction, step-by-step guidance | Partially implemented |
| **Recovery Capture** | Wound photographs, symptom check-ins, care activity tracking | Partially implemented |
| **Wound Exposure & Care Event Log** | Structured logging of dressing incidents and exposures | Planned |
| **Care Ledger** | Source-aware, provenance-tracked recovery records | Partially implemented |
| **Recovery Intelligence** | Rule-based review flags for clinicians | Partially implemented |
| **Disease-Aware Recovery Context** | Medical condition context (diabetes, sickle cell, etc.) | Partially implemented |
| **Clinician Dashboard** | Patient timeline, notes, plan management, prescriptions | Partially implemented |

---

## 3. What Is Currently Implemented?

The following table is based on direct inspection of the source code. A feature is marked implemented only when the full path from UI to data persistence is present and functional.

### Frontend and User Interface

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Home Dashboard | Summary of care plan, reminders, conditions, offline status, config health | ✅ Implemented | `ui/screens/HomeDashboardScreen.kt` | — |
| Care Plan Screen | View clinician-approved steps, mark complete, TTS playback per step | ✅ Implemented | `ui/screens/CarePlanScreen.kt` | — |
| Voice Notes Screen | Record, structure, categorise, save, and edit voice notes | ✅ Implemented | `ui/screens/VoiceNotesScreen.kt` | — |
| Voice Assistant Screen | Grounded Q&A against care plan via Gemini, escalation detection | ✅ Implemented | `ui/screens/VoiceAssistantScreen.kt` | Requires live Firebase + network |
| Care Journal Screen | Text + voice + photo journal entries, caregiver sharing toggle | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Reminders Screen | Add, edit, toggle, acknowledge, delete care and medication reminders | ✅ Implemented | `ui/screens/RemindersScreen.kt` | — |
| Profile Screen | Patient profile, conditions, caregiver info, demo data controls | ✅ Implemented | `ui/screens/ProfileScreen.kt` | — |
| Settings Screen | Theme, language, voice, accessibility, notifications, data deletion | ✅ Implemented | `ui/screens/SettingsScreen.kt` | — |
| Clinician Portal Screen | Clinician profile, care plan authoring, patient linking, prescription | ✅ Implemented | `ui/screens/ClinicianPortalScreen.kt` | Requires linked clinician account |
| Plan Sharing & Caregiver Screen | QR token sharing, caregiver links, clinician invite management | ✅ Implemented | `ui/screens/PlanSharingAndCaregiverScreen.kt` | — |
| Recovery Timeline Screen | Chronological view of steps, journal, reminders, medications, versions | ✅ Implemented | `ui/screens/RecoveryTimelineScreen.kt` | — |
| Nearby Care Screen | Location-based or manual search, opens Google Maps intent | ✅ Implemented | `ui/screens/NearbyCareScreen.kt` | — |
| Onboarding Screen | Name, age, procedure, language, caregiver, consent, conditions | ✅ Implemented | `ui/screens/OnboardingScreen.kt` | — |
| Integration Status Screen | Live config health report for voice, Firebase, offline, sample data | ✅ Implemented | `ui/screens/IntegrationStatusScreen.kt` | — |
| Adaptive Navigation | Bottom nav bar (phones) + Navigation Rail (tablets ≥600dp) | ✅ Implemented | `MainActivity.kt` | — |
| Reduce Animations | Skips slide transitions when enabled | ✅ Implemented | `MainActivity.kt` | — |
| High Contrast Mode | Semantic colour tokens applied across all screens | ✅ Implemented | `ui/theme/` | — |
| Large Text Mode | Profile-driven text scaling | ✅ Implemented | `ui/theme/` | — |
| Emergency Help Sheet | One-tap caregiver/clinician/emergency dial sheet | ✅ Implemented | `ui/components/VoxComponents.kt` | — |
| Wound Exposure & Care Event Log | Structured dressing incident and exposure logging | ❌ Not implemented | — | Full feature to be built |
| Guided Photography with Quality Checks | Blur, lighting, framing checks before saving | ❌ Not implemented | Photo picker only (`CareJournalScreen.kt`) | CameraX + quality pipeline needed |

### Authentication and Data

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Google Sign-In | `CredentialManager` + `FirebaseAuth`, Google provider only | ✅ Implemented | `auth/AuthScreen.kt`, `auth/AuthHelpers.kt` | Requires provisioned `google-services.json` |
| Firestore persistence | All models read/written via snapshot listeners | ✅ Implemented | `data/firebase/VoxRepository.kt` | Requires named Firestore DB |
| Zero-trust Firestore rules | 970-line field-level security rules, clinician link enforcement | ✅ Implemented | `firestore.rules` | Deployed separately via Firebase CLI |
| Firebase App Check | Debug provider (debug builds), reCAPTCHA (release) | ✅ Implemented | `data/firebase/AppCheckInit.kt` | Release key needed for production |
| Offline care plan cache | `SharedPreferences`-backed snapshot with FRESH / >24h / >72h staleness | ✅ Implemented | `data/local/OfflineCarePlanCache.kt` | — |
| Offline note retry queue | Deterministic IDs prevent duplicate syncs on reconnect | ✅ Implemented | `data/local/OfflineNoteRetryQueue.kt` | — |
| Patient conditions storage | JSON-serialised `conditionsJson` field in `PatientProfile` | ✅ Implemented | `data/model/VoxModels.kt` | — |
| Caregiver QR sharing | ZXing QR token, expiring, zero-PHI snapshot | ✅ Implemented | `ui/screens/PlanSharingAndCaregiverScreen.kt` | — |
| Access audit log | Clinician and patient actions written to `accessLogs` subcollection | ✅ Implemented | `data/firebase/VoxRepository.kt` | — |
| Image storage | Photo URI stored in journal entry; uses Android Photo Picker only | ⚠️ Partial | `ui/screens/CareJournalScreen.kt` | No Firebase Storage upload; URI is local only |
| Room / DataStore | Commented out in `build.gradle.kts` | ❌ Not implemented | `app/build.gradle.kts` (commented) | Would replace SharedPreferences stores |

### AI and Language

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Grounded AI Q&A | `gemini-3.8-flash` answers strictly from saved care plan evidence | ✅ Implemented | `data/ai/VoxAiRepository.kt` | Requires live Firebase AI Logic |
| Voice note structuring | `gemini-3.8-flash` JSON Schema mode extracts structured fields from transcript | ✅ Implemented | `data/ai/VoxAiRepository.kt` | Requires live Firebase AI Logic |
| Deterministic offline fallback | Keyword-based structuring when AI is unavailable | ✅ Implemented | `data/ai/VoxAiRepository.kt` (`buildFallbackStructuredNote`) | — |
| Red-flag escalation detection | Clause-level negation-aware symptom detection, 23-language keyword list | ✅ Implemented | `data/ai/VoxAiRepository.kt` (`containsConcerningSymptoms`) | — |
| Revoked plan guard | Blocks AI queries and TTS when plan status is REVOKED | ✅ Implemented | `data/ai/VoxAiRepository.kt` | — |
| Clinical response validator | Rejects AI responses not grounded in a single evidence item | ✅ Implemented | `data/ai/ClinicalResponseValidator.kt` | — |
| Cross-lingual retrieval | Concept synonym map for dressing, hygiene, medication, etc. | ✅ Implemented | `data/ai/VoxAiRepository.kt` | — |
| Android SpeechRecognizer (ASR) | On-device live microphone ASR, pause/resume, duration timer | ✅ Implemented | `voice/VoxVoiceManager.kt` | Depends on device OEM speech service |
| Android TextToSpeech | Segmented TTS (360-char), per-language availability check, fallback | ✅ Implemented | `voice/VoxVoiceManager.kt` | Depends on device voice packs |
| Speech post-processing | Phonetic repair, dosage normalisation, filler removal, n-best conflict detection | ✅ Implemented | `voice/VoxSpeechPostProcessor.kt` | — |
| Language detection | Script-based and keyword-based detection for 23 languages + Kanglish/Hinglish | ✅ Implemented | `voice/VoxLanguageDetector.kt` | — |
| Speaker diarization | Pause-segment-based turn segmentation | ✅ Implemented | `voice/VoxSpeakerDiarization.kt` | Heuristic only; no acoustic model |
| Full UI localisation | English, Hindi, Kannada static strings | ✅ Implemented | `i18n/VoxStrings.kt` | 20 other languages: AI/voice only, English menus |
| 13 Noto Sans font families | Bundled for all 22 scheduled Indian language scripts | ✅ Implemented | `res/font/` | — |
| Remote ASR (IndicConformer, Indic-Transcribe-Core) | FastAPI backend stubs, provider classes, health probe | ⚠️ Partial | `voice/VoxAsrProviders.kt`, `backend/asr_service.py` | Model weights not bundled; backend not deployed |
| Remote TTS (Maya 2) | FastAPI backend stub, WAV playback, fallback to Android TTS | ⚠️ Partial | `voice/VoxTtsProviders.kt`, `backend/tts_service.py` | Model weights not bundled; backend not deployed |
| Wispr Flow partner ASR | Stub with honest "unprovisioned" status | ⚠️ Stub only | `voice/VoxVoiceManager.kt` (`WisprFlowIntegrationStatus`) | Partner credentials required |

### Wound Monitoring

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Photo attachment in journal | Android Photo Picker (`PickVisualMedia`), URI stored in journal entry | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Photo display in journal | `AsyncImage` (Coil) renders stored URI in journal card | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Wound photo history | Journal entries with photos form an informal timeline | ⚠️ Partial | `ui/screens/RecoveryTimelineScreen.kt` | No dedicated wound photo gallery or alignment |
| Image quality checks | Not implemented | ❌ Not implemented | — | Blur, lighting, framing pipeline needed |
| CameraX direct capture | Commented out in `build.gradle.kts` | ❌ Not implemented | `app/build.gradle.kts` (commented) | CameraX dependencies commented out |
| Computer vision / wound analysis | Not implemented | ❌ Not implemented | — | Research phase only |

### Recovery Tracking

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Care step completion tracking | Toggle completed, timestamp, persist to Firestore | ✅ Implemented | `ui/screens/CarePlanScreen.kt`, `VoxRepository.kt` | — |
| Medication reminders (verified only) | Only `CLINICIAN_VERIFIED` non-revoked prescriptions can schedule alarms | ✅ Implemented | `notifications/CareReminderScheduler.kt` | — |
| Care reminders (step + appointment) | Add, edit, toggle, acknowledge missed, delete | ✅ Implemented | `ui/screens/RemindersScreen.kt` | — |
| Journal symptom check-ins | Free-text symptoms field, concerning flag, voice dictation | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Recovery timeline view | Chronological merged view of steps, journal, reminders, notes, versions | ✅ Implemented | `ui/screens/RecoveryTimelineScreen.kt` | — |
| Patient conditions profile | Multi-condition JSON list, clinician-verified flag per condition | ✅ Implemented | `data/model/VoxModels.kt`, `ui/screens/ProfileScreen.kt` | — |
| Wound Exposure & Care Event Log | Structured dressing incident logging | ❌ Not implemented | — | Full feature to be built |

### Clinical Support

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Clinician care plan authoring | Title, version, steps, warning signs, expiry, status | ✅ Implemented | `ui/screens/ClinicianPortalScreen.kt` | — |
| Care plan versioning | New version marks old as SUPERSEDED, stored in `carePlanVersions` | ✅ Implemented | `data/firebase/VoxRepository.kt` | — |
| Care plan revocation | Sets status to REVOKED, blocks AI queries and medication reminders | ✅ Implemented | `data/model/VoxModels.kt`, `VoxAiRepository.kt` | — |
| Clinician invite system | Expiring, scope-limited invites with granular permissions | ✅ Implemented | `ui/screens/PlanSharingAndCaregiverScreen.kt` | — |
| Clinician patient linking | Clinician accepts invite, gains scoped access to patient data | ✅ Implemented | `data/firebase/VoxRepository.kt`, `firestore.rules` | — |
| Doctor's advice verification | Clinician can mark patient-captured `DOCTOR_ADVICE` notes as verified | ✅ Implemented | `ui/screens/ClinicianPortalScreen.kt` | — |
| Medication prescription | Clinician prescribes `CLINICIAN_VERIFIED` medications with dosage/frequency | ✅ Implemented | `ui/screens/ClinicianPortalScreen.kt` | — |
| Linked patient data view | Clinician views linked patient's notes, journal, plan, medications | ✅ Implemented | `ui/screens/ClinicianPortalScreen.kt` | — |
| Recovery Intelligence (rule-based flags) | Red-flag symptom detection, escalation banner, one-tap dial | ⚠️ Partial | `data/ai/VoxAiRepository.kt` | No structured clinician-facing summary; detection is patient-side only |
| Structured recovery summary for clinician | Consolidated source-attributed report | ❌ Not implemented | — | Planned |
| Disease-aware review rules | Validated condition-specific review rules | ❌ Not implemented | — | Planned; conditions stored but no rule engine |

---

## 4. System Architecture

VoxCare uses MVVM + Repository architecture on Android, backed by Firebase cloud services. The optional FastAPI backend for remote speech models is implemented but not deployed.

```mermaid
flowchart TB
    subgraph Android["Android App (com.aistudio.applet.akqjns)"]
        UI["Jetpack Compose UI\n15 Screens · Material 3\nBottom Nav + Nav Rail"]
        VM["VoxCareViewModel\nStateFlow · Unidirectional Actions"]
        Voice["Voice Pipeline\nAndroid SpeechRecognizer + TextToSpeech\nVoxSpeechPostProcessor · VoxLanguageDetector\nVoxSpeakerDiarization"]
        AI["VoxAiRepository\nGrounded Q&A · Note Structuring\nRed-Flag Detection · Clinical Validator"]
        Repo["VoxRepository\nFirestore Snapshot Listeners\nClinical Writes · Audit Logs"]
        Local["Local Storage\nOfflineCarePlanCache · OfflineNoteRetryQueue\nVoxPreferences · CareReminderScheduler"]
        Maps["NearbyCareService\nCoarse Location + Google Maps Intent"]
        Auth["Google Sign-In\nCredentialManager + FirebaseAuth"]
    end

    subgraph Firebase["Firebase Cloud"]
        FAuth["Firebase Auth\nGoogle Provider Only"]
        FAppCheck["Firebase App Check\nDebug / reCAPTCHA"]
        FS["Cloud Firestore\nNamed DB · Zero-Trust Rules"]
        Gemini["Firebase AI Logic\ngemini-3.8-flash"]
    end

    subgraph Backend["Optional FastAPI Backend — NOT DEPLOYED"]
        API["FastAPI + Uvicorn\nFirebase ID Token + App Check + Rate Limit"]
        ASR["IndicConformer 600M\nIndic-Transcribe-Core\nWeights not bundled"]
        TTS["Maya 2 Native TTS\nWeights not bundled"]
    end

    UI --> VM
    VM --> Voice
    VM --> AI
    VM --> Repo
    VM --> Local
    VM --> Maps
    VM --> Auth
    Auth --> FAuth
    AI --> FAppCheck
    AI --> Gemini
    Repo --> FAppCheck
    Repo --> FS
    Voice -. "Disabled unless HTTPS backend URL configured" .-> API
    API --> ASR
    API --> TTS
```

**Key architectural decisions verified in code:**

- All Firestore writes go through `VoxRepository.kt` with server-side validation in `firestore.rules`.
- `VoxAiRepository.kt` never calls Gemini unless the care plan is `APPROVED`, `clinicianVerified = true`, not expired, and not sample data.
- Medication reminders are gated by `isSafeForScheduledReminder()` in `VoxModels.kt` — only `CLINICIAN_VERIFIED`, non-revoked prescriptions can schedule alarms.
- Photo URIs are stored locally via Android Photo Picker; there is no Firebase Storage upload path in the current codebase.
- Room and DataStore are commented out; local persistence uses `SharedPreferences` JSON stores.
- CameraX dependencies are commented out; the app uses `PickVisualMedia` only.

---

## 5. Detailed Module Explanation

### 1. VoxCare Guide

The VoxCare Guide provides accessible navigation and interaction across the app. It is implemented through:

- **Android SpeechRecognizer** for live microphone input with pause/resume support (`VoxVoiceManager.kt`).
- **Android TextToSpeech** for spoken responses, with segmented queuing to prevent utterance drops on long text (`VoxTtsProviders.kt`).
- **VoxSpeechPostProcessor** for deterministic wound-care term repair, dosage normalisation, filler removal, and n-best conflict flagging — runs in under 10 ms with no ML weights.
- **VoxLanguageDetector** for script-based and keyword-based language identification across 23 languages plus Kanglish and Hinglish.
- Full static UI localisation in English, Hindi, and Kannada. The remaining 20 scheduled Indian languages receive AI Q&A, voice note structuring, translation, and bundled Noto Sans script fonts, with English menus as fallback.
- Gentle speech pace (0.75×–1.25×), large text, high contrast, and reduce animations settings.

**Current status:** Voice input, TTS output, post-processing, and language detection are fully implemented. Screen-reader (TalkBack) audit, captions, and haptic feedback are not yet implemented.

### 2. Recovery Capture

Recovery Capture allows patients to document their wound recovery through multiple input modes:

- **Care Journal** (`CareJournalScreen.kt`): Text entries with activity type, notes, symptoms, optional photo (Android Photo Picker), and caregiver sharing toggle. Voice dictation is available inside the journal editor.
- **Care Plan Steps** (`CarePlanScreen.kt`): Clinician-authored steps with completion tracking, TTS playback, and multilingual instructions (English, Hindi, Kannada per step).
- **Voice Notes** (`VoiceNotesScreen.kt`): Structured notes categorised as `PATIENT_NOTE`, `DOCTOR_ADVICE`, or `UNKNOWN`, with AI-powered field extraction and deterministic offline fallback.
- **Recovery Timeline** (`RecoveryTimelineScreen.kt`): Merged chronological view of steps, journal entries, reminders, voice notes, medications, and plan versions.

**What is missing:** Guided photography with image quality checks (blur, lighting, framing) is not implemented. CameraX is commented out. There is no dedicated wound photo gallery with alignment or longitudinal comparison.

### 3. Wound Exposure & Care Event Log

This module is **planned and not yet implemented**.

It would allow patients and caregivers to report structured exposure events such as:
- Wet, soaked, dirty, loose, or displaced dressings.
- Contact with water, soil, dust, or other substances.
- Possible direct wound contact.
- Hand hygiene and dressing-handling concerns.
- Reuse of dressing materials.
- Unprescribed powders, oils, or antiseptics applied to the wound area.
- Friction, pressure, or excess moisture.

Each event would capture: what happened, when it happened, whether the wound itself or only the dressing was affected, type and duration of exposure, symptoms noticed afterwards, patient or caregiver source, actions taken, optional photograph, and uncertainty where applicable.

Events would use neutral language such as "reported exposure event" and would not automatically imply infection or non-adherence.

### 4. Care Ledger

The Care Ledger is the provenance layer of VoxCare. It is partially implemented through the existing data models and Firestore rules:

- **Source attribution** is enforced at the data model level. `VoiceNote` carries `category` (`PATIENT_NOTE`, `DOCTOR_ADVICE`, `UNKNOWN`), `speakerRole`, `clinicianVerified`, and `verifiedByClinicianUid`. `MedicationInstruction` carries `verificationStatus` (`UNVERIFIED_MENTION`, `PATIENT_CONFIRMED`, `CLINICIAN_VERIFIED`).
- **Timestamps** are server-assigned via `@ServerTimestamp` on all models.
- **Uncertainty** is preserved in `uncertainTerms` on voice notes and in the `usedOfflineFallback` flag.
- **Firestore rules** enforce that patients cannot self-verify doctor's advice, and clinicians cannot escalate verification status beyond their granted scope.
- **Access audit logs** record clinician and patient actions in `accessLogs`.

**What is missing:** A structured clinician-facing Care Ledger view that surfaces source attribution, conflicting reports, and missing information in a single summary is not yet built.

### 5. Recovery Intelligence

Recovery Intelligence is partially implemented as a patient-side safety layer:

- **Red-flag symptom detection** (`containsConcerningSymptoms` in `VoxAiRepository.kt`) runs locally on every voice assistant query and voice note transcript. It uses a clause-level negation-aware keyword list covering fever, pus, spreading redness, heavy bleeding, wound opening, and severe pain across English, Kannada, Hindi, and 20 other Indian languages plus Romanised Kanglish/Hinglish.
- **Escalation banner** surfaces in `VoiceAssistantScreen.kt` with one-tap clinic dialing when red-flag terms are detected.
- **Concerning flag** is set on journal entries and voice notes when red-flag terms are present.

**What is missing:** A clinician-facing structured summary that highlights symptoms requiring review, care barriers, missing information, conflicting reports, and exposure events under approved protocols is not yet built. Disease-aware review rules are not yet implemented.

### 6. Disease-Aware Recovery Context

Patient conditions are stored and displayed but not yet used in rule-based review:

- `PatientProfile.conditionsJson` stores a JSON list of `PatientCondition` objects with name, description, clinician reference, active flag, and `clinicianVerified` flag.
- `ConditionPresets` provides common conditions including diabetes, hypertension, and post-operative recovery.
- The demo seed data (`DemoSeedData`) includes Type 2 Diabetes and Hypertension as sample conditions.
- Conditions are displayed on the Home Dashboard and Profile screen.
- The `clinicianVerified` flag on each condition is always `false` for patient-entered conditions until a clinician explicitly verifies it.

**What is missing:** Condition-specific review rules (e.g. heightened wound-healing concern for diabetes) are not implemented. There is no consent-based collection flow for sensitive conditions beyond the existing `consentHealthData` flag.

### 7. Computer Vision

**Current implementation:** The app uses the Android Photo Picker (`PickVisualMedia`) to attach images to journal entries. Images are displayed using Coil (`AsyncImage`). The URI is stored in the `JournalEntry.photoUri` field in Firestore. There are no image quality checks, no wound detection, and no computer vision pipeline.

**CameraX** dependencies are commented out in `app/build.gradle.kts`.

**Planned (research phase):**
- Image blur, lighting, and framing checks before saving.
- Wound region detection and segmentation.
- Scale-assisted area measurement using a reference object.
- Image alignment for longitudinal comparison.
- Clinician-reviewed visual indicators.

VoxCare will not claim automatic infection diagnosis, wound-depth estimation, or healing-time prediction.

### 8. Clinician Dashboard

The Clinician Dashboard is partially implemented inside `ClinicianPortalScreen.kt`:

- Clinicians can register a profile (name, credentials, specialty, clinic, licence number).
- Clinicians accept patient invites using a code and gain scoped access.
- Linked clinicians can view patient voice notes, journal entries, care plan, and medications according to their granted permissions.
- Clinicians can author and publish versioned care plans, verify doctor's advice notes, and prescribe `CLINICIAN_VERIFIED` medications.
- All clinician writes are enforced by Firestore security rules that verify the active link, scope, and expiry.

**What is missing:** A structured recovery summary view, exposure event review, missing-information highlighting, and conflict detection are not yet built. There is no separate clinician-facing app or web portal; the clinician workflow is embedded in the same Android app.

---

## 6. Patient Workflow

| Step | Description | Current Status |
|---|---|---|
| 1 | Clinician enrols the patient and configures the recovery plan via the Clinician Portal | ✅ Implemented (in-app) |
| 2 | Patient signs in with Google and completes onboarding (name, procedure, language, caregiver, consent, conditions) | ✅ Implemented |
| 3 | VoxCare Guide helps navigate the app via voice or text | ✅ Implemented (voice + text; TalkBack not audited) |
| 4 | Patient submits wound photographs and symptom notes via Care Journal | ✅ Implemented (Photo Picker; no quality checks) |
| 5 | Patient records prescribed care activity status (step completion) | ✅ Implemented |
| 6 | Patient logs exposure and care events | ❌ Not yet implemented |
| 7 | VoxCare stores records with source, timestamp, and uncertainty | ✅ Implemented (provenance model in place) |
| 8 | Recovery Intelligence checks approved rules and surfaces escalation alerts | ⚠️ Partial (patient-side red-flag detection only) |
| 9 | Clinician reviews the recovery timeline and linked patient data | ⚠️ Partial (data visible; no structured summary) |
| 10 | Clinician decides whether action is needed | ⚠️ Partial (clinician can view and verify; no structured alert workflow) |


---

## 7. Technology Stack

| Layer | Technology | Current Usage | Planned Usage |
|---|---|---|---|
| **Language** | Kotlin 2.4.21 | All Android source | — |
| **UI Framework** | Jetpack Compose BOM 2024.09.00, Material 3 | All 15 screens | — |
| **Navigation** | Navigation Compose 2.8.9 | Full app navigation with animated transitions | — |
| **Architecture** | MVVM + Repository, StateFlow, unidirectional actions | `VoxCareViewModel.kt` | — |
| **Authentication** | Firebase Auth (Google Sign-In), Jetpack CredentialManager 1.5.0 | `auth/AuthScreen.kt` | — |
| **Database** | Cloud Firestore (named DB), zero-trust security rules | `data/firebase/VoxRepository.kt`, `firestore.rules` | — |
| **Local Storage** | SharedPreferences JSON stores | `OfflineCarePlanCache`, `OfflineNoteRetryQueue`, `VoxPreferences` | Room / DataStore (commented out) |
| **AI / LLM** | `gemini-3.8-flash` via Firebase AI Logic + App Check | Grounded Q&A, voice note structuring | — |
| **Speech Recognition** | Android `SpeechRecognizer` (on-device) | Live microphone ASR | Optional: IndicConformer 600M, Indic-Transcribe-Core (FastAPI, not deployed) |
| **Text-to-Speech** | Android `TextToSpeech` (on-device) | Segmented TTS playback | Optional: Maya 2 Native TTS (FastAPI, not deployed) |
| **NLP / Post-processing** | Deterministic Kotlin rules | `VoxSpeechPostProcessor`, `VoxLanguageDetector`, `VoxSpeakerDiarization` | — |
| **Image Loading** | Coil 2.7.0 | Journal photo display | — |
| **Camera / Photo** | Android Photo Picker (`PickVisualMedia`) | Journal photo attachment | CameraX (commented out) for guided capture |
| **QR Codes** | ZXing Core 3.5.3 | Caregiver QR token generation | — |
| **Location** | Google Play Services Location 21.3.0 | Coarse location for Nearby Care | — |
| **Maps** | Google Maps via `geo:` / HTTPS intent | External Maps launch | Maps SDK (commented out) |
| **Networking** | OkHttp 4.10.0, Retrofit 2.12.0 | Remote backend health probe | Remote ASR/TTS calls |
| **Serialisation** | Moshi 1.15.2 (KSP codegen) | API models | — |
| **Notifications** | Android `AlarmManager` + `BroadcastReceiver` | Care and medication reminders | — |
| **Fonts** | Inter + 13 Noto Sans families | All 22 Indian language scripts | — |
| **Build** | AGP 9.1.1, Gradle 9.x, KSP 2.3.5, Java 11 bytecode | `app/build.gradle.kts` | — |
| **Testing (Android)** | JUnit 4.13.2, Robolectric 4.16.1, Compose UI Test | 14 test classes, 81 tests passing | — |
| **Optional Backend** | Python 3.11+, FastAPI ≥0.115.0, Uvicorn ≥0.30.0, Pydantic ≥2.7.0 | `backend/main.py` — routes implemented, not deployed | GPU + HF_TOKEN required for inference |
| **Browser Demo** | HTML/CSS/JS static frontend served by FastAPI | `backend/frontend/` — fictional demo, no real Firebase | — |
| **Containerisation** | Docker + Docker Compose | Browser demo only | — |
| **Firebase App Check** | Debug provider (debug), reCAPTCHA (release) | `data/firebase/AppCheckInit.kt` | — |
| **Firestore Rules** | 970-line zero-trust rules | Deployed via Firebase CLI | — |

---

## 8. Future Development Roadmap

### Phase 1 — Stabilise Existing Application
- [ ] Validate full authentication flow on physical device with provisioned `google-services.json`
- [ ] Confirm all Firestore reads and writes persist correctly end-to-end
- [ ] Verify offline cache staleness warnings display correctly
- [ ] Improve error handling and user-facing error messages throughout
- [ ] Add missing input validation on onboarding and profile forms
- [ ] Expand unit test coverage for repository and ViewModel layers
- [ ] Audit and fix any navigation back-stack edge cases

### Phase 2 — Recovery Capture
- [ ] Patient recovery episode model (procedure date, expected duration, wound site)
- [ ] Guided photography flow using CameraX
- [ ] Image quality checks: blur detection, lighting check, framing guidance
- [ ] Dedicated wound photo gallery with date-ordered history
- [ ] Structured symptom check-in form (pain scale, temperature, visual changes)
- [ ] Care plan activity tracking with barrier reporting ("I could not complete this step because…")
- [ ] Recovery timeline improvements: filter by type, export summary

### Phase 3 — Wound Exposure & Care Event Log
- [ ] Event category definitions (dressing condition, water/soil contact, hand hygiene, unprescribed substances, friction/pressure)
- [ ] Structured event entry form: what, when, wound vs dressing only, duration, symptoms after
- [ ] Patient and caregiver source attribution per event
- [ ] Uncertainty field ("I am not sure if the wound was directly affected")
- [ ] Optional photo attachment per event
- [ ] Timestamp and edit history
- [ ] Neutral language throughout ("reported exposure event", not "contamination")
- [ ] Event list view with filter and search

### Phase 4 — Care Ledger and Recovery Intelligence
- [ ] Clinician-facing Care Ledger view with source attribution per record
- [ ] Evidence classification: patient-reported, caregiver-reported, clinician-observed, image-supported, unknown
- [ ] Conflict detection: flag records where patient and caregiver reports differ
- [ ] Missing information detection: flag expected check-ins that were not submitted
- [ ] Clinician-approved deterministic review rules (not AI diagnosis)
- [ ] Structured recovery summary linking symptoms, exposures, care activities, and conditions
- [ ] Source-linked summary export for clinic visits

### Phase 5 — Disease-Aware Recovery Context
- [ ] Consent-based medical condition collection flow
- [ ] Clinician-configured condition verification
- [ ] Condition-specific review rule definitions (e.g. diabetes: heightened wound-healing concern)
- [ ] Condition context displayed in clinician summary
- [ ] Support for: Diabetes, Sickle Cell Disease, Thalassemia, Peripheral Arterial Disease, Chronic Kidney Disease
- [ ] Conditions are clinical context indicators only — not automatic diagnoses or healing predictions

### Phase 6 — Accessibility and Multilingual Support
- [ ] TalkBack / screen-reader audit and fixes
- [ ] Captions for TTS output
- [ ] Haptic feedback for key interactions
- [ ] Visual choice interfaces (icon-based symptom selection) for low-literacy users
- [ ] Caregiver-assisted input mode
- [ ] Tested speech recognition accuracy for Hindi, Kannada, and other Indian languages on real devices
- [ ] Evaluate and integrate optional remote ASR (IndicConformer, Indic-Transcribe-Core) when deployed
- [ ] Evaluate Maya 2 TTS for Indian language voice quality when deployed
- [ ] RTL layout support for Kashmiri, Sindhi, Urdu

### Phase 7 — Computer Vision Research
- [ ] Wound region detection and segmentation (research prototype)
- [ ] Image alignment for longitudinal comparison
- [ ] Scale-assisted area measurement using a reference object in frame
- [ ] Clinician correction and annotation workflow
- [ ] Validation on diverse wound types, skin tones, and lighting conditions
- [ ] Ethics and clinical review before any clinical use
- [ ] No automatic infection diagnosis, wound-depth estimation, or healing-time prediction

### Phase 8 — Clinician Dashboard
- [ ] Dedicated clinician view with patient list
- [ ] Structured recovery timeline per patient
- [ ] Exposure event review panel
- [ ] Missing information and conflict highlights
- [ ] Structured recovery summary with source attribution
- [ ] Secure sharing and export
- [ ] Clinician notification for flagged events
- [ ] Consider separate clinician-facing interface (web or separate app)

### Phase 9 — Validation and Pilot
- [ ] Clinician review of care plan templates and review rules
- [ ] Accessibility testing with representative users
- [ ] Language evaluation with native speakers of Hindi, Kannada, and other target languages
- [ ] Security and penetration testing
- [ ] Regulatory assessment (relevant jurisdiction)
- [ ] Clinician vignette study (shadow mode, no patient data)
- [ ] Supervised pilot after relevant approvals
- [ ] Outcome measurement framework

---

## 9. Safety, Privacy and Limitations

### Clinical Safety

- VoxCare is **not an emergency service**. In a medical emergency, patients must contact emergency services immediately.
- VoxCare **does not diagnose** wounds, infections, or any medical condition.
- VoxCare **does not prescribe or modify treatment**. Only clinician-verified prescriptions can schedule medication reminders.
- **Photographs alone cannot establish infection** or wound severity. Images are stored for personal and clinician reference only.
- **Exposure does not automatically mean infection.** Exposure events are documented neutrally as reported observations.
- **Missing check-ins do not mean non-adherence.** The absence of a record is treated as missing information, not a confirmed failure.
- Clinical review rules require professional validation before use in any clinical setting.
- The AI assistant answers strictly from the saved clinician-approved care plan. It returns an explicit fallback when the answer is not in the plan.

### Privacy

- `google-services.json` is excluded from the repository via `.gitignore`.
- Audio recordings are stored only in app-private `filesDir/consented_note_audio/` and only when `audioRetainedWithConsent = true`.
- Lockscreen notifications default to `VISIBILITY_PRIVATE`.
- Caregiver QR tokens are zero-PHI snapshots with expiry and revocation.
- Clinician access is scope-limited, expiring, and revocable by the patient.

### Planned (not yet implemented)

- End-to-end encryption for sensitive fields.
- Role-based access control beyond the current patient/clinician model.
- Formal audit log review interface.
- Data minimisation and retention policies.
- Regulatory assessment for relevant jurisdictions.

---

## 10. Differentiation

VoxCare brings together a set of capabilities that individually exist in other tools but are not combined in a single accessible, multilingual, wound-recovery-focused application:

- **Accessibility-first interaction** — voice, text, visual choices, and caregiver-assisted input.
- **Multimodal patient updates** — voice notes, journal entries, photographs, and structured check-ins.
- **Wound photography** — photo timeline linked to recovery records.
- **Symptom tracking** — structured, timestamped, source-attributed.
- **Care plan records** — clinician-authored, versioned, revocable, with step-level completion tracking.
- **Exposure and care event tracking** — structured documentation of dressing incidents and environmental exposures (planned).
- **Disease-aware context** — relevant medical conditions as clinical context, not automatic predictions.
- **Source-aware documentation** — every record carries its source (patient, caregiver, clinician), verification status, and uncertainty.
- **Clinician-oriented recovery summaries** — structured information for the next clinical encounter.

The central question VoxCare is designed to answer:

> **"What happened to the patient and their wound between hospital visits, and what information needs clinician review?"**

VoxCare does not claim global novelty for any individual feature. The proposed differentiation is the integrated workflow connecting all of these capabilities in a single accessible, multilingual application designed for post-surgical wound recovery in the Indian context.

---

## 11. Installation and Running Instructions

### Prerequisites

- **JDK 17+** and **Android SDK** (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **Android Studio Meerkat / Ladybug+** or **Gradle 9.x** CLI
- **Docker Desktop** (for the browser demo only)
- **Firebase CLI + Node.js 20+** (optional, for Firestore rules emulator tests)
- **Python 3.11+** (optional, for backend tests)

### Clone the Repository

```bash
git clone <your-github-repo-url>
cd VoxCare
```

### Android Application

> The app compiles and all 81 local unit tests pass without `google-services.json` because `gradle.properties` sets `googleServices.missing.passthrough=true` and `build.gradle.kts` sets `MissingGoogleServicesStrategy.WARN`.

**Build debug APK:**

```bash
# Linux / macOS
./gradlew :app:assembleDebug

# Windows
.\gradlew.bat :app:assembleDebug
```

**Run local unit tests (JVM + Robolectric, no device required):**

```bash
./gradlew :app:testDebugUnitTest
```

**Install on connected device:**

```bash
./gradlew :app:installDebug
```

### Firebase Configuration (required for live features)

1. Create a project in [Firebase Console](https://console.firebase.google.com/) and register an Android app with package name `com.aistudio.applet.akqjns` and your debug/release SHA-1 and SHA-256 fingerprints.
2. Download `google-services.json` to `app/google-services.json` (stays gitignored).
3. Enable **Authentication → Google** sign-in provider.
4. Provision a named **Cloud Firestore** database and update `R.string.firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml` and `"database"` in `firebase.json`.
5. Deploy Firestore security rules:
   ```bash
   firebase deploy --only firestore:rules
   ```
6. Enable **Firebase AI Logic** (`gemini-3.8-flash`) and **Firebase App Check**.

Full step-by-step instructions are in [`docs/GITHUB_SETUP.md`](docs/GITHUB_SETUP.md).

### Browser Demo (Docker)

The browser demo is a clearly identified fictional prototype. It does not require Firebase, Gemini, or any API credentials.

```bash
docker compose up --build
```

Open `http://localhost:8000` in a browser.

### Optional FastAPI Backend

The Android app uses on-device Android speech by default and **does not require** the backend.

```bash
# Set up isolated test environment and run backend tests
chmod +x backend/setup_test_env.sh
./backend/setup_test_env.sh

# Run local FastAPI server (GPU + HF_TOKEN required for inference)
cd backend
uvicorn main:app --host 0.0.0.0 --port 8000
```

Without GPU model weights and `HF_TOKEN`, the ASR and TTS endpoints return `HTTP 503` and the Android app falls back to on-device speech automatically.

### Release Signing

```bash
export KEYSTORE_PATH="$HOME/.android-keystores/voxcare-upload.jks"
export STORE_PASSWORD="<store-password>"
export KEY_PASSWORD="<key-password>"
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease
```

### Environment Variables

Copy `.env.example` to `.env` if overriding defaults locally. Never commit `.env`.

- `MAPS_API_KEY` — defaults to `YOUR_GOOGLE_MAPS_API_KEY`. Nearby Care works without it via external Google Maps intents.
- Do not add `GEMINI_API_KEY` — the Android app calls Gemini through Firebase AI Logic + App Check, not a direct API key.

---

## 12. Project Status Summary

| Area | Status |
|---|---|
| Android app compiles | ✅ Verified passing (AGP 9.1.1 / Kotlin 2.4.21) |
| Local unit + Robolectric tests | ✅ 81 / 81 passing |
| Python backend route tests | ✅ 9 / 9 passing |
| Firestore security rules | ✅ 970 lines deployed (emulator tests documented in Phase 10/11 docs) |
| Google Sign-In + Firebase Auth | ✅ Implemented — requires provisioned `google-services.json` |
| Cloud Firestore persistence | ✅ Implemented — requires named DB and deployed rules |
| Firebase AI Logic (Gemini) | ✅ Configured — requires live Firebase + network on physical device |
| On-device ASR + TTS | ✅ Implemented — depends on device OEM speech service and voice packs |
| Care plan authoring and versioning | ✅ Implemented |
| Voice notes with AI structuring | ✅ Implemented |
| Care journal with photo attachment | ✅ Implemented (Photo Picker; no quality checks) |
| Reminders and medication safety gate | ✅ Implemented |
| Clinician portal and patient linking | ✅ Implemented |
| Offline cache and retry queue | ✅ Implemented |
| Caregiver QR sharing | ✅ Implemented |
| Recovery timeline | ✅ Implemented |
| Nearby care (Maps intent) | ✅ Implemented |
| Accessibility settings | ✅ Implemented (TalkBack audit not done) |
| 23-language support | ⚠️ Full UI in English/Hindi/Kannada; AI + voice for all 23 |
| Remote ASR/TTS backend | ⚠️ Implemented but not deployed; model weights not bundled |
| Image quality checks | ❌ Not implemented |
| CameraX guided capture | ❌ Not implemented (commented out) |
| Wound Exposure & Care Event Log | ❌ Not implemented |
| Structured clinician recovery summary | ❌ Not implemented |
| Disease-aware review rules | ❌ Not implemented |
| Computer vision / wound analysis | ❌ Not implemented (research phase) |
| Clinical validation | ❌ Not performed |
| TalkBack / screen-reader audit | ❌ Not performed |
| Signed release APK / AAB | ⚠️ External keystore required |

---

> **Note on historical documents:** Earlier Phase 9–11 planning and presentation documents in `docs/` (`RELEASE_READINESS.md`, `PHASE10_VALIDATION_CHECKLIST.md`, `PHASE11_FINAL_CLOSURE.md`, `docs/presentation/`) are preserved as historical records from an earlier build (`com.aistudio.applet.owuhcs`). This README reflects the current codebase (`com.aistudio.applet.akqjns`, 81 Android tests).
