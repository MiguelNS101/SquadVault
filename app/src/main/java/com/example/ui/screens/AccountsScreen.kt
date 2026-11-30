package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountRuleProfile
import com.example.data.model.ActiveSession
import com.example.data.model.Family
import com.example.data.model.SharedAccount
import com.example.data.model.TwoFactorRequest
import com.example.data.model.TwoFactorStatus
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onReply2FA: (String, String) -> Unit
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var filterProfile by remember { mutableStateOf<AccountRuleProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var checkInAccount by remember { mutableStateOf<SharedAccount?>(null) }
    var reply2FaReq by remember { mutableStateOf<TwoFactorRequest?>(null) }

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

    val accounts = remember(state.live.accounts, filterProfile) {
        if (filterProfile == null) state.live.accounts
        else state.live.accounts.filter { it.parsedProfile() == filterProfile }
    }
    val nowMs = System.currentTimeMillis()
    val liveTwoFa = remember(state.live.twoFactorRequests, nowMs) {
        state.live.twoFactorRequests.filter {
            (it.parsedStatus() == TwoFactorStatus.PENDING || it.parsedStatus() == TwoFactorStatus.SENT) &&
                (it.expiresAt?.toDate()?.time ?: 0L) > nowMs
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_account")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Adicionar conta")
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Single compact horizontal filter strip (Primeira Dobra!)
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterProfile == null,
                        onClick = { filterProfile = null },
                        label = { Text("Todas (${state.live.accounts.size})") }
                    )
                    AccountRuleProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = filterProfile == profile,
                            onClick = { filterProfile = if (filterProfile == profile) null else profile },
                            label = { Text(profile.shortLabel) }
                        )
                    }
                }
            }

            // Active Private 2FA Banner (only visible to requester or owner)
            items(liveTwoFa, key = { "2fa_${it.id}" }) { req ->
                val acc = state.live.accounts.firstOrNull { it.id == req.accountId }
                val requesterName = family.memberSnapshot(req.requesterId).name
                val isOwner = req.ownerId == state.currentUserId
                SquadCard(highlightBorder = ext.statusUrgent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = ext.statusUrgent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "2FA Privado · ${acc?.name ?: "Conta"}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (req.parsedStatus() == TwoFactorStatus.SENT) {
                                        "Código temporário (5 min): ${req.code}"
                                    } else if (isOwner) {
                                        "$requesterName está aguardando o código"
                                    } else {
                                        "Aguardando resposta do dono..."
                                    },
                                    style = if (req.parsedStatus() == TwoFactorStatus.SENT) MonoCodeStyle else MaterialTheme.typography.bodySmall,
                                    color = if (req.parsedStatus() == TwoFactorStatus.SENT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isOwner && req.parsedStatus() == TwoFactorStatus.PENDING) {
                            Button(onClick = { reply2FaReq = req }) {
                                Text("Enviar")
                            }
                        }
                    }
                }
            }

            if (accounts.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Key,
                        title = "Nenhuma conta compartilhada ainda",
                        subtitle = "Cadastre contas Steam Family, PSN, Xbox, Switch ou Streaming para controlar slots ao vivo e fila FIFO.",
                        actionLabel = "Adicionar Primeira Conta",
                        onAction = { showAddDialog = true },
                        testTag = "empty_add_account_btn"
                    )
                }
            } else {
                items(accounts, key = { it.id }) { account ->
                    AccountCompactCard(
                        family = family,
                        account = account,
                        state = state,
                        onOpenCheckIn = { checkInAccount = account },
                        onCheckOut = { session -> onCheckOut(account, session) },
                        onJoinQueue = { onJoinQueue(account) },
                        onCancelQueue = onCancelQueue,
                        onNudge = onNudge,
                        onConfirmPlaying = onConfirmPlaying,
                        onRequest2FA = { onRequest2FA(account) }
                    )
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

    checkInAccount?.let { acc ->
        CheckInDialog(
            account = acc,
            games = state.live.games.filter { g -> g.parsedCopies().any { it.accountId == acc.id } },
            onConfirm = { gameId, gameTitle, mins, offline ->
                onCheckIn(acc, gameId, gameTitle, mins, offline)
                checkInAccount = null
            },
            onDismiss = { checkInAccount = null }
        )
    }

    reply2FaReq?.let { req ->
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reply2FaReq = null },
            title = { Text("Enviar Código 2FA Privado") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(16) },
                    label = { Text("Código temporário (expira em 5 min)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReply2FA(req.id, code)
                        reply2FaReq = null
                    },
                    enabled = code.isNotBlank()
                ) { Text("Enviar") }
            },
            dismissButton = {
                TextButton(onClick = { reply2FaReq = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun AccountCompactCard(
    family: Family,
    account: SharedAccount,
    state: SquadVaultUiState,
    onOpenCheckIn: () -> Unit,
    onCheckOut: (ActiveSession) -> Unit,
    onJoinQueue: () -> Unit,
    onCancelQueue: (String) -> Unit,
    onNudge: (ActiveSession) -> Unit,
    onConfirmPlaying: (ActiveSession) -> Unit,
    onRequest2FA: () -> Unit
) {
    val ext = LocalSquadColors.current
    val uid = state.currentUserId
    val slotStatus = remember(account, state.live.activeSessions, state.live.queueEntries, uid) {
        ConcurrencyEngine.evaluateAccount(
            account = account,
            sessions = state.live.activeSessions,
            queueEntries = state.live.queueEntries,
            currentUserId = uid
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
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    SquadCard(
        highlightBorder = if (slotStatus.offeredEntry?.userId == uid) ext.statusOffered else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(account.name, style = MaterialTheme.typography.titleMedium)
                    StatusPill(account.parsedProfile().shortLabel, MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = "${account.platform} · Dono: ${family.memberSnapshot(account.ownerId).name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(slotStatus.statusLabel, statusColor)
        }

        if (!account.rulesNote.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = account.rulesNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Active sessions list
        val allLive = slotStatus.activeOnlineSessions + slotStatus.activeOfflineSessions
        if (allLive.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                allLive.forEach { sess ->
                    val member = family.memberSnapshot(sess.userId)
                    val isMine = sess.userId == uid
                    val isNudged = !sess.nudgedByUserId.isNullOrBlank()
                    val graceExpired = ConcurrencyEngine.isGraceExpired(sess)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isNudged) ext.warningBanner else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                PlayerAvatar(member.name, member.avatarColorHex, size = 28.dp)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "${member.name}${if (sess.offlineMode) " (Offline)" else ""}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    val sub = buildString {
                                        if (!sess.gameTitle.isNullOrBlank()) append("${sess.gameTitle} · ")
                                        val est = sess.estimatedEndAt?.toDate()
                                        if (est != null) append("até ${timeFmt.format(est)}")
                                        else append("Sem hora")
                                        val loan = sess.loanExpiresAt?.toDate()
                                        if (loan != null) append(" · Empréstimo 14d")
                                    }
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (isNudged) {
                                        val gTime = sess.graceDeadlineAt?.toDate()?.let { timeFmt.format(it) } ?: "10m"
                                        Text(
                                            text = if (graceExpired) "Prazo expirado! Pode liberar." else "Cutucado · graça até $gTime",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.statusUrgent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            if (isMine) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (isNudged) {
                                        TextButton(onClick = { onConfirmPlaying(sess) }) { Text("Tô aqui") }
                                    }
                                    OutlinedButton(onClick = { onCheckOut(sess) }) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Liberar")
                                    }
                                }
                            } else {
                                if (isNudged && graceExpired) {
                                    OutlinedButton(onClick = { onCheckOut(sess) }) {
                                        Text("Auto-Liberar")
                                    }
                                } else {
                                    TextButton(onClick = { onNudge(sess) }) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cutucar")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Queue FIFO line if non-empty
        if (slotStatus.waitingQueue.isNotEmpty() || slotStatus.offeredEntry != null) {
            Spacer(Modifier.height(6.dp))
            val names = (listOfNotNull(slotStatus.offeredEntry) + slotStatus.waitingQueue)
                .mapIndexed { idx, q -> "${idx + 1}. ${family.memberSnapshot(q.userId).name}" }
                .joinToString(" → ")
            Text(
                text = "Fila FIFO: $names",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))

        // Action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (mySession == null) {
                if (slotStatus.canCheckInOnline || slotStatus.canCheckInOffline) {
                    Button(
                        onClick = onOpenCheckIn,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("account_checkin_${account.id}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (slotStatus.offeredEntry?.userId == uid) "Assumir Vaga"
                            else if (slotStatus.canCheckInOnline) "Check-in"
                            else "Modo Offline"
                        )
                    }
                }
                if (!slotStatus.canCheckInOnline) {
                    if (myQueueEntry == null) {
                        OutlinedButton(
                            onClick = onJoinQueue,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Queue, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Entrar na Fila")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onCancelQueue(myQueueEntry.id) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sair da Fila")
                        }
                    }
                }
            }
            if (account.ownerId != uid) {
                OutlinedButton(
                    onClick = onRequest2FA,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("2FA")
                }
            }
        }
    }
}

@Composable
private fun CheckInDialog(
    account: SharedAccount,
    games: List<com.example.data.model.CatalogGame>,
    onConfirm: (gameId: String?, gameTitle: String?, durationMinutes: Int?, offlineMode: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(30 to "30 min", 60 to "1h", 120 to "2h", null to "Sem hora")
    var selectedDuration by remember { mutableStateOf<Int?>(60) }
    var customGameTitle by remember { mutableStateOf("") }
    var selectedGameId by remember { mutableStateOf<String?>(null) }
    var offlineMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Check-in · ${account.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Previsão de uso", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (mins, label) ->
                        FilterChip(
                            selected = selectedDuration == mins,
                            onClick = { selectedDuration = mins },
                            label = { Text(label) }
                        )
                    }
                }
                if (games.isNotEmpty()) {
                    Text("Jogo do Catálogo", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        games.forEach { g ->
                            FilterChip(
                                selected = selectedGameId == g.id,
                                onClick = {
                                    selectedGameId = if (selectedGameId == g.id) null else g.id
                                    customGameTitle = if (selectedGameId != null) g.title else ""
                                },
                                label = { Text(g.title) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customGameTitle,
                    onValueChange = {
                        customGameTitle = it.take(120)
                        selectedGameId = null
                    },
                    label = { Text("O que você vai jogar? (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (account.allowOfflineBypass) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = offlineMode, onCheckedChange = { offlineMode = it })
                        Text("Usar Bypass Offline / Modo Avião (não ocupa slot online)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(selectedGameId, customGameTitle.ifBlank { null }, selectedDuration, offlineMode)
            }) { Text("Confirmar Check-in") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun AddAccountDialog(
    family: Family,
    currentUserId: String,
    onConfirm: (String, String, AccountRuleProfile, String, Int, Boolean, String?, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("Steam") }
    var profile by remember { mutableStateOf(AccountRuleProfile.STEAM_FAMILY) }
    var maxSlots by remember { mutableIntStateOf(1) }
    var allowOffline by remember { mutableStateOf(true) }
    var rulesNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Conta Compartilhada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Nome da conta") },
                    placeholder = { Text("Ex: Steam Family Principal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_account_name_input")
                )
                OutlinedTextField(
                    value = platform,
                    onValueChange = { platform = it.take(40) },
                    label = { Text("Plataforma") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Perfil de Concorrência (6 modos)", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountRuleProfile.entries.forEach { p ->
                        FilterChip(
                            selected = profile == p,
                            onClick = {
                                profile = p
                                maxSlots = p.defaultMaxOnline
                                allowOffline = p.defaultOfflineBypass
                                platform = p.shortLabel
                            },
                            label = { Text(p.shortLabel) }
                        )
                    }
                }
                Text(profile.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (profile == AccountRuleProfile.STREAMING_POOL || profile == AccountRuleProfile.STEAM_FAMILY) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Slots online simultâneos:", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { if (maxSlots > 1) maxSlots-- }) { Text("-") }
                        Text("$maxSlots", style = MonoCodeStyle)
                        OutlinedButton(onClick = { if (maxSlots < 10) maxSlots++ }) { Text("+") }
                    }
                }
                OutlinedTextField(
                    value = rulesNote,
                    onValueChange = { rulesNote = it.take(300) },
                    label = { Text("Regra / aviso da conta (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val primaryHolder = if (profile == AccountRuleProfile.PSN_PRIMARY_SECONDARY || profile == AccountRuleProfile.XBOX_HOME_DIRECT) {
                        currentUserId
                    } else null
                    onConfirm(name.trim(), platform.trim(), profile, currentUserId, maxSlots, allowOffline, primaryHolder, "SHARED", rulesNote.ifBlank { null })
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_account_btn")
            ) { Text("Adicionar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
