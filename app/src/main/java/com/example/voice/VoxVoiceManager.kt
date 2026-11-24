package com.example.voice

import android.content.Context
import android.content.Intent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.local.VoxAsrProviderChoice
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxTtsProviderChoice
import com.example.data.local.VoxVoiceEngineMode
import com.example.i18n.VoxLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "VoxVoiceManager"
const val MAX_NOTE_RECORDING_SECONDS = 180

enum class VoiceEngineState {
    IDLE,
    LISTENING,
    PAUSED,
    PROCESSING,
    SPEAKING
}

enum class TtsVoiceStatus {
    UNINITIALIZED,
    READY,
    MISSING_VOICE_PACK
}

enum class RemoteVoiceHealthState {
    UNCONFIGURED,
    INVALID_URL,
    UNVERIFIED,
    PROBING,
    READY,
    DEGRADED_MODELS_MISSING,
    AUTH_FAILED,
    UNREACHABLE
}

data class RemoteVoiceHealthStatus(
    val state: RemoteVoiceHealthState = RemoteVoiceHealthState.UNCONFIGURED,
    val asrReady: Boolean = false,
    val ttsReady: Boolean = false,
    val statusLabel: String = "Not deployed",
    val detailMessage: String = "Using on-device Android speech engines."
)

data class AsrProviderCapability(
    val providerId: String,
    val displayName: String,
    val configured: Boolean,
    val transportType: String,
    val officialEndpointInfo: String,
    val honestAvailabilityNote: String
)

object WisprFlowIntegrationStatus {
    val providerCapability = AsrProviderCapability(
        providerId = VoxAsrProviderChoice.WISPR_FLOW_PARTNER.id,
        displayName = "Wispr Flow Voice Interface API",
        configured = false,
        transportType = "Cloud WebSocket (/ws) / REST (/api) — 16kHz WAV Base64",
        officialEndpointInfo = "platform.wisprflow.ai (Enterprise/Partner gated; consumer Android app is Flow Bubble overlay, not an embeddable 3P SDK)",
        honestAvailabilityNote = "Unprovisioned: official partner/enterprise credentials are required for Wispr Flow Voice Interface API. VoxCare uses Android SpeechRecognizer + local post-processing and never calls undocumented endpoints."
    )
}

data class SpeechRecognitionCapture(
    val rawTranscript: String,
    val cleanedTranscript: String,
    val uncertainTerms: List<UncertainTermHighlight> = emptyList(),
    val confidenceScore: Float? = null,
    val durationSeconds: Int = 0
)

data class SpeechBackendMetadata(
    val activeAsrEngine: String = "AndroidSpeechRecognizerAsrProvider + VoxSpeechPostProcessor",
    val activeTtsEngine: String = "Android TextToSpeech (On-Device / System Voice Packs)",
    val enhancedBackendConfigured: Boolean = false,
    val wisprFlowStatus: AsrProviderCapability = WisprFlowIntegrationStatus.providerCapability,
    val evaluatedServerCandidates: List<String> = listOf(
        "AndroidSpeechRecognizerAsrProvider (Active on-device / system ASR)",
        "Wispr Flow Voice Interface API (platform.wisprflow.ai - partner-gated cloud API, not provisioned)",
        "ai4bharat/indic-conformer-600m-multilingual (ASR - optional FastAPI backend, disabled until deployed)",
        "spark-ux/indic-transcribe-core (ASR - optional FastAPI backend, disabled until deployed)",
        "maya-research/maya2-native (TTS - optional FastAPI backend, disabled until deployed)"
    )
)

interface VoxTtsProvider {
    val providerId: String
    val providerName: String
    val isConfigured: Boolean
    fun speak(text: String, language: VoxLanguage, gentlePace: Boolean)
    fun speak(text: String, language: VoxLanguage, speed: Float)
    fun stopSpeaking()
}

class VoxVoiceManager(
    context: Context,
    private val probeHttpClient: OkHttpClient = defaultReadinessHttpClient()
) : VoxAsrProvider, VoxTtsProvider {
    private val appContext = context.applicationContext
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var remoteVoiceBaseUrl: String = ""
    private var selectedAsrChoice: VoxAsrProviderChoice = VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER
    private var selectedTtsChoice: VoxTtsProviderChoice = VoxTtsProviderChoice.ANDROID_TTS

    val androidAsrProvider = AndroidSpeechRecognizerAsrProvider(appContext)
    val androidSystemTtsProvider = AndroidSystemTtsProvider()
    val maya2RemoteTtsProvider = Maya2RemoteTtsProvider(
        appContext = appContext,
        baseUrlProvider = { remoteVoiceBaseUrl }
    )
    val indicConformerRemoteProvider = RemoteFastApiAsrProvider(
        choice = VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE,
        baseUrlProvider = { remoteVoiceBaseUrl }
    )
    val indicTranscribeCoreRemoteProvider = RemoteFastApiAsrProvider(
        choice = VoxAsrProviderChoice.INDIC_TRANSCRIBE_CORE_REMOTE,
        baseUrlProvider = { remoteVoiceBaseUrl }
    )

    private val _remoteVoiceHealth = MutableStateFlow(RemoteVoiceHealthStatus())
    val remoteVoiceHealth: StateFlow<RemoteVoiceHealthStatus> = _remoteVoiceHealth.asStateFlow()

    val backendMetadata: SpeechBackendMetadata
        get() = SpeechBackendMetadata(
            activeAsrEngine = activeAsrRuntimeLabel(),
            activeTtsEngine = activeTtsRuntimeLabel(),
            enhancedBackendConfigured = isRemoteAsrRuntimeVerified() || isRemoteTtsRuntimeVerified()
        )

    private val _engineState = MutableStateFlow(VoiceEngineState.IDLE)
    val engineState: StateFlow<VoiceEngineState> = _engineState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _accumulatedRawTranscript = MutableStateFlow("")
    val accumulatedRawTranscript: StateFlow<String> = _accumulatedRawTranscript.asStateFlow()

    private val _recordingDurationSeconds = MutableStateFlow(0)
    val recordingDurationSeconds: StateFlow<Int> = _recordingDurationSeconds.asStateFlow()

    private val _lastUncertainTerms = MutableStateFlow<List<UncertainTermHighlight>>(emptyList())
    val lastUncertainTerms: StateFlow<List<UncertainTermHighlight>> = _lastUncertainTerms.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _speechError = MutableStateFlow<String?>(null)
    val speechError: StateFlow<String?> = _speechError.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _ttsAvailability = MutableStateFlow(
        VoxLanguage.entries.associateWith { TtsVoiceStatus.UNINITIALIZED }
    )
    val ttsAvailability: StateFlow<Map<VoxLanguage, TtsVoiceStatus>> = _ttsAvailability.asStateFlow()

    private val _ttsFallbackWarning = MutableStateFlow<String?>(null)
    val ttsFallbackWarning: StateFlow<String?> = _ttsFallbackWarning.asStateFlow()

    private var tts: TextToSpeech? = null
    @Volatile
    private var activeFinalTtsUtteranceId: String? = null
    private var durationTimerJob: Job? = null
    private var isCancelledSession = false
    private var isPauseRequested = false
    private var activeSegmentLanguage: VoxLanguage = VoxLanguage.ENGLISH
    private var activeAutoDetectHint: Boolean = true
    private var activeSegmentCallback: ((String) -> Unit)? = null
    private var activeConfidenceScore: Float? = null
    private var activeNbestAlternatives: List<String> = emptyList()

    override val providerId: String
        get() = selectedAsrChoice.id

    override val providerName: String
        get() = when {
            selectedAsrChoice == VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER -> androidAsrProvider.providerName
            isRemoteAsrRuntimeVerified() -> selectedAsrChoice.displayName
            else -> "${androidAsrProvider.providerName} (fallback)"
        }

    override val isSupported: Boolean
        get() = androidAsrProvider.isSupported

    override val isConfigured: Boolean
        get() = if (selectedAsrChoice.isRemote) isRemoteAsrRuntimeVerified() else androidAsrProvider.isConfigured

    val isSpeechRecognitionSupported: Boolean
        get() = androidAsrProvider.isSupported

    init {
        androidAsrProvider.setLiveCallbacks(object : LiveRecognitionCallbacks {
            override fun onReady() {
                if (!isCancelledSession && !isPauseRequested) {
                    _engineState.value = VoiceEngineState.LISTENING
                    startDurationTimer()
                }
            }

            override fun onRmsChanged(normalizedRms: Float) {
                if (!isCancelledSession && !isPauseRequested) {
                    _rmsLevel.value = normalizedRms
                }
            }

            override fun onPartial(partialText: String) {
                if (isCancelledSession || isPauseRequested) return
                _partialTranscript.value = combineRawAndPartial(_accumulatedRawTranscript.value, partialText)
            }

            override fun onSegmentFinal(
                bestMatch: String,
                nbestAlternatives: List<String>,
                confidenceScore: Float?
            ) {
                _rmsLevel.value = 0f
                stopDurationTimer()
                if (isCancelledSession) {
                    _engineState.value = VoiceEngineState.IDLE
                    return
                }
                activeConfidenceScore = confidenceScore
                activeNbestAlternatives = nbestAlternatives
                val combinedRaw = combineRawAndPartial(_accumulatedRawTranscript.value, bestMatch)
                _accumulatedRawTranscript.value = combinedRaw

                if (isPauseRequested) {
                    _partialTranscript.value = combinedRaw
                    _engineState.value = VoiceEngineState.PAUSED
                    return
                }

                if (combinedRaw.isNotEmpty()) {
                    deliverFinalCapture(combinedRaw)
                } else {
                    _speechError.value = "I couldn't understand that. Try again or type below."
                    _engineState.value = VoiceEngineState.IDLE
                }
            }

            override fun onError(errorCode: Int, friendlyMessage: String) {
                _rmsLevel.value = 0f
                stopDurationTimer()
                if (isCancelledSession || isPauseRequested) {
                    if (isCancelledSession) _engineState.value = VoiceEngineState.IDLE
                    return
                }
                val buffered = combineRawAndPartial(_accumulatedRawTranscript.value, _partialTranscript.value)
                if (buffered.isNotBlank() &&
                    (errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                        errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
                ) {
                    Log.i(TAG, "Recovered partial transcript on speech error code=$errorCode")
                    deliverFinalCapture(buffered)
                    return
                }
                _speechError.value = friendlyMessage
                _engineState.value = VoiceEngineState.IDLE
            }
        })

        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                _ttsReady.value = true
                refreshTtsLanguageAvailability()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _engineState.value = VoiceEngineState.SPEAKING
                    }

                    override fun onDone(utteranceId: String?) {
                        val expectedFinal = activeFinalTtsUtteranceId
                        if (expectedFinal == null || utteranceId == expectedFinal) {
                            activeFinalTtsUtteranceId = null
                            if (_engineState.value == VoiceEngineState.SPEAKING) {
                                _engineState.value = VoiceEngineState.IDLE
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        activeFinalTtsUtteranceId = null
                        if (_engineState.value == VoiceEngineState.SPEAKING) {
                            _engineState.value = VoiceEngineState.IDLE
                        }
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech initialization returned status $status")
                _ttsReady.value = false
                _ttsAvailability.value = VoxLanguage.entries.associateWith { TtsVoiceStatus.MISSING_VOICE_PACK }
            }
        }
    }

    fun updateProviderConfiguration(
        asrChoice: VoxAsrProviderChoice,
        ttsChoice: VoxTtsProviderChoice,
        remoteBackendUrl: String
    ) {
        val trimmedUrl = remoteBackendUrl.trim()
        val urlChanged = trimmedUrl != remoteVoiceBaseUrl
        selectedAsrChoice = asrChoice
        selectedTtsChoice = ttsChoice
        remoteVoiceBaseUrl = trimmedUrl

        if (trimmedUrl.isBlank()) {
            _remoteVoiceHealth.value = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.UNCONFIGURED,
                asrReady = false,
                ttsReady = false,
                statusLabel = "Not deployed",
                detailMessage = "Remote backend URL blank; using on-device Android speech engines."
            )
        } else if (!VoxPreferencesStore.isValidRemoteBackendUrl(trimmedUrl)) {
            _remoteVoiceHealth.value = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.INVALID_URL,
                asrReady = false,
                ttsReady = false,
                statusLabel = "Invalid HTTPS URL",
                detailMessage = "Remote voice backend URL rejected; a valid public HTTPS endpoint is required."
            )
        } else if (VoxPreferencesStore.isPlaceholderOrTestBackendUrl(trimmedUrl)) {
            _remoteVoiceHealth.value = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.UNVERIFIED,
                asrReady = false,
                ttsReady = false,
                statusLabel = "Placeholder URL — Not deployed",
                detailMessage = "Example/test hostname configured; deploy the FastAPI backend to verify readiness."
            )
        } else if (urlChanged) {
            _remoteVoiceHealth.value = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.UNVERIFIED,
                asrReady = false,
                ttsReady = false,
                statusLabel = "Verification required",
                detailMessage = "Endpoint updated; tap Verify Remote Backend to probe /health/ready."
            )
        }
    }

    fun updateRemoteVoiceHealthForTesting(status: RemoteVoiceHealthStatus) {
        _remoteVoiceHealth.value = status
    }

    suspend fun probeRemoteBackendReadiness(): RemoteVoiceHealthStatus {
        val cleanUrl = remoteVoiceBaseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            val status = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.UNCONFIGURED,
                statusLabel = "Not deployed",
                detailMessage = "No FastAPI backend URL configured."
            )
            _remoteVoiceHealth.value = status
            return status
        }
        if (!VoxPreferencesStore.isValidRemoteBackendUrl(cleanUrl)) {
            val status = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.INVALID_URL,
                statusLabel = "Invalid URL",
                detailMessage = "Remote backend URL must be a valid public HTTPS URL."
            )
            _remoteVoiceHealth.value = status
            return status
        }
        if (VoxPreferencesStore.isPlaceholderOrTestBackendUrl(cleanUrl)) {
            val status = RemoteVoiceHealthStatus(
                state = RemoteVoiceHealthState.UNREACHABLE,
                statusLabel = "Not deployed (example domain)",
                detailMessage = "Example/test domain cannot be used as a live clinical backend."
            )
            _remoteVoiceHealth.value = status
            return status
        }

        _remoteVoiceHealth.value = _remoteVoiceHealth.value.copy(
            state = RemoteVoiceHealthState.PROBING,
            statusLabel = "Checking readiness…",
            detailMessage = "Probing /health/ready endpoint…"
        )

        val probed = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$cleanUrl/health/ready")
                    .get()
                    .build()
                probeHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when (response.code) {
                        in 200..299 -> {
                            val json = JSONObject(body)
                            val readyFlag = json.optString("status", "")
                            val asrReady = json.optBoolean("asr_ready", false)
                            val ttsReady = json.optBoolean("tts_ready", false)
                            if (readyFlag == "ready" && (asrReady || ttsReady)) {
                                RemoteVoiceHealthStatus(
                                    state = RemoteVoiceHealthState.READY,
                                    asrReady = asrReady,
                                    ttsReady = ttsReady,
                                    statusLabel = "Ready",
                                    detailMessage = "Readiness verified (ASR ready=$asrReady, TTS ready=$ttsReady)."
                                )
                            } else {
                                RemoteVoiceHealthStatus(
                                    state = RemoteVoiceHealthState.DEGRADED_MODELS_MISSING,
                                    asrReady = false,
                                    ttsReady = false,
                                    statusLabel = "Degraded — Models unconfigured",
                                    detailMessage = "Backend responded ($readyFlag), but model weights or HF credentials are absent (HTTP 503 expected on inference)."
                                )
                            }
                        }
                        401, 403 -> RemoteVoiceHealthStatus(
                            state = RemoteVoiceHealthState.AUTH_FAILED,
                            statusLabel = "Auth failed (${response.code})",
                            detailMessage = "Backend rejected request credentials (HTTP ${response.code})."
                        )
                        503 -> RemoteVoiceHealthStatus(
                            state = RemoteVoiceHealthState.DEGRADED_MODELS_MISSING,
                            statusLabel = "Unavailable (503)",
                            detailMessage = "Remote voice models are not configured on the server (HTTP 503)."
                        )
                        else -> RemoteVoiceHealthStatus(
                            state = RemoteVoiceHealthState.UNREACHABLE,
                            statusLabel = "HTTP ${response.code}",
                            detailMessage = "Remote backend returned unexpected HTTP ${response.code}."
                        )
                    }
                }
            } catch (_: SocketTimeoutException) {
                RemoteVoiceHealthStatus(
                    state = RemoteVoiceHealthState.UNREACHABLE,
                    statusLabel = "Timed out",
                    detailMessage = "Remote /health/ready check timed out; on-device speech stays active."
                )
            } catch (_: IOException) {
                RemoteVoiceHealthStatus(
                    state = RemoteVoiceHealthState.UNREACHABLE,
                    statusLabel = "Unreachable",
                    detailMessage = "Could not reach remote backend; on-device Android fallback active."
                )
            } catch (_: Exception) {
                RemoteVoiceHealthStatus(
                    state = RemoteVoiceHealthState.UNREACHABLE,
                    statusLabel = "Invalid response",
                    detailMessage = "Remote /health/ready returned an unreadable payload; keeping on-device fallback."
                )
            }
        }
        _remoteVoiceHealth.value = probed
        return probed
    }

    fun isRemoteBackendConfigured(): Boolean =
        VoxPreferencesStore.isValidRemoteBackendUrl(remoteVoiceBaseUrl)

    fun isRemoteAsrRuntimeVerified(): Boolean {
        val status = _remoteVoiceHealth.value
        return isRemoteBackendConfigured() &&
            !VoxPreferencesStore.isPlaceholderOrTestBackendUrl(remoteVoiceBaseUrl) &&
            status.state == RemoteVoiceHealthState.READY &&
            status.asrReady
    }

    fun isRemoteTtsRuntimeVerified(): Boolean {
        val status = _remoteVoiceHealth.value
        return isRemoteBackendConfigured() &&
            !VoxPreferencesStore.isPlaceholderOrTestBackendUrl(remoteVoiceBaseUrl) &&
            status.state == RemoteVoiceHealthState.READY &&
            status.ttsReady
    }

    fun availableAsrCapabilities(): List<AsrProviderCapability> = listOf(
        androidAsrProvider.capabilityDescriptor(),
        indicConformerRemoteProvider.capabilityDescriptor(),
        indicTranscribeCoreRemoteProvider.capabilityDescriptor(),
        WisprFlowPartnerAsrProvider.capabilityDescriptor()
    )

    fun availableTtsCapabilities(): List<TtsProviderCapability> = listOf(
        androidSystemTtsProvider.capabilityDescriptor(),
        maya2RemoteTtsProvider.capabilityDescriptor()
    )

    fun evaluateTtsReadiness(): List<TtsComparisonOutcome> =
        VoxTtsComparisonEvaluator.evaluateReadiness(
            androidAvailability = _ttsAvailability.value,
            remoteProvider = maya2RemoteTtsProvider
        )

    override fun capabilityDescriptor(): AsrProviderCapability = when (selectedAsrChoice) {
        VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER -> androidAsrProvider.capabilityDescriptor()
        VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE -> indicConformerRemoteProvider.capabilityDescriptor()
        VoxAsrProviderChoice.INDIC_TRANSCRIBE_CORE_REMOTE -> indicTranscribeCoreRemoteProvider.capabilityDescriptor()
        VoxAsrProviderChoice.WISPR_FLOW_PARTNER -> WisprFlowPartnerAsrProvider.capabilityDescriptor()
    }

    suspend fun compareConfiguredRemoteAsrProviders(
        audioBytes: ByteArray,
        mimeType: String,
        language: VoxLanguage,
        durationSeconds: Int
    ): List<Pair<AsrProviderCapability, Result<AsrAudioTranscription>>> {
        val remoteProviders: List<VoxAudioBatchAsrProvider> = listOf(
            indicConformerRemoteProvider,
            indicTranscribeCoreRemoteProvider,
            WisprFlowPartnerAsrProvider
        )
        return remoteProviders.map { provider ->
            provider.capabilityDescriptor() to provider.transcribeAudio(
                audioBytes = audioBytes,
                mimeType = mimeType,
                language = language,
                durationSeconds = durationSeconds
            )
        }
    }

    fun refreshTtsLanguageAvailability() {
        val engine = tts ?: return
        if (!_ttsReady.value) return
        val statusMap = VoxLanguage.entries.associateWith { lang ->
            val avail = try {
                engine.isLanguageAvailable(lang.locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                TtsVoiceStatus.READY
            } else {
                TtsVoiceStatus.MISSING_VOICE_PACK
            }
        }
        _ttsAvailability.value = statusMap
    }

    fun startListening(
        language: VoxLanguage,
        autoDetectHint: Boolean = true,
        resetBuffer: Boolean = true,
        onFinalResult: (String) -> Unit
    ) {
        isCancelledSession = false
        isPauseRequested = false
        activeSegmentLanguage = language
        activeAutoDetectHint = autoDetectHint
        activeSegmentCallback = onFinalResult
        _speechError.value = null
        _rmsLevel.value = 0f
        if (resetBuffer) {
            _accumulatedRawTranscript.value = ""
            _partialTranscript.value = ""
            _recordingDurationSeconds.value = 0
            _lastUncertainTerms.value = emptyList()
            activeConfidenceScore = null
            activeNbestAlternatives = emptyList()
        }
        stopSpeaking()

        if (!isSpeechRecognitionSupported) {
            _speechError.value =
                "On-device speech recognition is unavailable on this device. You can type your text directly below."
            _engineState.value = VoiceEngineState.IDLE
            return
        }

        _engineState.value = VoiceEngineState.LISTENING
        startDurationTimer()
        androidAsrProvider.startSegment(language, autoDetectHint)
    }

    private fun deliverFinalCapture(combinedRaw: String) {
        val postProcessed = VoxSpeechPostProcessor.process(
            rawTranscript = combinedRaw,
            nbestMatches = activeNbestAlternatives,
            confidenceScore = activeConfidenceScore,
            applyPunctuationAndCleanup = true
        )
        _lastUncertainTerms.value = postProcessed.uncertainTerms
        _partialTranscript.value = postProcessed.cleanedTranscript
        _engineState.value = VoiceEngineState.IDLE
        val callback = activeSegmentCallback
        activeSegmentCallback = null
        callback?.invoke(postProcessed.cleanedTranscript)
    }

    private fun startDurationTimer() {
        if (durationTimerJob?.isActive == true) return
        durationTimerJob = managerScope.launch {
            while (isActive && _engineState.value == VoiceEngineState.LISTENING) {
                delay(1000L)
                if (_engineState.value == VoiceEngineState.LISTENING) {
                    val next = _recordingDurationSeconds.value + 1
                    _recordingDurationSeconds.value = next
                    if (next >= MAX_NOTE_RECORDING_SECONDS) {
                        stopListening()
                        break
                    }
                }
            }
        }
    }

    private fun stopDurationTimer() {
        durationTimerJob?.cancel()
        durationTimerJob = null
    }

    override fun startListening(language: VoxLanguage, onFinalResult: (String) -> Unit) {
        startListening(language = language, autoDetectHint = true, resetBuffer = true, onFinalResult = onFinalResult)
    }

    override fun pauseListening() {
        if (_engineState.value != VoiceEngineState.LISTENING) return
        isPauseRequested = true
        stopDurationTimer()
        _rmsLevel.value = 0f
        val snapshot = combineRawAndPartial(_accumulatedRawTranscript.value, _partialTranscript.value)
        _accumulatedRawTranscript.value = snapshot
        _partialTranscript.value = snapshot
        _engineState.value = VoiceEngineState.PAUSED
        androidAsrProvider.pauseListening()
    }

    override fun resumeListening(language: VoxLanguage, onFinalResult: (String) -> Unit) {
        activeSegmentCallback = onFinalResult
        activeSegmentLanguage = language
        startListening(
            language = language,
            autoDetectHint = activeAutoDetectHint,
            resetBuffer = false,
            onFinalResult = onFinalResult
        )
    }

    override fun stopListening() {
        isPauseRequested = false
        stopDurationTimer()
        _rmsLevel.value = 0f
        if (_engineState.value == VoiceEngineState.PAUSED) {
            val buffered = combineRawAndPartial(_accumulatedRawTranscript.value, _partialTranscript.value)
            if (buffered.isNotBlank()) {
                deliverFinalCapture(buffered)
            } else {
                _engineState.value = VoiceEngineState.IDLE
            }
            return
        }
        androidAsrProvider.stopListening()
        if (_engineState.value == VoiceEngineState.LISTENING) {
            val buffered = combineRawAndPartial(_accumulatedRawTranscript.value, _partialTranscript.value)
            if (buffered.isNotBlank()) {
                deliverFinalCapture(buffered)
            } else {
                _engineState.value = VoiceEngineState.IDLE
            }
        }
    }

    override fun cancelListening() {
        isCancelledSession = true
        isPauseRequested = false
        stopDurationTimer()
        activeSegmentCallback = null
        _rmsLevel.value = 0f
        _partialTranscript.value = ""
        _accumulatedRawTranscript.value = ""
        _recordingDurationSeconds.value = 0
        _lastUncertainTerms.value = emptyList()
        androidAsrProvider.cancelListening()
        if (_engineState.value == VoiceEngineState.LISTENING || _engineState.value == VoiceEngineState.PAUSED) {
            _engineState.value = VoiceEngineState.IDLE
        }
    }

    fun setProcessingState() {
        stopDurationTimer()
        _rmsLevel.value = 0f
        _engineState.value = VoiceEngineState.PROCESSING
    }

    fun setIdleState() {
        stopDurationTimer()
        _rmsLevel.value = 0f
        if (_engineState.value != VoiceEngineState.SPEAKING) {
            _engineState.value = VoiceEngineState.IDLE
        }
    }

    fun speak(text: String, language: VoxLanguage) {
        speak(text = text, language = language, speed = 0.90f)
    }

    override fun speak(text: String, language: VoxLanguage, gentlePace: Boolean) {
        speak(text = text, language = language, speed = if (gentlePace) 0.84f else 0.98f)
    }

    override fun speak(text: String, language: VoxLanguage, speed: Float) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return

        if (selectedTtsChoice == VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE &&
            isRemoteBackendConfigured() &&
            !VoxPreferencesStore.isPlaceholderOrTestBackendUrl(remoteVoiceBaseUrl)
        ) {
            _engineState.value = VoiceEngineState.PROCESSING
            managerScope.launch {
                val remoteResult = maya2RemoteTtsProvider.synthesizeSpeech(
                    text = cleanText,
                    language = language,
                    speed = speed
                )
                val synthesized = remoteResult.getOrNull()
                if (synthesized != null) {
                    _ttsFallbackWarning.value = null
                    maya2RemoteTtsProvider.playWavBytes(
                        wavBytes = synthesized.wavBytes,
                        onStarted = { _engineState.value = VoiceEngineState.SPEAKING },
                        onCompleted = {
                            if (_engineState.value == VoiceEngineState.SPEAKING) {
                                _engineState.value = VoiceEngineState.IDLE
                            }
                        },
                        onError = {
                            _ttsFallbackWarning.value =
                                "Remote Maya 2 audio playback failed on this device; switched to Android speech playback."
                            speakViaAndroidSystemTts(cleanText, language, speed, preserveExistingWarning = true)
                        }
                    )
                } else {
                    val err = remoteResult.exceptionOrNull()
                    _ttsFallbackWarning.value = mapRemoteTtsFallbackWarning(err)
                    if (err?.message?.contains("HTTP 401") == true) {
                        _remoteVoiceHealth.value = _remoteVoiceHealth.value.copy(
                            state = RemoteVoiceHealthState.AUTH_FAILED,
                            ttsReady = false,
                            statusLabel = "Auth failed (401)"
                        )
                    } else if (err?.message?.contains("HTTP 503") == true) {
                        _remoteVoiceHealth.value = _remoteVoiceHealth.value.copy(
                            state = RemoteVoiceHealthState.DEGRADED_MODELS_MISSING,
                            ttsReady = false,
                            statusLabel = "Unavailable (503)"
                        )
                    }
                    speakViaAndroidSystemTts(cleanText, language, speed, preserveExistingWarning = true)
                }
            }
            return
        }

        if (selectedTtsChoice == VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE) {
            _ttsFallbackWarning.value =
                "Remote Maya 2 TTS is not deployed; using on-device Android speech playback."
            speakViaAndroidSystemTts(cleanText, language, speed, preserveExistingWarning = true)
            return
        }

        speakViaAndroidSystemTts(cleanText, language, speed, preserveExistingWarning = false)
    }

    private fun speakViaAndroidSystemTts(
        cleanText: String,
        language: VoxLanguage,
        speed: Float,
        preserveExistingWarning: Boolean = false
    ) {
        val engine = tts ?: return
        if (!_ttsReady.value) {
            _speechError.value = "Audio playback engine is still starting up. Please tap again."
            return
        }

        val (effectiveLang, didFallback) = androidSystemTtsProvider.resolveEffectiveSpeechLanguage(
            text = cleanText,
            requestedLanguage = language,
            availabilityMap = _ttsAvailability.value
        )
        val (langStatus, finalUtteranceId) = androidSystemTtsProvider.speakDirectSegmented(
            engine = engine,
            text = cleanText,
            language = effectiveLang,
            speed = speed
        )
        activeFinalTtsUtteranceId = finalUtteranceId
        if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED || didFallback) {
            Log.w(TAG, "Locale ${language.bcp47Tag} TTS data unavailable")
            _ttsAvailability.value = _ttsAvailability.value.toMutableMap().apply {
                put(language, TtsVoiceStatus.MISSING_VOICE_PACK)
            }
            val missingPackMsg =
                "${language.englishLabel} (${language.bcp47Tag}) voice pack is unavailable on this device. Install it in Android TTS Settings or read replies on screen."
            _ttsFallbackWarning.value = if (preserveExistingWarning && !_ttsFallbackWarning.value.isNullOrBlank()) {
                "${_ttsFallbackWarning.value} ($missingPackMsg)"
            } else {
                missingPackMsg
            }
        } else {
            if (!preserveExistingWarning) {
                _ttsFallbackWarning.value = null
            }
            _ttsAvailability.value = _ttsAvailability.value.toMutableMap().apply {
                put(language, TtsVoiceStatus.READY)
            }
        }
        _engineState.value = VoiceEngineState.SPEAKING
    }

    fun speakTestPhrase(language: VoxLanguage, speed: Float) {
        val phrase = when (language) {
            VoxLanguage.KANNADA -> "ನಮಸ್ಕಾರ, ಇದು ನಿಮ್ಮ VoxCare ಧ್ವನಿ ಪರೀಕ್ಷೆಯಾಗಿದೆ."
            VoxLanguage.HINDI -> "नमस्ते, यह आपकी VoxCare आवाज़ की जांच है।"
            else -> "Hello, this is VoxCare testing your selected voice speed."
        }
        speak(text = phrase, language = language, speed = speed)
    }

    private fun activeAsrRuntimeLabel(): String = when (selectedAsrChoice) {
        VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER ->
            "AndroidSpeechRecognizerAsrProvider + VoxSpeechPostProcessor"
        VoxAsrProviderChoice.INDIC_CONFORMER_REMOTE -> when {
            isRemoteAsrRuntimeVerified() ->
                "Android SpeechRecognizer (live mic) · IndicConformer FastAPI verified"
            isRemoteBackendConfigured() ->
                "Android SpeechRecognizer (live mic) · IndicConformer unverified/unavailable"
            else ->
                "AndroidSpeechRecognizer fallback (IndicConformer not deployed)"
        }
        VoxAsrProviderChoice.INDIC_TRANSCRIBE_CORE_REMOTE -> when {
            isRemoteAsrRuntimeVerified() ->
                "Android SpeechRecognizer (live mic) · Indic-Transcribe-Core verified"
            isRemoteBackendConfigured() ->
                "Android SpeechRecognizer (live mic) · Indic-Transcribe-Core unverified/unavailable"
            else ->
                "AndroidSpeechRecognizer fallback (Indic-Transcribe-Core not deployed)"
        }
        VoxAsrProviderChoice.WISPR_FLOW_PARTNER ->
            "AndroidSpeechRecognizer fallback (Wispr Flow requires partner access)"
    }

    private fun activeTtsRuntimeLabel(): String = when {
        selectedTtsChoice != VoxTtsProviderChoice.MAYA2_NATIVE_REMOTE ->
            "Android TextToSpeech (On-Device / System Voice Packs)"
        isRemoteTtsRuntimeVerified() ->
            "Maya 2 Native Remote TTS (verified) + Android TTS fallback"
        isRemoteBackendConfigured() ->
            "Android TextToSpeech (Remote Maya 2 TTS unverified/unavailable)"
        else ->
            "Android TextToSpeech (Remote Maya 2 TTS not deployed)"
    }

    fun diagnosticSummary(selectedLanguage: VoxLanguage, engineMode: VoxVoiceEngineMode): String {
        val asrStatus = if (isSpeechRecognitionSupported) "Device service present" else "Unavailable on this device"
        val ttsPack = _ttsAvailability.value[selectedLanguage] ?: TtsVoiceStatus.UNINITIALIZED
        val ttsLabel = when (ttsPack) {
            TtsVoiceStatus.READY -> "Device check passed"
            TtsVoiceStatus.MISSING_VOICE_PACK -> "Voice pack missing"
            TtsVoiceStatus.UNINITIALIZED -> if (_ttsReady.value) "Checking" else "Warming up"
        }
        val engineLabel = if (engineMode == VoxVoiceEngineMode.ENHANCED_MULTILINGUAL && !isRemoteAsrRuntimeVerified()) {
            "On-device active (${activeAsrRuntimeLabel()})"
        } else {
            activeAsrRuntimeLabel()
        }
        val remoteBadge = _remoteVoiceHealth.value.statusLabel
        return "On-device ASR: $asrStatus · ${selectedLanguage.englishLabel} TTS: $ttsLabel · Remote backend: $remoteBadge · Engine: $engineLabel"
    }

    override fun stopSpeaking() {
        activeFinalTtsUtteranceId = null
        maya2RemoteTtsProvider.stopPlayback()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (_engineState.value == VoiceEngineState.SPEAKING || _engineState.value == VoiceEngineState.PROCESSING) {
            _engineState.value = VoiceEngineState.IDLE
        }
    }

    fun openTtsInstallSettings(): Boolean {
        val candidates = listOf(
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent("com.android.settings.TTS_SETTINGS")
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(intent)
                return true
            }
        }
        return false
    }

    fun clearError() {
        _speechError.value = null
    }

    fun dismissTtsWarning() {
        _ttsFallbackWarning.value = null
    }

    fun release() {
        stopDurationTimer()
        _rmsLevel.value = 0f
        androidAsrProvider.release()
        maya2RemoteTtsProvider.stopPlayback()
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }

    companion object {
        fun combineRawAndPartial(existing: String, addition: String): String {
            val cleanExisting = existing.trim()
            val cleanAdd = addition.trim()
            if (cleanExisting.isEmpty()) return cleanAdd
            if (cleanAdd.isEmpty()) return cleanExisting
            if (cleanAdd.startsWith(cleanExisting, ignoreCase = true)) return cleanAdd
            if (cleanExisting.endsWith(cleanAdd, ignoreCase = true)) return cleanExisting
            return "$cleanExisting $cleanAdd"
        }

        fun formatDurationMmSs(seconds: Int): String {
            val clamped = seconds.coerceAtLeast(0)
            return "%02d:%02d".format(clamped / 60, clamped % 60)
        }

        fun mapRemoteTtsFallbackWarning(error: Throwable?): String {
            val message = error?.message.orEmpty()
            return when {
                error is SecurityException || message.contains("HTTP 401") || message.contains("HTTP 403") ->
                    "Remote TTS authentication or App Check failed; switched to on-device Android speech playback."
                message.contains("HTTP 503") ->
                    "Remote Maya 2 TTS models are not deployed on the server (503); switched to on-device Android speech playback."
                message.contains("HTTP 504") || error is SocketTimeoutException ->
                    "Remote Maya 2 TTS timed out; switched to on-device Android speech playback."
                message.contains("HTTP 429") ->
                    "Remote TTS rate limit reached; switched to on-device Android speech playback."
                error is IOException ->
                    "Remote TTS server is offline or unreachable; switched to on-device Android speech playback."
                else ->
                    "Remote Maya 2 TTS is unavailable right now; using on-device Android speech playback."
            }
        }

        fun defaultReadinessHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}
