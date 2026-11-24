package com.example.voice

import java.util.Locale

data class UncertainTermHighlight(
    val heardText: String,
    val suggestedText: String,
    val reason: String
)

data class SpeechPostProcessResult(
    val rawTranscript: String,
    val cleanedTranscript: String,
    val uncertainTerms: List<UncertainTermHighlight> = emptyList(),
    val appliedVocabularyCorrections: List<String> = emptyList(),
    val processingTimeMs: Long = 0L
) {
    fun uncertainSummary(): String =
        uncertainTerms.joinToString("; ") { "${it.heardText} -> ${it.suggestedText}" }
}

/**
 * Context- and confidence-aware ASR post-processor for VoxCare.
 * Always preserves [SpeechPostProcessResult.rawTranscript] untouched while applying
 * natural punctuation, filler-word cleanup, disfluency smoothing, and guarded medical
 * vocabulary normalization across Indian English, Hindi/Hinglish, and Kannada/Kanglish.
 *
 * IMPORTANT: Post-processing improves transcript readability; it is benchmarked separately
 * from underlying acoustic ASR word error rate (see [VoxSpeechAccuracyEvaluator]).
 */
object VoxSpeechPostProcessor {

    private data class PhoneticRule(
        val pattern: Regex,
        val replacement: String,
        val canonicalLabel: String,
        val requiresMedicalContextIfConfident: Boolean = true
    )

    val woundCareVocabulary: List<String> = listOf(
        "dressing", "gauze", "saline", "betadine", "antibiotic",
        "paracetamol", "swelling", "discharge", "stitches", "infection", "follow-up",
        "mupirocin", "chlorhexidine", "amoxicillin", "ibuprofen", "bleeding", "redness", "fever",
        "cefuroxime", "cefixime", "diclofenac", "augmentin", "azithromycin", "hydrogen peroxide"
    )

    private val medicalContextMarkers = setOf(
        "wound", "incision", "cut", "scar", "knee", "leg", "arm", "skin", "suture", "stitches",
        "stitch", "bandage", "gauze", "dressing", "saline", "betadine", "ointment", "cream",
        "wash", "clean", "rinse", "flush", "wipe", "dab", "apply", "change", "cover", "tape",
        "sterile", "steril", "dry", "wet", "damp", "soak", "pain", "ache", "sore", "swelling", "redness",
        "discharge", "pus", "bleeding", "fever", "infection", "doctor", "nurse", "clinician",
        "clinic", "hospital", "medicine", "tablet", "paracetamol", "antibiotic", "follow-up",
        "followup", "post-op", "surgery", "surgical", "recovery", "mupirocin", "chlorhexidine",
        "amoxicillin", "ibuprofen", "cefuroxime", "cefixime", "diclofenac", "augmentin",
        "azithromycin", "peroxide", "dolo", "patti", "ghav", "ghaav", "dawai", "bukhar", "dard",
        "noovu", "novu", "gaya", "jvara", "jwara", "rakta", "ausadhi", "maatre", "goli"
    )

    private val trackableMedications = setOf(
        "paracetamol", "mupirocin", "chlorhexidine", "amoxicillin", "ibuprofen",
        "cefuroxime", "cefixime", "diclofenac", "augmentin", "azithromycin", "betadine", "dolo"
    )

    private val phoneticRules = listOf(
        PhoneticRule(
            pattern = Regex("\\b(cell line|say line|salain|seline|sayline|normal cell line)\\b", RegexOption.IGNORE_CASE),
            replacement = "saline",
            canonicalLabel = "saline",
            requiresMedicalContextIfConfident = true
        ),
        PhoneticRule(
            pattern = Regex("\\b(gods pad|gods|goze|gaaz|gause|goss pad|cause pad)\\b", RegexOption.IGNORE_CASE),
            replacement = "gauze",
            canonicalLabel = "gauze",
            requiresMedicalContextIfConfident = true
        ),
        PhoneticRule(
            pattern = Regex("\\b(beta dine|betadin|bita dine|better dine|beeta dine)\\b", RegexOption.IGNORE_CASE),
            replacement = "betadine",
            canonicalLabel = "betadine",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(para cetamol|paracitamol|paracetemol|para sitamol|paracetmol)\\b", RegexOption.IGNORE_CASE),
            replacement = "paracetamol",
            canonicalLabel = "paracetamol",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(cefu\\s+roxime|ceffuroxime|cefuroxim)\\b", RegexOption.IGNORE_CASE),
            replacement = "cefuroxime",
            canonicalLabel = "cefuroxime",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(cefi\\s+xime|cefexime|cefixim)\\b", RegexOption.IGNORE_CASE),
            replacement = "cefixime",
            canonicalLabel = "cefixime",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(diclo\\s+fenac|dyclofenac|diclofenak)\\b", RegexOption.IGNORE_CASE),
            replacement = "diclofenac",
            canonicalLabel = "diclofenac",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(aug\\s+mentin|ogmentin|og\\s+mentin|augmentine)\\b", RegexOption.IGNORE_CASE),
            replacement = "augmentin",
            canonicalLabel = "augmentin",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(azithro\\s+mycin|azythromycin|azithromicin|azi\\s+thromycin)\\b", RegexOption.IGNORE_CASE),
            replacement = "azithromycin",
            canonicalLabel = "azithromycin",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(hydro\\s+gen\\s+per\\s*oxide|hydrogen\\s+per\\s+oxide)\\b", RegexOption.IGNORE_CASE),
            replacement = "hydrogen peroxide",
            canonicalLabel = "hydrogen peroxide",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\bsteril(?=\\s+(?:gauze|goze|gods|dressing|dresing|saline|cell\\s+line|pad|water))\\b", RegexOption.IGNORE_CASE),
            replacement = "sterile",
            canonicalLabel = "sterile",
            requiresMedicalContextIfConfident = true
        ),
        PhoneticRule(
            pattern = Regex("\\b(dress in|dresing|drasing|dressings pad)\\b", RegexOption.IGNORE_CASE),
            replacement = "dressing",
            canonicalLabel = "dressing",
            requiresMedicalContextIfConfident = true
        ),
        PhoneticRule(
            pattern = Regex("\\b(anti biotic|anti-biotic|antibiotic s|anti biotics)\\b", RegexOption.IGNORE_CASE),
            replacement = "antibiotic",
            canonicalLabel = "antibiotic",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(mupyrosin|muperocin|mupirocine|new perocin|mu pyrocin)\\b", RegexOption.IGNORE_CASE),
            replacement = "mupirocin",
            canonicalLabel = "mupirocin",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(chlor hexidine|clorhexidine|chlorhexedin)\\b", RegexOption.IGNORE_CASE),
            replacement = "chlorhexidine",
            canonicalLabel = "chlorhexidine",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(amoxy cillin|amoxicilin|amoxycilin)\\b", RegexOption.IGNORE_CASE),
            replacement = "amoxicillin",
            canonicalLabel = "amoxicillin",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(ibu profen|ibuprofin|ibuprufen)\\b", RegexOption.IGNORE_CASE),
            replacement = "ibuprofen",
            canonicalLabel = "ibuprofen",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(sweling|swel ing|swall ing|swolen)\\b", RegexOption.IGNORE_CASE),
            replacement = "swelling",
            canonicalLabel = "swelling",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(dis charge|diss charge|dischareg)\\b", RegexOption.IGNORE_CASE),
            replacement = "discharge",
            canonicalLabel = "discharge",
            requiresMedicalContextIfConfident = true
        ),
        PhoneticRule(
            pattern = Regex("\\b(stich|stiches|stitchs|stich es)\\b", RegexOption.IGNORE_CASE),
            replacement = "stitches",
            canonicalLabel = "stitches",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(in fection|infecshun|infecton|infektion)\\b", RegexOption.IGNORE_CASE),
            replacement = "infection",
            canonicalLabel = "infection",
            requiresMedicalContextIfConfident = false
        ),
        PhoneticRule(
            pattern = Regex("\\b(follow up|followup|folow up)\\b", RegexOption.IGNORE_CASE),
            replacement = "follow-up",
            canonicalLabel = "follow-up",
            requiresMedicalContextIfConfident = true
        )
    )

    private val dosageUnitRegex = Regex("\\b(\\d+(?:\\.\\d+)?)\\s*(mg|ml|mcg)\\b", RegexOption.IGNORE_CASE)
    private val fahrenheitUnitRegex = Regex("\\b(9[4-9]|10[0-8])(\\.\\d+)?\\s*[fF]\\b")
    private val celsiusUnitRegex = Regex("\\b(3[4-9]|4[0-3])(\\.\\d+)?\\s*[cC]\\b")

    private val fillerPattern = Regex(
        pattern = "(?:^|\\s)(?:uh+|um+|erm+|hmm+|ah+|er+|aa+h|oo+h)(?=[\\s,.!?]|$)",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val conversationalFillerPhrasePattern = Regex(
        pattern = "(?:^|,\\s*|\\s+)(?:you know|i mean)(?=[\\s,.!?]+)",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val stutterPattern = Regex(
        pattern = "\\b([\\p{L}]{1,16})\\s+\\1\\b",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val questionStarters = listOf(
        "when ", "how ", "what ", "why ", "where ", "who ", "which ",
        "can i", "could i", "should i", "is it", "is there", "are there", "do i", "did my",
        "yavaga ", "hege ", "hegide ", "madbeku", "madbeka", "aagideya", "agideya",
        "kab ", "kaise ", "kya ", "hai kya",
        "क्या ", "कब ", "कैसे ", "ಯಾವಾಗ ", "ಹೇಗೆ ", "ಇದೆಯಾ", "ದೆಯಾ"
    )

    fun process(
        rawTranscript: String,
        nbestMatches: List<String> = emptyList(),
        confidenceScore: Float? = null,
        applyPunctuationAndCleanup: Boolean = true
    ): SpeechPostProcessResult {
        val startNs = System.nanoTime()
        val trimmedRaw = rawTranscript.trim()
        if (trimmedRaw.isEmpty()) {
            return SpeechPostProcessResult(
                rawTranscript = "",
                cleanedTranscript = "",
                processingTimeMs = 0L
            )
        }

        var working = trimmedRaw.replace(Regex("\\s+"), " ")
        val corrections = mutableListOf<String>()
        val uncertain = mutableListOf<UncertainTermHighlight>()

        if (applyPunctuationAndCleanup) {
            working = fillerPattern.replace(working, " ")
            working = conversationalFillerPhrasePattern.replace(working, " ")
            working = working.replace(Regex("\\s+"), " ").trim()
            // Collapse accidental stutters up to 2 passes without merging numbers or non-words
            working = stutterPattern.replace(working, "$1")
            working = stutterPattern.replace(working, "$1")
        }

        val tokens = working.lowercase(Locale.US)
            .split(Regex("[^\\p{L}\\p{M}\\p{N}-]+"))
            .filter { it.isNotBlank() }
        val hasMedicalContext = tokens.any { it in medicalContextMarkers } ||
            nbestMatches.any { alt ->
                val lowerAlt = alt.lowercase(Locale.US)
                woundCareVocabulary.any { vocab -> lowerAlt.contains(vocab) }
            }
        val lowConfidence = confidenceScore != null && confidenceScore in 0.01f..0.72f
        val hasTelecomCellLineContext = Regex(
            "\\b(phone|mobile|network|signal|wireless)\\s+cell\\s+line\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(working)
        val hasCulinaryDressingContext = Regex(
            "\\b(salad|french|italian|ranch|window)\\s+dress(?:ing|in)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(working)

        for (rule in phoneticRules) {
            val match = rule.pattern.find(working)
            if (match != null) {
                val blockedByTelecomGuard = rule.canonicalLabel == "saline" && hasTelecomCellLineContext
                val blockedByNonMedicalDressingGuard = rule.canonicalLabel == "dressing" && hasCulinaryDressingContext
                val shouldApply = !blockedByTelecomGuard &&
                    !blockedByNonMedicalDressingGuard &&
                    (!rule.requiresMedicalContextIfConfident || hasMedicalContext || lowConfidence)
                if (shouldApply) {
                    val heard = match.value
                    val replacementText = if (heard.lowercase(Locale.US).startsWith("normal ")) {
                        "normal ${rule.replacement}"
                    } else {
                        rule.replacement
                    }
                    working = rule.pattern.replace(working, replacementText)
                    corrections.add("$heard -> ${rule.canonicalLabel}")
                    if (lowConfidence || rule.requiresMedicalContextIfConfident) {
                        uncertain.add(
                            UncertainTermHighlight(
                                heardText = heard,
                                suggestedText = rule.canonicalLabel,
                                reason = if (lowConfidence) "Low speech confidence" else "Medical phonetic match"
                            )
                        )
                    }
                }
            }
        }

        // Normalize attached dosage units (500mg -> 500 mg) and temperatures (98.6f -> 98.6 °F) without altering numeric values
        working = normalizeDosageAndTemperatureUnits(working, corrections)

        // Check n-best hypotheses for wound-care terms or conflicting medication candidates without silently overwriting
        if (nbestMatches.size > 1) {
            val topLower = working.lowercase(Locale.US)
            val topMeds = trackableMedications.filter { topLower.contains(it) }
            for (alt in nbestMatches.drop(1)) {
                val altLower = alt.lowercase(Locale.US)
                val altMeds = trackableMedications.filter { altLower.contains(it) }
                val conflictingAltMed = altMeds.firstOrNull { it !in topMeds }
                if (conflictingAltMed != null && topMeds.isNotEmpty()) {
                    val primaryMed = topMeds.first()
                    if (uncertain.none { it.suggestedText.equals(conflictingAltMed, ignoreCase = true) }) {
                        uncertain.add(
                            UncertainTermHighlight(
                                heardText = primaryMed,
                                suggestedText = conflictingAltMed,
                                reason = "Competing medication candidate in alternate ASR hypothesis — confirm before saving"
                            )
                        )
                    }
                }
                for (vocab in woundCareVocabulary) {
                    if (altLower.contains(vocab) && !topLower.contains(vocab)) {
                        if (uncertain.none { it.suggestedText.equals(vocab, ignoreCase = true) }) {
                            uncertain.add(
                                UncertainTermHighlight(
                                    heardText = vocab,
                                    suggestedText = vocab,
                                    reason = "Alternate recognition candidate"
                                )
                            )
                        }
                    }
                }
            }
        }

        // Flag low-confidence key medical terms even when matched directly so user verifies before saving
        val score = confidenceScore
        if (score != null && score < 0.72f) {
            val workingLower = working.lowercase(Locale.US)
            val pct = (score * 100f).toInt()
            for (vocab in woundCareVocabulary) {
                if (workingLower.contains(vocab) && uncertain.none { it.suggestedText.equals(vocab, ignoreCase = true) }) {
                    uncertain.add(
                        UncertainTermHighlight(
                            heardText = vocab,
                            suggestedText = vocab,
                            reason = "Confirm term (confidence $pct%)"
                        )
                    )
                }
            }
        }

        if (applyPunctuationAndCleanup) {
            working = applyNaturalPunctuation(working)
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        return SpeechPostProcessResult(
            rawTranscript = trimmedRaw,
            cleanedTranscript = working,
            uncertainTerms = uncertain.distinctBy { it.suggestedText.lowercase(Locale.US) },
            appliedVocabularyCorrections = corrections.distinct(),
            processingTimeMs = elapsedMs
        )
    }

    private fun normalizeDosageAndTemperatureUnits(
        text: String,
        corrections: MutableList<String>
    ): String {
        var result = dosageUnitRegex.replace(text) { m ->
            val number = m.groupValues[1]
            val unit = m.groupValues[2].lowercase(Locale.US)
            val formatted = "$number $unit"
            if (m.value != formatted) {
                corrections.add("${m.value} -> $formatted")
            }
            formatted
        }
        result = fahrenheitUnitRegex.replace(result) { m ->
            val whole = m.groupValues[1]
            val frac = m.groupValues[2]
            val formatted = "$whole$frac °F"
            if (m.value != formatted) {
                corrections.add("${m.value} -> $formatted")
            }
            formatted
        }
        result = celsiusUnitRegex.replace(result) { m ->
            val whole = m.groupValues[1]
            val frac = m.groupValues[2]
            val formatted = "$whole$frac °C"
            if (m.value != formatted) {
                corrections.add("${m.value} -> $formatted")
            }
            formatted
        }
        return result
    }

    fun containsNegationCue(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        return Regex("\\b(no|not|without|never|none|nahi|nahin|illa|illai)\\b").containsMatchIn(lower) ||
            listOf("ಇಲ್ಲ", "ವಿಲ್ಲ", "नहीं", "नाही", "नाहीं").any { text.contains(it) }
    }

    private fun applyNaturalPunctuation(text: String): String {
        var compact = text.trim()
            .replace(Regex("\\s+([,.!?।])"), "$1")
            .replace(Regex("\\s+"), " ")
        if (compact.isEmpty()) return compact

        val rawWordCount = compact.split(Regex("\\s+")).count { it.isNotBlank() }
        if (rawWordCount >= 7 && !compact.contains(',') && !compact.contains(';') && !compact.contains('.')) {
            compact = compact.replaceFirst(
                Regex("\\s+(however|otherwise|also|and then|just use)\\s+", RegexOption.IGNORE_CASE),
                ", $1 "
            )
        }

        val chars = compact.toCharArray()
        var capitalizeNext = true
        for (i in chars.indices) {
            val ch = chars[i]
            if (capitalizeNext && ch.isLetter()) {
                chars[i] = ch.uppercaseChar()
                capitalizeNext = false
            } else if (ch == '.' || ch == '!' || ch == '?' || ch == '।') {
                capitalizeNext = true
            } else if (!ch.isWhitespace()) {
                capitalizeNext = false
            }
        }
        val capitalized = String(chars)

        val lastChar = capitalized.last()
        val hasTerminalPunctuation = lastChar == '.' || lastChar == '?' || lastChar == '!' || lastChar == '।'
        if (hasTerminalPunctuation) return capitalized

        val wordCount = capitalized.split(Regex("\\s+")).count { it.isNotBlank() }
        if (wordCount < 3) return capitalized

        val lower = capitalized.lowercase(Locale.US)
        val looksLikeQuestion = questionStarters.any { lower.startsWith(it) || lower.contains(" $it") || lower.contains(it.trim()) && (it == "ಇದೆಯಾ" || it == "ದೆಯಾ") } ||
            lower.endsWith(" madbeku") || lower.endsWith(" madbeka") || lower.endsWith(" madona") ||
            lower.endsWith(" togo") || lower.endsWith(" kya") ||
            (lower.endsWith(" hai") && lower.contains("kab ")) ||
            lower.contains(" का ") || lower.contains("भेटावे") || lower.contains("बदलावी")
        return if (looksLikeQuestion) "$capitalized?" else "$capitalized."
    }
}
