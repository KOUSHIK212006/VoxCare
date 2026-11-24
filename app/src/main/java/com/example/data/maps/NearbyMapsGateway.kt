package com.example.data.maps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class NearbyCareCategory(
    val title: String,
    val subtitle: String,
    val urlKeyword: String
) {
    HOSPITALS(
        title = "Hospitals",
        subtitle = "Emergency care & inpatient medical centers",
        urlKeyword = "hospitals"
    ),
    CLINICS(
        title = "Clinics",
        subtitle = "Wound-care clinics & outpatient doctors",
        urlKeyword = "clinics"
    ),
    PHARMACIES(
        title = "Pharmacies",
        subtitle = "Medicines, dressings & sterile supplies",
        urlKeyword = "pharmacies"
    )
}

enum class NearbyLocationMode {
    CURRENT_LOCATION,
    MANUAL_LOCALITY
}

data class NearbySearchRequest(
    val category: NearbyCareCategory,
    val locationMode: NearbyLocationMode = NearbyLocationMode.MANUAL_LOCALITY,
    val manualLocality: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
)

sealed class ExternalMapLaunchResult {
    data class OpenedGoogleMaps(val url: String, val queryLabel: String) : ExternalMapLaunchResult()
    data class OpenedExternalFallback(val url: String, val queryLabel: String) : ExternalMapLaunchResult()
    data class LaunchFailed(val url: String, val reason: String) : ExternalMapLaunchResult()
}

object NearbyMapsUrlBuilder {

    fun buildSearchQuery(request: NearbySearchRequest): String {
        val locality = request.manualLocality.trim()
        return when {
            request.locationMode == NearbyLocationMode.MANUAL_LOCALITY && locality.isNotEmpty() -> {
                "${request.category.urlKeyword} near $locality"
            }
            request.locationMode == NearbyLocationMode.CURRENT_LOCATION &&
                request.latitude != null && request.longitude != null -> {
                val latFormatted = String.format(Locale.US, "%.6f", request.latitude)
                val lonFormatted = String.format(Locale.US, "%.6f", request.longitude)
                "${request.category.urlKeyword} near $latFormatted,$lonFormatted"
            }
            locality.isNotEmpty() -> {
                "${request.category.urlKeyword} near $locality"
            }
            else -> {
                "${request.category.urlKeyword} near me"
            }
        }
    }

    fun buildGoogleMapsSearchUrl(request: NearbySearchRequest): String {
        val encodedQuery = URLEncoder.encode(
            buildSearchQuery(request),
            StandardCharsets.UTF_8.name()
        )
        return "https://www.google.com/maps/search/?api=1&query=$encodedQuery"
    }

    fun buildGeoFallbackUri(request: NearbySearchRequest): Uri {
        val lat = request.latitude
        val lon = request.longitude
        return if (request.locationMode == NearbyLocationMode.CURRENT_LOCATION && lat != null && lon != null) {
            val latFormatted = String.format(Locale.US, "%.6f", lat)
            val lonFormatted = String.format(Locale.US, "%.6f", lon)
            Uri.parse("geo:$latFormatted,$lonFormatted?q=${Uri.encode(request.category.urlKeyword)}")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(buildSearchQuery(request))}")
        }
    }
}

object ExternalMapsLauncher {
    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    fun buildPreferredGoogleMapsIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildBrowserOrMapsFallbackIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun launch(context: Context, request: NearbySearchRequest): ExternalMapLaunchResult {
        val url = NearbyMapsUrlBuilder.buildGoogleMapsSearchUrl(request)
        val queryLabel = NearbyMapsUrlBuilder.buildSearchQuery(request)
        val packageManager = context.packageManager

        val googleMapsIntent = buildPreferredGoogleMapsIntent(url)
        if (googleMapsIntent.resolveActivity(packageManager) != null) {
            try {
                context.startActivity(googleMapsIntent)
                return ExternalMapLaunchResult.OpenedGoogleMaps(url = url, queryLabel = queryLabel)
            } catch (_: ActivityNotFoundException) {
                // Fall through cleanly to browser or alternative maps app
            } catch (_: SecurityException) {
                // Fall through cleanly to browser or alternative maps app
            }
        }

        val fallbackWebIntent = buildBrowserOrMapsFallbackIntent(url)
        if (fallbackWebIntent.resolveActivity(packageManager) != null) {
            try {
                context.startActivity(fallbackWebIntent)
                return ExternalMapLaunchResult.OpenedExternalFallback(url = url, queryLabel = queryLabel)
            } catch (_: ActivityNotFoundException) {
                // Fall through to geo intent attempt
            } catch (_: SecurityException) {
                // Fall through to geo intent attempt
            }
        }

        val geoIntent = Intent(Intent.ACTION_VIEW, NearbyMapsUrlBuilder.buildGeoFallbackUri(request)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (geoIntent.resolveActivity(packageManager) != null) {
            try {
                context.startActivity(geoIntent)
                return ExternalMapLaunchResult.OpenedExternalFallback(url = url, queryLabel = queryLabel)
            } catch (_: ActivityNotFoundException) {
                // Handled below
            } catch (_: SecurityException) {
                // Handled below
            }
        }

        return ExternalMapLaunchResult.LaunchFailed(
            url = url,
            reason = "No maps app or web browser was found on this device to open external directions."
        )
    }
}

/**
 * Architectural boundary separating the active External Maps Redirection implementation
 * from future in-app Google Maps SDK & Places API (New) integration.
 */
interface NearbyCareBackend {
    val isIntegratedMapEnabled: Boolean
    fun redirectToExternalMaps(context: Context, request: NearbySearchRequest): ExternalMapLaunchResult
    suspend fun loadIntegratedFacilities(request: NearbySearchRequest): Result<List<NearbyCareFacility>>
}

class ExternalMapsNearbyCareBackend : NearbyCareBackend {
    override val isIntegratedMapEnabled: Boolean = false

    override fun redirectToExternalMaps(
        context: Context,
        request: NearbySearchRequest
    ): ExternalMapLaunchResult = ExternalMapsLauncher.launch(context, request)

    override suspend fun loadIntegratedFacilities(
        request: NearbySearchRequest
    ): Result<List<NearbyCareFacility>> = Result.success(emptyList())
}

/**
 * Extension point reserved for future Google Maps SDK + Places API (New) integration
 * once a valid MAPS_API_KEY is explicitly provisioned.
 */
class FuturePlacesNearbyCareBackend(
    private val nearbyCareService: NearbyCareService
) : NearbyCareBackend {
    override val isIntegratedMapEnabled: Boolean
        get() = nearbyCareService.hasConfiguredMapsKey()

    override fun redirectToExternalMaps(
        context: Context,
        request: NearbySearchRequest
    ): ExternalMapLaunchResult = ExternalMapsLauncher.launch(context, request)

    override suspend fun loadIntegratedFacilities(
        request: NearbySearchRequest
    ): Result<List<NearbyCareFacility>> {
        val lat = request.latitude
        val lon = request.longitude
        if (!isIntegratedMapEnabled || lat == null || lon == null) {
            return Result.success(emptyList())
        }
        val filter = when (request.category) {
            NearbyCareCategory.HOSPITALS -> CareFacilityFilter.HOSPITALS
            NearbyCareCategory.CLINICS -> CareFacilityFilter.CLINICS
            NearbyCareCategory.PHARMACIES -> CareFacilityFilter.PHARMACIES
        }
        return nearbyCareService.searchNearbyFacilities(lat, lon, filter)
    }
}
