package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ai.StructuredVoiceNoteDraft
import com.example.data.model.NoteCategory
import com.example.data.model.PatientProfile
import com.example.data.model.SpeakerRole
import com.example.data.model.UiState
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.EditSavedVoiceNoteDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.SavedVoiceNoteCard
import com.example.ui.components.SearchableLanguagePickerSheet
import com.example.ui.components.StructuredVoiceNotePreviewCard
import com.example.ui.components.VoiceNoteDetailDialog
import com.example.ui.components.VoiceWaveformCanvas
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.VoxOrangeDeep
import com.example.ui.theme.fontFamilyForScript
import com.example.voice.MAX_NOTE_RECORDING_SECONDS
import com.example.voice.UncertainTermHighlight
import com.example.voice.VoiceEngineState
import com.example.voice.VoxVoiceManager

private enum class NotesDateFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    WEEK("Last 7 days")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceNotesScreen(
    language: VoxLanguage,
    spokenLanguage: VoxLanguage,
    profile: PatientProfile?,
    voiceNotesState: UiState<List<VoiceNote>>,
    draftState: StructuredVoiceNoteDraft?,
    isProcessingNote: Boolean,
    voiceEngineState: VoiceEngineState,
    partialTranscript: String,
    rmsLevel: Float,
    speechError: String?,
    isSpeechRecognitionSupported: Boolean,
    recordingDurationSeconds: Int = 0,
    uncertainTerms: List<UncertainTermHighlight> = emptyList(),
    recordingCategory: NoteCategory = NoteCategory.PATIENT_NOTE,
    recordingSpeakerRole: SpeakerRole = SpeakerRole.PATIENT,
    recordingClinicianName: String = "",
    onChangeRecordingContext: (NoteCategory, SpeakerRole, String) -> Unit = { _, _, _ -> },
    onChangeSpokenLanguage: (VoxLanguage) -> Unit,
    onStartDictation: () -> Unit,
    onStartDictationWithContext: ((NoteCategory, SpeakerRole, String, Boolean) -> Unit)? = null,
    onPauseListening: () -> Unit = {},
    onResumeListening: () -> Unit = {},
    onRetryListening: () -> Unit = {},
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onProcessManualTranscript: (String) -> Unit,
    onProcessManualTranscriptWithContext: ((String, NoteCategory, SpeakerRole, String) -> Unit)? = null,
    onSaveDraft: (StructuredVoiceNoteDraft, Boolean) -> Unit,
    onDiscardDraft: () -> Unit,
    onUpdateNote: (VoiceNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSpeakNote: (VoiceNote) -> Unit,
    onOpenPhotoJournal: () -> Unit,
    pendingRetryCount: Int = 0,
    onRetryOfflineSync: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current

    var selectedTab by remember(recordingCategory) {
        mutableStateOf(
            if (recordingCategory == NoteCategory.DOCTOR_ADVICE) NoteCategory.DOCTOR_ADVICE else NoteCategory.PATIENT_NOTE
        )
    }
    var selectedSpeakerRole by remember(recordingSpeakerRole) { mutableStateOf(recordingSpeakerRole) }
    var clinicianName by remember(recordingClinicianName) { mutableStateOf(recordingClinicianName) }

    var searchQuery by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(NotesDateFilter.ALL) }
    var manualInput by remember { mutableStateOf("") }
    var showSpokenPicker by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var retainAudioConsent by remember { mutableStateOf(false) }

    var detailSavedNote by remember { mutableStateOf<VoiceNote?>(null) }
    var editingSavedNote by remember { mutableStateOf<VoiceNote?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<VoiceNote?>(null) }

    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var micPermissionDenied by remember { mutableStateOf(false) }

    fun launchActualRecording(retainAudio: Boolean) {
        if (onStartDictationWithContext != null) {
            onStartDictationWithContext(selectedTab, selectedSpeakerRole, clinicianName.trim(), retainAudio)
        } else {
            onStartDictation()
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micPermissionGranted = granted
        if (granted) {
            micPermissionDenied = false
            showConsentDialog = true
        } else {
            micPermissionDenied = true
        }
    }

    fun requestStartRecordingFlow() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        micPermissionGranted = granted
        if (granted) {
            showConsentDialog = true
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val isListening = voiceEngineState == VoiceEngineState.LISTENING
    val isPaused = voiceEngineState == VoiceEngineState.PAUSED
    val isSpeaking = voiceEngineState == VoiceEngineState.SPEAKING

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("voice_notes_list"),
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
                            text = strings.voiceNotesTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = semantic.headingColor
                        )
                        Text(
                            text = strings.voiceNotesSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPhotoJournal,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("voice_notes_open_photo_journal_button")
                    ) {
                        Icon(Icons.Rounded.Book, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.quickJournal)
                    }
                }
            }

            if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                item {
                    LocalizationFallbackBanner(language = language)
                }
            }

            if (pendingRetryCount > 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = semantic.warningContainer,
                        border = BorderStroke(1.dp, semantic.warning),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_notes_pending_sync_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$pendingRetryCount record(s) queued offline waiting to sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onWarningContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRetryOfflineSync,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("voice_notes_retry_sync_button")
                            ) {
                                Text("Retry Sync", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Two Distinct Streams: Patient Notes | Doctor's Advice
            item {
                val tabIndex = if (selectedTab == NoteCategory.DOCTOR_ADVICE) 1 else 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    TabRow(
                        selectedTabIndex = tabIndex,
                        containerColor = Color.Transparent
                    ) {
                        Tab(
                            selected = tabIndex == 0,
                            onClick = {
                                selectedTab = NoteCategory.PATIENT_NOTE
                                selectedSpeakerRole = SpeakerRole.PATIENT
                                onChangeRecordingContext(NoteCategory.PATIENT_NOTE, SpeakerRole.PATIENT, clinicianName)
                            },
                            icon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            text = { Text("Patient Notes", maxLines = 1) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notes_tab_patient")
                        )
                        Tab(
                            selected = tabIndex == 1,
                            onClick = {
                                selectedTab = NoteCategory.DOCTOR_ADVICE
                                selectedSpeakerRole = SpeakerRole.DOCTOR
                                onChangeRecordingContext(NoteCategory.DOCTOR_ADVICE, SpeakerRole.DOCTOR, clinicianName)
                            },
                            icon = { Icon(Icons.Rounded.MedicalServices, contentDescription = null) },
                            text = { Text("Doctor's Advice", maxLines = 1) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notes_tab_doctor")
                        )
                    }
                }
            }

            // Common Recording & Manual Capture Card
            item {
                VoxCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = if (isListening || isPaused) VoxOrangeDeep else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "Record Doctor's Advice"
                                } else {
                                    "Record Patient Note"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "Capture spoken doctor care guidance or follow-ups (patient-recorded)."
                                } else {
                                    "Report how you feel, pain, dressing notes, or questions."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showSpokenPicker = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_notes_spoken_language_button")
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = spokenLanguage.nativeLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = fontFamilyForScript(spokenLanguage.scriptFamily)
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Speaker Attribution (Manually Selected — Never Guessed from Voice)",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.headingColor
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedSpeakerRole == SpeakerRole.PATIENT,
                            onClick = {
                                selectedSpeakerRole = SpeakerRole.PATIENT
                                onChangeRecordingContext(selectedTab, SpeakerRole.PATIENT, clinicianName)
                            },
                            label = { Text("Patient") },
                            modifier = Modifier.testTag("speaker_role_patient")
                        )
                        FilterChip(
                            selected = selectedSpeakerRole == SpeakerRole.DOCTOR,
                            onClick = {
                                selectedSpeakerRole = SpeakerRole.DOCTOR
                                onChangeRecordingContext(selectedTab, SpeakerRole.DOCTOR, clinicianName)
                            },
                            label = { Text("Doctor") },
                            modifier = Modifier.testTag("speaker_role_doctor")
                        )
                        FilterChip(
                            selected = selectedSpeakerRole == SpeakerRole.OTHER,
                            onClick = {
                                selectedSpeakerRole = SpeakerRole.OTHER
                                onChangeRecordingContext(selectedTab, SpeakerRole.OTHER, clinicianName)
                            },
                            label = { Text("Other") },
                            modifier = Modifier.testTag("speaker_role_other")
                        )
                        FilterChip(
                            selected = selectedSpeakerRole == SpeakerRole.UNKNOWN,
                            onClick = {
                                selectedSpeakerRole = SpeakerRole.UNKNOWN
                                onChangeRecordingContext(selectedTab, SpeakerRole.UNKNOWN, clinicianName)
                            },
                            label = { Text("Unknown") },
                            modifier = Modifier.testTag("speaker_role_unknown")
                        )
                    }

                    if (selectedTab == NoteCategory.DOCTOR_ADVICE || selectedSpeakerRole == SpeakerRole.DOCTOR) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = clinicianName,
                            onValueChange = {
                                clinicianName = it
                                onChangeRecordingContext(selectedTab, selectedSpeakerRole, it)
                            },
                            label = { Text("Clinician Name (Optional)") },
                            placeholder = { Text("e.g. Dr. Meera Nair") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notes_clinician_name_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isListening -> VoxOrangeDeep
                                isPaused -> semantic.warning
                                isProcessingNote -> semantic.midnightNavy
                                else -> MaterialTheme.colorScheme.primary
                            },
                            shadowElevation = 4.dp,
                            onClick = {
                                when {
                                    isListening -> onStopListening()
                                    isPaused -> onResumeListening()
                                    isSpeaking -> onStopSpeaking()
                                    isProcessingNote -> Unit
                                    else -> requestStartRecordingFlow()
                                }
                            },
                            modifier = Modifier
                                .size(76.dp)
                                .testTag("voice_notes_mic_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    isProcessingNote -> CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    isListening -> Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Finish recording",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    isPaused -> Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Resume recording",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    isSpeaking -> Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = strings.stopAudio,
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Start voice recording",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        if (!isListening && !isPaused && !isProcessingNote) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { requestStartRecordingFlow() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("notes_record_primary_button")
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                        "Record Doctor's Advice"
                                    } else {
                                        "Record Patient Note"
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceWaveformCanvas(
                                isActive = isListening || isSpeaking,
                                rmsLevel = rmsLevel,
                                barColor = if (isListening) VoxOrangeDeep else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${VoxVoiceManager.formatDurationMmSs(recordingDurationSeconds)} / ${VoxVoiceManager.formatDurationMmSs(MAX_NOTE_RECORDING_SECONDS)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isListening) VoxOrangeDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("recording_duration_timer")
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        val statusText = when {
                            isProcessingNote -> "Transcribing & structuring your note…"
                            isListening -> strings.voiceListening
                            isPaused -> "Recording paused — tap Resume or Finish"
                            isSpeaking -> strings.voiceSpeaking
                            else -> "Tap mic to record with review before saving"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor,
                            textAlign = TextAlign.Center
                        )

                        if ((isListening || isPaused) && partialTranscript.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "\"$partialTranscript\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }

                        if (isListening || isPaused) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { if (isPaused) onResumeListening() else onPauseListening() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("notes_pause_resume_button")
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isPaused) "Resume" else "Pause")
                                }
                                OutlinedButton(
                                    onClick = onCancelListening,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("voice_notes_cancel_listening_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                                OutlinedButton(
                                    onClick = onRetryListening,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("notes_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry")
                                }
                                Button(
                                    onClick = onStopListening,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("voice_notes_stop_listening_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                        }
                    }

                    if (!isSpeechRecognitionSupported) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Device speech recognition is unavailable here. Type or paste speech below to review and save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!micPermissionGranted && micPermissionDenied) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantic.emergencyContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.micPermissionRationaleBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onEmergencyContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                                    Text(strings.grantMicPermissionLabel)
                                }
                            }
                        }
                    }

                    if (!speechError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ErrorStateCard(
                            message = speechError,
                            actionLabel = strings.retrySpeechLabel,
                            onRetry = { requestStartRecordingFlow() }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        label = {
                            Text(
                                if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "Or type / paste doctor's spoken advice"
                                } else {
                                    "Or type / paste voice transcript"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "e.g. Dr. Nair said keep bandage dry and review Friday."
                                } else {
                                    "e.g. Changed evening dressing with saline, mild knee soreness."
                                }
                            )
                        },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_notes_manual_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val text = manualInput.trim()
                            if (text.isNotBlank()) {
                                manualInput = ""
                                if (onProcessManualTranscriptWithContext != null) {
                                    onProcessManualTranscriptWithContext(
                                        text,
                                        selectedTab,
                                        selectedSpeakerRole,
                                        clinicianName.trim()
                                    )
                                } else {
                                    onProcessManualTranscript(text)
                                }
                            }
                        },
                        enabled = manualInput.isNotBlank() && !isProcessingNote,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("voice_notes_process_manual_button")
                    ) {
                        Text("Review as Structured Note")
                    }
                }
            }

            // Structured Draft Preview & Review Card
            if (draftState != null) {
                item(key = "voice_note_draft_preview") {
                    StructuredVoiceNotePreviewCard(
                        draft = draftState,
                        uncertainTerms = uncertainTerms,
                        caregiverConsentEnabled = profile?.consentCaregiverShare == true,
                        caregiverName = profile?.caregiverName.orEmpty(),
                        onSave = onSaveDraft,
                        onRecordAgain = {
                            onDiscardDraft()
                            requestStartRecordingFlow()
                        },
                        onCancel = onDiscardDraft
                    )
                }
            }

            // Search & Date Filter for Saved Notes
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                            "Saved Doctor's Advice"
                        } else {
                            "Saved Patient Notes"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search transcripts, clinician, medication, summary…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search notes") },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notes_search_input")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NotesDateFilter.entries.forEach { filter ->
                            val filterTag = when (filter) {
                                NotesDateFilter.ALL -> "notes_filter_all"
                                NotesDateFilter.TODAY -> "notes_filter_today"
                                NotesDateFilter.WEEK -> "notes_filter_week"
                            }
                            FilterChip(
                                selected = dateFilter == filter,
                                onClick = { dateFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag(filterTag)
                            )
                        }
                    }
                }
            }

            when (voiceNotesState) {
                is UiState.Loading -> item { LoadingStateBox("Loading saved notes…") }
                is UiState.Error -> item { ErrorStateCard(voiceNotesState.message) }
                is UiState.Success -> {
                    val nowMs = System.currentTimeMillis()
                    val query = searchQuery.trim().lowercase()
                    val filteredNotes = voiceNotesState.data.filter { note ->
                        val matchesStream = when (selectedTab) {
                            NoteCategory.PATIENT_NOTE -> note.categoryEnum() != NoteCategory.DOCTOR_ADVICE
                            NoteCategory.DOCTOR_ADVICE -> note.categoryEnum() == NoteCategory.DOCTOR_ADVICE
                            NoteCategory.UNKNOWN -> true
                        }
                        val matchesDate = when (dateFilter) {
                            NotesDateFilter.ALL -> true
                            NotesDateFilter.TODAY -> note.createdAtMillis == 0L || (nowMs - note.createdAtMillis) <= 86_400_000L
                            NotesDateFilter.WEEK -> note.createdAtMillis == 0L || (nowMs - note.createdAtMillis) <= 7L * 86_400_000L
                        }
                        val matchesQuery = query.isEmpty() || listOf(
                            note.originalTranscript,
                            note.translatedTranscript,
                            note.summary,
                            note.patientObservation,
                            note.painOrDiscomfort,
                            note.careActivity,
                            note.clinicianName,
                            note.mentionedMedication,
                            note.mentionedPrecautions
                        ).any { it.lowercase().contains(query) }

                        matchesStream && matchesDate && matchesQuery
                    }

                    if (filteredNotes.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    Icons.Rounded.MedicalServices
                                } else {
                                    Icons.Rounded.Mic
                                },
                                title = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "No Saved Doctor's Advice"
                                } else {
                                    "No Saved Patient Notes"
                                },
                                subtitle = if (searchQuery.isNotBlank()) {
                                    "No notes matched your search or date filter."
                                } else if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                                    "Record clinician instructions or follow-up advice so you can review them clearly in your preferred language."
                                } else {
                                    strings.voiceNotesEmptyState
                                }
                            )
                        }
                    } else {
                        items(filteredNotes, key = { it.id }) { note ->
                            SavedVoiceNoteCard(
                                note = note,
                                onOpenDetails = { detailSavedNote = note },
                                onSpeak = { onSpeakNote(note) },
                                onToggleShare = {
                                    onUpdateNote(note.copy(sharedWithCaregiver = !note.sharedWithCaregiver))
                                },
                                onEdit = { editingSavedNote = note },
                                onDelete = { pendingDeleteNote = note }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("Recording Notice & Consent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedTab == NoteCategory.DOCTOR_ADVICE) {
                            "Ensure everyone present knows you are recording doctor's advice. VoxCare transcribes speech and builds a draft for you to review—notes are never saved automatically."
                        } else {
                            "VoxCare transcribes your spoken update into a draft for review before saving. Patient notes remain patient-reported and private unless you choose to share."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = retainAudioConsent,
                            onCheckedChange = { retainAudioConsent = it },
                            modifier = Modifier.testTag("retain_audio_consent_checkbox")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Optional: retain local audio recording with explicit consent (off by default — deleted automatically if discarded or note deleted)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val shouldRetain = retainAudioConsent
                        showConsentDialog = false
                        launchActualRecording(shouldRetain)
                    },
                    modifier = Modifier.testTag("recording_consent_confirm_button")
                ) {
                    Text("Start Recording")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSpokenPicker) {
        SearchableLanguagePickerSheet(
            title = strings.spokenLanguageLabel,
            selectedLanguage = spokenLanguage,
            onSelectLanguage = onChangeSpokenLanguage,
            onDismiss = { showSpokenPicker = false }
        )
    }

    detailSavedNote?.let { target ->
        VoiceNoteDetailDialog(
            note = target,
            onDismiss = { detailSavedNote = null },
            onSpeak = { onSpeakNote(target) },
            onEdit = { editingSavedNote = target },
            onDelete = { pendingDeleteNote = target }
        )
    }

    editingSavedNote?.let { target ->
        EditSavedVoiceNoteDialog(
            note = target,
            caregiverConsentEnabled = profile?.consentCaregiverShare == true,
            onDismiss = { editingSavedNote = null },
            onSave = { updated ->
                onUpdateNote(updated)
                editingSavedNote = null
            }
        )
    }

    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text(strings.deleteEntryConfirmTitle) },
            text = {
                Text(
                    "Delete this ${target.categoryEnum().displayLabel.lowercase()}? This permanently removes the transcript, summary, and any associated recording reference."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(target.id)
                        pendingDeleteNote = null
                    },
                    modifier = Modifier.testTag("voice_note_confirm_delete_button")
                ) {
                    Text(strings.deleteEntryLabel, color = semantic.emergency)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
