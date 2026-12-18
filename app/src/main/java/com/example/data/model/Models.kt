package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OfferCategory(val label: String, val shortTag: String) {
    PRODUCE("Fresh Produce", "Produce"),
    BAKERY("Bakery & Bread", "Bakery"),
    PANTRY("Pantry Staples", "Pantry"),
    DAIRY_EGGS("Dairy & Eggs", "Dairy/Eggs"),
    BEVERAGES("Drinks & Preserves", "Preserves"),
    PREPARED("Home Cooked", "Prepared");

    companion object {
        fun fromRaw(raw: String?): OfferCategory =
            entries.firstOrNull { it.name == raw } ?: PANTRY
    }
}

enum class OfferStatus(val label: String) {
    OPEN("Open"),
    RESERVED("Reserved"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OfferStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class ExchangeStatus(val label: String) {
    ACTIVE("Coordinating"),
    AGREED("Swap Agreed"),
    COMPLETED("Completed"),
    DECLINED("Declined");

    companion object {
        fun fromRaw(raw: String?): ExchangeStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class MessageType {
    TEXT,
    MEETUP_PIN,
    PROPOSAL;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class UserPresence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val sharingLocation: Boolean = true,
    val alertRadiusKm: Double = 5.0,
    val alertsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAlert(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val offerTitle: String = "",
    val ownerName: String = "",
    val distanceKm: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BarterOffer(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerPhotoUrl: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = OfferCategory.PRODUCE.name,
    val offeringItem: String = "",
    val seekingItem: String = "",
    val quantityLabel: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val status: String = OfferStatus.OPEN.name,
    val reservedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: OfferCategory
        get() = OfferCategory.fromRaw(category)

    val statusEnum: OfferStatus
        get() = OfferStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class BarterExchange(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val offerTitle: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = ExchangeStatus.ACTIVE.name,
    val proposedMeetupNote: String? = null,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ExchangeStatus
        get() = ExchangeStatus.fromRaw(status)

    fun counterpartName(currentUserId: String): String =
        if (currentUserId == ownerId) requesterName else ownerName
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val exchangeId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = MessageType.TEXT.name,
    val meetupLat: Double? = null,
    val meetupLng: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val messageTypeEnum: MessageType
        get() = MessageType.fromRaw(messageType)
}
