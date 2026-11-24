package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.maps.ExternalMapLaunchResult
import com.example.data.maps.ExternalMapsLauncher
import com.example.data.maps.NearbyCareCategory
import com.example.data.maps.NearbyLocationMode
import com.example.data.maps.NearbyMapsUrlBuilder
import com.example.data.maps.NearbySearchRequest
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.components.LocalizationFallbackBanner
import com.example.ui.components.VoxCard
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.viewmodel.NearbyCareUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyCareScreen(
    language: VoxLanguage,
    nearbyState: NearbyCareUiState,
    onBack: () -> Unit,
    onSelectCategory: (NearbyCareCategory) -> Unit = {},
    onUpdateManualLocality: (String) -> Unit = {},
    onRequestCurrentLocation: () -> Unit = {},
    onOpenCategoryInMaps: ((NearbyCareCategory, NearbySearchRequest) -> ExternalMapLaunchResult)? = null
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current

    var permissionDeniedNotice by remember { mutableStateOf(false) }
    var localStatusMessage by remember { mutableStateOf<String?>(null) }

    var hasSystemCoarseLocation by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemCoarseLocation = granted
        if (granted) {
            permissionDeniedNotice = false
            onRequestCurrentLocation()
        } else {
            permissionDeniedNotice = true
        }
    }

    fun buildCurrentRequest(category: NearbyCareCategory): NearbySearchRequest {
        return NearbySearchRequest(
            category = category,
            locationMode = nearbyState.locationMode,
            manualLocality = nearbyState.manualLocality,
            latitude = nearbyState.userLatitude,
            longitude = nearbyState.userLongitude
        )
    }

    fun triggerExternalMapRedirect(category: NearbyCareCategory) {
        onSelectCategory(category)
        val request = buildCurrentRequest(category)
        val result = onOpenCategoryInMaps?.invoke(category, request)
            ?: ExternalMapsLauncher.launch(context, request)
        localStatusMessage = when (result) {
            is ExternalMapLaunchResult.OpenedGoogleMaps ->
                "Opening Google Maps for ${category.title}: \"${result.queryLabel}\""
            is ExternalMapLaunchResult.OpenedExternalFallback ->
                "Opening external maps or browser for ${category.title}: \"${result.queryLabel}\""
            is ExternalMapLaunchResult.LaunchFailed ->
                result.reason
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = strings.nearbyCareTitle,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nearby_back_button")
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
                    .testTag("nearby_care_list"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (VoxStringsProvider.get(language).fallbackLocalizationBanner != null) {
                    item {
                        LocalizationFallbackBanner(language = language)
                    }
                }

                // 1. Short description
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Find hospitals, clinics and pharmacies around you.",
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Choose a location option below, then tap a healthcare category or Open in Maps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. Search & Location Section (Current Location on-demand OR Manual city/area/locality)
                item {
                    VoxCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.testTag("nearby_location_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Search Location",
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.headingColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter a city, area, or locality — or tap Use Current Location for a one-time approximate position check (never tracked or saved).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = nearbyState.manualLocality,
                            onValueChange = { value ->
                                permissionDeniedNotice = false
                                onUpdateManualLocality(value)
                            },
                            label = { Text("City, area, or locality") },
                            placeholder = { Text("e.g. Indiranagar, Bengaluru") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (nearbyState.manualLocality.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onUpdateManualLocality("") },
                                        modifier = Modifier.testTag("nearby_locality_clear_button")
                                    ) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear locality")
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    triggerExternalMapRedirect(nearbyState.selectedCategory)
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nearby_locality_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                hasSystemCoarseLocation = granted
                                if (granted) {
                                    permissionDeniedNotice = false
                                    onRequestCurrentLocation()
                                } else {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("nearby_use_current_location_button")
                        ) {
                            if (nearbyState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (nearbyState.isLoading) {
                                    "Getting approximate location…"
                                } else {
                                    "Use Current Location"
                                }
                            )
                        }

                        if (permissionDeniedNotice) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = semantic.warningContainer,
                                border = BorderStroke(1.dp, semantic.warning),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nearby_permission_denied_banner")
                            ) {
                                Text(
                                    text = "Location permission was not granted. You can still search nearby care safely by typing your city, area, or locality above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onWarningContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        val previewQuery = NearbyMapsUrlBuilder.buildSearchQuery(
                            buildCurrentRequest(nearbyState.selectedCategory)
                        )
                        val activeCoords = if (
                            nearbyState.locationMode == NearbyLocationMode.CURRENT_LOCATION &&
                            nearbyState.userLatitude != null &&
                            nearbyState.userLongitude != null
                        ) {
                            String.format(
                                Locale.US,
                                " · Approx coordinates: %.4f, %.4f",
                                nearbyState.userLatitude,
                                nearbyState.userLongitude
                            )
                        } else {
                            ""
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantic.softBlueTint.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nearby_query_preview_pill")
                        ) {
                            Text(
                                text = "Search query: \"$previewQuery\"$activeCoords",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.onSoftBlue,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // 3. Three Primary Healthcare Category Cards
                item {
                    Text(
                        text = "Select Healthcare Category",
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.headingColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NearbyCareCategoryCard(
                            category = NearbyCareCategory.HOSPITALS,
                            icon = Icons.Rounded.LocalHospital,
                            selected = nearbyState.selectedCategory == NearbyCareCategory.HOSPITALS,
                            testTag = "nearby_category_hospitals",
                            onClick = { triggerExternalMapRedirect(NearbyCareCategory.HOSPITALS) }
                        )
                        NearbyCareCategoryCard(
                            category = NearbyCareCategory.CLINICS,
                            icon = Icons.Rounded.MedicalServices,
                            selected = nearbyState.selectedCategory == NearbyCareCategory.CLINICS,
                            testTag = "nearby_category_clinics",
                            onClick = { triggerExternalMapRedirect(NearbyCareCategory.CLINICS) }
                        )
                        NearbyCareCategoryCard(
                            category = NearbyCareCategory.PHARMACIES,
                            icon = Icons.Rounded.LocalPharmacy,
                            selected = nearbyState.selectedCategory == NearbyCareCategory.PHARMACIES,
                            testTag = "nearby_category_pharmacies",
                            onClick = { triggerExternalMapRedirect(NearbyCareCategory.PHARMACIES) }
                        )
                    }
                }

                // 4. Prominent Open in Maps CTA
                item {
                    Button(
                        onClick = { triggerExternalMapRedirect(nearbyState.selectedCategory) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("nearby_open_in_maps_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open ${nearbyState.selectedCategory.title} in Maps",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Launch feedback / error message
                val feedbackText = nearbyState.errorMessage ?: localStatusMessage ?: nearbyState.statusMessage
                if (!feedbackText.isNullOrBlank()) {
                    item {
                        val isError = !nearbyState.errorMessage.isNullOrBlank()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isError) semantic.warningContainer else semantic.softBlueTint,
                            border = BorderStroke(
                                1.dp,
                                if (isError) semantic.warning else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nearby_status_banner")
                        ) {
                            Text(
                                text = feedbackText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) semantic.onWarningContainer else semantic.onSoftBlue,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // 5. External Maps Redirection Disclosure Notice
                item {
                    VoxCard(
                        containerColor = semantic.softBlueTint.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.testTag("nearby_external_notice_card")
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = semantic.headingColor,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "You will be redirected to Google Maps or an installed maps app or web browser. Directions, opening hours, distances, and live place details are provided by the selected maps application.",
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
private fun NearbyCareCategoryCard(
    category: NearbyCareCategory,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val containerColor = if (selected) semantic.softBlueTint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else semantic.softBlueTint
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = category.title,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = semantic.headingColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "${category.title} selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open ${category.title} in Maps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
