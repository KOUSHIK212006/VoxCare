package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.config.IntegrationBadgeState
import com.example.data.config.IntegrationStatusItem
import com.example.data.config.VoxConfigReport
import com.example.data.config.VoxEnvironmentMode
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.voice.RemoteVoiceHealthState
import com.example.voice.RemoteVoiceHealthStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntegrationStatusScreen(
    report: VoxConfigReport,
    remoteVoiceHealth: RemoteVoiceHealthStatus,
    onVerifyRemoteBackend: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val semantic = LocalVoxSemanticColors.current
    val isProbing = remoteVoiceHealth.state == RemoteVoiceHealthState.PROBING

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Deployment & Integration Status", color = semantic.headingColor) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("integration_status_back_button")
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
                    .testTag("integration_status_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    val envContainer = when (report.environmentMode) {
                        VoxEnvironmentMode.PRODUCTION_CONFIGURED -> semantic.softBlueTint
                        VoxEnvironmentMode.DEMO_ISOLATED -> semantic.warningContainer
                        VoxEnvironmentMode.DEVELOPMENT_UNCONFIGURED -> semantic.emergencyContainer
                    }
                    val envContent = when (report.environmentMode) {
                        VoxEnvironmentMode.PRODUCTION_CONFIGURED -> semantic.onSoftBlue
                        VoxEnvironmentMode.DEMO_ISOLATED -> semantic.onWarningContainer
                        VoxEnvironmentMode.DEVELOPMENT_UNCONFIGURED -> semantic.onEmergencyContainer
                    }
                    VoxCard(
                        containerColor = envContainer,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.testTag("integration_environment_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = "Environment classification",
                                tint = envContent,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = report.environmentMode.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = envContent
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = report.environmentMode.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = envContent
                        )
                    }
                }

                if (report.blockingProductionWarnings.isNotEmpty()) {
                    item {
                        VoxCard(
                            containerColor = semantic.warningContainer,
                            borderColor = semantic.warning,
                            modifier = Modifier.testTag("integration_warnings_card")
                        ) {
                            Text(
                                text = "Release Readiness Guardrails (${report.blockingProductionWarnings.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onWarningContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            report.blockingProductionWarnings.forEach { warning ->
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onWarningContainer,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    VoxCard(modifier = Modifier.testTag("integration_remote_probe_card")) {
                        Text(
                            text = "Optional Remote Voice Backend Check",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.headingColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${remoteVoiceHealth.statusLabel} — ${remoteVoiceHealth.detailMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onVerifyRemoteBackend,
                            enabled = !isProbing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("integration_verify_remote_button")
                        ) {
                            if (isProbing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Probing /health/ready…")
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verify Remote Backend (/health/ready)")
                            }
                        }
                    }
                }

                items(report.items, key = { it.id }) { item ->
                    IntegrationStatusRowCard(item = item)
                }

                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Security guarantee",
                                tint = semantic.onSoftBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "This diagnostic view evaluates configuration presence and runtime readiness only. Raw API keys, OAuth secrets, and Firebase tokens are never displayed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onSoftBlue
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntegrationStatusRowCard(item: IntegrationStatusItem) {
    val semantic = LocalVoxSemanticColors.current
    val (badgeBg, badgeFg, icon) = badgeColorsAndIcon(item.status, semantic)

    VoxCard(modifier = Modifier.testTag("integration_item_${item.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = semantic.headingColor,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = badgeBg,
                border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = item.status.label,
                        tint = badgeFg,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = item.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class BadgeStyle(
    val background: Color,
    val foreground: Color,
    val icon: ImageVector
)

@Composable
private fun badgeColorsAndIcon(
    status: IntegrationBadgeState,
    semantic: com.example.ui.theme.VoxSemanticColors
): BadgeStyle = when (status) {
    IntegrationBadgeState.CONFIGURED -> BadgeStyle(
        background = semantic.softBlueTint,
        foreground = semantic.success,
        icon = Icons.Rounded.CheckCircle
    )
    IntegrationBadgeState.EXTERNAL_REDIRECT -> BadgeStyle(
        background = semantic.softBlueTint,
        foreground = semantic.onSoftBlue,
        icon = Icons.Rounded.Info
    )
    IntegrationBadgeState.DEVICE_VERIFICATION_REQUIRED,
    IntegrationBadgeState.NEEDS_VERIFICATION -> BadgeStyle(
        background = semantic.warningContainer,
        foreground = semantic.onWarningContainer,
        icon = Icons.Rounded.WarningAmber
    )
    IntegrationBadgeState.NOT_DEPLOYED,
    IntegrationBadgeState.UNPROVISIONED -> BadgeStyle(
        background = MaterialTheme.colorScheme.surfaceVariant,
        foreground = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = Icons.Rounded.CloudOff
    )
    IntegrationBadgeState.NOT_CONFIGURED -> BadgeStyle(
        background = semantic.emergencyContainer,
        foreground = semantic.onEmergencyContainer,
        icon = Icons.Rounded.ErrorOutline
    )
}
