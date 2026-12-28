package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DispatchMessage
import com.example.data.DispatchRepository
import com.example.data.DispatchRide
import com.example.data.DriverRideRequest
import com.example.data.EmergencyContact
import com.example.data.PaymentOption
import com.example.data.RideTier
import com.example.data.SavedPlace
import com.example.data.SheRoadCatalog
import com.example.data.SheRoadRepository
import com.example.data.SosEvent
import com.example.data.TripRecord
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VerificationAttempt
import com.example.data.VerifiedDriverProfile
import com.example.util.RoutePoint
import com.example.util.fetchStreetRoute
import com.example.util.isValidCoordinate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

enum class ActiveRideStage {
    IDLE,
    SELECTING_TIER,
    MATCHING,
    DRIVER_ASSIGNED,
    ARRIVING,
    IN_PROGRESS,
    COMPLETED
}

data class ChatMessage(
    val id: String,
    val fromDriver: Boolean,
    val text: String,
    val timestampLabel: String
)

data class ActiveRideState(
    val stage: ActiveRideStage = ActiveRideStage.IDLE,
    val tripId: String = "",
    val pickup: String = "Av. Paseo de la Reforma 222",
    val extraStop: String = "",
    val destination: String = "",
    val departureSlot: String = "Ahora",
    val driverNote: String = "",
    val couponCode: String = "",
    val couponDiscountPercent: Int = 0,
    val distanceKm: Double = 4.2,
    val durationMin: Int = 14,
    val selectedTier: RideTier = RideTier.EXPRESS,
    val selectedPayment: PaymentOption = PaymentOption.TARJETA,
    val assignedDriver: VerifiedDriverProfile = SheRoadCatalog.drivers.first(),
    val safetyPin: String = "4829",
    val progress: Float = 0f,
    val etaMinutesRemaining: Int = 3,
    val sosTriggered: Boolean = false,
    val pinConfirmed: Boolean = false,
    val gpsActive: Boolean = false,
    val gpsCoordsLabel: String = "",
    val pickupLat: Double = 0.0,
    val pickupLng: Double = 0.0,
    val destinationLat: Double = 0.0,
    val destinationLng: Double = 0.0,
    val extraStopLat: Double = 0.0,
    val extraStopLng: Double = 0.0,
    val routePoints: List<RoutePoint> = emptyList(),
    val isStreetRoute: Boolean = false,
    val routeLoading: Boolean = false,
    val dispatchRideId: String = "",
    val isLiveMatched: Boolean = false,
    val driverLiveLat: Double = 0.0,
    val driverLiveLng: Double = 0.0,
    val routeDeviationDetected: Boolean = false,
    val routeDeviationResolved: Boolean = false,
    val chatMessages: List<ChatMessage> = emptyList()
) {
    val rawFare: Double
        get() {
            val stopSurcharge = if (extraStop.isNotBlank()) 18.0 else 0.0
            return ((selectedTier.baseFare + selectedTier.perKm * distanceKm + stopSurcharge) * 10.0).roundToInt() / 10.0
        }

    val estimatedFare: Double
        get() {
            val multiplier = (100 - couponDiscountPercent.coerceIn(0, 50)) / 100.0
            return ((rawFare * multiplier) * 10.0).roundToInt() / 10.0
        }
}

data class SavedCardAlias(
    val id: String,
    val brand: String,
    val last4: String,
    val label: String
)

data class WalletUiState(
    val balanceMxn: Double = 320.0,
    val cards: List<SavedCardAlias> = listOf(
        SavedCardAlias(id = "card_default_1", brand = "Visa", last4 = "4242", label = "Tarjeta principal")
    ),
    val selectedCardId: String? = "card_default_1"
) {
    val selectedCard: SavedCardAlias?
        get() = cards.firstOrNull { it.id == selectedCardId } ?: cards.firstOrNull()
}

data class DriverModeUiState(
    val isOnline: Boolean = false,
    val todayEarnings: Double = 485.0,
    val completedToday: Int = 4,
    val pendingRequest: DriverRideRequest? = null,
    val acceptedRequest: DriverRideRequest? = null,
    val liveOpenRides: List<DispatchRide> = emptyList(),
    val activeLiveRide: DispatchRide? = null,
    val driverChatMessages: List<ChatMessage> = emptyList()
)

class SheRoadViewModel(
    private val repository: SheRoadRepository,
    private val dispatchRepository: DispatchRepository
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(): StateFlow<UiState<T>> = this
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(rootError.message ?: "No se pudieron cargar los datos."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile().toUiStateFlow()

    val emergencyContactsState: StateFlow<UiState<List<EmergencyContact>>> =
        repository.observeEmergencyContacts().toUiStateFlow()

    val savedPlacesState: StateFlow<UiState<List<SavedPlace>>> =
        repository.observeSavedPlaces().toUiStateFlow()

    val tripsState: StateFlow<UiState<List<TripRecord>>> =
        repository.observeTrips().toUiStateFlow()

    val sosEventsState: StateFlow<UiState<List<SosEvent>>> =
        repository.observeSosEvents().toUiStateFlow()

    val verificationAttemptsState: StateFlow<UiState<List<VerificationAttempt>>> =
        repository.observeVerificationAttempts().toUiStateFlow()

    private val _activeRide = MutableStateFlow(ActiveRideState())
    val activeRide: StateFlow<ActiveRideState> = _activeRide.asStateFlow()

    private val _wallet = MutableStateFlow(WalletUiState())
    val wallet: StateFlow<WalletUiState> = _wallet.asStateFlow()

    private val _driverMode = MutableStateFlow(DriverModeUiState())
    val driverMode: StateFlow<DriverModeUiState> = _driverMode.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _sosSheetVisible = MutableStateFlow(false)
    val sosSheetVisible: StateFlow<Boolean> = _sosSheetVisible.asStateFlow()

    private var rideSimulationJob: Job? = null
    private var livePassengerRideJob: Job? = null
    private var livePassengerChatJob: Job? = null
    private var driverRequestJob: Job? = null
    private var driverOpenRidesJob: Job? = null
    private var driverActiveRideJob: Job? = null
    private var driverChatJob: Job? = null
    private var routeFetchJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile().onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "No se pudo inicializar el perfil."
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun openSosSheet() {
        _sosSheetVisible.value = true
    }

    fun closeSosSheet() {
        _sosSheetVisible.value = false
    }

    fun setPickup(pickup: String) {
        _activeRide.value = _activeRide.value.copy(pickup = pickup, gpsActive = false, gpsCoordsLabel = "")
    }

    fun setGpsPickup(label: String, coordsLabel: String, lat: Double = 0.0, lng: Double = 0.0) {
        _activeRide.value = _activeRide.value.copy(
            pickup = label,
            gpsActive = true,
            gpsCoordsLabel = coordsLabel,
            pickupLat = lat,
            pickupLng = lng
        )
        if (_activeRide.value.destination.isNotBlank()) {
            refreshStreetRoute()
        }
    }

    fun topUpWallet(amount: Double) {
        if (amount <= 0.0) return
        val next = ((_wallet.value.balanceMxn + amount) * 100.0).roundToInt() / 100.0
        _wallet.value = _wallet.value.copy(balanceMxn = next)
        _snackbarMessage.value = "Saldo de prueba recargado: +$${amount.roundToInt()} MXN."
    }

    fun addCardAlias(brand: String, last4: String, label: String) {
        val cleanLast4 = last4.filter { it.isDigit() }
        if (cleanLast4.length != 4) {
            _snackbarMessage.value = "Ingresa únicamente los últimos 4 dígitos de tu tarjeta."
            return
        }
        val newCard = SavedCardAlias(
            id = "card_${System.currentTimeMillis()}",
            brand = brand.trim().ifBlank { "Tarjeta" }.take(20),
            last4 = cleanLast4,
            label = label.trim().ifBlank { "Tarjeta personal" }.take(32)
        )
        val current = _wallet.value
        _wallet.value = current.copy(
            cards = current.cards + newCard,
            selectedCardId = newCard.id
        )
        _snackbarMessage.value = "${newCard.brand} •••• ${newCard.last4} guardada como alias."
    }

    fun removeCardAlias(cardId: String) {
        val current = _wallet.value
        val remaining = current.cards.filterNot { it.id == cardId }
        _wallet.value = current.copy(
            cards = remaining,
            selectedCardId = if (current.selectedCardId == cardId) remaining.firstOrNull()?.id else current.selectedCardId
        )
        _snackbarMessage.value = "Alias de tarjeta eliminado."
    }

    fun selectCardAlias(cardId: String) {
        _wallet.value = _wallet.value.copy(selectedCardId = cardId)
    }

    fun setExtraStop(stop: String, lat: Double = 0.0, lng: Double = 0.0) {
        val current = _activeRide.value
        val cleaned = stop.take(100)
        val stopLat = if (cleaned.isBlank()) 0.0 else if (lat != 0.0 || lng != 0.0) lat else current.extraStopLat
        val stopLng = if (cleaned.isBlank()) 0.0 else if (lat != 0.0 || lng != 0.0) lng else current.extraStopLng
        _activeRide.value = current.copy(
            extraStop = cleaned,
            extraStopLat = stopLat,
            extraStopLng = stopLng
        )
        if (cleaned.isBlank() || isValidCoordinate(stopLat, stopLng)) {
            refreshStreetRoute()
        }
    }

    fun setDepartureSlot(slot: String) {
        _activeRide.value = _activeRide.value.copy(departureSlot = slot)
    }

    fun setDriverNote(note: String) {
        _activeRide.value = _activeRide.value.copy(driverNote = note.take(120))
    }

    fun applyCoupon(code: String) {
        when (code.trim().uppercase()) {
            "SHEROAD20" -> {
                _activeRide.value = _activeRide.value.copy(couponCode = "SHEROAD20", couponDiscountPercent = 20)
                _snackbarMessage.value = "Cupón SHEROAD20 aplicado: 20% de descuento."
            }
            "SEGURA15" -> {
                _activeRide.value = _activeRide.value.copy(couponCode = "SEGURA15", couponDiscountPercent = 15)
                _snackbarMessage.value = "Cupón SEGURA15 aplicado: 15% de descuento."
            }
            "" -> {
                _activeRide.value = _activeRide.value.copy(couponCode = "", couponDiscountPercent = 0)
            }
            else -> {
                _snackbarMessage.value = "Cupón no válido. Prueba SHEROAD20 o SEGURA15."
            }
        }
    }

    fun selectDestination(
        destination: String,
        distanceKm: Double = 4.6,
        lat: Double = 0.0,
        lng: Double = 0.0
    ) {
        val catalogCoords = if (!isValidCoordinate(lat, lng)) {
            SheRoadCatalog.quickDestinationCoords[destination]
        } else {
            null
        }
        val resolvedLat = if (isValidCoordinate(lat, lng)) lat else (catalogCoords?.first ?: 0.0)
        val resolvedLng = if (isValidCoordinate(lat, lng)) lng else (catalogCoords?.second ?: 0.0)
        val duration = (distanceKm * 3.1).roundToInt().coerceIn(7, 45)
        _activeRide.value = _activeRide.value.copy(
            destination = destination,
            destinationLat = resolvedLat,
            destinationLng = resolvedLng,
            distanceKm = distanceKm,
            durationMin = duration,
            routePoints = emptyList(),
            isStreetRoute = false,
            stage = ActiveRideStage.SELECTING_TIER
        )
        if (isValidCoordinate(resolvedLat, resolvedLng)) {
            refreshStreetRoute()
        }
    }

    private fun refreshStreetRoute() {
        val current = _activeRide.value
        val destLat = current.destinationLat
        val destLng = current.destinationLng
        if (!isValidCoordinate(destLat, destLng)) return

        val pickupLat = if (isValidCoordinate(current.pickupLat, current.pickupLng)) {
            current.pickupLat
        } else {
            19.4270 // Paseo de la Reforma 222 default pickup when GPS not yet set
        }
        val pickupLng = if (isValidCoordinate(current.pickupLat, current.pickupLng)) {
            current.pickupLng
        } else {
            -99.1677
        }
        val stopPoint = if (current.extraStop.isNotBlank() &&
            isValidCoordinate(current.extraStopLat, current.extraStopLng)
        ) {
            RoutePoint(current.extraStopLat, current.extraStopLng)
        } else {
            null
        }

        routeFetchJob?.cancel()
        _activeRide.value = _activeRide.value.copy(routeLoading = true)
        routeFetchJob = viewModelScope.launch {
            val result = fetchStreetRoute(
                pickup = RoutePoint(pickupLat, pickupLng),
                destination = RoutePoint(destLat, destLng),
                extraStop = stopPoint
            )
            _activeRide.value = _activeRide.value.copy(
                routePoints = result.points,
                distanceKm = result.distanceKm,
                durationMin = result.durationMin,
                isStreetRoute = result.isStreetRoute,
                routeLoading = false
            )
        }
    }

    fun selectRideTier(tier: RideTier) {
        _activeRide.value = _activeRide.value.copy(selectedTier = tier)
    }

    fun selectPayment(payment: PaymentOption) {
        _activeRide.value = _activeRide.value.copy(selectedPayment = payment)
    }

    fun swapLocations() {
        val current = _activeRide.value
        if (current.destination.isNotBlank()) {
            _activeRide.value = current.copy(
                pickup = current.destination,
                destination = current.pickup,
                pickupLat = current.destinationLat,
                pickupLng = current.destinationLng,
                destinationLat = current.pickupLat,
                destinationLng = current.pickupLng
            )
            refreshStreetRoute()
        }
    }

    fun resetRideSelection() {
        rideSimulationJob?.cancel()
        livePassengerRideJob?.cancel()
        livePassengerChatJob?.cancel()
        routeFetchJob?.cancel()
        _activeRide.value = _activeRide.value.copy(
            stage = ActiveRideStage.IDLE,
            tripId = "",
            dispatchRideId = "",
            isLiveMatched = false,
            driverLiveLat = 0.0,
            driverLiveLng = 0.0,
            destinationLat = 0.0,
            destinationLng = 0.0,
            extraStopLat = 0.0,
            extraStopLng = 0.0,
            routePoints = emptyList(),
            isStreetRoute = false,
            routeLoading = false,
            extraStop = "",
            driverNote = "",
            departureSlot = "Ahora",
            progress = 0f,
            sosTriggered = false,
            pinConfirmed = false,
            routeDeviationDetected = false,
            routeDeviationResolved = false,
            chatMessages = emptyList()
        )
    }

    fun requestRide(userProfile: UserProfile?) {
        val current = _activeRide.value
        if (current.destination.isBlank()) {
            _snackbarMessage.value = "Selecciona un destino primero."
            return
        }
        val demoDriver = SheRoadCatalog.drivers.random()
        val pin = userProfile?.safetyPin?.takeIf { it.length in 4..6 }
            ?: Random.nextInt(1000, 9999).toString()

        rideSimulationJob?.cancel()
        livePassengerRideJob?.cancel()
        livePassengerChatJob?.cancel()
        _activeRide.value = current.copy(
            stage = ActiveRideStage.MATCHING,
            assignedDriver = demoDriver,
            safetyPin = pin,
            dispatchRideId = "",
            isLiveMatched = false,
            driverLiveLat = 0.0,
            driverLiveLng = 0.0,
            etaMinutesRemaining = demoDriver.etaMin,
            progress = 0f,
            sosTriggered = false,
            pinConfirmed = false,
            routeDeviationDetected = false,
            routeDeviationResolved = false,
            chatMessages = emptyList()
        )

        livePassengerRideJob = viewModelScope.launch {
            val fare = _activeRide.value.estimatedFare
            val passengerName = userProfile?.displayName?.ifBlank { "Pasajera SheRoad" } ?: "Pasajera SheRoad"
            val dispatchResult = dispatchRepository.createOpenRide(
                passengerName = passengerName,
                pickup = _activeRide.value.pickup,
                extraStop = _activeRide.value.extraStop,
                destination = _activeRide.value.destination,
                driverNote = _activeRide.value.driverNote,
                tier = _activeRide.value.selectedTier,
                paymentMethod = _activeRide.value.selectedPayment,
                fareAmount = fare,
                distanceKm = _activeRide.value.distanceKm,
                durationMin = _activeRide.value.durationMin,
                safetyPin = pin
            )
            val createdDispatchId = dispatchResult.getOrElse { e ->
                _snackbarMessage.value = "No se pudo publicar en cola en vivo: ${e.localizedMessage}"
                ""
            }
            if (createdDispatchId.isBlank()) {
                return@launch
            }
            _activeRide.value = _activeRide.value.copy(dispatchRideId = createdDispatchId)

            dispatchRepository.observeRide(createdDispatchId)
                .catch { e ->
                    _snackbarMessage.value = "Sincronización en vivo pausada: ${e.localizedMessage}"
                }
                .collect { ride ->
                    if (ride == null) return@collect
                    when (ride.status) {
                        "open" -> Unit
                        "accepted" -> {
                            val wasMatched = _activeRide.value.isLiveMatched
                            val liveDriver = _activeRide.value.assignedDriver.copy(
                                name = ride.driverName.ifBlank { "Conductora verificada" },
                                vehicle = ride.vehicleInfo.ifBlank { "Vehículo verificado" },
                                plate = ride.licensePlate.ifBlank { "SHR-LIVE" }
                            )
                            if (!wasMatched) {
                                startPassengerLiveChat(createdDispatchId)
                                viewModelScope.launch {
                                    val tId = repository.createTrip(
                                        pickup = ride.pickup,
                                        destination = ride.destination,
                                        tier = _activeRide.value.selectedTier,
                                        driver = liveDriver,
                                        fareAmount = ride.fareAmount,
                                        distanceKm = ride.distanceKm,
                                        durationMin = ride.durationMin,
                                        paymentMethod = _activeRide.value.selectedPayment,
                                        safetyPin = ride.safetyPin
                                    ).getOrDefault("")
                                    if (tId.isNotBlank()) {
                                        _activeRide.value = _activeRide.value.copy(tripId = tId)
                                    }
                                }
                            }
                            _activeRide.value = _activeRide.value.copy(
                                stage = ActiveRideStage.DRIVER_ASSIGNED,
                                isLiveMatched = true,
                                assignedDriver = liveDriver,
                                driverLiveLat = ride.driverLat,
                                driverLiveLng = ride.driverLng,
                                progress = 0.10f
                            )
                        }
                        "arriving" -> {
                            _activeRide.value = _activeRide.value.copy(
                                stage = ActiveRideStage.ARRIVING,
                                isLiveMatched = true,
                                driverLiveLat = ride.driverLat,
                                driverLiveLng = ride.driverLng,
                                etaMinutesRemaining = 1,
                                progress = 0.25f
                            )
                        }
                        "in_progress" -> {
                            val tId = _activeRide.value.tripId
                            if (tId.isNotBlank() && _activeRide.value.stage != ActiveRideStage.IN_PROGRESS) {
                                viewModelScope.launch { repository.updateTripStatus(tId, "in_progress") }
                            }
                            _activeRide.value = _activeRide.value.copy(
                                stage = ActiveRideStage.IN_PROGRESS,
                                isLiveMatched = true,
                                pinConfirmed = true,
                                driverLiveLat = ride.driverLat,
                                driverLiveLng = ride.driverLng,
                                progress = _activeRide.value.progress.coerceAtLeast(0.48f)
                            )
                        }
                        "completed" -> {
                            val tId = _activeRide.value.tripId
                            if (tId.isNotBlank()) {
                                viewModelScope.launch { repository.updateTripStatus(tId, "completed") }
                            }
                            _activeRide.value = _activeRide.value.copy(
                                stage = ActiveRideStage.COMPLETED,
                                isLiveMatched = true,
                                progress = 1f,
                                etaMinutesRemaining = 0
                            )
                        }
                        "cancelled" -> {
                            if (_activeRide.value.stage != ActiveRideStage.IDLE) {
                                _snackbarMessage.value = "El viaje fue cancelado."
                                resetRideSelection()
                            }
                        }
                    }
                }
        }
    }

    private fun startPassengerLiveChat(rideId: String) {
        livePassengerChatJob?.cancel()
        livePassengerChatJob = viewModelScope.launch {
            dispatchRepository.observeMessages(rideId)
                .catch { /* keep UI intact if listener drops */ }
                .collect { msgs ->
                    _activeRide.value = _activeRide.value.copy(
                        chatMessages = msgs.map { it.toChatMessage() }
                    )
                }
        }
    }

    fun continueWithDemoDriver() {
        val current = _activeRide.value
        if (current.stage != ActiveRideStage.MATCHING) return
        val dispatchId = current.dispatchRideId
        livePassengerRideJob?.cancel()
        livePassengerChatJob?.cancel()
        if (dispatchId.isNotBlank()) {
            viewModelScope.launch { dispatchRepository.passengerCancelRide(dispatchId) }
        }

        val driver = SheRoadCatalog.drivers.random()
        rideSimulationJob?.cancel()
        rideSimulationJob = viewModelScope.launch {
            val fare = _activeRide.value.estimatedFare
            val createdTripId = repository.createTrip(
                pickup = _activeRide.value.pickup,
                destination = _activeRide.value.destination,
                tier = _activeRide.value.selectedTier,
                driver = driver,
                fareAmount = fare,
                distanceKm = _activeRide.value.distanceKm,
                durationMin = _activeRide.value.durationMin,
                paymentMethod = _activeRide.value.selectedPayment,
                safetyPin = current.safetyPin
            ).getOrDefault("")

            _activeRide.value = _activeRide.value.copy(
                stage = ActiveRideStage.DRIVER_ASSIGNED,
                tripId = createdTripId,
                dispatchRideId = "",
                isLiveMatched = false,
                assignedDriver = driver,
                progress = 0.08f,
                chatMessages = listOf(
                    ChatMessage(
                        id = "welcome_1",
                        fromDriver = true,
                        text = "¡Hola! Soy ${driver.name}, tu conductora de prueba. Estoy en camino en ${driver.vehicle} (${driver.plate}).",
                        timestampLabel = "Ahora"
                    )
                )
            )

            delay(3200)
            if (createdTripId.isNotBlank()) {
                repository.updateTripStatus(createdTripId, "arriving")
            }
            _activeRide.value = _activeRide.value.copy(
                stage = ActiveRideStage.ARRIVING,
                etaMinutesRemaining = 1,
                progress = 0.25f
            )
        }
    }

    fun confirmPinAndStartRide() {
        val current = _activeRide.value
        if (current.stage != ActiveRideStage.DRIVER_ASSIGNED && current.stage != ActiveRideStage.ARRIVING) {
            return
        }
        if (current.isLiveMatched && current.dispatchRideId.isNotBlank()) {
            viewModelScope.launch {
                dispatchRepository.passengerStartRide(current.dispatchRideId)
                    .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
            }
            return
        }
        rideSimulationJob?.cancel()
        _activeRide.value = current.copy(
            stage = ActiveRideStage.IN_PROGRESS,
            pinConfirmed = true,
            progress = 0.30f,
            etaMinutesRemaining = current.durationMin
        )
        rideSimulationJob = viewModelScope.launch {
            if (current.tripId.isNotBlank()) {
                repository.updateTripStatus(current.tripId, "in_progress")
            }
            val steps = 10
            for (i in 1..steps) {
                delay(1800)
                val p = 0.30f + (0.70f * i / steps)
                val remaining = ((1f - (i.toFloat() / steps)) * current.durationMin).roundToInt().coerceAtLeast(1)
                val currentState = _activeRide.value
                val shouldAlertDeviation = i == 4 && !currentState.routeDeviationResolved
                _activeRide.value = currentState.copy(
                    progress = p,
                    etaMinutesRemaining = if (i == steps) 0 else remaining,
                    routeDeviationDetected = currentState.routeDeviationDetected || shouldAlertDeviation
                )
            }
            if (current.tripId.isNotBlank()) {
                repository.updateTripStatus(current.tripId, "completed")
            }
            _activeRide.value = _activeRide.value.copy(
                stage = ActiveRideStage.COMPLETED,
                progress = 1f,
                etaMinutesRemaining = 0
            )
        }
    }

    fun cancelActiveRide() {
        val current = _activeRide.value
        rideSimulationJob?.cancel()
        livePassengerRideJob?.cancel()
        livePassengerChatJob?.cancel()
        viewModelScope.launch {
            if (current.dispatchRideId.isNotBlank()) {
                dispatchRepository.passengerCancelRide(current.dispatchRideId)
            }
            if (current.tripId.isNotBlank()) {
                repository.updateTripStatus(current.tripId, "cancelled")
            }
        }
        resetRideSelection()
        _snackbarMessage.value = "Viaje cancelado."
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val current = _activeRide.value
        if (current.isLiveMatched && current.dispatchRideId.isNotBlank()) {
            viewModelScope.launch {
                dispatchRepository.sendMessage(
                    rideId = current.dispatchRideId,
                    senderName = "Pasajera",
                    fromDriver = false,
                    text = trimmed
                ).onFailure { e -> _snackbarMessage.value = e.localizedMessage }
            }
            return
        }
        val newMsg = ChatMessage(
            id = "u_${System.currentTimeMillis()}",
            fromDriver = false,
            text = trimmed,
            timestampLabel = "Ahora"
        )
        _activeRide.value = current.copy(chatMessages = current.chatMessages + newMsg)

        viewModelScope.launch {
            delay(1100)
            val reply = when {
                trimmed.contains("PIN", ignoreCase = true) ->
                    "Claro, tu PIN de abordaje es ${current.safetyPin}. Te lo pediré antes de iniciar."
                trimmed.contains("entrada", ignoreCase = true) ->
                    "Perfecto, ya te ubiqué en la entrada. Llevo las intermitentes encendidas."
                trimmed.contains("esper", ignoreCase = true) ->
                    "Sin problema, te espero con calma hasta 3 minutos."
                else ->
                    "¡Recibido! Ya voy llegando al punto de encuentro."
            }
            val driverMsg = ChatMessage(
                id = "d_${System.currentTimeMillis()}",
                fromDriver = true,
                text = reply,
                timestampLabel = "Ahora"
            )
            _activeRide.value = _activeRide.value.copy(
                chatMessages = _activeRide.value.chatMessages + driverMsg
            )
        }
    }

    fun acknowledgeRouteDeviation(allOk: Boolean) {
        _activeRide.value = _activeRide.value.copy(
            routeDeviationDetected = false,
            routeDeviationResolved = true
        )
        if (allOk) {
            _snackbarMessage.value = "Confirmado: seguimos monitoreando tu ruta segura."
        } else {
            triggerSosAlert(
                triggerType = "deviation_check",
                notes = "La pasajera reportó un desvío inesperado durante el viaje."
            )
            openSosSheet()
        }
    }

    fun submitTripRating(rating: Int, tipAmount: Double) {
        val current = _activeRide.value
        val tripId = current.tripId
        val totalCharged = current.estimatedFare + tipAmount
        viewModelScope.launch {
            if (current.selectedPayment == PaymentOption.WALLET) {
                val newBalance = (_wallet.value.balanceMxn - totalCharged).coerceAtLeast(0.0)
                _wallet.value = _wallet.value.copy(
                    balanceMxn = (newBalance * 100.0).roundToInt() / 100.0
                )
            }
            if (tripId.isNotBlank()) {
                repository.rateCompletedTrip(tripId, rating, tipAmount)
                    .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
            }
            val tipMsg = if (tipAmount > 0.0) " (incluye propina de $${tipAmount.roundToInt()})" else ""
            _snackbarMessage.value = "¡Gracias por calificar tu viaje seguro en SheRoad$tipMsg!"
            resetRideSelection()
        }
    }

    fun triggerSosAlert(triggerType: String, notes: String) {
        val current = _activeRide.value
        _activeRide.value = current.copy(sosTriggered = true)
        viewModelScope.launch {
            if (current.tripId.isNotBlank() &&
                current.stage in listOf(
                    ActiveRideStage.DRIVER_ASSIGNED,
                    ActiveRideStage.ARRIVING,
                    ActiveRideStage.IN_PROGRESS
                )
            ) {
                repository.markTripSosTriggered(current.tripId)
            }
            if (current.dispatchRideId.isNotBlank() && current.isLiveMatched) {
                dispatchRepository.flagRideSos(current.dispatchRideId)
            }
            val locLabel = if (current.destination.isNotBlank() && current.stage != ActiveRideStage.IDLE) {
                "${current.pickup} → ${current.destination}"
            } else {
                current.pickup
            }
            repository.recordSosEvent(
                tripId = current.tripId,
                triggerType = triggerType,
                locationLabel = locLabel,
                notes = notes
            ).onSuccess {
                _snackbarMessage.value = when (triggerType) {
                    "silent_alert" -> "Alerta silenciosa registrada y guardada en tu centro de seguridad."
                    "deviation_check" -> "Desvío de ruta registrado en tu historial de seguridad."
                    "share_location" -> "Ubicación de viaje lista para compartir con tus contactos."
                    else -> "Alerta SOS registrada. Puedes llamar al 911 o avisar a tus contactos."
                }
            }.onFailure { e ->
                _snackbarMessage.value = "Error al registrar evento SOS: ${e.localizedMessage}"
            }
        }
    }

    fun addEmergencyContact(name: String, phone: String, relationship: String, autoShare: Boolean) {
        viewModelScope.launch {
            repository.addEmergencyContact(name, phone, relationship, autoShare)
                .onSuccess { _snackbarMessage.value = "Contacto de emergencia guardado." }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "No se pudo guardar." }
        }
    }

    fun deleteEmergencyContact(contactId: String) {
        viewModelScope.launch {
            repository.deleteEmergencyContact(contactId)
                .onSuccess { _snackbarMessage.value = "Contacto eliminado." }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
        }
    }

    fun addSavedPlace(label: String, address: String, category: String) {
        viewModelScope.launch {
            repository.addSavedPlace(label, address, category)
                .onSuccess { _snackbarMessage.value = "Lugar guardado." }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "No se pudo guardar." }
        }
    }

    fun deleteSavedPlace(placeId: String) {
        viewModelScope.launch {
            repository.deleteSavedPlace(placeId)
                .onSuccess { _snackbarMessage.value = "Lugar eliminado." }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
        }
    }

    fun updateProfile(displayName: String, phone: String, role: String, safetyPin: String) {
        viewModelScope.launch {
            repository.updateProfileInfo(displayName, phone, role, safetyPin)
                .onSuccess { _snackbarMessage.value = "Perfil actualizado." }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Error al actualizar perfil." }
        }
    }

    // --- Driver Mode (Live Multi-Device Firestore Dispatch + Optional Demo) ---
    fun toggleDriverOnline(online: Boolean, isVerified: Boolean) {
        if (online && !isVerified) {
            _snackbarMessage.value = "Para conectarte como conductora debes completar tu verificación de identidad."
            return
        }
        driverRequestJob?.cancel()
        driverOpenRidesJob?.cancel()
        _driverMode.value = _driverMode.value.copy(
            isOnline = online,
            pendingRequest = null,
            liveOpenRides = if (online) _driverMode.value.liveOpenRides else emptyList()
        )
        if (online) {
            driverOpenRidesJob = viewModelScope.launch {
                dispatchRepository.observeOpenRides()
                    .catch { e ->
                        _snackbarMessage.value = "Error al leer solicitudes en vivo: ${e.localizedMessage}"
                    }
                    .collect { rides ->
                        _driverMode.value = _driverMode.value.copy(liveOpenRides = rides)
                    }
            }
        }
    }

    fun triggerDemoDriverRequest() {
        if (!_driverMode.value.isOnline || _driverMode.value.acceptedRequest != null || _driverMode.value.activeLiveRide != null) {
            return
        }
        _driverMode.value = _driverMode.value.copy(
            pendingRequest = DriverRideRequest(
                id = "req_${System.currentTimeMillis()}",
                passengerName = "Ana Paula G. (Demo)",
                pickup = "Metro Insurgentes, Salida Sur",
                destination = "Plaza Carso, Polanco",
                distanceKm = 5.4,
                estimatedEarning = 138.0,
                paymentLabel = "Tarjeta • Prueba"
            )
        )
    }

    fun acceptLiveRide(ride: DispatchRide, driverProfile: UserProfile?) {
        val driverName = driverProfile?.displayName?.ifBlank { "Conductora Verificada" } ?: "Conductora Verificada"
        val vehicleInfo = "Sedán verificado SheRoad"
        val licensePlate = "SHR-LIVE"
        viewModelScope.launch {
            dispatchRepository.claimOpenRide(ride.id, driverName, vehicleInfo, licensePlate)
                .onSuccess {
                    _snackbarMessage.value = "Solicitud en vivo aceptada. Coordina con ${ride.passengerName}."
                    driverActiveRideJob?.cancel()
                    driverActiveRideJob = viewModelScope.launch {
                        dispatchRepository.observeRide(ride.id)
                            .catch { /* ignore transient drops */ }
                            .collect { updated ->
                                if (updated == null) return@collect
                                if (updated.status == "cancelled") {
                                    _driverMode.value = _driverMode.value.copy(
                                        activeLiveRide = null,
                                        driverChatMessages = emptyList()
                                    )
                                    driverChatJob?.cancel()
                                    _snackbarMessage.value = "La pasajera canceló la solicitud."
                                } else if (updated.status == "completed") {
                                    _driverMode.value = _driverMode.value.copy(
                                        activeLiveRide = null,
                                        driverChatMessages = emptyList(),
                                        todayEarnings = _driverMode.value.todayEarnings + updated.fareAmount,
                                        completedToday = _driverMode.value.completedToday + 1
                                    )
                                    driverChatJob?.cancel()
                                } else {
                                    _driverMode.value = _driverMode.value.copy(activeLiveRide = updated)
                                }
                            }
                    }
                    driverChatJob?.cancel()
                    driverChatJob = viewModelScope.launch {
                        dispatchRepository.observeMessages(ride.id)
                            .catch { /* ignore transient drops */ }
                            .collect { msgs ->
                                _driverMode.value = _driverMode.value.copy(
                                    driverChatMessages = msgs.map { it.toChatMessage() }
                                )
                            }
                    }
                }
                .onFailure { e ->
                    _snackbarMessage.value = e.localizedMessage ?: "No se pudo tomar la solicitud."
                }
        }
    }

    fun updateLiveRideStatusByDriver(nextStatus: String) {
        val active = _driverMode.value.activeLiveRide ?: return
        viewModelScope.launch {
            dispatchRepository.updateDriverRide(active.id, status = nextStatus)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
        }
    }

    fun pushDriverLiveGps(lat: Double, lng: Double) {
        val active = _driverMode.value.activeLiveRide ?: return
        viewModelScope.launch {
            dispatchRepository.updateDriverRide(active.id, driverLat = lat, driverLng = lng)
        }
    }

    fun sendDriverChatMessage(text: String, driverProfile: UserProfile?) {
        val active = _driverMode.value.activeLiveRide ?: return
        val sender = driverProfile?.displayName?.ifBlank { "Conductora" } ?: "Conductora"
        viewModelScope.launch {
            dispatchRepository.sendMessage(active.id, sender, fromDriver = true, text = text)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage }
        }
    }

    fun acceptDriverRequest() {
        val pending = _driverMode.value.pendingRequest ?: return
        _driverMode.value = _driverMode.value.copy(
            pendingRequest = null,
            acceptedRequest = pending
        )
        _snackbarMessage.value = "Viaje de prueba aceptado. Dirígete al punto de encuentro de ${pending.passengerName}."
    }

    fun declineDriverRequest() {
        _driverMode.value = _driverMode.value.copy(pendingRequest = null)
    }

    fun completeDriverRide() {
        val active = _driverMode.value.acceptedRequest ?: return
        _driverMode.value = _driverMode.value.copy(
            acceptedRequest = null,
            todayEarnings = _driverMode.value.todayEarnings + active.estimatedEarning,
            completedToday = _driverMode.value.completedToday + 1
        )
        _snackbarMessage.value = "¡Viaje completado! +$${active.estimatedEarning.roundToInt()} MXN sumados."
    }

    override fun onCleared() {
        super.onCleared()
        rideSimulationJob?.cancel()
        livePassengerRideJob?.cancel()
        livePassengerChatJob?.cancel()
        driverRequestJob?.cancel()
        driverOpenRidesJob?.cancel()
        driverActiveRideJob?.cancel()
        driverChatJob?.cancel()
    }
}

private fun DispatchMessage.toChatMessage(): ChatMessage = ChatMessage(
    id = id.ifBlank { "m_${senderUid}_${text.hashCode()}" },
    fromDriver = fromDriver,
    text = text,
    timestampLabel = "En vivo"
)
