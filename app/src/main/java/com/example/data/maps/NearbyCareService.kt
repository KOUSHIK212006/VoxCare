package com.example.data.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "NearbyCareService"

enum class CareFacilityFilter(val label: String, val placeTypes: List<String>, val searchQuery: String) {
    ALL("All Care", listOf("hospital", "doctor", "pharmacy"), "hospital clinic pharmacy"),
    HOSPITALS("Hospitals", listOf("hospital"), "hospital"),
    CLINICS("Clinics", listOf("doctor", "medical_lab"), "medical clinic"),
    PHARMACIES("Pharmacies", listOf("pharmacy"), "pharmacy")
}

data class NearbyCareFacility(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int,
    val openNow: Boolean?,
    val mapsUri: String?
)

@JsonClass(generateAdapter = true)
data class PlacesNearbyRequest(
    val includedTypes: List<String>,
    val maxResultCount: Int = 12,
    val locationRestriction: LocationRestriction
)

@JsonClass(generateAdapter = true)
data class LocationRestriction(
    val circle: LocationCircle
)

@JsonClass(generateAdapter = true)
data class LocationCircle(
    val center: LatLngPoint,
    val radius: Double = 5000.0
)

@JsonClass(generateAdapter = true)
data class LatLngPoint(
    val latitude: Double,
    val longitude: Double
)

@JsonClass(generateAdapter = true)
data class PlacesNearbyResponse(
    val places: List<PlaceItem>? = null
)

@JsonClass(generateAdapter = true)
data class PlaceItem(
    val id: String? = null,
    val displayName: LocalizedText? = null,
    val formattedAddress: String? = null,
    val location: LatLngPoint? = null,
    val googleMapsUri: String? = null,
    val primaryTypeDisplayName: LocalizedText? = null,
    val currentOpeningHours: OpeningHours? = null
)

@JsonClass(generateAdapter = true)
data class LocalizedText(
    val text: String? = null
)

@JsonClass(generateAdapter = true)
data class OpeningHours(
    val openNow: Boolean? = null
)

interface GooglePlacesApi {
    @POST("v1/places:searchNearby")
    suspend fun searchNearby(
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = "places.id,places.displayName,places.formattedAddress,places.location,places.googleMapsUri,places.primaryTypeDisplayName,places.currentOpeningHours.openNow",
        @Body body: PlacesNearbyRequest
    ): PlacesNearbyResponse
}

class NearbyCareService(context: Context) {
    private val appContext = context.applicationContext
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(appContext)

    private val placesApi: GooglePlacesApi by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val logging = HttpLoggingInterceptor().apply {
            level = if (com.example.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
        Retrofit.Builder()
            .baseUrl("https://places.googleapis.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GooglePlacesApi::class.java)
    }

    fun hasConfiguredMapsKey(): Boolean {
        val key = BuildConfig.MAPS_API_KEY
        return key.isNotBlank() && key != "YOUR_GOOGLE_MAPS_API_KEY"
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Single-shot approximate location retrieval (never starts continuous tracking or persists history).
     * Returns null immediately if permission has not been granted.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Location? {
        if (!hasLocationPermission()) return null
        val fused = try {
            val cts = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                cts.token
            ).await() ?: fusedLocationClient.lastLocation.await()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read FusedLocationProviderClient location", e)
            null
        }
        if (fused != null) return fused

        return try {
            val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return null
            val candidates = listOfNotNull(
                runCatching { manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
                runCatching { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
                runCatching { manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) }.getOrNull()
            )
            candidates.maxByOrNull { it.time }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read LocationManager last known location", e)
            null
        }
    }

    suspend fun searchNearbyFacilities(
        latitude: Double,
        longitude: Double,
        filter: CareFacilityFilter
    ): Result<List<NearbyCareFacility>> {
        if (!hasConfiguredMapsKey()) {
            return Result.success(emptyList())
        }
        return try {
            val request = PlacesNearbyRequest(
                includedTypes = filter.placeTypes,
                maxResultCount = 12,
                locationRestriction = LocationRestriction(
                    circle = LocationCircle(
                        center = LatLngPoint(latitude, longitude),
                        radius = 6000.0
                    )
                )
            )
            val response = placesApi.searchNearby(
                apiKey = BuildConfig.MAPS_API_KEY,
                body = request
            )
            val mapped = response.places.orEmpty().mapNotNull { item ->
                val loc = item.location ?: return@mapNotNull null
                val name = item.displayName?.text ?: return@mapNotNull null
                val dist = haversineMeters(latitude, longitude, loc.latitude, loc.longitude)
                NearbyCareFacility(
                    id = item.id ?: name,
                    name = name,
                    categoryLabel = item.primaryTypeDisplayName?.text ?: filter.label,
                    address = item.formattedAddress ?: "Address unavailable",
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    distanceMeters = dist,
                    openNow = item.currentOpeningHours?.openNow,
                    mapsUri = item.googleMapsUri
                )
            }.sortedBy { it.distanceMeters }
            Result.success(mapped)
        } catch (e: Exception) {
            Log.e(TAG, "Google Places searchNearby failed", e)
            Result.failure(e)
        }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val earthRadius = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (earthRadius * c).roundToInt()
    }

    companion object {
        fun openGoogleMapsSearchIntent(
            context: Context,
            query: String,
            latitude: Double?,
            longitude: Double?
        ): ExternalMapLaunchResult {
            val category = when {
                query.contains("pharmacy", ignoreCase = true) || query.contains("pharmacies", ignoreCase = true) ->
                    NearbyCareCategory.PHARMACIES
                query.contains("clinic", ignoreCase = true) || query.contains("doctor", ignoreCase = true) ->
                    NearbyCareCategory.CLINICS
                else -> NearbyCareCategory.HOSPITALS
            }
            val request = NearbySearchRequest(
                category = category,
                locationMode = if (latitude != null && longitude != null) {
                    NearbyLocationMode.CURRENT_LOCATION
                } else {
                    NearbyLocationMode.MANUAL_LOCALITY
                },
                latitude = latitude,
                longitude = longitude
            )
            return ExternalMapsLauncher.launch(context, request)
        }

        fun openDirectionsIntent(context: Context, facility: NearbyCareFacility) {
            val uri = if (!facility.mapsUri.isNullOrBlank()) {
                Uri.parse(facility.mapsUri)
            } else {
                Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${facility.latitude},${facility.longitude}")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
