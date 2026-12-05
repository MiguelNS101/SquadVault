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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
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
import com.example.data.model.MemberGameProgress
import com.example.data.model.MemberRole
import com.example.data.model.SharedAccount
import com.example.data.model.canonicalCatalogMergeKey
import com.example.data.model.consolidateCatalogGames
import com.example.data.model.countCatalogDuplicates
import com.example.data.remote.SteamOwnedGameDto
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.MemberStatusPill
import com.example.ui.components.PlayerColorBadge
import com.example.ui.components.PlayerFilterBar
import com.example.ui.components.PlayerScopeFilter
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.gameArtPalette
import com.example.ui.components.platformIcon
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor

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
    onLinkAccountCopy: (CatalogGame, SharedAccount) -> Unit = { _, _ -> },
    onDeduplicateCatalog: () -> Unit = {}
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var searchQuery by remember { mutableStateOf("") }
    var playerScope by remember { mutableStateOf<PlayerScopeFilter>(PlayerScopeFilter.All) }
    var statusFilter by remember { mutableStateOf<GameStatus?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var filterFreeOnly by remember { mutableStateOf(false) }
    var filterCoopOnly by remember { mutableStateOf(false) }
    var showAddGame by remember { mutableStateOf(false) }
    var showRoulette by remember { mutableStateOf(false) }
    var showSteamImport by remember { mutableStateOf(false) }
    var selectedGameMergeKey by remember { mutableStateOf<String?>(null) }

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

    // Unified family progress grouped by canonical merge key (includes my global progress fallback)
    val familyProgressByMergeKey = remember(
        state.live.memberGameProgress,
        state.globalGameProgress,
        state.currentUserId
    ) {
        val grouped = LinkedHashMap<String, MutableMap<String, MemberGameProgress>>()
        state.live.memberGameProgress.forEach { mp ->
            val mk = canonicalCatalogMergeKey(mp.title.ifBlank { mp.gameKey })
            if (mk.isNotBlank()) {
                grouped.getOrPut(mk) { LinkedHashMap() }[mp.userId] = mp
            }
        }
        state.globalGameProgress.forEach { gp ->
            val mk = canonicalCatalogMergeKey(gp.title.ifBlank { gp.gameKey })
            if (mk.isNotBlank()) {
                val perUser = grouped.getOrPut(mk) { LinkedHashMap() }
                if (!perUser.containsKey(state.currentUserId)) {
                    perUser[state.currentUserId] = MemberGameProgress(
                        id = "${state.currentUserId}_${gp.gameKey}",
                        userId = state.currentUserId,
                        gameKey = gp.gameKey,
                        title = gp.title,
                        status = gp.status,
                        rating = gp.rating,
                        wantCoop = gp.wantCoop
                    )
                }
            }
        }
        grouped.mapValues { (_, map) -> map.values.toList() }
    }

    val consolidatedGames = remember(state.live.games) {
        consolidateCatalogGames(state.live.games)
    }
    val duplicateCount = remember(state.live.games) {
        countCatalogDuplicates(state.live.games)
    }

    val accountById = remember(state.live.accounts) {
        state.live.accounts.associateBy { it.id }
    }

    // Available genre & platform tags sorted by frequency
    val availableTags = remember(consolidatedGames, accountById) {
        val counts = LinkedHashMap<String, Int>()
        consolidatedGames.forEach { game ->
            game.genres.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotBlank()) counts[clean] = (counts[clean] ?: 0) + 1
            }
            game.parsedCopies().forEach { copy ->
                val plat = (accountById[copy.accountId]?.platform?.takeIf { it.isNotBlank() } ?: copy.platform).trim()
                if (plat.isNotBlank()) counts[plat] = (counts[plat] ?: 0) + 1
            }
        }
        counts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(18)
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        playerScope != PlayerScopeFilter.All ||
        statusFilter != null ||
        selectedTag != null ||
        filterFreeOnly ||
        filterCoopOnly

    val games = remember(
        consolidatedGames,
        accountById,
        state.live.accounts,
        state.live.activeSessions,
        familyProgressByMergeKey,
        family,
        state.currentUserId,
        searchQuery,
        playerScope,
        statusFilter,
        selectedTag,
        filterFreeOnly,
        filterCoopOnly
    ) {
        val q = searchQuery.trim().lowercase()
        val tagLower = selectedTag?.trim()?.lowercase()
        consolidatedGames
            .filter { game ->
                val mergeKey = canonicalCatalogMergeKey(game.title.ifBlank { game.gameKey })
                val copies = game.parsedCopies()
                val linkedAccounts = copies.mapNotNull { accountById[it.accountId] }.distinctBy { it.id }
                val ownerIds = linkedAccounts.map { it.ownerId }.toSet()
                val memberStatuses = familyProgressByMergeKey[mergeKey].orEmpty()
                val activeStatuses = memberStatuses.filter {
                    val st = it.parsedStatus()
                    st == GameStatus.JOGANDO || st == GameStatus.ZERADO || st == GameStatus.PLATINADO
                }

                // Text search: title, genres, platforms, account names, owner names, and friends who played
                val matchesQuery = if (q.isEmpty()) {
                    true
                } else {
                    val memberIdsInGame = (ownerIds + activeStatuses.map { it.userId })
                    val memberNamesMatch = memberIdsInGame.any { uid ->
                        family.memberSnapshot(uid).name.lowercase().contains(q)
                    }
                    game.title.lowercase().contains(q) ||
                        game.genres.any { it.lowercase().contains(q) } ||
                        copies.any { it.platform.lowercase().contains(q) } ||
                        linkedAccounts.any {
                            it.name.lowercase().contains(q) || it.platform.lowercase().contains(q)
                        } ||
                        memberNamesMatch
                }

                // Genre / platform tag filter
                val matchesTag = if (tagLower.isNullOrEmpty()) {
                    true
                } else {
                    game.genres.any { it.trim().equals(tagLower, ignoreCase = true) } ||
                        copies.any { copy ->
                            val plat = (accountById[copy.accountId]?.platform?.takeIf { it.isNotBlank() } ?: copy.platform).trim()
                            plat.equals(tagLower, ignoreCase = true)
                        }
                }

                // Player scope + Status combination
                val matchesPlayerAndStatus = if (statusFilter != null) {
                    val matchingByStatus = memberStatuses.filter { it.parsedStatus() == statusFilter }
                    when (val scope = playerScope) {
                        PlayerScopeFilter.All -> matchingByStatus.isNotEmpty()
                        PlayerScopeFilter.Mine -> matchingByStatus.any { it.userId == state.currentUserId }
                        PlayerScopeFilter.Friends -> matchingByStatus.any { it.userId != state.currentUserId }
                        is PlayerScopeFilter.Specific -> matchingByStatus.any { it.userId == scope.uid }
                    }
                } else {
                    when (val scope = playerScope) {
                        PlayerScopeFilter.All -> true
                        PlayerScopeFilter.Mine ->
                            ownerIds.contains(state.currentUserId) ||
                                activeStatuses.any { it.userId == state.currentUserId }
                        PlayerScopeFilter.Friends ->
                            ownerIds.any { it != state.currentUserId } ||
                                activeStatuses.any { it.userId != state.currentUserId }
                        is PlayerScopeFilter.Specific ->
                            ownerIds.contains(scope.uid) ||
                                activeStatuses.any { it.userId == scope.uid }
                    }
                }

                val matchesCoop = !filterCoopOnly || game.coop
                val matchesFree = if (!filterFreeOnly) true else {
                    ConcurrencyEngine.evaluateGameCopyAvailability(game, state.live.accounts, state.live.activeSessions).first > 0
                }
                matchesQuery && matchesTag && matchesPlayerAndStatus && matchesCoop && matchesFree
            }
            .sortedBy { it.title.lowercase() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    placeholder = "Buscar jogo, gênero, tag ou amigo (${consolidatedGames.size})...",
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

        // Player Scope & Friend Color Filter Bar
        item {
            PlayerFilterBar(
                family = family,
                currentUserId = state.currentUserId,
                selected = playerScope,
                onSelect = { playerScope = it }
            )
        }

        // Status & Utility Filter Chips Row: Jogando, Zerados, Platinados, Livres agora, Co-op, Importar Steam, Roleta
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CatalogChip(
                    label = "Jogando",
                    icon = Icons.Rounded.PlayArrow,
                    selected = statusFilter == GameStatus.JOGANDO,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = {
                        statusFilter = if (statusFilter == GameStatus.JOGANDO) null else GameStatus.JOGANDO
                    }
                )
                CatalogChip(
                    label = "Zerados",
                    icon = Icons.Rounded.CheckCircle,
                    selected = statusFilter == GameStatus.ZERADO,
                    accent = ext.statusAvailable,
                    onClick = {
                        statusFilter = if (statusFilter == GameStatus.ZERADO) null else GameStatus.ZERADO
                    }
                )
                CatalogChip(
                    label = "Platinados",
                    icon = Icons.Rounded.EmojiEvents,
                    selected = statusFilter == GameStatus.PLATINADO,
                    accent = Color(0xFFF2C94C),
                    onClick = {
                        statusFilter = if (statusFilter == GameStatus.PLATINADO) null else GameStatus.PLATINADO
                    }
                )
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
                // Steam Library Import chip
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
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (state.isSyncingSteam) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color(0xFF66C0F4), modifier = Modifier.size(15.dp))
                        }
                        Text(
                            text = "Steam",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                // Highlighted Roleta chip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = consolidatedGames.isNotEmpty()) { showRoulette = true }
                        .testTag("backlog_roulette_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Roleta",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Genre & Platform Tag Chips Row
        if (availableTags.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalOffer,
                        contentDescription = "Tags e gêneros",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    availableTags.forEach { tag ->
                        val isSelected = selectedTag.equals(tag, ignoreCase = true)
                        val tagColor = catalogPlatformAccentColor(tag, MaterialTheme.colorScheme.primary)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelected) tagColor.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) tagColor.copy(alpha = 0.75f) else ext.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedTag = if (isSelected) null else tag }
                                .testTag("catalog_tag_${tag.lowercase()}")
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) tagColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Active Filter Summary + Quick Clear
        if (hasActiveFilters) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${games.size} de ${consolidatedGames.size} jogo(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                searchQuery = ""
                                playerScope = PlayerScopeFilter.All
                                statusFilter = null
                                selectedTag = null
                                filterFreeOnly = false
                                filterCoopOnly = false
                            }
                            .testTag("catalog_clear_filters_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text(
                                text = "Limpar filtros",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (duplicateCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MergeType,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$duplicateCount duplicado(s) no banco",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Já unificamos na tela. Toque para limpar permanentemente no banco.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onDeduplicateCatalog,
                            enabled = !state.isSyncingSteam,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("catalog_deduplicate_btn")
                        ) {
                            Text(
                                text = if (state.isSyncingSteam) "..." else "Unificar",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (games.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyModuleState(
                        icon = Icons.Rounded.SportsEsports,
                        title = if (hasActiveFilters) "Nenhum jogo encontrado" else "Catálogo vazio",
                        subtitle = if (hasActiveFilters) {
                            "Nenhum jogo corresponde aos filtros selecionados. Tente ajustar jogador, status ou tag."
                        } else {
                            "Adicione jogos manualmente ou importe direto da sua biblioteca Steam com capa oficial."
                        },
                        actionLabel = if (hasActiveFilters) "Limpar Filtros" else "Adicionar Jogo",
                        onAction = {
                            if (hasActiveFilters) {
                                searchQuery = ""
                                playerScope = PlayerScopeFilter.All
                                statusFilter = null
                                selectedTag = null
                                filterFreeOnly = false
                                filterCoopOnly = false
                            } else {
                                showAddGame = true
                            }
                        }
                    )
                    if (!hasActiveFilters) {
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
            items(games, key = { canonicalCatalogMergeKey(it.title.ifBlank { it.gameKey }) }) { game ->
                val mergeKey = canonicalCatalogMergeKey(game.title.ifBlank { game.gameKey })
                val highlightUid = when (val scope = playerScope) {
                    is PlayerScopeFilter.Specific -> scope.uid
                    PlayerScopeFilter.Mine -> state.currentUserId
                    else -> null
                }
                CatalogBannerCard(
                    game = game,
                    state = state,
                    family = family,
                    myProgress = progressByKey[game.gameKey],
                    memberStatuses = familyProgressByMergeKey[mergeKey].orEmpty(),
                    highlightPlayerUid = highlightUid,
                    onClick = { selectedGameMergeKey = mergeKey }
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

    val selectedGame = selectedGameMergeKey?.let { key ->
        consolidatedGames.firstOrNull { canonicalCatalogMergeKey(it.title.ifBlank { it.gameKey }) == key }
    }
    selectedGame?.let { game ->
        val existing = progressByKey[game.gameKey]
        val canDeleteGame = family.roleFor(state.currentUserId) == MemberRole.ADMIN ||
            game.createdByUid == state.currentUserId
        GameDetailBottomSheet(
            game = game,
            state = state,
            family = family,
            existingProgress = existing,
            canDelete = canDeleteGame,
            onDeleteGame = {
                onDeleteGame(game)
                selectedGameMergeKey = null
            },
            onSaveProgress = { status, rating, review, wantCoop ->
                onSaveProgress(game.title, status, rating, review, wantCoop, existing)
                selectedGameMergeKey = null
            },
            onCheckInAccount = { account, offline ->
                onCheckIn(account, game.id, game.title, 60, offline)
                selectedGameMergeKey = null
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
            onDismiss = { selectedGameMergeKey = null }
        )
    }

    if (showRoulette) {
        BacklogRouletteDialog(
            games = consolidatedGames,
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
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.72f) else ext.cardBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
    memberStatuses: List<MemberGameProgress>,
    highlightPlayerUid: String?,
    onClick: () -> Unit
) {
    val ext = LocalSquadColors.current
    val palette = remember(game.title) { gameArtPalette(game.title) }
    val copies = remember(game) { game.parsedCopies() }
    val resolvedCopies = remember(copies, state.live.accounts) {
        copies.map { copy ->
            copy to state.live.accounts.firstOrNull { it.id == copy.accountId }
        }
    }
    val linkedAccounts = remember(resolvedCopies) {
        resolvedCopies.mapNotNull { it.second }.distinctBy { it.id }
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
        totalSeats == 1 && freeSeats > 0 -> "Livre agora · 1 cópia"
        totalSeats > 1 && freeSeats == totalSeats -> "Livre agora · $totalSeats cópias"
        totalSeats > 1 && freeSeats > 0 -> "$freeSeats/$totalSeats cópias livres"
        anyOfflineAllowed -> if (totalSeats > 1) "Com fila ($totalSeats cópias) · Offline OK" else "Com fila · Offline OK"
        else -> if (totalSeats > 1) "Com fila · $totalSeats cópias" else "Com fila"
    }

    val ownerIds = remember(linkedAccounts) { linkedAccounts.map { it.ownerId }.distinct().take(5) }
    val activeMemberStatuses = remember(memberStatuses) {
        memberStatuses.filter {
            val st = it.parsedStatus()
            st == GameStatus.JOGANDO || st == GameStatus.ZERADO || st == GameStatus.PLATINADO
        }.sortedByDescending {
            when (it.parsedStatus()) {
                GameStatus.PLATINADO -> 3
                GameStatus.JOGANDO -> 2
                GameStatus.ZERADO -> 1
                else -> 0
            }
        }
    }

    // Visual card accent color based on selected player or single owner
    val cardAccentUid = highlightPlayerUid ?: ownerIds.singleOrNull()
    val cardAccentColor = cardAccentUid?.let { uid ->
        parseHexColor(family.memberSnapshot(uid).avatarColorHex, MaterialTheme.colorScheme.primary)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlightPlayerUid != null) 1.5.dp else 1.dp,
            color = cardAccentColor?.copy(alpha = if (highlightPlayerUid != null) 0.72f else 0.42f) ?: ext.cardBorder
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

                if (resolvedCopies.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        resolvedCopies.forEach { (copy, acc) ->
                            val platformLabel = (acc?.platform?.takeIf { it.isNotBlank() } ?: copy.platform).trim().ifBlank { "Steam" }
                            val accent = catalogPlatformAccentColor(platformLabel, MaterialTheme.colorScheme.primary)
                            val dotColor = if (acc != null) {
                                val eval = ConcurrencyEngine.evaluateAccount(
                                    account = acc,
                                    sessions = state.live.activeSessions,
                                    queueEntries = state.live.queueEntries,
                                    currentUserId = state.currentUserId
                                )
                                if (eval.canCheckInOnline) ext.statusAvailable else ext.statusInUse
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val chipLabel = if (acc != null) {
                                if (acc.name.contains(platformLabel, ignoreCase = true)) {
                                    acc.name
                                } else {
                                    "$platformLabel · ${acc.name}"
                                }
                            } else {
                                platformLabel
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (acc != null) platformIcon(acc.parsedProfile()) else Icons.Rounded.SportsEsports,
                                        contentDescription = platformLabel,
                                        tint = accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                                }
                            }
                        }
                    }
                }

                // Family members' statuses (Playing / Beat / Platinum) in each player's family color
                if (activeMemberStatuses.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeMemberStatuses.forEach { mp ->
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

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ownerIds.forEach { uid ->
                            val member = family.memberSnapshot(uid)
                            PlayerColorBadge(
                                name = if (uid == state.currentUserId) "Você" else member.name,
                                colorHex = member.avatarColorHex,
                                compact = true
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun catalogPlatformAccentColor(platform: String, fallback: Color): Color {
    val lower = platform.trim().lowercase()
    return when {
        lower.contains("steam") -> Color(0xFF66C0F4)
        lower.contains("playstation") || lower == "psn" || lower.contains("ps4") || lower.contains("ps5") -> Color(0xFF4F8EF7)
        lower.contains("xbox") -> Color(0xFF52C41A)
        lower.contains("switch") || lower.contains("nintendo") -> Color(0xFFFF5C77)
        lower.contains("streaming") -> Color(0xFFF9B24E)
        else -> fallback
    }
}
