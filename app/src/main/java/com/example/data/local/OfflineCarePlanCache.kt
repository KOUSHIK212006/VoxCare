package com.example.data.local

import android.content.Context
import com.example.data.model.CarePlanMeta
import com.example.data.model.CareStep
import com.example.data.model.OfflineCarePlanSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OfflinePlanStalenessStatus {
    FRESH,
    STALE_OVER_24H,
    OUTDATED_OVER_72H
}

data class OfflinePlanStalenessInfo(
    val status: OfflinePlanStalenessStatus,
    val ageHours: Long,
    val lastSyncedLabel: String
)

class OfflineCarePlanCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun saveSnapshot(userId: String, meta: CarePlanMeta, steps: List<CareStep>) {
        if (userId.isBlank()) return
        val nowMillis = System.currentTimeMillis()
        val nowLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date(nowMillis))
        val root = JSONObject().apply {
            put("lastSyncedAtMillis", nowMillis)
            put("lastSyncedLabel", nowLabel)
            put("meta", metaToJson(meta))
            put("steps", stepsToJsonArray(steps))
        }
        prefs.edit().putString(keyForUser(userId), root.toString()).apply()
    }

    fun loadSnapshot(userId: String): OfflineCarePlanSnapshot? {
        if (userId.isBlank()) return null
        val raw = prefs.getString(keyForUser(userId), null) ?: return null
        return try {
            val root = JSONObject(raw)
            val meta = jsonToMeta(root.getJSONObject("meta"))
            val steps = jsonArrayToSteps(root.getJSONArray("steps"))
            OfflineCarePlanSnapshot(
                meta = meta,
                steps = steps,
                lastSyncedAtMillis = root.optLong("lastSyncedAtMillis", 0L),
                lastSyncedLabel = root.optString("lastSyncedLabel", "Previously synced")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearSnapshot(userId: String) {
        if (userId.isBlank()) return
        prefs.edit().remove(keyForUser(userId)).apply()
    }

    private fun keyForUser(userId: String): String = "offline_care_plan_$userId"

    companion object {
        private const val PREF_NAME = "voxcare_offline_cache"
        private const val HOURS_24_MS = 24L * 3_600_000L
        private const val HOURS_72_MS = 72L * 3_600_000L

        fun evaluateStaleness(
            snapshot: OfflineCarePlanSnapshot?,
            nowMillis: Long = System.currentTimeMillis()
        ): OfflinePlanStalenessInfo? {
            if (snapshot == null || snapshot.lastSyncedAtMillis <= 0L) return null
            val ageMillis = (nowMillis - snapshot.lastSyncedAtMillis).coerceAtLeast(0L)
            val ageHours = ageMillis / 3_600_000L
            val status = when {
                ageMillis > HOURS_72_MS -> OfflinePlanStalenessStatus.OUTDATED_OVER_72H
                ageMillis > HOURS_24_MS -> OfflinePlanStalenessStatus.STALE_OVER_24H
                else -> OfflinePlanStalenessStatus.FRESH
            }
            return OfflinePlanStalenessInfo(
                status = status,
                ageHours = ageHours,
                lastSyncedLabel = snapshot.lastSyncedLabel
            )
        }

        fun metaToJson(meta: CarePlanMeta): JSONObject = JSONObject().apply {
            put("id", meta.id)
            put("planTitle", meta.planTitle)
            put("planVersion", meta.planVersion)
            put("clinicianName", meta.clinicianName)
            put("clinicName", meta.clinicName)
            put("sourceLabel", meta.sourceLabel)
            put("aboutPlan", meta.aboutPlan)
            put("warningSigns", meta.warningSigns)
            put("planStatus", meta.planStatus)
            put("expiresAtMillis", meta.expiresAt?.toDate()?.time)
            put("lastUpdatedLabel", meta.lastUpdatedLabel)
            put("nextAppointmentTitle", meta.nextAppointmentTitle)
            put("nextAppointmentDateTime", meta.nextAppointmentDateTime)
            put("sampleData", meta.sampleData)
            put("clinicianVerified", meta.clinicianVerified)
            put("verifiedByClinicianUid", meta.verifiedByClinicianUid)
            put("clinicianLicenseNumber", meta.clinicianLicenseNumber)
            put("approvedAtLabel", meta.approvedAtLabel)
            put("revokedAtLabel", meta.revokedAtLabel)
        }

        fun jsonToMeta(obj: JSONObject): CarePlanMeta = CarePlanMeta(
            id = obj.optString("id", "current"),
            planTitle = obj.optString("planTitle", ""),
            planVersion = obj.optString("planVersion", "v1.0"),
            clinicianName = obj.optString("clinicianName", ""),
            clinicName = obj.optString("clinicName", ""),
            sourceLabel = obj.optString("sourceLabel", ""),
            aboutPlan = obj.optString("aboutPlan", ""),
            warningSigns = obj.optString("warningSigns", ""),
            planStatus = obj.optString("planStatus", "UNKNOWN"),
            expiresAt = (obj.opt("expiresAtMillis") as? Number)?.toLong()?.let { com.google.firebase.Timestamp(Date(it)) },
            lastUpdatedLabel = obj.optString("lastUpdatedLabel", ""),
            nextAppointmentTitle = obj.optString("nextAppointmentTitle", ""),
            nextAppointmentDateTime = obj.optString("nextAppointmentDateTime", ""),
            sampleData = obj.optBoolean("sampleData", true),
            clinicianVerified = obj.optBoolean("clinicianVerified", false),
            verifiedByClinicianUid = obj.optString("verifiedByClinicianUid", ""),
            clinicianLicenseNumber = obj.optString("clinicianLicenseNumber", ""),
            approvedAtLabel = obj.optString("approvedAtLabel", ""),
            revokedAtLabel = obj.optString("revokedAtLabel", "")
        )

        fun stepsToJsonArray(steps: List<CareStep>): JSONArray = JSONArray().apply {
            steps.forEach { step ->
                put(
                    JSONObject().apply {
                        put("id", step.id)
                        put("stepOrder", step.stepOrder)
                        put("title", step.title)
                        put("instruction", step.instruction)
                        put("instructionKn", step.instructionKn)
                        put("instructionHi", step.instructionHi)
                        put("scheduledDateLabel", step.scheduledDateLabel)
                        put("scheduledTimeLabel", step.scheduledTimeLabel)
                        put("category", step.category)
                        put("completed", step.completed)
                        put("completedAtLabel", step.completedAtLabel)
                        put("clinicianSource", step.clinicianSource)
                        put("lastUpdatedLabel", step.lastUpdatedLabel)
                    }
                )
            }
        }

        fun jsonArrayToSteps(arr: JSONArray): List<CareStep> = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    CareStep(
                        id = obj.optString("id", "step_${i + 1}"),
                        stepOrder = obj.optInt("stepOrder", i + 1),
                        title = obj.optString("title", ""),
                        instruction = obj.optString("instruction", ""),
                        instructionKn = obj.optString("instructionKn", ""),
                        instructionHi = obj.optString("instructionHi", ""),
                        scheduledDateLabel = obj.optString("scheduledDateLabel", ""),
                        scheduledTimeLabel = obj.optString("scheduledTimeLabel", ""),
                        category = obj.optString("category", "DRESSING"),
                        completed = obj.optBoolean("completed", false),
                        completedAtLabel = obj.optString("completedAtLabel", ""),
                        clinicianSource = obj.optString("clinicianSource", ""),
                        lastUpdatedLabel = obj.optString("lastUpdatedLabel", "")
                    )
                )
            }
        }
    }
}
