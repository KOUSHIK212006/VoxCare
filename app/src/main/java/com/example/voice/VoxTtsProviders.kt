package com.example.voice

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxTtsProviderChoice
import com.example.i18n.VoxLanguage
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TTS_TAG = "VoxTtsProviders"
const val MAX_TTS_TEXT_CHARS = 1500

data class TtsProviderCapability(
    val providerId: String,
    val displayName: String,
    val modelId: String,
    val configured: Boolean,
    val supportsRemoteAuth: Boolean,
    val officialEndpointInfo: String,
    val honestAvailabilityNote: String
)

data class TtsSynthesisAudio(
    val providerId: String,
    val modelId: String,
    val wavBytes: ByteArray,
    val latencyMs: Long,
    val languageCode: String
)

data class TtsComparisonSample(
    val id: String,
    val language: VoxLanguage,
    val label: String,
    val text: String,
    val isCodeMixed: Boolean = false
)

data class TtsComparisonOutcome(
    val sampleId: String,
    val languageCode: String,
    val label: String,
    val providerId: String,
    val isConfigured: Boolean,
    val voicePackStatus: TtsVoiceStatus,
    val remoteStatusMessage: String,
    val measuredLatencyMs: Long?,
    val isSimulated: Boolean = false
)

interface VoxTtsSynthesizerProvider {
    val providerChoice: VoxTtsProviderChoice
    val displayName: String
    val supportsRemoteAuth: Boolean
    val isConfigured: Boolean
    fun capabilityDescriptor(): TtsProviderCapability
}

/**
 * Genuine on-device / Android system [TextToSpeech] synthesizer with explicit voice-pack checks
 * and code-mixed script preparation (preserving Kannada, Hindi, and Indian English clarity).
 */
class AndroidSystemTtsProvider : VoxTtsSynthesizerProvider {
    override val providerChoice: VoxTtsProviderChoice = VoxTtsProviderChoice.ANDROID_TTS
    override val displayName: String = providerChoice.displayName
    override val supportsRemoteAuth: Boolean = false
    override val isConfigured: Boolean = true

    override fun capabilityDescriptor(): TtsProviderCapability = TtsProviderCapability(
        providerId = providerChoice.id,
        displayName = displayName,
        modelId = providerChoice.modelRef,
        configured = true,
        supportsRemoteAuth = false,
        officialEndpointInfo = "android.speech.tts.TextToSpeech",
        honestAvailabilityNote = "Active runtime TTS engine (${VoxLanguage.likelyDeviceAsrLanguageCount}/23 languages typically provide system voice packs; missing packs prompt user and fall back gracefully)."
    )

    fun resolveEffectiveSpeechLanguage(
        text: String,
        requestedLanguage: VoxLanguage,
        availabilityMap: Map<VoxLanguage, TtsVoiceStatus>
    ): Pair<VoxLanguage, Boolean> {
        val status = availabilityMap[requestedLanguage] ?: TtsVoiceStatus.UNINITIALIZED
        if (status == TtsVoiceStatus.READY || status == TtsVoiceStatus.UNINITIALIZED) {
            return requestedLanguage to false
        }
        val detected = VoxLanguageDetector.detect(text, requestedLanguage)
        val detectedStatus = availabilityMap[detected.primaryLanguage]
        if (detectedStatus == TtsVoiceStatus.READY) {
            return detected.primaryLanguage to true
        }
        return VoxLanguage.ENGLISH to true
    }

    fun speakDirect(
        engine: TextToSpeech,
        text: String,
        language: VoxLanguage,
        speed: Float
    ): Int = speakDirectSegmented(engine, text, language, speed).first

    fun speakDirectSegmented(
        engine: TextToSpeech,
        text: String,
        language: VoxLanguage,
        speed: Float
    ): Pair<Int, String?> {
        val prepared = prepareTextForTts(text, language)
        val chunks = segmentForSpeech(prepared).ifEmpty { listOf(prepared.ifBlank { text.trim() }) }
        val langResult = engine.setLanguage(language.locale)
        engine.setSpeechRate(speed.coerceIn(0.75f, 1.25f))
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(VoxLanguage.ENGLISH.locale)
        }
        var lastUtteranceId: String? = null
        chunks.forEachIndexed { index, chunk ->
            val utteranceId = "vox_tts_${UUID.randomUUID()}"
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, queueMode, null, utteranceId)
            lastUtteranceId = utteranceId
        }
        return langResult to lastUtteranceId
    }

    companion object {
        fun prepareTextForTts(text: String, language: VoxLanguage = VoxLanguage.ENGLISH): String {
            var out = text
                .replace("[ESCALATION]", "", ignoreCase = true)
                .replace("**", "")
                .replace("##", "")
                .replace("•", ",")
                .replace("·", ", ")
                .replace("|", ", ")
                .replace(Regex("\\bDr\\.\\s+"), "Doctor ")
                .replace(Regex("\\bSt\\.\\s+"), "Saint ")
                .replace(Regex("\\s+"), " ")
                .trim()

            out = out.replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*°\\s*F\\b", RegexOption.IGNORE_CASE)) { m ->
                "${m.groupValues[1]} degrees Fahrenheit"
            }
            out = out.replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*°\\s*C\\b", RegexOption.IGNORE_CASE)) { m ->
                "${m.groupValues[1]} degrees Celsius"
            }

            if (language == VoxLanguage.ENGLISH) {
                out = out.replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*mg\\b", RegexOption.IGNORE_CASE)) { m ->
                    "${m.groupValues[1]} milligrams"
                }
                out = out.replace(Regex("\\b(\\d+(?:\\.\\d+)?)\\s*ml\\b", RegexOption.IGNORE_CASE)) { m ->
                    "${m.groupValues[1]} milliliters"
                }
            }

            return out.replace(Regex("\\s+,"), ",").replace(Regex(",\\s*,"), ",").trim()
        }

        fun segmentForSpeech(preparedText: String, maxChunkChars: Int = 360): List<String> {
            val clean = preparedText.replace(Regex("\\s+"), " ").trim()
            if (clean.isEmpty()) return emptyList()
            if (clean.length <= maxChunkChars) return listOf(clean)

            val rawSentences = clean.split(Regex("(?<=[.!?।])\\s+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val chunks = mutableListOf<String>()
            val current = StringBuilder()

            fun flushCurrent() {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
            }

            for (sentence in rawSentences) {
                if (sentence.length > maxChunkChars) {
                    flushCurrent()
                    val words = sentence.split(" ")
                    for (word in words) {
                        if (current.length + word.length + 1 > maxChunkChars && current.isNotEmpty()) {
                            flushCurrent()
                        }
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(word)
                    }
                    flushCurrent()
                } else if (current.length + sentence.length + 1 > maxChunkChars && current.isNotEmpty()) {
                    flushCurrent()
                    current.append(sentence)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
            flushCurrent()
            return chunks
        }
    }
}

/**
 * Optional remote TTS provider for Maya 2 Native (`maya-research/maya2-native`) via the
 * authenticated FastAPI `/v1/tts/synthesize` endpoint using a Firebase ID token.
 *
 * Remains disabled until an HTTPS FastAPI URL is configured. Never fabricates audio or scores.
 */
class Maya2RemoteTtsProvider(
    private val appContext: Context,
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
) : VoxTtsSynthesizerProvider {
    override val providerChoice: VoxTtsProviderChoice = VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE
    override val displayName: String = providerChoice.displayName
    override val supportsRemoteAuth: Boolean = true
    override val isConfigured: Boolean
        get() = VoxPreferencesStore.isValidRemoteBackendUrl(baseUrlProvider())

    private var activePlayer: MediaPlayer? = null

    override fun capabilityDescriptor(): TtsProviderCapability = TtsProviderCapability(
        providerId = providerChoice.id,
        displayName = displayName,
        modelId = providerChoice.modelRef,
        configured = isConfigured,
        supportsRemoteAuth = true,
        officialEndpointInfo = if (isConfigured) {
            "${baseUrlProvider().trim().trimEnd('/')}/v1/tts/synthesize (${providerChoice.modelRef})"
        } else {
            "Unconfigured (deploy /backend FastAPI service & set HTTPS URL)"
        },
        honestAvailabilityNote = if (isConfigured) {
            "Configured for optional server TTS (${providerChoice.modelRef}) with Firebase ID token auth & Android TTS fallback."
        } else {
            "Optional & unconfigured: server-hosted ${providerChoice.modelRef} weights, HF_TOKEN, and FastAPI backend are not provisioned in this build. Uses Android System TTS fallback."
        }
    )

    suspend fun synthesizeSpeech(
        text: String,
        language: VoxLanguage,
        speed: Float
    ): Result<TtsSynthesisAudio> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider().trim().trimEnd('/')
        if (!VoxPreferencesStore.isValidRemoteBackendUrl(baseUrl)) {
            return@withContext Result.failure(
                IllegalStateException("Remote Maya 2 TTS backend is not deployed or configured.")
            )
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty() || cleanText.length > MAX_TTS_TEXT_CHARS) {
            return@withContext Result.failure(
                IllegalArgumentException("TTS text must be between 1 and $MAX_TTS_TEXT_CHARS characters.")
            )
        }
        val idToken = idTokenProvider()
        if (idToken.isNullOrBlank()) {
            return@withContext Result.failure(
                SecurityException("Authenticated Firebase ID token is required for remote TTS.")
            )
        }

        val startNs = System.nanoTime()
        try {
            val payload = JSONObject().apply {
                put("text", cleanText)
                put("language_code", language.code)
                put("speed", speed.coerceIn(0.75f, 1.25f).toDouble())
            }.toString()

            val appCheckToken = appCheckTokenProvider()
            val requestBuilder = Request.Builder()
                .url("$baseUrl/v1/tts/synthesize")
                .addHeader("Authorization", "Bearer $idToken")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (!appCheckToken.isNullOrBlank()) {
                requestBuilder.addHeader("X-Firebase-AppCheck", appCheckToken)
            }
            val request = requestBuilder.build()

            httpClient.newCall(request).execute().use { response ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                val bytes = response.body?.bytes() ?: ByteArray(0)
                if (!response.isSuccessful) {
                    Log.w(TTS_TAG, "Remote TTS returned HTTP ${response.code}")
                    return@withContext Result.failure(
                        IllegalStateException("Remote Maya 2 TTS returned HTTP ${response.code}")
                    )
                }
                if (bytes.size < 44) {
                    return@withContext Result.failure(
                        IllegalStateException("Remote Maya 2 TTS returned invalid audio bytes.")
                    )
                }
                Result.success(
                    TtsSynthesisAudio(
                        providerId = providerChoice.id,
                        modelId = providerChoice.modelRef,
                        wavBytes = bytes,
                        latencyMs = latencyMs,
                        languageCode = language.code
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TTS_TAG, "Remote TTS request failed safely (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    fun playWavBytes(
        wavBytes: ByteArray,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: () -> Unit
    ) {
        stopPlayback()
        try {
            val tempFile = File.createTempFile("vox_tts_", ".wav", appContext.cacheDir)
            tempFile.writeBytes(wavBytes)
            val player = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnPreparedListener {
                    onStarted()
                    start()
                }
                setOnCompletionListener {
                    tempFile.delete()
                    stopPlayback()
                    onCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    tempFile.delete()
                    stopPlayback()
                    onError()
                    true
                }
                prepareAsync()
            }
            activePlayer = player
        } catch (_: Exception) {
            stopPlayback()
            onError()
        }
    }

    fun stopPlayback() {
        try {
            activePlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            activePlayer?.release()
        } catch (_: Exception) {
        }
        activePlayer = null
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Honest multilingual TTS readiness and comparison benchmark across Kannada, Hindi,
 * Indian English, Kanglish, and Hinglish. Never fabricates MOS quality scores or audio.
 */
object VoxTtsComparisonEvaluator {
    val standardBenchmarkSamples: List<TtsComparisonSample> = listOf(
        TtsComparisonSample(
            id = "tts_en_in",
            language = VoxLanguage.ENGLISH,
            label = "Indian English",
            text = "Wash your hands for twenty seconds before changing the sterile dressing."
        ),
        TtsComparisonSample(
            id = "tts_kn_in",
            language = VoxLanguage.KANNADA,
            label = "Kannada",
            text = "ಡ್ರೆಸ್ಸಿಂಗ್ ಬದಲಾಯಿಸುವ ಮೊದಲು ಕೈಗಳನ್ನು ಸ್ವಚ್ಛವಾಗಿ ತೊಳೆಯಿರಿ."
        ),
        TtsComparisonSample(
            id = "tts_hi_in",
            language = VoxLanguage.HINDI,
            label = "Hindi",
            text = "पट्टी बदलने से पहले अपने हाथ साबुन से अच्छी तरह धो लें।"
        ),
        TtsComparisonSample(
            id = "tts_kanglish",
            language = VoxLanguage.KANNADA,
            label = "Kanglish (Code-Mixed)",
            text = "Evening sterile dressing dry aagide, mild pain ide.",
            isCodeMixed = true
        ),
        TtsComparisonSample(
            id = "tts_hinglish",
            language = VoxLanguage.HINDI,
            label = "Hinglish (Code-Mixed)",
            text = "Doctor ne bola bandage dry rakhna hai aur fever aaye to call karna hai.",
            isCodeMixed = true
        )
    )

    fun evaluateReadiness(
        androidAvailability: Map<VoxLanguage, TtsVoiceStatus>,
        remoteProvider: Maya2RemoteTtsProvider
    ): List<TtsComparisonOutcome> {
        val remoteDescriptor = remoteProvider.capabilityDescriptor()
        return buildList {
            for (sample in standardBenchmarkSamples) {
                val androidStatus = androidAvailability[sample.language] ?: TtsVoiceStatus.UNINITIALIZED
                add(
                    TtsComparisonOutcome(
                        sampleId = sample.id,
                        languageCode = sample.language.code,
                        label = sample.label,
                        providerId = VoxTtsProviderChoice.ANDROID_TTS.id,
                        isConfigured = true,
                        voicePackStatus = androidStatus,
                        remoteStatusMessage = when (androidStatus) {
                            TtsVoiceStatus.READY -> "On-device system voice pack ready"
                            TtsVoiceStatus.MISSING_VOICE_PACK -> "System voice pack missing; falls back cleanly to English + on-screen script"
                            TtsVoiceStatus.UNINITIALIZED -> "Device TTS engine initializing"
                        },
                        measuredLatencyMs = null,
                        isSimulated = false
                    )
                )
                add(
                    TtsComparisonOutcome(
                        sampleId = sample.id,
                        languageCode = sample.language.code,
                        label = sample.label,
                        providerId = remoteProvider.providerChoice.id,
                        isConfigured = remoteDescriptor.configured,
                        voicePackStatus = TtsVoiceStatus.UNINITIALIZED,
                        remoteStatusMessage = remoteDescriptor.honestAvailabilityNote,
                        measuredLatencyMs = null,
                        isSimulated = false
                    )
                )
            }
        }
    }
}
