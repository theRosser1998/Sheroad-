package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

data class RoutePoint(
    val latitude: Double,
    val longitude: Double
)

data class StreetRouteResult(
    val points: List<RoutePoint>,
    val distanceKm: Double,
    val durationMin: Int,
    val isStreetRoute: Boolean
)

/**
 * Decodes a Google/OSRM encoded polyline string (precision 1e-5) into latitude/longitude points.
 */
fun decodePolyline(encoded: String): List<RoutePoint> {
    if (encoded.isBlank()) return emptyList()
    val result = ArrayList<RoutePoint>()
    var index = 0
    val len = encoded.length
    var lat = 0
    var lng = 0

    while (index < len) {
        var b: Int
        var shift = 0
        var deltaLat = 0
        do {
            if (index >= len) return result
            b = encoded[index++].code - 63
            deltaLat = deltaLat or ((b and 0x1f) shl shift)
            shift += 5
        } while (b >= 0x20)
        lat += if ((deltaLat and 1) != 0) (deltaLat shr 1).inv() else (deltaLat shr 1)

        shift = 0
        var deltaLng = 0
        do {
            if (index >= len) return result
            b = encoded[index++].code - 63
            deltaLng = deltaLng or ((b and 0x1f) shl shift)
            shift += 5
        } while (b >= 0x20)
        lng += if ((deltaLng and 1) != 0) (deltaLng shr 1).inv() else (deltaLng shr 1)

        val dLat = lat / 1e5
        val dLng = lng / 1e5
        if (dLat in -90.0..90.0 && dLng in -180.0..180.0) {
            result.add(RoutePoint(dLat, dLng))
        }
    }
    return result
}

fun buildFallbackRoute(waypoints: List<RoutePoint>): StreetRouteResult {
    if (waypoints.size < 2) {
        return StreetRouteResult(waypoints, distanceKm = 0.0, durationMin = 0, isStreetRoute = false)
    }
    var rawKm = 0.0
    for (i in 0 until waypoints.lastIndex) {
        val a = waypoints[i]
        val b = waypoints[i + 1]
        rawKm += calculateHaversineKm(a.latitude, a.longitude, b.latitude, b.longitude)
    }
    // Apply urban road factor (~1.28x) over straight-line Haversine distance
    val roadKm = ((rawKm * 1.28) * 10.0).roundToInt() / 10.0
    val durationMin = (roadKm * 3.1).roundToInt().coerceIn(5, 90)
    return StreetRouteResult(
        points = waypoints,
        distanceKm = roadKm.coerceAtLeast(0.5),
        durationMin = durationMin,
        isStreetRoute = false
    )
}

/**
 * Fetches a real street-following driving route (including optional intermediate stop) via OSRM.
 * Falls back cleanly to Haversine road estimate if unreachable or offline.
 */
suspend fun fetchStreetRoute(
    pickup: RoutePoint,
    destination: RoutePoint,
    extraStop: RoutePoint? = null
): StreetRouteResult = withContext(Dispatchers.IO) {
    val waypoints = buildList {
        add(pickup)
        if (extraStop != null && isValidCoordinate(extraStop.latitude, extraStop.longitude)) {
            add(extraStop)
        }
        add(destination)
    }

    if (waypoints.any { !isValidCoordinate(it.latitude, it.longitude) }) {
        return@withContext StreetRouteResult(emptyList(), distanceKm = 4.2, durationMin = 14, isStreetRoute = false)
    }

    val coordParam = waypoints.joinToString(";") { p ->
        String.format(Locale.US, "%.6f,%.6f", p.longitude, p.latitude)
    }
    val urlStr = "https://router.project-osrm.org/route/v1/driving/$coordParam?overview=full&geometries=polyline"

    var connection: HttpURLConnection? = null
    try {
        connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4500
            readTimeout = 4500
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SheRoadAndroid/1.0")
        }
        if (connection.responseCode == HttpURLConnection.HTTP_OK) {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val routes = json.optJSONArray("routes")
            val first = routes?.optJSONObject(0)
            if (first != null) {
                val encoded = first.optString("geometry")
                val points = decodePolyline(encoded)
                val distMeters = first.optDouble("distance", 0.0)
                val durSeconds = first.optDouble("duration", 0.0)
                if (points.size >= 2 && distMeters > 0.0) {
                    val distKm = ((distMeters / 1000.0) * 10.0).roundToInt() / 10.0
                    val durMin = (durSeconds / 60.0).roundToInt().coerceIn(3, 180)
                    return@withContext StreetRouteResult(
                        points = points,
                        distanceKm = distKm.coerceAtLeast(0.4),
                        durationMin = durMin,
                        isStreetRoute = true
                    )
                }
            }
        }
    } catch (_: Exception) {
        // Gracefully fall back below
    } finally {
        connection?.disconnect()
    }

    buildFallbackRoute(waypoints)
}

fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
    return latitude.isFinite() && longitude.isFinite() &&
        (latitude != 0.0 || longitude != 0.0) &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
}
