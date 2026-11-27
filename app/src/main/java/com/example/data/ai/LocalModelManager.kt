package com.example.data.ai

import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

sealed interface LocalModelStatus {
    data object NotDownloaded : LocalModelStatus
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : LocalModelStatus
    data class Ready(val downloadedBytes: Long) : LocalModelStatus
    data class Failed(val reason: LocalModelFailure) : LocalModelStatus
}

enum class LocalModelFailure { INSUFFICIENT_STORAGE, NETWORK, INTEGRITY, STORAGE, INTERRUPTED }

/** Allows the provider to lease the verified file while its scoped LiteRT engine is open. */
interface LocalModelAccess {
    val status: StateFlow<LocalModelStatus>
    suspend fun refreshStatus()
    suspend fun download(consentGranted: Boolean)
    suspend fun deleteModel()
    suspend fun <T> withReadyModel(block: suspend (File) -> T): T
}

fun interface LocalModelDownloader {
    suspend fun download(destination: File, onProgress: (Long) -> Unit)
}

/** Downloads only after an explicit caller consent and verifies the official Hugging Face LFS digest. */
class LocalModelManager internal constructor(
    private val filesDir: File,
    private val downloader: LocalModelDownloader = HuggingFaceQwen35Downloader,
    private val availableStorageBytes: () -> Long = { StatFs(filesDir.absolutePath).availableBytes },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val expectedBytes: Long = MODEL_SIZE_BYTES,
    private val expectedSha256: String = MODEL_SHA256
) : LocalModelAccess {
    private val operationMutex = Mutex()
    private val modelFile: File
        get() = File(File(filesDir, "models"), QWEN35_MODEL_FILE_NAME)
    private val partialFile: File
        get() = File(File(filesDir, "models"), "$QWEN35_MODEL_FILE_NAME.part")

    private val _status = MutableStateFlow<LocalModelStatus>(LocalModelStatus.NotDownloaded)
    override val status: StateFlow<LocalModelStatus> = _status.asStateFlow()

    override suspend fun refreshStatus() = operationMutex.withLock {
        withContext(ioDispatcher) {
            if (!modelFile.exists()) {
                partialFile.delete()
                _status.value = LocalModelStatus.NotDownloaded
            } else if (isVerified(modelFile)) {
                _status.value = LocalModelStatus.Ready(expectedBytes)
            } else {
                modelFile.delete()
                partialFile.delete()
                _status.value = LocalModelStatus.Failed(LocalModelFailure.INTEGRITY)
            }
        }
    }

    override suspend fun download(consentGranted: Boolean) {
        if (!consentGranted || !operationMutex.tryLock()) return
        try {
            withContext(ioDispatcher) {
                if (isVerified(modelFile)) {
                    _status.value = LocalModelStatus.Ready(expectedBytes)
                    return@withContext
                }
                if (modelFile.exists() && !modelFile.delete()) {
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.STORAGE)
                    return@withContext
                }
                partialFile.delete()
                if (!File(filesDir, "models").mkdirs() && !File(filesDir, "models").isDirectory) {
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.STORAGE)
                    return@withContext
                }
                if (availableStorageBytes() < expectedBytes + REQUIRED_FREE_SPACE_BYTES) {
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.INSUFFICIENT_STORAGE)
                    return@withContext
                }

                _status.value = LocalModelStatus.Downloading(0L, expectedBytes)
                try {
                    downloader.download(partialFile) { downloaded ->
                        _status.value = LocalModelStatus.Downloading(downloaded.coerceAtMost(expectedBytes), expectedBytes)
                    }
                    coroutineContext.ensureActive()
                    if (partialFile.length() != expectedBytes || !isVerified(partialFile)) {
                        partialFile.delete()
                        _status.value = LocalModelStatus.Failed(LocalModelFailure.INTEGRITY)
                        return@withContext
                    }
                    if (!partialFile.renameTo(modelFile)) {
                        partialFile.delete()
                        _status.value = LocalModelStatus.Failed(LocalModelFailure.STORAGE)
                        return@withContext
                    }
                    _status.value = LocalModelStatus.Ready(expectedBytes)
                } catch (e: CancellationException) {
                    partialFile.delete()
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.INTERRUPTED)
                    throw e
                } catch (_: IOException) {
                    partialFile.delete()
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.NETWORK)
                } catch (_: Exception) {
                    partialFile.delete()
                    _status.value = LocalModelStatus.Failed(LocalModelFailure.STORAGE)
                }
            }
        } finally {
            operationMutex.unlock()
        }
    }

    override suspend fun deleteModel() = operationMutex.withLock {
        withContext(ioDispatcher) {
            val partialDeleted = !partialFile.exists() || partialFile.delete()
            val modelDeleted = !modelFile.exists() || modelFile.delete()
            _status.value = when {
                !partialDeleted || !modelDeleted -> LocalModelStatus.Failed(LocalModelFailure.STORAGE)
                else -> LocalModelStatus.NotDownloaded
            }
        }
    }

    override suspend fun <T> withReadyModel(block: suspend (File) -> T): T {
        if (_status.value !is LocalModelStatus.Ready) throw LocalModelUnavailableException()
        operationMutex.lock()
        try {
            val verified = try {
                withContext(ioDispatcher) {
                    _status.value is LocalModelStatus.Ready && isVerified(modelFile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (!verified) {
                _status.value = LocalModelStatus.Failed(LocalModelFailure.INTEGRITY)
                throw LocalModelUnavailableException()
            }
            return block(modelFile)
        } finally {
            operationMutex.unlock()
        }
    }

    private suspend fun isVerified(file: File): Boolean = withContext(ioDispatcher) {
        if (!file.isFile || file.length() != expectedBytes) return@withContext false
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }.equals(expectedSha256, ignoreCase = true)
    }

    private companion object {
        const val BUFFER_SIZE = 128 * 1024
        const val REQUIRED_FREE_SPACE_BYTES = 64L * 1024L * 1024L
    }
}

private object HuggingFaceQwen35Downloader : LocalModelDownloader {
    override suspend fun download(destination: File, onProgress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        val connection = (URL(MODEL_DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "VoxCare-Android")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("Model download request failed")
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        total += count
                        onProgress(total)
                    }
                    output.fd.sync()
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

const val MODEL_SIZE_BYTES = 486_539_264L
const val MODEL_SHA256 = "61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35"
const val MODEL_REVISION = "544ffe2ccf654a5e28f60d21f33db5c81899e961"
const val MODEL_DOWNLOAD_URL =
    "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/$MODEL_REVISION/$QWEN35_MODEL_FILE_NAME?download=true"
