package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineCarePlanCache
import com.example.data.model.AccessAuditLog
import com.example.data.model.CaregiverLink
import com.example.data.model.ClinicianInvite
import com.example.data.model.ClinicianPatientLink
import com.example.data.model.PatientProfile
import com.example.data.model.SharedCarePlanToken
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.VoxCard
import com.example.ui.components.VoxQrCodeView
import com.example.ui.theme.LocalVoxSemanticColors
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanSharingAndCaregiverScreen(
    language: VoxLanguage,
    initialTab: Int = 0,
    profile: PatientProfile?,
    ownedSharedPlansState: UiState<List<SharedCarePlanToken>>,
    caregiverLinksState: UiState<List<CaregiverLink>>,
    accessLogsState: UiState<List<AccessAuditLog>>,
    latestGeneratedShareToken: String?,
    lookedUpSharedPlan: SharedCarePlanToken?,
    shareLookupError: String?,
    lookedUpCaregiverLink: CaregiverLink?,
    caregiverLookupError: String?,
    onBack: () -> Unit,
    onGenerateShareToken: (expiresInHours: Long) -> Unit,
    onLookupSharedPlan: (rawTokenInput: String) -> Unit,
    onClearLookedUpSharedPlan: () -> Unit,
    onAdoptLookedUpPlan: () -> Unit,
    onRevokeShareToken: (token: String) -> Unit,
    onCreateCaregiverLink: (
        caregiverName: String,
        caregiverPhone: String,
        caregiverRelation: String,
        allowViewCarePlan: Boolean,
        allowViewConsentedJournal: Boolean
    ) -> Unit,
    onRevokeCaregiverLink: (linkId: String) -> Unit,
    onLookupCaregiverLink: (code: String) -> Unit,
    onClearLookedUpCaregiverLink: () -> Unit,
    clinicianInvitesState: UiState<List<ClinicianInvite>> = UiState.Success(emptyList()),
    clinicianLinksState: UiState<List<ClinicianPatientLink>> = UiState.Success(emptyList()),
    latestGeneratedClinicianInvite: String? = null,
    onCreateClinicianInvite: (
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean,
        expiresInHours: Long
    ) -> Unit = { _, _, _, _, _ -> },
    onRevokeClinicianInvite: (inviteCode: String) -> Unit = {},
    onRevokeClinicianLink: (linkId: String) -> Unit = {},
    onUpdateClinicianLinkScopes: (
        linkId: String,
        allowViewNotes: Boolean,
        allowViewObservations: Boolean,
        allowManageCarePlan: Boolean,
        allowPrescribeMeds: Boolean
    ) -> Unit = { _, _, _, _, _ -> }
) {
    BackHandler { onBack() }

    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.caregiverAccessTitle, color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sharing_back_button")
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
                    text = { Text("Share QR") },
                    icon = { Icon(Icons.Rounded.QrCode2, contentDescription = null) },
                    modifier = Modifier.testTag("tab_plan_sharing")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Caregivers") },
                    icon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                    modifier = Modifier.testTag("tab_caregiver_access")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Clinicians") },
                    icon = { Icon(Icons.Rounded.MedicalServices, contentDescription = null) },
                    modifier = Modifier.testTag("tab_clinician_team")
                )
            }

            when (selectedTab) {
                0 -> PlanSharingTabContent(
                    ownedSharedPlansState = ownedSharedPlansState,
                    latestGeneratedShareToken = latestGeneratedShareToken,
                    lookedUpSharedPlan = lookedUpSharedPlan,
                    shareLookupError = shareLookupError,
                    onGenerateShareToken = onGenerateShareToken,
                    onLookupSharedPlan = onLookupSharedPlan,
                    onClearLookedUpSharedPlan = onClearLookedUpSharedPlan,
                    onAdoptLookedUpPlan = onAdoptLookedUpPlan,
                    onRevokeShareToken = onRevokeShareToken
                )
                1 -> CaregiverConsentTabContent(
                    profile = profile,
                    caregiverLinksState = caregiverLinksState,
                    accessLogsState = accessLogsState,
                    lookedUpCaregiverLink = lookedUpCaregiverLink,
                    caregiverLookupError = caregiverLookupError,
                    onCreateCaregiverLink = onCreateCaregiverLink,
                    onRevokeCaregiverLink = onRevokeCaregiverLink,
                    onLookupCaregiverLink = onLookupCaregiverLink,
                    onClearLookedUpCaregiverLink = onClearLookedUpCaregiverLink
                )
                else -> ClinicianConsentTeamTabContent(
                    clinicianInvitesState = clinicianInvitesState,
                    clinicianLinksState = clinicianLinksState,
                    latestGeneratedClinicianInvite = latestGeneratedClinicianInvite,
                    onCreateClinicianInvite = onCreateClinicianInvite,
                    onRevokeClinicianInvite = onRevokeClinicianInvite,
                    onRevokeClinicianLink = onRevokeClinicianLink,
                    onUpdateClinicianLinkScopes = onUpdateClinicianLinkScopes
                )
            }
        }
    }
}

@Composable
private fun ClinicianConsentTeamTabContent(
    clinicianInvitesState: UiState<List<ClinicianInvite>>,
    clinicianLinksState: UiState<List<ClinicianPatientLink>>,
    latestGeneratedClinicianInvite: String?,
    onCreateClinicianInvite: (Boolean, Boolean, Boolean, Boolean, Long) -> Unit,
    onRevokeClinicianInvite: (String) -> Unit,
    onRevokeClinicianLink: (String) -> Unit,
    onUpdateClinicianLinkScopes: (String, Boolean, Boolean, Boolean, Boolean) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVoxSemanticColors.current

    var allowNotes by remember { mutableStateOf(true) }
    var allowObservations by remember { mutableStateOf(true) }
    var allowManageCarePlan by remember { mutableStateOf(true) }
    var allowPrescribeMeds by remember { mutableStateOf(true) }

    val invites = (clinicianInvitesState as? UiState.Success)?.data.orEmpty()
    val links = (clinicianLinksState as? UiState.Success)?.data.orEmpty()
    val displayInviteCode = latestGeneratedClinicianInvite
        ?: invites.firstOrNull { it.isActiveNow() }?.id

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .testTag("clinician_consent_team_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            VoxCard(
                containerColor = semantic.softBlueTint,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                StatusBadgePill(
                    icon = Icons.Rounded.VerifiedUser,
                    label = "PATIENT CONSENT-GATED CLINICIAN ACCESS",
                    containerColor = semantic.midnightNavy,
                    contentColor = semantic.onMidnightNavy
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Invite a Verified Clinician",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose exactly what your doctor or surgical clinic may view and manage. You can revoke invite codes or active clinician access instantly at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.onSoftBlue
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = allowNotes,
                        onCheckedChange = { allowNotes = it },
                        modifier = Modifier.testTag("clinician_scope_notes")
                    )
                    Text("View Voice Notes & verify Doctor's Advice", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = allowObservations,
                        onCheckedChange = { allowObservations = it },
                        modifier = Modifier.testTag("clinician_scope_observations")
                    )
                    Text("View Care Journal observations & symptom alerts", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = allowManageCarePlan,
                        onCheckedChange = { allowManageCarePlan = it },
                        modifier = Modifier.testTag("clinician_scope_plan")
                    )
                    Text("Create, update & approve Care Plan versions", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = allowPrescribeMeds,
                        onCheckedChange = { allowPrescribeMeds = it },
                        modifier = Modifier.testTag("clinician_scope_meds")
                    )
                    Text("Prescribe & verify Medication Rx instructions", style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onCreateClinicianInvite(
                            allowNotes,
                            allowObservations,
                            allowManageCarePlan,
                            allowPrescribeMeds,
                            168L
                        )
                    },
                    enabled = allowNotes || allowObservations || allowManageCarePlan || allowPrescribeMeds,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("clinician_generate_invite_button")
                ) {
                    Icon(Icons.Rounded.MedicalServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Clinician Invite")
                }
            }
        }

        if (!displayInviteCode.isNullOrBlank()) {
            item {
                VoxCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = MaterialTheme.colorScheme.outline
                ) {
                    Text(
                        text = "Clinician Invite Code: $displayInviteCode",
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("clinician_generated_invite_code")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "VoxCare patient consent invite code for clinician team access: $displayInviteCode"
                                )
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Clinician Invite Code"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Clinician Code")
                    }
                }
            }
        }

        if (invites.isNotEmpty()) {
            item {
                Text(
                    text = "Clinician Invite Codes (${invites.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
            }
            items(invites, key = { it.id }) { invite ->
                val active = invite.isActiveNow()
                VoxCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = invite.id,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            val scopeText = listOfNotNull(
                                "Notes".takeIf { invite.allowViewNotes },
                                "Observations".takeIf { invite.allowViewObservations },
                                "Care Plan".takeIf { invite.allowManageCarePlan },
                                "Medications".takeIf { invite.allowPrescribeMeds }
                            ).joinToString(" · ")
                            Text(
                                text = "Scopes: $scopeText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadgePill(
                            icon = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                            label = if (invite.revoked) "Revoked" else if (active) "Active" else "Expired",
                            containerColor = if (active) semantic.successContainer else semantic.emergencyContainer,
                            contentColor = if (active) semantic.onSuccessContainer else semantic.onEmergencyContainer
                        )
                    }
                    if (!invite.revoked) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onRevokeClinicianInvite(invite.id) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                            border = BorderStroke(1.dp, semantic.emergency),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clinician_invite_revoke_${invite.id}")
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Revoke Invite")
                        }
                    }
                }
            }
        }

        if (links.isNotEmpty()) {
            item {
                Text(
                    text = "Linked Clinicians (${links.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
            }
            items(links, key = { it.id }) { link ->
                val isActive = link.isActiveNow()
                VoxCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${link.clinicianName} (${link.clinicianCredentials})",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${link.clinicName} · License ${link.clinicianLicenseNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val scopeList = listOfNotNull(
                                "Notes".takeIf { link.allowViewNotes },
                                "Observations".takeIf { link.allowViewObservations },
                                "Plan".takeIf { link.allowManageCarePlan },
                                "Rx".takeIf { link.allowPrescribeMeds }
                            ).joinToString(" · ")
                            Text(
                                text = "Permissions: $scopeList",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.headingColor
                            )
                        }
                        StatusBadgePill(
                            icon = if (isActive) Icons.Rounded.VerifiedUser else Icons.Rounded.Block,
                            label = if (link.revoked) "Revoked" else if (isActive) "Linked" else "Expired",
                            containerColor = if (isActive) semantic.successContainer else semantic.emergencyContainer,
                            contentColor = if (isActive) semantic.onSuccessContainer else semantic.onEmergencyContainer
                        )
                    }
                    if (!link.revoked) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateClinicianLinkScopes(
                                        link.id,
                                        link.allowViewNotes,
                                        link.allowViewObservations,
                                        link.allowManageCarePlan,
                                        !link.allowPrescribeMeds
                                    )
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (link.allowPrescribeMeds) "Disable Rx Scope" else "Allow Rx Scope")
                            }
                            OutlinedButton(
                                onClick = { onRevokeClinicianLink(link.id) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                                border = BorderStroke(1.dp, semantic.emergency),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("clinician_link_revoke_${link.id}")
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revoke Access")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSharingTabContent(
    ownedSharedPlansState: UiState<List<SharedCarePlanToken>>,
    latestGeneratedShareToken: String?,
    lookedUpSharedPlan: SharedCarePlanToken?,
    shareLookupError: String?,
    onGenerateShareToken: (Long) -> Unit,
    onLookupSharedPlan: (String) -> Unit,
    onClearLookedUpSharedPlan: () -> Unit,
    onAdoptLookedUpPlan: () -> Unit,
    onRevokeShareToken: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVoxSemanticColors.current
    var lookupInput by remember { mutableStateOf("") }

    val ownedTokens = (ownedSharedPlansState as? UiState.Success)?.data.orEmpty()
    val displayToken = latestGeneratedShareToken
        ?: ownedTokens.firstOrNull { !it.isExpiredNow() }?.id

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .testTag("plan_sharing_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            VoxCard(
                containerColor = semantic.softBlueTint,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                StatusBadgePill(
                    icon = Icons.Rounded.Security,
                    label = "ZERO PHI IN QR · OPAQUE EXPIRING TOKEN",
                    containerColor = semantic.midnightNavy,
                    contentColor = semantic.onMidnightNavy
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Share Your Care Plan Safely",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "VoxCare generates an expiring opaque reference token (voxcare://share?token=...). No personal health information is ever embedded inside the QR code or URL. Access always requires sign-in and patient verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.onSoftBlue
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onGenerateShareToken(72L) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("share_generate_token_button")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Expiring QR & Token (72h)")
                }

                if (!displayToken.isNullOrBlank()) {
                    val sharePayload = "voxcare://share?token=$displayToken"
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        VoxQrCodeView(payload = sharePayload)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Opaque Token: $displayToken",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "VoxCare care plan reference token (expires in 72 hours, requires sign-in): $sharePayload"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Care Plan Reference"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share Opaque Token")
                        }
                    }
                }
            }
        }

        item {
            VoxCard {
                Text(
                    text = "Adopt a Shared Clinician Plan",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Paste an expiring opaque token or voxcare://share?token=... URI to review details before adopting it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = lookupInput,
                    onValueChange = { lookupInput = it },
                    label = { Text("Share Token or Link") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_token_lookup_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onLookupSharedPlan(lookupInput) },
                    enabled = lookupInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_lookup_button")
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verify Shared Plan Token")
                }

                if (!shareLookupError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.emergencyContainer,
                        border = BorderStroke(1.dp, semantic.emergency)
                    ) {
                        Text(
                            text = shareLookupError,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onEmergencyContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        if (lookedUpSharedPlan != null) {
            item {
                val stepsCount = remember(lookedUpSharedPlan.stepsJson) {
                    try {
                        OfflineCarePlanCache.jsonArrayToSteps(JSONArray(lookedUpSharedPlan.stepsJson)).size
                    } catch (_: Exception) {
                        0
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = semantic.softBlueTint,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        StatusBadgePill(
                            icon = Icons.Rounded.VerifiedUser,
                            label = "PATIENT CONFIRMATION REQUIRED",
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = lookedUpSharedPlan.planTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${lookedUpSharedPlan.clinicianName} · ${lookedUpSharedPlan.clinicName} · ${lookedUpSharedPlan.planVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onSoftBlue
                        )
                        Text(
                            text = "$stepsCount care steps included",
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onAdoptLookedUpPlan,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_confirm_adopt_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Confirm & Adopt")
                            }
                            OutlinedButton(
                                onClick = onClearLookedUpSharedPlan,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        if (ownedTokens.isNotEmpty()) {
            item {
                Text(
                    text = "Your Generated Plan Share Tokens",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
            }
            items(ownedTokens, key = { it.id }) { tokenDoc ->
                val isExpiredOrRevoked = tokenDoc.isExpiredNow()
                VoxCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tokenDoc.planTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Token: ${tokenDoc.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadgePill(
                            icon = if (isExpiredOrRevoked) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                            label = if (tokenDoc.revoked) "Revoked" else if (isExpiredOrRevoked) "Expired" else "Active",
                            containerColor = if (isExpiredOrRevoked) semantic.emergencyContainer else semantic.successContainer,
                            contentColor = if (isExpiredOrRevoked) semantic.onEmergencyContainer else semantic.onSuccessContainer
                        )
                    }
                    if (!tokenDoc.revoked) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onRevokeShareToken(tokenDoc.id) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                            border = BorderStroke(1.dp, semantic.emergency),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("share_revoke_${tokenDoc.id}")
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Revoke Link")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaregiverConsentTabContent(
    profile: PatientProfile?,
    caregiverLinksState: UiState<List<CaregiverLink>>,
    accessLogsState: UiState<List<AccessAuditLog>>,
    lookedUpCaregiverLink: CaregiverLink?,
    caregiverLookupError: String?,
    onCreateCaregiverLink: (String, String, String, Boolean, Boolean) -> Unit,
    onRevokeCaregiverLink: (String) -> Unit,
    onLookupCaregiverLink: (String) -> Unit,
    onClearLookedUpCaregiverLink: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    var caregiverName by remember(profile?.caregiverName) { mutableStateOf(profile?.caregiverName ?: "") }
    var caregiverPhone by remember(profile?.caregiverPhone) { mutableStateOf(profile?.caregiverPhone ?: "") }
    var caregiverRelation by remember(profile?.caregiverRelation) { mutableStateOf(profile?.caregiverRelation ?: "") }
    var allowPlan by remember { mutableStateOf(true) }
    var allowConsentedJournal by remember { mutableStateOf(false) }
    var caregiverCodeInput by remember { mutableStateOf("") }

    val links = (caregiverLinksState as? UiState.Success)?.data.orEmpty()
    val logs = (accessLogsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .testTag("caregiver_access_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            VoxCard(
                containerColor = semantic.softBlueTint,
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                Text(
                    text = "Authorize a Caregiver with Granular Consent",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose exactly what your caregiver can view. You can revoke any caregiver access code immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.onSoftBlue
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = caregiverName,
                    onValueChange = { caregiverName = it },
                    label = { Text("Caregiver Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caregiver_invite_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = caregiverPhone,
                        onValueChange = { caregiverPhone = it },
                        label = { Text("Phone (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = caregiverRelation,
                        onValueChange = { caregiverRelation = it },
                        label = { Text("Relationship") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = allowPlan,
                        onCheckedChange = { allowPlan = it },
                        modifier = Modifier.testTag("caregiver_allow_plan_checkbox")
                    )
                    Text(
                        text = "Allow viewing care plan steps, schedule & reminders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.onSoftBlue
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = allowConsentedJournal,
                        onCheckedChange = { allowConsentedJournal = it },
                        modifier = Modifier.testTag("caregiver_allow_journal_checkbox")
                    )
                    Text(
                        text = "Allow viewing journal entries marked 'Share with caregiver'",
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.onSoftBlue
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        onCreateCaregiverLink(
                            caregiverName,
                            caregiverPhone,
                            caregiverRelation,
                            allowPlan,
                            allowConsentedJournal
                        )
                    },
                    enabled = caregiverName.isNotBlank() && (allowPlan || allowConsentedJournal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("caregiver_generate_code_button")
                ) {
                    Icon(Icons.Rounded.Group, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Caregiver Access Code")
                }
            }
        }

        if (links.isNotEmpty()) {
            item {
                Text(
                    text = "Authorized Caregiver Links (${links.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
            }
            items(links, key = { it.id }) { link ->
                val isActive = link.isActiveNow()
                VoxCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${link.caregiverName} (${link.caregiverRelation.ifBlank { "Caregiver" }})",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Code: ${link.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Permissions: " + listOfNotNull(
                                    "Care Plan".takeIf { link.allowViewCarePlan },
                                    "Consented Journal".takeIf { link.allowViewConsentedJournal }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadgePill(
                            icon = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                            label = if (link.revoked) "Revoked" else if (isActive) "Active" else "Expired",
                            containerColor = if (isActive) semantic.successContainer else semantic.emergencyContainer,
                            contentColor = if (isActive) semantic.onSuccessContainer else semantic.onEmergencyContainer
                        )
                    }
                    if (!link.revoked) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onLookupCaregiverLink(link.id) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Preview View")
                            }
                            OutlinedButton(
                                onClick = { onRevokeCaregiverLink(link.id) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.emergency),
                                border = BorderStroke(1.dp, semantic.emergency),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("caregiver_revoke_${link.id}")
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revoke Access")
                            }
                        }
                    }
                }
            }
        }

        item {
            VoxCard {
                Text(
                    text = "Open Authorized Caregiver View",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter a caregiver access code to view the read-only consented summary.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = caregiverCodeInput,
                    onValueChange = { caregiverCodeInput = it },
                    label = { Text("Caregiver Access Code") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caregiver_code_lookup_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onLookupCaregiverLink(caregiverCodeInput) },
                    enabled = caregiverCodeInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("caregiver_lookup_button")
                ) {
                    Text("Open Caregiver View")
                }

                if (!caregiverLookupError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = caregiverLookupError,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.emergency
                    )
                }

                if (lookedUpCaregiverLink != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CaregiverPreviewCard(
                        link = lookedUpCaregiverLink,
                        onClose = onClearLookedUpCaregiverLink
                    )
                }
            }
        }

        item {
            VoxCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = semantic.headingColor)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Access Audit Log (${logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (logs.isEmpty()) {
                    Text(
                        text = "No sharing or caregiver authorization events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        logs.take(15).forEach { log ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${log.action} · ${log.actorLabel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = log.details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = log.timestampLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun CaregiverPreviewCard(
    link: CaregiverLink,
    onClose: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val planObj = remember(link.carePlanSummaryJson) {
        try {
            JSONObject(link.carePlanSummaryJson)
        } catch (_: Exception) {
            JSONObject()
        }
    }
    val journalArr = remember(link.consentedJournalJson) {
        try {
            JSONArray(link.consentedJournalJson)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantic.midnightNavy,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caregiver_preview_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Caregiver View · ${link.patientDisplayName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.onMidnightNavy,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onClose) {
                    Text("Close", color = semantic.orangeOnNavy)
                }
            }

            if (link.allowViewCarePlan) {
                Text(
                    text = "Plan: ${planObj.optString("planTitle", "Care Plan")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.onMidnightNavy
                )
                val nextAppt = planObj.optString("nextAppointmentTitle", "")
                if (nextAppt.isNotBlank()) {
                    Text(
                        text = "Next Visit: $nextAppt (${planObj.optString("nextAppointmentDateTime", "")})",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onMidnightNavy.copy(alpha = 0.85f)
                    )
                }
            } else {
                Text(
                    text = "Care plan viewing was not granted by the patient.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.onMidnightNavy.copy(alpha = 0.78f)
                )
            }

            if (link.allowViewConsentedJournal) {
                Text(
                    text = "Consented Journal Entries (${journalArr.length()}):",
                    style = MaterialTheme.typography.labelLarge,
                    color = semantic.orangeOnNavy
                )
                for (i in 0 until journalArr.length()) {
                    val item = journalArr.optJSONObject(i) ?: continue
                    Text(
                        text = "• ${item.optString("title")}: ${item.optString("notes")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onMidnightNavy
                    )
                }
            } else {
                Text(
                    text = "Journal entries are private and not shared on this caregiver link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.onMidnightNavy.copy(alpha = 0.78f)
                )
            }
        }
    }
}
