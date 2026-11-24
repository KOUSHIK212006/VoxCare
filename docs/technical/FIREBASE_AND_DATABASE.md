# VoxCare — Firebase & Database Architecture

## 1. Provisioned Firebase Project Configuration

| Setting | Verified Value | Source |
|---|---|---|
| **GCP / Firebase Project ID** | `gen-lang-client-0997452419` | `app/google-services.json` |
| **Project Number** | `506119561750` | `app/google-services.json` |
| **Android Package / `applicationId`** | `com.aistudio.applet.akqjns` | `app/build.gradle.kts`, `app/google-services.json` |
| **Namespace** | `com.example` | `app/build.gradle.kts` |
| **Named Firestore Database ID** | `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706` | `app/src/main/res/values/firebase_applet_config.xml` |
| **Storage Bucket** | `gen-lang-client-0997452419.firebasestorage.app` | `app/google-services.json` |
| **App Check** | `RecaptchaAppCheckProviderFactory` (release via `R.string.recaptcha_site_key`) / `DebugAppCheckProviderFactory` (debug) | `AppCheckInit.kt`, `firebase_applet_config.xml` |
| **Authentication** | Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) + `FirebaseAuth` (no anonymous auth) | `AuthHelpers.kt`, `AuthScreen.kt` |

---

## 2. Cloud Firestore Collections & Schemas

`VoxRepository` accesses the named database via `FirebaseFirestore.getInstance(FirebaseApp.getInstance(), firestoreDbId)`. Note: **all examples below use fictionalized data**.

### 2.1 Top-Level Clinical & Sharing Collections
| Collection Path | Key Fields | Purpose & Access |
|---|---|---|
| `clinicians/{clinicianUid}` | `clinicianUid`, `displayName`, `credentials`, `clinicName`, `licenseNumber`, `verified` | Verified clinician directory entries (`verified` immutable to non-admins; self-read/write restricted). |
| `clinicianInvites/{inviteCode}` | `inviteCode`, `patientUid`, `patientDisplayName`, `allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`, `expiresAtMillis`, `revoked` | Time-bounded patient-generated invites allowing a clinician to link with least-privilege permissions. |
| `clinicianPatientLinks/{linkId}` | `patientUid`, `clinicianUid`, `clinicianName`, `clinicianLicenseNumber`, `allowViewNotes`, `allowManageCarePlan`, `allowPrescribeMeds`, `expiresAtMillis`, `revoked` | Active patient-clinician relationship checked by `isActiveClinicianForPatient(userId)` in `firestore.rules`. |
| `sharedCarePlans/{token}` | `token`, `ownerUid`, `planTitle`, `planVersion`, `clinicianName`, `clinicName`, `summaryStepsJson`, `expiresAtMillis`, `revoked` | Zero-PHI shareable care-plan snapshot linked to QR codes (`token` doc ID validated). |
| `caregiverLinks/{linkId}` | `patientUid`, `caregiverName`, `caregiverRelation`, `inviteCode`, `status`, `expiresAtMillis`, `revoked` | Caregiver linkage records scoped to owning patient. |

### 2.2 Per-Patient Subcollections (`users/{userId}/...`)
| Subcollection / Doc | Data Class (`VoxModels.kt`) | Key Fields & Safety Constraints |
|---|---|---|
| `profile/main` | `PatientProfile` | `patientName`, `preferredLanguage`, `spokenLanguageCode`, `voiceOutputLanguageCode`, `voiceSpeed`, `conditionsJson` (patient-reported), `consentHealthData`, `consentCaregiverShare`, `consentLocationMaps`, `privacyHideLockscreenDetails`, `emergencyNumber` |
| `carePlanMeta/current` | `CarePlanMeta` | `planTitle`, `planVersion`, `clinicianName`, `clinicName`, `clinicianUid`, `clinicianVerified`, `planStatus` (`APPROVED`/`SUPERSEDED`/`EXPIRED`/`REVOKED`), `warningSigns`, `nextAppointmentTitle`, `nextAppointmentDateTime`, `sampleData` |
| `carePlanVersions/{versionId}` | `CarePlanVersionRecord` | Versioned archive of past care plans created on clinician updates. |
| `careSteps/{stepId}` | `CareStep` | `stepOrder`, `title`, `instruction`, `instructionKn`, `instructionHi`, `scheduledDateLabel`, `scheduledTimeLabel`, `category`, `completed`, `completedAtLabel`, `clinicianSource` |
| `medications/{medId}` | `MedicationInstruction` | `medicationName`, `clinicianApprovedDosage`, `clinicianApprovedFrequency`, `timingSlots`, `prescribingClinician`, `prescribingClinicianUid`, `clinicianLicenseNumber`, `verificationStatus` (`UNVERIFIED_MENTION`/`PATIENT_CONFIRMED`/`CLINICIAN_VERIFIED`), `revoked` |
| `journalEntries/{entryId}` | `JournalEntry` | `title`, `notes`, `symptoms`, `painScore`, `concerningFlag`, `recordedAtLabel` |
| `voiceNotes/{noteId}` | `VoiceNote` | `category` (`PATIENT_NOTE`/`DOCTOR_ADVICE`/`UNKNOWN`), `speakerRole`, `originalLanguageCode`, `originalTranscript`, `translatedTranscript`, `summary`, `mentionedMedication`, `uncertainTerms`, `userConfirmed`, `clinicianVerified`, `recordingReference`, `audioRetainedWithConsent`, `diarizedSegmentsJson`, `concerningFlag`, `sharedWithCaregiver`, `usedOfflineFallback` |
| `reminders/{reminderId}` | `CareReminder` | `title`, `description`, `reminderType`, `dateLabel`, `hour`, `minute`, `enabled`, `linkedMedicationId`, `clinicianVerified` |
| `voiceHistory/{msgId}` | `VoiceMessage` | `role`, `text`, `languageCode`, `escalationAlert`, `createdAtMillis` |
| `accessLogs/{logId}` | `AccessAuditLog` | `actorLabel`, `action`, `detail`, `timestampLabel` |

---

## 3. Zero-Trust Firestore Security Rules (`firestore.rules`, 970 lines)

- **Default Deny**: `match /{document=**} { allow read, write: if false; }`
- **Patient Ownership (`isOwner(userId)`)**: Only `request.auth != null && request.auth.uid == userId` can read or create their subcollections.
- **Immutability & Privilege Prevention**:
  - Patients **cannot** set `clinicianVerified = true` on `voiceNotes`, `journalEntries`, `carePlanMeta`, `carePlanVersions`, or `medications`.
  - Patients **cannot** forge `CLINICIAN_VERIFIED` medication status or non-empty `clinicianLicenseNumber` / `prescribingClinicianUid`.
  - Patients **cannot** arbitrarily modify clinician-verified `careSteps` instructions/schedules (updates limited to `completed`, `completedAtLabel`, `updatedAt`).
- **Scoped Clinician Access (`isActiveClinicianForPatient`)**:
  - Verified by checking `clinicians/{uid}` and active, non-revoked, unexpired `clinicianPatientLinks`.
  - Respects granular flags: `allowViewNotes`, `allowViewObservations`, `allowManageCarePlan`, `allowPrescribeMeds`.
- **Anti-Deletion Audit Trail**: Immutable/safety records restrict unauthorized deletes (`accessLogs` append-only).

---

## 4. On-Device Local Caching & Persistence

Room and Preferences DataStore are intentionally commented out (`app/build.gradle.kts`) to keep APK footprint small and avoid local-vs-cloud split-brain state:
1. **`OfflineCarePlanCache.kt`**: Persists the last synced `CarePlanMeta` and `List<CareStep>` as JSON in private `SharedPreferences` (`voxcare_offline_cache`) so wound-care schedules remain accessible offline.
2. **`OfflineNoteRetryQueue.kt`**: Queues failed `VoiceNote` writes in private `SharedPreferences` (`voxcare_offline_note_queue`) and replays them automatically on reconnect.
3. **`VoxPreferencesStore.kt`**: Stores language selections, voice speed (`0.75f–1.25f`), TTS/ASR engine choices, reminder sound/vibration toggles, and optional `remoteVoiceBackendUrl` in `SharedPreferences`.
4. **`VoxThemePrefs` (`Theme.kt`)**: Persists `VoxThemeMode` (`SYSTEM`, `LIGHT`, `DARK`).
5. **`ConsentedAudioStorage.kt`**: Saves audio recordings **only when explicitly consented** inside `context.filesDir/consented_note_audio/` (app-internal sandbox, never public storage).
