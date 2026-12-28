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

class DispatchRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val ridesCollection = db.collection("dispatch_rides")

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para usar viajes en tiempo real.")
    }

    private fun <T> Flow<T>.handleDispatchStreamError(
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

    suspend fun createOpenRide(
        passengerName: String,
        pickup: String,
        extraStop: String,
        destination: String,
        driverNote: String,
        tier: RideTier,
        paymentMethod: PaymentOption,
        fareAmount: Double,
        distanceKm: Double,
        durationMin: Int,
        safetyPin: String
    ): Result<String> {
        var path = "dispatch_rides"
        return try {
            val uid = requireUserId()
            val ref = ridesCollection.document()
            path = ref.path
            val safePin = safetyPin.take(6).padStart(4, '0')
            ref.set(
                mapOf(
                    "passengerUid" to uid,
                    "passengerName" to passengerName.trim().ifEmpty { "Pasajera SheRoad" }.take(80),
                    "driverUid" to "",
                    "driverName" to "",
                    "vehicleInfo" to "",
                    "licensePlate" to "",
                    "pickup" to pickup.trim().ifEmpty { "Ubicación actual" }.take(160),
                    "extraStop" to extraStop.trim().take(120),
                    "destination" to destination.trim().take(160),
                    "driverNote" to driverNote.trim().take(140),
                    "rideTier" to tier.code,
                    "paymentMethod" to paymentMethod.code,
                    "fareAmount" to fareAmount.coerceIn(0.0, 50000.0),
                    "distanceKm" to distanceKm.coerceIn(0.0, 500.0),
                    "durationMin" to durationMin.coerceIn(0, 600),
                    "safetyPin" to safePin,
                    "status" to "open",
                    "driverLat" to 0.0,
                    "driverLng" to 0.0,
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

    fun observeOpenRides(): Flow<List<DispatchRide>> = flow {
        val uid = requireUserId()
        emitAll(
            ridesCollection
                .whereEqualTo("status", "open")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        DispatchRide::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.passengerUid != uid }
                }
                .handleDispatchStreamError(uid, OperationType.LIST, "dispatch_rides")
        )
    }

    fun observeRide(rideId: String): Flow<DispatchRide?> = flow {
        val uid = requireUserId()
        val path = "dispatch_rides/$rideId"
        emitAll(
            ridesCollection.document(rideId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        DispatchRide::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleDispatchStreamError(uid, OperationType.GET, path)
        )
    }

    suspend fun claimOpenRide(
        rideId: String,
        driverName: String,
        vehicleInfo: String,
        licensePlate: String
    ): Result<Unit> {
        val path = "dispatch_rides/$rideId"
        return try {
            val uid = requireUserId()
            val ref = ridesCollection.document(rideId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val status = snap.getString("status") ?: ""
                val passengerUid = snap.getString("passengerUid") ?: ""
                if (status != "open") {
                    throw IllegalStateException("Esta solicitud ya fue tomada o cancelada.")
                }
                if (passengerUid == uid) {
                    throw IllegalStateException("No puedes aceptar tu propia solicitud.")
                }
                tx.update(
                    ref,
                    mapOf(
                        "driverUid" to uid,
                        "driverName" to driverName.trim().ifEmpty { "Conductora SheRoad" }.take(80),
                        "vehicleInfo" to vehicleInfo.trim().ifEmpty { "Vehículo verificado" }.take(80),
                        "licensePlate" to licensePlate.trim().ifEmpty { "SHR-LIVE" }.take(24),
                        "status" to "accepted",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDriverRide(
        rideId: String,
        status: String? = null,
        driverLat: Double? = null,
        driverLng: Double? = null,
        sosTriggered: Boolean? = null
    ): Result<Unit> {
        val path = "dispatch_rides/$rideId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (status != null) {
                require(status in listOf("accepted", "arriving", "in_progress", "completed", "cancelled"))
                updates["status"] = status
            }
            if (driverLat != null && driverLng != null) {
                updates["driverLat"] = driverLat.coerceIn(-90.0, 90.0)
                updates["driverLng"] = driverLng.coerceIn(-180.0, 180.0)
            }
            if (sosTriggered != null) {
                updates["sosTriggered"] = sosTriggered
            }
            ridesCollection.document(rideId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun passengerCancelRide(rideId: String): Result<Unit> {
        val path = "dispatch_rides/$rideId"
        return try {
            requireUserId()
            ridesCollection.document(rideId).update(
                mapOf(
                    "status" to "cancelled",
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

    suspend fun passengerStartRide(rideId: String): Result<Unit> {
        val path = "dispatch_rides/$rideId"
        return try {
            requireUserId()
            ridesCollection.document(rideId).update(
                mapOf(
                    "status" to "in_progress",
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

    suspend fun flagRideSos(rideId: String): Result<Unit> {
        val path = "dispatch_rides/$rideId"
        return try {
            requireUserId()
            ridesCollection.document(rideId).update(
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

    fun observeMessages(rideId: String): Flow<List<DispatchMessage>> = flow {
        val uid = requireUserId()
        val path = "dispatch_rides/$rideId/messages"
        emitAll(
            ridesCollection.document(rideId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        DispatchMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleDispatchStreamError(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendMessage(
        rideId: String,
        senderName: String,
        fromDriver: Boolean,
        text: String
    ): Result<Unit> {
        val path = "dispatch_rides/$rideId/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(400)
            require(cleanText.isNotEmpty())
            ridesCollection.document(rideId).collection("messages").document().set(
                mapOf(
                    "senderUid" to uid,
                    "senderName" to senderName.trim().ifEmpty { if (fromDriver) "Conductora" else "Pasajera" }.take(80),
                    "fromDriver" to fromDriver,
                    "text" to cleanText,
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
