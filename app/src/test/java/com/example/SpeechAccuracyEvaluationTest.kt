package com.example

import com.example.data.local.VoxAsrProviderChoice
import com.example.i18n.AsrSupportTier
import com.example.i18n.VoxLanguage
import com.example.voice.AudioBenchmarkSample
import com.example.voice.BenchmarkExecutionMode
import com.example.voice.RemoteFastApiAsrProvider
import com.example.voice.SpeechEvalCase
import com.example.voice.VoxSpeechAccuracyEvaluator
import com.example.voice.VoxSpeechPostProcessor
import com.example.voice.WisprFlowPartnerAsrProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SpeechAccuracyEvaluationTest {

    @Test
    fun `offline speech benchmark improves wer cer and medical accuracy without false homophone rewrites`() {
        val summary = VoxSpeechAccuracyEvaluator.evaluate()

        println("=== VOXCARE OFFLINE SPEECH ACCURACY BENCHMARK ===")
        println(
            String.format(
                Locale.US,
                "Cases: %d completed / %d total (failed=%d, failureRate=%.1f%%)",
                summary.completedCases,
                summary.totalCases,
                summary.failedCases,
                summary.failureRate * 100.0
            )
        )
        println(
            String.format(
                Locale.US,
                "Raw WER=%.3f -> Cleaned WER=%.3f | Raw CER=%.3f -> Cleaned CER=%.3f",
                summary.averageRawWer,
                summary.averageCleanedWer,
                summary.averageRawCer,
                summary.averageCleanedCer
            )
        )
        println(
            String.format(
                Locale.US,
                "Medical Term Accuracy=%.1f%% | Language ID Accuracy=%.1f%% | Avg PostProcess Latency=%.2f ms",
                summary.medicalTermAccuracy * 100.0,
                summary.languageIdAccuracy * 100.0,
                summary.averageLatencyMs
            )
        )
        summary.caseResults.forEach { caseResult ->
            println(
                String.format(
                    Locale.US,
                    "  [%s] %s | lang=%s->%s (ok=%s) | WER %.3f->%.3f | CER %.3f->%.3f | Med=%d/%d | %dms",
                    caseResult.id,
                    caseResult.scenarioLabel,
                    caseResult.expectedLanguage.code,
                    caseResult.detectedLanguage.code,
                    caseResult.languageCorrect,
                    caseResult.rawWer,
                    caseResult.cleanedWer,
                    caseResult.rawCer,
                    caseResult.cleanedCer,
                    caseResult.targetMedicalTermsCorrect,
                    caseResult.targetMedicalTermsExpected,
                    caseResult.latencyMs
                )
            )
        }

        assertEquals(8, summary.totalCases)
        assertEquals(0, summary.failedCases)
        assertTrue(
            "Cleaned WER (${summary.averageCleanedWer}) should improve on raw WER (${summary.averageRawWer})",
            summary.averageCleanedWer < summary.averageRawWer
        )
        assertTrue(
            "Cleaned CER (${summary.averageCleanedCer}) should improve on raw CER (${summary.averageRawCer})",
            summary.averageCleanedCer < summary.averageRawCer
        )
        assertTrue(
            "Medical term accuracy should be >= 90%, got ${summary.medicalTermAccuracy}",
            summary.medicalTermAccuracy >= 0.90
        )
        assertTrue(
            "Language ID accuracy should be >= 85%, got ${summary.languageIdAccuracy}",
            summary.languageIdAccuracy >= 0.85
        )
    }

    @Test
    fun `post processor guards non medical homophones and detects filler stutters and nbest uncertain terms`() {
        val nonMedical = VoxSpeechPostProcessor.process(
            rawTranscript = "my phone cell line dropped when we drove past town",
            confidenceScore = 0.93f
        )
        assertTrue(
            "Non-medical sentence with high confidence must preserve 'cell line'",
            nonMedical.cleanedTranscript.contains("cell line", ignoreCase = true)
        )
        assertFalse(nonMedical.cleanedTranscript.contains("saline", ignoreCase = true))

        val medicalNoisy = VoxSpeechPostProcessor.process(
            rawTranscript = "uh wash wash the knee wound with cell line and gods pad",
            nbestMatches = listOf(
                "uh wash wash the knee wound with cell line and gods pad",
                "wash the knee wound with saline and sterile gauze pad"
            ),
            confidenceScore = 0.65f
        )
        assertFalse(medicalNoisy.cleanedTranscript.lowercase(Locale.US).contains("uh "))
        assertFalse(medicalNoisy.cleanedTranscript.lowercase(Locale.US).contains("wash wash"))
        assertTrue(medicalNoisy.cleanedTranscript.contains("saline", ignoreCase = true))
        assertTrue(medicalNoisy.cleanedTranscript.contains("gauze", ignoreCase = true))
        assertTrue(medicalNoisy.uncertainTerms.any { it.suggestedText == "saline" })
        assertTrue(medicalNoisy.uncertainTerms.any { it.suggestedText == "gauze" })
    }

    @Test
    fun `evaluator tracks simulated recognition failure rate accurately`() {
        val mixed = VoxSpeechAccuracyEvaluator.defaultBenchmarkCases() + SpeechEvalCase(
            id = "sim_fail_9",
            scenarioLabel = "Simulated audio capture timeout",
            expectedLanguage = VoxLanguage.ENGLISH,
            referenceText = "Keep wound dry.",
            rawAsrOutput = "",
            simulateFailure = true
        )
        val summary = VoxSpeechAccuracyEvaluator.evaluate(mixed)
        assertEquals(9, summary.totalCases)
        assertEquals(8, summary.completedCases)
        assertEquals(1, summary.failedCases)
        assertEquals(1.0 / 9.0, summary.failureRate, 0.001)
    }

    @Test
    fun `extended multilingual benchmark preserves indic scripts guards culinary dressing and scores translation f1`() {
        val summary = VoxSpeechAccuracyEvaluator.evaluate(
            cases = VoxSpeechAccuracyEvaluator.extendedMultilingualCases(),
            executionMode = BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS
        )

        assertEquals(BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS, summary.executionMode)
        assertEquals(12, summary.totalCases)
        assertEquals(0, summary.failedCases)
        assertTrue(summary.averageCleanedWer < summary.averageRawWer)
        assertTrue(summary.medicalTermAccuracy >= 0.90)
        assertTrue(summary.languageIdAccuracy >= 0.90)
        assertTrue(summary.averageTranslationQuality >= 0.95)

        val culinary = VoxSpeechPostProcessor.process(
            rawTranscript = "she prepared salad dressing before lunch",
            confidenceScore = 0.94f
        )
        assertTrue(culinary.cleanedTranscript.contains("salad dressing", ignoreCase = true))
        assertTrue(culinary.uncertainTerms.isEmpty())

        val ointment = VoxSpeechPostProcessor.process(
            rawTranscript = "erm apply mupyrosin ointment around incision after chlor hexidine rinse",
            confidenceScore = 0.67f
        )
        assertTrue(ointment.cleanedTranscript.contains("mupirocin", ignoreCase = true))
        assertTrue(ointment.cleanedTranscript.contains("chlorhexidine", ignoreCase = true))
    }

    @Test
    fun `remote asr and wispr flow providers honestly report unprovisioned status and skip benchmark without fabrication`() = runBlocking {
        val indicConformer = RemoteFastApiAsrProvider(
            choice = VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE,
            baseUrlProvider = { "" }
        )
        val indicTranscribe = RemoteFastApiAsrProvider(
            choice = VoxAsrProviderChoice.INDIC_TRANSCRIBE_CORE_REMOTE,
            baseUrlProvider = { "" }
        )

        assertFalse(indicConformer.isConfigured)
        assertFalse(indicTranscribe.isConfigured)
        assertFalse(WisprFlowPartnerAsrProvider.capabilityDescriptor().configured)

        val report = VoxSpeechAccuracyEvaluator.compareProvidersOnAudioDataset(
            samples = listOf(
                AudioBenchmarkSample(
                    id = "wav_1",
                    scenarioLabel = "Kannada sample",
                    language = VoxLanguage.KANNADA,
                    referenceTranscript = "ನನ್ನ ಕಾಲಿನ ಡ್ರೆಸ್ಸಿಂಗ್ ಒಣಗಿದೆ",
                    audioBytes = ByteArray(128),
                    durationSeconds = 2
                )
            ),
            providers = listOf(indicConformer, indicTranscribe, WisprFlowPartnerAsrProvider)
        )

        assertEquals(BenchmarkExecutionMode.LIVE_AUDIO_INFERENCE, report.executionMode)
        assertEquals(3, report.entries.size)
        report.entries.forEach { entry ->
            assertFalse(entry.configured)
            assertTrue(entry.executionStatus.startsWith("SKIPPED_UNPROVISIONED"))
            assertNull(entry.summary)
        }
    }

    @Test
    fun `language capability matrix separates ui localization from device asr availability`() {
        val allLanguages = VoxLanguage.entries
        assertEquals(23, allLanguages.size)
        val fullUiCount = allLanguages.count {
            it.capabilityProfile().appUiLocalization == com.example.i18n.UiLocalizationTier.FULL_APP_UI
        }
        val verifiedAsrCount = allLanguages.count {
            it.capabilityProfile().speechRecognition == AsrSupportTier.ON_DEVICE_LIKELY
        }
        assertTrue("UI full localization should be subset of 23 languages", fullUiCount < 23)
        assertTrue("ASR verified locale tier should not overclaim all 23 languages", verifiedAsrCount < 23)
    }

    @Test
    fun `phase 13 stress benchmark prints metrics for baseline vs optimized comparison`() {
        val summary = VoxSpeechAccuracyEvaluator.evaluate(
            cases = VoxSpeechAccuracyEvaluator.phase13StressBenchmarkCases(),
            executionMode = BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS,
            providerId = "VoxSpeechPostProcessor + VoxLanguageDetector (Phase 13 Stress)"
        )
        println("=== PHASE 13 STRESS BENCHMARK ===")
        println(
            String.format(
                Locale.US,
                "Raw WER=%.3f -> Cleaned WER=%.3f | Raw CER=%.3f -> Cleaned CER=%.3f | MedTerm=%.1f%% | LangID=%.1f%% | AvgLat=%.2f ms",
                summary.averageRawWer,
                summary.averageCleanedWer,
                summary.averageRawCer,
                summary.averageCleanedCer,
                summary.medicalTermAccuracy * 100.0,
                summary.languageIdAccuracy * 100.0,
                summary.averageLatencyMs
            )
        )
        summary.caseResults.forEach { r ->
            println(
                String.format(
                    Locale.US,
                    "  [%s] lang=%s->%s (ok=%s) | WER %.3f->%.3f | Med=%d/%d",
                    r.id, r.expectedLanguage.code, r.detectedLanguage.code, r.languageCorrect,
                    r.rawWer, r.cleanedWer, r.targetMedicalTermsCorrect, r.targetMedicalTermsExpected
                )
            )
        }
        assertEquals(12, summary.totalCases)
        assertEquals(0, summary.failedCases)
    }
}

