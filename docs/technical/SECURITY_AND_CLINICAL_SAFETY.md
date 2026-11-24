# VoxCare — Security, Privacy & Clinical Safety Controls

## 1. Clinical Safety Guardrails (Medical Non-Diagnosis Boundary)

VoxCare is designed strictly as a **clinician-approved care-plan companion**, never a diagnostic engine or autonomous prescriber:

1. **System Prompt & Grounding Constraints (`VoxAiRepository.kt`)**:
   - Explicitly prohibits diagnosing wounds/infections or inventing medication dosages/procedures.
   - Instructs Gemini (`gemini-3.8-flash`) to cite saved `CarePlanMeta`, `CareStep`s, and `CLINICIAN-VERIFIED MEDICATIONS`, or emit `EXACT_MISSING_PLAN_FALLBACK` when instructions are absent.
2. **Revoked Care Plan Gate**:
   - When `CarePlanMeta.planStatus == PlanStatus.REVOKED`:
     - Normal non-escalation AI queries return a localized refusal directing the patient to their clinic.
     - `VoxCareViewModel.speakCareStep()` refuses TTS playback of revoked steps.
     - `CareReminderScheduler` halts scheduled alarms for revoked plans.
3. **Unverified Voice Mentions vs. Verified Prescriptions**:
   - Voice-captured notes always save with `clinicianVerified = false` (`VoxCareViewModel.kt:1044`) and `SpeakerRole` / `NoteCategory` framing (`Patient reported...` vs `Doctor's advice (patient-recorded, unverified)...`).
   - `VoxSpeechPostProcessor` flags phonetic repairs and competing n-best antibiotic candidates in `uncertainTerms` rather than silently overwriting the transcript, and always preserves `rawTranscript`.
   - `VoxAiRepository.sanitizeMentionedMedication()` strips numeric dosages (`500 mg`, `10 ml`, etc.) returned by Gemini unless the number appeared verbatim in `rawTranscript`, appending `(dosage unverified)`.
   - `MedicationInstruction.isSafeForScheduledReminder()` requires `!revoked`, `CLINICIAN_VERIFIED`, non-blank prescribing clinician, dosage, and frequency before reminders can fire.
4. **Negation-Aware Red-Flag Escalation**:
   - `VoxAiRepository.containsConcerningSymptoms()` splits utterances into clauses before scanning multilingual red-flag keywords (fever, pus, spreading redness, heavy bleeding, chest pain, Kannada/Hindi/Indic equivalents), ignoring negated clauses (e.g., `"No fever"`, `"ಜ್ವರವಿಲ್ಲ"`, `"बुखार नहीं है"`) while still escalating mixed positive clauses (`"No fever, but pus"`).

---

## 2. Authentication, Authorization & App Check

- **Authentication (`AuthHelpers.kt`)**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) exchanged with `FirebaseAuth`. Anonymous sign-in is disabled.
- **Firebase App Check (`AppCheckInit.kt`)**: Installs `DebugAppCheckProviderFactory` in debug builds and `RecaptchaAppCheckProviderFactory` (`@string/recaptcha_site_key`) in release builds, gating Firestore, Firebase AI Logic, and optional FastAPI calls.
- **Zero-Trust Firestore Rules (`firestore.rules`)**:
  - Default-deny catch-all rule.
  - Strict patient ownership (`request.auth.uid == userId`) with field-level write restrictions blocking client-side tampering of `clinicianVerified`, `clinicianLicenseNumber`, and `CLINICIAN_VERIFIED` medication records.
  - Time-bounded, revocable, least-privilege clinician links (`clinicianPatientLinks`) governing read/write permissions per scope (`allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`).

---

## 3. Data Privacy, PHI Protection & Secrets Management

- **Consent Gating**:
  - Health data consent (`consentHealthData`) is required before caregiver sharing (`consentCaregiverShare = consentHealthData && consentCaregiverShare`).
  - Caregiver auto-sharing (`sharedWithCaregiver`) is blocked for `DOCTOR_ADVICE` and `UNKNOWN` note categories.
  - Audio retention (`audioRetainedWithConsent`) defaults to `false`; when opted in, recordings live strictly inside app-private `filesDir/consented_note_audio/` and are deleted when drafts are discarded (`ConsentedAudioStorage.deleteConfinedAudio`).
- **Zero-PHI Sharing & Lockscreen Masking**:
  - QR plan sharing (`sharedCarePlans/{token}`) omits patient name, contact numbers, notes, and journal entries.
  - Lockscreen notifications default to `privacyHideLockscreenDetails = true`, hiding clinical descriptions on the lock screen.
- **Privacy-Safe Logging**:
  - Android ASR/AI logs omit transcript contents (`VoxAsrProviders` logs numeric error codes only).
  - Backend FastAPI `security.py` hashes UIDs with SHA-256 (`u_<12hex>`) and never logs audio bytes, transcripts, bearer tokens, or App Check tokens.
- **Secrets Management & `.gitignore`**:
  - Maps API key placeholder lives in `.env.example` via the Secrets Gradle Plugin (`MAPS_API_KEY`); no `local.properties` or hardcoded API secrets exist in tracked files.
  - `.gitignore` excludes `.env`, `.env.*`, `google-services.json`, `*service-account*.json`, `*.jks`, `debug.keystore*`, `consented_note_audio/`, `*.wav`, and `.venv/`.
