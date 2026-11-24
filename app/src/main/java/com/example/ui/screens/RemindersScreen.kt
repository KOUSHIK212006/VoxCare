package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CareReminder
import com.example.data.model.MedicationInstruction
import com.example.data.model.ReminderType
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ReminderCalendarFilter(val label: String, val tag: String) {
    ALL("All Dates", "reminders_filter_all"),
    TODAY("Today", "reminders_filter_today"),
    UPCOMING("Upcoming", "reminders_filter_upcoming"),
    MISSED("Missed", "reminders_filter_missed")
}

private data class TimingSlotPreset(
    val label: String,
    val hour: Int,
    val minute: Int
)

private val REMINDER_TIMING_SLOTS = listOf(
    TimingSlotPreset("Morning 08:00", 8, 0),
    TimingSlotPreset("Afternoon 01:00", 13, 0),
    TimingSlotPreset("Evening 08:00", 20, 0),
    TimingSlotPreset("Bedtime 10:00", 22, 0)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    language: VoxLanguage,
    remindersState: UiState<List<CareReminder>>,
    onBack: () -> Unit,
    onAddReminder: (
        title: String,
        description: String,
        type: ReminderType,
        hourOfDay: Int,
        minute: Int,
        dateLabel: String,
        prescriptionSource: String
    ) -> Unit,
    onToggleEnabled: (CareReminder) -> Unit,
    onToggleCompleted: (CareReminder) -> Unit = {},
    onUpdateReminder: (CareReminder, String, String, Int, Int, String) -> Unit,
    onDeleteReminder: (CareReminder) -> Unit,
    onSendTestNotification: () -> Unit,
    medicationsState: UiState<List<MedicationInstruction>> = UiState.Success(emptyList()),
    onAddStructuredReminder: ((
        title: String,
        description: String,
        type: ReminderType,
        hourOfDay: Int,
        minute: Int,
        dateLabel: String,
        prescriptionSource: String,
        medicationId: String,
        scheduledDateIso: String,
        timingSlot: String
    ) -> Unit)? = null,
    onAcknowledgeMissed: (CareReminder) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<CareReminder?>(null) }
    var selectedFilter by remember { mutableStateOf(ReminderCalendarFilter.ALL) }

    val verifiedMedications = ((medicationsState as? UiState.Success)?.data.orEmpty())
        .filter { it.isSafeForScheduledReminder() }

    val nowCal = remember { Calendar.getInstance() }
    val nowHour = nowCal.get(Calendar.HOUR_OF_DAY)
    val nowMinute = nowCal.get(Calendar.MINUTE)
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.remindersTitle, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reminders_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("reminders_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addReminder)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("reminders_list"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Native Android Care Notifications",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.headingColor
                                )
                                Text(
                                    text = "Lock-screen privacy friendly local alerts. Rx reminders are strictly gated to clinician-verified prescriptions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onSoftBlue
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("reminders_grant_permission_button")
                                ) {
                                    Text("Allow Notifications")
                                }
                            }
                            OutlinedButton(
                                onClick = onSendTestNotification,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, semantic.headingColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reminders_test_notification_button")
                            ) {
                                Text("Test Alert Now", color = semantic.headingColor)
                            }
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReminderCalendarFilter.entries) { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag(filter.tag)
                            )
                        }
                    }
                }

                when (remindersState) {
                    is UiState.Loading -> item { LoadingStateBox("Loading reminders…") }
                    is UiState.Error -> item { ErrorStateCard(remindersState.message) }
                    is UiState.Success -> {
                        val reminders = remindersState.data.filter { rem ->
                            when (selectedFilter) {
                                ReminderCalendarFilter.ALL -> true
                                ReminderCalendarFilter.TODAY ->
                                    rem.scheduledDateIso.isBlank() ||
                                        rem.scheduledDateIso == todayIso ||
                                        rem.dateLabel.contains("Daily", ignoreCase = true) ||
                                        rem.dateLabel.contains("Today", ignoreCase = true)
                                ReminderCalendarFilter.UPCOMING ->
                                    !rem.completed && rem.enabled && !rem.isMissed(nowHour, nowMinute, todayIso)
                                ReminderCalendarFilter.MISSED ->
                                    rem.isMissed(nowHour, nowMinute, todayIso) && !rem.missedAcknowledged
                            }
                        }
                        if (reminders.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Alarm,
                                    title = "No reminders in this view",
                                    subtitle = "Add reminders from your clinician care plan, clinic appointments, or clinician-verified prescriptions.",
                                    actionLabel = strings.addReminder,
                                    onAction = { showCreateSheet = true }
                                )
                            }
                        } else {
                            val activeReminders = reminders
                                .filter { !it.completed && it.enabled }
                                .sortedBy { it.hourOfDay * 60 + it.minute }
                            val pausedReminders = reminders
                                .filter { !it.completed && !it.enabled }
                                .sortedBy { it.hourOfDay * 60 + it.minute }
                            val completedReminders = reminders
                                .filter { it.completed }
                                .sortedBy { it.hourOfDay * 60 + it.minute }

                            if (activeReminders.isNotEmpty()) {
                                item {
                                    Text(
                                        text = strings.activeRemindersHeader,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = semantic.headingColor,
                                        modifier = Modifier.testTag("reminders_active_header")
                                    )
                                }
                                items(activeReminders, key = { it.id }) { reminder ->
                                    val missed = reminder.isMissed(nowHour, nowMinute, todayIso) && !reminder.missedAcknowledged
                                    ReminderCardItem(
                                        reminder = reminder,
                                        isMissed = missed,
                                        markDoneLabel = strings.markReminderDoneLabel,
                                        reopenLabel = strings.reopenReminderLabel,
                                        onToggleEnabled = onToggleEnabled,
                                        onToggleCompleted = onToggleCompleted,
                                        onAcknowledgeMissed = onAcknowledgeMissed,
                                        onEdit = { editingReminder = reminder },
                                        onDelete = onDeleteReminder
                                    )
                                }
                            }

                            if (pausedReminders.isNotEmpty()) {
                                item {
                                    Text(
                                        text = strings.pausedRemindersHeader,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("reminders_paused_header")
                                    )
                                }
                                items(pausedReminders, key = { it.id }) { reminder ->
                                    ReminderCardItem(
                                        reminder = reminder,
                                        isMissed = false,
                                        markDoneLabel = strings.markReminderDoneLabel,
                                        reopenLabel = strings.reopenReminderLabel,
                                        onToggleEnabled = onToggleEnabled,
                                        onToggleCompleted = onToggleCompleted,
                                        onAcknowledgeMissed = onAcknowledgeMissed,
                                        onEdit = { editingReminder = reminder },
                                        onDelete = onDeleteReminder
                                    )
                                }
                            }

                            if (completedReminders.isNotEmpty()) {
                                item {
                                    Text(
                                        text = strings.completedRemindersHeader,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = semantic.success,
                                        modifier = Modifier.testTag("reminders_completed_header")
                                    )
                                }
                                items(completedReminders, key = { it.id }) { reminder ->
                                    ReminderCardItem(
                                        reminder = reminder,
                                        isMissed = false,
                                        markDoneLabel = strings.markReminderDoneLabel,
                                        reopenLabel = strings.reopenReminderLabel,
                                        onToggleEnabled = onToggleEnabled,
                                        onToggleCompleted = onToggleCompleted,
                                        onAcknowledgeMissed = onAcknowledgeMissed,
                                        onEdit = { editingReminder = reminder },
                                        onDelete = onDeleteReminder
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ReminderEditorSheet(
            initialReminder = null,
            verifiedMedications = verifiedMedications,
            onDismiss = { showCreateSheet = false },
            onSave = { title, desc, type, hour, minute, dateLabel, rxSource, medId, dateIso, timingSlot ->
                if (onAddStructuredReminder != null) {
                    onAddStructuredReminder(title, desc, type, hour, minute, dateLabel, rxSource, medId, dateIso, timingSlot)
                } else {
                    onAddReminder(title, desc, type, hour, minute, dateLabel, rxSource)
                }
                showCreateSheet = false
            }
        )
    }

    editingReminder?.let { target ->
        ReminderEditorSheet(
            initialReminder = target,
            verifiedMedications = verifiedMedications,
            onDismiss = { editingReminder = null },
            onSave = { title, desc, _, hour, minute, dateLabel, _, _, _, _ ->
                onUpdateReminder(target, title, desc, hour, minute, dateLabel)
                editingReminder = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReminderEditorSheet(
    initialReminder: CareReminder?,
    verifiedMedications: List<MedicationInstruction>,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        type: ReminderType,
        hour: Int,
        minute: Int,
        dateLabel: String,
        prescriptionSource: String,
        medicationId: String,
        scheduledDateIso: String,
        timingSlot: String
    ) -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    var title by remember { mutableStateOf(initialReminder?.title ?: "") }
    var description by remember { mutableStateOf(initialReminder?.description ?: "") }
    var selectedType by remember {
        mutableStateOf(initialReminder?.typeEnum() ?: ReminderType.CARE_STEP)
    }
    var hour by remember { mutableIntStateOf(initialReminder?.hourOfDay ?: 18) }
    var minute by remember { mutableIntStateOf(initialReminder?.minute ?: 0) }
    var dateLabel by remember { mutableStateOf(initialReminder?.dateLabel ?: "Daily") }
    var scheduledDateIso by remember { mutableStateOf(initialReminder?.scheduledDateIso ?: "") }
    var timingSlot by remember { mutableStateOf(initialReminder?.timingSlot ?: "") }
    var selectedMedicationId by remember { mutableStateOf(initialReminder?.medicationId ?: "") }

    val selectedMed = verifiedMedications.firstOrNull { it.id == selectedMedicationId }
    val prescriptionSource = selectedMed?.let {
        "${it.prescribingClinician} · ${it.clinicianApprovedDosage} · ${it.clinicianApprovedFrequency}"
    } ?: (initialReminder?.prescriptionSource ?: "")

    val canSave = title.isNotBlank() && (
        selectedType != ReminderType.MEDICATION_RX ||
            (initialReminder != null && prescriptionSource.isNotBlank()) ||
            (selectedMed != null && selectedMed.isSafeForScheduledReminder())
        )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialReminder == null) "Schedule Care Reminder" else "Edit Reminder",
                style = MaterialTheme.typography.headlineSmall,
                color = semantic.headingColor
            )

            if (initialReminder == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedType == ReminderType.CARE_STEP,
                        onClick = { selectedType = ReminderType.CARE_STEP },
                        label = { Text("Care Plan") },
                        modifier = Modifier.testTag("reminder_type_care_step")
                    )
                    FilterChip(
                        selected = selectedType == ReminderType.APPOINTMENT,
                        onClick = { selectedType = ReminderType.APPOINTMENT },
                        label = { Text("Appointment") },
                        modifier = Modifier.testTag("reminder_type_appointment")
                    )
                    FilterChip(
                        selected = selectedType == ReminderType.MEDICATION_RX,
                        onClick = { selectedType = ReminderType.MEDICATION_RX },
                        label = { Text("Rx Med") },
                        modifier = Modifier.testTag("reminder_type_medication_rx")
                    )
                }
            }

            if (selectedType == ReminderType.MEDICATION_RX) {
                if (verifiedMedications.isEmpty() && initialReminder == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.warningContainer,
                        border = BorderStroke(1.dp, semantic.warning),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_no_verified_rx_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = semantic.warning)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Safety lock: No clinician-verified Medication Rx exists yet. Ask your linked clinician to verify a prescription before scheduling medication alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onWarningContainer
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Select Clinician-Verified Prescription (Required)",
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.headingColor
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        verifiedMedications.forEach { med ->
                            FilterChip(
                                selected = selectedMedicationId == med.id,
                                onClick = {
                                    selectedMedicationId = med.id
                                    title = "${med.medicationName} (${med.clinicianApprovedDosage})"
                                    if (description.isBlank()) {
                                        description = "${med.clinicianApprovedFrequency} · ${med.prescribingClinician}"
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("${med.medicationName} ${med.clinicianApprovedDosage}") },
                                modifier = Modifier.testTag("reminder_verified_med_${med.id}")
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Reminder Title") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Notes / Care Step Reference") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
            val tomorrowIso = remember {
                val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            }
            Text("Schedule Day", style = MaterialTheme.typography.labelLarge, color = semantic.headingColor)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = dateLabel.equals("Daily", ignoreCase = true) && scheduledDateIso.isBlank(),
                    onClick = {
                        dateLabel = "Daily"
                        scheduledDateIso = ""
                    },
                    label = { Text("Daily") }
                )
                FilterChip(
                    selected = scheduledDateIso == todayIso,
                    onClick = {
                        dateLabel = "Today ($todayIso)"
                        scheduledDateIso = todayIso
                    },
                    label = { Text("Today") }
                )
                FilterChip(
                    selected = scheduledDateIso == tomorrowIso,
                    onClick = {
                        dateLabel = "Tomorrow ($tomorrowIso)"
                        scheduledDateIso = tomorrowIso
                    },
                    label = { Text("Tomorrow") }
                )
            }

            OutlinedTextField(
                value = dateLabel,
                onValueChange = { dateLabel = it },
                label = { Text("Schedule Label") },
                placeholder = { Text("Daily, Today, or Nov 25, 2026") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Timing Slot Preset", style = MaterialTheme.typography.labelLarge, color = semantic.headingColor)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                REMINDER_TIMING_SLOTS.forEach { slot ->
                    FilterChip(
                        selected = timingSlot == slot.label,
                        onClick = {
                            timingSlot = slot.label
                            hour = slot.hour
                            minute = slot.minute
                        },
                        label = { Text(slot.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Time:", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = { hour = (hour + 23) % 24 },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("-")
                }
                Text(
                    text = "%02d".format(hour),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = { hour = (hour + 1) % 24 },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("+")
                }
                Text(":", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { minute = (minute + 45) % 60 },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("-")
                }
                Text(
                    text = "%02d".format(minute),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = { minute = (minute + 15) % 60 },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Text("+")
                }
            }

            Button(
                onClick = {
                    onSave(
                        title,
                        description,
                        selectedType,
                        hour,
                        minute,
                        dateLabel,
                        prescriptionSource,
                        selectedMedicationId,
                        scheduledDateIso,
                        timingSlot
                    )
                },
                enabled = canSave,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("reminder_save_button")
            ) {
                Text(if (initialReminder == null) "Save & Schedule Notification" else "Update Reminder")
            }
        }
    }
}

@Composable
private fun ReminderCardItem(
    reminder: CareReminder,
    isMissed: Boolean,
    markDoneLabel: String,
    reopenLabel: String,
    onToggleEnabled: (CareReminder) -> Unit,
    onToggleCompleted: (CareReminder) -> Unit,
    onAcknowledgeMissed: (CareReminder) -> Unit,
    onEdit: () -> Unit,
    onDelete: (CareReminder) -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    VoxCard(
        borderColor = when {
            reminder.completed -> semantic.success
            isMissed -> semantic.emergency
            else -> MaterialTheme.colorScheme.outline
        },
        modifier = Modifier.testTag("reminder_card_${reminder.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusBadgePill(
                    icon = when {
                        reminder.completed -> Icons.Rounded.TaskAlt
                        reminder.enabled -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.PauseCircle
                    },
                    label = reminder.typeEnum().name.replace("_", " "),
                    containerColor = when {
                        reminder.completed -> semantic.successContainer
                        reminder.enabled -> semantic.softBlueTint
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        reminder.completed -> semantic.onSuccessContainer
                        reminder.enabled -> semantic.headingColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (isMissed) {
                    StatusBadgePill(
                        icon = Icons.Rounded.WarningAmber,
                        label = "Missed",
                        containerColor = semantic.emergencyContainer,
                        contentColor = semantic.onEmergencyContainer,
                        modifier = Modifier.testTag("reminder_missed_badge_${reminder.id}")
                    )
                }
            }
            if (!reminder.completed) {
                Switch(
                    checked = reminder.enabled,
                    onCheckedChange = { onToggleEnabled(reminder) },
                    modifier = Modifier.testTag("reminder_switch_${reminder.id}")
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = reminder.title,
            style = MaterialTheme.typography.titleMedium,
            color = semantic.headingColor,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = buildString {
                append(reminder.dateLabel)
                append(" · ")
                append(reminder.formattedTime())
                if (reminder.timingSlot.isNotBlank()) {
                    append(" (${reminder.timingSlot})")
                }
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        if (reminder.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = reminder.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (reminder.prescriptionSource.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Prescription Source: ${reminder.prescriptionSource}",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.success
            )
        }
        if (reminder.completed && reminder.completedAtLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = reminder.completedAtLabel,
                style = MaterialTheme.typography.labelSmall,
                color = semantic.success
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onToggleCompleted(reminder) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (reminder.completed) semantic.softBlueTint else semantic.success,
                        contentColor = if (reminder.completed) semantic.headingColor else Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reminder_complete_button_${reminder.id}")
                ) {
                    Icon(Icons.Rounded.TaskAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (reminder.completed) reopenLabel else markDoneLabel)
                }

                if (isMissed) {
                    OutlinedButton(
                        onClick = { onAcknowledgeMissed(reminder) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reminder_ack_missed_${reminder.id}")
                    ) {
                        Text("Acknowledge")
                    }
                }
            }

            Row {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit reminder")
                }
                IconButton(
                    onClick = { onDelete(reminder) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete reminder",
                        tint = semantic.emergency
                    )
                }
            }
        }
    }
}
