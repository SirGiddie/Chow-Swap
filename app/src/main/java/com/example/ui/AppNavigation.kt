package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.auth.signOutUser
import com.example.data.remote.DirectionsRepository
import com.example.data.repository.BarterRepository
import com.example.ui.screens.AlertsSettingsScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.CreateOfferSheet
import com.example.ui.screens.MapExploreScreen
import com.example.ui.screens.OffersFeedScreen
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable
data object MapRoute

@Serializable
data object OffersRoute

@Serializable
data object ChatsRoute

@Serializable
data object AlertsRoute

@Serializable
data class ChatDetailRoute(val exchangeId: String)

private data class TopLevelNavItem<T : Any>(
    val route: T,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelNavItem(
        route = MapRoute,
        labelRes = R.string.nav_map,
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_map"
    ),
    TopLevelNavItem(
        route = OffersRoute,
        labelRes = R.string.nav_offers,
        selectedIcon = Icons.Filled.Storefront,
        unselectedIcon = Icons.Outlined.Storefront,
        testTag = "nav_offers"
    ),
    TopLevelNavItem(
        route = ChatsRoute,
        labelRes = R.string.nav_chats,
        selectedIcon = Icons.AutoMirrored.Filled.Chat,
        unselectedIcon = Icons.AutoMirrored.Outlined.Chat,
        testTag = "nav_chats"
    ),
    TopLevelNavItem(
        route = AlertsRoute,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_alerts"
    )
)

@Composable
fun PantryMainShell(
    currentUserId: String,
    deepLinkOfferId: String?,
    deepLinkExchangeId: String?,
    onConsumeDeepLinks: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PantryViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PantryViewModel(
                    appContext = app.applicationContext,
                    repository = BarterRepository(db),
                    directionsRepository = DirectionsRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val locationGranted by viewModel.locationPermissionGranted.collectAsStateWithLifecycle()
    val notificationGranted by viewModel.notificationPermissionGranted.collectAsStateWithLifecycle()
    val currentLatLng by viewModel.currentLatLng.collectAsStateWithLifecycle()
    val sharingLocation by viewModel.sharingLocation.collectAsStateWithLifecycle()
    val alertsEnabled by viewModel.alertsEnabled.collectAsStateWithLifecycle()
    val radiusKm by viewModel.radiusKm.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val nearbyOffersState by viewModel.nearbyOffersState.collectAsStateWithLifecycle()
    val myOffersState by viewModel.myOffersState.collectAsStateWithLifecycle()
    val reservedOffersState by viewModel.reservedOffersState.collectAsStateWithLifecycle()
    val nearbyTraders by viewModel.nearbyTradersState.collectAsStateWithLifecycle()
    val selectedOffer by viewModel.selectedOfferItem.collectAsStateWithLifecycle()
    val activeRoute by viewModel.activeRoute.collectAsStateWithLifecycle()
    val isLoadingRoute by viewModel.isLoadingRoute.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val exchangesState by viewModel.exchangesState.collectAsStateWithLifecycle()
    val userAlertsState by viewModel.userAlertsState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val requestLocation: () -> Unit = {
        locationLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    val requestNotification: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshPermissions()
        }
    }

    // Prompt for location permission on first entry into authenticated shell
    var promptedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!promptedOnce && !locationGranted) {
            promptedOnce = true
            requestLocation()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isInChatDetail = currentDestination?.hasRoute<ChatDetailRoute>() == true

    // Handle tapped push notification deep links
    LaunchedEffect(deepLinkOfferId, deepLinkExchangeId) {
        if (deepLinkOfferId != null) {
            viewModel.selectOffer(deepLinkOfferId)
            navController.navigate(MapRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            onConsumeDeepLinks()
        } else if (deepLinkExchangeId != null) {
            navController.navigate(ChatDetailRoute(deepLinkExchangeId)) {
                launchSingleTop = true
            }
            onConsumeDeepLinks()
        }
    }

    var showCreateOfferSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !isInChatDetail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TOP_LEVEL_DESTINATIONS.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isInChatDetail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        TOP_LEVEL_DESTINATIONS.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag("${item.testTag}_rail")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = MapRoute
                    ) {
                        composable<MapRoute> {
                            MapExploreScreen(
                                currentUserId = currentUserId,
                                currentLatLng = currentLatLng,
                                locationGranted = locationGranted,
                                notificationGranted = notificationGranted,
                                sharingLocation = sharingLocation,
                                radiusKm = radiusKm,
                                selectedCategory = selectedCategory,
                                nearbyOffersState = nearbyOffersState,
                                nearbyTraders = nearbyTraders,
                                selectedOffer = selectedOffer,
                                activeRoute = activeRoute,
                                isLoadingRoute = isLoadingRoute,
                                onRequestLocationPermission = requestLocation,
                                onRequestNotificationPermission = requestNotification,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectOffer = viewModel::selectOffer,
                                onClearRoute = viewModel::clearRoute,
                                onLoadDirections = viewModel::loadDirectionsToOffer,
                                onOpenChat = { offer ->
                                    viewModel.openExchangeChat(offer) { exchangeId ->
                                        navController.navigate(ChatDetailRoute(exchangeId))
                                    }
                                },
                                onReserveOffer = viewModel::reserveOffer,
                                onOpenCreateOffer = { showCreateOfferSheet = true },
                                onToggleSharingLocation = viewModel::updateSharingLocation
                            )
                        }

                        composable<OffersRoute> {
                            OffersFeedScreen(
                                currentUserId = currentUserId,
                                radiusKm = radiusKm,
                                nearbyOffersState = nearbyOffersState,
                                myOffersState = myOffersState,
                                reservedOffersState = reservedOffersState,
                                onViewOfferOnMap = { offer ->
                                    viewModel.selectOffer(offer.id)
                                    viewModel.loadDirectionsToOffer(offer)
                                    navController.navigate(MapRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onChatOffer = { offer ->
                                    viewModel.openExchangeChat(offer) { exchangeId ->
                                        navController.navigate(ChatDetailRoute(exchangeId))
                                    }
                                },
                                onUpdateOfferStatus = viewModel::updateOfferStatus,
                                onReleaseOffer = viewModel::releaseOffer,
                                onOpenCreateOffer = { showCreateOfferSheet = true }
                            )
                        }

                        composable<ChatsRoute> {
                            ChatsListScreen(
                                currentUserId = currentUserId,
                                exchangesState = exchangesState,
                                onOpenExchange = { exchangeId ->
                                    navController.navigate(ChatDetailRoute(exchangeId))
                                }
                            )
                        }

                        composable<AlertsRoute> {
                            AlertsSettingsScreen(
                                userName = viewModel.currentUserName,
                                userPhotoUrl = viewModel.currentUserPhoto,
                                locationGranted = locationGranted,
                                notificationGranted = notificationGranted,
                                sharingLocation = sharingLocation,
                                alertsEnabled = alertsEnabled,
                                radiusKm = radiusKm,
                                alertsState = userAlertsState,
                                onRequestLocationPermission = requestLocation,
                                onRequestNotificationPermission = requestNotification,
                                onToggleSharingLocation = viewModel::updateSharingLocation,
                                onUpdateAlertSettings = viewModel::updateAlertSettings,
                                onTestAlertPreview = viewModel::triggerSampleNearbyAlertPreview,
                                onAlertOfferClick = { offerId ->
                                    viewModel.selectOffer(offerId)
                                    navController.navigate(MapRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onSignOut = {
                                    signOutUser(credentialManager = credentialManager, scope = scope)
                                }
                            )
                        }

                        composable<ChatDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<ChatDetailRoute>()
                            val exchanges = (exchangesState as? UiState.Success)?.data.orEmpty()
                            val exchange = exchanges.firstOrNull { it.id == route.exchangeId }
                            val messagesFlow = remember(route.exchangeId) {
                                viewModel.observeMessages(route.exchangeId)
                            }
                            val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                            ChatDetailScreen(
                                exchange = exchange,
                                messagesState = messagesState,
                                currentUserId = currentUserId,
                                currentLatLng = currentLatLng,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { text, type, lat, lng ->
                                    if (exchange != null) {
                                        viewModel.sendChatMessage(exchange, text, type, lat, lng)
                                    }
                                },
                                onUpdateStatus = { newStatus, note ->
                                    viewModel.updateExchangeStatus(route.exchangeId, newStatus, note)
                                },
                                onViewOfferDirections = { offerId ->
                                    viewModel.selectOffer(offerId)
                                    navController.navigate(MapRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateOfferSheet) {
        CreateOfferSheet(
            currentLocation = currentLatLng,
            isSubmitting = isMutating,
            onDismiss = { showCreateOfferSheet = false },
            onSubmit = { title, desc, cat, offering, seeking, qty, lat, lng ->
                viewModel.createOffer(
                    title = title,
                    description = desc,
                    category = cat,
                    offeringItem = offering,
                    seekingItem = seeking,
                    quantityLabel = qty,
                    latitude = lat,
                    longitude = lng
                ) {
                    showCreateOfferSheet = false
                }
            }
        )
    }
}
