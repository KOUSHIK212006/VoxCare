package com.example.voice

import com.example.data.model.SpeakerRole
import org.json.JSONArray
import org.json.JSONObject

data class DiarizedSpeakerTurn(
    val turnIndex: Int,
    val speakerLabel: String, // Strictly neutral: "Speaker A", "Speaker B", ...
    val text: String,
    val startOffsetSeconds: Int = 0,
    val assignedRole: SpeakerRole = SpeakerRole.UNKNOWN
)

data class DiarizationResult(
    val turns: List<DiarizedSpeakerTurn>,
    val capabilityDisclosure: String
)

/**
 * Neutral conversation turn segmentation helper.
 *
 * INVESTIGATION NOTE:
 * Android's standard SpeechRecognizer outputs merged text without acoustic speaker embeddings.
 * True acoustic diarization (clustering d-vectors / ECAPA-TDNN embeddings) requires a dedicated
 * audio-stream pipeline or server-side pyannote model.
 *
 * Therefore, VoxCare segments distinct conversational pauses / pause-resume boundaries or explicit
 * multi-turn boundaries into strictly neutral identifiers ("Speaker A", "Speaker B") and requires
 * the patient/user to manually label who spoke each turn.
 *
 * SAFETY RULE: NEVER infer clinical role ("Doctor"), gender, or professional authority from
 * voice pitch, acoustic profile, accent, or speaking style.
 */
object VoxSpeakerDiarization {

    const val DISCLOSURE =
        "Neutral turn labels (Speaker A / Speaker B) indicate separate speech pauses or segments only. VoxCare never guesses speaker identity or doctor status from voice—please confirm speakers manually."

    fun segmentTranscriptTurns(
        pauseSeparatedSegments: List<Pair<Int, String>>,
        fallbackFullTranscript: String
    ): DiarizationResult {
        val cleanedSegments = pauseSeparatedSegments
            .map { (sec, txt) -> sec.coerceAtLeast(0) to txt.trim() }
            .filter { it.second.isNotBlank() }

        if (cleanedSegments.size > 1) {
            val turns = cleanedSegments.mapIndexed { idx, (offsetSec, segmentText) ->
                val neutralId = neutralLabelForIndex(idx)
                DiarizedSpeakerTurn(
                    turnIndex = idx,
                    speakerLabel = neutralId,
                    text = segmentText,
                    startOffsetSeconds = offsetSec,
                    assignedRole = SpeakerRole.UNKNOWN
                )
            }
            return DiarizationResult(turns = turns, capabilityDisclosure = DISCLOSURE)
        }

        val single = (cleanedSegments.firstOrNull()?.second ?: fallbackFullTranscript).trim()
        if (single.isBlank()) {
            return DiarizationResult(turns = emptyList(), capabilityDisclosure = DISCLOSURE)
        }

        // If the user explicitly typed/dictated line-separated turns, split by newline cleanly into neutral turns.
        val lineTurns = single.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val turns = if (lineTurns.size > 1) {
            lineTurns.mapIndexed { idx, line ->
                DiarizedSpeakerTurn(
                    turnIndex = idx,
                    speakerLabel = neutralLabelForIndex(idx),
                    text = line,
                    startOffsetSeconds = idx * 4,
                    assignedRole = SpeakerRole.UNKNOWN
                )
            }
        } else {
            listOf(
                DiarizedSpeakerTurn(
                    turnIndex = 0,
                    speakerLabel = "Speaker A",
                    text = single,
                    startOffsetSeconds = cleanedSegments.firstOrNull()?.first ?: 0,
                    assignedRole = SpeakerRole.UNKNOWN
                )
            )
        }
        return DiarizationResult(turns = turns, capabilityDisclosure = DISCLOSURE)
    }

    fun toJson(turns: List<DiarizedSpeakerTurn>): String {
        val array = JSONArray()
        turns.forEach { turn ->
            array.put(
                JSONObject().apply {
                    put("turnIndex", turn.turnIndex)
                    put("speakerLabel", turn.speakerLabel)
                    put("text", turn.text)
                    put("startOffsetSeconds", turn.startOffsetSeconds)
                    put("assignedRole", turn.assignedRole.name)
                }
            )
        }
        return array.toString()
    }

    fun fromJson(rawJson: String?): List<DiarizedSpeakerTurn> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        return try {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        add(
                            DiarizedSpeakerTurn(
                                turnIndex = obj.optInt("turnIndex", i),
                                speakerLabel = obj.optString("speakerLabel", neutralLabelForIndex(i)),
                                text = text,
                                startOffsetSeconds = obj.optInt("startOffsetSeconds", 0),
                                assignedRole = SpeakerRole.safeValueOf(obj.optString("assignedRole"))
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun neutralLabelForIndex(index: Int): String {
        val letter = ('A' + (index % 26))
        return "Speaker $letter"
    }
}
