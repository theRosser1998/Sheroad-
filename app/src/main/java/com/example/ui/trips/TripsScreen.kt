package com.example.ui.trips

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.TripRecord
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import kotlin.math.roundToInt

@Composable
fun TripsScreen(
    tripsState: UiState<List<TripRecord>>,
    onRebookDestination: (String, Double) -> Unit,
    onGoHome: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Mis viajes",
            style = MaterialTheme.typography.headlineLarge
        )
        Text(
            text = "Historial de trayectos realizados con conductoras verificadas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when (tripsState) {
            UiState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                EmptyStatePanel(
                    icon = Icons.Filled.Warning,
                    title = "No se pudo cargar tu historial",
                    description = tripsState.message
                )
            }

            is UiState.Success -> {
                val trips = tripsState.data
                if (trips.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Filled.History,
                        title = "Aún no tienes viajes",
                        description = "Cuando solicites tu primer viaje seguro en SheRoad aparecerá aquí con su conductora, tarifa y PIN.",
                        action = {
                            FilledTonalButton(onClick = onGoHome) {
                                Text("Pedir mi primer viaje")
                            }
                        }
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(trips, key = { it.id }) { trip ->
                            TripHistoryCard(
                                trip = trip,
                                onRebook = { onRebookDestination(trip.destination, trip.distanceKm.coerceAtLeast(3.5)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripHistoryCard(
    trip: TripRecord,
    onRebook: () -> Unit
) {
    val context = LocalContext.current
    val (statusLabel, statusBg, statusFg) = when (trip.status) {
        "completed" -> Triple("Completado", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        "cancelled" -> Triple("Cancelado", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        "in_progress" -> Triple("En viaje", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        else -> Triple("Activo", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, color = statusBg) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "$${trip.fareAmount.roundToInt()} MXN",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = trip.destination,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Desde: ${trip.pickup}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${trip.driverName} · ${trip.vehicleInfo} (${trip.licensePlate})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (trip.rating > 0) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(" ${trip.rating}.0", style = MaterialTheme.typography.labelMedium)
                        } else {
                            Text(
                                "PIN ${trip.safetyPin}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (trip.tipAmount > 0.0) {
                            Text(
                                " · Propina $${trip.tipAmount.roundToInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    if (trip.sosTriggered) {
                        Text(
                            "SOS activado",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val total = (trip.fareAmount + trip.tipAmount).roundToInt()
                            val summary = buildString {
                                append("Recibo de viaje SheRoad\n")
                                append("Origen: ${trip.pickup}\n")
                                append("Destino: ${trip.destination}\n")
                                append("Conductora: ${trip.driverName}\n")
                                append("Auto: ${trip.vehicleInfo} (${trip.licensePlate})\n")
                                append("Tarifa: $${trip.fareAmount.roundToInt()} MXN")
                                if (trip.tipAmount > 0.0) {
                                    append(" + Propina: $${trip.tipAmount.roundToInt()} MXN")
                                }
                                append("\nTotal: $$total MXN · PIN: ${trip.safetyPin}")
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Recibo SheRoad")
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            runCatching { context.startActivity(Intent.createChooser(share, "Compartir recibo")) }
                        }
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = "Compartir recibo",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(onClick = onRebook, shape = CircleShape) {
                        Text("Repetir")
                    }
                }
            }
        }
    }
}
