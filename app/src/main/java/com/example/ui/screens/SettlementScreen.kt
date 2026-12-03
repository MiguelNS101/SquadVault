package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.CrowdfundGoal
import com.example.data.model.CrowdfundStatus
import com.example.data.model.Family
import com.example.data.model.MemberRole
import com.example.data.model.WishlistItem
import com.example.domain.SettlementEngine
import com.example.domain.SettlementTransfer
import com.example.domain.UsageHealth
import com.example.domain.UsageMeterEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PixQrDialog
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSegmentedBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun SettlementScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddSubscription: (name: String, cycle: BillingCycle, costCents: Int, payerId: String, participants: List<String>, participantShares: Map<String, Double>) -> Unit,
    onMarkUsedToday: (subId: String) -> Unit,
    onConfirmSettlementPayment: (fromUserId: String, toUserId: String, amountCents: Int, monthKey: String) -> Unit,
    onStartCrowdfundFromWishlist: (WishlistItem, String, String, Int, List<String>, Map<String, Double>?) -> Unit = { _, _, _, _, _, _ -> },
    onStartDirectGameSplit: (gameTitle: String, coverUrl: String?, accountId: String, buyerId: String, totalCents: Int, participants: List<String>, participantSharesPct: Map<String, Double>?) -> Unit = { _, _, _, _, _, _, _ -> },
    onToggleCrowdfundPaid: (CrowdfundGoal, String) -> Unit = { _, _ -> },
    onJoinCrowdfund: (CrowdfundGoal) -> Unit = {},
    onLeaveCrowdfund: (CrowdfundGoal) -> Unit = {},
    onDeleteCrowdfund: (CrowdfundGoal) -> Unit = {},
    onCompleteCrowdfund: (CrowdfundGoal) -> Unit = {},
    onOpenEditProfile: () -> Unit = {}
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    var monthOffset by remember { mutableIntStateOf(0) }
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Acerto, 1 = Jogos & Vaquinhas, 2 = Assinaturas
    var showCreateChooser by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showCreateGameSplitDialog by remember { mutableStateOf(false) }
    var confirmDeleteGoal by remember { mutableStateOf<CrowdfundGoal?>(null) }
    var pixTransfer by remember { mutableStateOf<SettlementTransfer?>(null) }
    var pixGoalTarget by remember { mutableStateOf<Pair<CrowdfundGoal, Int>?>(null) }

    if (activeFamily == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Sem família para rateio",
                subtitle = "Crie ou entre em uma família para dividir jogos, vaquinhas e assinaturas com acerto automático no Pix.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily,
                testTag = "empty_settlement_no_family_cta"
            )
        }
        return
    }

    val (monthKey, monthDisplayLabel) = remember(monthOffset) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, monthOffset)
        val key = SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
        val ptBr = Locale.forLanguageTag("pt-BR")
        val rawLabel = SimpleDateFormat("MMMM yyyy", ptBr).format(cal.time)
        val pretty = rawLabel.replaceFirstChar { if (it.isLowerCase()) it.titlecase(ptBr) else it.toString() }
        key to pretty
    }

    val openCrowdfunds = remember(state.live.crowdfundGoals) {
        state.live.crowdfundGoals.filter { it.parsedStatus() == CrowdfundStatus.OPEN }
    }
    val completedCrowdfunds = remember(state.live.crowdfundGoals) {
        state.live.crowdfundGoals.filter { it.parsedStatus() == CrowdfundStatus.COMPLETED }
    }

    // Acerto Simplificado reflects BOTH subscriptions AND open game splits/vaquinhas!
    val summary = remember(state.live.subscriptions, state.live.settlementPayments, state.live.crowdfundGoals, monthKey) {
        SettlementEngine.calculateMonthlySettlement(
            subscriptions = state.live.subscriptions,
            payments = state.live.settlementPayments,
            monthKey = monthKey,
            crowdfundGoals = state.live.crowdfundGoals
        )
    }

    val myNetCents = summary.netBalancesByUid[state.currentUserId] ?: 0
    val naiveTransfersCount = remember(state.live.subscriptions, openCrowdfunds) {
        val subLinks = state.live.subscriptions.sumOf { (it.participants.distinct().size - 1).coerceAtLeast(0) }
        val gameLinks = openCrowdfunds.sumOf { g ->
            g.parsedParticipants().count { !it.paid && it.userId != g.buyerId }
        }
        subLinks + gameLinks
    }
    val groupSavingsCents = remember(state.live.subscriptions, openCrowdfunds) {
        val subSavings = state.live.subscriptions.sumOf { sub ->
            val monthly = SettlementEngine.monthlyEquivalentCents(sub)
            val count = sub.participants.distinct().size.coerceAtLeast(1)
            monthly * (count - 1)
        }
        val gameSavings = openCrowdfunds.sumOf { g ->
            val count = g.parsedParticipants().size.coerceAtLeast(1)
            g.totalCents * (count - 1)
        }
        subSavings + gameSavings
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Month Balance Summary Card
        item {
            SquadCard(modifier = Modifier.testTag("settlement_balance_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { monthOffset-- },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mês anterior")
                        }
                        Text(
                            text = monthDisplayLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { monthOffset++ },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo mês")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenEditProfile)
                                .testTag("settlement_pix_key_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = "Minha chave Pix",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    when (selectedSection) {
                                        1 -> showCreateGameSplitDialog = true
                                        2 -> showAddSubDialog = true
                                        else -> showCreateChooser = true
                                    }
                                }
                                .testTag("add_subscription_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Novo rateio ou assinatura",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "SEU SALDO TOTAL NO MÊS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))

                val balanceColor = when {
                    myNetCents < -1 -> ext.statusUrgent
                    else -> ext.statusAvailable
                }
                val balanceBadge = when {
                    myNetCents < -1 -> "Você deve"
                    myNetCents > 1 -> "A receber"
                    else -> "Quitado"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (myNetCents > 1) "+${formatBrlCents(myNetCents)}" else formatBrlCents(myNetCents),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = balanceColor
                    )
                    StatusPill(text = balanceBadge, color = balanceColor)
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.65f))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append("Assinaturas: ${formatBrlCents(summary.totalMonthlyCents)}")
                        if (summary.totalGamesSplitCents > 0) {
                            append(" · Jogos: ${formatBrlCents(summary.totalGamesSplitCents)}")
                        }
                        append(" · Economia: ${formatBrlCents(groupSavingsCents)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3-Segment Switcher: Acerto | Jogos (N) | Assinaturas (M)
        item {
            SquadSegmentedBar(
                options = listOf(
                    "Acerto",
                    "Jogos (${openCrowdfunds.size})",
                    "Assinaturas (${state.live.subscriptions.size})"
                ),
                selectedIndex = selectedSection,
                onSelect = { selectedSection = it }
            )
        }

        when (selectedSection) {
            0 -> {
                // Tab 0: Acerto Simplificado (Subscriptions + Open Game Splits combined!)
                if (state.live.subscriptions.isEmpty() && openCrowdfunds.isEmpty()) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Nenhum rateio ativo",
                            subtitle = "Adicione uma assinatura compartilhada ou abra um rateio de jogo para calcular o menor número de Pix.",
                            actionLabel = "Criar Rateio ou Assinatura",
                            onAction = { showCreateChooser = true },
                            testTag = "empty_subscriptions_cta"
                        )
                    }
                } else {
                    item {
                        SquadCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Acerto Simplificado do Mês",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (openCrowdfunds.isNotEmpty()) {
                                            "Assinaturas + ${openCrowdfunds.size} rateio(s) de jogo · $monthDisplayLabel"
                                        } else {
                                            "Compensação automática de saldos · $monthDisplayLabel"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (summary.pendingTransfers.isNotEmpty() && naiveTransfersCount > summary.pendingTransfers.size) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ext.statusAvailable.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ext.statusAvailable, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "De $naiveTransfersCount cobranças para apenas ${summary.pendingTransfers.size} Pix",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ext.statusAvailable
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            if (summary.pendingTransfers.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ext.statusAvailable.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ext.statusAvailable)
                                        Text(
                                            text = "Tudo quitado em $monthDisplayLabel!",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ext.statusAvailable
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    summary.pendingTransfers.forEach { transfer ->
                                        TransferSettlementTile(
                                            transfer = transfer,
                                            family = activeFamily,
                                            currentUserId = state.currentUserId,
                                            onPayPix = { pixTransfer = transfer },
                                            onConfirmDirect = {
                                                onConfirmSettlementPayment(
                                                    transfer.fromUserId,
                                                    transfer.toUserId,
                                                    transfer.amountCents,
                                                    monthKey
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // Tab 1: Jogos & Vaquinhas
                item {
                    Button(
                        onClick = { showCreateGameSplitDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("new_game_split_btn")
                    ) {
                        Icon(Icons.Rounded.Savings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Novo Rateio de Jogo / Vaquinha", fontWeight = FontWeight.Bold)
                    }
                }

                if (openCrowdfunds.isEmpty() && completedCrowdfunds.isEmpty()) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.Savings,
                            title = "Nenhum rateio de jogo aberto",
                            subtitle = "Crie uma vaquinha buscando na base Steam ou puxando um jogo da Wishlist. As cotas pendentes entram automaticamente no Acerto Simplificado!",
                            actionLabel = "Abrir Rateio de Jogo",
                            onAction = { showCreateGameSplitDialog = true },
                            testTag = "empty_game_splits_cta"
                        )
                    }
                } else {
                    items(openCrowdfunds, key = { "cf_${it.id}" }) { goal ->
                        val canDelete = activeFamily.roleFor(state.currentUserId) == MemberRole.ADMIN || goal.createdByUid == state.currentUserId
                        GameSplitGoalCard(
                            goal = goal,
                            family = activeFamily,
                            currentUserId = state.currentUserId,
                            accounts = state.live.accounts,
                            canDelete = canDelete,
                            onOpenPix = { share -> pixGoalTarget = goal to share },
                            onTogglePaid = { uid -> onToggleCrowdfundPaid(goal, uid) },
                            onJoin = { onJoinCrowdfund(goal) },
                            onLeave = { onLeaveCrowdfund(goal) },
                            onRequestDelete = { confirmDeleteGoal = goal },
                            onComplete = { onCompleteCrowdfund(goal) }
                        )
                    }

                    if (completedCrowdfunds.isNotEmpty()) {
                        item {
                            Text(
                                text = "CONCLUÍDOS (${completedCrowdfunds.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(completedCrowdfunds, key = { "cf_done_${it.id}" }) { goal ->
                            val canDelete = activeFamily.roleFor(state.currentUserId) == MemberRole.ADMIN || goal.createdByUid == state.currentUserId
                            GameSplitGoalCard(
                                goal = goal,
                                family = activeFamily,
                                currentUserId = state.currentUserId,
                                accounts = state.live.accounts,
                                canDelete = canDelete,
                                onOpenPix = {},
                                onTogglePaid = {},
                                onJoin = {},
                                onLeave = {},
                                onRequestDelete = { confirmDeleteGoal = goal },
                                onComplete = {}
                            )
                        }
                    }
                }
            }

            else -> {
                // Tab 2: Assinaturas & Termômetro de Uso
                if (state.live.subscriptions.isEmpty()) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Nenhuma assinatura cadastrada",
                            subtitle = "Adicione Game Pass, PS Plus, Nintendo Switch Online ou streaming para dividir com a família.",
                            actionLabel = "Cadastrar Assinatura",
                            onAction = { showAddSubDialog = true }
                        )
                    }
                } else {
                    items(state.live.subscriptions, key = { "sub_${it.id}" }) { sub ->
                        val usage = remember(sub, state.live.playLogs) {
                            UsageMeterEngine.evaluateSubscriptionUsage(sub, state.live.playLogs)
                        }
                        val payer = activeFamily.memberSnapshot(sub.payerId)
                        val healthColor = when (usage.health) {
                            UsageHealth.ACTIVE -> ext.statusAvailable
                            UsageHealth.LOW -> ext.statusInUse
                            UsageHealth.DORMANT -> ext.statusUrgent
                        }

                        SquadCard(modifier = Modifier.testTag("subscription_card_${sub.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${sub.parsedCycle().label} · Pago por ${payer.name.substringBefore(" ")} · ${sub.participants.size} pessoas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(text = usage.health.label, color = healthColor)
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (sub.hasCustomShares()) {
                                            "${formatBrlCents(usage.monthlyEquivalentCents)}/mês · Rateio por %"
                                        } else {
                                            "${formatBrlCents(usage.monthlyEquivalentCents)}/mês (${formatBrlCents(usage.perParticipantCents)}/pessoa)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = usage.daysSinceLastUse?.let { "Último uso há $it dia(s)" } ?: "Sem uso registrado",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onMarkUsedToday(sub.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("sub_used_today_${sub.id}")
                                ) {
                                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Usei Hoje")
                                }
                            }
                            if (sub.hasCustomShares()) {
                                val subShares = remember(sub) { SettlementEngine.subscriptionSharesByUid(sub) }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    sub.participants.distinct().forEach { pUid ->
                                        val member = activeFamily.memberSnapshot(pUid)
                                        val pct = sub.participantShares[pUid]
                                        val shareCents = subShares[pUid] ?: 0
                                        if (shareCents > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                border = BorderStroke(1.dp, ext.cardBorder)
                                            ) {
                                                val pctText = pct?.let { " · ${formatPercentLabel(it)}" }.orEmpty()
                                                Text(
                                                    text = "${member.name.substringBefore(" ")}$pctText (${formatBrlCents(shareCents)})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
        }
    }

    if (showCreateChooser) {
        SettlementCreateChooserDialog(
            onNewGameSplit = {
                selectedSection = 1
                showCreateGameSplitDialog = true
            },
            onNewSubscription = {
                selectedSection = 2
                showAddSubDialog = true
            },
            onDismiss = { showCreateChooser = false }
        )
    }

    if (showAddSubDialog) {
        AddSubscriptionDialog(
            family = activeFamily,
            currentUserId = state.currentUserId,
            onConfirm = onAddSubscription,
            onDismiss = { showAddSubDialog = false }
        )
    }

    if (showCreateGameSplitDialog) {
        CreateGameSplitDialog(
            family = activeFamily,
            accounts = state.live.accounts,
            openWishlistItems = state.live.wishlistItems,
            currentUserId = state.currentUserId,
            onConfirmFromWishlist = { item, accId, buyerId, cents, parts, sharesPct ->
                onStartCrowdfundFromWishlist(item, accId, buyerId, cents, parts, sharesPct)
            },
            onConfirmDirect = { title, coverUrl, accId, buyerId, cents, parts, sharesPct ->
                onStartDirectGameSplit(title, coverUrl, accId, buyerId, cents, parts, sharesPct)
            },
            onDismiss = { showCreateGameSplitDialog = false }
        )
    }

    pixTransfer?.let { tr ->
        val recipient = activeFamily.memberSnapshot(tr.toUserId)
        PixQrDialog(
            recipientName = recipient.name,
            pixKey = recipient.pixKey,
            pixCity = recipient.pixCity,
            amountCents = tr.amountCents,
            description = "Rateio $monthKey",
            onConfirmPaid = {
                onConfirmSettlementPayment(tr.fromUserId, tr.toUserId, tr.amountCents, monthKey)
            },
            onDismiss = { pixTransfer = null }
        )
    }

    pixGoalTarget?.let { (goal, shareCents) ->
        val buyer = activeFamily.memberSnapshot(goal.buyerId)
        PixQrDialog(
            recipientName = buyer.name,
            pixKey = buyer.pixKey,
            pixCity = buyer.pixCity,
            amountCents = shareCents,
            description = "Rateio ${goal.gameTitle}",
            onConfirmPaid = { onToggleCrowdfundPaid(goal, state.currentUserId) },
            onDismiss = { pixGoalTarget = null }
        )
    }

    confirmDeleteGoal?.let { goal ->
        val reopensWishlist = goal.parsedStatus() == CrowdfundStatus.OPEN &&
            goal.wishlistItemId.isNotBlank() &&
            !goal.wishlistItemId.startsWith("direct_")
        AlertDialog(
            onDismissRequest = { confirmDeleteGoal = null },
            title = { Text("Excluir vaquinha?") },
            text = {
                Text(
                    if (reopensWishlist) {
                        "Tem certeza que deseja excluir a vaquinha de \"${goal.gameTitle}\"? O jogo voltará para aberto na Wishlist e as cotas pendentes sairão do Acerto."
                    } else {
                        "Tem certeza que deseja excluir a vaquinha de \"${goal.gameTitle}\"?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCrowdfund(goal)
                        confirmDeleteGoal = null
                    }
                ) { Text("Excluir", color = ext.statusUrgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGoal = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun TransferSettlementTile(
    transfer: SettlementTransfer,
    family: Family,
    currentUserId: String,
    onPayPix: () -> Unit,
    onConfirmDirect: () -> Unit
) {
    val ext = LocalSquadColors.current
    val from = family.memberSnapshot(transfer.fromUserId)
    val to = family.memberSnapshot(transfer.toUserId)
    val iPay = transfer.fromUserId == currentUserId
    val iReceive = transfer.toUserId == currentUserId

    val highlightColor = when {
        iPay -> Color(0xFFE6C873)
        iReceive -> ext.statusAvailable
        else -> ext.cardBorder
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(if (iPay || iReceive) 1.5.dp else 1.dp, highlightColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_card_${transfer.fromUserId}_${transfer.toUserId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    PlayerAvatar(from.name, from.avatarColorHex, size = 30.dp)
                    Text(
                        text = from.name.substringBefore(" "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "para",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    PlayerAvatar(to.name, to.avatarColorHex, size = 30.dp)
                    Text(
                        text = to.name.substringBefore(" "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatBrlCents(transfer.amountCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (iPay || iReceive) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = highlightColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (iPay) "VOCÊ PAGA" else "VOCÊ RECEBE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = highlightColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPayPix,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_pix_transfer_${transfer.fromUserId}")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Pagar via Pix", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onConfirmDirect,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.statusAvailable),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_transfer_${transfer.fromUserId}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Confirmar Acerto", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AddSubscriptionDialog(
    family: Family,
    currentUserId: String,
    onConfirm: (name: String, cycle: BillingCycle, costCents: Int, payerId: String, participants: List<String>, participantShares: Map<String, Double>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var cycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    var costReais by remember { mutableStateOf("") }
    var payerId by remember { mutableStateOf(currentUserId) }
    var selectedParticipants by remember { mutableStateOf(family.memberUids.toSet()) }
    var useCustomPercent by remember { mutableStateOf(false) }
    var percentInputs by remember { mutableStateOf(buildEqualPercentageStrings(family.memberUids)) }

    val parsedCents = parseReaisToCents(costReais)
    val monthlyPreviewCents = if (cycle == BillingCycle.ANNUAL) (parsedCents + 6) / 12 else parsedCents

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Nova Assinatura Compartilhada",
        subtitle = "Divida igualmente ou por porcentagem no Acerto mensal",
        icon = Icons.Rounded.Subscriptions,
        footer = {
            val splitValid = isPercentageSplitValid(useCustomPercent, selectedParticipants, percentInputs)
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    val customMap = if (useCustomPercent) {
                        resolveCustomPercentages(selectedParticipants, percentInputs)
                    } else emptyMap()
                    val parts = if (customMap.isNotEmpty()) customMap.keys.toList() else selectedParticipants.toList()
                    onConfirm(name.trim(), cycle, parsedCents, payerId, parts, customMap)
                    onDismiss()
                },
                enabled = name.isNotBlank() && parsedCents > 0 && splitValid,
                shape = RoundedCornerShape(12.dp)
            ) { Text("Cadastrar") }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Serviço") },
            placeholder = { Text("Ex: Xbox Game Pass Ultimate") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("sub_name_input")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BillingCycle.entries.forEach { bc ->
                FilterChip(
                    selected = cycle == bc,
                    onClick = { cycle = bc },
                    label = { Text(bc.label) }
                )
            }
        }
        OutlinedTextField(
            value = costReais,
            onValueChange = { costReais = it },
            label = { Text(if (cycle == BillingCycle.MONTHLY) "Valor mensal (R$)" else "Valor anual total (R$)") },
            placeholder = { Text(if (cycle == BillingCycle.MONTHLY) "Ex: 59.90" else "Ex: 359.90") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("sub_cost_input")
        )
        Text("Quem paga na fatura", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            family.allMembers().forEach { m ->
                FilterChip(
                    selected = payerId == m.uid,
                    onClick = { payerId = m.uid },
                    label = { Text(m.name.substringBefore(" ")) }
                )
            }
        }
        SplitDistributionSection(
            family = family,
            title = if (cycle == BillingCycle.ANNUAL) "Quem divide (prévia mensal)" else "Quem divide esta assinatura",
            totalCentsPreview = monthlyPreviewCents,
            selectedParticipants = selectedParticipants,
            useCustomPercent = useCustomPercent,
            percentInputs = percentInputs,
            onToggleCustomPercent = { useCustomPercent = it },
            onUpdateSelected = { selectedParticipants = it },
            onUpdatePercentInputs = { percentInputs = it }
        )
    }
}
