# VoxCare — Complete Project Structure

```text
.
├── .env.example                                  # Secrets Gradle Plugin template (MAPS_API_KEY placeholder)
├── .gitignore                                    # Excludes .env, keystores, audio, build artifacts, Python venv
├── README.md                                     # Root project overview, setup, testing & architecture guide
├── build.gradle.kts                              # Root Gradle build script
├── settings.gradle.kts                           # Gradle settings (rootProject.name = "VoxCare")
├── gradle.properties                             # JVM / AndroidX Gradle properties
├── firestore.rules                               # Zero-trust Firestore security rules (970 lines)
├── firestore.test.js                             # Local Firestore rules Node test harness
├── firebase.json                                 # Firebase CLI / emulator & rules config
├── firebase-blueprint.json                       # Schema blueprint metadata
├── metadata.json                                 # AI Studio platform identity (VoxCare + Gemini capability)
├── gradle/
│   └── libs.versions.toml                        # Centralized Gradle Version Catalog
├── docs/
│   └── technical/                                # Phase 13 technical documentation suite (10 files)
│       ├── SYSTEM_ARCHITECTURE.md
│       ├── DATA_FLOW.md
│       ├── AI_MODEL_CATALOG.md
│       ├── BACKEND_AND_API.md
│       ├── FIREBASE_AND_DATABASE.md
│       ├── ANDROID_IMPLEMENTATION.md
│       ├── SECURITY_AND_CLINICAL_SAFETY.md
│       ├── TESTING_AND_PERFORMANCE.md
│       ├── PROJECT_STRUCTURE.md
│       └── TECH_STACK.md
├── backend/                                      # Optional FastAPI GPU speech microservice (NOT DEPLOYED)
│   ├── .env.example
│   ├── Dockerfile
│   ├── README.md
│   ├── main.py                                   # FastAPI routes & VoiceBackendController
│   ├── security.py                               # Firebase ID token, App Check, rate limiter, upload validator
│   ├── asr_service.py                            # Hugging Face IndicConformer / Indic-Transcribe-Core loader
│   ├── tts_service.py                            # Hugging Face Maya2 Native TTS loader
│   ├── requirements.txt
│   ├── requirements-test.txt
│   ├── setup_test_env.sh
│   └── tests/
│       └── test_backend_api.py                   # 9 Python unittest cases
└── app/
    ├── build.gradle.kts                          # App module config (applicationId = com.aistudio.applet.akqjns)
    ├── google-services.json                      # Local provisioned Firebase config (gitignored; obtain from Firebase Console)
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml               # Least-privilege permissions & launcher activity
        │   ├── java/com/example/
        │   │   ├── MainActivity.kt               # Single-activity Compose host & NavHost
        │   │   ├── auth/
        │   │   │   ├── AuthHelpers.kt            # CredentialManager Google Sign-In + FirebaseAuth
        │   │   │   └── AuthScreen.kt             # Sign-in UI + config guardrail banner
        │   │   ├── data/
        │   │   │   ├── ai/VoxAiRepository.kt     # Gemini streaming Q&A, structured JSON notes, RAG & safety
        │   │   │   ├── config/VoxConfigValidator.kt
        │   │   │   ├── firebase/
        │   │   │   │   ├── AppCheckInit.kt
        │   │   │   │   ├── FirestoreErrorHandler.kt
        │   │   │   │   └── VoxRepository.kt
        │   │   │   ├── local/
        │   │   │   │   ├── OfflineCarePlanCache.kt
        │   │   │   │   ├── OfflineNoteRetryQueue.kt
        │   │   │   │   └── VoxPreferences.kt
        │   │   │   ├── maps/
        │   │   │   │   ├── NearbyCareService.kt
        │   │   │   │   └── NearbyMapsGateway.kt
        │   │   │   └── model/VoxModels.kt
        │   │   ├── i18n/
        │   │   │   ├── VoxLanguage.kt
        │   │   │   └── VoxStrings.kt
        │   │   ├── notifications/
        │   │   │   ├── CareReminderReceiver.kt
        │   │   │   └── CareReminderScheduler.kt
        │   │   ├── ui/
        │   │   │   ├── components/
        │   │   │   │   ├── ConditionComponents.kt
        │   │   │   │   ├── VoiceNoteCards.kt
        │   │   │   │   └── VoxComponents.kt
        │   │   │   ├── screens/
        │   │   │   │   ├── CareJournalScreen.kt
        │   │   │   │   ├── CarePlanScreen.kt
        │   │   │   │   ├── ClinicianPortalScreen.kt
        │   │   │   │   ├── HomeDashboardScreen.kt
        │   │   │   │   ├── IntegrationStatusScreen.kt
        │   │   │   │   ├── NearbyCareScreen.kt
        │   │   │   │   ├── OnboardingScreen.kt
        │   │   │   │   ├── PlanSharingAndCaregiverScreen.kt
        │   │   │   │   ├── ProfileScreen.kt
        │   │   │   │   ├── RecoveryTimelineScreen.kt
        │   │   │   │   ├── RemindersScreen.kt
        │   │   │   │   ├── SettingsScreen.kt
        │   │   │   │   ├── VoiceAssistantScreen.kt
        │   │   │   │   └── VoiceNotesScreen.kt
        │   │   │   └── theme/
        │   │   │       ├── Color.kt
        │   │   │       ├── Theme.kt
        │   │   │       └── Type.kt
        │   │   ├── viewmodel/VoxCareViewModel.kt
        │   │   └── voice/
        │   │       ├── ConsentedAudioStorage.kt
        │   │       ├── VoxAsrProviders.kt
        │   │       ├── VoxLanguageDetector.kt
        │   │       ├── VoxSpeakerDiarization.kt
        │   │       ├── VoxSpeechAccuracyEvaluator.kt
        │   │       ├── VoxSpeechPostProcessor.kt
        │   │       ├── VoxTtsProviders.kt
        │   │       └── VoxVoiceManager.kt
        │   └── res/
        │       ├── drawable/                     # Adaptive icon layers + app illustrations
        │       ├── font/                         # 14 bundled Inter & Noto Sans fonts (.ttf)
        │       ├── mipmap-*/                     # Adaptive XML + PNG32 launcher icons (mdpi..xxxhdpi)
        │       ├── values/                       # strings.xml, themes.xml, firebase_applet_config.xml
        │       └── xml/                          # backup_rules.xml, data_extraction_rules.xml
        ├── test/java/com/example/                # Local JVM + Robolectric test suite (10 files)
        │   ├── ExampleRobolectricTest.kt
        │   ├── ExampleUnitTest.kt
        │   ├── MultilingualVoiceEvaluationTest.kt
        │   ├── NearbyCareRedirectionTest.kt
        │   ├── Phase8ValidationRegressionTest.kt
        │   ├── Phase9ReleaseReadinessTest.kt
        │   ├── Phase10IntegrationValidationTest.kt
        │   ├── Phase13OptimizationTest.kt
        │   ├── SpeechAccuracyEvaluationTest.kt
        │   └── VoxCareEndToEndFlowsTest.kt
        └── androidTest/java/com/example/
            └── ExampleInstrumentedTest.kt
```
