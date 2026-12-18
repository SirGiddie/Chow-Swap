package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BarterExchange
import com.example.data.model.BarterOffer
import com.example.data.model.ChatMessage
import com.example.data.model.ExchangeStatus
import com.example.data.model.MessageType
import com.example.data.model.OfferCategory
import com.example.data.model.OfferStatus
import com.example.data.model.UserAlert
import com.example.data.model.UserPresence
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BarterRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        expectedUid: String,
        op: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    fun observeMyPresence(userId: String): Flow<UserPresence?> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user presence read mismatch" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { it.toObject(UserPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, docRef.path)
        )
    }

    fun observeNearbySharingUsers(): Flow<List<UserPresence>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection(path)
                .whereEqualTo("sharingLocation", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeOpenOffers(): Flow<List<BarterOffer>> = flow {
        val uid = requireUserId()
        val path = "offers"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", OfferStatus.OPEN.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BarterOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyOffers(userId: String): Flow<List<BarterOffer>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user offer query mismatch" }
        val path = "offers"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BarterOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeReservedByMeOffers(userId: String): Flow<List<BarterOffer>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user reserved offer query mismatch" }
        val path = "offers"
        emitAll(
            db.collection(path)
                .whereEqualTo("reservedByUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BarterOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeExchanges(userId: String): Flow<List<BarterExchange>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user exchange query mismatch" }
        val path = "exchanges"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BarterExchange::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(exchangeId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user message query mismatch" }
        val cleanExchangeId = sanitizeId(exchangeId)
        val path = "exchanges/$cleanExchangeId/messages"
        emitAll(
            db.collection("exchanges").document(cleanExchangeId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeUserAlerts(userId: String): Flow<List<UserAlert>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user alerts query mismatch" }
        val path = "users/$uid/alerts"
        emitAll(
            db.collection("users").document(uid).collection("alerts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun upsertMyPresence(
        displayName: String,
        photoUrl: String?,
        latitude: Double,
        longitude: Double,
        sharingLocation: Boolean,
        alertRadiusKm: Double,
        alertsEnabled: Boolean
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val safeName = displayName.trim().ifBlank { "Neighbor" }.take(60)
            val safePhoto = photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 500 }
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeRadius = alertRadiusKm.coerceIn(0.5, 5.0)

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "sharingLocation" to sharingLocation,
                    "alertRadiusKm" to safeRadius,
                    "alertsEnabled" to alertsEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "sharingLocation" to sharingLocation,
                    "alertRadiusKm" to safeRadius,
                    "alertsEnabled" to alertsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safePhoto != null) {
                    updatePayload["photoUrl"] = safePhoto
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createOffer(
        ownerName: String,
        ownerPhotoUrl: String?,
        title: String,
        description: String,
        category: OfferCategory,
        offeringItem: String,
        seekingItem: String,
        quantityLabel: String,
        latitude: Double,
        longitude: Double
    ): Result<String> {
        var path = "offers"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            val cleanOffering = offeringItem.trim()
            val cleanSeeking = seekingItem.trim()
            val cleanQty = quantityLabel.trim()
            require(cleanTitle.length in 2..80) { "Title must be 2 to 80 characters." }
            require(cleanDesc.length in 2..400) { "Description must be 2 to 400 characters." }
            require(cleanOffering.length in 1..100) { "Offering item must be 1 to 100 characters." }
            require(cleanSeeking.length in 1..100) { "Seeking item must be 1 to 100 characters." }
            require(cleanQty.length in 1..40) { "Quantity must be 1 to 40 characters." }

            val docRef = db.collection("offers").document()
            path = docRef.path
            val payload = mapOf(
                "ownerId" to uid,
                "ownerName" to ownerName.trim().ifBlank { "Neighbor" }.take(60),
                "ownerPhotoUrl" to ownerPhotoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 500 },
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.name,
                "offeringItem" to cleanOffering,
                "seekingItem" to cleanSeeking,
                "quantityLabel" to cleanQty,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "status" to OfferStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reserveOffer(offerId: String): Result<Unit> {
        val cleanOfferId = sanitizeId(offerId)
        val path = "offers/$cleanOfferId"
        return try {
            val uid = requireUserId()
            db.collection("offers").document(cleanOfferId)
                .update(
                    mapOf(
                        "status" to OfferStatus.RESERVED.name,
                        "reservedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun releaseOfferReservation(offerId: String): Result<Unit> {
        val cleanOfferId = sanitizeId(offerId)
        val path = "offers/$cleanOfferId"
        return try {
            requireUserId()
            db.collection("offers").document(cleanOfferId)
                .update(
                    mapOf(
                        "status" to OfferStatus.OPEN.name,
                        "reservedByUid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOfferStatus(offerId: String, newStatus: OfferStatus): Result<Unit> {
        val cleanOfferId = sanitizeId(offerId)
        val path = "offers/$cleanOfferId"
        return try {
            requireUserId()
            db.collection("offers").document(cleanOfferId)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun getOrCreateExchange(offer: BarterOffer, requesterName: String): Result<String> {
        var path = "exchanges"
        return try {
            val uid = requireUserId()
            require(offer.ownerId != uid) { "Cannot open a barter chat with your own offer." }
            val cleanOfferId = sanitizeId(offer.id)
            val exchangeId = sanitizeId("${cleanOfferId}_$uid")
            val docRef = db.collection("exchanges").document(exchangeId)
            path = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(exchangeId)
            }

            val cleanRequesterName = requesterName.trim().ifBlank { "Neighbor" }.take(60)
            val cleanOwnerName = offer.ownerName.trim().ifBlank { "Neighbor" }.take(60)
            val participants = listOf(offer.ownerId, uid)
            val initialMsg = "Hi $cleanOwnerName! I'd like to swap for \"${offer.title}\"."
                .take(300)

            val exchangePayload = mapOf(
                "offerId" to cleanOfferId,
                "offerTitle" to offer.title.trim().take(80),
                "ownerId" to offer.ownerId,
                "ownerName" to cleanOwnerName,
                "requesterId" to uid,
                "requesterName" to cleanRequesterName,
                "participantUids" to participants,
                "status" to ExchangeStatus.ACTIVE.name,
                "lastMessageText" to initialMsg,
                "lastMessageSenderId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(exchangePayload).await()

            val msgRef = docRef.collection("messages").document()
            val msgPayload = mapOf(
                "exchangeId" to exchangeId,
                "senderId" to uid,
                "senderName" to cleanRequesterName,
                "participantUids" to participants,
                "text" to initialMsg,
                "messageType" to MessageType.TEXT.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            Result.success(exchangeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        exchange: BarterExchange,
        senderName: String,
        text: String,
        messageType: MessageType = MessageType.TEXT,
        meetupLat: Double? = null,
        meetupLng: Double? = null
    ): Result<Unit> {
        val cleanExchangeId = sanitizeId(exchange.id)
        var path = "exchanges/$cleanExchangeId/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.length in 1..1000) { "Message must be 1 to 1000 characters." }
            require(uid in exchange.participantUids) { "Not a participant of this barter exchange." }

            val msgRef = db.collection("exchanges").document(cleanExchangeId)
                .collection("messages").document()
            path = msgRef.path

            val msgPayload = mapOf(
                "exchangeId" to cleanExchangeId,
                "senderId" to uid,
                "senderName" to senderName.trim().ifBlank { "Neighbor" }.take(60),
                "participantUids" to exchange.participantUids,
                "text" to cleanText,
                "messageType" to messageType.name,
                "meetupLat" to meetupLat?.coerceIn(-90.0, 90.0),
                "meetupLng" to meetupLng?.coerceIn(-180.0, 180.0),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            msgRef.set(msgPayload).await()

            val exchangeUpdate = mapOf(
                "lastMessageText" to cleanText.take(300),
                "lastMessageSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("exchanges").document(cleanExchangeId).update(exchangeUpdate).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExchangeStatus(
        exchangeId: String,
        newStatus: ExchangeStatus,
        proposedMeetupNote: String? = null
    ): Result<Unit> {
        val cleanExchangeId = sanitizeId(exchangeId)
        val path = "exchanges/$cleanExchangeId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            proposedMeetupNote?.trim()?.takeIf { it.isNotBlank() }?.let {
                payload["proposedMeetupNote"] = it.take(140)
            }
            db.collection("exchanges").document(cleanExchangeId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordUserAlert(offer: BarterOffer, distanceKm: Double): Result<Unit> {
        var path = "users/unknown/alerts"
        return try {
            val uid = requireUserId()
            val alertId = sanitizeId("alert_${offer.id}")
            val docRef = db.collection("users").document(uid)
                .collection("alerts").document(alertId)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "offerId" to sanitizeId(offer.id),
                    "offerTitle" to offer.title.trim().take(80),
                    "ownerName" to offer.ownerName.trim().take(60),
                    "distanceKm" to distanceKm.coerceIn(0.0, 5.0),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchOpenOffersOnce(): Result<List<BarterOffer>> {
        val path = "offers"
        return try {
            requireUserId()
            val snapshot = db.collection(path)
                .whereEqualTo("status", OfferStatus.OPEN.name)
                .get()
                .await()
            val offers = snapshot.toObjects(
                BarterOffer::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(offers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }
}
