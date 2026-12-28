package com.example.ui.driver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DispatchRide
import com.example.data.UserProfile
import com.example.ui.components.SosEmergencyPillButton
import com.example.ui.components.VerificationStatusBadge
import com.example.ui.home.DriverChatSheet
import com.example.util.hasLocationPermission
import com.example.util.observeDeviceGpsUpdates
import com.example.util.openExternalMapsNavigation
import com.example.viewmodel.DriverModeUiState
import kotlin.math.roundToInt

@Composable
fun DriverModeScreen(
    userProfile: UserProfile?,
    driverState: DriverModeUiState,
    onToggleOnline: (Boolean) -> Unit,
    onAcceptLiveRide: (DispatchRide) -> Unit,
    onUpdateLiveRideStatus: (String) -> Unit,
    onPushDriverGps: (Double, Double) -> Unit,
    onSendDriverChat: (String) -> Unit,
    onTriggerDemoRequest: () -> Unit,
    onAcceptRequest: () -> Unit,
    onDeclineRequest: () -> Unit,
    onCompleteRide: () -> Unit,
    onOpenVerification: () -> Unit,
    onOpenSos: () -> Unit
) {
    val context = LocalContext.current
    val isVerified = userProfile?.verificationStatus == "verified"
    var showLiveChat by remember { mutableStateOf(false) }

    val activeLive = driverState.activeLiveRide

    // Stream foreground GPS coordinates to Firestore while a live ride is active
    LaunchedEffect(activeLive?.id) {
        if (activeLive != null && hasLocationPermission(context)) {
            observeDeviceGpsUpdates(context, minTimeMs = 6000L, minDistanceM = 12f)
                .collect { fix ->
                    onPushDriverGps(fix.latitude, fix.longitude)
                }
        }
    }

    if (showLiveChat && activeLive != null) {
        DriverChatSheet(
            driverName = activeLive.passengerName,
            messages = driverState.driverChatMessages,
            onSendMessage = onSendDriverChat,
            onDismiss = { showLiveChat = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Modo Conductora", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Recibe solicitudes reales de pasajeras verificadas en tiempo real y coordina por chat.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Verification Requirement Card
        if (!isVerified) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Verificación obligatoria para conducir",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        "Para proteger la comunidad SheRoad, todas las conductoras deben validar su identificación oficial y selfie biométrica antes de conectarse.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Button(
                        onClick = onOpenVerification,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Completar verificación")
                    }
                }
            }
        }

        // Online Status Switch Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = if (driverState.isOnline) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (driverState.isOnline) "En línea en tiempo real" else "Estás desconectada",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (driverState.isOnline) "Escuchando solicitudes abiertas en la nube"
                        else "Activa el interruptor para empezar a recibir viajes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = driverState.isOnline,
                    onCheckedChange = onToggleOnline,
                    modifier = Modifier.testTag("driver_online_switch")
                )
            }
        }

        // Earnings Overview
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Filled.AttachMoney, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "$${driverState.todayEarnings.roundToInt()}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text("Ganancias hoy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "${driverState.completedToday}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text("Viajes hoy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Active Live Cross-Device Ride
        if (activeLive != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Viaje en vivo activo", style = MaterialTheme.typography.titleMedium)
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondary) {
                            Text(
                                activeLive.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text("Pasajera: ${activeLive.passengerName} · PIN ${activeLive.safetyPin}", style = MaterialTheme.typography.titleSmall)
                    Text("Recoger en: ${activeLive.pickup}", style = MaterialTheme.typography.bodySmall)
                    if (activeLive.extraStop.isNotBlank()) {
                        Text("Parada intermedia: ${activeLive.extraStop}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Destino: ${activeLive.destination}", style = MaterialTheme.typography.bodySmall)
                    if (activeLive.driverNote.isNotBlank()) {
                        Text("Nota: ${activeLive.driverNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "Tarifa: $${activeLive.fareAmount.roundToInt()} MXN (${activeLive.distanceKm} km)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showLiveChat = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Chat en vivo")
                        }
                        FilledTonalButton(
                            onClick = { openExternalMapsNavigation(context, activeLive.destination) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Maps")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (nextLabel, nextStatus) = when (activeLive.status) {
                            "accepted" -> "Ya llegué" to "arriving"
                            "arriving" -> "Iniciar viaje" to "in_progress"
                            else -> "Finalizar viaje" to "completed"
                        }
                        Button(
                            onClick = { onUpdateLiveRideStatus(nextStatus) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(nextLabel)
                        }
                        SosEmergencyPillButton(onClick = onOpenSos, compact = true)
                    }
                }
            }
        }

        // Live Open Dispatch Queue from Firestore
        if (driverState.isOnline && activeLive == null && driverState.acceptedRequest == null) {
            Text("Solicitudes reales cercanas", style = MaterialTheme.typography.titleLarge)
            if (driverState.liveOpenRides.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "No hay solicitudes abiertas de otras cuentas en este momento. Cuando una pasajera pida viaje desde otro teléfono, aparecerá aquí al instante.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onTriggerDemoRequest,
                            shape = CircleShape
                        ) {
                            Text("Probar con solicitud demo")
                        }
                    }
                }
            } else {
                driverState.liveOpenRides.forEach { req ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Solicitud en vivo", style = MaterialTheme.typography.titleLarge)
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        "$${req.fareAmount.roundToInt()} MXN",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text("Pasajera: ${req.passengerName}", style = MaterialTheme.typography.titleSmall)
                            Text("Recoger: ${req.pickup}", style = MaterialTheme.typography.bodySmall)
                            if (req.extraStop.isNotBlank()) {
                                Text("Parada: ${req.extraStop}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Destino: ${req.destination} (${req.distanceKm} km)", style = MaterialTheme.typography.bodySmall)
                            Button(
                                onClick = { onAcceptLiveRide(req) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Aceptar viaje en vivo")
                            }
                        }
                    }
                }
            }
        }

        // Active Accepted Demo Ride
        driverState.acceptedRequest?.let { accepted ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Viaje demo en curso", style = MaterialTheme.typography.titleMedium)
                    Text("${accepted.passengerName} · Identidad verificada", style = MaterialTheme.typography.bodyMedium)
                    Text("Recoger en: ${accepted.pickup}", style = MaterialTheme.typography.bodySmall)
                    Text("Destino: ${accepted.destination}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Pago estimado: $${accepted.estimatedEarning.roundToInt()} MXN (${accepted.paymentLabel})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onCompleteRide,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Finalizar viaje")
                        }
                        SosEmergencyPillButton(onClick = onOpenSos, compact = true)
                    }
                }
            }
        }

        // Pending Demo Request
        driverState.pendingRequest?.let { req ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Solicitud de demostración", style = MaterialTheme.typography.titleLarge)
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                "$${req.estimatedEarning.roundToInt()} MXN",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    VerificationStatusBadge("verified")
                    Text("Pasajera: ${req.passengerName}", style = MaterialTheme.typography.titleSmall)
                    Text("Recoger: ${req.pickup}", style = MaterialTheme.typography.bodySmall)
                    Text("Destino: ${req.destination} (${req.distanceKm} km)", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDeclineRequest,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Rechazar")
                        }
                        Button(
                            onClick = onAcceptRequest,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Aceptar viaje")
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Protocolo de seguridad para conductoras", style = MaterialTheme.typography.titleSmall)
                Text("• Todas las pasajeras pasan por validación documental + selfie.", style = MaterialTheme.typography.bodySmall)
                Text("• Confirma el PIN antes de iniciar cada trayecto.", style = MaterialTheme.typography.bodySmall)
                Text("• Comparte tu GPS en vivo mientras mantienes el viaje activo.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
