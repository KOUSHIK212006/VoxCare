package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.VoxAppPreferences
import com.example.data.local.VoxAsrProviderChoice
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxTtsProviderChoice
import com.example.data.local.VoxVoiceEngineMode
import com.example.data.ai.LocalModelAccess
import com.example.data.ai.LocalModelStatus
import com.example.data.model.CaregiverLink
import com.example.data.model.PatientCondition
import com.example.data.model.PatientProfile
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.ConditionManagerDialog
import com.example.ui.components.LanguagePickerField
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.SearchableLanguagePickerSheet
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.ThemeSelectorRow
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.VoxThemeMode
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

private enum class SettingsLanguageTarget {
    DISPLAY,
    SPOKEN,
    VOICE_OUTPUT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    language: VoxLanguage,
    themeMode: VoxThemeMode,
    preferences: VoxAppPreferences,
    localModelManager: LocalModelAccess? = null,
    profile: PatientProfile?,
    caregiverLinksState: UiState<List<CaregiverLink>>,
    voiceDiagnostics: String,
    onBack: () -> Unit,
    onUpdatePreferences: ((VoxAppPreferences) -> VoxAppPreferences) -> Unit,
    onSelectThemeMode: (VoxThemeMode) -> Unit,
    onSaveProfile: (PatientProfile) -> Unit,
    onUpdateConditions: (List<PatientCondition>, Boolean) -> Unit = { _, _ -> },
    onTestVoice: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onOpenReminders: () -> Unit,
    onSendTestNotification: () -> Unit,
    onOpenCaregiverHub: () -> Unit,
    onRevokeCaregiverLink: (String) -> Unit,
    onDeleteAllData: () -> Unit,
    onOpenIntegrationStatus: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelStatusFlow = remember(localModelManager) {
        localModelManager?.status ?: MutableStateFlow(LocalModelStatus.NotDownloaded)
    }
    val localModelStatus by modelStatusFlow.collectAsState()
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current

    var pickerTarget by remember { mutableStateOf<SettingsLanguageTarget?>(null) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showConditionsDialog by remember { mutableStateOf(false) }
    var showModelDownloadConsent by remember { mutableStateOf(false) }
    var showModelDeleteConfirmation by remember { mutableStateOf(false) }

    // Editable profile fields
    var fullName by remember(profile?.patientName) { mutableStateOf(profile?.patientName ?: "") }
    var ageRange by remember(profile?.ageRange) { mutableStateOf(profile?.ageRange ?: "") }
    var procedureType by remember(profile?.procedureType) { mutableStateOf(profile?.procedureType ?: "") }
    var caregiverName by remember(profile?.caregiverName) { mutableStateOf(profile?.caregiverName ?: "") }
    var caregiverPhone by remember(profile?.caregiverPhone) { mutableStateOf(profile?.caregiverPhone ?: "") }
    var caregiverRelation by remember(profile?.caregiverRelation) { mutableStateOf(profile?.caregiverRelation ?: "") }
    var clinicianPhone by remember(profile?.clinicianPhone) { mutableStateOf(profile?.clinicianPhone ?: "") }
    var emergencyNumber by remember(profile?.emergencyNumber) { mutableStateOf(profile?.emergencyNumber ?: "112") }

    var consentHealthData by remember(profile?.consentHealthData) { mutableStateOf(profile?.consentHealthData ?: true) }
    var consentCaregiverShare by remember(profile?.consentCaregiverShare) { mutableStateOf(profile?.consentCaregiverShare ?: false) }
    var consentLocationMaps by remember(profile?.consentLocationMaps) { mutableStateOf(profile?.consentLocationMaps ?: false) }
    var notificationsEnabled by remember(profile?.notificationsEnabled) { mutableStateOf(profile?.notificationsEnabled ?: true) }
    var largeTextEnabled by remember(profile?.largeTextEnabled) { mutableStateOf(profile?.largeTextEnabled ?: false) }
    var hideLockscreenDetails by remember(profile?.privacyHideLockscreenDetails) {
        mutableStateOf(profile?.privacyHideLockscreenDetails ?: true)
    }

    LaunchedEffect(profile) {
        if (profile != null) {
            fullName = profile.patientName
            ageRange = profile.ageRange
            procedureType = profile.procedureType
            caregiverName = profile.caregiverName
            caregiverPhone = profile.caregiverPhone
            caregiverRelation = profile.caregiverRelation
            clinicianPhone = profile.clinicianPhone
            emergencyNumber = profile.emergencyNumber.ifBlank { "112" }
            consentHealthData = profile.consentHealthData
            consentCaregiverShare = profile.consentCaregiverShare
            consentLocationMaps = profile.consentLocationMaps
            notificationsEnabled = profile.notificationsEnabled
            largeTextEnabled = profile.largeTextEnabled
            hideLockscreenDetails = profile.privacyHideLockscreenDetails
        }
    }

    // Live runtime permission checks
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        locationGranted = it
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifGranted = it
    }

    fun openAppSystemSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    val activeCaregiverLinks = ((caregiverLinksState as? UiState.Success)?.data.orEmpty())
        .filter { !it.revoked }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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
                    .testTag("settings_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                    item {
                        LocalizationFallbackBanner(language = language)
                    }
                }

                // SECTION A: Language & Voice
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = "Language & Voice"
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        LanguagePickerField(
                            label = strings.displayLanguageLabel,
                            selectedLanguage = preferences.displayLanguage,
                            onClick = { pickerTarget = SettingsLanguageTarget.DISPLAY },
                            modifier = Modifier.testTag("settings_display_language_picker")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LanguagePickerField(
                            label = strings.spokenLanguageLabel,
                            selectedLanguage = preferences.preferredSpokenLanguage,
                            onClick = { pickerTarget = SettingsLanguageTarget.SPOKEN },
                            modifier = Modifier.testTag("settings_spoken_language_picker")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LanguagePickerField(
                            label = strings.voiceOutputLanguageLabel,
                            selectedLanguage = preferences.voiceOutputLanguage,
                            onClick = { pickerTarget = SettingsLanguageTarget.VOICE_OUTPUT },
                            modifier = Modifier.testTag("settings_output_language_picker")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSwitchRow(
                            title = "Auto-detect spoken language",
                            subtitle = "Detects Kanglish, Hinglish, and Indic scripts automatically.",
                            checked = preferences.autoDetectVoiceLanguage,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(autoDetectVoiceLanguage = checked) }
                            },
                            testTag = "settings_auto_detect_switch"
                        )
                        SettingsSwitchRow(
                            title = "Auto-translate voice notes",
                            subtitle = "Creates a companion translation while preserving the original transcript.",
                            checked = preferences.autoTranslateTranscript,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(autoTranslateTranscript = checked) }
                            },
                            testTag = "settings_auto_translate_switch"
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voice Speed",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", preferences.voiceSpeed),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = preferences.voiceSpeed,
                            onValueChange = { raw ->
                                val stepped = ((raw * 20f).roundToInt() / 20f)
                                    .coerceIn(VoxAppPreferences.MIN_SPEED, VoxAppPreferences.MAX_SPEED)
                                onUpdatePreferences { it.copy(voiceSpeed = stepped) }
                            },
                            valueRange = VoxAppPreferences.MIN_SPEED..VoxAppPreferences.MAX_SPEED,
                            modifier = Modifier.testTag("settings_voice_speed_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Slow (0.75x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Normal (1.0x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Fast (1.25x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Voice Engine",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VoxVoiceEngineMode.entries.forEach { mode ->
                            val isEnhancedUnconfigured = mode == VoxVoiceEngineMode.ENHANCED_MULTILINGUAL &&
                                !VoxPreferencesStore.isEnhancedVoiceBackendConfigured(preferences.remoteVoiceBackendUrl)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = preferences.voiceEngineMode == mode,
                                    onClick = {
                                        onUpdatePreferences { it.copy(voiceEngineMode = mode) }
                                    },
                                    modifier = Modifier.testTag("settings_voice_engine_${mode.code.lowercase()}")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isEnhancedUnconfigured) {
                                            "Optional FastAPI endpoint not configured — using on-device voice automatically."
                                        } else {
                                            mode.description
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Speech Recognition (ASR) Provider",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        VoxAsrProviderChoice.entries.forEach { choice ->
                            val isPartnerBlocked = choice == VoxAsrProviderChoice.WISPR_FLOW_PARTNER
                            val needsBackend = choice.isRemote && !isPartnerBlocked && !preferences.isRemoteVoiceBackendConfigured()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = preferences.asrProviderChoice == choice,
                                    onClick = {
                                        onUpdatePreferences { it.copy(asrProviderChoice = choice) }
                                    },
                                    modifier = Modifier.testTag("settings_asr_provider_${choice.id}")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = choice.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when {
                                            isPartnerBlocked -> "Partner/Enterprise API (platform.wisprflow.ai) not provisioned; Android SpeechRecognizer stays active."
                                            needsBackend -> "Model: ${choice.modelRef} · Configure HTTPS FastAPI URL below to enable; on-device fallback active."
                                            choice.isRemote -> "Model: ${choice.modelRef} · Authenticated via Firebase ID token (on-device fallback ready)."
                                            else -> "Model: ${choice.modelRef} · Active runtime engine."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Voice Output (TTS) Provider",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        VoxTtsProviderChoice.entries.forEach { ttsChoice ->
                            val needsBackend = ttsChoice.isRemote && !preferences.isRemoteVoiceBackendConfigured()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = preferences.ttsProviderChoice == ttsChoice,
                                    onClick = {
                                        onUpdatePreferences { it.copy(ttsProviderChoice = ttsChoice) }
                                    },
                                    modifier = Modifier.testTag("settings_tts_provider_${ttsChoice.id}")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ttsChoice.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (needsBackend) {
                                            "Model: ${ttsChoice.modelRef} · Disabled until HTTPS FastAPI backend is deployed."
                                        } else {
                                            "Model: ${ttsChoice.modelRef}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (preferences.voiceEngineMode == VoxVoiceEngineMode.ENHANCED_MULTILINGUAL ||
                            preferences.asrProviderChoice.isRemote ||
                            preferences.ttsProviderChoice.isRemote
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            var backendUrlDraft by remember(preferences.remoteVoiceBackendUrl) {
                                mutableStateOf(preferences.remoteVoiceBackendUrl)
                            }
                            OutlinedTextField(
                                value = backendUrlDraft,
                                onValueChange = { backendUrlDraft = it },
                                label = { Text("Optional FastAPI HTTPS Backend URL") },
                                placeholder = { Text("https://voice.your-clinic-backend.example") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                isError = backendUrlDraft.isNotBlank() &&
                                    !VoxPreferencesStore.isValidRemoteBackendUrl(backendUrlDraft),
                                supportingText = {
                                    Text(
                                        when {
                                            backendUrlDraft.isBlank() ->
                                                "Leave blank to keep all speech strictly on-device."
                                            !VoxPreferencesStore.isValidRemoteBackendUrl(backendUrlDraft) ->
                                                "Must start with https:// and target a valid public domain."
                                            VoxPreferencesStore.isPlaceholderOrTestBackendUrl(backendUrlDraft) ->
                                                "Example/test hostname detected — not a live production deployment."
                                            else ->
                                                "HTTPS endpoint saved; verify /health/ready under Integration Status."
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_remote_voice_url_input")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    onUpdatePreferences { it.copy(remoteVoiceBackendUrl = backendUrlDraft.trim()) }
                                },
                                enabled = backendUrlDraft.isBlank() ||
                                    VoxPreferencesStore.isValidRemoteBackendUrl(backendUrlDraft),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_save_remote_voice_url_button")
                            ) {
                                Text("Save Backend Endpoint")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = semantic.softBlueTint,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = voiceDiagnostics,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onSoftBlue,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onTestVoice,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_test_voice_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Voice")
                            }
                            OutlinedButton(
                                onClick = onOpenTtsSettings,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_tts_system_button")
                            ) {
                                Text(strings.ttsOpenSettingsLabel)
                            }
                        }
                    }
                }

                if (localModelManager != null) item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.Settings,
                            title = "On-device AI model"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        when (val modelStatus = localModelStatus) {
                            LocalModelStatus.NotDownloaded -> {
                                Text("Status: Not downloaded")
                                Text(
                                    "The optional Qwen model is stored only on this device. It is not downloaded automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showModelDownloadConsent = true },
                                    modifier = Modifier.testTag("local_model_download_button")
                                ) { Text("Download model ? 464 MiB") }
                            }
                            is LocalModelStatus.Downloading -> {
                                Text("Status: Downloading")
                                Text(
                                    "${formatModelBytes(modelStatus.downloadedBytes)} of ${formatModelBytes(modelStatus.totalBytes)}",
                                    modifier = Modifier.testTag("local_model_download_size")
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        if (modelStatus.totalBytes > 0L) {
                                        modelStatus.downloadedBytes.toFloat() / modelStatus.totalBytes
                                        } else 0f
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("local_model_download_progress")
                                )
                            }
                            is LocalModelStatus.Ready -> {
                                Text("Status: Ready ? ${formatModelBytes(modelStatus.downloadedBytes)} verified")
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showModelDeleteConfirmation = true },
                                    modifier = Modifier.testTag("local_model_delete_button")
                                ) { Text("Delete downloaded model") }
                            }
                            is LocalModelStatus.Failed -> {
                                Text("Status: Failed")
                                Text(
                                    when (modelStatus.reason) {
                                        com.example.data.ai.LocalModelFailure.INSUFFICIENT_STORAGE -> "There is not enough free storage for the model. Free storage and retry."
                                        com.example.data.ai.LocalModelFailure.NETWORK -> "The download was interrupted by a network problem. Retry when connected."
                                        com.example.data.ai.LocalModelFailure.INTEGRITY -> "The downloaded file failed its integrity check and was removed. Retry the download."
                                        com.example.data.ai.LocalModelFailure.STORAGE -> "The model could not be saved or removed. Check available storage and retry."
                                        com.example.data.ai.LocalModelFailure.INTERRUPTED -> "The download was interrupted and the partial file was removed. Retry when ready."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showModelDownloadConsent = true },
                                    modifier = Modifier.testTag("local_model_retry_button")
                                ) { Text("Retry model download") }
                            }
                        }
                    }
                }

                // SECTION B: Profile
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.Person,
                            title = "Profile"
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name") },
                            isError = fullName.isBlank(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_profile_name_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = ageRange,
                                onValueChange = { ageRange = it },
                                label = { Text("Age Group") },
                                placeholder = { Text("e.g. 60-69") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = emergencyNumber,
                                onValueChange = { emergencyNumber = it },
                                label = { Text(strings.emergencyNumberLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_emergency_number_input")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = procedureType,
                            onValueChange = { procedureType = it },
                            label = { Text("Recovery Focus / Procedure") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showConditionsDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_manage_conditions_button")
                        ) {
                            val count = profile?.parsedConditions()?.size ?: 0
                            Text("Manage Health Conditions ($count · Patient-reported)")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = caregiverName,
                                onValueChange = { caregiverName = it },
                                label = { Text("Caregiver Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = caregiverPhone,
                                onValueChange = { caregiverPhone = it },
                                label = { Text("Caregiver Phone") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = caregiverRelation,
                                onValueChange = { caregiverRelation = it },
                                label = { Text("Relationship") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = clinicianPhone,
                                onValueChange = { clinicianPhone = it },
                                label = { Text(strings.clinicianPhoneLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val base = profile ?: PatientProfile()
                                onSaveProfile(
                                    base.copy(
                                        patientName = fullName.trim(),
                                        ageRange = ageRange.trim(),
                                        procedureType = procedureType.trim(),
                                        preferredLanguage = preferences.displayLanguageCode,
                                        spokenLanguageCode = preferences.preferredSpokenLanguageCode,
                                        voiceOutputLanguageCode = preferences.voiceOutputLanguageCode,
                                        autoDetectLanguage = preferences.autoDetectVoiceLanguage,
                                        autoTranslateNotes = preferences.autoTranslateTranscript,
                                        voiceSpeed = preferences.voiceSpeed.toDouble(),
                                        voiceEngineMode = preferences.voiceEngineMode.code,
                                        themeMode = themeMode.code,
                                        caregiverName = caregiverName.trim(),
                                        caregiverPhone = caregiverPhone.trim(),
                                        caregiverRelation = caregiverRelation.trim(),
                                        consentHealthData = consentHealthData,
                                        consentCaregiverShare = consentCaregiverShare && consentHealthData,
                                        consentLocationMaps = consentLocationMaps,
                                        notificationsEnabled = notificationsEnabled,
                                        reminderSoundEnabled = preferences.reminderSoundEnabled,
                                        reminderVibrationEnabled = preferences.reminderVibrationEnabled,
                                        largeTextEnabled = largeTextEnabled,
                                        highContrastEnabled = preferences.highContrastEnabled,
                                        reduceAnimationsEnabled = preferences.reduceAnimationsEnabled,
                                        gentleSpeechPace = preferences.voiceGuidanceEnabled,
                                        privacyHideLockscreenDetails = hideLockscreenDetails,
                                        clinicianPhone = clinicianPhone.trim(),
                                        emergencyNumber = emergencyNumber.ifBlank { "112" },
                                        onboardingDone = true
                                    )
                                )
                            },
                            enabled = fullName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_save_profile_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Profile & Settings")
                        }
                    }
                }

                // SECTION C: Caregiver & Sharing
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.Group,
                            title = "Caregiver & Sharing"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Shared data only includes your care plan summary and entries/voice notes you explicitly mark as shared.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingsSwitchRow(
                            title = "Store health recovery records",
                            subtitle = "Required to save your care plan, reminders, and notes to your account.",
                            checked = consentHealthData,
                            onCheckedChange = {
                                consentHealthData = it
                                if (!it) consentCaregiverShare = false
                                profile?.let { p ->
                                    onSaveProfile(p.copy(consentHealthData = it, consentCaregiverShare = it && consentCaregiverShare))
                                }
                            },
                            testTag = "settings_consent_health_switch"
                        )
                        SettingsSwitchRow(
                            title = "Share journal & voice notes with caregiver",
                            subtitle = "Allows sharing selected notes via expiring caregiver access links.",
                            checked = consentCaregiverShare && consentHealthData,
                            enabled = consentHealthData,
                            onCheckedChange = {
                                consentCaregiverShare = it
                                profile?.let { p ->
                                    onSaveProfile(p.copy(consentCaregiverShare = it && consentHealthData))
                                }
                            },
                            testTag = "settings_consent_caregiver_switch"
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Active caregiver links (${activeCaregiverLinks.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.headingColor
                        )
                        if (activeCaregiverLinks.isEmpty()) {
                            Text(
                                text = "No active caregiver sharing links.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            activeCaregiverLinks.forEach { link ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = link.caregiverName.ifBlank { "Caregiver" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${link.caregiverRelation.ifBlank { "Family / Carer" }} · Code ${link.id.take(10)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { onRevokeCaregiverLink(link.id) },
                                        modifier = Modifier.testTag("settings_revoke_caregiver_${link.id}")
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = semantic.emergency, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Revoke", color = semantic.emergency)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenCaregiverHub,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_caregiver_hub_button")
                        ) {
                            Text("Manage Caregiver Links, QR Share & Audit Log")
                        }
                    }
                }

                // SECTION D: Accessibility
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = strings.accessibilitySectionTitle
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingsSwitchRow(
                            title = strings.largeTextModeLabel,
                            subtitle = strings.largeTextModeSubtitle,
                            checked = largeTextEnabled,
                            onCheckedChange = { checked ->
                                largeTextEnabled = checked
                                profile?.let { p -> onSaveProfile(p.copy(largeTextEnabled = checked)) }
                            },
                            testTag = "settings_large_text_switch"
                        )
                        SettingsSwitchRow(
                            title = strings.highContrastModeLabel,
                            subtitle = strings.highContrastModeSubtitle,
                            checked = preferences.highContrastEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(highContrastEnabled = checked) }
                            },
                            testTag = "settings_high_contrast_switch"
                        )
                        SettingsSwitchRow(
                            title = strings.reduceAnimationsLabel,
                            subtitle = strings.reduceAnimationsSubtitle,
                            checked = preferences.reduceAnimationsEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(reduceAnimationsEnabled = checked) }
                            },
                            testTag = "settings_reduce_animations_switch"
                        )
                        SettingsSwitchRow(
                            title = strings.gentleSpeechPaceLabel,
                            subtitle = strings.gentleSpeechPaceSubtitle,
                            checked = preferences.voiceGuidanceEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(voiceGuidanceEnabled = checked) }
                            },
                            testTag = "settings_voice_guidance_switch"
                        )
                    }
                }

                // SECTION E: Appearance
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.Palette,
                            title = strings.themeSectionTitle
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ThemeSelectorRow(
                            language = language,
                            selectedThemeMode = themeMode,
                            onSelectThemeMode = onSelectThemeMode
                        )
                    }
                }

                // SECTION F: Notifications & Reminders
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.NotificationsActive,
                            title = strings.notificationsSettingsTitle
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingsSwitchRow(
                            title = "Enable care notifications",
                            subtitle = "Schedules local Android alerts for dressings and appointments.",
                            checked = notificationsEnabled,
                            onCheckedChange = { checked ->
                                notificationsEnabled = checked
                                profile?.let { p -> onSaveProfile(p.copy(notificationsEnabled = checked)) }
                            },
                            testTag = "settings_notifications_enabled_switch"
                        )
                        SettingsSwitchRow(
                            title = "Notification sound",
                            subtitle = "Play alert tone when a care reminder fires.",
                            checked = preferences.reminderSoundEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(reminderSoundEnabled = checked) }
                            },
                            testTag = "settings_sound_switch"
                        )
                        SettingsSwitchRow(
                            title = "Vibration",
                            subtitle = "Vibrate on care reminders.",
                            checked = preferences.reminderVibrationEnabled,
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(reminderVibrationEnabled = checked) }
                            },
                            testTag = "settings_vibration_switch"
                        )
                        SettingsSwitchRow(
                            title = strings.hideLockscreenLabel,
                            subtitle = strings.hideLockscreenSubtitle,
                            checked = hideLockscreenDetails,
                            onCheckedChange = { checked ->
                                hideLockscreenDetails = checked
                                profile?.let { p -> onSaveProfile(p.copy(privacyHideLockscreenDetails = checked)) }
                            },
                            testTag = "settings_hide_lockscreen_switch"
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Allow Alerts")
                                }
                            }
                            OutlinedButton(
                                onClick = onSendTestNotification,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_test_notification_button")
                            ) {
                                Text("Test Alert")
                            }
                            OutlinedButton(
                                onClick = onOpenReminders,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_manage_reminders_button")
                            ) {
                                Text("Manage Schedule")
                            }
                        }
                    }
                }

                // SECTION G: Privacy & Security
                item {
                    VoxCard {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.PrivacyTip,
                            title = strings.privacyConsentTitle
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        PermissionStatusRow(
                            label = "Microphone (Voice Q&A & Notes)",
                            granted = micGranted,
                            onRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onOpenAppSettings = ::openAppSystemSettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        PermissionStatusRow(
                            label = "Location (Approximate — Nearby Care)",
                            granted = locationGranted,
                            onRequest = { locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                            onOpenAppSettings = ::openAppSystemSettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        PermissionStatusRow(
                            label = "Notifications (Care Reminders)",
                            granted = notifGranted,
                            onRequest = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppSystemSettings()
                                }
                            },
                            onOpenAppSettings = ::openAppSystemSettings
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.privacyRetentionNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showPrivacyDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_privacy_policy_button")
                        ) {
                            Text("Data & Privacy Summary")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showDeleteAllDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                            border = BorderStroke(1.dp, semantic.emergency.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_delete_all_data_button")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.deleteAllDataButton)
                        }
                    }
                }

                // SECTION H: About
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Rounded.Info,
                            title = "About VoxCare"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Voice-first multilingual home wound-care companion. Support & feedback: check with your surgical recovery clinic or review clinician contacts in Profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onSoftBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Medical Safety Disclaimer: VoxCare organizes clinician-provided instructions, reminders, and patient-reported voice notes. It does NOT diagnose wounds, interpret images, or prescribe medications. Seek prompt medical attention for red-flag symptoms.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = semantic.onSoftBlue
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenIntegrationStatus,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_integration_status_button")
                        ) {
                            Text("Deployment & Integration Status")
                        }
                    }
                }
            }
        }
    }

    pickerTarget?.let { target ->
        val current = when (target) {
            SettingsLanguageTarget.DISPLAY -> preferences.displayLanguage
            SettingsLanguageTarget.SPOKEN -> preferences.preferredSpokenLanguage
            SettingsLanguageTarget.VOICE_OUTPUT -> preferences.voiceOutputLanguage
        }
        val title = when (target) {
            SettingsLanguageTarget.DISPLAY -> strings.displayLanguageLabel
            SettingsLanguageTarget.SPOKEN -> strings.spokenLanguageLabel
            SettingsLanguageTarget.VOICE_OUTPUT -> strings.voiceOutputLanguageLabel
        }
        SearchableLanguagePickerSheet(
            title = title,
            selectedLanguage = current,
            onSelectLanguage = { chosen ->
                onUpdatePreferences { prefs ->
                    when (target) {
                        SettingsLanguageTarget.DISPLAY -> prefs.copy(displayLanguageCode = chosen.code)
                        SettingsLanguageTarget.SPOKEN -> prefs.copy(preferredSpokenLanguageCode = chosen.code)
                        SettingsLanguageTarget.VOICE_OUTPUT -> prefs.copy(voiceOutputLanguageCode = chosen.code)
                    }
                }
            },
            onDismiss = { pickerTarget = null }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Data & Privacy Summary") },
            text = {
                Text(
                    "Your care plan, reminders, voice notes, and care journal entries are stored privately in your authenticated account. " +
                        "Microphone audio is processed via Android speech recognition only while listening. Caregiver links use expiring opaque tokens that you can revoke anytime."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(strings.deleteAllDataTitle) },
            text = { Text(strings.deleteAllDataBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllDialog = false
                        onDeleteAllData()
                    },
                    modifier = Modifier.testTag("settings_confirm_delete_all_button")
                ) {
                    Text("Delete Everything", color = semantic.emergency)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showConditionsDialog) {
        ConditionManagerDialog(
            initialConditions = profile?.parsedConditions().orEmpty(),
            onDismiss = { showConditionsDialog = false },
            onSave = { updated, skipped ->
                showConditionsDialog = false
                onUpdateConditions(updated, skipped)
            }
        )
    }

    if (showModelDownloadConsent) {
        AlertDialog(
            onDismissRequest = { showModelDownloadConsent = false },
            title = { Text("Download on-device AI model?") },
            text = {
                Text("This downloads 464 MiB from the official Hugging Face model repository to this device. The download does not include patient information. The model will be checked before it is made available.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showModelDownloadConsent = false
                        scope.launch { localModelManager?.download(consentGranted = true) }
                    },
                    modifier = Modifier.testTag("local_model_consent_confirm")
                ) { Text("Download") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showModelDownloadConsent = false },
                    modifier = Modifier.testTag("local_model_consent_cancel")
                ) { Text("Cancel") }
            }
        )
    }

    if (showModelDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showModelDeleteConfirmation = false },
            title = { Text("Delete on-device model?") },
            text = { Text("The model will be deleted from this device after any active inference finishes. Gemini remains available.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showModelDeleteConfirmation = false
                        scope.launch { localModelManager?.deleteModel() }
                    },
                    modifier = Modifier.testTag("local_model_delete_confirm")
                ) { Text("Delete model") }
            },
            dismissButton = {
                TextButton(onClick = { showModelDeleteConfirmation = false }) { Text("Cancel") }
            }
        )
    }
}

private fun formatModelBytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MiB", bytes.toDouble() / (1024.0 * 1024.0))

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String
) {
    val semantic = LocalVoxSemanticColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = semantic.headingColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onRequest: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (granted) "Allowed" else "Not granted",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) semantic.success else semantic.warning
            )
        }
        if (granted) {
            TextButton(onClick = onOpenAppSettings) {
                Text("App Settings")
            }
        } else {
            OutlinedButton(
                onClick = onRequest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Allow")
            }
        }
    }
}
