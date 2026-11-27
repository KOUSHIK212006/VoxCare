package com.example

import com.example.data.ai.ClinicalResponseValidator
import com.example.data.ai.EligibleProviderFailure
import com.example.data.ai.GeminiProvider
import com.example.data.ai.LocalLlmProvider
import com.example.data.ai.LocalLlmInference
import com.example.data.ai.LocalModelAccess
import com.example.data.ai.LocalModelUnavailableException
import com.example.data.ai.LocalModelStatus
import com.example.data.ai.ProviderFallbackReason
import com.example.data.ai.VoxAiProvider
import com.example.data.ai.VoxAiProviderManager
import com.example.data.ai.VoxAiRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.nio.file.Files
import com.google.firebase.ai.type.PermissionMissingException
import com.google.firebase.ai.type.UnknownException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoxAiProviderManagerTest {
    private val evidence = ClinicalResponseValidator.Evidence("step:1", "Keep the dressing dry.")
    private val request = VoxAiRequest("approved prompt", listOf(evidence))
    private val temporaryModelDirectories = mutableListOf<File>()

    private fun firebaseUnknownException(cause: Throwable): UnknownException {
        val constructor = UnknownException::class.java.getDeclaredConstructor(String::class.java, Throwable::class.java)
        constructor.isAccessible = true
        return constructor.newInstance("Something unexpected happened.", cause)
    }

    private fun localProvider(generate: suspend (VoxAiRequest) -> String): LocalLlmProvider {
        val root = Files.createTempDirectory("vox-local-model-test").toFile()
        temporaryModelDirectories += root
        File(root, "models").apply { mkdirs() }
        File(File(root, "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm").writeBytes(byteArrayOf(1))
        val modelFile = File(File(root, "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm")
        val access = object : LocalModelAccess {
            override val status = MutableStateFlow<LocalModelStatus>(LocalModelStatus.Ready(modelFile.length()))
            override suspend fun refreshStatus() = Unit
            override suspend fun download(consentGranted: Boolean) = Unit
            override suspend fun deleteModel() = Unit
            override suspend fun <T> withReadyModel(block: suspend (File) -> T): T = block(modelFile)
        }
        return LocalLlmProvider(access, LocalLlmInference { _, localRequest -> generate(localRequest) })
    }

    @org.junit.After
    fun removeTemporaryModels() {
        temporaryModelDirectories.forEach(File::deleteRecursively)
    }

    @Test
    fun `Gemini success stays primary and does not invoke local provider`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = GeminiProvider { "complete Gemini answer" },
            local = localProvider { localCalls++; "local answer" }
        )
        assertEquals("complete Gemini answer", manager.generateAnswer(request))
        assertEquals(0, localCalls)
    }

    @Test
    fun `eligible Gemini failure sends the identical request to local provider`() = runBlocking {
        var localRequest: VoxAiRequest? = null
        val manager = VoxAiProviderManager(
            gemini = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest): String {
                    throw EligibleProviderFailure(ProviderFallbackReason.NETWORK)
                }
            },
            local = localProvider { localRequest = it; "local complete answer" }
        )
        assertEquals("local complete answer", manager.generateAnswer(request))
        assertEquals(request, localRequest)
        assertEquals(request.eligibleClinicalEvidence, localRequest?.eligibleClinicalEvidence)
    }

    @Test
    fun `missing local model returns unavailable state`() = runBlocking {
        val manager = VoxAiProviderManager(
            gemini = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest) =
                    throw EligibleProviderFailure(ProviderFallbackReason.QUOTA)
            },
            local = LocalLlmProvider(modelAccess = null)
        )
        try {
            manager.generateAnswer(request)
            throw AssertionError("Expected model unavailable")
        } catch (_: LocalModelUnavailableException) {
            assertTrue(true)
        }
    }

    @Test
    fun `unsafe Gemini response is rejected without asking local to guess`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = GeminiProvider { "Take 500 mg twice daily." },
            local = localProvider { localCalls++; "guessed answer" }
        )
        val complete = manager.generateAnswer(request)
        val validation = ClinicalResponseValidator.validate(complete, request.eligibleClinicalEvidence)
        assertNull(validation)
        assertEquals(0, localCalls)
    }

    @Test
    fun `permanent or unknown Gemini failures do not trigger local fallback`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest) = error("invalid credentials")
            },
            local = localProvider { localCalls++; "local answer" }
        )
        try {
            manager.generateAnswer(request)
        } catch (_: IllegalStateException) {
            assertFalse(localCalls > 0)
        }
        assertEquals(0, localCalls)
    }

    @Test
    fun `caller cancellation is preserved and never treated as a fallback condition`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest): String =
                    throw CancellationException("cancel")
            },
            local = localProvider { localCalls++; "local answer" }
        )
        try {
            manager.generateAnswer(request)
        } catch (_: CancellationException) {
            assertEquals(0, localCalls)
            return@runBlocking
        }
        throw AssertionError("Expected cancellation")
    }

    @Test
    fun `caller timeout cancellation does not trigger local fallback`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = GeminiProvider { awaitCancellation() },
            local = localProvider { localCalls++; "local answer" }
        )
        try {
            withTimeout(50L) { manager.generateAnswer(request) }
            throw AssertionError("Expected caller timeout cancellation")
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            assertEquals(0, localCalls)
        }
    }

    @Test
    fun `Gemini request timeout is eligible for local fallback`() = runBlocking {
        val manager = VoxAiProviderManager(
            gemini = GeminiProvider {
                withTimeout(10L) {
                    kotlinx.coroutines.delay(1_000L)
                    "unreachable"
                }
            },
            local = localProvider { "local answer" }
        )
        assertEquals("local answer", manager.generateAnswer(request))
    }

    @Test
    fun `Firebase wrapped transport IOException is eligible for local fallback`() = runBlocking {
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = GeminiProvider { throw firebaseUnknownException(IOException("connection reset")) },
            local = localProvider { localCalls++; "local answer" }
        )
        assertEquals("local answer", manager.generateAnswer(request))
        assertEquals(1, localCalls)
    }

    @Test
    fun `Firebase wrapped permanent and permission failures never fall back`() = runBlocking {
        var localCalls = 0
        val local = localProvider { localCalls++; "must not run" }
        listOf<Throwable>(
            firebaseUnknownException(IllegalStateException("configuration")),
            PermissionMissingException("permission denied")
        ).forEach { failure ->
            val manager = VoxAiProviderManager(
                gemini = GeminiProvider { throw failure },
                local = local
            )
            try {
                manager.generateAnswer(request)
                throw AssertionError("Expected permanent Gemini failure")
            } catch (actual: Throwable) {
                assertEquals(failure, actual)
            }
        }
        assertEquals(0, localCalls)
    }

    @Test
    fun `existing app-private model path is loaded and successful output returned`() = runBlocking {
        val provider = localProvider { localRequest ->
            assertEquals(request, localRequest)
            "{\"answer\":\"Keep the dressing dry.\",\"evidence\":[{\"source_id\":\"step:1\",\"quote\":\"Keep the dressing dry.\"}]}"
        }
        val output = provider.generateAnswer(request)
        assertEquals(evidence.text, ClinicalResponseValidator.validate(output, request.eligibleClinicalEvidence)?.text)
    }

    @Test
    fun `initialization error is reported as local unavailable`() = runBlocking {
        val provider = localProvider { throw IllegalStateException("native model initialization failed") }
        try {
            provider.generateAnswer(request)
            throw AssertionError("Expected model unavailable")
        } catch (_: LocalModelUnavailableException) {
            assertTrue(true)
        }
    }

    @Test
    fun `unsupported native ABI and memory allocation failures report local unavailable`() = runBlocking {
        listOf<Throwable>(UnsatisfiedLinkError("unsupported ABI"), OutOfMemoryError("model allocation failed")).forEach { failure ->
            val provider = localProvider { throw failure }
            try {
                provider.generateAnswer(request)
                throw AssertionError("Expected local inference to be unavailable")
            } catch (_: LocalModelUnavailableException) {
                assertTrue(true)
            }
        }
    }

    @Test
    fun `inference cancellation propagates without being converted to unavailable`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val provider = localProvider {
            started.complete(Unit)
            awaitCancellation()
        }
        val job = async { provider.generateAnswer(request) }
        withTimeout(2_000L) { started.await() }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
