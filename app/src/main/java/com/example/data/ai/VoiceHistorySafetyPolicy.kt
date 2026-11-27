package com.example.data.ai

import com.example.data.model.VoiceMessage
import com.example.data.model.VoiceRole

/** Fail-closed projection for persisted history. Legacy assistant records have no validation proof. */
object VoiceHistorySafetyPolicy {
    const val UNVERIFIED_PLACEHOLDER =
        "Earlier assistant response hidden because it cannot be verified against your current care plan."

    fun maySpeak(isSafeNonClinicalReply: Boolean, clinicalEvidenceCurrentlyEligible: Boolean): Boolean =
        isSafeNonClinicalReply || clinicalEvidenceCurrentlyEligible

    fun project(
        messages: List<VoiceMessage>,
        expectedPatientUid: String,
        allowClinicalContent: Boolean,
        safeNonClinicalReplies: Set<String>,
        isCurrentEvidenceSupported: (message: VoiceMessage, precedingQuestion: String) -> Boolean
    ): List<VoiceMessage> {
        var precedingQuestion = ""
        return messages.filter { it.historyOwnerUid == expectedPatientUid }.map { message ->
            if (message.roleEnum() == VoiceRole.USER) {
                precedingQuestion = message.text
                message
            } else if (message.text.trim() in safeNonClinicalReplies) {
                message
            } else if (allowClinicalContent && isCurrentEvidenceSupported(message, precedingQuestion)) {
                message
            } else {
                message.copy(text = UNVERIFIED_PLACEHOLDER, clinicalEvidenceId = "")
            }
        }
    }
}
