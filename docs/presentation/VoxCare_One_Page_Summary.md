# VoxCare — One-Page Project Summary

> **Historical Presentation Notice (Phase 11 Snapshot):** Preserved from an earlier project version (`com.aistudio.applet.owuhcs`, Firebase project `gen-lang-client-0724282907`, 73-test baseline). See root [`README.md`](../../README.md) and [`docs/technical/`](../technical/) for current Phase 13 details (`com.aistudio.applet.akqjns`, 81 Android tests).

> **Tagline:** Multilingual, Voice-First Home Wound-Care Companion *(Does not diagnose wounds or independently prescribe treatment)*  
> **Platform & Stack:** Android (Kotlin, Jetpack Compose, Material 3, MVVM) · Firebase Auth / Firestore / App Check / AI Logic (`gemini-3.8-flash`) · Optional FastAPI Voice Backend  
> **Brand Identity:** Orange (`#FF7900`) × Midnight Navy (`#172B4D`) · **Historical App ID:** `com.aistudio.applet.owuhcs` *(Current: `com.aistudio.applet.akqjns`)*

---

## 1. Problem & Opportunity
Patients discharged after surgery or wound procedures often rely on dense English paper instructions that elders and family caregivers struggle to read, translate, or verify at home. Verbal clinician tips get mixed up with personal guesses, medication mentions risk turning into unverified routines, plan updates/revocations fail to reach the patient, and intermittent home connectivity interrupts access.

## 2. Solution Overview
**VoxCare** bridges the home recovery gap by turning **clinician-approved care plans** into calm, multilingual, voice-first guidance across **23 Indian languages** (full UI localization in English, Hindi, and Kannada; AI, Voice Notes, translation, and bundled `Noto Sans` scripts across all 22 scheduled Indian languages + English, plus Kanglish/Hinglish code-mix detection).

## 3. Core Implemented Capabilities
- **Grounded Voice Assistant (`VoxAiRepository`):** Answers patient care questions strictly from saved clinician plans (`gemini-3.8-flash`), enforces `EXACT_MISSING_PLAN_FALLBACK` when data is absent, detects multilingual red-flag symptoms (`[ESCALATION]`) with one-tap clinic dialing, and locks Q&A/TTS when `PlanStatus.REVOKED`.
- **Voice Notes with Provenance (`VoiceNotesScreen`):** Captures multilingual notes and strictly distinguishes `PATIENT_NOTE`, `DOCTOR_ADVICE` (starts `clinicianVerified = false`), and `UNKNOWN`, with uncertain-term highlights and optional audio confined to app `filesDir`.
- **Consent-First Clinician Portal & Plan Versioning (`ClinicianPortalScreen`):** Expiring, scope-limited patient invites (`allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`) allow clinicians to verify `DOCTOR_ADVICE`, approve/supersede/revoke Care Plans (`v1.0 -> v2.0`), and prescribe `CLINICIAN_VERIFIED` medications.
- **Safe Medication Reminders & Privacy (`RemindersScreen`):** Restricts scheduled drug alarms exclusively to `CLINICIAN_VERIFIED` prescriptions, auto-cancels alarms on Rx revocation, and defaults lockscreen notifications to `VISIBILITY_PRIVATE`.
- **Offline Continuity & Zero-Excess Permissions:** `OfflineCarePlanCache` (with `FRESH`/`>24h`/`>72h` staleness alerts), `OfflineNoteRetryQueue` (deduped auto-flush), ZXing Caregiver QR snapshots, Android Photo Picker (`PickVisualMedia`, zero media permissions), and `ACCESS_COARSE_LOCATION` Nearby Care Maps handoff.

## 4. Honest Verification Status (Phase 11 Baseline)

| Area | Status | Details |
|---|---|---|
| **Android Automated Tests** | `AUTOMATED TEST VERIFIED` | **73 / 73 passed** (0 skipped) via `gradle :app:testDebugUnitTest` |
| **Firestore Security Rules** | `EMULATOR VERIFIED` + Deployed | **5 / 5 passed** on emulator; deployed to `gen-lang-client-0724282907` |
| **Optional FastAPI Voice Backend** | `AUTOMATED TEST VERIFIED` | **9 / 9 passed** (auth, App Check, 503/504/429); **not deployed to Cloud Run** |
| **Android Builds** | `CODE VERIFIED` | Debug APK builds (`35 MB`); Release compile & lint pass; Packaging blocked on external `.jks` |
| **Physical Hardware & Live Gemini** | `NOT VERIFIED` | 41 physical device checks, 6 live Gemini tests & 18-step 2-account E2E documented for hardware QA |

## 5. Next Milestones
1. Execute the Phase 11 hardware checklist (mic ASR, regional TTS packs, Google Sign-In, live Gemini safety prompts, 2-account E2E) on physical Android devices.
2. Complete local upload keystore signing (`apksigner` verify) and register release SHA-1/SHA-256 + App Check Play Integrity in Firebase Console.
3. Optionally deploy `backend/main.py` to Cloud Run for clinics needing Maya 2 TTS / IndicConformer beyond Android's built-in speech engines.
