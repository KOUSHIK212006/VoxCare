package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.UiState
import com.example.data.model.VoiceMessage
import com.example.data.model.VoiceRole
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.EscalationAlertCard
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.SearchableLanguagePickerSheet
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoiceWaveformCanvas
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalReduceAnimations
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.VoxOrangeDeep
import com.example.ui.theme.fontFamilyForScript
import com.example.voice.LanguageDetectionResult
import com.example.voice.TtsVoiceStatus
import com.example.voice.VoiceEngineState

@Composable
fun VoiceAssistantScreen(
    language: VoxLanguage,
    onSelectLanguage: (VoxLanguage) -> Unit,
    voiceEngineState: VoiceEngineState,
    partialTranscript: String,
    transcriptDraft: String,
    rmsLevel: Float,
    autoSendSpeech: Boolean,
    detectedLanguageInfo: LanguageDetectionResult?,
    ttsAvailability: Map<VoxLanguage, TtsVoiceStatus>,
    ttsFallbackWarning: String?,
    speechError: String?,
    streamingReply: String,
    aiError: String?,
    activeEscalation: Boolean,
    isSpeechRecognitionSupported: Boolean,
    historyState: UiState<List<VoiceMessage>>,
    onBack: (() -> Unit)? = null,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onCancelListening: () -> Unit = onStopListening,
    onStopSpeaking: () -> Unit,
    onRepeatLast: () -> Unit,
    onUpdateTranscriptDraft: (String) -> Unit,
    onSubmitTranscriptDraft: () -> Unit,
    onClearTranscriptDraft: () -> Unit,
    onToggleAutoSendSpeech: (Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onSendQuestion: (String) -> Unit,
    onSpeakMessage: (VoiceMessage) -> Unit,
    onClearHistory: () -> Unit,
    onLocateNearbyCare: () -> Unit,
    onDismissEscalation: () -> Unit
) {
    if (onBack != null) {
        BackHandler { onBack() }
    }

    val context = LocalContext.current
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    val reduceAnimations = LocalReduceAnimations.current
    var textQuestion by remember { mutableStateOf("") }
    var showLanguagePicker by remember { mutableStateOf(false) }

    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var micPermissionDeniedHint by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micPermissionGranted = granted
        if (granted) {
            micPermissionDeniedHint = false
            onStartListening()
        } else {
            micPermissionDeniedHint = true
        }
    }

    val history = (historyState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(history.size, streamingReply) {
        if (history.isNotEmpty()) {
            listState.animateScrollToItem(history.size - 1)
        }
    }

    val isActiveWaveform = voiceEngineState == VoiceEngineState.LISTENING ||
        voiceEngineState == VoiceEngineState.SPEAKING

    val pulseScale = if (isActiveWaveform && !reduceAnimations) {
        val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
        val anim by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.14f + (rmsLevel * 0.1f),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )
        anim
    } else {
        1f
    }

    val orbColor by animateColorAsState(
        targetValue = when (voiceEngineState) {
            VoiceEngineState.LISTENING -> VoxOrangeDeep
            VoiceEngineState.PAUSED -> semantic.warning
            VoiceEngineState.PROCESSING -> semantic.midnightNavy
            VoiceEngineState.SPEAKING -> MaterialTheme.colorScheme.primary
            VoiceEngineState.IDLE -> MaterialTheme.colorScheme.primary
        },
        label = "orb_color"
    )

    val selectedTtsMissing = ttsAvailability[language] == TtsVoiceStatus.MISSING_VOICE_PACK

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.voiceAssistantTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = semantic.headingColor
                    )
                    Text(
                        text = strings.safetyFooterNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (history.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("voice_clear_history_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LanguageSelectorRow(
                selectedLanguage = language,
                onSelectLanguage = onSelectLanguage,
                onOpenAllLanguages = { showLanguagePicker = true }
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("voice_scroll_list"),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                    item(key = "lang_fallback_banner") {
                        LocalizationFallbackBanner(language = language)
                    }
                }

                if (activeEscalation) {
                    item(key = "escalation_banner") {
                        EscalationAlertCard(
                            title = strings.escalationBannerTitle,
                            body = strings.escalationBannerBody,
                            ctaLabel = strings.findNearbyCareCta,
                            onLocateNearbyCare = onLocateNearbyCare,
                            onDismiss = onDismissEscalation
                        )
                    }
                }

                if (ttsFallbackWarning != null || selectedTtsMissing) {
                    item(key = "tts_warning_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = semantic.warningContainer,
                            border = BorderStroke(1.dp, semantic.warning),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = semantic.warning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = ttsFallbackWarning ?: strings.ttsMissingPackNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onWarningContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = onOpenTtsSettings,
                                    modifier = Modifier.testTag("voice_tts_settings_button")
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.ttsOpenSettingsLabel)
                                }
                            }
                        }
                    }
                }

                // Voice Interaction Hub Card
                item(key = "voice_hub_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(112.dp)
                                        .scale(pulseScale)
                                        .clip(CircleShape)
                                        .background(orbColor.copy(alpha = 0.16f))
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = orbColor,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .size(86.dp)
                                        .clickable {
                                            when (voiceEngineState) {
                                                VoiceEngineState.LISTENING, VoiceEngineState.PAUSED -> onStopListening()
                                                VoiceEngineState.SPEAKING -> onStopSpeaking()
                                                VoiceEngineState.PROCESSING -> Unit
                                                VoiceEngineState.IDLE -> {
                                                    val granted = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    micPermissionGranted = granted
                                                    if (granted) {
                                                        onStartListening()
                                                    } else {
                                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                }
                                            }
                                        }
                                        .testTag("voice_mic_orb_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (voiceEngineState) {
                                            VoiceEngineState.PROCESSING -> {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    modifier = Modifier.size(32.dp),
                                                    strokeWidth = 3.dp
                                                )
                                            }
                                            VoiceEngineState.LISTENING, VoiceEngineState.PAUSED -> {
                                                Icon(
                                                    imageVector = Icons.Rounded.Stop,
                                                    contentDescription = strings.tapToStopListening,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                            VoiceEngineState.SPEAKING -> {
                                                Icon(
                                                    imageVector = Icons.Rounded.GraphicEq,
                                                    contentDescription = strings.stopAudio,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                            VoiceEngineState.IDLE -> {
                                                Icon(
                                                    imageVector = Icons.Rounded.Mic,
                                                    contentDescription = strings.tapMicToSpeak,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(38.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            VoiceWaveformCanvas(
                                isActive = isActiveWaveform,
                                rmsLevel = rmsLevel,
                                barColor = orbColor
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            val stateLabel = when (voiceEngineState) {
                                VoiceEngineState.IDLE -> strings.tapMicToSpeak
                                VoiceEngineState.LISTENING -> strings.voiceListening
                                VoiceEngineState.PAUSED -> "Recording paused"
                                VoiceEngineState.PROCESSING -> strings.voiceProcessing
                                VoiceEngineState.SPEAKING -> strings.voiceSpeaking
                            }
                            Text(
                                text = stateLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusBadgePill(
                                icon = when (voiceEngineState) {
                                    VoiceEngineState.LISTENING -> Icons.Rounded.GraphicEq
                                    VoiceEngineState.PAUSED -> Icons.Rounded.Pause
                                    VoiceEngineState.PROCESSING -> Icons.Rounded.AutoAwesome
                                    VoiceEngineState.SPEAKING -> Icons.Rounded.RecordVoiceOver
                                    VoiceEngineState.IDLE -> Icons.Rounded.Mic
                                },
                                label = when (voiceEngineState) {
                                    VoiceEngineState.LISTENING -> "Listening"
                                    VoiceEngineState.PAUSED -> "Paused"
                                    VoiceEngineState.PROCESSING -> "Processing"
                                    VoiceEngineState.SPEAKING -> "Speaking"
                                    VoiceEngineState.IDLE -> "Ready"
                                },
                                containerColor = when (voiceEngineState) {
                                    VoiceEngineState.LISTENING -> semantic.emergencyContainer
                                    VoiceEngineState.PAUSED -> semantic.warningContainer
                                    VoiceEngineState.PROCESSING -> semantic.softBlueTint
                                    VoiceEngineState.SPEAKING -> MaterialTheme.colorScheme.primaryContainer
                                    VoiceEngineState.IDLE -> semantic.softBlueTint
                                },
                                contentColor = when (voiceEngineState) {
                                    VoiceEngineState.LISTENING -> semantic.onEmergencyContainer
                                    VoiceEngineState.PAUSED -> semantic.onWarningContainer
                                    VoiceEngineState.PROCESSING -> semantic.headingColor
                                    VoiceEngineState.SPEAKING -> MaterialTheme.colorScheme.onPrimaryContainer
                                    VoiceEngineState.IDLE -> semantic.headingColor
                                }
                            )

                            if (detectedLanguageInfo != null && voiceEngineState != VoiceEngineState.LISTENING) {
                                Spacer(modifier = Modifier.height(6.dp))
                                StatusBadgePill(
                                    icon = Icons.Rounded.Translate,
                                    label = "I heard ${detectedLanguageInfo.mixedLabel ?: detectedLanguageInfo.primaryLanguage.nativeLabel}",
                                    containerColor = semantic.softBlueTint,
                                    contentColor = semantic.headingColor
                                )
                            }

                            if (partialTranscript.isNotBlank() && voiceEngineState == VoiceEngineState.LISTENING) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "\"$partialTranscript\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            } else if (voiceEngineState == VoiceEngineState.IDLE && transcriptDraft.isBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.voiceIdleHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (voiceEngineState == VoiceEngineState.LISTENING) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = onCancelListening,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("voice_cancel_listening_button")
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cancel")
                                    }
                                    Button(
                                        onClick = onStopListening,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("voice_stop_listening_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.tapToStopListening)
                                    }
                                }
                            }

                            if (!isSpeechRecognitionSupported) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "On-device speech recognition is unavailable here. Type or tap a prompt below; Gemini Q&A & audio playback work normally.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (!micPermissionGranted || micPermissionDeniedHint) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (micPermissionDeniedHint) semantic.emergencyContainer else semantic.softBlueTint,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.micPermissionRationaleTitle,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (micPermissionDeniedHint) semantic.onEmergencyContainer else semantic.headingColor
                                            )
                                            Text(
                                                text = strings.micPermissionRationaleBody,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (micPermissionDeniedHint) semantic.onEmergencyContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        OutlinedButton(
                                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(strings.grantMicPermissionLabel)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = autoSendSpeech,
                                        onCheckedChange = onToggleAutoSendSpeech,
                                        modifier = Modifier.testTag("voice_autosend_switch")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.autoSendVoiceLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (voiceEngineState == VoiceEngineState.SPEAKING) {
                                        Button(
                                            onClick = onStopSpeaking,
                                            colors = ButtonDefaults.buttonColors(containerColor = semantic.emergency),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("voice_stop_speech_button")
                                        ) {
                                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.stopAudio)
                                        }
                                    }
                                    if (history.any { it.roleEnum() == VoiceRole.ASSISTANT }) {
                                        OutlinedButton(
                                            onClick = onRepeatLast,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("voice_repeat_button")
                                        ) {
                                            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.repeatLastAnswer)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (transcriptDraft.isNotBlank()) {
                    item(key = "transcript_preview") {
                        EditableTranscriptPreviewCard(
                            draft = transcriptDraft,
                            detectedInfo = detectedLanguageInfo,
                            title = strings.reviewTranscriptTitle,
                            hint = strings.reviewTranscriptHint,
                            askLabel = strings.askVoxCareButton,
                            onUpdateDraft = onUpdateTranscriptDraft,
                            onSubmitDraft = onSubmitTranscriptDraft,
                            onClearDraft = onClearTranscriptDraft
                        )
                    }
                }

                if (speechError != null) {
                    item(key = "speech_error_card") {
                        ErrorStateCard(
                            message = speechError,
                            actionLabel = strings.retrySpeechLabel,
                            onRetry = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartListening() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        )
                    }
                }

                if (aiError != null) {
                    item(key = "ai_error_card") {
                        ErrorStateCard(message = aiError)
                    }
                }

                if (history.isEmpty() && streamingReply.isBlank()) {
                    item {
                        Text(
                            text = strings.suggestedQuestionsLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val starters = listOf(strings.suggestedQ1, strings.suggestedQ2, strings.suggestedQ3)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            starters.forEachIndexed { idx, prompt ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = semantic.softBlueTint,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    onClick = { onSendQuestion(prompt) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("voice_starter_prompt_$idx")
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = semantic.onSoftBlue,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                items(history, key = { it.id }) { msg ->
                    val isUser = msg.roleEnum() == VoiceRole.USER
                    val msgLang = VoxLanguage.fromCode(msg.languageCode)
                    VoxCard(
                        containerColor = if (isUser) {
                            semantic.orangeTint
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        borderColor = if (msg.escalationAlert && !isUser) {
                            semantic.emergency
                        } else if (isUser) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isUser) "You" else "VoxCare Companion",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUser) MaterialTheme.colorScheme.primary else semantic.headingColor
                                )
                                if (msg.escalationAlert && !isUser) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusBadgePill(
                                        icon = Icons.Rounded.WarningAmber,
                                        label = "Urgent",
                                        containerColor = semantic.emergencyContainer,
                                        contentColor = semantic.onEmergencyContainer
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = msg.timestampLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isUser) {
                                    IconButton(
                                        onClick = { onSpeakMessage(msg) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Hear response",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = fontFamilyForScript(msgLang.scriptFamily)
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (streamingReply.isNotBlank()) {
                    item {
                        VoxCard(
                            containerColor = MaterialTheme.colorScheme.surface,
                            borderColor = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "VoxCare Companion",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = semantic.headingColor
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = streamingReply,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = fontFamilyForScript(language.scriptFamily)
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textQuestion,
                    onValueChange = { textQuestion = it },
                    placeholder = { Text(strings.typeQuestionHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_text_input")
                )
                Button(
                    onClick = {
                        val q = textQuestion.trim()
                        if (q.isNotBlank()) {
                            textQuestion = ""
                            onSendQuestion(q)
                        }
                    },
                    enabled = textQuestion.isNotBlank() && voiceEngineState != VoiceEngineState.PROCESSING,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("voice_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.sendLabel
                    )
                }
            }
        }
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

@Composable
private fun EditableTranscriptPreviewCard(
    draft: String,
    detectedInfo: LanguageDetectionResult?,
    title: String,
    hint: String,
    askLabel: String,
    onUpdateDraft: (String) -> Unit,
    onSubmitDraft: () -> Unit,
    onClearDraft: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val medicalChips = listOf("dressing", "saline", "gauze", "fever", "pain", "medicine")

    VoxCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("voice_transcript_preview_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = semantic.headingColor
                )
            }
            if (detectedInfo != null) {
                StatusBadgePill(
                    icon = Icons.Rounded.Translate,
                    label = detectedInfo.mixedLabel ?: detectedInfo.primaryLanguage.nativeLabel
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = draft,
            onValueChange = onUpdateDraft,
            minLines = 2,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_transcript_draft_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            medicalChips.forEach { term ->
                AssistChip(
                    onClick = {
                        val updated = if (draft.endsWith(" ")) "$draft$term" else "$draft $term"
                        onUpdateDraft(updated.trim())
                    },
                    label = { Text("+ $term", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onClearDraft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_clear_draft_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Discard")
            }
            Button(
                onClick = onSubmitDraft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("voice_submit_draft_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(askLabel)
            }
        }
    }
}
