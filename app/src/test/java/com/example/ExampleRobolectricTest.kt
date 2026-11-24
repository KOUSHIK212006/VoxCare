package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.VoxAiRepository
import com.example.data.model.DemoSeedData
import com.example.data.model.PatientProfile
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.VoxCareTheme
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
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name and firestore database id are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("VoxCare", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `concerning symptoms trigger escalation across languages`() {
        val aiRepo = VoxAiRepository()
        assertTrue(aiRepo.containsConcerningSymptoms("I have a fever and spreading redness"))
        assertTrue(aiRepo.containsConcerningSymptoms("ನನಗೆ ಜ್ವರ ಮತ್ತು ರಕ್ತ ಬರುತ್ತಿದೆ"))
        assertTrue(aiRepo.containsConcerningSymptoms("मुझे तेज बुखार और मवाद आ रहा है"))
        assertFalse(aiRepo.containsConcerningSymptoms("When is my next dressing change?"))
    }

    @Test
    fun `onboarding flow completes across all four steps without hardcoded personal defaults`() {
        var completedName = ""
        var completedLang = VoxLanguage.ENGLISH

        composeRule.setContent {
            VoxCareTheme {
                OnboardingScreen(
                    initialName = "",
                    initialLanguage = VoxLanguage.ENGLISH,
                    onCompleteOnboarding = { name, _, _, lang, _, _, _, cHealth, _, _ ->
                        if (cHealth) {
                            completedName = name
                            completedLang = lang
                        }
                    }
                )
            }
        }

        composeRule.onNodeWithTag("language_option_kn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Name starts blank (no fake defaults) so Next is disabled until patient types their name
        composeRule.onNodeWithTag("onboarding_patient_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_next_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("onboarding_patient_name_input").performTextInput("Ananya Sharma")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // Step 2 caregiver is optional and supports Skip for now
        composeRule.onNodeWithTag("onboarding_caregiver_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_caregiver_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("consent_health_data_checkbox").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Ananya Sharma", completedName)
        assertEquals(VoxLanguage.KANNADA, completedLang)
    }

    @Test
    fun `home dashboard renders streamlined voice-first hierarchy and shortcuts`() {
        var voiceOpened = false
        var voiceNotesOpened = false
        var nearbyCareOpened = false
        var settingsOpened = false

        composeRule.setContent {
            VoxCareTheme {
                HomeDashboardScreen(
                    language = VoxLanguage.ENGLISH,
                    profileState = UiState.Success(
                        PatientProfile(
                            userId = "test_uid",
                            patientName = "Ananya Sharma",
                            procedureType = "Post-Operative Knee Recovery",
                            preferredLanguage = "en",
                            onboardingDone = true
                        )
                    ),
                    carePlanMetaState = UiState.Success(DemoSeedData.sampleCarePlanMeta()),
                    careStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    remindersState = UiState.Success(DemoSeedData.sampleReminders()),
                    offlineSnapshot = null,
                    isUsingOfflineCache = false,
                    onOpenVoiceAssistant = { voiceOpened = true },
                    onOpenCarePlan = {},
                    onOpenVoiceNotes = { voiceNotesOpened = true },
                    onOpenReminders = {},
                    onOpenNearbyCare = { nearbyCareOpened = true },
                    onOpenSettings = { settingsOpened = true },
                    onOpenEmergencyHelp = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_settings_button").assertIsDisplayed().performClick()
        assertTrue(settingsOpened)

        composeRule.onNodeWithTag("home_voice_assistant_card").assertIsDisplayed().performClick()
        assertTrue(voiceOpened)

        composeRule.onNodeWithTag("home_quick_care_plan").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_voice_notes").assertIsDisplayed().performClick()
        assertTrue(voiceNotesOpened)

        composeRule.onNodeWithTag("home_quick_reminders").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_nearby_care").assertIsDisplayed().performClick()
        assertTrue(nearbyCareOpened)
    }
}
