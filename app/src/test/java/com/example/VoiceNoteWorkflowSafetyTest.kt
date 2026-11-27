package com.example

import com.example.data.ai.VoxAiRepository
import com.example.i18n.VoxLanguage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceNoteWorkflowSafetyTest {
    private suspend fun process(repo: VoxAiRepository, transcript: String = "My dressing is dry and pain is mild.") = repo.processVoiceNoteTranscript(
        rawTranscript = transcript,
        spokenLanguageHint = VoxLanguage.ENGLISH,
        targetPreferredLanguage = VoxLanguage.ENGLISH,
        autoDetectLanguage = false,
        autoTranslate = true
    )

    @Test
    fun `malformed Gemini JSON falls back to transcript-derived draft`() = runBlocking {
        val draft = process(VoxAiRepository(voiceNoteGenerator = { "not json" }))
        assertTrue(draft.usedOfflineFallback)
        assertEquals("My dressing is dry and pain is mild.", draft.originalTranscript)
        assertTrue(draft.statusMessage.orEmpty().contains("unavailable"))
    }

    @Test
    fun `voice note timeout uses deterministic transcript fallback`() = runBlocking {
        val repo = VoxAiRepository(
            voiceNoteGenerator = { delay(100); "{}" },
            voiceNoteTimeoutMillis = 10
        )
        val draft = process(repo)
        assertTrue(draft.usedOfflineFallback)
        assertEquals("My dressing is dry and pain is mild.", draft.originalTranscript)
        assertTrue(draft.statusMessage.orEmpty().contains("timed out"))
    }

    @Test
    fun `explicit coroutine cancellation propagates instead of being converted to fallback`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val repo = VoxAiRepository(voiceNoteGenerator = {
            started.complete(Unit)
            awaitCancellation()
        })
        var cancelled = false
        val job = launch {
            try {
                process(repo)
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        started.await()
        job.cancelAndJoin()
        assertTrue(cancelled)
    }

    @Test
    fun `well formed voice note remains a separate structured workflow`() = runBlocking {
        val response = """{"detectedLanguageCode":"en","translatedTranscript":"My dressing is dry and pain is mild.","summary":"Patient reported a dry dressing and mild pain.","patientObservation":"Dry dressing.","painOrDiscomfort":"Mild pain.","mentionedMedication":"Imaginary Drug","concerningFlag":false}"""
        val draft = process(VoxAiRepository(voiceNoteGenerator = { response }))
        assertFalse(draft.usedOfflineFallback)
        assertEquals("My dressing is dry and pain is mild.", draft.originalTranscript)
        assertEquals("My dressing is dry and pain is mild.", draft.translatedTranscript)
        assertEquals("", draft.mentionedMedication)
        assertFalse(draft.concerningFlag)
    }

    @Test
    fun `medication explicitly present in transcript is retained`() = runBlocking {
        val transcript = "I took Paracetamol 500 mg after dinner."
        val response = """{"detectedLanguageCode":"en","translatedTranscript":"$transcript","summary":"Patient took Paracetamol 500 mg after dinner.","patientObservation":"","painOrDiscomfort":"","mentionedMedication":"Paracetamol 500 mg after dinner","concerningFlag":false}"""
        val draft = process(VoxAiRepository(voiceNoteGenerator = { response }), transcript)
        assertFalse(draft.usedOfflineFallback)
        assertEquals(transcript, draft.originalTranscript)
        assertEquals("Paracetamol 500 mg after dinner", draft.mentionedMedication)
    }
}
