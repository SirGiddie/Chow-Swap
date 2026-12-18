package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BarterOffer
import com.example.data.model.OfferCategory
import com.example.data.model.OfferStatus
import com.example.data.remote.RouteResult
import com.example.ui.NearbyOfferItem
import com.example.ui.NearbyTraderItem
import com.example.ui.UiState
import com.example.util.GeoUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch

@Composable
fun MapExploreScreen(
    currentUserId: String,
    currentLatLng: LatLng?,
    locationGranted: Boolean,
    notificationGranted: Boolean,
    sharingLocation: Boolean,
    radiusKm: Double,
    selectedCategory: OfferCategory?,
    nearbyOffersState: UiState<List<NearbyOfferItem>>,
    nearbyTraders: List<NearbyTraderItem>,
    selectedOffer: NearbyOfferItem?,
    activeRoute: RouteResult?,
    isLoadingRoute: Boolean,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectCategory: (OfferCategory?) -> Unit,
    onSelectOffer: (String?) -> Unit,
    onClearRoute: () -> Unit,
    onLoadDirections: (BarterOffer) -> Unit,
    onOpenChat: (BarterOffer) -> Unit,
    onReserveOffer: (BarterOffer) -> Unit,
    onOpenCreateOffer: () -> Unit,
    onToggleSharingLocation: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultPos = currentLatLng ?: LatLng(37.7749, -122.4194)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultPos, 13.5f)
    }

    var hasCenteredOnce by remember { mutableStateOf(false) }

    LaunchedEffect(currentLatLng) {
        if (currentLatLng != null && !hasCenteredOnce) {
            hasCenteredOnce = true
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(currentLatLng, 13.6f)
            )
        }
    }

    LaunchedEffect(activeRoute) {
        val route = activeRoute ?: return@LaunchedEffect
        if (route.points.size >= 2) {
            val builder = LatLngBounds.builder()
            route.points.forEach { builder.include(it) }
            try {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngBounds(builder.build(), 140)
                )
            } catch (_: Exception) {
                // Ignore if map layout not measured yet
            }
        }
    }

    val offersList = (nearbyOffersState as? UiState.Success)?.data.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier
                .fillMaxSize()
                .testTag("barter_google_map"),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                isMyLocationEnabled = locationGranted
            ),
            uiSettings = MapUiSettings(
                myLocationButtonEnabled = false,
                zoomControlsEnabled = false,
                mapToolbarEnabled = false,
                compassEnabled = true
            ),
            onMapClick = {
                onSelectOffer(null)
            }
        ) {
            val circleCenter = currentLatLng ?: defaultPos
            Circle(
                center = circleCenter,
                radius = radiusKm * 1000.0,
                fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                strokeWidth = 4f
            )

            // Real-time nearby traders sharing their location
            nearbyTraders.forEach { traderItem ->
                val trader = traderItem.presence
                Marker(
                    state = MarkerState(position = LatLng(trader.latitude, trader.longitude)),
                    title = "${trader.displayName} (Live)",
                    snippet = "${GeoUtils.formatDistance(traderItem.distanceKm)} away • Active neighbor",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                )
            }

            // Nearby food & provisions barter offers within radius
            offersList.forEach { item ->
                val offer = item.offer
                val isSelected = selectedOffer?.offer?.id == offer.id
                val hue = when {
                    isSelected -> BitmapDescriptorFactory.HUE_RED
                    offer.ownerId == currentUserId -> BitmapDescriptorFactory.HUE_GREEN
                    else -> BitmapDescriptorFactory.HUE_ORANGE
                }
                Marker(
                    state = MarkerState(position = LatLng(offer.latitude, offer.longitude)),
                    title = offer.title,
                    snippet = "${offer.categoryEnum.shortTag} • ${GeoUtils.formatDistance(item.distanceKm)}",
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    onClick = {
                        onSelectOffer(offer.id)
                        false
                    }
                )
            }

            // Google Maps Directions Polyline
            if (activeRoute != null && activeRoute.points.size >= 2) {
                Polyline(
                    points = activeRoute.points,
                    color = if (activeRoute.isLiveGoogleRoute) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    width = 12f,
                    pattern = if (activeRoute.isLiveGoogleRoute) {
                        null
                    } else {
                        listOf(Dash(24f), Gap(14f))
                    }
                )
            }
        }

        // Top Floating Header: Status, Permissions, and Category Filters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${GeoUtils.formatDistance(radiusKm)} • ${offersList.size} offers",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp,
                    onClick = { onToggleSharingLocation(!sharingLocation) },
                    modifier = Modifier.testTag("toggle_live_sharing_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = if (sharingLocation) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = "Live trader visibility",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (sharingLocation) "${nearbyTraders.size} live" else "Hidden",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (!locationGranted || !notificationGranted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!locationGranted) {
                        FilledTonalButton(
                            onClick = onRequestLocationPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grant_location_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enable GPS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!notificationGranted) {
                        FilledTonalButton(
                            onClick = onRequestNotificationPermission,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grant_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("5 km Alerts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Category Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    )
                )
                OfferCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            onSelectCategory(if (selectedCategory == category) null else category)
                        },
                        label = { Text(category.shortTag) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        )
                    )
                }
            }
        }

        // Map Action FABs (Recenter + Post Offer) positioned cleanly when no offer card covers them
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (selectedOffer != null) 280.dp else 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    val target = currentLatLng ?: defaultPos
                    scope.launch {
                        cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 14f))
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("recenter_map_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Center map on my location"
                )
            }

            if (selectedOffer == null) {
                ExtendedFloatingActionButton(
                    onClick = onOpenCreateOffer,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Post Offer") },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("post_offer_fab")
                )
            }
        }

        // Selected Offer & Directions Sheet Overlay
        AnimatedVisibility(
            visible = selectedOffer != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
                .widthIn(max = 560.dp)
        ) {
            selectedOffer?.let { item ->
                SelectedOfferMapCard(
                    item = item,
                    currentUserId = currentUserId,
                    activeRoute = activeRoute?.takeIf { it.offerId == item.offer.id },
                    isLoadingRoute = isLoadingRoute,
                    onClose = { onSelectOffer(null) },
                    onClearRoute = onClearRoute,
                    onLoadDirections = { onLoadDirections(item.offer) },
                    onOpenTurnByTurn = {
                        val uri = Uri.parse("google.navigation:q=${item.offer.latitude},${item.offer.longitude}&mode=w")
                        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        try {
                            context.startActivity(mapIntent)
                        } catch (_: Exception) {
                            val webUri = Uri.parse(
                                "https://www.google.com/maps/dir/?api=1&destination=${item.offer.latitude},${item.offer.longitude}&travelmode=walking"
                            )
                            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                        }
                    },
                    onOpenChat = { onOpenChat(item.offer) },
                    onReserve = { onReserveOffer(item.offer) }
                )
            }
        }
    }
}

@Composable
private fun SelectedOfferMapCard(
    item: NearbyOfferItem,
    currentUserId: String,
    activeRoute: RouteResult?,
    isLoadingRoute: Boolean,
    onClose: () -> Unit,
    onClearRoute: () -> Unit,
    onLoadDirections: () -> Unit,
    onOpenTurnByTurn: () -> Unit,
    onOpenChat: () -> Unit,
    onReserve: () -> Unit
) {
    val offer = item.offer
    val isOwner = offer.ownerId == currentUserId

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selected_offer_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = offer.categoryEnum.shortTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${GeoUtils.formatDistance(item.distanceKm)} • ${GeoUtils.estimateWalkingMinutes(item.distanceKm)} min",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Posted by ${if (isOwner) "You" else offer.ownerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onClose, modifier = Modifier.testTag("close_offer_card")) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close offer details",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OFFERING",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${offer.offeringItem} (${offer.quantityLabel})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SEEKING",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = offer.seekingItem,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Directions section when active or loading
            if (isLoadingRoute) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Calculating Google Maps route…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (activeRoute != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeRoute.distanceText} • ${activeRoute.durationText}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = onOpenTurnByTurn,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Navigation,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Navigate", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(onClick = onClearRoute) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear route",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (activeRoute.statusNote != null) {
                            Text(
                                text = activeRoute.statusNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeRoute.steps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 110.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(activeRoute.steps) { idx, step ->
                                    Text(
                                        text = "${idx + 1}. ${step.instruction} (${step.distanceText})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onLoadDirections,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("directions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Directions", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (!isOwner) {
                    Button(
                        onClick = onOpenChat,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .testTag("coordinate_swap_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chat & Swap", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if (offer.statusEnum == OfferStatus.OPEN) {
                        FilledTonalButton(
                            onClick = onReserve,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("reserve_offer_button")
                        ) {
                            Text("Claim")
                        }
                    }
                }
            }
        }
    }
}
