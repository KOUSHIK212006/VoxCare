# VoxCare — Live & Backup Stage Demo Checklist

> **Historical Presentation Notice (Phase 11 Snapshot):** Preserved from an earlier project version (`com.aistudio.applet.owuhcs` / Firebase project `gen-lang-client-0724282907`). See root [`README.md`](../../README.md) for the current application ID (`com.aistudio.applet.akqjns`).

> **Historical App Package:** `com.aistudio.applet.owuhcs` *(Current: `com.aistudio.applet.akqjns`)* | **Historical Firebase Project:** `gen-lang-client-0724282907`  
> **Rule:** Never use real patient data on stage. All Google test accounts, notes, care plans, and medications must be clearly fictional demo records.

---

## 1. Pre-Stage Preparation (T-30 Minutes)
- [ ] **Build Installed:** Confirm `app-debug.apk` (or properly signed release APK with release SHA-1/SHA-256 registered in Firebase Console) is installed on physical Android demonstration device (Android 12–15 recommended).
- [ ] **Fictional Test Accounts Signed In / Ready:**
  - [ ] **Device 1 (Patient Account A):** Fictional test Google account (`Patient Demo`), clean demo state.
  - [ ] **Device 2 or Secondary Profile (Clinician Account B):** Fictional test Google account (`Clinician Demo`), registered under `clinicians/{clinicianUid}`.
- [ ] **Device Audio & Voice Packs Verified:**
  - [ ] Device media volume at ~80% (or routed to stage HDMI/line-out).
  - [ ] Test **English (India)**, **Hindi (`hi-IN`)**, and **Kannada (`kn-IN`)** system TTS playback in Android Settings -> Text-to-Speech.
  - [ ] Confirm Android `SpeechRecognizer` microphone permission (`RECORD_AUDIO`) granted or ready to demonstrate prompt cleanly.
- [ ] **Notifications & Privacy:**
  - [ ] Notification permission (`POST_NOTIFICATIONS`) ready; lockscreen redaction (`privacyHideLockscreenDetails = true`) verified.
- [ ] **Backup Collateral Ready:**
  - [ ] Keep **Offline Demo Mode** verified (`Profile -> Hackathon Demo Mode -> Load + 3 Conditions`).
  - [ ] If showing any prerecorded clip of live Gemini or 2-device sync, confirm visible slide/clip watermark: `"Prerecorded Capture · Fictional Demo Data"`.
  - [ ] Mirror/cast phone screen via `scrcpy` or HDMI adapter tested at presenter podium.

---

## 2. T-5 Minutes Rapid Smoke Check
- [ ] Launch VoxCare -> confirm cold start succeeds with zero crash.
- [ ] Open **Settings -> Deployment & Integration Status**: verify Auth, Firestore, App Check, and Gemini show expected status (and `Remote ASR/TTS` shows `Not deployed` if FastAPI isn't hosted—never fake it).
- [ ] Verify **Do Not Disturb** is enabled for unrelated personal notifications while keeping VoxCare reminder channel audible if demonstrating reminders.
- [ ] Open **VoiceAssistantScreen** once to warm up Firebase connection before going live.
- [ ] Confirm clean Reset state: tap **Profile -> Reset Plan Only** (or **Load + 3 Conditions**) so v1.0 draft & unverified Paracetamol mention are ready on cue.

---

## 3. On-Stage Execution Checkpoints
- [ ] **Checkpoint 1 (0:00-0:45):** Show UI language toggle (`English -> ಕನ್ನಡ`) + Integration Status transparency.
- [ ] **Checkpoint 2 (0:45-1:40):** Show `PATIENT_NOTE` vs `DOCTOR_ADVICE` (unverified) + Paracetamol alarm lock.
- [ ] **Checkpoint 3 (1:40-2:40):** Show scoped Clinician Invite -> Clinician Portal Plan `v2.0` approval & `CLINICIAN_VERIFIED` Rx -> `SUPERSEDED` history.
- [ ] **Checkpoint 4 (2:40-3:35):** Show grounded schedule answer -> `EXACT_MISSING_PLAN_FALLBACK` -> urgent `[ESCALATION]` alert.
- [ ] **Checkpoint 5 (3:35-4:15):** Show Plan/Rx revocation blocking TTS/alarms + Caregiver QR + Nearby Care Maps handoff.

---

## 4. Automatic Failover Triggers (Switch Immediately to Backup Script)
Trigger the **Offline Backup Path** without hesitation if any of the following happen (>5 seconds stall):
1. Venue Wi-Fi disconnects or `CredentialManager` Google picker stalls.
2. Live Gemini response exceeds 8 seconds or returns network timeout (`mapAiErrorToFriendlyMessage` offline banner appears).
3. Stage microphone noise causes repeated `SpeechRecognizer` `ERROR_NO_MATCH` -> switch smoothly to typed query chips or typed voice note input (always supported in UI).

**Recovery Line:**  
> *"Venue Wi-Fi just dropped, which gives us a real-world test of our offline continuity mode—VoxCare keeps the last synced Care Plan cached with staleness tracking and queues local notes safely until reconnected."*
