package com.example.ui.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.PaymentOption
import com.example.data.RideTier
import com.example.data.SavedPlace
import com.example.data.SheRoadCatalog
import com.example.data.UserProfile
import com.example.ui.components.LocalAssetImage
import com.example.ui.components.SheRoadBrandMark
import com.example.ui.components.SheRoadMapView
import com.example.ui.components.SosEmergencyPillButton
import com.example.ui.components.VerificationStatusBadge
import com.example.util.AddressSearchResult
import com.example.util.calculateHaversineKm
import com.example.util.fetchDeviceGpsFix
import com.example.util.formatCoordinatesLabel
import com.example.util.isValidCoordinate
import com.example.util.openExternalMapsNavigation
import com.example.util.searchAddresses
import com.example.viewmodel.ActiveRideStage
import com.example.viewmodel.ActiveRideState
import com.example.viewmodel.WalletUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun RideHomeScreen(
    userProfile: UserProfile?,
    activeRide: ActiveRideState,
    savedPlaces: List<SavedPlace>,
    wallet: WalletUiState,
    onSelectDestination: (String, Double, Double, Double) -> Unit,
    onSetPickup: (String) -> Unit,
    onSetGpsPickup: (String, String, Double, Double) -> Unit,
    onSetExtraStop: (String, Double, Double) -> Unit,
    onSetDepartureSlot: (String) -> Unit,
    onSetDriverNote: (String) -> Unit,
    onApplyCoupon: (String) -> Unit,
    onSwapLocations: () -> Unit,
    onSelectTier: (RideTier) -> Unit,
    onSelectPayment: (PaymentOption) -> Unit,
    onRequestRide: () -> Unit,
    onContinueDemo: () -> Unit,
    onConfirmPinAndStart: () -> Unit,
    onCancelRide: () -> Unit,
    onResetSelection: () -> Unit,
    onSendChatMessage: (String) -> Unit,
    onAcknowledgeDeviation: (Boolean) -> Unit,
    onSubmitRating: (Int, Double) -> Unit,
    onOpenSos: () -> Unit,
    onOpenVerification: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showChatSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isLocating by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            isLocating = true
            scope.launch {
                val fix = fetchDeviceGpsFix(context)
                isLocating = false
                if (fix != null) {
                    val coords = formatCoordinatesLabel(fix.latitude, fix.longitude)
                    onSetGpsPickup(fix.displayLabel, coords, fix.latitude, fix.longitude)
                    onShowMessage("GPS real conectado: ${fix.displayLabel}")
                } else {
                    onSetPickup("Tu ubicación actual")
                    onShowMessage("Permiso concedido, pero no se recibió señal GPS en este momento.")
                }
            }
        } else {
            onShowMessage("Puedes escribir tu punto de encuentro manualmente.")
        }
    }

    if (showChatSheet) {
        DriverChatSheet(
            driverName = activeRide.assignedDriver.name,
            messages = activeRide.chatMessages,
            onSendMessage = onSendChatMessage,
            onDismiss = { showChatSheet = false }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Upper Interactive Map Region
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (activeRide.stage == ActiveRideStage.IDLE) 0.44f else 0.36f)
        ) {
            SheRoadMapView(
                showRoute = activeRide.stage != ActiveRideStage.IDLE,
                rideProgress = activeRide.progress,
                matchingActive = activeRide.stage == ActiveRideStage.MATCHING,
                deviationAlert = activeRide.routeDeviationDetected,
                pickupLat = activeRide.pickupLat,
                pickupLng = activeRide.pickupLng,
                destinationLat = activeRide.destinationLat,
                destinationLng = activeRide.destinationLng,
                extraStopLat = activeRide.extraStopLat,
                extraStopLng = activeRide.extraStopLng,
                routePoints = activeRide.routePoints,
                driverLat = activeRide.driverLiveLat,
                driverLng = activeRide.driverLiveLng
            )

            // Floating top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SheRoadBrandMark()
                    }
                }
                SosEmergencyPillButton(
                    onClick = onOpenSos,
                    compact = true
                )
            }

            // Verification badge + GPS button bottom corners of map
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerificationStatusBadge(
                    status = userProfile?.verificationStatus ?: "unverified",
                    modifier = Modifier.clickable { onOpenVerification() }
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        enabled = !isLocating,
                        modifier = Modifier.testTag("gps_center_button")
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Filled.MyLocation,
                                contentDescription = "Usar mi ubicación actual",
                                tint = if (activeRide.gpsActive) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (activeRide.gpsActive && activeRide.gpsCoordsLabel.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 72.dp, bottom = 20.dp)
                ) {
                    Text(
                        activeRide.gpsCoordsLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Bottom Interactive Ride Panel
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (activeRide.stage == ActiveRideStage.IDLE) 0.56f else 0.64f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Verification call-to-action if not yet verified
                if (userProfile?.verificationStatus != "verified" && activeRide.stage == ActiveRideStage.IDLE) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenVerification() }
                            .testTag("home_verify_banner"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Verifica tu identidad para viajar",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "Sube tu documento oficial y selfie biométrica",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Text(
                                "Iniciar",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                AnimatedContent(targetState = activeRide.stage, label = "ride_stage") { stage ->
                    when (stage) {
                        ActiveRideStage.IDLE -> IdleDestinationPanel(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            pickupLat = activeRide.pickupLat,
                            pickupLng = activeRide.pickupLng,
                            savedPlaces = savedPlaces,
                            onSelectDestination = onSelectDestination
                        )

                        ActiveRideStage.SELECTING_TIER -> SelectTierPanel(
                            activeRide = activeRide,
                            wallet = wallet,
                            onSetExtraStop = onSetExtraStop,
                            onSetDepartureSlot = onSetDepartureSlot,
                            onSetDriverNote = onSetDriverNote,
                            onApplyCoupon = onApplyCoupon,
                            onSwapLocations = onSwapLocations,
                            onSelectTier = onSelectTier,
                            onSelectPayment = onSelectPayment,
                            onBack = onResetSelection,
                            onConfirm = onRequestRide
                        )

                        ActiveRideStage.MATCHING -> MatchingPanel(
                            tier = activeRide.selectedTier,
                            onContinueDemo = onContinueDemo,
                            onCancel = onCancelRide
                        )

                        ActiveRideStage.DRIVER_ASSIGNED, ActiveRideStage.ARRIVING -> DriverAssignedPanel(
                            activeRide = activeRide,
                            isArriving = stage == ActiveRideStage.ARRIVING,
                            onOpenChat = { showChatSheet = true },
                            onCallDriver = {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:5500001234"))
                                runCatching { context.startActivity(dial) }
                            },
                            onOpenMaps = {
                                val ok = openExternalMapsNavigation(context, activeRide.destination)
                                if (!ok) onShowMessage("No se encontró una app de mapas instalada.")
                            },
                            onShareTrip = onOpenSos,
                            onConfirmPin = onConfirmPinAndStart,
                            onCancel = onCancelRide
                        )

                        ActiveRideStage.IN_PROGRESS -> InProgressPanel(
                            activeRide = activeRide,
                            onOpenChat = { showChatSheet = true },
                            onOpenMaps = {
                                val ok = openExternalMapsNavigation(context, activeRide.destination)
                                if (!ok) onShowMessage("No se encontró una app de mapas instalada.")
                            },
                            onAcknowledgeDeviation = onAcknowledgeDeviation,
                            onOpenSos = onOpenSos
                        )

                        ActiveRideStage.COMPLETED -> CompletedTripPanel(
                            activeRide = activeRide,
                            onSubmitRating = onSubmitRating
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdleDestinationPanel(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    pickupLat: Double,
    pickupLng: Double,
    savedPlaces: List<SavedPlace>,
    onSelectDestination: (String, Double, Double, Double) -> Unit
) {
    val context = LocalContext.current
    var addressResults by remember { mutableStateOf<List<AddressSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, pickupLat, pickupLng) {
        val trimmed = searchQuery.trim()
        if (trimmed.length < 3) {
            addressResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(450L)
        addressResults = searchAddresses(
            context = context,
            query = trimmed,
            biasLat = pickupLat,
            biasLng = pickupLng
        )
        isSearching = false
    }

    val refLat = if (isValidCoordinate(pickupLat, pickupLng)) pickupLat else 19.4270
    val refLng = if (isValidCoordinate(pickupLat, pickupLng)) pickupLng else -99.1677

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "¿A dónde vas hoy?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar dirección o lugar real…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("destination_search_input"),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            trailingIcon = if (searchQuery.isNotBlank()) {
                {
                    FilledTonalButton(
                        onClick = {
                            val top = addressResults.firstOrNull()
                            if (top != null) {
                                val km = ((calculateHaversineKm(refLat, refLng, top.latitude, top.longitude) * 1.28) * 10.0)
                                    .roundToInt() / 10.0
                                onSelectDestination(top.label, km.coerceAtLeast(0.6), top.latitude, top.longitude)
                            } else {
                                onSelectDestination(searchQuery.trim(), 4.6, 0.0, 0.0)
                            }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text("Ir")
                    }
                }
            } else null
        )

        if (isSearching) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    "Buscando direcciones reales…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (addressResults.isNotEmpty()) {
            Text(
                text = "Resultados del mapa",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            addressResults.forEach { result ->
                val estKm = ((calculateHaversineKm(refLat, refLng, result.latitude, result.longitude) * 1.28) * 10.0)
                    .roundToInt() / 10.0
                val safeKm = estKm.coerceAtLeast(0.6)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectDestination(result.label, safeKm, result.latitude, result.longitude)
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.Map,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(result.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                result.subtitle.ifBlank { "${safeKm} km aprox." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Text(
                            "$${(42 + safeKm * 11.5).roundToInt()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (savedPlaces.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(savedPlaces, key = { it.id }) { place ->
                    val icon = when (place.category) {
                        "home" -> Icons.Filled.Home
                        "work" -> Icons.Filled.Work
                        else -> Icons.Filled.LocationOn
                    }
                    FilterChip(
                        selected = false,
                        onClick = { onSelectDestination(place.address, 4.4, 0.0, 0.0) },
                        label = { Text(place.label) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }

        Text(
            text = "Destinos frecuentes",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SheRoadCatalog.quickDestinations
            .filter { searchQuery.isBlank() || it.first.contains(searchQuery, ignoreCase = true) }
            .forEach { (address, km) ->
                val coords = SheRoadCatalog.quickDestinationCoords[address]
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectDestination(
                                address,
                                km,
                                coords?.first ?: 0.0,
                                coords?.second ?: 0.0
                            )
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(address, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${km} km · aprox. ${(km * 3.1).roundToInt()} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "$${(42 + km * 11.5).roundToInt()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
    }
}

@Composable
private fun SelectTierPanel(
    activeRide: ActiveRideState,
    wallet: WalletUiState,
    onSetExtraStop: (String, Double, Double) -> Unit,
    onSetDepartureSlot: (String) -> Unit,
    onSetDriverNote: (String) -> Unit,
    onApplyCoupon: (String) -> Unit,
    onSwapLocations: () -> Unit,
    onSelectTier: (RideTier) -> Unit,
    onSelectPayment: (PaymentOption) -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    var showStopField by remember { mutableStateOf(activeRide.extraStop.isNotBlank()) }
    var showCouponField by remember { mutableStateOf(false) }
    var couponDraft by remember { mutableStateOf(activeRide.couponCode) }
    var stopSuggestions by remember { mutableStateOf<List<AddressSearchResult>>(emptyList()) }

    LaunchedEffect(showStopField, activeRide.extraStop, activeRide.pickupLat, activeRide.pickupLng) {
        val q = activeRide.extraStop.trim()
        if (!showStopField || q.length < 3) {
            stopSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(450L)
        stopSuggestions = searchAddresses(
            context = context,
            query = q,
            biasLat = activeRide.pickupLat,
            biasLng = activeRide.pickupLng,
            maxResults = 3
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Origen: ${activeRide.pickup}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (activeRide.extraStop.isNotBlank()) {
                            Text(
                                "Parada: ${activeRide.extraStop}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                        Text(
                            "Destino: ${activeRide.destination}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1
                        )
                        Text(
                            when {
                                activeRide.routeLoading -> "Calculando ruta real por calles…"
                                activeRide.isStreetRoute -> "Ruta real por calles · ${activeRide.distanceKm} km · ${activeRide.durationMin} min"
                                else -> "Ruta estimada · ${activeRide.distanceKm} km · ${activeRide.durationMin} min"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeRide.isStreetRoute) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onSwapLocations) {
                        Icon(Icons.Filled.SwapVert, contentDescription = "Invertir origen y destino")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showStopField,
                        onClick = { showStopField = !showStopField },
                        label = { Text(if (showStopField) "Ocultar parada" else "+ Parada (+$18)") }
                    )
                    FilterChip(
                        selected = activeRide.couponDiscountPercent > 0 || showCouponField,
                        onClick = { showCouponField = !showCouponField },
                        label = {
                            Text(
                                if (activeRide.couponDiscountPercent > 0) "${activeRide.couponCode} -${activeRide.couponDiscountPercent}%"
                                else "Cupón"
                            )
                        }
                    )
                }
                if (showStopField) {
                    OutlinedTextField(
                        value = activeRide.extraStop,
                        onValueChange = { onSetExtraStop(it, 0.0, 0.0) },
                        placeholder = { Text("Parada intermedia (ej. Farmacia)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (stopSuggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(stopSuggestions) { stop ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onSetExtraStop(stop.label, stop.latitude, stop.longitude)
                                        stopSuggestions = emptyList()
                                    },
                                    label = { Text(stop.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
                if (showCouponField) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = couponDraft,
                            onValueChange = { couponDraft = it },
                            placeholder = { Text("Ej. SHEROAD20 o SEGURA15") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        FilledTonalButton(
                            onClick = { onApplyCoupon(couponDraft) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Aplicar")
                        }
                    }
                }
            }
        }

        Text("Elige tu viaje exclusivo para mujeres", style = MaterialTheme.typography.titleMedium)

        RideTier.entries.forEach { tier ->
            val selected = tier == activeRide.selectedTier
            val tierState = activeRide.copy(selectedTier = tier)
            val rawPrice = tierState.rawFare.roundToInt()
            val price = tierState.estimatedFare.roundToInt()
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTier(tier) }
                    .testTag("tier_${tier.code}"),
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tier.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${tier.etaMin} min · ${tier.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (activeRide.couponDiscountPercent > 0 && rawPrice > price) {
                            Text(
                                "$$rawPrice",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textDecoration = TextDecoration.LineThrough
                            )
                        }
                        Text(
                            "$$price",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Text("¿Cuándo deseas salir?", style = MaterialTheme.typography.labelLarge)
        val departureOptions = listOf("Ahora", "En 30 min", "En 1 hora")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(departureOptions) { slot ->
                FilterChip(
                    selected = slot == activeRide.departureSlot,
                    onClick = { onSetDepartureSlot(slot) },
                    label = { Text(slot) }
                )
            }
        }

        OutlinedTextField(
            value = activeRide.driverNote,
            onValueChange = onSetDriverNote,
            placeholder = { Text("Nota para la conductora (ej. traigo maleta)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PaymentOption.entries) { payment ->
                FilterChip(
                    selected = payment == activeRide.selectedPayment,
                    onClick = { onSelectPayment(payment) },
                    label = { Text(payment.label) }
                )
            }
        }
        when (activeRide.selectedPayment) {
            PaymentOption.WALLET -> Text(
                "Saldo disponible (prueba): $${wallet.balanceMxn.roundToInt()} MXN",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
            PaymentOption.TARJETA -> {
                val card = wallet.selectedCard
                if (card != null) {
                    Text(
                        "Cobro con ${card.brand} •••• ${card.last4} (${card.label})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            PaymentOption.EFECTIVO -> Unit
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Cambiar")
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("request_ride_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    "Pedir ${activeRide.selectedTier.title.removePrefix("SheRoad ")} · $${activeRide.estimatedFare.roundToInt()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MatchingPanel(
    tier: RideTier,
    onContinueDemo: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(modifier = Modifier.size(56.dp), strokeWidth = 5.dp)
        Text(
            "Buscando conductora en vivo…",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            "Publicamos tu solicitud de ${tier.title} en tiempo real para conductoras verificadas conectadas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilledTonalButton(
            onClick = onContinueDemo,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("continue_demo_driver_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Continuar con conductora de prueba")
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Cancelar búsqueda")
        }
    }
}

@Composable
private fun DriverAssignedPanel(
    activeRide: ActiveRideState,
    isArriving: Boolean,
    onOpenChat: () -> Unit,
    onCallDriver: () -> Unit,
    onOpenMaps: () -> Unit,
    onShareTrip: () -> Unit,
    onConfirmPin: () -> Unit,
    onCancel: () -> Unit
) {
    val driver = activeRide.assignedDriver
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArriving) "Tu conductora está llegando" else "Conductora en camino",
                style = MaterialTheme.typography.headlineSmall
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = "${activeRide.etaMinutesRemaining} min",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Driver Profile Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LocalAssetImage(
                    resId = driver.avatarRes,
                    contentDescription = "Foto de la conductora ${driver.name}",
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(driver.name, style = MaterialTheme.typography.titleMedium)
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = "Conductora verificada",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        "${driver.vehicle} · ${driver.plate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            " ${driver.rating} · ${driver.totalTrips} viajes",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // Security PIN banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Pin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text("PIN de abordaje seguro", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    activeRide.safetyPin,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        if (activeRide.isLiveMatched && activeRide.driverLiveLat != 0.0 && activeRide.driverLiveLng != 0.0) {
            Text(
                "GPS conductora en vivo: ${formatCoordinatesLabel(activeRide.driverLiveLat, activeRide.driverLiveLng)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Chat")
            }
            FilledTonalButton(onClick = onCallDriver, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Llamar")
            }
            FilledTonalButton(onClick = onOpenMaps, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Maps")
            }
        }

        Button(
            onClick = onConfirmPin,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("confirm_pin_start_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            Text("Confirmar PIN e iniciar viaje")
        }

        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Cancelar viaje")
        }
    }
}

@Composable
private fun InProgressPanel(
    activeRide: ActiveRideState,
    onOpenChat: () -> Unit,
    onOpenMaps: () -> Unit,
    onAcknowledgeDeviation: (Boolean) -> Unit,
    onOpenSos: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("En viaje seguro", style = MaterialTheme.typography.headlineSmall)
            Text(
                "${activeRide.etaMinutesRemaining} min restantes",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        LinearProgressIndicator(
            progress = { activeRide.progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            "Destino: ${activeRide.destination}",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Con ${activeRide.assignedDriver.name} · ${activeRide.assignedDriver.vehicle} (${activeRide.assignedDriver.plate})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

    if (activeRide.routeDeviationDetected) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("route_deviation_alert_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        "Detectamos un posible desvío de ruta",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "El vehículo se alejó del trazo previsto. ¿Deseas confirmar que todo sigue bajo control?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onAcknowledgeDeviation(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("deviation_ok_button"),
                        shape = CircleShape
                    ) {
                        Text("Sí, todo bien")
                    }
                    Button(
                        onClick = { onAcknowledgeDeviation(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("deviation_sos_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Abrir SOS")
                    }
                }
            }
        }
    } else {
        var safeConfirmed by remember { mutableStateOf(activeRide.routeDeviationResolved) }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (safeConfirmed) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(
                1.dp,
                if (safeConfirmed) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = if (safeConfirmed) "Confirmaste que vas segura ✓" else "Verificación de ruta: ¿Todo bien?",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                if (!safeConfirmed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { safeConfirmed = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ride_safe_checkin_ok_button"),
                            shape = CircleShape
                        ) {
                            Text("Sí, estoy bien")
                        }
                        OutlinedButton(
                            onClick = onOpenSos,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ride_safe_checkin_help_button"),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Necesito ayuda")
                        }
                    }
                }
            }
        }
    }

        OutlinedButton(
            onClick = onOpenMaps,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Abrir ruta real en Google Maps")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onOpenChat,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Chat")
            }
            SosEmergencyPillButton(
                onClick = onOpenSos,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            )
        }
    }
}

@Composable
private fun CompletedTripPanel(
    activeRide: ActiveRideState,
    onSubmitRating: (Int, Double) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var tip by remember { mutableStateOf(0.0) }
    var selectedCompliments by remember { mutableStateOf(setOf<String>()) }
    var comment by remember { mutableStateOf("") }
    val tipOptions = listOf(0.0, 15.0, 25.0, 40.0, 60.0)
    val compliments = listOf("Manejo seguro", "Muy amable", "Auto limpio", "Respetó PIN")
    val totalWithTip = (activeRide.estimatedFare + tip).roundToInt()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Filled.VerifiedUser,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(48.dp)
        )
        Text("¡Llegaste a tu destino!", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (tip > 0.0) "Total: $$totalWithTip MXN (viaje + propina)"
            else "Total del viaje: $$totalWithTip MXN",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Califica a ${activeRide.assignedDriver.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (star in 1..5) {
                IconButton(onClick = { rating = star }) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "$star estrellas",
                        tint = if (star <= rating) Color(0xFFD97706) else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(compliments) { tag ->
                val isSelected = tag in selectedCompliments
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedCompliments = if (isSelected) selectedCompliments - tag else selectedCompliments + tag
                    },
                    label = { Text(tag) }
                )
            }
        }
        Text("Propina opcional para tu conductora", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tipOptions) { amount ->
                FilterChip(
                    selected = tip == amount,
                    onClick = { tip = amount },
                    label = { Text(if (amount == 0.0) "Sin" else "$${amount.roundToInt()}") }
                )
            }
        }
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it.take(140) },
            placeholder = { Text("Deja un comentario opcional…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        Button(
            onClick = { onSubmitRating(rating, tip) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("submit_trip_rating_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                if (tip > 0.0) "Enviar calificación · Propina $${tip.roundToInt()}"
                else "Enviar calificación"
            )
        }
    }
}
