package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.signOutVoxCare
import com.example.data.ai.StructuredVoiceNoteDraft
import com.example.data.ai.LocalModelManager
import com.example.data.ai.VoxAiRepository
import com.example.data.config.VoxConfigValidator
import com.example.data.firebase.VoxRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.local.OfflinePlanStalenessInfo
import com.example.data.local.VoxAppPreferences
import com.example.data.maps.NearbyCareService
import com.example.data.model.AccessAuditLog
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.CaregiverLink
import com.example.data.model.ClinicianInvite
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.ClinicianProfile
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.OfflineCarePlanSnapshot
import com.example.data.model.PatientProfile
import com.example.data.model.ReminderType
import com.example.data.model.SharedCarePlanToken
import com.example.data.model.UiState
import com.example.data.model.VoiceMessage
import com.example.data.model.VoiceNote
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.notifications.CareReminderScheduler
import com.example.ui.components.EmergencyHelpSheet
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import com.example.ui.screens.CareJournalScreen
import com.example.ui.screens.CarePlanScreen
import com.example.ui.screens.ClinicianPortalScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.IntegrationStatusScreen
import com.example.ui.screens.NearbyCareScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlanSharingAndCaregiverScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecoveryTimelineScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.VoiceNotesScreen
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.VoxCareTheme
import com.example.ui.theme.VoxThemeMode
import com.example.ui.theme.VoxThemePrefs
import com.example.viewmodel.NearbyCareUiState
import com.example.viewmodel.VoxCareViewModel
import com.example.voice.LanguageDetectionResult
import com.example.voice.RemoteVoiceHealthStatus
import com.example.voice.TtsVoiceStatus
import com.example.voice.VoiceEngineState
import com.example.voice.VoxVoiceManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object VoxRoutes {
    const val HOME = "home"
    const val CARE_PLAN = "care_plan"
    const val VOICE_NOTES = "voice_notes"
    const val REMINDERS = "reminders"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val VOICE_ASSISTANT = "voice_assistant"
    const val JOURNAL = "care_journal"
    const val NEARBY_CARE = "nearby_care"
    const val CLINICIAN_PORTAL = "clinician_portal"
    const val SHARING_PLAN = "sharing_plan"
    const val CAREGIVER_ACCESS = "caregiver_access"
    const val TIMELINE = "recovery_timeline"
    const val INTEGRATION_STATUS = "integration_status"
}

data class VoxRootThemeConfig(
    val themeMode: VoxThemeMode = VoxThemeMode.SYSTEM,
    val language: VoxLanguage = VoxLanguage.ENGLISH,
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
    val reduceAnimations: Boolean = false
)

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Resolve Firebase before Compose so missing local provisioning becomes an explicit screen.
        val firebaseAuth = try {
            configureAppCheck(this, intent)
            Firebase.auth
        } catch (e: Exception) {
            Log.e("MainActivity", "Firebase startup unavailable (${e.javaClass.simpleName})")
            null
        }
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            var rootThemeConfig by remember {
                mutableStateOf(
                    VoxRootThemeConfig(themeMode = VoxThemePrefs.loadThemeMode(context))
                )
            }

            VoxCareTheme(
                themeMode = rootThemeConfig.themeMode,
                language = rootThemeConfig.language,
                largeText = rootThemeConfig.largeText,
                highContrast = rootThemeConfig.highContrast,
                reduceAnimations = rootThemeConfig.reduceAnimations
            ) {
                if (firebaseAuth == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Firebase is not configured for this app build. Add the provisioned app/google-services.json and restart VoxCare.")
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        VoxCareRoot(
                            auth = firebaseAuth,
                            onThemeConfigChanged = { config ->
                                rootThemeConfig = config
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoxCareRoot(
    auth: FirebaseAuth = Firebase.auth,
    onThemeConfigChanged: (VoxRootThemeConfig) -> Unit = {}
) {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            VoxCareAuthenticatedApp(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                onThemeConfigChanged = onThemeConfigChanged
            )
        }
    }
}

@Composable
private fun VoxCareAuthenticatedApp(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    onThemeConfigChanged: (VoxRootThemeConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val localModelManager = remember(context.applicationContext) {
        LocalModelManager(context.applicationContext.filesDir)
    }
    LaunchedEffect(localModelManager) { localModelManager.refreshStatus() }

    val viewModel: VoxCareViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VoxCareViewModel(
                    repository = VoxRepository(db),
                    aiRepository = VoxAiRepository(
                        appFilesDir = app.filesDir,
                        localModelAccess = localModelManager
                    ),
                    voiceManager = VoxVoiceManager(app),
                    reminderScheduler = CareReminderScheduler(app),
                    nearbyCareService = NearbyCareService(app),
                    appContext = app.applicationContext,
                    currentUserId = currentUserId,
                    authDisplayName = userDisplayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val carePlanMetaState by viewModel.carePlanMetaState.collectAsStateWithLifecycle()
    val hasValidatedInternet by viewModel.hasValidatedInternet.collectAsStateWithLifecycle()
    val serverConfirmedClinicalPlan by viewModel.serverConfirmedClinicalPlanState.collectAsStateWithLifecycle()
    val careStepsState by viewModel.careStepsState.collectAsStateWithLifecycle()
    val medicationsState by viewModel.medicationsState.collectAsStateWithLifecycle()
    val carePlanVersionsState by viewModel.carePlanVersionsState.collectAsStateWithLifecycle()
    val journalState by viewModel.journalEntriesState.collectAsStateWithLifecycle()
    val voiceNotesState by viewModel.voiceNotesState.collectAsStateWithLifecycle()
    val voiceNoteDraftState by viewModel.voiceNoteDraftState.collectAsStateWithLifecycle()
    val isProcessingVoiceNote by viewModel.isProcessingVoiceNote.collectAsStateWithLifecycle()
    val recordingCategory by viewModel.recordingCategory.collectAsStateWithLifecycle()
    val recordingSpeakerRole by viewModel.recordingSpeakerRole.collectAsStateWithLifecycle()
    val recordingClinicianName by viewModel.recordingClinicianName.collectAsStateWithLifecycle()
    val homeConditionReminderDismissed by viewModel.homeConditionReminderDismissed.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val voiceHistoryState by viewModel.voiceHistoryState.collectAsStateWithLifecycle()
    val accessLogsState by viewModel.accessLogsState.collectAsStateWithLifecycle()
    val ownedSharedPlansState by viewModel.ownedSharedPlansState.collectAsStateWithLifecycle()
    val caregiverLinksState by viewModel.caregiverLinksState.collectAsStateWithLifecycle()
    val clinicianProfileState by viewModel.clinicianProfileState.collectAsStateWithLifecycle()
    val clinicianInvitesState by viewModel.clinicianInvitesState.collectAsStateWithLifecycle()
    val clinicianLinksState by viewModel.clinicianLinksState.collectAsStateWithLifecycle()
    val linkedPatientsState by viewModel.linkedPatientsState.collectAsStateWithLifecycle()
    val selectedLinkedPatient by viewModel.selectedLinkedPatient.collectAsStateWithLifecycle()
    val linkedPatientNotesState by viewModel.linkedPatientNotesState.collectAsStateWithLifecycle()
    val linkedPatientJournalState by viewModel.linkedPatientJournalState.collectAsStateWithLifecycle()
    val linkedPatientMetaState by viewModel.linkedPatientMetaState.collectAsStateWithLifecycle()
    val linkedPatientStepsState by viewModel.linkedPatientStepsState.collectAsStateWithLifecycle()
    val linkedPatientMedicationsState by viewModel.linkedPatientMedicationsState.collectAsStateWithLifecycle()
    val linkedPatientVersionsState by viewModel.linkedPatientVersionsState.collectAsStateWithLifecycle()

    val offlineSnapshot by viewModel.offlineSnapshotState.collectAsStateWithLifecycle()
    val offlinePlanStaleness by viewModel.offlinePlanStalenessState.collectAsStateWithLifecycle()
    val pendingRetryCount by viewModel.pendingRetryCountState.collectAsStateWithLifecycle()
    val isUsingOfflineCache by viewModel.isUsingOfflineCache.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeModeState.collectAsStateWithLifecycle()
    val preferencesState by viewModel.preferencesState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()

    val voiceEngineState by viewModel.voiceManager.engineState.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val recordingDurationSeconds by viewModel.voiceManager.recordingDurationSeconds.collectAsStateWithLifecycle()
    val lastUncertainTerms by viewModel.voiceManager.lastUncertainTerms.collectAsStateWithLifecycle()
    val transcriptDraft by viewModel.transcriptDraft.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceManager.rmsLevel.collectAsStateWithLifecycle()
    val autoSendSpeech by viewModel.autoSendSpeech.collectAsStateWithLifecycle()
    val detectedLanguageInfo by viewModel.detectedLanguageInfo.collectAsStateWithLifecycle()
    val ttsReady by viewModel.voiceManager.ttsReady.collectAsStateWithLifecycle()
    val ttsAvailability by viewModel.voiceManager.ttsAvailability.collectAsStateWithLifecycle()
    val ttsFallbackWarning by viewModel.voiceManager.ttsFallbackWarning.collectAsStateWithLifecycle()
    val remoteVoiceHealth by viewModel.remoteVoiceHealth.collectAsStateWithLifecycle()
    val speechError by viewModel.voiceManager.speechError.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val activeEscalation by viewModel.activeEscalation.collectAsStateWithLifecycle()
    val activePlayingStepId by viewModel.activePlayingStepId.collectAsStateWithLifecycle()
    val nearbyState by viewModel.nearbyCareState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val latestGeneratedShareToken by viewModel.latestGeneratedShareToken.collectAsStateWithLifecycle()
    val latestGeneratedClinicianInvite by viewModel.latestGeneratedClinicianInvite.collectAsStateWithLifecycle()
    val lookedUpSharedPlan by viewModel.lookedUpSharedPlan.collectAsStateWithLifecycle()
    val shareLookupError by viewModel.shareLookupError.collectAsStateWithLifecycle()
    val lookedUpCaregiverLink by viewModel.lookedUpCaregiverLink.collectAsStateWithLifecycle()
    val caregiverLookupError by viewModel.caregiverLookupError.collectAsStateWithLifecycle()

    val currentProfile = (profileState as? UiState.Success)?.data
    val largeTextEnabled = currentProfile?.largeTextEnabled ?: false

    LaunchedEffect(
        themeMode,
        selectedLanguage,
        largeTextEnabled,
        preferencesState.highContrastEnabled,
        preferencesState.reduceAnimationsEnabled
    ) {
        onThemeConfigChanged(
            VoxRootThemeConfig(
                themeMode = themeMode,
                language = selectedLanguage,
                largeText = largeTextEnabled,
                highContrast = preferencesState.highContrastEnabled,
                reduceAnimations = preferencesState.reduceAnimationsEnabled
            )
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerMessage()
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingStateBox("Opening your VoxCare companion…")
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ErrorStateCard(message = pState.message)
            }
        }

        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || !profile.onboardingDone) {
                OnboardingScreen(
                    initialName = userDisplayName,
                    initialLanguage = selectedLanguage,
                    onCompleteOnboarding = { name, age, proc, lang, cgName, cgPhone, cgRel, cHealth, cCaregiver, cMaps ->
                        viewModel.completeOnboarding(
                            patientName = name,
                            ageRange = age,
                            procedureType = proc,
                            language = lang,
                            caregiverName = cgName,
                            caregiverPhone = cgPhone,
                            caregiverRelation = cgRel,
                            consentHealthData = cHealth,
                            consentCaregiverShare = cCaregiver,
                            consentLocationMaps = cMaps
                        )
                    },
                    onCompleteOnboardingWithConditions = { name, age, proc, lang, cgName, cgPhone, cgRel, cHealth, cCaregiver, cMaps, conditions, skipped ->
                        viewModel.completeOnboarding(
                            patientName = name,
                            ageRange = age,
                            procedureType = proc,
                            language = lang,
                            caregiverName = cgName,
                            caregiverPhone = cgPhone,
                            caregiverRelation = cgRel,
                            consentHealthData = cHealth,
                            consentCaregiverShare = cCaregiver,
                            consentLocationMaps = cMaps,
                            conditions = conditions,
                            conditionsSkipped = skipped
                        )
                    }
                )
            } else {
                VoxCareMainScaffold(
                    language = selectedLanguage,
                    themeMode = themeMode,
                    preferencesState = preferencesState,
                    profile = profile,
                    carePlanMetaState = carePlanMetaState,
                    hasValidatedInternet = hasValidatedInternet,
                    serverConfirmedClinicalPlan = serverConfirmedClinicalPlan,
                    localModelManager = localModelManager,
                    careStepsState = careStepsState,
                    medicationsState = medicationsState,
                    carePlanVersionsState = carePlanVersionsState,
                    journalState = journalState,
                    voiceNotesState = voiceNotesState,
                    voiceNoteDraftState = voiceNoteDraftState,
                    isProcessingVoiceNote = isProcessingVoiceNote,
                    recordingCategory = recordingCategory,
                    recordingSpeakerRole = recordingSpeakerRole,
                    recordingClinicianName = recordingClinicianName,
                    recordingDurationSeconds = recordingDurationSeconds,
                    uncertainTerms = lastUncertainTerms,
                    homeConditionReminderDismissed = homeConditionReminderDismissed,
                    remindersState = remindersState,
                    voiceHistoryState = voiceHistoryState,
                    accessLogsState = accessLogsState,
                    ownedSharedPlansState = ownedSharedPlansState,
                    caregiverLinksState = caregiverLinksState,
                    clinicianProfileState = clinicianProfileState,
                    clinicianInvitesState = clinicianInvitesState,
                    clinicianLinksState = clinicianLinksState,
                    linkedPatientsState = linkedPatientsState,
                    selectedLinkedPatient = selectedLinkedPatient,
                    linkedPatientNotesState = linkedPatientNotesState,
                    linkedPatientJournalState = linkedPatientJournalState,
                    linkedPatientMetaState = linkedPatientMetaState,
                    linkedPatientStepsState = linkedPatientStepsState,
                    linkedPatientMedicationsState = linkedPatientMedicationsState,
                    linkedPatientVersionsState = linkedPatientVersionsState,
                    offlineSnapshot = offlineSnapshot,
                    offlinePlanStaleness = offlinePlanStaleness,
                    pendingRetryCount = pendingRetryCount,
                    isUsingOfflineCache = isUsingOfflineCache,
                    voiceEngineState = voiceEngineState,
                    partialTranscript = partialTranscript,
                    transcriptDraft = transcriptDraft,
                    rmsLevel = rmsLevel,
                    autoSendSpeech = autoSendSpeech,
                    detectedLanguageInfo = detectedLanguageInfo,
                    ttsReady = ttsReady,
                    ttsAvailability = ttsAvailability,
                    ttsFallbackWarning = ttsFallbackWarning,
                    remoteVoiceHealth = remoteVoiceHealth,
                    speechError = speechError,
                    streamingReply = streamingReply,
                    aiError = aiError,
                    activeEscalation = activeEscalation,
                    activePlayingStepId = activePlayingStepId,
                    nearbyState = nearbyState,
                    latestGeneratedShareToken = latestGeneratedShareToken,
                    latestGeneratedClinicianInvite = latestGeneratedClinicianInvite,
                    lookedUpSharedPlan = lookedUpSharedPlan,
                    shareLookupError = shareLookupError,
                    lookedUpCaregiverLink = lookedUpCaregiverLink,
                    caregiverLookupError = caregiverLookupError,
                    userEmail = userEmail,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onSignOut = {
                        viewModel.stopAllSpeech()
                        signOutVoxCare(credentialManager, scope)
                    }
                )
            }
        }
    }
}

@Composable
private fun VoxCareMainScaffold(
    language: VoxLanguage,
    themeMode: VoxThemeMode,
    preferencesState: VoxAppPreferences,
    profile: PatientProfile,
    carePlanMetaState: UiState<CarePlanMeta?>,
    hasValidatedInternet: Boolean,
    serverConfirmedClinicalPlan: com.example.data.firebase.ServerConfirmedClinicalPlan,
    localModelManager: LocalModelManager,
    careStepsState: UiState<List<CareStep>>,
    medicationsState: UiState<List<MedicationInstruction>>,
    carePlanVersionsState: UiState<List<CarePlanVersionRecord>>,
    journalState: UiState<List<JournalEntry>>,
    voiceNotesState: UiState<List<VoiceNote>>,
    voiceNoteDraftState: StructuredVoiceNoteDraft?,
    isProcessingVoiceNote: Boolean,
    recordingCategory: com.example.data.model.NoteCategory,
    recordingSpeakerRole: com.example.data.model.SpeakerRole,
    recordingClinicianName: String,
    recordingDurationSeconds: Int,
    uncertainTerms: List<com.example.voice.UncertainTermHighlight>,
    homeConditionReminderDismissed: Boolean,
    remindersState: UiState<List<CareReminder>>,
    voiceHistoryState: UiState<List<VoiceMessage>>,
    accessLogsState: UiState<List<AccessAuditLog>>,
    ownedSharedPlansState: UiState<List<SharedCarePlanToken>>,
    caregiverLinksState: UiState<List<CaregiverLink>>,
    clinicianProfileState: UiState<ClinicianProfile?>,
    clinicianInvitesState: UiState<List<ClinicianInvite>>,
    clinicianLinksState: UiState<List<ClinicianPatientLink>>,
    linkedPatientsState: UiState<List<ClinicianPatientLink>>,
    selectedLinkedPatient: ClinicianPatientLink?,
    linkedPatientNotesState: UiState<List<VoiceNote>>,
    linkedPatientJournalState: UiState<List<JournalEntry>>,
    linkedPatientMetaState: UiState<CarePlanMeta?>,
    linkedPatientStepsState: UiState<List<CareStep>>,
    linkedPatientMedicationsState: UiState<List<MedicationInstruction>>,
    linkedPatientVersionsState: UiState<List<CarePlanVersionRecord>>,
    offlineSnapshot: OfflineCarePlanSnapshot?,
    offlinePlanStaleness: OfflinePlanStalenessInfo?,
    pendingRetryCount: Int,
    isUsingOfflineCache: Boolean,
    voiceEngineState: VoiceEngineState,
    partialTranscript: String,
    transcriptDraft: String,
    rmsLevel: Float,
    autoSendSpeech: Boolean,
    detectedLanguageInfo: LanguageDetectionResult?,
    ttsReady: Boolean,
    ttsAvailability: Map<VoxLanguage, TtsVoiceStatus>,
    ttsFallbackWarning: String?,
    remoteVoiceHealth: RemoteVoiceHealthStatus,
    speechError: String?,
    streamingReply: String,
    aiError: String?,
    activeEscalation: Boolean,
    activePlayingStepId: String?,
    nearbyState: NearbyCareUiState,
    latestGeneratedShareToken: String?,
    latestGeneratedClinicianInvite: String?,
    lookedUpSharedPlan: SharedCarePlanToken?,
    shareLookupError: String?,
    lookedUpCaregiverLink: CaregiverLink?,
    caregiverLookupError: String?,
    userEmail: String,
    snackbarHostState: SnackbarHostState,
    viewModel: VoxCareViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var showEmergencySheet by remember { mutableStateOf(false) }

    val bottomTabs = remember(strings) {
        listOf(
            BottomNavTab(
                route = VoxRoutes.HOME,
                label = strings.navHome,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home"
            ),
            BottomNavTab(
                route = VoxRoutes.CARE_PLAN,
                label = strings.navCarePlan,
                selectedIcon = Icons.Rounded.Checklist,
                unselectedIcon = Icons.Outlined.Checklist,
                testTag = "nav_care_plan"
            ),
            BottomNavTab(
                route = VoxRoutes.VOICE_NOTES,
                label = strings.navVoiceNotes,
                selectedIcon = Icons.Rounded.GraphicEq,
                unselectedIcon = Icons.Outlined.GraphicEq,
                testTag = "nav_voice_notes"
            ),
            BottomNavTab(
                route = VoxRoutes.REMINDERS,
                label = strings.navReminders,
                selectedIcon = Icons.Rounded.NotificationsActive,
                unselectedIcon = Icons.Outlined.NotificationsNone,
                testTag = "nav_reminders"
            ),
            BottomNavTab(
                route = VoxRoutes.PROFILE,
                label = strings.navProfile,
                selectedIcon = Icons.Rounded.Person,
                unselectedIcon = Icons.Outlined.PersonOutline,
                testTag = "nav_profile"
            )
        )
    }

    val isTopLevelRoute = bottomTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val transitionDuration = if (preferencesState.reduceAnimationsEnabled) 0 else 200

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isTopLevelRoute && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        bottomTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.width(1.dp))
                }

                val navContext = LocalContext.current
                val isSampleDataActive = ((carePlanMetaState as? UiState.Success)?.data?.sampleData) != false
                val selectedTtsPackStatus = ttsAvailability[preferencesState.voiceOutputLanguage]
                    ?: TtsVoiceStatus.UNINITIALIZED
                val configReport = remember(
                    preferencesState,
                    remoteVoiceHealth,
                    isUsingOfflineCache,
                    isSampleDataActive,
                    ttsReady,
                    selectedTtsPackStatus
                ) {
                    VoxConfigValidator.evaluate(
                        VoxConfigValidator.captureInput(
                            context = navContext,
                            isSignedIn = true,
                            isUsingOfflineCache = isUsingOfflineCache,
                            isSampleDataActive = isSampleDataActive,
                            preferences = preferencesState,
                            remoteVoiceHealth = remoteVoiceHealth,
                            isSpeechRecognitionSupported = viewModel.voiceManager.isSpeechRecognitionSupported,
                            ttsReady = ttsReady,
                            ttsLanguageStatus = selectedTtsPackStatus
                        )
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = VoxRoutes.HOME,
                    enterTransition = {
                        if (transitionDuration == 0) {
                            fadeIn(animationSpec = tween(0))
                        } else {
                            fadeIn(animationSpec = tween(transitionDuration)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(transitionDuration)
                            )
                        }
                    },
                    exitTransition = { fadeOut(animationSpec = tween(transitionDuration)) },
                    popEnterTransition = {
                        if (transitionDuration == 0) {
                            fadeIn(animationSpec = tween(0))
                        } else {
                            fadeIn(animationSpec = tween(transitionDuration)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(transitionDuration)
                            )
                        }
                    },
                    popExitTransition = { fadeOut(animationSpec = tween(transitionDuration)) },
                    modifier = Modifier.weight(1f)
                ) {
                    composable(VoxRoutes.HOME) {
                        HomeDashboardScreen(
                            language = language,
                            profileState = UiState.Success(profile),
                            carePlanMetaState = carePlanMetaState,
                            careStepsState = careStepsState,
                            remindersState = remindersState,
                            offlineSnapshot = offlineSnapshot,
                            isUsingOfflineCache = isUsingOfflineCache,
                            voiceEngineState = voiceEngineState,
                            rmsLevel = rmsLevel,
                            conditionReminderDismissed = homeConditionReminderDismissed,
                            onDismissConditionReminder = { viewModel.dismissHomeConditionReminder() },
                            onOpenManageConditions = { navigateTopLevel(VoxRoutes.PROFILE) },
                            onOpenVoiceAssistant = { navController.navigate(VoxRoutes.VOICE_ASSISTANT) },
                            onOpenCarePlan = { navigateTopLevel(VoxRoutes.CARE_PLAN) },
                            onOpenVoiceNotes = { navigateTopLevel(VoxRoutes.VOICE_NOTES) },
                            onOpenReminders = { navigateTopLevel(VoxRoutes.REMINDERS) },
                            onOpenNearbyCare = { navController.navigate(VoxRoutes.NEARBY_CARE) },
                            onOpenSettings = { navController.navigate(VoxRoutes.SETTINGS) },
                            onOpenEmergencyHelp = { showEmergencySheet = true },
                            offlineStaleness = offlinePlanStaleness,
                            configReport = configReport,
                            onOpenIntegrationStatus = { navController.navigate(VoxRoutes.INTEGRATION_STATUS) }
                        )
                    }

                    composable(VoxRoutes.CARE_PLAN) {
                        CarePlanScreen(
                            language = language,
                            largeText = profile.largeTextEnabled,
                            onSelectLanguage = { viewModel.setLanguage(it) },
                            carePlanMetaState = carePlanMetaState,
                            careStepsState = careStepsState,
                            offlineSnapshot = offlineSnapshot,
                            isUsingOfflineCache = isUsingOfflineCache,
                            hasValidatedInternet = hasValidatedInternet,
                            isServerConfirmed = serverConfirmedClinicalPlan.isServerConfirmed,
                            voiceEngineState = voiceEngineState,
                            activePlayingStepId = activePlayingStepId,
                            onToggleStepCompleted = { viewModel.toggleStepCompleted(it) },
                            onPlayOrStopStep = { viewModel.speakCareStep(it) },
                            onOpenClinicianPortal = { navController.navigate(VoxRoutes.CLINICIAN_PORTAL) },
                            onOpenSharePlan = { navController.navigate(VoxRoutes.SHARING_PLAN) },
                            medicationsState = medicationsState,
                            carePlanVersionsState = carePlanVersionsState,
                            offlineStaleness = offlinePlanStaleness,
                            onConfirmMedicationUnderstood = { medId, understood ->
                                viewModel.confirmMedicationUnderstood(medId, understood)
                            },
                            onScheduleMedicationReminder = { med ->
                                val hour = if (med.timingSlots.any { it.contains("Afternoon", true) }) 13
                                else if (med.timingSlots.any { it.contains("Evening", true) }) 20
                                else if (med.timingSlots.any { it.contains("Bedtime", true) }) 22
                                else 8
                                viewModel.addReminder(
                                    title = "${med.medicationName} (${med.clinicianApprovedDosage})",
                                    description = "${med.clinicianApprovedFrequency} · ${med.prescribingClinician}",
                                    type = ReminderType.MEDICATION_RX,
                                    hourOfDay = hour,
                                    minute = 0,
                                    dateLabel = "Daily",
                                    prescriptionSource = "${med.prescribingClinician} · ${med.clinicianApprovedDosage}",
                                    medicationId = med.id,
                                    scheduledDateIso = "",
                                    timingSlot = med.timingSlots.firstOrNull().orEmpty()
                                )
                            }
                        )
                    }

                    composable(VoxRoutes.VOICE_NOTES) {
                        VoiceNotesScreen(
                            language = language,
                            spokenLanguage = preferencesState.preferredSpokenLanguage,
                            profile = profile,
                            voiceNotesState = voiceNotesState,
                            draftState = voiceNoteDraftState,
                            isProcessingNote = isProcessingVoiceNote,
                            voiceEngineState = voiceEngineState,
                            partialTranscript = partialTranscript,
                            rmsLevel = rmsLevel,
                            speechError = speechError,
                            isSpeechRecognitionSupported = viewModel.voiceManager.isSpeechRecognitionSupported,
                            recordingDurationSeconds = recordingDurationSeconds,
                            uncertainTerms = uncertainTerms,
                            recordingCategory = recordingCategory,
                            recordingSpeakerRole = recordingSpeakerRole,
                            recordingClinicianName = recordingClinicianName,
                            onChangeRecordingContext = { cat, role, clinician ->
                                viewModel.setRecordingContext(cat, role, clinician)
                            },
                            onChangeSpokenLanguage = { chosen ->
                                viewModel.updateAppPreferences {
                                    it.copy(preferredSpokenLanguageCode = chosen.code)
                                }
                            },
                            onStartDictation = { viewModel.startVoiceNoteDictation() },
                            onStartDictationWithContext = { cat, role, clinician, retainAudio ->
                                viewModel.startVoiceNoteDictation(cat, role, clinician, retainAudio)
                            },
                            onPauseListening = { viewModel.pauseVoiceRecording() },
                            onResumeListening = { viewModel.resumeVoiceRecording() },
                            onRetryListening = { viewModel.retryVoiceNoteDictation() },
                            onStopListening = { viewModel.stopVoiceListening() },
                            onCancelListening = { viewModel.cancelVoiceListening() },
                            onStopSpeaking = { viewModel.stopAllSpeech() },
                            onProcessManualTranscript = { text -> viewModel.processTranscriptIntoVoiceNote(text) },
                            onProcessManualTranscriptWithContext = { text, cat, role, clinician ->
                                viewModel.processTranscriptIntoVoiceNote(
                                    rawTranscript = text,
                                    category = cat,
                                    speakerRole = role,
                                    clinicianName = clinician
                                )
                            },
                            onSaveDraft = { draft, share ->
                                viewModel.saveVoiceNoteFromDraft(draft, share)
                            },
                            onDiscardDraft = { viewModel.clearVoiceNoteDraft() },
                            onUpdateNote = { updated -> viewModel.updateSavedVoiceNote(updated) },
                            onDeleteNote = { noteId -> viewModel.deleteSavedVoiceNote(noteId) },
                            onSpeakNote = { note ->
                                viewModel.speakVoiceNote(note)
                            },
                            onOpenPhotoJournal = { navController.navigate(VoxRoutes.JOURNAL) },
                            pendingRetryCount = pendingRetryCount,
                            onRetryOfflineSync = { viewModel.flushOfflineRetryQueue() }
                        )
                    }

                    composable(VoxRoutes.VOICE_ASSISTANT) {
                        VoiceAssistantScreen(
                            language = language,
                            onSelectLanguage = { viewModel.setLanguage(it) },
                            voiceEngineState = voiceEngineState,
                            partialTranscript = partialTranscript,
                            transcriptDraft = transcriptDraft,
                            rmsLevel = rmsLevel,
                            autoSendSpeech = autoSendSpeech,
                            detectedLanguageInfo = detectedLanguageInfo,
                            ttsAvailability = ttsAvailability,
                            ttsFallbackWarning = ttsFallbackWarning,
                            speechError = speechError,
                            streamingReply = streamingReply,
                            aiError = aiError,
                            activeEscalation = activeEscalation,
                            isSpeechRecognitionSupported = viewModel.voiceManager.isSpeechRecognitionSupported,
                            historyState = voiceHistoryState,
                            onBack = { navController.popBackStack() },
                            onStartListening = { viewModel.startVoiceListening() },
                            onStopListening = { viewModel.stopVoiceListening() },
                            onCancelListening = { viewModel.cancelVoiceListening() },
                            onStopSpeaking = { viewModel.stopAllSpeech() },
                            onRepeatLast = { viewModel.repeatLastAssistantMessage() },
                            onUpdateTranscriptDraft = { viewModel.updateTranscriptDraft(it) },
                            onSubmitTranscriptDraft = { viewModel.submitTranscriptDraft() },
                            onClearTranscriptDraft = { viewModel.clearTranscriptDraft() },
                            onToggleAutoSendSpeech = { viewModel.toggleAutoSendSpeech(it) },
                            onOpenTtsSettings = { viewModel.voiceManager.openTtsInstallSettings() },
                            onSendQuestion = { viewModel.askVoiceAssistant(it, autoSpeakReply = true) },
                            onSpeakMessage = { msg -> viewModel.speakSavedVoiceMessage(msg) },
                            onClearHistory = { viewModel.clearVoiceConversation() },
                            onLocateNearbyCare = { navController.navigate(VoxRoutes.NEARBY_CARE) },
                            onDismissEscalation = { viewModel.dismissEscalationBanner() }
                        )
                    }

                    composable(VoxRoutes.REMINDERS) {
                        RemindersScreen(
                            language = language,
                            remindersState = remindersState,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateTopLevel(VoxRoutes.HOME)
                                }
                            },
                            onAddReminder = { title, desc, type, hour, minute, dateLabel, rxSource ->
                                viewModel.addReminder(title, desc, type, hour, minute, dateLabel, rxSource)
                            },
                            onToggleEnabled = { viewModel.toggleReminderEnabled(it) },
                            onToggleCompleted = { viewModel.toggleReminderCompleted(it) },
                            onUpdateReminder = { rem, title, desc, hour, minute, dateLabel ->
                                viewModel.updateReminderDetails(rem, title, desc, hour, minute, dateLabel)
                            },
                            onDeleteReminder = { viewModel.deleteReminder(it) },
                            onSendTestNotification = { viewModel.sendTestReminderNotification() },
                            medicationsState = medicationsState,
                            onAddStructuredReminder = { title, desc, type, hour, minute, dateLabel, rxSource, medId, dateIso, timingSlot ->
                                viewModel.addReminder(
                                    title = title,
                                    description = desc,
                                    type = type,
                                    hourOfDay = hour,
                                    minute = minute,
                                    dateLabel = dateLabel,
                                    prescriptionSource = rxSource,
                                    medicationId = medId,
                                    scheduledDateIso = dateIso,
                                    timingSlot = timingSlot
                                )
                            },
                            onAcknowledgeMissed = { viewModel.acknowledgeMissedReminder(it) }
                        )
                    }

                    composable(VoxRoutes.PROFILE) {
                        ProfileScreen(
                            language = language,
                            profileState = UiState.Success(profile),
                            userEmail = userEmail,
                            onOpenSettings = { navController.navigate(VoxRoutes.SETTINGS) },
                            onOpenReminders = { navigateTopLevel(VoxRoutes.REMINDERS) },
                            onOpenJournal = { navController.navigate(VoxRoutes.JOURNAL) },
                            onOpenClinicianPortal = { navController.navigate(VoxRoutes.CLINICIAN_PORTAL) },
                            onOpenSharingCaregiver = { navController.navigate(VoxRoutes.CAREGIVER_ACCESS) },
                            onOpenTimeline = { navController.navigate(VoxRoutes.TIMELINE) },
                            onUpdateConditions = { conditions, skipped ->
                                viewModel.updatePatientConditions(conditions, skipped)
                            },
                            onResetDemoData = { viewModel.resetDemoData(applyMultiConditionProfile = false) },
                            onLoadHackathonDemo = { applyConditions ->
                                viewModel.resetDemoData(applyMultiConditionProfile = applyConditions)
                            },
                            onSignOut = onSignOut
                        )
                    }

                    composable(VoxRoutes.SETTINGS) {
                        SettingsScreen(
                            language = language,
                            themeMode = themeMode,
                            preferences = preferencesState,
                            localModelManager = localModelManager,
                            profile = profile,
                            caregiverLinksState = caregiverLinksState,
                            voiceDiagnostics = viewModel.voiceManager.diagnosticSummary(
                                selectedLanguage = preferencesState.voiceOutputLanguage,
                                engineMode = preferencesState.voiceEngineMode
                            ),
                            onBack = { navController.popBackStack() },
                            onUpdatePreferences = { transform -> viewModel.updateAppPreferences(transform) },
                            onSelectThemeMode = { viewModel.setThemeMode(it) },
                            onSaveProfile = { viewModel.saveProfileUpdates(it) },
                            onUpdateConditions = { conditions, skipped ->
                                viewModel.updatePatientConditions(conditions, skipped)
                            },
                            onTestVoice = { viewModel.testVoiceInSettings() },
                            onOpenTtsSettings = { viewModel.voiceManager.openTtsInstallSettings() },
                            onOpenReminders = { navigateTopLevel(VoxRoutes.REMINDERS) },
                            onSendTestNotification = { viewModel.sendTestReminderNotification() },
                            onOpenCaregiverHub = { navController.navigate(VoxRoutes.CAREGIVER_ACCESS) },
                            onRevokeCaregiverLink = { linkId -> viewModel.revokeCaregiverLink(linkId) },
                            onDeleteAllData = {
                                viewModel.deleteAllRecoveryData {
                                    navController.popBackStack(VoxRoutes.HOME, inclusive = false)
                                }
                            },
                            onOpenIntegrationStatus = { navController.navigate(VoxRoutes.INTEGRATION_STATUS) }
                        )
                    }

                    composable(VoxRoutes.INTEGRATION_STATUS) {
                        IntegrationStatusScreen(
                            report = configReport,
                            remoteVoiceHealth = remoteVoiceHealth,
                            onVerifyRemoteBackend = { viewModel.probeRemoteVoiceBackend() },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(VoxRoutes.JOURNAL) {
                        CareJournalScreen(
                            language = language,
                            profile = profile,
                            journalState = journalState,
                            voiceEngineState = voiceEngineState,
                            partialTranscript = partialTranscript,
                            onStartVoiceDictation = { onResult -> viewModel.startVoiceJournalDictation(onResult) },
                            onStopVoiceListening = { viewModel.stopVoiceListening() },
                            onBack = { navController.popBackStack() },
                            onAddEntry = { title, type, notes, symptoms, uri, share ->
                                viewModel.addJournalEntry(title, type, notes, symptoms, uri, share)
                            },
                            onUpdateEntry = { entry, title, type, notes, symptoms, share ->
                                viewModel.updateJournalEntry(entry, title, type, notes, symptoms, share)
                            },
                            onToggleShare = { viewModel.toggleJournalCaregiverShare(it) },
                            onDeleteEntry = { viewModel.deleteJournalEntry(it) }
                        )
                    }

                    composable(VoxRoutes.NEARBY_CARE) {
                        val context = LocalContext.current
                        NearbyCareScreen(
                            language = language,
                            nearbyState = nearbyState,
                            onBack = { navController.popBackStack() },
                            onSelectCategory = { category -> viewModel.selectNearbyCategory(category) },
                            onUpdateManualLocality = { locality -> viewModel.updateNearbyLocality(locality) },
                            onRequestCurrentLocation = { viewModel.requestCurrentLocationForNearbyCare() },
                            onOpenCategoryInMaps = { category, _ ->
                                viewModel.openNearbyCareInExternalMaps(context, category)
                            }
                        )
                    }

                    composable(VoxRoutes.CLINICIAN_PORTAL) {
                        val currentMeta = (carePlanMetaState as? UiState.Success)?.data ?: offlineSnapshot?.meta
                        val currentSteps = (careStepsState as? UiState.Success)?.data
                            ?: offlineSnapshot?.steps.orEmpty()
                        ClinicianPortalScreen(
                            language = language,
                            currentMeta = currentMeta,
                            currentSteps = currentSteps,
                            onBack = { navController.popBackStack() },
                            onSaveCarePlan = { title, version, clinician, clinic, about, warnings, apptTitle, apptTime, expiresAtMillis, status, steps ->
                                viewModel.saveClinicianCarePlan(
                                    planTitle = title,
                                    planVersion = version,
                                    clinicianName = clinician,
                                    clinicName = clinic,
                                    aboutPlan = about,
                                    warningSigns = warnings,
                                    nextAppointmentTitle = apptTitle,
                                    nextAppointmentDateTime = apptTime,
                                    expiresAtMillis = expiresAtMillis,
                                    planStatus = status,
                                    steps = steps,
                                    onSaved = { navController.popBackStack() }
                                )
                            },
                            clinicianProfileState = clinicianProfileState,
                            linkedPatientsState = linkedPatientsState,
                            selectedLinkedPatient = selectedLinkedPatient,
                            linkedPatientNotesState = linkedPatientNotesState,
                            linkedPatientJournalState = linkedPatientJournalState,
                            linkedPatientMetaState = linkedPatientMetaState,
                            linkedPatientStepsState = linkedPatientStepsState,
                            linkedPatientMedicationsState = linkedPatientMedicationsState,
                            linkedPatientVersionsState = linkedPatientVersionsState,
                            onSaveClinicianProfile = { fullName, cred, spec, clinic, lic, phone ->
                                viewModel.saveClinicianProfile(fullName, cred, spec, clinic, lic, phone)
                            },
                            onAcceptClinicianInvite = { code -> viewModel.acceptClinicianInvite(code) },
                            onSelectLinkedPatient = { uid -> viewModel.selectLinkedPatient(uid) },
                            onVerifyDoctorAdviceNote = { noteId -> viewModel.verifyLinkedPatientDoctorAdviceNote(noteId) },
                            onSaveClinicianApprovedPlanForPatient = { title, ver, about, warn, apptTitle, apptTime, expiresAtMillis, status, steps, summary ->
                                viewModel.saveClinicianApprovedPlanForLinkedPatient(
                                    planTitle = title,
                                    planVersion = ver,
                                    aboutPlan = about,
                                    warningSigns = warn,
                                    nextAppointmentTitle = apptTitle,
                                    nextAppointmentDateTime = apptTime,
                                    expiresAtMillis = expiresAtMillis,
                                    planStatus = status,
                                    steps = steps,
                                    summaryNote = summary
                                )
                            },
                            onPrescribeMedicationForPatient = { med ->
                                viewModel.prescribeMedicationForLinkedPatient(med)
                            }
                        )
                    }

                    composable(VoxRoutes.SHARING_PLAN) {
                        PlanSharingAndCaregiverScreen(
                            language = language,
                            initialTab = 0,
                            profile = profile,
                            ownedSharedPlansState = ownedSharedPlansState,
                            caregiverLinksState = caregiverLinksState,
                            accessLogsState = accessLogsState,
                            latestGeneratedShareToken = latestGeneratedShareToken,
                            lookedUpSharedPlan = lookedUpSharedPlan,
                            shareLookupError = shareLookupError,
                            lookedUpCaregiverLink = lookedUpCaregiverLink,
                            caregiverLookupError = caregiverLookupError,
                            onBack = { navController.popBackStack() },
                            onGenerateShareToken = { hrs -> viewModel.createSharedCarePlanToken(hrs) },
                            onLookupSharedPlan = { input -> viewModel.lookupSharedCarePlan(input) },
                            onClearLookedUpSharedPlan = { viewModel.clearLookedUpSharedPlan() },
                            onAdoptLookedUpPlan = {
                                viewModel.adoptLookedUpSharedPlan {
                                    navController.popBackStack()
                                }
                            },
                            onRevokeShareToken = { token -> viewModel.revokeSharedCarePlan(token) },
                            onCreateCaregiverLink = { name, phone, rel, allowPlan, allowJournal ->
                                viewModel.createCaregiverLink(name, phone, rel, allowPlan, allowJournal)
                            },
                            onRevokeCaregiverLink = { linkId -> viewModel.revokeCaregiverLink(linkId) },
                            onLookupCaregiverLink = { code -> viewModel.lookupCaregiverLink(code) },
                            onClearLookedUpCaregiverLink = { viewModel.clearLookedUpCaregiverLink() },
                            clinicianInvitesState = clinicianInvitesState,
                            clinicianLinksState = clinicianLinksState,
                            latestGeneratedClinicianInvite = latestGeneratedClinicianInvite,
                            onCreateClinicianInvite = { notes, obs, plan, meds, hrs ->
                                viewModel.createClinicianInvite(notes, obs, plan, meds, hrs)
                            },
                            onRevokeClinicianInvite = { code -> viewModel.revokeClinicianInvite(code) },
                            onRevokeClinicianLink = { linkId -> viewModel.revokeClinicianLink(linkId) },
                            onUpdateClinicianLinkScopes = { linkId, notes, obs, plan, meds ->
                                viewModel.updateClinicianLinkScopes(linkId, notes, obs, plan, meds)
                            }
                        )
                    }

                    composable(VoxRoutes.CAREGIVER_ACCESS) {
                        PlanSharingAndCaregiverScreen(
                            language = language,
                            initialTab = 1,
                            profile = profile,
                            ownedSharedPlansState = ownedSharedPlansState,
                            caregiverLinksState = caregiverLinksState,
                            accessLogsState = accessLogsState,
                            latestGeneratedShareToken = latestGeneratedShareToken,
                            lookedUpSharedPlan = lookedUpSharedPlan,
                            shareLookupError = shareLookupError,
                            lookedUpCaregiverLink = lookedUpCaregiverLink,
                            caregiverLookupError = caregiverLookupError,
                            onBack = { navController.popBackStack() },
                            onGenerateShareToken = { hrs -> viewModel.createSharedCarePlanToken(hrs) },
                            onLookupSharedPlan = { input -> viewModel.lookupSharedCarePlan(input) },
                            onClearLookedUpSharedPlan = { viewModel.clearLookedUpSharedPlan() },
                            onAdoptLookedUpPlan = {
                                viewModel.adoptLookedUpSharedPlan {
                                    navController.popBackStack()
                                }
                            },
                            onRevokeShareToken = { token -> viewModel.revokeSharedCarePlan(token) },
                            onCreateCaregiverLink = { name, phone, rel, allowPlan, allowJournal ->
                                viewModel.createCaregiverLink(name, phone, rel, allowPlan, allowJournal)
                            },
                            onRevokeCaregiverLink = { linkId -> viewModel.revokeCaregiverLink(linkId) },
                            onLookupCaregiverLink = { code -> viewModel.lookupCaregiverLink(code) },
                            onClearLookedUpCaregiverLink = { viewModel.clearLookedUpCaregiverLink() },
                            clinicianInvitesState = clinicianInvitesState,
                            clinicianLinksState = clinicianLinksState,
                            latestGeneratedClinicianInvite = latestGeneratedClinicianInvite,
                            onCreateClinicianInvite = { notes, obs, plan, meds, hrs ->
                                viewModel.createClinicianInvite(notes, obs, plan, meds, hrs)
                            },
                            onRevokeClinicianInvite = { code -> viewModel.revokeClinicianInvite(code) },
                            onRevokeClinicianLink = { linkId -> viewModel.revokeClinicianLink(linkId) },
                            onUpdateClinicianLinkScopes = { linkId, notes, obs, plan, meds ->
                                viewModel.updateClinicianLinkScopes(linkId, notes, obs, plan, meds)
                            }
                        )
                    }

                    composable(VoxRoutes.TIMELINE) {
                        RecoveryTimelineScreen(
                            language = language,
                            carePlanMetaState = carePlanMetaState,
                            careStepsState = careStepsState,
                            journalState = journalState,
                            remindersState = remindersState,
                            onBack = { navController.popBackStack() },
                            voiceNotesState = voiceNotesState,
                            medicationsState = medicationsState,
                            carePlanVersionsState = carePlanVersionsState,
                            hasValidatedInternet = hasValidatedInternet,
                            isUsingOfflineCache = isUsingOfflineCache,
                            isServerConfirmed = serverConfirmedClinicalPlan.isServerConfirmed
                        )
                    }
                }
            }
        }
    }

    if (showEmergencySheet) {
        val meta = (carePlanMetaState as? UiState.Success)?.data ?: offlineSnapshot?.meta
        EmergencyHelpSheet(
            caregiverName = profile.caregiverName,
            caregiverPhone = profile.caregiverPhone,
            clinicianName = meta?.clinicianName ?: "Dr. Meera Nair (Sample)",
            clinicName = meta?.clinicName ?: "Surgical Recovery Clinic (Sample)",
            clinicianPhone = profile.clinicianPhone,
            emergencyNumber = profile.validatedEmergencyNumber(),
            onOpenNearbyCare = { navController.navigate(VoxRoutes.NEARBY_CARE) },
            onDismiss = { showEmergencySheet = false }
        )
    }
}
