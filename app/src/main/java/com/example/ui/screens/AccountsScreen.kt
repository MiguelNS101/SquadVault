package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.CatalogGame
import com.example.data.model.Family
import com.example.data.model.MemberRole
import com.example.data.model.QueueStatus
import com.example.data.model.SharedAccount
import com.example.data.model.TwoFactorRequest
import com.example.data.model.TwoFactorStatus
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.StatusPill
import com.example.ui.components.platformAccentColor
import com.example.ui.components.platformIcon
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import java.util.concurrent.TimeUnit

private enum class AccountQuickFilter(val label: String) {
    ALL("Todas"),
    FREE("Livres"),
    MINE("Minhas")
}

@Composable
fun AccountsScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddAccount: (String, String, AccountRuleProfile, String, Int, Boolean, String?, String, String?) -> Unit,
    onCheckIn: (SharedAccount, String?, String?, Int?, Boolean) -> Unit,
    onCheckOut: (SharedAccount, ActiveSession) -> Unit,
    onJoinQueue: (SharedAccount) -> Unit,
    onCancelQueue: (String) -> Unit,
    onNudge: (ActiveSession) -> Unit,
    onConfirmPlaying: (ActiveSession) -> Unit,
    onRequest2FA: (SharedAccount) -> Unit,
    onReply2FA: (String, String) -> Unit,
    onDeleteAccount: (SharedAccount) -> Unit = {}
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var searchQuery by remember { mutableStateOf("") }
    var quickFilter by remember { mutableStateOf(AccountQuickFilter.ALL) }
    var filterProfile by remember { mutableStateOf<AccountRuleProfile?>(null) }
    val collapsedGroups = remember { mutableStateMapOf<AccountRuleProfile, Boolean>() }

    var showAddDialog by remember { mutableStateOf(false) }
    var checkInTarget by remember { mutableStateOf<Pair<SharedAccount, Boolean>?>(null) }
    var reply2FaReq by remember { mutableStateOf<TwoFactorRequest?>(null) }
    var deleteAccountTarget by remember { mutableStateOf<SharedAccount?>(null) }

    if (family == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.Key,
                title = "Nenhuma família ativa",
                subtitle = "Crie ou entre em uma família para compartilhar contas Steam, PSN, Xbox, Switch e Streaming.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily
            )
        }
        return
    }

    val nowMs = System.currentTimeMillis()
    val statusByAccount = remember(state.live.accounts, state.live.activeSessions, state.live.queueEntries, state.currentUserId) {
        state.live.accounts.associate { acc ->
            acc.id to ConcurrencyEngine.evaluateAccount(
                account = acc,
                sessions = state.live.activeSessions,
                queueEntries = state.live.queueEntries,
                currentUserId = state.currentUserId,
                nowMillis = nowMs
            )
        }
    }

    val freeCount = statusByAccount.values.count { it.canCheckInOnline }
    val totalCount = state.live.accounts.size
    val activeSessionsCount = state.live.activeSessions.count { it.status == "ACTIVE" }
    val queueCount = state.live.queueEntries.count {
        it.parsedStatus() == QueueStatus.WAITING || it.parsedStatus() == QueueStatus.OFFERED
    }

    val filteredAccounts = remember(state.live.accounts, state.live.games, searchQuery, quickFilter, filterProfile, statusByAccount) {
        val q = searchQuery.trim().lowercase()
        state.live.accounts.filter { acc ->
            val st = statusByAccount[acc.id]
            val matchesQuick = when (quickFilter) {
                AccountQuickFilter.ALL -> true
                AccountQuickFilter.FREE -> st?.canCheckInOnline == true
                AccountQuickFilter.MINE -> acc.ownerId == state.currentUserId
            }
            val matchesPlatform = filterProfile == null || acc.parsedProfile() == filterProfile
            val matchesSearch = if (q.isEmpty()) true else {
                val ownerName = family.memberSnapshot(acc.ownerId).name.lowercase()
                val linkedGames = state.live.games.any { g ->
                    g.parsedCopies().any { it.accountId == acc.id } && g.title.lowercase().contains(q)
                }
                acc.name.lowercase().contains(q) ||
                    acc.platform.lowercase().contains(q) ||
                    ownerName.contains(q) ||
                    linkedGames
            }
            matchesQuick && matchesPlatform && matchesSearch
        }
    }

    val groupedAccounts = remember(filteredAccounts) {
        filteredAccounts.groupBy { it.parsedProfile() }
    }

    val liveTwoFa = remember(state.live.twoFactorRequests, nowMs) {
        state.live.twoFactorRequests.filter {
            (it.parsedStatus() == TwoFactorStatus.PENDING || it.parsedStatus() == TwoFactorStatus.SENT) &&
                (it.expiresAt?.toDate()?.time ?: 0L) > nowMs
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Prominent 2FA Alert Banner (matches reference Screenshot 1)
        items(liveTwoFa, key = { "2fa_${it.id}" }) { req ->
            val acc = state.live.accounts.firstOrNull { it.id == req.accountId }
            val requesterName = family.memberSnapshot(req.requesterId).name
            val isOwner = req.ownerId == state.currentUserId
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Pedido de código 2FA",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (req.parsedStatus() == TwoFactorStatus.SENT) {
                                    "Código (5 min): ${req.code}"
                                } else if (isOwner) {
                                    "$requesterName precisa de um código 2FA para ${acc?.name ?: "sua conta"}"
                                } else {
                                    "Aguardando código de ${acc?.name ?: "conta"}..."
                                },
                                style = if (req.parsedStatus() == TwoFactorStatus.SENT) MonoCodeStyle else MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (isOwner && req.parsedStatus() == TwoFactorStatus.PENDING) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { reply2FaReq = req },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Enviar Código", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // KPI Summary Row + inline "+ Conta" button (no floating FAB blocking content)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$freeCount/$totalCount contas livres",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "$activeSessionsCount em uso · $queueCount na fila",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("fab_add_account")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Conta", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Search Bar
        item {
            SquadSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Buscar jogo, dono ou conta...",
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Horizontal Filter Pills: Todas | Livres | Minhas | Platforms
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AccountQuickFilter.entries.forEach { qf ->
                    FilterChip(
                        selected = quickFilter == qf && filterProfile == null,
                        onClick = {
                            quickFilter = qf
                            filterProfile = null
                        },
                        label = { Text(qf.label) }
                    )
                }
                AccountRuleProfile.entries.forEach { profile ->
                    val count = state.live.accounts.count { it.parsedProfile() == profile }
                    if (count > 0) {
                        FilterChip(
                            selected = filterProfile == profile,
                            onClick = {
                                filterProfile = if (filterProfile == profile) null else profile
                                quickFilter = AccountQuickFilter.ALL
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = platformIcon(profile),
                                    contentDescription = null,
                                    tint = platformAccentColor(profile),
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(profile.shortLabel) }
                        )
                    }
                }
            }
        }

        if (filteredAccounts.isEmpty()) {
            item {
                EmptyModuleState(
                    icon = Icons.Rounded.Key,
                    title = if (state.live.accounts.isEmpty()) "Nenhuma conta compartilhada ainda" else "Nenhuma conta encontrada",
                    subtitle = if (state.live.accounts.isEmpty()) {
                        "Cadastre contas Steam Family, PSN, Xbox, Switch ou Streaming para controlar slots ao vivo e fila FIFO."
                    } else {
                        "Tente limpar a busca ou selecionar outro filtro."
                    },
                    actionLabel = if (state.live.accounts.isEmpty()) "Adicionar Primeira Conta" else "Limpar Filtros",
                    onAction = {
                        if (state.live.accounts.isEmpty()) showAddDialog = true
                        else {
                            searchQuery = ""
                            quickFilter = AccountQuickFilter.ALL
                            filterProfile = null
                        }
                    },
                    testTag = "empty_add_account_btn"
                )
            }
        } else {
            groupedAccounts.forEach { (profile, groupAccounts) ->
                val groupFree = groupAccounts.count { statusByAccount[it.id]?.canCheckInOnline == true }
                val isCollapsed = collapsedGroups[profile] == true
                val platColor = platformAccentColor(profile)

                // Collapsible Platform Header
                item(key = "hdr_${profile.name}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { collapsedGroups[profile] = !isCollapsed }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = platformIcon(profile),
                                contentDescription = null,
                                tint = platColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = profile.shortLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "· $groupFree/${groupAccounts.size} livres",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (groupFree > 0) ext.statusAvailable else platColor
                            )
                        }
                        Icon(
                            imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                            contentDescription = "Expandir ou recolher",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (!isCollapsed) {
                    items(groupAccounts, key = { it.id }) { account ->
                        val linkedGames = state.live.games.filter { g ->
                            g.parsedCopies().any { it.accountId == account.id }
                        }
                        AccountModelCard(
                            family = family,
                            account = account,
                            linkedGames = linkedGames,
                            state = state,
                            onOpenCheckIn = { offline -> checkInTarget = account to offline },
                            onCheckOut = { session -> onCheckOut(account, session) },
                            onJoinQueue = { onJoinQueue(account) },
                            onCancelQueue = onCancelQueue,
                            onNudge = onNudge,
                            onConfirmPlaying = onConfirmPlaying,
                            onRequest2FA = { onRequest2FA(account) },
                            onDeleteAccount = { deleteAccountTarget = account }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAccountDialog(
            family = family,
            currentUserId = state.currentUserId,
            onConfirm = { name, platform, profile, ownerId, maxSlots, offline, primaryId, ownership, note ->
                onAddAccount(name, platform, profile, ownerId, maxSlots, offline, primaryId, ownership, note)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    checkInTarget?.let { (acc, initialOffline) ->
        CheckInBottomSheet(
            account = acc,
            family = family,
            currentUserId = state.currentUserId,
            games = state.live.games.filter { g -> g.parsedCopies().any { it.accountId == acc.id } },
            initialOfflineMode = initialOffline,
            onConfirm = { gameId, gameTitle, mins, offline ->
                onCheckIn(acc, gameId, gameTitle, mins, offline)
                checkInTarget = null
            },
            onDismiss = { checkInTarget = null }
        )
    }

    reply2FaReq?.let { req ->
        var code by remember { mutableStateOf("") }
        SquadBottomSheet(
            onDismiss = { reply2FaReq = null },
            title = "Enviar Código 2FA Privado",
            subtitle = "O código expira automaticamente em 5 minutos",
            icon = Icons.Rounded.Security,
            footer = {
                TextButton(onClick = { reply2FaReq = null }) { Text("Cancelar") }
                Button(
                    onClick = {
                        onReply2FA(req.id, code)
                        reply2FaReq = null
                    },
                    enabled = code.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Enviar Código") }
            }
        ) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase().take(16) },
                label = { Text("Código temporário (expira em 5 min)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    deleteAccountTarget?.let { acc ->
        AlertDialog(
            onDismissRequest = { deleteAccountTarget = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Excluir conta compartilhada?") },
            text = {
                Text(
                    "A conta \"${acc.name}\" será removida permanentemente da família ${family.name}. Esta ação não pode ser desfeita."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAccount(acc)
                        deleteAccountTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_shared_account_btn")
                ) {
                    Text("Excluir conta")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteAccountTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun AccountModelCard(
    family: Family,
    account: SharedAccount,
    linkedGames: List<CatalogGame>,
    state: SquadVaultUiState,
    onOpenCheckIn: (Boolean) -> Unit,
    onCheckOut: (ActiveSession) -> Unit,
    onJoinQueue: () -> Unit,
    onCancelQueue: (String) -> Unit,
    onNudge: (ActiveSession) -> Unit,
    onConfirmPlaying: (ActiveSession) -> Unit,
    onRequest2FA: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val ext = LocalSquadColors.current
    val uid = state.currentUserId
    val now = System.currentTimeMillis()
    val profile = account.parsedProfile()
    val platColor = platformAccentColor(profile)
    val owner = family.memberSnapshot(account.ownerId)

    val slotStatus = remember(account, state.live.activeSessions, state.live.queueEntries, uid) {
        ConcurrencyEngine.evaluateAccount(
            account = account,
            sessions = state.live.activeSessions,
            queueEntries = state.live.queueEntries,
            currentUserId = uid,
            nowMillis = now
        )
    }
    val mySession = remember(slotStatus, uid) {
        (slotStatus.activeOnlineSessions + slotStatus.activeOfflineSessions).firstOrNull { it.userId == uid }
    }
    val myQueueEntry = remember(slotStatus, uid) {
        slotStatus.waitingQueue.firstOrNull { it.userId == uid }
            ?: slotStatus.offeredEntry?.takeIf { it.userId == uid }
    }

    val statusColor = when {
        slotStatus.offeredEntry?.userId == uid -> ext.statusOffered
        slotStatus.canCheckInOnline -> ext.statusAvailable
        else -> ext.statusInUse
    }
    val statusText = when {
        slotStatus.canCheckInOnline && account.allowOfflineBypass -> "● Slot Online Livre (Bypass ativo)"
        slotStatus.canCheckInOnline -> "● ${slotStatus.statusLabel}"
        else -> "● ${slotStatus.statusLabel}"
    }

    SquadCard(
        highlightBorder = if (mySession != null || slotStatus.offeredEntry?.userId == uid) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else null,
        modifier = Modifier.testTag("account_card_${account.id}")
    ) {
        // Header: Owner avatar with platform badge dot + Account Name + Status pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box {
                    PlayerAvatar(owner.name, owner.avatarColorHex, size = 38.dp)
                    Box(
                        modifier = Modifier
                            .size(15.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(platColor)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Dono: ${owner.name.substringBefore(" ")} · ${profile.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            StatusPill(text = statusText, color = statusColor)
        }

        // Linked Games tags (like Screenshot 1: ● Hollow Knight · ● Hades)
        if (linkedGames.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                linkedGames.take(4).forEach { game ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "● ${game.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Active Sessions inner tiles
        val allSessions = slotStatus.activeOnlineSessions + slotStatus.activeOfflineSessions
        allSessions.forEach { sess ->
            val player = family.memberSnapshot(sess.userId)
            val elapsedMins = ((now - (sess.startedAt?.toDate()?.time ?: now)) / TimeUnit.MINUTES.toMillis(1)).coerceAtLeast(1)
            val remainingLabel = sess.estimatedEndAt?.toDate()?.time?.let { endMs ->
                val left = ((endMs - now) / 60_000L)
                if (left > 0) "restam ${left}m" else "tempo esgotado"
            } ?: "Sem hora"

            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        PlayerAvatar(player.name, player.avatarColorHex, size = 28.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Emprestada p/ ${player.name.substringBefore(" ")}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("Há ${elapsedMins}m · $remainingLabel")
                                    if (!sess.gameTitle.isNullOrBlank()) append(" · ${sess.gameTitle}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (sess.offlineMode) {
                        StatusPill("✈ Offline", platColor)
                    } else if (sess.userId != uid && sess.nudgedByUserId == null) {
                        TextButton(onClick = { onNudge(sess) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Cutucar", style = MaterialTheme.typography.labelSmall)
                        }
                    } else if (sess.userId == uid && sess.nudgedByUserId != null) {
                        Button(onClick = { onConfirmPlaying(sess) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tô jogando!", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Primary Full-Width CTA + Secondary Actions
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mySession != null) {
                Button(
                    onClick = { onCheckOut(mySession) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Encerrar Sessão", fontWeight = FontWeight.Bold)
                }
            } else if (slotStatus.canCheckInOnline) {
                val ctaLabel = when {
                    slotStatus.offeredEntry?.userId == uid -> "Aceitar Vaga Agora"
                    profile == AccountRuleProfile.SWITCH_VIRTUAL_CARD -> "Pegar Cartão"
                    else -> "Usar Agora"
                }
                Button(
                    onClick = { onOpenCheckIn(false) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(ctaLabel, fontWeight = FontWeight.Bold)
                }
            } else {
                if (myQueueEntry == null) {
                    OutlinedButton(
                        onClick = onJoinQueue,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Icon(Icons.Rounded.Queue, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Entrar na Fila (${slotStatus.waitingQueue.size})")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onCancelQueue(myQueueEntry.id) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Sair da Fila")
                    }
                }
                if (slotStatus.canCheckInOffline) {
                    OutlinedButton(
                        onClick = { onOpenCheckIn(true) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Offline")
                    }
                }
            }

            if (account.ownerId != uid) {
                OutlinedButton(
                    onClick = onRequest2FA,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = "Pedir 2FA", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("2FA", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (account.ownerId == uid || family.roleFor(uid) == MemberRole.ADMIN) {
                IconButton(
                    onClick = onDeleteAccount,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_account_btn_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Excluir conta compartilhada",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
