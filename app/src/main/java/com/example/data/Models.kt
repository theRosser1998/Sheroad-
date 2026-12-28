package com.example.data

import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "passenger",
    val verificationStatus: String = "unverified",
    val documentType: String = "",
    val verificationConfidence: Int = 0,
    val verificationSummary: String = "",
    val genderConfirmed: Boolean = false,
    val safetyPin: String = "4829",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerificationAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentType: String = "INE",
    val status: String = "manual_review",
    val documentValid: Boolean = false,
    val faceMatchConfirmed: Boolean = false,
    val femaleIdentityConfirmed: Boolean = false,
    val confidenceScore: Int = 0,
    val extractedName: String = "",
    val notes: String = "",
    val checks: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmergencyContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val relationship: String = "",
    val autoShareTrips: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPlace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val address: String = "",
    val category: String = "favorite",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TripRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pickup: String = "",
    val destination: String = "",
    val rideTier: String = "express",
    val driverName: String = "",
    val vehicleInfo: String = "",
    val licensePlate: String = "",
    val fareAmount: Double = 0.0,
    val distanceKm: Double = 0.0,
    val durationMin: Int = 0,
    val paymentMethod: String = "tarjeta",
    val status: String = "requested",
    val safetyPin: String = "4829",
    val rating: Int = 0,
    val tipAmount: Double = 0.0,
    val sosTriggered: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SosEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tripId: String = "",
    val triggerType: String = "emergency_button",
    val locationLabel: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DispatchRide(
    @DocumentId val id: String = "",
    val passengerUid: String = "",
    val passengerName: String = "",
    val driverUid: String = "",
    val driverName: String = "",
    val vehicleInfo: String = "",
    val licensePlate: String = "",
    val pickup: String = "",
    val extraStop: String = "",
    val destination: String = "",
    val driverNote: String = "",
    val rideTier: String = "express",
    val paymentMethod: String = "tarjeta",
    val fareAmount: Double = 0.0,
    val distanceKm: Double = 0.0,
    val durationMin: Int = 0,
    val safetyPin: String = "4829",
    val status: String = "open",
    val driverLat: Double = 0.0,
    val driverLng: Double = 0.0,
    val sosTriggered: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DispatchMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val fromDriver: Boolean = false,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class DocumentTypeOption(val code: String, val label: String, val helper: String) {
    INE("INE", "INE / Credencial para votar", "Frente legible con fotografía, nombre y marca de sexo."),
    PASAPORTE("PASAPORTE", "Pasaporte vigente", "Página principal con fotografía, nombre y datos legibles."),
    LICENCIA("LICENCIA", "Licencia de conducir", "Frente completo con foto visible y fecha de vigencia."),
    CEDULA("CEDULA", "Cédula / ID Nacional", "Documento oficial emitido por gobierno con fotografía.")
}

enum class RideTier(
    val code: String,
    val title: String,
    val subtitle: String,
    val etaMin: Int,
    val baseFare: Double,
    val perKm: Double,
    val seats: Int
) {
    EXPRESS("express", "SheRoad Express", "Rápido y accesible · Solo conductoras verificadas", 3, 42.0, 11.5, 4),
    CONFORT("confort", "SheRoad Confort", "Sedanes amplios · Conductoras mejor calificadas", 5, 58.0, 14.5, 4),
    NOCTURNO("nocturno", "SheRoad Nocturno", "Monitoreo activo 24/7 y parada iluminada", 4, 52.0, 13.5, 4),
    COMPARTIDO("compartido", "SheRoad Compartido", "Comparte ruta solo con otras mujeres verificadas", 6, 28.0, 7.5, 2)
}

enum class PaymentOption(val code: String, val label: String) {
    TARJETA("tarjeta", "Tarjeta"),
    EFECTIVO("efectivo", "Efectivo"),
    WALLET("sheroad_wallet", "SheRoad Wallet")
}

data class VerifiedDriverProfile(
    val name: String,
    val rating: Double,
    val totalTrips: Int,
    val vehicle: String,
    val plate: String,
    val avatarRes: Int,
    val etaMin: Int,
    val languages: String = "Español",
    val verifiedSince: String = "2024"
)

object SheRoadCatalog {
    val drivers = listOf(
        VerifiedDriverProfile(
            name = "Valentina Cruz",
            rating = 4.97,
            totalTrips = 1842,
            vehicle = "Nissan Versa Blanco 2023",
            plate = "SHR-482-M",
            avatarRes = R.drawable.img_driver_avatar_1,
            etaMin = 3,
            verifiedSince = "2023"
        ),
        VerifiedDriverProfile(
            name = "Mariana Ríos",
            rating = 4.95,
            totalTrips = 1215,
            vehicle = "Kia Forte Plata 2024",
            plate = "SHR-905-A",
            avatarRes = R.drawable.img_driver_avatar_2,
            etaMin = 4,
            verifiedSince = "2024"
        ),
        VerifiedDriverProfile(
            name = "Lucía Mendoza",
            rating = 4.99,
            totalTrips = 2410,
            vehicle = "Toyota Corolla Perla 2023",
            plate = "SHR-214-V",
            avatarRes = R.drawable.img_driver_avatar_1,
            etaMin = 5,
            verifiedSince = "2022"
        )
    )

    val quickDestinations = listOf(
        "Parque México, Condesa" to 4.2,
        "Aeropuerto Internacional T1" to 11.8,
        "Centro Histórico, Zócalo" to 5.6,
        "Polanco, Av. Masaryk 142" to 3.8,
        "Universidad Nacional CU" to 12.4,
        "Reforma 222, Juárez" to 2.9
    )

    val quickDestinationCoords = mapOf(
        "Parque México, Condesa" to (19.4126 to -99.1695),
        "Aeropuerto Internacional T1" to (19.4361 to -99.0719),
        "Centro Histórico, Zócalo" to (19.4326 to -99.1332),
        "Polanco, Av. Masaryk 142" to (19.4317 to -99.1904),
        "Universidad Nacional CU" to (19.3321 to -99.1870),
        "Reforma 222, Juárez" to (19.4290 to -99.1618)
    )

    val quickChatReplies = listOf(
        "¡Hola! Ya salgo en 1 minuto.",
        "Estoy en la entrada principal.",
        "Gracias por esperar, te veo en la esquina.",
        "¿Podemos confirmar mi PIN de viaje?"
    )
}

data class VerificationAiResult(
    val documentValid: Boolean,
    val documentTypeDetected: String,
    val extractedName: String,
    val faceMatchConfirmed: Boolean,
    val femaleIdentityConfirmed: Boolean,
    val livenessAssessment: String,
    val confidenceScore: Int,
    val status: String,
    val checks: List<String>,
    val notes: String
)

data class DriverRideRequest(
    val id: String,
    val passengerName: String,
    val pickup: String,
    val destination: String,
    val distanceKm: Double,
    val estimatedEarning: Double,
    val paymentLabel: String,
    val passengerVerified: Boolean = true
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
