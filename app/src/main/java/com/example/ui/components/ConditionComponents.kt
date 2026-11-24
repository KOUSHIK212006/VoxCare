package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ConditionPresets
import com.example.data.model.PatientCondition
import com.example.ui.theme.LocalVoxSemanticColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiConditionEditorSection(
    conditions: List<PatientCondition>,
    onConditionsChanged: (List<PatientCondition>) -> Unit,
    modifier: Modifier = Modifier,
    allowSkipButton: Boolean = false,
    onSkip: (() -> Unit)? = null
) {
    val semantic = LocalVoxSemanticColors.current
    var showCustomInput by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var customDesc by remember { mutableStateOf("") }
    var customClinicianRef by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "What would you like VoxCare to help you with?",
            style = MaterialTheme.typography.titleMedium,
            color = semantic.headingColor,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Select none, one, or multiple focus areas. Patient-reported unless clinician-verified.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConditionPresets.commonConditions.forEach { preset ->
                val isSelected = conditions.any { it.name.equals(preset, ignoreCase = true) }
                val safeTag = preset.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val updated = if (isSelected) {
                            conditions.filterNot { it.name.equals(preset, ignoreCase = true) }
                        } else {
                            conditions + PatientCondition(
                                id = "cond_${System.currentTimeMillis()}_$safeTag",
                                name = preset,
                                active = true,
                                clinicianVerified = false
                            )
                        }
                        onConditionsChanged(updated)
                    },
                    label = { Text(preset) },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("condition_preset_$safeTag")
                )
            }

            OutlinedButton(
                onClick = { showCustomInput = !showCustomInput },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("condition_add_custom_toggle_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Custom Condition")
            }
        }

        if (showCustomInput) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = semantic.softBlueTint.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Condition or Recovery Name") },
                        placeholder = { Text("e.g. Diabetic foot ulcer care") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("condition_custom_name_input")
                    )
                    OutlinedTextField(
                        value = customDesc,
                        onValueChange = { customDesc = it },
                        label = { Text("Description (Optional)") },
                        placeholder = { Text("Daily dressing / home care goal") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("condition_custom_desc_input")
                    )
                    OutlinedTextField(
                        value = customClinicianRef,
                        onValueChange = { customClinicianRef = it },
                        label = { Text("Clinician or Care Plan Ref (Optional)") },
                        placeholder = { Text("e.g. Dr. Nair Discharge Summary") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("condition_custom_clinician_ref_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showCustomInput = false }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val trimmed = customName.trim()
                                if (trimmed.isNotEmpty() && conditions.none { it.name.equals(trimmed, ignoreCase = true) }) {
                                    onConditionsChanged(
                                        conditions + PatientCondition(
                                            id = "custom_${System.currentTimeMillis()}",
                                            name = trimmed,
                                            description = customDesc.trim(),
                                            clinicianOrPlanReference = customClinicianRef.trim(),
                                            active = true,
                                            clinicianVerified = false
                                        )
                                    )
                                }
                                customName = ""
                                customDesc = ""
                                customClinicianRef = ""
                                showCustomInput = false
                            },
                            enabled = customName.isNotBlank(),
                            modifier = Modifier.testTag("condition_custom_add_confirm_button")
                        ) {
                            Text("Add")
                        }
                    }
                }
            }
        }

        if (conditions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                conditions.forEachIndexed { index, condition ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("condition_item_$index")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = condition.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semantic.headingColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (condition.clinicianVerified) {
                                            "Clinician-verified"
                                        } else {
                                            "Patient-reported (not clinically verified)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (condition.active) "Active" else "Paused",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (condition.active) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Switch(
                                        checked = condition.active,
                                        onCheckedChange = { checked ->
                                            val updated = conditions.toMutableList()
                                            updated[index] = condition.copy(active = checked)
                                            onConditionsChanged(updated)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                    IconButton(
                                        onClick = {
                                            onConditionsChanged(conditions.filterIndexed { i, _ -> i != index })
                                        },
                                        modifier = Modifier.testTag("condition_remove_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove condition",
                                            tint = semantic.emergency
                                        )
                                    }
                                }
                            }
                            if (condition.description.isNotBlank()) {
                                Text(
                                    text = condition.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (condition.clinicianOrPlanReference.isNotBlank()) {
                                Text(
                                    text = "Plan / Clinician ref: ${condition.clinicianOrPlanReference}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantic.softBlueTint.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = semantic.headingColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "No conditions selected yet. You can skip now and add them anytime in Profile or Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onSoftBlue
                    )
                }
            }
        }

        if (allowSkipButton && onSkip != null) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_skip_conditions_button")
            ) {
                Text("Skip for now")
            }
        }
    }
}

@Composable
fun ConditionManagerDialog(
    initialConditions: List<PatientCondition>,
    onDismiss: () -> Unit,
    onSave: (conditions: List<PatientCondition>, skipped: Boolean) -> Unit
) {
    var draftConditions by remember(initialConditions) { mutableStateOf(initialConditions) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Health Conditions & Recovery Focus") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                MultiConditionEditorSection(
                    conditions = draftConditions,
                    onConditionsChanged = { draftConditions = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = draftConditions.map { it.copy(clinicianVerified = false) }
                    onSave(sanitized, sanitized.isEmpty())
                },
                modifier = Modifier.testTag("condition_manager_save_button")
            ) {
                Text("Save Conditions")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
