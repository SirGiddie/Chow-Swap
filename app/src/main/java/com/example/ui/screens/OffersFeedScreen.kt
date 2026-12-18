package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BarterOffer
import com.example.data.model.OfferStatus
import com.example.ui.NearbyOfferItem
import com.example.ui.UiState
import com.example.util.GeoUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersFeedScreen(
    currentUserId: String,
    radiusKm: Double,
    nearbyOffersState: UiState<List<NearbyOfferItem>>,
    myOffersState: UiState<List<BarterOffer>>,
    reservedOffersState: UiState<List<BarterOffer>>,
    onViewOfferOnMap: (BarterOffer) -> Unit,
    onChatOffer: (BarterOffer) -> Unit,
    onUpdateOfferStatus: (String, OfferStatus) -> Unit,
    onReleaseOffer: (BarterOffer) -> Unit,
    onOpenCreateOffer: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Nearby", "My Posts", "Claimed")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Barter Board",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Food & provisions within ${GeoUtils.formatDistance(radiusKm)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        modifier = Modifier.testTag("offers_tab_$index")
                    ) {
                        Text(label)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (selectedTab) {
                0 -> NearbyOffersTab(
                    state = nearbyOffersState,
                    currentUserId = currentUserId,
                    onViewOfferOnMap = onViewOfferOnMap,
                    onChatOffer = onChatOffer,
                    onOpenCreateOffer = onOpenCreateOffer
                )
                1 -> MyOffersTab(
                    state = myOffersState,
                    onViewOfferOnMap = onViewOfferOnMap,
                    onUpdateOfferStatus = onUpdateOfferStatus,
                    onOpenCreateOffer = onOpenCreateOffer
                )
                2 -> ReservedOffersTab(
                    state = reservedOffersState,
                    onViewOfferOnMap = onViewOfferOnMap,
                    onChatOffer = onChatOffer,
                    onReleaseOffer = onReleaseOffer
                )
            }
        }

        FloatingActionButton(
            onClick = onOpenCreateOffer,
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("feed_post_offer_fab")
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = "Post Offer")
        }
    }
}

@Composable
private fun NearbyOffersTab(
    state: UiState<List<NearbyOfferItem>>,
    currentUserId: String,
    onViewOfferOnMap: (BarterOffer) -> Unit,
    onChatOffer: (BarterOffer) -> Unit,
    onOpenCreateOffer: () -> Unit
) {
    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(state.message)
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                EmptyOffersState(
                    title = "No open swaps nearby yet",
                    subtitle = "Be the first neighbor to list fresh produce, baked goods, or pantry provisions within 5 km.",
                    onAction = onOpenCreateOffer
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(state.data, key = { it.offer.id }) { item ->
                        OfferCard(
                            offer = item.offer,
                            distanceLabel = GeoUtils.formatDistance(item.distanceKm),
                            isOwner = item.offer.ownerId == currentUserId,
                            onMapClick = { onViewOfferOnMap(item.offer) },
                            onChatClick = if (item.offer.ownerId != currentUserId) {
                                { onChatOffer(item.offer) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyOffersTab(
    state: UiState<List<BarterOffer>>,
    onViewOfferOnMap: (BarterOffer) -> Unit,
    onUpdateOfferStatus: (String, OfferStatus) -> Unit,
    onOpenCreateOffer: () -> Unit
) {
    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(state.message)
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                EmptyOffersState(
                    title = "You haven't posted any offers",
                    subtitle = "Share surplus groceries, garden harvests, or home-baked bread with nearby neighbors.",
                    onAction = onOpenCreateOffer
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(state.data, key = { it.id }) { offer ->
                        OfferCard(
                            offer = offer,
                            distanceLabel = offer.statusEnum.label,
                            isOwner = true,
                            onMapClick = { onViewOfferOnMap(offer) },
                            onChatClick = null,
                            extraAction = {
                                if (offer.statusEnum == OfferStatus.OPEN || offer.statusEnum == OfferStatus.RESERVED) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { onUpdateOfferStatus(offer.id, OfferStatus.COMPLETED) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Complete")
                                        }
                                        OutlinedButton(
                                            onClick = { onUpdateOfferStatus(offer.id, OfferStatus.CANCELLED) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Cancel")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReservedOffersTab(
    state: UiState<List<BarterOffer>>,
    onViewOfferOnMap: (BarterOffer) -> Unit,
    onChatOffer: (BarterOffer) -> Unit,
    onReleaseOffer: (BarterOffer) -> Unit
) {
    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error -> ErrorBox(state.message)
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                EmptyOffersState(
                    title = "No claimed swaps",
                    subtitle = "Tap Claim on any open neighborhood offer to reserve it while you coordinate pickup.",
                    onAction = null
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(state.data, key = { it.id }) { offer ->
                        OfferCard(
                            offer = offer,
                            distanceLabel = offer.statusEnum.label,
                            isOwner = false,
                            onMapClick = { onViewOfferOnMap(offer) },
                            onChatClick = { onChatOffer(offer) },
                            extraAction = if (offer.statusEnum == OfferStatus.RESERVED) {
                                {
                                    OutlinedButton(
                                        onClick = { onReleaseOffer(offer) },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Release Claim")
                                    }
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfferCard(
    offer: BarterOffer,
    distanceLabel: String,
    isOwner: Boolean,
    onMapClick: () -> Unit,
    onChatClick: (() -> Unit)?,
    extraAction: (@Composable () -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offer_card_${offer.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = offer.categoryEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = distanceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Column {
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "By ${if (isOwner) "You" else offer.ownerName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = offer.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OFFERING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${offer.offeringItem} (${offer.quantityLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Default.SwapHoriz, null, tint = MaterialTheme.colorScheme.secondary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SEEKING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            text = offer.seekingItem,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onMapClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Directions, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Map & Route", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (onChatClick != null) {
                    Button(
                        onClick = onChatClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Coordinate", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            extraAction?.invoke()
        }
    }
}

@Composable
private fun EmptyOffersState(
    title: String,
    subtitle: String,
    onAction: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_offers),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(170.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onAction != null) {
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Post Barter Offer")
            }
        }
    }
}

@Composable
internal fun LoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun ErrorBox(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp)
        )
    }
}
