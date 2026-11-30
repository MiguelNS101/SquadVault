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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.data.model.PersonalWishlistFolder
import com.example.data.model.SharedAccount
import com.example.data.model.WishlistFolder
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistItemStatus
import com.example.data.model.WishlistScope
import com.example.data.model.WishlistVote
import com.example.domain.WishlistEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PixQrDialog
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors

private enum class WishlistTabMode(val label: String) {
    FAMILY("Família"),
    SHARED("Subgrupo"),
    PERSONAL("Pessoal")
}

@Composable
fun WishlistsScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onCreatePersonalFolder: (name: String, emoji: String) -> Unit,
    onAddPersonalItem: (PersonalWishlistFolder, String, String, Int, Int, Int) -> Unit,
    onCreateFamilyFolder: (name: String, emoji: String, scope: WishlistScope, participants: List<String>) -> Unit,
    onAddWishlistItem: (folderId: String, title: String, platform: String, estCents: Int, targetCents: Int, lowCents: Int) -> Unit,
    onToggleVote: (WishlistItem, WishlistVote) -> Unit,
    onStartCrowdfund: (WishlistItem, String, String, Int, List<String>) -> Unit,
    onToggleSharePaid: (CrowdfundGoal, String) -> Unit,
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    var mode by remember { mutableStateOf(WishlistTabMode.FAMILY) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var addItemToPersonalFolder by remember { mutableStateOf<PersonalWishlistFolder?>(null) }
    var addItemToFamilyFolder by remember { mutableStateOf<WishlistFolder?>(null) }
    var startCrowdfundItem by remember { mutableStateOf<WishlistItem?>(null) }
    var pixGoalTarget by remember { mutableStateOf<Pair<CrowdfundGoal, Int>?>(null) }

    val openCrowdfunds = remember(state.live.crowdfundGoals) {
        state.live.crowdfundGoals.filter { it.parsedStatus() == CrowdfundStatus.OPEN }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact header strip: scope chips + create folder
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WishlistTabMode.entries.forEach { tab ->
                        FilterChip(
                            selected = mode == tab,
                            onClick = { mode = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("wishlist_mode_${tab.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    onClick = { showCreateFolderDialog = true },
                    enabled = mode == WishlistTabMode.PERSONAL || activeFamily != null,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("wishlist_new_folder_btn")
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Nova pasta", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pasta")
                }
            }
        }

        // Active Crowdfunds (shown above fold in Family/Shared modes when present)
        if (mode != WishlistTabMode.PERSONAL && activeFamily != null && openCrowdfunds.isNotEmpty()) {
            items(openCrowdfunds, key = { "cf_${it.id}" }) { goal ->
                CrowdfundCard(
                    goal = goal,
                    family = activeFamily,
                    currentUserId = state.currentUserId,
                    accounts = state.live.accounts,
                    onOpenPix = { share -> pixGoalTarget = goal to share },
                    onTogglePaid = { uid -> onToggleSharePaid(goal, uid) },
                    onComplete = { onCompleteCrowdfund(goal) }
                )
            }
        }

        // Mode-specific folder and item content
        if (mode == WishlistTabMode.PERSONAL) {
            if (state.personalWishlists.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.CardGiftcard,
                        title = "Sua Wishlist Pessoal está vazia",
                        subtitle = "Crie pastas pessoais que te acompanham em todas as suas famílias.",
                        actionLabel = "Criar Pasta Pessoal",
                        onAction = { showCreateFolderDialog = true },
                        testTag = "empty_personal_wishlist_cta"
                    )
                }
            } else {
                items(state.personalWishlists, key = { "pw_${it.id}" }) { folder ->
                    PersonalFolderCard(
                        folder = folder,
                        onAddItem = { addItemToPersonalFolder = folder }
                    )
                }
            }
        } else {
            if (activeFamily == null) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.CardGiftcard,
                        title = "Nenhuma família ativa",
                        subtitle = "Crie ou entre em uma família para votar em jogos e organizar vaquinhas com Pix.",
                        actionLabel = "Criar Família",
                        onAction = onCreateFamily,
                        testTag = "empty_wishlist_no_family_cta"
                    )
                }
            } else {
                val targetScope = if (mode == WishlistTabMode.FAMILY) WishlistScope.FAMILY else WishlistScope.SHARED
                val folders = state.live.wishlistFolders.filter { folder ->
                    folder.parsedScope() == targetScope &&
                        (targetScope == WishlistScope.FAMILY ||
                            folder.participantUids.isEmpty() ||
                            state.currentUserId in folder.participantUids ||
                            folder.createdByUid == state.currentUserId)
                }

                if (folders.isEmpty()) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.Savings,
                            title = if (targetScope == WishlistScope.FAMILY) "Sem pastas de Wishlist na família" else "Sem listas de Subgrupo",
                            subtitle = "Organize desejos com radar de preço, votos de hype (🔥/👍/👀) e abertura de vaquinha.",
                            actionLabel = "Nova Pasta ${targetScope.label}",
                            onAction = { showCreateFolderDialog = true },
                            testTag = "empty_family_wishlist_cta"
                        )
                    }
                } else {
                    items(folders, key = { "wf_${it.id}" }) { folder ->
                        val folderItems = state.live.wishlistItems
                            .filter { it.folderId == folder.id }
                            .sortedByDescending { WishlistEngine.hypeScore(it) }

                        SquadCard(modifier = Modifier.testTag("wishlist_folder_${folder.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(folder.emoji, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${folderItems.size} jogo(s) · ${folder.parsedScope().label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { addItemToFamilyFolder = folder },
                                    modifier = Modifier.testTag("add_item_folder_${folder.id}")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Jogo")
                                }
                            }

                            if (folderItems.isEmpty()) {
                                Text(
                                    text = "Nenhum jogo nesta pasta ainda.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            } else {
                                Spacer(Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    folderItems.forEach { item ->
                                        WishlistItemRow(
                                            item = item,
                                            currentUserId = state.currentUserId,
                                            onVote = { v -> onToggleVote(item, v) },
                                            onStartCrowdfund = { startCrowdfundItem = item }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        CreateWishlistFolderDialog(
            isPersonal = mode == WishlistTabMode.PERSONAL,
            defaultScope = if (mode == WishlistTabMode.SHARED) WishlistScope.SHARED else WishlistScope.FAMILY,
            family = activeFamily,
            currentUserId = state.currentUserId,
            onConfirmPersonal = { name, emoji -> onCreatePersonalFolder(name, emoji) },
            onConfirmFamily = { name, emoji, scope, participants ->
                onCreateFamilyFolder(name, emoji, scope, participants)
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    addItemToPersonalFolder?.let { folder ->
        AddWishlistItemDialog(
            folderTitle = "${folder.emoji} ${folder.name}",
            onConfirm = { title, plat, est, target, low ->
                onAddPersonalItem(folder, title, plat, est, target, low)
            },
            onDismiss = { addItemToPersonalFolder = null }
        )
    }

    addItemToFamilyFolder?.let { folder ->
        AddWishlistItemDialog(
            folderTitle = "${folder.emoji} ${folder.name}",
            onConfirm = { title, plat, est, target, low ->
                onAddWishlistItem(folder.id, title, plat, est, target, low)
            },
            onDismiss = { addItemToFamilyFolder = null }
        )
    }

    startCrowdfundItem?.let { item ->
        if (activeFamily != null) {
            StartCrowdfundDialog(
                item = item,
                family = activeFamily,
                accounts = state.live.accounts,
                currentUserId = state.currentUserId,
                onConfirm = { accId, buyerId, totalCents, participants ->
                    onStartCrowdfund(item, accId, buyerId, totalCents, participants)
                },
                onDismiss = { startCrowdfundItem = null }
            )
        }
    }

    pixGoalTarget?.let { (goal, shareCents) ->
        if (activeFamily != null) {
            val buyer = activeFamily.memberSnapshot(goal.buyerId)
            PixQrDialog(
                recipientName = buyer.name,
                pixKey = buyer.pixKey,
                pixCity = buyer.pixCity,
                amountCents = shareCents,
                description = "Vaquinha ${goal.gameTitle}",
                onConfirmPaid = { onToggleSharePaid(goal, state.currentUserId) },
                onDismiss = { pixGoalTarget = null }
            )
        }
    }
}

@Composable
private fun CrowdfundCard(
    goal: CrowdfundGoal,
    family: Family,
    currentUserId: String,
    accounts: List<SharedAccount>,
    onOpenPix: (Int) -> Unit,
    onTogglePaid: (String) -> Unit,
    onComplete: () -> Unit
) {
    val ext = LocalSquadColors.current
    val progress = remember(goal) { WishlistEngine.evaluateCrowdfund(goal) }
    val participants = remember(goal) { goal.parsedParticipants() }
    val buyer = family.memberSnapshot(goal.buyerId)
    val myShare = participants.firstOrNull { it.userId == currentUserId }
    val accountName = accounts.firstOrNull { it.id == goal.targetAccountId }?.name ?: "Conta do grupo"

    SquadCard(
        highlightBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        modifier = Modifier.testTag("crowdfund_card_${goal.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Vaquinha · ${goal.gameTitle}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Comprador: ${buyer.name} · Destino: $accountName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                text = "${progress.paidCount}/${progress.totalParticipants} pago",
                color = if (progress.allPaid) ext.statusAvailable else MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${formatBrlCents(progress.paidCents)} de ${formatBrlCents(progress.totalCents)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            participants.forEach { p ->
                val member = family.memberSnapshot(p.userId)
                val canToggle = currentUserId == goal.buyerId || currentUserId == p.userId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (p.paid) ext.statusAvailable.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (p.paid) ext.statusAvailable.copy(alpha = 0.5f) else ext.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = canToggle) { onTogglePaid(p.userId) }
                ) {
                    Text(
                        text = "${if (p.paid) "✓ " else ""}${member.name.substringBefore(" ")} (${formatBrlCents(p.shareCents)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (p.paid) ext.statusAvailable else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (myShare != null && !myShare.paid && goal.buyerId != currentUserId) {
                OutlinedButton(
                    onClick = { onOpenPix(myShare.shareCents) },
                    modifier = Modifier.weight(1f).testTag("crowdfund_pix_btn_${goal.id}")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pix ${formatBrlCents(myShare.shareCents)}")
                }
            }
            Button(
                onClick = onComplete,
                modifier = Modifier.weight(1f).testTag("crowdfund_complete_btn_${goal.id}")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Concluir & Catálogo")
            }
        }
    }
}

@Composable
private fun WishlistItemRow(
    item: WishlistItem,
    currentUserId: String,
    onVote: (WishlistVote) -> Unit,
    onStartCrowdfund: () -> Unit
) {
    val ext = LocalSquadColors.current
    val radar = remember(item) { WishlistEngine.evaluatePriceRadar(item) }
    val counts = remember(item) { WishlistEngine.voteCounts(item) }
    val myVote = item.votes[currentUserId]

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.platform} · Est. ${formatBrlCents(item.estimatedPriceCents)}" +
                            if (item.targetPriceCents > 0) " · Alvo ${formatBrlCents(item.targetPriceCents)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (item.parsedStatus() != WishlistItemStatus.OPEN) item.parsedStatus().label else radar.badgeText,
                    color = when {
                        item.parsedStatus() == WishlistItemStatus.CROWDFUNDING -> MaterialTheme.colorScheme.primary
                        radar.isHistoricLow || radar.isAtOrBelowTarget -> ext.statusAvailable
                        else -> ext.statusInUse
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WishlistVote.entries.forEach { vote ->
                        val active = myVote == vote.name
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else ext.cardBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onVote(vote) }
                                .testTag("vote_${item.id}_${vote.name.lowercase()}")
                        ) {
                            Text(
                                text = "${vote.emoji} ${counts[vote] ?: 0}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (item.parsedStatus() == WishlistItemStatus.OPEN) {
                    TextButton(
                        onClick = onStartCrowdfund,
                        modifier = Modifier.testTag("start_crowdfund_${item.id}")
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vaquinha")
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalFolderCard(
    folder: PersonalWishlistFolder,
    onAddItem: () -> Unit
) {
    val ext = LocalSquadColors.current
    val items = remember(folder) { folder.parsedItems() }
    SquadCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(folder.emoji, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium)
                    Text("${items.size} desejo(s) pessoal(is)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = onAddItem) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Jogo")
            }
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            items.forEachIndexed { idx, it ->
                if (idx > 0) HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(it.title, style = MaterialTheme.typography.titleSmall)
                        Text(it.platform, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = formatBrlCents(it.estimatedPriceCents),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateWishlistFolderDialog(
    isPersonal: Boolean,
    defaultScope: WishlistScope,
    family: Family?,
    currentUserId: String,
    onConfirmPersonal: (String, String) -> Unit,
    onConfirmFamily: (String, String, WishlistScope, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(if (isPersonal) "⭐" else "🎯") }
    var scope by remember { mutableStateOf(defaultScope) }
    var selectedMembers by remember {
        mutableStateOf(family?.memberUids?.toSet() ?: setOf(currentUserId))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isPersonal) "Nova Pasta Pessoal" else "Nova Pasta de Wishlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it.take(4) },
                        label = { Text("Emoji") },
                        singleLine = true,
                        modifier = Modifier.width(74.dp)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(50) },
                        label = { Text("Nome da pasta") },
                        placeholder = { Text("Ex: Promoção de Inverno") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("wishlist_folder_name_input")
                    )
                }
                if (!isPersonal && family != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WishlistScope.entries.forEach { sc ->
                            FilterChip(
                                selected = scope == sc,
                                onClick = { scope = sc },
                                label = { Text(sc.label) }
                            )
                        }
                    }
                    if (scope == WishlistScope.SHARED) {
                        Text("Participantes do Subgrupo", style = MaterialTheme.typography.labelMedium)
                        family.allMembers().forEach { m ->
                            val checked = m.uid in selectedMembers
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMembers = if (checked) selectedMembers - m.uid else selectedMembers + m.uid
                                    }
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedMembers = if (it) selectedMembers + m.uid else selectedMembers - m.uid
                                })
                                Text(m.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        if (isPersonal) {
                            onConfirmPersonal(name.trim(), emoji.ifBlank { "⭐" })
                        } else {
                            onConfirmFamily(name.trim(), emoji.ifBlank { "🎯" }, scope, selectedMembers.toList())
                        }
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun AddWishlistItemDialog(
    folderTitle: String,
    onConfirm: (title: String, platform: String, estCents: Int, targetCents: Int, lowCents: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("Steam") }
    var estReais by remember { mutableStateOf("199.90") }
    var targetReais by remember { mutableStateOf("120.00") }
    var lowReais by remember { mutableStateOf("99.90") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar em $folderTitle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Título do jogo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wishlist_item_title_input")
                )
                OutlinedTextField(
                    value = platform,
                    onValueChange = { platform = it.take(30) },
                    label = { Text("Plataforma") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = estReais,
                        onValueChange = { estReais = it },
                        label = { Text("Atual (R$)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetReais,
                        onValueChange = { targetReais = it },
                        label = { Text("Alvo (R$)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = lowReais,
                    onValueChange = { lowReais = it },
                    label = { Text("Menor histórico (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(
                            title.trim(),
                            platform.trim().ifBlank { "Steam" },
                            parseReaisToCents(estReais),
                            parseReaisToCents(targetReais),
                            parseReaisToCents(lowReais)
                        )
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank()
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun StartCrowdfundDialog(
    item: WishlistItem,
    family: Family,
    accounts: List<SharedAccount>,
    currentUserId: String,
    onConfirm: (accountId: String, buyerId: String, totalCents: Int, participants: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var totalReais by remember {
        mutableStateOf(String.format("%.2f", (item.estimatedPriceCents.coerceAtLeast(1000)) / 100.0))
    }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: "") }
    var buyerId by remember { mutableStateOf(currentUserId) }
    var selectedParticipants by remember { mutableStateOf(family.memberUids.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Abrir Vaquinha: ${item.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = totalReais,
                    onValueChange = { totalReais = it },
                    label = { Text("Valor total (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                Text("Quem vai comprar (recebe o Pix)", style = MaterialTheme.typography.labelMedium)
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
                Text("Participantes do rateio", style = MaterialTheme.typography.labelMedium)
                family.allMembers().forEach { m ->
                    val checked = m.uid in selectedParticipants
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedParticipants = if (checked) selectedParticipants - m.uid else selectedParticipants + m.uid
                        }
                    ) {
                        Checkbox(checked = checked, onCheckedChange = {
                            selectedParticipants = if (it) selectedParticipants + m.uid else selectedParticipants - m.uid
                        })
                        Text(m.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = parseReaisToCents(totalReais).coerceAtLeast(100)
                    val parts = (selectedParticipants + buyerId).toList()
                    onConfirm(selectedAccountId, buyerId, cents, parts)
                    onDismiss()
                },
                enabled = selectedParticipants.isNotEmpty()
            ) { Text("Abrir Vaquinha") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

internal fun parseReaisToCents(input: String): Int {
    val clean = input.trim().replace("R$", "").replace(" ", "").replace(",", ".")
    val value = clean.toDoubleOrNull() ?: 0.0
    return (value * 100.0).toInt().coerceAtLeast(0)
}
