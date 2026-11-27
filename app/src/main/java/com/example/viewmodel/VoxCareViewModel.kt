package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiResponseChunk
import com.example.data.ai.StructuredVoiceNoteDraft
import com.example.data.ai.VoiceHistorySafetyPolicy
import com.example.data.ai.VoxAiRepository
import com.example.data.firebase.VoxRepository
import com.example.data.firebase.ServerConfirmedClinicalPlan
import com.example.data.local.OfflineCarePlanCache
import com.example.data.local.OfflineNoteRetryQueue
import com.example.data.local.OfflinePlanStalenessInfo
import com.example.data.local.VoxAppPreferences
import com.example.data.local.VoxPreferencesStore
import com.example.data.local.VoxVoiceEngineMode
import com.example.data.maps.CareFacilityFilter
import com.example.data.maps.ExternalMapLaunchResult
import com.example.data.maps.ExternalMapsNearbyCareBackend
import com.example.data.maps.FuturePlacesNearbyCareBackend
import com.example.data.maps.NearbyCareBackend
import com.example.data.maps.NearbyCareCategory
import com.example.data.maps.NearbyCareFacility
import com.example.data.maps.NearbyCareService
import com.example.data.maps.NearbyLocationMode
import com.example.data.maps.NearbySearchRequest
import com.example.data.model.AccessAuditLog
import com.example.data.model.CarePlanMeta
import com.example.data.model.CarePlanVersionRecord
import com.example.data.model.CareReminder
import com.example.data.model.CareStep
import com.example.data.model.CaregiverLink
import com.example.data.model.ClinicianInvite
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.ClinicianProfile
import com.example.data.model.ConditionPresets
import com.example.data.model.JournalEntry
import com.example.data.model.MedicationInstruction
import com.example.data.model.MedicationVerificationStatus
import com.example.data.model.NoteCategory
import com.example.data.model.OfflineCarePlanSnapshot
import com.example.data.model.PatientCondition
import com.example.data.model.PatientProfile
import com.example.data.model.PlanStatus
import com.example.data.model.ReminderType
import com.example.data.model.SharedCarePlanToken
import com.example.data.model.SpeakerRole
import com.example.data.model.UiState
import com.example.data.model.VoiceMessage
import com.example.data.model.VoiceNote
import com.example.data.model.VoiceRole
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.notifications.CareReminderScheduler
import com.example.ui.theme.VoxThemeMode
import com.example.ui.theme.VoxThemePrefs
import com.example.voice.ConsentedAudioStorage
import com.example.voice.LanguageDetectionResult
import com.example.voice.RemoteVoiceHealthStatus
import com.example.voice.VoxLanguageDetector
import com.example.voice.VoxSpeakerDiarization
import com.example.voice.VoxVoiceManager
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "VoxCareViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L

data class NearbyCareUiState(
    val hasMapsApiKey: Boolean = false,
    val isIntegratedMapEnabled: Boolean = false,
    val isLoading: Boolean = false,
    val locationMode: NearbyLocationMode = NearbyLocationMode.MANUAL_LOCALITY,
    val manualLocality: String = "",
    val userLatitude: Double? = null,
    val userLongitude: Double? = null,
    val selectedCategory: NearbyCareCategory = NearbyCareCategory.HOSPITALS,
    val selectedFilter: CareFacilityFilter = CareFacilityFilter.HOSPITALS,
    val facilities: List<NearbyCareFacility> = emptyList(),
    val statusMessage: String? = null,
    val lastLaunchUrl: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class VoxCareViewModel(
    private val repository: VoxRepository,
    private val aiRepository: VoxAiRepository,
    val voiceManager: VoxVoiceManager,
    private val reminderScheduler: CareReminderScheduler,
    private val nearbyCareService: NearbyCareService,
    private val appContext: Context,
    private val currentUserId: String,
    private val authDisplayName: String
) : ViewModel() {

    private val offlineCache = OfflineCarePlanCache(appContext)
    private val offlineRetryQueue = OfflineNoteRetryQueue(appContext)
    private val preferencesStore = VoxPreferencesStore(appContext)
    private val consentedAudioStorage = ConsentedAudioStorage(appContext)
    private val isFlushingOfflineQueue = AtomicBoolean(false)
    private val _isUsingOfflineCache = MutableStateFlow(false)
    val isUsingOfflineCache: StateFlow<Boolean> = _isUsingOfflineCache.asStateFlow()

    val profileState: StateFlow<UiState<PatientProfile?>> =
        repository.observePatientProfile(currentUserId)
            .map<PatientProfile?, UiState<PatientProfile?>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("profile", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val carePlanMetaState: StateFlow<UiState<CarePlanMeta?>> =
        repository.observeCarePlanMeta(currentUserId)
            .map<CarePlanMeta?, UiState<CarePlanMeta?>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("care plan info", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val careStepsState: StateFlow<UiState<List<CareStep>>> =
        repository.observeCareSteps(currentUserId)
            .map<List<CareStep>, UiState<List<CareStep>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("care steps", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val serverConfirmedClinicalPlanState: StateFlow<ServerConfirmedClinicalPlan> =
        repository.observeServerConfirmedClinicalPlan(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(ServerConfirmedClinicalPlan())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ServerConfirmedClinicalPlan())

    val medicationsState: StateFlow<UiState<List<MedicationInstruction>>> =
        repository.observeMedications(currentUserId)
            .map<List<MedicationInstruction>, UiState<List<MedicationInstruction>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("medications", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val carePlanVersionsState: StateFlow<UiState<List<CarePlanVersionRecord>>> =
        repository.observeCarePlanVersions(currentUserId)
            .map<List<CarePlanVersionRecord>, UiState<List<CarePlanVersionRecord>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("care plan history", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val journalEntriesState: StateFlow<UiState<List<JournalEntry>>> =
        repository.observeJournalEntries(currentUserId)
            .map<List<JournalEntry>, UiState<List<JournalEntry>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("care journal", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val voiceNotesState: StateFlow<UiState<List<VoiceNote>>> =
        repository.observeVoiceNotes(currentUserId)
            .map<List<VoiceNote>, UiState<List<VoiceNote>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("voice notes", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val remindersState: StateFlow<UiState<List<CareReminder>>> =
        repository.observeReminders(currentUserId)
            .map<List<CareReminder>, UiState<List<CareReminder>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("reminders", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val hasValidatedInternet: StateFlow<Boolean> = callbackFlow {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isValidatedNetworkAvailable())
            }
            override fun onLost(network: Network) {
                trySend(isValidatedNetworkAvailable())
            }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        trySend(isValidatedNetworkAvailable())
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    private val rawVoiceHistoryState: StateFlow<UiState<List<VoiceMessage>>> =
        repository.observeVoiceHistory(currentUserId)
            .map<List<VoiceMessage>, UiState<List<VoiceMessage>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("voice history", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val voiceHistoryState: StateFlow<UiState<List<VoiceMessage>>> =
        combine(
                combine(rawVoiceHistoryState, hasValidatedInternet) { history, network -> history to network },
                combine(_isUsingOfflineCache, serverConfirmedClinicalPlanState) { cached, serverPlan ->
                    cached to serverPlan
                }
            ) { (history, networkAvailable), (usingOfflineCache, serverPlan) ->
                val clinicalEvidenceEligible = networkAvailable && !usingOfflineCache &&
                    serverPlan.isServerConfirmed && aiRepository.isEligibleClinicalPlan(serverPlan.meta)
                when (history) {
                    is UiState.Success -> UiState.Success(
                        makeVoiceHistorySafeForDisplay(
                            history.data,
                            serverPlan.meta.takeIf { clinicalEvidenceEligible },
                            serverPlan.steps.takeIf { clinicalEvidenceEligible }.orEmpty(),
                            serverPlan.medications.takeIf { clinicalEvidenceEligible }.orEmpty(),
                            currentUserId,
                            clinicalEvidenceEligible
                        )
                    )
                    is UiState.Error -> history
                    UiState.Loading -> UiState.Loading
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val accessLogsState: StateFlow<UiState<List<AccessAuditLog>>> =
        repository.observeAccessLogs(currentUserId)
            .map<List<AccessAuditLog>, UiState<List<AccessAuditLog>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("access logs", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val ownedSharedPlansState: StateFlow<UiState<List<SharedCarePlanToken>>> =
        repository.observeOwnedSharedPlans(currentUserId)
            .map<List<SharedCarePlanToken>, UiState<List<SharedCarePlanToken>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("shared care plans", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val caregiverLinksState: StateFlow<UiState<List<CaregiverLink>>> =
        repository.observeCaregiverLinks(currentUserId)
            .map<List<CaregiverLink>, UiState<List<CaregiverLink>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("caregiver links", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val clinicianProfileState: StateFlow<UiState<ClinicianProfile?>> =
        repository.observeClinicianProfile(currentUserId)
            .map<ClinicianProfile?, UiState<ClinicianProfile?>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("clinician profile", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val clinicianInvitesState: StateFlow<UiState<List<ClinicianInvite>>> =
        repository.observeClinicianInvites(currentUserId)
            .map<List<ClinicianInvite>, UiState<List<ClinicianInvite>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("clinician invites", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val clinicianLinksState: StateFlow<UiState<List<ClinicianPatientLink>>> =
        repository.observeClinicianLinksForPatient(currentUserId)
            .map<List<ClinicianPatientLink>, UiState<List<ClinicianPatientLink>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapFirestoreError("clinician links", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val linkedPatientsState: StateFlow<UiState<List<ClinicianPatientLink>>> =
        repository.observePatientsForClinician(currentUserId)
            .map<List<ClinicianPatientLink>, UiState<List<ClinicianPatientLink>>> { links ->
                UiState.Success(links.filter { it.isActiveNow() })
            }
            .catch { error -> emit(unwrapFirestoreError("linked patients", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private val _selectedLinkedPatientId = MutableStateFlow<String?>(null)
    val selectedLinkedPatient: StateFlow<ClinicianPatientLink?> =
        combine(linkedPatientsState, _selectedLinkedPatientId) { state, selectedUid ->
            val active = (state as? UiState.Success)?.data.orEmpty().filter { it.isActiveNow() }
            active.firstOrNull { it.patientUid == selectedUid } ?: active.firstOrNull()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val linkedPatientNotesState: StateFlow<UiState<List<VoiceNote>>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || !link.allowViewNotes) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeVoiceNotes(link.patientUid)
                    .map<List<VoiceNote>, UiState<List<VoiceNote>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient notes", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val linkedPatientJournalState: StateFlow<UiState<List<JournalEntry>>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || !link.allowViewObservations) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeJournalEntries(link.patientUid)
                    .map<List<JournalEntry>, UiState<List<JournalEntry>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient journal", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val linkedPatientMetaState: StateFlow<UiState<CarePlanMeta?>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || (!link.allowManageCarePlan && !link.allowViewNotes)) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeCarePlanMeta(link.patientUid)
                    .map<CarePlanMeta?, UiState<CarePlanMeta?>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient care plan", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(null))

    val linkedPatientStepsState: StateFlow<UiState<List<CareStep>>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || !link.allowManageCarePlan) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeCareSteps(link.patientUid)
                    .map<List<CareStep>, UiState<List<CareStep>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient care steps", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val linkedPatientMedicationsState: StateFlow<UiState<List<MedicationInstruction>>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || (!link.allowPrescribeMeds && !link.allowManageCarePlan)) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMedications(link.patientUid)
                    .map<List<MedicationInstruction>, UiState<List<MedicationInstruction>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient medications", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val linkedPatientVersionsState: StateFlow<UiState<List<CarePlanVersionRecord>>> =
        selectedLinkedPatient.flatMapLatest { link ->
            if (link == null || !link.allowManageCarePlan) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeCarePlanVersions(link.patientUid)
                    .map<List<CarePlanVersionRecord>, UiState<List<CarePlanVersionRecord>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreError("linked patient plan history", error)) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    private val _offlineSnapshotState = MutableStateFlow(offlineCache.loadSnapshot(currentUserId))
    val offlineSnapshotState: StateFlow<OfflineCarePlanSnapshot?> = _offlineSnapshotState.asStateFlow()

    val offlinePlanStalenessState: StateFlow<OfflinePlanStalenessInfo?> =
        _offlineSnapshotState.map { OfflineCarePlanCache.evaluateStaleness(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _pendingRetryCountState = MutableStateFlow(offlineRetryQueue.pendingCount(currentUserId))
    val pendingRetryCountState: StateFlow<Int> = _pendingRetryCountState.asStateFlow()

    private val _latestGeneratedClinicianInvite = MutableStateFlow<String?>(null)
    val latestGeneratedClinicianInvite: StateFlow<String?> = _latestGeneratedClinicianInvite.asStateFlow()

    private val _themeModeState = MutableStateFlow(VoxThemePrefs.loadThemeMode(appContext))
    val themeModeState: StateFlow<VoxThemeMode> = _themeModeState.asStateFlow()

    private val _preferencesState = MutableStateFlow(preferencesStore.load())
    val preferencesState: StateFlow<VoxAppPreferences> = _preferencesState.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(_preferencesState.value.displayLanguage)
    val selectedLanguage: StateFlow<VoxLanguage> = _selectedLanguage.asStateFlow()

    private val _transcriptDraft = MutableStateFlow("")
    val transcriptDraft: StateFlow<String> = _transcriptDraft.asStateFlow()

    private val _autoSendSpeech = MutableStateFlow(false)
    val autoSendSpeech: StateFlow<Boolean> = _autoSendSpeech.asStateFlow()

    private val _detectedLanguageInfo = MutableStateFlow<LanguageDetectionResult?>(null)
    val detectedLanguageInfo: StateFlow<LanguageDetectionResult?> = _detectedLanguageInfo.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _activeEscalation = MutableStateFlow(false)
    val activeEscalation: StateFlow<Boolean> = _activeEscalation.asStateFlow()

    private val _activePlayingStepId = MutableStateFlow<String?>(null)
    val activePlayingStepId: StateFlow<String?> = _activePlayingStepId.asStateFlow()

    private val _voiceNoteDraftState = MutableStateFlow<StructuredVoiceNoteDraft?>(null)
    val voiceNoteDraftState: StateFlow<StructuredVoiceNoteDraft?> = _voiceNoteDraftState.asStateFlow()

    private val _isProcessingVoiceNote = MutableStateFlow(false)
    val isProcessingVoiceNote: StateFlow<Boolean> = _isProcessingVoiceNote.asStateFlow()

    private val _recordingCategory = MutableStateFlow(NoteCategory.PATIENT_NOTE)
    val recordingCategory: StateFlow<NoteCategory> = _recordingCategory.asStateFlow()

    private val _recordingSpeakerRole = MutableStateFlow(SpeakerRole.PATIENT)
    val recordingSpeakerRole: StateFlow<SpeakerRole> = _recordingSpeakerRole.asStateFlow()

    private val _recordingClinicianName = MutableStateFlow("")
    val recordingClinicianName: StateFlow<String> = _recordingClinicianName.asStateFlow()

    private val _recordingRetainAudioConsent = MutableStateFlow(false)
    val recordingRetainAudioConsent: StateFlow<Boolean> = _recordingRetainAudioConsent.asStateFlow()

    private val _homeConditionReminderDismissed = MutableStateFlow(false)
    val homeConditionReminderDismissed: StateFlow<Boolean> = _homeConditionReminderDismissed.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val nearbyCareBackend: NearbyCareBackend = if (nearbyCareService.hasConfiguredMapsKey()) {
        FuturePlacesNearbyCareBackend(nearbyCareService)
    } else {
        ExternalMapsNearbyCareBackend()
    }

    private val _nearbyCareState = MutableStateFlow(
        NearbyCareUiState(
            hasMapsApiKey = nearbyCareService.hasConfiguredMapsKey(),
            isIntegratedMapEnabled = nearbyCareBackend.isIntegratedMapEnabled
        )
    )
    val nearbyCareState: StateFlow<NearbyCareUiState> = _nearbyCareState.asStateFlow()

    private val _latestGeneratedShareToken = MutableStateFlow<String?>(null)
    val latestGeneratedShareToken: StateFlow<String?> = _latestGeneratedShareToken.asStateFlow()

    private val _lookedUpSharedPlan = MutableStateFlow<SharedCarePlanToken?>(null)
    val lookedUpSharedPlan: StateFlow<SharedCarePlanToken?> = _lookedUpSharedPlan.asStateFlow()

    private val _shareLookupError = MutableStateFlow<String?>(null)
    val shareLookupError: StateFlow<String?> = _shareLookupError.asStateFlow()

    private val _lookedUpCaregiverLink = MutableStateFlow<CaregiverLink?>(null)
    val lookedUpCaregiverLink: StateFlow<CaregiverLink?> = _lookedUpCaregiverLink.asStateFlow()

    private val _caregiverLookupError = MutableStateFlow<String?>(null)
    val caregiverLookupError: StateFlow<String?> = _caregiverLookupError.asStateFlow()

    init {
        voiceManager.updateProviderConfiguration(
            asrChoice = _preferencesState.value.asrProviderChoice,
            ttsChoice = _preferencesState.value.ttsProviderChoice,
            remoteBackendUrl = _preferencesState.value.remoteVoiceBackendUrl
        )
        viewModelScope.launch {
            repository.ensureSampleDemoDataSeeded()
            flushOfflineRetryQueue()
        }
        viewModelScope.launch {
            profileState.collect { state ->
                if (state is UiState.Success && state.data != null) {
                    val p = state.data
                    _selectedLanguage.value = p.language()
                    val remoteTheme = p.resolvedThemeMode()
                    _themeModeState.value = remoteTheme
                    VoxThemePrefs.saveThemeMode(appContext, remoteTheme)
                    val syncedPrefs = _preferencesState.value.copy(
                        displayLanguageCode = p.language().code,
                        preferredSpokenLanguageCode = p.spokenLanguage().code,
                        voiceOutputLanguageCode = p.voiceOutputLanguage().code,
                        autoDetectVoiceLanguage = p.autoDetectLanguage,
                        autoTranslateTranscript = p.autoTranslateNotes,
                        voiceSpeed = p.resolvedVoiceSpeed(),
                        voiceEngineMode = VoxVoiceEngineMode.fromCode(p.voiceEngineMode),
                        highContrastEnabled = p.highContrastEnabled,
                        reduceAnimationsEnabled = p.reduceAnimationsEnabled,
                        voiceGuidanceEnabled = p.gentleSpeechPace,
                        reminderSoundEnabled = p.reminderSoundEnabled,
                        reminderVibrationEnabled = p.reminderVibrationEnabled
                    )
                    _preferencesState.value = syncedPrefs
                    preferencesStore.save(syncedPrefs)
                    voiceManager.updateProviderConfiguration(
                        asrChoice = syncedPrefs.asrProviderChoice,
                        ttsChoice = syncedPrefs.ttsProviderChoice,
                        remoteBackendUrl = syncedPrefs.remoteVoiceBackendUrl
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(remindersState, profileState, _preferencesState, medicationsState) { remState, profState, prefs, medState ->
                listOf(remState, profState, prefs, medState)
            }.collect { parts ->
                val remState = parts[0] as UiState<List<CareReminder>>
                val profState = parts[1] as UiState<PatientProfile?>
                val prefs = parts[2] as VoxAppPreferences
                val medState = parts[3] as UiState<List<MedicationInstruction>>
                if (remState is UiState.Success) {
                    val profile = (profState as? UiState.Success)?.data
                    val meds = (medState as? UiState.Success)?.data.orEmpty()
                    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val validReminders = remState.data.map { rem ->
                        if (rem.typeEnum() == ReminderType.MEDICATION_RX && rem.enabled) {
                            val linkedMed = meds.firstOrNull {
                                (rem.medicationId.isNotBlank() && it.id == rem.medicationId) ||
                                    (rem.medicationId.isBlank() && it.medicationName.equals(rem.title, ignoreCase = true))
                            }
                            val expired = linkedMed != null && linkedMed.endDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) && linkedMed.endDate < todayIso
                            val unsafe = linkedMed != null && (!linkedMed.isSafeForScheduledReminder() || expired)
                            if (unsafe) {
                                reminderScheduler.cancelReminder(rem.id)
                                rem.copy(enabled = false)
                            } else {
                                rem
                            }
                        } else {
                            rem
                        }
                    }
                    reminderScheduler.syncReminders(
                        reminders = validReminders,
                        notificationsEnabled = profile?.notificationsEnabled ?: true,
                        hideLockscreenDetails = profile?.privacyHideLockscreenDetails ?: true,
                        soundEnabled = prefs.reminderSoundEnabled,
                        vibrationEnabled = prefs.reminderVibrationEnabled
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(carePlanMetaState, careStepsState) { metaState, stepsState ->
                metaState to stepsState
            }.collect { (metaState, stepsState) ->
                if (metaState is UiState.Success && metaState.data != null && stepsState is UiState.Success) {
                    offlineCache.saveSnapshot(currentUserId, metaState.data, stepsState.data)
                    _offlineSnapshotState.value = offlineCache.loadSnapshot(currentUserId)
                    _isUsingOfflineCache.value = false
                } else if ((metaState is UiState.Error || stepsState is UiState.Error) && _offlineSnapshotState.value != null) {
                    _isUsingOfflineCache.value = true
                }
            }
        }
    }

    private fun <T> unwrapFirestoreError(label: String, error: Throwable): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error observing $label (${root.javaClass.simpleName})")
        return UiState.Error(root.message ?: "Unable to load $label.")
    }

    fun setThemeMode(mode: VoxThemeMode) {
        _themeModeState.value = mode
        VoxThemePrefs.saveThemeMode(appContext, mode)
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.themeMode != mode.code) {
            viewModelScope.launch {
                repository.savePatientProfile(profile.copy(themeMode = mode.code))
            }
        }
    }

    fun setLanguage(language: VoxLanguage) {
        _selectedLanguage.value = language
        val updatedPrefs = _preferencesState.value.copy(
            displayLanguageCode = language.code
        )
        _preferencesState.value = updatedPrefs
        preferencesStore.save(updatedPrefs)
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (profile.preferredLanguage != language.code) {
            viewModelScope.launch {
                repository.savePatientProfile(profile.copy(preferredLanguage = language.code))
            }
        }
    }

    fun updateAppPreferences(transform: (VoxAppPreferences) -> VoxAppPreferences) {
        val next = transform(_preferencesState.value)
        _preferencesState.value = next
        _selectedLanguage.value = next.displayLanguage
        preferencesStore.save(next)
        voiceManager.updateProviderConfiguration(
            asrChoice = next.asrProviderChoice,
            ttsChoice = next.ttsProviderChoice,
            remoteBackendUrl = next.remoteVoiceBackendUrl
        )

        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val updatedProfile = profile.copy(
            preferredLanguage = next.displayLanguageCode,
            spokenLanguageCode = next.preferredSpokenLanguageCode,
            voiceOutputLanguageCode = next.voiceOutputLanguageCode,
            autoDetectLanguage = next.autoDetectVoiceLanguage,
            autoTranslateNotes = next.autoTranslateTranscript,
            voiceSpeed = next.voiceSpeed.toDouble(),
            voiceEngineMode = next.voiceEngineMode.code,
            highContrastEnabled = next.highContrastEnabled,
            reduceAnimationsEnabled = next.reduceAnimationsEnabled,
            gentleSpeechPace = next.voiceGuidanceEnabled,
            reminderSoundEnabled = next.reminderSoundEnabled,
            reminderVibrationEnabled = next.reminderVibrationEnabled
        )
        viewModelScope.launch {
            repository.savePatientProfile(updatedProfile)
        }
    }

    val remoteVoiceHealth: StateFlow<RemoteVoiceHealthStatus> = voiceManager.remoteVoiceHealth

    fun probeRemoteVoiceBackend() {
        viewModelScope.launch {
            val status = voiceManager.probeRemoteBackendReadiness()
            _bannerMessage.value = "${status.statusLabel}: ${status.detailMessage}"
        }
    }

    fun testVoiceInSettings() {
        val prefs = _preferencesState.value
        voiceManager.speakTestPhrase(
            language = prefs.voiceOutputLanguage,
            speed = prefs.voiceSpeed
        )
    }

    fun dismissHomeConditionReminder() {
        _homeConditionReminderDismissed.value = true
    }

    fun updatePatientConditions(conditions: List<PatientCondition>, skipped: Boolean = false) {
        val current = (profileState.value as? UiState.Success)?.data ?: return
        val cleanConditions = conditions.map { it.copy(clinicianVerified = false) }
        val json = ConditionPresets.toJson(cleanConditions)
        val summary = cleanConditions.filter { it.active }
            .joinToString(" · ") { it.name.trim() }
            .take(120)
        saveProfileUpdates(
            current.copy(
                conditionsJson = json,
                conditionsSkipped = skipped && cleanConditions.isEmpty(),
                procedureType = summary
            )
        )
    }

    fun completeOnboarding(
        patientName: String,
        ageRange: String,
        procedureType: String,
        language: VoxLanguage,
        caregiverName: String,
        caregiverPhone: String,
        caregiverRelation: String,
        consentHealthData: Boolean,
        consentCaregiverShare: Boolean,
        consentLocationMaps: Boolean,
        conditions: List<PatientCondition> = emptyList(),
        conditionsSkipped: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _selectedLanguage.value = language
            val updatedPrefs = _preferencesState.value.copy(
                displayLanguageCode = language.code,
                preferredSpokenLanguageCode = language.code,
                voiceOutputLanguageCode = language.code
            )
            _preferencesState.value = updatedPrefs
            preferencesStore.save(updatedPrefs)

            val resolvedConditions = if (conditions.isNotEmpty()) {
                conditions.map { it.copy(clinicianVerified = false) }
            } else if (!conditionsSkipped && procedureType.trim().isNotEmpty()) {
                listOf(
                    PatientCondition(
                        id = "primary_1",
                        name = procedureType.trim().take(80),
                        active = true,
                        clinicianVerified = false
                    )
                )
            } else {
                emptyList()
            }
            val cleanProcedureSummary = resolvedConditions.filter { it.active }
                .joinToString(" · ") { it.name.trim() }
                .ifBlank { if (conditionsSkipped) "" else procedureType.trim() }
                .take(120)

            val profile = PatientProfile(
                userId = currentUserId,
                patientName = patientName.trim().ifBlank { authDisplayName.ifBlank { "Patient" } },
                ageRange = ageRange.trim(),
                procedureType = cleanProcedureSummary,
                conditionsJson = ConditionPresets.toJson(resolvedConditions),
                conditionsSkipped = conditionsSkipped || resolvedConditions.isEmpty(),
                preferredLanguage = language.code,
                spokenLanguageCode = language.code,
                voiceOutputLanguageCode = language.code,
                autoDetectLanguage = updatedPrefs.autoDetectVoiceLanguage,
                autoTranslateNotes = updatedPrefs.autoTranslateTranscript,
                voiceSpeed = updatedPrefs.voiceSpeed.toDouble(),
                voiceEngineMode = updatedPrefs.voiceEngineMode.code,
                themeMode = _themeModeState.value.code,
                caregiverName = caregiverName.trim(),
                caregiverPhone = caregiverPhone.trim(),
                caregiverRelation = caregiverRelation.trim(),
                consentHealthData = consentHealthData,
                consentCaregiverShare = caregiverShareIfAllowed(consentHealthData, consentCaregiverShare),
                consentLocationMaps = consentLocationMaps,
                notificationsEnabled = true,
                reminderSoundEnabled = updatedPrefs.reminderSoundEnabled,
                reminderVibrationEnabled = updatedPrefs.reminderVibrationEnabled,
                onboardingDone = true
            )
            val result = repository.savePatientProfile(profile)
            if (result.isSuccess) {
                repository.ensureSampleDemoDataSeeded()
                onComplete()
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    private fun caregiverShareIfAllowed(healthConsent: Boolean, caregiverShare: Boolean): Boolean =
        healthConsent && caregiverShare

    fun saveProfileUpdates(updated: PatientProfile) {
        viewModelScope.launch {
            _selectedLanguage.value = updated.language()
            val resolvedTheme = updated.resolvedThemeMode()
            _themeModeState.value = resolvedTheme
            VoxThemePrefs.saveThemeMode(appContext, resolvedTheme)

            val sanitized = updated.copy(
                userId = currentUserId,
                themeMode = resolvedTheme.code,
                emergencyNumber = updated.validatedEmergencyNumber(),
                consentCaregiverShare = caregiverShareIfAllowed(updated.consentHealthData, updated.consentCaregiverShare)
            )
            val result = repository.savePatientProfile(sanitized)
            if (result.isSuccess) {
                val prefs = _preferencesState.value
                val reminders = (remindersState.value as? UiState.Success)?.data.orEmpty()
                reminderScheduler.syncReminders(
                    reminders = reminders,
                    notificationsEnabled = sanitized.notificationsEnabled,
                    hideLockscreenDetails = sanitized.privacyHideLockscreenDetails,
                    soundEnabled = prefs.reminderSoundEnabled,
                    vibrationEnabled = prefs.reminderVibrationEnabled
                )
            }
            _bannerMessage.value = if (result.isSuccess) {
                "Settings & profile saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not save profile."
            }
        }
    }

    fun resetDemoData(applyMultiConditionProfile: Boolean = false) {
        viewModelScope.launch {
            val result = repository.resetSampleDemoData(applyDemoConditions = applyMultiConditionProfile)
            _bannerMessage.value = if (result.isSuccess) {
                if (applyMultiConditionProfile) {
                    "Full Hackathon Demo data (3 conditions, bilingual sample notes, care plan & history) loaded."
                } else {
                    "Sample recovery demo data refreshed."
                }
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not refresh demo data."
            }
        }
    }

    fun saveClinicianCarePlan(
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
        steps: List<CareStep>,
        onSaved: () -> Unit = {}
    ) {
        if (planStatus == PlanStatus.APPROVED &&
            (expiresAtMillis == null || expiresAtMillis <= System.currentTimeMillis())
        ) {
            _bannerMessage.value = "Select a future expiry date before approving this plan."
            return
        }
        viewModelScope.launch {
            val meta = CarePlanMeta(
                id = "current",
                planTitle = planTitle,
                planVersion = planVersion,
                clinicianName = clinicianName,
                clinicName = clinicName,
                sourceLabel = "Clinician Care Plan Portal",
                aboutPlan = aboutPlan,
                warningSigns = warningSigns,
                planStatus = planStatus.name,
                expiresAt = expiresAtMillis?.let { Timestamp(Date(it)) },
                lastUpdatedLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date()),
                nextAppointmentTitle = nextAppointmentTitle,
                nextAppointmentDateTime = nextAppointmentDateTime,
                sampleData = false
            )
            val result = repository.saveClinicianCarePlan(meta, steps)
            if (result.isSuccess) {
                _bannerMessage.value = "Care plan updated (${meta.planVersion})."
                onSaved()
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save clinician care plan."
            }
        }
    }

    fun toggleStepCompleted(step: CareStep) {
        viewModelScope.launch {
            val result = repository.toggleCareStepCompletion(step.id, !step.completed)
            if (result.isFailure) {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not update care step."
            }
        }
    }

    private fun hideLockscreenDetailsEnabled(): Boolean =
        (profileState.value as? UiState.Success)?.data?.privacyHideLockscreenDetails ?: true

    fun speakCareStep(step: CareStep) {
        if (!canUseCurrentClinicalEvidence()) {
            _activePlayingStepId.value = null
            _bannerMessage.value = "Connect to the internet to verify that this care plan is still current before playback."
            return
        }
        if (_activePlayingStepId.value == step.id) {
            voiceManager.stopSpeaking()
            _activePlayingStepId.value = null
            return
        }
        val lang = _preferencesState.value.voiceOutputLanguage
        val meta = (carePlanMetaState.value as? UiState.Success)?.data ?: _offlineSnapshotState.value?.meta
        val decision = resolveStepSpeechPayload(step = step, meta = meta, language = lang)
        if (!decision.allowed) {
            _activePlayingStepId.value = null
            _bannerMessage.value = decision.blockedBanner
            return
        }
        _activePlayingStepId.value = step.id
        voiceManager.speak(decision.textToSpeak, lang, speed = _preferencesState.value.voiceSpeed)
    }

    fun speakVoiceNote(note: VoiceNote) {
        val (spokenText, spokenLang) = resolveVoiceNoteSpeechPayload(
            note = note,
            preferredOutputLanguage = _preferencesState.value.voiceOutputLanguage
        )
        voiceManager.speak(spokenText, spokenLang, speed = _preferencesState.value.voiceSpeed)
    }

    fun speakSavedVoiceMessage(message: VoiceMessage) {
        if (!isMessageCurrentlySpeakable(message)) return
        val lang = VoxLanguage.fromCode(message.languageCode)
        voiceManager.speak(message.text, lang, speed = _preferencesState.value.voiceSpeed)
    }

    fun speakText(text: String, language: VoxLanguage = _preferencesState.value.voiceOutputLanguage) {
        voiceManager.speak(text, language, speed = _preferencesState.value.voiceSpeed)
    }

    fun stopAllSpeech() {
        voiceManager.stopSpeaking()
        _activePlayingStepId.value = null
    }

    fun toggleAutoSendSpeech(enabled: Boolean) {
        _autoSendSpeech.value = enabled
    }

    fun updateTranscriptDraft(text: String) {
        _transcriptDraft.value = text
        _detectedLanguageInfo.value = if (text.isBlank()) {
            null
        } else {
            VoxLanguageDetector.detect(text, _preferencesState.value.preferredSpokenLanguage)
        }
    }

    fun clearTranscriptDraft() {
        _transcriptDraft.value = ""
        _detectedLanguageInfo.value = null
    }

    fun submitTranscriptDraft() {
        val draft = _transcriptDraft.value.trim()
        if (draft.isBlank()) return
        _transcriptDraft.value = ""
        askVoiceAssistant(draft, autoSpeakReply = _preferencesState.value.voiceGuidanceEnabled)
    }

    fun startVoiceListening() {
        voiceManager.clearError()
        _aiError.value = null
        val prefs = _preferencesState.value
        val spokenLang = prefs.preferredSpokenLanguage
        voiceManager.startListening(spokenLang, autoDetectHint = prefs.autoDetectVoiceLanguage) { spokenText ->
            val detected = if (prefs.autoDetectVoiceLanguage) {
                VoxLanguageDetector.detect(spokenText, spokenLang)
            } else {
                LanguageDetectionResult(primaryLanguage = spokenLang)
            }
            _detectedLanguageInfo.value = detected
            if (_autoSendSpeech.value) {
                _transcriptDraft.value = ""
                askVoiceAssistant(spokenText, autoSpeakReply = prefs.voiceGuidanceEnabled)
            } else {
                _transcriptDraft.value = spokenText
            }
        }
    }

    fun setRecordingContext(
        category: NoteCategory,
        speakerRole: SpeakerRole = if (category == NoteCategory.DOCTOR_ADVICE) SpeakerRole.DOCTOR else SpeakerRole.PATIENT,
        clinicianName: String = _recordingClinicianName.value
    ) {
        _recordingCategory.value = category
        _recordingSpeakerRole.value = speakerRole
        _recordingClinicianName.value = clinicianName
    }

    private val _recordingPauseSegments = mutableListOf<Pair<Int, String>>()

    fun startVoiceNoteDictation(
        category: NoteCategory = _recordingCategory.value,
        speakerRole: SpeakerRole = _recordingSpeakerRole.value,
        clinicianName: String = _recordingClinicianName.value,
        retainAudioConsent: Boolean = false
    ) {
        _recordingCategory.value = category
        _recordingSpeakerRole.value = speakerRole
        _recordingClinicianName.value = clinicianName
        _recordingRetainAudioConsent.value = retainAudioConsent
        _recordingPauseSegments.clear()
        voiceManager.clearError()
        val prefs = _preferencesState.value
        val audioRef = if (retainAudioConsent) {
            consentedAudioStorage.createConsentedSessionFile()?.let { Uri.fromFile(it).toString() }
                ?: "consented_session_${System.currentTimeMillis()}"
        } else {
            ""
        }
        voiceManager.startListening(
            language = prefs.preferredSpokenLanguage,
            autoDetectHint = prefs.autoDetectVoiceLanguage,
            resetBuffer = true
        ) { spokenText ->
            processTranscriptIntoVoiceNote(
                rawTranscript = spokenText,
                category = _recordingCategory.value,
                speakerRole = _recordingSpeakerRole.value,
                clinicianName = _recordingClinicianName.value,
                recordingRef = audioRef,
                audioRetainedWithConsent = retainAudioConsent
            )
        }
    }

    fun pauseVoiceRecording() {
        val currentText = voiceManager.partialTranscript.value.trim()
        if (currentText.isNotEmpty()) {
            _recordingPauseSegments.add(voiceManager.recordingDurationSeconds.value to currentText)
        }
        voiceManager.pauseListening()
    }

    fun resumeVoiceRecording() {
        val prefs = _preferencesState.value
        val audioRef = if (_recordingRetainAudioConsent.value) {
            consentedAudioStorage.createConsentedSessionFile()?.let { Uri.fromFile(it).toString() }
                ?: "consented_session_${System.currentTimeMillis()}"
        } else {
            ""
        }
        voiceManager.resumeListening(prefs.preferredSpokenLanguage) { spokenText ->
            processTranscriptIntoVoiceNote(
                rawTranscript = spokenText,
                category = _recordingCategory.value,
                speakerRole = _recordingSpeakerRole.value,
                clinicianName = _recordingClinicianName.value,
                recordingRef = audioRef,
                audioRetainedWithConsent = _recordingRetainAudioConsent.value
            )
        }
    }

    fun retryVoiceNoteDictation() {
        voiceManager.cancelListening()
        _recordingPauseSegments.clear()
        startVoiceNoteDictation(
            category = _recordingCategory.value,
            speakerRole = _recordingSpeakerRole.value,
            clinicianName = _recordingClinicianName.value,
            retainAudioConsent = _recordingRetainAudioConsent.value
        )
    }

    fun cancelVoiceListening() {
        _recordingPauseSegments.clear()
        voiceManager.cancelListening()
    }

    fun stopVoiceListening() {
        voiceManager.stopListening()
    }

    fun processTranscriptIntoVoiceNote(
        rawTranscript: String,
        category: NoteCategory = _recordingCategory.value,
        speakerRole: SpeakerRole = _recordingSpeakerRole.value,
        clinicianName: String = _recordingClinicianName.value,
        recordingRef: String = "",
        audioRetainedWithConsent: Boolean = false
    ) {
        val clean = rawTranscript.trim()
        if (clean.isBlank()) return
        val prefs = _preferencesState.value
        val uncertainSummary = voiceManager.lastUncertainTerms.value
            .joinToString("; ") { "${it.heardText} -> ${it.suggestedText}" }
        val pauseSnapshot = _recordingPauseSegments.toList()
        viewModelScope.launch {
            _isProcessingVoiceNote.value = true
            try {
                val draft = aiRepository.processVoiceNoteTranscript(
                    rawTranscript = clean,
                    spokenLanguageHint = prefs.preferredSpokenLanguage,
                    targetPreferredLanguage = prefs.displayLanguage,
                    autoDetectLanguage = prefs.autoDetectVoiceLanguage,
                    autoTranslate = prefs.autoTranslateTranscript,
                    category = category,
                    speakerRole = speakerRole,
                    clinicianName = clinicianName,
                    uncertainTerms = uncertainSummary,
                    recordingReference = recordingRef,
                    audioRetainedWithConsent = audioRetainedWithConsent && recordingRef.isNotBlank(),
                    pauseSegments = pauseSnapshot
                )
                _voiceNoteDraftState.value = draft
                if (draft.concerningFlag) {
                    _activeEscalation.value = true
                }
            } finally {
                _isProcessingVoiceNote.value = false
            }
        }
    }

    fun clearVoiceNoteDraft() {
        val currentDraft = _voiceNoteDraftState.value
        if (currentDraft != null && currentDraft.recordingReference.isNotBlank()) {
            consentedAudioStorage.deleteConfinedAudio(currentDraft.recordingReference)
        }
        _voiceNoteDraftState.value = null
    }

    fun saveVoiceNoteFromDraft(
        draft: StructuredVoiceNoteDraft,
        shareWithCaregiver: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val allowedShare = shareWithCaregiver &&
                (profile?.consentCaregiverShare == true) &&
                draft.category == NoteCategory.PATIENT_NOTE
            val nowMs = System.currentTimeMillis()
            val note = VoiceNote(
                noteId = UUID.randomUUID().toString(),
                patientId = currentUserId,
                category = draft.category.name,
                createdAtMillis = nowMs,
                recordedAtLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date(nowMs)),
                speakerRole = draft.speakerRole.name,
                clinicianName = draft.clinicianName.trim(),
                originalLanguageCode = draft.detectedLanguage.code,
                originalLanguageLabel = draft.detectedLanguageLabel,
                originalTranscript = draft.originalTranscript,
                translatedLanguageCode = draft.targetTranslationLanguage.code,
                translatedTranscript = draft.translatedTranscript,
                summary = draft.summary.ifBlank { draft.patientObservation },
                patientObservation = draft.patientObservation,
                painOrDiscomfort = draft.painOrDiscomfort,
                careActivity = draft.careActivity,
                questionsOrConcerns = draft.questionsOrConcerns,
                mentionedSymptoms = draft.mentionedSymptoms,
                mentionedActivities = draft.mentionedActivities,
                mentionedMedication = draft.mentionedMedication,
                mentionedFollowUp = draft.mentionedFollowUp,
                mentionedPrecautions = draft.mentionedPrecautions,
                uncertainTerms = draft.uncertainTerms,
                additionalNotes = draft.additionalNotes,
                userConfirmed = true,
                // Medical safety: voice capture NEVER auto-verifies clinician sign-off
                clinicianVerified = false,
                recordingReference = draft.recordingReference,
                audioRetainedWithConsent = draft.audioRetainedWithConsent && draft.recordingReference.isNotBlank(),
                diarizedSegmentsJson = VoxSpeakerDiarization.toJson(draft.diarizedTurns),
                concerningFlag = draft.concerningFlag,
                sharedWithCaregiver = allowedShare,
                usedOfflineFallback = draft.usedOfflineFallback
            )
            val result = repository.saveVoiceNote(note)
            if (result.isSuccess) {
                _voiceNoteDraftState.value = null
                _bannerMessage.value = if (note.concerningFlag) {
                    "${note.categoryEnum().displayLabel} saved. Warning symptoms detected — review urgent guidance."
                } else {
                    "${note.categoryEnum().displayLabel} confirmed & saved."
                }
                onSaved()
            } else {
                offlineRetryQueue.enqueueVoiceNote(currentUserId, note)
                _pendingRetryCountState.value = offlineRetryQueue.pendingCount(currentUserId)
                _voiceNoteDraftState.value = null
                _bannerMessage.value = "Saved offline to retry queue — will sync automatically when online."
                onSaved()
            }
        }
    }

    fun updateSavedVoiceNote(note: VoiceNote) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val sanitized = note.sanitizedForSave(currentUserId).copy(
                sharedWithCaregiver = note.sharedWithCaregiver &&
                    (profile?.consentCaregiverShare == true) &&
                    note.categoryEnum() == NoteCategory.PATIENT_NOTE,
                concerningFlag = aiRepository.containsConcerningSymptoms(
                    "${note.originalTranscript} ${note.translatedTranscript} ${note.painOrDiscomfort} ${note.patientObservation} ${note.summary} ${note.mentionedSymptoms}"
                )
            )
            val result = repository.updateVoiceNote(sanitized)
            _bannerMessage.value = if (result.isSuccess) {
                "Note updated."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not update note."
            }
        }
    }

    fun deleteSavedVoiceNote(noteId: String) {
        viewModelScope.launch {
            val targetNote = (voiceNotesState.value as? UiState.Success)?.data
                ?.firstOrNull { it.id == noteId || it.noteId == noteId }
            val result = repository.deleteVoiceNote(noteId)
            if (result.isSuccess) {
                if (targetNote != null && targetNote.recordingReference.isNotBlank()) {
                    consentedAudioStorage.deleteConfinedAudio(targetNote.recordingReference)
                }
                _bannerMessage.value = "Note deleted."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not delete note."
            }
        }
    }

    fun startVoiceJournalDictation(onResult: (String) -> Unit) {
        voiceManager.clearError()
        val prefs = _preferencesState.value
        voiceManager.startListening(prefs.preferredSpokenLanguage, autoDetectHint = prefs.autoDetectVoiceLanguage) { spokenText ->
            onResult(spokenText)
        }
    }

    fun askVoiceAssistant(question: String, autoSpeakReply: Boolean = _preferencesState.value.voiceGuidanceEnabled) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) return

        val prefs = _preferencesState.value
        val detection = if (prefs.autoDetectVoiceLanguage) {
            VoxLanguageDetector.detect(cleanQuestion, prefs.preferredSpokenLanguage)
        } else {
            LanguageDetectionResult(primaryLanguage = prefs.preferredSpokenLanguage)
        }
        _detectedLanguageInfo.value = detection
        val responseLanguage = if (prefs.autoDetectVoiceLanguage && !detection.isUnsupportedScript) {
            detection.primaryLanguage
        } else {
            prefs.displayLanguage
        }
        val nowTime = SimpleDateFormat("hh:mm a", Locale.US).format(Date())

        viewModelScope.launch {
            _aiError.value = null
            _streamingReply.value = ""
            voiceManager.stopSpeaking()
            voiceManager.setProcessingState()

            val userMsg = VoiceMessage(
                role = VoiceRole.USER.name,
                text = cleanQuestion,
                languageCode = responseLanguage.code,
                escalationAlert = aiRepository.containsConcerningSymptoms(cleanQuestion),
                timestampLabel = nowTime
            )
            repository.saveVoiceMessage(userMsg)

            val profile = (profileState.value as? UiState.Success)?.data
            val requestPlan = serverConfirmedClinicalPlanState.value
            val clinicalEvidenceEligible = canUseCurrentClinicalEvidence(requestPlan)
            val meta = requestPlan.meta.takeIf { clinicalEvidenceEligible }
            val steps = requestPlan.steps.takeIf { clinicalEvidenceEligible }.orEmpty()
            val reminders = (remindersState.value as? UiState.Success)?.data.orEmpty()
            val journal = (journalEntriesState.value as? UiState.Success)?.data.orEmpty()
            val history = (voiceHistoryState.value as? UiState.Success)?.data.orEmpty()
            val medications = requestPlan.medications.takeIf { clinicalEvidenceEligible }.orEmpty()

            try {
                aiRepository.streamGroundedResponse(
                    userQuery = cleanQuestion,
                    language = responseLanguage,
                    profile = profile,
                    carePlanMeta = meta,
                    careSteps = steps,
                    reminders = reminders,
                    recentJournal = journal,
                    recentHistory = history,
                    medications = medications
                ).collect { chunk ->
                    when (chunk) {
                        is AiResponseChunk.Complete -> {
                            _streamingReply.value = ""
                            val releasePlan = serverConfirmedClinicalPlanState.value
                            val releaseEligible = canUseCurrentClinicalEvidence(releasePlan)
                            val releaseMeta = releasePlan.meta.takeIf { releaseEligible }
                            val releaseSteps = releasePlan.steps.takeIf { releaseEligible }.orEmpty()
                            val releaseMeds = releasePlan.medications.takeIf { releaseEligible }.orEmpty()
                            val evidenceStillCurrent = chunk.evidenceId.isNotBlank() &&
                                aiRepository.isResponseSupportedByCurrentEvidence(
                                    answer = chunk.text,
                                    evidenceId = chunk.evidenceId,
                                    patientUid = currentUserId,
                                    expectedPatientUid = currentUserId,
                                    planId = releaseMeta?.id.orEmpty(),
                                    planVersion = releaseMeta?.planVersion.orEmpty(),
                                    question = cleanQuestion,
                                    language = responseLanguage,
                                    meta = releaseMeta,
                                    careSteps = releaseSteps,
                                    medications = releaseMeds
                                )
                            val releasedText = if (chunk.evidenceId.isBlank() || evidenceStillCurrent) {
                                chunk.text
                            } else {
                                VoxStringsProvider.get(responseLanguage).missingPlanInfoFallback
                            }
                            if (chunk.escalationAlert) {
                                _activeEscalation.value = true
                            }
                            val assistantMsg = VoiceMessage(
                                role = VoiceRole.ASSISTANT.name,
                                text = releasedText,
                                languageCode = responseLanguage.code,
                                escalationAlert = chunk.escalationAlert,
                                clinicalEvidenceId = chunk.evidenceId.takeIf { evidenceStillCurrent }.orEmpty(),
                                clinicalPlanId = releaseMeta?.id.orEmpty().takeIf { evidenceStillCurrent }.orEmpty(),
                                clinicalPlanVersion = releaseMeta?.planVersion.orEmpty().takeIf { evidenceStillCurrent }.orEmpty(),
                                clinicalPatientUid = currentUserId.takeIf { evidenceStillCurrent }.orEmpty(),
                                timestampLabel = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                            )
                            repository.saveVoiceMessage(assistantMsg)

                            if (autoSpeakReply) {
                                val outputLang = if (prefs.autoDetectVoiceLanguage) responseLanguage else prefs.voiceOutputLanguage
                                voiceManager.speak(releasedText, outputLang, speed = prefs.voiceSpeed)
                            } else {
                                voiceManager.setIdleState()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice assistant request failed")
                _streamingReply.value = ""
                voiceManager.setIdleState()
                _aiError.value = aiRepository.mapAiErrorToFriendlyMessage(e)
            }
        }
    }

    fun repeatLastAssistantMessage() {
        val messages = (voiceHistoryState.value as? UiState.Success)?.data.orEmpty()
        val lastAssistant = messages.lastOrNull {
            it.roleEnum() == VoiceRole.ASSISTANT && isMessageCurrentlySpeakable(it)
        } ?: return
        val lang = VoxLanguage.fromCode(lastAssistant.languageCode)
        voiceManager.speak(lastAssistant.text, lang, speed = _preferencesState.value.voiceSpeed)
    }

    fun clearVoiceConversation() {
        viewModelScope.launch {
            _activeEscalation.value = false
            _streamingReply.value = ""
            _aiError.value = null
            repository.clearVoiceHistory()
        }
    }

    fun dismissEscalationBanner() {
        _activeEscalation.value = false
    }

    fun addJournalEntry(
        title: String,
        activityType: String,
        notes: String,
        symptoms: String,
        pickedPhotoUri: Uri?,
        shareWithCaregiver: Boolean
    ) {
        viewModelScope.launch {
            val persistedPath = if (pickedPhotoUri != null) {
                copyPickedPhotoToAppStorage(pickedPhotoUri)
            } else {
                ""
            }
            val concerning = aiRepository.containsConcerningSymptoms("$notes $symptoms")
            if (concerning) {
                _activeEscalation.value = true
            }
            val entry = JournalEntry(
                id = UUID.randomUUID().toString(),
                title = title.ifBlank { activityType },
                notes = notes,
                symptoms = symptoms,
                concerningFlag = concerning,
                activityType = activityType,
                photoUri = persistedPath,
                sharedWithCaregiver = shareWithCaregiver,
                recordedAtLabel = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date())
            )
            val result = repository.addJournalEntry(entry)
            if (result.isSuccess) {
                _bannerMessage.value = if (concerning) {
                    "Entry saved. Please review urgent symptom guidance or contact your clinician."
                } else {
                    "Care journal entry saved."
                }
            } else {
                offlineRetryQueue.enqueueJournalEntry(currentUserId, entry)
                _pendingRetryCountState.value = offlineRetryQueue.pendingCount(currentUserId)
                _bannerMessage.value = "Care journal entry queued offline — will sync automatically when connected."
            }
        }
    }

    fun updateJournalEntry(
        entry: JournalEntry,
        title: String,
        activityType: String,
        notes: String,
        symptoms: String,
        shareWithCaregiver: Boolean
    ) {
        viewModelScope.launch {
            val concerning = aiRepository.containsConcerningSymptoms("$notes $symptoms")
            if (concerning) {
                _activeEscalation.value = true
            }
            val result = repository.updateJournalEntry(
                entryId = entry.id,
                title = title.ifBlank { activityType },
                activityType = activityType,
                notes = notes,
                symptoms = symptoms,
                concerningFlag = concerning,
                sharedWithCaregiver = shareWithCaregiver
            )
            _bannerMessage.value = if (result.isSuccess) {
                "Journal entry updated."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not update journal entry."
            }
        }
    }

    private suspend fun copyPickedPhotoToAppStorage(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val dir = File(appContext.filesDir, "journal_photos").apply { mkdirs() }
            val destFile = File(dir, "journal_${UUID.randomUUID()}.jpg")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Failed copying photo to app storage; using source URI")
            uri.toString()
        }
    }

    fun toggleJournalCaregiverShare(entry: JournalEntry) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            if (profile?.consentCaregiverShare != true && !entry.sharedWithCaregiver) {
                _bannerMessage.value = "Enable caregiver sharing consent in Settings before sharing entries."
                return@launch
            }
            repository.updateJournalShare(entry.id, !entry.sharedWithCaregiver)
        }
    }

    fun deleteJournalEntry(entry: JournalEntry) {
        viewModelScope.launch {
            val result = repository.deleteJournalEntry(entry.id)
            if (result.isSuccess) {
                deleteLocalJournalPhotoIfConfined(entry.photoUri)
                _bannerMessage.value = "Journal entry deleted."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not delete entry."
            }
        }
    }

    private suspend fun deleteLocalJournalPhotoIfConfined(photoUriString: String) = withContext(Dispatchers.IO) {
        if (photoUriString.isBlank()) return@withContext
        try {
            val parsed = Uri.parse(photoUriString)
            if (parsed.scheme != "file") return@withContext
            val path = parsed.path ?: return@withContext
            val photoDir = File(appContext.filesDir, "journal_photos").canonicalFile
            val targetFile = File(path).canonicalFile
            if (targetFile.path.startsWith(photoDir.path + File.separator) && targetFile.exists()) {
                targetFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clean up local journal photo")
        }
    }

    fun addReminder(
        title: String,
        description: String,
        type: ReminderType,
        hourOfDay: Int,
        minute: Int,
        dateLabel: String,
        prescriptionSource: String,
        medicationId: String = "",
        scheduledDateIso: String = "",
        timingSlot: String = ""
    ) {
        viewModelScope.launch {
            var resolvedTitle = title
            var resolvedDescription = description
            var resolvedRxSource = ""
            var resolvedMedId = ""

            if (type == ReminderType.MEDICATION_RX) {
                val meds = (medicationsState.value as? UiState.Success)?.data.orEmpty()
                val verifiedMed = meds.firstOrNull {
                    (medicationId.isNotBlank() && it.id == medicationId) ||
                        (medicationId.isBlank() && prescriptionSource.isNotBlank() && it.prescribingClinician.isNotBlank() && it.medicationName.equals(title.trim(), ignoreCase = true))
                }
                if (verifiedMed == null || !verifiedMed.isSafeForScheduledReminder()) {
                    _bannerMessage.value = "Medication reminders can only be scheduled for active clinician-verified prescriptions."
                    return@launch
                }
                resolvedTitle = verifiedMed.medicationName
                resolvedMedId = verifiedMed.id
                resolvedRxSource = "${verifiedMed.prescribingClinician} · ${verifiedMed.clinicianApprovedDosage} (${verifiedMed.clinicianApprovedFrequency})"
                if (resolvedDescription.isBlank()) {
                    resolvedDescription = "${verifiedMed.clinicianApprovedDosage} · ${verifiedMed.clinicianApprovedFrequency}"
                }
            }

            val reminder = CareReminder(
                title = resolvedTitle,
                description = resolvedDescription,
                reminderType = type.name,
                hourOfDay = hourOfDay,
                minute = minute,
                dateLabel = dateLabel,
                scheduledDateIso = scheduledDateIso,
                timingSlot = timingSlot,
                medicationId = resolvedMedId,
                enabled = true,
                completed = false,
                completedAtLabel = "",
                missedAcknowledged = false,
                prescriptionSource = resolvedRxSource,
                calendarSyncReady = true,
                calendarSyncStatus = "LOCAL_SCHEDULED"
            )
            val result = repository.addReminder(reminder)
            if (result.isSuccess) {
                val createdId = result.getOrThrow()
                val prefs = _preferencesState.value
                reminderScheduler.scheduleReminder(
                    reminder = reminder.copy(id = createdId),
                    hideLockscreenDetails = hideLockscreenDetailsEnabled(),
                    soundEnabled = prefs.reminderSoundEnabled,
                    vibrationEnabled = prefs.reminderVibrationEnabled
                )
                _bannerMessage.value = "Reminder scheduled for ${reminder.formattedTime()}."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save reminder."
            }
        }
    }

    fun acknowledgeMissedReminder(reminder: CareReminder) {
        viewModelScope.launch {
            val result = repository.updateReminder(
                reminderId = reminder.id,
                title = reminder.title,
                description = reminder.description,
                hourOfDay = reminder.hourOfDay,
                minute = reminder.minute,
                dateLabel = reminder.dateLabel,
                enabled = reminder.enabled,
                completed = reminder.completed,
                completedAtLabel = reminder.completedAtLabel,
                missedAcknowledged = true
            )
            if (result.isSuccess) {
                _bannerMessage.value = "Missed reminder acknowledged."
            }
        }
    }

    fun toggleReminderEnabled(reminder: CareReminder) {
        viewModelScope.launch {
            val nextEnabled = !reminder.enabled
            val result = repository.updateReminder(
                reminderId = reminder.id,
                title = reminder.title,
                description = reminder.description,
                hourOfDay = reminder.hourOfDay,
                minute = reminder.minute,
                dateLabel = reminder.dateLabel,
                enabled = nextEnabled,
                completed = if (nextEnabled) false else reminder.completed,
                completedAtLabel = if (nextEnabled) "" else reminder.completedAtLabel
            )
            if (result.isSuccess) {
                if (nextEnabled) {
                    val prefs = _preferencesState.value
                    reminderScheduler.scheduleReminder(
                        reminder = reminder.copy(enabled = true, completed = false),
                        hideLockscreenDetails = hideLockscreenDetailsEnabled(),
                        soundEnabled = prefs.reminderSoundEnabled,
                        vibrationEnabled = prefs.reminderVibrationEnabled
                    )
                } else {
                    reminderScheduler.cancelReminder(reminder.id)
                }
            }
        }
    }

    fun toggleReminderCompleted(reminder: CareReminder) {
        viewModelScope.launch {
            val nextCompleted = !reminder.completed
            val completedLabel = if (nextCompleted) {
                "Done · ${SimpleDateFormat("MMM d, hh:mm a", Locale.US).format(Date())}"
            } else {
                ""
            }
            val nextEnabled = !nextCompleted
            val result = repository.updateReminder(
                reminderId = reminder.id,
                title = reminder.title,
                description = reminder.description,
                hourOfDay = reminder.hourOfDay,
                minute = reminder.minute,
                dateLabel = reminder.dateLabel,
                enabled = nextEnabled,
                completed = nextCompleted,
                completedAtLabel = completedLabel
            )
            if (result.isSuccess) {
                if (nextEnabled) {
                    val prefs = _preferencesState.value
                    reminderScheduler.scheduleReminder(
                        reminder = reminder.copy(enabled = true, completed = false),
                        hideLockscreenDetails = hideLockscreenDetailsEnabled(),
                        soundEnabled = prefs.reminderSoundEnabled,
                        vibrationEnabled = prefs.reminderVibrationEnabled
                    )
                } else {
                    reminderScheduler.cancelReminder(reminder.id)
                }
            }
        }
    }

    fun updateReminderDetails(
        reminder: CareReminder,
        title: String,
        description: String,
        hourOfDay: Int,
        minute: Int,
        dateLabel: String
    ) {
        viewModelScope.launch {
            val result = repository.updateReminder(
                reminderId = reminder.id,
                title = title,
                description = description,
                hourOfDay = hourOfDay,
                minute = minute,
                dateLabel = dateLabel,
                enabled = reminder.enabled,
                completed = reminder.completed,
                completedAtLabel = reminder.completedAtLabel
            )
            if (result.isSuccess && reminder.enabled) {
                val prefs = _preferencesState.value
                reminderScheduler.scheduleReminder(
                    reminder = reminder.copy(
                        title = title,
                        description = description,
                        hourOfDay = hourOfDay,
                        minute = minute,
                        dateLabel = dateLabel
                    ),
                    hideLockscreenDetails = hideLockscreenDetailsEnabled(),
                    soundEnabled = prefs.reminderSoundEnabled,
                    vibrationEnabled = prefs.reminderVibrationEnabled
                )
                _bannerMessage.value = "Reminder updated."
            }
        }
    }

    fun deleteReminder(reminder: CareReminder) {
        viewModelScope.launch {
            reminderScheduler.cancelReminder(reminder.id)
            repository.deleteReminder(reminder.id)
        }
    }

    fun sendTestReminderNotification() {
        val prefs = _preferencesState.value
        val sent = reminderScheduler.sendTestNotificationNow(
            title = "VoxCare Care Reminder",
            body = "Sample notification: Evening sterile dressing check is scheduled at 06:00 PM.",
            hideLockscreenDetails = hideLockscreenDetailsEnabled(),
            soundEnabled = prefs.reminderSoundEnabled,
            vibrationEnabled = prefs.reminderVibrationEnabled
        )
        _bannerMessage.value = if (sent) {
            "Test notification sent to your notification shade."
        } else {
            "Please grant Notification permission first so VoxCare can alert you."
        }
    }

    fun createSharedCarePlanToken(expiresInHours: Long = 72L) {
        viewModelScope.launch {
            val meta = (carePlanMetaState.value as? UiState.Success)?.data
                ?: _offlineSnapshotState.value?.meta
                ?: run {
                    _bannerMessage.value = "Load a care plan before generating a share token."
                    return@launch
                }
            val steps = (careStepsState.value as? UiState.Success)?.data
                ?: _offlineSnapshotState.value?.steps.orEmpty()
            val result = repository.createSharedCarePlanToken(meta, steps, expiresInHours)
            if (result.isSuccess) {
                val token = result.getOrThrow()
                _latestGeneratedShareToken.value = token
                _bannerMessage.value = "Expiring opaque share token generated ($expiresInHours hrs)."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to generate share token."
            }
        }
    }

    fun lookupSharedCarePlan(rawTokenInput: String) {
        viewModelScope.launch {
            _shareLookupError.value = null
            val result = repository.fetchSharedCarePlanByToken(rawTokenInput)
            if (result.isSuccess) {
                _lookedUpSharedPlan.value = result.getOrThrow()
            } else {
                _lookedUpSharedPlan.value = null
                _shareLookupError.value = result.exceptionOrNull()?.localizedMessage ?: "Share token invalid or expired."
            }
        }
    }

    fun clearLookedUpSharedPlan() {
        _lookedUpSharedPlan.value = null
        _shareLookupError.value = null
    }

    fun adoptLookedUpSharedPlan(onAdopted: () -> Unit = {}) {
        val tokenData = _lookedUpSharedPlan.value ?: return
        viewModelScope.launch {
            val result = repository.adoptSharedCarePlan(tokenData)
            if (result.isSuccess) {
                _lookedUpSharedPlan.value = null
                _bannerMessage.value = "Care plan '${tokenData.planTitle}' adopted after verification."
                onAdopted()
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not adopt shared care plan."
            }
        }
    }

    fun revokeSharedCarePlan(token: String) {
        viewModelScope.launch {
            val result = repository.revokeSharedCarePlanToken(token)
            if (_latestGeneratedShareToken.value == token) {
                _latestGeneratedShareToken.value = null
            }
            _bannerMessage.value = if (result.isSuccess) {
                "Share token revoked."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not revoke share token."
            }
        }
    }

    fun createCaregiverLink(
        caregiverName: String,
        caregiverPhone: String,
        caregiverRelation: String,
        allowViewCarePlan: Boolean,
        allowViewConsentedJournal: Boolean
    ) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val meta = (carePlanMetaState.value as? UiState.Success)?.data ?: _offlineSnapshotState.value?.meta
            val steps = (careStepsState.value as? UiState.Success)?.data ?: _offlineSnapshotState.value?.steps.orEmpty()
            val reminders = (remindersState.value as? UiState.Success)?.data.orEmpty()
            val journal = (journalEntriesState.value as? UiState.Success)?.data.orEmpty()
            val voiceNotes = (voiceNotesState.value as? UiState.Success)?.data.orEmpty()

            val result = repository.createCaregiverLink(
                patientDisplayName = profile?.patientName?.ifBlank { "Patient" } ?: "Patient",
                caregiverName = caregiverName,
                caregiverPhone = caregiverPhone,
                caregiverRelation = caregiverRelation,
                allowViewCarePlan = allowViewCarePlan,
                allowViewConsentedJournal = allowViewConsentedJournal,
                carePlanMeta = meta,
                careSteps = steps,
                reminders = reminders,
                journalEntries = journal,
                voiceNotes = voiceNotes
            )
            _bannerMessage.value = if (result.isSuccess) {
                "Caregiver access code created for ${caregiverName.ifBlank { "Caregiver" }}."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to create caregiver access code."
            }
        }
    }

    fun revokeCaregiverLink(linkId: String) {
        viewModelScope.launch {
            val result = repository.revokeCaregiverLink(linkId)
            _bannerMessage.value = if (result.isSuccess) {
                "Caregiver access revoked immediately."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not revoke caregiver link."
            }
        }
    }

    fun lookupCaregiverLink(code: String) {
        viewModelScope.launch {
            _caregiverLookupError.value = null
            val result = repository.fetchCaregiverLinkByCode(code)
            if (result.isSuccess) {
                val link = result.getOrThrow()
                _lookedUpCaregiverLink.value = link
                repository.logAccessEvent(
                    actorLabel = "Caregiver (${link.caregiverName.ifBlank { "Viewer" }})",
                    action = "CAREGIVER_PREVIEW_OPENED",
                    details = "Opened consented caregiver view via access code"
                )
            } else {
                _lookedUpCaregiverLink.value = null
                _caregiverLookupError.value = result.exceptionOrNull()?.localizedMessage ?: "Invalid or revoked caregiver code."
            }
        }
    }

    fun clearLookedUpCaregiverLink() {
        _lookedUpCaregiverLink.value = null
        _caregiverLookupError.value = null
    }

    // --- Phase 3, 4 & 6: Clinician Workflow, Medications, and Offline Queue ---

    fun selectLinkedPatient(patientUid: String) {
        _selectedLinkedPatientId.value = patientUid
    }

    fun saveClinicianProfile(
        fullName: String,
        credentials: String,
        specialty: String,
        clinicName: String,
        licenseNumber: String,
        phone: String
    ) {
        viewModelScope.launch {
            val result = repository.saveClinicianProfile(
                ClinicianProfile(
                    uid = currentUserId,
                    fullName = fullName,
                    credentials = credentials,
                    specialty = specialty,
                    clinicName = clinicName,
                    licenseNumber = licenseNumber,
                    phone = phone,
                    verifiedClinician = true
                )
            )
            _bannerMessage.value = if (result.isSuccess) {
                "Clinician profile registered & active."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Unable to save clinician profile."
            }
        }
    }

    fun createClinicianInvite(
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean,
        expiresInHours: Long = 168L
    ) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val displayName = profile?.patientName?.ifBlank { authDisplayName } ?: authDisplayName.ifBlank { "Patient" }
            val result = repository.createClinicianInvite(
                patientDisplayName = displayName,
                allowViewNotes = allowViewNotes,
                allowViewObservations = allowViewObservations,
                allowManageCarePlan = allowManageCarePlan,
                allowPrescribeMeds = allowPrescribeMeds,
                expiresInHours = expiresInHours
            )
            if (result.isSuccess) {
                _latestGeneratedClinicianInvite.value = result.getOrThrow()
                _bannerMessage.value = "Clinician consent invite code generated."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not create clinician invite."
            }
        }
    }

    fun revokeClinicianInvite(inviteCode: String) {
        viewModelScope.launch {
            val result = repository.revokeClinicianInvite(inviteCode)
            if (_latestGeneratedClinicianInvite.value == inviteCode) {
                _latestGeneratedClinicianInvite.value = null
            }
            _bannerMessage.value = if (result.isSuccess) {
                "Clinician invite revoked."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Unable to revoke invite."
            }
        }
    }

    fun acceptClinicianInvite(inviteCode: String) {
        val clinicianProfile = (clinicianProfileState.value as? UiState.Success)?.data
        if (clinicianProfile == null) {
            _bannerMessage.value = "Register your Clinician Profile first before linking a patient."
            return
        }
        viewModelScope.launch {
            val result = repository.acceptClinicianInvite(inviteCode, clinicianProfile)
            if (result.isSuccess) {
                val link = result.getOrThrow()
                _selectedLinkedPatientId.value = link.patientUid
                _bannerMessage.value = "Linked with patient ${link.patientDisplayName}."
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not accept clinician invite."
            }
        }
    }

    fun revokeClinicianLink(linkId: String) {
        viewModelScope.launch {
            val result = repository.revokeClinicianLink(linkId)
            _bannerMessage.value = if (result.isSuccess) {
                "Clinician access revoked immediately."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to revoke clinician access."
            }
        }
    }

    fun updateClinicianLinkScopes(
        linkId: String,
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.updateClinicianLinkScopes(
                linkId = linkId,
                allowViewNotes = allowViewNotes,
                allowViewObservations = allowViewObservations,
                allowManageCarePlan = allowManageCarePlan,
                allowPrescribeMeds = allowPrescribeMeds
            )
            _bannerMessage.value = if (result.isSuccess) {
                "Clinician permissions updated."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update permissions."
            }
        }
    }

    fun verifyLinkedPatientDoctorAdviceNote(noteId: String) {
        val link = selectedLinkedPatient.value ?: return
        val clinicianProfile = (clinicianProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.verifyDoctorAdviceNote(link.patientUid, noteId, clinicianProfile)
            _bannerMessage.value = if (result.isSuccess) {
                "Doctor's Advice note marked Clinician Verified."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not verify spoken advice note."
            }
        }
    }

    fun saveClinicianApprovedPlanForLinkedPatient(
        planTitle: String,
        planVersion: String,
        aboutPlan: String,
        warningSigns: String,
        nextAppointmentTitle: String,
        nextAppointmentDateTime: String,
        expiresAtMillis: Long?,
        planStatus: PlanStatus,
        steps: List<CareStep>,
        summaryNote: String = "Clinician Portal approval"
    ) {
        val link = selectedLinkedPatient.value ?: return
        val clinicianProfile = (clinicianProfileState.value as? UiState.Success)?.data ?: return
        if (planStatus == PlanStatus.APPROVED &&
            (expiresAtMillis == null || expiresAtMillis <= System.currentTimeMillis())
        ) {
            _bannerMessage.value = "Select a future expiry date before approving this plan."
            return
        }
        viewModelScope.launch {
            val meta = CarePlanMeta(
                id = "current",
                planTitle = planTitle,
                planVersion = planVersion,
                clinicianName = clinicianProfile.fullName,
                clinicName = clinicianProfile.clinicName,
                sourceLabel = "Verified Clinician Portal · ${clinicianProfile.licenseNumber}",
                aboutPlan = aboutPlan,
                warningSigns = warningSigns,
                planStatus = planStatus.name,
                expiresAt = expiresAtMillis?.let { Timestamp(Date(it)) },
                nextAppointmentTitle = nextAppointmentTitle,
                nextAppointmentDateTime = nextAppointmentDateTime,
                sampleData = false
            )
            val result = repository.saveClinicianApprovedPlanForPatient(
                patientUid = link.patientUid,
                meta = meta,
                steps = steps,
                clinicianProfile = clinicianProfile,
                summaryNote = summaryNote
            )
            _bannerMessage.value = if (result.isSuccess) {
                "Published clinician-verified ${meta.planVersion} (${planStatus.label}) for ${link.patientDisplayName}."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to publish clinician care plan."
            }
        }
    }

    fun prescribeMedicationForLinkedPatient(
        medication: MedicationInstruction
    ) {
        val link = selectedLinkedPatient.value ?: return
        val clinicianProfile = (clinicianProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.saveMedicationInstructionForPatient(
                patientUid = link.patientUid,
                medication = medication,
                clinicianProfile = clinicianProfile
            )
            _bannerMessage.value = if (result.isSuccess) {
                if (medication.revoked) {
                    "Medication '${medication.medicationName}' revoked."
                } else {
                    "Prescribed & verified '${medication.medicationName}'."
                }
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to save prescription."
            }
        }
    }

    fun saveUnverifiedMedicationMention(
        medicationName: String,
        sourceNoteRef: String,
        notes: String = ""
    ) {
        viewModelScope.launch {
            val result = repository.saveUnverifiedMedicationMention(medicationName, sourceNoteRef, notes)
            _bannerMessage.value = if (result.isSuccess) {
                "Saved unverified medication mention — requires clinician verification before reminders."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not save medication mention."
            }
        }
    }

    fun confirmMedicationUnderstood(medicationId: String, understood: Boolean) {
        viewModelScope.launch {
            val result = repository.confirmMedicationUnderstood(medicationId, understood)
            _bannerMessage.value = if (result.isSuccess) {
                if (understood) "Medication instructions marked understood." else "Medication confirmation cleared."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not update confirmation."
            }
        }
    }

    fun deleteUnverifiedMedicationMention(medicationId: String) {
        viewModelScope.launch {
            val result = repository.deleteUnverifiedMedicationMention(medicationId)
            _bannerMessage.value = if (result.isSuccess) {
                "Unverified medication mention removed."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Cannot delete clinician-verified prescription."
            }
        }
    }

    fun flushOfflineRetryQueue() {
        if (!isFlushingOfflineQueue.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val pendingNotes = offlineRetryQueue.loadPendingVoiceNotes(currentUserId)
                val pendingJournal = offlineRetryQueue.loadPendingJournalEntries(currentUserId)
                if (pendingNotes.isEmpty() && pendingJournal.isEmpty()) {
                    _pendingRetryCountState.value = 0
                    return@launch
                }
                var synced = 0
                pendingNotes.forEach { item ->
                    val res = repository.saveVoiceNote(item.note)
                    if (res.isSuccess) {
                        offlineRetryQueue.removeVoiceNote(currentUserId, item.queueId)
                        synced++
                    } else {
                        offlineRetryQueue.incrementVoiceNoteRetry(currentUserId, item.queueId)
                    }
                }
                pendingJournal.forEach { item ->
                    val res = repository.addJournalEntry(item.entry)
                    if (res.isSuccess) {
                        offlineRetryQueue.removeJournalEntry(currentUserId, item.queueId)
                        synced++
                    } else {
                        offlineRetryQueue.incrementJournalRetry(currentUserId, item.queueId)
                    }
                }
                _pendingRetryCountState.value = offlineRetryQueue.pendingCount(currentUserId)
                if (synced > 0) {
                    _bannerMessage.value = "Synced $synced pending offline record(s)."
                }
            } finally {
                isFlushingOfflineQueue.set(false)
            }
        }
    }

    fun deleteAllRecoveryData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val reminders = (remindersState.value as? UiState.Success)?.data.orEmpty()
            reminders.forEach { reminderScheduler.cancelReminder(it.id) }
            val journal = (journalEntriesState.value as? UiState.Success)?.data.orEmpty()
            journal.forEach { deleteLocalJournalPhotoIfConfined(it.photoUri) }
            consentedAudioStorage.deleteAllConsentedAudio()
            offlineCache.clearSnapshot(currentUserId)
            offlineRetryQueue.clearAll(currentUserId)
            _pendingRetryCountState.value = 0
            preferencesStore.clear()
            _preferencesState.value = VoxAppPreferences()
            _offlineSnapshotState.value = null
            val result = repository.deleteAllUserData()
            if (result.isSuccess) {
                _bannerMessage.value = "All recovery records deleted from your account."
                onComplete()
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not delete all recovery records."
            }
        }
    }

    fun selectNearbyCategory(category: NearbyCareCategory) {
        val mappedFilter = when (category) {
            NearbyCareCategory.HOSPITALS -> CareFacilityFilter.HOSPITALS
            NearbyCareCategory.CLINICS -> CareFacilityFilter.CLINICS
            NearbyCareCategory.PHARMACIES -> CareFacilityFilter.PHARMACIES
        }
        _nearbyCareState.value = _nearbyCareState.value.copy(
            selectedCategory = category,
            selectedFilter = mappedFilter,
            errorMessage = null
        )
    }

    fun updateNearbyLocality(locality: String) {
        _nearbyCareState.value = _nearbyCareState.value.copy(
            locationMode = NearbyLocationMode.MANUAL_LOCALITY,
            manualLocality = locality,
            errorMessage = null,
            statusMessage = if (locality.trim().isNotEmpty()) {
                "Ready to search ${ _nearbyCareState.value.selectedCategory.title.lowercase(Locale.US) } near \"${locality.trim()}\" in external maps."
            } else {
                null
            }
        )
    }

    fun requestCurrentLocationForNearbyCare() {
        viewModelScope.launch {
            _nearbyCareState.value = _nearbyCareState.value.copy(
                isLoading = true,
                locationMode = NearbyLocationMode.CURRENT_LOCATION,
                errorMessage = null,
                statusMessage = "Getting your approximate location for a one-time Nearby Care search…"
            )
            val location = nearbyCareService.fetchCurrentLocation()
            val lat = location?.latitude
            val lon = location?.longitude

            if (lat == null || lon == null) {
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    isLoading = false,
                    userLatitude = null,
                    userLongitude = null,
                    statusMessage = null,
                    errorMessage = "Device location is unavailable right now. Enter a city, area, or locality below, or open \"near me\" directly in Maps."
                )
                return@launch
            }

            if (nearbyCareBackend.isIntegratedMapEnabled) {
                val request = buildNearbySearchRequest(_nearbyCareState.value.selectedCategory, lat, lon)
                val result = nearbyCareBackend.loadIntegratedFacilities(request)
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    isLoading = false,
                    userLatitude = lat,
                    userLongitude = lon,
                    facilities = result.getOrDefault(emptyList()),
                    statusMessage = "Current location ready (${String.format(Locale.US, "%.4f, %.4f", lat, lon)}).",
                    errorMessage = result.exceptionOrNull()?.localizedMessage
                )
            } else {
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    isLoading = false,
                    userLatitude = lat,
                    userLongitude = lon,
                    facilities = emptyList(),
                    statusMessage = "Current location ready (${String.format(Locale.US, "%.4f, %.4f", lat, lon)}) for external maps redirection.",
                    errorMessage = null
                )
            }
        }
    }

    fun buildNearbySearchRequest(
        category: NearbyCareCategory = _nearbyCareState.value.selectedCategory,
        overrideLat: Double? = _nearbyCareState.value.userLatitude,
        overrideLon: Double? = _nearbyCareState.value.userLongitude
    ): NearbySearchRequest {
        val current = _nearbyCareState.value
        return NearbySearchRequest(
            category = category,
            locationMode = current.locationMode,
            manualLocality = current.manualLocality,
            latitude = overrideLat,
            longitude = overrideLon
        )
    }

    fun openNearbyCareInExternalMaps(
        context: Context,
        category: NearbyCareCategory = _nearbyCareState.value.selectedCategory
    ): ExternalMapLaunchResult {
        selectNearbyCategory(category)
        val request = buildNearbySearchRequest(category)
        val result = nearbyCareBackend.redirectToExternalMaps(context, request)
        when (result) {
            is ExternalMapLaunchResult.OpenedGoogleMaps -> {
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    lastLaunchUrl = result.url,
                    statusMessage = "Opening Google Maps for \"${result.queryLabel}\".",
                    errorMessage = null
                )
            }
            is ExternalMapLaunchResult.OpenedExternalFallback -> {
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    lastLaunchUrl = result.url,
                    statusMessage = "Opening external maps or browser for \"${result.queryLabel}\".",
                    errorMessage = null
                )
            }
            is ExternalMapLaunchResult.LaunchFailed -> {
                _nearbyCareState.value = _nearbyCareState.value.copy(
                    lastLaunchUrl = result.url,
                    statusMessage = null,
                    errorMessage = result.reason
                )
            }
        }
        return result
    }

    fun grantLocationConsentAndSearch(filter: CareFacilityFilter = _nearbyCareState.value.selectedFilter) {
        val category = when (filter) {
            CareFacilityFilter.CLINICS -> NearbyCareCategory.CLINICS
            CareFacilityFilter.PHARMACIES -> NearbyCareCategory.PHARMACIES
            else -> NearbyCareCategory.HOSPITALS
        }
        selectNearbyCategory(category)
        requestCurrentLocationForNearbyCare()
    }

    fun loadNearbyFacilities(filter: CareFacilityFilter = _nearbyCareState.value.selectedFilter) {
        grantLocationConsentAndSearch(filter)
    }

    fun clearBannerMessage() {
        _bannerMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }

    private fun makeVoiceHistorySafeForDisplay(
        messages: List<VoiceMessage>,
        meta: CarePlanMeta?,
        steps: List<CareStep>,
        medications: List<MedicationInstruction>,
        patientUid: String,
        networkAvailable: Boolean
    ): List<VoiceMessage> {
        val safeReplies = safeNonClinicalVoiceReplies()
        return VoiceHistorySafetyPolicy.project(messages, patientUid, networkAvailable, safeReplies) { message, question ->
            val revalidated = if (message.clinicalEvidenceId.isBlank()) {
                aiRepository.isLegacyResponseSupportedByCurrentEvidence(
                    answer = message.text,
                    question = question,
                    language = VoxLanguage.fromCode(message.languageCode),
                    meta = meta,
                    careSteps = steps,
                    medications = medications
                )
            } else aiRepository.isResponseSupportedByCurrentEvidence(
                    answer = message.text,
                    evidenceId = message.clinicalEvidenceId,
                    patientUid = message.clinicalPatientUid,
                    expectedPatientUid = patientUid,
                    planId = message.clinicalPlanId,
                    planVersion = message.clinicalPlanVersion,
                    question = question,
                    language = VoxLanguage.fromCode(message.languageCode),
                    meta = meta,
                    careSteps = steps,
                    medications = medications
                )
            revalidated
        }
    }

    private fun safeNonClinicalVoiceReplies(): Set<String> = VoxLanguage.entries.flatMap { language ->
        val strings = VoxStringsProvider.get(language)
        listOf(strings.missingPlanInfoFallback, "${strings.escalationBannerTitle}. ${strings.escalationBannerBody}")
    }.toSet()

    private fun isMessageCurrentlySpeakable(message: VoiceMessage): Boolean {
        val messages = (voiceHistoryState.value as? UiState.Success)?.data.orEmpty()
        if (message.historyOwnerUid != currentUserId || message.roleEnum() != VoiceRole.ASSISTANT) return false
        val index = messages.indexOfLast { it == message }
        if (index < 0) return false
        val isSafeNonClinicalReply = message.text.trim() in safeNonClinicalVoiceReplies()
        val clinicalEvidenceCurrentlyEligible = !isSafeNonClinicalReply && canUseCurrentClinicalEvidence()
        if (!VoiceHistorySafetyPolicy.maySpeak(isSafeNonClinicalReply, clinicalEvidenceCurrentlyEligible)) return false
        if (isSafeNonClinicalReply) return true
        val question = messages.take(index).lastOrNull { it.roleEnum() == VoiceRole.USER }?.text.orEmpty()
        val meta = (carePlanMetaState.value as? UiState.Success)?.data ?: return false
        val steps = (careStepsState.value as? UiState.Success)?.data ?: return false
        val medications = (medicationsState.value as? UiState.Success)?.data.orEmpty()
        return if (message.clinicalEvidenceId.isBlank()) {
            aiRepository.isLegacyResponseSupportedByCurrentEvidence(
                message.text, question, VoxLanguage.fromCode(message.languageCode), meta, steps, medications
            )
        } else {
            aiRepository.isResponseSupportedByCurrentEvidence(
                answer = message.text,
                evidenceId = message.clinicalEvidenceId,
                patientUid = message.clinicalPatientUid,
                expectedPatientUid = currentUserId,
                planId = message.clinicalPlanId,
                planVersion = message.clinicalPlanVersion,
                question = question,
                language = VoxLanguage.fromCode(message.languageCode),
                meta = meta,
                careSteps = steps,
                medications = medications
            )
        }
    }

    private fun isValidatedNetworkAvailable(): Boolean {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(active)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun canUseCurrentClinicalEvidence(
        plan: ServerConfirmedClinicalPlan = serverConfirmedClinicalPlanState.value
    ): Boolean =
        ClinicalQnaEligibility.canUse(
            hasValidatedInternet = isValidatedNetworkAvailable(),
            isUsingOfflineCache = _isUsingOfflineCache.value,
            serverPlan = plan,
            aiRepository = aiRepository
        )

    data class StepSpeechDecision(
        val allowed: Boolean,
        val textToSpeak: String,
        val blockedBanner: String? = null
    )

    companion object {
        fun resolveStepSpeechPayload(
            step: CareStep,
            meta: CarePlanMeta?,
            language: VoxLanguage
        ): StepSpeechDecision {
            val body = "${step.title}. ${step.localizedInstruction(language)}"
            val status = meta?.statusEnum()
            if (status == PlanStatus.REVOKED) {
                val clinician = meta.clinicianName.ifBlank { "your clinic" }
                return StepSpeechDecision(
                    allowed = false,
                    textToSpeak = "",
                    blockedBanner = "This care plan was revoked by $clinician. Voice playback of revoked instructions is disabled."
                )
            }
            if (status == PlanStatus.EXPIRED || status == PlanStatus.SUPERSEDED) {
                return StepSpeechDecision(
                    allowed = true,
                    textToSpeak = "Outdated care plan step, check latest clinician plan: $body"
                )
            }
            if (meta == null || !meta.clinicianVerified || meta.sampleData) {
                return StepSpeechDecision(
                    allowed = true,
                    textToSpeak = "Sample or unverified care step, confirm with your clinician: $body"
                )
            }
            return StepSpeechDecision(allowed = true, textToSpeak = body)
        }

        fun resolveVoiceNoteSpeechPayload(
            note: VoiceNote,
            preferredOutputLanguage: VoxLanguage
        ): Pair<String, VoxLanguage> {
            val useTranslation = note.translatedTranscript.isNotBlank() &&
                note.translatedLanguage() == preferredOutputLanguage
            val body = if (useTranslation) note.translatedTranscript else note.originalTranscript
            val lang = if (useTranslation) note.translatedLanguage() else note.originalLanguage()
            val framed = when {
                note.categoryEnum() == NoteCategory.DOCTOR_ADVICE && !note.clinicianVerified ->
                    "Unverified patient-recorded doctor's advice, confirm with clinician: $body"
                note.categoryEnum() == NoteCategory.PATIENT_NOTE ->
                    "Patient note: $body"
                else -> body
            }
            return framed to lang
        }
    }
}
