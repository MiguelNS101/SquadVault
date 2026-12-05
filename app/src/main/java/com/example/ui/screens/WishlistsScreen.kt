package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Family
import com.example.data.model.MemberRole
import com.example.data.model.PersonalWishlistFolder
import com.example.data.model.WishlistFolder
import com.example.data.model.WishlistItem
import com.example.data.model.WishlistItemStatus
import com.example.data.model.WishlistScope
import com.example.data.model.WishlistVote
import com.example.data.remote.GameDatabaseClient
import com.example.data.remote.SteamPromoQuote
import com.example.domain.WishlistEngine
import com.example.domain.formatBrlCents
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerColorBadge
import com.example.ui.components.PlayerFilterBar
import com.example.ui.components.PlayerScopeFilter
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.StatusPill
import com.example.ui.components.WishlistInsightsBottomSheet
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.launch

@Composable
fun WishlistsScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onCreatePersonalFolder: (name: String, emoji: String) -> Unit,
    onDeletePersonalFolder: (PersonalWishlistFolder) -> Unit = {},
    onAddPersonalItem: (PersonalWishlistFolder, String, String, Int, Int, Int, String?) -> Unit,
    onRemovePersonalItem: (PersonalWishlistFolder, String, String) -> Unit = { _, _, _ -> },
    onCreateFamilyFolder: (name: String, emoji: String, scope: WishlistScope, participants: List<String>) -> Unit,
    onDeleteFamilyFolder: (WishlistFolder) -> Unit = {},
    onAddWishlistItem: (folderId: String, title: String, platform: String, estCents: Int, targetCents: Int, lowCents: Int, coverUrl: String?) -> Unit,
    onDeleteWishlistItem: (WishlistItem) -> Unit = {},
    onToggleVote: (WishlistItem, WishlistVote) -> Unit,
    onStartCrowdfund: (WishlistItem, String, String, Int, List<String>, Map<String, Double>?) -> Unit,
    onOpenSettlementTab: () -> Unit = {}
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    val scope = rememberCoroutineScope()
    val isAdmin = activeFamily?.roleFor(state.currentUserId) == MemberRole.ADMIN

    val visibleFamilyFolders = remember(state.live.wishlistFolders, state.currentUserId) {
        state.live.wishlistFolders.filter { folder ->
            folder.parsedScope() == WishlistScope.FAMILY ||
                folder.participantUids.isEmpty() ||
                state.currentUserId in folder.participantUids ||
                folder.createdByUid == state.currentUserId
        }
    }

    var selectedFolderKey by remember(visibleFamilyFolders, activeFamily?.id) {
        mutableStateOf(
            visibleFamilyFolders.firstOrNull()?.id ?: if (activeFamily == null) "PERSONAL" else "EMPTY_FAMILY"
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var playerScope by remember { mutableStateOf<PlayerScopeFilter>(PlayerScopeFilter.All) }
    var onlyDeals by remember { mutableStateOf(false) }

    // Live Steam BR promo radar state
    var liveSteamPromos by remember { mutableStateOf<Map<String, SteamPromoQuote>>(emptyMap()) }
    var checkingPromos by remember { mutableStateOf(false) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var createPersonalMode by remember { mutableStateOf(false) }
    var addItemToPersonalFolder by remember { mutableStateOf<PersonalWishlistFolder?>(null) }
    var addItemToFamilyFolder by remember { mutableStateOf<WishlistFolder?>(null) }
    var sendToRateioItem by remember { mutableStateOf<WishlistItem?>(null) }
    var insightsTarget by remember { mutableStateOf<Triple<String, String, String?>?>(null) }
    var confirmDeletePersonalFolder by remember { mutableStateOf<PersonalWishlistFolder?>(null) }
    var confirmDeletePersonalItem by remember { mutableStateOf<Triple<PersonalWishlistFolder, String, String>?>(null) }
    var confirmDeleteFamilyFolder by remember { mutableStateOf<WishlistFolder?>(null) }
    var confirmDeleteFamilyItem by remember { mutableStateOf<WishlistItem?>(null) }

    val activeFolder = visibleFamilyFolders.firstOrNull { it.id == selectedFolderKey }
    val isPersonalSelected = selectedFolderKey == "PERSONAL"

    // Automatically check live Steam BR promotions ONLY for Steam / PC wishlist items
    val wishlistCheckKey = remember(state.live.wishlistItems) {
        state.live.wishlistItems
            .filter { isSteamEligiblePlatform(it.platform) }
            .joinToString("|") { "${it.id}:${it.title}:${it.platform}" }
    }
    LaunchedEffect(wishlistCheckKey) {
        val steamEligible = state.live.wishlistItems.filter { isSteamEligiblePlatform(it.platform) }
        if (steamEligible.isEmpty()) {
            liveSteamPromos = emptyMap()
            return@LaunchedEffect
        }
        checkingPromos = true
        val titlesMap = steamEligible.associate { it.id to it.title }
        liveSteamPromos = GameDatabaseClient.checkSteamPromosBatch(titlesMap, forceRefresh = false)
        checkingPromos = false
    }

    val liveOnSaleCount = remember(state.live.wishlistItems, liveSteamPromos) {
        state.live.wishlistItems.count { item ->
            if (!isSteamEligiblePlatform(item.platform)) return@count false
            val q = liveSteamPromos[item.id]
            (q != null && q.isOnSale) ||
                (q != null && item.targetPriceCents > 0 && q.finalPriceCents in 1..item.targetPriceCents)
        }
    }

    val activeItems = remember(
        activeFolder,
        state.live.wishlistItems,
        onlyDeals,
        liveSteamPromos,
        searchQuery,
        playerScope,
        activeFamily,
        state.currentUserId
    ) {
        val q = searchQuery.trim().lowercase()
        if (activeFolder == null) emptyList()
        else state.live.wishlistItems
            .filter { it.folderId == activeFolder.id }
            .filter { item ->
                val relatedUids = buildSet {
                    if (item.addedByUid.isNotBlank()) add(item.addedByUid)
                    addAll(item.votes.keys)
                }
                val matchesPlayer = when (val scope = playerScope) {
                    PlayerScopeFilter.All -> true
                    PlayerScopeFilter.Mine -> state.currentUserId in relatedUids
                    PlayerScopeFilter.Friends -> relatedUids.any { it != state.currentUserId }
                    is PlayerScopeFilter.Specific -> scope.uid in relatedUids
                }
                val matchesQuery = if (q.isEmpty()) true else {
                    val memberMatch = activeFamily != null && relatedUids.any { uid ->
                        activeFamily.memberSnapshot(uid).name.lowercase().contains(q)
                    }
                    item.title.lowercase().contains(q) ||
                        item.platform.lowercase().contains(q) ||
                        memberMatch
                }
                val matchesDeals = if (!onlyDeals) true else {
                    val radar = WishlistEngine.evaluatePriceRadar(item)
                    val steamQuote = if (isSteamEligiblePlatform(item.platform)) liveSteamPromos[item.id] else null
                    val steamDeal = steamQuote != null && (
                        steamQuote.isOnSale ||
                            (item.targetPriceCents > 0 && steamQuote.finalPriceCents in 1..item.targetPriceCents)
                        )
                    radar.isAtOrBelowTarget || radar.isHistoricLow || steamDeal
                }
                matchesPlayer && matchesQuery && matchesDeals
            }
            .sortedByDescending { WishlistEngine.hypeScore(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        // Folder selector pills (persistent above animated content)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleFamilyFolders.forEach { folder ->
                val count = state.live.wishlistItems.count { it.folderId == folder.id }
                val selected = selectedFolderKey == folder.id
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else ext.cardBorder
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedFolderKey = folder.id }
                        .testTag("wishlist_folder_pill_${folder.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(folder.emoji, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${folder.name} ($count)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            val personalCount = state.personalWishlists.sumOf { it.parsedItems().size }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isPersonalSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isPersonalSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else ext.cardBorder
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { selectedFolderKey = "PERSONAL" }
                    .testTag("wishlist_mode_personal")
            ) {
                Text(
                    text = "⭐ Pessoal ($personalCount)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isPersonalSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPersonalSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        createPersonalMode = isPersonalSelected || activeFamily == null
                        showCreateFolderDialog = true
                    }
                    .testTag("wishlist_new_folder_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Nova pasta", modifier = Modifier.size(16.dp))
                    Text("Pasta", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Animated list transition when switching folders/Personal
        AnimatedContent(
            targetState = selectedFolderKey,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "wishlist_folder_transition",
            modifier = Modifier.weight(1f)
        ) { _ ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Steam Promo Alert Banner
                if (!isPersonalSelected && liveOnSaleCount > 0) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.statusAvailable.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onlyDeals = !onlyDeals }
                                .testTag("wishlist_live_steam_promo_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalOffer,
                                        contentDescription = null,
                                        tint = ext.statusAvailable,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "🔥 $liveOnSaleCount jogo(s) em promo na Steam agora!",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.statusAvailable
                                        )
                                        Text(
                                            text = if (onlyDeals) "Mostrando só promoções · toque para ver todos"
                                            else "Toque para filtrar os jogos em oferta",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Search + Player Color Filter Bar for family wishlists
                if (!isPersonalSelected && activeFamily != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SquadSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "Buscar na wishlist por jogo, plataforma ou amigo..."
                            )
                            PlayerFilterBar(
                                family = activeFamily,
                                currentUserId = state.currentUserId,
                                selected = playerScope,
                                onSelect = { playerScope = it }
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val participants = remember(activeFolder, activeFamily) {
                                val uids = activeFolder?.participantUids?.takeIf { it.isNotEmpty() } ?: activeFamily.memberUids
                                uids.map { activeFamily.memberSnapshot(it) }.take(4)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                participants.forEach { m ->
                                    PlayerAvatar(m.name, m.avatarColorHex, size = 26.dp)
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Live Steam Radar refresh chip
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ext.cardBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !checkingPromos) {
                                            scope.launch {
                                                checkingPromos = true
                                                val titlesMap = state.live.wishlistItems
                                                    .filter { isSteamEligiblePlatform(it.platform) }
                                                    .associate { it.id to it.title }
                                                liveSteamPromos = GameDatabaseClient.checkSteamPromosBatch(titlesMap, forceRefresh = true)
                                                checkingPromos = false
                                            }
                                        }
                                        .testTag("wishlist_steam_radar_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (checkingPromos) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Radar Steam", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                        Text("Radar", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (onlyDeals) ext.statusAvailable.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (onlyDeals) ext.statusAvailable.copy(alpha = 0.6f) else ext.cardBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onlyDeals = !onlyDeals }
                                ) {
                                    Text(
                                        text = if (onlyDeals) "Promos" else "Todos",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (onlyDeals) ext.statusAvailable else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (activeFolder != null) {
                                            addItemToFamilyFolder = activeFolder
                                        } else {
                                            createPersonalMode = false
                                            showCreateFolderDialog = true
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                    modifier = Modifier.testTag("wishlist_add_game_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Jogo", fontWeight = FontWeight.SemiBold)
                                }
                                if (activeFolder != null && (isAdmin || activeFolder.createdByUid == state.currentUserId)) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ext.statusUrgent.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { confirmDeleteFamilyFolder = activeFolder }
                                            .testTag("wishlist_delete_folder_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Excluir lista",
                                            tint = ext.statusUrgent,
                                            modifier = Modifier.padding(9.dp).size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Content by mode (Pure Discovery & Hype List — Vaquinhas live in Rateio!)
                if (isPersonalSelected) {
                    if (state.personalWishlists.isEmpty()) {
                        item {
                            EmptyModuleState(
                                icon = Icons.Rounded.CardGiftcard,
                                title = "Sua Wishlist Pessoal está vazia",
                                subtitle = "Salve descobertas de Steam, Switch, Xbox ou PSN com capa oficial e preço.",
                                actionLabel = "Criar Pasta Pessoal",
                                onAction = {
                                    createPersonalMode = true
                                    showCreateFolderDialog = true
                                },
                                testTag = "empty_personal_wishlist_cta"
                            )
                        }
                    } else {
                        items(state.personalWishlists, key = { "pw_${it.id}" }) { folder ->
                            PersonalFolderCard(
                                folder = folder,
                                onAddItem = { addItemToPersonalFolder = folder },
                                onDeleteFolder = { confirmDeletePersonalFolder = folder },
                                onDeleteItem = { itemId, itemTitle ->
                                    confirmDeletePersonalItem = Triple(folder, itemId, itemTitle)
                                },
                                onOpenInsights = { title, platform, cover ->
                                    insightsTarget = Triple(title, platform, cover)
                                }
                            )
                        }
                    }
                } else if (activeFamily == null) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.Explore,
                            title = "Nenhuma família ativa",
                            subtitle = "Crie ou entre em uma família para montar sua lista de descoberta, acompanhar promoções e votar no hype.",
                            actionLabel = "Criar Família",
                            onAction = onCreateFamily,
                            testTag = "empty_wishlist_no_family_cta"
                        )
                    }
                } else if (activeFolder == null) {
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.Explore,
                            title = "Sem listas de descoberta na família",
                            subtitle = "Organize jogos que o squad quer jogar, acompanhe alertas de promoção da Steam e vote no hype (🔥/👍/👀).",
                            actionLabel = "Nova Lista da Família",
                            onAction = {
                                createPersonalMode = false
                                showCreateFolderDialog = true
                            },
                            testTag = "empty_family_wishlist_cta"
                        )
                    }
                } else if (activeItems.isEmpty()) {
                    val hasWishlistFilter = searchQuery.isNotBlank() || playerScope != PlayerScopeFilter.All || onlyDeals
                    item {
                        EmptyModuleState(
                            icon = Icons.Rounded.SportsEsports,
                            title = if (hasWishlistFilter) "Nenhum item encontrado" else "Lista vazia",
                            subtitle = if (hasWishlistFilter) {
                                "Nenhum jogo corresponde aos filtros selecionados."
                            } else {
                                "Busque jogos em Steam, Switch, Xbox ou PSN para adicionar com capa oficial e radar de ofertas."
                            },
                            actionLabel = if (hasWishlistFilter) "Limpar Filtros" else "Descobrir e Adicionar Jogo",
                            onAction = {
                                if (hasWishlistFilter) {
                                    searchQuery = ""
                                    playerScope = PlayerScopeFilter.All
                                    onlyDeals = false
                                } else {
                                    addItemToFamilyFolder = activeFolder
                                }
                            }
                        )
                    }
                } else {
                    items(activeItems, key = { it.id }) { item ->
                        DiscoveryWishlistCard(
                            item = item,
                            family = activeFamily,
                            currentUserId = state.currentUserId,
                            canDelete = isAdmin || item.addedByUid == state.currentUserId,
                            liveSteamQuote = liveSteamPromos[item.id],
                            onVote = { v -> onToggleVote(item, v) },
                            onDeleteItem = { confirmDeleteFamilyItem = item },
                            onSendToRateio = { sendToRateioItem = item },
                            onViewInRateio = onOpenSettlementTab,
                            onOpenInsights = { cover ->
                                insightsTarget = Triple(item.title, item.platform, cover)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        CreateWishlistFolderDialog(
            isPersonal = createPersonalMode,
            defaultScope = WishlistScope.FAMILY,
            family = activeFamily,
            currentUserId = state.currentUserId,
            onConfirmPersonal = { name, emoji -> onCreatePersonalFolder(name, emoji) },
            onConfirmFamily = { name, emoji, scopeVal, participants ->
                onCreateFamilyFolder(name, emoji, scopeVal, participants)
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    addItemToPersonalFolder?.let { folder ->
        AddWishlistItemDialog(
            folderTitle = "${folder.emoji} ${folder.name}",
            onConfirm = { title, plat, est, target, low, coverUrl ->
                onAddPersonalItem(folder, title, plat, est, target, low, coverUrl)
            },
            onDismiss = { addItemToPersonalFolder = null }
        )
    }

    addItemToFamilyFolder?.let { folder ->
        AddWishlistItemDialog(
            folderTitle = "${folder.emoji} ${folder.name}",
            onConfirm = { title, plat, est, target, low, coverUrl ->
                onAddWishlistItem(folder.id, title, plat, est, target, low, coverUrl)
            },
            onDismiss = { addItemToFamilyFolder = null }
        )
    }

    sendToRateioItem?.let { item ->
        if (activeFamily != null) {
            StartCrowdfundDialog(
                item = item,
                family = activeFamily,
                accounts = state.live.accounts,
                currentUserId = state.currentUserId,
                onConfirm = { accId, buyerId, totalCents, participants, sharesPct ->
                    onStartCrowdfund(item, accId, buyerId, totalCents, participants, sharesPct)
                    onOpenSettlementTab()
                },
                onDismiss = { sendToRateioItem = null }
            )
        }
    }

    insightsTarget?.let { (title, platform, cover) ->
        WishlistInsightsBottomSheet(
            title = title,
            platform = platform,
            coverUrl = cover,
            onDismiss = { insightsTarget = null }
        )
    }

    confirmDeletePersonalFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { confirmDeletePersonalFolder = null },
            title = { Text("Excluir pasta pessoal?") },
            text = {
                Text("A pasta \"${folder.emoji} ${folder.name}\" e todos os ${folder.parsedItems().size} item(ns) salvos nela serão removidos permanentemente.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePersonalFolder(folder)
                        confirmDeletePersonalFolder = null
                    }
                ) { Text("Excluir", color = ext.statusUrgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePersonalFolder = null }) { Text("Cancelar") }
            }
        )
    }

    confirmDeletePersonalItem?.let { (folder, itemId, itemTitle) ->
        AlertDialog(
            onDismissRequest = { confirmDeletePersonalItem = null },
            title = { Text("Remover jogo da lista?") },
            text = { Text("Deseja remover \"$itemTitle\" da pasta \"${folder.name}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemovePersonalItem(folder, itemId, itemTitle)
                        confirmDeletePersonalItem = null
                    }
                ) { Text("Remover", color = ext.statusUrgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePersonalItem = null }) { Text("Cancelar") }
            }
        )
    }

    confirmDeleteFamilyFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFamilyFolder = null },
            title = { Text("Excluir lista da família?") },
            text = {
                Text("Tem certeza que deseja excluir a lista \"${folder.emoji} ${folder.name}\"? Os itens que você pode gerenciar dentro dela também serão removidos.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFamilyFolder(folder)
                        confirmDeleteFamilyFolder = null
                    }
                ) { Text("Excluir", color = ext.statusUrgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteFamilyFolder = null }) { Text("Cancelar") }
            }
        )
    }

    confirmDeleteFamilyItem?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFamilyItem = null },
            title = { Text("Excluir jogo da wishlist?") },
            text = { Text("Deseja remover \"${item.title}\" da wishlist da família?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteWishlistItem(item)
                        confirmDeleteFamilyItem = null
                    }
                ) { Text("Excluir", color = ext.statusUrgent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteFamilyItem = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun DiscoveryWishlistCard(
    item: WishlistItem,
    family: Family,
    currentUserId: String,
    canDelete: Boolean,
    liveSteamQuote: SteamPromoQuote?,
    onVote: (WishlistVote) -> Unit,
    onDeleteItem: () -> Unit,
    onSendToRateio: () -> Unit,
    onViewInRateio: () -> Unit,
    onOpenInsights: (effectiveCover: String?) -> Unit
) {
    val ext = LocalSquadColors.current
    val radar = remember(item) { WishlistEngine.evaluatePriceRadar(item) }
    val counts = remember(item) { WishlistEngine.voteCounts(item) }
    val myVote = item.votes[currentUserId]
    val adderMember = remember(item.addedByUid, family) {
        family.memberSnapshot(item.addedByUid)
    }
    val adderAccent = parseHexColor(adderMember.avatarColorHex, MaterialTheme.colorScheme.primary)
    val steamEligible = isSteamEligiblePlatform(item.platform)
    val safeSteamQuote = if (steamEligible) liveSteamQuote else null
    val effectiveCover = item.coverUrl?.takeIf { it.isNotBlank() } ?: safeSteamQuote?.coverUrl
    val isLiveSteamSale = safeSteamQuote != null && safeSteamQuote.isOnSale
    val isLiveBelowTarget = safeSteamQuote != null && item.targetPriceCents > 0 && safeSteamQuote.finalPriceCents in 1..item.targetPriceCents
    val isDeal = radar.isAtOrBelowTarget || radar.isHistoricLow || isLiveSteamSale || isLiveBelowTarget

    SquadCard(
        highlightBorder = if (isDeal) ext.statusAvailable.copy(alpha = 0.65f) else adderAccent.copy(alpha = 0.45f),
        modifier = Modifier.testTag("wishlist_item_${item.id}")
    ) {
        // Top row: Real game cover artwork + metadata (tap to view live insights & price history)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onOpenInsights(effectiveCover) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            GameCoverArtwork(
                title = item.title,
                coverUrl = effectiveCover,
                watermarkSize = 36.dp,
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = onDeleteItem,
                            modifier = Modifier.size(28.dp).testTag("wishlist_delete_item_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir item",
                                tint = ext.statusUrgent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = item.platform,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (isLiveSteamSale) {
                        StatusPill(text = "-${safeSteamQuote!!.discountPercent}% Steam", color = ext.statusAvailable)
                    } else if (item.parsedStatus() == WishlistItemStatus.BOUGHT) {
                        StatusPill(text = "Comprado", color = ext.statusAvailable)
                    }
                }
                PlayerColorBadge(
                    name = if (item.addedByUid == currentUserId) "Você" else adderMember.name,
                    colorHex = adderMember.avatarColorHex,
                    prefix = "Por",
                    compact = true
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Live Steam Promo Radar Box OR Static Price Radar Box (never invent fake prices)
        val displayPrice = safeSteamQuote?.finalPriceCents ?: item.estimatedPriceCents
        if (isLiveSteamSale) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.statusAvailable.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.LocalOffer, contentDescription = null, tint = ext.statusAvailable, modifier = Modifier.size(15.dp))
                        Text(
                            text = "🔥 Promo ao vivo na Steam: -${safeSteamQuote!!.discountPercent}% OFF",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ext.statusAvailable
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatBrlCents(safeSteamQuote.finalPriceCents),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ext.statusAvailable
                        )
                        Text(
                            text = formatBrlCents(safeSteamQuote.originalPriceCents),
                            style = MaterialTheme.typography.labelMedium,
                            textDecoration = TextDecoration.LineThrough,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isLiveBelowTarget) {
                            Text(
                                text = "· Abaixo do alvo!",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.statusAvailable
                            )
                        }
                    }
                }
            }
        } else if (isDeal && displayPrice > 0) {
            val dealHeadline = when {
                radar.isAtOrBelowTarget || isLiveBelowTarget -> "Abaixo do preço alvo! (${formatBrlCents(displayPrice)})"
                else -> "Menor histórico registrado (${formatBrlCents(displayPrice)})"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.statusAvailable.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.LocalOffer, contentDescription = null, tint = ext.statusAvailable, modifier = Modifier.size(15.dp))
                        Text(
                            text = dealHeadline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ext.statusAvailable
                        )
                    }
                    if (item.lowestHistoryCents > 0) {
                        Text(
                            text = "Menor histórico: ${formatBrlCents(item.lowestHistoryCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (displayPrice > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(
                        text = if (safeSteamQuote != null) "PREÇO STEAM BR (AO VIVO)" else "PREÇO INFORMADO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatBrlCents(displayPrice),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (item.targetPriceCents > 0) {
                            Text(
                                text = "· Alvo: ${formatBrlCents(item.targetPriceCents)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (steamEligible) "Preço não encontrado na Steam BR" else "Preço automático indisponível (${item.platform})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.targetPriceCents > 0) {
                        Text(
                            text = "Alvo: ${formatBrlCents(item.targetPriceCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3 Interactive Hype Vote Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val voteLabels = listOf(
                Triple(WishlistVote.FIRE, "Quero muito", Color(0xFFF2C94C)),
                Triple(WishlistVote.UP, "Topo rachar", MaterialTheme.colorScheme.primary),
                Triple(WishlistVote.EYES, "Curiosidade", ext.statusOffline)
            )
            voteLabels.forEach { (vote, label, accent) ->
                val active = myVote == vote.name
                val count = counts[vote] ?: 0
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.75f) else ext.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onVote(vote) }
                        .testTag("vote_${item.id}_${vote.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${vote.emoji} $count",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (active) accent else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (item.votes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.votes.entries.forEach { (voterUid, rawVote) ->
                    val vote = WishlistVote.entries.firstOrNull { it.name == rawVote } ?: return@forEach
                    val voter = family.memberSnapshot(voterUid)
                    PlayerColorBadge(
                        name = if (voterUid == currentUserId) "Você" else voter.name,
                        colorHex = voter.avatarColorHex,
                        prefix = vote.emoji,
                        compact = true
                    )
                }
            }
        }

        when (item.parsedStatus()) {
            WishlistItemStatus.OPEN -> {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenInsights(effectiveCover) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("wishlist_insights_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoGraph,
                            contentDescription = "Ver preços e tempo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Preços & Tempo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onSendToRateio,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("start_crowdfund_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Vaquinha", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            WishlistItemStatus.CROWDFUNDING -> {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onViewInRateio)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Em vaquinha ativa na aba Vaquinha",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Ver na Vaquinha",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            WishlistItemStatus.BOUGHT -> {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onOpenInsights(effectiveCover) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ver Jogadores & Tempo", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PersonalFolderCard(
    folder: PersonalWishlistFolder,
    onAddItem: () -> Unit,
    onDeleteFolder: () -> Unit,
    onDeleteItem: (itemId: String, itemTitle: String) -> Unit,
    onOpenInsights: (title: String, platform: String, coverUrl: String?) -> Unit
) {
    val ext = LocalSquadColors.current
    val items = remember(folder) { folder.parsedItems() }
    SquadCard {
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
                        "${items.size} descoberta(s) pessoal(is)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onAddItem) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Jogo")
                }
                IconButton(
                    onClick = onDeleteFolder,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Excluir pasta pessoal",
                        tint = ext.statusUrgent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            items.forEachIndexed { idx, it ->
                if (idx > 0) HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenInsights(it.title, it.platform, it.coverUrl) }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GameCoverArtwork(
                        title = it.title,
                        coverUrl = it.coverUrl,
                        watermarkSize = 20.dp,
                        modifier = Modifier
                            .width(60.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(it.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(it.platform, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = if (it.estimatedPriceCents > 0) formatBrlCents(it.estimatedPriceCents) else "Sem preço",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (it.estimatedPriceCents > 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (it.estimatedPriceCents > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = { onDeleteItem(it.id, it.title) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remover item",
                            tint = ext.statusUrgent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun isSteamEligiblePlatform(platform: String): Boolean {
    val norm = platform.trim().lowercase()
    return norm.isBlank() ||
        norm.contains("steam") ||
        norm == "pc" ||
        norm.contains("multi")
}
