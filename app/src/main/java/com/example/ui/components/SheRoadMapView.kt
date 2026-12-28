package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.util.RoutePoint
import com.example.util.hasLocationPermission
import com.example.util.isValidCoordinate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState

fun isMapsApiKeyConfigured(): Boolean {
    val key = BuildConfig.MAPS_API_KEY
    return key.isNotBlank() && key != "MY_MAPS_API_KEY"
}

@Composable
fun SheRoadMapView(
    showRoute: Boolean,
    rideProgress: Float,
    matchingActive: Boolean,
    deviationAlert: Boolean,
    pickupLat: Double,
    pickupLng: Double,
    destinationLat: Double = 0.0,
    destinationLng: Double = 0.0,
    extraStopLat: Double = 0.0,
    extraStopLng: Double = 0.0,
    routePoints: List<RoutePoint> = emptyList(),
    driverLat: Double,
    driverLng: Double,
    modifier: Modifier = Modifier
) {
    val mapsReady = remember { isMapsApiKeyConfigured() }
    if (!mapsReady) {
        InteractiveCityMap(
            showRoute = showRoute,
            rideProgress = rideProgress,
            matchingActive = matchingActive,
            deviationAlert = deviationAlert,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val hasPermission = remember(pickupLat, pickupLng) { hasLocationPermission(context) }

    // Default to Paseo de la Reforma, CDMX until a real GPS fix arrives
    val pickupTarget = remember(pickupLat, pickupLng) {
        if (isValidCoordinate(pickupLat, pickupLng)) LatLng(pickupLat, pickupLng)
        else LatLng(19.4270, -99.1677)
    }
    val hasRealDestination = isValidCoordinate(destinationLat, destinationLng)
    val destinationTarget = remember(pickupTarget, destinationLat, destinationLng) {
        if (hasRealDestination) LatLng(destinationLat, destinationLng)
        else LatLng(pickupTarget.latitude + 0.018, pickupTarget.longitude + 0.022)
    }
    val extraStopTarget = remember(extraStopLat, extraStopLng) {
        if (isValidCoordinate(extraStopLat, extraStopLng)) LatLng(extraStopLat, extraStopLng)
        else null
    }

    val polylineLatLngs = remember(routePoints, pickupTarget, extraStopTarget, destinationTarget) {
        if (routePoints.size >= 2) {
            routePoints.map { LatLng(it.latitude, it.longitude) }
        } else {
            buildList {
                add(pickupTarget)
                extraStopTarget?.let { add(it) }
                add(destinationTarget)
            }
        }
    }

    val driverTarget = remember(driverLat, driverLng, polylineLatLngs, rideProgress) {
        if (isValidCoordinate(driverLat, driverLng)) {
            LatLng(driverLat, driverLng)
        } else if (polylineLatLngs.size >= 2) {
            val t = rideProgress.coerceIn(0f, 1f)
            val idx = ((polylineLatLngs.lastIndex) * t).toInt().coerceIn(0, polylineLatLngs.lastIndex)
            polylineLatLngs[idx]
        } else {
            pickupTarget
        }
    }

    val pickupMarkerState = rememberUpdatedMarkerState(position = pickupTarget)
    val destinationMarkerState = rememberUpdatedMarkerState(position = destinationTarget)
    val driverMarkerState = rememberUpdatedMarkerState(position = driverTarget)
    val stopMarkerState = rememberUpdatedMarkerState(position = extraStopTarget ?: pickupTarget)

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(pickupTarget, 14.5f)
    }

    LaunchedEffect(pickupTarget, destinationTarget, extraStopTarget, polylineLatLngs.size, showRoute) {
        if (showRoute && polylineLatLngs.size >= 2) {
            val boundsOk = runCatching {
                val builder = LatLngBounds.Builder()
                polylineLatLngs.forEach { builder.include(it) }
                if (isValidCoordinate(driverLat, driverLng)) builder.include(LatLng(driverLat, driverLng))
                val bounds = builder.build()
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngBounds(bounds, 120),
                    durationMs = 650
                )
            }.isSuccess
            if (!boundsOk) {
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngZoom(pickupTarget, 13.8f),
                    durationMs = 600
                )
            }
        } else {
            cameraPositionState.animate(
                update = CameraUpdateFactory.newLatLngZoom(pickupTarget, 14.8f),
                durationMs = 600
            )
        }
    }

    val routeColor = MaterialTheme.colorScheme.primary
    val safeColor = MaterialTheme.colorScheme.secondary
    val alertColor = MaterialTheme.colorScheme.error

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            isMyLocationEnabled = hasPermission
        ),
        uiSettings = MapUiSettings(
            myLocationButtonEnabled = false,
            zoomControlsEnabled = false,
            compassEnabled = true
        )
    ) {
        Marker(
            state = pickupMarkerState,
            title = "Punto de encuentro",
            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
        )

        if (matchingActive) {
            Circle(
                center = pickupTarget,
                radius = 450.0,
                strokeColor = routeColor,
                strokeWidth = 4f,
                fillColor = routeColor.copy(alpha = 0.14f)
            )
        }

        if (showRoute) {
            extraStopTarget?.let {
                Marker(
                    state = stopMarkerState,
                    title = "Parada intermedia",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                )
            }
            Marker(
                state = destinationMarkerState,
                title = "Destino",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ROSE)
            )
            Polyline(
                points = polylineLatLngs,
                color = routeColor,
                width = 12f
            )
            if (rideProgress > 0f || isValidCoordinate(driverLat, driverLng)) {
                Marker(
                    state = driverMarkerState,
                    title = "Conductora SheRoad",
                    icon = BitmapDescriptorFactory.defaultMarker(
                        if (deviationAlert) BitmapDescriptorFactory.HUE_RED
                        else BitmapDescriptorFactory.HUE_VIOLET
                    )
                )
                if (deviationAlert) {
                    Circle(
                        center = driverTarget,
                        radius = 280.0,
                        strokeColor = alertColor,
                        strokeWidth = 6f,
                        fillColor = alertColor.copy(alpha = 0.22f)
                    )
                } else {
                    Circle(
                        center = driverTarget,
                        radius = 120.0,
                        strokeColor = safeColor,
                        strokeWidth = 3f,
                        fillColor = safeColor.copy(alpha = 0.12f)
                    )
                }
            }
        }
    }
}
