package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class DeviceGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val displayLabel: String
)

data class AddressSearchResult(
    val label: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double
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

fun formatCoordinatesLabel(latitude: Double, longitude: Double): String {
    return String.format(Locale.US, "GPS %.4f, %.4f", latitude, longitude)
}

fun calculateHaversineKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    val c = 2 * asin(sqrt(a).coerceIn(0.0, 1.0))
    return earthRadiusKm * c
}

fun openExternalMapsNavigation(context: Context, destination: String): Boolean {
    val trimmed = destination.trim()
    if (trimmed.isEmpty()) return false
    val encoded = Uri.encode(trimmed)
    val mapIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encoded&travelmode=driving")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(mapIntent)
        true
    }.getOrDefault(false)
}

@Suppress("MissingPermission")
fun observeDeviceGpsUpdates(
    context: Context,
    minTimeMs: Long = 5000L,
    minDistanceM: Float = 10f
): Flow<DeviceGpsFix> = callbackFlow {
    if (!hasLocationPermission(context)) {
        close()
        return@callbackFlow
    }
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (locationManager == null) {
        close()
        return@callbackFlow
    }
    val listener = LocationListener { loc ->
        val label = formatCoordinatesLabel(loc.latitude, loc.longitude)
        trySend(
            DeviceGpsFix(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy,
                displayLabel = label
            )
        )
    }
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

    providers.forEach { provider ->
        runCatching {
            locationManager.requestLocationUpdates(
                provider,
                minTimeMs,
                minDistanceM,
                listener,
                Looper.getMainLooper()
            )
        }
    }
    awaitClose {
        runCatching { locationManager.removeUpdates(listener) }
    }
}

suspend fun fetchDeviceGpsFix(context: Context): DeviceGpsFix? = withContext(Dispatchers.IO) {
    if (!hasLocationPermission(context)) return@withContext null

    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return@withContext null

    val location = getFreshOrLastLocation(context, locationManager) ?: return@withContext null
    val label = reverseGeocodeOrCoords(context, location.latitude, location.longitude)

    DeviceGpsFix(
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = location.accuracy,
        displayLabel = label
    )
}

@Suppress("MissingPermission")
private suspend fun getFreshOrLastLocation(
    context: Context,
    locationManager: LocationManager
): Location? {
    val providers = buildList {
        if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
        if (locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
            add(LocationManager.PASSIVE_PROVIDER)
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && providers.isNotEmpty()) {
        val preferred = providers.first()
        val fresh = withTimeoutOrNull(4000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    locationManager.getCurrentLocation(
                        preferred,
                        signal,
                        context.mainExecutor
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (fresh != null) return fresh
    }

    return providers.mapNotNull { provider ->
        try {
            locationManager.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }.minByOrNull { it.accuracy }
}

private suspend fun reverseGeocodeOrCoords(
    context: Context,
    latitude: Double,
    longitude: Double
): String {
    if (!Geocoder.isPresent()) return formatCoordinatesLabel(latitude, longitude)

    val geocoder = Geocoder(context, Locale("es", "MX"))
    val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    } else {
        try {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    if (address == null) return formatCoordinatesLabel(latitude, longitude)

    val street = listOfNotNull(address.thoroughfare, address.subThoroughfare)
        .joinToString(" ")
        .trim()
    val area = address.subLocality ?: address.locality ?: address.adminArea
    val combined = listOfNotNull(
        street.takeIf { it.isNotBlank() },
        area?.takeIf { it.isNotBlank() }
    ).joinToString(", ")

    return combined.ifBlank { formatCoordinatesLabel(latitude, longitude) }
}

suspend fun searchAddresses(
    context: Context,
    query: String,
    biasLat: Double = 0.0,
    biasLng: Double = 0.0,
    maxResults: Int = 5
): List<AddressSearchResult> = withContext(Dispatchers.IO) {
    val trimmed = query.trim()
    if (trimmed.length < 3 || !Geocoder.isPresent()) return@withContext emptyList()

    val geocoder = Geocoder(context, Locale("es", "MX"))
    val hasBias = isValidCoordinate(biasLat, biasLng)
    val delta = 0.35

    val rawList: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        withTimeoutOrNull(3500L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val listener = Geocoder.GeocodeListener { addresses ->
                        if (cont.isActive) cont.resume(addresses)
                    }
                    if (hasBias) {
                        geocoder.getFromLocationName(
                            trimmed,
                            maxResults,
                            (biasLat - delta).coerceAtLeast(-90.0),
                            (biasLng - delta).coerceAtLeast(-180.0),
                            (biasLat + delta).coerceAtMost(90.0),
                            (biasLng + delta).coerceAtMost(180.0),
                            listener
                        )
                    } else {
                        geocoder.getFromLocationName(trimmed, maxResults, listener)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } ?: emptyList()
    } else {
        try {
            @Suppress("DEPRECATION")
            if (hasBias) {
                geocoder.getFromLocationName(
                    trimmed,
                    maxResults,
                    (biasLat - delta).coerceAtLeast(-90.0),
                    (biasLng - delta).coerceAtLeast(-180.0),
                    (biasLat + delta).coerceAtMost(90.0),
                    (biasLng + delta).coerceAtMost(180.0)
                ) ?: emptyList()
            } else {
                geocoder.getFromLocationName(trimmed, maxResults) ?: emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    rawList.mapNotNull { addr ->
        if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
        val street = listOfNotNull(addr.thoroughfare, addr.subThoroughfare)
            .joinToString(" ")
            .trim()
        val label = street.ifBlank {
            addr.featureName?.takeIf { it.isNotBlank() }
                ?: addr.getAddressLine(0)?.substringBefore(",")?.trim().orEmpty()
        }
        val subtitle = listOfNotNull(
            addr.subLocality?.takeIf { it.isNotBlank() },
            addr.locality?.takeIf { it.isNotBlank() },
            addr.adminArea?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(", ")

        if (label.isBlank()) return@mapNotNull null
        AddressSearchResult(
            label = if (subtitle.isNotBlank() && !label.contains(subtitle, ignoreCase = true)) {
                "$label, ${addr.subLocality ?: addr.locality ?: ""}".trimEnd(',', ' ')
            } else {
                label
            },
            subtitle = subtitle.ifBlank { addr.getAddressLine(0).orEmpty() },
            latitude = addr.latitude,
            longitude = addr.longitude
        )
    }.distinctBy { "${it.label.lowercase()}_${(it.latitude * 1000).toInt()}" }
}
