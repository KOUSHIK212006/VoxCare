package com.example.voice

import com.example.i18n.VoxLanguage
import com.example.i18n.VoxScriptFamily

data class LanguageDetectionResult(
    val primaryLanguage: VoxLanguage,
    val isCodeMixed: Boolean = false,
    val mixedLabel: String? = null,
    val isUnsupportedScript: Boolean = false,
    val unsupportedScriptName: String? = null,
    val confidenceLabel: String = "Detected",
    val confidenceScore: Float = 0.90f,
    val needsClarification: Boolean = false
)

object VoxLanguageDetector {

    private val kanglishTokens = setOf(
        "nanage", "nanna", "yavaga", "hegide", "hege", "gaya", "noovu", "novu",
        "jvara", "jwara", "rakta", "oota", "madi", "madbeku", "madbeka", "madona",
        "nodona", "aagide", "agide", "aagideya", "agideya", "tumbane", "swalpa",
        "kammi", "bega", "vaidya", "aspatre", "ausadhi", "kelsa", "badalisi",
        "mattu", "ide", "illa", "kelasa", "nodi", "bandide", "belagge", "sanje",
        "raatri", "haku", "hakbeku", "maatre", "matre", "togo", "togondu",
        "onagide", "ona", "bisi", "neeru", "kaalu", "kai", "enu", "yenu", "elli",
        "sari", "barutte", "baruttide", "oli"
    )

    private val hinglishTokens = setOf(
        "mujhe", "mera", "meri", "mere", "kab", "kaise", "kya", "dard", "bukhar",
        "patti", "pattee", "ghav", "ghaav", "khun", "khoon", "sujan", "soojan",
        "dawai", "dava", "badalni", "badalna", "karna", "karni", "chahiye", "bahut",
        "zyada", "thoda", "abhi", "kal", "doctor", "aspatal", "madad", "aur", "hai",
        "raha", "rahi", "subah", "shaam", "sham", "raat", "saaf", "dho", "dhona",
        "sukha", "sookha", "geela", "geeli", "goli", "lena", "leni", "dena",
        "lagao", "lagana", "tha", "thi", "nahi", "nahin", "theek", "thik",
        "kahaan", "kyon", "khujli", "jalan", "karke", "rakho", "rakhna", "karo",
        "aaye", "batao", "dikhao", "dekha"
    )

    private val marathiStrongMarkers = listOf(
        "ळ", "आहे", "आहेत", "नाही", "माझ", "जखम", "जखमे", "बदलावी", "बदलायची",
        "करावे", "करावी", "भेटावे", "आणि", "कधी", "गुडघ्या", "तुमच"
    )

    private val nepaliStrongMarkers = listOf(
        "छ ", "छ।", "छैन", "हजुर", "मेरो", "तपाईं", "तपाई", "घाउ", "दुख्छ", "पर्छ"
    )

    private val ambiguousUtterances = setOf(
        "ok", "okay", "hmm", "hm", "mm", "uh", "um", "er", "ah", "uhh", "umm"
    )

    private val latinWordRegex = Regex("\\b[A-Za-z]{2,}\\b")

    fun detect(text: String, preferredLanguage: VoxLanguage): LanguageDetectionResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return LanguageDetectionResult(
                primaryLanguage = preferredLanguage,
                confidenceLabel = "Default",
                confidenceScore = 0.0f,
                needsClarification = false
            )
        }

        var latinCount = 0
        var devanagariCount = 0
        var kannadaCount = 0
        var bengaliCount = 0
        var assameseMarkerCount = 0
        var tamilCount = 0
        var teluguCount = 0
        var malayalamCount = 0
        var gujaratiCount = 0
        var gurmukhiCount = 0
        var odiaCount = 0
        var arabicCount = 0
        var meeteiMayekCount = 0
        var olChikiCount = 0

        var cjkCount = 0
        var cyrillicCount = 0
        var thaiCount = 0

        for (ch in trimmed) {
            val code = ch.code
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' -> latinCount++
                code in 0x0900..0x097F -> devanagariCount++
                code in 0x0C80..0x0CFF -> kannadaCount++
                code == 0x09F0 || code == 0x09F1 -> {
                    bengaliCount++
                    assameseMarkerCount++
                }
                code in 0x0980..0x09FF -> bengaliCount++
                code in 0x0B80..0x0BFF -> tamilCount++
                code in 0x0C00..0x0C7F -> teluguCount++
                code in 0x0D00..0x0D7F -> malayalamCount++
                code in 0x0A80..0x0AFF -> gujaratiCount++
                code in 0x0A00..0x0A7F -> gurmukhiCount++
                code in 0x0B00..0x0B7F -> odiaCount++
                code in 0x0600..0x06FF || code in 0x0750..0x077F -> arabicCount++
                code in 0xABC0..0xABFF -> meeteiMayekCount++
                code in 0x1C50..0x1C7F -> olChikiCount++
                code in 0x4E00..0x9FFF || code in 0x3040..0x30FF || code in 0xAC00..0xD7AF -> cjkCount++
                code in 0x0400..0x04FF -> cyrillicCount++
                code in 0x0E00..0x0E7F -> thaiCount++
            }
        }

        val unsupportedScript = when {
            cjkCount > 0 -> "East Asian"
            cyrillicCount > 0 -> "Cyrillic"
            thaiCount > 0 -> "Thai"
            else -> null
        }

        val scriptCounts = listOf(
            VoxLanguage.KANNADA to kannadaCount,
            detectDevanagariLanguage(trimmed, preferredLanguage) to devanagariCount,
            detectBengaliScriptLanguage(assameseMarkerCount, preferredLanguage) to bengaliCount,
            VoxLanguage.TAMIL to tamilCount,
            VoxLanguage.TELUGU to teluguCount,
            VoxLanguage.MALAYALAM to malayalamCount,
            VoxLanguage.GUJARATI to gujaratiCount,
            VoxLanguage.PUNJABI to gurmukhiCount,
            VoxLanguage.ODIA to odiaCount,
            detectArabicScriptLanguage(preferredLanguage) to arabicCount,
            VoxLanguage.MANIPURI to meeteiMayekCount,
            VoxLanguage.SANTALI to olChikiCount
        )

        val topIndic = scriptCounts.maxByOrNull { it.second }
        if (topIndic != null && topIndic.second > 0) {
            val lang = topIndic.first
            val codeMixed = latinCount >= 3 || (latinCount >= 2 && latinWordRegex.containsMatchIn(trimmed))
            val mixedLabel = when {
                codeMixed && lang == VoxLanguage.KANNADA -> "Kanglish (kn + en)"
                codeMixed && lang == VoxLanguage.HINDI -> "Hinglish (hi + en)"
                codeMixed -> "${lang.englishLabel} + English"
                else -> null
            }
            val confScore = if (topIndic.second >= 4) 0.94f else 0.72f
            return LanguageDetectionResult(
                primaryLanguage = lang,
                isCodeMixed = codeMixed,
                mixedLabel = mixedLabel,
                isUnsupportedScript = unsupportedScript != null,
                unsupportedScriptName = unsupportedScript,
                confidenceLabel = if (codeMixed) "Code-mixed detected" else "Detected",
                confidenceScore = confScore,
                needsClarification = false
            )
        }

        if (unsupportedScript != null && latinCount == 0) {
            return LanguageDetectionResult(
                primaryLanguage = preferredLanguage,
                isUnsupportedScript = true,
                unsupportedScriptName = unsupportedScript,
                confidenceLabel = "Unsupported script",
                confidenceScore = 0.25f,
                needsClarification = true
            )
        }

        // Check Romanized Kanglish / Hinglish tokens in Latin script
        val wordsList = trimmed.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.isNotBlank() }
        val words = wordsList.toSet()

        val kanglishHits = words.count { it in kanglishTokens }
        val hinglishHits = words.count { it in hinglishTokens }

        if (kanglishHits > 0 && kanglishHits >= hinglishHits) {
            return LanguageDetectionResult(
                primaryLanguage = VoxLanguage.KANNADA,
                isCodeMixed = true,
                mixedLabel = "Kanglish (Romanized)",
                confidenceLabel = "Code-mixed detected",
                confidenceScore = if (kanglishHits >= 2) 0.86f else 0.72f,
                needsClarification = false
            )
        }
        if (hinglishHits > 0) {
            return LanguageDetectionResult(
                primaryLanguage = VoxLanguage.HINDI,
                isCodeMixed = true,
                mixedLabel = "Hinglish (Romanized)",
                confidenceLabel = "Code-mixed detected",
                confidenceScore = if (hinglishHits >= 2) 0.86f else 0.72f,
                needsClarification = false
            )
        }

        val isAmbiguousShort = wordsList.isEmpty() ||
            (wordsList.size == 1 && (wordsList.first().length <= 1 || wordsList.first() in ambiguousUtterances))
        return LanguageDetectionResult(
            primaryLanguage = if (!isAmbiguousShort && latinCount > 0) VoxLanguage.ENGLISH else preferredLanguage,
            isUnsupportedScript = unsupportedScript != null,
            unsupportedScriptName = unsupportedScript,
            confidenceLabel = if (isAmbiguousShort) "Low confidence (clarify)" else "Detected",
            confidenceScore = if (isAmbiguousShort) 0.45f else 0.90f,
            needsClarification = isAmbiguousShort
        )
    }

    private fun detectDevanagariLanguage(text: String, preferred: VoxLanguage): VoxLanguage {
        val marathiHits = marathiStrongMarkers.count { text.contains(it) }
        val nepaliHits = nepaliStrongMarkers.count { text.contains(it) }
        if (marathiHits >= 2 || text.contains('ळ') || text.contains("आहे") || text.contains("माझ")) {
            return VoxLanguage.MARATHI
        }
        if (nepaliHits >= 2 || text.contains("हजुर") || text.contains("मेरो") || text.contains("छैन")) {
            return VoxLanguage.NEPALI
        }
        if (preferred.scriptFamily == VoxScriptFamily.DEVANAGARI) return preferred
        return when {
            marathiHits >= 1 -> VoxLanguage.MARATHI
            nepaliHits >= 1 -> VoxLanguage.NEPALI
            else -> VoxLanguage.HINDI
        }
    }

    private fun detectBengaliScriptLanguage(assameseMarkers: Int, preferred: VoxLanguage): VoxLanguage {
        if (assameseMarkers > 0) return VoxLanguage.ASSAMESE
        if (preferred == VoxLanguage.ASSAMESE || preferred == VoxLanguage.BENGALI) return preferred
        return VoxLanguage.BENGALI
    }

    private fun detectArabicScriptLanguage(preferred: VoxLanguage): VoxLanguage {
        return if (preferred.scriptFamily == VoxScriptFamily.ARABIC) preferred else VoxLanguage.URDU
    }

    fun normalizeMedicalTranscript(
        raw: String,
        nbestMatches: List<String> = emptyList(),
        confidenceScore: Float? = null,
        applyPunctuationAndCleanup: Boolean = true
    ): String {
        return VoxSpeechPostProcessor.process(
            rawTranscript = raw,
            nbestMatches = nbestMatches,
            confidenceScore = confidenceScore,
            applyPunctuationAndCleanup = applyPunctuationAndCleanup
        ).cleanedTranscript
    }
}
