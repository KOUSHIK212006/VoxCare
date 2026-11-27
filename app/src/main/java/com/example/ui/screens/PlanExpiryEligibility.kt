package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.model.CarePlanMeta
import kotlinx.coroutines.delay

/** Fail-closed screen gate. A single timer invalidates an open screen at plan expiry. */
@Composable
internal fun rememberPlanInstructionEligibility(
    meta: CarePlanMeta?,
    hasValidatedInternet: Boolean,
    isUsingOfflineCache: Boolean = false,
    isServerConfirmed: Boolean = false
): Boolean {
    val expiresAtMillis = meta?.expiresAt?.toDate()?.time
    var expiryReached by remember(expiresAtMillis) {
        mutableStateOf(expiresAtMillis?.let { it <= System.currentTimeMillis() } ?: false)
    }
    LaunchedEffect(expiresAtMillis) {
        val expiry = expiresAtMillis ?: return@LaunchedEffect
        val remaining = expiry - System.currentTimeMillis()
        if (remaining > 0) delay(remaining)
        expiryReached = true
    }
    return hasValidatedInternet && !isUsingOfflineCache && isServerConfirmed && !expiryReached &&
        meta?.isEligibleForPatientInstructions() == true
}
