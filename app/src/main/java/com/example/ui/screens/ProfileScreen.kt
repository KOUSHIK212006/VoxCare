package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PatientCondition
import com.example.data.model.PatientProfile
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.ConditionManagerDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.fontFamilyForScript

@Composable
fun ProfileScreen(
    language: VoxLanguage,
    profileState: UiState<PatientProfile?>,
    userEmail: String,
    onOpenSettings: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenJournal: () -> Unit = {},
    onOpenClinicianPortal: () -> Unit = {},
    onOpenSharingCaregiver: () -> Unit = {},
    onOpenTimeline: () -> Unit = {},
    onUpdateConditions: (List<PatientCondition>, Boolean) -> Unit = { _, _ -> },
    onResetDemoData: () -> Unit,
    onLoadHackathonDemo: (Boolean) -> Unit = { onResetDemoData() },
    onSignOut: () -> Unit
) {
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var showConditionsDialog by remember { mutableStateOf(false) }
    var showDemoDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("profile_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.profileTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = semantic.headingColor
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("profile_settings_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.settingsTitle,
                            tint = semantic.headingColor
                        )
                    }
                }
            }

            if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                item {
                    LocalizationFallbackBanner(language = language)
                }
            }

            when (profileState) {
                is UiState.Loading -> item { LoadingStateBox("Loading patient profile…") }
                is UiState.Error -> item { ErrorStateCard(profileState.message) }
                is UiState.Success -> {
                    val profile = profileState.data
                    val patientName = profile?.patientName?.ifBlank { "Patient" } ?: "Patient"
                    val initials = patientName.trim()
                        .split(Regex("\\s+"))
                        .take(2)
                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                        .joinToString("")
                        .ifBlank { "VC" }

                    // Compact Patient Identity Summary
                    item {
                        VoxCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(semantic.midnightNavy)
                                        .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semantic.onMidnightNavy,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = patientName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = profile?.activeConditionSummary("Home recovery companion")
                                            ?: "Home recovery companion",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val ageVal = profile?.ageRange.orEmpty()
                                    if (ageVal.isNotBlank()) {
                                        Text(
                                            text = "Age group: $ageVal",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val displayLang = profile?.language() ?: language
                                StatusBadgePill(
                                    icon = Icons.Rounded.Settings,
                                    label = displayLang.nativeLabel,
                                    containerColor = semantic.softBlueTint,
                                    contentColor = semantic.headingColor
                                )
                                val caregiverVal = profile?.caregiverName.orEmpty()
                                if (caregiverVal.isNotBlank()) {
                                    StatusBadgePill(
                                        icon = Icons.Rounded.Group,
                                        label = "Caregiver: $caregiverVal",
                                        containerColor = semantic.softBlueTint,
                                        contentColor = semantic.headingColor
                                    )
                                }
                            }
                        }
                    }

                    // Health Conditions & Recovery Focus Card
                    item {
                        val conditions = profile?.parsedConditions().orEmpty()
                        VoxCard(modifier = Modifier.testTag("profile_conditions_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Health Conditions & Recovery Focus",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Patient-reported unless clinically verified",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showConditionsDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("profile_manage_conditions_button")
                                ) {
                                    Text(if (conditions.isEmpty()) "Add" else "Manage (${conditions.size})")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (conditions.isEmpty()) {
                                Text(
                                    text = "No health conditions added (optional).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                conditions.forEach { cond ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cond.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = semantic.headingColor
                                            )
                                            if (cond.description.isNotBlank()) {
                                                Text(
                                                    text = cond.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (cond.active) "Active · Patient-reported" else "Paused",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cond.active) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Prominent Settings Entry Card
                    item {
                        Button(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("profile_open_settings_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${strings.openSettingsLabel} (Language, Voice, Privacy, Accessibility)",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }

                    // Care Team & Recovery Tools Navigation
                    item {
                        VoxCard(
                            containerColor = semantic.softBlueTint,
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        ) {
                            Text(
                                text = "Care Team & Recovery Records",
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onOpenClinicianPortal,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_open_clinician_button")
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${strings.openClinicianMode} (Care Plan Editor)")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenSharingCaregiver,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_open_sharing_button")
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${strings.caregiverAccessTitle} & Audit Log")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenJournal,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_open_journal_button")
                            ) {
                                Icon(Icons.Rounded.Book, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Photo Care Journal")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenTimeline,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_open_timeline_button")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.timelineTitle)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenReminders,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_manage_reminders_button")
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.remindersTitle)
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { showDemoDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("profile_reset_demo_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Demo Presentation Mode")
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = semantic.emergency
                            ),
                            border = BorderStroke(1.dp, semantic.emergency),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("profile_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.signOutLabel)
                        }
                    }
                }
            }
        }
    }

    if (showConditionsDialog) {
        val currentConditions = (profileState as? UiState.Success)?.data?.parsedConditions().orEmpty()
        ConditionManagerDialog(
            initialConditions = currentConditions,
            onDismiss = { showConditionsDialog = false },
            onSave = { updated, skipped ->
                showConditionsDialog = false
                onUpdateConditions(updated, skipped)
            }
        )
    }

    if (showDemoDialog) {
        AlertDialog(
            onDismissRequest = { showDemoDialog = false },
            title = { Text("Demo Presentation Mode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.warningContainer
                    ) {
                        Text(
                            text = "Fictional data only",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = semantic.onWarningContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "Load a coherent walkthrough with a sample knee-recovery plan, bilingual notes, reminders, and care history. Existing clinical verification safeguards remain active."
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDemoDialog = false
                        onLoadHackathonDemo(true)
                    },
                    modifier = Modifier.testTag("demo_dialog_load_full_button")
                ) {
                    Text("Load + 3 Conditions")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { showDemoDialog = false },
                        modifier = Modifier.testTag("demo_dialog_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    OutlinedButton(
                        onClick = {
                            showDemoDialog = false
                            onLoadHackathonDemo(false)
                        },
                        modifier = Modifier.testTag("demo_dialog_load_plan_button")
                    ) {
                        Text("Reset Plan Only")
                    }
                }
            }
        )
    }
}
