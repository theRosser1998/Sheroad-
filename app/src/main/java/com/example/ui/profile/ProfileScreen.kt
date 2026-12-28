package com.example.ui.profile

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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SavedPlace
import com.example.data.UserProfile
import com.example.ui.components.VerificationStatusBadge
import com.example.viewmodel.WalletUiState
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    userProfile: UserProfile?,
    savedPlaces: List<SavedPlace>,
    wallet: WalletUiState,
    onTopUpWallet: (Double) -> Unit,
    onAddCardAlias: (String, String, String) -> Unit,
    onRemoveCardAlias: (String) -> Unit,
    onSelectCardAlias: (String) -> Unit,
    onUpdateProfile: (String, String, String, String) -> Unit,
    onAddSavedPlace: (String, String, String) -> Unit,
    onDeleteSavedPlace: (String) -> Unit,
    onOpenVerification: () -> Unit,
    onSignOut: () -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showAddPlaceDialog by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }

    if (showEditDialog) {
        EditProfileDialog(
            initialProfile = userProfile,
            onSave = { name, phone, role, pin ->
                onUpdateProfile(name, phone, role, pin)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showAddPlaceDialog) {
        AddSavedPlaceDialog(
            onSave = { label, address, category ->
                onAddSavedPlace(label, address, category)
                showAddPlaceDialog = false
            },
            onDismiss = { showAddPlaceDialog = false }
        )
    }

    if (showAddCardDialog) {
        AddCardAliasDialog(
            onSave = { brand, last4, label ->
                onAddCardAlias(brand, last4, label)
                showAddCardDialog = false
            },
            onDismiss = { showAddCardDialog = false }
        )
    }

    if (showLegalDialog) {
        LegalReadinessDialog(onDismiss = { showLegalDialog = false })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Mi perfil", style = MaterialTheme.typography.headlineLarge)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            userProfile?.displayName?.ifBlank { "Usuaria SheRoad" } ?: "Usuaria SheRoad",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            userProfile?.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        VerificationStatusBadge(userProfile?.verificationStatus ?: "unverified")
                    }
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar perfil")
                    }
                }

                FilledTonalButton(
                    onClick = onOpenVerification,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gestionar verificación de identidad")
                }
            }
        }

        // Wallet & Payment Methods Section (alias-only, never stores real card numbers)
        Text("Billetera y pagos", style = MaterialTheme.typography.titleLarge)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f))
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column {
                            Text("SheRoad Wallet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Saldo de prueba para vista previa",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        "$${wallet.balanceMxn.roundToInt()} MXN",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100.0, 250.0, 500.0).forEach { amount ->
                        FilledTonalButton(
                            onClick = { onTopUpWallet(amount) },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape
                        ) {
                            Text("+$${amount.roundToInt()}")
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tarjetas guardadas", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(
                onClick = { showAddCardDialog = true },
                shape = CircleShape,
                modifier = Modifier.testTag("add_card_alias_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Alias")
            }
        }

        wallet.cards.forEach { card ->
            val selected = card.id == wallet.selectedCard?.id
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                onClick = { onSelectCardAlias(card.id) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.CreditCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${card.brand} •••• ${card.last4}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            card.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Seleccionada",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { onRemoveCardAlias(card.id) }) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Eliminar tarjeta ${card.last4}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Saved Places Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lugares guardados", style = MaterialTheme.typography.titleLarge)
            FilledTonalButton(
                onClick = { showAddPlaceDialog = true },
                shape = CircleShape,
                modifier = Modifier.testTag("add_saved_place_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Agregar")
            }
        }

        if (savedPlaces.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Text(
                    "Guarda Casa, Trabajo o destinos frecuentes para pedir viajes en un toque.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            savedPlaces.forEach { place ->
                val icon = when (place.category) {
                    "home" -> Icons.Filled.Home
                    "work" -> Icons.Filled.Work
                    else -> Icons.Filled.LocationOn
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(place.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                place.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteSavedPlace(place.id) }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Eliminar ${place.label}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            onClick = { showLegalDialog = true }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Privacidad, términos y estado en vivo", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Consulta qué módulos operan en tiempo real y políticas de uso exclusivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("sign_out_button"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cerrar sesión", color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun EditProfileDialog(
    initialProfile: UserProfile?,
    onSave: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialProfile?.displayName.orEmpty()) }
    var phone by remember { mutableStateOf(initialProfile?.phone.orEmpty()) }
    var role by remember { mutableStateOf(initialProfile?.role ?: "passenger") }
    var pin by remember { mutableStateOf(initialProfile?.safetyPin ?: "4829") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar perfil") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre visible") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Teléfono") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6) pin = it },
                    label = { Text("PIN de viaje (4-6 dígitos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Rol en SheRoad", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = role == "passenger",
                        onClick = { role = "passenger" },
                        label = { Text("Pasajera") }
                    )
                    FilterChip(
                        selected = role == "both",
                        onClick = { role = "both" },
                        label = { Text("Ambas") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, role, pin) },
                enabled = name.isNotBlank() && pin.trim().length in 4..6
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun AddSavedPlaceDialog(
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("home") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guardar lugar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = category == "home",
                        onClick = { category = "home"; if (label.isBlank()) label = "Casa" },
                        label = { Text("Casa") }
                    )
                    FilterChip(
                        selected = category == "work",
                        onClick = { category = "work"; if (label.isBlank()) label = "Trabajo" },
                        label = { Text("Trabajo") }
                    )
                    FilterChip(
                        selected = category == "favorite",
                        onClick = { category = "favorite" },
                        label = { Text("Otro") }
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Etiqueta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Dirección") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, address, category) },
                enabled = label.isNotBlank() && address.isNotBlank()
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun AddCardAliasDialog(
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var brand by remember { mutableStateOf("Visa") }
    var last4 by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val brands = listOf("Visa", "Mastercard", "Amex")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar alias de tarjeta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Por seguridad solo guardamos la marca y los últimos 4 dígitos (no número completo ni CVV).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    brands.forEach { option ->
                        FilterChip(
                            selected = brand == option,
                            onClick = { brand = option },
                            label = { Text(option) }
                        )
                    }
                }
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4) last4 = it.filter(Char::isDigit) },
                    label = { Text("Últimos 4 dígitos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(32) },
                    label = { Text("Etiqueta (ej. Personal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(brand, last4, label) },
                enabled = last4.length == 4
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun LegalReadinessDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacidad y estado operativo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("En vivo en la nube", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                Text(
                    "• Inicio de sesión con Google\n• Perfil, lugares, contactos SOS e historial\n• Verificación documental + selfie + prueba de vida\n• Solicitudes de viaje, GPS en primer plano y chat entre dos dispositivos\n• Llamada 911, SMS y navegación externa en Google Maps",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Requiere configuración externa para calle", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    "• Mapa interactivo Google Maps SDK (llave API y facturación)\n• Notificaciones push FCM con la app cerrada\n• Cobros reales con Stripe o Mercado Pago y servidor de pagos\n• Revisión humana 24/7 y dominio legal publicado",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Privacidad y uso exclusivo", style = MaterialTheme.typography.titleSmall)
                Text(
                    "SheRoad es exclusiva para mujeres pasajeras y conductoras verificadas. No almacenamos fotos de tu documento ni selfie en la base de datos ni números completos de tarjeta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Entendido") }
        }
    )
}
