package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.Family
import com.example.data.model.SharedAccount
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistItemStatus
import com.example.domain.WishlistEngine
import com.example.domain.formatBrlCents
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.GameDatabaseSearchSection
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import java.util.Locale

@Composable
internal fun GameSplitGoalCard(
    goal: CrowdfundGoal,
    family: Family,
    currentUserId: String,
    accounts: List<SharedAccount>,
    canDelete: Boolean = false,
    onOpenPix: (Int) -> Unit,
    onTogglePaid: (String) -> Unit,
    onJoin: () -> Unit = {},
    onLeave: () -> Unit = {},
    onRequestDelete: () -> Unit = {},
    onComplete: () -> Unit
) {
    val ext = LocalSquadColors.current
    val progress = remember(goal) { WishlistEngine.evaluateCrowdfund(goal) }
    val participants = remember(goal) { goal.parsedParticipants() }
    val buyer = family.memberSnapshot(goal.buyerId)
    val myShare = participants.firstOrNull { it.userId == currentUserId }
    val isParticipant = myShare != null
    val accountName = accounts.firstOrNull { it.id == goal.targetAccountId }?.name ?: "Conta do grupo"
    val isCompleted = goal.parsedStatus() == CrowdfundStatus.COMPLETED
    val canLeave = !isCompleted && isParticipant && participants.size > 1
    val pendingExternalCents = remember(goal) {
        participants.filter { !it.paid && it.userId != goal.buyerId }.sumOf { it.shareCents }
    }

    SquadCard(
        highlightBorder = if (!isCompleted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else null,
        modifier = Modifier.testTag("crowdfund_card_${goal.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            GameCoverArtwork(
                title = goal.gameTitle,
                coverUrl = goal.coverUrl,
                watermarkSize = 28.dp,
                modifier = Modifier
                    .width(86.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = goal.gameTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier.size(28.dp).testTag("crowdfund_delete_btn_${goal.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir vaquinha",
                                tint = ext.statusUrgent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Comprador: ${buyer.name.substringBefore(" ")} · $accountName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val hasCustomPct = participants.any { it.sharePercent != null }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = if (isCompleted) "Concluída" else "${progress.paidCount}/${progress.totalParticipants} pago",
                        color = if (isCompleted || progress.allPaid) ext.statusAvailable else MaterialTheme.colorScheme.primary
                    )
                    if (hasCustomPct) {
                        StatusPill(
                            text = "Por %",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatBrlCents(progress.paidCents)} de ${formatBrlCents(progress.totalCents)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            if (!isCompleted && pendingExternalCents > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = ext.statusAvailable,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${formatBrlCents(pendingExternalCents)} no Acerto",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.statusAvailable,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            participants.forEach { p ->
                val member = family.memberSnapshot(p.userId)
                val canToggle = !isCompleted && (currentUserId == goal.buyerId || currentUserId == p.userId)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (p.paid) ext.statusAvailable.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (p.paid) ext.statusAvailable.copy(alpha = 0.5f) else ext.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = canToggle) { onTogglePaid(p.userId) }
                ) {
                    val pctSuffix = p.sharePercent?.let { " · ${formatPercentLabel(it)}" }.orEmpty()
                    Text(
                        text = "${if (p.paid) "✓ " else ""}${member.name.substringBefore(" ")}$pctSuffix (${formatBrlCents(p.shareCents)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (p.paid) ext.statusAvailable else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (!isCompleted) {
            val showPixBtn = myShare != null && !myShare.paid && goal.buyerId != currentUserId
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isParticipant || showPixBtn || canLeave) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isParticipant) {
                            OutlinedButton(
                                onClick = onJoin,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ext.statusAvailable.copy(alpha = 0.14f),
                                    contentColor = ext.statusAvailable
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).testTag("crowdfund_join_btn_${goal.id}")
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Quero participar", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        } else {
                            if (showPixBtn && myShare != null) {
                                OutlinedButton(
                                    onClick = { onOpenPix(myShare.shareCents) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("crowdfund_pix_btn_${goal.id}")
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pix ${formatBrlCents(myShare.shareCents)}", maxLines = 1)
                                }
                            }
                            if (canLeave) {
                                OutlinedButton(
                                    onClick = onLeave,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ext.statusUrgent.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.statusUrgent),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("crowdfund_leave_btn_${goal.id}")
                                ) {
                                    Icon(Icons.Rounded.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sair da vaquinha", maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onComplete,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("crowdfund_complete_btn_${goal.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Concluir & Catálogo", maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun CreateGameSplitDialog(
    family: Family,
    accounts: List<SharedAccount>,
    openWishlistItems: List<WishlistItem>,
    currentUserId: String,
    onConfirmFromWishlist: (WishlistItem, String, String, Int, List<String>, Map<String, Double>?) -> Unit,
    onConfirmDirect: (gameTitle: String, coverUrl: String?, accountId: String, buyerId: String, totalCents: Int, participants: List<String>, participantSharesPct: Map<String, Double>?) -> Unit,
    onDismiss: () -> Unit
) {
    var linkedWishlistItem by remember { mutableStateOf<WishlistItem?>(null) }
    var title by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf<String?>(null) }
    var totalReais by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: "acc_default") }
    var buyerId by remember { mutableStateOf(currentUserId) }
    var selectedParticipants by remember { mutableStateOf(family.memberUids.toSet()) }
    var useCustomPercent by remember { mutableStateOf(false) }
    var percentInputs by remember { mutableStateOf(buildEqualPercentageStrings(family.memberUids)) }

    val availableWishlist = remember(openWishlistItems) {
        openWishlistItems.filter { it.parsedStatus() == WishlistItemStatus.OPEN }
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Novo Rateio de Jogo",
        subtitle = "Divida igualmente ou por porcentagem com reflexo no Acerto",
        icon = Icons.Rounded.Savings,
        footer = {
            val parsedCents = parseReaisToCents(totalReais)
            val splitValid = isPercentageSplitValid(useCustomPercent, selectedParticipants, percentInputs)
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    val customMap = if (useCustomPercent) {
                        resolveCustomPercentages(selectedParticipants, percentInputs)
                    } else null
                    val parts = if (customMap != null) customMap.keys.toList() else selectedParticipants.toList()
                    val accId = selectedAccountId.ifBlank { accounts.firstOrNull()?.id ?: "acc_default" }
                    val wItem = linkedWishlistItem
                    if (wItem != null) {
                        onConfirmFromWishlist(wItem, accId, buyerId, parsedCents, parts, customMap)
                    } else {
                        onConfirmDirect(title.trim(), coverUrl, accId, buyerId, parsedCents, parts, customMap)
                    }
                    onDismiss()
                },
                enabled = title.isNotBlank() && parsedCents > 0 && splitValid,
                shape = RoundedCornerShape(12.dp)
            ) { Text("Criar Rateio") }
        }
    ) {
        if (availableWishlist.isNotEmpty()) {
            Text("Puxar da Wishlist (opcional)", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableWishlist.take(6).forEach { wItem ->
                    val selected = linkedWishlistItem?.id == wItem.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected) {
                                linkedWishlistItem = null
                            } else {
                                linkedWishlistItem = wItem
                                title = wItem.title
                                coverUrl = wItem.coverUrl
                                totalReais = if (wItem.estimatedPriceCents > 0) {
                                    String.format(Locale.US, "%.2f", wItem.estimatedPriceCents / 100.0)
                                } else {
                                    ""
                                }
                            }
                        },
                        label = { Text(wItem.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        GameDatabaseSearchSection(
            selectedCoverUrl = coverUrl,
            selectedTitlePreview = title,
            onClearCover = { coverUrl = null },
            onSelectResult = { res, details ->
                linkedWishlistItem = null
                title = res.title.take(120)
                coverUrl = details?.coverUrl ?: res.coverUrl.ifBlank { null }
                val realPrice = res.priceCentsBrl
                totalReais = if (realPrice != null && realPrice > 0) {
                    String.format(Locale.US, "%.2f", realPrice / 100.0)
                } else {
                    ""
                }
            }
        )

        OutlinedTextField(
            value = title,
            onValueChange = {
                title = it.take(120)
                if (linkedWishlistItem != null && linkedWishlistItem?.title != it) {
                    linkedWishlistItem = null
                }
            },
            label = { Text("Nome do jogo") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("game_split_title_input")
        )

        OutlinedTextField(
            value = totalReais,
            onValueChange = { totalReais = it },
            label = { Text("Valor total (R$)") },
            placeholder = { Text("Ex: 249.90") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("game_split_total_input")
        )

        if (accounts.isNotEmpty()) {
            Text("Conta de destino", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                accounts.forEach { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }
        }

        Text("Quem pagou / vai comprar (recebe no Acerto)", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            family.allMembers().forEach { m ->
                FilterChip(
                    selected = buyerId == m.uid,
                    onClick = { buyerId = m.uid },
                    label = { Text(m.name.substringBefore(" ")) }
                )
            }
        }

        SplitDistributionSection(
            family = family,
            title = "Quem entra no rateio",
            totalCentsPreview = parseReaisToCents(totalReais),
            selectedParticipants = selectedParticipants,
            useCustomPercent = useCustomPercent,
            percentInputs = percentInputs,
            onToggleCustomPercent = { useCustomPercent = it },
            onUpdateSelected = { selectedParticipants = it },
            onUpdatePercentInputs = { percentInputs = it }
        )
    }
}

@Composable
internal fun SettlementCreateChooserDialog(
    onNewGameSplit: () -> Unit,
    onNewSubscription: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalSquadColors.current
    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Novo lançamento no Rateio",
        subtitle = "Escolha se deseja dividir um jogo ou uma assinatura",
        icon = Icons.Rounded.AccountBalanceWallet
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    onDismiss()
                    onNewGameSplit()
                }
                .testTag("chooser_new_game_split")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Rateio de Jogo / Vaquinha", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Divida a compra de um jogo e reflita automaticamente no Acerto Simplificado.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    onDismiss()
                    onNewSubscription()
                }
                .testTag("chooser_new_subscription")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.Subscriptions, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Assinatura Compartilhada", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Game Pass, PS Plus, Switch Online ou streaming mensal/anual.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
