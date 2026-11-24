package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OfflineNoteRetryQueue
import com.example.data.local.VoxPreferencesStore
import com.example.data.model.CarePlanMeta
import com.example.data.model.CareStep
import com.example.data.model.DemoSeedData
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.PlanStatus
import com.example.data.model.SpeakerRole
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.viewmodel.VoxCareViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase8ValidationRegressionTest {

    @Test
    fun `offline retry queue preserves deterministic journal and voice note IDs without duplicating retries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val queue = OfflineNoteRetryQueue(context)
        val uid = "phase8_uid_retry"
        queue.clearAll(uid)

        val journal = JournalEntry(
            id = "journal_det_12345678",
            title = "Evening Dressing Check",
            notes = "Dry and clean",
            symptoms = "None",
            concerningFlag = false,
            activityType = "Dressing Check",
            sharedWithCaregiver = false,
            recordedAtLabel = "Nov 24, 2026 · 07:00 PM"
        )
        queue.enqueueJournalEntry(uid, journal)
        // Re-enqueueing same ID must deduplicate instead of creating duplicates
        queue.enqueueJournalEntry(uid, journal.copy(notes = "Updated offline note"))

        val pendingJournals = queue.loadPendingJournalEntries(uid)
        assertEquals(1, pendingJournals.size)
        assertEquals("journal_det_12345678", pendingJournals.first().entry.id)
        assertEquals("Updated offline note", pendingJournals.first().entry.notes)

        val voiceNote = VoiceNote(
            noteId = "vn_det_87654321",
            patientId = uid,
            category = NoteCategory.PATIENT_NOTE.name,
            originalLanguageCode = VoxLanguage.KANNADA.code,
            originalTranscript = "ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ"
        )
        queue.enqueueVoiceNote(uid, voiceNote)
        queue.enqueueVoiceNote(uid, voiceNote)
        val pendingNotes = queue.loadPendingVoiceNotes(uid)
        assertEquals(1, pendingNotes.size)
        assertEquals("vn_det_87654321", pendingNotes.first().note.noteId)

        queue.clearAll(uid)
    }

    @Test
    fun `tts safety gate blocks revoked care plans and distinguishes verified vs unverified voice notes`() {
        val step = CareStep(
            id = "s1",
            title = "Evening Sterile Dressing Change",
            instruction = "Keep the gauze dry.",
            instructionKn = "ಗಾಜ್ ಅನ್ನು ಒಣಗಿಸಿಡಿ."
        )

        val revokedDecision = VoxCareViewModel.resolveStepSpeechPayload(
            step = step,
            meta = CarePlanMeta(
                planTitle = "Knee Care",
                clinicianName = "Dr. Meera Nair",
                planStatus = PlanStatus.REVOKED.name,
                clinicianVerified = true,
                sampleData = false
            ),
            language = VoxLanguage.ENGLISH
        )
        assertFalse(revokedDecision.allowed)
        assertNotNull(revokedDecision.blockedBanner)
        assertTrue(revokedDecision.blockedBanner!!.contains("revoked", ignoreCase = true))

        val sampleDecision = VoxCareViewModel.resolveStepSpeechPayload(
            step = step,
            meta = DemoSeedData.sampleCarePlanMeta(),
            language = VoxLanguage.KANNADA
        )
        assertTrue(sampleDecision.allowed)
        assertTrue(sampleDecision.textToSpeak.contains("unverified", ignoreCase = true))
        assertTrue(sampleDecision.textToSpeak.contains("ಗಾಜ್ ಅನ್ನು ಒಣಗಿಸಿಡಿ."))

        val verifiedDecision = VoxCareViewModel.resolveStepSpeechPayload(
            step = step,
            meta = CarePlanMeta(
                planTitle = "Knee Care",
                planStatus = PlanStatus.APPROVED.name,
                clinicianVerified = true,
                sampleData = false
            ),
            language = VoxLanguage.ENGLISH
        )
        assertTrue(verifiedDecision.allowed)
        assertFalse(verifiedDecision.textToSpeak.contains("unverified", ignoreCase = true))

        val unverifiedDocAdvice = VoiceNote(
            category = NoteCategory.DOCTOR_ADVICE.name,
            speakerRole = SpeakerRole.DOCTOR.name,
            originalLanguageCode = VoxLanguage.HINDI.code,
            originalTranscript = "पट्टी को सूखा रखें",
            translatedLanguageCode = VoxLanguage.ENGLISH.code,
            translatedTranscript = "Keep dressing dry",
            clinicianVerified = false
        )
        val (unverifiedText, unverifiedLang) = VoxCareViewModel.resolveVoiceNoteSpeechPayload(
            note = unverifiedDocAdvice,
            preferredOutputLanguage = VoxLanguage.ENGLISH
        )
        assertEquals(VoxLanguage.ENGLISH, unverifiedLang)
        assertTrue(unverifiedText.startsWith("Unverified patient-recorded doctor's advice"))

        val verifiedDocAdvice = unverifiedDocAdvice.copy(clinicianVerified = true)
        val (verifiedText, _) = VoxCareViewModel.resolveVoiceNoteSpeechPayload(
            note = verifiedDocAdvice,
            preferredOutputLanguage = VoxLanguage.ENGLISH
        )
        assertEquals("Keep dressing dry", verifiedText)
    }

    @Test
    fun `hackathon demo seed provides multi condition bilingual notes version history and unverified medication gate`() {
        val conditions = DemoSeedData.samplePatientConditions()
        assertEquals(3, conditions.size)
        assertTrue(conditions.all { !it.clinicianVerified })

        val version = DemoSeedData.sampleCarePlanVersion()
        assertFalse(version.clinicianVerified)
        assertEquals("v1.0", version.planVersion)

        val notes = DemoSeedData.sampleVoiceNotes("demo_uid")
        assertEquals(2, notes.size)
        assertEquals(VoxLanguage.KANNADA.code, notes[0].originalLanguageCode)
        assertEquals(NoteCategory.PATIENT_NOTE.name, notes[0].category)
        assertEquals(VoxLanguage.HINDI.code, notes[1].originalLanguageCode)
        assertEquals(NoteCategory.DOCTOR_ADVICE.name, notes[1].category)
        assertTrue(notes.all { !it.clinicianVerified })

        val medMention = DemoSeedData.sampleMedicationMention()
        assertEquals(MedicationVerificationStatus.PATIENT_CONFIRMED.name, medMention.verificationStatus)
        assertFalse(medMention.isSafeForScheduledReminder())
    }

    @Test
    fun `manifest enforces least privilege permissions and remote backend url requires https`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(permissions.contains(Manifest.permission.INTERNET))
        assertTrue(permissions.contains(Manifest.permission.RECORD_AUDIO))
        assertTrue(permissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
        assertFalse(permissions.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(permissions.contains("android.permission.WRITE_EXTERNAL_STORAGE"))
        assertFalse(permissions.contains("android.permission.READ_MEDIA_IMAGES"))
        assertFalse(permissions.contains("android.permission.READ_MEDIA_VIDEO"))
        assertFalse(permissions.contains(Manifest.permission.ACCESS_FINE_LOCATION))

        assertTrue(VoxPreferencesStore.isValidRemoteBackendUrl("https://voice.voxcare.example.org"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("http://voice.voxcare.example.org"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl("https://"))
        assertFalse(VoxPreferencesStore.isValidRemoteBackendUrl(""))
    }
}
