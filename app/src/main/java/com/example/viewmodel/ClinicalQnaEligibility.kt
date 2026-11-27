package com.example.viewmodel

import com.example.data.ai.VoxAiRepository
import com.example.data.firebase.ServerConfirmedClinicalPlan

/** Clinical Q&A requires a validated network and live plan/step observations; the offline snapshot never qualifies. */
internal object ClinicalQnaEligibility {
    fun canUse(
        hasValidatedInternet: Boolean,
        isUsingOfflineCache: Boolean,
        serverPlan: ServerConfirmedClinicalPlan,
        aiRepository: VoxAiRepository,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!hasValidatedInternet || isUsingOfflineCache || !serverPlan.isServerConfirmed) return false
        return aiRepository.isEligibleClinicalPlan(serverPlan.meta, nowMillis)
    }
}
