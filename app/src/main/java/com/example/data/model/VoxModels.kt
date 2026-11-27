package com.example.data.model

import androidx.annotation.Keep
import com.example.data.local.VoxVoiceEngineMode
import com.example.i18n.VoxLanguage
import com.example.ui.theme.VoxThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

enum class NoteCategory(val displayLabel: String) {
    PATIENT_NOTE("Patient Note"),
    DOCTOR_ADVICE("Doctor's Advice"),
    UNKNOWN("Uncategorized Note");

    companion object {
        fun safeValueOf(raw: String?): NoteCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PATIENT_NOTE
    }
}

enum class SpeakerRole(val displayLabel: String) {
    PATIENT("Patient speaking"),
    DOCTOR("Doctor speaking"),
    OTHER("Other speaker"),
    UNKNOWN("Unknown speaker");

    companion object {
        fun safeValueOf(raw: String?): SpeakerRole {
            if (raw.equals("OTHER_UNKNOWN", ignoreCase = true)) return OTHER
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
        }
    }
}

enum class MedicationVerificationStatus(val displayLabel: String) {
    UNVERIFIED_MENTION("Unverified Mention"),
    PATIENT_CONFIRMED("Patient Confirmed Word"),
    CLINICIAN_VERIFIED("Clinician Verified Rx");

    companion object {
        fun safeValueOf(raw: String?): MedicationVerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNVERIFIED_MENTION
    }
}

@Keep
data class PatientCondition(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val clinicianOrPlanReference: String = "",
    val active: Boolean = true,
    val clinicianVerified: Boolean = false
)

object ConditionPresets {
    val commonConditions = listOf(
        "Post-operative recovery",
        "Diabetes",
        "Hypertension",
        "Arthritis"
    )

    fun toJson(conditions: List<PatientCondition>): String {
        val array = JSONArray()
        conditions.forEach { condition ->
            val cleanName = condition.name.trim()
            if (cleanName.isNotEmpty()) {
                array.put(
                    JSONObject().apply {
                        put("id", condition.id.ifBlank { cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_") })
                        put("name", cleanName.take(80))
                        put("description", condition.description.trim().take(240))
                        put("clinicianOrPlanReference", condition.clinicianOrPlanReference.trim().take(140))
                        put("active", condition.active)
                        // Safety: patient-entered conditions remain patient-reported until clinician verification exists
                        put("clinicianVerified", false)
                    }
                )
            }
        }
        return array.toString()
    }

    fun fromJson(rawJson: String?): List<PatientCondition> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        return try {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        add(
                            PatientCondition(
                                id = obj.optString("id", "cond_$i"),
                                name = name,
                                description = obj.optString("description", ""),
                                clinicianOrPlanReference = obj.optString("clinicianOrPlanReference", ""),
                                active = obj.optBoolean("active", true),
                                clinicianVerified = obj.optBoolean("clinicianVerified", false)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MedicationInstruction(
    @DocumentId val id: String = "",
    val medicationName: String = "",
    val clinicianApprovedDosage: String = "",
    val clinicianApprovedFrequency: String = "",
    val timingSlots: List<String> = emptyList(),
    val startDate: String = "",
    val endDate: String = "",
    val prescribingClinician: String = "",
    val prescribingClinicianUid: String = "",
    val clinicianLicenseNumber: String = "",
    val verificationStatus: String = MedicationVerificationStatus.UNVERIFIED_MENTION.name,
    val sourceNoteOrPrescriptionRef: String = "",
    val notes: String = "",
    val patientUnderstood: Boolean = false,
    val patientUnderstoodAtLabel: String = "",
    val revoked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun verificationStatusEnum(): MedicationVerificationStatus =
        MedicationVerificationStatus.safeValueOf(verificationStatus)

    fun isSafeForScheduledReminder(): Boolean =
        !revoked &&
            verificationStatusEnum() == MedicationVerificationStatus.CLINICIAN_VERIFIED &&
            prescribingClinician.isNotBlank() &&
            clinicianApprovedDosage.isNotBlank() &&
            clinicianApprovedFrequency.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class PatientProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val patientName: String = "",
    val ageRange: String = "",
    val procedureType: String = "",
    val conditionsJson: String = "[]",
    val conditionsSkipped: Boolean = false,
    val preferredLanguage: String = "en",
    val spokenLanguageCode: String = "en",
    val voiceOutputLanguageCode: String = "en",
    val autoDetectLanguage: Boolean = true,
    val autoTranslateNotes: Boolean = true,
    val voiceSpeed: Double = 0.90,
    val voiceEngineMode: String = VoxVoiceEngineMode.ON_DEVICE.code,
    val themeMode: String = VoxThemeMode.SYSTEM.code,
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val caregiverRelation: String = "",
    val consentHealthData: Boolean = false,
    val consentCaregiverShare: Boolean = false,
    val consentLocationMaps: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val reminderSoundEnabled: Boolean = true,
    val reminderVibrationEnabled: Boolean = true,
    val onboardingDone: Boolean = false,
    val largeTextEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false,
    val reduceAnimationsEnabled: Boolean = false,
    val gentleSpeechPace: Boolean = true,
    val privacyHideLockscreenDetails: Boolean = true,
    val clinicianPhone: String = "",
    val emergencyNumber: String = "112",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun language(): VoxLanguage = VoxLanguage.fromCode(preferredLanguage)

    fun spokenLanguage(): VoxLanguage = VoxLanguage.fromCode(spokenLanguageCode.ifBlank { preferredLanguage })

    fun voiceOutputLanguage(): VoxLanguage = VoxLanguage.fromCode(voiceOutputLanguageCode.ifBlank { preferredLanguage })

    fun resolvedThemeMode(): VoxThemeMode = VoxThemeMode.fromCode(themeMode)

    fun resolvedVoiceSpeed(): Float = voiceSpeed.toFloat().coerceIn(0.75f, 1.25f)

    fun parsedConditions(): List<PatientCondition> {
        val parsed = ConditionPresets.fromJson(conditionsJson)
        if (parsed.isNotEmpty()) return parsed
        val fallback = procedureType.trim()
        return if (fallback.isNotEmpty()) {
            listOf(
                PatientCondition(
                    id = "legacy_primary",
                    name = fallback,
                    description = "",
                    clinicianOrPlanReference = "",
                    active = true,
                    clinicianVerified = false
                )
            )
        } else {
            emptyList()
        }
    }

    fun activeConditionSummary(fallbackLabel: String): String {
        val activeNames = parsedConditions().filter { it.active }.map { it.name.trim() }.filter { it.isNotEmpty() }
        return if (activeNames.isNotEmpty()) {
            activeNames.joinToString(" · ")
        } else {
            procedureType.ifBlank { fallbackLabel }
        }
    }

    fun validatedEmergencyNumber(): String {
        val cleaned = emergencyNumber.filter { it.isDigit() || it == '+' }.take(16)
        return cleaned.ifBlank { "112" }
    }
}

enum class PlanStatus(val label: String) {
    APPROVED("Approved"),
    SUPERSEDED("Superseded"),
    EXPIRED("Expired"),
    REVOKED("Revoked"),
    UNKNOWN("Unknown");

    companion object {
        fun safeValueOf(raw: String?): PlanStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

@Keep
@IgnoreExtraProperties
data class CarePlanMeta(
    @DocumentId val id: String = "",
    val planTitle: String = "",
    val planVersion: String = "v1.0",
    val clinicianName: String = "",
    val clinicName: String = "",
    val sourceLabel: String = "",
    val aboutPlan: String = "",
    val warningSigns: String = "",
    val planStatus: String = PlanStatus.UNKNOWN.name,
    /** Firestore timestamp assigned from the clinician-selected expiry date. */
    val expiresAt: Timestamp? = null,
    val lastUpdatedLabel: String = "",
    val nextAppointmentTitle: String = "",
    val nextAppointmentDateTime: String = "",
    val sampleData: Boolean = true,
    val clinicianVerified: Boolean = false,
    val verifiedByClinicianUid: String = "",
    val clinicianLicenseNumber: String = "",
    val approvedAtLabel: String = "",
    val revokedAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): PlanStatus = PlanStatus.safeValueOf(planStatus)

    fun isEligibleForPatientInstructions(nowMillis: Long = System.currentTimeMillis()): Boolean =
        statusEnum() == PlanStatus.APPROVED && clinicianVerified && !sampleData &&
            expiresAt?.toDate()?.time?.let { it > nowMillis } == true
}

enum class CareStepCategory {
    DRESSING,
    HYGIENE,
    OBSERVATION,
    APPOINTMENT,
    MEDICATION_RX;

    companion object {
        fun safeValueOf(raw: String?): CareStepCategory =
            entries.firstOrNull { it.name == raw } ?: DRESSING
    }
}

@Keep
@IgnoreExtraProperties
data class CareStep(
    @DocumentId val id: String = "",
    val stepOrder: Int = 1,
    val title: String = "",
    val instruction: String = "",
    val instructionKn: String = "",
    val instructionHi: String = "",
    val scheduledDateLabel: String = "",
    val scheduledTimeLabel: String = "",
    val category: String = CareStepCategory.DRESSING.name,
    val completed: Boolean = false,
    val completedAtLabel: String = "",
    val clinicianSource: String = "",
    val lastUpdatedLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): CareStepCategory = CareStepCategory.safeValueOf(category)

    fun localizedInstruction(language: VoxLanguage): String = when (language) {
        VoxLanguage.ENGLISH -> instruction
        VoxLanguage.KANNADA -> instructionKn.ifBlank { instruction }
        VoxLanguage.HINDI -> instructionHi.ifBlank { instruction }
        else -> instruction
    }
}

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String = "",
    val symptoms: String = "",
    val concerningFlag: Boolean = false,
    val activityType: String = "Dressing Check",
    val photoUri: String = "",
    val sharedWithCaregiver: Boolean = false,
    val recordedAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceNote(
    @DocumentId val id: String = "",
    val noteId: String = "",
    val patientId: String = "",
    val category: String = NoteCategory.PATIENT_NOTE.name,
    val createdAtMillis: Long = 0L,
    val recordedAtLabel: String = "",
    val speakerRole: String = SpeakerRole.PATIENT.name,
    val clinicianName: String = "",
    val originalLanguageCode: String = "en",
    val originalLanguageLabel: String = "English",
    val originalTranscript: String = "",
    val translatedLanguageCode: String = "en",
    val translatedTranscript: String = "",
    val summary: String = "",
    val patientObservation: String = "",
    val painOrDiscomfort: String = "",
    val careActivity: String = "",
    val questionsOrConcerns: String = "",
    val mentionedSymptoms: String = "",
    val mentionedActivities: String = "",
    val mentionedMedication: String = "",
    val mentionedFollowUp: String = "",
    val mentionedPrecautions: String = "",
    val uncertainTerms: String = "",
    val additionalNotes: String = "",
    val userConfirmed: Boolean = true,
    val clinicianVerified: Boolean = false,
    val verifiedByClinicianUid: String = "",
    val verifiedAtLabel: String = "",
    val recordingReference: String = "",
    val audioRetainedWithConsent: Boolean = false,
    val diarizedSegmentsJson: String = "[]",
    val concerningFlag: Boolean = false,
    val sharedWithCaregiver: Boolean = false,
    val usedOfflineFallback: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun originalLanguage(): VoxLanguage = VoxLanguage.fromCode(originalLanguageCode)
    fun translatedLanguage(): VoxLanguage = VoxLanguage.fromCode(translatedLanguageCode)
    fun categoryEnum(): NoteCategory = NoteCategory.safeValueOf(category)
    fun speakerRoleEnum(): SpeakerRole = SpeakerRole.safeValueOf(speakerRole)
    fun effectiveNoteId(): String = noteId.ifBlank { id }
    fun effectiveSummary(): String =
        summary.ifBlank { patientObservation.ifBlank { translatedTranscript.ifBlank { originalTranscript } } }

    fun sanitizedForSave(ownerUid: String): VoiceNote = copy(
        patientId = ownerUid,
        // Medical safety: capturing Doctor's Advice by voice NEVER auto-verifies clinician sign-off
        clinicianVerified = false,
        verifiedByClinicianUid = "",
        verifiedAtLabel = "",
        audioRetainedWithConsent = audioRetainedWithConsent && recordingReference.isNotBlank()
    )
}

enum class ReminderType {
    CARE_STEP,
    APPOINTMENT,
    MEDICATION_RX;

    companion object {
        fun safeValueOf(raw: String?): ReminderType =
            entries.firstOrNull { it.name == raw } ?: CARE_STEP
    }
}

@Keep
@IgnoreExtraProperties
data class CareReminder(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val reminderType: String = ReminderType.CARE_STEP.name,
    val hourOfDay: Int = 9,
    val minute: Int = 0,
    val dateLabel: String = "",
    val scheduledDateIso: String = "",
    val timingSlot: String = "",
    val medicationId: String = "",
    val enabled: Boolean = true,
    val completed: Boolean = false,
    val completedAtLabel: String = "",
    val missedAcknowledged: Boolean = false,
    val prescriptionSource: String = "",
    val calendarSyncReady: Boolean = true,
    val calendarSyncStatus: String = "LOCAL_SCHEDULED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): ReminderType = ReminderType.safeValueOf(reminderType)

    fun formattedTime(): String {
        val amPm = if (hourOfDay >= 12) "PM" else "AM"
        val hour12 = when {
            hourOfDay == 0 -> 12
            hourOfDay > 12 -> hourOfDay - 12
            else -> hourOfDay
        }
        return "%02d:%02d %s".format(hour12, minute, amPm)
    }

    fun isMissed(nowHour: Int, nowMinute: Int, todayIso: String): Boolean {
        if (completed || !enabled) return false
        if (scheduledDateIso.isNotBlank() && scheduledDateIso != todayIso) {
            return scheduledDateIso < todayIso
        }
        return (hourOfDay * 60 + minute) < (nowHour * 60 + nowMinute)
    }
}

enum class VoiceRole {
    USER,
    ASSISTANT;

    companion object {
        fun safeValueOf(raw: String?): VoiceRole =
            entries.firstOrNull { it.name == raw } ?: ASSISTANT
    }
}

@Keep
@IgnoreExtraProperties
data class VoiceMessage(
    @DocumentId val id: String = "",
    val role: String = VoiceRole.ASSISTANT.name,
    val text: String = "",
    val languageCode: String = "en",
    val escalationAlert: Boolean = false,
    /** Empty on legacy records; legacy assistant content is never presumed clinically verified. */
    val clinicalEvidenceId: String = "",
    val clinicalPlanId: String = "",
    val clinicalPlanVersion: String = "",
    val clinicalPatientUid: String = "",
    /** Set only in memory by the user-scoped history observer; never written to Firestore. */
    val historyOwnerUid: String = "",
    val timestampLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): VoiceRole = VoiceRole.safeValueOf(role)
}

@Keep
@IgnoreExtraProperties
data class SharedCarePlanToken(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val planTitle: String = "",
    val planVersion: String = "v1.0",
    val clinicianName: String = "",
    val clinicName: String = "",
    val sourceLabel: String = "",
    val aboutPlan: String = "",
    val warningSigns: String = "",
    val nextAppointmentTitle: String = "",
    val nextAppointmentDateTime: String = "",
    val stepsJson: String = "[]",
    val expiresAtMillis: Long = 0L,
    val revoked: Boolean = false,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpiredNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        revoked || expiresAtMillis <= nowMillis
}

@Keep
@IgnoreExtraProperties
data class CaregiverLink(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val patientDisplayName: String = "",
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val caregiverRelation: String = "",
    val allowViewCarePlan: Boolean = true,
    val allowViewConsentedJournal: Boolean = false,
    val revoked: Boolean = false,
    val expiresAtMillis: Long = 0L,
    val carePlanSummaryJson: String = "{}",
    val consentedJournalJson: String = "[]",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActiveNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !revoked && expiresAtMillis > nowMillis
}

@Keep
@IgnoreExtraProperties
data class AccessAuditLog(
    @DocumentId val id: String = "",
    val actorLabel: String = "",
    val action: String = "",
    val details: String = "",
    val timestampLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClinicianProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val fullName: String = "",
    val credentials: String = "",
    val specialty: String = "",
    val clinicName: String = "",
    val licenseNumber: String = "",
    val phone: String = "",
    val verifiedClinician: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClinicianInvite(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val patientDisplayName: String = "",
    val allowViewNotes: Boolean = true,
    val allowViewObservations: Boolean = true,
    val allowManageCarePlan: Boolean = true,
    val allowPrescribeMeds: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val revoked: Boolean = false,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActiveNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !revoked && expiresAtMillis > nowMillis
}

@Keep
@IgnoreExtraProperties
data class ClinicianPatientLink(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val patientUid: String = "",
    val patientDisplayName: String = "",
    val clinicianUid: String = "",
    val clinicianName: String = "",
    val clinicianCredentials: String = "",
    val clinicName: String = "",
    val clinicianLicenseNumber: String = "",
    val allowViewNotes: Boolean = true,
    val allowViewObservations: Boolean = true,
    val allowManageCarePlan: Boolean = true,
    val allowPrescribeMeds: Boolean = true,
    val revoked: Boolean = false,
    val expiresAtMillis: Long = 0L,
    val acceptedAtLabel: String = "",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActiveNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !revoked && expiresAtMillis > nowMillis
}

@Keep
@IgnoreExtraProperties
data class CarePlanVersionRecord(
    @DocumentId val id: String = "",
    val planTitle: String = "",
    val planVersion: String = "v1.0",
    val clinicianName: String = "",
    val clinicName: String = "",
    val clinicianUid: String = "",
    val clinicianVerified: Boolean = false,
    val planStatus: String = PlanStatus.UNKNOWN.name,
    /** Firestore timestamp assigned from the clinician-selected expiry date. */
    val expiresAt: Timestamp? = null,
    val aboutPlan: String = "",
    val warningSigns: String = "",
    val nextAppointmentTitle: String = "",
    val nextAppointmentDateTime: String = "",
    val stepsJson: String = "[]",
    val summaryNote: String = "",
    val createdAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): PlanStatus = PlanStatus.safeValueOf(planStatus)
}

data class OfflineCarePlanSnapshot(
    val meta: CarePlanMeta,
    val steps: List<CareStep>,
    val lastSyncedAtMillis: Long,
    val lastSyncedLabel: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object DemoSeedData {
    fun sampleCarePlanMeta(): CarePlanMeta = CarePlanMeta(
        id = "current",
        planTitle = "Post-Operative Knee Incision Care (Sample)",
        planVersion = "v1.0",
        clinicianName = "Dr. Meera Nair, MS (General Surgery)",
        clinicName = "St. Martha's Surgical Recovery Clinic",
        sourceLabel = "Clinician Discharge Summary · Sample Data",
        aboutPlan = "Structured 7-day home recovery plan covering hand hygiene, dry sterile dressing changes, sponge-bath protection, and symptom observation prior to suture review.",
        warningSigns = "Fever above 100.4°F (38°C), spreading redness or warmth, pus or foul-smelling drainage, heavy bleeding soaking gauze, wound separation, or severe worsening pain.",
        planStatus = PlanStatus.APPROVED.name,
        lastUpdatedLabel = "Nov 22, 2026",
        nextAppointmentTitle = "Suture Inspection & Dressing Review",
        nextAppointmentDateTime = "Nov 25, 2026 · 10:30 AM",
        sampleData = true
    )

    fun sampleCareSteps(): List<CareStep> = listOf(
        CareStep(
            id = "step_1",
            stepOrder = 1,
            title = "Hand Hygiene Before Dressing Care",
            instruction = "Wash both hands thoroughly with soap and clean running water for at least 20 seconds, then dry with a clean single-use towel before touching the dressing area.",
            instructionKn = "ಡ್ರೆಸ್ಸಿಂಗ್ ಪ್ರದೇಶವನ್ನು ಮುಟ್ಟುವ ಮೊದಲು ಕನಿಷ್ಠ 20 ಸೆಕೆಂಡುಗಳ ಕಾಲ ಸಾಬೂನು ಮತ್ತು ಶುದ್ಧ ಹರಿಯುವ ನೀರಿನಿಂದ ಎರಡೂ ಕೈಗಳನ್ನು ತೊಳೆದು ಸ್ವಚ್ಛವಾದ ಟವೆಲ್‌ನಿಂದ ಒಣಗಿಸಿ.",
            instructionHi = "पट्टी वाले हिस्से को छूने से पहले कम से कम 20 सेकंड तक साबुन और साफ बहते पानी से दोनों हाथ अच्छी तरह धोएं और साफ तौलिए से सुखाएं।",
            scheduledDateLabel = "Today, Nov 23",
            scheduledTimeLabel = "08:00 AM",
            category = CareStepCategory.HYGIENE.name,
            completed = true,
            completedAtLabel = "Completed Today · 08:15 AM",
            clinicianSource = "Dr. Meera Nair · Discharge Plan (Sample)",
            lastUpdatedLabel = "Nov 22, 2026"
        ),
        CareStep(
            id = "step_2",
            stepOrder = 2,
            title = "Evening Sterile Dressing Change",
            instruction = "Gently peel off the outer tape from the edges inward. Leave the inner sterile pad dry unless soiled, gently dab the surrounding skin with sterile normal saline if instructed, and apply a fresh dry sterile gauze pad.",
            instructionKn = "ಹೊರಗಿನ ಟೇಪ್ ಅನ್ನು ಅಂಚುಗಳಿಂದ ಒಳಕ್ಕೆ ನಿಧಾನವಾಗಿ ತೆಗೆಯಿರಿ. ವೈದ್ಯರು ಸೂಚಿಸಿದಂತೆ ಸುತ್ತಮುತ್ತಲಿನ ಚರ್ಮವನ್ನು ಸ್ಟೆರೈಲ್ ಸಲೈನ್‌ನಿಂದ ಮೃದುವಾಗಿ ಒರೆಸಿ, ಹೊಸ ಒಣ ಸ್ಟೆರೈಲ್ ಗಾಜ್ ಪ್ಯಾಡ್ ಹಾಕಿ.",
            instructionHi = "बाहरी टेप को किनारों से अंदर की ओर धीरे से हटाएं। डॉक्टर के निर्देशानुसार आसपास की त्वचा को स्टराइल सलाइन से हल्के से साफ करें और नया सूखा स्टराइल गॉज पैड लगाएं।",
            scheduledDateLabel = "Today, Nov 23",
            scheduledTimeLabel = "06:00 PM",
            category = CareStepCategory.DRESSING.name,
            completed = false,
            completedAtLabel = "",
            clinicianSource = "Dr. Meera Nair · Discharge Plan (Sample)",
            lastUpdatedLabel = "Nov 22, 2026"
        ),
        CareStep(
            id = "step_3",
            stepOrder = 3,
            title = "Daily Comfort & Incision Check",
            instruction = "Observe the outer dressing for excessive dampness, unusual odor, spreading warmth, or increasing pain. Contact Dr. Meera Nair's clinic immediately if you develop fever above 100.4°F (38°C) or sudden swelling.",
            instructionKn = "ಹೊರಗಿನ ಡ್ರೆಸ್ಸಿಂಗ್‌ನಲ್ಲಿ ಅತಿಯಾದ ತೇವ, ದುರ್ವಾಸನೆ, ಹರಡುವ ಕೆಂಪು ಅಥವಾ ಹೆಚ್ಚುತ್ತಿರುವ ನೋವು ಇದೆಯೇ ಗಮನಿಸಿ. ಜ್ವರ ಅಥವಾ ತೀವ್ರ ಊತ ಕಂಡುಬಂದರೆ ತಕ್ಷಣ ಡಾ. ಮೀರಾ ನಾಯರ್ ಅವರ ಕ್ಲಿನಿಕ್ ಅನ್ನು ಸಂಪರ್ಕಿಸಿ.",
            instructionHi = "बाहरी पट्टी पर अधिक नमी, असामान्य गंध, फैलती लालिमा या बढ़ते दर्द पर ध्यान दें। यदि बुखार 100.4°F से अधिक हो या अचानक सूजन बढ़े, तो तुरंत डॉ. मीरा नायर के क्लिनिक से संपर्क करें।",
            scheduledDateLabel = "Today, Nov 23",
            scheduledTimeLabel = "08:30 PM",
            category = CareStepCategory.OBSERVATION.name,
            completed = false,
            completedAtLabel = "",
            clinicianSource = "Dr. Meera Nair · Discharge Plan (Sample)",
            lastUpdatedLabel = "Nov 22, 2026"
        ),
        CareStep(
            id = "step_4",
            stepOrder = 4,
            title = "Keep Incision Dry During Sponge Bath",
            instruction = "Avoid soaking the knee incision in bath water. Use a waterproof cover recommended by your surgical nurse during a sponge bath and keep the dressing completely dry.",
            instructionKn = "ಸ್ನಾನದ ನೀರಿನಲ್ಲಿ ಗಾಯವನ್ನು ನೆನೆಸಬೇಡಿ. ಸ್ಪಾಂಜ್ ಸ್ನಾನದ ಸಮಯದಲ್ಲಿ ಶುಶ್ರೂಷಕರು ಶಿಫಾರಸು ಮಾಡಿದ ಜಲನಿರೋಧಕ ಕವರ್ ಬಳಸಿ ಮತ್ತು ಡ್ರೆಸ್ಸಿಂಗ್ ಅನ್ನು ಸಂಪೂರ್ಣವಾಗಿ ಒಣಗಿಸಿಡಿ.",
            instructionHi = "घुटने के चीरे को नहाने के पानी में न भिगोएं। स्पंज बाथ के दौरान नर्स द्वारा सुझाए गए वाटरप्रूफ कवर का उपयोग करें और पट्टी को पूरी तरह सूखा रखें।",
            scheduledDateLabel = "Tomorrow, Nov 24",
            scheduledTimeLabel = "09:00 AM",
            category = CareStepCategory.HYGIENE.name,
            completed = false,
            completedAtLabel = "",
            clinicianSource = "Dr. Meera Nair · Discharge Plan (Sample)",
            lastUpdatedLabel = "Nov 22, 2026"
        ),
        CareStep(
            id = "step_5",
            stepOrder = 5,
            title = "Follow-Up Clinic Review",
            instruction = "Attend your scheduled surgical outpatient visit for suture inspection and clinician dressing reassessment. Bring your Care Journal log with you.",
            instructionKn = "ಹೊಲಿಗೆ ಪರಿಶೀಲನೆ ಮತ್ತು ವೈದ್ಯರ ಮರುಪರಿಶೀಲನೆಗಾಗಿ ನಿಗದಿತ ಕ್ಲಿನಿಕ್ ಭೇಟಿಗೆ ಹಾಜರಾಗಿ. ನಿಮ್ಮ ಆರೈಕೆ ದಿನಚರಿಯನ್ನು ಜೊತೆಗೆ ತೆಗೆದುಕೊಂಡು ಹೋಗಿ.",
            instructionHi = "टांकों की जांच और डॉक्टर द्वारा पट्टी के मूल्यांकन के लिए निर्धारित क्लिनिक विज़िट पर जाएं। अपनी देखभाल डायरी साथ ले जाएं।",
            scheduledDateLabel = "Wed, Nov 25",
            scheduledTimeLabel = "10:30 AM",
            category = CareStepCategory.APPOINTMENT.name,
            completed = false,
            completedAtLabel = "",
            clinicianSource = "St. Martha's Surgical Recovery Clinic (Sample)",
            lastUpdatedLabel = "Nov 22, 2026"
        )
    )

    fun sampleJournalEntries(): List<JournalEntry> = listOf(
        JournalEntry(
            id = "journal_1",
            title = "Morning Hygiene & Dry Dressing Check (Sample)",
            notes = "Washed hands and checked outer dressing edge. Gauze remains clean, dry, and securely taped.",
            symptoms = "Mild stiffness around the knee when standing up; no fever.",
            concerningFlag = false,
            activityType = "Dressing Check",
            photoUri = "",
            sharedWithCaregiver = true,
            recordedAtLabel = "Nov 23, 2026 · 08:20 AM"
        ),
        JournalEntry(
            id = "journal_2",
            title = "Evening Rest & Elevation Log (Sample)",
            notes = "Kept leg elevated on two pillows for 30 minutes after dinner as advised at discharge.",
            symptoms = "Comfortable, pain level low (2/10).",
            concerningFlag = false,
            activityType = "Comfort & Rest",
            photoUri = "",
            sharedWithCaregiver = true,
            recordedAtLabel = "Nov 22, 2026 · 08:45 PM"
        )
    )

    fun sampleReminders(): List<CareReminder> = listOf(
        CareReminder(
            id = "rem_1",
            title = "Evening Sterile Dressing Change (Sample)",
            description = "Follow clinician-approved Step 2 after washing hands.",
            reminderType = ReminderType.CARE_STEP.name,
            hourOfDay = 18,
            minute = 0,
            dateLabel = "Today · 06:00 PM",
            enabled = true,
            completed = false,
            completedAtLabel = "",
            prescriptionSource = "",
            calendarSyncReady = true,
            calendarSyncStatus = "LOCAL_SCHEDULED"
        ),
        CareReminder(
            id = "rem_2",
            title = "Evening Comfort & Incision Check (Sample)",
            description = "Record any new symptoms in your Care Journal.",
            reminderType = ReminderType.CARE_STEP.name,
            hourOfDay = 20,
            minute = 30,
            dateLabel = "Daily · 08:30 PM",
            enabled = true,
            completed = false,
            completedAtLabel = "",
            prescriptionSource = "",
            calendarSyncReady = true,
            calendarSyncStatus = "LOCAL_SCHEDULED"
        ),
        CareReminder(
            id = "rem_3",
            title = "Suture Inspection Appointment (Sample)",
            description = "St. Martha's Surgical Recovery Clinic · Bring Care Journal.",
            reminderType = ReminderType.APPOINTMENT.name,
            hourOfDay = 10,
            minute = 30,
            dateLabel = "Nov 25, 2026 · 10:30 AM",
            enabled = true,
            completed = false,
            completedAtLabel = "",
            prescriptionSource = "",
            calendarSyncReady = true,
            calendarSyncStatus = "SYNC_READY"
        )
    )

    fun samplePatientConditions(): List<PatientCondition> = listOf(
        PatientCondition(
            id = "demo_cond_knee",
            name = "Post-operative knee recovery",
            description = "7-day home sterile dressing and mobility monitoring (Sample Demo)",
            clinicianOrPlanReference = "Post-Operative Knee Incision Care (Sample)",
            active = true,
            clinicianVerified = false
        ),
        PatientCondition(
            id = "demo_cond_diabetes",
            name = "Type 2 Diabetes",
            description = "Blood sugar and foot/incision healing awareness (Sample Demo)",
            clinicianOrPlanReference = "Patient-reported co-condition",
            active = true,
            clinicianVerified = false
        ),
        PatientCondition(
            id = "demo_cond_htn",
            name = "Hypertension",
            description = "Routine morning blood pressure check (Sample Demo)",
            clinicianOrPlanReference = "Patient-reported co-condition",
            active = true,
            clinicianVerified = false
        )
    )

    fun sampleCarePlanVersion(): CarePlanVersionRecord = CarePlanVersionRecord(
        id = "demo_ver_1",
        planTitle = "Post-Operative Knee Incision Care (Sample)",
        planVersion = "v1.0",
        clinicianName = "Dr. Meera Nair, MS (General Surgery)",
        clinicName = "St. Martha's Surgical Recovery Clinic",
        clinicianUid = "",
        clinicianVerified = false,
        planStatus = PlanStatus.APPROVED.name,
        aboutPlan = sampleCarePlanMeta().aboutPlan,
        warningSigns = sampleCarePlanMeta().warningSigns,
        nextAppointmentTitle = sampleCarePlanMeta().nextAppointmentTitle,
        nextAppointmentDateTime = sampleCarePlanMeta().nextAppointmentDateTime,
        stepsJson = "[]",
        summaryNote = "Initial sample recovery plan seeded for hackathon demonstration.",
        createdAtLabel = "Nov 22, 2026 · 09:00 AM"
    )

    fun sampleVoiceNotes(ownerUid: String): List<VoiceNote> = listOf(
        VoiceNote(
            id = "demo_note_kn_1",
            noteId = "demo_note_kn_1",
            patientId = ownerUid,
            category = NoteCategory.PATIENT_NOTE.name,
            createdAtMillis = 1795400000000L,
            recordedAtLabel = "Nov 23, 2026 · 09:15 AM",
            speakerRole = SpeakerRole.PATIENT.name,
            clinicianName = "",
            originalLanguageCode = VoxLanguage.KANNADA.code,
            originalLanguageLabel = VoxLanguage.KANNADA.englishLabel,
            originalTranscript = "ನನ್ನ ಮೊಣಕಾಲಿನ ಗಾಯ ಸ್ವಲ್ಪ ಬಿಗಿಯಾಗಿದೆ, ಆದರೆ ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ ಮತ್ತು ಜ್ವರವಿಲ್ಲ.",
            translatedLanguageCode = VoxLanguage.ENGLISH.code,
            translatedTranscript = "My knee incision feels slightly tight, but the dressing is dry and I have no fever.",
            summary = "Sample patient note (Kannada): Mild tightness around knee; dressing dry; no fever.",
            patientObservation = "My knee incision feels slightly tight, dressing remains dry.",
            painOrDiscomfort = "Mild tightness (2/10)",
            careActivity = "Checked outer dressing",
            questionsOrConcerns = "Can I walk indoors for 10 minutes today?",
            mentionedSymptoms = "mild tightness",
            mentionedActivities = "dressing dry",
            userConfirmed = true,
            clinicianVerified = false,
            sharedWithCaregiver = true,
            usedOfflineFallback = false
        ),
        VoiceNote(
            id = "demo_note_hi_doc_1",
            noteId = "demo_note_hi_doc_1",
            patientId = ownerUid,
            category = NoteCategory.DOCTOR_ADVICE.name,
            createdAtMillis = 1795403600000L,
            recordedAtLabel = "Nov 23, 2026 · 11:00 AM",
            speakerRole = SpeakerRole.DOCTOR.name,
            clinicianName = "Dr. Meera Nair (Sample Demo)",
            originalLanguageCode = VoxLanguage.HINDI.code,
            originalLanguageLabel = VoxLanguage.HINDI.englishLabel,
            originalTranscript = "पट्टी को सूखा रखें, हाथ धोकर ही साफ करें और बुखार या लालिमा बढ़े तो क्लिनिक को बताएं।",
            translatedLanguageCode = VoxLanguage.ENGLISH.code,
            translatedTranscript = "Keep the dressing dry, wash your hands before cleaning, and contact the clinic if fever or spreading redness develops.",
            summary = "Sample clinician advice capture (Hindi — Unverified): Keep dressing dry, wash hands, watch for fever or redness.",
            patientObservation = "Keep the dressing dry and wash hands before cleaning.",
            careActivity = "Keep dressing dry; wash hands before care",
            mentionedMedication = "Paracetamol 500mg",
            mentionedFollowUp = "Nov 25, 2026 · 10:30 AM",
            mentionedPrecautions = "Report fever above 100.4°F or spreading redness",
            userConfirmed = true,
            clinicianVerified = false,
            sharedWithCaregiver = false,
            usedOfflineFallback = false
        )
    )

    fun sampleMedicationMention(): MedicationInstruction = MedicationInstruction(
        id = "demo_med_mention_1",
        medicationName = "Paracetamol 500mg (Sample Demo — Unverified Mention)",
        clinicianApprovedDosage = "",
        clinicianApprovedFrequency = "",
        timingSlots = emptyList(),
        prescribingClinician = "",
        prescribingClinicianUid = "",
        verificationStatus = MedicationVerificationStatus.PATIENT_CONFIRMED.name,
        sourceNoteOrPrescriptionRef = "Sample Voice Note demo_note_hi_doc_1",
        notes = "Sample mention only. Medication reminders remain locked until a linked clinician verifies dosage and schedule in the Clinician Portal.",
        patientUnderstood = true,
        patientUnderstoodAtLabel = "Nov 23, 2026 · 11:05 AM",
        revoked = false
    )
}
