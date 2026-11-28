package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflinePlanStalenessInfo
import com.example.data.local.OfflinePlanStalenessStatus
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareStep
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.OfflineCarePlanSnapshot
import com.example.data.model.PlanStatus
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.OfflineCacheBanner
import com.example.ui.components.SampleDataNoticeChip
import com.example.ui.components.SearchableLanguagePickerSheet
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.voxMedicalInstructionStyle
import com.example.voice.VoiceEngineState

@Composable
fun CarePlanScreen(
    language: VoxLanguage,
    largeText: Boolean,
    onSelectLanguage: (VoxLanguage) -> Unit,
    carePlanMetaState: UiState<CarePlanMeta?>,
    careStepsState: UiState<List<CareStep>>,
    offlineSnapshot: OfflineCarePlanSnapshot?,
    isUsingOfflineCache: Boolean,
    hasValidatedInternet: Boolean = false,
    isServerConfirmed: Boolean = false,
    voiceEngineState: VoiceEngineState,
    activePlayingStepId: String?,
    onToggleStepCompleted: (CareStep) -> Unit,
    onPlayOrStopStep: (CareStep) -> Unit,
    onOpenClinicianPortal: () -> Unit,
    onOpenSharePlan: () -> Unit,
    medicationsState: UiState<List<MedicationInstruction>> = UiState.Success(emptyList()),
    carePlanVersionsState: UiState<List<CarePlanVersionRecord>> = UiState.Success(emptyList()),
    offlineStaleness: OfflinePlanStalenessInfo? = null,
    onConfirmMedicationUnderstood: (medicationId: String, understood: Boolean) -> Unit = { _, _ -> },
    onScheduleMedicationReminder: (MedicationInstruction) -> Unit = {}
) {
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showVersionHistoryDialog by remember { mutableStateOf(false) }

    val meta = (carePlanMetaState as? UiState.Success)?.data ?: offlineSnapshot?.meta
    val clinicalPlanEligible = rememberPlanInstructionEligibility(meta, hasValidatedInternet, isUsingOfflineCache, isServerConfirmed)
    val effectiveStepsState = when {
        careStepsState is UiState.Success -> careStepsState
        offlineSnapshot != null && (careStepsState is UiState.Error || isUsingOfflineCache) ->
            UiState.Success(offlineSnapshot.steps)
        else -> careStepsState
    }
    val medications = if (clinicalPlanEligible) (medicationsState as? UiState.Success)?.data.orEmpty() else emptyList()
    val versions = (carePlanVersionsState as? UiState.Success)?.data.orEmpty()
    val verifiedMeds = medications.filter {
        !it.revoked && it.verificationStatusEnum() == MedicationVerificationStatus.CLINICIAN_VERIFIED
    }
    val unverifiedOrRevokedMeds = medications.filter {
        it.revoked || it.verificationStatusEnum() != MedicationVerificationStatus.CLINICIAN_VERIFIED
    }
    val instructionStyle = voxMedicalInstructionStyle(language = language, largeText = largeText)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("care_plan_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = strings.carePlanTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = semantic.headingColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.carePlanDisclaimer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isUsingOfflineCache && offlineSnapshot != null) {
                item {
                    OfflineCacheBanner(
                        lastSyncedLabel = offlineSnapshot.lastSyncedLabel,
                        prefix = strings.offlineCacheBanner
                    )
                }
            }

            if (offlineStaleness != null && offlineStaleness.status != OfflinePlanStalenessStatus.FRESH) {
                item {
                    val isOutdated = offlineStaleness.status == OfflinePlanStalenessStatus.OUTDATED_OVER_72H
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isOutdated) semantic.emergencyContainer else semantic.warningContainer,
                        border = BorderStroke(1.dp, if (isOutdated) semantic.emergency else semantic.warning),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(
                                if (isOutdated) "care_plan_staleness_outdated_banner"
                                else "care_plan_staleness_warning_banner"
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Offline plan staleness warning",
                                tint = if (isOutdated) semantic.emergency else semantic.warning
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isOutdated) {
                                    "Offline plan copy is ${offlineStaleness.ageHours}h old (>72h). Connect to sync or confirm with your clinician before acting on older steps."
                                } else {
                                    "Offline copy is ${offlineStaleness.ageHours}h old (>24h). Reconnect when convenient to verify updates."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOutdated) semantic.onEmergencyContainer else semantic.onWarningContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (meta?.statusEnum() == PlanStatus.REVOKED) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = semantic.emergencyContainer,
                        border = BorderStroke(1.5.dp, semantic.emergency),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("care_plan_revoked_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = "Plan revoked alert",
                                tint = semantic.emergency
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Care plan REVOKED by ${meta.clinicianName.ifBlank { "clinician" }}. Contact your clinic directly before following or modifying instructions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onEmergencyContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (meta?.statusEnum() == PlanStatus.SUPERSEDED || meta?.statusEnum() == PlanStatus.EXPIRED) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = semantic.warningContainer,
                        border = BorderStroke(1.dp, semantic.warning),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("care_plan_stale_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = semantic.warning
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = strings.stalePlanBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onWarningContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (meta?.sampleData != false) {
                item {
                    SampleDataNoticeChip(label = strings.sampleDataBanner)
                }
            }

            if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                item {
                    LocalizationFallbackBanner(language = language)
                }
            }

            item {
                LanguageSelectorRow(
                    selectedLanguage = language,
                    onSelectLanguage = onSelectLanguage,
                    onOpenAllLanguages = { showLanguagePicker = true }
                )
            }

            // Clinician Mode & Secure Plan Share Quick Actions
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 360.dp
                    if (compact) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenClinicianPortal,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("care_plan_clinician_button")
                            ) {
                                Icon(Icons.Rounded.EditNote, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.openClinicianMode)
                            }
                            Button(
                                onClick = onOpenSharePlan,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("care_plan_share_button")
                            ) {
                                Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.sharePlanTitle)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenClinicianPortal,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("care_plan_clinician_button")
                            ) {
                                Icon(Icons.Rounded.EditNote, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.openClinicianMode)
                            }
                            Button(
                                onClick = onOpenSharePlan,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("care_plan_share_button")
                            ) {
                                Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.sharePlanTitle)
                            }
                        }
                    }
                }
            }

            if (meta != null) {
                item {
                    VoxCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Text(
                            text = meta.planTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusBadgePill(
                            icon = if (meta.clinicianVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.Info,
                            label = when {
                                meta.clinicianVerified -> "Clinician Verified · License ${meta.clinicianLicenseNumber.ifBlank { "Verified" }}"
                                meta.sampleData -> "Fictional Demo Plan · Not Clinician Verified"
                                else -> "Patient / Self-Entered Discharge Summary"
                            },
                            containerColor = if (meta.clinicianVerified) semantic.successContainer else MaterialTheme.colorScheme.surface,
                            contentColor = if (meta.clinicianVerified) semantic.onSuccessContainer else semantic.warning,
                            modifier = Modifier.testTag("care_plan_origin_badge")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusBadgePill(
                            icon = Icons.Rounded.Info,
                            label = "${strings.planVersionPrefix} ${meta.planVersion}",
                            containerColor = semantic.softBlueTint,
                            contentColor = semantic.headingColor,
                            modifier = Modifier.testTag("care_plan_version_badge")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${strings.sourcePrefix}: ${meta.clinicianName} · ${meta.clinicName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.onSoftBlue
                        )
                        Text(
                            text = "${strings.lastUpdatedPrefix}: ${meta.lastUpdatedLabel} (${meta.sourceLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (versions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { showVersionHistoryDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("care_plan_version_history_button")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Version History (${versions.size})")
                            }
                        }
                        if (offlineSnapshot != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Saved locally for offline viewing (${offlineSnapshot.lastSyncedLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.success
                            )
                        }
                    }
                }

                if (meta.aboutPlan.isNotBlank()) {
                    item {
                        VoxCard(modifier = Modifier.testTag("care_plan_about_card")) {
                            Text(
                                text = strings.aboutPlanTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = meta.aboutPlan,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (meta.warningSigns.isNotBlank()) {
                    item {
                        VoxCard(
                            containerColor = semantic.emergencyContainer,
                            borderColor = semantic.emergency.copy(alpha = 0.65f),
                            modifier = Modifier.testTag("care_plan_warning_signs_card")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = semantic.emergency
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.warningSignsTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.onEmergencyContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = meta.warningSigns,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.onEmergencyContainer
                            )
                        }
                    }
                }
            }

            // Clinician-Verified Medications Section
            if (verifiedMeds.isNotEmpty()) {
                item {
                    Text(
                        text = "Clinician-Verified Medications (${verifiedMeds.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("care_plan_verified_meds_section")
                    )
                }
                items(verifiedMeds, key = { "vmed_${it.id}" }) { med ->
                    VoxCard(
                        borderColor = semantic.success,
                        modifier = Modifier.testTag("care_plan_med_card_${med.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadgePill(
                                icon = Icons.Rounded.VerifiedUser,
                                label = "Clinician Verified Rx",
                                containerColor = semantic.successContainer,
                                contentColor = semantic.onSuccessContainer
                            )
                            if (med.endDate.isNotBlank()) {
                                Text(
                                    text = "Until ${med.endDate}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${med.medicationName} · ${med.clinicianApprovedDosage}",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Schedule: ${med.clinicianApprovedFrequency}" +
                                if (med.timingSlots.isNotEmpty()) " (${med.timingSlots.joinToString(", ")})" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Prescribed by ${med.prescribingClinician} (License ${med.clinicianLicenseNumber.ifBlank { "Verified" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (med.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = med.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onConfirmMedicationUnderstood(med.id, !med.patientUnderstood) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (med.patientUnderstood) semantic.success else MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("care_plan_confirm_med_${med.id}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (med.patientUnderstood) "Understood" else "Confirm I Understand")
                            }
                            OutlinedButton(
                                onClick = { onScheduleMedicationReminder(med) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("care_plan_remind_med_${med.id}")
                            ) {
                                Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Remind")
                            }
                        }
                    }
                }
            }

            // Unverified Voice Mentions / Revoked Medications
            if (unverifiedOrRevokedMeds.isNotEmpty()) {
                item {
                    Text(
                        text = "Unverified / Revoked Medication Mentions (${unverifiedOrRevokedMeds.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.warning,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("care_plan_unverified_meds_section")
                    )
                }
                items(unverifiedOrRevokedMeds, key = { "umed_${it.id}" }) { med ->
                    VoxCard(
                        containerColor = semantic.warningContainer,
                        borderColor = semantic.warning
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Medication, contentDescription = null, tint = semantic.warning)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = med.medicationName,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.onWarningContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (med.revoked) {
                                "REVOKED by clinician. Reminders disabled — contact clinic with questions."
                            } else {
                                "Unverified voice mention (${med.sourceNoteOrPrescriptionRef.ifBlank { "patient note" }}). Reminders cannot be scheduled until a clinician verifies dosage and schedule."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onWarningContainer
                        )
                    }
                }
            }

            if (!clinicalPlanEligible) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.warningContainer,
                        border = BorderStroke(1.dp, semantic.warning),
                        modifier = Modifier.fillMaxWidth().testTag("care_plan_instructions_blocked")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "Caution",
                                tint = semantic.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Care instructions unavailable",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.onWarningContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "This plan is missing, unverified, expired, revoked, superseded, fictional, or has an unknown status. Contact your clinician for current instructions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onWarningContainer
                                )
                            }
                        }
                    }
                }
            } else when (effectiveStepsState) {
                is UiState.Loading -> {
                    item { LoadingStateBox("Loading clinician instructions…") }
                }
                is UiState.Error -> {
                    item { ErrorStateCard(message = effectiveStepsState.message) }
                }
                is UiState.Success -> {
                    val steps = effectiveStepsState.data
                    if (steps.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.MedicalServices,
                                title = "No care plan steps yet",
                                subtitle = "Ask your healthcare team for your discharge instructions or reload the sample care plan in Profile."
                            )
                        }
                    } else {
                        items(steps, key = { it.id }) { step ->
                            val isThisSpeaking =
                                activePlayingStepId == step.id && voiceEngineState == VoiceEngineState.SPEAKING

                            VoxCard(
                                borderColor = if (step.completed) {
                                    semantic.success
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                modifier = Modifier.testTag("care_step_card_${step.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (step.completed) {
                                                        semantic.successContainer
                                                    } else {
                                                        semantic.softBlueTint
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = step.stepOrder.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (step.completed) {
                                                    semantic.success
                                                } else {
                                                    semantic.headingColor
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        StatusBadgePill(
                                            icon = if (step.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            label = step.categoryEnum().name.replace("_", " "),
                                            containerColor = if (step.completed) semantic.successContainer else semantic.softBlueTint,
                                            contentColor = if (step.completed) semantic.onSuccessContainer else semantic.headingColor
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${step.scheduledDateLabel} · ${step.scheduledTimeLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.headingColor
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = step.localizedInstruction(language),
                                    style = instructionStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${strings.sourcePrefix}: ${step.clinicianSource} · ${strings.lastUpdatedPrefix} ${step.lastUpdatedLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (step.completed && step.completedAtLabel.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = step.completedAtLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.success
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPlayOrStopStep(step) },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, semantic.headingColor.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("care_step_audio_${step.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isThisSpeaking) {
                                                Icons.Rounded.Stop
                                            } else {
                                                Icons.AutoMirrored.Rounded.VolumeUp
                                            },
                                            contentDescription = null,
                                            tint = semantic.headingColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isThisSpeaking) strings.stopAudio else strings.listenInstruction,
                                            color = semantic.headingColor
                                        )
                                    }

                                    Button(
                                        onClick = { onToggleStepCompleted(step) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (step.completed) {
                                                semantic.success
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .height(48.dp)
                                            .testTag("care_step_complete_${step.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (step.completed) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.RadioButtonUnchecked
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (step.completed) strings.completedLabel else strings.markCompleted,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVersionHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showVersionHistoryDialog = false },
            title = { Text("Care Plan Version History") },
            text = {
                Column(
                    modifier = Modifier.testTag("care_plan_version_history_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    versions.forEach { ver ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${ver.planVersion} · ${ver.statusEnum().label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.headingColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${ver.clinicianName} (${ver.createdAtLabel})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (ver.summaryNote.isNotBlank()) {
                                    Text(
                                        text = ver.summaryNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionHistoryDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showLanguagePicker) {
        SearchableLanguagePickerSheet(
            title = strings.displayLanguageLabel,
            selectedLanguage = language,
            onSelectLanguage = onSelectLanguage,
            onDismiss = { showLanguagePicker = false }
        )
    }
}
