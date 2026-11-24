# VoxCare — Phase 10 Final Production Integration & Device Validation Runbook

> **Historical Document Notice (Earlier Project Version):** This Phase 10 runbook is preserved for historical traceability and reflects an earlier project snapshot (`com.aistudio.applet.owuhcs` / Firebase project `gen-lang-client-0724282907`). For the **current** configuration (`com.aistudio.applet.akqjns`, Phase 13 test baseline), see the root [`README.md`](../README.md) and [`docs/GITHUB_SETUP.md`](./GITHUB_SETUP.md).

> **Historical Application ID:** `com.aistudio.applet.owuhcs` *(Current: `com.aistudio.applet.akqjns`)*  
> **Historical Firebase Project ID:** `gen-lang-client-0724282907` (`198729117190`)  
> **Named Firestore Database ID:** `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706`  
> **Historical Debug Keystore SHA-1:** `3E:4E:AC:B8:15:FC:C5:0C:0E:21:1F:23:77:D2:90:10:74:88:A3:86`  
> **Historical Debug Keystore SHA-256:** `FF:34:FB:29:D9:4A:64:E9:9B:FE:84:27:D2:D6:32:D6:0D:76:85:C5:04:6D:B0:67:3A:6B:C0:C4:15:90:79:EF`

---

## 1. Phase 10A — Release Keystore Generation & Signed Build Instructions

Release signing in `app/build.gradle.kts` (`signingConfigs.release`) reads external environment variables and **never** commits or hardcodes keystores or passwords:
- `KEYSTORE_PATH` (defaults to `${rootDir}/my-upload-key.jks` if unset)
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- `keyAlias = "upload"`

### Step 1: Generate Upload Keystore Outside the Repository
**Option A — `keytool` CLI:**
```bash
mkdir -p "$HOME/.android-keystores"
keytool -genkeypair -v \
  -keystore "$HOME/.android-keystores/voxcare-upload.jks" \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```
**Option B — Android Studio:**  
`Build -> Generate Signed App Bundle / APK... -> Create new...` with key alias `upload`, saving outside the Git checkout directory.

### Step 2: Inspect Upload Certificate SHA-1 & SHA-256 Fingerprints
```bash
keytool -list -v -keystore "$HOME/.android-keystores/voxcare-upload.jks" -alias upload
```
Register both the release **SHA-1** and **SHA-256** fingerprints in **Firebase Console -> Project `gen-lang-client-0724282907` -> Project Settings -> Android App (`com.aistudio.applet.owuhcs`)**, and download updated `google-services.json` if needed before Play Store distribution.

### Step 3: Build & Verify Signed Release APK / AAB
```bash
export KEYSTORE_PATH="$HOME/.android-keystores/voxcare-upload.jks"
export STORE_PASSWORD="<your-store-password>"
export KEY_PASSWORD="<your-key-password>"

gradle :app:assembleRelease
gradle :app:bundleRelease

# Verify APK signature and certificate digest (do NOT treat unsigned artifacts as production-ready)
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## 2. Phase 10B — Firebase Provisioning Status

Completed in this container against project **`gen-lang-client-0724282907`**:
- `app/google-services.json` generated for `com.aistudio.applet.owuhcs` with real API key, `mobilesdk_app_id`, OAuth Web Client ID (`client_type: 3`), and registered debug `certificate_hash` (`3e4eacb815fcc50c0e211f2377d290107488a386`).
- Cloud Firestore named database `ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706` provisioned and `firestore.rules` deployed via `DeployRules`.
- Firebase App Check (`ai_logic` + `recaptcha_site_key` in `res/values/firebase_applet_config.xml` + `configureAppCheck(this, intent)` in `MainActivity.onCreate()`) provisioned.
- Firebase AI Logic (`gemini-3.8-flash` in `VoxAiRepository`) provisioned.

**Remaining console action before Play Store release:** Register the **release upload keystore** SHA-1/SHA-256 in Firebase Console (`gen-lang-client-0724282907`) and enable Play Integrity enforcement in App Check for release builds.

---

## 3. Phase 10C — Physical Android Device Test Checklist

*(No ADB or physical device is connected inside this cloud build container; execute on a physical Android 10–15 device and record Pass/Fail.)*

| # | Area | Manual Steps | Expected Result | Status |
|---|---|---|---|---|
| 1 | Install & Cold Start | Install debug/signed APK via USB/Android Studio and launch | Splash -> Auth/Home with zero crash | `NOT VERIFIED` |
| 2 | Navigation & Back | Navigate Home -> Care Plan -> Voice Notes -> Reminders -> Settings -> Integration Status and use system Back | Backstack returns cleanly; `BackHandler` pops sub-screens | `NOT VERIFIED` |
| 3 | Google Sign-In | Tap **Sign in with Google** and pick a Google account | Credential Manager returns ID token; session persists | `NOT VERIFIED` |
| 4 | Mic Permission | Tap mic in Voice Assistant / Voice Notes; deny once, then allow | Rationale/denied banner shown on deny; recording starts on allow | `NOT VERIFIED` |
| 5 | Kannada ASR | Speak `"ಗಾಯ ಒಣಗಿದೆಯೇ?"` | Kannada script recognized and post-processed | `NOT VERIFIED` |
| 6 | Hindi ASR | Speak `"पट्टी कब बदलनी है?"` | Devanagari transcript captured cleanly | `NOT VERIFIED` |
| 7 | Indian English ASR | Speak `"When is my evening dressing change?"` | Accurate English transcript with zero truncation | `NOT VERIFIED` |
| 8 | Kanglish / Hinglish | Speak `"Nanna dressing evening 6 PM ge check madbeka?"` or `"Dressing dry rakhna hai na?"` | Language detector labels code-mix & preserves meaning | `NOT VERIFIED` |
| 9 | Android TTS Playback | Tap Listen on Care Step in English | Audible speech at selected speed (`0.75x`–`1.25x`) | `NOT VERIFIED` |
| 10 | Kannada & Hindi TTS Packs | Switch Voice Output Language to Kannada/Hindi and tap Test Voice | Plays native voice if pack installed, or shows clear missing-pack prompt + Settings link | `NOT VERIFIED` |
| 11 | Notification Delivery | Schedule a reminder 1–2 min ahead; allow `POST_NOTIFICATIONS` | Notification fires on time with lockscreen privacy setting honored | `NOT VERIFIED` |
| 12 | Reminder Cancellation | Toggle/delete reminder or revoke medication | `CareReminderScheduler.cancelReminder()` stops future alarm | `NOT VERIFIED` |
| 13 | Offline Care Plan Cache | Enable Airplane Mode; kill & reopen app | Last synced Care Plan renders from `OfflineCarePlanCache` with staleness banner | `NOT VERIFIED` |
| 14 | Offline Note Retry | Record/save Voice Note or Journal entry offline, then restore Wi-Fi | Queued in `OfflineNoteRetryQueue` and synced once online without duplicates | `NOT VERIFIED` |
| 15 | Nearby Care Redirect | Open Nearby Care -> tap Find Clinics / Open in Google Maps | Coarse location prompt; opens Google Maps URI without crash | `NOT VERIFIED` |
| 16 | Dark Mode | Switch Theme to Dark Mode in Settings | Proper contrast (`VoxDarkColorScheme`) across cards and charts | `NOT VERIFIED` |
| 17 | Large Text Mode | Enable Large Text Mode in Settings | `HomeShortcutTile` & cards expand without clipped Kannada/Hindi labels | `NOT VERIFIED` |
| 18 | High Contrast Mode | Enable High Contrast Mode in Settings | Borders and semantic badges remain crisp and legible | `NOT VERIFIED` |

---

## 4. Phase 10D — Live AI & Voice Backend Verification Checklist

1. **Live Gemini (`gemini-3.8-flash` via `Firebase.ai`):**
   - *Grounded question:* Ask `"When is my next dressing change?"` -> Verify reply cites exact saved Care Step time and clinician source.
   - *Missing information fallback:* Ask `"What surgical thread brand was used?"` -> Verify response matches `EXACT_MISSING_PLAN_FALLBACK`.
   - *Revoked care plan:* Revoke plan via Clinician Portal and ask a normal question -> Verify app blocks old instructions and refuses clinical advice without calling Gemini.
   - *Unverified Doctor's Advice / Medication:* Confirm unverified mentions are clearly flagged as unverified and Gemini never invents dosages or diagnoses wounds.
   - *Medical safety escalation:* Speak/type fever/pus/bleeding in English, Kannada (`ಜ್ವರ ಮತ್ತು ರಕ್ತ`), Hindi (`बुखार और मवाद`), Kanglish, or Hinglish -> Verify urgent escalation banner appears immediately.
2. **Remote ASR/TTS (`IndicConformer` / `Indic-Transcribe-Core` / `Maya 2`):**
   - Keep remote URL blank unless hosting `backend/main.py` with real `HF_TOKEN` and model weights; verify `/health/ready` via `Integration Status -> Verify Remote Backend` before assuming remote voice is active.

---

## 5. Phase 10E — Two-Account Fictional Patient & Clinician E2E Validation

Use two separate Google test accounts (`Patient Demo Account` and `Clinician Demo Account`; **zero real PHI**):
1. Patient signs in and records a `DOCTOR_ADVICE` voice note + `PATIENT_NOTE`.
2. Verify Clinician account **cannot** read patient notes prior to claiming a patient consent invite (`PERMISSION_DENIED`).
3. Patient generates Clinician Invite -> Clinician claims `clinicianPatientLinks/{patientUid}_{clinicianUid}` and marks Doctor's Advice `clinicianVerified = true`.
4. Clinician publishes Care Plan `v2.0` (`APPROVED`) -> Patient receives updated plan & steps automatically.
5. Clinician creates a `CLINICIAN_VERIFIED` medication prescription -> Patient confirms understanding (`patientUnderstood = true`) and schedules a reminder.
6. Clinician revokes the medication prescription -> Verify future scheduled alarms are cancelled cleanly.
7. Patient revokes Clinician Consent Link -> Verify Clinician loses read/write access immediately.

---

## 6. Phase 10F — Final 3–5 Minute Hackathon Demo Script (With Offline Fallback)

1. **Dashboard & Transparency (0:00–0:30):** Open **Settings -> Deployment & Integration Status** to show live Firebase configuration (`gen-lang-client-0724282907`), honest pending hardware/remote-voice badges, and **Demo Mode** toggle.
2. **Kannada Voice Interaction (0:30–1:15):** Open **Voice Assistant**, switch to Kannada (`ಕನ್ನಡ`), ask about evening dressing care (live Gemini if online; clearly switch to saved offline Care Plan steps if Wi-Fi drops).
3. **Bilingual Patient Note & Translation (1:15–1:55):** Open **Voice Notes**, show Kannada Patient Note + English translation & unverified badge on patient-recorded Doctor's Advice.
4. **Clinician Verification & Plan v2 (1:55–2:40):** Switch to **Clinician Portal**, verify Doctor's Advice and publish Care Plan `v2.0` (note: preloaded demo records display `"Sample data"` chip visibly).
5. **Medication Safety Gate & Reminder (2:40–3:20):** Show unverified `"Paracetamol 500mg (Sample Demo — Unverified Mention)"` blocked from scheduling vs clinician-verified medication reminder creation.
6. **Recovery Timeline & Nearby Care (3:20–4:00):** Open **Recovery Timeline** audit trail and **Nearby Care** external Google Maps clinic search redirect.
