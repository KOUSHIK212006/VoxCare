package com.example.data.local

import android.content.Context
import com.example.data.model.JournalEntry
import com.example.data.model.VoiceNote
import org.json.JSONArray
import org.json.JSONObject

data class PendingVoiceNoteUpload(
    val queueId: String,
    val userId: String,
    val note: VoiceNote,
    val queuedAtMillis: Long,
    val retryCount: Int = 0
)

data class PendingJournalUpload(
    val queueId: String,
    val userId: String,
    val entry: JournalEntry,
    val queuedAtMillis: Long,
    val retryCount: Int = 0
)

/**
 * Local offline retry queue for Voice Notes and Care Journal entries when Firestore
 * writes fail due to offline connectivity. Notes remain safely queued until synced.
 */
class OfflineNoteRetryQueue(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun enqueueVoiceNote(userId: String, note: VoiceNote): String {
        val queueId = note.noteId.ifBlank { "vn_${System.currentTimeMillis()}" }
        val existing = loadPendingVoiceNotes(userId).filterNot { it.queueId == queueId }
        val updated = existing + PendingVoiceNoteUpload(
            queueId = queueId,
            userId = userId,
            note = note.copy(usedOfflineFallback = true),
            queuedAtMillis = System.currentTimeMillis(),
            retryCount = 0
        )
        savePendingVoiceNotes(userId, updated)
        return queueId
    }

    fun enqueueJournalEntry(userId: String, entry: JournalEntry): String {
        val queueId = entry.id.ifBlank { "je_${System.currentTimeMillis()}" }
        val existing = loadPendingJournalEntries(userId).filterNot { it.queueId == queueId }
        val updated = existing + PendingJournalUpload(
            queueId = queueId,
            userId = userId,
            entry = entry,
            queuedAtMillis = System.currentTimeMillis(),
            retryCount = 0
        )
        savePendingJournalEntries(userId, updated)
        return queueId
    }

    fun loadPendingVoiceNotes(userId: String): List<PendingVoiceNoteUpload> {
        if (userId.isBlank()) return emptyList()
        val raw = prefs.getString(voiceKey(userId), "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val noteObj = obj.optJSONObject("note") ?: continue
                    add(
                        PendingVoiceNoteUpload(
                            queueId = obj.optString("queueId", "vn_$i"),
                            userId = userId,
                            note = jsonToVoiceNote(noteObj),
                            queuedAtMillis = obj.optLong("queuedAtMillis", 0L),
                            retryCount = obj.optInt("retryCount", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadPendingJournalEntries(userId: String): List<PendingJournalUpload> {
        if (userId.isBlank()) return emptyList()
        val raw = prefs.getString(journalKey(userId), "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val entryObj = obj.optJSONObject("entry") ?: continue
                    add(
                        PendingJournalUpload(
                            queueId = obj.optString("queueId", "je_$i"),
                            userId = userId,
                            entry = jsonToJournal(entryObj),
                            queuedAtMillis = obj.optLong("queuedAtMillis", 0L),
                            retryCount = obj.optInt("retryCount", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun pendingCount(userId: String): Int =
        loadPendingVoiceNotes(userId).size + loadPendingJournalEntries(userId).size

    fun removeVoiceNote(userId: String, queueId: String) {
        val next = loadPendingVoiceNotes(userId).filterNot { it.queueId == queueId }
        savePendingVoiceNotes(userId, next)
    }

    fun incrementVoiceNoteRetry(userId: String, queueId: String) {
        val next = loadPendingVoiceNotes(userId).map { item ->
            if (item.queueId == queueId) item.copy(retryCount = item.retryCount + 1) else item
        }
        savePendingVoiceNotes(userId, next)
    }

    fun removeJournalEntry(userId: String, queueId: String) {
        val next = loadPendingJournalEntries(userId).filterNot { it.queueId == queueId }
        savePendingJournalEntries(userId, next)
    }

    fun incrementJournalRetry(userId: String, queueId: String) {
        val next = loadPendingJournalEntries(userId).map { item ->
            if (item.queueId == queueId) item.copy(retryCount = item.retryCount + 1) else item
        }
        savePendingJournalEntries(userId, next)
    }

    fun clearAll(userId: String) {
        if (userId.isBlank()) return
        prefs.edit()
            .remove(voiceKey(userId))
            .remove(journalKey(userId))
            .apply()
    }

    private fun savePendingVoiceNotes(userId: String, items: List<PendingVoiceNoteUpload>) {
        val arr = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("queueId", item.queueId)
                        put("queuedAtMillis", item.queuedAtMillis)
                        put("retryCount", item.retryCount)
                        put("note", voiceNoteToJson(item.note))
                    }
                )
            }
        }
        prefs.edit().putString(voiceKey(userId), arr.toString()).apply()
    }

    private fun savePendingJournalEntries(userId: String, items: List<PendingJournalUpload>) {
        val arr = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("queueId", item.queueId)
                        put("queuedAtMillis", item.queuedAtMillis)
                        put("retryCount", item.retryCount)
                        put("entry", journalToJson(item.entry))
                    }
                )
            }
        }
        prefs.edit().putString(journalKey(userId), arr.toString()).apply()
    }

    private fun voiceKey(userId: String): String = "pending_voice_notes_$userId"
    private fun journalKey(userId: String): String = "pending_journal_entries_$userId"

    companion object {
        private const val PREF_NAME = "voxcare_offline_retry_queue"

        private fun voiceNoteToJson(n: VoiceNote): JSONObject = JSONObject().apply {
            put("noteId", n.noteId)
            put("patientId", n.patientId)
            put("category", n.category)
            put("createdAtMillis", n.createdAtMillis)
            put("recordedAtLabel", n.recordedAtLabel)
            put("speakerRole", n.speakerRole)
            put("clinicianName", n.clinicianName)
            put("originalLanguageCode", n.originalLanguageCode)
            put("originalLanguageLabel", n.originalLanguageLabel)
            put("originalTranscript", n.originalTranscript)
            put("translatedLanguageCode", n.translatedLanguageCode)
            put("translatedTranscript", n.translatedTranscript)
            put("summary", n.summary)
            put("patientObservation", n.patientObservation)
            put("painOrDiscomfort", n.painOrDiscomfort)
            put("careActivity", n.careActivity)
            put("questionsOrConcerns", n.questionsOrConcerns)
            put("mentionedSymptoms", n.mentionedSymptoms)
            put("mentionedActivities", n.mentionedActivities)
            put("mentionedMedication", n.mentionedMedication)
            put("mentionedFollowUp", n.mentionedFollowUp)
            put("mentionedPrecautions", n.mentionedPrecautions)
            put("uncertainTerms", n.uncertainTerms)
            put("additionalNotes", n.additionalNotes)
            put("userConfirmed", n.userConfirmed)
            put("recordingReference", n.recordingReference)
            put("audioRetainedWithConsent", n.audioRetainedWithConsent)
            put("diarizedSegmentsJson", n.diarizedSegmentsJson)
            put("concerningFlag", n.concerningFlag)
            put("sharedWithCaregiver", n.sharedWithCaregiver)
            put("usedOfflineFallback", n.usedOfflineFallback)
        }

        private fun jsonToVoiceNote(obj: JSONObject): VoiceNote = VoiceNote(
            noteId = obj.optString("noteId", ""),
            patientId = obj.optString("patientId", ""),
            category = obj.optString("category", "PATIENT_NOTE"),
            createdAtMillis = obj.optLong("createdAtMillis", 0L),
            recordedAtLabel = obj.optString("recordedAtLabel", ""),
            speakerRole = obj.optString("speakerRole", "PATIENT"),
            clinicianName = obj.optString("clinicianName", ""),
            originalLanguageCode = obj.optString("originalLanguageCode", "en"),
            originalLanguageLabel = obj.optString("originalLanguageLabel", "English"),
            originalTranscript = obj.optString("originalTranscript", ""),
            translatedLanguageCode = obj.optString("translatedLanguageCode", "en"),
            translatedTranscript = obj.optString("translatedTranscript", ""),
            summary = obj.optString("summary", ""),
            patientObservation = obj.optString("patientObservation", ""),
            painOrDiscomfort = obj.optString("painOrDiscomfort", ""),
            careActivity = obj.optString("careActivity", ""),
            questionsOrConcerns = obj.optString("questionsOrConcerns", ""),
            mentionedSymptoms = obj.optString("mentionedSymptoms", ""),
            mentionedActivities = obj.optString("mentionedActivities", ""),
            mentionedMedication = obj.optString("mentionedMedication", ""),
            mentionedFollowUp = obj.optString("mentionedFollowUp", ""),
            mentionedPrecautions = obj.optString("mentionedPrecautions", ""),
            uncertainTerms = obj.optString("uncertainTerms", ""),
            additionalNotes = obj.optString("additionalNotes", ""),
            userConfirmed = obj.optBoolean("userConfirmed", true),
            clinicianVerified = false,
            recordingReference = obj.optString("recordingReference", ""),
            audioRetainedWithConsent = obj.optBoolean("audioRetainedWithConsent", false),
            diarizedSegmentsJson = obj.optString("diarizedSegmentsJson", "[]"),
            concerningFlag = obj.optBoolean("concerningFlag", false),
            sharedWithCaregiver = obj.optBoolean("sharedWithCaregiver", false),
            usedOfflineFallback = obj.optBoolean("usedOfflineFallback", true)
        )

        private fun journalToJson(e: JournalEntry): JSONObject = JSONObject().apply {
            put("id", e.id)
            put("title", e.title)
            put("notes", e.notes)
            put("symptoms", e.symptoms)
            put("concerningFlag", e.concerningFlag)
            put("activityType", e.activityType)
            put("photoUri", e.photoUri)
            put("sharedWithCaregiver", e.sharedWithCaregiver)
            put("recordedAtLabel", e.recordedAtLabel)
        }

        private fun jsonToJournal(obj: JSONObject): JournalEntry = JournalEntry(
            id = obj.optString("id", ""),
            title = obj.optString("title", ""),
            notes = obj.optString("notes", ""),
            symptoms = obj.optString("symptoms", ""),
            concerningFlag = obj.optBoolean("concerningFlag", false),
            activityType = obj.optString("activityType", "Dressing Check"),
            photoUri = obj.optString("photoUri", ""),
            sharedWithCaregiver = obj.optBoolean("sharedWithCaregiver", false),
            recordedAtLabel = obj.optString("recordedAtLabel", "")
        )
    }
}
