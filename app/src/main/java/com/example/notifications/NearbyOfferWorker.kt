package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.repository.BarterRepository
import com.example.location.LocationTracker
import com.example.util.GeoUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

class NearbyOfferWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentUser = Firebase.auth.currentUser ?: return Result.success()
        if (!LocationTracker.hasLocationPermission(applicationContext)) return Result.success()
        if (!NearbyAlertNotifier.hasNotificationPermission(applicationContext)) return Result.success()

        val location = LocationTracker.getLastKnownLocation(applicationContext) ?: return Result.success()
        val repository = BarterRepository(applicationContext)
        val offersResult = repository.fetchOpenOffersOnce()
        val offers = offersResult.getOrNull() ?: return Result.retry()

        offers.forEach { offer ->
            if (offer.ownerId != currentUser.uid && !NearbyAlertNotifier.hasSeenOffer(applicationContext, offer.id)) {
                val distKm = GeoUtils.distanceKm(
                    location.latitude,
                    location.longitude,
                    offer.latitude,
                    offer.longitude
                )
                if (distKm <= GeoUtils.MAX_BARTER_RADIUS_KM) {
                    NearbyAlertNotifier.markOfferSeen(applicationContext, offer.id)
                    NearbyAlertNotifier.notifyNearbyOffer(applicationContext, offer, distKm)
                    repository.recordUserAlert(offer, distKm)
                }
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "pantryswap_nearby_offer_scan"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NearbyOfferWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
