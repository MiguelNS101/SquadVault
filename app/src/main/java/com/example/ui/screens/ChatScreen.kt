package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.model.TwoFactorRequest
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
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_REACTIONS = listOf("🔥", "👍", "😂", "🎮")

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
    onCancelQueueEntry: (String) -> Unit
) {
    val activeFamily = state.activeFamily
    var selectedCategory by remember { mutableStateOf<ChatCategory?>(null) }
    var draft by remember { mutableStateOf("") }
    var replyTwoFaTarget by remember { mutableStateOf<TwoFactorRequest?>(null) }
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

    val filteredMessages = remember(state.live.chatMessages, selectedCategory) {
        val list = if (selectedCategory == null) state.live.chatMessages
        else state.live.chatMessages.filter { it.parsedCategory() == selectedCategory }
        list.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Compact category filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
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
                        onReplyTwoFactor = { req -> replyTwoFaTarget = req },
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
            border = BorderStroke(1.dp, LocalSquadColors.current.cardBorder),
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
                    placeholder = { Text("Mensagem (use ||spoiler|| ou @handle)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_composer_input")
                )
                IconButton(
                    onClick = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendMessage(trimmed)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Enviar mensagem",
                        tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    replyTwoFaTarget?.let { req ->
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyTwoFaTarget = null },
            title = { Text("Responder Código 2FA") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.trim().take(16) },
                    label = { Text("Código 2FA (expira em 5 min)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("chat_2fa_code_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (code.length >= 4) {
                            onReplyTwoFactor(req.id, code)
                            replyTwoFaTarget = null
                        }
                    },
                    enabled = code.length >= 4
                ) { Text("Enviar Privado") }
            },
            dismissButton = { TextButton(onClick = { replyTwoFaTarget = null }) { Text("Cancelar") } }
        )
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
    onReplyTwoFactor: (TwoFactorRequest) -> Unit,
    onSetEventRsvp: (ScheduledEvent, RsvpStatus) -> Unit,
    onOpenCrowdfundPix: (CrowdfundGoal, Int) -> Unit,
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit,
    onAcceptQueueOffer: (SharedAccount) -> Unit,
    onCancelQueueEntry: (String) -> Unit
) {
    val sender = family.memberSnapshot(message.senderId)
    val timeText = remember(message.createdAt) {
        val d = message.createdAt?.toDate()
        if (d != null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(d) else "agora"
    }
    val cardType = message.parsedCardType()

    SquadCard(modifier = Modifier.testTag("chat_msg_${message.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(sender.name, sender.avatarColorHex, size = 26.dp)
                Spacer(Modifier.width(8.dp))
                Text(sender.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Text(timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (message.parsedCategory() != ChatCategory.MESSAGE) {
                StatusPill(
                    text = message.parsedCategory().label,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (message.text.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            RichChatText(text = message.text)
        }

        // Live Interactive Card resolved directly from ViewModel/Firestore state (Zero duplicated state!)
        when (cardType) {
            ChatCardType.TWO_FA_REQUEST -> {
                Spacer(Modifier.height(8.dp))
                LiveTwoFactorChatCard(
                    message = message,
                    state = state,
                    onReply = onReplyTwoFactor
                )
            }
            ChatCardType.EVENT_CARD -> {
                Spacer(Modifier.height(8.dp))
                LiveEventChatCard(
                    eventId = message.metadata["eventId"],
                    state = state,
                    onRsvp = onSetEventRsvp
                )
            }
            ChatCardType.CROWDFUND_CARD -> {
                Spacer(Modifier.height(8.dp))
                LiveCrowdfundChatCard(
                    crowdfundId = message.metadata["crowdfundId"],
                    state = state,
                    onOpenPix = onOpenCrowdfundPix,
                    onComplete = onCompleteCrowdfund
                )
            }
            ChatCardType.QUEUE_OFFER -> {
                Spacer(Modifier.height(8.dp))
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

        // Quick reactions bar
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_REACTIONS.forEach { emoji ->
                val users = message.reactions[emoji].orEmpty()
                val reactedByMe = state.currentUserId in users
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (reactedByMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (reactedByMe) MaterialTheme.colorScheme.primary else LocalSquadColors.current.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleReaction(emoji) }
                ) {
                    Text(
                        text = if (users.isEmpty()) emoji else "$emoji ${users.size}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTwoFactorChatCard(
    message: ChatMessage,
    state: SquadVaultUiState,
    onReply: (TwoFactorRequest) -> Unit
) {
    val ext = LocalSquadColors.current
    val reqId = message.metadata["twoFactorRequestId"]
    val requesterId = message.metadata["requesterId"]
    val ownerId = message.metadata["ownerId"]
    val isParticipant = state.currentUserId == requesterId || state.currentUserId == ownerId

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    val status = if (expired && req.parsedStatus() != TwoFactorStatus.CANCELLED) TwoFactorStatus.EXPIRED else req.parsedStatus()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Código 2FA Privado", style = MaterialTheme.typography.titleSmall)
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
                            Button(onClick = { onReply(req) }, modifier = Modifier.testTag("chat_reply_2fa_${req.id}")) {
                                Text("Enviar Código 2FA")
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
    val summary = remember(event) { SchedulingEngine.summarizeRsvps(event) }
    val myRsvp = event.rsvpFor(state.currentUserId)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, LocalSquadColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(event.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${summary.goingCount} confirmados · ${summary.maybeCount} talvez · ${event.durationMinutes} min",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RsvpStatus.entries.forEach { st ->
                    FilterChip(
                        selected = myRsvp == st,
                        onClick = { onRsvp(event, st) },
                        label = { Text(st.label) }
                    )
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
