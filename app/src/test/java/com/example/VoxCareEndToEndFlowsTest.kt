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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiResponseChunk
import com.example.data.ai.VoxAiRepository
import com.example.data.local.OfflineCarePlanCache
import com.example.data.local.OfflineNoteRetryQueue
import com.example.data.local.OfflinePlanStalenessStatus
import com.example.data.local.VoxTtsProviderChoice
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.ClinicianInvite
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.ClinicianProfile
import com.example.data.model.DemoSeedData
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.OfflineCarePlanSnapshot
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.ReminderType
import com.example.data.model.SpeakerRole
import com.example.data.model.UiState
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.notifications.CareReminderScheduler
import com.example.ui.screens.CarePlanScreen
import com.example.ui.screens.ClinicianPortalScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PlanSharingAndCaregiverScreen
import com.example.ui.screens.RecoveryTimelineScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.VoiceNotesScreen
import com.example.ui.theme.VoxCareTheme
import com.example.voice.ConsentedAudioStorage
import com.example.voice.Maya2RemoteTtsProvider
import com.example.voice.TtsVoiceStatus
import com.example.voice.VoiceEngineState
import com.example.voice.VoxSpeakerDiarization
import com.example.voice.VoxSpeechPostProcessor
import com.example.voice.VoxTtsComparisonEvaluator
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoxCareEndToEndFlowsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // =========================================================================
    // PHASE 1 & PHASE 2: Voice Post-Processing, Diarization & Safe Note Storage
    // =========================================================================

    @Test
    fun `phase 1 and 2 post processing preserves raw transcript flags uncertain terms and enforces neutral speaker attribution`() {
        val raw = "Um, wash hands and use cell line with gods pad on the wound"
        val processed = VoxSpeechPostProcessor.process(
            rawTranscript = raw,
            nbestMatches = listOf("dressing saline gauze"),
            confidenceScore = 0.65f
        )
        assertEquals(raw, processed.rawTranscript)
        assertTrue(processed.cleanedTranscript.contains("saline", ignoreCase = true))
        assertTrue(processed.cleanedTranscript.contains("gauze", ignoreCase = true))
        assertTrue(processed.uncertainTerms.isNotEmpty())

        // Neutral speaker segmentation never infers "Doctor" from voice/acoustic profile
        val diarization = VoxSpeakerDiarization.segmentTranscriptTurns(
            pauseSeparatedSegments = listOf(
                0 to "Keep the knee bandage dry tonight.",
                6 to "When can I take a sponge bath?"
            ),
            fallbackFullTranscript = ""
        )
        assertEquals(2, diarization.turns.size)
        assertEquals("Speaker A", diarization.turns[0].speakerLabel)
        assertEquals("Speaker B", diarization.turns[1].speakerLabel)
        assertEquals(SpeakerRole.UNKNOWN, diarization.turns[0].assignedRole)
        assertEquals(SpeakerRole.UNKNOWN, diarization.turns[1].assignedRole)

        // Patient-captured Doctor's Advice note MUST NEVER self-verify
        val patientSavedDoctorAdvice = VoiceNote(
            id = "vn_doc_1",
            category = NoteCategory.DOCTOR_ADVICE.name,
            speakerRole = SpeakerRole.DOCTOR.name,
            clinicianName = "Dr. Meera Nair",
            originalTranscript = "Apply mupirocin ointment twice daily",
            clinicianVerified = true, // Attempted escalation by client
            verifiedByClinicianUid = "fake_uid",
            audioRetainedWithConsent = false,
            recordingReference = "file:///tmp/ignored.m4a"
        ).sanitizedForSave("patient_uid_1")

        assertEquals("patient_uid_1", patientSavedDoctorAdvice.patientId)
        assertFalse(patientSavedDoctorAdvice.clinicianVerified)
        assertEquals("", patientSavedDoctorAdvice.verifiedByClinicianUid)
        assertEquals("", patientSavedDoctorAdvice.verifiedAtLabel)
        assertFalse(patientSavedDoctorAdvice.audioRetainedWithConsent)
    }

    @Test
    fun `phase 2 consented audio storage confines files to app directory and wipes cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = ConsentedAudioStorage(context)

        val audioFile = storage.createConsentedSessionFile()
        assertNotNull(audioFile)
        audioFile!!.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))
        val uri = "file://${audioFile.absolutePath}"
        assertTrue(storage.isConfinedAudioUri(uri))

        // Unconfined outside paths must be rejected
        val outside = File(context.cacheDir, "outside.m4a").apply { writeBytes(byteArrayOf(0x05)) }
        assertFalse(storage.isConfinedAudioUri("file://${outside.absolutePath}"))
        outside.delete()

        storage.deleteConfinedAudio(uri)
        assertFalse(audioFile.exists())
        storage.deleteAllConsentedAudio()
    }

    // =========================================================================
    // PHASE 3: Real Consent-Based Clinician Workflow (Patient <-> Clinician)
    // =========================================================================

    @Test
    fun `phase 3 patient consent team tab creates clinician invite with explicit scopes and revokes link`() {
        var createdAllowNotes = false
        var createdAllowObs = false
        var createdAllowPlan = false
        var createdAllowMeds = false
        var revokedInvite = ""
        var revokedLink = ""

        val sampleInvite = ClinicianInvite(
            id = "vxc_cl_inv_88",
            patientUid = "pat_1",
            patientDisplayName = "Lakshmi Devi",
            allowViewNotes = true,
            allowViewObservations = true,
            allowManageCarePlan = true,
            allowPrescribeMeds = false,
            expiresAtMillis = System.currentTimeMillis() + 3_600_000L
        )
        val activeLink = ClinicianPatientLink(
            id = "link_cl_1",
            inviteCode = "vxc_cl_inv_01",
            patientUid = "pat_1",
            clinicianUid = "clin_uid_1",
            clinicianName = "Dr. Meera Nair",
            clinicianCredentials = "MS (General Surgery)",
            clinicName = "St. Martha's Clinic",
            clinicianLicenseNumber = "KMC-45812",
            allowViewNotes = true,
            allowViewObservations = true,
            allowManageCarePlan = true,
            allowPrescribeMeds = true,
            expiresAtMillis = System.currentTimeMillis() + 7_200_000L
        )

        composeRule.setContent {
            VoxCareTheme {
                PlanSharingAndCaregiverScreen(
                    language = VoxLanguage.ENGLISH,
                    initialTab = 2,
                    profile = PatientProfile(patientName = "Lakshmi Devi"),
                    ownedSharedPlansState = UiState.Success(emptyList()),
                    caregiverLinksState = UiState.Success(emptyList()),
                    accessLogsState = UiState.Success(emptyList()),
                    latestGeneratedShareToken = null,
                    lookedUpSharedPlan = null,
                    shareLookupError = null,
                    lookedUpCaregiverLink = null,
                    caregiverLookupError = null,
                    onBack = {},
                    onGenerateShareToken = {},
                    onLookupSharedPlan = {},
                    onClearLookedUpSharedPlan = {},
                    onAdoptLookedUpPlan = {},
                    onRevokeShareToken = {},
                    onCreateCaregiverLink = { _, _, _, _, _ -> },
                    onRevokeCaregiverLink = {},
                    onLookupCaregiverLink = {},
                    onClearLookedUpCaregiverLink = {},
                    clinicianInvitesState = UiState.Success(listOf(sampleInvite)),
                    clinicianLinksState = UiState.Success(listOf(activeLink)),
                    latestGeneratedClinicianInvite = "vxc_cl_inv_88",
                    onCreateClinicianInvite = { notes, obs, plan, meds, _ ->
                        createdAllowNotes = notes
                        createdAllowObs = obs
                        createdAllowPlan = plan
                        createdAllowMeds = meds
                    },
                    onRevokeClinicianInvite = { revokedInvite = it },
                    onRevokeClinicianLink = { revokedLink = it }
                )
            }
        }

        composeRule.onNodeWithTag("clinician_consent_team_list")
            .performScrollToNode(hasTestTag("clinician_generated_invite_code"))
        composeRule.onNodeWithTag("clinician_generated_invite_code")
            .assertIsDisplayed()
            .assertTextContains("vxc_cl_inv_88", substring = true)

        composeRule.onNodeWithTag("clinician_consent_team_list")
            .performScrollToNode(hasTestTag("clinician_generate_invite_button"))
        composeRule.onNodeWithTag("clinician_generate_invite_button").performClick()
        composeRule.waitForIdle()
        assertTrue(createdAllowNotes)
        assertTrue(createdAllowObs)
        assertTrue(createdAllowPlan)
        assertTrue(createdAllowMeds)

        composeRule.onNodeWithTag("clinician_consent_team_list")
            .performScrollToNode(hasTestTag("clinician_invite_revoke_vxc_cl_inv_88"))
        composeRule.onNodeWithTag("clinician_invite_revoke_vxc_cl_inv_88").performClick()
        assertEquals("vxc_cl_inv_88", revokedInvite)

        composeRule.onNodeWithTag("clinician_consent_team_list")
            .performScrollToNode(hasTestTag("clinician_link_revoke_link_cl_1"))
        composeRule.onNodeWithTag("clinician_link_revoke_link_cl_1").performClick()
        assertEquals("link_cl_1", revokedLink)
    }

    @Test
    fun `phase 3 clinician team tab verifies notes publishes approved plan and prescribes verified medication`() {
        var savedProfileName = ""
        var savedLicense = ""
        var acceptedCode = ""
        var verifiedNoteId = ""
        var publishedVersion = ""
        var publishedStatus: PlanStatus? = null
        var prescribedMed: MedicationInstruction? = null
        var revokedMed: MedicationInstruction? = null

        val patientLink = ClinicianPatientLink(
            id = "link_1",
            inviteCode = "vxc_cl_inv_99",
            patientUid = "pat_99",
            patientDisplayName = "Ramesh Rao",
            clinicianUid = "clin_1",
            clinicianName = "Dr. Meera Nair",
            clinicName = "St. Martha's Clinic",
            clinicianLicenseNumber = "KMC-45812",
            allowViewNotes = true,
            allowViewObservations = true,
            allowManageCarePlan = true,
            allowPrescribeMeds = true,
            expiresAtMillis = System.currentTimeMillis() + 86_400_000L
        )
        val unverifiedAdviceNote = VoiceNote(
            id = "note_adv_1",
            category = NoteCategory.DOCTOR_ADVICE.name,
            speakerRole = SpeakerRole.DOCTOR.name,
            recordedAtLabel = "Nov 23 · 10:00 AM",
            originalTranscript = "Apply mupirocin twice daily",
            summary = "Apply topical antibiotic twice daily.",
            clinicianVerified = false
        )
        val existingRx = MedicationInstruction(
            id = "med_existing_1",
            medicationName = "Paracetamol 500mg",
            clinicianApprovedDosage = "1 tablet",
            clinicianApprovedFrequency = "Every 8 hours PRN",
            timingSlots = listOf("Morning (08:00)"),
            prescribingClinician = "Dr. Meera Nair",
            prescribingClinicianUid = "clin_1",
            clinicianLicenseNumber = "KMC-45812",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name,
            revoked = false
        )

        composeRule.setContent {
            VoxCareTheme {
                ClinicianPortalScreen(
                    language = VoxLanguage.ENGLISH,
                    currentMeta = DemoSeedData.sampleCarePlanMeta(),
                    currentSteps = DemoSeedData.sampleCareSteps(),
                    onBack = {},
                    onSaveCarePlan = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    clinicianProfileState = UiState.Success(
                        ClinicianProfile(
                            uid = "clin_1",
                            fullName = "Dr. Meera Nair",
                            credentials = "MS",
                            specialty = "Surgery",
                            clinicName = "St. Martha's Clinic",
                            licenseNumber = "KMC-45812",
                            phone = "+91 80 2222 1111"
                        )
                    ),
                    linkedPatientsState = UiState.Success(listOf(patientLink)),
                    selectedLinkedPatient = patientLink,
                    linkedPatientNotesState = UiState.Success(listOf(unverifiedAdviceNote)),
                    linkedPatientJournalState = UiState.Success(
                        listOf(JournalEntry(id = "j1", title = "Dry dressing", notes = "No drainage", recordedAtLabel = "Nov 23"))
                    ),
                    linkedPatientMetaState = UiState.Success(
                        CarePlanMeta(planTitle = "Knee Recovery Plan", planVersion = "v1.0", clinicianName = "Dr. Meera Nair")
                    ),
                    linkedPatientStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    linkedPatientMedicationsState = UiState.Success(listOf(existingRx)),
                    linkedPatientVersionsState = UiState.Success(emptyList()),
                    onSaveClinicianProfile = { name, _, _, _, lic, _ ->
                        savedProfileName = name
                        savedLicense = lic
                    },
                    onAcceptClinicianInvite = { acceptedCode = it },
                    onVerifyDoctorAdviceNote = { verifiedNoteId = it },
                    onSaveClinicianApprovedPlanForPatient = { _, ver, _, _, _, _, _, status, _, _ ->
                        publishedVersion = ver
                        publishedStatus = status
                    },
                    onPrescribeMedicationForPatient = { med ->
                        if (med.revoked) revokedMed = med else prescribedMed = med
                    }
                )
            }
        }

        // Switch to Clinician Team tab
        composeRule.onNodeWithTag("clinician_tab_team").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_save_profile_button"))
        composeRule.onNodeWithTag("clinician_save_profile_button").performClick()
        assertEquals("Dr. Meera Nair", savedProfileName)
        assertEquals("KMC-45812", savedLicense)

        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_accept_invite_input"))
        composeRule.onNodeWithTag("clinician_accept_invite_input").performTextInput("vxc_cl_inv_99")
        composeRule.onNodeWithTag("clinician_accept_invite_button").performClick()
        assertEquals("vxc_cl_inv_99", acceptedCode)

        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_verify_note_note_adv_1"))
        composeRule.onNodeWithTag("clinician_verify_note_note_adv_1").performClick()
        assertEquals("note_adv_1", verifiedNoteId)

        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_linked_plan_version_input"))
        composeRule.onNodeWithTag("clinician_linked_plan_version_input").performTextReplacement("v2.1")
        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_linked_plan_save_button"))
        composeRule.onNodeWithTag("clinician_linked_plan_save_button").performClick()
        assertEquals("v2.1", publishedVersion)
        assertEquals(PlanStatus.APPROVED, publishedStatus)

        // Prescribe new verified medication
        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_rx_name_input"))
        composeRule.onNodeWithTag("clinician_rx_name_input").performTextInput("Mupirocin 2% Ointment")
        composeRule.onNodeWithTag("clinician_rx_dosage_input").performTextInput("Thin layer")
        composeRule.onNodeWithTag("clinician_rx_frequency_input").performTextInput("Twice daily")
        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_rx_prescribe_button"))
        composeRule.onNodeWithTag("clinician_rx_prescribe_button").performClick()
        assertNotNull(prescribedMed)
        assertEquals("Mupirocin 2% Ointment", prescribedMed?.medicationName)
        assertEquals(MedicationVerificationStatus.CLINICIAN_VERIFIED.name, prescribedMed?.verificationStatus)

        // Revoke existing medication
        composeRule.onNodeWithTag("clinician_team_list")
            .performScrollToNode(hasTestTag("clinician_rx_revoke_med_existing_1"))
        composeRule.onNodeWithTag("clinician_rx_revoke_med_existing_1").performClick()
        assertNotNull(revokedMed)
        assertTrue(revokedMed?.revoked == true)
    }

    // =========================================================================
    // PHASE 4 & PHASE 6: Medications, Safety Gating, Staleness & Timelines
    // =========================================================================

    @Test
    fun `phase 4 and 6 care plan displays revoked staleness warnings verified vs unverified meds and confirmation`() {
        val now = System.currentTimeMillis()
        val cacheSnap = OfflineCarePlanSnapshot(
            meta = DemoSeedData.sampleCarePlanMeta().copy(
                planStatus = PlanStatus.REVOKED.name,
                clinicianVerified = true,
                clinicianLicenseNumber = "KMC-45812",
                sampleData = false
            ),
            steps = DemoSeedData.sampleCareSteps(),
            lastSyncedAtMillis = now - 80L * 3_600_000L, // > 72 hours old
            lastSyncedLabel = "3 days ago"
        )
        val staleness = OfflineCarePlanCache.evaluateStaleness(cacheSnap, now)
        assertEquals(OfflinePlanStalenessStatus.OUTDATED_OVER_72H, staleness?.status)

        val verifiedMed = MedicationInstruction(
            id = "rx_1",
            medicationName = "Mupirocin 2% Ointment",
            clinicianApprovedDosage = "Thin sterile layer",
            clinicianApprovedFrequency = "Twice daily",
            prescribingClinician = "Dr. Meera Nair",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name,
            patientUnderstood = false
        )
        val unverifiedMed = MedicationInstruction(
            id = "rx_unverified",
            medicationName = "Unverified Cough Syrup",
            verificationStatus = MedicationVerificationStatus.UNVERIFIED_MENTION.name
        )

        var confirmedId = ""
        var scheduledMedId = ""
        composeRule.setContent {
            VoxCareTheme {
                CarePlanScreen(
                    language = VoxLanguage.ENGLISH,
                    largeText = false,
                    onSelectLanguage = {},
                    carePlanMetaState = UiState.Success(cacheSnap.meta),
                    careStepsState = UiState.Success(cacheSnap.steps),
                    offlineSnapshot = cacheSnap,
                    isUsingOfflineCache = true,
                    voiceEngineState = VoiceEngineState.IDLE,
                    activePlayingStepId = null,
                    onToggleStepCompleted = {},
                    onPlayOrStopStep = {},
                    onOpenClinicianPortal = {},
                    onOpenSharePlan = {},
                    medicationsState = UiState.Success(listOf(verifiedMed, unverifiedMed)),
                    carePlanVersionsState = UiState.Success(
                        listOf(
                            CarePlanVersionRecord(
                                id = "v2",
                                planVersion = "v2.0",
                                clinicianName = "Dr. Meera Nair",
                                clinicianVerified = true,
                                planStatus = PlanStatus.APPROVED.name,
                                createdAtLabel = "Nov 23, 2026"
                            )
                        )
                    ),
                    offlineStaleness = staleness,
                    onConfirmMedicationUnderstood = { id, understood -> if (understood) confirmedId = id },
                    onScheduleMedicationReminder = { scheduledMedId = it.id }
                )
            }
        }

        composeRule.onNodeWithTag("care_plan_staleness_outdated_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("care_plan_revoked_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("care_plan_list")
            .performScrollToNode(hasTestTag("care_plan_origin_badge"))
        composeRule.onNodeWithTag("care_plan_origin_badge").assertIsDisplayed()

        composeRule.onNodeWithTag("care_plan_list")
            .performScrollToNode(hasTestTag("care_plan_confirm_med_rx_1"))
        composeRule.onNodeWithTag("care_plan_confirm_med_rx_1").performClick()
        assertEquals("rx_1", confirmedId)

        composeRule.onNodeWithTag("care_plan_list")
            .performScrollToNode(hasTestTag("care_plan_remind_med_rx_1"))
        composeRule.onNodeWithTag("care_plan_remind_med_rx_1").performClick()
        assertEquals("rx_1", scheduledMedId)

        composeRule.onNodeWithTag("care_plan_list")
            .performScrollToNode(hasTestTag("care_plan_unverified_meds_section"))
        composeRule.onNodeWithTag("care_plan_unverified_meds_section").assertIsDisplayed()

        // Version history dialog opens
        composeRule.onNodeWithTag("care_plan_list")
            .performScrollToNode(hasTestTag("care_plan_version_history_button"))
        composeRule.onNodeWithTag("care_plan_version_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("care_plan_version_history_dialog").assertIsDisplayed()
    }

    @Test
    fun `phase 4 reminders gate unverified medication schedules support calendar filters missed ack and alarm cancel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val verifiedMed = MedicationInstruction(
            id = "med_ok",
            medicationName = "Cefuroxime 250mg",
            clinicianApprovedDosage = "1 tablet after food",
            clinicianApprovedFrequency = "Every 12 hours",
            prescribingClinician = "Dr. Meera Nair",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name
        )
        val unverifiedOnly = listOf(
            MedicationInstruction(
                id = "med_mention",
                medicationName = "Pain pill mentioned in voice note",
                verificationStatus = MedicationVerificationStatus.UNVERIFIED_MENTION.name
            )
        )
        val missedReminder = CareReminder(
            id = "rem_missed_1",
            title = "Morning Saline Check",
            description = "Check gauze borders",
            reminderType = ReminderType.CARE_STEP.name,
            hourOfDay = 0,
            minute = 1,
            scheduledDateIso = "2020-01-01",
            enabled = true,
            completed = false,
            missedAcknowledged = false
        )

        var ackedId = ""
        var scheduledMedId = ""

        composeRule.setContent {
            var meds by remember { mutableStateOf(unverifiedOnly) }
            VoxCareTheme {
                RemindersScreen(
                    language = VoxLanguage.ENGLISH,
                    remindersState = UiState.Success(listOf(missedReminder)),
                    onBack = {},
                    onAddReminder = { _, _, _, _, _, _, _ -> },
                    onToggleEnabled = {},
                    onUpdateReminder = { _, _, _, _, _, _ -> },
                    onDeleteReminder = {},
                    onSendTestNotification = {},
                    medicationsState = UiState.Success(meds),
                    onAddStructuredReminder = { _, _, _, _, _, _, _, medId, _, _ ->
                        scheduledMedId = medId
                        meds = listOf(verifiedMed)
                    },
                    onAcknowledgeMissed = { ackedId = it.id }
                )
            }
        }

        // Missed filter shows missed badge and Acknowledge action
        composeRule.onNodeWithTag("reminders_filter_missed").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminders_list")
            .performScrollToNode(hasTestTag("reminder_missed_badge_rem_missed_1"))
        composeRule.onNodeWithTag("reminder_missed_badge_rem_missed_1").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_ack_missed_rem_missed_1").performClick()
        assertEquals("rem_missed_1", ackedId)

        // Open create reminder sheet -> MEDICATION_RX without clinician-verified Rx is strictly blocked
        composeRule.onNodeWithTag("reminders_add_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_type_medication_rx").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_no_verified_rx_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_save_button").assertIsNotEnabled()

        // Verify scheduler helper handles cancellation safely without throwing
        val scheduler = CareReminderScheduler(context)
        val medRem = CareReminder(
            id = "rem_rx_cancel",
            title = "Cefuroxime",
            medicationId = "med_ok",
            scheduledDateIso = todayIso,
            reminderType = ReminderType.MEDICATION_RX.name
        )
        scheduler.cancelRemindersForMedication(listOf(medRem), "med_ok")
        assertTrue(scheduledMedId.isEmpty())
    }

    @Test
    fun `phase 4 reminders allows scheduling when clinician verified prescription is selected`() {
        val verifiedMed = MedicationInstruction(
            id = "med_ok_2",
            medicationName = "Amoxicillin 500mg",
            clinicianApprovedDosage = "1 capsule",
            clinicianApprovedFrequency = "Twice daily",
            prescribingClinician = "Dr. Meera Nair",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name
        )
        var capturedMedId = ""
        var capturedSlot = ""

        composeRule.setContent {
            VoxCareTheme {
                RemindersScreen(
                    language = VoxLanguage.ENGLISH,
                    remindersState = UiState.Success(emptyList()),
                    onBack = {},
                    onAddReminder = { _, _, _, _, _, _, _ -> },
                    onToggleEnabled = {},
                    onUpdateReminder = { _, _, _, _, _, _ -> },
                    onDeleteReminder = {},
                    onSendTestNotification = {},
                    medicationsState = UiState.Success(listOf(verifiedMed)),
                    onAddStructuredReminder = { _, _, _, _, _, _, _, medId, _, slot ->
                        capturedMedId = medId
                        capturedSlot = slot
                    }
                )
            }
        }

        composeRule.onNodeWithTag("reminders_add_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_type_medication_rx").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_verified_med_med_ok_2").performClick()
        composeRule.onNodeWithText("Morning 08:00").performScrollTo().performClick()
        composeRule.onNodeWithTag("reminder_save_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("med_ok_2", capturedMedId)
        assertEquals("Morning 08:00", capturedSlot)
    }

    @Test
    fun `phase 4 unified recovery timeline merges medications voice notes versions and origin badges`() {
        val rx = MedicationInstruction(
            id = "rx_tl_1",
            medicationName = "Mupirocin 2% Ointment",
            clinicianApprovedDosage = "Thin layer",
            clinicianApprovedFrequency = "Twice daily",
            prescribingClinician = "Dr. Meera Nair",
            verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name
        )
        val note = VoiceNote(
            id = "vn_tl_1",
            category = NoteCategory.PATIENT_NOTE.name,
            speakerRole = SpeakerRole.PATIENT.name,
            createdAtMillis = System.currentTimeMillis(),
            recordedAtLabel = "Nov 23 · 09:00 AM",
            originalTranscript = "Bandage looked clean today",
            summary = "Patient observed clean dry bandage."
        )

        composeRule.setContent {
            VoxCareTheme {
                RecoveryTimelineScreen(
                    language = VoxLanguage.ENGLISH,
                    carePlanMetaState = UiState.Success(DemoSeedData.sampleCarePlanMeta()),
                    careStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    journalState = UiState.Success(DemoSeedData.sampleJournalEntries()),
                    remindersState = UiState.Success(DemoSeedData.sampleReminders()),
                    onBack = {},
                    voiceNotesState = UiState.Success(listOf(note)),
                    medicationsState = UiState.Success(listOf(rx)),
                    carePlanVersionsState = UiState.Success(
                        listOf(
                            CarePlanVersionRecord(
                                id = "ver_1",
                                planTitle = "Knee Recovery Plan",
                                planVersion = "v2.0",
                                clinicianName = "Dr. Meera Nair",
                                clinicianVerified = true,
                                createdAtLabel = "Nov 23, 2026"
                            )
                        )
                    )
                )
            }
        }

        composeRule.onNodeWithTag("timeline_filter_medications").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline_list")
            .performScrollToNode(hasText("Mupirocin 2% Ointment", substring = true))
        composeRule.onNodeWithText("Mupirocin 2% Ointment", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("timeline_origin_badge_med_rx_tl_1").assertIsDisplayed()

        composeRule.onNodeWithTag("timeline_filter_voice_notes").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline_list")
            .performScrollToNode(hasText("Patient observed clean dry bandage.", substring = true))
        composeRule.onNodeWithText("Patient observed clean dry bandage.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("timeline_origin_badge_note_vn_tl_1").assertIsDisplayed()
    }

    // =========================================================================
    // PHASE 5: Grounded AI Safety & Honest Multilingual TTS Readiness
    // =========================================================================

    @Test
    fun `phase 5 ai repository flags revoked plans immediately and separates verified vs unverified meds in prompt`() = runBlocking {
        val aiRepo = VoxAiRepository()
        val revokedMeta = DemoSeedData.sampleCarePlanMeta().copy(
            planStatus = PlanStatus.REVOKED.name,
            clinicianName = "Dr. Meera Nair"
        )
        val chunks = aiRepo.streamGroundedResponse(
            userQuery = "Can I change my dressing tonight?",
            language = VoxLanguage.ENGLISH,
            profile = PatientProfile(patientName = "Ananya"),
            carePlanMeta = revokedMeta,
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList()

        assertEquals(1, chunks.size)
        val reply = chunks.first() as AiResponseChunk.Complete
        assertTrue(reply.text.contains("revoked", ignoreCase = true))

        val prompt = aiRepo.buildGroundedPrompt(
            userQuery = "What medicine am I taking?",
            language = VoxLanguage.ENGLISH,
            profile = PatientProfile(patientName = "Ananya"),
            carePlanMeta = DemoSeedData.sampleCarePlanMeta().copy(clinicianVerified = true),
            careSteps = DemoSeedData.sampleCareSteps(),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList(),
            medications = listOf(
                MedicationInstruction(
                    id = "m1",
                    medicationName = "Mupirocin 2%",
                    clinicianApprovedDosage = "Thin layer",
                    clinicianApprovedFrequency = "Twice daily",
                    prescribingClinician = "Dr. Meera Nair",
                    verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name
                ),
                MedicationInstruction(
                    id = "m2",
                    medicationName = "Herb Mix",
                    verificationStatus = MedicationVerificationStatus.UNVERIFIED_MENTION.name
                )
            )
        )
        assertTrue(prompt.contains("CLINICIAN-VERIFIED MEDICATIONS"))
        assertTrue(prompt.contains("Mupirocin 2%"))
        assertTrue(prompt.contains("UNVERIFIED VOICE MENTIONS"))
        assertTrue(prompt.contains("Herb Mix"))
    }

    @Test
    fun `phase 5 tts evaluator reports honest readiness across 5 speech modes without fabricating latency`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val unconfiguredRemote = Maya2RemoteTtsProvider(
            appContext = context,
            baseUrlProvider = { "" }
        )
        assertFalse(unconfiguredRemote.isConfigured)

        val outcomes = VoxTtsComparisonEvaluator.evaluateReadiness(
            androidAvailability = mapOf(
                VoxLanguage.ENGLISH to TtsVoiceStatus.READY,
                VoxLanguage.KANNADA to TtsVoiceStatus.MISSING_VOICE_PACK,
                VoxLanguage.HINDI to TtsVoiceStatus.READY
            ),
            remoteProvider = unconfiguredRemote
        )
        assertEquals(10, outcomes.size) // 5 samples x 2 providers
        assertTrue(outcomes.all { !it.isSimulated && it.measuredLatencyMs == null })

        val androidKn = outcomes.first {
            it.providerId == VoxTtsProviderChoice.ANDROID_TTS.id && it.languageCode == "kn"
        }
        assertEquals(TtsVoiceStatus.MISSING_VOICE_PACK, androidKn.voicePackStatus)

        val remoteOutcomes = outcomes.filter { it.providerId == VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE.id }
        assertTrue(remoteOutcomes.all { !it.isConfigured })
    }

    // =========================================================================
    // PHASE 6 & PHASE 7: Offline Retry Queue, Banners & Backup Security Audit
    // =========================================================================

    @Test
    fun `phase 6 offline retry queue and staleness banners operate reliably`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val queue = OfflineNoteRetryQueue(context)
        queue.clearAll("uid_q_test")

        val note = VoiceNote(
            noteId = "vn_offline_1",
            patientId = "uid_q_test",
            originalTranscript = "Mild pain near knee dressing",
            summary = "Patient reported mild pain."
        )
        val qId = queue.enqueueVoiceNote("uid_q_test", note)
        assertEquals(1, queue.pendingCount("uid_q_test"))
        queue.incrementVoiceNoteRetry("uid_q_test", qId)
        assertEquals(1, queue.loadPendingVoiceNotes("uid_q_test").first().retryCount)

        var retryTriggered = false
        composeRule.setContent {
            VoxCareTheme {
                VoiceNotesScreen(
                    language = VoxLanguage.ENGLISH,
                    spokenLanguage = VoxLanguage.ENGLISH,
                    profile = PatientProfile(patientName = "Ramesh"),
                    voiceNotesState = UiState.Success(emptyList()),
                    draftState = null,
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
                    onSaveDraft = { _, _ -> },
                    onDiscardDraft = {},
                    onUpdateNote = {},
                    onDeleteNote = {},
                    onSpeakNote = {},
                    onOpenPhotoJournal = {},
                    pendingRetryCount = 2,
                    onRetryOfflineSync = { retryTriggered = true }
                )
            }
        }

        composeRule.onNodeWithTag("voice_notes_pending_sync_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_notes_retry_sync_button").performClick()
        assertTrue(retryTriggered)

        queue.removeVoiceNote("uid_q_test", qId)
        assertEquals(0, queue.pendingCount("uid_q_test"))
    }

    @Test
    fun `phase 6 home dashboard displays staleness and revoked plan banners`() {
        // HomeDashboardScreen renders staleness & revoked plan warnings
        val staleInfo = OfflineCarePlanCache.evaluateStaleness(
            OfflineCarePlanSnapshot(
                meta = DemoSeedData.sampleCarePlanMeta().copy(planStatus = PlanStatus.REVOKED.name),
                steps = DemoSeedData.sampleCareSteps(),
                lastSyncedAtMillis = System.currentTimeMillis() - 30L * 3_600_000L,
                lastSyncedLabel = "Yesterday"
            )
        )
        composeRule.setContent {
            VoxCareTheme {
                HomeDashboardScreen(
                    language = VoxLanguage.ENGLISH,
                    profileState = UiState.Success(PatientProfile(patientName = "Ananya")),
                    carePlanMetaState = UiState.Success(DemoSeedData.sampleCarePlanMeta().copy(planStatus = PlanStatus.REVOKED.name)),
                    careStepsState = UiState.Success(DemoSeedData.sampleCareSteps()),
                    remindersState = UiState.Success(emptyList()),
                    offlineSnapshot = null,
                    isUsingOfflineCache = true,
                    onOpenVoiceAssistant = {},
                    onOpenCarePlan = {},
                    onOpenVoiceNotes = {},
                    onOpenReminders = {},
                    onOpenNearbyCare = {},
                    onOpenSettings = {},
                    onOpenEmergencyHelp = {},
                    offlineStaleness = staleInfo
                )
            }
        }
        composeRule.onNodeWithTag("home_staleness_warning_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_revoked_plan_banner").assertIsDisplayed()
    }

    @Test
    fun `phase 7 backup rules and data extraction rules exclude sensitive health storage`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backupXml = context.resources.getXml(R.xml.backup_rules)
        val extractionXml = context.resources.getXml(R.xml.data_extraction_rules)

        fun collectPaths(parser: android.content.res.XmlResourceParser): List<String> {
            val found = mutableListOf<String>()
            var event = parser.eventType
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (event == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "exclude") {
                    for (i in 0 until parser.attributeCount) {
                        if (parser.getAttributeName(i) == "path") {
                            found.add(parser.getAttributeValue(i))
                        }
                    }
                }
                event = parser.next()
            }
            return found
        }

        val backupExcludes = collectPaths(backupXml)
        val extractionExcludes = collectPaths(extractionXml)

        listOf(
            "voxcare_offline_cache.xml",
            "voxcare_offline_retry_queue.xml",
            "voxcare_app_preferences.xml",
            "voxcare_theme_prefs.xml",
            "consented_note_audio",
            "journal_photos"
        ).forEach { expectedPath ->
            assertTrue("backup_rules missing $expectedPath", backupExcludes.contains(expectedPath))
            assertTrue("data_extraction_rules missing $expectedPath", extractionExcludes.contains(expectedPath))
        }
    }
}
