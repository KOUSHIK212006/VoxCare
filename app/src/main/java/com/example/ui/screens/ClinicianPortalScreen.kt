package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareStep
import com.example.data.model.CareStepCategory
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.ClinicianProfile
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.PlanStatus
import com.example.data.model.UiState
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TIMING_SLOT_PRESETS = listOf(
    "Morning (08:00)",
    "Afternoon (13:00)",
    "Evening (20:00)",
    "Bedtime (22:00)"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClinicianPortalScreen(
    language: VoxLanguage,
    currentMeta: CarePlanMeta?,
    currentSteps: List<CareStep>,
    onBack: () -> Unit,
    onSaveCarePlan: (
        planTitle: String,
        planVersion: String,
        clinicianName: String,
        clinicName: String,
        aboutPlan: String,
        warningSigns: String,
        nextAppointmentTitle: String,
        nextAppointmentDateTime: String,
        expiresAtMillis: Long?,
        planStatus: PlanStatus,
        steps: List<CareStep>
    ) -> Unit,
    clinicianProfileState: UiState<ClinicianProfile?> = UiState.Success(null),
    linkedPatientsState: UiState<List<ClinicianPatientLink>> = UiState.Success(emptyList()),
    selectedLinkedPatient: ClinicianPatientLink? = null,
    linkedPatientNotesState: UiState<List<VoiceNote>> = UiState.Success(emptyList()),
    linkedPatientJournalState: UiState<List<JournalEntry>> = UiState.Success(emptyList()),
    linkedPatientMetaState: UiState<CarePlanMeta?> = UiState.Success(null),
    linkedPatientStepsState: UiState<List<CareStep>> = UiState.Success(emptyList()),
    linkedPatientMedicationsState: UiState<List<MedicationInstruction>> = UiState.Success(emptyList()),
    linkedPatientVersionsState: UiState<List<CarePlanVersionRecord>> = UiState.Success(emptyList()),
    onSaveClinicianProfile: (
        fullName: String,
        credentials: String,
        specialty: String,
        clinicName: String,
        licenseNumber: String,
        phone: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onAcceptClinicianInvite: (inviteCode: String) -> Unit = {},
    onSelectLinkedPatient: (patientUid: String) -> Unit = {},
    onVerifyDoctorAdviceNote: (noteId: String) -> Unit = {},
    onSaveClinicianApprovedPlanForPatient: (
        planTitle: String,
        planVersion: String,
        aboutPlan: String,
        warningSigns: String,
        nextAppointmentTitle: String,
        nextAppointmentDateTime: String,
        expiresAtMillis: Long?,
        planStatus: PlanStatus,
        steps: List<CareStep>,
        summaryNote: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onPrescribeMedicationForPatient: (MedicationInstruction) -> Unit = {}
) {
    BackHandler { onBack() }

    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current

    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.openClinicianMode, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clinician_back_button")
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 720.dp)
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Discharge Entry") },
                    icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    modifier = Modifier.testTag("clinician_tab_discharge")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Clinician Team") },
                    icon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                    modifier = Modifier.testTag("clinician_tab_team")
                )
            }

            if (selectedTab == 0) {
                DischargeEntryTabContent(
                    language = language,
                    currentMeta = currentMeta,
                    currentSteps = currentSteps,
                    onSaveCarePlan = onSaveCarePlan
                )
            } else {
                ClinicianTeamWorkflowTabContent(
                    clinicianProfileState = clinicianProfileState,
                    linkedPatientsState = linkedPatientsState,
                    selectedLinkedPatient = selectedLinkedPatient,
                    linkedPatientNotesState = linkedPatientNotesState,
                    linkedPatientJournalState = linkedPatientJournalState,
                    linkedPatientMetaState = linkedPatientMetaState,
                    linkedPatientStepsState = linkedPatientStepsState,
                    linkedPatientMedicationsState = linkedPatientMedicationsState,
                    linkedPatientVersionsState = linkedPatientVersionsState,
                    onSaveClinicianProfile = onSaveClinicianProfile,
                    onAcceptClinicianInvite = onAcceptClinicianInvite,
                    onSelectLinkedPatient = onSelectLinkedPatient,
                    onVerifyDoctorAdviceNote = onVerifyDoctorAdviceNote,
                    onSaveClinicianApprovedPlanForPatient = onSaveClinicianApprovedPlanForPatient,
                    onPrescribeMedicationForPatient = onPrescribeMedicationForPatient
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DischargeEntryTabContent(
    language: VoxLanguage,
    currentMeta: CarePlanMeta?,
    currentSteps: List<CareStep>,
    onSaveCarePlan: (
        planTitle: String,
        planVersion: String,
        clinicianName: String,
        clinicName: String,
        aboutPlan: String,
        warningSigns: String,
        nextAppointmentTitle: String,
        nextAppointmentDateTime: String,
        expiresAtMillis: Long?,
        planStatus: PlanStatus,
        steps: List<CareStep>
    ) -> Unit
) {
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    val context = LocalContext.current

    var isPortalUnlocked by remember { mutableStateOf(false) }
    var attestedAuthorization by remember { mutableStateOf(false) }

    var planTitle by remember(currentMeta) {
        mutableStateOf(currentMeta?.planTitle ?: "Post-Operative Home Wound Care Plan")
    }
    var planVersion by remember(currentMeta) {
        mutableStateOf(currentMeta?.planVersion ?: "v1.0")
    }
    var clinicianName by remember(currentMeta) {
        mutableStateOf(currentMeta?.clinicianName ?: "")
    }
    var clinicName by remember(currentMeta) {
        mutableStateOf(currentMeta?.clinicName ?: "")
    }
    var aboutPlan by remember(currentMeta) {
        mutableStateOf(currentMeta?.aboutPlan ?: "")
    }
    var warningSigns by remember(currentMeta) {
        mutableStateOf(currentMeta?.warningSigns ?: "")
    }
    var nextAppointmentTitle by remember(currentMeta) {
        mutableStateOf(currentMeta?.nextAppointmentTitle ?: "")
    }
    var nextAppointmentDateTime by remember(currentMeta) {
        mutableStateOf(currentMeta?.nextAppointmentDateTime ?: "")
    }
    var planExpiresAtMillis by remember(currentMeta?.expiresAt) {
        mutableStateOf(currentMeta?.expiresAt?.toDate()?.time)
    }
    var selectedStatus by remember(currentMeta) {
        mutableStateOf(currentMeta?.statusEnum() ?: PlanStatus.UNKNOWN)
    }

    val editableSteps = remember(currentSteps) {
        mutableStateListOf<CareStep>().apply {
            addAll(currentSteps.sortedBy { it.stepOrder })
        }
    }

    var editingStepIndex by remember { mutableStateOf<Int?>(null) }
    var showAddStepSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .testTag("clinician_portal_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!isPortalUnlocked) {
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = semantic.headingColor
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Verification Required Before Editing",
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Confirm that you are transcribing an official discharge summary or authorized plan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.onSoftBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = attestedAuthorization,
                                onCheckedChange = { attestedAuthorization = it },
                                modifier = Modifier.testTag("clinician_attest_checkbox")
                            )
                            Text(
                                text = "I confirm these instructions come from a verified clinician or discharge plan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.onSoftBlue,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { isPortalUnlocked = true },
                            enabled = attestedAuthorization,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clinician_unlock_button")
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Unlock Discharge Plan Editor")
                        }
                    }
                }
            }

            item {
                VoxCard(
                    containerColor = semantic.midnightNavy,
                    borderColor = semantic.midnightNavy
                ) {
                    StatusBadgePill(
                        icon = Icons.Rounded.Shield,
                        label = "DISCHARGE PLAN ENTRY (SELF-REPORTED UNLESS LINKED)",
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Enter Hospital Discharge Instructions",
                        style = MaterialTheme.typography.titleLarge,
                        color = semantic.onMidnightNavy,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Instructions entered here ground your local Care Plan view. For verified clinician sign-off & Rx verification, use a registered Clinician Profile under the Clinician Team tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.onMidnightNavy.copy(alpha = 0.88f)
                    )
                }
            }

            if (isPortalUnlocked) {
                item {
                    VoxCard {
                        Text(
                            text = "Plan Metadata & Version",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = planTitle,
                            onValueChange = { planTitle = it },
                            label = { Text("Care Plan Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clinician_plan_title_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = planVersion,
                                onValueChange = { planVersion = it },
                                label = { Text("Version (e.g. v2.0)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.42f)
                                    .testTag("clinician_plan_version_input")
                            )
                            OutlinedTextField(
                                value = clinicianName,
                                onValueChange = { clinicianName = it },
                                label = { Text("Clinician Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.58f)
                                    .testTag("clinician_name_input")
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val calendar = Calendar.getInstance().apply {
                                    timeInMillis = planExpiresAtMillis ?: System.currentTimeMillis()
                                }
                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        calendar.set(year, month, day, 23, 59, 59)
                                        calendar.set(Calendar.MILLISECOND, 999)
                                        planExpiresAtMillis = calendar.timeInMillis
                                    },
                                    calendar.get(Calendar.YEAR),
                                    calendar.get(Calendar.MONTH),
                                    calendar.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            modifier = Modifier.testTag("clinician_plan_expiry_button")
                        ) {
                            val expiryLabel = planExpiresAtMillis?.let {
                                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))
                            } ?: "Required: select plan expiry date"
                            Text("Plan expires: $expiryLabel")
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = clinicName,
                            onValueChange = { clinicName = it },
                            label = { Text("Hospital / Clinic Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = aboutPlan,
                            onValueChange = { aboutPlan = it },
                            label = { Text(strings.aboutPlanTitle) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clinician_about_plan_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = warningSigns,
                            onValueChange = { warningSigns = it },
                            label = { Text(strings.warningSignsTitle) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clinician_warning_signs_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = nextAppointmentTitle,
                                onValueChange = { nextAppointmentTitle = it },
                                label = { Text("Follow-Up Appointment") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = nextAppointmentDateTime,
                                onValueChange = { nextAppointmentDateTime = it },
                                label = { Text("Date & Time") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Plan Lifecycle Status",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlanStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = selectedStatus == status,
                                    onClick = { selectedStatus = status },
                                    label = { Text(status.label) },
                                    modifier = Modifier.testTag("clinician_status_${status.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Care Steps (${editableSteps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = { showAddStepSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clinician_add_step_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Step")
                        }
                    }
                }

                itemsIndexed(editableSteps, key = { idx, step -> "${step.id}_$idx" }) { index, step ->
                    VoxCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadgePill(
                                icon = Icons.Rounded.MedicalServices,
                                label = "Step ${index + 1} · ${step.category}",
                                containerColor = semantic.softBlueTint,
                                contentColor = semantic.headingColor
                            )
                            Row {
                                IconButton(
                                    onClick = { editingStepIndex = index },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clinician_edit_step_$index")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit care step")
                                }
                                IconButton(
                                    onClick = {
                                        if (editableSteps.size > 1) {
                                            editableSteps.removeAt(index)
                                        }
                                    },
                                    enabled = editableSteps.size > 1,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clinician_delete_step_$index")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove care step")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = step.instruction,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${step.scheduledDateLabel} · ${step.scheduledTimeLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Button(
                        onClick = {
                            onSaveCarePlan(
                                planTitle,
                                planVersion,
                                clinicianName,
                                clinicName,
                                aboutPlan,
                                warningSigns,
                                nextAppointmentTitle,
                                nextAppointmentDateTime,
                                planExpiresAtMillis,
                                selectedStatus,
                                editableSteps.mapIndexed { idx, step ->
                                    step.copy(
                                        stepOrder = idx + 1,
                                        clinicianSource = "${clinicianName.ifBlank { "Discharge Summary" }} · $planVersion"
                                    )
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("clinician_save_plan_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Publish Updated Care Plan")
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    val editIdx = editingStepIndex
    if (editIdx != null && editIdx in editableSteps.indices) {
        ClinicianStepEditorSheet(
            initialStep = editableSteps[editIdx],
            onDismiss = { editingStepIndex = null },
            onSave = { updated ->
                editableSteps[editIdx] = updated
                editingStepIndex = null
            }
        )
    }

    if (showAddStepSheet) {
        ClinicianStepEditorSheet(
            initialStep = CareStep(
                id = "step_${System.currentTimeMillis()}",
                stepOrder = editableSteps.size + 1,
                title = "",
                instruction = "",
                instructionKn = "",
                instructionHi = "",
                scheduledDateLabel = "Daily",
                scheduledTimeLabel = "09:00 AM",
                category = CareStepCategory.DRESSING.name
            ),
            onDismiss = { showAddStepSheet = false },
            onSave = { newStep ->
                editableSteps.add(newStep)
                showAddStepSheet = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClinicianTeamWorkflowTabContent(
    clinicianProfileState: UiState<ClinicianProfile?>,
    linkedPatientsState: UiState<List<ClinicianPatientLink>>,
    selectedLinkedPatient: ClinicianPatientLink?,
    linkedPatientNotesState: UiState<List<VoiceNote>>,
    linkedPatientJournalState: UiState<List<JournalEntry>>,
    linkedPatientMetaState: UiState<CarePlanMeta?>,
    linkedPatientStepsState: UiState<List<CareStep>>,
    linkedPatientMedicationsState: UiState<List<MedicationInstruction>>,
    linkedPatientVersionsState: UiState<List<CarePlanVersionRecord>>,
    onSaveClinicianProfile: (String, String, String, String, String, String) -> Unit,
    onAcceptClinicianInvite: (String) -> Unit,
    onSelectLinkedPatient: (String) -> Unit,
    onVerifyDoctorAdviceNote: (String) -> Unit,
    onSaveClinicianApprovedPlanForPatient: (
        planTitle: String,
        planVersion: String,
        aboutPlan: String,
        warningSigns: String,
        nextAppointmentTitle: String,
        nextAppointmentDateTime: String,
        expiresAtMillis: Long?,
        planStatus: PlanStatus,
        steps: List<CareStep>,
        summaryNote: String
    ) -> Unit,
    onPrescribeMedicationForPatient: (MedicationInstruction) -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val existingProfile = (clinicianProfileState as? UiState.Success)?.data
    val linkedPatients = (linkedPatientsState as? UiState.Success)?.data.orEmpty()

    var fullName by remember(existingProfile?.fullName) { mutableStateOf(existingProfile?.fullName ?: "") }
    var credentials by remember(existingProfile?.credentials) { mutableStateOf(existingProfile?.credentials ?: "MBBS, MS") }
    var specialty by remember(existingProfile?.specialty) { mutableStateOf(existingProfile?.specialty ?: "General Surgery") }
    var clinicName by remember(existingProfile?.clinicName) { mutableStateOf(existingProfile?.clinicName ?: "") }
    var licenseNumber by remember(existingProfile?.licenseNumber) { mutableStateOf(existingProfile?.licenseNumber ?: "") }
    var phone by remember(existingProfile?.phone) { mutableStateOf(existingProfile?.phone ?: "") }

    var inviteInput by remember { mutableStateOf("") }

    val patientNotes = (linkedPatientNotesState as? UiState.Success)?.data.orEmpty()
    val patientJournal = (linkedPatientJournalState as? UiState.Success)?.data.orEmpty()
    val patientMeta = (linkedPatientMetaState as? UiState.Success)?.data
    val patientSteps = (linkedPatientStepsState as? UiState.Success)?.data.orEmpty()
    val patientMeds = (linkedPatientMedicationsState as? UiState.Success)?.data.orEmpty()
    val patientVersions = (linkedPatientVersionsState as? UiState.Success)?.data.orEmpty()

    var linkedPlanTitle by remember(selectedLinkedPatient?.patientUid, patientMeta?.planTitle) {
        mutableStateOf(patientMeta?.planTitle ?: "Post-Operative Home Wound Care")
    }
    var linkedPlanVersion by remember(selectedLinkedPatient?.patientUid, patientMeta?.planVersion) {
        mutableStateOf(patientMeta?.planVersion ?: "v2.0")
    }
    var linkedAbout by remember(selectedLinkedPatient?.patientUid, patientMeta?.aboutPlan) {
        mutableStateOf(patientMeta?.aboutPlan ?: "")
    }
    var linkedWarnings by remember(selectedLinkedPatient?.patientUid, patientMeta?.warningSigns) {
        mutableStateOf(patientMeta?.warningSigns ?: "")
    }
    var linkedApptTitle by remember(selectedLinkedPatient?.patientUid, patientMeta?.nextAppointmentTitle) {
        mutableStateOf(patientMeta?.nextAppointmentTitle ?: "")
    }
    var linkedApptTime by remember(selectedLinkedPatient?.patientUid, patientMeta?.nextAppointmentDateTime) {
        mutableStateOf(patientMeta?.nextAppointmentDateTime ?: "")
    }
    var linkedPlanExpiresAtMillis by remember(selectedLinkedPatient?.patientUid, patientMeta?.expiresAt) {
        mutableStateOf(patientMeta?.expiresAt?.toDate()?.time)
    }
    val context = LocalContext.current

    var rxMedName by remember { mutableStateOf("") }
    var rxDosage by remember { mutableStateOf("") }
    var rxFrequency by remember { mutableStateOf("") }
    var rxEndDate by remember { mutableStateOf("") }
    var rxNotes by remember { mutableStateOf("") }
    val rxSlots = remember { mutableStateListOf("Morning (08:00)", "Evening (20:00)") }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .testTag("clinician_team_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Clinician Registration Profile
        item {
            VoxCard(
                containerColor = semantic.softBlueTint,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Badge, contentDescription = null, tint = semantic.headingColor)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Registered Clinician Identity",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (existingProfile != null) {
                        StatusBadgePill(
                            icon = Icons.Rounded.VerifiedUser,
                            label = "Registered",
                            containerColor = semantic.successContainer,
                            contentColor = semantic.onSuccessContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Only authenticated, registered clinician accounts linked via a patient's consent code can verify Doctor's Advice notes, sign off care-plan versions, or prescribe Medication Rx schedules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.onSoftBlue
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Clinician Full Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clinician_profile_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = credentials,
                        onValueChange = { credentials = it },
                        label = { Text("Credentials") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clinician_profile_credentials_input")
                    )
                    OutlinedTextField(
                        value = specialty,
                        onValueChange = { specialty = it },
                        label = { Text("Specialty") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clinician_profile_specialty_input")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clinicName,
                        onValueChange = { clinicName = it },
                        label = { Text("Hospital / Clinic") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clinician_profile_clinic_input")
                    )
                    OutlinedTextField(
                        value = licenseNumber,
                        onValueChange = { licenseNumber = it },
                        label = { Text("Medical License #") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clinician_profile_license_input")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Clinic Contact Phone") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clinician_profile_phone_input")
                )
            }
        }

        item {
            Button(
                onClick = {
                    onSaveClinicianProfile(fullName, credentials, specialty, clinicName, licenseNumber, phone)
                },
                enabled = fullName.isNotBlank() && licenseNumber.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clinician_save_profile_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save Clinician Profile")
            }
        }

        // 2. Accept Patient Consent Invite
        item {
            VoxCard {
                Text(
                    text = "Link Patient via Consent Invite Code",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Patients generate scoped consent codes (vxc_cln_...) under Share Plan -> Clinicians.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = inviteInput,
                    onValueChange = { inviteInput = it },
                    label = { Text("Clinician Invite Code (vxc_cln_...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clinician_accept_invite_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { onAcceptClinicianInvite(inviteInput) },
                    enabled = inviteInput.isNotBlank() && existingProfile != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clinician_accept_invite_button")
                ) {
                    Text(
                        if (existingProfile == null) {
                            "Save Clinician Profile First"
                        } else {
                            "Accept Invite & Link Patient"
                        }
                    )
                }
            }
        }

        // 3. Linked Patients Selector & Scoped Patient Workspace
        if (linkedPatients.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Group,
                    title = "No linked patients yet",
                    subtitle = "Enter an active patient consent invite code above to review permitted notes, approve care-plan versions, or prescribe medications."
                )
            }
        } else {
            item {
                Text(
                    text = "Consented Linked Patients (${linkedPatients.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(linkedPatients, key = { it.id }) { link ->
                        FilterChip(
                            selected = selectedLinkedPatient?.patientUid == link.patientUid,
                            onClick = { onSelectLinkedPatient(link.patientUid) },
                            label = { Text(link.patientDisplayName.ifBlank { link.patientUid.take(8) }) },
                            modifier = Modifier.testTag("clinician_patient_chip_${link.patientUid}")
                        )
                    }
                }
            }

            if (selectedLinkedPatient != null) {
                item {
                    VoxCard(
                        containerColor = semantic.midnightNavy,
                        borderColor = semantic.midnightNavy
                    ) {
                        Text(
                            text = "Patient: ${selectedLinkedPatient.patientDisplayName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.onMidnightNavy,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val grantedScopes = listOfNotNull(
                            "Voice Notes".takeIf { selectedLinkedPatient.allowViewNotes },
                            "Observations".takeIf { selectedLinkedPatient.allowViewObservations },
                            "Care Plan".takeIf { selectedLinkedPatient.allowManageCarePlan },
                            "Prescriptions".takeIf { selectedLinkedPatient.allowPrescribeMeds }
                        ).joinToString(" · ").ifBlank { "No permissions granted" }
                        Text(
                            text = "Patient-granted scopes: $grantedScopes",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onMidnightNavy.copy(alpha = 0.88f)
                        )
                    }
                }

                // Permitted Voice Notes & Doctor's Advice Verification
                if (selectedLinkedPatient.allowViewNotes) {
                    item {
                        Text(
                            text = "Permitted Patient Notes & Doctor's Advice (${patientNotes.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(patientNotes, key = { it.id }) { note ->
                        val isDoctorAdvice = note.categoryEnum() == NoteCategory.DOCTOR_ADVICE
                        VoxCard(
                            borderColor = if (note.clinicianVerified) semantic.success else MaterialTheme.colorScheme.outline
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadgePill(
                                    icon = if (note.clinicianVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.MedicalServices,
                                    label = when {
                                        note.clinicianVerified -> "Clinician Verified"
                                        isDoctorAdvice -> "Doctor's Advice (Unverified)"
                                        else -> "Patient Reported"
                                    },
                                    containerColor = if (note.clinicianVerified) semantic.successContainer else semantic.softBlueTint,
                                    contentColor = if (note.clinicianVerified) semantic.onSuccessContainer else semantic.headingColor
                                )
                                Text(
                                    text = note.recordedAtLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = note.effectiveSummary(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (note.originalTranscript.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Original (${note.originalLanguageLabel}): ${note.originalTranscript}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isDoctorAdvice && !note.clinicianVerified) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onVerifyDoctorAdviceNote(note.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clinician_verify_note_${note.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verify Doctor's Advice")
                                }
                            }
                        }
                    }
                }

                // Permitted Observations
                if (selectedLinkedPatient.allowViewObservations && patientJournal.isNotEmpty()) {
                    item {
                        Text(
                            text = "Patient Observations (${patientJournal.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(patientJournal.take(5), key = { it.id }) { entry ->
                        VoxCard {
                            Text(
                                text = "${entry.title} · ${entry.recordedAtLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = entry.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (entry.symptoms.isNotBlank()) {
                                Text(
                                    text = "Symptoms: ${entry.symptoms}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.concerningFlag) semantic.emergency else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Approve or Revoke Versioned Care Plan
                if (selectedLinkedPatient.allowManageCarePlan) {
                    item {
                        VoxCard {
                            Text(
                                text = "Approve / Revoke Clinician Care Plan",
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = linkedPlanTitle,
                                onValueChange = { linkedPlanTitle = it },
                                label = { Text("Approved Plan Title") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clinician_linked_plan_title_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = linkedPlanVersion,
                                onValueChange = { linkedPlanVersion = it },
                                label = { Text("Plan Version (e.g. v2.1)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clinician_linked_plan_version_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = linkedAbout,
                                onValueChange = { linkedAbout = it },
                                label = { Text("Care Plan Overview") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = linkedWarnings,
                                onValueChange = { linkedWarnings = it },
                                label = { Text("Red-Flag Warning Signs") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = linkedApptTitle,
                                    onValueChange = { linkedApptTitle = it },
                                    label = { Text("Follow-Up") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = linkedApptTime,
                                    onValueChange = { linkedApptTime = it },
                                    label = { Text("Date / Time") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val calendar = Calendar.getInstance().apply {
                                        timeInMillis = linkedPlanExpiresAtMillis ?: System.currentTimeMillis()
                                    }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, day ->
                                            calendar.set(year, month, day, 23, 59, 59)
                                            calendar.set(Calendar.MILLISECOND, 999)
                                            linkedPlanExpiresAtMillis = calendar.timeInMillis
                                        },
                                        calendar.get(Calendar.YEAR),
                                        calendar.get(Calendar.MONTH),
                                        calendar.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                },
                                modifier = Modifier.testTag("clinician_linked_plan_expiry_button")
                            ) {
                                val expiryLabel = linkedPlanExpiresAtMillis?.let {
                                    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))
                                } ?: "Required: select plan expiry date"
                                Text("Plan expires: $expiryLabel")
                            }
                        }
                    }

                    item {
                        VoxCard {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onSaveClinicianApprovedPlanForPatient(
                                            linkedPlanTitle,
                                            linkedPlanVersion,
                                            linkedAbout,
                                            linkedWarnings,
                                            linkedApptTitle,
                                            linkedApptTime,
                                            linkedPlanExpiresAtMillis,
                                            PlanStatus.APPROVED,
                                            patientSteps,
                                            "Clinician verified approval"
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("clinician_linked_plan_save_button")
                                ) {
                                    Text("Approve & Sign")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSaveClinicianApprovedPlanForPatient(
                                            linkedPlanTitle,
                                            linkedPlanVersion,
                                            linkedAbout,
                                            linkedWarnings,
                                            linkedApptTitle,
                                            linkedApptTime,
                                            linkedPlanExpiresAtMillis,
                                            PlanStatus.REVOKED,
                                            patientSteps,
                                            "Revoked by clinician"
                                        )
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                                    border = BorderStroke(1.dp, semantic.emergency),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clinician_linked_plan_revoke_button")
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Revoke Plan")
                                }
                            }

                            if (patientVersions.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Version History (${patientVersions.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = semantic.headingColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                patientVersions.take(5).forEach { version ->
                                    Text(
                                        text = "• ${version.planVersion} [${version.statusEnum().label}] by ${version.clinicianName} (${version.createdAtLabel})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Prescribe & Revoke Verified Medications
                if (selectedLinkedPatient.allowPrescribeMeds) {
                    item {
                        VoxCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Medication, contentDescription = null, tint = semantic.headingColor)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Prescribe Clinician-Verified Medication",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.headingColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = rxMedName,
                                onValueChange = { rxMedName = it },
                                label = { Text("Medication Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clinician_rx_name_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = rxDosage,
                                    onValueChange = { rxDosage = it },
                                    label = { Text("Approved Dosage") },
                                    placeholder = { Text("500mg") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clinician_rx_dosage_input")
                                )
                                OutlinedTextField(
                                    value = rxFrequency,
                                    onValueChange = { rxFrequency = it },
                                    label = { Text("Frequency") },
                                    placeholder = { Text("Twice daily") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clinician_rx_frequency_input")
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = rxEndDate,
                                onValueChange = { rxEndDate = it },
                                label = { Text("End Date YYYY-MM-DD (Optional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clinician_rx_end_date_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Timing Slots",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.headingColor
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.testTag("clinician_rx_timing_slots")
                            ) {
                                TIMING_SLOT_PRESETS.forEach { slot ->
                                    val selected = slot in rxSlots
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (selected) rxSlots.remove(slot) else rxSlots.add(slot)
                                        },
                                        label = { Text(slot) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = rxNotes,
                                onValueChange = { rxNotes = it },
                                label = { Text("Clinical Instructions / Precautions") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                onPrescribeMedicationForPatient(
                                    MedicationInstruction(
                                        id = "rx_${System.currentTimeMillis()}",
                                        medicationName = rxMedName.trim(),
                                        clinicianApprovedDosage = rxDosage.trim(),
                                        clinicianApprovedFrequency = rxFrequency.trim(),
                                        timingSlots = rxSlots.toList(),
                                        endDate = rxEndDate.trim(),
                                        verificationStatus = MedicationVerificationStatus.CLINICIAN_VERIFIED.name,
                                        sourceNoteOrPrescriptionRef = "Clinician Portal Rx",
                                        notes = rxNotes.trim()
                                    )
                                )
                                rxMedName = ""
                                rxDosage = ""
                                rxFrequency = ""
                                rxEndDate = ""
                                rxNotes = ""
                            },
                            enabled = rxMedName.isNotBlank() && rxDosage.isNotBlank() && rxFrequency.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clinician_rx_prescribe_button")
                        ) {
                            Text("Verify & Publish Medication Rx")
                        }
                    }

                    items(patientMeds, key = { it.id }) { med ->
                        VoxCard(
                            borderColor = if (med.revoked) semantic.emergency else semantic.success
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${med.medicationName} · ${med.clinicianApprovedDosage}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${med.clinicianApprovedFrequency} · ${med.verificationStatusEnum().displayLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!med.revoked) {
                                    OutlinedButton(
                                        onClick = { onPrescribeMedicationForPatient(med.copy(revoked = true)) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                                        border = BorderStroke(1.dp, semantic.emergency),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("clinician_rx_revoke_${med.id}")
                                    ) {
                                        Text("Revoke Rx")
                                    }
                                } else {
                                    StatusBadgePill(
                                        icon = Icons.Rounded.Block,
                                        label = "Revoked",
                                        containerColor = semantic.emergencyContainer,
                                        contentColor = semantic.onEmergencyContainer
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClinicianStepEditorSheet(
    initialStep: CareStep,
    onDismiss: () -> Unit,
    onSave: (CareStep) -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    var title by remember { mutableStateOf(initialStep.title) }
    var instruction by remember { mutableStateOf(initialStep.instruction) }
    var instructionKn by remember { mutableStateOf(initialStep.instructionKn) }
    var instructionHi by remember { mutableStateOf(initialStep.instructionHi) }
    var dateLabel by remember { mutableStateOf(initialStep.scheduledDateLabel) }
    var timeLabel by remember { mutableStateOf(initialStep.scheduledTimeLabel) }
    var selectedCategory by remember { mutableStateOf(initialStep.categoryEnum()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Edit Clinician Care Step",
                style = MaterialTheme.typography.headlineSmall,
                color = semantic.headingColor,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Step Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clinician_step_title_input")
            )

            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("English Instruction") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clinician_step_instruction_input")
            )

            OutlinedTextField(
                value = instructionKn,
                onValueChange = { instructionKn = it },
                label = { Text("Kannada Translation (Optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = instructionHi,
                onValueChange = { instructionHi = it },
                label = { Text("Hindi Translation (Optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it },
                    label = { Text("Schedule Day") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = timeLabel,
                    onValueChange = { timeLabel = it },
                    label = { Text("Time") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = semantic.headingColor
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CareStepCategory.entries.chunked(3).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        initialStep.copy(
                            title = title.trim().ifBlank { "Care Instruction" },
                            instruction = instruction.trim().ifBlank { "Follow clinician instructions carefully." },
                            instructionKn = instructionKn.trim(),
                            instructionHi = instructionHi.trim(),
                            scheduledDateLabel = dateLabel.trim().ifBlank { "Daily" },
                            scheduledTimeLabel = timeLabel.trim().ifBlank { "09:00 AM" },
                            category = selectedCategory.name
                        )
                    )
                },
                enabled = title.isNotBlank() && instruction.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("clinician_step_save_button")
            ) {
                Text("Save Step")
            }
        }
    }
}
