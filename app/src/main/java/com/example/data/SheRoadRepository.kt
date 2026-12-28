package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class SheRoadRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para continuar.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.handleFirestoreStreamError(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val ref = userDoc(uid)
            path = ref.path
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid)
                Result.success(existing)
            } else {
                val displayName = (user?.displayName?.takeIf { it.isNotBlank() } ?: "Usuaria SheRoad")
                    .take(80)
                val email = user?.email.orEmpty().take(160)
                val phone = user?.phoneNumber.orEmpty().take(30)
                val pin = Random.nextInt(1000, 9999).toString()
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "phone" to phone,
                    "role" to "passenger",
                    "verificationStatus" to "unverified",
                    "documentType" to "",
                    "verificationConfidence" to 0,
                    "verificationSummary" to "",
                    "genderConfirmed" to false,
                    "safetyPin" to pin,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        userId = uid,
                        displayName = displayName,
                        email = email,
                        phone = phone,
                        role = "passenger",
                        verificationStatus = "unverified",
                        safetyPin = pin
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.GET, path)
        )
    }

    suspend fun updateProfileInfo(
        displayName: String,
        phone: String,
        role: String,
        safetyPin: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "El nombre no puede estar vacío." }
            val cleanPin = safetyPin.trim().take(6)
            require(cleanPin.length in 4..6) { "El PIN de seguridad debe tener entre 4 y 6 dígitos." }
            val cleanRole = if (role in listOf("passenger", "driver", "both")) role else "passenger"

            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "displayName" to cleanName,
                    "phone" to phone.trim().take(30),
                    "role" to cleanRole,
                    "safetyPin" to cleanPin,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVerificationOutcome(
        documentType: String,
        aiResult: VerificationAiResult
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/verification_attempts"
        return try {
            val uid = requireUserId()
            val safeDocType = if (documentType in listOf("INE", "PASAPORTE", "LICENCIA", "CEDULA")) {
                documentType
            } else {
                "INE"
            }
            val safeStatus = if (aiResult.status in listOf("verified", "rejected", "manual_review")) {
                aiResult.status
            } else {
                "manual_review"
            }
            val score = aiResult.confidenceScore.coerceIn(0, 100)
            val safeChecks = aiResult.checks.take(10).map { it.take(120) }

            val attemptRef = userDoc(uid).collection("verification_attempts").document()
            path = attemptRef.path
            val attemptPayload = mapOf(
                "userId" to uid,
                "documentType" to safeDocType,
                "status" to safeStatus,
                "documentValid" to aiResult.documentValid,
                "faceMatchConfirmed" to aiResult.faceMatchConfirmed,
                "femaleIdentityConfirmed" to aiResult.femaleIdentityConfirmed,
                "confidenceScore" to score,
                "extractedName" to aiResult.extractedName.take(100),
                "notes" to aiResult.notes.take(600),
                "checks" to safeChecks,
                "createdAt" to FieldValue.serverTimestamp()
            )
            attemptRef.set(attemptPayload).await()

            val profileStatus = when (safeStatus) {
                "verified" -> "verified"
                "rejected" -> "rejected"
                else -> "pending"
            }
            val profileRef = userDoc(uid)
            path = profileRef.path
            profileRef.update(
                mapOf(
                    "verificationStatus" to profileStatus,
                    "documentType" to safeDocType,
                    "verificationConfidence" to score,
                    "verificationSummary" to aiResult.notes.take(500),
                    "genderConfirmed" to (safeStatus == "verified" && aiResult.femaleIdentityConfirmed),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeVerificationAttempts(): Flow<List<VerificationAttempt>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/verification_attempts"
        emitAll(
            userDoc(uid).collection("verification_attempts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        VerificationAttempt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.LIST, path)
        )
    }

    fun observeEmergencyContacts(): Flow<List<EmergencyContact>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/emergency_contacts"
        emitAll(
            userDoc(uid).collection("emergency_contacts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        EmergencyContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.LIST, path)
        )
    }

    suspend fun addEmergencyContact(
        name: String,
        phone: String,
        relationship: String,
        autoShareTrips: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emergency_contacts"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanPhone = phone.trim().take(30)
            require(cleanName.isNotEmpty()) { "Ingresa el nombre del contacto." }
            require(cleanPhone.length >= 5) { "Ingresa un teléfono válido." }

            val ref = userDoc(uid).collection("emergency_contacts").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "phone" to cleanPhone,
                    "relationship" to relationship.trim().take(40),
                    "autoShareTrips" to autoShareTrips,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmergencyContact(contactId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emergency_contacts/$contactId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("emergency_contacts").document(contactId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeSavedPlaces(): Flow<List<SavedPlace>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/saved_places"
        emitAll(
            userDoc(uid).collection("saved_places")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedPlace::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.LIST, path)
        )
    }

    suspend fun addSavedPlace(label: String, address: String, category: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_places"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(40)
            val cleanAddress = address.trim().take(160)
            require(cleanLabel.isNotEmpty()) { "Ingresa un nombre para el lugar." }
            require(cleanAddress.isNotEmpty()) { "Ingresa la dirección." }
            val safeCategory = if (category in listOf("home", "work", "favorite")) category else "favorite"

            val ref = userDoc(uid).collection("saved_places").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "label" to cleanLabel,
                    "address" to cleanAddress,
                    "category" to safeCategory,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedPlace(placeId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_places/$placeId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("saved_places").document(placeId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeTrips(): Flow<List<TripRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/trips"
        emitAll(
            userDoc(uid).collection("trips")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TripRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.LIST, path)
        )
    }

    suspend fun createTrip(
        pickup: String,
        destination: String,
        tier: RideTier,
        driver: VerifiedDriverProfile,
        fareAmount: Double,
        distanceKm: Double,
        durationMin: Int,
        paymentMethod: PaymentOption,
        safetyPin: String
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trips"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("trips").document()
            path = ref.path
            val safePin = safetyPin.take(6).padStart(4, '0')
            ref.set(
                mapOf(
                    "userId" to uid,
                    "pickup" to pickup.trim().take(160).ifEmpty { "Ubicación actual" },
                    "destination" to destination.trim().take(160),
                    "rideTier" to tier.code,
                    "driverName" to driver.name.take(80),
                    "vehicleInfo" to driver.vehicle.take(80),
                    "licensePlate" to driver.plate.take(24),
                    "fareAmount" to fareAmount.coerceIn(0.0, 50000.0),
                    "distanceKm" to distanceKm.coerceIn(0.0, 500.0),
                    "durationMin" to durationMin.coerceIn(0, 600),
                    "paymentMethod" to paymentMethod.code,
                    "status" to "accepted",
                    "safetyPin" to safePin,
                    "rating" to 0,
                    "tipAmount" to 0.0,
                    "sosTriggered" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripStatus(tripId: String, status: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trips/$tripId"
        return try {
            val uid = requireUserId()
            require(tripId.isNotBlank())
            require(status in listOf("requested", "accepted", "arriving", "in_progress", "completed", "cancelled"))
            val ref = userDoc(uid).collection("trips").document(tripId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTripSosTriggered(tripId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trips/$tripId"
        return try {
            val uid = requireUserId()
            if (tripId.isBlank()) return Result.success(Unit)
            val ref = userDoc(uid).collection("trips").document(tripId)
            path = ref.path
            ref.update(
                mapOf(
                    "sosTriggered" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rateCompletedTrip(tripId: String, rating: Int, tipAmount: Double): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trips/$tripId"
        return try {
            val uid = requireUserId()
            require(tripId.isNotBlank())
            val ref = userDoc(uid).collection("trips").document(tripId)
            path = ref.path
            ref.update(
                mapOf(
                    "rating" to rating.coerceIn(1, 5),
                    "tipAmount" to tipAmount.coerceIn(0.0, 5000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSosEvents(): Flow<List<SosEvent>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/sos_events"
        emitAll(
            userDoc(uid).collection("sos_events")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SosEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleFirestoreStreamError(uid, OperationType.LIST, path)
        )
    }

    suspend fun recordSosEvent(
        tripId: String,
        triggerType: String,
        locationLabel: String,
        notes: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sos_events"
        return try {
            val uid = requireUserId()
            val safeType = if (triggerType in listOf("emergency_button", "silent_alert", "deviation_check", "share_location")) {
                triggerType
            } else {
                "emergency_button"
            }
            val ref = userDoc(uid).collection("sos_events").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "tripId" to tripId.take(128),
                    "triggerType" to safeType,
                    "locationLabel" to locationLabel.take(200),
                    "notes" to notes.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
