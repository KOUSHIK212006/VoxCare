package com.example

import com.example.data.ai.LocalModelDownloader
import com.example.data.ai.LocalModelFailure
import com.example.data.ai.LocalLlmInference
import com.example.data.ai.LocalLlmProvider
import com.example.data.ai.LocalModelManager
import com.example.data.ai.LocalModelStatus
import com.example.data.ai.LocalModelUnavailableException
import com.example.data.ai.VoxAiRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest

class LocalModelManagerTest {
    private val roots = mutableListOf<File>()

    @After
    fun cleanup() {
        roots.forEach(File::deleteRecursively)
    }

    private fun manager(
        payload: ByteArray,
        downloader: LocalModelDownloader,
        availableBytes: Long = 80L * 1024L * 1024L
    ): LocalModelManager {
        val root = Files.createTempDirectory("vox-local-model-lifecycle").toFile()
        roots += root
        return LocalModelManager(
            filesDir = root,
            downloader = downloader,
            availableStorageBytes = { availableBytes },
            expectedBytes = payload.size.toLong(),
            expectedSha256 = payload.sha256()
        )
    }

    @Test
    fun `download requires explicit consent`() = runBlocking {
        var transfers = 0
        val bytes = "model".toByteArray()
        val manager = manager(bytes, LocalModelDownloader { _, _ -> transfers++ })

        manager.download(consentGranted = false)

        assertEquals(0, transfers)
        assertEquals(LocalModelStatus.NotDownloaded, manager.status.value)
    }

    @Test
    fun `progress is published and status becomes ready only after verified bytes`() = runBlocking {
        val bytes = "verified model test bytes".toByteArray()
        lateinit var manager: LocalModelManager
        val observedProgress = mutableListOf<Long>()
        val transfer = LocalModelDownloader { destination, progress ->
            File(destination.parentFile, destination.name).writeBytes(bytes.copyOfRange(0, 8))
            progress(8)
            observedProgress += (manager.status.value as LocalModelStatus.Downloading).downloadedBytes
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
            observedProgress += (manager.status.value as LocalModelStatus.Downloading).downloadedBytes
        }
        manager = manager(bytes, transfer)

        manager.download(consentGranted = true)

        assertEquals(listOf(8L, bytes.size.toLong()), observedProgress)
        assertEquals(LocalModelStatus.Ready(bytes.size.toLong()), manager.status.value)
        manager.withReadyModel { assertEquals(bytes.size.toLong(), it.length()) }
    }

    @Test
    fun `interruption removes partial file and a later explicit retry succeeds`() = runBlocking {
        val bytes = "download retry payload".toByteArray()
        var attempts = 0
        val manager = manager(bytes, LocalModelDownloader { destination, progress ->
            attempts++
            if (attempts == 1) {
                destination.writeBytes(bytes.copyOfRange(0, 4))
                progress(4)
                throw IOException("connection lost")
            }
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
        })

        manager.download(consentGranted = true)
        assertEquals(LocalModelStatus.Failed(LocalModelFailure.NETWORK), manager.status.value)
        assertFalse(File(File(roots.last(), "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm.part").exists())

        manager.download(consentGranted = true)

        assertEquals(2, attempts)
        assertEquals(LocalModelStatus.Ready(bytes.size.toLong()), manager.status.value)
    }

    @Test
    fun `cancelled download removes partial file and records interruption`() = runBlocking {
        val bytes = "cancel me".toByteArray()
        val started = CompletableDeferred<Unit>()
        val manager = manager(bytes, LocalModelDownloader { destination, progress ->
            destination.writeBytes(bytes.copyOfRange(0, 2))
            progress(2)
            started.complete(Unit)
            awaitCancellation()
        })
        val download = async { manager.download(consentGranted = true) }
        withTimeout(2_000) { started.await() }
        download.cancelAndJoin()

        assertEquals(LocalModelStatus.Failed(LocalModelFailure.INTERRUPTED), manager.status.value)
        assertFalse(File(File(roots.last(), "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm.part").exists())
    }

    @Test
    fun `checksum mismatch deletes corrupt payload and never becomes ready`() = runBlocking {
        val expected = "right bytes".toByteArray()
        val wrong = "wrong bytes".toByteArray()
        val manager = manager(expected, LocalModelDownloader { destination, progress ->
            destination.writeBytes(wrong)
            progress(wrong.size.toLong())
        })

        manager.download(consentGranted = true)

        assertEquals(LocalModelStatus.Failed(LocalModelFailure.INTEGRITY), manager.status.value)
        assertFalse(File(File(roots.last(), "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm").exists())
        assertFalse(File(File(roots.last(), "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm.part").exists())
    }

    @Test
    fun `insufficient storage fails before opening the transfer`() = runBlocking {
        var transfers = 0
        val bytes = "model".toByteArray()
        val manager = manager(bytes, LocalModelDownloader { _, _ -> transfers++ }, availableBytes = 1L)

        manager.download(consentGranted = true)

        assertEquals(0, transfers)
        assertEquals(LocalModelStatus.Failed(LocalModelFailure.INSUFFICIENT_STORAGE), manager.status.value)
    }

    @Test
    fun `duplicate download calls do not create duplicate transfers`() = runBlocking {
        val bytes = "single transfer".toByteArray()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var transfers = 0
        val manager = manager(bytes, LocalModelDownloader { destination, progress ->
            transfers++
            entered.complete(Unit)
            release.await()
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
        })

        val first = async { manager.download(consentGranted = true) }
        withTimeout(2_000) { entered.await() }
        manager.download(consentGranted = true)
        release.complete(Unit)
        first.await()

        assertEquals(1, transfers)
        assertEquals(LocalModelStatus.Ready(bytes.size.toLong()), manager.status.value)
    }

    @Test
    fun `delete waits for active model lease then removes the verified file`() = runBlocking {
        val bytes = "leased model".toByteArray()
        val manager = manager(bytes, LocalModelDownloader { destination, progress ->
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
        })
        manager.download(consentGranted = true)
        val leaseStarted = CompletableDeferred<Unit>()
        val releaseLease = CompletableDeferred<Unit>()
        val lease = async {
            manager.withReadyModel { file ->
                leaseStarted.complete(Unit)
                releaseLease.await()
                assertTrue(file.exists())
            }
        }
        withTimeout(2_000) { leaseStarted.await() }
        val deletion = async { manager.deleteModel() }
        yield()
        assertFalse(deletion.isCompleted)
        releaseLease.complete(Unit)
        lease.await()
        deletion.await()

        assertEquals(LocalModelStatus.NotDownloaded, manager.status.value)
        try {
            manager.withReadyModel { throw AssertionError("Deleted model must not be leaseable") }
            throw AssertionError("Expected deleted model to be unavailable")
        } catch (_: LocalModelUnavailableException) {
            assertTrue(true)
        }
    }

    @Test
    fun `local provider remains unavailable until a verified model is ready`() = runBlocking {
        val bytes = "verified provider fixture".toByteArray()
        var transfers = 0
        var inferenceCalls = 0
        val lifecycle = manager(bytes, LocalModelDownloader { destination, progress ->
            transfers++
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
        })
        val provider = LocalLlmProvider(lifecycle, LocalLlmInference { _, _ ->
            inferenceCalls++
            "complete local response"
        })
        val request = VoxAiRequest("approved prompt", emptyList())

        try {
            provider.generateAnswer(request)
            throw AssertionError("Expected local provider to be unavailable before verification")
        } catch (_: LocalModelUnavailableException) {
            assertEquals(0, inferenceCalls)
        }
        assertEquals(0, transfers)

        lifecycle.download(consentGranted = true)

        assertEquals("complete local response", provider.generateAnswer(request))
        assertEquals(1, transfers)
        assertEquals(1, inferenceCalls)
    }

    @Test
    fun `same size model tampering after readiness fails integrity before inference`() = runBlocking {
        val bytes = "verified payload".toByteArray()
        var inferenceCalls = 0
        val lifecycle = manager(bytes, LocalModelDownloader { destination, progress ->
            destination.writeBytes(bytes)
            progress(bytes.size.toLong())
        })
        lifecycle.download(consentGranted = true)
        val model = File(File(roots.last(), "models"), "Qwen3.5-0.8B_mixed48_h1024.litertlm")
        model.writeBytes("tampered payload".toByteArray())
        val provider = LocalLlmProvider(lifecycle, LocalLlmInference { _, _ ->
            inferenceCalls++
            "unexpected"
        })

        try {
            provider.generateAnswer(VoxAiRequest("approved prompt", emptyList()))
            throw AssertionError("Corrupted model must not be loaded")
        } catch (_: LocalModelUnavailableException) {
            assertEquals(0, inferenceCalls)
            assertEquals(LocalModelStatus.Failed(LocalModelFailure.INTEGRITY), lifecycle.status.value)
        }
    }
}

private fun ByteArray.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(this)
    .joinToString("") { "%02x".format(it) }
