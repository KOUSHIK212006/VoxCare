package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConditionPresets
import com.example.data.model.PatientCondition
import com.example.i18n.VoxLanguage
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.MultiConditionEditorSection
import com.example.ui.components.SearchableLanguagePickerSheet
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors

@Composable
fun OnboardingScreen(
    initialName: String,
    initialLanguage: VoxLanguage,
    onCompleteOnboarding: (
        patientName: String,
        ageRange: String,
        procedureType: String,
        language: VoxLanguage,
        caregiverName: String,
        caregiverPhone: String,
        caregiverRelation: String,
        consentHealthData: Boolean,
        consentCaregiverShare: Boolean,
        consentLocationMaps: Boolean
    ) -> Unit,
    onCompleteOnboardingWithConditions: ((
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
        conditions: List<PatientCondition>,
        conditionsSkipped: Boolean
    ) -> Unit)? = null
) {
    val semantic = LocalVoxSemanticColors.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedLanguage by rememberSaveable { mutableStateOf(initialLanguage) }
    var showLanguagePicker by rememberSaveable { mutableStateOf(false) }
    var patientName by rememberSaveable { mutableStateOf(initialName.trim()) }
    var ageRange by rememberSaveable { mutableStateOf("") }
    var procedureType by rememberSaveable { mutableStateOf("") }
    var conditionsJson by rememberSaveable { mutableStateOf("[]") }
    var conditionsSkipped by rememberSaveable { mutableStateOf(false) }
    val selectedConditions = remember(conditionsJson) { ConditionPresets.fromJson(conditionsJson) }

    var caregiverName by rememberSaveable { mutableStateOf("") }
    var caregiverPhone by rememberSaveable { mutableStateOf("") }
    var caregiverRelation by rememberSaveable { mutableStateOf("") }
    var consentHealthData by rememberSaveable { mutableStateOf(true) }
    var consentCaregiverShare by rememberSaveable { mutableStateOf(false) }
    var consentLocationMaps by rememberSaveable { mutableStateOf(false) }

    val totalSteps = 4

    val canAdvance = when (step) {
        1 -> patientName.isNotBlank()
        3 -> consentHealthData
        else -> true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VoxCare Setup",
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor
                )
                Text(
                    text = "Step ${step + 1} of $totalSteps",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (step + 1) / totalSteps.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = semantic.softBlueTint
            )

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (step) {
                    0 -> {
                        Image(
                            painter = painterResource(id = R.drawable.img_onboarding_care),
                            contentDescription = "Welcome to VoxCare home wound-care companion",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(156.dp)
                                .clip(RoundedCornerShape(24.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Text(
                            text = "Welcome to VoxCare",
                            style = MaterialTheme.typography.headlineMedium,
                            color = semantic.headingColor
                        )
                        Text(
                            text = "Choose your preferred language for spoken questions, Notes, and recovery guidance:",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LanguageSelectorRow(
                            selectedLanguage = selectedLanguage,
                            onSelectLanguage = { selectedLanguage = it },
                            onOpenAllLanguages = { showLanguagePicker = true }
                        )
                        LocalizationFallbackBanner(language = selectedLanguage)
                        VoxCard(containerColor = semantic.softBlueTint) {
                            Text(
                                text = "Includes an optional sample demo care plan so you can test voice Q&A, audio steps, Patient & Doctor Notes, and reminders before adding your own clinician instructions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.onSoftBlue
                            )
                        }
                    }

                    1 -> {
                        Text(
                            text = "Your Profile & Recovery Focus",
                            style = MaterialTheme.typography.headlineMedium,
                            color = semantic.headingColor
                        )
                        Text(
                            text = "Enter your name and optionally select zero, one, or multiple health focus areas.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = patientName,
                            onValueChange = { patientName = it },
                            label = { Text("Full Name (Required)") },
                            placeholder = { Text("Enter your name") },
                            isError = patientName.isBlank(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_patient_name_input")
                        )
                        OutlinedTextField(
                            value = ageRange,
                            onValueChange = { ageRange = it },
                            label = { Text("Age Group (Optional)") },
                            placeholder = { Text("e.g. 60-69") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_age_input")
                        )

                        MultiConditionEditorSection(
                            conditions = selectedConditions,
                            onConditionsChanged = { nextList ->
                                conditionsJson = ConditionPresets.toJson(nextList)
                                conditionsSkipped = false
                                procedureType = nextList.filter { it.active }
                                    .joinToString(" · ") { it.name.trim() }
                                    .take(120)
                            },
                            allowSkipButton = true,
                            onSkip = {
                                conditionsJson = "[]"
                                procedureType = ""
                                conditionsSkipped = true
                                if (patientName.isNotBlank()) {
                                    step += 1
                                }
                            }
                        )
                    }

                    2 -> {
                        Text(
                            text = "Caregiver Contact (Optional)",
                            style = MaterialTheme.typography.headlineMedium,
                            color = semantic.headingColor
                        )
                        Text(
                            text = "Optionally add a trusted family member or caregiver so you can contact them quickly or share selected notes later.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = caregiverName,
                            onValueChange = { caregiverName = it },
                            label = { Text("Caregiver Name") },
                            placeholder = { Text("Optional") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_caregiver_name_input")
                        )
                        OutlinedTextField(
                            value = caregiverPhone,
                            onValueChange = { caregiverPhone = it },
                            label = { Text("Caregiver Phone Number") },
                            placeholder = { Text("Optional") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_caregiver_phone_input")
                        )
                        OutlinedTextField(
                            value = caregiverRelation,
                            onValueChange = { caregiverRelation = it },
                            label = { Text("Relationship") },
                            placeholder = { Text("e.g., Family member, Nurse") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = {
                                caregiverName = ""
                                caregiverPhone = ""
                                caregiverRelation = ""
                                step += 1
                            },
                            modifier = Modifier.testTag("onboarding_skip_caregiver_button")
                        ) {
                            Text("Skip for now")
                        }
                    }

                    3 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PrivacyTip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Privacy & Safety Consent",
                                style = MaterialTheme.typography.headlineMedium,
                                color = semantic.headingColor
                            )
                        }
                        Text(
                            text = "VoxCare is a recovery companion—not a diagnostic tool. Review and choose your privacy consents below before saving records.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        ConsentToggleCard(
                            title = "Store my care plan, voice notes & journal (Required)",
                            subtitle = "Save your clinician-provided instructions, reminders, and notes privately under your account.",
                            checked = consentHealthData,
                            onCheckedChange = { consentHealthData = it },
                            testTag = "consent_health_data_checkbox"
                        )
                        ConsentToggleCard(
                            title = "Allow sharing selected notes with caregiver",
                            subtitle = "Lets you mark specific care journal or patient voice note entries as shared with your listed caregiver.",
                            checked = consentCaregiverShare,
                            onCheckedChange = { consentCaregiverShare = it },
                            testTag = "consent_caregiver_checkbox"
                        )
                        ConsentToggleCard(
                            title = "Use location for nearby hospitals & pharmacies",
                            subtitle = "Optional consent for Google Maps nearby healthcare search when you open Nearby Care.",
                            checked = consentLocationMaps,
                            onCheckedChange = { consentLocationMaps = it },
                            testTag = "consent_location_checkbox"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("onboarding_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (step < totalSteps - 1) {
                            step += 1
                        } else {
                            val cleanSummary = if (conditionsSkipped) "" else {
                                selectedConditions.filter { it.active }
                                    .joinToString(" · ") { it.name.trim() }
                                    .ifBlank { procedureType.trim() }
                            }
                            if (onCompleteOnboardingWithConditions != null) {
                                onCompleteOnboardingWithConditions(
                                    patientName.trim(),
                                    ageRange.trim(),
                                    cleanSummary,
                                    selectedLanguage,
                                    caregiverName.trim(),
                                    caregiverPhone.trim(),
                                    caregiverRelation.trim(),
                                    consentHealthData,
                                    consentCaregiverShare,
                                    consentLocationMaps,
                                    if (conditionsSkipped) emptyList() else selectedConditions,
                                    conditionsSkipped || selectedConditions.isEmpty()
                                )
                            } else {
                                onCompleteOnboarding(
                                    patientName.trim(),
                                    ageRange.trim(),
                                    cleanSummary,
                                    selectedLanguage,
                                    caregiverName.trim(),
                                    caregiverPhone.trim(),
                                    caregiverRelation.trim(),
                                    consentHealthData,
                                    consentCaregiverShare,
                                    consentLocationMaps
                                )
                            }
                        }
                    },
                    enabled = canAdvance,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(54.dp)
                        .testTag("onboarding_next_button")
                ) {
                    Text(
                        text = if (step < totalSteps - 1) "Continue" else "Start Recovery Hub",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = if (step < totalSteps - 1) {
                            Icons.AutoMirrored.Rounded.ArrowForward
                        } else {
                            Icons.Rounded.CheckCircle
                        },
                        contentDescription = null
                    )
                }
            }
        }
    }

    if (showLanguagePicker) {
        SearchableLanguagePickerSheet(
            title = "Select Language (23 supported)",
            selectedLanguage = selectedLanguage,
            onSelectLanguage = { selectedLanguage = it },
            onDismiss = { showLanguagePicker = false }
        )
    }
}

@Composable
private fun ConsentToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(18.dp)
            ),
        onClick = { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = semantic.headingColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
