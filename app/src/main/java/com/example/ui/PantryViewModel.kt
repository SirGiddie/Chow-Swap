package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BarterExchange
import com.example.data.model.BarterOffer
import com.example.data.model.ChatMessage
import com.example.data.model.ExchangeStatus
import com.example.data.model.MessageType
import com.example.data.model.OfferCategory
import com.example.data.model.OfferStatus
import com.example.data.model.UserAlert
import com.example.data.model.UserPresence
import com.example.data.remote.DirectionsRepository
import com.example.data.remote.RouteResult
import com.example.data.repository.BarterRepository
import com.example.location.LocationTracker
import com.example.notifications.NearbyAlertNotifier
import com.example.notifications.NearbyOfferWorker
import com.example.util.GeoUtils
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class NearbyOfferItem(
    val offer: BarterOffer,
    val distanceKm: Double
)

data class NearbyTraderItem(
    val presence: UserPresence,
    val distanceKm: Double
)

class PantryViewModel(
    private val appContext: Context,
    private val repository: BarterRepository,
    private val directionsRepository: DirectionsRepository,
    val currentUserId: String
) : ViewModel() {

    private val currentUser = Firebase.auth.currentUser
    val currentUserName: String = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Neighbor"
    val currentUserPhoto: String? = currentUser?.photoUrl?.toString()

    private val _locationPermissionGranted = MutableStateFlow(LocationTracker.hasLocationPermission(appContext))
    val locationPermissionGranted: StateFlow<Boolean> = _locationPermissionGranted.asStateFlow()

    private val _notificationPermissionGranted = MutableStateFlow(NearbyAlertNotifier.hasNotificationPermission(appContext))
    val notificationPermissionGranted: StateFlow<Boolean> = _notificationPermissionGranted.asStateFlow()

    private val _currentLatLng = MutableStateFlow<LatLng?>(null)
    val currentLatLng: StateFlow<LatLng?> = _currentLatLng.asStateFlow()

    private val _selectedCategory = MutableStateFlow<OfferCategory?>(null)
    val selectedCategory: StateFlow<OfferCategory?> = _selectedCategory.asStateFlow()

    private val _radiusKm = MutableStateFlow(GeoUtils.MAX_BARTER_RADIUS_KM)
    val radiusKm: StateFlow<Double> = _radiusKm.asStateFlow()

    private val _sharingLocation = MutableStateFlow(true)
    val sharingLocation: StateFlow<Boolean> = _sharingLocation.asStateFlow()

    private val _alertsEnabled = MutableStateFlow(true)
    val alertsEnabled: StateFlow<Boolean> = _alertsEnabled.asStateFlow()

    private val _selectedOfferId = MutableStateFlow<String?>(null)
    val selectedOfferId: StateFlow<String?> = _selectedOfferId.asStateFlow()

    private val _activeRoute = MutableStateFlow<RouteResult?>(null)
    val activeRoute: StateFlow<RouteResult?> = _activeRoute.asStateFlow()

    private val _isLoadingRoute = MutableStateFlow(false)
    val isLoadingRoute: StateFlow<Boolean> = _isLoadingRoute.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var lastSyncedLocation: LatLng? = null
    private var lastSyncedTimeMs: Long = 0L
    private var offerBaselineInitialized = false
    private var chatBaselineInitialized = false

    val myPresenceState: StateFlow<UserPresence?> = repository.observeMyPresence(currentUserId)
        .catch { error ->
            if (isPureCancellation(error)) throw error
            Log.w(TAG, "Failed observing own presence", unwrapFirestore(error))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val openOffersRaw: StateFlow<UiState<List<BarterOffer>>> = repository.observeOpenOffers()
        .map<List<BarterOffer>, UiState<List<BarterOffer>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestore(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing open offers", root)
            emit(UiState.Error(root.message ?: "Unable to load nearby offers"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val nearbyOffersState: StateFlow<UiState<List<NearbyOfferItem>>> = combine(
        openOffersRaw,
        _currentLatLng,
        _radiusKm,
        _selectedCategory
    ) { state, userPos, radius, category ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val filtered = state.data
                    .filter { category == null || it.categoryEnum == category }
                    .mapNotNull { offer ->
                        val distKm = if (userPos != null) {
                            GeoUtils.distanceKm(
                                userPos.latitude,
                                userPos.longitude,
                                offer.latitude,
                                offer.longitude
                            )
                        } else {
                            0.0
                        }
                        if (userPos == null || distKm <= radius) {
                            NearbyOfferItem(offer = offer, distanceKm = distKm)
                        } else {
                            null
                        }
                    }
                    .sortedBy { it.distanceKm }
                UiState.Success(filtered)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val selectedOfferItem: StateFlow<NearbyOfferItem?> = combine(
        _selectedOfferId,
        openOffersRaw,
        _currentLatLng
    ) { selectedId, offersState, userPos ->
        if (selectedId == null || offersState !is UiState.Success) return@combine null
        val offer = offersState.data.firstOrNull { it.id == selectedId } ?: return@combine null
        val distKm = if (userPos != null) {
            GeoUtils.distanceKm(userPos.latitude, userPos.longitude, offer.latitude, offer.longitude)
        } else 0.0
        NearbyOfferItem(offer, distKm)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val myOffersState: StateFlow<UiState<List<BarterOffer>>> = repository.observeMyOffers(currentUserId)
        .map<List<BarterOffer>, UiState<List<BarterOffer>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestore(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load your offers"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val reservedOffersState: StateFlow<UiState<List<BarterOffer>>> = repository.observeReservedByMeOffers(currentUserId)
        .map<List<BarterOffer>, UiState<List<BarterOffer>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestore(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load reserved offers"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val nearbyTradersState: StateFlow<List<NearbyTraderItem>> = combine(
        repository.observeNearbySharingUsers().catch { error ->
            if (isPureCancellation(error)) throw error
            emit(emptyList())
        },
        _currentLatLng,
        _radiusKm
    ) { users, userPos, radius ->
        users
            .filter { it.userId != currentUserId && it.sharingLocation }
            .mapNotNull { trader ->
                val distKm = if (userPos != null) {
                    GeoUtils.distanceKm(
                        userPos.latitude,
                        userPos.longitude,
                        trader.latitude,
                        trader.longitude
                    )
                } else 0.0
                if (userPos == null || distKm <= radius) {
                    NearbyTraderItem(trader, distKm)
                } else null
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val exchangesState: StateFlow<UiState<List<BarterExchange>>> = repository.observeExchanges(currentUserId)
        .map<List<BarterExchange>, UiState<List<BarterExchange>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestore(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load barter chats"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val userAlertsState: StateFlow<UiState<List<UserAlert>>> = repository.observeUserAlerts(currentUserId)
        .map<List<UserAlert>, UiState<List<UserAlert>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestore(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load alert history"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        NearbyAlertNotifier.ensureChannels(appContext)
        startLocationCollection()
        observePresencePreferences()
        monitorNearbyOffersForPushAlerts()
        monitorChatUpdatesForPushAlerts()
    }

    fun refreshPermissions() {
        val locGranted = LocationTracker.hasLocationPermission(appContext)
        val notifGranted = NearbyAlertNotifier.hasNotificationPermission(appContext)
        _locationPermissionGranted.value = locGranted
        _notificationPermissionGranted.value = notifGranted
        if (locGranted && notifGranted) {
            NearbyOfferWorker.schedule(appContext)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startLocationCollection() {
        viewModelScope.launch {
            _locationPermissionGranted
                .flatMapLatest { granted ->
                    if (granted) LocationTracker.locationUpdatesFlow(appContext)
                    else flowOf()
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Location updates interrupted", error)
                }
                .collect { location ->
                    val latLng = LatLng(location.latitude, location.longitude)
                    _currentLatLng.value = latLng
                    syncPresenceIfNeeded(latLng)
                }
        }
    }

    private fun observePresencePreferences() {
        viewModelScope.launch {
            myPresenceState.collect { presence ->
                if (presence != null) {
                    _sharingLocation.value = presence.sharingLocation
                    _alertsEnabled.value = presence.alertsEnabled
                    _radiusKm.value = presence.alertRadiusKm.coerceIn(0.5, GeoUtils.MAX_BARTER_RADIUS_KM)
                }
            }
        }
    }

    private fun monitorNearbyOffersForPushAlerts() {
        viewModelScope.launch {
            combine(openOffersRaw, _currentLatLng, _alertsEnabled, _radiusKm) { state, pos, enabled, radius ->
                Quad(state, pos, enabled, radius)
            }.collect { (state, pos, enabled, radius) ->
                if (state !is UiState.Success || pos == null) return@collect
                val offers = state.data
                val nowSeconds = System.currentTimeMillis() / 1000L

                if (!offerBaselineInitialized) {
                    // On first load, mark offers older than 5 minutes as seen so only fresh/new offers notify
                    offers.forEach { offer ->
                        val ageSeconds = nowSeconds - (offer.createdAt?.seconds ?: 0L)
                        if (ageSeconds > 300L || offer.ownerId == currentUserId) {
                            NearbyAlertNotifier.markOfferSeen(appContext, offer.id)
                        }
                    }
                    offerBaselineInitialized = true
                }

                if (!enabled) return@collect

                offers.forEach { offer ->
                    if (offer.ownerId != currentUserId && !NearbyAlertNotifier.hasSeenOffer(appContext, offer.id)) {
                        val distKm = GeoUtils.distanceKm(pos.latitude, pos.longitude, offer.latitude, offer.longitude)
                        if (distKm <= radius) {
                            NearbyAlertNotifier.markOfferSeen(appContext, offer.id)
                            NearbyAlertNotifier.notifyNearbyOffer(appContext, offer, distKm)
                            repository.recordUserAlert(offer, distKm)
                        }
                    }
                }
            }
        }
    }

    private fun monitorChatUpdatesForPushAlerts() {
        viewModelScope.launch {
            exchangesState.collect { state ->
                if (state !is UiState.Success) return@collect
                if (!chatBaselineInitialized) {
                    // Seed current timestamps without spamming old threads on cold start
                    state.data.forEach { exchange ->
                        NearbyAlertNotifier.shouldNotifyChatUpdate(appContext, exchange, currentUserId)
                    }
                    chatBaselineInitialized = true
                    return@collect
                }
                if (!_alertsEnabled.value) return@collect
                state.data.forEach { exchange ->
                    if (NearbyAlertNotifier.shouldNotifyChatUpdate(appContext, exchange, currentUserId)) {
                        NearbyAlertNotifier.notifyChatMessage(appContext, exchange, currentUserId)
                    }
                }
            }
        }
    }

    private fun syncPresenceIfNeeded(latLng: LatLng, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val prev = lastSyncedLocation
        val movedKm = if (prev != null) {
            GeoUtils.distanceKm(prev.latitude, prev.longitude, latLng.latitude, latLng.longitude)
        } else 999.0

        if (!force && movedKm < 0.025 && (now - lastSyncedTimeMs) < 15_000L) return

        lastSyncedLocation = latLng
        lastSyncedTimeMs = now
        viewModelScope.launch {
            repository.upsertMyPresence(
                displayName = currentUserName,
                photoUrl = currentUserPhoto,
                latitude = latLng.latitude,
                longitude = latLng.longitude,
                sharingLocation = _sharingLocation.value,
                alertRadiusKm = _radiusKm.value,
                alertsEnabled = _alertsEnabled.value
            )
        }
    }

    fun updateSharingLocation(enabled: Boolean) {
        _sharingLocation.value = enabled
        val pos = _currentLatLng.value ?: LatLng(37.7749, -122.4194)
        viewModelScope.launch {
            repository.upsertMyPresence(
                displayName = currentUserName,
                photoUrl = currentUserPhoto,
                latitude = pos.latitude,
                longitude = pos.longitude,
                sharingLocation = enabled,
                alertRadiusKm = _radiusKm.value,
                alertsEnabled = _alertsEnabled.value
            )
            _snackbarMessages.tryEmit(
                if (enabled) "Live location visible to neighbors" else "Live location hidden"
            )
        }
    }

    fun updateAlertSettings(enabled: Boolean, radiusKm: Double) {
        val clamped = radiusKm.coerceIn(0.5, GeoUtils.MAX_BARTER_RADIUS_KM)
        _alertsEnabled.value = enabled
        _radiusKm.value = clamped
        val pos = _currentLatLng.value ?: LatLng(37.7749, -122.4194)
        if (enabled && _notificationPermissionGranted.value && _locationPermissionGranted.value) {
            NearbyOfferWorker.schedule(appContext)
        } else if (!enabled) {
            NearbyOfferWorker.cancel(appContext)
        }
        viewModelScope.launch {
            repository.upsertMyPresence(
                displayName = currentUserName,
                photoUrl = currentUserPhoto,
                latitude = pos.latitude,
                longitude = pos.longitude,
                sharingLocation = _sharingLocation.value,
                alertRadiusKm = clamped,
                alertsEnabled = enabled
            )
        }
    }

    fun selectCategory(category: OfferCategory?) {
        _selectedCategory.value = category
    }

    fun selectOffer(offerId: String?) {
        _selectedOfferId.value = offerId
        if (offerId == null) {
            _activeRoute.value = null
        }
    }

    fun clearRoute() {
        _activeRoute.value = null
    }

    fun loadDirectionsToOffer(offer: BarterOffer) {
        val origin = _currentLatLng.value
        if (origin == null) {
            _snackbarMessages.tryEmit("Enable location permission to compute directions from your position.")
            return
        }
        viewModelScope.launch {
            _isLoadingRoute.value = true
            val route = directionsRepository.getRoute(
                offerId = offer.id,
                offerTitle = offer.title,
                origin = origin,
                destination = LatLng(offer.latitude, offer.longitude)
            )
            _activeRoute.value = route
            _isLoadingRoute.value = false
        }
    }

    fun createOffer(
        title: String,
        description: String,
        category: OfferCategory,
        offeringItem: String,
        seekingItem: String,
        quantityLabel: String,
        latitude: Double,
        longitude: Double,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.createOffer(
                ownerName = currentUserName,
                ownerPhotoUrl = currentUserPhoto,
                title = title,
                description = description,
                category = category,
                offeringItem = offeringItem,
                seekingItem = seekingItem,
                quantityLabel = quantityLabel,
                latitude = latitude,
                longitude = longitude
            )
            _isMutating.value = false
            result.onSuccess { id ->
                NearbyAlertNotifier.markOfferSeen(appContext, id)
                _selectedOfferId.value = id
                _snackbarMessages.tryEmit("Barter offer posted to the 5 km neighborhood map!")
                onCreated(id)
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Failed to post offer")
            }
        }
    }

    fun reserveOffer(offer: BarterOffer) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.reserveOffer(offer.id)
            _isMutating.value = false
            res.onSuccess {
                _snackbarMessages.tryEmit("Offer reserved! Message ${offer.ownerName} to set a meetup.")
            }.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Could not reserve offer")
            }
        }
    }

    fun releaseOffer(offer: BarterOffer) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.releaseOfferReservation(offer.id)
            _isMutating.value = false
            res.onSuccess {
                _snackbarMessages.tryEmit("Reservation released.")
            }.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Could not release reservation")
            }
        }
    }

    fun updateOfferStatus(offerId: String, status: OfferStatus) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.updateOfferStatus(offerId, status)
            _isMutating.value = false
            res.onSuccess {
                _snackbarMessages.tryEmit("Offer marked ${status.label.lowercase()}.")
                if (status != OfferStatus.OPEN && _selectedOfferId.value == offerId) {
                    _selectedOfferId.value = null
                    _activeRoute.value = null
                }
            }.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Failed to update offer")
            }
        }
    }

    fun openExchangeChat(offer: BarterOffer, onReady: (String) -> Unit) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.getOrCreateExchange(offer, currentUserName)
            _isMutating.value = false
            res.onSuccess { exchangeId ->
                onReady(exchangeId)
            }.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Unable to open barter chat")
            }
        }
    }

    fun observeMessages(exchangeId: String): Flow<UiState<List<ChatMessage>>> {
        return repository.observeMessages(exchangeId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestore(error)
                if (fsError == null && error is CancellationException) throw error
                emit(UiState.Error((fsError ?: error).message ?: "Failed to load chat messages"))
            }
    }

    fun sendChatMessage(
        exchange: BarterExchange,
        text: String,
        messageType: MessageType = MessageType.TEXT,
        meetupLat: Double? = null,
        meetupLng: Double? = null
    ) {
        viewModelScope.launch {
            val res = repository.sendMessage(
                exchange = exchange,
                senderName = currentUserName,
                text = text,
                messageType = messageType,
                meetupLat = meetupLat,
                meetupLng = meetupLng
            )
            res.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Message failed to send")
            }
        }
    }

    fun updateExchangeStatus(
        exchangeId: String,
        newStatus: ExchangeStatus,
        meetupNote: String? = null
    ) {
        viewModelScope.launch {
            val res = repository.updateExchangeStatus(exchangeId, newStatus, meetupNote)
            res.onSuccess {
                _snackbarMessages.tryEmit("Exchange updated to ${newStatus.label}")
            }.onFailure {
                _snackbarMessages.tryEmit(it.message ?: "Failed to update exchange status")
            }
        }
    }

    fun triggerSampleNearbyAlertPreview() {
        val sampleOffer = BarterOffer(
            id = "preview_alert_${System.currentTimeMillis()}",
            ownerId = "neighbor_preview",
            ownerName = "Maya R.",
            title = "Warm Rosemary Focaccia & Heirloom Tomatoes",
            offeringItem = "2 fresh focaccia loaves",
            seekingItem = "Honey, lemons, or eggs",
            quantityLabel = "2 loaves"
        )
        NearbyAlertNotifier.notifyNearbyOffer(appContext, sampleOffer, 0.6)
        _snackbarMessages.tryEmit("Sent 5 km proximity notification preview.")
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun isPureCancellation(error: Throwable): Boolean =
        unwrapFirestore(error) == null && error is CancellationException

    private companion object {
        const val TAG = "PantryVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
