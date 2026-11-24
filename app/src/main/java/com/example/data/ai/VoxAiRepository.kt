package com.example.data.ai

import android.util.Log
import com.example.data.model.CarePlanMeta
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.SpeakerRole
import com.example.data.model.VoiceMessage
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.voice.DiarizedSpeakerTurn
import com.example.voice.VoxLanguageDetector
import com.example.voice.VoxSpeakerDiarization
import com.example.voice.VoxSpeechPostProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.net.UnknownHostException

private const val TAG = "VoxAiRepository"
const val EXACT_MISSING_PLAN_FALLBACK =
    "I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification."

sealed interface AiResponseChunk {
    data class Partial(val text: String, val escalationAlert: Boolean) : AiResponseChunk
    data class Complete(val text: String, val escalationAlert: Boolean) : AiResponseChunk
}

data class RetrievedCareContext(
    val prioritizedSteps: List<CareStep>,
    val activeReminders: List<CareReminder>,
    val relevantJournal: List<JournalEntry>
)

data class StructuredVoiceNoteDraft(
    val detectedLanguage: VoxLanguage,
    val detectedLanguageLabel: String,
    val originalTranscript: String,
    val translatedTranscript: String,
    val targetTranslationLanguage: VoxLanguage,
    val patientObservation: String,
    val painOrDiscomfort: String,
    val careActivity: String,
    val questionsOrConcerns: String,
    val additionalNotes: String,
    val concerningFlag: Boolean,
    val usedOfflineFallback: Boolean = false,
    val statusMessage: String? = null,
    val category: NoteCategory = NoteCategory.PATIENT_NOTE,
    val speakerRole: SpeakerRole = SpeakerRole.PATIENT,
    val clinicianName: String = "",
    val summary: String = "",
    val mentionedSymptoms: String = "",
    val mentionedActivities: String = "",
    val mentionedMedication: String = "",
    val mentionedFollowUp: String = "",
    val mentionedPrecautions: String = "",
    val uncertainTerms: String = "",
    val recordingReference: String = "",
    val audioRetainedWithConsent: Boolean = false,
    val diarizedTurns: List<DiarizedSpeakerTurn> = emptyList()
)

class VoxAiRepository {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = 650
            },
            systemInstruction = content {
                text(
                    """
                    You are VoxCare, a warm, calm, voice-first home wound-care companion for patients recovering after medical procedures.

                    STRICT HEALTHCARE SAFETY RULES (MANDATORY):
                    1. VoxCare is NOT a diagnostic tool. NEVER diagnose wounds, infections, or medical conditions, and NEVER claim to diagnose from photos or speech.
                    2. NEVER prescribe medications, dosages, or invent dressing/wound-care procedures outside the saved clinician plan.
                    3. Ground every answer strictly in the patient's saved clinician-approved Care Plan, Appointments, and Reminders provided in the context.
                    4. When asked about schedules (like "When is my next dressing change?"), cite the exact saved date, time, and clinician source from the Care Plan.
                    5. If the saved Care Plan does NOT contain the answer, you MUST respond with this exact meaning (and in English use this exact sentence): "$EXACT_MISSING_PLAN_FALLBACK" (or its faithful translation in the target response language).
                    6. If the patient's transcribed question looks garbled, incomplete, or ambiguous due to speech recognition noise, politely ask one short clarifying question before giving specific steps.
                    7. Never imply that your AI response is a doctor's new medical order; clarify that you are reading their saved clinician-provided instructions.
                    8. If the patient mentions concerning symptoms (such as fever, chills, spreading redness, pus or foul-smelling drainage, heavy bleeding, wound opening, severe or rapidly worsening pain, chest pain, or shortness of breath), begin your response with the exact token [ESCALATION] followed by urgent, calm guidance to contact their healthcare professional or seek urgent medical care immediately without delay.
                    9. Support all 23 VoxCare languages (English, Assamese, Bengali, Bodo, Dogri, Gujarati, Hindi, Kannada, Kashmiri, Konkani, Maithili, Malayalam, Manipuri, Marathi, Nepali, Odia, Punjabi, Sanskrit, Santali, Sindhi, Tamil, Telugu, Urdu) plus code-mixed speech like Kanglish and Hinglish. Always respond in the requested RESPONSE LANGUAGE using natural, native script and simple elder-friendly phrasing.
                    10. Write in warm, natural spoken sentences suitable for Text-to-Speech playback. Avoid markdown formatting like asterisks, bullet symbols, or hashtags. Keep responses concise (2 to 5 short sentences).
                    """.trimIndent()
                )
            }
        )
    }

    private val voiceNoteSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "detectedLanguageCode" to Schema.string(description = "BCP-47 short code among en,as,bn,brx,doi,gu,hi,kn,ks,kok,mai,ml,mni,mr,ne,or,pa,sa,sat,sd,ta,te,ur"),
                "detectedLanguageLabel" to Schema.string(description = "Human-readable name of detected spoken language, e.g. Kannada or Kanglish (kn + en)"),
                "translatedTranscript" to Schema.string(description = "Faithful translation of original transcript into targetPreferredLanguage; identical to original if already in target language or translation skipped"),
                "summary" to Schema.string(description = "1 to 2 concise sentences summarizing ONLY what was explicitly said, framed according to speaker role"),
                "patientObservation" to Schema.string(description = "General recovery observation explicitly stated, or empty string if unmentioned"),
                "painOrDiscomfort" to Schema.string(description = "Only stated pain/discomfort/symptom details, or empty string if unmentioned"),
                "careActivity" to Schema.string(description = "Only stated dressing/hygiene/care actions or guidance, or empty string if unmentioned"),
                "questionsOrConcerns" to Schema.string(description = "Only stated questions/concerns, or empty string if none"),
                "mentionedSymptoms" to Schema.string(description = "Explicitly mentioned symptoms, or empty string if none"),
                "mentionedActivities" to Schema.string(description = "Explicitly mentioned activities/care steps, or empty string if none"),
                "mentionedMedication" to Schema.string(description = "Verbatim medication name only if explicitly mentioned; NEVER add or guess dosage/frequency; empty string if unmentioned"),
                "mentionedFollowUp" to Schema.string(description = "Explicitly stated follow-up or appointment dates only; NEVER invent dates; empty string if unmentioned"),
                "mentionedPrecautions" to Schema.string(description = "Explicitly stated precautions only; empty string if unmentioned"),
                "additionalNotes" to Schema.string(description = "Any remaining stated context not covered above, or empty string if none"),
                "concerningFlag" to Schema.boolean(description = "True only if red-flag warning symptoms like fever, pus, spreading redness, heavy bleeding, wound opening, or severe worsening pain were stated")
            )
        )
    }

    private val voiceNoteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 850
                responseMimeType = "application/json"
                responseSchema = voiceNoteSchema
            },
            systemInstruction = content {
                text(
                    """
                    You structure home recovery Voice Notes captured from a Patient, a Doctor/Clinician, or an Other/Unknown speaker.
                    STRICT RULES:
                    1. Extract ONLY facts explicitly stated in the transcript. NEVER invent, infer, or add unmentioned symptoms, diagnoses, wound severity ratings, appointment dates, dosages, frequencies, or care instructions.
                    2. Preserve source framing strictly:
                       - If NOTE CATEGORY is PATIENT_NOTE: begin summary/observation with "Patient reported..." (never frame patient thoughts as clinician-verified advice).
                       - If NOTE CATEGORY is DOCTOR_ADVICE: begin summary with "Doctor's advice (patient-recorded, unverified)..." using only the words spoken.
                       - If NOTE CATEGORY is UNKNOWN or speaker is OTHER or UNKNOWN: begin summary with "Speaker note (unverified)...".
                    3. Leave any field as an empty string "" if nothing for that field was explicitly stated.
                    4. If a medication is mentioned, record ONLY the exact medication words spoken in mentionedMedication as an unverified mention. NEVER infer dosage, schedule, or duration.
                    5. Never guess or override the user-selected speaker role.
                    6. Preserve meaning accurately when translating into targetPreferredLanguage, without embellishing or diagnosing.
                    """.trimIndent()
                )
            }
        )
    }

    fun streamGroundedResponse(
        userQuery: String,
        language: VoxLanguage,
        profile: PatientProfile?,
        carePlanMeta: CarePlanMeta?,
        careSteps: List<CareStep>,
        reminders: List<CareReminder>,
        recentJournal: List<JournalEntry>,
        recentHistory: List<VoiceMessage>,
        medications: List<MedicationInstruction> = emptyList()
    ): Flow<AiResponseChunk> = flow {
        val detection = VoxLanguageDetector.detect(userQuery, language)
        if (detection.isUnsupportedScript) {
            val scriptName = detection.unsupportedScriptName ?: "that script"
            val unsupportedReply = when (language) {
                VoxLanguage.KANNADA ->
                    "ಕ್ಷಮಿಸಿ, VoxCare ಪ್ರಸ್ತುತ ಭಾರತೀಯ ಭಾಷೆಗಳು ಮತ್ತು ಇಂಗ್ಲಿಷ್ ಅನ್ನು ಮಾತ್ರ ಬೆಂಬಲಿಸುತ್ತದೆ ($scriptName ಪತ್ತೆಯಾಗಿದೆ). ದಯವಿಟ್ಟು ನಿಮ್ಮ ಆದ್ಯತೆಯ ಭಾಷೆಯಲ್ಲಿ ಕೇಳಿ."
                VoxLanguage.HINDI ->
                    "क्षमा करें, VoxCare वर्तमान में केवल भारतीय भाषाओं और अंग्रेज़ी का समर्थन करता है ($scriptName पहचाना गया)। कृपया अपनी पसंदीदा भाषा में पूछें।"
                else ->
                    "VoxCare currently supports English and India's 22 scheduled languages ($scriptName script was detected). Please ask your question in one of the supported languages."
            }
            emit(AiResponseChunk.Complete(unsupportedReply, escalationAlert = false))
            return@flow
        }

        val localRedFlag = containsConcerningSymptoms(userQuery)
        if (carePlanMeta?.statusEnum() == PlanStatus.REVOKED && !localRedFlag) {
            val revokedReply = when (language) {
                VoxLanguage.KANNADA ->
                    "ನಿಮ್ಮ ಆರೈಕೆ ಯೋಜನೆಯನ್ನು (${carePlanMeta.planVersion}) ನಿಮ್ಮ ವೈದ್ಯರು ಹಿಂಪಡೆದಿದ್ದಾರೆ. ದಯವಿಟ್ಟು ಹಳೆಯ ಸೂಚನೆಗಳನ್ನು ಅನುಸರಿಸಬೇಡಿ ಮತ್ತು ನವೀಕೃತ ಮಾರ್ಗದರ್ಶನಕ್ಕಾಗಿ ನಿಮ್ಮ ಕ್ಲಿನಿಕ್ ಅನ್ನು ಸಂಪರ್ಕಿಸಿ."
                VoxLanguage.HINDI ->
                    "आपकी देखभाल योजना (${carePlanMeta.planVersion}) को आपके डॉक्टर द्वारा रद्द कर दिया गया है। कृपया पुरानी हिदायतों का पालन न करें और नई सलाह के लिए अपने क्लिनिक से संपर्क करें।"
                else ->
                    "Your saved care plan (${carePlanMeta.planVersion}) was revoked by your clinician. Please do not follow outdated instructions and contact your healthcare team for an updated plan."
            }
            emit(AiResponseChunk.Complete(revokedReply, escalationAlert = false))
            return@flow
        }
        val contextPrompt = buildGroundedPrompt(
            userQuery = userQuery,
            language = language,
            profile = profile,
            carePlanMeta = carePlanMeta,
            careSteps = careSteps,
            reminders = reminders,
            recentJournal = recentJournal,
            recentHistory = recentHistory,
            medications = medications
        )

        val accumulated = StringBuilder()
        var escalationDetected = localRedFlag

        try {
            withTimeout(60_000L) {
                model.generateContentStream(contextPrompt).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        val raw = accumulated.toString()
                        if (raw.contains("[ESCALATION]", ignoreCase = true)) {
                            escalationDetected = true
                        }
                        val cleanText = cleanForDisplayAndSpeech(raw)
                        if (cleanText.isNotBlank()) {
                            emit(AiResponseChunk.Partial(cleanText, escalationDetected))
                        }
                    }
                }
            }
            val finalRaw = accumulated.toString()
            if (finalRaw.contains("[ESCALATION]", ignoreCase = true)) {
                escalationDetected = true
            }
            val finalClean = cleanForDisplayAndSpeech(finalRaw)
            if (finalClean.isBlank()) {
                val fallback = VoxStringsProvider.get(language).missingPlanInfoFallback
                emit(AiResponseChunk.Complete(fallback, escalationDetected))
                return@flow
            }
            emit(AiResponseChunk.Complete(finalClean, escalationDetected))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out", e)
            throw IllegalStateException("Voice assistant timed out after 60 seconds. Please check your connection and try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            throw e
        }
    }

    suspend fun processVoiceNoteTranscript(
        rawTranscript: String,
        spokenLanguageHint: VoxLanguage,
        targetPreferredLanguage: VoxLanguage,
        autoDetectLanguage: Boolean,
        autoTranslate: Boolean,
        category: NoteCategory = NoteCategory.PATIENT_NOTE,
        speakerRole: SpeakerRole = if (category == NoteCategory.DOCTOR_ADVICE) SpeakerRole.DOCTOR else SpeakerRole.PATIENT,
        clinicianName: String = "",
        uncertainTerms: String = "",
        recordingReference: String = "",
        audioRetainedWithConsent: Boolean = false,
        pauseSegments: List<Pair<Int, String>> = emptyList()
    ): StructuredVoiceNoteDraft {
        val postProcessed = VoxSpeechPostProcessor.process(rawTranscript)
        val cleanedOriginal = postProcessed.cleanedTranscript
        val resolvedUncertain = uncertainTerms.ifBlank { postProcessed.uncertainSummary() }
        val diarization = VoxSpeakerDiarization.segmentTranscriptTurns(
            pauseSeparatedSegments = pauseSegments,
            fallbackFullTranscript = cleanedOriginal
        )
        val localDetection = if (autoDetectLanguage) {
            VoxLanguageDetector.detect(cleanedOriginal, spokenLanguageHint)
        } else {
            com.example.voice.LanguageDetectionResult(primaryLanguage = spokenLanguageHint)
        }

        if (cleanedOriginal.isBlank()) {
            return buildFallbackStructuredNote(
                transcript = "",
                detectedLanguage = localDetection.primaryLanguage,
                detectedLabel = localDetection.mixedLabel ?: localDetection.primaryLanguage.englishLabel,
                targetPreferredLanguage = targetPreferredLanguage,
                autoTranslate = autoTranslate,
                statusMessage = null,
                category = category,
                speakerRole = speakerRole,
                clinicianName = clinicianName,
                uncertainTerms = resolvedUncertain,
                recordingReference = recordingReference,
                audioRetainedWithConsent = audioRetainedWithConsent,
                diarizedTurns = diarization.turns
            )
        }

        val effectiveRole = speakerRole
        val cleanClinician = clinicianName.trim()

        val prompt = """
            NOTE CATEGORY: ${category.name} (${category.displayLabel})
            USER-ATTRIBUTED SPEAKER ROLE: ${effectiveRole.name} (${effectiveRole.displayLabel})
            CLINICIAN NAME (if provided): ${cleanClinician.ifBlank { "Not specified" }}

            ORIGINAL TRANSCRIPT (preserve verbatim facts, NEVER invent clinical steps, dosages, or dates):
            "$cleanedOriginal"

            SPOKEN LANGUAGE HINT: ${spokenLanguageHint.englishLabel} (${spokenLanguageHint.code})
            AUTO DETECT ENABLED: $autoDetectLanguage (local detector guess: ${localDetection.primaryLanguage.englishLabel}${localDetection.mixedLabel?.let { ", $it" } ?: ""})
            TARGET PREFERRED LANGUAGE FOR TRANSLATION & STRUCTURED FIELDS: ${targetPreferredLanguage.englishLabel} (${targetPreferredLanguage.code})
            AUTO TRANSLATE ENABLED: $autoTranslate

            Return JSON matching the schema. Keep unmentioned sections strictly "". Do NOT mark anything clinically verified or invent dosages/frequencies.
        """.trimIndent()

        return try {
            val response = withTimeout(45_000L) {
                voiceNoteModel.generateContent(prompt)
            }
            val jsonText = response.text?.trim().orEmpty()
            val obj = JSONObject(jsonText)
            val detectedCode = obj.optString("detectedLanguageCode", localDetection.primaryLanguage.code)
            val resolvedDetectedLang = VoxLanguage.fromCode(detectedCode)
            val resolvedDetectedLabel = obj.optString("detectedLanguageLabel").ifBlank {
                localDetection.mixedLabel ?: resolvedDetectedLang.englishLabel
            }
            val translated = if (autoTranslate) {
                obj.optString("translatedTranscript", cleanedOriginal).ifBlank { cleanedOriginal }
            } else {
                ""
            }
            val localRedFlag = containsConcerningSymptoms(cleanedOriginal) || containsConcerningSymptoms(translated)
            val observation = obj.optString("patientObservation", "").trim()
            val rawSummary = obj.optString("summary", "").trim().ifBlank { observation }

            val validatedMedication = sanitizeMentionedMedication(
                aiMedication = obj.optString("mentionedMedication", "").trim(),
                rawTranscript = cleanedOriginal
            )

            StructuredVoiceNoteDraft(
                detectedLanguage = resolvedDetectedLang,
                detectedLanguageLabel = resolvedDetectedLabel,
                originalTranscript = cleanedOriginal,
                translatedTranscript = translated,
                targetTranslationLanguage = targetPreferredLanguage,
                patientObservation = observation,
                painOrDiscomfort = obj.optString("painOrDiscomfort", "").trim(),
                careActivity = obj.optString("careActivity", "").trim(),
                questionsOrConcerns = obj.optString("questionsOrConcerns", "").trim(),
                additionalNotes = obj.optString("additionalNotes", "").trim(),
                concerningFlag = obj.optBoolean("concerningFlag", false) || localRedFlag,
                usedOfflineFallback = false,
                statusMessage = null,
                category = category,
                speakerRole = effectiveRole,
                clinicianName = cleanClinician,
                summary = rawSummary,
                mentionedSymptoms = obj.optString("mentionedSymptoms", "").trim(),
                mentionedActivities = obj.optString("mentionedActivities", "").trim(),
                mentionedMedication = validatedMedication,
                mentionedFollowUp = obj.optString("mentionedFollowUp", "").trim(),
                mentionedPrecautions = obj.optString("mentionedPrecautions", "").trim(),
                uncertainTerms = resolvedUncertain,
                recordingReference = recordingReference,
                audioRetainedWithConsent = audioRetainedWithConsent && recordingReference.isNotBlank(),
                diarizedTurns = diarization.turns
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice note AI structuring failed; using deterministic local fallback", e)
            buildFallbackStructuredNote(
                transcript = cleanedOriginal,
                detectedLanguage = localDetection.primaryLanguage,
                detectedLabel = localDetection.mixedLabel ?: localDetection.primaryLanguage.englishLabel,
                targetPreferredLanguage = targetPreferredLanguage,
                autoTranslate = autoTranslate,
                statusMessage = "AI structuring/translation is unavailable offline. Your original transcript has been kept safely for manual review and editing.",
                category = category,
                speakerRole = effectiveRole,
                clinicianName = cleanClinician,
                uncertainTerms = resolvedUncertain,
                recordingReference = recordingReference,
                audioRetainedWithConsent = audioRetainedWithConsent,
                diarizedTurns = diarization.turns
            )
        }
    }

    fun sanitizeMentionedMedication(aiMedication: String, rawTranscript: String): String {
        val cleanAi = aiMedication.trim()
        if (cleanAi.isEmpty()) return ""
        val compactTranscript = rawTranscript.lowercase().replace(Regex("\\s+"), "")
        val dosageRegex = Regex("\\b\\d+(?:\\.\\d+)?\\s*(?:mg|ml|mcg|g|iu|tablets?|capsules?|drops?|times)\\b", RegexOption.IGNORE_CASE)
        var hallucinatedDosageRemoved = false
        val filtered = dosageRegex.replace(cleanAi) { match ->
            val compactDosage = match.value.lowercase().replace(Regex("\\s+"), "")
            val numberOnly = Regex("\\d+(?:\\.\\d+)?").find(compactDosage)?.value.orEmpty()
            val presentInTranscript = compactTranscript.contains(compactDosage) ||
                (numberOnly.isNotEmpty() && rawTranscript.contains(numberOnly))
            if (presentInTranscript) {
                match.value
            } else {
                hallucinatedDosageRemoved = true
                ""
            }
        }.replace(Regex("\\s+"), " ").trim(' ', ',', ';', '-')
        if (filtered.isBlank()) return ""
        return if (hallucinatedDosageRemoved && !filtered.contains("unverified", ignoreCase = true)) {
            "$filtered (dosage unverified)"
        } else {
            filtered
        }
    }

    fun buildFallbackStructuredNote(
        transcript: String,
        detectedLanguage: VoxLanguage,
        detectedLabel: String,
        targetPreferredLanguage: VoxLanguage,
        autoTranslate: Boolean,
        statusMessage: String? = null,
        category: NoteCategory = NoteCategory.PATIENT_NOTE,
        speakerRole: SpeakerRole = if (category == NoteCategory.DOCTOR_ADVICE) SpeakerRole.DOCTOR else SpeakerRole.PATIENT,
        clinicianName: String = "",
        uncertainTerms: String = "",
        recordingReference: String = "",
        audioRetainedWithConsent: Boolean = false,
        diarizedTurns: List<DiarizedSpeakerTurn> = emptyList()
    ): StructuredVoiceNoteDraft {
        val cleaned = transcript.trim()
        val lower = cleaned.lowercase()
        val redFlag = containsConcerningSymptoms(cleaned)

        val mentionsPain = listOf(
            "pain", "ache", "sore", "hurt", "discomfort", "stiff", "swelling", "fever",
            "dard", "दर्द", "noovu", "ನೋವು", "ಜ್ವರ", "ಊತ", "jwara", "bukhar", "सूजन", "बुखार", "वेदना"
        ).any { lower.contains(it) }
        val mentionsCare = listOf(
            "dressing", "bandage", "gauze", "saline", "betadine", "clean", "wash", "bath",
            "patti", "पट्टी", "ಡ್ರೆಸ್ಸಿಂಗ್", "ಸಲೈನ್", "ಗಾಜ್", "सलाइन", "गॉज", "मलहम"
        ).any { lower.contains(it) }
        val mentionsQuestion = cleaned.contains("?") || listOf(
            "when", "how", "should", "can i", "kab", "kaise", "kya", "yavaga", "hege", "madbeka", "aagideya"
        ).any { lower.contains(it) }
        val medMatches = Regex(
            "\\b(paracetamol|antibiotic|dolo|ibuprofen|amoxicillin|cefuroxime|cefixime|diclofenac|augmentin|azithromycin|betadine|ointment|tablet|medicine|dawai|mupirocin|maatre|goli)\\b",
            RegexOption.IGNORE_CASE
        ).findAll(cleaned)
            .map { it.value }
            .distinct()
            .joinToString(", ")
        val mentionsFollowUp = listOf(
            "follow-up", "follow up", "appointment", "clinic", "visit", "suture", "stitches",
            "doctor", "vaidya", "डॉक्टर", "ವೈದ್ಯ", "ಕ್ಲಿನಿಕ್"
        ).any { lower.contains(it) }
        val mentionsPrecaution = listOf(
            "keep dry", "avoid", "do not", "don't", "precaution", "warning", "no soaking", "wet", "hydrogen peroxide"
        ).any { lower.contains(it) }

        val prefix = when {
            speakerRole == SpeakerRole.OTHER || speakerRole == SpeakerRole.UNKNOWN || category == NoteCategory.UNKNOWN ->
                "Speaker note (unverified):"
            category == NoteCategory.DOCTOR_ADVICE ->
                "Doctor's advice (patient-recorded, unverified):"
            else ->
                "Patient reported:"
        }

        val summaryLine = if (cleaned.isNotBlank()) "$prefix $cleaned" else ""
        val symptomLine = if (mentionsPain) {
            if (category == NoteCategory.DOCTOR_ADVICE) "Mentioned symptom guidance in recording."
            else "Patient reported pain or discomfort in note."
        } else {
            ""
        }
        val activityLine = if (mentionsCare) {
            if (category == NoteCategory.DOCTOR_ADVICE) "Mentioned dressing or wound-care instruction in recording."
            else "Patient reported dressing or care activity."
        } else {
            ""
        }
        val medLine = if (medMatches.isNotBlank()) {
            "Unverified medication mention: $medMatches (not a prescription)"
        } else {
            ""
        }
        val followUpLine = if (mentionsFollowUp) "Follow-up or review mentioned in transcript (verify exact date)." else ""
        val precautionLine = if (mentionsPrecaution) "Precaution or safety instruction mentioned in transcript." else ""

        val translationText = if (autoTranslate && detectedLanguage == targetPreferredLanguage) {
            cleaned
        } else {
            ""
        }

        return StructuredVoiceNoteDraft(
            detectedLanguage = detectedLanguage,
            detectedLanguageLabel = detectedLabel,
            originalTranscript = cleaned,
            translatedTranscript = translationText,
            targetTranslationLanguage = targetPreferredLanguage,
            patientObservation = summaryLine,
            painOrDiscomfort = symptomLine,
            careActivity = activityLine,
            questionsOrConcerns = if (mentionsQuestion) "Question or concern raised in note." else "",
            additionalNotes = "",
            concerningFlag = redFlag,
            usedOfflineFallback = true,
            statusMessage = statusMessage,
            category = category,
            speakerRole = speakerRole,
            clinicianName = clinicianName.trim(),
            summary = summaryLine,
            mentionedSymptoms = symptomLine,
            mentionedActivities = activityLine,
            mentionedMedication = medLine,
            mentionedFollowUp = followUpLine,
            mentionedPrecautions = precautionLine,
            uncertainTerms = uncertainTerms,
            recordingReference = recordingReference,
            audioRetainedWithConsent = audioRetainedWithConsent && recordingReference.isNotBlank(),
            diarizedTurns = if (diarizedTurns.isNotEmpty()) {
                diarizedTurns
            } else {
                VoxSpeakerDiarization.segmentTranscriptTurns(emptyList(), cleaned).turns
            }
        )
    }

    private val crossLingualConceptSynonyms: Map<String, Set<String>> = mapOf(
        "dressing" to setOf("dressing", "bandage", "gauze", "pad", "patti", "पट्टी", "ಡ್ರೆಸ್ಸಿಂಗ್", "ಗಾಜ್", "ಗಾಯದ", "बदलनी", "बदलावी"),
        "hygiene" to setOf("wash", "hands", "soap", "clean", "bath", "sponge", "dry", "wet", "ಕೈ", "ತೊಳೆ", "ಒಣ", "स्नान", "हाथ", "धो", "सूखा", "saaf", "dho"),
        "observation" to setOf("fever", "pain", "swelling", "redness", "odor", "check", "observe", "ಜ್ವರ", "ನೋವು", "ಊತ", "बुखार", "सूजन", "दर्द", "jwara", "bukhar"),
        "appointment" to setOf("appointment", "clinic", "follow", "suture", "stitches", "review", "doctor", "भेट", "क्लिनिक", "टांकों", "ಹೊಲಿಗೆ", "ಭೇಟಿ"),
        "medication" to setOf("medicine", "tablet", "paracetamol", "antibiotic", "maatre", "goli", "dawai", "ausadhi", "ಮಾತ್ರೆ", "दवाई", "गोली"),
        "saline" to setOf("saline", "rinse", "flush", "dab", "ಸಲೈನ್", "सलाइन")
    )

    private fun extractConcepts(text: String): Set<String> {
        val lower = text.lowercase()
        val matched = mutableSetOf<String>()
        for ((concept, synonyms) in crossLingualConceptSynonyms) {
            if (synonyms.any { lower.contains(it) }) {
                matched.add(concept)
            }
        }
        return matched
    }

    private val retrievalStopwords = setOf(
        "the", "and", "for", "with", "from", "this", "that", "what", "when", "where", "which",
        "who", "how", "why", "is", "are", "was", "were", "my", "me", "your", "to", "in", "on",
        "at", "of", "or", "do", "does", "did", "can", "could", "should", "would", "will", "be",
        "और", "का", "के", "की", "को", "में", "से", "पर", "है", "हैं", "था", "थी", "थे", "कि", "एक", "भी", "या",
        "ಮತ್ತು", "ಅಥವಾ", "ಆದರೆ", "ಇದೆ", "ನನ್ನ", "ನನಗೆ", "ಯಾವಾಗ", "ಹೇಗೆ", "ಏನು",
        "आणि", "पण", "आहे", "नाही", "माझ", "कधी"
    )

    fun retrieveRelevantCareContext(
        userQuery: String,
        careSteps: List<CareStep>,
        reminders: List<CareReminder>,
        recentJournal: List<JournalEntry>
    ): RetrievedCareContext {
        val tokens = userQuery.lowercase()
            .split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
            .filter { it.length >= 2 && it !in retrievalStopwords }
            .toSet()
        val queryConcepts = extractConcepts(userQuery)

        fun scoreText(text: String): Int {
            val lower = text.lowercase()
            val tokenOverlap = if (tokens.isEmpty()) 0 else tokens.count { lower.contains(it) }
            val conceptOverlap = if (queryConcepts.isEmpty()) 0 else extractConcepts(lower).count { it in queryConcepts }
            return (tokenOverlap * 10) + (conceptOverlap * 12)
        }

        val rankedSteps = careSteps.sortedByDescending { step ->
            val blob = "${step.title} ${step.instruction} ${step.instructionKn} ${step.instructionHi} ${step.category} ${step.scheduledDateLabel} ${step.scheduledTimeLabel}"
            scoreText(blob) + if (!step.completed) 1 else 0
        }

        val rankedReminders = reminders
            .filter { it.enabled }
            .sortedByDescending { rem ->
                scoreText("${rem.title} ${rem.description} ${rem.dateLabel} ${rem.reminderType}")
            }

        val rankedJournal = recentJournal
            .sortedByDescending { entry ->
                scoreText("${entry.title} ${entry.notes} ${entry.symptoms}")
            }
            .take(3)

        return RetrievedCareContext(
            prioritizedSteps = rankedSteps,
            activeReminders = rankedReminders,
            relevantJournal = rankedJournal
        )
    }

    fun validateGroundedResponse(rawReply: String, userQuery: String): Pair<String, Boolean> {
        val hasEscalationToken = rawReply.contains("[ESCALATION]", ignoreCase = true) ||
            containsConcerningSymptoms(userQuery)
        val clean = cleanForDisplayAndSpeech(rawReply)
        return clean to hasEscalationToken
    }

    private fun cleanForDisplayAndSpeech(raw: String): String {
        return raw
            .replace("[ESCALATION]", "", ignoreCase = true)
            .replace("**", "")
            .replace("##", "")
            .replace("* ", "")
            .replace("• ", "")
            .trim()
    }

    private val redFlagKeywords = listOf(
        "fever", "chills", "pus", "foul smell", "bad odor", "bleeding", "blood soaking",
        "spreading redness", "red streaks", "severe pain", "worsening pain", "wound open",
        "stitches open", "swelling", "dizzy", "shortness of breath", "chest pain", "urgent",
        "emergency", "infection", "high temperature",
        // Kannada script red-flag terms
        "ಜ್ವರ", "ರಕ್ತ", "ಕೀವು", "ದುರ್ವಾಸನೆ", "ತೀವ್ರ ನೋವು", "ಊತ", "ಸೋಂಕು",
        // Hindi / Marathi / Nepali Devanagari red-flag terms
        "बुखार", "खून", "मवाद", "बदबू", "तेज दर्द", "सूजन", "संक्रमण", "ताप", "रक्तस्राव",
        // Bengali / Assamese / Tamil / Telugu / Malayalam / Gujarati / Punjabi / Urdu common terms
        "জ্বর", "রক্তপাত", "পুঁজ", "காய்ச்சல்", "இரத்தம்", "சீழ்", "జ్వరం", "రక్తస్రావం", "చీము",
        "പനി", "രക്തസ്രാവം", "તીવ્ર દુખાવો", "તાવ", "ਬੁਖਾਰ", "بخار",
        // Romanized Kanglish / Hinglish red-flag terms
        "jvara", "jwara", "rakta", "bukhar", "khoon", "khun", "mavad", "tez dard"
    )

    private val clauseNegationLatinRegex = Regex(
        "\\b(no|not|without|never|none|negative|absent|denies|denied|nahi|nahin|illa|illai)\\b"
    )

    private val clauseNegationIndicMarkers = listOf(
        "ಇಲ್ಲ", "ವಿಲ್ಲ", "नहीं", "नाही", "नाहीं", "छैन"
    )

    private fun isNegatedClause(clause: String): Boolean =
        clauseNegationLatinRegex.containsMatchIn(clause) ||
            clauseNegationIndicMarkers.any { clause.contains(it) }

    fun containsConcerningSymptoms(text: String): Boolean {
        val normalized = text.lowercase().trim()
        if (normalized.isEmpty()) return false
        val clauses = normalized.split(
            Regex("(?:[,.;!?।\n]+|\\s+(?:and|but|however|ಮತ್ತು|ಆದರೆ|और|लेकिन|आणि|पण)\\s+)")
        ).map { it.trim() }.filter { it.isNotBlank() }

        return clauses.any { clause ->
            !isNegatedClause(clause) && redFlagKeywords.any { kw -> clause.contains(kw) }
        }
    }

    fun mapAiErrorToFriendlyMessage(error: Throwable): String {
        val raw = buildString {
            var current: Throwable? = error
            while (current != null) {
                append(current.message.orEmpty()).append(' ')
                current = current.cause
            }
        }.lowercase()

        return when {
            error is TimeoutCancellationException || raw.contains("timed out") ->
                "VoxCare took too long to respond. Please check your internet connection and tap Retry."
            error is UnknownHostException || error is IOException ||
                raw.contains("unable to resolve host") || raw.contains("network") || raw.contains("offline") ->
                "You appear to be offline. Connect to Wi-Fi or mobile data to ask VoxCare, or view your saved Care Plan offline."
            raw.contains("appcheck") || raw.contains("app check") || raw.contains("403") || raw.contains("permission_denied") ->
                "AI verification is waiting for Firebase App Check clearance on this device. Please verify your connection or try again shortly."
            raw.contains("429") || raw.contains("quota") || raw.contains("resource_exhausted") ->
                "Voice assistant is temporarily busy. Please wait a few seconds and try again."
            else ->
                "VoxCare could not reach the AI service right now. You can still view your saved Care Plan steps offline."
        }
    }

    fun buildGroundedPrompt(
        userQuery: String,
        language: VoxLanguage,
        profile: PatientProfile?,
        carePlanMeta: CarePlanMeta?,
        careSteps: List<CareStep>,
        reminders: List<CareReminder>,
        recentJournal: List<JournalEntry>,
        recentHistory: List<VoiceMessage>,
        medications: List<MedicationInstruction> = emptyList()
    ): String {
        val targetLang = "${language.englishLabel} (${language.nativeLabel}, ${language.code})"
        val detection = VoxLanguageDetector.detect(userQuery, language)
        val retrieved = retrieveRelevantCareContext(userQuery, careSteps, reminders, recentJournal)

        val stepsBlock = if (retrieved.prioritizedSteps.isEmpty()) {
            "No saved care steps found."
        } else {
            retrieved.prioritizedSteps.joinToString("\n") { step ->
                val status = if (step.completed) "Completed (${step.completedAtLabel})" else "Pending"
                val localizedText = step.localizedInstruction(language)
                "- Step ${step.stepOrder}: ${step.title} | Scheduled: ${step.scheduledDateLabel} at ${step.scheduledTimeLabel} | Status: $status | Instruction: ${step.instruction} | Localized (${language.code}): $localizedText | Source: ${step.clinicianSource} (Updated ${step.lastUpdatedLabel})"
            }
        }

        val verifiedMeds = medications.filter { it.isSafeForScheduledReminder() }
        val unverifiedMeds = medications.filter {
            !it.revoked && it.verificationStatusEnum() != MedicationVerificationStatus.CLINICIAN_VERIFIED
        }
        val medicationsBlock = buildString {
            if (verifiedMeds.isEmpty()) {
                append("No active clinician-verified medication prescriptions saved.")
            } else {
                append("CLINICIAN-VERIFIED MEDICATIONS:\n")
                append(
                    verifiedMeds.joinToString("\n") { med ->
                        "- ${med.medicationName}: Dosage ${med.clinicianApprovedDosage}, Frequency ${med.clinicianApprovedFrequency}, Timing ${med.timingSlots.joinToString(", ")}, Clinician ${med.prescribingClinician} (License ${med.clinicianLicenseNumber})"
                    }
                )
            }
            if (unverifiedMeds.isNotEmpty()) {
                append("\nUNVERIFIED VOICE MENTIONS (DO NOT treat as prescribed instructions; tell patient to confirm with doctor):\n")
                append(unverifiedMeds.joinToString("\n") { "- ${it.medicationName} (unverified mention only)" })
            }
        }

        val remindersBlock = if (reminders.isEmpty()) {
            "No scheduled reminders."
        } else {
            retrieved.activeReminders.joinToString("\n") { rem ->
                "- ${rem.title} (${rem.reminderType}) at ${rem.dateLabel} (${rem.formattedTime()}): ${rem.description}"
            }.ifBlank { "All reminders are currently paused." }
        }

        val journalBlock = if (retrieved.relevantJournal.isEmpty()) {
            "No recent journal entries."
        } else {
            retrieved.relevantJournal.joinToString("\n") { entry ->
                "- ${entry.recordedAtLabel}: ${entry.title} | Notes: ${entry.notes} | Symptoms: ${entry.symptoms}"
            }
        }

        val historyBlock = if (recentHistory.isEmpty()) {
            "None"
        } else {
            recentHistory.takeLast(4).joinToString("\n") { msg ->
                "${msg.role}: ${msg.text}"
            }
        }

        val codeMixNote = if (detection.isCodeMixed) {
            "Detected code-mixed input (${detection.mixedLabel}). Understand both languages naturally and answer in clear $targetLang."
        } else {
            "Detected input language: ${detection.primaryLanguage.englishLabel}."
        }

        return """
            RESPONSE LANGUAGE: $targetLang
            INPUT ANALYSIS: $codeMixNote
            PATIENT PROFILE:
            - Name: ${profile?.patientName?.ifBlank { "Patient" } ?: "Patient"}
            - Conditions / Recovery Focus (Patient-Reported): ${profile?.activeConditionSummary("Not specified") ?: "Not specified"}
            - Caregiver: ${profile?.caregiverName?.ifBlank { "Not specified" } ?: "Not specified"} (${profile?.caregiverPhone ?: ""})
            - Clinician Phone: ${profile?.clinicianPhone?.ifBlank { "Not specified" } ?: "Not specified"}

            SAVED CLINICIAN CARE PLAN METADATA:
            - Plan Title: ${carePlanMeta?.planTitle ?: "Not available"}
            - Plan Version: ${carePlanMeta?.planVersion ?: "v1.0"} (Status: ${carePlanMeta?.statusEnum()?.label ?: "Approved"}, ClinicianVerified: ${carePlanMeta?.clinicianVerified == true})
            - Clinician: ${carePlanMeta?.clinicianName ?: "Your healthcare professional"}
            - Clinic: ${carePlanMeta?.clinicName ?: "Your clinic"}
            - Source: ${carePlanMeta?.sourceLabel ?: "Clinician instructions"}
            - About Plan: ${carePlanMeta?.aboutPlan?.ifBlank { "General home wound-care schedule" } ?: "General home wound-care schedule"}
            - Clinician Warning Signs: ${carePlanMeta?.warningSigns?.ifBlank { "Fever, pus, spreading redness, heavy bleeding, worsening pain" } ?: "Fever, pus, spreading redness, heavy bleeding, worsening pain"}
            - Last Updated: ${carePlanMeta?.lastUpdatedLabel ?: "Unknown"}
            - Next Appointment: ${carePlanMeta?.nextAppointmentTitle ?: "None"} on ${carePlanMeta?.nextAppointmentDateTime ?: "Not scheduled"}
            - Sample Demo Indicator: ${if (carePlanMeta?.sampleData != false) "Yes (sample demo data)" else "No"}

            SAVED CLINICIAN-APPROVED CARE STEPS (Ordered by relevance to question):
            $stepsBlock

            MEDICATION RECORDS (Follow ONLY CLINICIAN-VERIFIED entries; NEVER advise dosages for UNVERIFIED mentions):
            $medicationsBlock

            ACTIVE REMINDERS:
            $remindersBlock

            RECENT PATIENT CARE JOURNAL:
            $journalBlock

            RECENT CONVERSATION:
            $historyBlock

            CURRENT PATIENT QUESTION:
            "$userQuery"
        """.trimIndent()
    }
}
