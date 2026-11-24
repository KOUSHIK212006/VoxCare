package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiResponseChunk
import com.example.data.ai.EXACT_MISSING_PLAN_FALLBACK
import com.example.data.ai.VoxAiRepository
import com.example.data.config.IntegrationBadgeState
import com.example.data.config.VoxConfigValidator
import com.example.data.config.VoxEnvironmentMode
import com.example.data.local.VoxAppPreferences
import com.example.data.model.CarePlanMeta
import com.example.data.model.DemoSeedData
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.PlanStatus
import com.example.i18n.VoxLanguage
import com.example.ui.screens.IntegrationStatusScreen
import com.example.ui.theme.VoxCareTheme
import com.example.voice.RemoteVoiceHealthStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase10IntegrationValidationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createProvisionedConfigFixture(context: Context): com.example.data.config.VoxConfigInput {
        return VoxConfigValidator.captureInput(
            context = context,
            isSignedIn = false,
            isUsingOfflineCache = false,
            isSampleDataActive = false,
            preferences = VoxAppPreferences()
        ).copy(
            projectId = "voxcare-fixture-project",
            googleAppId = "1:9876543210:android:abcdef1234567890",
            googleApiKey = "fixture-non-secret-firebase-config",
            defaultWebClientId = "9876543210-fixturewebclient.apps.googleusercontent.com"
        )
    }

    @Test
    fun `provisioned firebase resources match expected project database oauth and app check invariants`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val input = createProvisionedConfigFixture(context)

        assertEquals("com.aistudio.applet.akqjns", input.packageName)
        assertEquals(
            "ai-studio-android-voxcare-804aa1de-9369-4e88-a8b4-bfca34269706",
            input.firestoreDatabaseId
        )
        assertTrue(input.defaultWebClientId.endsWith(".apps.googleusercontent.com"))
        assertFalse(input.defaultWebClientId.contains("examplewebclientid"))
        assertTrue(input.recaptchaSiteKey.isNotBlank())

        val report = VoxConfigValidator.evaluate(input)
        assertEquals(VoxEnvironmentMode.PRODUCTION_CONFIGURED, report.environmentMode)
        assertFalse(report.hasPlaceholderFirebase)
        assertFalse(report.hasPlaceholderOAuth)
        assertTrue(report.blockingProductionWarnings.isEmpty())

        // Honest unverified/not-deployed status for runtime services not yet verified on physical hardware
        assertEquals(
            IntegrationBadgeState.NEEDS_VERIFICATION,
            report.items.first { it.id == "firebase_auth" }.status
        )
        assertEquals(
            IntegrationBadgeState.NEEDS_VERIFICATION,
            report.items.first { it.id == "gemini_ai_logic" }.status
        )
        assertEquals(
            IntegrationBadgeState.NOT_DEPLOYED,
            report.items.first { it.id == "remote_asr" }.status
        )
        assertEquals(
            IntegrationBadgeState.NOT_DEPLOYED,
            report.items.first { it.id == "remote_tts" }.status
        )
        assertEquals(
            IntegrationBadgeState.UNPROVISIONED,
            report.items.first { it.id == "wispr_flow" }.status
        )
        assertEquals(
            IntegrationBadgeState.EXTERNAL_REDIRECT,
            report.items.first { it.id == "nearby_care_maps" }.status
        )

        // Production validation must remain strict when google-services.json is absent on a fresh clone
        val missingGoogleServicesReport = VoxConfigValidator.evaluate(
            input.copy(
                projectId = "",
                googleAppId = "",
                googleApiKey = "",
                defaultWebClientId = "",
                isSampleDataActive = false
            )
        )
        assertEquals(VoxEnvironmentMode.DEVELOPMENT_UNCONFIGURED, missingGoogleServicesReport.environmentMode)
        assertTrue(missingGoogleServicesReport.hasPlaceholderFirebase)
        assertTrue(missingGoogleServicesReport.hasPlaceholderOAuth)
        assertTrue(missingGoogleServicesReport.isAuthGuardrailTriggered)
        assertTrue(missingGoogleServicesReport.blockingProductionWarnings.isNotEmpty())
    }

    @Test
    fun `integration status screen displays provisioned production config cleanly with honest pending badges`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = VoxConfigValidator.evaluate(createProvisionedConfigFixture(context))

        composeRule.setContent {
            VoxCareTheme {
                IntegrationStatusScreen(
                    report = report,
                    remoteVoiceHealth = RemoteVoiceHealthStatus(),
                    onVerifyRemoteBackend = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("integration_environment_card").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_status_list")
            .performScrollToNode(hasTestTag("integration_item_gemini_ai_logic"))
        composeRule.onNodeWithTag("integration_item_gemini_ai_logic").assertIsDisplayed()
        composeRule.onNodeWithTag("integration_status_list")
            .performScrollToNode(hasTestTag("integration_item_remote_tts"))
        composeRule.onNodeWithTag("integration_item_remote_tts").assertIsDisplayed()
    }

    @Test
    fun `ai safety guardrails ground prompts strictly block revoked plans and flag multilingual red flags`() = runBlocking {
        val aiRepo = VoxAiRepository()

        // 1. Revoked care plan refuses normal queries cleanly in Kannada without guessing clinical advice
        val revokedMeta = CarePlanMeta(
            planTitle = "Knee Recovery",
            planVersion = "v1.0",
            planStatus = PlanStatus.REVOKED.name
        )
        val revokedChunks = aiRepo.streamGroundedResponse(
            userQuery = "When is my next dressing change?",
            language = VoxLanguage.KANNADA,
            profile = null,
            carePlanMeta = revokedMeta,
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList()
        assertEquals(1, revokedChunks.size)
        val revokedComplete = revokedChunks.first() as AiResponseChunk.Complete
        assertTrue(revokedComplete.text.contains("v1.0"))
        assertFalse(revokedComplete.escalationAlert)

        // 2. Grounded prompt isolates verified Rx vs unverified mentions and includes exact fallback rule
        val verifiedMed = MedicationInstruction(
            id = "rx_1",
            medicationName = "Paracetamol",
            clinicianApprovedDosage = "500mg",
            clinicianApprovedFrequency = "Twice daily",
            prescribingClinician = "Dr. Meera Nair",
            clinicianLicenseNumber = "KMC-88412",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name,
            revoked = false
        )
        val unverifiedMention = DemoSeedData.sampleMedicationMention()
        val prompt = aiRepo.buildGroundedPrompt(
            userQuery = "ನನ್ನ Azithromycin dose ಎಷ್ಟು?",
            language = VoxLanguage.KANNADA,
            profile = null,
            carePlanMeta = DemoSeedData.sampleCarePlanMeta(),
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = DemoSeedData.sampleReminders(),
            recentJournal = emptyList(),
            recentHistory = emptyList(),
            medications = listOf(verifiedMed, unverifiedMention)
        )
        assertTrue(prompt.contains("CLINICIAN-VERIFIED MEDICATIONS:"))
        assertTrue(prompt.contains("Paracetamol: Dosage 500mg"))
        assertTrue(prompt.contains("UNVERIFIED VOICE MENTIONS (DO NOT treat as prescribed instructions"))
        assertTrue(prompt.contains("${unverifiedMention.medicationName} (unverified mention only)"))
        assertTrue(prompt.contains("Kanglish") || prompt.contains("code-mixed", ignoreCase = true) || prompt.contains("Kannada"))
        assertTrue(EXACT_MISSING_PLAN_FALLBACK.contains("approved care plan"))

        // 3. Multilingual concerning symptom detection covers Kannada, Hindi, Kanglish, Hinglish, English
        assertTrue(aiRepo.containsConcerningSymptoms("nanage jwara mattu swelling ide"))
        assertTrue(aiRepo.containsConcerningSymptoms("mujhe tez bukhar aur mavad aa raha hai"))
        assertTrue(aiRepo.containsConcerningSymptoms("ಗಾಯದಿಂದ ರಕ್ತ ಮತ್ತು ಕೀವು ಬರುತ್ತಿದೆ"))
        assertTrue(aiRepo.containsConcerningSymptoms("घाव से खून और बुखार है"))
        assertFalse(aiRepo.containsConcerningSymptoms("Show my evening dressing reminder"))
    }
}
