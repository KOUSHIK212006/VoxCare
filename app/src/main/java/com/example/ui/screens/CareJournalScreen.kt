package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.JournalEntry
import com.example.data.model.PatientProfile
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.SampleDataNoticeChip
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.voice.VoiceEngineState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CareJournalScreen(
    language: VoxLanguage,
    profile: PatientProfile?,
    journalState: UiState<List<JournalEntry>>,
    voiceEngineState: VoiceEngineState = VoiceEngineState.IDLE,
    partialTranscript: String = "",
    onStartVoiceDictation: ((String) -> Unit) -> Unit = {},
    onStopVoiceListening: () -> Unit = {},
    onBack: () -> Unit,
    onAddEntry: (
        title: String,
        activityType: String,
        notes: String,
        symptoms: String,
        photoUri: Uri?,
        shareWithCaregiver: Boolean
    ) -> Unit,
    onUpdateEntry: (
        entry: JournalEntry,
        title: String,
        activityType: String,
        notes: String,
        symptoms: String,
        shareWithCaregiver: Boolean
    ) -> Unit = { _, _, _, _, _, _ -> },
    onToggleShare: (JournalEntry) -> Unit,
    onDeleteEntry: (JournalEntry) -> Unit
) {
    BackHandler { onBack() }

    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var showAddSheet by remember { mutableStateOf(false) }
    var startAddWithVoice by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<JournalEntry?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<JournalEntry?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.journalTitle, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("journal_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    startAddWithVoice = false
                    showAddSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("journal_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addJournalEntry)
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
                    .testTag("journal_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SampleDataNoticeChip(label = strings.journalNoDiagnosisNote)
                }

                // Prominent Voice Journal Banner
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.voiceJournalButton,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = semantic.headingColor
                                )
                                Text(
                                    text = "Dictate how you feel or describe dressing care, review the text, and save.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onSoftBlue
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    startAddWithVoice = true
                                    showAddSheet = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("journal_voice_entry_button")
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dictate")
                            }
                        }
                    }
                }

                when (journalState) {
                    is UiState.Loading -> item { LoadingStateBox("Loading care journal…") }
                    is UiState.Error -> item { ErrorStateCard(journalState.message) }
                    is UiState.Success -> {
                        val entries = journalState.data
                        if (entries.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Book,
                                    title = "No journal entries yet",
                                    subtitle = "Record dressing changes, comfort levels, or photos for your healthcare team.",
                                    actionLabel = strings.addJournalEntry,
                                    onAction = {
                                        startAddWithVoice = false
                                        showAddSheet = true
                                    }
                                )
                            }
                        } else {
                            items(entries, key = { it.id }) { entry ->
                                VoxCard(
                                    borderColor = if (entry.concerningFlag) {
                                        semantic.emergency
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    modifier = Modifier.testTag("journal_card_${entry.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(99.dp),
                                            color = semantic.softBlueTint
                                        ) {
                                            Text(
                                                text = entry.activityType,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = semantic.headingColor,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = entry.recordedAtLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (entry.concerningFlag) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = semantic.emergencyContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.WarningAmber,
                                                    contentDescription = null,
                                                    tint = semantic.emergency,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Symptom note flagged — contact your clinician promptly if symptoms persist.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = semantic.onEmergencyContainer
                                                )
                                            }
                                        }
                                    }

                                    if (entry.notes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = entry.notes,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }

                                    if (entry.symptoms.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Reported symptoms: ${entry.symptoms}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (entry.photoUri.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        AsyncImage(
                                            model = entry.photoUri,
                                            contentDescription = "Patient recovery journal photo",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(16.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Saved for personal & clinician reference only (not diagnosed by AI).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (entry.sharedWithCaregiver) {
                                                    "Shared with caregiver"
                                                } else {
                                                    "Private entry"
                                                },
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Switch(
                                                checked = entry.sharedWithCaregiver,
                                                onCheckedChange = { onToggleShare(entry) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("journal_share_switch_${entry.id}")
                                            )
                                            IconButton(
                                                onClick = { editingEntry = entry },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("journal_edit_${entry.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = strings.editEntryLabel,
                                                    tint = semantic.headingColor
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingDeleteEntry = entry },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("journal_delete_${entry.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = strings.deleteEntryLabel,
                                                    tint = semantic.emergency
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
        }
    }

    pendingDeleteEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text(strings.deleteEntryConfirmTitle) },
            text = { Text(strings.deleteEntryConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(target)
                        pendingDeleteEntry = null
                    },
                    modifier = Modifier.testTag("journal_confirm_delete_button")
                ) {
                    Text(strings.deleteEntryLabel, color = semantic.emergency)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddSheet) {
        JournalEntryEditorSheet(
            initialEntry = null,
            startVoiceHint = startAddWithVoice,
            caregiverSharingAllowed = profile?.consentCaregiverShare == true,
            caregiverName = profile?.caregiverName.orEmpty(),
            voiceEngineState = voiceEngineState,
            partialTranscript = partialTranscript,
            onStartVoiceDictation = onStartVoiceDictation,
            onStopVoiceListening = onStopVoiceListening,
            onDismiss = { showAddSheet = false },
            onSave = { title, type, notes, symptoms, uri, share ->
                onAddEntry(title, type, notes, symptoms, uri, share)
                showAddSheet = false
            }
        )
    }

    editingEntry?.let { target ->
        JournalEntryEditorSheet(
            initialEntry = target,
            startVoiceHint = false,
            caregiverSharingAllowed = profile?.consentCaregiverShare == true,
            caregiverName = profile?.caregiverName.orEmpty(),
            voiceEngineState = voiceEngineState,
            partialTranscript = partialTranscript,
            onStartVoiceDictation = onStartVoiceDictation,
            onStopVoiceListening = onStopVoiceListening,
            onDismiss = { editingEntry = null },
            onSave = { title, type, notes, symptoms, _, share ->
                onUpdateEntry(target, title, type, notes, symptoms, share)
                editingEntry = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalEntryEditorSheet(
    initialEntry: JournalEntry?,
    startVoiceHint: Boolean,
    caregiverSharingAllowed: Boolean,
    caregiverName: String,
    voiceEngineState: VoiceEngineState,
    partialTranscript: String,
    onStartVoiceDictation: ((String) -> Unit) -> Unit,
    onStopVoiceListening: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Uri?, Boolean) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVoxSemanticColors.current
    var title by remember { mutableStateOf(initialEntry?.title ?: if (startVoiceHint) "Voice Check-In" else "") }
    var selectedType by remember { mutableStateOf(initialEntry?.activityType ?: "Dressing Check") }
    var notes by remember { mutableStateOf(initialEntry?.notes ?: "") }
    var symptoms by remember { mutableStateOf(initialEntry?.symptoms ?: "") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var shareWithCaregiver by remember {
        mutableStateOf(initialEntry?.sharedWithCaregiver ?: caregiverSharingAllowed)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceDictation { spoken ->
                notes = if (notes.isBlank()) spoken else "$notes\n$spoken"
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> pickedPhotoUri = uri }
    )

    val activityTypes = listOf("Dressing Check", "Hand Hygiene", "Comfort & Pain", "Voice Note", "Clinic Visit")
    val isListening = voiceEngineState == VoiceEngineState.LISTENING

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
                text = if (initialEntry == null) "Log Care Activity" else "Edit Care Journal Entry",
                style = MaterialTheme.typography.headlineSmall,
                color = semantic.headingColor
            )

            // Voice Dictation Control inside Editor
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semantic.softBlueTint,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isListening) "Listening… speak your care note" else "Voice Dictation",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isListening && partialTranscript.isNotBlank()) {
                                "\"$partialTranscript\""
                            } else {
                                "Tap to dictate notes, then review and edit below before saving."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onSoftBlue
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (isListening) {
                                onStopVoiceListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onStartVoiceDictation { spoken ->
                                        notes = if (notes.isBlank()) spoken else "$notes\n$spoken"
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) semantic.emergency else MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("journal_sheet_voice_dictate_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isListening) "Stop" else "Speak")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activityTypes.take(2).forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activityTypes.drop(2).take(3).forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type) }
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Entry Title") },
                placeholder = { Text("e.g. Evening dressing change") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_title_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Care Notes (Review & Edit)") },
                placeholder = { Text("Washed hands, applied dry gauze...") },
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_notes_input")
            )

            OutlinedTextField(
                value = symptoms,
                onValueChange = { symptoms = it },
                label = { Text("Symptoms / Comfort (Optional)") },
                placeholder = { Text("Mild stiffness, no fever") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_symptoms_input")
            )

            if (initialEntry == null) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("journal_pick_photo_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (pickedPhotoUri != null) "Photo Attached (Tap to Replace)" else "Attach Optional Photo (Photo Picker)")
                }

                Text(
                    text = "VoxCare stores photos strictly for your personal log and caregiver/clinician review. It never analyzes or diagnoses wounds from photos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = shareWithCaregiver && caregiverSharingAllowed,
                    enabled = caregiverSharingAllowed,
                    onCheckedChange = { shareWithCaregiver = it }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (caregiverSharingAllowed) {
                        "Share with caregiver (${caregiverName.ifBlank { "Authorized" }})"
                    } else {
                        "Enable caregiver consent in Settings to share"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Button(
                onClick = {
                    onSave(
                        title,
                        selectedType,
                        notes,
                        symptoms,
                        pickedPhotoUri,
                        shareWithCaregiver && caregiverSharingAllowed
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("journal_save_button")
            ) {
                Text(if (initialEntry == null) "Save Care Journal Entry" else "Update Care Journal Entry")
            }
        }
    }
}
