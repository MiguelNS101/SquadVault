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
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogGame
import com.example.data.model.Family
import com.example.data.model.GameCopy
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.MemberRole
import com.example.data.model.SharedAccount
import com.example.data.remote.SteamOwnedGameDto
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.gameArtPalette
import com.example.ui.components.platformIcon
import com.example.ui.theme.LocalSquadColors

@Composable
fun CatalogScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddGame: (String, List<String>, Int, Boolean, Int, Int, List<GameCopy>, String?) -> Unit,
    onDeleteGame: (CatalogGame) -> Unit = {},
    onSaveProgress: (String, GameStatus, Int, String?, Boolean, GameProgress?) -> Unit,
    onCheckIn: (SharedAccount, String?, String?, Int?, Boolean) -> Unit = { _, _, _, _, _ -> },
    onJoinQueue: (SharedAccount) -> Unit = {},
    onCancelQueue: (String) -> Unit = {},
    onSyncSteam: () -> Unit = {},
    onFetchSteamOwnedGames: suspend (String?) -> Result<List<SteamOwnedGameDto>> = { Result.success(emptyList()) },
    onImportSteamGames: (List<SteamOwnedGameDto>, String?, () -> Unit) -> Unit = { _, _, _ -> },
    onLinkAccountCopy: (CatalogGame, SharedAccount) -> Unit = { _, _ -> }
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var searchQuery by remember { mutableStateOf("") }
    var filterFreeOnly by remember { mutableStateOf(false) }
    var filterCoopOnly by remember { mutableStateOf(false) }
    var showAddGame by remember { mutableStateOf(false) }
    var showRoulette by remember { mutableStateOf(false) }
    var showSteamImport by remember { mutableStateOf(false) }
    var selectedGameId by remember { mutableStateOf<String?>(null) }

    if (family == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.SportsEsports,
                title = "Nenhuma família ativa",
                subtitle = "Crie ou entre em uma família para montar o Catálogo unificado e girar a Roleta do Backlog.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily
            )
        }
        return
    }

    val progressByKey = remember(state.globalGameProgress) {
        state.globalGameProgress.associateBy { it.gameKey }
    }

    val games = remember(
        state.live.games,
        state.live.accounts,
        state.live.activeSessions,
        progressByKey,
        searchQuery,
        filterFreeOnly,
        filterCoopOnly
    ) {
        val q = searchQuery.trim().lowercase()
        state.live.games
            .filter { game ->
                val matchesQuery = q.isEmpty() ||
                    game.title.lowercase().contains(q) ||
                    game.genres.any { it.lowercase().contains(q) }
                val matchesCoop = !filterCoopOnly || game.coop
                val matchesFree = if (!filterFreeOnly) true else {
                    ConcurrencyEngine.evaluateGameCopyAvailability(game, state.live.accounts, state.live.activeSessions).first > 0
                }
                matchesQuery && matchesCoop && matchesFree
            }
            .sortedWith(
                compareBy<CatalogGame> {
                    if (progressByKey[it.gameKey]?.parsedStatus() == GameStatus.JOGANDO) 0 else 1
                }.thenBy { it.title.lowercase() }
            )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search Bar + Inline '+' button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SquadSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Buscar jogo (${state.live.games.size})...",
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showAddGame = true }
                        .testTag("fab_add_game")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Adicionar jogo", modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        // Action & Filter Chips Row: Importar Steam, Livres agora, Co-op, Roleta
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Prominent Steam Library Import chip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF66C0F4).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color(0xFF66C0F4).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showSteamImport = true }
                        .testTag("catalog_import_steam_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.isSyncingSteam) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color(0xFF66C0F4), modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "Importar Steam",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                CatalogChip(
                    label = "Livres agora",
                    icon = Icons.Rounded.CheckCircle,
                    selected = filterFreeOnly,
                    accent = ext.statusAvailable,
                    onClick = { filterFreeOnly = !filterFreeOnly }
                )
                CatalogChip(
                    label = "Co-op",
                    icon = Icons.Rounded.Group,
                    selected = filterCoopOnly,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { filterCoopOnly = !filterCoopOnly }
                )
                // Highlighted Roleta chip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = state.live.games.isNotEmpty()) { showRoulette = true }
                        .testTag("backlog_roulette_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Roleta",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (games.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyModuleState(
                        icon = Icons.Rounded.SportsEsports,
                        title = if (searchQuery.isNotBlank() || filterCoopOnly || filterFreeOnly) "Nenhum jogo encontrado" else "Catálogo vazio",
                        subtitle = "Adicione jogos manualmente ou importe direto da sua biblioteca Steam com capa oficial.",
                        actionLabel = "Adicionar Jogo",
                        onAction = { showAddGame = true }
                    )
                    if (searchQuery.isBlank() && !filterCoopOnly && !filterFreeOnly) {
                        OutlinedButton(
                            onClick = { showSteamImport = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF66C0F4).copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("catalog_empty_import_steam_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = Color(0xFF66C0F4),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Importar Biblioteca da Steam", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            items(games, key = { it.id }) { game ->
                CatalogBannerCard(
                    game = game,
                    state = state,
                    family = family,
                    myProgress = progressByKey[game.gameKey],
                    onClick = { selectedGameId = game.id }
                )
            }
        }
    }

    if (showAddGame) {
        AddCatalogGameDialog(
            state = state,
            onConfirm = { title, genres, year, coop, maxP, hrs, copies, coverUrl ->
                onAddGame(title, genres, year, coop, maxP, hrs, copies, coverUrl)
                showAddGame = false
            },
            onDismiss = { showAddGame = false }
        )
    }

    val selectedGame = selectedGameId?.let { id -> state.live.games.firstOrNull { it.id == id } }
    selectedGame?.let { game ->
        val existing = progressByKey[game.gameKey]
        val canDelete = family.roleFor(state.currentUserId) == MemberRole.ADMIN || game.createdByUid == state.currentUserId
        GameDetailBottomSheet(
            game = game,
            state = state,
            family = family,
            existingProgress = existing,
            canDelete = canDelete,
            onDeleteGame = {
                onDeleteGame(game)
                selectedGameId = null
            },
            onSaveProgress = { status, rating, review, wantCoop ->
                onSaveProgress(game.title, status, rating, review, wantCoop, existing)
                selectedGameId = null
            },
            onCheckInAccount = { account, offline ->
                onCheckIn(account, game.id, game.title, 60, offline)
                selectedGameId = null
            },
            onJoinQueue = { account ->
                onJoinQueue(account)
            },
            onCancelQueue = { entryId ->
                onCancelQueue(entryId)
            },
            onLinkAccountCopy = { account ->
                onLinkAccountCopy(game, account)
            },
            onDismiss = { selectedGameId = null }
        )
    }

    if (showRoulette) {
        BacklogRouletteDialog(
            games = state.live.games,
            progressByKey = progressByKey,
            onDismiss = { showRoulette = false }
        )
    }

    if (showSteamImport) {
        SteamLibraryImportSheet(
            state = state,
            onFetchOwnedGames = onFetchSteamOwnedGames,
            onImportGames = onImportSteamGames,
            onSyncRecentHours = onSyncSteam,
            onDismiss = { showSteamImport = false }
        )
    }
}

@Composable
private fun CatalogChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else ext.cardBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CatalogBannerCard(
    game: CatalogGame,
    state: SquadVaultUiState,
    family: Family,
    myProgress: GameProgress?,
    onClick: () -> Unit
) {
    val ext = LocalSquadColors.current
    val palette = remember(game.title) { gameArtPalette(game.title) }
    val copies = remember(game) { game.parsedCopies() }
    val linkedAccounts = remember(copies, state.live.accounts) {
        copies.mapNotNull { copy ->
            state.live.accounts.firstOrNull { it.id == copy.accountId }
        }.distinctBy { it.id }
    }
    val (freeSeats, totalSeats) = remember(game, state.live.accounts, state.live.activeSessions) {
        ConcurrencyEngine.evaluateGameCopyAvailability(game, state.live.accounts, state.live.activeSessions)
    }
    val anyOfflineAllowed = linkedAccounts.any { it.allowOfflineBypass }

    val availColor = when {
        totalSeats == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        freeSeats > 0 -> ext.statusAvailable
        anyOfflineAllowed -> ext.statusOffline
        else -> ext.statusInUse
    }
    val availText = when {
        totalSeats == 0 -> "Sem cópia"
        freeSeats > 0 -> "Livre agora"
        anyOfflineAllowed -> "Com fila · Offline OK"
        else -> "Com fila"
    }

    val ownerIds = remember(linkedAccounts) { linkedAccounts.map { it.ownerId }.distinct().take(3) }
    val isPlaying = myProgress?.parsedStatus() == GameStatus.JOGANDO

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isPlaying) 1.5.dp else 1.dp,
            color = if (isPlaying) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else ext.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("catalog_game_card_${game.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cover Artwork / Gradient Banner Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
            ) {
                GameCoverArtwork(
                    title = game.title,
                    coverUrl = game.coverUrl,
                    showBottomScrim = true,
                    watermarkSize = 96.dp,
                    watermarkAlignment = Alignment.CenterEnd,
                    modifier = Modifier.matchParentSize()
                )

                // Top-left Availability Pill + Top-right User Status Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.52f),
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

                    val st = myProgress?.parsedStatus()
                    if (st != null && st != GameStatus.BACKLOG) {
                        val badgeColor = when (st) {
                            GameStatus.PLATINADO -> Color(0xFFF2C94C)
                            GameStatus.ZERADO -> ext.statusAvailable
                            GameStatus.JOGANDO -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = when (st) {
                                        GameStatus.PLATINADO -> Icons.Rounded.EmojiEvents
                                        GameStatus.ZERADO -> Icons.Rounded.CheckCircle
                                        else -> Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = st.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeColor
                                )
                            }
                        }
                    }
                }

                // Bottom-left Title & Genres/Year
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (game.genres.isNotEmpty()) append(game.genres.joinToString(" · "))
                        if (game.releaseYear > 0) {
                            if (isNotEmpty()) append(" · ")
                            append(game.releaseYear)
                        }
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Lower Card Details
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (game.coop) {
                    Text(
                        text = buildString {
                            append("Co-op até ${game.maxCoopPlayers}p")
                            if (myProgress?.wantCoop == true) append(" · Você quer jogar em squad")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (linkedAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        linkedAccounts.forEach { acc ->
                            val eval = ConcurrencyEngine.evaluateAccount(
                                account = acc,
                                sessions = state.live.activeSessions,
                                queueEntries = state.live.queueEntries,
                                currentUserId = state.currentUserId
                            )
                            val dotColor = if (eval.canCheckInOnline) ext.statusAvailable else ext.statusInUse
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, ext.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = platformIcon(acc.parsedProfile()),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = acc.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if ((myProgress?.rating ?: 0) > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF2C94C), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "${myProgress?.rating}.0",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (game.estimatedHours > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                Text(
                                    text = "~${game.estimatedHours}h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ownerIds.forEach { uid ->
                            val member = family.memberSnapshot(uid)
                            PlayerAvatar(member.name, member.avatarColorHex, size = 22.dp)
                        }
                    }
                }
            }
        }
    }
}
