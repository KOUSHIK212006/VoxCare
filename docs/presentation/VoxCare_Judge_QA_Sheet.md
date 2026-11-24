# VoxCare — Judge Q&A Preparation Sheet

> **Historical Presentation Notice (Phase 11 Snapshot):** Preserved from an earlier project version (`gen-lang-client-0724282907`, 73-test baseline). See root [`README.md`](../../README.md) and [`docs/technical/`](../technical/) for the current build configuration (`com.aistudio.applet.akqjns`) and Phase 13 test/model updates (81 Android unit tests).

All answers below reflect the verified VoxCare codebase, `firestore.rules`, and Phase 11 validation report—with zero invented metrics, deployments, or clinical claims.

---

### 1. Why is this problem important?
After surgical or wound-care procedures, recovery happens largely at home—not inside the hospital. Discharge instructions are frequently handed over as dense English handouts that patients, older adults, and family caregivers struggle to understand, verify, or keep updated when care plans change. Misinterpreting warning signs (like fever or spreading redness) or mixing up informal notes with doctor prescriptions creates avoidable safety risks.

### 2. Why voice-first?
Many elders and recovering patients find reading small text stressful or difficult, and wound dressing changes naturally occupy both hands. Voice-first capture and gentle-paced (`0.75x–1.25x`) spoken playback let patients record observations in their native or code-mixed speech and listen step by step—while still pairing audio with high-contrast, large-text on-screen instructions for accessibility and noisy environments.

### 3. How is VoxCare different from a chatbot?
Generic medical chatbots offer open-ended, unattributed text chat without clinical ownership or safeguards. VoxCare is a structured care-continuity system: it separates `PATIENT_NOTE` from `DOCTOR_ADVICE` (`VoiceNotes`), binds advice and plans to clinician verification (`clinicianVerified`), enforces plan versioning (`v1.0 -> v2.0` + `REVOKED` locks), gates medication alarms strictly behind `CLINICIAN_VERIFIED` prescriptions, and backs every permission with server-side `firestore.rules` and offline local caches.

### 4. How do you prevent AI hallucinations?
Four concrete layers work together in `VoxAiRepository.kt` and `VoxCareViewModel.kt`:
1. **Strict Grounding Prompt:** `gemini-3.8-flash` (via Firebase AI Logic) receives only the patient's saved `CarePlanMeta`, `CareStep`s, verified `MedicationInstruction`s, and journal context, with explicit rules prohibiting wound diagnosis or dosage invention.
2. **Exact Missing Fallback:** Unanswerable questions must return `EXACT_MISSING_PLAN_FALLBACK` (`"I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification."`).
3. **Structured JSON Extraction Schema:** Voice note structuring uses `Schema.obj(...)` at `temperature = 0.1f`, forcing unmentioned fields to empty strings and framing unverified notes explicitly (`"Patient reported..."` / `"Doctor's advice (patient-recorded, unverified)..."`).
4. **Client Hard Gates:** `PlanStatus.REVOKED` blocks Q&A/TTS before reaching Gemini, and multilingual `[ESCALATION]` symptom triggers fire immediately on red-flag terms.

### 5. How is clinician verification enforced?
Server-side in `firestore.rules` (verified **5/5** on the Firestore Emulator):
- Patient writes to `carePlanMeta`, `carePlanVersions`, and `voiceNotes` are rejected if `clinicianVerified == true` or `verifiedByClinicianUid != ""`.
- Patient writes to `medications` can only create `UNVERIFIED_MENTION` or `PATIENT_CONFIRMED` records—never `CLINICIAN_VERIFIED`.
- Only an authenticated user registered in `clinicians/{uid}` holding a non-revoked, non-expired `clinicianPatientLinks/{patientUid}_{clinicianUid}` document with matching scope (`allowManageCarePlan`, `allowPrescribeMeds`, `allowViewNotes`) can promote records to verified status.

### 6. How is patient consent managed?
Consent is explicit, granular, time-bound, and revocable:
- Onboarding records explicit toggles for health data, caregiver sharing, and location maps.
- Clinician linking uses `clinicianInvites/{inviteCode}` where the patient chooses exact flags (`allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`) and an expiry timestamp (`expiresAt > request.time`).
- Caregiver sharing uses scoped snapshots (`caregiverLinks/`, `sharedCarePlans/`) honoring per-entry `sharedWithCaregiver` consent.
- Revoking a clinician link or caregiver token takes effect immediately on subsequent Firestore reads/writes.

### 7. What happens offline?
VoxCare degrades gracefully rather than showing blank errors:
- `OfflineCarePlanCache` stores the latest synced `CarePlanMeta` and `CareStep`s locally and evaluates age (`FRESH < 24h`, `STALE_OVER_24H`, `OUTDATED_OVER_72H`) with a visible staleness banner.
- `OfflineNoteRetryQueue` queues new Voice Notes and Care Journal entries with deterministic IDs (`vn_`/`je_`) and atomically flushes them once connectivity returns—preventing duplicates.
- On-device `SpeechRecognizer` / `TextToSpeech` and local red-flag escalation detection continue functioning without requiring the optional remote voice server.

### 8. What happens when a care plan is revoked?
When a clinician sets `PlanStatus.REVOKED` on a plan (or revokes a medication):
- `VoxCareViewModel` and `CarePlanScreen` lock audio TTS playback of outdated instructions.
- `VoxAiRepository.streamGroundedResponse()` intercepts queries (except urgent red-flag escalations) before calling Gemini and instructs the patient in their selected language to contact their clinic for an updated plan.
- Medication revocation invokes `CareReminderScheduler.cancelRemindersForMedication()` to cancel scheduled future alarms cleanly.

### 9. How do medication reminders avoid unsafe instructions?
`MedicationInstruction.isSafeForScheduledReminder()` and `RemindersScreen` enforce that medication reminders can **only** be scheduled when `verificationStatus == CLINICIAN_VERIFIED` and `revoked == false`. Any medication extracted by voice (`UNVERIFIED_MENTION`) or tagged by the patient (`PATIENT_CONFIRMED`) is shown purely as a record awaiting clinician sign-off and cannot create alarms. Notifications also default to `VISIBILITY_PRIVATE` with redacted lockscreen summaries.

### 10. What is actually live today?
Being completely transparent from our Phase 11 report:
- **Verified & Passing Today:** **73/73** Android unit & Robolectric tests, **9/9** FastAPI backend unit tests, **5/5** Firestore Emulator security rules tests, Android debug APK (`35 MB`) build, and Release Kotlin compilation & lint.
- **Provisioned on Firebase (`gen-lang-client-0724282907`):** `google-services.json`, Google Sign-In OAuth client, named Firestore database, deployed `firestore.rules`, App Check config (`recaptcha_site_key`), and Firebase AI Logic SDK wiring.
- **Not Yet Verified Live / Deployed:** Physical Android device hardware tests (41 checks—container has no ADB), live runtime Gemini Q&A & two-device sync, release `.apk`/`.aab` signing (external upload keystore absent), and optional FastAPI ASR/TTS hosting on Cloud Run (app defaults cleanly to on-device Android speech).

### 11. What are the remaining limitations?
1. **No physical Android hardware test run inside this container:** Microphone ASR accuracy, regional TTS voice packs across devices, notification timing, and TalkBack require on-device QA.
2. **Full UI chrome translation spans 3 languages (`en`, `hi`, `kn`):** The other 20 scheduled Indian languages support Voice AI, notes, translation, and bundled `Noto Sans` scripts while static app menus fall back cleanly to English.
3. **Release signing & optional remote ASR/TTS deployment:** Require an external upload keystore + Firebase release SHA-256 registration, and optional Cloud Run + `HF_TOKEN` hosting if clinics want server-side Maya 2 / IndicConformer speech beyond Android's built-in engines.
4. **Not a clinically validated medical device:** VoxCare has not undergone clinical trials or hospital EHR integration yet.

### 12. How would this scale?
1. **Firebase-Native Multi-Tenant Scaling:** User-scoped subcollections (`/users/{uid}/...`) and indexed clinician links scale horizontally under Firestore security rules with zero custom patient CRUD backend to maintain.
2. **Optional Stateless Cloud Run Voice Tier:** Deploying `backend/main.py` behind Cloud Run autoscaling with Firebase ID token + App Check verification adds server-side IndicConformer / Indic-Transcribe-Core / Maya 2 TTS only for languages lacking on-device packs.
3. **EHR / Clinic Integration:** Because care plans and steps are structured (`CarePlanMeta`, `CareStep`, `MedicationInstruction`), future hospital FHIR discharge summaries can map directly into clinician-verified `v1.0` drafts without redesigning the patient app.
