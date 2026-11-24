# VoxCare — Android Implementation Guide

## 1. Application Entry Point & Navigation

- **Entry Point**: `com.example.MainActivity` calls `configureAppCheck(this, intent)` and `enableEdgeToEdge()`, restores `VoxThemeMode` via `VoxThemePrefs`, and hosts `VoxCareRoot`.
- **ViewModel**: `VoxCareViewModel` (instantiated via `viewModelFactory { initializer { ... } }`) manages `StateFlow` streams collected with `collectAsStateWithLifecycle()`.
- **Navigation**: Uses **Navigation Compose (`2.8.9`)** with `VoxRoutes` string constants and `BoxWithConstraints` adaptive `NavigationBar` / `NavigationRail` switching:
  - Auth & Onboarding (`AuthScreen`, `OnboardingScreen`)
  - Primary Tabs: Home (`HomeDashboardScreen`), Care Plan (`CarePlanScreen`), Notes (`VoiceNotesScreen`), Reminders (`RemindersScreen`), Profile (`ProfileScreen`)
  - Secondary Destinations: `VoiceAssistantScreen`, `CareJournalScreen`, `RecoveryTimelineScreen`, `PlanSharingAndCaregiverScreen`, `ClinicianPortalScreen`, `NearbyCareScreen`, `SettingsScreen`, `IntegrationStatusScreen`

## 2. Package Organization (`app/src/main/java/com/example/`)

| Package | Key Classes | Responsibility |
|---|---|---|
| `com.example` | `MainActivity.kt` | App shell, edge-to-edge scaffolding, navigation host, bottom bar |
| `com.example.auth` | `AuthScreen.kt`, `AuthHelpers.kt` | Credential Manager Google Sign-In (`GetSignInWithGoogleOption`), auto sign-in, config warning banner |
| `com.example.data.ai` | `VoxAiRepository.kt` | Gemini Q&A streaming, structured JSON voice notes, cross-lingual retrieval, clause negation, dosage guard |
| `com.example.data.config` | `VoxConfigValidator.kt` | Runtime verification of Firebase IDs, OAuth client, App Check, remote voice URL, environment mode |
| `com.example.data.firebase` | `VoxRepository.kt`, `AppCheckInit.kt`, `FirestoreErrorHandler.kt` | Cloud Firestore CRUD & snapshot listeners, App Check initialization, friendly error mapping |
| `com.example.data.local` | `VoxPreferences.kt`, `OfflineCarePlanCache.kt`, `OfflineNoteRetryQueue.kt` | SharedPreferences settings store, offline care-plan snapshot cache, pending note queue |
| `com.example.data.maps` | `NearbyCareService.kt`, `NearbyMapsGateway.kt` | Coarse location lookup (`FusedLocationProviderClient`) & external Google Maps `geo:` / `https:` launch |
| `com.example.data.model` | `VoxModels.kt` | `@Keep` `@IgnoreExtraProperties` Firestore models, `MedicationInstruction`, `VoiceNote`, `DemoSeedData`, `UiState` |
| `com.example.i18n` | `VoxLanguage.kt`, `VoxStrings.kt` | 23 scheduled Indian languages + English metadata, localized UI strings (`EN`, `HI`, `KN`), capability matrix |
| `com.example.notifications` | `CareReminderScheduler.kt`, `CareReminderReceiver.kt` | `AlarmManager` scheduling & privacy-aware `NotificationCompat` broadcast receiver |
| `com.example.ui.components` | `VoxComponents.kt`, `VoiceNoteCards.kt`, `ConditionComponents.kt` | Reusable M3 cards, chips, clinician-verification badges, audio consent indicators |
| `com.example.ui.screens` | 14 Jetpack Compose screen files | Full patient, caregiver, clinician, and diagnostic UI surfaces |
| `com.example.ui.theme` | `Theme.kt`, `Color.kt`, `Type.kt` | M3 color schemes (Light, Dark, High-Contrast Light/Dark), 13 script `FontFamily` mappings, elder typography |
| `com.example.viewmodel` | `VoxCareViewModel.kt` | Unidirectional UI state orchestration, offline fallback switching, safety gates |
| `com.example.voice` | `VoxVoiceManager.kt`, `VoxAsrProviders.kt`, `VoxTtsProviders.kt`, `VoxSpeechPostProcessor.kt`, `VoxLanguageDetector.kt`, `VoxSpeakerDiarization.kt`, `VoxSpeechAccuracyEvaluator.kt`, `ConsentedAudioStorage.kt` | Live speech recognition, TTS segmented playback, rule-based NLP/language pipelines, evaluation suite |

## 3. Multilingual Typography & Visual Assets

- **Typography (`Type.kt`)**: 14 locally bundled `.ttf` fonts in `res/font/` (`inter.ttf`, `noto_sans.ttf`, plus 12 regional Noto Sans script fonts covering Devanagari, Kannada, Bengali/Assamese, Tamil, Telugu, Malayalam, Gujarati, Gurmukhi, Odia, Arabic/Urdu/Kashmiri/Sindhi, Meetei Mayek, Ol Chiki). Non-English typography adds a `1.10x` line-height boost to prevent Indic vowel sign (`matra` / `ottakshara`) clipping, plus `1.18x` scale in Large Text mode.
- **Custom Adaptive Launcher Icon**: `res/drawable/voxcare_launcher_icon_1795521065507.jpg` paired with vector `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher*.xml`, and `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png`.
- **In-App Artwork**: `img_onboarding_care.jpg`, `img_care_banner.jpg`, `ic_voxcare_logo.jpg` in `res/drawable/`.

## 4. Permissions & Hardware Integration (`AndroidManifest.xml`)

| Permission | Protection Level | Usage & Play Policy Posture |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Normal (install-time) | Firebase Auth, Firestore, App Check, Gemini AI Logic |
| `RECORD_AUDIO` | Runtime (`RECORD_AUDIO`) | Requested interactively in Compose via `ActivityResultContracts.RequestPermission` for voice Q&A and note dictation |
| `POST_NOTIFICATIONS` | Runtime (Android 13+) | Scheduled wound-care and clinician-verified medication reminders |
| `ACCESS_COARSE_LOCATION` | Runtime | Optional nearby clinic/pharmacy lookup via external Maps intent (never requests fine/background location; never requests `READ_EXTERNAL_STORAGE` or broad media permissions) |
