package com.example.data.local

import android.content.Context
import com.example.i18n.VoxLanguage

enum class VoxVoiceEngineMode(val code: String, val title: String, val description: String) {
    ON_DEVICE(
        code = "ON_DEVICE",
        title = "On-device voice (Default)",
        description = "Uses Android SpeechRecognizer and on-device Text-to-Speech. Reliable and private on supported devices."
    ),
    ENHANCED_MULTILINGUAL(
        code = "ENHANCED_MULTILINGUAL",
        title = "Enhanced multilingual voice",
        description = "Uses the optional authenticated FastAPI backend (IndicConformer / Indic-Transcribe-Core / Maya 2) when configured; automatically falls back to on-device voice otherwise."
    );

    companion object {
        fun fromCode(raw: String?): VoxVoiceEngineMode =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: ON_DEVICE
    }
}

enum class VoxAsrProviderChoice(
    val id: String,
    val displayName: String,
    val modelRef: String,
    val isRemote: Boolean
) {
    ANDROID_SPEECH_RECOGNIZER(
        id = "android_speech_recognizer",
        displayName = "Android SpeechRecognizer (On-device / System)",
        modelRef = "android.speech.SpeechRecognizer",
        isRemote = false
    ),
    INDIC_CONFORMER_REMOTE(
        id = "indic_conformer_remote",
        displayName = "AI4Bharat IndicConformer (Optional FastAPI Backend)",
        modelRef = "ai4bharat/indic-conformer-600m-multilingual",
        isRemote = true
    ),
    INDIC_TRANSCRIBE_CORE_REMOTE(
        id = "indic_transcribe_core_remote",
        displayName = "Bodhan AI Indic-Transcribe-Core (Optional FastAPI Backend)",
        modelRef = "spark-ux/indic-transcribe-core",
        isRemote = true
    ),
    WISPR_FLOW_PARTNER(
        id = "wispr_flow_partner",
        displayName = "Wispr Flow Voice API (Partner-gated / Unprovisioned)",
        modelRef = "platform.wisprflow.ai",
        isRemote = true
    );

    companion object {
        fun fromId(raw: String?): VoxAsrProviderChoice =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ANDROID_SPEECH_RECOGNIZER
    }
}

enum class VoxTtsProviderChoice(
    val id: String,
    val displayName: String,
    val modelRef: String,
    val isRemote: Boolean
) {
    ANDROID_TTS(
        id = "android_tts",
        displayName = "Android System TextToSpeech (On-device)",
        modelRef = "android.speech.tts.TextToSpeech",
        isRemote = false
    ),
    MAYA2_NATIVE_REMOTE(
        id = "maya2_remote_tts",
        displayName = "Maya 2 Native TTS (Optional FastAPI Backend)",
        modelRef = "maya-research/maya2-native",
        isRemote = true
    );

    companion object {
        fun fromId(raw: String?): VoxTtsProviderChoice =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ANDROID_TTS
    }
}

data class VoxAppPreferences(
    val displayLanguageCode: String = VoxLanguage.ENGLISH.code,
    val preferredSpokenLanguageCode: String = VoxLanguage.ENGLISH.code,
    val voiceOutputLanguageCode: String = VoxLanguage.ENGLISH.code,
    val autoDetectVoiceLanguage: Boolean = true,
    val autoTranslateTranscript: Boolean = true,
    val voiceSpeed: Float = 0.90f,
    val voiceEngineMode: VoxVoiceEngineMode = VoxVoiceEngineMode.ON_DEVICE,
    val highContrastEnabled: Boolean = false,
    val reduceAnimationsEnabled: Boolean = false,
    val voiceGuidanceEnabled: Boolean = true,
    val reminderSoundEnabled: Boolean = true,
    val reminderVibrationEnabled: Boolean = true,
    val asrProviderChoice: VoxAsrProviderChoice = VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER,
    val ttsProviderChoice: VoxTtsProviderChoice = VoxTtsProviderChoice.ANDROID_TTS,
    val remoteVoiceBackendUrl: String = ""
) {
    val displayLanguage: VoxLanguage get() = VoxLanguage.fromCode(displayLanguageCode)
    val preferredSpokenLanguage: VoxLanguage get() = VoxLanguage.fromCode(preferredSpokenLanguageCode)
    val voiceOutputLanguage: VoxLanguage get() = VoxLanguage.fromCode(voiceOutputLanguageCode)

    fun isRemoteVoiceBackendConfigured(): Boolean =
        VoxPreferencesStore.isValidRemoteBackendUrl(remoteVoiceBackendUrl)

    companion object {
        const val MIN_SPEED = 0.75f
        const val MAX_SPEED = 1.25f

        fun clampSpeed(value: Float): Float = value.coerceIn(MIN_SPEED, MAX_SPEED)
    }
}

class VoxPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(): VoxAppPreferences = VoxAppPreferences(
        displayLanguageCode = VoxLanguage.fromCode(prefs.getString(KEY_DISPLAY_LANG, "en")).code,
        preferredSpokenLanguageCode = VoxLanguage.fromCode(prefs.getString(KEY_SPOKEN_LANG, "en")).code,
        voiceOutputLanguageCode = VoxLanguage.fromCode(prefs.getString(KEY_OUTPUT_LANG, "en")).code,
        autoDetectVoiceLanguage = prefs.getBoolean(KEY_AUTO_DETECT, true),
        autoTranslateTranscript = prefs.getBoolean(KEY_AUTO_TRANSLATE, true),
        voiceSpeed = VoxAppPreferences.clampSpeed(prefs.getFloat(KEY_VOICE_SPEED, 0.90f)),
        voiceEngineMode = VoxVoiceEngineMode.fromCode(prefs.getString(KEY_VOICE_ENGINE, VoxVoiceEngineMode.ON_DEVICE.code)),
        highContrastEnabled = prefs.getBoolean(KEY_HIGH_CONTRAST, false),
        reduceAnimationsEnabled = prefs.getBoolean(KEY_REDUCE_ANIM, false),
        voiceGuidanceEnabled = prefs.getBoolean(KEY_VOICE_GUIDANCE, true),
        reminderSoundEnabled = prefs.getBoolean(KEY_REMINDER_SOUND, true),
        reminderVibrationEnabled = prefs.getBoolean(KEY_REMINDER_VIBRATION, true),
        asrProviderChoice = VoxAsrProviderChoice.fromId(prefs.getString(KEY_ASR_PROVIDER, VoxAsrProviderChoice.ANDROID_SPEECH_RECOGNIZER.id)),
        ttsProviderChoice = VoxTtsProviderChoice.fromId(prefs.getString(KEY_TTS_PROVIDER, VoxTtsProviderChoice.ANDROID_TTS.id)),
        remoteVoiceBackendUrl = prefs.getString(KEY_REMOTE_VOICE_URL, "")?.trim().orEmpty()
    )

    fun save(value: VoxAppPreferences) {
        prefs.edit()
            .putString(KEY_DISPLAY_LANG, VoxLanguage.fromCode(value.displayLanguageCode).code)
            .putString(KEY_SPOKEN_LANG, VoxLanguage.fromCode(value.preferredSpokenLanguageCode).code)
            .putString(KEY_OUTPUT_LANG, VoxLanguage.fromCode(value.voiceOutputLanguageCode).code)
            .putBoolean(KEY_AUTO_DETECT, value.autoDetectVoiceLanguage)
            .putBoolean(KEY_AUTO_TRANSLATE, value.autoTranslateTranscript)
            .putFloat(KEY_VOICE_SPEED, VoxAppPreferences.clampSpeed(value.voiceSpeed))
            .putString(KEY_VOICE_ENGINE, value.voiceEngineMode.code)
            .putBoolean(KEY_HIGH_CONTRAST, value.highContrastEnabled)
            .putBoolean(KEY_REDUCE_ANIM, value.reduceAnimationsEnabled)
            .putBoolean(KEY_VOICE_GUIDANCE, value.voiceGuidanceEnabled)
            .putBoolean(KEY_REMINDER_SOUND, value.reminderSoundEnabled)
            .putBoolean(KEY_REMINDER_VIBRATION, value.reminderVibrationEnabled)
            .putString(KEY_ASR_PROVIDER, value.asrProviderChoice.id)
            .putString(KEY_TTS_PROVIDER, value.ttsProviderChoice.id)
            .putString(KEY_REMOTE_VOICE_URL, value.remoteVoiceBackendUrl.trim())
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREF_NAME = "voxcare_app_preferences"
        private const val KEY_DISPLAY_LANG = "display_lang"
        private const val KEY_SPOKEN_LANG = "spoken_lang"
        private const val KEY_OUTPUT_LANG = "output_lang"
        private const val KEY_AUTO_DETECT = "auto_detect"
        private const val KEY_AUTO_TRANSLATE = "auto_translate"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_ENGINE = "voice_engine"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_REDUCE_ANIM = "reduce_anim"
        private const val KEY_VOICE_GUIDANCE = "voice_guidance"
        private const val KEY_REMINDER_SOUND = "reminder_sound"
        private const val KEY_REMINDER_VIBRATION = "reminder_vibration"
        private const val KEY_ASR_PROVIDER = "asr_provider_id"
        private const val KEY_TTS_PROVIDER = "tts_provider_id"
        private const val KEY_REMOTE_VOICE_URL = "remote_voice_url"

        fun isValidRemoteBackendUrl(rawUrl: String?): Boolean {
            val cleaned = rawUrl?.trim().orEmpty()
            if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() }) return false
            val uri = try {
                java.net.URI(cleaned)
            } catch (_: Exception) {
                return false
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (!uri.userInfo.isNullOrBlank()) return false
            val host = uri.host?.lowercase()?.trim().orEmpty()
            if (host.isBlank() || !host.contains('.') || host.startsWith('.') || host.endsWith('.')) {
                return false
            }
            if (host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host.endsWith(".local")) {
                return false
            }
            if (host == "your-clinic-backend.example" || host.endsWith(".example")) {
                return false
            }
            return true
        }

        fun isPlaceholderOrTestBackendUrl(rawUrl: String?): Boolean {
            val cleaned = rawUrl?.trim().orEmpty()
            if (cleaned.isEmpty()) return true
            val host = try {
                java.net.URI(cleaned).host?.lowercase().orEmpty()
            } catch (_: Exception) {
                return true
            }
            return host.isBlank() ||
                host == "localhost" ||
                host == "127.0.0.1" ||
                host == "0.0.0.0" ||
                host.endsWith(".example") ||
                host.endsWith(".example.org") ||
                host.endsWith(".example.com") ||
                host.endsWith(".local") ||
                host.contains("your-clinic-backend") ||
                host.contains("placeholder")
        }

        fun isEnhancedVoiceBackendConfigured(remoteUrl: String? = null): Boolean =
            isValidRemoteBackendUrl(remoteUrl)
    }
}
