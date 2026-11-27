package com.example.data.ai

import org.json.JSONObject
import org.json.JSONTokener

/**
 * Provider-independent fail-closed contract for patient-specific AI answers.
 * Answers are released only as exact clinician-approved source text. Providers may not
 * paraphrase, infer, or add connective clinical claims that cannot be checked locally.
 */
object ClinicalResponseValidator {
    data class Evidence(val id: String, val text: String)
    data class ValidatedResponse(val text: String, val evidenceIds: List<String>)

    fun validate(raw: String, evidence: List<Evidence>): ValidatedResponse? = runCatching {
        val tokener = JSONTokener(raw)
        val parsed = tokener.nextValue()
        if (tokener.nextClean().code != 0) return null
        val root = parsed as? JSONObject ?: return null
        if (root.length() != 2 || !root.has("answer") || !root.has("evidence")) return null
        val answer = root.optString("answer", "").trim()
        val refs = root.optJSONArray("evidence") ?: return null
        if (answer.isBlank() || refs.length() != 1) return null

        val byId = evidence.filter { it.id.isNotBlank() && it.text.isNotBlank() }.associateBy { it.id }
        val evidenceTexts = ArrayList<String>(refs.length())
        val evidenceIds = ArrayList<String>(refs.length())
        for (i in 0 until refs.length()) {
            val ref = refs.optJSONObject(i) ?: return null
            if (ref.length() != 2 || !ref.has("source_id") || !ref.has("quote")) return null
            val id = ref.optString("source_id", "")
            val quote = ref.optString("quote", "").trim()
            val source = byId[id]?.text ?: return null
            if (quote.isBlank() || quote != source) return null
            evidenceTexts += quote
            evidenceIds += id
        }
        if (answer != evidenceTexts.single()) return null
        ValidatedResponse(answer, evidenceIds.distinct())
    }.getOrNull()
}
