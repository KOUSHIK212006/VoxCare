package com.example

import com.example.data.ai.VoxAiRepository
import com.example.data.model.DemoSeedData
import com.example.i18n.VoxLanguage
import com.example.voice.AndroidSystemTtsProvider
import com.example.voice.VoxLanguageDetector
import com.example.voice.VoxSpeechAccuracyEvaluator
import com.example.voice.VoxSpeechPostProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase13OptimizationTest {

    private val aiRepository = VoxAiRepository()

    @Test
    fun `post processor repairs antibiotics normalizes units and flags conflicting nbest meds without silent overwrite`() {
        val repaired = VoxSpeechPostProcessor.process(
            rawTranscript = "erm take ogmentin 625mg and azythromycin around wound infecshun",
            confidenceScore = 0.64f
        )
        assertEquals(
            "erm take ogmentin 625mg and azythromycin around wound infecshun",
            repaired.rawTranscript
        )
        assertTrue(repaired.cleanedTranscript.contains("augmentin 625 mg", ignoreCase = true))
        assertTrue(repaired.cleanedTranscript.contains("azithromycin", ignoreCase = true))
        assertTrue(repaired.cleanedTranscript.contains("infection", ignoreCase = true))

        val conflicting = VoxSpeechPostProcessor.process(
            rawTranscript = "doctor prescribed cefuroxime 500mg twice daily",
            nbestMatches = listOf(
                "doctor prescribed cefuroxime 500mg twice daily",
                "doctor prescribed cefixime 500mg twice daily"
            ),
            confidenceScore = 0.68f
        )
        assertTrue(conflicting.cleanedTranscript.contains("cefuroxime 500 mg", ignoreCase = true))
        assertFalse(conflicting.cleanedTranscript.contains("cefixime", ignoreCase = true))
        assertTrue(
            "Conflicting n-best antibiotic must be surfaced in uncertainTerms for user confirmation",
            conflicting.uncertainTerms.any { it.suggestedText == "cefixime" && it.reason.contains("Competing medication") }
        )
    }

    @Test
    fun `language detector handles 2-char code mix marathi distinction and ambiguous single tokens`() {
        val twoCharMix = VoxLanguageDetector.detect("ನನ್ನ BP ಇದೆಯಾ", VoxLanguage.KANNADA)
        assertEquals(VoxLanguage.KANNADA, twoCharMix.primaryLanguage)
        assertTrue(twoCharMix.isCodeMixed)
        assertEquals("Kanglish (kn + en)", twoCharMix.mixedLabel)

        val marathi = VoxLanguageDetector.detect(
            "जखमेवर पट्टी रोज बदलावी का आणि डॉक्टरांना कधी भेटावे?",
            VoxLanguage.HINDI
        )
        assertEquals(VoxLanguage.MARATHI, marathi.primaryLanguage)
        assertFalse(marathi.needsClarification)

        val ambiguous = VoxLanguageDetector.detect("ok", VoxLanguage.ENGLISH)
        assertTrue(ambiguous.needsClarification)
        assertTrue(ambiguous.confidenceScore < 0.5f)
    }

    @Test
    fun `tts preparation normalizes medical abbreviations and segments long guidance cleanly`() {
        val prepared = AndroidSystemTtsProvider.prepareTextForTts(
            text = "**[ESCALATION]** Dr. Nair advised 500 mg tablet if temp > 99.5 °F • Keep dry | Call clinic.",
            language = VoxLanguage.ENGLISH
        )
        assertFalse(prepared.contains("[ESCALATION]"))
        assertFalse(prepared.contains("**"))
        assertFalse(prepared.contains("Dr."))
        assertTrue(prepared.contains("Doctor Nair"))
        assertTrue(prepared.contains("500 milligrams"))
        assertTrue(prepared.contains("99.5 degrees Fahrenheit"))

        val longGuidance = List(6) { idx ->
            "Step ${idx + 1}: Wash your hands thoroughly with soap and clean water before touching the sterile gauze dressing."
        }.joinToString(" ")
        val chunks = AndroidSystemTtsProvider.segmentForSpeech(longGuidance, maxChunkChars = 240)
        assertTrue("Long guidance should be split into multiple chunks", chunks.size >= 3)
        assertTrue(chunks.all { it.length <= 240 })
        assertEquals(longGuidance, chunks.joinToString(" "))
    }

    @Test
    fun `clause level red flag filter suppresses negated symptoms while catching positive clauses`() {
        assertFalse(aiRepository.containsConcerningSymptoms("No fever at 98.6 °F and no swelling or pus near stitches."))
        assertFalse(aiRepository.containsConcerningSymptoms("ಬೆಳಗ್ಗೆ ನೋಡಿ ಜ್ವರವಿಲ್ಲ ಮತ್ತು ಊತ ಇಲ್ಲ."))
        assertFalse(aiRepository.containsConcerningSymptoms("आज बुखार नहीं है और सूजन नहीं है।"))

        assertTrue(aiRepository.containsConcerningSymptoms("No fever, but pus and spreading redness started today."))
        assertTrue(aiRepository.containsConcerningSymptoms("ಜ್ವರವಿಲ್ಲ ಆದರೆ ಕೀವು ಬರುತ್ತಿದೆ."))
        assertTrue(aiRepository.containsConcerningSymptoms("बुखार नहीं है लेकिन मवाद आ रहा है।"))
    }

    @Test
    fun `cross lingual retrieval matches romanized and indic queries to english care steps`() {
        val steps = DemoSeedData.sampleCareSteps()
        val kanglishStepQuery = aiRepository.retrieveRelevantCareContext(
            userQuery = "patti yavaga badalisi",
            careSteps = steps,
            reminders = emptyList(),
            recentJournal = emptyList()
        )
        assertEquals("step_2", kanglishStepQuery.prioritizedSteps.first().id)

        val hindiBathQuery = aiRepository.retrieveRelevantCareContext(
            userQuery = "हाथ धोने और स्नान का नियम",
            careSteps = steps,
            reminders = emptyList(),
            recentJournal = emptyList()
        )
        assertEquals("step_1", hindiBathQuery.prioritizedSteps.first().id)
    }

    @Test
    fun `medication hallucination guard strips unmentioned numeric dosages`() {
        val unmentionedDosage = aiRepository.sanitizeMentionedMedication(
            aiMedication = "Paracetamol 500 mg twice daily",
            rawTranscript = "doctor mentioned paracetamol if wound hurts"
        )
        assertFalse(unmentionedDosage.contains("500"))
        assertTrue(unmentionedDosage.contains("Paracetamol", ignoreCase = true))
        assertTrue(unmentionedDosage.contains("dosage unverified", ignoreCase = true))

        val explicitlyMentioned = aiRepository.sanitizeMentionedMedication(
            aiMedication = "Cefuroxime 500 mg",
            rawTranscript = "doctor said take cefuroxime 500 mg after dinner"
        )
        assertTrue(explicitlyMentioned.contains("Cefuroxime 500 mg"))
    }

    @Test
    fun `phase 13 stress suite reaches 100 percent language id and 0 cleaned wer`() {
        val summary = VoxSpeechAccuracyEvaluator.evaluate(
            cases = VoxSpeechAccuracyEvaluator.phase13StressBenchmarkCases()
        )
        assertEquals(12, summary.totalCases)
        assertEquals(0, summary.failedCases)
        assertTrue(summary.averageCleanedWer < 0.05)
        assertEquals(1.0, summary.languageIdAccuracy, 0.001)
        assertEquals(1.0, summary.medicalTermAccuracy, 0.001)
    }
}
