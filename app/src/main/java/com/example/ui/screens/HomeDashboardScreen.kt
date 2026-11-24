package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.config.VoxConfigReport
import com.example.data.local.OfflinePlanStalenessInfo
import com.example.data.local.OfflinePlanStalenessStatus
import com.example.data.model.CarePlanMeta
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.OfflineCarePlanSnapshot
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.OfflineCacheBanner
import com.example.ui.components.SampleDataNoticeChip
import com.example.ui.components.VoiceWaveformCanvas
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.voice.VoiceEngineState
import java.util.Calendar

@Composable
fun HomeDashboardScreen(
    language: VoxLanguage,
    profileState: UiState<PatientProfile?>,
    carePlanMetaState: UiState<CarePlanMeta?>,
    careStepsState: UiState<List<CareStep>>,
    remindersState: UiState<List<CareReminder>>,
    offlineSnapshot: OfflineCarePlanSnapshot?,
    isUsingOfflineCache: Boolean,
    voiceEngineState: VoiceEngineState = VoiceEngineState.IDLE,
    rmsLevel: Float = 0f,
    conditionReminderDismissed: Boolean = false,
    onDismissConditionReminder: () -> Unit = {},
    onOpenManageConditions: () -> Unit = {},
    onOpenVoiceAssistant: () -> Unit,
    onOpenCarePlan: () -> Unit,
    onOpenVoiceNotes: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenNearbyCare: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEmergencyHelp: () -> Unit,
    offlineStaleness: OfflinePlanStalenessInfo? = null,
    configReport: VoxConfigReport? = null,
    onOpenIntegrationStatus: () -> Unit = {}
) {
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    val profile = (profileState as? UiState.Success)?.data
    val meta = (carePlanMetaState as? UiState.Success)?.data ?: offlineSnapshot?.meta
    val steps = (careStepsState as? UiState.Success)?.data ?: offlineSnapshot?.steps.orEmpty()
    val reminders = (remindersState as? UiState.Success)?.data.orEmpty()

    val greetingPrefix = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> strings.goodMorning
        in 12..16 -> strings.goodAfternoon
        else -> strings.goodEvening
    }
    val patientName = profile?.patientName?.ifBlank { "Friend" } ?: "Friend"
    val initials = patientName.trim()
        .split(Regex("\\s+"))
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "VC" }

    val completedCount = steps.count { it.completed }
    val totalSteps = steps.size.coerceAtLeast(1)
    val progressRatio = if (steps.isEmpty()) 0f else completedCount / totalSteps.toFloat()
    val nextReminder = reminders.firstOrNull { it.enabled && !it.completed }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("home_dashboard_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Greeting & Profile Header + Quick Settings & Urgent Help
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(semantic.midnightNavy)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.onMidnightNavy,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$greetingPrefix, $patientName",
                            style = MaterialTheme.typography.titleLarge,
                            color = semantic.headingColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = profile?.activeConditionSummary(strings.todayCareOverview)
                                ?: strings.todayCareOverview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = onOpenEmergencyHelp,
                        shape = RoundedCornerShape(99.dp),
                        color = semantic.emergencyContainer,
                        border = BorderStroke(1.dp, semantic.emergency.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_emergency_help_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = strings.emergencyHelpTitle,
                                tint = semantic.emergency,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "SOS",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.onEmergencyContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.settingsTitle,
                            tint = semantic.headingColor
                        )
                    }
                }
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
                            .testTag("home_staleness_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Offline plan staleness notice",
                                tint = if (isOutdated) semantic.emergency else semantic.warning
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isOutdated) {
                                    "Offline plan is ${offlineStaleness.ageHours}h old (>72h). Connect to verify updates."
                                } else {
                                    "Offline plan synced ${offlineStaleness.ageHours}h ago (>24h). Reconnect to check updates."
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
                            .testTag("home_revoked_plan_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Care plan revoked alert",
                                tint = semantic.emergency
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Care plan REVOKED by clinician. Contact your clinic directly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onEmergencyContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                item {
                    LocalizationFallbackBanner(language = language)
                }
            }

            if (meta?.sampleData != false) {
                item {
                    SampleDataNoticeChip(label = strings.sampleDataBanner)
                }
            }

            if (configReport != null && configReport.hasPlaceholderFirebase) {
                item {
                    Surface(
                        onClick = onOpenIntegrationStatus,
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.warningContainer,
                        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("home_unconfigured_firebase_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Cloud setup notice",
                                tint = semantic.onWarningContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Placeholder cloud config detected. Tap to view Integration Status.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = semantic.onWarningContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (profile != null && profile.parsedConditions().isEmpty() && !conditionReminderDismissed) {
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.testTag("home_optional_conditions_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add health focus (optional)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.headingColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "You can list recovery focus areas or conditions anytime in Profile or Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onSoftBlue
                                )
                            }
                            androidx.compose.material3.TextButton(
                                onClick = onOpenManageConditions,
                                modifier = Modifier.testTag("home_add_conditions_button")
                            ) {
                                Text("Add")
                            }
                            androidx.compose.material3.TextButton(
                                onClick = onDismissConditionReminder,
                                modifier = Modifier.testTag("home_dismiss_conditions_button")
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // 2. Prominent Voice Assistant Interaction Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 2.dp,
                    onClick = onOpenVoiceAssistant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_voice_assistant_card")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = strings.tapToAskVoice,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.speakWithVoxCare,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.speakWithVoxCareSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VoiceWaveformCanvas(
                                isActive = voiceEngineState == VoiceEngineState.LISTENING ||
                                    voiceEngineState == VoiceEngineState.SPEAKING,
                                rmsLevel = rmsLevel,
                                barColor = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.White
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.tapToAskVoice,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Four Simple Feature Shortcuts (Care Plan, Voice Notes, Reminders, Nearby Care)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HomeShortcutTile(
                            icon = Icons.Rounded.Checklist,
                            label = strings.quickCarePlan,
                            onClick = onOpenCarePlan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_care_plan")
                        )
                        HomeShortcutTile(
                            icon = Icons.Rounded.GraphicEq,
                            label = strings.quickVoiceNotes,
                            onClick = onOpenVoiceNotes,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_voice_notes")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HomeShortcutTile(
                            icon = Icons.Rounded.NotificationsActive,
                            label = strings.quickReminders,
                            onClick = onOpenReminders,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_reminders")
                        )
                        HomeShortcutTile(
                            icon = Icons.Rounded.LocalHospital,
                            label = strings.quickNearbyCare,
                            onClick = onOpenNearbyCare,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_nearby_care")
                        )
                    }
                }
            }

            // 4. Compact Upcoming Reminder
            item {
                VoxCard(
                    onClick = onOpenReminders,
                    modifier = Modifier.testTag("home_next_reminder_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(semantic.softBlueTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = semantic.headingColor
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.nextReminderTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = nextReminder?.title ?: "No active reminders",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = nextReminder?.let { "${it.dateLabel} · ${it.formattedTime()}" }
                                    ?: "Tap to schedule a reminder",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 5. Small Care-Plan Progress Indicator
            if (careStepsState is UiState.Loading && steps.isEmpty()) {
                item { LoadingStateBox() }
            } else if (careStepsState is UiState.Error && steps.isEmpty()) {
                item { ErrorStateCard(message = careStepsState.message) }
            } else {
                item {
                    VoxCard(
                        onClick = onOpenCarePlan,
                        modifier = Modifier.testTag("home_care_progress_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.carePlanProgressTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor
                            )
                            Text(
                                text = "$completedCount / ${steps.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = semantic.softBlueTint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeShortcutTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .heightIn(min = 74.dp)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(semantic.softBlueTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = semantic.headingColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
