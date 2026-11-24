# VoxCare — Data Flow Documentation

## 1. Grounded Multilingual Voice Q&A Pipeline

This flow executes when a patient asks a question in the **Voice Assistant** screen (either by tapping the microphone or typing in the draft box).

```mermaid
sequenceDiagram
    autonumber
    participant User as Patient / Caregiver
    participant SR as Android SpeechRecognizer
    participant Post as VoxSpeechPostProcessor & VoxLanguageDetector
    participant VM as VoxCareViewModel
    participant AI as VoxAiRepository (Local Guardrails)
    participant Gemini as Firebase AI Logic (gemini-3.8-flash)
    participant TTS as AndroidSystemTtsProvider

    User->>SR: Speaks question (EN / KN / HI / Kanglish / Hinglish / Indic)
    SR-->>Post: Top transcript + n-best matches + confidence score
    Post->>Post: Preserve rawTranscript; strip fillers; repair wound terms; flag n-best ambiguity
    Post->>Post: Detect Unicode script / Romanized code-mix / ambiguity
    Post-->>VM: Cleaned query + LanguageDetectionResult

    VM->>AI: streamGroundedResponse(query, language, profile, carePlan, steps, meds, reminders, journal)
    AI->>AI: Check unsupported script -> early safe reply if CJK/Cyrillic/Thai
    AI->>AI: Clause-level containsConcerningSymptoms(query) (ignores negated symptoms)
    alt PlanStatus == REVOKED and no local red flag
        AI-->>VM: Complete(revoked care plan refusal in target language)
    else Active / Approved / Escalation
        AI->>AI: retrieveRelevantCareContext() (token + cross-lingual concept synonym ranking)
        AI->>AI: buildGroundedPrompt() (verified meds separated from unverified mentions)
        AI->>Gemini: generateContentStream(prompt) [60s timeout]
        Gemini-->>AI: Streamed response chunks ([ESCALATION] token if red flag)
        AI-->>VM: AiResponseChunk.Partial / Complete (markdown stripped)
    end

    opt Voice Guidance Enabled
        VM->>TTS: speakDirectSegmented(cleanedReply, effectiveLang, speed)
        TTS->>TTS: prepareTextForTts() (Dr.->Doctor, mg->milligrams, °F->degrees Fahrenheit)
        TTS->>TTS: segmentForSpeech(max 360 chars, QUEUE_FLUSH + QUEUE_ADD)
        TTS-->>User: Spoken playback at 0.75x–1.25x
    end
```

### Key Invariants in Voice Q&A
1. **Raw Transcript Preservation**: `SpeechPostProcessResult.rawTranscript` is never mutated; phonetic repairs only occur on `cleanedTranscript` when medical context or low confidence applies.
2. **Negation-Aware Red Flags**: Clause splitting (`[,.;!?।\n]` and conjunctions like `and`, `but`, `ಮತ್ತು`, `ಆದರೆ`, `और`, `लेकिन`, `आणि`, `पण`) prevents false escalations on *"No fever at 98.6 °F and no swelling or pus"*, while catching mixed clauses like *"No fever, but pus started today"*.
3. **Clinician Plan Priority**: Only `MedicationVerificationStatus.CLINICIAN_VERIFIED` prescriptions appear under `CLINICIAN-VERIFIED MEDICATIONS`; patient/voice mentions appear under `UNVERIFIED VOICE MENTIONS` with explicit non-prescriptive instructions.

---

## 2. Structured Voice Note Capture, Translation & Offline Retry Flow

```mermaid
flowchart TD
    Start["User starts dictation (PATIENT_NOTE, DOCTOR_ADVICE, or UNKNOWN)"]
    Consent{"Audio retention consent granted?"}
    Consented["Create private WAV/audio ref under filesDir/consented_note_audio/"]
    Ephem["No audio file saved (transcript-only mode)"]
    ASR["Android SpeechRecognizer segments + Pause/Resume segments"]
    Post["VoxSpeechPostProcessor + VoxSpeakerDiarization + VoxLanguageDetector"]
    AI{"Network + Firebase AI available? (45s timeout)"}
    GeminiJSON["gemini-3.8-flash JSON mode (voiceNoteSchema, temp=0.1)"]
    Guard["sanitizeMentionedMedication() strips unmentioned numeric dosages"]
    LocalFallback["buildFallbackStructuredNote() deterministic multilingual keyword extractor"]
    Review["User reviews & edits draft (clinicianVerified=false, userConfirmed=true)"]
    FS{"Firestore write succeeds?"}
    CloudSaved["Saved to users/{uid}/voiceNotes/{noteId} + Caregiver share if consented PATIENT_NOTE"]
    Queue["Enqueued to OfflineNoteRetryQueue (SharedPrefs JSON) + retried on reconnect"]

    Start --> Consent
    Consent -- Yes --> Consented --> ASR
    Consent -- No --> Ephem --> ASR
    ASR --> Post --> AI
    AI -- Yes --> GeminiJSON --> Guard --> Review
    AI -- No / Error --> LocalFallback --> Review
    Review --> FS
    FS -- Yes --> CloudSaved
    FS -- No / Offline --> Queue
```

---

## 3. Clinician Verification, Care Plan Sync & Offline Cache Flow

1. **Clinician Link & Invite**:
   - Clinician creates a record (`clinicians/{uid}`) and patient invite (`clinicianInvites/{inviteCode}`) or link (`clinicianPatientLinks/{linkId}`).
   - Firestore Security Rules validate `isActiveClinicianForPatient(patientUid)` before allowing clinician writes to `carePlanMeta`, `carePlanVersions`, `careSteps`, `medications`, or setting `clinicianVerified = true` on `voiceNotes` / `careJournal`.
2. **Patient Live Sync & Offline Fallback**:
   - `VoxRepository` attaches Firestore snapshot listeners with `MetadataChanges.INCLUDE` to `profile/main`, `carePlanMeta/current`, `careSteps`, `medications`, `journalEntries`, `voiceNotes`, `reminders`, `voiceHistory`, and `accessLogs`.
   - Whenever `CarePlanMeta`, `CareStep`s, `MedicationInstruction`s, and `CareReminder`s arrive, `VoxCareViewModel` persists a snapshot via `OfflineCarePlanCache` so instructions remain readable when offline.
3. **Care Plan Sharing (Zero-PHI QR)**:
   - Generating a share token writes only safe plan metadata + share code (`sharedCarePlans/{token}`) and encodes the share token payload in a ZXing QR code bitmap without patient name, phone, email, or raw voice notes.

---

## 4. Reminder Scheduling & Notification Privacy Flow

- `CareReminderScheduler` schedules exact or inexact `AlarmManager` alarms (`PendingIntent` → `CareReminderReceiver`) only for enabled reminders whose `CarePlanMeta` is not `REVOKED` and (for medication reminders) whose linked `MedicationInstruction.isSafeForScheduledReminder()` is `true`.
- When `privacyHideLockscreenDetails` is `true` (default), `CareReminderReceiver` builds a privacy-masked notification title/body (`"VoxCare Care Reminder"` / `"Open VoxCare to view your care instruction"`), hiding wound-care details and medication names from the Android lock screen.
