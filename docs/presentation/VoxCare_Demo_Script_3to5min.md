# VoxCare — 3 to 5 Minute Hackathon Demonstration Script

> **Historical Presentation Notice (Phase 11 Snapshot):** Preserved from an earlier project version (`com.aistudio.applet.owuhcs` / Firebase project `gen-lang-client-0724282907`). See root [`README.md`](../../README.md) for current build configuration (`com.aistudio.applet.akqjns`).

> **Target Duration:** ~4 minutes 15 seconds (fits comfortably inside a 3–5 minute slot, leaving buffer for transitions).  
> **Clinical Scope Disclosure:** VoxCare is a patient & caregiver home wound-care companion. It **never diagnoses wounds** and **never prescribes medication** independently.  
> **Data & Labeling Rule:** Every patient, clinician, care plan, voice note, and medication record shown below uses **Fictional Sample Data** (`sampleData = true` / fictional test Google accounts). Any prerecorded voice clip or screenshot used on stage must carry a visible `"Sample Demo / Prerecorded Output"` label.

---

## Path Selection Before Going on Stage
- **Primary Path (Live Services):** Use **Fictional Patient Account A** & **Fictional Clinician Account B** signed in with Google on provisioned Firebase project `gen-lang-client-0724282907`, with active Wi-Fi/LTE.
- **Backup Path (If Wi-Fi / Live Service Fails):** Enable **Hackathon Demo Mode** in `ProfileScreen -> "Hackathon Demo Mode & Reset Sample Data" -> "Load + 3 Conditions"` (runs entirely offline/cached with visible `"Sample Demo Care Plan · Fictional data for demonstration"` banners).

---

## Step-by-Step Stage Script (Primary Live Path)

### Beat 1 — Opening, Honest Guardrails & Multilingual Switch (0:00 – 0:45)
- **Screen to Open:** `AuthScreen` / `HomeDashboardScreen` -> `SettingsScreen` -> `IntegrationStatusScreen`
- **What to Show:** Launch screen banner, language selector (`English -> ಕನ್ನಡ`), and live configuration badges.
- **Action to Perform:**
  1. Start on `HomeDashboardScreen` (highlight `"Sample Demo"` / signed-in user status and today's Care Plan progress bar).
  2. Open **Settings** -> switch Display Language from **English** to **Kannada (`ಕನ್ನಡ`)**, then tap **Deployment & Integration Status**.
- **Expected Result:**
  - App chrome, navigation labels, and bundled **Noto Sans Kannada** typography render cleanly without clipping.
  - `IntegrationStatusScreen` honestly distinguishes provisioned Firebase services (`Auth`, `Firestore`, `App Check`, `Gemini`) from optional un-deployed services (`Remote ASR/TTS: Not deployed`).
- **What to Say:**
  > *"When patients go home after surgery or wound procedures, instructions are often handed over on English paper sheets that elders or family caregivers struggle to read or verify. Meet **VoxCare**—a multilingual, voice-first Android companion built with Jetpack Compose and Firebase. Before showing AI features, notice our Integration Status screen: VoxCare never pretends an unconfigured backend is live. Today I'm showing our live Firebase project using fictional demo accounts—and switching the interface cleanly into Kannada."*

---

### Beat 2 — Voice Notes, Speaker Attribution & Medication Safety Gate (0:45 – 1:40)
- **Screen to Open:** `VoiceNotesScreen` -> `RemindersScreen`
- **What to Show:** Kannada `PATIENT_NOTE`, unverified Hindi `DOCTOR_ADVICE`, uncertain-term highlights, and unverified `Paracetamol` mention.
- **Action to Perform:**
  1. Switch back to English UI (or keep Kannada) and open **Voice Notes**.
  2. Tap the **Doctor's Advice** filter chip to show the patient-recorded Hindi note (`"पट्टी को सूखा रखें"`), pointing out the `"Patient-recorded · Unverified"` badge.
  3. Switch to **Medication Mentions** / **Reminders** and highlight `"Paracetamol 500mg (Sample Demo — Unverified Mention)"`. Tap the disabled/gated reminder control.
- **Expected Result:**
  - `DOCTOR_ADVICE` keeps explicit framing (`"Doctor's advice (patient-recorded, unverified)..."`) instead of masquerading as verified medical guidance.
  - Medication reminders are **blocked** from scheduling alarms for `UNVERIFIED_MENTION` or `PATIENT_CONFIRMED` entries.
- **What to Say:**
  > *"In real homes, families record what they think they heard. Most tools dump everything into one unattributed chat box. VoxCare strictly separates **Patient Notes** from **Doctor's Advice**—a note recorded by a patient starts as unverified until a linked clinician confirms it. Same for medications: if a patient mentions Paracetamol in a voice note, VoxCare captures the name safely, marks it unverified, and refuses to schedule medication alarms until a clinician signs off."*

---

### Beat 3 — Clinician Consent Link, Care Plan Versioning & Verification (1:40 – 2:40)
- **Screen to Open:** `ClinicianPortalScreen` (on Account B or portal view) -> `CarePlanScreen` -> `RecoveryTimelineScreen`
- **What to Show:** Scoped consent invite (`clinicianInvites/`), Care Plan `v1.0 -> v2.0` approval, and `CLINICIAN_VERIFIED` Rx.
- **Action to Perform:**
  1. Show Patient A's generated **Clinician Consent Invite** (granular scopes: `View Notes`, `Manage Care Plan`, `Prescribe Meds`, expiry).
  2. On **Clinician Account B (`ClinicianPortalScreen`)**, claim/open the linked patient, approve **Doctor's Advice** (`clinicianVerified = true`), publish Care Plan **`v2.0` (`APPROVED`)**, and add a fictional verified Rx (`CLINICIAN_VERIFIED`).
  3. Switch back to Patient A's **CarePlanScreen** & **RecoveryTimelineScreen**.
- **Expected Result:**
  - Care Plan updates to `v2.0 (Clinician Approved)`; `v1.0` transitions automatically to `SUPERSEDED` in Care Plan Version History; `AccessAuditLog` logs the action.
  - Only now can Patient A tap **I Understand** and schedule medication reminders.
- **What to Say:**
  > *"Access to patient data is never all-or-nothing. Using Firestore security rules, a clinician gets zero access until the patient generates an expiring, scope-limited invite. Once linked, the clinician verifies the recorded advice, publishes Care Plan v2.0—automatically archiving v1.0 as Superseded—and authorizes a verified prescription. Patients cannot forge `clinicianVerified` fields on their own device; our Firestore rules enforce that boundary server-side."*

---

### Beat 4 — Grounded Voice Q&A, Missing Fallback & Urgent Escalation (2:40 – 3:35)
- **Screen to Open:** `VoiceAssistantScreen`
- **What to Show:** Grounded care-plan answer, `EXACT_MISSING_PLAN_FALLBACK`, and urgent `[ESCALATION]` alert.
- **Action to Perform:**
  1. Ask (speak or submit text): `"When is my next dressing change?"`
  2. Ask an out-of-plan question: `"What suture thread brand was used during surgery?"`
  3. Trigger a red-flag symptom query: `"I have fever and yellow pus coming from the wound"` (or Kannada `"ನನಗೆ ಜ್ವರ ಮತ್ತು ಕೀವು ಬರುತ್ತಿದೆ"`).
- **Expected Result:**
  1. First query cites exact saved `CareStep` schedule & clinician name (`Listen` plays TTS at elder-friendly speed).
  2. Second query returns `"I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification."`
  3. Third query triggers immediate `[ESCALATION]` urgent medical alert card + one-tap `ACTION_DIAL` emergency sheet.
- **What to Say:**
  > *"When the patient asks about their dressing change, Gemini answers strictly from their saved care steps and speaks it aloud gently. Ask something outside the plan—like a suture brand—and VoxCare refuses to guess, returning our exact clinical fallback. Mention a red-flag symptom like fever or pus in English, Hindi, or Kannada, and VoxCare triggers an immediate escalation alert with one-tap clinic calling."*

---

### Beat 5 — Revocation Lock, Caregiver QR & Offline / Nearby Care Closing (3:35 – 4:15)
- **Screen to Open:** `CarePlanScreen` -> `PlanSharingAndCaregiverScreen` -> `CareJournalScreen` -> `NearbyCareScreen`
- **What to Show:** Revoked plan TTS block, Caregiver QR snapshot, Photo Picker attachment, and Nearby Care Maps launch.
- **Action to Perform:**
  1. Revoke the Care Plan / Medication in Clinician Portal -> verify outdated TTS playback is **blocked** and future medication alarms are cancelled.
  2. Open **Caregiver Sharing** to show the scoped QR token + instant revoke toggle.
  3. Mention **Nearby Care** (uses `ACCESS_COARSE_LOCATION` or manual locality -> Google Maps external intent) and **Offline Cache** (`OfflineCarePlanCache` + `OfflineNoteRetryQueue`).
- **Expected Result:**
  - `PlanStatus.REVOKED` locks outdated audio guidance immediately; caregiver QR exposes only patient-consented snapshots.
- **What to Say:**
  > *"Finally, safety extends after updates and offline. If a clinician revokes a plan or prescription, VoxCare locks outdated voice playback and cancels pending alarms immediately. Patients can share consented snapshots with family via a revocable QR code, attach wound-check photos safely using the zero-permission Android Photo Picker, and find nearby clinics via Google Maps—all while keeping synced care steps cached offline. VoxCare doesn't replace doctors—it makes sure their approved care actually works at home."*

---

## Backup Plan: Offline / Network-Failure Demonstration Script (3–4 Minutes)

Trigger immediately if Wi-Fi drops, Google Sign-In times out, or cloud AI returns a connectivity error:

1. **Disclose Transparently On Stage:**
   > *"Notice the venue Wi-Fi dropped—and this actually demonstrates one of VoxCare's core features: offline clinical continuity. I'm switching to our isolated Offline Sample Demo Mode using clearly labeled fictional data."*
2. **Load Demo State (`ProfileScreen`):** Tap **Hackathon Demo Mode & Reset Sample Data -> "Load + 3 Conditions"**. Confirm the persistent **`"Sample Demo Care Plan · Fictional data for demonstration"`** banner is visible.
3. **Run Offline Flow (No Cloud Dependency):**
   - **Settings / Accessibility:** Toggle Kannada (`ಕನ್ನಡ`), Large Text, and High Contrast Mode.
   - **CarePlanScreen:** Tap **Listen** (uses on-device `TextToSpeech` + cached steps with `OfflineCarePlanCache` staleness badge).
   - **VoiceNotesScreen & RemindersScreen:** Show bilingual Kannada/Hindi sample cards, `"Sample Demo — Unverified Mention"` Paracetamol alarm lock, and create an offline Care Journal entry via `PickVisualMedia` to demonstrate `OfflineNoteRetryQueue` (`"Saved offline — will sync"`).
   - **VoiceAssistantScreen Safety Demo:** Submit `"I have high fever and bleeding"` -> local multilingual keyword detector (`VoxAiRepository.containsConcerningSymptoms`) still fires `[ESCALATION]` even without cloud network; disclose clearly that open-ended Gemini Q&A requires connectivity (or use **explicitly labeled prerecorded video/screen capture** if demonstrating live cloud Gemini fallback).
   - **PlanSharingAndCaregiverScreen & NearbyCareScreen:** Preview QR card (`ZXing` local generation) and manual locality Maps query builder.
