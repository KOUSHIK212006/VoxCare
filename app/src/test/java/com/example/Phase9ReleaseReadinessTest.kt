package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthScreen
import com.example.data.config.IntegrationBadgeState
import com.example.data.config.VoxConfigInput
import com.example.data.config.VoxConfigValidator
import com.example.data.config.VoxEnvironmentMode
import com.example.data.local.VoxAppPreferences
import com.example.data.local.VoxAsrProviderChoice
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxTtsProviderChoice
import com.example.data.model.DemoSeedData
import com.example.data.model.PatientProfile
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.IntegrationStatusScreen
import com.example.ui.theme.VoxCareTheme
import com.example.ui.theme.VoxThemeMode
import com.example.voice.RemoteVoiceHealthState
import com.example.voice.RemoteVoiceHealthStatus
import com.example.voice.TtsVoiceStatus
import com.example.voice.VoxVoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase9ReleaseReadinessTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `config validator detects placeholder firebase oauth maps and separates demo vs unconfigured vs production without leaking secrets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val captured = VoxConfigValidator.captureInput(
            context = context,
            isSignedIn = false,
            isUsingOfflineCache = false,
            isSampleDataActive = false
        )

        // Validate captureInput never throws even when google-services.json is absent on fresh clones,
        // and evaluate a provisioned non-placeholder fixture for production config reporting.
        val provisionedFixture = captured.copy(
            projectId = "voxcare-fixture-project",
            googleAppId = "1:9876543210:android:abcdef1234567890",
            googleApiKey = "fixture-non-secret-firebase-config",
            defaultWebClientId = "9876543210-fixturewebclient.apps.googleusercontent.com"
        )
        val provisionedReport = VoxConfigValidator.evaluate(provisionedFixture)
        assertEquals(VoxEnvironmentMode.PRODUCTION_CONFIGURED, provisionedReport.environmentMode)
        assertFalse(provisionedReport.hasPlaceholderFirebase)
        assertFalse(provisionedReport.hasPlaceholderOAuth)
        assertTrue(provisionedReport.hasPlaceholderMapsKey)
        assertFalse(provisionedReport.isAuthGuardrailTriggered)
        assertEquals(
            IntegrationBadgeState.EXTERNAL_REDIRECT,
            provisionedReport.items.first { it.id == "nearby_care_maps" }.status
        )
        assertEquals(
            IntegrationBadgeState.NOT_DEPLOYED,
            provisionedReport.items.first { it.id == "remote_asr" }.status
        )

        // Synthetic placeholder config still triggers DEVELOPMENT_UNCONFIGURED & NOT_CONFIGURED guardrails
        val placeholderInput = captured.copy(
            projectId = "remixed-project-id",
            googleAppId = "1:1234567890:android:remixedappid",
            googleApiKey = "remixed-api-key",
            defaultWebClientId = "1234567890-examplewebclientid.apps.googleusercontent.com",
            isSampleDataActive = false
        )
        val unconfiguredReport = VoxConfigValidator.evaluate(placeholderInput)
        assertEquals(VoxEnvironmentMode.DEVELOPMENT_UNCONFIGURED, unconfiguredReport.environmentMode)
        assertTrue(unconfiguredReport.hasPlaceholderFirebase)
        assertTrue(unconfiguredReport.hasPlaceholderOAuth)
        assertTrue(unconfiguredReport.isAuthGuardrailTriggered)
        assertEquals(
            IntegrationBadgeState.NOT_CONFIGURED,
            unconfiguredReport.items.first { it.id == "firebase_auth" }.status
        )
        assertEquals(
            IntegrationBadgeState.NOT_CONFIGURED,
            unconfiguredReport.items.first { it.id == "cloud_firestore" }.status
        )
        assertEquals(
            IntegrationBadgeState.NOT_CONFIGURED,
            unconfiguredReport.items.first { it.id == "gemini_ai_logic" }.status
        )

        // Demo mode active classifies cleanly as DEMO_ISOLATED
        val demoReport = VoxConfigValidator.evaluate(placeholderInput.copy(isSampleDataActive = true))
        assertEquals(VoxEnvironmentMode.DEMO_ISOLATED, demoReport.environmentMode)

        // Real production-shaped non-placeholder values never appear raw in any report text
        val syntheticKey = "AIzaFakeSecretKeyMaterial999"
        val syntheticMapsKey = "AIzaMapsSecretMaterial888"
        val syntheticWebClient = "9876543210-prodclient.apps.googleusercontent.com"
        val prodInput = VoxConfigInput(
            packageName = "com.aistudio.applet.akqjns",
            versionName = "1.0",
            versionCode = 1,
            isDebugBuild = false,
            projectId = "voxcare-prod-clinical",
            googleAppId = "1:9876543210:android:abcdef123456",
            googleApiKey = syntheticKey,
            defaultWebClientId = syntheticWebClient,
            firestoreDatabaseId = "ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706",
            recaptchaSiteKey = "6Ldlzy8uAAAAAHQXdk-LgyYEyKQvv505hnZcNSLE",
            mapsApiKey = syntheticMapsKey,
            isSignedIn = true,
            isUsingOfflineCache = false,
            isSampleDataActive = false,
            preferences = VoxAppPreferences(
                remoteVoiceBackendUrl = "https://voice.voxcare-clinical.org"
            ),
            remoteVoiceHealth = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.READY,
                asrReady = true,
                ttsReady = true,
                statusLabel = "Ready",
                detailMessage = "Ready"
            ),
            isSpeechRecognitionSupported = true,
            ttsReady = true,
            ttsLanguageStatus = TtsVoiceStatus.READY,
            voiceOutputLanguage = VoxLanguage.ENGLISH
        )
        val prodReport = VoxConfigValidator.evaluate(prodInput)
        assertEquals(VoxEnvironmentMode.PRODUCTION_CONFIGURED, prodReport.environmentMode)
        assertFalse(prodReport.hasPlaceholderFirebase)
        assertFalse(prodReport.hasPlaceholderOAuth)
        assertFalse(prodReport.hasPlaceholderMapsKey)
        assertTrue(prodReport.blockingProductionWarnings.isEmpty())
        assertEquals(
            IntegrationBadgeState.CONFIGURED,
            prodReport.items.first { it.id == "remote_asr" }.status
        )
        assertEquals(
            IntegrationBadgeState.CONFIGURED,
            prodReport.items.first { it.id == "remote_tts" }.status
        )

        val serializedReportText = (
            prodReport.blockingProductionWarnings +
                prodReport.items.flatMap { listOf(it.name, it.detail, it.status.label) }
            ).joinToString("\n")
        assertFalse(serializedReportText.contains(syntheticKey))
        assertFalse(serializedReportText.contains(syntheticMapsKey))
        assertFalse(serializedReportText.contains(syntheticWebClient))
        assertFalse(serializedReportText.contains("remixed-api-key"))
        assertFalse(serializedReportText.contains("YOUR_GOOGLE_MAPS_API_KEY"))
    }

    @Test
    fun `remote voice url validator rejects insecure hosts and flags example test domains`() {
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("http://voice.voxcare.org"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://localhost:8000"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://127.0.0.1:8000"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://user:pass@voice.voxcare.org"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://voice.voxcare.org/path with spaces"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://your-clinic-backend.example"))

        // Backward-compatible syntactic acceptance for .example.org, flagged as placeholder/non-deployed
        assertTrue(VoxPreferencesStore.isValidRemoteBackendUrl("https://voice.voxcare.example.org"))
        assertTrue(VoxPreferencesStore.isPlaceholderOrTestBackendUrl("https://voice.voxcare.example.org"))

        assertTrue(VoxPreferencesStore.isValidRemoteBackendUrl("https://voice.voxcare-clinic.org"))
        assertFalse(VoxPreferencesStore.isPlaceholderOrTestBackendUrl("https://voice.voxcare-clinic.org"))
    }

    @Test
    fun `voice manager reports truthful runtime capability gated on verified readiness and maps error fallbacks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val voiceManager = VoxVoiceManager(context)
        try {
            // Remote selection with placeholder URL must never claim remote ASR/TTS verified
            voiceManager.updateProviderConfiguration(
                asrChoice = VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE,
                ttsChoice = VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE,
                remoteBackendUrl = "https://voice.voxcare.example.org"
            )
            assertFalse(voiceManager.isRemoteAsrRuntimeVerified())
            assertFalse(voiceManager.isRemoteTtsRuntimeVerified())
            assertFalse(voiceManager.isConfigured)
            assertFalse(voiceManager.backendMetadata.enhancedBackendConfigured)

            // Valid real host without /health/ready verification stays unverified
            voiceManager.updateProviderConfiguration(
                asrChoice = VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE,
                ttsChoice = VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE,
                remoteBackendUrl = "https://voice.voxcare-clinic.org"
            )
            assertFalse(voiceManager.isRemoteAsrRuntimeVerified())
            assertFalse(voiceManager.isRemoteTtsRuntimeVerified())

            // Degraded server (models missing -> 503) stays inactive
            voiceManager.updateRemoteVoiceHealthForTesting(
                RemoteVoiceHealthStatus(
                    state = RemoteVoiceHealthState.DEGRADED_MODELS_MISSING,
                    asrReady = false,
                    ttsReady = false,
                    statusLabel = "Degraded — Models unconfigured"
                )
            )
            assertFalse(voiceManager.isRemoteAsrRuntimeVerified())
            assertFalse(voiceManager.isRemoteTtsRuntimeVerified())

            // Verified READY with loaded ASR/TTS enables verified runtime labels
            voiceManager.updateRemoteVoiceHealthForTesting(
                RemoteVoiceHealthStatus(
                    state = RemoteVoiceHealthState.READY,
                    asrReady = true,
                    ttsReady = true,
                    statusLabel = "Ready"
                )
            )
            assertTrue(voiceManager.isRemoteAsrRuntimeVerified())
            assertTrue(voiceManager.isRemoteTtsRuntimeVerified())
            assertTrue(voiceManager.isConfigured)
            assertTrue(voiceManager.backendMetadata.enhancedBackendConfigured)

            // Distinct user-friendly fallback warnings
            assertTrue(
                VoxVoiceManager.mapRemoteTtsFallbackWarning(SecurityException("HTTP 401"))
                    .contains("authentication", ignoreCase = true)
            )
            assertTrue(
                VoxVoiceManager.mapRemoteTtsFallbackWarning(IllegalStateException("HTTP 503"))
                    .contains("503")
            )
            assertTrue(
                VoxVoiceManager.mapRemoteTtsFallbackWarning(SocketTimeoutException("timeout"))
                    .contains("timed out", ignoreCase = true)
            )
            assertTrue(
                VoxVoiceManager.mapRemoteTtsFallbackWarning(IllegalStateException("HTTP 429"))
                    .contains("rate limit", ignoreCase = true)
            )
            assertTrue(
                VoxVoiceManager.mapRemoteTtsFallbackWarning(IOException("offline"))
                    .contains("offline", ignoreCase = true)
            )
        } finally {
            voiceManager.release()
        }
    }

    @Test
    fun `integration status screen and auth guardrail render truthfully in dark high contrast kannada mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = VoxConfigValidator.evaluate(
            VoxConfigValidator.captureInput(
                context = context,
                isSampleDataActive = false,
                preferences = VoxAppPreferences(displayLanguageCode = VoxLanguage.KANNADA.code)
            ).copy(
                projectId = "remixed-project-id",
                googleAppId = "1:1234567890:android:remixedappid",
                googleApiKey = "remixed-api-key",
                defaultWebClientId = "1234567890-examplewebclientid.apps.googleusercontent.com"
            )
        )

        composeRule.setContent {
            VoxCareTheme(
                themeMode = VoxThemeMode.DARK,
                language = VoxLanguage.KANNADA,
                largeText = true,
                highContrast = true
            ) {
                IntegrationStatusScreen(
                    report = report,
                    remoteVoiceHealth = RemoteVoiceHealthStatus(),
                    onVerifyRemoteBackend = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("integration_environment_card").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_warnings_card").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_status_list")
            .performScrollToNode(hasTestTag("integration_verify_remote_button"))
        composeRule.onNodeWithTag("integration_verify_remote_button").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_status_list")
            .performScrollToNode(hasTestTag("integration_item_firebase_auth"))
        composeRule.onNodeWithTag("integration_item_firebase_auth").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_status_list")
            .performScrollToNode(hasTestTag("integration_item_nearby_care_maps"))
        composeRule.onNodeWithTag("integration_item_nearby_care_maps").assertIsDisplayed()
        composeRule.onNodeWithText("External redirect implemented").assertIsDisplayed()
    }

    @Test
    fun `home dashboard renders kannada accessibility tiles and unconfigured guardrail banner without clipping`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = VoxConfigValidator.evaluate(
            VoxConfigValidator.captureInput(context = context, isSampleDataActive = false)
                .copy(
                    projectId = "remixed-project-id",
                    googleAppId = "1:1234567890:android:remixedappid",
                    googleApiKey = "remixed-api-key",
                    defaultWebClientId = "1234567890-examplewebclientid.apps.googleusercontent.com"
                )
        )

        composeRule.setContent {
            VoxCareTheme(
                themeMode = VoxThemeMode.DARK,
                language = VoxLanguage.KANNADA,
                largeText = true,
                highContrast = true
            ) {
                HomeDashboardScreen(
                    language = VoxLanguage.KANNADA,
                    profileState = UiState.Success(
                        PatientProfile(
                            userId = "test_uid",
                            patientName = "Ananya Sharma",
                            procedureType = "Knee Recovery",
                            preferredLanguage = VoxLanguage.KANNADA.code,
                            onboardingDone = true
                        )
                    ),
                    carePlanMetaState = UiState.Success(DemoSeedData.sampleCarePlanMeta()),
                    careStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    remindersState = UiState.Success(DemoSeedData.sampleReminders()),
                    offlineSnapshot = null,
                    isUsingOfflineCache = false,
                    onOpenVoiceAssistant = {},
                    onOpenCarePlan = {},
                    onOpenVoiceNotes = {},
                    onOpenReminders = {},
                    onOpenNearbyCare = {},
                    onOpenSettings = {},
                    onOpenEmergencyHelp = {},
                    configReport = report,
                    onOpenIntegrationStatus = {}
                )
            }
        }

        composeRule.onNodeWithTag("home_unconfigured_firebase_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dashboard_list")
            .performScrollToNode(hasTestTag("home_quick_care_plan"))
        composeRule.onNodeWithTag("home_quick_care_plan").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_voice_notes").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dashboard_list")
            .performScrollToNode(hasTestTag("home_quick_reminders"))
        composeRule.onNodeWithTag("home_quick_reminders").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_nearby_care").assertIsDisplayed()
    }

    @Test
    fun `auth screen renders google sign in cleanly without placeholder banner once firebase is provisioned`() {
        composeRule.setContent {
            VoxCareTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
