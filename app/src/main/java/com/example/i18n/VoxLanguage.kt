package com.example.i18n

import java.util.Locale

enum class VoxScriptFamily(val displayName: String) {
    LATIN("Latin (Inter)"),
    DEVANAGARI("Devanagari (Noto Sans Devanagari)"),
    KANNADA("Kannada (Noto Sans Kannada)"),
    BENGALI("Bengali–Assamese (Noto Sans Bengali)"),
    TAMIL("Tamil (Noto Sans Tamil)"),
    TELUGU("Telugu (Noto Sans Telugu)"),
    MALAYALAM("Malayalam (Noto Sans Malayalam)"),
    GUJARATI("Gujarati (Noto Sans Gujarati)"),
    GURMUKHI("Gurmukhi (Noto Sans Gurmukhi)"),
    ODIA("Odia (Noto Sans Oriya)"),
    ARABIC("Arabic / Perso-Arabic (Noto Sans Arabic)"),
    MEETEI_MAYEK("Meetei Mayek (Noto Sans Meetei Mayek)"),
    OL_CHIKI("Ol Chiki (Noto Sans Ol Chiki)")
}

enum class UiLocalizationTier(val badgeLabel: String, val summary: String) {
    FULL_APP_UI(
        badgeLabel = "Full App UI + AI + Voice",
        summary = "Full translated menus, Voice Assistant, Voice Notes, and device speech support."
    ),
    AI_AND_VOICE_WITH_ENGLISH_CHROME(
        badgeLabel = "AI & Notes + English Menus",
        summary = "AI Assistant, Voice Notes, translation, and script font supported; static menus fall back to English."
    )
}

enum class AsrSupportTier(val label: String) {
    ON_DEVICE_LIKELY("On-device / System ASR pack likely"),
    REMOTE_ONLY_OR_UNAVAILABLE("No standard on-device ASR; use text or optional server ASR")
}

enum class TtsSupportTier(val label: String) {
    SYSTEM_TTS_LIKELY("System TTS voice pack likely (check device)"),
    SYSTEM_TTS_LIMITED("System TTS voice pack often missing; read on screen or optional Maya 2 TTS")
}

data class LanguageCapabilityProfile(
    val languageCode: String,
    val appUiLocalization: UiLocalizationTier,
    val speechRecognition: AsrSupportTier,
    val translationAndAi: String,
    val textToSpeech: TtsSupportTier
)

enum class VoxLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String,
    val bcp47Tag: String,
    val locale: Locale,
    val scriptFamily: VoxScriptFamily,
    val uiLocalizationTier: UiLocalizationTier,
    val likelyDeviceSpeechSupported: Boolean,
    val aiAndTranslationSupported: Boolean = true,
    val isRtlScript: Boolean = false
) {
    ENGLISH(
        code = "en",
        nativeLabel = "English",
        englishLabel = "English",
        bcp47Tag = "en-IN",
        locale = Locale.Builder().setLanguage("en").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.LATIN,
        uiLocalizationTier = UiLocalizationTier.FULL_APP_UI,
        likelyDeviceSpeechSupported = true
    ),
    HINDI(
        code = "hi",
        nativeLabel = "हिन्दी",
        englishLabel = "Hindi",
        bcp47Tag = "hi-IN",
        locale = Locale.Builder().setLanguage("hi").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.FULL_APP_UI,
        likelyDeviceSpeechSupported = true
    ),
    KANNADA(
        code = "kn",
        nativeLabel = "ಕನ್ನಡ",
        englishLabel = "Kannada",
        bcp47Tag = "kn-IN",
        locale = Locale.Builder().setLanguage("kn").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.KANNADA,
        uiLocalizationTier = UiLocalizationTier.FULL_APP_UI,
        likelyDeviceSpeechSupported = true
    ),
    ASSAMESE(
        code = "as",
        nativeLabel = "অসমীয়া",
        englishLabel = "Assamese",
        bcp47Tag = "as-IN",
        locale = Locale.Builder().setLanguage("as").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.BENGALI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    BENGALI(
        code = "bn",
        nativeLabel = "বাংলা",
        englishLabel = "Bengali",
        bcp47Tag = "bn-IN",
        locale = Locale.Builder().setLanguage("bn").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.BENGALI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    BODO(
        code = "brx",
        nativeLabel = "बड़ो",
        englishLabel = "Bodo",
        bcp47Tag = "brx-IN",
        locale = Locale.Builder().setLanguage("brx").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    DOGRI(
        code = "doi",
        nativeLabel = "डोगरी",
        englishLabel = "Dogri",
        bcp47Tag = "doi-IN",
        locale = Locale.Builder().setLanguage("doi").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    GUJARATI(
        code = "gu",
        nativeLabel = "ગુજરાતી",
        englishLabel = "Gujarati",
        bcp47Tag = "gu-IN",
        locale = Locale.Builder().setLanguage("gu").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.GUJARATI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    KASHMIRI(
        code = "ks",
        nativeLabel = "کٲشُر",
        englishLabel = "Kashmiri",
        bcp47Tag = "ks-IN",
        locale = Locale.Builder().setLanguage("ks").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.ARABIC,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false,
        isRtlScript = true
    ),
    KONKANI(
        code = "kok",
        nativeLabel = "कोंकणी",
        englishLabel = "Konkani",
        bcp47Tag = "kok-IN",
        locale = Locale.Builder().setLanguage("kok").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    MAITHILI(
        code = "mai",
        nativeLabel = "मैथिली",
        englishLabel = "Maithili",
        bcp47Tag = "mai-IN",
        locale = Locale.Builder().setLanguage("mai").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    MALAYALAM(
        code = "ml",
        nativeLabel = "മലയാളം",
        englishLabel = "Malayalam",
        bcp47Tag = "ml-IN",
        locale = Locale.Builder().setLanguage("ml").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.MALAYALAM,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    MANIPURI(
        code = "mni",
        nativeLabel = "ꯃꯩꯇꯩꯂꯣꯟ",
        englishLabel = "Manipuri (Meitei)",
        bcp47Tag = "mni-IN",
        locale = Locale.Builder().setLanguage("mni").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.MEETEI_MAYEK,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    MARATHI(
        code = "mr",
        nativeLabel = "मराठी",
        englishLabel = "Marathi",
        bcp47Tag = "mr-IN",
        locale = Locale.Builder().setLanguage("mr").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    NEPALI(
        code = "ne",
        nativeLabel = "नेपाली",
        englishLabel = "Nepali",
        bcp47Tag = "ne-NP",
        locale = Locale.Builder().setLanguage("ne").setRegion("NP").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    ODIA(
        code = "or",
        nativeLabel = "ଓଡ଼ିଆ",
        englishLabel = "Odia",
        bcp47Tag = "or-IN",
        locale = Locale.Builder().setLanguage("or").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.ODIA,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    PUNJABI(
        code = "pa",
        nativeLabel = "ਪੰਜਾਬੀ",
        englishLabel = "Punjabi",
        bcp47Tag = "pa-IN",
        locale = Locale.Builder().setLanguage("pa").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.GURMUKHI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    SANSKRIT(
        code = "sa",
        nativeLabel = "संस्कृतम्",
        englishLabel = "Sanskrit",
        bcp47Tag = "sa-IN",
        locale = Locale.Builder().setLanguage("sa").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.DEVANAGARI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    SANTALI(
        code = "sat",
        nativeLabel = "ᱥᱟᱱᱛᱟᱲᱤ",
        englishLabel = "Santali",
        bcp47Tag = "sat-IN",
        locale = Locale.Builder().setLanguage("sat").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.OL_CHIKI,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false
    ),
    SINDHI(
        code = "sd",
        nativeLabel = "سنڌي",
        englishLabel = "Sindhi",
        bcp47Tag = "sd-IN",
        locale = Locale.Builder().setLanguage("sd").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.ARABIC,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = false,
        isRtlScript = true
    ),
    TAMIL(
        code = "ta",
        nativeLabel = "தமிழ்",
        englishLabel = "Tamil",
        bcp47Tag = "ta-IN",
        locale = Locale.Builder().setLanguage("ta").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.TAMIL,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    TELUGU(
        code = "te",
        nativeLabel = "తెలుగు",
        englishLabel = "Telugu",
        bcp47Tag = "te-IN",
        locale = Locale.Builder().setLanguage("te").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.TELUGU,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true
    ),
    URDU(
        code = "ur",
        nativeLabel = "اردو",
        englishLabel = "Urdu",
        bcp47Tag = "ur-IN",
        locale = Locale.Builder().setLanguage("ur").setRegion("IN").build(),
        scriptFamily = VoxScriptFamily.ARABIC,
        uiLocalizationTier = UiLocalizationTier.AI_AND_VOICE_WITH_ENGLISH_CHROME,
        likelyDeviceSpeechSupported = true,
        isRtlScript = true
    );

    fun capabilityProfile(): LanguageCapabilityProfile = LanguageCapabilityProfile(
        languageCode = code,
        appUiLocalization = uiLocalizationTier,
        speechRecognition = if (likelyDeviceSpeechSupported) {
            AsrSupportTier.ON_DEVICE_LIKELY
        } else {
            AsrSupportTier.REMOTE_ONLY_OR_UNAVAILABLE
        },
        translationAndAi = if (aiAndTranslationSupported) {
            "Gemini Q&A, note structuring & native script rendering"
        } else {
            "Native script rendering only"
        },
        textToSpeech = if (likelyDeviceSpeechSupported) {
            TtsSupportTier.SYSTEM_TTS_LIKELY
        } else {
            TtsSupportTier.SYSTEM_TTS_LIMITED
        }
    )

    fun matchesSearch(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return englishLabel.lowercase().contains(q) ||
            nativeLabel.lowercase().contains(q) ||
            code.lowercase().contains(q) ||
            scriptFamily.displayName.lowercase().contains(q)
    }

    companion object {
        val primaryAppLanguages: List<VoxLanguage> = listOf(ENGLISH, HINDI, KANNADA)

        val allSupportedCodes: Set<String> = entries.map { it.code }.toSet()

        val fullUiLanguageCount: Int get() = entries.count { it.uiLocalizationTier == UiLocalizationTier.FULL_APP_UI }
        val likelyDeviceAsrLanguageCount: Int get() = entries.count { it.likelyDeviceSpeechSupported }

        fun fromCode(code: String?): VoxLanguage {
            val cleaned = code?.trim()?.lowercase()?.substringBefore("-")?.substringBefore("_")
            return entries.firstOrNull { it.code.equals(cleaned, ignoreCase = true) } ?: ENGLISH
        }
    }
}
