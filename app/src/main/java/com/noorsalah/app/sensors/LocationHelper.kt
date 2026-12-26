package com.noorsalah.app.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.noorsalah.app.data.CalculationMethod
import com.noorsalah.app.data.CityPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val zoneId: String = ZoneId.systemDefault().id,
    val recommendedMethod: CalculationMethod? = null
)

object LocationHelper {

    val popularCities: List<CityPreset> = listOf(
        CityPreset("New York", "USA", 40.7128, -74.0060, "America/New_York", CalculationMethod.ISNA),
        CityPreset("Chicago", "USA", 41.8781, -87.6298, "America/Chicago", CalculationMethod.ISNA),
        CityPreset("Dearborn", "USA", 42.3223, -83.1763, "America/Detroit", CalculationMethod.ISNA),
        CityPreset("Houston", "USA", 29.7604, -95.3698, "America/Chicago", CalculationMethod.ISNA),
        CityPreset("Los Angeles", "USA", 34.0522, -118.2437, "America/Los_Angeles", CalculationMethod.ISNA),
        CityPreset("Toronto", "Canada", 43.6532, -79.3832, "America/Toronto", CalculationMethod.ISNA),
        CityPreset("London", "UK", 51.5074, -0.1278, "Europe/London", CalculationMethod.MWL),
        CityPreset("Birmingham", "UK", 52.4862, -1.8904, "Europe/London", CalculationMethod.MWL),
        CityPreset("Paris", "France", 48.8566, 2.3522, "Europe/Paris", CalculationMethod.MWL),
        CityPreset("Istanbul", "Turkey", 41.0082, 28.9784, "Europe/Istanbul", CalculationMethod.MWL),
        CityPreset("Makkah", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("Madinah", "Saudi Arabia", 24.4672, 39.6111, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
        CityPreset("Dubai", "UAE", 25.2048, 55.2708, "Asia/Dubai", CalculationMethod.UMM_AL_QURA),
        CityPreset("Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo", CalculationMethod.EGYPTIAN),
        CityPreset("Karachi", "Pakistan", 24.8607, 67.0011, "Asia/Karachi", CalculationMethod.KARACHI),
        CityPreset("Lahore", "Pakistan", 31.5204, 74.3587, "Asia/Karachi", CalculationMethod.KARACHI),
        CityPreset("Dhaka", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka", CalculationMethod.KARACHI),
        CityPreset("Delhi", "India", 28.6139, 77.2090, "Asia/Kolkata", CalculationMethod.KARACHI),
        CityPreset("Kuala Lumpur", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur", CalculationMethod.MWL),
        CityPreset("Jakarta", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta", CalculationMethod.MWL),
        CityPreset("Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney", CalculationMethod.MWL)
    )

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Fetches a fresh live GPS/Network fix, falling back to the best cached location.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): ResolvedLocation? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null

        val liveLocation = requestFreshLocation(context, manager) ?: getBestLastKnown(manager)
        val found = liveLocation ?: return null

        val label = resolveCityLabel(context, found.latitude, found.longitude)
        return ResolvedLocation(
            latitude = found.latitude,
            longitude = found.longitude,
            label = label,
            zoneId = ZoneId.systemDefault().id,
            recommendedMethod = recommendedMethodFor(found.latitude, found.longitude)
        )
    }

    /**
     * Searches offline city presets first, then queries Android's Geocoder for any city/ZIP/address.
     */
    suspend fun searchLocationByName(context: Context, rawQuery: String): ResolvedLocation? {
        val query = rawQuery.trim()
        if (query.isEmpty()) return null

        // Check exact or close preset match first (carries exact timezone)
        val preset = popularCities.firstOrNull {
            it.name.equals(query, ignoreCase = true) ||
                it.label.equals(query, ignoreCase = true)
        }
        if (preset != null) {
            return ResolvedLocation(
                latitude = preset.latitude,
                longitude = preset.longitude,
                label = preset.label,
                zoneId = preset.zoneId,
                recommendedMethod = preset.recommendedMethod
            )
        }

        // Fall back to Android Geocoder for any town, address, or ZIP code worldwide
        val geocoded = withContext(Dispatchers.IO) {
            runCatching { geocodeName(context, query) }.getOrNull()
        }
        if (geocoded != null) {
            val label = formatAddressLabel(geocoded, geocoded.latitude, geocoded.longitude)
            return ResolvedLocation(
                latitude = geocoded.latitude,
                longitude = geocoded.longitude,
                label = label,
                zoneId = ZoneId.systemDefault().id,
                recommendedMethod = recommendedMethodFor(geocoded.latitude, geocoded.longitude)
            )
        }

        // Partial offline fallback
        val partial = popularCities.firstOrNull {
            it.name.contains(query, ignoreCase = true) ||
                it.country.contains(query, ignoreCase = true)
        } ?: return null

        return ResolvedLocation(
            latitude = partial.latitude,
            longitude = partial.longitude,
            label = partial.label,
            zoneId = partial.zoneId,
            recommendedMethod = partial.recommendedMethod
        )
    }

    fun recommendedMethodFor(lat: Double, lon: Double): CalculationMethod {
        return when {
            // North America
            lat in 15.0..72.0 && lon in -170.0..-50.0 -> CalculationMethod.ISNA
            // Arabian Peninsula
            lat in 12.0..32.5 && lon in 34.0..60.0 -> CalculationMethod.UMM_AL_QURA
            // Egypt & North Africa
            lat in 21.0..33.0 && lon in 24.0..35.0 -> CalculationMethod.EGYPTIAN
            // South Asia (Pakistan, India, Bangladesh)
            lat in 6.0..37.5 && lon in 60.5..97.0 -> CalculationMethod.KARACHI
            else -> CalculationMethod.MWL
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocation(context: Context, manager: LocationManager): Location? {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        for (provider in candidates) {
            val fix = withTimeoutOrNull(7_000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancellation = CancellationSignal()
                    cont.invokeOnCancellation { cancellation.cancel() }
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(
                            manager,
                            provider,
                            cancellation,
                            ContextCompat.getMainExecutor(context)
                        ) { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (fix != null) return fix
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnown(manager: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best
    }

    private suspend fun resolveCityLabel(context: Context, lat: Double, lon: Double): String {
        val address = withContext(Dispatchers.IO) {
            runCatching { reverseGeocode(context, lat, lon) }.getOrNull()
        }
        return if (address != null) {
            formatAddressLabel(address, lat, lon)
        } else {
            String.format(Locale.US, "%.2f°, %.2f°", lat, lon)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocode(context: Context, lat: Double, lon: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            }
        } else {
            geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun geocodeName(context: Context, query: String): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(5_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(query, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            }
        } else {
            geocoder.getFromLocationName(query, 1)?.firstOrNull()
        }
    }

    private fun formatAddressLabel(addr: Address, lat: Double, lon: Double): String {
        val parts = listOfNotNull(
            addr.locality ?: addr.subAdminArea ?: addr.featureName,
            addr.adminArea ?: addr.countryName
        ).distinct()
        return if (parts.isNotEmpty()) {
            parts.joinToString(", ")
        } else {
            String.format(Locale.US, "%.2f°, %.2f°", lat, lon)
        }
    }
}
