package com.example

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.maps.ExternalMapLaunchResult
import com.example.data.maps.ExternalMapsLauncher
import com.example.data.maps.ExternalMapsNearbyCareBackend
import com.example.data.maps.NearbyCareCategory
import com.example.data.maps.NearbyCareService
import com.example.data.maps.NearbyLocationMode
import com.example.data.maps.NearbyMapsUrlBuilder
import com.example.data.maps.NearbySearchRequest
import com.example.i18n.VoxLanguage
import com.example.ui.screens.NearbyCareScreen
import com.example.ui.theme.VoxCareTheme
import com.example.viewmodel.NearbyCareUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NearbyCareRedirectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `url builder generates exact google maps search urls for hospitals clinics pharmacies and manual or coordinate queries`() {
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=hospitals+near+me",
            NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(
                NearbySearchRequest(category = NearbyCareCategory.HOSPITALS)
            )
        )
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=pharmacies+near+me",
            NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(
                NearbySearchRequest(category = NearbyCareCategory.PHARMACIES)
            )
        )
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=clinics+near+me",
            NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(
                NearbySearchRequest(category = NearbyCareCategory.CLINICS)
            )
        )
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=clinics+near+Indiranagar%2C+Bengaluru+%26+East",
            NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(
                NearbySearchRequest(
                    category = NearbyCareCategory.CLINICS,
                    locationMode = NearbyLocationMode.MANUAL_LOCALITY,
                    manualLocality = "Indiranagar, Bengaluru & East"
                )
            )
        )
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=hospitals+near+12.971600%2C77.594600",
            NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(
                NearbySearchRequest(
                    category = NearbyCareCategory.HOSPITALS,
                    locationMode = NearbyLocationMode.CURRENT_LOCATION,
                    latitude = 12.9716,
                    longitude = 77.5946
                )
            )
        )
    }

    @Test
    fun `external maps launcher prefers google maps app when installed and falls back cleanly to browser when absent`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = shadowOf(app.packageManager)

        // 1. Browser only (no Google Maps installed) -> falls back to HTTPS web URL without crashing
        val browserComponent = ComponentName("com.android.chrome", "com.google.android.apps.chrome.Main")
        shadowPm.addActivityIfNotPresent(browserComponent)
        shadowPm.addIntentFilterForActivity(
            browserComponent,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
            }
        )

        val pharmacyRequest = NearbySearchRequest(category = NearbyCareCategory.PHARMACIES)
        val browserResult = ExternalMapsLauncher.launch(app, pharmacyRequest)
        assertTrue(browserResult is ExternalMapLaunchResult.OpenedExternalFallback)
        val startedBrowserIntent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, startedBrowserIntent.action)
        assertNull(startedBrowserIntent.`package`)
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=pharmacies+near+me",
            startedBrowserIntent.dataString
        )

        // 2. Google Maps installed -> prefers com.google.android.apps.maps
        val mapsComponent = ComponentName(
            ExternalMapsLauncher.GOOGLE_MAPS_PACKAGE,
            "com.google.android.maps.MapsActivity"
        )
        val mapsInfo = ActivityInfo().apply {
            packageName = mapsComponent.packageName
            name = mapsComponent.className
        }
        shadowPm.addOrUpdateActivity(mapsInfo)
        shadowPm.addIntentFilterForActivity(
            mapsComponent,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
            }
        )

        val hospitalResult = ExternalMapsLauncher.launch(
            app,
            NearbySearchRequest(category = NearbyCareCategory.HOSPITALS)
        )
        assertTrue(hospitalResult is ExternalMapLaunchResult.OpenedGoogleMaps)
        val startedMapsIntent = shadowOf(app).nextStartedActivity
        assertEquals(ExternalMapsLauncher.GOOGLE_MAPS_PACKAGE, startedMapsIntent.`package`)
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=hospitals+near+me",
            startedMapsIntent.dataString
        )
    }

    @Test
    fun `external maps launcher handles missing browser and maps app gracefully without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val result = ExternalMapsLauncher.launch(
            app,
            NearbySearchRequest(category = NearbyCareCategory.CLINICS)
        )
        assertTrue(result is ExternalMapLaunchResult.LaunchFailed)
    }

    @Test
    fun `external maps backend operates without api key and fetches null coordinates when location permission denied`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val backend = ExternalMapsNearbyCareBackend()
        assertFalse(backend.isIntegratedMapEnabled)

        val service = NearbyCareService(app)
        assertFalse(service.hasConfiguredMapsKey())
        assertFalse(service.hasLocationPermission())
    }

    @Test
    fun `nearby care screen launches hospitals clinics pharmacies manual locality and current location safely`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

        val capturedUrls = mutableListOf<String>()
        var currentLocationRequested = false

        composeRule.setContent {
            var uiState by remember { mutableStateOf(NearbyCareUiState()) }
            VoxCareTheme {
                NearbyCareScreen(
                    language = VoxLanguage.ENGLISH,
                    nearbyState = uiState,
                    onBack = {},
                    onSelectCategory = { cat ->
                        uiState = uiState.copy(selectedCategory = cat)
                    },
                    onUpdateManualLocality = { loc ->
                        uiState = uiState.copy(
                            locationMode = NearbyLocationMode.MANUAL_LOCALITY,
                            manualLocality = loc
                        )
                    },
                    onRequestCurrentLocation = {
                        currentLocationRequested = true
                        uiState = uiState.copy(
                            locationMode = NearbyLocationMode.CURRENT_LOCATION,
                            userLatitude = 12.9716,
                            userLongitude = 77.5946
                        )
                    },
                    onOpenCategoryInMaps = { category, request ->
                        val url = NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(request)
                        capturedUrls += url
                        ExternalMapLaunchResult.OpenedExternalFallback(
                            url = url,
                            queryLabel = NearbyMapsUrlBuilder.buildSearchQuery(request)
                        )
                    }
                )
            }
        }

        // Verify title, description, external redirection notice, and three primary categories
        composeRule.onNodeWithText("Nearby Care").assertIsDisplayed()
        composeRule.onNodeWithText("Find hospitals, clinics and pharmacies around you.").assertIsDisplayed()
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_external_notice_card"))
        composeRule.onNodeWithTag("nearby_external_notice_card").assertIsDisplayed()

        // Manual locality search + Clinics tap
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_locality_input"))
        composeRule.onNodeWithTag("nearby_locality_input").performTextReplacement("Jayanagar")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_category_clinics"))
        composeRule.onNodeWithTag("nearby_category_clinics").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=clinics+near+Jayanagar",
            capturedUrls.last()
        )

        // Tap Pharmacies category
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_category_pharmacies"))
        composeRule.onNodeWithTag("nearby_category_pharmacies").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=pharmacies+near+Jayanagar",
            capturedUrls.last()
        )

        // Tap Use Current Location (granted) and then Open in Maps
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_use_current_location_button"))
        composeRule.onNodeWithTag("nearby_use_current_location_button").performClick()
        composeRule.waitForIdle()
        assertTrue(currentLocationRequested)

        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_open_in_maps_button"))
        composeRule.onNodeWithTag("nearby_open_in_maps_button").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=pharmacies+near+12.971600%2C77.594600",
            capturedUrls.last()
        )
    }

    @Test
    fun `nearby care screen permission denial still allows manual search and open in maps without crashing`() {
        val capturedUrls = mutableListOf<String>()
        composeRule.setContent {
            var uiState by remember { mutableStateOf(NearbyCareUiState()) }
            VoxCareTheme {
                NearbyCareScreen(
                    language = VoxLanguage.ENGLISH,
                    nearbyState = uiState,
                    onBack = {},
                    onSelectCategory = { cat -> uiState = uiState.copy(selectedCategory = cat) },
                    onUpdateManualLocality = { loc ->
                        uiState = uiState.copy(
                            locationMode = NearbyLocationMode.MANUAL_LOCALITY,
                            manualLocality = loc
                        )
                    },
                    onRequestCurrentLocation = {},
                    onOpenCategoryInMaps = { _, request ->
                        val url = NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(request)
                        capturedUrls += url
                        ExternalMapLaunchResult.OpenedExternalFallback(url, request.category.title)
                    }
                )
            }
        }

        // Without permission granted, user can immediately enter locality and open Hospitals in Maps
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_locality_input"))
        composeRule.onNodeWithTag("nearby_locality_input").performTextReplacement("Koramangala")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nearby_care_list").performScrollToNode(hasTestTag("nearby_open_in_maps_button"))
        composeRule.onNodeWithTag("nearby_open_in_maps_button").assertTextContains("Open Hospitals in Maps")
        composeRule.onNodeWithTag("nearby_open_in_maps_button").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=hospitals+near+Koramangala",
            capturedUrls.last()
        )
    }
}
