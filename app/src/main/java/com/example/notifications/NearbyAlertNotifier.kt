package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.BarterExchange
import com.example.data.model.BarterOffer
import com.example.util.GeoUtils

object NearbyAlertNotifier {
    const val CHANNEL_NEARBY_OFFERS = "nearby_offers_channel"
    const val CHANNEL_EXCHANGE_CHAT = "exchange_chat_channel"
    const val EXTRA_OFFER_ID = "extra_offer_id"
    const val EXTRA_EXCHANGE_ID = "extra_exchange_id"

    private const val PREFS_NAME = "pantryswap_alert_prefs"
    private const val KEY_SEEN_OFFERS = "seen_offer_ids"
    private const val KEY_SEEN_CHAT_PREFIX = "seen_chat_"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val offersChannel = NotificationChannel(
                CHANNEL_NEARBY_OFFERS,
                "Nearby Barter Alerts (5 km)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a new food or provisions barter offer is posted within 5 km of you."
                enableVibration(true)
            }
            val chatChannel = NotificationChannel(
                CHANNEL_EXCHANGE_CHAT,
                "Barter Chat Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time messages from neighbors coordinating a swap."
            }
            manager.createNotificationChannel(offersChannel)
            manager.createNotificationChannel(chatChannel)
        }
    }

    fun hasSeenOffer(context: Context, offerId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN_OFFERS, emptySet()) ?: emptySet()
        return offerId in seen
    }

    fun markOfferSeen(context: Context, offerId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_SEEN_OFFERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add(offerId)
        val trimmed = if (existing.size > 300) existing.drop(existing.size - 300).toSet() else existing
        prefs.edit().putStringSet(KEY_SEEN_OFFERS, trimmed).apply()
    }

    fun shouldNotifyChatUpdate(context: Context, exchange: BarterExchange, currentUserId: String): Boolean {
        if (exchange.lastMessageSenderId.isBlank() || exchange.lastMessageSenderId == currentUserId) {
            return false
        }
        val stamp = exchange.updatedAt?.seconds ?: return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getLong("$KEY_SEEN_CHAT_PREFIX${exchange.id}", 0L)
        if (stamp > lastSeen) {
            prefs.edit().putLong("$KEY_SEEN_CHAT_PREFIX${exchange.id}", stamp).apply()
            return true
        }
        return false
    }

    fun notifyNearbyOffer(context: Context, offer: BarterOffer, distanceKm: Double) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OFFER_ID, offer.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            offer.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val distLabel = GeoUtils.formatDistance(distanceKm)
        val title = "New Barter $distLabel away: ${offer.title}"
        val body = "Offering ${offer.offeringItem} (${offer.quantityLabel}) • Seeking ${offer.seekingItem}"

        val notification = NotificationCompat.Builder(context, CHANNEL_NEARBY_OFFERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(offer.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun notifyChatMessage(context: Context, exchange: BarterExchange, currentUserId: String) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EXCHANGE_ID, exchange.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            exchange.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sender = exchange.counterpartName(currentUserId)
        val notification = NotificationCompat.Builder(context, CHANNEL_EXCHANGE_CHAT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$sender • ${exchange.offerTitle}")
            .setContentText(exchange.lastMessageText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(("chat_${exchange.id}").hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }
}
