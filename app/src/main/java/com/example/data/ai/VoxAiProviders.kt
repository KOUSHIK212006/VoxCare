package com.example.data.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServiceConnectionHandshakeFailedException
import com.google.firebase.ai.type.UnknownException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/** The same already-authorized, already-retrieved evidence is passed to either provider. */
data class VoxAiRequest(
    val prompt: String,
    val eligibleClinicalEvidence: List<ClinicalResponseValidator.Evidence>
)

interface VoxAiProvider {
    suspend fun generateAnswer(request: VoxAiRequest): String
}

enum class ProviderFallbackReason { NETWORK, TIMEOUT, QUOTA }

/** Deliberately contains no provider exception message, which may contain request details. */
class EligibleProviderFailure(val reason: ProviderFallbackReason) : RuntimeException()

class LocalModelUnavailableException : RuntimeException()

const val QWEN35_MODEL_FILE_NAME = "Qwen3.5-0.8B_mixed48_h1024.litertlm"

fun interface LocalLlmInference {
    suspend fun generateAnswer(modelFile: File, request: VoxAiRequest): String
}

/** The bundle supplies its canonical Qwen3.5 chat template; no template override is set here. */
class LiteRtLmInference(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : LocalLlmInference {
    override suspend fun generateAnswer(modelFile: File, request: VoxAiRequest): String =
        withContext(ioDispatcher) {
            val canonicalModel = modelFile.canonicalFile
            val cacheDirectory = File(canonicalModel.parentFile, "litertlm_cache").apply { mkdirs() }
            Engine(
                EngineConfig(
                    modelPath = canonicalModel.absolutePath,
                    backend = Backend.CPU(),
                    maxNumTokens = 2048,
                    cacheDir = cacheDirectory.absolutePath
                )
            ).use { engine ->
                engine.initialize()
                currentCoroutineContext().ensureActive()
                val thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0)
                val conversationConfig = ConversationConfig(
                    samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
                    thinkingConfig = thinkingConfig,
                    maxOutputToken = MAX_RESPONSE_TOKENS
                )
                engine.createConversation(conversationConfig).use { conversation ->
                    val response = StringBuilder()
                    conversation.sendMessageAsync(
                        request.prompt,
                        maxOutputToken = MAX_RESPONSE_TOKENS,
                        thinkingConfig = thinkingConfig
                    ).collect { message ->
                        response.append(message.contents.toString())
                    }
                    currentCoroutineContext().ensureActive()
                    response.toString().trim().takeIf(String::isNotBlank)
                        ?: throw LocalModelUnavailableException()
                }
            }
        }

    private companion object {
        const val MAX_RESPONSE_TOKENS = 650
    }
}

/** Adapter around the existing Firebase AI Logic model; retrieval and validation stay upstream. */
class GeminiProvider(
    private val generateCompleteResponse: suspend (VoxAiRequest) -> String
) : VoxAiProvider {
    override suspend fun generateAnswer(request: VoxAiRequest): String = try {
        generateCompleteResponse(request)
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        throw EligibleProviderFailure(ProviderFallbackReason.TIMEOUT)
    } catch (e: CancellationException) {
        throw e
    } catch (e: RequestTimeoutException) {
        throw EligibleProviderFailure(ProviderFallbackReason.TIMEOUT)
    } catch (e: QuotaExceededException) {
        throw EligibleProviderFailure(ProviderFallbackReason.QUOTA)
    } catch (e: ServiceConnectionHandshakeFailedException) {
        throw EligibleProviderFailure(ProviderFallbackReason.NETWORK)
    } catch (e: IOException) {
        throw EligibleProviderFailure(ProviderFallbackReason.NETWORK)
    } catch (e: UnknownException) {
        if (e.hasTransportIoCause()) {
            throw EligibleProviderFailure(ProviderFallbackReason.NETWORK)
        }
        throw e
    }
}

/** Firebase AI Logic 18.1.0 wraps unrecognized stream failures in UnknownException. */
private fun UnknownException.hasTransportIoCause(): Boolean {
    val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    var current: Throwable? = cause
    repeat(8) {
        val error = current ?: return false
        if (!visited.add(error)) return false
        if (error is IOException) return true
        current = error.cause
    }
    return false
}

/** Loads only the expected model file from an app-private `filesDir`. */
class LocalLlmProvider(
    private val modelAccess: LocalModelAccess?,
    private val inference: LocalLlmInference = LiteRtLmInference(),
    private val generationTimeoutMillis: Long = 60_000L
) : VoxAiProvider {
    override suspend fun generateAnswer(request: VoxAiRequest): String {
        val access = modelAccess ?: throw LocalModelUnavailableException()
        val output = try {
            withTimeoutOrNull(generationTimeoutMillis) {
                access.withReadyModel { modelFile -> inference.generateAnswer(modelFile, request) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw LocalModelUnavailableException()
        } catch (e: LinkageError) {
            // Missing native symbols/unsupported ABIs must leave Gemini and safe fallback usable.
            throw LocalModelUnavailableException()
        } catch (e: OutOfMemoryError) {
            // Release scoped Engine/Conversation resources and fail closed under memory pressure.
            throw LocalModelUnavailableException()
        } ?: throw LocalModelUnavailableException()
        return output.takeIf(String::isNotBlank) ?: throw LocalModelUnavailableException()
    }
}

/** Gemini is primary. Only typed transport/timeout/quota failures can reach the local provider. */
class VoxAiProviderManager(
    private val gemini: VoxAiProvider,
    private val local: VoxAiProvider
) {
    suspend fun generateAnswer(request: VoxAiRequest): String = try {
        gemini.generateAnswer(request)
    } catch (e: EligibleProviderFailure) {
        local.generateAnswer(request)
    }
}
