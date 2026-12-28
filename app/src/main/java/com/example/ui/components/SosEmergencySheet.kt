package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.EmergencyContact
import com.example.viewmodel.ActiveRideStage
import com.example.viewmodel.ActiveRideState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SosEmergencySheet(
    activeRide: ActiveRideState,
    contacts: List<EmergencyContact>,
    onTriggerEvent: (triggerType: String, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var countdownActive by remember { mutableStateOf(false) }
    var countdownSeconds by remember { mutableIntStateOf(5) }

    val shareText = buildString {
        append("🚨 Alerta SheRoad — Comparto mi ubicación en vivo.\n")
        if (activeRide.stage != ActiveRideStage.IDLE && activeRide.destination.isNotBlank()) {
            append("Conductora: ${activeRide.assignedDriver.name}\n")
            append("Vehículo: ${activeRide.assignedDriver.vehicle} (${activeRide.assignedDriver.plate})\n")
            append("Origen: ${activeRide.pickup}\n")
            append("Destino: ${activeRide.destination}\n")
            append("PIN de seguridad: ${activeRide.safetyPin}")
        } else {
            append("Última ubicación conocida: ${activeRide.pickup}\n")
            append("Necesito que estés al pendiente.")
        }
    }

    LaunchedEffect(countdownActive) {
        if (countdownActive) {
            countdownSeconds = 5
            while (countdownSeconds > 0 && countdownActive) {
                delay(1000L)
                countdownSeconds -= 1
            }
            if (countdownActive && countdownSeconds == 0) {
                countdownActive = false
                onTriggerEvent("emergency_button", "Cuenta regresiva SOS de 5 s completada.")
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))
                runCatching { context.startActivity(dialIntent) }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            countdownActive = false
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Emergency,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Centro de Emergencia SOS",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ayuda inmediata y monitoreo prioritario",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (activeRide.stage != ActiveRideStage.IDLE) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Datos del viaje actual",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${activeRide.assignedDriver.name} · ${activeRide.assignedDriver.vehicle}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Placas: ${activeRide.assignedDriver.plate} · PIN: ${activeRide.safetyPin}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Cancelable 5-second countdown trigger
            if (countdownActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Llamando al 911 en $countdownSeconds s…",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Se registrará alerta SOS automáticamente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Button(
                            onClick = { countdownActive = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("sos_cancel_countdown_button")
                        ) {
                            Text("Cancelar")
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { countdownActive = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sos_countdown_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.Timer, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Alerta automática en 5 s (cancelable)")
                }
            }

            // Primary 911 Dial Action (Zero-permission ACTION_DIAL)
            Button(
                onClick = {
                    countdownActive = false
                    onTriggerEvent("emergency_button", "Usuaria presionó llamar al 911 desde botón SOS.")
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))
                    runCatching { context.startActivity(dialIntent) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("sos_call_911_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(Icons.Filled.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Llamar al 911 ahora",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // Share Live Location
            FilledTonalButton(
                onClick = {
                    onTriggerEvent("share_location", "Ubicación y detalles del viaje compartidos.")
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Compartir viaje SheRoad"))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sos_share_location_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.ShareLocation, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartir ubicación y viaje", style = MaterialTheme.typography.labelLarge)
            }

            // Silent Alert
            OutlinedButton(
                onClick = {
                    onTriggerEvent(
                        "silent_alert",
                        "Alerta silenciosa activada discretamente por la usuaria."
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sos_silent_alert_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Filled.NotificationsOff, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Activar alerta silenciosa", style = MaterialTheme.typography.labelLarge)
            }

            if (contacts.isNotEmpty()) {
                Text(
                    text = "Avisar a mis contactos de confianza",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                contacts.take(4).forEach { contact ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${contact.relationship.ifBlank { "Contacto" }} · ${contact.phone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    onTriggerEvent("emergency_button", "SMS de alerta preparado para ${contact.name}.")
                                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${contact.phone}")).apply {
                                        putExtra("sms_body", shareText)
                                    }
                                    runCatching { context.startActivity(smsIntent) }
                                },
                                shape = CircleShape
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Enviar SMS a ${contact.name}",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("SMS")
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Agrega contactos de confianza en la pestaña Seguridad para avisarles con un toque.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
