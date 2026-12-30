package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.AppLanguage
import com.example.domain.CityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

sealed interface LocationFetchResult {
    data class Success(val latitude: Double, val longitude: Double, val accuracyMeters: Float) : LocationFetchResult
    data object PermissionDenied : LocationFetchResult
    data object ProvidersDisabled : LocationFetchResult
    data object Unavailable : LocationFetchResult
}

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    fun hasFineLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Fetches a real fresh location fix with clean provider selection (Fused / GPS / Network),
     * falling back to the freshest cached fix if live fix times out.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context, timeoutMs: Long = 10_000L): LocationFetchResult {
        if (!hasLocationPermission(context)) return LocationFetchResult.PermissionDenied

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationFetchResult.Unavailable

        val hasFine = hasFineLocationPermission(context)
        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (hasFine) {
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
        }

        val enabledProviders = candidateProviders.filter { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }

        val lastKnown = getBestLastKnownLocation(lm, hasFine)
        // If we have a very fresh cached fix (< 5 min old), return immediately for snappy UX
        val nowMs = System.currentTimeMillis()
        if (lastKnown != null && (nowMs - lastKnown.time) in 0L..(5 * 60 * 1000L)) {
            return LocationFetchResult.Success(lastKnown.latitude, lastKnown.longitude, lastKnown.accuracy)
        }

        if (enabledProviders.isEmpty()) {
            return if (lastKnown != null) {
                LocationFetchResult.Success(lastKnown.latitude, lastKnown.longitude, lastKnown.accuracy)
            } else {
                LocationFetchResult.ProvidersDisabled
            }
        }

        // Request live fix across enabled providers (prefer first responding accurate fix)
        val freshFix = withTimeoutOrNull(timeoutMs) {
            requestFreshFixFromProviders(context, lm, enabledProviders)
        }

        val chosen = freshFix ?: lastKnown
        return if (chosen != null) {
            LocationFetchResult.Success(chosen.latitude, chosen.longitude, chosen.accuracy)
        } else {
            LocationFetchResult.Unavailable
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshFixFromProviders(
        context: Context,
        lm: LocationManager,
        providers: List<String>
    ): Location? = suspendCancellableCoroutine { cont ->
        var completed = false
        val signals = mutableListOf<CancellationSignal>()
        val listeners = mutableListOf<LocationListener>()

        fun finish(loc: Location?) {
            if (completed) return
            completed = true
            signals.forEach { runCatching { it.cancel() } }
            listeners.forEach { runCatching { lm.removeUpdates(it) } }
            if (cont.isActive) cont.resume(loc)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var remaining = providers.size
            val executor = ContextCompat.getMainExecutor(context)
            providers.forEach { provider ->
                val signal = CancellationSignal()
                signals += signal
                runCatching {
                    lm.getCurrentLocation(provider, signal, executor) { loc ->
                        if (loc != null) {
                            finish(loc)
                        } else {
                            remaining--
                            if (remaining <= 0) finish(null)
                        }
                    }
                }.onFailure {
                    remaining--
                    if (remaining <= 0) finish(null)
                }
            }
        } else {
            var registered = 0
            providers.forEach { provider ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        finish(location)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                listeners += listener
                runCatching {
                    lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    registered++
                }
            }
            if (registered == 0) finish(null)
        }

        cont.invokeOnCancellation {
            signals.forEach { runCatching { it.cancel() } }
            listeners.forEach { runCatching { lm.removeUpdates(it) } }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(lm: LocationManager, hasFine: Boolean): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val candidates = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }
        // Prefer freshest fix, breaking ties by better accuracy
        return candidates.maxWithOrNull(
            compareBy<Location> { it.time / 60_000L }.thenByDescending { -it.accuracy }
        )
    }

    /**
     * Reverse-geocodes exact coordinates to a human-readable city/region name while ALWAYS preserving
     * the true GPS (latitude, longitude) so Open-Meteo returns accurate local weather.
     */
    suspend fun reverseGeocodeCity(
        context: Context,
        latitude: Double,
        longitude: Double,
        language: AppLanguage = AppLanguage.RU
    ): CityOption = withContext(Dispatchers.IO) {
        val fallbackRegion = if (language == AppLanguage.EN) "By location" else "По геолокации"
        val geocoded = if (Geocoder.isPresent()) {
            val geocoder = Geocoder(context, Locale.forLanguageTag(language.bcp47))
            fetchAddress(geocoder, latitude, longitude)
        } else null

        if (geocoded != null) {
            val cityName = listOfNotNull(
                geocoded.locality,
                geocoded.subAdminArea,
                geocoded.adminArea,
                geocoded.featureName?.takeIf { it.length > 2 && it.any(Char::isLetter) }
            ).firstOrNull { it.isNotBlank() }

            val region = listOfNotNull(
                geocoded.adminArea?.takeIf { it != cityName },
                geocoded.countryName
            ).filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")
                .ifBlank { fallbackRegion }

            if (!cityName.isNullOrBlank()) {
                return@withContext CityOption(
                    name = cityName,
                    region = region,
                    latitude = latitude,
                    longitude = longitude
                )
            }
        }

        // Only reuse a preset label if we are genuinely inside that city (~25 km),
        // and ALWAYS keep the real GPS latitude/longitude.
        val nearbyPreset = CityOption.presets.minByOrNull { city ->
            val dLat = city.latitude - latitude
            val dLon = city.longitude - longitude
            dLat * dLat + dLon * dLon
        }?.takeIf { city ->
            val dLat = city.latitude - latitude
            val dLon = city.longitude - longitude
            (dLat * dLat + dLon * dLon) < 0.05
        }

        if (nearbyPreset != null) {
            CityOption(
                name = nearbyPreset.name,
                region = nearbyPreset.region,
                latitude = latitude,
                longitude = longitude
            )
        } else {
            CityOption(
                name = String.format(Locale.US, "%.2f°, %.2f°", latitude, longitude),
                region = fallbackRegion,
                latitude = latitude,
                longitude = longitude
            )
        }
    }

    private suspend fun fetchAddress(
        geocoder: Geocoder,
        latitude: Double,
        longitude: Double
    ): Address? = withTimeoutOrNull(4_000L) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }
                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }.getOrNull()
        }
    }
}
