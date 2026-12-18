package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BarterExchange
import com.example.data.model.ChatMessage
import com.example.data.model.ExchangeStatus
import com.example.data.model.MessageType
import com.example.ui.UiState
import com.google.android.gms.maps.model.LatLng
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    exchange: BarterExchange?,
    messagesState: UiState<List<ChatMessage>>,
    currentUserId: String,
    currentLatLng: LatLng?,
    onBack: () -> Unit,
    onSendMessage: (text: String, type: MessageType, lat: Double?, lng: Double?) -> Unit,
    onUpdateStatus: (ExchangeStatus, String?) -> Unit,
    onViewOfferDirections: (String) -> Unit
) {
    var draftText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to chats"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = exchange?.counterpartName(currentUserId) ?: "Barter Chat",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = exchange?.offerTitle ?: "Secure coordination",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (exchange != null) {
                        IconButton(
                            onClick = { onViewOfferDirections(exchange.offerId) },
                            modifier = Modifier.testTag("chat_directions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Directions,
                                contentDescription = "Show offer on map"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (exchange == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Loading barter conversation…")
            }
            return@Scaffold
        }

        val isTerminal = exchange.statusEnum == ExchangeStatus.COMPLETED ||
            exchange.statusEnum == ExchangeStatus.DECLINED

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            // Exchange Status & Quick Coordination Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Status: ${exchange.statusEnum.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!isTerminal) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (exchange.statusEnum == ExchangeStatus.ACTIVE) {
                                TextButton(
                                    onClick = {
                                        onUpdateStatus(ExchangeStatus.AGREED, "Agreed in chat")
                                        onSendMessage(
                                            "Swap terms agreed! Ready for handoff.",
                                            MessageType.PROPOSAL,
                                            null,
                                            null
                                        )
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Handshake, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Agree Swap")
                                }
                            }
                            TextButton(
                                onClick = {
                                    onUpdateStatus(ExchangeStatus.COMPLETED, null)
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Complete")
                            }
                        }
                    }
                }
            }

            // Messages List
            when (messagesState) {
                is UiState.Loading -> Box(modifier = Modifier.weight(1f)) { LoadingBox() }
                is UiState.Error -> Box(modifier = Modifier.weight(1f)) { ErrorBox(messagesState.message) }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messagesState.data, key = { it.id }) { msg ->
                            MessageBubble(
                                message = msg,
                                isMine = msg.senderId == currentUserId,
                                onPinClicked = {
                                    onViewOfferDirections(exchange.offerId)
                                }
                            )
                        }
                    }
                }
            }

            // Quick Meetup Pin & Proposal Chips + Input Row
            if (!isTerminal) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            val pin = currentLatLng
                            val pinText = if (pin != null) {
                                String.format(
                                    Locale.US,
                                    "Shared safe meetup spot pin (%.4f, %.4f)",
                                    pin.latitude,
                                    pin.longitude
                                )
                            } else {
                                "Let's meet at the public corner near the offer pin."
                            }
                            onSendMessage(
                                pinText,
                                MessageType.MEETUP_PIN,
                                pin?.latitude,
                                pin?.longitude
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Share Meetup Pin") },
                        modifier = Modifier.testTag("share_meetup_pin_chip")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it.take(1000) },
                        placeholder = { Text("Message to coordinate swap…") },
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    FilledIconButton(
                        onClick = {
                            val clean = draftText.trim()
                            if (clean.isNotEmpty()) {
                                draftText = ""
                                onSendMessage(clean, MessageType.TEXT, null, null)
                            }
                        },
                        enabled = draftText.isNotBlank(),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    onPinClicked: () -> Unit
) {
    val containerColor = when {
        message.messageTypeEnum == MessageType.PROPOSAL -> MaterialTheme.colorScheme.tertiaryContainer
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        message.messageTypeEnum == MessageType.PROPOSAL -> MaterialTheme.colorScheme.onTertiaryContainer
        isMine -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val timeLabel = message.createdAt?.toDate()?.let {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(it)
    } ?: ""

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (message.messageTypeEnum == MessageType.MEETUP_PIN) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Meetup Pin Shared",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (message.messageTypeEnum == MessageType.MEETUP_PIN) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onPinClicked,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Directions, null, tint = contentColor, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open on Map", color = contentColor)
                    }
                }
                if (timeLabel.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
