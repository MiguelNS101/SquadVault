package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogGame
import com.example.data.model.Family
import com.example.data.model.GameCopy
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.SharedAccount
import com.example.data.model.canonicalCatalogMergeKey
import com.example.data.remote.GameInsightsClient
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.GameDatabaseSearchSection
import com.example.ui.components.GameInsightsSection
import com.example.ui.components.MemberStatusPill
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.gameArtPalette
import com.example.ui.components.platformIcon
import com.example.ui.theme.LocalSquadColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameDetailBottomSheet(
    game: CatalogGame,
    state: SquadVaultUiState,
    family: Family,
    existingProgress: GameProgress?,
    canDelete: Boolean = false,
    onDeleteGame: () -> Unit = {},
    onSaveProgress: (GameStatus, Int, String?, Boolean) -> Unit,
    onCheckInAccount: (SharedAccount, Boolean) -> Unit,
    onJoinQueue: (SharedAccount) -> Unit,
    onCancelQueue: (String) -> Unit,
    onLinkAccountCopy: (SharedAccount) -> Unit = {},
    onDismiss: () -> Unit
) {
    val ext = LocalSquadColors.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = remember(game.title) { gameArtPalette(game.title) }
    val copies = remember(game) { game.parsedCopies() }
    val linkedAccounts = remember(copies, state.live.accounts) {
        copies.mapNotNull { copy ->
            state.live.accounts.firstOrNull { it.id == copy.accountId }?.let { acc -> copy to acc }
        }
    }
    val (freeSeats, totalSeats) = remember(game, state.live.accounts, state.live.activeSessions) {
        ConcurrencyEngine.evaluateGameCopyAvailability(game, state.live.accounts, state.live.activeSessions)
    }
    val anyOfflineAllowed = linkedAccounts.any { (_, acc) -> acc.allowOfflineBypass }

    var status by remember(existingProgress) {
        mutableStateOf(existingProgress?.parsedStatus() ?: GameStatus.BACKLOG)
    }
    var rating by remember(existingProgress) { mutableIntStateOf(existingProgress?.rating ?: 0) }
    var review by remember(existingProgress) { mutableStateOf(existingProgress?.review.orEmpty()) }
    var wantCoop by remember(existingProgress) { mutableStateOf(existingProgress?.wantCoop ?: false) }

    val meSnapshot = family.memberSnapshot(state.currentUserId)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cover artwork / gradient banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                GameCoverArtwork(
                    title = game.title,
                    coverUrl = game.coverUrl,
                    showBottomScrim = true,
                    watermarkSize = 110.dp,
                    watermarkAlignment = Alignment.CenterEnd,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .align(Alignment.TopStart)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val availColor = when {
                            freeSeats > 0 -> ext.statusAvailable
                            anyOfflineAllowed -> ext.statusOffline
                            else -> ext.statusInUse
                        }
                        val availText = when {
                            totalSeats == 0 -> "Sem cópia vinculada"
                            totalSeats == 1 && freeSeats > 0 -> "Livre agora · 1 cópia"
                            totalSeats > 1 && freeSeats == totalSeats -> "Livre agora · $totalSeats cópias"
                            totalSeats > 1 && freeSeats > 0 -> "$freeSeats/$totalSeats cópias livres"
                            anyOfflineAllowed -> if (totalSeats > 1) "Com fila ($totalSeats cópias) · Offline OK" else "Com fila · Offline OK"
                            else -> if (totalSeats > 1) "Com fila · $totalSeats cópias" else "Com fila"
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, availColor.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(availColor))
                                Text(
                                    text = availText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = availColor
                                )
                            }
                        }

                        if (game.coop) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = "Co-op ${game.maxCoopPlayers}p",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (game.genres.isNotEmpty()) {
                            Text(
                                text = game.genres.joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                            Text("·", color = Color.White.copy(alpha = 0.6f))
                        }
                        Text(
                            text = "${game.releaseYear}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        if (game.estimatedHours > 0) {
                            Text("·", color = Color.White.copy(alpha = 0.6f))
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(13.dp))
                            Text(
                                text = "~${game.estimatedHours}h",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Live Steam Players, IGDB Time-to-Beat & ITAD Price History
            val inferredPlatform = remember(linkedAccounts) {
                val platforms = linkedAccounts.map { it.second.platform }
                val hasPc = platforms.any { p ->
                    p.contains("steam", ignoreCase = true) || p.contains("pc", ignoreCase = true)
                }
                if (platforms.isNotEmpty() && !hasPc) platforms.first() else null
            }
            GameInsightsSection(
                title = game.title,
                platform = inferredPlatform
            )

            // ONDE JOGAR AGORA + RESUMO POR PLATAFORMA
            val platformCounts = remember(copies, state.live.accounts) {
                val map = LinkedHashMap<String, Int>()
                copies.forEach { copy ->
                    val acc = state.live.accounts.firstOrNull { it.id == copy.accountId }
                    val label = (acc?.platform?.takeIf { it.isNotBlank() } ?: copy.platform).trim().ifBlank { "Steam" }
                    map[label] = (map[label] ?: 0) + copy.seats.coerceAtLeast(1)
                }
                map
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (totalSeats > 0) "CÓPIAS NA FAMÍLIA ($totalSeats) · ONDE JOGAR" else "ONDE JOGAR AGORA",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (platformCounts.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        platformCounts.forEach { (platformLabel, count) ->
                            val accent = catalogPlatformAccentColor(platformLabel, MaterialTheme.colorScheme.primary)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
                            ) {
                                Text(
                                    text = "${count}× $platformLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (linkedAccounts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nenhuma conta vinculada a este jogo ainda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                linkedAccounts.forEach { (copy, account) ->
                    val eval = remember(account, state.live.activeSessions, state.live.queueEntries, state.currentUserId) {
                        ConcurrencyEngine.evaluateAccount(
                            account = account,
                            sessions = state.live.activeSessions,
                            queueEntries = state.live.queueEntries,
                            currentUserId = state.currentUserId
                        )
                    }
                    val owner = family.memberSnapshot(account.ownerId)
                    val copyPlatform = account.platform.trim().ifBlank { copy.platform.trim().ifBlank { "Steam" } }
                    val platformAccent = catalogPlatformAccentColor(copyPlatform, MaterialTheme.colorScheme.primary)
                    val myQueueIdx = eval.waitingQueue.indexOfFirst { it.userId == state.currentUserId }
                    val myQueueEntry = if (myQueueIdx >= 0) eval.waitingQueue[myQueueIdx] else null
                    val currentPlayerName = eval.activeOnlineSessions.firstOrNull()?.let {
                        family.memberSnapshot(it.userId).name.substringBefore(" ")
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    PlayerAvatar(owner.name, owner.avatarColorHex, size = 34.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = account.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = platformAccent.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, platformAccent.copy(alpha = 0.45f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = platformIcon(account.parsedProfile()),
                                                        contentDescription = copyPlatform,
                                                        tint = platformAccent,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = copyPlatform,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = platformAccent
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${owner.name.substringBefore(" ")} · ${copy.seats} cópia(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                val pillColor = if (eval.canCheckInOnline) ext.statusAvailable else ext.statusInUse
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = pillColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(pillColor))
                                        Text(
                                            text = if (eval.canCheckInOnline) "Livre" else "Ocupado",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = pillColor
                                        )
                                    }
                                }
                            }

                            if (currentPlayerName != null) {
                                Text(
                                    text = "Em uso por: $currentPlayerName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            when {
                                eval.canCheckInOnline -> {
                                    Button(
                                        onClick = { onCheckInAccount(account, false) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("detail_checkin_${account.id}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Usar Agora", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                myQueueEntry != null -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Você é o #${myQueueIdx + 1} na fila desta conta",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ext.statusInUse
                                        )
                                        TextButton(
                                            onClick = { onCancelQueue(myQueueEntry.id) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, tint = ext.statusUrgent, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Sair da Fila", color = ext.statusUrgent)
                                        }
                                    }
                                }
                                else -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onJoinQueue(account) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, ext.statusInUse.copy(alpha = 0.6f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = ext.statusInUse.copy(alpha = 0.12f),
                                                contentColor = ext.statusInUse
                                            ),
                                            modifier = Modifier.weight(1f).testTag("detail_queue_${account.id}")
                                        ) {
                                            Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Entrar na Fila (${eval.waitingQueue.size})")
                                        }
                                        if (eval.canCheckInOffline) {
                                            OutlinedButton(
                                                onClick = { onCheckInAccount(account, true) },
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, ext.statusOffline.copy(alpha = 0.55f)),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.statusOffline),
                                                modifier = Modifier.testTag("detail_offline_${account.id}")
                                            ) {
                                                Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Offline")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Allow current user to link their own unlinked account(s) to this game in 1 tap
            val myUnlinkedAccounts = remember(state.live.accounts, copies, state.currentUserId) {
                val linkedIds = copies.map { it.accountId }.toSet()
                state.live.accounts.filter { it.ownerId == state.currentUserId && it.id !in linkedIds }
            }
            if (myUnlinkedAccounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    myUnlinkedAccounts.forEach { myAcc ->
                        OutlinedButton(
                            onClick = { onLinkAccountCopy(myAcc) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_link_own_account_${myAcc.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Tenho este jogo · Vincular ${myAcc.name} (${myAcc.platform})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val gameMergeKey = remember(game.title, game.gameKey) {
                canonicalCatalogMergeKey(game.title.ifBlank { game.gameKey })
            }
            val familyStatuses = remember(state.live.memberGameProgress, gameMergeKey, state.currentUserId) {
                state.live.memberGameProgress
                    .filter { mp ->
                        val mpKey = canonicalCatalogMergeKey(mp.title.ifBlank { mp.gameKey })
                        mpKey == gameMergeKey && mp.parsedStatus() != GameStatus.BACKLOG
                    }
                    .sortedBy { if (it.userId == state.currentUserId) 0 else 1 }
            }
            if (familyStatuses.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STATUS NA FAMÍLIA",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        familyStatuses.forEach { mp ->
                            val member = family.memberSnapshot(mp.userId)
                            MemberStatusPill(
                                memberName = member.name,
                                colorHex = member.avatarColorHex,
                                status = mp.parsedStatus(),
                                rating = mp.rating,
                                isMe = mp.userId == state.currentUserId
                            )
                        }
                    }
                }
            }

            // MEU PROGRESSO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerAvatar(meSnapshot.name, meSnapshot.avatarColorHex, size = 24.dp)
                    Text(
                        text = "MEU PROGRESSO (${meSnapshot.name.substringBefore(" ").uppercase()})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        status = GameStatus.BACKLOG
                        rating = 0
                        review = ""
                        wantCoop = false
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Limpar", style = MaterialTheme.typography.labelMedium)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GameStatus.entries.forEach { st ->
                    val selected = status == st
                    val accent = when (st) {
                        GameStatus.PLATINADO -> Color(0xFFF2C94C)
                        GameStatus.ZERADO -> ext.statusAvailable
                        GameStatus.JOGANDO -> MaterialTheme.colorScheme.primary
                        GameStatus.BACKLOG -> MaterialTheme.colorScheme.onSurfaceVariant
                        GameStatus.DROPADO -> ext.statusUrgent
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.7f) else ext.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { status = st }
                            .testTag("progress_status_${st.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = statusIcon(st),
                                contentDescription = null,
                                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Star Rating Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (rating > 0) "Sua nota: $rating/5" else "Toque para avaliar",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Nota $star",
                                tint = if (star <= rating) Color(0xFFF2C94C) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { rating = if (rating == star) 0 else star }
                                    .padding(2.dp)
                            )
                        }
                    }
                }
            }

            if (game.coop) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Quero jogar em Co-op", style = MaterialTheme.typography.labelLarge)
                            Text("Sinaliza para a família que você topa squad", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = wantCoop, onCheckedChange = { wantCoop = it })
                    }
                }
            }

            OutlinedTextField(
                value = review,
                onValueChange = { review = it.take(240) },
                label = { Text("Mini-review para a Família (${review.length}/240)") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSaveProgress(status, rating, review.ifBlank { null }, wantCoop)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_progress_btn")
            ) {
                Text("Salvar Progresso Global", fontWeight = FontWeight.Bold)
            }

            if (canDelete) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ext.statusUrgent.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.statusUrgent),
                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("delete_catalog_game_btn")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Excluir do Catálogo", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Excluir jogo do catálogo?") },
            text = {
                Text("Tem certeza que deseja remover \"${game.title}\" do catálogo da família? Seu progresso pessoal salvo na conta continuará preservado.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteGame()
                    }
                ) {
                    Text("Excluir", color = ext.statusUrgent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

private fun statusIcon(status: GameStatus): ImageVector = when (status) {
    GameStatus.JOGANDO -> Icons.Rounded.PlayArrow
    GameStatus.ZERADO -> Icons.Rounded.CheckCircle
    GameStatus.PLATINADO -> Icons.Rounded.EmojiEvents
    GameStatus.BACKLOG -> Icons.Rounded.Bookmark
    GameStatus.DROPADO -> Icons.Rounded.DoNotDisturbOn
}

@Composable
fun AddCatalogGameDialog(
    state: SquadVaultUiState,
    onConfirm: (String, List<String>, Int, Boolean, Int, Int, List<GameCopy>, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentYear = remember { java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) }
    var title by remember { mutableStateOf("") }
    var genreInput by remember { mutableStateOf("") }
    var releaseYear by remember { mutableIntStateOf(currentYear) }
    var hoursInput by remember { mutableStateOf("") }
    var coop by remember { mutableStateOf(false) }
    var maxCoop by remember { mutableIntStateOf(4) }
    var coverUrl by remember { mutableStateOf<String?>(null) }
    val myAccounts = remember(state.live.accounts, state.currentUserId) {
        state.live.accounts.filter { it.ownerId == state.currentUserId }
    }
    var selectedAccountId by remember(myAccounts) {
        mutableStateOf(myAccounts.firstOrNull()?.id.orEmpty())
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Adicionar Jogo ao Catálogo",
        subtitle = "Busque na Steam, Switch, Xbox ou PSN para puxar capa e dados",
        icon = Icons.Rounded.SportsEsports,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    val acc = myAccounts.firstOrNull { it.id == selectedAccountId }
                    val copies = if (acc != null) {
                        listOf(GameCopy(acc.id, acc.platform, 1))
                    } else emptyList()
                    onConfirm(
                        title.trim(),
                        genreInput.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        releaseYear,
                        coop,
                        if (coop) maxCoop else 1,
                        hoursInput.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        copies,
                        coverUrl
                    )
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Salvar no Catálogo") }
        }
    ) {
        GameDatabaseSearchSection(
            selectedCoverUrl = coverUrl,
            selectedTitlePreview = title,
            onClearCover = { coverUrl = null },
            onSelectResult = { res, details ->
                title = res.title.take(120)
                coverUrl = details?.coverUrl ?: res.coverUrl.ifBlank { null }
                val fetchedGenres = details?.genres?.takeIf { it.isNotEmpty() } ?: res.prefilledGenres
                genreInput = fetchedGenres.take(2).joinToString(", ")
                releaseYear = details?.releaseYear ?: res.prefilledYear ?: currentYear
                coop = details?.coop ?: res.prefilledCoop
                val initialHours = res.prefilledHours?.takeIf { it > 0 }
                hoursInput = initialHours?.toString().orEmpty()
                if (initialHours == null) {
                    val selectedTitle = res.title
                    scope.launch {
                        val insights = GameInsightsClient.fetchInsights(
                            title = selectedTitle,
                            platform = res.sourcePlatform,
                            steamAppId = res.steamAppId ?: res.appId.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                        ).getOrNull()
                        val igdbHours = insights?.timeToBeat?.normallyHours
                            ?: insights?.timeToBeat?.hastilyHours
                        if (igdbHours != null && igdbHours > 0.0 && title == selectedTitle.take(120) && hoursInput.isBlank()) {
                            hoursInput = igdbHours.roundToInt().coerceAtLeast(1).toString()
                        }
                    }
                }
            }
        )
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(120) },
            label = { Text("Título do jogo") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = genreInput,
                onValueChange = { genreInput = it.take(40) },
                label = { Text("Gênero (opc.)") },
                placeholder = { Text("Ex: Ação, RPG") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = hoursInput,
                onValueChange = { hoursInput = it.filter(Char::isDigit).take(4) },
                label = { Text("Horas (opc.)") },
                placeholder = { Text("—") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.width(108.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = coop, onCheckedChange = { coop = it })
            Text("Suporta Co-op (até $maxCoop jogadores)", style = MaterialTheme.typography.bodySmall)
        }
        if (myAccounts.isNotEmpty()) {
            Text("Sua conta onde está a cópia", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                myAccounts.forEach { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
                FilterChip(
                    selected = selectedAccountId.isEmpty(),
                    onClick = { selectedAccountId = "" },
                    label = { Text("Sem vínculo") }
                )
            }
        }
    }
}

@Composable
fun BacklogRouletteDialog(
    games: List<CatalogGame>,
    progressByKey: Map<String, GameProgress>,
    onDismiss: () -> Unit
) {
    var coopOnly by remember { mutableStateOf(false) }
    var backlogOnly by remember { mutableStateOf(false) }
    var maxHours by remember { mutableIntStateOf(60) }
    var picked by remember { mutableStateOf<CatalogGame?>(null) }

    val candidates = remember(games, progressByKey, coopOnly, backlogOnly, maxHours) {
        games.filter { g ->
            val st = progressByKey[g.gameKey]?.parsedStatus() ?: GameStatus.BACKLOG
            (!coopOnly || g.coop) &&
                (!backlogOnly || st == GameStatus.BACKLOG) &&
                (g.estimatedHours <= 0 || g.estimatedHours <= maxHours)
        }
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Roleta do Backlog",
        subtitle = "Sem ideia do que jogar? Deixe o SquadVault sortear",
        icon = Icons.Rounded.Casino,
        footer = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
            Button(
                onClick = { picked = candidates.randomOrNull() },
                enabled = candidates.isNotEmpty(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Girar Roleta!") }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = backlogOnly, onClick = { backlogOnly = !backlogOnly }, label = { Text("Só Backlog") })
            FilterChip(selected = coopOnly, onClick = { coopOnly = !coopOnly }, label = { Text("Só Co-op") })
        }
        Text("Duração máxima: até ${maxHours}h", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15, 30, 60, 200).forEach { h ->
                FilterChip(
                    selected = maxHours == h,
                    onClick = { maxHours = h },
                    label = { Text(if (h == 200) "Qualquer" else "${h}h") }
                )
            }
        }
        Text("${candidates.size} jogo(s) elegível(is)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        picked?.let { win ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GameCoverArtwork(
                        title = win.title,
                        coverUrl = win.coverUrl,
                        watermarkSize = 24.dp,
                        modifier = Modifier
                            .width(88.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sorteado!", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(win.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val metaLine = buildList {
                            if (win.estimatedHours > 0) add("~${win.estimatedHours}h")
                            if (win.genres.isNotEmpty()) add(win.genres.joinToString(", "))
                        }.joinToString(" · ")
                        if (metaLine.isNotBlank()) {
                            Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
