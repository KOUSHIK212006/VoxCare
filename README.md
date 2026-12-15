# VoxCare – Recovery Without Communication Barriers
### An early-stage prototype for accessible, disease-aware wound recovery

> **"Recovery care that adapts to every patient."**

VoxCare is an early-stage Android prototype exploring how patients might document and communicate post-surgical wound recovery through voice, text, photographs, and caregiver-assisted input. The repository contains initial app screens and selected foundations for recovery records and patient-clinician workflows; it does not yet deliver the complete product vision.

**VoxCare does not independently diagnose wounds or infections, does not prescribe or modify treatment, and is not a replacement for emergency or in-person medical care.**

## Prototype Status & Hackathon Development Scope

VoxCare is currently an **early-stage prototype**, not a complete or production-ready application. The existing implementation demonstrates the initial concept, design direction, and technical feasibility through an Android app structure and selected foundational features. The complete product vision has not been implemented; several capabilities described below remain proposals or planned development. The hackathon is the next development phase, focused on building, integrating, and validating the core functionality.

Code being present does not by itself establish that a feature has been fully integrated, tested end to end, deployed, or validated with patients or clinicians. Firebase-backed features need project-specific configuration, and device-dependent speech behavior varies by Android device and installed voice services.

### A. Existing Prototype Foundations

These are foundations represented in the repository. They are not claims of a complete or live-verified workflow:

- Initial Android application structure, Compose UI, navigation, and screens for patient and clinician concepts.
- Preliminary patient onboarding, care-plan, journal, voice-note, reminder, and clinician portal workflows.
- Authentication and data-management code using Firebase Auth and Firestore, plus Firestore rules; live operation requires correctly provisioned Firebase services and has not been verified here.
- Early voice interaction through Android speech recognition and text-to-speech APIs, with AI-assisted Q&A and note structuring code that depends on Firebase AI Logic and network configuration.
- Initial recovery journal, care-plan step tracking, reminders, and recovery timeline code.
- Foundational offline care-plan caching and a note retry queue. This is not a fully offline application.
- Prototype accessibility settings such as text size and contrast. Accessibility compliance has not been audited.

### B. Features to Be Developed During the Hackathon

The following are proposed core capabilities, not completed features:

- Complete **SEE–HEAR–TALK** accessibility experience across the main recovery workflows.
- Comprehensive recovery tracking, including structured symptoms, care barriers, and recovery context.
- Wound Exposure and Care Event Log.
- Evidence-aware Care Ledger that brings together source, uncertainty, and relevant records.
- Disease-aware recovery context and clinician-reviewed rules.
- Recovery Intelligence and structured clinician summaries.
- Improved patient–clinician communication and review workflows.
- End-to-end feature integration, testing, and validation of the prototype workflows.

### C. Future Research and Enhancements

These items are future scope and are not represented as current capabilities:

- Guided wound photography and image-quality assistance.
- Computer vision for wound-image assistance, subject to research and appropriate validation.
- Advanced accessibility capabilities beyond the current settings and interaction foundations.
- Clinical validation and expanded language support.

**Status labels used below:** “Implemented in prototype” means relevant code/UI exists, not that a complete live workflow has been verified. “Partially implemented” means only a subset or an unconnected foundation exists. “Planned for hackathon development” and “Future scope” identify work that is not implemented.

---

## Table of Contents

- [Prototype Status & Hackathon Development Scope](#prototype-status--hackathon-development-scope)
1. [Problem Statement](#1-problem-statement)
2. [Proposed Solution](#2-proposed-solution)
3. [Prototype Implementation Inventory](#3-prototype-implementation-inventory)
4. [System Architecture](#4-system-architecture)
5. [Detailed Module Explanation](#5-detailed-module-explanation)
6. [Patient Workflow](#6-patient-workflow)
7. [Technology Stack](#7-technology-stack)
8. [Hackathon Roadmap and Future Scope](#8-hackathon-roadmap-and-future-scope)
9. [Safety, Privacy and Limitations](#9-safety-privacy-and-limitations)
10. [Intended Differentiation](#10-intended-differentiation)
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

## 2. Proposed Solution

The following modules describe the intended solution. Their status reflects the current prototype rather than a claim that the full product is available:

| Module | Purpose | Status |
|---|---|---|
| **VoxCare Guide** | Voice/text navigation, multilingual interaction, step-by-step guidance | Partially implemented; complete SEE–HEAR–TALK experience planned for hackathon development |
| **Recovery Capture** | Wound photographs, symptom check-ins, care activity tracking | Partially implemented; comprehensive tracking planned for hackathon development |
| **Wound Exposure & Care Event Log** | Structured logging of dressing incidents and exposures | Planned for hackathon development |
| **Care Ledger** | Source-aware, provenance-tracked recovery records | Partially implemented; unified evidence-aware view planned for hackathon development |
| **Recovery Intelligence** | Rule-based review flags for clinicians | Partially implemented; clinician summaries planned for hackathon development |
| **Disease-Aware Recovery Context** | Medical condition context (diabetes, sickle cell, etc.) | Partially implemented; condition-aware rules planned for hackathon development |
| **Clinician Dashboard** | Patient timeline, notes, plan management, prescriptions | Partially implemented; improved summary and review workflows planned for hackathon development |

---

## 3. Prototype Implementation Inventory

The inventory below describes code and UI present in the repository; it is not an end-to-end acceptance report. A screen or service may require external configuration, a supported device, or further integration before it can be used as an end-to-end workflow.

**Status key:** ✅ **Implemented in prototype** = code/UI exists; live or end-to-end operation is not implied. ⚠️ **Partially implemented** = only part of the capability exists. For work not implemented, the table identifies whether it is **planned for hackathon development** or **future scope**.

Kotlin source locations are relative to `app/src/main/java/com/example/`; resource paths such as `res/font/` are relative to `app/src/main/`. Other paths are shown from the repository root.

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
| Wound Exposure & Care Event Log | Structured dressing incident and exposure logging | Planned for hackathon development | — | Full feature to be built |
| Guided Photography with Quality Checks | Blur, lighting, framing checks before saving | Future scope | Photo picker only (`CareJournalScreen.kt`) | CameraX + quality pipeline needed |

### Authentication and Data

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Google Sign-In | `CredentialManager` + `FirebaseAuth`, Google provider only | ✅ Implemented | `auth/AuthScreen.kt`, `auth/AuthHelpers.kt` | Requires provisioned `google-services.json` |
| Firestore persistence | Repository code for Firestore reads/writes | ✅ Implemented | `data/firebase/VoxRepository.kt` | Requires named Firestore DB and end-to-end verification |
| Firestore security rules | Rules include field and clinician-link checks | ✅ Implemented | `firestore.rules` | Deployment and emulator-test status not verified |
| Firebase App Check | Debug provider (debug builds), reCAPTCHA (release) | ✅ Implemented | `data/firebase/AppCheckInit.kt` | Release key needed for production |
| Offline care plan cache | `SharedPreferences`-backed snapshot with FRESH / >24h / >72h staleness | ✅ Implemented | `data/local/OfflineCarePlanCache.kt` | — |
| Offline note retry queue | Deterministic IDs prevent duplicate syncs on reconnect | ✅ Implemented | `data/local/OfflineNoteRetryQueue.kt` | — |
| Patient conditions storage | JSON-serialised `conditionsJson` field in `PatientProfile` | ✅ Implemented | `data/model/VoxModels.kt` | — |
| Caregiver QR sharing | ZXing QR token, expiring, zero-PHI snapshot | ✅ Implemented | `ui/screens/PlanSharingAndCaregiverScreen.kt` | — |
| Access audit log | Clinician and patient actions written to `accessLogs` subcollection | ✅ Implemented | `data/firebase/VoxRepository.kt` | — |
| Image storage | Journal records a photo URI selected with Android Photo Picker | ⚠️ Partial | `ui/screens/CareJournalScreen.kt` | Image bytes are not uploaded to Firebase Storage; the URI may only resolve on the originating device |
| Room / DataStore | Commented out in `build.gradle.kts` | Future scope (not currently used) | `app/build.gradle.kts` (commented) | Current local stores use SharedPreferences |

### AI and Language

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Grounded AI Q&A | Code uses saved care-plan evidence and response validation | ✅ Implemented | `data/ai/VoxAiRepository.kt` | Requires live Firebase AI Logic; behavior not clinically validated |
| Voice note structuring | `gemini-3.8-flash` JSON Schema mode extracts structured fields from transcript | ✅ Implemented | `data/ai/VoxAiRepository.kt` | Requires live Firebase AI Logic |
| Deterministic offline fallback | Keyword-based structuring when AI is unavailable | ✅ Implemented | `data/ai/VoxAiRepository.kt` (`buildFallbackStructuredNote`) | — |
| Red-flag escalation detection | Heuristic, keyword-based symptom flagging with multilingual terms | ✅ Implemented | `data/ai/VoxAiRepository.kt` (`containsConcerningSymptoms`) | Not a clinical screening tool; language coverage and accuracy are unvalidated |
| Revoked plan guard | Blocks AI queries and TTS when plan status is REVOKED | ✅ Implemented | `data/ai/VoxAiRepository.kt` | — |
| Clinical response validator | Rejects AI responses not grounded in a single evidence item | ✅ Implemented | `data/ai/ClinicalResponseValidator.kt` | — |
| Cross-lingual retrieval | Concept synonym map for dressing, hygiene, medication, etc. | ✅ Implemented | `data/ai/VoxAiRepository.kt` | — |
| Android SpeechRecognizer (ASR) | On-device live microphone ASR, pause/resume, duration timer | ✅ Implemented | `voice/VoxVoiceManager.kt` | Depends on device OEM speech service |
| Android TextToSpeech | Segmented TTS (360-char), per-language availability check, fallback | ✅ Implemented | `voice/VoxVoiceManager.kt` | Depends on device voice packs |
| Speech post-processing | Phonetic repair, dosage normalisation, filler removal, n-best conflict detection | ✅ Implemented | `voice/VoxSpeechPostProcessor.kt` | — |
| Language detection | Script-based and keyword-based detection for 23 languages + Kanglish/Hinglish | ✅ Implemented | `voice/VoxLanguageDetector.kt` | — |
| Speaker diarization | Pause-segment-based turn segmentation | ✅ Implemented | `voice/VoxSpeakerDiarization.kt` | Heuristic only; no acoustic model |
| UI localisation | English, Hindi, Kannada static strings | ✅ Implemented | `i18n/VoxStrings.kt` | Further localization and language testing are future scope |
| Script font assets | Inter and multiple Noto Sans font files | ✅ Implemented | `res/font/` | Font availability does not establish language or speech support |
| Remote ASR (IndicConformer, Indic-Transcribe-Core) | FastAPI backend stubs, provider classes, health probe | ⚠️ Partial | `voice/VoxAsrProviders.kt`, `backend/asr_service.py` | Model weights not bundled; backend not deployed |
| Remote TTS (Maya 2) | FastAPI backend stub, WAV playback, fallback to Android TTS | ⚠️ Partial | `voice/VoxTtsProviders.kt`, `backend/tts_service.py` | Model weights not bundled; backend not deployed |
| Wispr Flow partner ASR | Stub with honest "unprovisioned" status | ⚠️ Stub only | `voice/VoxVoiceManager.kt` (`WisprFlowIntegrationStatus`) | Partner credentials required |

### Wound Monitoring

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Photo attachment in journal | Android Photo Picker (`PickVisualMedia`), URI stored in journal entry | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Photo display in journal | `AsyncImage` (Coil) renders stored URI in journal card | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Wound photo history | Journal entries with photos form an informal timeline | ⚠️ Partial | `ui/screens/RecoveryTimelineScreen.kt` | No dedicated wound photo gallery or alignment |
| Image quality checks | Not implemented | Future scope | — | Blur, lighting, framing pipeline needs research and validation |
| CameraX direct capture | Commented out in `build.gradle.kts` | Future scope | `app/build.gradle.kts` (commented) | CameraX dependencies commented out |
| Computer vision / wound analysis | Not implemented | Future research scope | — | No computer vision pipeline exists |

### Recovery Tracking

| Feature | Description | Status | Code Location | Remaining Work |
|---|---|---|---|---|
| Care step completion tracking | Toggle completed, timestamp, persist to Firestore | ✅ Implemented | `ui/screens/CarePlanScreen.kt`, `VoxRepository.kt` | — |
| Medication reminders (verified only) | Only `CLINICIAN_VERIFIED` non-revoked prescriptions can schedule alarms | ✅ Implemented | `notifications/CareReminderScheduler.kt` | — |
| Care reminders (step + appointment) | Add, edit, toggle, acknowledge missed, delete | ✅ Implemented | `ui/screens/RemindersScreen.kt` | — |
| Journal symptom check-ins | Free-text symptoms field, concerning flag, voice dictation | ✅ Implemented | `ui/screens/CareJournalScreen.kt` | — |
| Recovery timeline view | Chronological merged view of steps, journal, reminders, notes, versions | ✅ Implemented | `ui/screens/RecoveryTimelineScreen.kt` | — |
| Patient conditions profile | Multi-condition JSON list, clinician-verified flag per condition | ✅ Implemented | `data/model/VoxModels.kt`, `ui/screens/ProfileScreen.kt` | — |
| Wound Exposure & Care Event Log | Structured dressing incident logging | Planned for hackathon development | — | Full feature to be built |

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
| Structured recovery summary for clinician | Consolidated source-attributed report | Planned for hackathon development | — | Not yet built |
| Disease-aware review rules | Condition-specific review rules | Planned for hackathon development | — | Conditions are stored but no rule engine exists |

---

## 4. System Architecture

The Android prototype follows an MVVM + Repository structure and contains integrations for Firebase cloud services. Those services require project-specific provisioning; this diagram describes code-level architecture, not a deployed system. The optional FastAPI speech backend has route/provider code but is not deployed, and its model weights are not bundled. Hackathon and future-scope components are not shown as existing parts of this architecture.

Solid arrows below represent prototype code paths; they do not establish that external services are configured or that end-to-end operation has been verified.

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
        FS["Cloud Firestore\nNamed DB · Security Rules"]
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

**Key architectural decisions represented in the prototype code:**

- All Firestore writes go through `VoxRepository.kt` with server-side validation in `firestore.rules`.
- `VoxAiRepository.kt` never calls Gemini unless the care plan is `APPROVED`, `clinicianVerified = true`, not expired, and not sample data.
- Medication reminders are gated by `isSafeForScheduledReminder()` in `VoxModels.kt` — only `CLINICIAN_VERIFIED`, non-revoked prescriptions can schedule alarms.
- The Android Photo Picker supplies a URI reference for a journal entry; the image bytes are not uploaded to Firebase Storage.
- Room and DataStore are commented out; local persistence uses `SharedPreferences` JSON stores.
- CameraX dependencies are commented out; the app uses `PickVisualMedia` only.

---

## 5. Detailed Module Explanation

### 1. VoxCare Guide

The VoxCare Guide prototype includes voice and text interaction foundations:

- **Android SpeechRecognizer** for live microphone input with pause/resume support (`VoxVoiceManager.kt`).
- **Android TextToSpeech** for spoken responses, with segmented queuing to prevent utterance drops on long text (`VoxTtsProviders.kt`).
- **VoxSpeechPostProcessor** for deterministic wound-care term repair, dosage normalisation, filler removal, and n-best conflict flagging — runs in under 10 ms with no ML weights.
- **VoxLanguageDetector** uses script-based and keyword-based heuristics; language detection and speech quality have not been validated across supported devices or languages.
- Static UI strings are present in English, Hindi, and Kannada. Font assets cover multiple scripts, but this is not equivalent to complete localization or verified voice support in those languages.
- Gentle speech pace (0.75×–1.25×), large text, high contrast, and reduce animations settings.

**Status:** Voice input, TTS output, post-processing, and language detection are **implemented in the prototype** with device/service dependencies and heuristic behavior. The complete SEE–HEAR–TALK experience, TalkBack audit, captions, and haptic feedback are **planned for hackathon development**.

### 2. Recovery Capture

Recovery Capture allows patients to document their wound recovery through multiple input modes:

- **Care Journal** (`CareJournalScreen.kt`): Text entries with activity type, notes, symptoms, optional photo (Android Photo Picker), and caregiver sharing toggle. Voice dictation is available inside the journal editor.
- **Care Plan Steps** (`CarePlanScreen.kt`): Clinician-authored steps with completion tracking, TTS playback, and multilingual instructions (English, Hindi, Kannada per step).
- **Voice Notes** (`VoiceNotesScreen.kt`): Structured notes categorised as `PATIENT_NOTE`, `DOCTOR_ADVICE`, or `UNKNOWN`, with AI-powered field extraction and deterministic offline fallback.
- **Recovery Timeline** (`RecoveryTimelineScreen.kt`): Merged chronological view of steps, journal entries, reminders, voice notes, medications, and plan versions.

**Planned/future work:** Guided photography and image-quality checks are future scope; CameraX is commented out. A dedicated wound photo gallery with alignment or longitudinal comparison is also not implemented.

### 3. Wound Exposure & Care Event Log

This module is **planned for hackathon development and not yet implemented**.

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
- Some data models use Firestore server timestamps; timestamp behavior is model-specific.
- **Uncertainty** is preserved in `uncertainTerms` on voice notes and in the `usedOfflineFallback` flag.
- **Firestore rules** enforce that patients cannot self-verify doctor's advice, and clinicians cannot escalate verification status beyond their granted scope.
- **Access audit logs** record clinician and patient actions in `accessLogs`.

**Planned for hackathon development:** A structured clinician-facing Care Ledger view that surfaces source attribution, conflicting reports, and missing information in a single summary.

### 5. Recovery Intelligence

Recovery Intelligence is partially implemented as a patient-side safety layer:

- **Heuristic symptom flagging** (`containsConcerningSymptoms` in `VoxAiRepository.kt`) runs locally on voice assistant queries and voice note transcripts. It uses keyword patterns and negation handling for selected terms. Its language coverage and accuracy have not been independently validated, and it is not a clinical screening tool.
- **Escalation banner** surfaces in `VoiceAssistantScreen.kt` with one-tap clinic dialing when red-flag terms are detected.
- **Concerning flag** is set on journal entries and voice notes when red-flag terms are present.

**Planned for hackathon development:** A clinician-facing structured summary that highlights symptoms requiring review, care barriers, missing information, conflicting reports, and exposure events under approved protocols. Disease-aware review rules do not yet exist.

### 6. Disease-Aware Recovery Context

Patient conditions are stored and displayed but not yet used in rule-based review:

- `PatientProfile.conditionsJson` stores a JSON list of `PatientCondition` objects with name, description, clinician reference, active flag, and `clinicianVerified` flag.
- `ConditionPresets` provides common conditions including diabetes, hypertension, and post-operative recovery.
- The demo seed data (`DemoSeedData`) includes Type 2 Diabetes and Hypertension as sample conditions.
- Conditions are displayed on the Home Dashboard and Profile screen.
- The `clinicianVerified` flag on each condition is always `false` for patient-entered conditions until a clinician explicitly verifies it.

**Planned for hackathon development:** Condition-specific review rules (e.g. heightened wound-healing concern for diabetes). There is no consent-based collection flow for sensitive conditions beyond the existing `consentHealthData` flag.

### 7. Computer Vision

**Implemented in prototype:** The app uses the Android Photo Picker (`PickVisualMedia`) to attach images to journal entries. Images are displayed using Coil (`AsyncImage`). A photo URI is recorded with the journal entry; the image itself is not uploaded to Firebase Storage. There are no image quality checks, wound detection, or computer vision pipeline.

**CameraX** dependencies are commented out in `app/build.gradle.kts`.

**Future scope (research phase):**
- Image blur, lighting, and framing checks before saving.
- Wound region detection and segmentation.
- Scale-assisted area measurement using a reference object.
- Image alignment for longitudinal comparison.
- Clinician-reviewed visual indicators.

VoxCare will not claim automatic infection diagnosis, wound-depth estimation, or healing-time prediction.

### 8. Clinician Dashboard

Clinician-facing foundations are **partially implemented** inside `ClinicianPortalScreen.kt`:

- Clinicians can register a profile (name, credentials, specialty, clinic, licence number).
- Clinicians accept patient invites using a code and gain scoped access.
- Linked clinicians can view patient voice notes, journal entries, care plan, and medications according to their granted permissions.
- Clinicians can author and publish versioned care plans, verify doctor's advice notes, and prescribe `CLINICIAN_VERIFIED` medications.
- All clinician writes are enforced by Firestore security rules that verify the active link, scope, and expiry.

**Planned for hackathon development:** A structured recovery summary view, exposure-event review, missing-information highlighting, and conflict detection. There is no separate clinician-facing app or web portal; the current clinician workflow is embedded in the same Android prototype.

---

## 6. Patient Workflow

| Step | Description | Prototype status |
|---|---|---|
| 1 | Clinician enrols the patient and configures the recovery plan via the Clinician Portal | Partially implemented (in-app authoring/linking foundations; live workflow requires Firebase configuration) |
| 2 | Patient signs in with Google and completes onboarding (name, procedure, language, caregiver, consent, conditions) | Implemented in prototype (Firebase sign-in requires project configuration) |
| 3 | VoxCare Guide helps navigate the app via voice or text | Partially implemented (voice + text foundations; TalkBack not audited) |
| 4 | Patient submits wound photographs and symptom notes via Care Journal | Partially implemented (Photo Picker attachment and free-text notes; no quality checks or dedicated wound tracking) |
| 5 | Patient records prescribed care activity status (step completion) | Implemented in prototype (care-plan step tracking code) |
| 6 | Patient logs exposure and care events | Planned for hackathon development |
| 7 | VoxCare stores records with source, timestamp, and uncertainty | Partially implemented (provenance fields exist for selected record types; no unified ledger) |
| 8 | Recovery Intelligence checks approved rules and surfaces escalation alerts | Partially implemented (heuristic patient-side red-flag detection only) |
| 9 | Clinician reviews the recovery timeline and linked patient data | Partially implemented (in-app data-view foundations; no structured summary) |
| 10 | Clinician decides whether action is needed | Partially implemented (clinician can view and verify selected records; no structured alert workflow) |


---

## 7. Technology Stack

| Layer | Technology | Observed prototype use / status | Planned Usage |
|---|---|---|---|
| **Language** | Kotlin 2.4.21 | All Android source | — |
| **UI Framework** | Jetpack Compose BOM 2024.09.00, Material 3 | Prototype screens | — |
| **Navigation** | Navigation Compose 2.8.9 | Full app navigation with animated transitions | — |
| **Architecture** | MVVM + Repository, StateFlow, unidirectional actions | `VoxCareViewModel.kt` | — |
| **Authentication** | Firebase Auth (Google Sign-In), Jetpack CredentialManager 1.5.0 | `auth/AuthScreen.kt` | — |
| **Database** | Cloud Firestore (named DB), Firestore security rules | Repository and rules code present; live configuration/deployment not verified | — |
| **Local Storage** | SharedPreferences JSON stores | `OfflineCarePlanCache`, `OfflineNoteRetryQueue`, `VoxPreferences` | Room / DataStore (commented out) |
| **AI / LLM** | `gemini-3.8-flash` via Firebase AI Logic + App Check | Q&A and note-structuring code; requires provisioned Firebase AI Logic and network; live use not verified | — |
| **Speech Recognition** | Android `SpeechRecognizer` (on-device) | Live microphone ASR | Optional: IndicConformer 600M, Indic-Transcribe-Core (FastAPI, not deployed) |
| **Text-to-Speech** | Android `TextToSpeech` (on-device) | Segmented TTS playback | Optional: Maya 2 Native TTS (FastAPI, not deployed) |
| **NLP / Post-processing** | Deterministic Kotlin rules | `VoxSpeechPostProcessor`, `VoxLanguageDetector`, `VoxSpeakerDiarization` | — |
| **Image Loading** | Coil 2.7.0 | Journal photo display | — |
| **Camera / Photo** | Android Photo Picker (`PickVisualMedia`) | Journal photo attachment | Future scope: CameraX (commented out) for guided capture |
| **QR Codes** | ZXing Core 3.5.3 | Caregiver QR token generation | — |
| **Location** | Google Play Services Location 21.3.0 | Coarse location for Nearby Care | — |
| **Maps** | Google Maps via `geo:` / HTTPS intent | External Maps launch | Maps SDK (commented out) |
| **Networking** | OkHttp 4.10.0, Retrofit 2.12.0 | Remote backend health probe | Remote ASR/TTS calls |
| **Serialisation** | Moshi 1.15.2 (KSP codegen) | API models | — |
| **Notifications** | Android `AlarmManager` + `BroadcastReceiver` | Care and medication reminders | — |
| **Fonts** | Inter + Noto Sans font assets | Assets are included for multiple scripts; complete language coverage is not claimed | — |
| **Build** | AGP 9.1.1, Gradle 9.x, KSP 2.3.5, Java 11 bytecode | `app/build.gradle.kts` | — |
| **Testing (Android)** | JUnit 4.13.2, Robolectric 4.16.1, Compose UI Test | Test code is present; run the command below for the current result | — |
| **Optional Backend** | Python 3.11+, FastAPI ≥0.115.0, Uvicorn ≥0.30.0, Pydantic ≥2.7.0 | Routes are present but backend is not deployed; model inference is not available without model dependencies, weights, and credentials | GPU + HF_TOKEN required for inference |
| **Browser Demo** | HTML/CSS/JS static frontend served by FastAPI | `backend/frontend/` — fictional demo, no real Firebase | — |
| **Containerisation** | Docker + Docker Compose | Browser demo only | — |
| **Firebase App Check** | Debug provider (debug), reCAPTCHA (release) | `data/firebase/AppCheckInit.kt` | — |
| **Firestore Rules** | Firestore security rules | Rules file is present; deployment status is not verified | — |

---

## 8. Hackathon Roadmap and Future Scope

The checklist below is a proposal, not a record of completed work. Phases 1–6 describe candidate hackathon development; Phases 7–9 are future research, interface development, or validation work that may extend beyond the hackathon. Actual scope depends on time and validation outcomes.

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

### Phase 7 — Computer Vision Research (Future Scope)
- [ ] Guided wound photography and image-quality assistance (research and validation required)
- [ ] Wound region detection and segmentation (research prototype)
- [ ] Image alignment for longitudinal comparison
- [ ] Scale-assisted area measurement using a reference object in frame
- [ ] Clinician correction and annotation workflow
- [ ] Validation on diverse wound types, skin tones, and lighting conditions
- [ ] Ethics and clinical review before any clinical use
- [ ] No automatic infection diagnosis, wound-depth estimation, or healing-time prediction

### Phase 8 — Expanded Clinician Dashboard (Future Scope)
- [ ] Dedicated clinician view with patient list
- [ ] Structured recovery timeline per patient
- [ ] Exposure event review panel
- [ ] Missing information and conflict highlights
- [ ] Structured recovery summary with source attribution
- [ ] Secure sharing and export
- [ ] Clinician notification for flagged events
- [ ] Consider separate clinician-facing interface (web or separate app)

### Phase 9 — Validation and Pilot (Future Scope)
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
- **Photographs alone cannot establish infection** or wound severity. The prototype does not upload image bytes to Firebase Storage; the journal keeps a photo URI reference that may be device-local.
- **Exposure does not automatically mean infection.** Exposure events are documented neutrally as reported observations.
- **Missing check-ins do not mean non-adherence.** The absence of a record is treated as missing information, not a confirmed failure.
- Clinical review rules require professional validation before use in any clinical setting.
- The AI Q&A code is designed to use saved clinician-approved care-plan evidence and provide a fallback when a question is not supported. Live behavior depends on Firebase AI Logic configuration and has not been clinically validated.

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

## 10. Intended Differentiation

VoxCare's proposed differentiation is to bring together the following capabilities in an accessible, multilingual, wound-recovery-focused workflow. This is a product direction, not a claim that all capabilities are implemented or that a market-wide comparison has been completed:

- **Accessibility-first interaction** — voice, text, visual choices, and caregiver-assisted input (the complete experience is planned).
- **Multimodal patient updates** — voice notes, journal entries, photographs, and structured check-ins.
- **Wound photography** — basic photo attachment exists; guided capture and a photo timeline remain future development.
- **Symptom tracking** — initial journal notes exist; comprehensive structured tracking is planned.
- **Care plan records** — clinician-authored, versioned, revocable, with step-level completion tracking.
- **Exposure and care event tracking** — planned structured documentation of dressing incidents and environmental exposures.
- **Disease-aware context** — planned use of relevant medical conditions as clinical context, not automatic predictions.
- **Source-aware documentation** — selected records include provenance fields; a unified evidence-aware ledger is planned.
- **Clinician-oriented recovery summaries** — planned structured information for the next clinical encounter.

The central question VoxCare aims to help patients and clinicians address:

> **"What happened to the patient and their wound between hospital visits, and what information needs clinician review?"**

VoxCare does not claim global novelty for any individual feature. The proposed differentiation is an integrated workflow for post-surgical wound recovery in the Indian context; that integrated workflow remains under development.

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

> Local build and test commands are provided below. A successful build or test run is not implied by this documentation; the current result depends on the local Android toolchain and dependency availability. Live Firebase features also require the project configuration described below.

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

The browser demo is a clearly identified fictional prototype for the concept only; it is not connected to the Android app, Firebase, or live patient data. It does not require Firebase, Gemini, or any API credentials.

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

This is a repository-level snapshot, not a release-readiness declaration. “Implemented in prototype” describes code presence only; deployment, external service configuration, end-to-end operation, and clinical validation are separate and have not been established here.

| Area | Status |
|---|---|
| Android build | Not verified; run the build command above |
| Local unit + Robolectric tests | Test code is present; test execution could not be verified because Gradle failed while downloading a Robolectric dependency |
| Python backend route tests | 9 passed in the local test run |
| Firestore security rules | Rules file is present; deployment and emulator-test status are not verified here |
| Google Sign-In + Firebase Auth | Implemented in prototype; requires provisioned `google-services.json` and Firebase setup |
| Cloud Firestore persistence | Implemented in prototype; requires named DB, deployed rules, and end-to-end verification |
| Firebase AI Logic (Gemini) | Partially implemented; requires live Firebase + network and was not verified here |
| On-device ASR + TTS | Implemented in prototype; depends on device speech service and voice packs |
| Care plan authoring and versioning | Implemented in prototype |
| Voice notes with AI structuring | Partially implemented; AI path requires live Firebase AI Logic |
| Care journal with photo attachment | Implemented in prototype (Photo Picker; no quality checks or Firebase Storage upload) |
| Reminders and medication safety gate | Implemented in prototype |
| Clinician portal and patient linking | Partially implemented; requires configured Firebase and integrated workflow verification |
| Offline cache and retry queue | Implemented in prototype; does not provide complete offline operation |
| Caregiver QR sharing | Implemented in prototype |
| Recovery timeline | Implemented in prototype |
| Nearby care (Maps intent) | Implemented in prototype |
| Accessibility settings | Partially implemented; TalkBack audit not done |
| Language support | Partial; static UI strings are present in English, Hindi, and Kannada; broader language and speech support is unvalidated |
| Remote ASR/TTS backend | Partial provider/route code; not deployed and model weights are not bundled |
| Image quality checks | Future scope |
| CameraX guided capture | Future scope (CameraX dependencies are commented out) |
| Wound Exposure & Care Event Log | Planned for hackathon development |
| Structured clinician recovery summary | Planned for hackathon development |
| Disease-aware review rules | Planned for hackathon development |
| Computer vision / wound-image assistance | Future research scope; not implemented |
| Clinical validation | Not performed; future validation work |
| TalkBack / screen-reader audit | Not performed; planned accessibility work |
| Signed release APK / AAB | Not established; a release signing keystore is required |

---

> **Note on historical documents:** Earlier Phase 9–11 planning and presentation documents in `docs/` (`RELEASE_READINESS.md`, `PHASE10_VALIDATION_CHECKLIST.md`, `PHASE11_FINAL_CLOSURE.md`, `docs/presentation/`) are preserved as historical records from an earlier build (`com.aistudio.applet.owuhcs`). This README reflects the current codebase (`com.aistudio.applet.akqjns`, 81 Android tests).
