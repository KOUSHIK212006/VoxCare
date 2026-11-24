package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.local.VoxAsrProviderChoice
import com.example.data.local.VoxPreferencesStore
import com.example.i18n.VoxLanguage
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val ASR_TAG = "VoxAsrProviders"
const val MAX_REMOTE_ASR_BYTES = 5 * 1024 * 1024 // 5 MB strict upload cap
const val MAX_REMOTE_ASR_SECONDS = 180

interface VoxAsrProvider {
    val providerId: String
    val providerName: String
    val isSupported: Boolean
    val isConfigured: Boolean
    fun capabilityDescriptor(): AsrProviderCapability
    fun startListening(language: VoxLanguage, onFinalResult: (String) -> Unit)
    fun pauseListening()
    fun resumeListening(language: VoxLanguage, onFinalResult: (String) -> Unit)
    fun stopListening()
    fun cancelListening()
}

data class AsrAudioTranscription(
    val providerId: String,
    val modelId: String,
    val rawTranscript: String,
    val cleanedTranscript: String,
    val detectedLanguageCode: String,
    val confidenceScore: Float?,
    val latencyMs: Long,
    val isSimulated: Boolean = false
)

interface VoxAudioBatchAsrProvider {
    val providerId: String
    val displayName: String
    val modelId: String
    fun capabilityDescriptor(): AsrProviderCapability
    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        language: VoxLanguage,
        durationSeconds: Int
    ): Result<AsrAudioTranscription>
}

interface LiveRecognitionCallbacks {
    fun onReady()
    fun onRmsChanged(normalizedRms: Float)
    fun onPartial(partialText: String)
    fun onSegmentFinal(
        bestMatch: String,
        nbestAlternatives: List<String>,
        confidenceScore: Float?
    )
    fun onError(errorCode: Int, friendlyMessage: String)
}

/**
 * Genuine on-device / Android system speech recognition provider wrapping [SpeechRecognizer].
 * This is the active runtime ASR engine in VoxCare.
 */
class AndroidSpeechRecognizerAsrProvider(
    context: Context
) : VoxAsrProvider {
    private val appContext = context.applicationContext
    private var speechRecognizer: SpeechRecognizer? = null
    private var callbacks: LiveRecognitionCallbacks? = null
    private var simpleFinalCallback: ((String) -> Unit)? = null

    override val providerId: String = VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER.id
    override val providerName: String = "AndroidSpeechRecognizerAsrProvider"
    override val isSupported: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)
    override val isConfigured: Boolean = true

    override fun capabilityDescriptor(): AsrProviderCapability = AsrProviderCapability(
        providerId = providerId,
        displayName = VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER.displayName,
        configured = isSupported,
        transportType = "On-device Android SpeechRecognizer Intent API",
        officialEndpointInfo = "android.speech.SpeechRecognizer",
        honestAvailabilityNote = if (isSupported) {
            "Active runtime ASR engine (${VoxLanguage.likelyDeviceAsrLanguageCount}/23 VoxCare languages likely have system voice packs; 9 regional languages require typing or optional server ASR)."
        } else {
            "System SpeechRecognizer service unavailable on this device/emulator; text input & AI Q&A remain fully functional."
        }
    )

    fun setLiveCallbacks(listener: LiveRecognitionCallbacks?) {
        callbacks = listener
    }

    fun startSegment(language: VoxLanguage, autoDetectHint: Boolean) {
        if (!isSupported) {
            callbacks?.onError(
                SpeechRecognizer.ERROR_CLIENT,
                "On-device speech recognition is unavailable on this device. You can type your text directly below."
            )
            return
        }
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    callbacks?.onReady()
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    callbacks?.onRmsChanged(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    callbacks?.onRmsChanged(0f)
                }

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO ->
                            "Microphone audio issue. Please check your mic and try again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required to listen."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Speech service connection unavailable. You can type your text below."
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            "I couldn't understand that clearly. Please tap Retry or type below."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Speech recognizer is busy. Wait a moment and tap Retry."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "No speech detected. Speak near the microphone and try again."
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "${language.englishLabel} device speech recognition is not installed on this phone. Switch spoken language or type in ${language.nativeLabel}."
                        else ->
                            "Speech recognition unavailable (code $error). Please try again or type below."
                    }
                    // Privacy: log numeric error code only, NEVER transcript or PHI
                    Log.w(ASR_TAG, "AndroidSpeechRecognizer error code=$error")
                    callbacks?.onError(error, message)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val confidence = scores?.firstOrNull()?.takeIf { it > 0f }
                    val best = matches.firstOrNull()?.trim().orEmpty()
                    if (callbacks != null) {
                        callbacks?.onSegmentFinal(best, matches, confidence)
                    } else if (best.isNotEmpty()) {
                        val cb = simpleFinalCallback
                        simpleFinalCallback = null
                        cb?.invoke(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotBlank()) {
                        callbacks?.onPartial(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val effectiveLocaleTag = if (language.likelyDeviceSpeechSupported) {
                language.bcp47Tag
            } else {
                VoxLanguage.ENGLISH.bcp47Tag
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, effectiveLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, effectiveLocaleTag)
                if (autoDetectHint) {
                    putExtra(
                        "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES",
                        arrayOf("en-IN", "hi-IN", "kn-IN", language.bcp47Tag)
                    )
                }
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2600L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(ASR_TAG, "Failed to start Android SpeechRecognizer", e)
            callbacks?.onError(
                SpeechRecognizer.ERROR_CLIENT,
                "Speech recognition could not start on this device. Please type below."
            )
        }
    }

    override fun startListening(language: VoxLanguage, onFinalResult: (String) -> Unit) {
        simpleFinalCallback = onFinalResult
        startSegment(language, autoDetectHint = true)
    }

    override fun pauseListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    override fun resumeListening(language: VoxLanguage, onFinalResult: (String) -> Unit) {
        simpleFinalCallback = onFinalResult
        startSegment(language, autoDetectHint = true)
    }

    override fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    override fun cancelListening() {
        simpleFinalCallback = null
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {
        }
        callbacks = null
        simpleFinalCallback = null
    }
}

/**
 * Optional HTTP client for the VoxCare Python FastAPI ASR backend hosting
 * AI4Bharat IndicConformer or Bodhan AI Indic-Transcribe-Core.
 *
 * Remains disabled ([isConfigured] == false) until an HTTPS backend URL is deployed
 * and configured. Never simulates inference or returns hardcoded transcripts.
 */
class RemoteFastApiAsrProvider(
    private val choice: VoxAsrProviderChoice,
    private val baseUrlProvider: () -> String,
    private val idTokenProvider: suspend () -> String? = {
        try {
            FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
    },
    private val appCheckTokenProvider: suspend () -> String? = {
        try {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        } catch (_: Exception) {
            null
        }
    },
    private val httpClient: OkHttpClient = defaultHttpClient()
) : VoxAudioBatchAsrProvider {

    override val providerId: String = choice.id
    override val displayName: String = choice.displayName
    override val modelId: String = choice.modelRef

    val isConfigured: Boolean
        get() = VoxPreferencesStore.isValidRemoteBackendUrl(baseUrlProvider())

    override fun capabilityDescriptor(): AsrProviderCapability = AsrProviderCapability(
        providerId = providerId,
        displayName = displayName,
        configured = isConfigured,
        transportType = "Optional HTTPS FastAPI multipart upload + Firebase ID token Bearer auth",
        officialEndpointInfo = if (isConfigured) {
            "${baseUrlProvider().trimEnd('/')}/v1/asr/transcribe ($modelId)"
        } else {
            "Unconfigured (deploy /backend FastAPI service & set HTTPS URL)"
        },
        honestAvailabilityNote = if (isConfigured) {
            "Configured for optional server ASR ($modelId) with on-device SpeechRecognizer fallback."
        } else {
            "Optional & unconfigured: server-hosted $modelId weights, HF credentials, and FastAPI deployment are not provisioned in this build. Uses on-device Android SpeechRecognizer fallback."
        }
    )

    override suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        language: VoxLanguage,
        durationSeconds: Int
    ): Result<AsrAudioTranscription> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider().trim().trimEnd('/')
        if (!VoxPreferencesStore.isValidRemoteBackendUrl(baseUrl)) {
            return@withContext Result.failure(
                IllegalStateException("Remote ASR backend for $modelId is not deployed or configured.")
            )
        }
        if (audioBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Audio payload is empty."))
        }
        if (audioBytes.size > MAX_REMOTE_ASR_BYTES) {
            return@withContext Result.failure(
                IllegalArgumentException("Audio upload exceeds $MAX_REMOTE_ASR_BYTES bytes limit.")
            )
        }
        if (durationSeconds !in 1..MAX_REMOTE_ASR_SECONDS) {
            return@withContext Result.failure(
                IllegalArgumentException("Audio duration must be between 1 and $MAX_REMOTE_ASR_SECONDS seconds.")
            )
        }
        val normalizedMime = mimeType.lowercase().trim()
        if (normalizedMime !in ALLOWED_AUDIO_MIME_TYPES) {
            return@withContext Result.failure(
                IllegalArgumentException("Unsupported audio format: $mimeType")
            )
        }

        val idToken = idTokenProvider()
        if (idToken.isNullOrBlank()) {
            return@withContext Result.failure(
                SecurityException("Authenticated Firebase ID token is required for remote ASR.")
            )
        }

        val startNs = System.nanoTime()
        try {
            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("provider_id", providerId)
                .addFormDataPart("model_id", modelId)
                .addFormDataPart("language_code", language.code)
                .addFormDataPart("duration_seconds", durationSeconds.toString())
                .addFormDataPart(
                    "audio",
                    "recording.wav",
                    audioBytes.toRequestBody(normalizedMime.toMediaType())
                )
                .build()

            val appCheckToken = appCheckTokenProvider()
            val requestBuilder = Request.Builder()
                .url("$baseUrl/v1/asr/transcribe")
                .addHeader("Authorization", "Bearer $idToken")
                .post(multipartBody)
            if (!appCheckToken.isNullOrBlank()) {
                requestBuilder.addHeader("X-Firebase-AppCheck", appCheckToken)
            }
            val request = requestBuilder.build()

            httpClient.newCall(request).execute().use { response ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                val responseStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(ASR_TAG, "Remote ASR HTTP ${response.code} for provider=$providerId")
                    return@withContext Result.failure(
                        IllegalStateException("Remote ASR returned HTTP ${response.code}")
                    )
                }
                val json = JSONObject(responseStr)
                val raw = json.optString("transcript", "").trim()
                if (raw.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException("Remote ASR returned empty transcript.")
                    )
                }
                val post = VoxSpeechPostProcessor.process(
                    rawTranscript = raw,
                    confidenceScore = json.optDouble("confidence", Double.NaN)
                        .takeIf { !it.isNaN() }?.toFloat()
                )
                Result.success(
                    AsrAudioTranscription(
                        providerId = providerId,
                        modelId = json.optString("model_id", modelId),
                        rawTranscript = raw,
                        cleanedTranscript = post.cleanedTranscript,
                        detectedLanguageCode = json.optString("language_code", language.code),
                        confidenceScore = json.optDouble("confidence", Double.NaN)
                            .takeIf { !it.isNaN() }?.toFloat(),
                        latencyMs = latencyMs,
                        isSimulated = false
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(ASR_TAG, "Remote ASR request failed safely (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    companion object {
        val ALLOWED_AUDIO_MIME_TYPES = setOf("audio/wav", "audio/x-wav", "audio/pcm", "audio/mp4", "audio/m4a")

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Capability descriptor and non-configured provider slot for official Wispr Flow integration.
 * Follows the strict rule: never reverse-engineer private consumer endpoints; requires official
 * Enterprise/Partner credentials on platform.wisprflow.ai before activation.
 */
object WisprFlowPartnerAsrProvider : VoxAudioBatchAsrProvider {
    override val providerId: String = VoxAsrProviderChoice.WISPR_FLOW_PARTNER.id
    override val displayName: String = WisprFlowIntegrationStatus.providerCapability.displayName
    override val modelId: String = "wispr-flow-voice-interface-api"

    override fun capabilityDescriptor(): AsrProviderCapability =
        WisprFlowIntegrationStatus.providerCapability

    override suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        language: VoxLanguage,
        durationSeconds: Int
    ): Result<AsrAudioTranscription> = Result.failure(
        UnsupportedOperationException(
            "Wispr Flow Voice Interface API requires official partner/enterprise provisioning via platform.wisprflow.ai; private endpoints are not used."
        )
    )
}
