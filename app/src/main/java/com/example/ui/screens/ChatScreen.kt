package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatCardType
import com.example.data.model.ChatCategory
import com.example.data.model.ChatMessage
import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.Family
import com.example.data.model.QueueStatus
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.data.model.SharedAccount
import com.example.data.model.TwoFactorStatus
import com.example.domain.SchedulingEngine
import com.example.domain.WishlistEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PixQrDialog
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.RichChatText
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_REACTIONS = listOf("🔥", "👍", "😂", "🎮")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickChatBottomSheet(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onMarkChatRead: () -> Unit,
    onReplyTwoFactor: (reqId: String, code: String) -> Unit,
    onSetEventRsvp: (ScheduledEvent, RsvpStatus) -> Unit,
    onToggleCrowdfundPaid: (CrowdfundGoal, String) -> Unit,
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit,
    onAcceptQueueOffer: (SharedAccount) -> Unit,
    onCancelQueueEntry: (String) -> Unit,
    onOpenDiscordSettings: () -> Unit,
    onExpandToFullChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val family = state.activeFamily
    val ext = LocalSquadColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Quick Chat Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Chat Rápido",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = family?.name ?: "Sem família",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onDismiss()
                            onExpandToFullChat()
                        },
                        modifier = Modifier.size(40.dp).testTag("quick_chat_expand_btn")
                    ) {
                        Icon(Icons.Rounded.OpenInFull, contentDescription = "Expandir chat", modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp).testTag("quick_chat_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar chat rápido", modifier = Modifier.size(20.dp))
                    }
                }
            }
            HorizontalDivider(color = ext.cardBorder)

            ChatScreen(
                state = state,
                onCreateFamily = onCreateFamily,
                onSendMessage = onSendMessage,
                onToggleReaction = onToggleReaction,
                onMarkChatRead = onMarkChatRead,
                onReplyTwoFactor = onReplyTwoFactor,
                onSetEventRsvp = onSetEventRsvp,
                onToggleCrowdfundPaid = onToggleCrowdfundPaid,
                onCompleteCrowdfund = onCompleteCrowdfund,
                onAcceptQueueOffer = onAcceptQueueOffer,
                onCancelQueueEntry = onCancelQueueEntry,
                onOpenDiscordSettings = onOpenDiscordSettings,
                compactMode = true
            )
        }
    }
}

@Composable
fun ChatScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onMarkChatRead: () -> Unit,
    onReplyTwoFactor: (reqId: String, code: String) -> Unit,
    onSetEventRsvp: (ScheduledEvent, RsvpStatus) -> Unit,
    onToggleCrowdfundPaid: (CrowdfundGoal, String) -> Unit,
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit,
    onAcceptQueueOffer: (SharedAccount) -> Unit,
    onCancelQueueEntry: (String) -> Unit,
    onOpenDiscordSettings: () -> Unit = {},
    compactMode: Boolean = false
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    var selectedCategory by remember { mutableStateOf<ChatCategory?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var pixGoalTarget by remember { mutableStateOf<Pair<CrowdfundGoal, Int>?>(null) }

    LaunchedEffect(activeFamily?.id, state.live.chatMessages.size) {
        if (activeFamily != null) onMarkChatRead()
    }

    if (activeFamily == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.AutoMirrored.Rounded.Chat,
                title = "Chat do Squad indisponível",
                subtitle = "Crie ou entre em uma família para conversar com ||spoilers||, @menções e cards vivos de 2FA, eventos e vaquinhas.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily,
                testTag = "empty_chat_no_family_cta"
            )
        }
        return
    }

    val discordEnabled = activeFamily.parsedDiscordConfig().enabled
    val filteredMessages = remember(state.live.chatMessages, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.live.chatMessages
            .filter { selectedCategory == null || it.parsedCategory() == selectedCategory }
            .filter { q.isEmpty() || it.text.lowercase().contains(q) }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Top filter row + Search toggle + Discord status button (Screenshot 9)
        if (!compactMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Todos") },
                        modifier = Modifier.testTag("chat_filter_all")
                    )
                    listOf(
                        ChatCategory.MESSAGE,
                        ChatCategory.SESSION,
                        ChatCategory.EVENT,
                        ChatCategory.CROWDFUND,
                        ChatCategory.TWO_FACTOR
                    ).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("chat_filter_${cat.name.lowercase()}")
                        )
                    }
                }

                IconButton(
                    onClick = {
                        showSearch = !showSearch
                        if (!showSearch) searchQuery = ""
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Buscar no chat",
                        modifier = Modifier.size(19.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenDiscordSettings)
                        .testTag("chat_discord_status_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (discordEnabled) ext.statusAvailable else Color(0xFFF2C94C))
                        )
                        Text(
                            text = "Discord",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (showSearch) {
                SquadSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Buscar mensagens...",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        // Messages + Live Cards feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            reverseLayout = true,
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filteredMessages.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        title = "Silêncio no canal",
                        subtitle = "Mande a primeira mensagem! Dica: use ||texto|| para ocultar spoilers ou @handle para mencionar.",
                        actionLabel = "Mandar um Salve",
                        onAction = { onSendMessage("Salve squad! Bora jogar? 🎮") },
                        testTag = "empty_chat_salve_cta"
                    )
                }
            } else {
                items(filteredMessages, key = { it.id }) { msg ->
                    ChatMessageItem(
                        message = msg,
                        state = state,
                        family = activeFamily,
                        onToggleReaction = { emoji -> onToggleReaction(msg, emoji) },
                        onReplyTwoFactor = onReplyTwoFactor,
                        onSetEventRsvp = onSetEventRsvp,
                        onOpenCrowdfundPix = { goal, share -> pixGoalTarget = goal to share },
                        onCompleteCrowdfund = onCompleteCrowdfund,
                        onAcceptQueueOffer = onAcceptQueueOffer,
                        onCancelQueueEntry = onCancelQueueEntry
                    )
                }
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(1000) },
                    placeholder = { Text("Mensagem para a Família...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val trimmed = draft.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed)
                                draft = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_composer_input")
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = draft.isNotBlank()) {
                            val trimmed = draft.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed)
                                draft = ""
                            }
                        }
                        .testTag("chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Enviar mensagem",
                            tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    pixGoalTarget?.let { (goal, shareCents) ->
        val buyer = activeFamily.memberSnapshot(goal.buyerId)
        PixQrDialog(
            recipientName = buyer.name,
            pixKey = buyer.pixKey,
            pixCity = buyer.pixCity,
            amountCents = shareCents,
            description = "Vaquinha ${goal.gameTitle}",
            onConfirmPaid = { onToggleCrowdfundPaid(goal, state.currentUserId) },
            onDismiss = { pixGoalTarget = null }
        )
    }
}

@Composable
private fun ChatMessageItem(
    message: ChatMessage,
    state: SquadVaultUiState,
    family: Family,
    onToggleReaction: (String) -> Unit,
    onReplyTwoFactor: (reqId: String, code: String) -> Unit,
    onSetEventRsvp: (ScheduledEvent, RsvpStatus) -> Unit,
    onOpenCrowdfundPix: (CrowdfundGoal, Int) -> Unit,
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit,
    onAcceptQueueOffer: (SharedAccount) -> Unit,
    onCancelQueueEntry: (String) -> Unit
) {
    val sender = family.memberSnapshot(message.senderId)
    val isMe = message.senderId == state.currentUserId
    val userColor = parseHexColor(sender.avatarColorHex, MaterialTheme.colorScheme.primary)
    val timeText = remember(message.createdAt) {
        val d = message.createdAt?.toDate()
        if (d != null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(d) else "agora"
    }
    val cardType = message.parsedCardType()
    val hasLiveCard = cardType != ChatCardType.NONE
    var showReactionPicker by remember(message.id) { mutableStateOf(false) }

    val bubbleShape = if (isMe) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    val bubbleBg = if (isMe) {
        userColor.copy(alpha = 0.24f)
    } else {
        userColor.copy(alpha = 0.13f)
    }
    val bubbleBorder = if (isMe) {
        userColor.copy(alpha = 0.65f)
    } else {
        userColor.copy(alpha = 0.42f)
    }

    val activeReactions = remember(message.reactions) {
        message.reactions.entries.filter { it.value.isNotEmpty() }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isMe) 40.dp else 0.dp,
                end = if (isMe) 0.dp else 40.dp
            )
            .testTag("chat_msg_${message.id}"),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe) {
            PlayerAvatar(
                name = sender.name,
                colorHex = sender.avatarColorHex,
                size = 30.dp
            )
            Spacer(Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(
                min = 96.dp,
                max = if (hasLiveCard) 340.dp else 300.dp
            )
        ) {
            Surface(
                shape = bubbleShape,
                color = bubbleBg,
                border = BorderStroke(1.dp, bubbleBorder),
                modifier = Modifier
                    .clip(bubbleShape)
                    .clickable { showReactionPicker = !showReactionPicker }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Header inside bubble: sender name (for others) + category pill (for system/live cards)
                    val showCategoryPill = message.parsedCategory() != ChatCategory.MESSAGE
                    if (!isMe || showCategoryPill) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isMe) {
                                Text(
                                    text = sender.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = userColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (showCategoryPill) {
                                StatusPill(
                                    text = message.parsedCategory().label,
                                    color = userColor
                                )
                            }
                        }
                    }

                    if (message.text.isNotBlank()) {
                        RichChatText(text = message.text)
                    }

                    when (cardType) {
                        ChatCardType.TWO_FA_REQUEST -> {
                            LiveTwoFactorChatCard(
                                message = message,
                                state = state,
                                family = family,
                                onReply = onReplyTwoFactor
                            )
                        }
                        ChatCardType.EVENT_CARD -> {
                            LiveEventChatCard(
                                eventId = message.metadata["eventId"],
                                state = state,
                                onRsvp = onSetEventRsvp
                            )
                        }
                        ChatCardType.CROWDFUND_CARD -> {
                            LiveCrowdfundChatCard(
                                crowdfundId = message.metadata["crowdfundId"],
                                state = state,
                                onOpenPix = onOpenCrowdfundPix,
                                onComplete = onCompleteCrowdfund
                            )
                        }
                        ChatCardType.QUEUE_OFFER -> {
                            LiveQueueOfferChatCard(
                                queueEntryId = message.metadata["queueEntryId"],
                                accountId = message.metadata["accountId"],
                                state = state,
                                onAccept = onAcceptQueueOffer,
                                onDecline = onCancelQueueEntry
                            )
                        }
                        ChatCardType.NONE -> Unit
                    }

                    // Bottom-right timestamp inside the bubble (classic messenger feel)
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isMe) {
                            Text(
                                text = "Você",
                                style = MaterialTheme.typography.labelSmall,
                                color = userColor.copy(alpha = 0.9f),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Existing reaction chips + expandable quick reaction bar on tap
            if (activeReactions.isNotEmpty() || showReactionPicker) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val emojisToShow = if (showReactionPicker) {
                        (QUICK_REACTIONS + activeReactions.map { it.key }).distinct()
                    } else {
                        activeReactions.map { it.key }
                    }
                    emojisToShow.forEach { emoji ->
                        val users = message.reactions[emoji].orEmpty()
                        val reactedByMe = state.currentUserId in users
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (reactedByMe) userColor.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (reactedByMe) userColor.copy(alpha = 0.75f) else LocalSquadColors.current.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    onToggleReaction(emoji)
                                    showReactionPicker = false
                                }
                        ) {
                            Text(
                                text = if (users.isEmpty()) emoji else "$emoji ${users.size}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTwoFactorChatCard(
    message: ChatMessage,
    state: SquadVaultUiState,
    family: Family,
    onReply: (reqId: String, code: String) -> Unit
) {
    val ext = LocalSquadColors.current
    val reqId = message.metadata["twoFactorRequestId"]
    val requesterId = message.metadata["requesterId"]
    val ownerId = message.metadata["ownerId"]
    val isParticipant = state.currentUserId == requesterId || state.currentUserId == ownerId

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isParticipant) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Pedido 2FA privado — visível apenas para solicitante e dono da conta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val req = state.live.twoFactorRequests.firstOrNull { it.id == reqId }
                val now = System.currentTimeMillis()
                val expired = req == null || (req.expiresAt?.toDate()?.time ?: 0L) <= now
                if (req == null) {
                    Text("Pedido 2FA não encontrado ou expirado.", style = MaterialTheme.typography.bodySmall)
                } else {
                    val accName = state.live.accounts.firstOrNull { it.id == req.accountId }?.name ?: "Conta"
                    val reqName = family.memberSnapshot(req.requesterId).name.substringBefore(" ")
                    val ownerName = family.memberSnapshot(req.ownerId).name.substringBefore(" ")
                    val status = if (expired && req.parsedStatus() != TwoFactorStatus.CANCELLED) TwoFactorStatus.EXPIRED else req.parsedStatus()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFF2C94C).copy(alpha = 0.16f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, tint = Color(0xFFF2C94C), modifier = Modifier.size(16.dp))
                                }
                            }
                            Column {
                                Text("Código 2FA · $accName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("$reqName pediu código para $ownerName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        StatusPill(
                            text = status.label,
                            color = when (status) {
                                TwoFactorStatus.SENT -> ext.statusAvailable
                                TwoFactorStatus.PENDING -> ext.statusInUse
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    when {
                        status == TwoFactorStatus.SENT && !req.code.isNullOrBlank() -> {
                            Text(
                                text = "Código: ${req.code}",
                                style = MonoCodeStyle,
                                fontWeight = FontWeight.Bold,
                                color = ext.statusAvailable
                            )
                        }
                        status == TwoFactorStatus.PENDING && req.ownerId == state.currentUserId -> {
                            // Inline 2FA Code Input + Enviar (Screenshot 9!)
                            var inlineCode by remember(req.id) { mutableStateOf("") }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = inlineCode,
                                    onValueChange = { inlineCode = it.trim().take(16) },
                                    placeholder = { Text("Ex: 849201") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_2fa_code_input_${req.id}")
                                )
                                Button(
                                    onClick = {
                                        if (inlineCode.length >= 4) {
                                            onReply(req.id, inlineCode)
                                            inlineCode = ""
                                        }
                                    },
                                    enabled = inlineCode.length >= 4,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                    modifier = Modifier.testTag("chat_reply_2fa_${req.id}")
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Enviar")
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = if (status == TwoFactorStatus.PENDING) "Aguardando resposta do dono..." else "Pedido encerrado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveEventChatCard(
    eventId: String?,
    state: SquadVaultUiState,
    onRsvp: (ScheduledEvent, RsvpStatus) -> Unit
) {
    val event = state.live.scheduledEvents.firstOrNull { it.id == eventId } ?: return
    val ext = LocalSquadColors.current
    val summary = remember(event) { SchedulingEngine.summarizeRsvps(event) }
    val myRsvp = event.rsvpFor(state.currentUserId)
    val game = state.live.games.firstOrNull { it.id == event.gameId }
    val availableSeats = remember(game) {
        game?.parsedCopies()?.sumOf { it.seats.coerceAtLeast(1) } ?: 0
    }
    val isOverbooked = availableSeats > 0 && summary.goingCount > availableSeats
    val timeLabel = remember(event.startAt) {
        event.startAt?.toDate()?.let {
            SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(it)
        } ?: "--:--"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "às $timeLabel · ${event.durationMinutes} min",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (game != null) {
                    StatusPill(game.title, MaterialTheme.colorScheme.primary)
                }
                StatusPill(
                    "${summary.goingCount} confirmados · ${summary.maybeCount} talvez",
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isOverbooked) {
                    StatusPill(
                        "Falta cópia (${summary.goingCount}/$availableSeats)",
                        ext.statusInUse
                    )
                }
            }

            // 3 Styled RSVP Buttons (Screenshot 9)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val rsvpOptions = listOf(
                    Triple(RsvpStatus.GOING, Icons.Rounded.Check, ext.statusAvailable),
                    Triple(RsvpStatus.MAYBE, Icons.Rounded.HelpOutline, ext.statusInUse),
                    Triple(RsvpStatus.DECLINED, Icons.Rounded.Close, ext.statusUrgent)
                )
                rsvpOptions.forEach { (st, icon, accent) ->
                    val selected = myRsvp == st
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.7f) else ext.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onRsvp(event, st) }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(icon, contentDescription = null, tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCrowdfundChatCard(
    crowdfundId: String?,
    state: SquadVaultUiState,
    onOpenPix: (CrowdfundGoal, Int) -> Unit,
    onComplete: (CrowdfundGoal) -> Unit
) {
    val goal = state.live.crowdfundGoals.firstOrNull { it.id == crowdfundId } ?: return
    val progress = remember(goal) { WishlistEngine.evaluateCrowdfund(goal) }
    val myShare = remember(goal, state.currentUserId) {
        goal.parsedParticipants().firstOrNull { it.userId == state.currentUserId }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Vaquinha · ${goal.gameTitle}", style = MaterialTheme.typography.titleSmall)
                StatusPill(
                    text = goal.parsedStatus().label,
                    color = if (goal.parsedStatus() == CrowdfundStatus.COMPLETED) LocalSquadColors.current.statusAvailable else MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            )
            Text(
                text = "${formatBrlCents(progress.paidCents)} / ${formatBrlCents(progress.totalCents)} (${progress.paidCount}/${progress.totalParticipants})",
                style = MaterialTheme.typography.labelSmall
            )
            if (goal.parsedStatus() == CrowdfundStatus.OPEN) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (myShare != null && !myShare.paid && goal.buyerId != state.currentUserId) {
                        OutlinedButton(onClick = { onOpenPix(goal, myShare.shareCents) }) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pix")
                        }
                    }
                    Button(onClick = { onComplete(goal) }) {
                        Text("Concluir")
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveQueueOfferChatCard(
    queueEntryId: String?,
    accountId: String?,
    state: SquadVaultUiState,
    onAccept: (SharedAccount) -> Unit,
    onDecline: (String) -> Unit
) {
    val entry = state.live.queueEntries.firstOrNull { it.id == queueEntryId } ?: return
    val account = state.live.accounts.firstOrNull { it.id == accountId } ?: return
    val isMyOffer = entry.userId == state.currentUserId &&
        entry.parsedStatus() == QueueStatus.OFFERED &&
        (entry.offerExpiresAt?.toDate()?.time ?: 0L) > System.currentTimeMillis()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, LocalSquadColors.current.statusOffered.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Oferta de Vaga · ${account.name}", style = MaterialTheme.typography.titleSmall)
                StatusPill(text = entry.parsedStatus().label, color = LocalSquadColors.current.statusOffered)
            }
            if (isMyOffer) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onAccept(account) }) { Text("Assumir Vaga") }
                    OutlinedButton(onClick = { onDecline(entry.id) }) { Text("Recusar") }
                }
            }
        }
    }
}
