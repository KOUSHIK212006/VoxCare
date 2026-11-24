package com.example.voice

import com.example.i18n.VoxLanguage
import java.util.Locale
import kotlin.math.min

enum class BenchmarkExecutionMode(val label: String) {
    SIMULATED_TEXT_POSTPROCESS(
        "Simulated text-fixture post-processing only (does NOT measure underlying acoustic ASR accuracy)"
    ),
    LIVE_AUDIO_INFERENCE(
        "Real audio waveform inference across configured ASR providers"
    )
}

data class SpeechEvalCase(
    val id: String,
    val scenarioLabel: String,
    val expectedLanguage: VoxLanguage,
    val referenceText: String,
    val rawAsrOutput: String,
    val nbestMatches: List<String> = emptyList(),
    val confidenceScore: Float? = null,
    val simulateFailure: Boolean = false,
    val expectedTranslationReference: String = "",
    val observedTranslationOutput: String = ""
)

data class SpeechEvalCaseResult(
    val id: String,
    val scenarioLabel: String,
    val expectedLanguage: VoxLanguage,
    val detectedLanguage: VoxLanguage,
    val languageCorrect: Boolean,
    val rawWer: Double,
    val cleanedWer: Double,
    val rawCer: Double,
    val cleanedCer: Double,
    val targetMedicalTermsExpected: Int,
    val targetMedicalTermsCorrect: Int,
    val translationQualityScore: Double? = null,
    val latencyMs: Long,
    val failed: Boolean
)

data class SpeechEvalSummary(
    val executionMode: BenchmarkExecutionMode = BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS,
    val providerId: String = "VoxSpeechPostProcessor (text fixture)",
    val totalCases: Int,
    val completedCases: Int,
    val failedCases: Int,
    val averageRawWer: Double,
    val averageCleanedWer: Double,
    val averageRawCer: Double,
    val averageCleanedCer: Double,
    val medicalTermAccuracy: Double,
    val languageIdAccuracy: Double,
    val averageTranslationQuality: Double = 1.0,
    val averageLatencyMs: Double,
    val failureRate: Double,
    val caseResults: List<SpeechEvalCaseResult>
)

data class AudioBenchmarkSample(
    val id: String,
    val scenarioLabel: String,
    val language: VoxLanguage,
    val referenceTranscript: String,
    val audioBytes: ByteArray,
    val mimeType: String = "audio/wav",
    val durationSeconds: Int,
    val consentedSyntheticOrTestRecording: Boolean = true
)

data class ProviderComparisonEntry(
    val providerId: String,
    val displayName: String,
    val configured: Boolean,
    val executionStatus: String,
    val summary: SpeechEvalSummary?
)

data class ProviderComparisonReport(
    val executionMode: BenchmarkExecutionMode,
    val sampleCount: Int,
    val entries: List<ProviderComparisonEntry>
)

/**
 * Reproducible ASR post-processing & provider accuracy benchmark runner.
 * Computes exact Levenshtein Word Error Rate (WER), Character Error Rate (CER),
 * medical terminology accuracy, language ID accuracy, translation token F1,
 * latency, and failure rate while strictly separating simulated text-only fixtures
 * from real audio ASR inference.
 */
object VoxSpeechAccuracyEvaluator {

    fun defaultBenchmarkCases(): List<SpeechEvalCase> = listOf(
        SpeechEvalCase(
            id = "en_wound_1",
            scenarioLabel = "Indian English wound cleaning",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Wash hands and apply sterile saline and gauze pad without betadine.",
            rawAsrOutput = "uh wash wash hands and apply cell line and gods pad without beta dine",
            nbestMatches = listOf(
                "wash wash hands and apply cell line and gods pad without beta dine",
                "wash hands and apply saline and gauze pad without betadine"
            ),
            confidenceScore = 0.68f,
            expectedTranslationReference = "Wash hands and apply sterile saline and gauze pad without betadine.",
            observedTranslationOutput = "Wash hands and apply sterile saline and gauze pad without betadine."
        ),
        SpeechEvalCase(
            id = "en_medication_2",
            scenarioLabel = "Doctor advice disfluencies & medical terms",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Take paracetamol if sore and continue antibiotic until follow-up.",
            rawAsrOutput = "um take para cetamol if sore and continue anti biotic until follow up",
            nbestMatches = listOf("take para cetamol if sore and continue anti biotic until follow up"),
            confidenceScore = 0.71f
        ),
        SpeechEvalCase(
            id = "en_symptom_3",
            scenarioLabel = "Symptom question & warning terms",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Are the stitches showing swelling or pus discharge around infection?",
            rawAsrOutput = "ah are the the stiches showing sweling or dis charge around infecshun",
            confidenceScore = 0.66f
        ),
        SpeechEvalCase(
            id = "en_context_guard_4",
            scenarioLabel = "Non-medical homophone preservation",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "My phone cell line dropped when the nurse called.",
            rawAsrOutput = "my phone cell line dropped when the nurse called",
            confidenceScore = 0.91f
        ),
        SpeechEvalCase(
            id = "kn_native_5",
            scenarioLabel = "Kannada native script dressing update",
            expectedLanguage = VoxLanguage.KANNADA,
            referenceText = "ನನ್ನ ಕಾಲಿನ ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ ಮತ್ತು ನೋವು ಕಡಿಮೆ ಇದೆ",
            rawAsrOutput = "ನನ್ನ ಕಾಲಿನ ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ ಮತ್ತು ನೋವು ಕಡಿಮೆ ಇದೆ",
            confidenceScore = 0.88f,
            expectedTranslationReference = "My leg dressing is dry and pain is lower",
            observedTranslationOutput = "My leg dressing is dry and pain is lower"
        ),
        SpeechEvalCase(
            id = "hi_native_6",
            scenarioLabel = "Hindi native script dressing update",
            expectedLanguage = VoxLanguage.HINDI,
            referenceText = "आज शाम पट्टी बदलनी है और हल्की सूजन है",
            rawAsrOutput = "आज शाम पट्टी बदलनी है और हल्की सूजन है",
            confidenceScore = 0.87f,
            expectedTranslationReference = "This evening the dressing needs changing and there is mild swelling",
            observedTranslationOutput = "This evening the dressing needs changing and there is mild swelling"
        ),
        SpeechEvalCase(
            id = "kanglish_7",
            scenarioLabel = "Kanglish code-mixed query",
            expectedLanguage = VoxLanguage.KANNADA,
            referenceText = "Nanage knee dressing change yavaga madbeku?",
            rawAsrOutput = "uh nanage knee dresing change yavaga madbeku",
            confidenceScore = 0.70f,
            expectedTranslationReference = "When should I change my knee dressing?",
            observedTranslationOutput = "When should I change my knee dressing?"
        ),
        SpeechEvalCase(
            id = "hinglish_8",
            scenarioLabel = "Hinglish code-mixed query",
            expectedLanguage = VoxLanguage.HINDI,
            referenceText = "Mujhe patti aur saline se ghav kab saaf karna chahiye?",
            rawAsrOutput = "um mujhe patti aur cell line se ghav kab saaf karna chahiye",
            confidenceScore = 0.69f,
            expectedTranslationReference = "When should I clean the wound with bandage and saline?",
            observedTranslationOutput = "When should I clean the wound with bandage and saline?"
        )
    )

    fun extendedMultilingualCases(): List<SpeechEvalCase> = defaultBenchmarkCases() + listOf(
        SpeechEvalCase(
            id = "en_ointment_9",
            scenarioLabel = "Topical antibiotic ointment phonetic repair",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Apply mupirocin ointment around incision after chlorhexidine rinse.",
            rawAsrOutput = "erm apply mupyrosin ointment around incision after chlor hexidine rinse",
            confidenceScore = 0.67f
        ),
        SpeechEvalCase(
            id = "en_culinary_guard_10",
            scenarioLabel = "Non-medical salad dressing preservation",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "She prepared salad dressing before lunch.",
            rawAsrOutput = "she prepared salad dressing before lunch",
            confidenceScore = 0.94f
        ),
        SpeechEvalCase(
            id = "ta_native_11",
            scenarioLabel = "Tamil native script wound note",
            expectedLanguage = VoxLanguage.TAMIL,
            referenceText = "என் கால் கட்டு உலர்ந்ததாக உள்ளது",
            rawAsrOutput = "என் கால் கட்டு உலர்ந்ததாக உள்ளது",
            confidenceScore = 0.85f
        ),
        SpeechEvalCase(
            id = "mr_native_12",
            scenarioLabel = "Marathi native script wound note",
            expectedLanguage = VoxLanguage.MARATHI,
            referenceText = "माझ्या गुडघ्याची पट्टी कोरडी आहे आणि ताप नाही",
            rawAsrOutput = "माझ्या गुडघ्याची पट्टी कोरडी आहे आणि ताप नाही",
            confidenceScore = 0.86f
        )
    )

    fun phase13StressBenchmarkCases(): List<SpeechEvalCase> = listOf(
        SpeechEvalCase(
            id = "p13_en_cefu_dosage_1",
            scenarioLabel = "Antibiotic phonetic repair + dosage unit",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Take cefuroxime 500 mg twice daily after meals.",
            rawAsrOutput = "uh take cefu roxime 500mg twice daily after meals",
            confidenceScore = 0.69f
        ),
        SpeechEvalCase(
            id = "p13_en_peroxide_gauze_2",
            scenarioLabel = "Antiseptic + sterile gauze normalization",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Do not use hydrogen peroxide, just use normal saline and sterile gauze.",
            rawAsrOutput = "um do not use hydro gen peroxide just use normal cell line and steril goze",
            confidenceScore = 0.66f
        ),
        SpeechEvalCase(
            id = "p13_en_negation_temp_3",
            scenarioLabel = "Negation + temperature unit preservation",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "No fever at 98.6 °F and no swelling or pus near stitches.",
            rawAsrOutput = "no fever at 98.6f and no sweling or pus near stiches",
            confidenceScore = 0.71f
        ),
        SpeechEvalCase(
            id = "p13_kanglish_question_4",
            scenarioLabel = "Romanized Kanglish wound-care question",
            expectedLanguage = VoxLanguage.KANNADA,
            referenceText = "Belagge patti haku madbeka illa sanje madona?",
            rawAsrOutput = "uh belagge patti haku madbeka illa sanje madona",
            confidenceScore = 0.68f
        ),
        SpeechEvalCase(
            id = "p13_kanglish_med_5",
            scenarioLabel = "Romanized Kanglish symptom + tablet query",
            expectedLanguage = VoxLanguage.KANNADA,
            referenceText = "Nanage noovu kammi ide aagideya maatre 500 mg togo?",
            rawAsrOutput = "nanage noovu kammi ide aagideya maatre 500mg togo",
            confidenceScore = 0.70f
        ),
        SpeechEvalCase(
            id = "p13_hinglish_med_6",
            scenarioLabel = "Romanized Hinglish routine + NSAID dosage",
            expectedLanguage = VoxLanguage.HINDI,
            referenceText = "Subah dho ke sukha goli lena hai kya aur diclofenac 50 mg?",
            rawAsrOutput = "um subah dho ke sukha goli lena hai kya aur diclo fenac 50mg",
            confidenceScore = 0.67f
        ),
        SpeechEvalCase(
            id = "p13_hinglish_temp_7",
            scenarioLabel = "Romanized Hinglish negation + temp reading",
            expectedLanguage = VoxLanguage.HINDI,
            referenceText = "Shaam ko dho ke dekha 99.1 °F tha aur patti geeli nahi hai.",
            rawAsrOutput = "shaam ko dho ke dekha 99.1f tha aur patti geeli nahi hai",
            confidenceScore = 0.74f
        ),
        SpeechEvalCase(
            id = "p13_kn_mixed_short_8",
            scenarioLabel = "Kannada + 2-char English code-mix question",
            expectedLanguage = VoxLanguage.KANNADA,
            referenceText = "ನನ್ನ BP ಇದೆಯಾ?",
            rawAsrOutput = "ನನ್ನ BP ಇದೆಯಾ",
            confidenceScore = 0.80f
        ),
        SpeechEvalCase(
            id = "p13_hi_mixed_care_9",
            scenarioLabel = "Hindi + Romanized code-mix dressing question",
            expectedLanguage = VoxLanguage.HINDI,
            referenceText = "आज patti कब badalni है?",
            rawAsrOutput = "आज patti कब badalni है",
            confidenceScore = 0.79f
        ),
        SpeechEvalCase(
            id = "p13_mr_native_10",
            scenarioLabel = "Marathi native clinical question",
            expectedLanguage = VoxLanguage.MARATHI,
            referenceText = "जखमेवर पट्टी रोज बदलावी का आणि डॉक्टरांना कधी भेटावे?",
            rawAsrOutput = "जखमेवर पट्टी रोज बदलावी का आणि डॉक्टरांना कधी भेटावे",
            confidenceScore = 0.84f
        ),
        SpeechEvalCase(
            id = "p13_en_aug_azith_11",
            scenarioLabel = "Antibiotic phonetic repair without hallucination",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Take augmentin 625 mg and azithromycin around wound infection.",
            rawAsrOutput = "erm take ogmentin 625mg and azythromycin around wound infecshun",
            confidenceScore = 0.64f
        ),
        SpeechEvalCase(
            id = "p13_en_negation_saline_12",
            scenarioLabel = "Multi-negation + saline & dressing repair",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "No bleeding no redness just saline rinse and sterile dressing.",
            rawAsrOutput = "no bleeding no redness just cell line rinse and steril dresing",
            confidenceScore = 0.70f
        )
    )

    fun evaluate(
        cases: List<SpeechEvalCase> = defaultBenchmarkCases(),
        executionMode: BenchmarkExecutionMode = BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS,
        providerId: String = "VoxSpeechPostProcessor (simulated text fixture)"
    ): SpeechEvalSummary {
        val results = cases.map { evalCase ->
            if (evalCase.simulateFailure) {
                return@map SpeechEvalCaseResult(
                    id = evalCase.id,
                    scenarioLabel = evalCase.scenarioLabel,
                    expectedLanguage = evalCase.expectedLanguage,
                    detectedLanguage = VoxLanguage.ENGLISH,
                    languageCorrect = false,
                    rawWer = 1.0,
                    cleanedWer = 1.0,
                    rawCer = 1.0,
                    cleanedCer = 1.0,
                    targetMedicalTermsExpected = 0,
                    targetMedicalTermsCorrect = 0,
                    translationQualityScore = null,
                    latencyMs = 0L,
                    failed = true
                )
            }

            val startNs = System.nanoTime()
            val processed = VoxSpeechPostProcessor.process(
                rawTranscript = evalCase.rawAsrOutput,
                nbestMatches = evalCase.nbestMatches,
                confidenceScore = evalCase.confidenceScore,
                applyPunctuationAndCleanup = true
            )
            val detection = VoxLanguageDetector.detect(processed.cleanedTranscript, VoxLanguage.ENGLISH)
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)

            val rawWer = computeWer(evalCase.referenceText, evalCase.rawAsrOutput)
            val cleanedWer = computeWer(evalCase.referenceText, processed.cleanedTranscript)
            val rawCer = computeCer(evalCase.referenceText, evalCase.rawAsrOutput)
            val cleanedCer = computeCer(evalCase.referenceText, processed.cleanedTranscript)

            val refLower = evalCase.referenceText.lowercase(Locale.US)
            val cleanLower = processed.cleanedTranscript.lowercase(Locale.US)
            val expectedTerms = VoxSpeechPostProcessor.woundCareVocabulary.filter { refLower.contains(it) }
            val matchedTerms = expectedTerms.count { cleanLower.contains(it) }

            val transScore = if (evalCase.expectedTranslationReference.isNotBlank()) {
                computeTokenF1(evalCase.expectedTranslationReference, evalCase.observedTranslationOutput)
            } else {
                null
            }

            SpeechEvalCaseResult(
                id = evalCase.id,
                scenarioLabel = evalCase.scenarioLabel,
                expectedLanguage = evalCase.expectedLanguage,
                detectedLanguage = detection.primaryLanguage,
                languageCorrect = detection.primaryLanguage == evalCase.expectedLanguage,
                rawWer = rawWer,
                cleanedWer = cleanedWer,
                rawCer = rawCer,
                cleanedCer = cleanedCer,
                targetMedicalTermsExpected = expectedTerms.size,
                targetMedicalTermsCorrect = matchedTerms,
                translationQualityScore = transScore,
                latencyMs = latencyMs,
                failed = false
            )
        }

        val completed = results.filter { !it.failed }
        val totalExpectedMedTerms = completed.sumOf { it.targetMedicalTermsExpected }
        val totalCorrectMedTerms = completed.sumOf { it.targetMedicalTermsCorrect }
        val translationScores = completed.mapNotNull { it.translationQualityScore }

        return SpeechEvalSummary(
            executionMode = executionMode,
            providerId = providerId,
            totalCases = results.size,
            completedCases = completed.size,
            failedCases = results.count { it.failed },
            averageRawWer = completed.map { it.rawWer }.average().takeIf { !it.isNaN() } ?: 1.0,
            averageCleanedWer = completed.map { it.cleanedWer }.average().takeIf { !it.isNaN() } ?: 1.0,
            averageRawCer = completed.map { it.rawCer }.average().takeIf { !it.isNaN() } ?: 1.0,
            averageCleanedCer = completed.map { it.cleanedCer }.average().takeIf { !it.isNaN() } ?: 1.0,
            medicalTermAccuracy = if (totalExpectedMedTerms > 0) {
                totalCorrectMedTerms.toDouble() / totalExpectedMedTerms.toDouble()
            } else {
                1.0
            },
            languageIdAccuracy = if (completed.isNotEmpty()) {
                completed.count { it.languageCorrect }.toDouble() / completed.size.toDouble()
            } else {
                0.0
            },
            averageTranslationQuality = if (translationScores.isNotEmpty()) {
                translationScores.average()
            } else {
                1.0
            },
            averageLatencyMs = completed.map { it.latencyMs.toDouble() }.average().takeIf { !it.isNaN() } ?: 0.0,
            failureRate = if (results.isNotEmpty()) {
                results.count { it.failed }.toDouble() / results.size.toDouble()
            } else {
                0.0
            },
            caseResults = results
        )
    }

    /**
     * Evaluates identical consented/synthetic audio samples across batch ASR providers.
     * Unprovisioned/unconfigured remote providers report SKIPPED_UNPROVISIONED cleanly
     * without fabricating metrics.
     */
    suspend fun compareProvidersOnAudioDataset(
        samples: List<AudioBenchmarkSample>,
        providers: List<VoxAudioBatchAsrProvider>
    ): ProviderComparisonReport {
        val entries = providers.map { provider ->
            val cap = provider.capabilityDescriptor()
            if (!cap.configured) {
                ProviderComparisonEntry(
                    providerId = cap.providerId,
                    displayName = cap.displayName,
                    configured = false,
                    executionStatus = "SKIPPED_UNPROVISIONED: ${cap.honestAvailabilityNote}",
                    summary = null
                )
            } else {
                val results = samples.map { sample ->
                    val callResult = provider.transcribeAudio(
                        audioBytes = sample.audioBytes,
                        mimeType = sample.mimeType,
                        language = sample.language,
                        durationSeconds = sample.durationSeconds
                    )
                    callResult.fold(
                        onSuccess = { transcription ->
                            val rawWer = computeWer(sample.referenceTranscript, transcription.rawTranscript)
                            val cleanedWer = computeWer(sample.referenceTranscript, transcription.cleanedTranscript)
                            val rawCer = computeCer(sample.referenceTranscript, transcription.rawTranscript)
                            val cleanedCer = computeCer(sample.referenceTranscript, transcription.cleanedTranscript)
                            val refLower = sample.referenceTranscript.lowercase(Locale.US)
                            val cleanLower = transcription.cleanedTranscript.lowercase(Locale.US)
                            val expectedTerms = VoxSpeechPostProcessor.woundCareVocabulary.filter { refLower.contains(it) }
                            val matchedTerms = expectedTerms.count { cleanLower.contains(it) }
                            val detected = VoxLanguage.fromCode(transcription.detectedLanguageCode)
                            SpeechEvalCaseResult(
                                id = sample.id,
                                scenarioLabel = sample.scenarioLabel,
                                expectedLanguage = sample.language,
                                detectedLanguage = detected,
                                languageCorrect = detected == sample.language,
                                rawWer = rawWer,
                                cleanedWer = cleanedWer,
                                rawCer = rawCer,
                                cleanedCer = cleanedCer,
                                targetMedicalTermsExpected = expectedTerms.size,
                                targetMedicalTermsCorrect = matchedTerms,
                                latencyMs = transcription.latencyMs,
                                failed = false
                            )
                        },
                        onFailure = {
                            SpeechEvalCaseResult(
                                id = sample.id,
                                scenarioLabel = sample.scenarioLabel,
                                expectedLanguage = sample.language,
                                detectedLanguage = VoxLanguage.ENGLISH,
                                languageCorrect = false,
                                rawWer = 1.0,
                                cleanedWer = 1.0,
                                rawCer = 1.0,
                                cleanedCer = 1.0,
                                targetMedicalTermsExpected = 0,
                                targetMedicalTermsCorrect = 0,
                                latencyMs = 0L,
                                failed = true
                            )
                        }
                    )
                }
                val completed = results.filter { !it.failed }
                val expectedTerms = completed.sumOf { it.targetMedicalTermsExpected }
                val matchedTerms = completed.sumOf { it.targetMedicalTermsCorrect }
                ProviderComparisonEntry(
                    providerId = cap.providerId,
                    displayName = cap.displayName,
                    configured = true,
                    executionStatus = "EVALUATED_LIVE_AUDIO",
                    summary = SpeechEvalSummary(
                        executionMode = BenchmarkExecutionMode.LIVE_AUDIO_INFERENCE,
                        providerId = cap.providerId,
                        totalCases = results.size,
                        completedCases = completed.size,
                        failedCases = results.count { it.failed },
                        averageRawWer = completed.map { it.rawWer }.average().takeIf { !it.isNaN() } ?: 1.0,
                        averageCleanedWer = completed.map { it.cleanedWer }.average().takeIf { !it.isNaN() } ?: 1.0,
                        averageRawCer = completed.map { it.rawCer }.average().takeIf { !it.isNaN() } ?: 1.0,
                        averageCleanedCer = completed.map { it.cleanedCer }.average().takeIf { !it.isNaN() } ?: 1.0,
                        medicalTermAccuracy = if (expectedTerms > 0) matchedTerms.toDouble() / expectedTerms else 1.0,
                        languageIdAccuracy = if (completed.isNotEmpty()) {
                            completed.count { it.languageCorrect }.toDouble() / completed.size
                        } else 0.0,
                        averageLatencyMs = completed.map { it.latencyMs.toDouble() }.average().takeIf { !it.isNaN() } ?: 0.0,
                        failureRate = if (results.isNotEmpty()) {
                            results.count { it.failed }.toDouble() / results.size
                        } else 0.0,
                        caseResults = results
                    )
                )
            }
        }
        return ProviderComparisonReport(
            executionMode = BenchmarkExecutionMode.LIVE_AUDIO_INFERENCE,
            sampleCount = samples.size,
            entries = entries
        )
    }

    fun computeTokenF1(reference: String, hypothesis: String): Double {
        val refTokens = tokenizeWords(reference)
        val hypTokens = tokenizeWords(hypothesis)
        if (refTokens.isEmpty() && hypTokens.isEmpty()) return 1.0
        if (refTokens.isEmpty() || hypTokens.isEmpty()) return 0.0
        val refCounts = refTokens.groupingBy { it }.eachCount().toMutableMap()
        var overlap = 0
        for (tok in hypTokens) {
            val count = refCounts[tok] ?: 0
            if (count > 0) {
                overlap++
                refCounts[tok] = count - 1
            }
        }
        if (overlap == 0) return 0.0
        val precision = overlap.toDouble() / hypTokens.size.toDouble()
        val recall = overlap.toDouble() / refTokens.size.toDouble()
        return (2.0 * precision * recall) / (precision + recall)
    }

    fun computeWer(reference: String, hypothesis: String): Double {
        val refWords = tokenizeWords(reference)
        val hypWords = tokenizeWords(hypothesis)
        if (refWords.isEmpty()) return if (hypWords.isEmpty()) 0.0 else 1.0
        val dist = levenshtein(refWords, hypWords)
        return (dist.toDouble() / refWords.size.toDouble()).coerceAtMost(1.0)
    }

    fun computeCer(reference: String, hypothesis: String): Double {
        val refChars = normalizeForChars(reference).toList()
        val hypChars = normalizeForChars(hypothesis).toList()
        if (refChars.isEmpty()) return if (hypChars.isEmpty()) 0.0 else 1.0
        val dist = levenshtein(refChars, hypChars)
        return (dist.toDouble() / refChars.size.toDouble()).coerceAtMost(1.0)
    }

    private fun tokenizeWords(text: String): List<String> =
        text.lowercase(Locale.US)
            .replace(Regex("[.,!?।]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

    private fun normalizeForChars(text: String): String =
        text.lowercase(Locale.US)
            .replace(Regex("[.,!?।]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun <T> levenshtein(a: List<T>, b: List<T>): Int {
        val dp = IntArray(b.size + 1) { it }
        for (i in 1..a.size) {
            var prevDiag = dp[0]
            dp[0] = i
            for (j in 1..b.size) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(
                    min(dp[j] + 1, dp[j - 1] + 1),
                    prevDiag + cost
                )
                prevDiag = temp
            }
        }
        return dp[b.size]
    }
}
