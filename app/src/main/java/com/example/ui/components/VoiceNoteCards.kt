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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.StructuredVoiceNoteDraft
import com.example.data.model.NoteCategory
import com.example.data.model.SpeakerRole
import com.example.data.model.VoiceNote
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.fontFamilyForScript
import com.example.voice.UncertainTermHighlight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StructuredVoiceNotePreviewCard(
    draft: StructuredVoiceNoteDraft,
    uncertainTerms: List<UncertainTermHighlight>,
    caregiverConsentEnabled: Boolean,
    caregiverName: String,
    onSave: (StructuredVoiceNoteDraft, Boolean) -> Unit,
    onRecordAgain: () -> Unit,
    onCancel: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current

    var category by remember(draft) { mutableStateOf(draft.category) }
    var speakerRole by remember(draft) { mutableStateOf(draft.speakerRole) }
    var clinicianName by remember(draft) { mutableStateOf(draft.clinicianName) }
    var originalTranscript by remember(draft) { mutableStateOf(draft.originalTranscript) }
    var translatedTranscript by remember(draft) { mutableStateOf(draft.translatedTranscript) }
    var summary by remember(draft) { mutableStateOf(draft.summary.ifBlank { draft.patientObservation }) }
    var observation by remember(draft) { mutableStateOf(draft.patientObservation) }
    var painOrDiscomfort by remember(draft) { mutableStateOf(draft.painOrDiscomfort) }
    var careActivity by remember(draft) { mutableStateOf(draft.careActivity) }
    var questionsOrConcerns by remember(draft) { mutableStateOf(draft.questionsOrConcerns) }
    var mentionedMedication by remember(draft) { mutableStateOf(draft.mentionedMedication) }
    var mentionedFollowUp by remember(draft) { mutableStateOf(draft.mentionedFollowUp) }
    var mentionedPrecautions by remember(draft) { mutableStateOf(draft.mentionedPrecautions) }
    var additionalNotes by remember(draft) { mutableStateOf(draft.additionalNotes) }
    var diarizedTurns by remember(draft) { mutableStateOf(draft.diarizedTurns) }
    var shareWithCaregiver by remember(draft) {
        mutableStateOf(caregiverConsentEnabled && draft.category == NoteCategory.PATIENT_NOTE)
    }

    VoxCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("voice_note_draft_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Review & Confirm Note",
                style = MaterialTheme.typography.titleMedium,
                color = semantic.headingColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            StatusBadgePill(
                icon = Icons.Rounded.Translate,
                label = "Heard: ${draft.detectedLanguageLabel}",
                containerColor = semantic.softBlueTint,
                contentColor = semantic.headingColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = semantic.softBlueTint.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = when (category) {
                    NoteCategory.PATIENT_NOTE -> "Patient-reported note — not clinically verified."
                    NoteCategory.DOCTOR_ADVICE -> "Doctor's advice (patient-recorded draft). Verify clinician wording before saving; clinician sign-off remains unverified."
                    NoteCategory.UNKNOWN -> "Speaker / note category is marked Unknown. Confirm category and attribution before saving."
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onSoftBlue,
                modifier = Modifier.padding(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Category & Primary Speaker Attribution (User-Confirmed)",
            style = MaterialTheme.typography.labelLarge,
            color = semantic.headingColor
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = category == NoteCategory.PATIENT_NOTE,
                onClick = {
                    category = NoteCategory.PATIENT_NOTE
                    if (speakerRole == SpeakerRole.DOCTOR) speakerRole = SpeakerRole.PATIENT
                },
                label = { Text("Patient Note") },
                modifier = Modifier.testTag("draft_category_patient")
            )
            FilterChip(
                selected = category == NoteCategory.DOCTOR_ADVICE,
                onClick = {
                    category = NoteCategory.DOCTOR_ADVICE
                    shareWithCaregiver = false
                },
                label = { Text("Doctor's Advice") },
                modifier = Modifier.testTag("draft_category_doctor")
            )
            FilterChip(
                selected = speakerRole == SpeakerRole.PATIENT,
                onClick = { speakerRole = SpeakerRole.PATIENT },
                label = { Text("Speaker: Patient") },
                modifier = Modifier.testTag("draft_speaker_patient")
            )
            FilterChip(
                selected = speakerRole == SpeakerRole.DOCTOR,
                onClick = { speakerRole = SpeakerRole.DOCTOR },
                label = { Text("Speaker: Doctor") },
                modifier = Modifier.testTag("draft_speaker_doctor")
            )
            FilterChip(
                selected = speakerRole == SpeakerRole.OTHER,
                onClick = { speakerRole = SpeakerRole.OTHER },
                label = { Text("Speaker: Other") },
                modifier = Modifier.testTag("draft_speaker_other")
            )
            FilterChip(
                selected = speakerRole == SpeakerRole.UNKNOWN,
                onClick = { speakerRole = SpeakerRole.UNKNOWN },
                label = { Text("Speaker: Unknown") },
                modifier = Modifier.testTag("draft_speaker_unknown")
            )
        }

        if (diarizedTurns.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantic.softBlueTint.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Detected Conversation Turns (Identify Speakers Manually)",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Neutral Speaker A / B labels indicate separate speech pauses only—VoxCare never assumes doctor status from voice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onSoftBlue
                    )
                    diarizedTurns.forEachIndexed { idx, turn ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${turn.speakerLabel}: \"${turn.text}\"",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SpeakerRole.entries.forEach { roleChoice ->
                                    FilterChip(
                                        selected = turn.assignedRole == roleChoice,
                                        onClick = {
                                            diarizedTurns = diarizedTurns.toMutableList().also { list ->
                                                list[idx] = turn.copy(assignedRole = roleChoice)
                                            }
                                        },
                                        label = { Text(roleChoice.displayLabel.replace(" speaking", "").replace(" speaker", "")) },
                                        modifier = Modifier.testTag("diarized_turn_${idx}_${roleChoice.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (category == NoteCategory.DOCTOR_ADVICE || speakerRole == SpeakerRole.DOCTOR) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = clinicianName,
                onValueChange = { clinicianName = it },
                label = { Text("Clinician Name (Optional)") },
                placeholder = { Text("e.g. Dr. Meera Nair") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("draft_clinician_name_input")
            )
        }

        if (uncertainTerms.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Check uncertain words (tap suggestion to apply):",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.warning,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("uncertain_terms_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                uncertainTerms.forEach { term ->
                    AssistChip(
                        onClick = {
                            if (term.heardText.isNotBlank() && term.suggestedText.isNotBlank()) {
                                originalTranscript = originalTranscript.replace(
                                    term.heardText,
                                    term.suggestedText,
                                    ignoreCase = true
                                )
                            }
                        },
                        label = {
                            Text(
                                text = if (term.suggestedText != term.heardText) {
                                    "\"${term.heardText}\" -> \"${term.suggestedText}\""
                                } else {
                                    "Low confidence: \"${term.heardText}\""
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
        }

        if (draft.usedOfflineFallback || !draft.statusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantic.warningContainer,
                border = BorderStroke(1.dp, semantic.warning)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = draft.statusMessage ?: "Structured locally; review wording before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onWarningContainer
                    )
                }
            }
        }

        if (draft.concerningFlag) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantic.emergencyContainer,
                border = BorderStroke(1.dp, semantic.emergency)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = semantic.emergency, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Red-flag symptom mentioned. Contact your clinician promptly if you have fever, pus, spreading redness, or heavy bleeding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onEmergencyContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = originalTranscript,
            onValueChange = { originalTranscript = it },
            label = { Text("Original Transcript (${draft.detectedLanguageLabel})") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamilyForScript(draft.detectedLanguage.scriptFamily)
            ),
            minLines = 2,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_original_input")
        )

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = translatedTranscript,
            onValueChange = { translatedTranscript = it },
            label = { Text("Preferred-Language Translation (${draft.targetTranslationLanguage.englishLabel})") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamilyForScript(draft.targetTranslationLanguage.scriptFamily)
            ),
            minLines = 2,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_translated_input")
        )

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = summary,
            onValueChange = { summary = it },
            label = {
                Text(
                    if (category == NoteCategory.DOCTOR_ADVICE) {
                        "Structured Advice Summary"
                    } else {
                        "Structured Summary"
                    }
                )
            },
            minLines = 2,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_summary_input")
        )

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = observation,
            onValueChange = { observation = it },
            label = {
                Text(
                    if (category == NoteCategory.DOCTOR_ADVICE) {
                        "Captured Guidance / Observation"
                    } else {
                        "Patient-Reported Observation"
                    }
                )
            },
            placeholder = { Text("Leave blank if not mentioned") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_observation_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = painOrDiscomfort,
            onValueChange = { painOrDiscomfort = it },
            label = { Text("Pain or Symptoms Mentioned") },
            placeholder = { Text("Leave blank if not mentioned") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_pain_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = careActivity,
            onValueChange = { careActivity = it },
            label = { Text("Dressing / Care Activity Mentioned") },
            placeholder = { Text("Leave blank if not mentioned") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_care_activity_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = questionsOrConcerns,
            onValueChange = { questionsOrConcerns = it },
            label = { Text("Questions / Concerns") },
            placeholder = { Text("Leave blank if not mentioned") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_questions_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = mentionedMedication,
            onValueChange = { mentionedMedication = it },
            label = { Text("Medication Names Mentioned (Unverified)") },
            supportingText = {
                Text("Safety: Kept as an unverified mention only — never converted into dosages or active reminders.")
            },
            placeholder = { Text("Only exact medicine words spoken") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_medication_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = mentionedFollowUp,
            onValueChange = { mentionedFollowUp = it },
            label = { Text("Follow-Up Date / Next Step Mentioned") },
            placeholder = { Text("Only if explicitly spoken") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_followup_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = mentionedPrecautions,
            onValueChange = { mentionedPrecautions = it },
            label = { Text("Precautions Mentioned") },
            placeholder = { Text("Leave blank if not mentioned") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_precautions_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = additionalNotes,
            onValueChange = { additionalNotes = it },
            label = { Text("Additional Notes") },
            placeholder = { Text("Optional details") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_note_additional_input")
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    category != NoteCategory.PATIENT_NOTE -> "Doctor's advice notes stay private by default"
                    caregiverConsentEnabled -> "Share with caregiver (${caregiverName.ifBlank { "Authorized" }})"
                    else -> "Caregiver sharing disabled in Settings"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = shareWithCaregiver && caregiverConsentEnabled && category == NoteCategory.PATIENT_NOTE,
                enabled = caregiverConsentEnabled && category == NoteCategory.PATIENT_NOTE,
                onCheckedChange = { shareWithCaregiver = it },
                modifier = Modifier.testTag("voice_note_share_switch")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_note_cancel_draft_button")
            ) {
                Text("Cancel")
            }
            OutlinedButton(
                onClick = onRecordAgain,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_note_record_again_button")
            ) {
                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Retry")
            }
            Button(
                onClick = {
                    val editedDraft = draft.copy(
                        category = category,
                        speakerRole = speakerRole,
                        clinicianName = clinicianName.trim(),
                        originalTranscript = originalTranscript.trim(),
                        translatedTranscript = translatedTranscript.trim(),
                        summary = summary.trim().ifBlank { observation.trim() },
                        patientObservation = observation.trim(),
                        painOrDiscomfort = painOrDiscomfort.trim(),
                        careActivity = careActivity.trim(),
                        questionsOrConcerns = questionsOrConcerns.trim(),
                        mentionedMedication = mentionedMedication.trim(),
                        mentionedFollowUp = mentionedFollowUp.trim(),
                        mentionedPrecautions = mentionedPrecautions.trim(),
                        additionalNotes = additionalNotes.trim(),
                        diarizedTurns = diarizedTurns
                    )
                    onSave(
                        editedDraft,
                        shareWithCaregiver && caregiverConsentEnabled && category == NoteCategory.PATIENT_NOTE
                    )
                },
                enabled = originalTranscript.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("voice_note_save_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (category == NoteCategory.DOCTOR_ADVICE) "Confirm & Save" else "Save Note")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedVoiceNoteCard(
    note: VoiceNote,
    onOpenDetails: () -> Unit,
    onSpeak: () -> Unit,
    onToggleShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val origLang = note.originalLanguage()
    val category = note.categoryEnum()
    val speakerRole = note.speakerRoleEnum()
    val isDoctorAdvice = category == NoteCategory.DOCTOR_ADVICE

    VoxCard(
        containerColor = if (isDoctorAdvice) semantic.softBlueTint.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        borderColor = when {
            note.concerningFlag -> semantic.emergency
            isDoctorAdvice -> semantic.midnightNavy.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline
        },
        onClick = onOpenDetails,
        modifier = Modifier.testTag("voice_note_card_${note.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadgePill(
                icon = if (isDoctorAdvice) Icons.Rounded.MedicalServices else Icons.Rounded.Person,
                label = category.displayLabel,
                containerColor = if (isDoctorAdvice) semantic.midnightNavy else semantic.softBlueTint,
                contentColor = if (isDoctorAdvice) semantic.onMidnightNavy else semantic.headingColor
            )
            Text(
                text = note.recordedAtLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatusBadgePill(
                icon = Icons.Rounded.Translate,
                label = note.originalLanguageLabel.ifBlank { origLang.englishLabel },
                containerColor = semantic.softBlueTint,
                contentColor = semantic.headingColor
            )
            StatusBadgePill(
                icon = Icons.Rounded.VerifiedUser,
                label = when {
                    note.clinicianVerified -> "Clinician Verified"
                    isDoctorAdvice -> {
                        if (note.clinicianName.isNotBlank()) {
                            "${note.clinicianName} · Patient-captured (Unverified)"
                        } else {
                            "${speakerRole.displayLabel} · Unverified"
                        }
                    }
                    else -> "${speakerRole.displayLabel} · ${if (note.userConfirmed) "User-Confirmed" else "Draft"}"
                },
                containerColor = if (note.clinicianVerified) semantic.successContainer else semantic.softBlueTint.copy(alpha = 0.7f),
                contentColor = if (note.clinicianVerified) semantic.onSuccessContainer else semantic.headingColor
            )
        }

        if (note.concerningFlag) {
            Spacer(modifier = Modifier.height(8.dp))
            StatusBadgePill(
                icon = Icons.Rounded.WarningAmber,
                label = "Urgent symptom mentioned — contact clinician",
                containerColor = semantic.emergencyContainer,
                contentColor = semantic.onEmergencyContainer
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        val compactSummary = note.effectiveSummary()
        if (!note.clinicianVerified) {
            Text(
                text = "AI-structured fields are unverified; review the original transcript.",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.warning
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (compactSummary.isNotBlank()) {
            Text(
                text = compactSummary,
                style = MaterialTheme.typography.titleSmall,
                color = semantic.headingColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = note.originalTranscript,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = fontFamilyForScript(origLang.scriptFamily)
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (note.mentionedMedication.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Medication mentioned (unverified): ${note.mentionedMedication}",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.warning,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_note_speak_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Read note aloud",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (category == NoteCategory.PATIENT_NOTE) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (note.sharedWithCaregiver) "Shared" else "Private",
                        style = MaterialTheme.typography.labelMedium
                    )
                } else {
                    TextButton(onClick = onOpenDetails) {
                        Text("View Details")
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (category == NoteCategory.PATIENT_NOTE) {
                    Switch(
                        checked = note.sharedWithCaregiver,
                        onCheckedChange = { onToggleShare() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("voice_note_share_toggle_${note.id}")
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_note_edit_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit voice note",
                        tint = semantic.headingColor
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_note_delete_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete voice note",
                        tint = semantic.emergency
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceNoteDetailDialog(
    note: VoiceNote,
    onDismiss: () -> Unit,
    onSpeak: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val origLang = note.originalLanguage()
    val transLang = note.translatedLanguage()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(note.categoryEnum().displayLabel) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${note.recordedAtLabel} · ${note.speakerRoleEnum().displayLabel} · " +
                        if (note.userConfirmed) "Confirmed" else "Draft",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (note.clinicianName.isNotBlank()) {
                    Text(
                        text = "Clinician: ${note.clinicianName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.headingColor
                    )
                }
                Text(
                    text = when {
                        note.clinicianVerified -> "Clinician Sign-Off: Verified via clinician workflow."
                        note.categoryEnum() == NoteCategory.DOCTOR_ADVICE ->
                            "Patient-captured doctor's advice · Clinician Sign-Off: Unverified."
                        else -> "Patient-reported note · Not clinically verified."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (note.clinicianVerified) semantic.success else MaterialTheme.colorScheme.primary
                )
                if (!note.clinicianVerified) {
                    Text(
                        text = "AI-structured fields and translation are unverified. Check them against the original transcript before acting on them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.warning
                    )
                }
                if (note.audioRetainedWithConsent && note.recordingReference.isNotBlank()) {
                    Text(
                        text = "Audio retained with explicit user consent.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Original Transcript (${note.originalLanguageLabel.ifBlank { origLang.englishLabel }})",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = note.originalTranscript,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamilyForScript(origLang.scriptFamily)
                    )
                )

                if (note.translatedTranscript.isNotBlank() && note.translatedTranscript != note.originalTranscript) {
                    Text(
                        text = "Translation (${transLang.englishLabel})",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = note.translatedTranscript,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fontFamilyForScript(transLang.scriptFamily)
                        )
                    )
                }

                if (note.effectiveSummary().isNotBlank()) {
                    Text(
                        text = "Summary",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = note.effectiveSummary(), style = MaterialTheme.typography.bodyMedium)
                }

                val extraFields = listOfNotNull(
                    note.patientObservation.takeIf { it.isNotBlank() }?.let { "Observation: $it" },
                    note.painOrDiscomfort.takeIf { it.isNotBlank() }?.let { "Pain / Symptoms: $it" },
                    note.careActivity.takeIf { it.isNotBlank() }?.let { "Care Activity: $it" },
                    note.questionsOrConcerns.takeIf { it.isNotBlank() }?.let { "Questions: $it" },
                    note.mentionedMedication.takeIf { it.isNotBlank() }?.let { "Medication Mentioned (Unverified): $it" },
                    note.mentionedFollowUp.takeIf { it.isNotBlank() }?.let { "Follow-Up Mentioned: $it" },
                    note.mentionedPrecautions.takeIf { it.isNotBlank() }?.let { "Precautions: $it" },
                    note.additionalNotes.takeIf { it.isNotBlank() }?.let { "Additional Notes: $it" }
                )
                extraFields.forEach { line ->
                    Text(text = line, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onSpeak) { Text("Listen") }
                TextButton(onClick = {
                    onDismiss()
                    onEdit()
                }) { Text("Edit") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onDismiss()
                onDelete()
            }) {
                Text("Delete", color = semantic.emergency)
            }
        }
    )
}

@Composable
fun EditSavedVoiceNoteDialog(
    note: VoiceNote,
    caregiverConsentEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (VoiceNote) -> Unit
) {
    var category by remember(note) { mutableStateOf(note.categoryEnum()) }
    var clinicianName by remember(note) { mutableStateOf(note.clinicianName) }
    var originalTranscript by remember(note) { mutableStateOf(note.originalTranscript) }
    var translatedTranscript by remember(note) { mutableStateOf(note.translatedTranscript) }
    var summary by remember(note) { mutableStateOf(note.summary.ifBlank { note.patientObservation }) }
    var observation by remember(note) { mutableStateOf(note.patientObservation) }
    var painOrDiscomfort by remember(note) { mutableStateOf(note.painOrDiscomfort) }
    var careActivity by remember(note) { mutableStateOf(note.careActivity) }
    var questionsOrConcerns by remember(note) { mutableStateOf(note.questionsOrConcerns) }
    var mentionedMedication by remember(note) { mutableStateOf(note.mentionedMedication) }
    var mentionedFollowUp by remember(note) { mutableStateOf(note.mentionedFollowUp) }
    var mentionedPrecautions by remember(note) { mutableStateOf(note.mentionedPrecautions) }
    var additionalNotes by remember(note) { mutableStateOf(note.additionalNotes) }
    var shared by remember(note) {
        mutableStateOf(note.sharedWithCaregiver && caregiverConsentEnabled && note.categoryEnum() == NoteCategory.PATIENT_NOTE)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${category.displayLabel}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (category == NoteCategory.DOCTOR_ADVICE) {
                    OutlinedTextField(
                        value = clinicianName,
                        onValueChange = { clinicianName = it },
                        label = { Text("Clinician Name (Optional)") }
                    )
                }
                OutlinedTextField(
                    value = originalTranscript,
                    onValueChange = { originalTranscript = it },
                    label = { Text("Original Transcript") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = translatedTranscript,
                    onValueChange = { translatedTranscript = it },
                    label = { Text("Translation") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Summary") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = observation,
                    onValueChange = { observation = it },
                    label = { Text("Observation") }
                )
                OutlinedTextField(
                    value = painOrDiscomfort,
                    onValueChange = { painOrDiscomfort = it },
                    label = { Text("Pain or Discomfort") }
                )
                OutlinedTextField(
                    value = careActivity,
                    onValueChange = { careActivity = it },
                    label = { Text("Care Activity") }
                )
                OutlinedTextField(
                    value = questionsOrConcerns,
                    onValueChange = { questionsOrConcerns = it },
                    label = { Text("Questions / Concerns") }
                )
                OutlinedTextField(
                    value = mentionedMedication,
                    onValueChange = { mentionedMedication = it },
                    label = { Text("Medication Mentioned (Unverified)") }
                )
                OutlinedTextField(
                    value = mentionedFollowUp,
                    onValueChange = { mentionedFollowUp = it },
                    label = { Text("Follow-Up Mentioned") }
                )
                OutlinedTextField(
                    value = mentionedPrecautions,
                    onValueChange = { mentionedPrecautions = it },
                    label = { Text("Precautions Mentioned") }
                )
                OutlinedTextField(
                    value = additionalNotes,
                    onValueChange = { additionalNotes = it },
                    label = { Text("Additional Notes") }
                )
                if (category == NoteCategory.PATIENT_NOTE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Share with caregiver")
                        Switch(
                            checked = shared,
                            enabled = caregiverConsentEnabled,
                            onCheckedChange = { shared = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        note.copy(
                            category = category.name,
                            clinicianName = clinicianName.trim(),
                            originalTranscript = originalTranscript.trim(),
                            translatedTranscript = translatedTranscript.trim(),
                            summary = summary.trim().ifBlank { observation.trim() },
                            patientObservation = observation.trim(),
                            painOrDiscomfort = painOrDiscomfort.trim(),
                            careActivity = careActivity.trim(),
                            questionsOrConcerns = questionsOrConcerns.trim(),
                            mentionedMedication = mentionedMedication.trim(),
                            mentionedFollowUp = mentionedFollowUp.trim(),
                            mentionedPrecautions = mentionedPrecautions.trim(),
                            additionalNotes = additionalNotes.trim(),
                            userConfirmed = true,
                            clinicianVerified = false,
                            sharedWithCaregiver = shared && caregiverConsentEnabled && category == NoteCategory.PATIENT_NOTE
                        )
                    )
                },
                enabled = originalTranscript.isNotBlank(),
                modifier = Modifier.testTag("voice_note_dialog_save_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
