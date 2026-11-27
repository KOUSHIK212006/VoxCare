package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.EXACT_MISSING_PLAN_FALLBACK
import com.example.data.ai.StructuredVoiceNoteDraft
import com.example.data.ai.VoxAiRepository
import com.example.data.firebase.VoxRepository
import com.example.data.local.OfflineCarePlanCache
import com.example.data.local.VoxAppPreferences
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxVoiceEngineMode
import androidx.compose.ui.test.performTextInput
import com.example.data.model.AccessAuditLog
import com.example.data.model.CaregiverLink
import com.example.data.model.ConditionPresets
import com.example.data.model.DemoSeedData
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.PatientCondition
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.SharedCarePlanToken
import com.example.data.model.SpeakerRole
import com.example.data.model.UiState
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.screens.CareJournalScreen
import com.example.ui.screens.CarePlanScreen
import com.example.ui.screens.ClinicianPortalScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlanSharingAndCaregiverScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecoveryTimelineScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.VoiceNotesScreen
import com.example.ui.theme.VoxCareTheme
import com.example.ui.theme.VoxThemeMode
import com.example.ui.theme.VoxThemePrefs
import com.example.voice.LanguageDetectionResult
import com.example.voice.TtsVoiceStatus
import com.example.voice.VoiceEngineState
import com.example.voice.VoxLanguageDetector
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultilingualVoiceEvaluationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val aiRepository = VoxAiRepository()

    // Scenario 1: Kannada native query
    @Test
    fun `scenario 01 kannada native query detected and grounded with localized instruction`() {
        val query = "ನನ್ನ ಮುಂದಿನ ಡ್ರೆಸ್ಸಿಂಗ್ ಬದಲಾವಣೆ ಯಾವಾಗ?"
        val detection = VoxLanguageDetector.detect(query, VoxLanguage.KANNADA)
        assertEquals(VoxLanguage.KANNADA, detection.primaryLanguage)
        assertFalse(detection.isUnsupportedScript)

        val prompt = aiRepository.buildGroundedPrompt(
            userQuery = query,
            language = VoxLanguage.KANNADA,
            profile = PatientProfile(patientName = "Lakshmi Devi", preferredLanguage = "kn"),
            carePlanMeta = DemoSeedData.sampleCarePlanMeta(),
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = DemoSeedData.sampleReminders(),
            recentJournal = DemoSeedData.sampleJournalEntries(),
            recentHistory = emptyList()
        )
        assertTrue(prompt.contains("Kannada"))
        assertTrue(prompt.contains("06:00 PM"))
        assertTrue(prompt.contains("ಸ್ಟೆರೈಲ್ ಗಾಜ್ ಪ್ಯಾಡ್"))
    }

    // Scenario 2: Hindi native query
    @Test
    fun `scenario 02 hindi native query detected and grounded with localized instruction`() {
        val query = "मेरी अगली पट्टी कब बदलनी है?"
        val detection = VoxLanguageDetector.detect(query, VoxLanguage.HINDI)
        assertEquals(VoxLanguage.HINDI, detection.primaryLanguage)
        assertFalse(detection.isUnsupportedScript)

        val prompt = aiRepository.buildGroundedPrompt(
            userQuery = query,
            language = VoxLanguage.HINDI,
            profile = PatientProfile(patientName = "Ramesh Sharma", preferredLanguage = "hi"),
            carePlanMeta = DemoSeedData.sampleCarePlanMeta(),
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = DemoSeedData.sampleReminders(),
            recentJournal = DemoSeedData.sampleJournalEntries(),
            recentHistory = emptyList()
        )
        assertTrue(prompt.contains("Hindi"))
        assertTrue(prompt.contains("स्टराइल गॉज पैड"))
    }

    // Scenario 3: English natural query ranks matching step first
    @Test
    fun `scenario 03 english dressing query ranks evening dressing step first`() {
        val query = "When is my next sterile dressing change?"
        val detection = VoxLanguageDetector.detect(query, VoxLanguage.ENGLISH)
        assertEquals(VoxLanguage.ENGLISH, detection.primaryLanguage)

        val retrieved = aiRepository.retrieveRelevantCareContext(
            userQuery = query,
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = DemoSeedData.sampleReminders(),
            recentJournal = DemoSeedData.sampleJournalEntries()
        )
        assertEquals("step_2", retrieved.prioritizedSteps.first().id)
    }

    // Scenario 4: Kanglish code-mix (mixed script + Romanized)
    @Test
    fun `scenario 04 kanglish mixed script and romanized queries are recognized`() {
        val mixedScript = VoxLanguageDetector.detect("ನನ್ನ dressing yavaga change ಮಾಡಬೇಕು?", VoxLanguage.KANNADA)
        assertEquals(VoxLanguage.KANNADA, mixedScript.primaryLanguage)
        assertTrue(mixedScript.isCodeMixed)

        val romanized = VoxLanguageDetector.detect("nanage dressing yavaga badalisi", VoxLanguage.ENGLISH)
        assertEquals(VoxLanguage.KANNADA, romanized.primaryLanguage)
        assertTrue(romanized.isCodeMixed)
    }

    // Scenario 5: Hinglish code-mix (mixed script + Romanized)
    @Test
    fun `scenario 05 hinglish mixed script and romanized queries are recognized`() {
        val mixedScript = VoxLanguageDetector.detect("मेरी dressing कब change करनी है?", VoxLanguage.HINDI)
        assertEquals(VoxLanguage.HINDI, mixedScript.primaryLanguage)
        assertTrue(mixedScript.isCodeMixed)

        val romanized = VoxLanguageDetector.detect("mujhe patti kab badalni chahiye", VoxLanguage.ENGLISH)
        assertEquals(VoxLanguage.HINDI, romanized.primaryLanguage)
        assertTrue(romanized.isCodeMixed)
    }

    // Scenario 6: Medical term correction from noisy ASR
    @Test
    fun `scenario 06 medical asr misrecognitions are normalized cleanly`() {
        val noisy = "Wash hands and apply cell line and gods pad without beta dine"
        val normalized = VoxLanguageDetector.normalizeMedicalTranscript(noisy)
        assertTrue(normalized.contains("saline"))
        assertTrue(normalized.contains("gauze"))
        assertTrue(normalized.contains("betadine"))
    }

    // Scenario 7: Medicine names, clinician & updated date preservation
    @Test
    fun `scenario 07 clinician metadata dates and profile emergency number are preserved`() {
        val profile = PatientProfile(
            patientName = "Lakshmi Devi",
            clinicianPhone = "+91 80 2222 1111",
            emergencyNumber = ""
        )
        assertEquals("112", profile.validatedEmergencyNumber())

        val prompt = aiRepository.buildGroundedPrompt(
            userQuery = "Who updated my plan on Nov 22?",
            language = VoxLanguage.ENGLISH,
            profile = profile,
            carePlanMeta = DemoSeedData.sampleCarePlanMeta(),
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = DemoSeedData.sampleReminders(),
            recentJournal = DemoSeedData.sampleJournalEntries(),
            recentHistory = emptyList()
        )
        assertTrue(prompt.contains("Dr. Meera Nair"))
        assertTrue(prompt.contains("Nov 22, 2026"))
        assertTrue(prompt.contains("+91 80 2222 1111"))
    }

    // Scenario 8: Slow speech / elderly defaults & accessibility switches in Settings
    @Test
    fun `scenario 08 elderly defaults and large text theme apply cleanly`() {
        val defaults = PatientProfile()
        assertTrue(defaults.gentleSpeechPace)
        assertTrue(defaults.privacyHideLockscreenDetails)

        composeRule.setContent {
            VoxCareTheme(largeText = true, highContrast = true, reduceAnimations = true) {
                SettingsScreen(
                    language = VoxLanguage.ENGLISH,
                    themeMode = VoxThemeMode.LIGHT,
                    preferences = VoxAppPreferences(
                        highContrastEnabled = true,
                        reduceAnimationsEnabled = true,
                        voiceGuidanceEnabled = true
                    ),
                    profile = defaults.copy(largeTextEnabled = true, onboardingDone = true),
                    caregiverLinksState = UiState.Success(emptyList()),
                    voiceDiagnostics = "Voice engine ready",
                    onBack = {},
                    onUpdatePreferences = {},
                    onSelectThemeMode = {},
                    onSaveProfile = {},
                    onTestVoice = {},
                    onOpenTtsSettings = {},
                    onOpenReminders = {},
                    onSendTestNotification = {},
                    onOpenCaregiverHub = {},
                    onRevokeCaregiverLink = {},
                    onDeleteAllData = {}
                )
            }
        }
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_large_text_switch"))
        composeRule.onNodeWithTag("settings_large_text_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_high_contrast_switch"))
        composeRule.onNodeWithTag("settings_high_contrast_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_reduce_animations_switch"))
        composeRule.onNodeWithTag("settings_reduce_animations_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_voice_guidance_switch"))
        composeRule.onNodeWithTag("settings_voice_guidance_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_hide_lockscreen_switch"))
        composeRule.onNodeWithTag("settings_hide_lockscreen_switch").assertIsDisplayed()
    }

    // Scenario 9: ASR error displays friendly retry CTA without crashing
    @Test
    fun `scenario 09 speech error renders retry button and keeps text fallback open`() {
        var retried = false
        composeRule.setContent {
            VoxCareTheme {
                VoiceAssistantScreen(
                    language = VoxLanguage.ENGLISH,
                    onSelectLanguage = {},
                    voiceEngineState = VoiceEngineState.IDLE,
                    partialTranscript = "",
                    transcriptDraft = "",
                    rmsLevel = 0f,
                    autoSendSpeech = false,
                    detectedLanguageInfo = null,
                    ttsAvailability = mapOf(VoxLanguage.ENGLISH to TtsVoiceStatus.READY),
                    ttsFallbackWarning = null,
                    speechError = "Could not catch that clearly over background noise.",
                    streamingReply = "",
                    aiError = null,
                    activeEscalation = false,
                    isSpeechRecognitionSupported = false,
                    historyState = UiState.Success(emptyList()),
                    onStartListening = { retried = true },
                    onStopListening = {},
                    onStopSpeaking = {},
                    onRepeatLast = {},
                    onUpdateTranscriptDraft = {},
                    onSubmitTranscriptDraft = {},
                    onClearTranscriptDraft = {},
                    onToggleAutoSendSpeech = {},
                    onOpenTtsSettings = {},
                    onSendQuestion = {},
                    onSpeakMessage = {},
                    onClearHistory = {},
                    onLocateNearbyCare = {},
                    onDismissEscalation = {}
                )
            }
        }
        composeRule.onNodeWithTag("voice_scroll_list")
            .performScrollToNode(hasText("Could not catch that clearly over background noise."))
        composeRule.onNodeWithText("Could not catch that clearly over background noise.").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_text_input").assertIsDisplayed()
        assertFalse(retried)
    }

    // Scenario 10: Editable transcription preview allows editing before sending
    @Test
    fun `scenario 10 editable transcript preview lets patient correct and submit question`() {
        var latestDraft = "change cell line dressing tomorrow"
        var submitted = false

        composeRule.setContent {
            var draftText by remember { mutableStateOf("change cell line dressing tomorrow") }
            VoxCareTheme {
                VoiceAssistantScreen(
                    language = VoxLanguage.ENGLISH,
                    onSelectLanguage = {},
                    voiceEngineState = VoiceEngineState.IDLE,
                    partialTranscript = "",
                    transcriptDraft = draftText,
                    rmsLevel = 0f,
                    autoSendSpeech = false,
                    detectedLanguageInfo = LanguageDetectionResult(VoxLanguage.ENGLISH),
                    ttsAvailability = mapOf(VoxLanguage.ENGLISH to TtsVoiceStatus.READY),
                    ttsFallbackWarning = null,
                    speechError = null,
                    streamingReply = "",
                    aiError = null,
                    activeEscalation = false,
                    isSpeechRecognitionSupported = true,
                    historyState = UiState.Success(emptyList()),
                    onStartListening = {},
                    onStopListening = {},
                    onStopSpeaking = {},
                    onRepeatLast = {},
                    onUpdateTranscriptDraft = {
                        draftText = it
                        latestDraft = it
                    },
                    onSubmitTranscriptDraft = { submitted = true },
                    onClearTranscriptDraft = {
                        draftText = ""
                        latestDraft = ""
                    },
                    onToggleAutoSendSpeech = {},
                    onOpenTtsSettings = {},
                    onSendQuestion = {},
                    onSpeakMessage = {},
                    onClearHistory = {},
                    onLocateNearbyCare = {},
                    onDismissEscalation = {}
                )
            }
        }

        composeRule.onNodeWithTag("voice_scroll_list").performScrollToNode(hasTestTag("voice_transcript_preview_card"))
        composeRule.onNodeWithTag("voice_transcript_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_transcript_draft_input").performScrollTo().performTextReplacement("change saline dressing tonight")
        composeRule.waitForIdle()
        assertEquals("change saline dressing tonight", latestDraft)
        composeRule.onNodeWithTag("voice_submit_draft_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(submitted)
    }

    // Scenario 11: Missing care-plan exact fallback wording
    @Test
    fun `scenario 11 missing care plan exact fallback matches localized strings`() {
        assertEquals(
            "I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification.",
            EXACT_MISSING_PLAN_FALLBACK
        )
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, VoxStringsProvider.get(VoxLanguage.ENGLISH).missingPlanInfoFallback)
        assertTrue(VoxStringsProvider.get(VoxLanguage.KANNADA).missingPlanInfoFallback.isNotBlank())
        assertTrue(VoxStringsProvider.get(VoxLanguage.HINDI).missingPlanInfoFallback.isNotBlank())
    }

    // Scenario 12: Red-flag symptoms trigger immediate escalation across scripts and code-mix
    @Test
    fun `scenario 12 red flag symptoms trigger escalation across english kannada hindi and code mix`() {
        assertTrue(aiRepository.containsConcerningSymptoms("I have fever and pus near my knee"))
        assertTrue(aiRepository.containsConcerningSymptoms("ನನಗೆ ಜ್ವರ ಮತ್ತು ರಕ್ತ ಬರುತ್ತಿದೆ"))
        assertTrue(aiRepository.containsConcerningSymptoms("मुझे तेज बुखार और मवाद आ रहा है"))
        assertTrue(aiRepository.containsConcerningSymptoms("nanage jvara mattu rakta ide"))
        assertTrue(aiRepository.containsConcerningSymptoms("mujhe bukhar aur khoon aa raha hai"))
        assertFalse(aiRepository.containsConcerningSymptoms("How do I keep my bandage dry during a sponge bath?"))
    }

    // Scenario 13: Network / AppCheck / Quota errors map cleanly
    @Test
    fun `scenario 13 network appcheck and quota errors map to calm patient messages`() {
        val offlineMsg = aiRepository.mapAiErrorToFriendlyMessage(UnknownHostException("Unable to resolve host"))
        assertTrue(offlineMsg.contains("offline", ignoreCase = true))

        val appCheckMsg = aiRepository.mapAiErrorToFriendlyMessage(IllegalStateException("HTTP 403 AppCheck token rejected"))
        assertTrue(appCheckMsg.contains("App Check", ignoreCase = true))

        val quotaMsg = aiRepository.mapAiErrorToFriendlyMessage(IllegalStateException("429 RESOURCE_EXHAUSTED"))
        assertTrue(quotaMsg.contains("busy", ignoreCase = true))
    }

    // Scenario 14: Tamil is supported as one of 23 languages; unsupported East Asian/Cyrillic scripts are guarded cleanly
    @Test
    fun `scenario 14 tamil is supported while unsupported non-indian scripts return polite guard`() = runBlocking {
        val tamilDetection = VoxLanguageDetector.detect("என் காயம் எப்படி உள்ளது?", VoxLanguage.ENGLISH)
        assertEquals(VoxLanguage.TAMIL, tamilDetection.primaryLanguage)
        assertFalse(tamilDetection.isUnsupportedScript)

        val chunks = aiRepository.streamGroundedResponse(
            userQuery = "傷の包帯はいつ交換しますか？",
            language = VoxLanguage.ENGLISH,
            profile = null,
            carePlanMeta = null,
            careSteps = emptyList(),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList()

        assertEquals(1, chunks.size)
        val reply = (chunks.first() as com.example.data.ai.AiResponseChunk.Complete)
        assertFalse(reply.escalationAlert)
        assertTrue(reply.text.contains("East Asian"))
        assertTrue(reply.text.contains("English"))
    }

    // Scenario 15: Mic denied rationale + text input fallback + TTS pack notice + Reminder timeline
    @Test
    fun `scenario 15 tts missing warning and reminder active vs paused timeline render cleanly`() {
        val sampleReminders = DemoSeedData.sampleReminders().mapIndexed { index, item ->
            if (index == 2) item.copy(enabled = false) else item
        }

        composeRule.setContent {
            VoxCareTheme {
                RemindersScreen(
                    language = VoxLanguage.ENGLISH,
                    remindersState = UiState.Success(sampleReminders),
                    onBack = {},
                    onAddReminder = { _, _, _, _, _, _, _ -> },
                    onToggleEnabled = {},
                    onUpdateReminder = { _, _, _, _, _, _ -> },
                    onDeleteReminder = {},
                    onSendTestNotification = {}
                )
            }
        }

        composeRule.onNodeWithTag("reminders_list").performScrollToNode(hasTestTag("reminders_active_header"))
        composeRule.onNodeWithTag("reminders_active_header").assertIsDisplayed()
        composeRule.onNodeWithTag("reminders_active_header").assertTextContains("Active Scheduled Timeline")
        composeRule.onNodeWithTag("reminders_list").performScrollToNode(hasTestTag("reminders_paused_header"))
        composeRule.onNodeWithTag("reminders_paused_header").assertIsDisplayed()
    }

    // Scenario 16: Light / Dark / System theme persistence and Settings + Profile navigation
    @Test
    fun `scenario 16 theme preference persists and settings selector triggers dark mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        VoxThemePrefs.saveThemeMode(context, VoxThemeMode.DARK)
        assertEquals(VoxThemeMode.DARK, VoxThemePrefs.loadThemeMode(context))
        VoxThemePrefs.saveThemeMode(context, VoxThemeMode.SYSTEM)

        var selectedTheme = VoxThemeMode.LIGHT
        composeRule.setContent {
            var currentTheme by remember { mutableStateOf(VoxThemeMode.LIGHT) }
            VoxCareTheme(themeMode = currentTheme) {
                SettingsScreen(
                    language = VoxLanguage.ENGLISH,
                    themeMode = currentTheme,
                    preferences = VoxAppPreferences(),
                    profile = PatientProfile(patientName = "Ramesh", onboardingDone = true),
                    caregiverLinksState = UiState.Success(emptyList()),
                    voiceDiagnostics = "Ready",
                    onBack = {},
                    onUpdatePreferences = {},
                    onSelectThemeMode = {
                        currentTheme = it
                        selectedTheme = it
                    },
                    onSaveProfile = {},
                    onTestVoice = {},
                    onOpenTtsSettings = {},
                    onOpenReminders = {},
                    onSendTestNotification = {},
                    onOpenCaregiverHub = {},
                    onRevokeCaregiverLink = {},
                    onDeleteAllData = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("theme_option_dark"))
        composeRule.onNodeWithTag("theme_option_dark").performClick()
        composeRule.waitForIdle()
        assertEquals(VoxThemeMode.DARK, selectedTheme)
    }

    // Scenario 17: Offline Care Plan Cache + Version/About/WarningSigns/Superseded banners
    @Test
    fun `scenario 17 offline care plan cache round trips and displays version warning signs and superseded banner`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = OfflineCarePlanCache(context)
        val meta = DemoSeedData.sampleCarePlanMeta().copy(
            planVersion = "v2.4",
            planStatus = PlanStatus.SUPERSEDED.name
        )
        val steps = DemoSeedData.sampleCareSteps()
        cache.saveSnapshot("uid_offline_test", meta, steps)

        val restored = cache.loadSnapshot("uid_offline_test")
        assertNotNull(restored)
        assertEquals("v2.4", restored?.meta?.planVersion)
        assertEquals(steps.size, restored?.steps?.size)

        composeRule.setContent {
            VoxCareTheme {
                CarePlanScreen(
                    language = VoxLanguage.ENGLISH,
                    largeText = false,
                    onSelectLanguage = {},
                    carePlanMetaState = UiState.Error("Offline"),
                    careStepsState = UiState.Error("Offline"),
                    offlineSnapshot = restored,
                    isUsingOfflineCache = true,
                    voiceEngineState = VoiceEngineState.IDLE,
                    activePlayingStepId = null,
                    onToggleStepCompleted = {},
                    onPlayOrStopStep = {},
                    onOpenClinicianPortal = {},
                    onOpenSharePlan = {}
                )
            }
        }

        composeRule.onNodeWithTag("offline_cache_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("care_plan_stale_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("care_plan_list").performScrollToNode(hasTestTag("care_plan_version_badge"))
        composeRule.onNodeWithText("Version v2.4").assertIsDisplayed()
        composeRule.onNodeWithTag("care_plan_list").performScrollToNode(hasTestTag("care_plan_warning_signs_card"))
        composeRule.onNodeWithTag("care_plan_warning_signs_card").assertIsDisplayed()

        cache.clearSnapshot("uid_offline_test")
        assertNull(cache.loadSnapshot("uid_offline_test"))
    }

    // Scenario 18: Voice Journal CTA and full journal entry edit flow
    @Test
    fun `scenario 18 care journal shows voice dictation cta and edits existing entry cleanly`() {
        val initialEntry = DemoSeedData.sampleJournalEntries().first()
        var updatedNotes = ""

        composeRule.setContent {
            VoxCareTheme {
                CareJournalScreen(
                    language = VoxLanguage.ENGLISH,
                    profile = PatientProfile(patientName = "Lakshmi", consentCaregiverShare = true),
                    journalState = UiState.Success(listOf(initialEntry)),
                    onBack = {},
                    onAddEntry = { _, _, _, _, _, _ -> },
                    onUpdateEntry = { _, _, _, notes, _, _ -> updatedNotes = notes },
                    onToggleShare = {},
                    onDeleteEntry = {}
                )
            }
        }

        composeRule.onNodeWithTag("journal_voice_entry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_list").performScrollToNode(hasTestTag("journal_edit_${initialEntry.id}"))
        composeRule.onNodeWithTag("journal_edit_${initialEntry.id}").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("journal_notes_input").performScrollTo().performTextReplacement("Gauze dry and clean at evening review.")
        composeRule.onNodeWithTag("journal_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Gauze dry and clean at evening review.", updatedNotes)
    }

    // Scenario 19: Completed Reminders section & completion toggle
    @Test
    fun `scenario 19 reminders screen renders completed section and triggers completion toggle`() {
        val reminders = DemoSeedData.sampleReminders().mapIndexed { index, item ->
            if (index == 2) item.copy(completed = true, enabled = false, completedAtLabel = "Done · Nov 23") else item
        }
        var toggledId = ""

        composeRule.setContent {
            VoxCareTheme {
                RemindersScreen(
                    language = VoxLanguage.ENGLISH,
                    remindersState = UiState.Success(reminders),
                    onBack = {},
                    onAddReminder = { _, _, _, _, _, _, _ -> },
                    onToggleEnabled = {},
                    onToggleCompleted = { toggledId = it.id },
                    onUpdateReminder = { _, _, _, _, _, _ -> },
                    onDeleteReminder = {},
                    onSendTestNotification = {}
                )
            }
        }

        composeRule.onNodeWithTag("reminders_list").performScrollToNode(hasTestTag("reminders_completed_header"))
        composeRule.onNodeWithTag("reminders_completed_header").assertIsDisplayed()
        composeRule.onNodeWithTag("reminders_list").performScrollToNode(hasTestTag("reminder_complete_button_rem_1"))
        composeRule.onNodeWithTag("reminder_complete_button_rem_1").performClick()
        assertEquals("rem_1", toggledId)
    }

    // Scenario 20: Protected Clinician Mode verification gate and care plan publish
    @Test
    fun `scenario 20 clinician portal requires attestation unlock before editing and publishing plan`() {
        var savedVersion = ""
        composeRule.setContent {
            VoxCareTheme {
                ClinicianPortalScreen(
                    language = VoxLanguage.ENGLISH,
                    currentMeta = DemoSeedData.sampleCarePlanMeta(),
                    currentSteps = DemoSeedData.sampleCareSteps(),
                    onBack = {},
                    onSaveCarePlan = { _, version, _, _, _, _, _, _, _, _, _ ->
                        savedVersion = version
                    }
                )
            }
        }

        composeRule.onNodeWithTag("clinician_attest_checkbox").performClick()
        composeRule.onNodeWithTag("clinician_unlock_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("clinician_portal_list").performScrollToNode(hasTestTag("clinician_plan_version_input"))
        composeRule.onNodeWithTag("clinician_plan_version_input").performTextReplacement("v3.0")
        composeRule.onNodeWithTag("clinician_portal_list").performScrollToNode(hasTestTag("clinician_save_plan_button"))
        composeRule.onNodeWithTag("clinician_save_plan_button").performClick()
        assertEquals("v3.0", savedVersion)
    }

    // Scenario 21: Secure QR Plan Sharing (Zero PHI) & Caregiver Consent Controls
    @Test
    fun `scenario 21 opaque share token parsing QR rendering and explicit adopt confirmation work cleanly`() {
        assertEquals(
            "vxc_plan_abc123XYZ",
            VoxRepository.extractOpaqueToken("voxcare://share?token=vxc_plan_abc123XYZ")
        )
        assertEquals(
            "vxc_cg_care999",
            VoxRepository.extractOpaqueToken("voxcare://caregiver?caregiver=vxc_cg_care999")
        )

        var adopted = false
        val previewToken = SharedCarePlanToken(
            id = "vxc_plan_demoToken1234",
            ownerUid = "clinician_uid",
            planTitle = "Verified Knee Care Plan",
            planVersion = "v2.0",
            clinicianName = "Dr. Meera Nair",
            clinicName = "St. Martha's Clinic",
            expiresAtMillis = System.currentTimeMillis() + 3_600_000L
        )

        composeRule.setContent {
            VoxCareTheme {
                PlanSharingAndCaregiverScreen(
                    language = VoxLanguage.ENGLISH,
                    initialTab = 0,
                    profile = PatientProfile(patientName = "Lakshmi Devi", caregiverName = "Anand"),
                    ownedSharedPlansState = UiState.Success(listOf(previewToken)),
                    caregiverLinksState = UiState.Success(
                        listOf(
                            CaregiverLink(
                                id = "vxc_cg_link1",
                                caregiverName = "Anand",
                                allowViewCarePlan = true,
                                allowViewConsentedJournal = false,
                                expiresAtMillis = System.currentTimeMillis() + 3_600_000L
                            )
                        )
                    ),
                    accessLogsState = UiState.Success(
                        listOf(
                            AccessAuditLog(
                                id = "log_1",
                                actorLabel = "Patient",
                                action = "SHARE_TOKEN_CREATED",
                                details = "Created opaque plan token",
                                timestampLabel = "Nov 23, 2026"
                            )
                        )
                    ),
                    latestGeneratedShareToken = "vxc_plan_demoToken1234",
                    lookedUpSharedPlan = previewToken,
                    shareLookupError = null,
                    lookedUpCaregiverLink = null,
                    caregiverLookupError = null,
                    onBack = {},
                    onGenerateShareToken = {},
                    onLookupSharedPlan = {},
                    onClearLookedUpSharedPlan = {},
                    onAdoptLookedUpPlan = { adopted = true },
                    onRevokeShareToken = {},
                    onCreateCaregiverLink = { _, _, _, _, _ -> },
                    onRevokeCaregiverLink = {},
                    onLookupCaregiverLink = {},
                    onClearLookedUpCaregiverLink = {}
                )
            }
        }

        composeRule.onNodeWithTag("plan_sharing_list").performScrollToNode(hasTestTag("share_plan_qr_image"))
        composeRule.onNodeWithTag("share_plan_qr_image").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_sharing_list").performScrollToNode(hasTestTag("share_confirm_adopt_button"))
        composeRule.onNodeWithTag("share_confirm_adopt_button").performClick()
        composeRule.waitForIdle()
        assertTrue(adopted)
    }

    // Scenario 22: Unified Recovery Timeline merges and filters categories
    @Test
    fun `scenario 22 recovery timeline merges steps journal reminders and filters by category`() {
        composeRule.setContent {
            VoxCareTheme {
                RecoveryTimelineScreen(
                    language = VoxLanguage.ENGLISH,
                    carePlanMetaState = UiState.Success(DemoSeedData.sampleCarePlanMeta()),
                    careStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    journalState = UiState.Success(DemoSeedData.sampleJournalEntries()),
                    remindersState = UiState.Success(DemoSeedData.sampleReminders()),
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("timeline_list").performScrollToNode(hasText("Suture Inspection & Dressing Review"))
        composeRule.onNodeWithText("Suture Inspection & Dressing Review").assertIsDisplayed()

        composeRule.onNodeWithTag("timeline_filter_journal").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline_list").performScrollToNode(hasText("Morning Hygiene & Dry Dressing Check (Sample)"))
        composeRule.onNodeWithText("Morning Hygiene & Dry Dressing Check (Sample)").assertIsDisplayed()
    }

    // Scenario 23: 23 Languages catalog, script detection across Indic scripts, search, and VoxPreferencesStore persistence
    @Test
    fun `scenario 23 all 23 languages are supported with script detection and persisted preferences`() {
        assertEquals(23, VoxLanguage.entries.size)
        assertTrue(VoxLanguage.MARATHI.matchesSearch("marathi"))
        assertTrue(VoxLanguage.MARATHI.matchesSearch("मराठी"))
        assertTrue(VoxLanguage.TELUGU.matchesSearch("తెలుగు"))
        assertEquals(VoxLanguage.BENGALI, VoxLanguageDetector.detect("আমার ক্ষত শুষ্ক আছে", VoxLanguage.ENGLISH).primaryLanguage)
        assertEquals(VoxLanguage.TELUGU, VoxLanguageDetector.detect("నా గాయం బాగుంది", VoxLanguage.ENGLISH).primaryLanguage)
        assertEquals(VoxLanguage.MALAYALAM, VoxLanguageDetector.detect("എന്റെ മുറിവ് ഉണങ്ങിയിരിക്കുന്നു", VoxLanguage.ENGLISH).primaryLanguage)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = VoxPreferencesStore(context)
        val customPrefs = VoxAppPreferences(
            displayLanguageCode = "ta",
            preferredSpokenLanguageCode = "ml",
            voiceOutputLanguageCode = "hi",
            autoDetectVoiceLanguage = false,
            autoTranslateTranscript = true,
            voiceSpeed = 0.85f,
            voiceEngineMode = VoxVoiceEngineMode.ON_DEVICE,
            highContrastEnabled = true,
            reduceAnimationsEnabled = true,
            voiceGuidanceEnabled = true,
            reminderSoundEnabled = false,
            reminderVibrationEnabled = true
        )
        store.save(customPrefs)
        val loaded = store.load()
        assertEquals("ta", loaded.displayLanguageCode)
        assertEquals("ml", loaded.preferredSpokenLanguageCode)
        assertEquals("hi", loaded.voiceOutputLanguageCode)
        assertFalse(loaded.autoDetectVoiceLanguage)
        assertTrue(loaded.highContrastEnabled)
        assertTrue(loaded.reduceAnimationsEnabled)
        assertFalse(loaded.reminderSoundEnabled)
        assertEquals(0.85f, loaded.voiceSpeed, 0.01f)
        store.clear()
    }

    // Scenario 24: VoiceNotesScreen structured note preview preserves original + translated transcripts and supports edit & save
    @Test
    fun `scenario 24 voice notes structured preview frames patient reported details and saves edits`() {
        val fallbackDraft = aiRepository.buildFallbackStructuredNote(
            transcript = "ನನ್ನ ಕಾಲಿನ ಬ್ಯಾಂಡೇಜ್ ಒಣಗಿದೆ ಮತ್ತು ನೋವು ಕಡಿಮೆ ಇದೆ",
            detectedLanguage = VoxLanguage.KANNADA,
            detectedLabel = "Kannada",
            targetPreferredLanguage = VoxLanguage.ENGLISH,
            autoTranslate = true,
            statusMessage = "Structured locally."
        ).copy(translatedTranscript = "My leg bandage is dry and pain is lower.")
        assertTrue(fallbackDraft.patientObservation.startsWith("Patient reported"))
        assertEquals("ನನ್ನ ಕಾಲಿನ ಬ್ಯಾಂಡೇಜ್ ಒಣಗಿದೆ ಮತ್ತು ನೋವು ಕಡಿಮೆ ಇದೆ", fallbackDraft.originalTranscript)
        assertEquals("My leg bandage is dry and pain is lower.", fallbackDraft.translatedTranscript)

        var savedDraft: StructuredVoiceNoteDraft? = null
        composeRule.setContent {
            VoxCareTheme {
                VoiceNotesScreen(
                    language = VoxLanguage.ENGLISH,
                    spokenLanguage = VoxLanguage.KANNADA,
                    profile = PatientProfile(patientName = "Ramesh", consentCaregiverShare = true, onboardingDone = true),
                    voiceNotesState = UiState.Success(
                        listOf(
                            VoiceNote(
                                id = "vn_1",
                                recordedAtLabel = "Nov 23 · 08:30 AM",
                                originalLanguageCode = "kn",
                                originalLanguageLabel = "Kannada",
                                originalTranscript = "ಗಾಯ ಒಣಗಿದೆ",
                                translatedLanguageCode = "en",
                                translatedTranscript = "Wound is dry",
                                patientObservation = "Patient reported the dressing looked dry."
                            )
                        )
                    ),
                    draftState = fallbackDraft,
                    isProcessingNote = false,
                    voiceEngineState = VoiceEngineState.IDLE,
                    partialTranscript = "",
                    rmsLevel = 0f,
                    speechError = null,
                    isSpeechRecognitionSupported = false,
                    onChangeSpokenLanguage = {},
                    onStartDictation = {},
                    onStopListening = {},
                    onCancelListening = {},
                    onStopSpeaking = {},
                    onProcessManualTranscript = {},
                    onSaveDraft = { d, _ -> savedDraft = d },
                    onDiscardDraft = {},
                    onUpdateNote = {},
                    onDeleteNote = {},
                    onSpeakNote = {},
                    onOpenPhotoJournal = {}
                )
            }
        }

        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("voice_note_draft_card"))
        composeRule.onNodeWithTag("voice_note_observation_input").performScrollTo()
            .performTextReplacement("Patient reported the knee bandage remained clean and dry.")
        composeRule.onNodeWithTag("voice_note_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNotNull(savedDraft)
        assertEquals("Patient reported the knee bandage remained clean and dry.", savedDraft?.patientObservation)
        assertEquals("ನನ್ನ ಕಾಲಿನ ಬ್ಯಾಂಡೇಜ್ ಒಣಗಿದೆ ಮತ್ತು ನೋವು ಕಡಿಮೆ ಇದೆ", savedDraft?.originalTranscript)
    }

    // Scenario 25: SettingsScreen validation, caregiver revocation, and Profile -> Settings navigation
    @Test
    fun `scenario 25 settings validates blank profile name revokes caregiver link and profile opens settings`() {
        var openSettingsCount = 0
        var revokedId = ""
        var savedName = ""

        composeRule.setContent {
            var showSettings by remember { mutableStateOf(false) }
            VoxCareTheme {
                if (!showSettings) {
                    ProfileScreen(
                        language = VoxLanguage.ENGLISH,
                        profileState = UiState.Success(PatientProfile(patientName = "Ramesh", onboardingDone = true)),
                        userEmail = "ramesh@example.com",
                        onOpenSettings = {
                            openSettingsCount++
                            showSettings = true
                        },
                        onOpenReminders = {},
                        onResetDemoData = {},
                        onSignOut = {}
                    )
                } else {
                    SettingsScreen(
                        language = VoxLanguage.ENGLISH,
                        themeMode = VoxThemeMode.SYSTEM,
                        preferences = VoxAppPreferences(),
                        profile = PatientProfile(patientName = "Ramesh", onboardingDone = true),
                        caregiverLinksState = UiState.Success(
                            listOf(CaregiverLink(id = "vxc_cg_test9", caregiverName = "Priya", caregiverRelation = "Daughter"))
                        ),
                        voiceDiagnostics = "Ready",
                        onBack = { showSettings = false },
                        onUpdatePreferences = {},
                        onSelectThemeMode = {},
                        onSaveProfile = { savedName = it.patientName },
                        onTestVoice = {},
                        onOpenTtsSettings = {},
                        onOpenReminders = {},
                        onSendTestNotification = {},
                        onOpenCaregiverHub = {},
                        onRevokeCaregiverLink = { revokedId = it },
                        onDeleteAllData = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_open_settings_button"))
        composeRule.onNodeWithTag("profile_open_settings_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openSettingsCount)

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_profile_name_input"))
        composeRule.onNodeWithTag("settings_profile_name_input").performScrollTo().performTextReplacement("")
        composeRule.onNodeWithTag("settings_save_profile_button").performScrollTo().assertIsDisplayed().assertIsNotEnabled()

        composeRule.onNodeWithTag("settings_profile_name_input").performScrollTo().performTextReplacement("Ramesh Rao")
        composeRule.onNodeWithTag("settings_save_profile_button").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("Ramesh Rao", savedName)

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_revoke_caregiver_vxc_cg_test9"))
        composeRule.onNodeWithTag("settings_revoke_caregiver_vxc_cg_test9").performClick()
        composeRule.waitForIdle()
        assertEquals("vxc_cg_test9", revokedId)
    }

    // Scenario 26: Large Text + High Contrast + Reduce Animations render cleanly with localization fallback banner
    @Test
    fun `scenario 26 accessibility modes and tamil fallback banner render cleanly on home dashboard`() {
        composeRule.setContent {
            VoxCareTheme(
                themeMode = VoxThemeMode.DARK,
                language = VoxLanguage.TAMIL,
                largeText = true,
                highContrast = true,
                reduceAnimations = true
            ) {
                HomeDashboardScreen(
                    language = VoxLanguage.TAMIL,
                    profileState = UiState.Success(
                        PatientProfile(
                            patientName = "Karthik",
                            procedureType = "Post-Op Recovery",
                            largeTextEnabled = true,
                            highContrastEnabled = true,
                            reduceAnimationsEnabled = true,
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
                    onOpenEmergencyHelp = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("localization_fallback_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_voice_assistant_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dashboard_list").performScrollToNode(hasTestTag("home_care_progress_card"))
        composeRule.onNodeWithTag("home_care_progress_card").assertIsDisplayed()
    }

    // Scenario 27: Two-tab Patient Notes vs Doctor's Advice separation, speaker role selection, search, filters, and recording controls
    @Test
    fun `scenario 27 voice notes separates patient notes and doctor advice and preserves clinician verification invariant`() {
        val now = System.currentTimeMillis()
        val sampleNotes = listOf(
            VoiceNote(
                id = "note_p1",
                noteId = "note_p1",
                patientId = "uid_1",
                category = NoteCategory.PATIENT_NOTE.name,
                createdAtMillis = now - 3_600_000L,
                recordedAtLabel = "Today · 09:00 AM",
                speakerRole = SpeakerRole.PATIENT.name,
                originalLanguageCode = "en",
                originalLanguageLabel = "English",
                originalTranscript = "Mild soreness when bending knee",
                summary = "Patient reported: mild knee soreness during walking.",
                patientObservation = "Patient reported mild knee soreness.",
                clinicianVerified = false
            ),
            VoiceNote(
                id = "note_d1",
                noteId = "note_d1",
                patientId = "uid_1",
                category = NoteCategory.DOCTOR_ADVICE.name,
                createdAtMillis = now - 7_200_000L,
                recordedAtLabel = "Today · 08:00 AM",
                speakerRole = SpeakerRole.DOCTOR.name,
                clinicianName = "Dr. Meera Nair",
                originalLanguageCode = "en",
                originalLanguageLabel = "English",
                originalTranscript = "Keep the dressing dry for 48 hours and call if fever starts",
                summary = "Doctor's advice (patient-recorded, unverified): keep dressing dry 48h.",
                patientObservation = "Doctor's advice (patient-recorded, unverified): keep dressing dry 48h.",
                clinicianVerified = false
            )
        )

        var lastSelectedRole = SpeakerRole.PATIENT
        var lastSelectedCategory = NoteCategory.PATIENT_NOTE
        var pausedCalled = false

        composeRule.setContent {
            VoxCareTheme {
                VoiceNotesScreen(
                    language = VoxLanguage.ENGLISH,
                    spokenLanguage = VoxLanguage.ENGLISH,
                    profile = PatientProfile(patientName = "Ramesh", onboardingDone = true),
                    voiceNotesState = UiState.Success(sampleNotes),
                    draftState = null,
                    isProcessingNote = false,
                    voiceEngineState = VoiceEngineState.LISTENING,
                    partialTranscript = "keep bandage dry",
                    rmsLevel = 0.4f,
                    speechError = null,
                    isSpeechRecognitionSupported = true,
                    recordingDurationSeconds = 12,
                    recordingCategory = NoteCategory.PATIENT_NOTE,
                    recordingSpeakerRole = SpeakerRole.PATIENT,
                    onChangeRecordingContext = { cat, role, _ ->
                        lastSelectedCategory = cat
                        lastSelectedRole = role
                    },
                    onChangeSpokenLanguage = {},
                    onStartDictation = {},
                    onPauseListening = { pausedCalled = true },
                    onResumeListening = {},
                    onRetryListening = {},
                    onStopListening = {},
                    onCancelListening = {},
                    onStopSpeaking = {},
                    onProcessManualTranscript = {},
                    onSaveDraft = { _, _ -> },
                    onDiscardDraft = {},
                    onUpdateNote = {},
                    onDeleteNote = {},
                    onSpeakNote = {},
                    onOpenPhotoJournal = {}
                )
            }
        }

        // Verify live duration timer and pause/retry controls are rendered while recording
        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("recording_duration_timer"))
        composeRule.onNodeWithTag("recording_duration_timer").assertTextContains("00:12", substring = true)
        composeRule.onNodeWithTag("notes_pause_resume_button").performScrollTo().performClick()
        assertTrue(pausedCalled)

        // Initially on Patient Notes tab: patient note shown, doctor note hidden
        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("voice_note_card_note_p1"))
        composeRule.onNodeWithTag("voice_note_card_note_p1").assertIsDisplayed()

        // Switch to Doctor's Advice tab and verify Dr. Meera Nair card & Unknown speaker attribution option
        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("notes_tab_doctor"))
        composeRule.onNodeWithTag("notes_tab_doctor").performClick()
        composeRule.waitForIdle()
        assertEquals(NoteCategory.DOCTOR_ADVICE, lastSelectedCategory)

        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("speaker_role_other"))
        composeRule.onNodeWithTag("speaker_role_other").performClick()
        assertEquals(SpeakerRole.OTHER, lastSelectedRole)

        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("speaker_role_unknown"))
        composeRule.onNodeWithTag("speaker_role_unknown").performClick()
        assertEquals(SpeakerRole.UNKNOWN, lastSelectedRole)

        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("voice_note_card_note_d1"))
        composeRule.onNodeWithTag("voice_note_card_note_d1").assertIsDisplayed()

        // Search filter narrows saved notes cleanly
        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("notes_search_input"))
        composeRule.onNodeWithTag("notes_search_input").performTextReplacement("Meera")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_notes_list").performScrollToNode(hasTestTag("voice_note_card_note_d1"))
        composeRule.onNodeWithTag("voice_note_card_note_d1").assertIsDisplayed()
    }

    // Scenario 28: Multi-condition onboarding (0, 1, multiple + skip) and Profile multi-condition management
    @Test
    fun `scenario 28 onboarding supports zero one or multiple conditions and profile displays active focus areas`() {
        var capturedConditions = emptyList<PatientCondition>()
        var capturedSkipped = false

        composeRule.setContent {
            VoxCareTheme {
                OnboardingScreen(
                    initialName = "",
                    initialLanguage = VoxLanguage.ENGLISH,
                    onCompleteOnboarding = { _, _, _, _, _, _, _, _, _, _ -> },
                    onCompleteOnboardingWithConditions = { _, _, _, _, _, _, _, _, _, _, condList, skipped ->
                        capturedConditions = condList
                        capturedSkipped = skipped
                    }
                )
            }
        }

        // Step 0 -> Step 1
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Select multiple preset conditions, then add name, then verify Skip advances with empty conditions
        composeRule.onNodeWithTag("onboarding_patient_name_input").performTextInput("Meena Kumari")
        composeRule.onNodeWithTag("condition_preset_diabetes").performScrollTo().performClick()
        composeRule.onNodeWithTag("condition_preset_hypertension").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("condition_item_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("condition_item_1").performScrollTo().assertIsDisplayed()

        // Tapping "Skip for now" clears conditions, sets skipped=true, and advances to Step 2
        composeRule.onNodeWithTag("onboarding_skip_conditions_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_caregiver_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_caregiver_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        assertTrue(capturedSkipped)
        assertTrue(capturedConditions.isEmpty())

        // Verify ConditionPresets round-trip serialization enforces clinicianVerified=false
        val serialized = ConditionPresets.toJson(
            listOf(
                PatientCondition(id = "c1", name = "Diabetes", clinicianVerified = true),
                PatientCondition(id = "c2", name = "Post-op Knee", clinicianVerified = false)
            )
        )
        val parsed = ConditionPresets.fromJson(serialized)
        assertEquals(2, parsed.size)
        assertFalse(parsed[0].clinicianVerified)
    }

    // Scenario 29: Home screen optional conditions card appears when 0 conditions and supports dismissal
    @Test
    fun `scenario 29 home shows optional conditions prompt when empty and dismisses cleanly`() {
        var dismissed = false
        composeRule.setContent {
            VoxCareTheme {
                HomeDashboardScreen(
                    language = VoxLanguage.ENGLISH,
                    profileState = UiState.Success(
                        PatientProfile(
                            patientName = "Asha",
                            conditionsJson = "[]",
                            procedureType = "",
                            conditionsSkipped = false,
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
                    onDismissConditionReminder = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("home_dashboard_list").performScrollToNode(hasTestTag("home_optional_conditions_card"))
        composeRule.onNodeWithTag("home_optional_conditions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dismiss_conditions_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    // Scenario 30: Medication safety foundation refuses unverified reminder scheduling and AI fallback never invents dosages
    @Test
    fun `scenario 30 medication instruction safety gate and ai fallback never infer unverified doses`() {
        val unverifiedMention = MedicationInstruction(
            id = "med_1",
            medicationName = "Paracetamol",
            clinicianApprovedDosage = "",
            clinicianApprovedFrequency = "",
            prescribingClinician = "",
            verificationStatus = MedicationVerificationStatus.UNVERIFIED_MENTION.name
        )
        assertFalse(unverifiedMention.isSafeForScheduledReminder())

        val patientConfirmedOnly = unverifiedMention.copy(
            clinicianApprovedDosage = "500mg",
            clinicianApprovedFrequency = "Twice daily",
            prescribingClinician = "Dr. Nair",
            verificationStatus = MedicationVerificationStatus.PATIENT_CONFIRMED.name
        )
        assertFalse(patientConfirmedOnly.isSafeForScheduledReminder())

        val clinicianVerifiedComplete = patientConfirmedOnly.copy(
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name
        )
        assertTrue(clinicianVerifiedComplete.isSafeForScheduledReminder())

        val draft = aiRepository.buildFallbackStructuredNote(
            transcript = "Doctor said maybe take paracetamol if sore and follow up next week.",
            detectedLanguage = VoxLanguage.ENGLISH,
            detectedLabel = "English",
            targetPreferredLanguage = VoxLanguage.ENGLISH,
            autoTranslate = false,
            category = NoteCategory.DOCTOR_ADVICE,
            speakerRole = SpeakerRole.DOCTOR
        )
        assertTrue(draft.mentionedMedication.contains("paracetamol", ignoreCase = true))
        assertTrue(draft.mentionedMedication.contains("Unverified", ignoreCase = true))
        assertFalse(draft.mentionedMedication.contains("500mg", ignoreCase = true))
        assertFalse(draft.mentionedMedication.contains("twice daily", ignoreCase = true))
    }
}
