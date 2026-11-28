package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.UiState
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors

enum class TimelineCategory(val label: String) {
    ALL("All"),
    CARE_STEPS("Care Steps"),
    MEDICATIONS("Medications"),
    VOICE_NOTES("Voice Notes"),
    JOURNAL("Journal"),
    REMINDERS("Reminders"),
    APPOINTMENTS("Appointments")
}

private data class TimelineEvent(
    val id: String,
    val category: TimelineCategory,
    val title: String,
    val subtitle: String,
    val timeLabel: String,
    val statusLabel: String,
    val originLabel: String,
    val isClinicianVerified: Boolean,
    val sortTimestampMillis: Long = 0L,
    val isUrgent: Boolean = false,
    val isDone: Boolean = false,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryTimelineScreen(
    language: VoxLanguage,
    carePlanMetaState: UiState<CarePlanMeta?>,
    careStepsState: UiState<List<CareStep>>,
    journalState: UiState<List<JournalEntry>>,
    remindersState: UiState<List<CareReminder>>,
    onBack: () -> Unit,
    voiceNotesState: UiState<List<VoiceNote>> = UiState.Success(emptyList()),
    medicationsState: UiState<List<MedicationInstruction>> = UiState.Success(emptyList()),
    carePlanVersionsState: UiState<List<CarePlanVersionRecord>> = UiState.Success(emptyList()),
    hasValidatedInternet: Boolean = false,
    isUsingOfflineCache: Boolean = false,
    isServerConfirmed: Boolean = false
) {
    BackHandler { onBack() }

    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var selectedCategory by remember { mutableStateOf(TimelineCategory.ALL) }

    val meta = (carePlanMetaState as? UiState.Success)?.data
    val steps = (careStepsState as? UiState.Success)?.data.orEmpty()
    val journal = (journalState as? UiState.Success)?.data.orEmpty()
    val reminders = (remindersState as? UiState.Success)?.data.orEmpty()
    val voiceNotes = (voiceNotesState as? UiState.Success)?.data.orEmpty()
    val medications = (medicationsState as? UiState.Success)?.data.orEmpty()
    val versions = (carePlanVersionsState as? UiState.Success)?.data.orEmpty()
    val currentPlanEligible = rememberPlanInstructionEligibility(meta, hasValidatedInternet, isUsingOfflineCache, isServerConfirmed)
    val eligibleMedications = if (currentPlanEligible) medications else emptyList()

    val events = remember(language, meta, currentPlanEligible, steps, journal, reminders, voiceNotes, eligibleMedications, versions) {
        buildList {
            if (currentPlanEligible && meta != null && meta.nextAppointmentTitle.isNotBlank()) {
                add(
                    TimelineEvent(
                        id = "appt_next",
                        category = TimelineCategory.APPOINTMENTS,
                        title = meta.nextAppointmentTitle,
                        subtitle = "${meta.clinicianName} · ${meta.clinicName}",
                        timeLabel = meta.nextAppointmentDateTime,
                        statusLabel = "Upcoming Visit",
                        originLabel = if (meta.clinicianVerified) "Clinician-Verified" else "Plan Schedule",
                        isClinicianVerified = meta.clinicianVerified,
                        sortTimestampMillis = meta.updatedAt?.toDate()?.time ?: Long.MAX_VALUE / 2,
                        icon = Icons.Rounded.CalendarMonth
                    )
                )
            }
            versions.forEach { ver ->
                add(
                    TimelineEvent(
                        id = "ver_${ver.id}",
                        category = TimelineCategory.CARE_STEPS,
                        title = "${ver.planTitle} (${ver.planVersion})",
                        subtitle = "${ver.clinicianName} · ${ver.clinicName} · ${ver.summaryNote.ifBlank { ver.statusEnum().label }}",
                        timeLabel = ver.createdAtLabel,
                        statusLabel = "Plan ${ver.statusEnum().label}",
                        originLabel = "Historical record",
                        isClinicianVerified = false,
                        sortTimestampMillis = ver.createdAt?.toDate()?.time ?: 0L,
                        icon = Icons.Rounded.History
                    )
                )
            }
            (if (currentPlanEligible) steps else emptyList()).forEach { step ->
                add(
                    TimelineEvent(
                        id = "step_${step.id}",
                        category = TimelineCategory.CARE_STEPS,
                        title = step.title,
                        subtitle = step.localizedInstruction(language),
                        timeLabel = "${step.scheduledDateLabel} · ${step.scheduledTimeLabel}",
                        statusLabel = if (step.completed) strings.completedLabel else "Scheduled Step",
                        originLabel = if (meta?.clinicianVerified == true) "Clinician-Verified" else "Care Plan Step",
                        isClinicianVerified = meta?.clinicianVerified == true,
                        sortTimestampMillis = step.updatedAt?.toDate()?.time ?: 0L,
                        isDone = step.completed,
                        icon = if (step.completed) Icons.Rounded.CheckCircle else Icons.Rounded.MedicalServices
                    )
                )
            }
            eligibleMedications.forEach { med ->
                val verified = med.verificationStatusEnum() == MedicationVerificationStatus.CLINICIAN_VERIFIED && !med.revoked
                add(
                    TimelineEvent(
                        id = "med_${med.id}",
                        category = TimelineCategory.MEDICATIONS,
                        title = "${med.medicationName} ${med.clinicianApprovedDosage}".trim(),
                        subtitle = buildString {
                            if (med.clinicianApprovedFrequency.isNotBlank()) {
                                append(med.clinicianApprovedFrequency)
                            } else {
                                append("Mentioned without verified Rx dosage")
                            }
                            if (med.prescribingClinician.isNotBlank()) {
                                append(" · ${med.prescribingClinician}")
                            }
                        },
                        timeLabel = med.endDate.ifBlank { med.sourceNoteOrPrescriptionRef.ifBlank { "Medication" } },
                        statusLabel = if (med.revoked) "Revoked Rx" else med.verificationStatusEnum().displayLabel,
                        originLabel = if (verified) "Clinician-Verified" else "Patient-Reported",
                        isClinicianVerified = verified,
                        sortTimestampMillis = med.updatedAt?.toDate()?.time ?: 0L,
                        isUrgent = med.revoked,
                        icon = Icons.Rounded.Medication
                    )
                )
            }
            voiceNotes.forEach { note ->
                val isDocAdvice = note.categoryEnum() == NoteCategory.DOCTOR_ADVICE
                add(
                    TimelineEvent(
                        id = "note_${note.id}",
                        category = TimelineCategory.VOICE_NOTES,
                        title = if (isDocAdvice) "Doctor's Advice Note" else "Patient Voice Note",
                        subtitle = note.effectiveSummary(),
                        timeLabel = note.recordedAtLabel,
                        statusLabel = if (note.clinicianVerified) "Verified Note" else note.speakerRoleEnum().displayLabel,
                        originLabel = if (note.clinicianVerified) "Clinician-Verified" else "Patient-Reported",
                        isClinicianVerified = note.clinicianVerified,
                        sortTimestampMillis = note.createdAtMillis,
                        isUrgent = note.concerningFlag,
                        icon = Icons.Rounded.GraphicEq
                    )
                )
            }
            journal.forEach { entry ->
                add(
                    TimelineEvent(
                        id = "journal_${entry.id}",
                        category = TimelineCategory.JOURNAL,
                        title = entry.title,
                        subtitle = buildString {
                            append(entry.notes)
                            if (entry.symptoms.isNotBlank()) {
                                append(" · Symptoms: ")
                                append(entry.symptoms)
                            }
                        },
                        timeLabel = entry.recordedAtLabel,
                        statusLabel = if (entry.concerningFlag) "Symptom Alert" else entry.activityType,
                        originLabel = "Patient-Reported",
                        isClinicianVerified = false,
                        sortTimestampMillis = entry.createdAt?.toDate()?.time ?: 0L,
                        isUrgent = entry.concerningFlag,
                        icon = if (entry.concerningFlag) Icons.Rounded.WarningAmber else Icons.Rounded.Book
                    )
                )
            }
            reminders.forEach { rem ->
                val linkedMedVerified = rem.prescriptionSource.isNotBlank() && rem.medicationId.isNotBlank()
                add(
                    TimelineEvent(
                        id = "rem_${rem.id}",
                        category = TimelineCategory.REMINDERS,
                        title = rem.title,
                        subtitle = rem.description.ifBlank { "Scheduled care reminder" },
                        timeLabel = "${rem.dateLabel} · ${rem.formattedTime()}",
                        statusLabel = when {
                            rem.completed -> strings.completedLabel
                            rem.enabled -> "Active Reminder"
                            else -> "Paused"
                        },
                        originLabel = if (linkedMedVerified) "Clinician-Verified" else "Scheduled Reminder",
                        isClinicianVerified = linkedMedVerified,
                        sortTimestampMillis = rem.updatedAt?.toDate()?.time ?: 0L,
                        isDone = rem.completed,
                        icon = Icons.Rounded.Alarm
                    )
                )
            }
        }.sortedByDescending { it.sortTimestampMillis }
    }

    val filteredEvents = remember(events, selectedCategory) {
        if (selectedCategory == TimelineCategory.ALL) {
            events
        } else {
            events.filter { it.category == selectedCategory }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.timelineTitle, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("timeline_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .testTag("timeline_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TimelineCategory.entries) { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category.label) },
                                modifier = Modifier.testTag("timeline_filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredEvents.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "No items in this category",
                            subtitle = "Care steps, medications, voice notes, journal logs, reminders, and follow-up visits will appear here."
                        )
                    }
                } else {
                    items(filteredEvents, key = { it.id }) { event ->
                        val badgeBg = when {
                            event.isUrgent -> semantic.emergencyContainer
                            event.isDone -> semantic.successContainer
                            else -> semantic.softBlueTint
                        }
                        val badgeFg = when {
                            event.isUrgent -> semantic.onEmergencyContainer
                            event.isDone -> semantic.onSuccessContainer
                            else -> semantic.headingColor
                        }
                        VoxCard(
                            borderColor = if (event.isUrgent) semantic.emergency else MaterialTheme.colorScheme.outline
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadgePill(
                                    icon = event.icon,
                                    label = event.statusLabel,
                                    containerColor = badgeBg,
                                    contentColor = badgeFg
                                )
                                Text(
                                    text = event.timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBadgePill(
                                icon = if (event.isClinicianVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
                                label = event.originLabel,
                                containerColor = if (event.isClinicianVerified) {
                                    semantic.successContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (event.isClinicianVerified) {
                                    semantic.onSuccessContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.testTag("timeline_origin_badge_${event.id}")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = event.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
