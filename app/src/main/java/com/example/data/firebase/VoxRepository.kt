package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.OfflineCarePlanCache
import com.example.data.local.VoxVoiceEngineMode
import com.example.data.model.AccessAuditLog
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.CaregiverLink
import com.example.data.model.ClinicianInvite
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.ClinicianProfile
import com.example.data.model.ConditionPresets
import com.example.data.model.DemoSeedData
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.SharedCarePlanToken
import com.example.data.model.SpeakerRole
import com.example.data.model.VoiceMessage
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.ui.theme.VoxThemeMode
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CarePlanServerFreshness(
    val metaFromCache: Boolean,
    val stepsFromCache: Boolean,
    val medicationsFromCache: Boolean
) {
    val isServerConfirmed: Boolean get() = !metaFromCache && !stepsFromCache && !medicationsFromCache
}

data class ServerConfirmedClinicalPlan(
    val meta: CarePlanMeta? = null,
    val steps: List<CareStep> = emptyList(),
    val medications: List<MedicationInstruction> = emptyList(),
    val isServerConfirmed: Boolean = false
)

private data class ObservedSnapshot<T>(val value: T, val isFromCache: Boolean)

class VoxRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing VoxCare records.")

    private fun <T> observeStreamError(
        flow: Flow<T>,
        userId: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observePatientProfile(userId: String): Flow<PatientProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                PatientProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else {
                            null
                        }
                    },
                userId,
                OperationType.GET,
                path
            )
        )
    }

    fun observeCarePlanMeta(userId: String): Flow<CarePlanMeta?> = flow {
        val path = "users/$userId/carePlanMeta/current"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("carePlanMeta").document("current")
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                CarePlanMeta::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else {
                            null
                        }
                    },
                userId,
                OperationType.GET,
                path
            )
        )
    }

    fun observeCareSteps(userId: String): Flow<List<CareStep>> = flow {
        val path = "users/$userId/careSteps"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("careSteps")
                    .orderBy("stepOrder", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CareStep::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    /**
     * Carries data and its Firestore provenance together. Metadata-only changes are included so
     * cached-to-server transitions are observable without allowing cached values to authorize AI.
     */
    fun observeServerConfirmedClinicalPlan(userId: String): Flow<ServerConfirmedClinicalPlan> {
        val userRef = db.collection("users").document(userId)
        val meta = userRef.collection("carePlanMeta").document("current")
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                ObservedSnapshot(
                    snapshot.toObject(CarePlanMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    snapshot.metadata.isFromCache
                )
            }
        val steps = userRef.collection("careSteps")
            .orderBy("stepOrder", Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                ObservedSnapshot(
                    snapshot.toObjects(CareStep::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    snapshot.metadata.isFromCache
                )
            }
        val medications = userRef.collection("medications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                ObservedSnapshot(
                    snapshot.toObjects(MedicationInstruction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    snapshot.metadata.isFromCache
                )
            }
        return combine(meta, steps, medications) { observedMeta, observedSteps, observedMeds ->
            ServerConfirmedClinicalPlan(
                meta = observedMeta.value,
                steps = observedSteps.value,
                medications = observedMeds.value,
                isServerConfirmed = CarePlanServerFreshness(
                    metaFromCache = observedMeta.isFromCache,
                    stepsFromCache = observedSteps.isFromCache,
                    medicationsFromCache = observedMeds.isFromCache
                ).isServerConfirmed
            )
        }.distinctUntilChanged().catch { error ->
            if (error is CancellationException) throw error
            Log.w("VoxRepository", "Care-plan server freshness could not be confirmed")
            emit(ServerConfirmedClinicalPlan())
        }
    }

    fun observeJournalEntries(userId: String): Flow<List<JournalEntry>> = flow {
        val path = "users/$userId/journalEntries"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("journalEntries")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            JournalEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeReminders(userId: String): Flow<List<CareReminder>> = flow {
        val path = "users/$userId/reminders"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("reminders")
                    .orderBy("hourOfDay", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CareReminder::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeVoiceHistory(userId: String): Flow<List<VoiceMessage>> = flow {
        val path = "users/$userId/voiceHistory"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("voiceHistory")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            VoiceMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).map { it.copy(historyOwnerUid = userId) }
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeVoiceNotes(userId: String): Flow<List<VoiceNote>> = flow {
        val path = "users/$userId/voiceNotes"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("voiceNotes")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            VoiceNote::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeAccessLogs(userId: String): Flow<List<AccessAuditLog>> = flow {
        val path = "users/$userId/accessLogs"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("accessLogs")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            AccessAuditLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeOwnedSharedPlans(userId: String): Flow<List<SharedCarePlanToken>> = flow {
        val path = "sharedCarePlans"
        emitAll(
            observeStreamError(
                db.collection("sharedCarePlans")
                    .whereEqualTo("ownerUid", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SharedCarePlanToken::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeCaregiverLinks(userId: String): Flow<List<CaregiverLink>> = flow {
        val path = "caregiverLinks"
        emitAll(
            observeStreamError(
                db.collection("caregiverLinks")
                    .whereEqualTo("ownerUid", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CaregiverLink::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeMedications(userId: String): Flow<List<MedicationInstruction>> = flow {
        val path = "users/$userId/medications"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("medications")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            MedicationInstruction::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeCarePlanVersions(userId: String): Flow<List<CarePlanVersionRecord>> = flow {
        val path = "users/$userId/carePlanVersions"
        emitAll(
            observeStreamError(
                db.collection("users").document(userId)
                    .collection("carePlanVersions")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CarePlanVersionRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                userId,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeClinicianProfile(clinicianUid: String): Flow<ClinicianProfile?> = flow {
        val path = "clinicians/$clinicianUid"
        emitAll(
            observeStreamError(
                db.collection("clinicians").document(clinicianUid)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                ClinicianProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else {
                            null
                        }
                    },
                clinicianUid,
                OperationType.GET,
                path
            )
        )
    }

    fun observeClinicianInvites(patientUid: String): Flow<List<ClinicianInvite>> = flow {
        val path = "clinicianInvites"
        emitAll(
            observeStreamError(
                db.collection("clinicianInvites")
                    .whereEqualTo("patientUid", patientUid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ClinicianInvite::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                patientUid,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeClinicianLinksForPatient(patientUid: String): Flow<List<ClinicianPatientLink>> = flow {
        val path = "clinicianPatientLinks"
        emitAll(
            observeStreamError(
                db.collection("clinicianPatientLinks")
                    .whereEqualTo("patientUid", patientUid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ClinicianPatientLink::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                patientUid,
                OperationType.LIST,
                path
            )
        )
    }

    fun observePatientsForClinician(clinicianUid: String): Flow<List<ClinicianPatientLink>> = flow {
        val path = "clinicianPatientLinks"
        emitAll(
            observeStreamError(
                db.collection("clinicianPatientLinks")
                    .whereEqualTo("clinicianUid", clinicianUid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ClinicianPatientLink::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                clinicianUid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun savePatientProfile(profile: PatientProfile): Result<Unit> {
        val targetUid = profile.userId.ifBlank { auth.currentUser?.uid ?: "unauthenticated" }
        val docPath = "users/$targetUid"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            val cleanName = profile.patientName.trim().take(80).ifBlank { "Patient" }
            val cleanLanguage = VoxLanguage.fromCode(profile.preferredLanguage).code
            val cleanSpokenLang = VoxLanguage.fromCode(profile.spokenLanguageCode.ifBlank { cleanLanguage }).code
            val cleanOutputLang = VoxLanguage.fromCode(profile.voiceOutputLanguageCode.ifBlank { cleanLanguage }).code
            val cleanVoiceSpeed = profile.voiceSpeed.coerceIn(0.75, 1.25)
            val cleanVoiceEngine = VoxVoiceEngineMode.fromCode(profile.voiceEngineMode).code
            val cleanThemeMode = VoxThemeMode.fromCode(profile.themeMode).code
            val cleanEmergency = profile.emergencyNumber.filter { it.isDigit() || it == '+' }.take(20).ifBlank { "112" }
            val cleanClinicianPhone = profile.clinicianPhone.trim().take(30)

            val cleanConditionsJson = profile.conditionsJson.takeIf { it.isNotBlank() }?.take(4000) ?: "[]"

            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "patientName" to cleanName,
                    "ageRange" to profile.ageRange.trim().take(30),
                    "procedureType" to profile.procedureType.trim().take(120),
                    "conditionsJson" to cleanConditionsJson,
                    "conditionsSkipped" to profile.conditionsSkipped,
                    "preferredLanguage" to cleanLanguage,
                    "spokenLanguageCode" to cleanSpokenLang,
                    "voiceOutputLanguageCode" to cleanOutputLang,
                    "autoDetectLanguage" to profile.autoDetectLanguage,
                    "autoTranslateNotes" to profile.autoTranslateNotes,
                    "voiceSpeed" to cleanVoiceSpeed,
                    "voiceEngineMode" to cleanVoiceEngine,
                    "themeMode" to cleanThemeMode,
                    "caregiverName" to profile.caregiverName.trim().take(80),
                    "caregiverPhone" to profile.caregiverPhone.trim().take(30),
                    "caregiverRelation" to profile.caregiverRelation.trim().take(40),
                    "consentHealthData" to profile.consentHealthData,
                    "consentCaregiverShare" to profile.consentCaregiverShare,
                    "consentLocationMaps" to profile.consentLocationMaps,
                    "notificationsEnabled" to profile.notificationsEnabled,
                    "reminderSoundEnabled" to profile.reminderSoundEnabled,
                    "reminderVibrationEnabled" to profile.reminderVibrationEnabled,
                    "onboardingDone" to profile.onboardingDone,
                    "largeTextEnabled" to profile.largeTextEnabled,
                    "highContrastEnabled" to profile.highContrastEnabled,
                    "reduceAnimationsEnabled" to profile.reduceAnimationsEnabled,
                    "gentleSpeechPace" to profile.gentleSpeechPace,
                    "privacyHideLockscreenDetails" to profile.privacyHideLockscreenDetails,
                    "clinicianPhone" to cleanClinicianPhone,
                    "emergencyNumber" to cleanEmergency,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "patientName" to cleanName,
                    "ageRange" to profile.ageRange.trim().take(30),
                    "procedureType" to profile.procedureType.trim().take(120),
                    "conditionsJson" to cleanConditionsJson,
                    "conditionsSkipped" to profile.conditionsSkipped,
                    "preferredLanguage" to cleanLanguage,
                    "spokenLanguageCode" to cleanSpokenLang,
                    "voiceOutputLanguageCode" to cleanOutputLang,
                    "autoDetectLanguage" to profile.autoDetectLanguage,
                    "autoTranslateNotes" to profile.autoTranslateNotes,
                    "voiceSpeed" to cleanVoiceSpeed,
                    "voiceEngineMode" to cleanVoiceEngine,
                    "themeMode" to cleanThemeMode,
                    "caregiverName" to profile.caregiverName.trim().take(80),
                    "caregiverPhone" to profile.caregiverPhone.trim().take(30),
                    "caregiverRelation" to profile.caregiverRelation.trim().take(40),
                    "consentHealthData" to profile.consentHealthData,
                    "consentCaregiverShare" to profile.consentCaregiverShare,
                    "consentLocationMaps" to profile.consentLocationMaps,
                    "notificationsEnabled" to profile.notificationsEnabled,
                    "reminderSoundEnabled" to profile.reminderSoundEnabled,
                    "reminderVibrationEnabled" to profile.reminderVibrationEnabled,
                    "onboardingDone" to profile.onboardingDone,
                    "largeTextEnabled" to profile.largeTextEnabled,
                    "highContrastEnabled" to profile.highContrastEnabled,
                    "reduceAnimationsEnabled" to profile.reduceAnimationsEnabled,
                    "gentleSpeechPace" to profile.gentleSpeechPace,
                    "privacyHideLockscreenDetails" to profile.privacyHideLockscreenDetails,
                    "clinicianPhone" to cleanClinicianPhone,
                    "emergencyNumber" to cleanEmergency,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun ensureSampleDemoDataSeeded(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/carePlanMeta/current"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val metaRef = userRef.collection("carePlanMeta").document("current")
            docPath = metaRef.path
            val metaSnap = metaRef.get().await()
            if (!metaSnap.exists()) {
                seedSampleDemoDataInternal(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resetSampleDemoData(applyDemoConditions: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/carePlanMeta/current"
        return try {
            val authedUid = requireUserId()
            seedSampleDemoDataInternal(authedUid, applyDemoConditions = applyDemoConditions)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun seedSampleDemoDataInternal(
        uid: String,
        applyDemoConditions: Boolean = false
    ) {
        val userRef = db.collection("users").document(uid)
        val batch = db.batch()

        val meta = DemoSeedData.sampleCarePlanMeta()
        val metaRef = userRef.collection("carePlanMeta").document("current")
        val metaUpdateFields = mapOf(
            "planTitle" to meta.planTitle,
            "planVersion" to meta.planVersion,
            "clinicianName" to meta.clinicianName,
            "clinicName" to meta.clinicName,
            "sourceLabel" to meta.sourceLabel,
            "aboutPlan" to meta.aboutPlan,
            "warningSigns" to meta.warningSigns,
            "planStatus" to meta.planStatus,
            "lastUpdatedLabel" to meta.lastUpdatedLabel,
            "nextAppointmentTitle" to meta.nextAppointmentTitle,
            "nextAppointmentDateTime" to meta.nextAppointmentDateTime,
            "sampleData" to meta.sampleData,
            "clinicianVerified" to false,
            "verifiedByClinicianUid" to "",
            "clinicianLicenseNumber" to "",
            "approvedAtLabel" to "",
            "revokedAtLabel" to "",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (metaRef.get().await().exists()) {
            batch.update(metaRef, metaUpdateFields)
        } else {
            batch.set(metaRef, metaUpdateFields + mapOf("createdAt" to FieldValue.serverTimestamp()))
        }

        DemoSeedData.sampleCareSteps().forEach { step ->
            val stepRef = userRef.collection("careSteps").document(step.id)
            val stepUpdateFields = mapOf(
                "stepOrder" to step.stepOrder,
                "title" to step.title,
                "instruction" to step.instruction,
                "instructionKn" to step.instructionKn,
                "instructionHi" to step.instructionHi,
                "scheduledDateLabel" to step.scheduledDateLabel,
                "scheduledTimeLabel" to step.scheduledTimeLabel,
                "category" to step.category,
                "completed" to step.completed,
                "completedAtLabel" to step.completedAtLabel,
                "clinicianSource" to step.clinicianSource,
                "lastUpdatedLabel" to step.lastUpdatedLabel,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (stepRef.get().await().exists()) {
                batch.update(stepRef, stepUpdateFields)
            } else {
                batch.set(stepRef, stepUpdateFields + mapOf("createdAt" to FieldValue.serverTimestamp()))
            }
        }

        DemoSeedData.sampleJournalEntries().forEach { entry ->
            val entryRef = userRef.collection("journalEntries").document(entry.id)
            if (entryRef.get().await().exists()) {
                batch.update(
                    entryRef,
                    mapOf(
                        "title" to entry.title,
                        "activityType" to entry.activityType,
                        "notes" to entry.notes,
                        "symptoms" to entry.symptoms,
                        "concerningFlag" to entry.concerningFlag,
                        "sharedWithCaregiver" to entry.sharedWithCaregiver,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    entryRef,
                    mapOf(
                        "title" to entry.title,
                        "notes" to entry.notes,
                        "symptoms" to entry.symptoms,
                        "concerningFlag" to entry.concerningFlag,
                        "activityType" to entry.activityType,
                        "sharedWithCaregiver" to entry.sharedWithCaregiver,
                        "recordedAtLabel" to entry.recordedAtLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        DemoSeedData.sampleReminders().forEach { rem ->
            val remRef = userRef.collection("reminders").document(rem.id)
            if (remRef.get().await().exists()) {
                batch.update(
                    remRef,
                    mapOf(
                        "title" to rem.title,
                        "description" to rem.description,
                        "hourOfDay" to rem.hourOfDay,
                        "minute" to rem.minute,
                        "dateLabel" to rem.dateLabel,
                        "scheduledDateIso" to rem.scheduledDateIso,
                        "timingSlot" to rem.timingSlot,
                        "enabled" to rem.enabled,
                        "completed" to rem.completed,
                        "completedAtLabel" to rem.completedAtLabel,
                        "missedAcknowledged" to rem.missedAcknowledged,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    remRef,
                    mapOf(
                        "title" to rem.title,
                        "description" to rem.description,
                        "reminderType" to rem.reminderType,
                        "hourOfDay" to rem.hourOfDay,
                        "minute" to rem.minute,
                        "dateLabel" to rem.dateLabel,
                        "scheduledDateIso" to rem.scheduledDateIso,
                        "timingSlot" to rem.timingSlot,
                        "medicationId" to rem.medicationId,
                        "enabled" to rem.enabled,
                        "completed" to rem.completed,
                        "completedAtLabel" to rem.completedAtLabel,
                        "missedAcknowledged" to rem.missedAcknowledged,
                        "calendarSyncReady" to rem.calendarSyncReady,
                        "calendarSyncStatus" to rem.calendarSyncStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        // carePlanVersions forbids updates in firestore.rules -> create only if missing
        val ver = DemoSeedData.sampleCarePlanVersion()
        val verRef = userRef.collection("carePlanVersions").document(ver.id)
        if (!verRef.get().await().exists()) {
            batch.set(
                verRef,
                mapOf(
                    "planTitle" to ver.planTitle,
                    "planVersion" to ver.planVersion,
                    "clinicianName" to ver.clinicianName,
                    "clinicName" to ver.clinicName,
                    "clinicianUid" to "",
                    "clinicianVerified" to false,
                    "planStatus" to ver.planStatus,
                    "aboutPlan" to ver.aboutPlan,
                    "warningSigns" to ver.warningSigns,
                    "nextAppointmentTitle" to ver.nextAppointmentTitle,
                    "nextAppointmentDateTime" to ver.nextAppointmentDateTime,
                    "stepsJson" to OfflineCarePlanCache.stepsToJsonArray(DemoSeedData.sampleCareSteps()).toString().take(19000),
                    "summaryNote" to ver.summaryNote,
                    "createdAtLabel" to ver.createdAtLabel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        // Seed or restore sample Kannada patient note & Hindi doctor's advice note (unverified)
        DemoSeedData.sampleVoiceNotes(uid).forEach { note ->
            val noteRef = userRef.collection("voiceNotes").document(note.id)
            val noteSnap = noteRef.get().await()
            val mutableNoteFields = mapOf(
                "category" to note.category,
                "speakerRole" to note.speakerRole,
                "clinicianName" to note.clinicianName,
                "originalTranscript" to note.originalTranscript,
                "translatedTranscript" to note.translatedTranscript,
                "summary" to note.summary,
                "patientObservation" to note.patientObservation,
                "painOrDiscomfort" to note.painOrDiscomfort,
                "careActivity" to note.careActivity,
                "questionsOrConcerns" to note.questionsOrConcerns,
                "mentionedSymptoms" to note.mentionedSymptoms,
                "mentionedActivities" to note.mentionedActivities,
                "mentionedMedication" to note.mentionedMedication,
                "mentionedFollowUp" to note.mentionedFollowUp,
                "mentionedPrecautions" to note.mentionedPrecautions,
                "uncertainTerms" to note.uncertainTerms,
                "additionalNotes" to note.additionalNotes,
                "userConfirmed" to note.userConfirmed,
                "clinicianVerified" to false,
                "verifiedByClinicianUid" to "",
                "verifiedAtLabel" to "",
                "recordingReference" to "",
                "audioRetainedWithConsent" to false,
                "diarizedSegmentsJson" to "[]",
                "concerningFlag" to note.concerningFlag,
                "sharedWithCaregiver" to note.sharedWithCaregiver,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!noteSnap.exists()) {
                batch.set(
                    noteRef,
                    mutableNoteFields + mapOf(
                        "noteId" to note.noteId,
                        "patientId" to uid,
                        "createdAtMillis" to note.createdAtMillis,
                        "recordedAtLabel" to note.recordedAtLabel,
                        "originalLanguageCode" to note.originalLanguageCode,
                        "originalLanguageLabel" to note.originalLanguageLabel,
                        "translatedLanguageCode" to note.translatedLanguageCode,
                        "usedOfflineFallback" to note.usedOfflineFallback,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(noteRef, mutableNoteFields)
            }
        }

        // Seed or restore unverified sample medication mention (proves clinician-verification safety gate)
        val med = DemoSeedData.sampleMedicationMention()
        val medRef = userRef.collection("medications").document(med.id)
        val medSnap = medRef.get().await()
        if (!medSnap.exists()) {
            batch.set(
                medRef,
                mapOf(
                    "medicationName" to med.medicationName,
                    "clinicianApprovedDosage" to med.clinicianApprovedDosage,
                    "clinicianApprovedFrequency" to med.clinicianApprovedFrequency,
                    "timingSlots" to med.timingSlots,
                    "startDate" to med.startDate,
                    "endDate" to med.endDate,
                    "prescribingClinician" to "",
                    "prescribingClinicianUid" to "",
                    "clinicianLicenseNumber" to "",
                    "verificationStatus" to med.verificationStatus,
                    "sourceNoteOrPrescriptionRef" to med.sourceNoteOrPrescriptionRef,
                    "notes" to med.notes,
                    "patientUnderstood" to med.patientUnderstood,
                    "patientUnderstoodAtLabel" to med.patientUnderstoodAtLabel,
                    "revoked" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else if (medSnap.getString("verificationStatus") != "CLINICIAN_VERIFIED") {
            batch.update(
                medRef,
                mapOf(
                    "patientUnderstood" to med.patientUnderstood,
                    "patientUnderstoodAtLabel" to med.patientUnderstoodAtLabel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        if (applyDemoConditions && userRef.get().await().exists()) {
            val demoConditions = DemoSeedData.samplePatientConditions()
            batch.update(
                userRef,
                mapOf(
                    "conditionsJson" to ConditionPresets.toJson(demoConditions),
                    "conditionsSkipped" to false,
                    "procedureType" to demoConditions.joinToString(" · ") { it.name }.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.commit().await()
    }

    suspend fun saveClinicianCarePlan(
        meta: CarePlanMeta,
        steps: List<CareStep>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/carePlanMeta/current"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val metaRef = userRef.collection("carePlanMeta").document("current")
            docPath = metaRef.path

            val existingStepsSnap = userRef.collection("careSteps").get().await()
            val batch = db.batch()
            existingStepsSnap.documents.forEach { batch.delete(it.reference) }

            val nowDateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
            val cleanTitle = meta.planTitle.trim().take(140).ifBlank { "Home Care Plan" }
            val cleanVersion = meta.planVersion.trim().take(30).ifBlank { "v1.0" }
            val cleanClinician = meta.clinicianName.trim().take(100).ifBlank { "Attending Clinician" }
            val cleanClinic = meta.clinicName.trim().take(120).ifBlank { "Surgical Recovery Clinic" }
            val cleanAbout = meta.aboutPlan.trim().take(1000)
            val cleanWarnings = meta.warningSigns.trim().take(1000)
            val cleanStatus = PlanStatus.safeValueOf(meta.planStatus).name
            val cleanUpdated = meta.lastUpdatedLabel.ifBlank { nowDateLabel }.take(60)
            val cleanApptTitle = meta.nextAppointmentTitle.trim().take(120).ifBlank { "Follow-Up Visit" }
            val cleanApptDate = meta.nextAppointmentDateTime.trim().take(80).ifBlank { "To be confirmed" }

            batch.set(
                metaRef,
                mapOf(
                    "planTitle" to cleanTitle,
                    "planVersion" to cleanVersion,
                    "clinicianName" to cleanClinician,
                    "clinicName" to cleanClinic,
                    "sourceLabel" to meta.sourceLabel.trim().take(140).ifBlank { "Patient-Entered Discharge Summary" },
                    "aboutPlan" to cleanAbout,
                    "warningSigns" to cleanWarnings,
                    "planStatus" to cleanStatus,
                    "expiresAt" to (meta.expiresAt ?: Timestamp(Date(0L))),
                    "lastUpdatedLabel" to cleanUpdated,
                    "nextAppointmentTitle" to cleanApptTitle,
                    "nextAppointmentDateTime" to cleanApptDate,
                    "sampleData" to meta.sampleData,
                    // Anti-spoofing: patient self-entry never sets clinicianVerified = true
                    "clinicianVerified" to false,
                    "verifiedByClinicianUid" to "",
                    "clinicianLicenseNumber" to "",
                    "approvedAtLabel" to "",
                    "revokedAtLabel" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val sanitizedSteps = steps.mapIndexed { index, step ->
                val cleanId = step.id.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) } ?: "step_${index + 1}"
                step.copy(
                    id = cleanId,
                    stepOrder = (index + 1).coerceIn(1, 100),
                    title = step.title.trim().take(120).ifBlank { "Care Step ${index + 1}" },
                    instruction = step.instruction.trim().take(1500).ifBlank { "Follow clinician instructions." },
                    instructionKn = step.instructionKn.trim().take(1500),
                    instructionHi = step.instructionHi.trim().take(1500),
                    scheduledDateLabel = step.scheduledDateLabel.trim().take(80).ifBlank { "Daily" },
                    scheduledTimeLabel = step.scheduledTimeLabel.trim().take(40).ifBlank { "09:00 AM" },
                    clinicianSource = step.clinicianSource.trim().take(140)
                        .ifBlank { "$cleanClinician · $cleanVersion" },
                    lastUpdatedLabel = step.lastUpdatedLabel.ifBlank { nowDateLabel }.take(60)
                )
            }

            sanitizedSteps.forEach { step ->
                val stepRef = userRef.collection("careSteps").document(step.id)
                batch.set(
                    stepRef,
                    mapOf(
                        "stepOrder" to step.stepOrder,
                        "title" to step.title,
                        "instruction" to step.instruction,
                        "instructionKn" to step.instructionKn,
                        "instructionHi" to step.instructionHi,
                        "scheduledDateLabel" to step.scheduledDateLabel,
                        "scheduledTimeLabel" to step.scheduledTimeLabel,
                        "category" to step.categoryEnum().name,
                        "completed" to step.completed,
                        "completedAtLabel" to step.completedAtLabel.take(60),
                        "clinicianSource" to step.clinicianSource,
                        "lastUpdatedLabel" to step.lastUpdatedLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val versionRef = userRef.collection("carePlanVersions").document()
            val versionCreatedLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            batch.set(
                versionRef,
                mapOf(
                    "planTitle" to cleanTitle,
                    "planVersion" to cleanVersion,
                    "clinicianName" to cleanClinician,
                    "clinicName" to cleanClinic,
                    "clinicianUid" to "",
                    "clinicianVerified" to false,
                    "planStatus" to cleanStatus,
                    "aboutPlan" to cleanAbout,
                    "warningSigns" to cleanWarnings,
                    "nextAppointmentTitle" to cleanApptTitle,
                    "nextAppointmentDateTime" to cleanApptDate,
                    "stepsJson" to OfflineCarePlanCache.stepsToJsonArray(sanitizedSteps).toString().take(19000),
                    "summaryNote" to "Self-entered discharge summary (${sanitizedSteps.size} steps)",
                    "createdAtLabel" to versionCreatedLabel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            logAccessEventInternal(
                uid = uid,
                actorLabel = "Patient Self-Entry",
                action = "CARE_PLAN_UPDATED",
                details = "Saved ${cleanTitle.take(60)} ($cleanVersion) · Unverified self-entry"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleCareStepCompletion(stepId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/careSteps/$stepId"
        return try {
            val uid = requireUserId()
            require(stepId.isNotBlank()) { "Step ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("careSteps").document(stepId)
            docPath = docRef.path
            val nowLabel = if (completed) {
                "Completed · ${SimpleDateFormat("MMM d, hh:mm a", Locale.US).format(Date())}"
            } else {
                ""
            }
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "completedAtLabel" to nowLabel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addJournalEntry(entry: JournalEntry): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journalEntries"
        return try {
            val uid = requireUserId()
            val cleanId = entry.id.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$")) }
            val journalCol = db.collection("users").document(uid).collection("journalEntries")
            val docRef = if (cleanId != null) journalCol.document(cleanId) else journalCol.document()
            docPath = docRef.path
            if (cleanId != null && docRef.get().await().exists()) {
                return Result.success(Unit)
            }
            val payload = buildMap<String, Any> {
                put("title", entry.title.trim().take(120).ifBlank { "Care Check-in" })
                put("notes", entry.notes.trim().take(2000))
                put("symptoms", entry.symptoms.trim().take(500))
                put("concerningFlag", entry.concerningFlag)
                put("activityType", entry.activityType.trim().take(60).ifBlank { "Dressing Check" })
                entry.photoUri.takeIf { it.isNotBlank() }?.let { put("photoUri", it.take(600)) }
                put("sharedWithCaregiver", entry.sharedWithCaregiver)
                put(
                    "recordedAtLabel",
                    entry.recordedAtLabel.ifBlank {
                        SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
                    }.take(60)
                )
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJournalEntry(
        entryId: String,
        title: String,
        activityType: String,
        notes: String,
        symptoms: String,
        concerningFlag: Boolean,
        sharedWithCaregiver: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journalEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("journalEntries").document(entryId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to title.trim().take(120).ifBlank { "Care Check-in" },
                    "activityType" to activityType.trim().take(60).ifBlank { "Dressing Check" },
                    "notes" to notes.trim().take(2000),
                    "symptoms" to symptoms.trim().take(500),
                    "concerningFlag" to concerningFlag,
                    "sharedWithCaregiver" to sharedWithCaregiver,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJournalShare(entryId: String, sharedWithCaregiver: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journalEntries/$entryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("journalEntries").document(entryId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "sharedWithCaregiver" to sharedWithCaregiver,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteJournalEntry(entryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journalEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("journalEntries").document(entryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addReminder(reminder: CareReminder): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("reminders").document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("title", reminder.title.trim().take(120).ifBlank { "Care Reminder" })
                put("description", reminder.description.trim().take(300))
                put("reminderType", reminder.reminderType)
                put("hourOfDay", reminder.hourOfDay.coerceIn(0, 23))
                put("minute", reminder.minute.coerceIn(0, 59))
                put("dateLabel", reminder.dateLabel.trim().take(60).ifBlank { "Daily · ${reminder.formattedTime()}" })
                put("scheduledDateIso", reminder.scheduledDateIso.trim().take(20))
                put("timingSlot", reminder.timingSlot.trim().take(40))
                put("medicationId", reminder.medicationId.trim().take(128))
                put("enabled", reminder.enabled)
                put("completed", reminder.completed)
                put("completedAtLabel", reminder.completedAtLabel.take(60))
                put("missedAcknowledged", reminder.missedAcknowledged)
                reminder.prescriptionSource.trim().takeIf { it.isNotBlank() }?.let {
                    put("prescriptionSource", it.take(140))
                }
                put("calendarSyncReady", reminder.calendarSyncReady)
                put("calendarSyncStatus", reminder.calendarSyncStatus.take(40))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReminder(
        reminderId: String,
        title: String,
        description: String,
        hourOfDay: Int,
        minute: Int,
        dateLabel: String,
        enabled: Boolean,
        completed: Boolean = false,
        completedAtLabel: String = "",
        scheduledDateIso: String? = null,
        timingSlot: String? = null,
        missedAcknowledged: Boolean? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("title", title.trim().take(120))
                put("description", description.trim().take(300))
                put("hourOfDay", hourOfDay.coerceIn(0, 23))
                put("minute", minute.coerceIn(0, 59))
                put("dateLabel", dateLabel.trim().take(60))
                if (scheduledDateIso != null) put("scheduledDateIso", scheduledDateIso.trim().take(20))
                if (timingSlot != null) put("timingSlot", timingSlot.trim().take(40))
                put("enabled", enabled)
                put("completed", completed)
                put("completedAtLabel", completedAtLabel.take(60))
                if (missedAcknowledged != null) put("missedAcknowledged", missedAcknowledged)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(reminderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVoiceMessage(message: VoiceMessage): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceHistory"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("voiceHistory").document()
            docPath = docRef.path
            val payload = mapOf(
                "role" to message.role,
                "text" to message.text.trim().take(4000).ifBlank { "..." },
                "languageCode" to VoxLanguage.fromCode(message.languageCode).code,
                "escalationAlert" to message.escalationAlert,
                "clinicalEvidenceId" to message.clinicalEvidenceId,
                "clinicalPlanId" to message.clinicalPlanId,
                "clinicalPlanVersion" to message.clinicalPlanVersion,
                "clinicalPatientUid" to message.clinicalPatientUid,
                "timestampLabel" to message.timestampLabel.ifBlank {
                    SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                }.take(60),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVoiceNote(note: VoiceNote): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceNotes"
        return try {
            val uid = requireUserId()
            val cleanId = note.noteId.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$")) }
            val notesCol = db.collection("users").document(uid).collection("voiceNotes")
            val docRef = if (cleanId != null) notesCol.document(cleanId) else notesCol.document()
            docPath = docRef.path
            if (cleanId != null && docRef.get().await().exists()) {
                return Result.success(docRef.id)
            }
            val safeNote = note.sanitizedForSave(uid)
            val nowMs = safeNote.createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val payload = mapOf(
                "noteId" to safeNote.noteId.ifBlank { docRef.id }.take(128),
                "patientId" to uid,
                "category" to safeNote.categoryEnum().name,
                "createdAtMillis" to nowMs,
                "recordedAtLabel" to safeNote.recordedAtLabel.ifBlank {
                    SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date(nowMs))
                }.take(60),
                "speakerRole" to safeNote.speakerRoleEnum().name,
                "clinicianName" to safeNote.clinicianName.trim().take(100),
                "originalLanguageCode" to VoxLanguage.fromCode(safeNote.originalLanguageCode).code,
                "originalLanguageLabel" to safeNote.originalLanguageLabel.trim().take(60).ifBlank { "English" },
                "originalTranscript" to safeNote.originalTranscript.trim().take(4000).ifBlank { "No transcript recorded." },
                "translatedLanguageCode" to VoxLanguage.fromCode(safeNote.translatedLanguageCode).code,
                "translatedTranscript" to safeNote.translatedTranscript.trim().take(4000),
                "summary" to safeNote.effectiveSummary().trim().take(1500),
                "patientObservation" to safeNote.patientObservation.trim().take(1500),
                "painOrDiscomfort" to safeNote.painOrDiscomfort.trim().take(800),
                "careActivity" to safeNote.careActivity.trim().take(800),
                "questionsOrConcerns" to safeNote.questionsOrConcerns.trim().take(800),
                "mentionedSymptoms" to safeNote.mentionedSymptoms.trim().take(800),
                "mentionedActivities" to safeNote.mentionedActivities.trim().take(800),
                "mentionedMedication" to safeNote.mentionedMedication.trim().take(800),
                "mentionedFollowUp" to safeNote.mentionedFollowUp.trim().take(600),
                "mentionedPrecautions" to safeNote.mentionedPrecautions.trim().take(800),
                "uncertainTerms" to safeNote.uncertainTerms.trim().take(500),
                "additionalNotes" to safeNote.additionalNotes.trim().take(1500),
                "userConfirmed" to safeNote.userConfirmed,
                "clinicianVerified" to false,
                "verifiedByClinicianUid" to "",
                "verifiedAtLabel" to "",
                "recordingReference" to safeNote.recordingReference.trim().take(400),
                "audioRetainedWithConsent" to safeNote.audioRetainedWithConsent,
                "diarizedSegmentsJson" to safeNote.diarizedSegmentsJson.take(12000).ifBlank { "[]" },
                "concerningFlag" to safeNote.concerningFlag,
                "sharedWithCaregiver" to safeNote.sharedWithCaregiver,
                "usedOfflineFallback" to safeNote.usedOfflineFallback,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceNote(note: VoiceNote): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceNotes/${note.id}"
        return try {
            val uid = requireUserId()
            require(note.id.isNotBlank()) { "Voice note ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("voiceNotes").document(note.id)
            docPath = docRef.path
            val safeNote = note.sanitizedForSave(uid)
            docRef.update(
                mapOf(
                    "category" to safeNote.categoryEnum().name,
                    "speakerRole" to safeNote.speakerRoleEnum().name,
                    "clinicianName" to safeNote.clinicianName.trim().take(100),
                    "originalTranscript" to safeNote.originalTranscript.trim().take(4000).ifBlank { "No transcript recorded." },
                    "translatedTranscript" to safeNote.translatedTranscript.trim().take(4000),
                    "summary" to safeNote.effectiveSummary().trim().take(1500),
                    "patientObservation" to safeNote.patientObservation.trim().take(1500),
                    "painOrDiscomfort" to safeNote.painOrDiscomfort.trim().take(800),
                    "careActivity" to safeNote.careActivity.trim().take(800),
                    "questionsOrConcerns" to safeNote.questionsOrConcerns.trim().take(800),
                    "mentionedSymptoms" to safeNote.mentionedSymptoms.trim().take(800),
                    "mentionedActivities" to safeNote.mentionedActivities.trim().take(800),
                    "mentionedMedication" to safeNote.mentionedMedication.trim().take(800),
                    "mentionedFollowUp" to safeNote.mentionedFollowUp.trim().take(600),
                    "mentionedPrecautions" to safeNote.mentionedPrecautions.trim().take(800),
                    "uncertainTerms" to safeNote.uncertainTerms.trim().take(500),
                    "additionalNotes" to safeNote.additionalNotes.trim().take(1500),
                    "userConfirmed" to safeNote.userConfirmed,
                    "clinicianVerified" to false,
                    "verifiedByClinicianUid" to "",
                    "verifiedAtLabel" to "",
                    "recordingReference" to safeNote.recordingReference.trim().take(400),
                    "audioRetainedWithConsent" to safeNote.audioRetainedWithConsent,
                    "diarizedSegmentsJson" to safeNote.diarizedSegmentsJson.take(12000).ifBlank { "[]" },
                    "concerningFlag" to safeNote.concerningFlag,
                    "sharedWithCaregiver" to safeNote.sharedWithCaregiver,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVoiceNote(noteId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceNotes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.isNotBlank()) { "Voice note ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("voiceNotes").document(noteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearVoiceHistory(): Result<Unit> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceHistory"
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid).collection("voiceHistory").get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createSharedCarePlanToken(
        meta: CarePlanMeta,
        steps: List<CareStep>,
        expiresInHours: Long = 72L
    ): Result<String> {
        var docPath = "sharedCarePlans"
        return try {
            val uid = requireUserId()
            val token = generateOpaqueToken("vxc_plan_")
            val docRef = db.collection("sharedCarePlans").document(token)
            docPath = docRef.path
            val expiresAtMillis = System.currentTimeMillis() + (expiresInHours.coerceIn(1L, 720L) * 3_600_000L)
            val stepsJson = OfflineCarePlanCache.stepsToJsonArray(steps).toString().take(19000)

            val payload = mapOf(
                "ownerUid" to uid,
                "planTitle" to meta.planTitle.trim().take(140).ifBlank { "Shared Care Plan" },
                "planVersion" to meta.planVersion.trim().take(30).ifBlank { "v1.0" },
                "clinicianName" to meta.clinicianName.trim().take(100).ifBlank { "Attending Clinician" },
                "clinicName" to meta.clinicName.trim().take(120).ifBlank { "Recovery Clinic" },
                "sourceLabel" to meta.sourceLabel.trim().take(140).ifBlank { "Clinician Shared Plan" },
                "aboutPlan" to meta.aboutPlan.trim().take(1000),
                "warningSigns" to meta.warningSigns.trim().take(1000),
                "nextAppointmentTitle" to meta.nextAppointmentTitle.trim().take(120).ifBlank { "Follow-up Visit" },
                "nextAppointmentDateTime" to meta.nextAppointmentDateTime.trim().take(80).ifBlank { "TBD" },
                "stepsJson" to stepsJson,
                "expiresAtMillis" to expiresAtMillis,
                "revoked" to false,
                "expiresAt" to Timestamp(Date(expiresAtMillis)),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAccessEventInternal(
                uid = uid,
                actorLabel = "Patient / Clinician",
                action = "SHARE_TOKEN_CREATED",
                details = "Created expiring care plan share reference ($expiresInHours hrs)"
            )
            Result.success(token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchSharedCarePlanByToken(rawInput: String): Result<SharedCarePlanToken> {
        val token = extractOpaqueToken(rawInput)
        val docPath = "sharedCarePlans/$token"
        return try {
            requireUserId()
            require(token.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$"))) {
                "Invalid share token format."
            }
            val snap = db.collection("sharedCarePlans").document(token).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Care plan share token not found, expired, or revoked."))
            }
            val parsed = snap.toObject(
                SharedCarePlanToken::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Could not parse shared care plan."))
            if (parsed.isExpiredNow()) {
                return Result.failure(IllegalStateException("This care plan share token has expired or been revoked."))
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            val friendly = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                IllegalStateException("Care plan link is expired, revoked, or unavailable.")
            } else {
                e
            }
            Result.failure(friendly)
        }
    }

    suspend fun revokeSharedCarePlanToken(token: String): Result<Unit> {
        val docPath = "sharedCarePlans/$token"
        return try {
            val uid = requireUserId()
            db.collection("sharedCarePlans").document(token)
                .update(
                    mapOf(
                        "revoked" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            logAccessEventInternal(uid, "Patient", "SHARE_TOKEN_REVOKED", "Revoked plan share link")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun adoptSharedCarePlan(tokenData: SharedCarePlanToken): Result<Unit> {
        val nowLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
        val steps = try {
            OfflineCarePlanCache.jsonArrayToSteps(JSONArray(tokenData.stepsJson)).map {
                it.copy(completed = false, completedAtLabel = "")
            }
        } catch (_: Exception) {
            emptyList()
        }
        val meta = CarePlanMeta(
            id = "current",
            planTitle = tokenData.planTitle,
            planVersion = tokenData.planVersion,
            clinicianName = tokenData.clinicianName,
            clinicName = tokenData.clinicName,
            sourceLabel = "${tokenData.sourceLabel} (Verified Token)",
            aboutPlan = tokenData.aboutPlan,
            warningSigns = tokenData.warningSigns,
            planStatus = PlanStatus.APPROVED.name,
            lastUpdatedLabel = nowLabel,
            nextAppointmentTitle = tokenData.nextAppointmentTitle,
            nextAppointmentDateTime = tokenData.nextAppointmentDateTime,
            sampleData = false
        )
        return saveClinicianCarePlan(meta, steps)
    }

    suspend fun createCaregiverLink(
        patientDisplayName: String,
        caregiverName: String,
        caregiverPhone: String,
        caregiverRelation: String,
        allowViewCarePlan: Boolean,
        allowViewConsentedJournal: Boolean,
        carePlanMeta: CarePlanMeta?,
        careSteps: List<CareStep>,
        reminders: List<CareReminder>,
        journalEntries: List<JournalEntry>,
        voiceNotes: List<VoiceNote> = emptyList()
    ): Result<CaregiverLink> {
        var docPath = "caregiverLinks"
        return try {
            val uid = requireUserId()
            val linkId = generateOpaqueToken("vxc_cg_")
            val docRef = db.collection("caregiverLinks").document(linkId)
            docPath = docRef.path
            val expiresAtMillis = System.currentTimeMillis() + (14L * 24L * 3_600_000L)

            val planSummaryJson = if (allowViewCarePlan) {
                buildCaregiverPlanSummaryJson(carePlanMeta, careSteps, reminders)
            } else {
                "{}"
            }
            val consentedJournalJson = if (allowViewConsentedJournal) {
                buildConsentedJournalJson(
                    entries = journalEntries.filter { it.sharedWithCaregiver },
                    voiceNotes = voiceNotes.filter { it.sharedWithCaregiver && it.categoryEnum() == NoteCategory.PATIENT_NOTE }
                )
            } else {
                "[]"
            }

            val payload = mapOf(
                "ownerUid" to uid,
                "patientDisplayName" to patientDisplayName.trim().take(80).ifBlank { "Patient" },
                "caregiverName" to caregiverName.trim().take(80).ifBlank { "Authorized Caregiver" },
                "caregiverPhone" to caregiverPhone.trim().take(30),
                "caregiverRelation" to caregiverRelation.trim().take(40),
                "allowViewCarePlan" to allowViewCarePlan,
                "allowViewConsentedJournal" to allowViewConsentedJournal,
                "revoked" to false,
                "expiresAtMillis" to expiresAtMillis,
                "carePlanSummaryJson" to planSummaryJson.take(18000),
                "consentedJournalJson" to consentedJournalJson.take(18000),
                "expiresAt" to Timestamp(Date(expiresAtMillis)),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAccessEventInternal(
                uid = uid,
                actorLabel = "Patient",
                action = "CAREGIVER_AUTHORIZED",
                details = "Authorized ${caregiverName.ifBlank { "Caregiver" }} (Plan=$allowViewCarePlan, Journal=$allowViewConsentedJournal)"
            )
            Result.success(
                CaregiverLink(
                    id = linkId,
                    ownerUid = uid,
                    patientDisplayName = patientDisplayName,
                    caregiverName = caregiverName,
                    caregiverPhone = caregiverPhone,
                    caregiverRelation = caregiverRelation,
                    allowViewCarePlan = allowViewCarePlan,
                    allowViewConsentedJournal = allowViewConsentedJournal,
                    revoked = false,
                    expiresAtMillis = expiresAtMillis,
                    carePlanSummaryJson = planSummaryJson,
                    consentedJournalJson = consentedJournalJson
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeCaregiverLink(linkId: String): Result<Unit> {
        val docPath = "caregiverLinks/$linkId"
        return try {
            val uid = requireUserId()
            db.collection("caregiverLinks").document(linkId)
                .update(
                    mapOf(
                        "revoked" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            logAccessEventInternal(uid, "Patient", "CAREGIVER_REVOKED", "Revoked caregiver access code")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchCaregiverLinkByCode(rawCode: String): Result<CaregiverLink> {
        val linkId = extractOpaqueToken(rawCode)
        val docPath = "caregiverLinks/$linkId"
        return try {
            requireUserId()
            require(linkId.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$"))) {
                "Invalid caregiver access code."
            }
            val snap = db.collection("caregiverLinks").document(linkId).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Caregiver invite not found, expired, or revoked."))
            }
            val link = snap.toObject(
                CaregiverLink::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Unable to read caregiver access record."))
            if (!link.isActiveNow()) {
                return Result.failure(IllegalStateException("Caregiver access has expired or been revoked by the patient."))
            }
            Result.success(link)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            val friendly = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                IllegalStateException("Caregiver access is revoked, expired, or unauthorized.")
            } else {
                e
            }
            Result.failure(friendly)
        }
    }

    suspend fun logAccessEvent(actorLabel: String, action: String, details: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            logAccessEventInternal(uid, actorLabel, action, details)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/accessLogs")
            Result.failure(e)
        }
    }

    private suspend fun logAccessEventInternal(
        uid: String,
        actorLabel: String,
        action: String,
        details: String
    ) {
        val nowLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
        db.collection("users").document(uid).collection("accessLogs").document()
            .set(
                mapOf(
                    "actorLabel" to actorLabel.trim().take(80).ifBlank { "Patient" },
                    "action" to action.trim().take(60).ifBlank { "ACCESS_EVENT" },
                    "details" to details.trim().take(300),
                    "timestampLabel" to nowLabel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    // --- Phase 3 & 4: Authenticated Clinician Workflow & Medication Management ---

    suspend fun saveClinicianProfile(profile: ClinicianProfile): Result<Unit> {
        val targetUid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "clinicians/$targetUid"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("clinicians").document(uid)
            val existing = docRef.get().await()
            val fullName = profile.fullName.trim().take(100)
            val clinicName = profile.clinicName.trim().take(120)
            val licenseNumber = profile.licenseNumber.trim().take(60)
            require(fullName.length >= 2) { "Clinician full name is required." }
            require(clinicName.length >= 2) { "Clinic or hospital name is required." }
            require(licenseNumber.length >= 2) { "Clinician license or registration ID is required." }

            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "uid" to uid,
                        "fullName" to fullName,
                        "credentials" to profile.credentials.trim().take(80),
                        "specialty" to profile.specialty.trim().take(80),
                        "clinicName" to clinicName,
                        "licenseNumber" to licenseNumber,
                        "phone" to profile.phone.trim().take(30),
                        "verifiedClinician" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "fullName" to fullName,
                        "credentials" to profile.credentials.trim().take(80),
                        "specialty" to profile.specialty.trim().take(80),
                        "clinicName" to clinicName,
                        "licenseNumber" to licenseNumber,
                        "phone" to profile.phone.trim().take(30),
                        "verifiedClinician" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createClinicianInvite(
        patientDisplayName: String,
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean,
        expiresInHours: Long = 168L
    ): Result<String> {
        var docPath = "clinicianInvites"
        return try {
            val uid = requireUserId()
            val inviteCode = generateOpaqueToken("vxc_cln_")
            val docRef = db.collection("clinicianInvites").document(inviteCode)
            docPath = docRef.path
            val expiresAtMillis = System.currentTimeMillis() + (expiresInHours.coerceIn(1L, 720L) * 3_600_000L)
            docRef.set(
                mapOf(
                    "patientUid" to uid,
                    "patientDisplayName" to patientDisplayName.trim().take(80).ifBlank { "Patient" },
                    "allowViewNotes" to allowViewNotes,
                    "allowViewObservations" to allowViewObservations,
                    "allowManageCarePlan" to allowManageCarePlan,
                    "allowPrescribeMeds" to allowPrescribeMeds,
                    "expiresAtMillis" to expiresAtMillis,
                    "revoked" to false,
                    "expiresAt" to Timestamp(Date(expiresAtMillis)),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAccessEventInternal(
                uid = uid,
                actorLabel = "Patient",
                action = "CLINICIAN_INVITE_CREATED",
                details = "Generated clinician consent invite (Notes=$allowViewNotes, Obs=$allowViewObservations, Plan=$allowManageCarePlan, Meds=$allowPrescribeMeds)"
            )
            Result.success(inviteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeClinicianInvite(inviteCode: String): Result<Unit> {
        val docPath = "clinicianInvites/$inviteCode"
        return try {
            val uid = requireUserId()
            db.collection("clinicianInvites").document(inviteCode)
                .update(mapOf("revoked" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            logAccessEventInternal(uid, "Patient", "CLINICIAN_INVITE_REVOKED", "Revoked clinician invite code")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptClinicianInvite(
        rawInviteCode: String,
        clinicianProfile: ClinicianProfile
    ): Result<ClinicianPatientLink> {
        val inviteCode = extractOpaqueToken(rawInviteCode)
        var docPath = "clinicianInvites/$inviteCode"
        return try {
            val clinicianUid = requireUserId()
            require(inviteCode.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$"))) {
                "Invalid clinician invite code format."
            }
            val inviteSnap = db.collection("clinicianInvites").document(inviteCode).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Clinician invite code not found, expired, or revoked."))
            }
            val invite = inviteSnap.toObject(
                ClinicianInvite::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Unable to read clinician invite."))
            if (!invite.isActiveNow()) {
                return Result.failure(IllegalStateException("This clinician invite has expired or was revoked."))
            }
            if (invite.patientUid == clinicianUid) {
                return Result.failure(IllegalArgumentException("Clinician account must be distinct from the patient account."))
            }
            val linkId = "${invite.patientUid}_$clinicianUid"
            val linkRef = db.collection("clinicianPatientLinks").document(linkId)
            docPath = linkRef.path
            val acceptedAtLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            val linkExpiresAtMillis = System.currentTimeMillis() + (90L * 24L * 3_600_000L)
            val linkPayload = mapOf(
                "inviteCode" to inviteCode,
                "patientUid" to invite.patientUid,
                "patientDisplayName" to invite.patientDisplayName.ifBlank { "Patient" },
                "clinicianUid" to clinicianUid,
                "clinicianName" to clinicianProfile.fullName.trim().take(100),
                "clinicianCredentials" to clinicianProfile.credentials.trim().take(80),
                "clinicName" to clinicianProfile.clinicName.trim().take(120),
                "clinicianLicenseNumber" to clinicianProfile.licenseNumber.trim().take(60),
                "allowViewNotes" to invite.allowViewNotes,
                "allowViewObservations" to invite.allowViewObservations,
                "allowManageCarePlan" to invite.allowManageCarePlan,
                "allowPrescribeMeds" to invite.allowPrescribeMeds,
                "revoked" to false,
                "expiresAtMillis" to linkExpiresAtMillis,
                "acceptedAtLabel" to acceptedAtLabel,
                "expiresAt" to Timestamp(Date(linkExpiresAtMillis)),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            linkRef.set(linkPayload).await()
            logAccessEventInternal(
                uid = invite.patientUid,
                actorLabel = clinicianProfile.fullName,
                action = "CLINICIAN_LINKED",
                details = "${clinicianProfile.fullName} (${clinicianProfile.licenseNumber}) linked via consent invite"
            )
            Result.success(
                ClinicianPatientLink(
                    id = linkId,
                    inviteCode = inviteCode,
                    patientUid = invite.patientUid,
                    patientDisplayName = invite.patientDisplayName,
                    clinicianUid = clinicianUid,
                    clinicianName = clinicianProfile.fullName,
                    clinicianCredentials = clinicianProfile.credentials,
                    clinicName = clinicianProfile.clinicName,
                    clinicianLicenseNumber = clinicianProfile.licenseNumber,
                    allowViewNotes = invite.allowViewNotes,
                    allowViewObservations = invite.allowViewObservations,
                    allowManageCarePlan = invite.allowManageCarePlan,
                    allowPrescribeMeds = invite.allowPrescribeMeds,
                    revoked = false,
                    expiresAtMillis = linkExpiresAtMillis,
                    acceptedAtLabel = acceptedAtLabel
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            val friendly = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                IllegalStateException("Invite expired, revoked, or clinician profile not registered.")
            } else {
                e
            }
            Result.failure(friendly)
        }
    }

    suspend fun revokeClinicianLink(linkId: String): Result<Unit> {
        val docPath = "clinicianPatientLinks/$linkId"
        return try {
            val uid = requireUserId()
            db.collection("clinicianPatientLinks").document(linkId)
                .update(mapOf("revoked" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            logAccessEventInternal(uid, "Patient", "CLINICIAN_REVOKED", "Revoked clinician access ($linkId)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateClinicianLinkScopes(
        linkId: String,
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean
    ): Result<Unit> {
        val docPath = "clinicianPatientLinks/$linkId"
        return try {
            val uid = requireUserId()
            db.collection("clinicianPatientLinks").document(linkId)
                .update(
                    mapOf(
                        "allowViewNotes" to allowViewNotes,
                        "allowViewObservations" to allowViewObservations,
                        "allowManageCarePlan" to allowManageCarePlan,
                        "allowPrescribeMeds" to allowPrescribeMeds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            logAccessEventInternal(
                uid = uid,
                actorLabel = "Patient",
                action = "CLINICIAN_SCOPES_UPDATED",
                details = "Updated permissions (Notes=$allowViewNotes, Obs=$allowViewObservations, Plan=$allowManageCarePlan, Meds=$allowPrescribeMeds)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyDoctorAdviceNote(
        patientUid: String,
        noteId: String,
        clinicianProfile: ClinicianProfile
    ): Result<Unit> {
        val docPath = "users/$patientUid/voiceNotes/$noteId"
        return try {
            val clinicianUid = requireUserId()
            val verifiedAtLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            db.collection("users").document(patientUid)
                .collection("voiceNotes").document(noteId)
                .update(
                    mapOf(
                        "clinicianVerified" to true,
                        "verifiedByClinicianUid" to clinicianUid,
                        "verifiedAtLabel" to verifiedAtLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            logAccessEventInternal(
                uid = patientUid,
                actorLabel = clinicianProfile.fullName,
                action = "DOCTOR_ADVICE_VERIFIED",
                details = "${clinicianProfile.fullName} verified spoken advice note $noteId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveClinicianApprovedPlanForPatient(
        patientUid: String,
        meta: CarePlanMeta,
        steps: List<CareStep>,
        clinicianProfile: ClinicianProfile,
        summaryNote: String = "Clinician approved plan"
    ): Result<Unit> {
        var docPath = "users/$patientUid/carePlanMeta/current"
        return try {
            val clinicianUid = requireUserId()
            val patientRef = db.collection("users").document(patientUid)
            val metaRef = patientRef.collection("carePlanMeta").document("current")
            docPath = metaRef.path

            val existingMetaSnapshot = metaRef.get().await()
            val preservedCreatedAt: Any = existingMetaSnapshot.getTimestamp("createdAt")
                ?: FieldValue.serverTimestamp()
            val existingSteps = patientRef.collection("careSteps").get().await()
            val batch = db.batch()
            existingSteps.documents.forEach { batch.delete(it.reference) }

            val nowDateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
            val approvedAtLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            val cleanTitle = meta.planTitle.trim().take(140).ifBlank { "Clinician Home Care Plan" }
            val cleanVersion = meta.planVersion.trim().take(30).ifBlank { "v1.0" }
            val clinicianLabel = meta.clinicianName.trim().ifBlank { clinicianProfile.fullName }.take(100)
            val clinicLabel = meta.clinicName.trim().ifBlank { clinicianProfile.clinicName }.take(120)
            val statusName = PlanStatus.safeValueOf(meta.planStatus).name
            val expiryMillis = meta.expiresAt?.toDate()?.time
            if (statusName == PlanStatus.APPROVED.name &&
                (expiryMillis == null || expiryMillis <= System.currentTimeMillis())
            ) {
                return Result.failure(IllegalArgumentException("A future plan expiry date is required for approval."))
            }

            batch.set(
                metaRef,
                mapOf(
                    "planTitle" to cleanTitle,
                    "planVersion" to cleanVersion,
                    "clinicianName" to clinicianLabel,
                    "clinicName" to clinicLabel,
                    "sourceLabel" to "Verified Clinician Portal · ${clinicianProfile.licenseNumber}",
                    "aboutPlan" to meta.aboutPlan.trim().take(1000),
                    "warningSigns" to meta.warningSigns.trim().take(1000),
                    "planStatus" to statusName,
                    "expiresAt" to (meta.expiresAt ?: Timestamp(Date(0L))),
                    "lastUpdatedLabel" to nowDateLabel,
                    "nextAppointmentTitle" to meta.nextAppointmentTitle.trim().take(120).ifBlank { "Follow-Up Visit" },
                    "nextAppointmentDateTime" to meta.nextAppointmentDateTime.trim().take(80).ifBlank { "To be confirmed" },
                    "sampleData" to false,
                    "clinicianVerified" to true,
                    "verifiedByClinicianUid" to clinicianUid,
                    "clinicianLicenseNumber" to clinicianProfile.licenseNumber.trim().take(60),
                    "approvedAtLabel" to approvedAtLabel,
                    "revokedAtLabel" to if (statusName == PlanStatus.REVOKED.name) approvedAtLabel else "",
                    "createdAt" to preservedCreatedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val sanitizedSteps = steps.mapIndexed { index, step ->
                val cleanId = step.id.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) } ?: "step_${index + 1}"
                step.copy(
                    id = cleanId,
                    stepOrder = (index + 1).coerceIn(1, 100),
                    title = step.title.trim().take(120).ifBlank { "Care Step ${index + 1}" },
                    instruction = step.instruction.trim().take(1500).ifBlank { "Follow clinician instructions." },
                    instructionKn = step.instructionKn.trim().take(1500),
                    instructionHi = step.instructionHi.trim().take(1500),
                    scheduledDateLabel = step.scheduledDateLabel.trim().take(80).ifBlank { "Daily" },
                    scheduledTimeLabel = step.scheduledTimeLabel.trim().take(40).ifBlank { "09:00 AM" },
                    clinicianSource = "$clinicianLabel · $cleanVersion (Verified)",
                    lastUpdatedLabel = nowDateLabel
                )
            }

            sanitizedSteps.forEach { step ->
                batch.set(
                    patientRef.collection("careSteps").document(step.id),
                    mapOf(
                        "stepOrder" to step.stepOrder,
                        "title" to step.title,
                        "instruction" to step.instruction,
                        "instructionKn" to step.instructionKn,
                        "instructionHi" to step.instructionHi,
                        "scheduledDateLabel" to step.scheduledDateLabel,
                        "scheduledTimeLabel" to step.scheduledTimeLabel,
                        "category" to step.categoryEnum().name,
                        "completed" to step.completed,
                        "completedAtLabel" to step.completedAtLabel.take(60),
                        "clinicianSource" to step.clinicianSource.take(140),
                        "lastUpdatedLabel" to step.lastUpdatedLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val versionRef = patientRef.collection("carePlanVersions").document()
            batch.set(
                versionRef,
                mapOf(
                    "planTitle" to cleanTitle,
                    "planVersion" to cleanVersion,
                    "clinicianName" to clinicianLabel,
                    "clinicName" to clinicLabel,
                    "clinicianUid" to clinicianUid,
                    "clinicianVerified" to true,
                    "planStatus" to statusName,
                    "expiresAt" to (meta.expiresAt ?: Timestamp(Date(0L))),
                    "aboutPlan" to meta.aboutPlan.trim().take(1000),
                    "warningSigns" to meta.warningSigns.trim().take(1000),
                    "nextAppointmentTitle" to meta.nextAppointmentTitle.trim().take(120).ifBlank { "Follow-Up Visit" },
                    "nextAppointmentDateTime" to meta.nextAppointmentDateTime.trim().take(80).ifBlank { "To be confirmed" },
                    "stepsJson" to OfflineCarePlanCache.stepsToJsonArray(sanitizedSteps).toString().take(19000),
                    "summaryNote" to summaryNote.trim().take(500),
                    "createdAtLabel" to approvedAtLabel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            logAccessEventInternal(
                uid = patientUid,
                actorLabel = clinicianProfile.fullName,
                action = if (statusName == PlanStatus.REVOKED.name) "CARE_PLAN_REVOKED" else "CARE_PLAN_APPROVED",
                details = "${clinicianProfile.fullName} published $cleanVersion ($statusName)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMedicationInstructionForPatient(
        patientUid: String,
        medication: MedicationInstruction,
        clinicianProfile: ClinicianProfile
    ): Result<String> {
        var docPath = "users/$patientUid/medications"
        return try {
            val clinicianUid = requireUserId()
            val medsCol = db.collection("users").document(patientUid).collection("medications")
            val docRef = if (medication.id.isNotBlank()) medsCol.document(medication.id) else medsCol.document()
            docPath = docRef.path
            val cleanName = medication.medicationName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Medication name is required." }
            val existingSnap = if (medication.id.isNotBlank()) docRef.get().await() else null
            val basePayload = mapOf(
                "medicationName" to cleanName,
                "clinicianApprovedDosage" to medication.clinicianApprovedDosage.trim().take(120),
                "clinicianApprovedFrequency" to medication.clinicianApprovedFrequency.trim().take(120),
                "timingSlots" to medication.timingSlots.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(8),
                "startDate" to medication.startDate.trim().take(40),
                "endDate" to medication.endDate.trim().take(40),
                "prescribingClinician" to medication.prescribingClinician.ifBlank { clinicianProfile.fullName }.trim().take(100),
                "prescribingClinicianUid" to clinicianUid,
                "clinicianLicenseNumber" to clinicianProfile.licenseNumber.trim().take(60),
                "verificationStatus" to MedicationVerificationStatus.CLINICIAN_VERIFIED.name,
                "sourceNoteOrPrescriptionRef" to medication.sourceNoteOrPrescriptionRef.trim().take(200),
                "notes" to medication.notes.trim().take(600),
                "revoked" to medication.revoked,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingSnap == null || !existingSnap.exists()) {
                docRef.set(
                    basePayload + mapOf(
                        "patientUnderstood" to false,
                        "patientUnderstoodAtLabel" to "",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(basePayload).await()
            }
            logAccessEventInternal(
                uid = patientUid,
                actorLabel = clinicianProfile.fullName,
                action = if (medication.revoked) "MEDICATION_REVOKED" else "MEDICATION_PRESCRIBED",
                details = "${clinicianProfile.fullName} updated Rx: $cleanName (${medication.clinicianApprovedDosage})"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveUnverifiedMedicationMention(
        medicationName: String,
        sourceNoteRef: String,
        notes: String = ""
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medications"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("medications").document()
            docPath = docRef.path
            val cleanName = medicationName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Medication mention text is required." }
            docRef.set(
                mapOf(
                    "medicationName" to cleanName,
                    "clinicianApprovedDosage" to "",
                    "clinicianApprovedFrequency" to "",
                    "timingSlots" to emptyList<String>(),
                    "startDate" to "",
                    "endDate" to "",
                    "prescribingClinician" to "",
                    "prescribingClinicianUid" to "",
                    "clinicianLicenseNumber" to "",
                    "verificationStatus" to MedicationVerificationStatus.UNVERIFIED_MENTION.name,
                    "sourceNoteOrPrescriptionRef" to sourceNoteRef.trim().take(200),
                    "notes" to notes.trim().take(600),
                    "patientUnderstood" to false,
                    "patientUnderstoodAtLabel" to "",
                    "revoked" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmMedicationUnderstood(medicationId: String, understood: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medications/$medicationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("medications").document(medicationId)
            docPath = docRef.path
            val nowLabel = if (understood) {
                SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            } else {
                ""
            }
            docRef.update(
                mapOf(
                    "patientUnderstood" to understood,
                    "patientUnderstoodAtLabel" to nowLabel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUnverifiedMedicationMention(medicationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medications/$medicationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("medications").document(medicationId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(): Result<Unit> {
        val targetUid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "users/$targetUid"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val subcollections = listOf(
                "carePlanMeta",
                "carePlanVersions",
                "careSteps",
                "medications",
                "journalEntries",
                "voiceNotes",
                "reminders",
                "voiceHistory",
                "accessLogs"
            )
            val batch = db.batch()
            subcollections.forEach { sub ->
                val snap = userRef.collection(sub).get().await()
                snap.documents.forEach { batch.delete(it.reference) }
            }
            val sharedSnap = db.collection("sharedCarePlans").whereEqualTo("ownerUid", uid).get().await()
            sharedSnap.documents.forEach { batch.delete(it.reference) }

            val cgSnap = db.collection("caregiverLinks").whereEqualTo("ownerUid", uid).get().await()
            cgSnap.documents.forEach { batch.delete(it.reference) }

            val clInviteSnap = db.collection("clinicianInvites").whereEqualTo("patientUid", uid).get().await()
            clInviteSnap.documents.forEach { batch.delete(it.reference) }

            val clLinkSnap = db.collection("clinicianPatientLinks").whereEqualTo("patientUid", uid).get().await()
            clLinkSnap.documents.forEach { batch.delete(it.reference) }

            batch.delete(userRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val random = SecureRandom()
        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"

        fun generateOpaqueToken(prefix: String): String {
            val sb = StringBuilder(prefix)
            repeat(20) {
                sb.append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
            return sb.toString()
        }

        fun extractOpaqueToken(raw: String): String {
            val trimmed = raw.trim()
            val afterQuery = trimmed.substringAfter("token=", "")
            if (afterQuery.isNotBlank()) return afterQuery.substringBefore("&").trim()
            val afterCaregiver = trimmed.substringAfter("caregiver=", "")
            if (afterCaregiver.isNotBlank()) return afterCaregiver.substringBefore("&").trim()
            return trimmed
        }

        fun buildCaregiverPlanSummaryJson(
            meta: CarePlanMeta?,
            steps: List<CareStep>,
            reminders: List<CareReminder>
        ): String {
            val obj = JSONObject()
            if (meta != null) {
                obj.put("planTitle", meta.planTitle)
                obj.put("planVersion", meta.planVersion)
                obj.put("clinicianName", meta.clinicianName)
                obj.put("clinicName", meta.clinicName)
                obj.put("nextAppointmentTitle", meta.nextAppointmentTitle)
                obj.put("nextAppointmentDateTime", meta.nextAppointmentDateTime)
            }
            val stepsArr = JSONArray()
            steps.take(10).forEach { s ->
                stepsArr.put(
                    JSONObject().apply {
                        put("title", s.title)
                        put("schedule", "${s.scheduledDateLabel} · ${s.scheduledTimeLabel}")
                        put("completed", s.completed)
                    }
                )
            }
            obj.put("steps", stepsArr)
            val remArr = JSONArray()
            reminders.filter { it.enabled }.take(10).forEach { r ->
                remArr.put(
                    JSONObject().apply {
                        put("title", r.title)
                        put("time", "${r.dateLabel} · ${r.formattedTime()}")
                    }
                )
            }
            obj.put("reminders", remArr)
            return obj.toString()
        }

        fun buildConsentedJournalJson(
            entries: List<JournalEntry>,
            voiceNotes: List<VoiceNote> = emptyList()
        ): String {
            val arr = JSONArray()
            entries.take(10).forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("title", e.title)
                        put("activityType", e.activityType)
                        put("notes", e.notes)
                        put("symptoms", e.symptoms)
                        put("concerningFlag", e.concerningFlag)
                        put("recordedAtLabel", e.recordedAtLabel)
                    }
                )
            }
            voiceNotes.take(10).forEach { n ->
                arr.put(
                    JSONObject().apply {
                        put("title", "Voice Note (${n.originalLanguageLabel})")
                        put("activityType", "Voice Note")
                        put("notes", n.patientObservation.ifBlank { n.translatedTranscript.ifBlank { n.originalTranscript } })
                        put("symptoms", n.painOrDiscomfort)
                        put("concerningFlag", n.concerningFlag)
                        put("recordedAtLabel", n.recordedAtLabel)
                    }
                )
            }
            return arr.toString()
        }
    }
}
