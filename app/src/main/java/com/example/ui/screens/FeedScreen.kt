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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Family
import com.example.data.model.GameStatus
import com.example.data.model.MemberRole
import com.example.data.model.SocialPost
import com.example.data.model.SocialPostType
import com.example.data.model.normalizeGameKey
import com.example.data.model.socialReviewPostId
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerColorBadge
import com.example.ui.components.PlayerFilterBar
import com.example.ui.components.PlayerScopeFilter
import com.example.ui.components.RichChatText
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSearchBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FeedFilter(val label: String) {
    ALL("Tudo"),
    REVIEWS("Reviews"),
    TEXT("Posts"),
    MINE("Meus")
}

private val FEED_REACTION_EMOJIS = listOf("❤️", "🔥", "😂", "👏", "🎮")

@Composable
fun FeedScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onCreateTextPost: (text: String, gameTitle: String?, gameCoverUrl: String?, wantCoop: Boolean) -> Unit,
    onCreateReviewPost: (
        gameTitle: String,
        status: GameStatus,
        rating: Int,
        review: String,
        wantCoop: Boolean,
        coverUrl: String?
    ) -> Unit,
    onPublishExistingReviews: () -> Unit,
    onToggleReaction: (SocialPost, String) -> Unit,
    onAddComment: (SocialPost, String) -> Unit,
    onDeleteComment: (SocialPost, String) -> Unit,
    onDeletePost: (String) -> Unit
) {
    val family = state.activeFamily
    if (family == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyModuleState(
                icon = Icons.Rounded.DynamicFeed,
                title = "Mural social da sua família",
                subtitle = "Crie ou entre em uma família para postar novidades, compartilhar reviews e interagir com os amigos.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily,
                testTag = "feed_empty_create_family"
            )
        }
        return
    }

    var filter by remember { mutableStateOf(FeedFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var playerScope by remember { mutableStateOf<PlayerScopeFilter>(PlayerScopeFilter.All) }
    var statusFilter by remember { mutableStateOf<GameStatus?>(null) }
    var composerMode by remember { mutableStateOf<SocialPostType?>(null) }
    var postToDelete by remember { mutableStateOf<SocialPost?>(null) }

    val posts = state.live.socialPosts
    val isAdmin = family.roleFor(state.currentUserId) == MemberRole.ADMIN
    val myProfile = family.memberSnapshot(state.currentUserId)

    val unpublishedReviewsCount = remember(state.globalGameProgress, posts, state.currentUserId) {
        val publishedIds = posts.map { it.id }.toSet()
        state.globalGameProgress.count { gp ->
            val hasContent = gp.rating > 0 || !gp.review.isNullOrBlank()
            val key = gp.gameKey.ifBlank { normalizeGameKey(gp.title) }
            hasContent && socialReviewPostId(state.currentUserId, key) !in publishedIds
        }
    }

    val hasFeedFilter = searchQuery.isNotBlank() ||
        playerScope != PlayerScopeFilter.All ||
        statusFilter != null ||
        filter != FeedFilter.ALL

    val filteredPosts = remember(
        posts,
        filter,
        searchQuery,
        playerScope,
        statusFilter,
        family,
        state.currentUserId
    ) {
        val q = searchQuery.trim().lowercase()
        posts.filter { post ->
            val matchesType = when (filter) {
                FeedFilter.ALL -> true
                FeedFilter.REVIEWS -> post.parsedType() == SocialPostType.REVIEW
                FeedFilter.TEXT -> post.parsedType() == SocialPostType.TEXT
                FeedFilter.MINE -> post.authorId == state.currentUserId
            }
            val matchesPlayer = when (val scope = playerScope) {
                PlayerScopeFilter.All -> true
                PlayerScopeFilter.Mine -> post.authorId == state.currentUserId
                PlayerScopeFilter.Friends -> post.authorId != state.currentUserId
                is PlayerScopeFilter.Specific -> post.authorId == scope.uid
            }
            val matchesStatus = if (statusFilter == null) true else {
                post.parsedGameStatus() == statusFilter
            }
            val matchesQuery = if (q.isEmpty()) true else {
                val authorName = family.memberSnapshot(post.authorId).name.lowercase()
                val commentMatch = post.parsedComments().any { it.text.lowercase().contains(q) }
                post.text.lowercase().contains(q) ||
                    (post.gameTitle?.lowercase()?.contains(q) == true) ||
                    authorName.contains(q) ||
                    commentMatch
            }
            matchesType && matchesPlayer && matchesStatus && matchesQuery
        }
    }

    val coverByGameKey = remember(state.live.games) {
        state.live.games.associate { normalizeGameKey(it.title) to it.coverUrl }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("feed_list"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Quick composer header card
            item(key = "feed_quick_composer") {
                QuickFeedComposerCard(
                    userName = myProfile.name,
                    avatarColorHex = myProfile.avatarColorHex,
                    onOpenTextComposer = { composerMode = SocialPostType.TEXT },
                    onOpenReviewComposer = { composerMode = SocialPostType.REVIEW }
                )
            }

            // 2. Existing reviews import banner (if user has unpublished reviews in catalog)
            if (unpublishedReviewsCount > 0) {
                item(key = "feed_publish_existing_banner") {
                    UnpublishedReviewsBanner(
                        count = unpublishedReviewsCount,
                        onPublishClick = onPublishExistingReviews
                    )
                }
            }

            // 3. Search + Player Color Filter Bar + Type/Status Filters
            item(key = "feed_search_and_players") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SquadSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Buscar posts, reviews, jogos, #tags ou amigo..."
                    )
                    PlayerFilterBar(
                        family = family,
                        currentUserId = state.currentUserId,
                        selected = playerScope,
                        onSelect = { playerScope = it }
                    )
                }
            }

            item(key = "feed_filters") {
                val typeFilters = listOf(FeedFilter.ALL, FeedFilter.REVIEWS, FeedFilter.TEXT)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    typeFilters.forEach { item ->
                        val count = when (item) {
                            FeedFilter.ALL -> posts.size
                            FeedFilter.REVIEWS -> posts.count { it.parsedType() == SocialPostType.REVIEW }
                            FeedFilter.TEXT -> posts.count { it.parsedType() == SocialPostType.TEXT }
                            FeedFilter.MINE -> posts.count { it.authorId == state.currentUserId }
                        }
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = { Text("${item.label} ($count)") },
                            modifier = Modifier.testTag("feed_filter_${item.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = statusFilter == GameStatus.JOGANDO,
                        onClick = { statusFilter = if (statusFilter == GameStatus.JOGANDO) null else GameStatus.JOGANDO },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Jogando") },
                        modifier = Modifier.testTag("feed_status_jogando")
                    )
                    FilterChip(
                        selected = statusFilter == GameStatus.ZERADO,
                        onClick = { statusFilter = if (statusFilter == GameStatus.ZERADO) null else GameStatus.ZERADO },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Zerados") },
                        modifier = Modifier.testTag("feed_status_zerado")
                    )
                    FilterChip(
                        selected = statusFilter == GameStatus.PLATINADO,
                        onClick = { statusFilter = if (statusFilter == GameStatus.PLATINADO) null else GameStatus.PLATINADO },
                        leadingIcon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Platinados") },
                        modifier = Modifier.testTag("feed_status_platinado")
                    )
                }
            }

            // 4. Empty state or feed stream
            if (filteredPosts.isEmpty()) {
                item(key = "feed_empty") {
                    EmptyModuleState(
                        icon = if (filter == FeedFilter.REVIEWS) Icons.Rounded.RateReview else Icons.Rounded.DynamicFeed,
                        title = if (posts.isEmpty()) "O Feed está tranquilo por aqui" else "Nenhum post encontrado",
                        subtitle = if (posts.isEmpty()) {
                            "Publique o primeiro texto da galera ou compartilhe sua review de um jogo que você zerou!"
                        } else {
                            "Ajuste os filtros de jogador, status ou busca acima."
                        },
                        actionLabel = if (hasFeedFilter) "Limpar Filtros" else if (filter == FeedFilter.REVIEWS) "Escrever Review" else "Criar Post",
                        onAction = {
                            if (hasFeedFilter) {
                                searchQuery = ""
                                playerScope = PlayerScopeFilter.All
                                statusFilter = null
                                filter = FeedFilter.ALL
                            } else {
                                composerMode = if (filter == FeedFilter.REVIEWS) {
                                    SocialPostType.REVIEW
                                } else {
                                    SocialPostType.TEXT
                                }
                            }
                        },
                        testTag = "feed_empty_cta"
                    )
                }
            } else {
                items(filteredPosts, key = { it.id }) { post ->
                    val resolvedCover = post.gameCoverUrl?.takeIf { it.isNotBlank() }
                        ?: post.gameKey?.let { coverByGameKey[it] }
                        ?: post.gameTitle?.let { coverByGameKey[normalizeGameKey(it)] }
                    SocialPostCard(
                        post = post,
                        resolvedCoverUrl = resolvedCover,
                        family = family,
                        currentUserId = state.currentUserId,
                        isAdmin = isAdmin,
                        onToggleReaction = { emoji -> onToggleReaction(post, emoji) },
                        onAddComment = { commentText -> onAddComment(post, commentText) },
                        onDeleteComment = { commentId -> onDeleteComment(post, commentId) },
                        onRequestDelete = { postToDelete = post }
                    )
                }
            }

            item(key = "feed_bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    composerMode?.let { mode ->
        FeedComposerSheet(
            initialMode = mode,
            catalogGames = state.live.games,
            globalProgress = state.globalGameProgress,
            onDismiss = { composerMode = null },
            onSubmitTextPost = onCreateTextPost,
            onSubmitReviewPost = onCreateReviewPost
        )
    }

    postToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { postToDelete = null },
            title = { Text("Excluir publicação?") },
            text = {
                Text(
                    if (target.parsedType() == SocialPostType.REVIEW) {
                        "A review será removida do Feed da família, mas seu progresso pessoal no catálogo continua salvo."
                    } else {
                        "Esta publicação e seus comentários serão removidos permanentemente."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePost(target.id)
                        postToDelete = null
                    },
                    modifier = Modifier.testTag("feed_confirm_delete")
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { postToDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun QuickFeedComposerCard(
    userName: String,
    avatarColorHex: String,
    onOpenTextComposer: () -> Unit,
    onOpenReviewComposer: () -> Unit
) {
    val ext = LocalSquadColors.current
    SquadCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayerAvatar(name = userName, colorHex = avatarColorHex, size = 40.dp)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenTextComposer)
                    .testTag("feed_quick_composer_prompt")
            ) {
                Text(
                    text = "O que você tá jogando ou pensando?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenTextComposer)
                    .testTag("feed_new_text_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Post de Texto",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF9B24E).copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Color(0xFFF9B24E).copy(alpha = 0.42f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenReviewComposer)
                    .testTag("feed_new_review_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RateReview,
                        contentDescription = null,
                        tint = Color(0xFFF9B24E),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Postar Review",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFF9B24E),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun UnpublishedReviewsBanner(
    count: Int,
    onPublishClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                modifier = Modifier.size(38.dp)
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
                    text = if (count == 1) "1 review salva no seu catálogo" else "$count reviews salvas no seu catálogo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Traga suas notas e análises já escritas para o Feed dos amigos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onPublishClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("feed_publish_existing_reviews_btn")
            ) {
                Text("Publicar", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun SocialPostCard(
    post: SocialPost,
    resolvedCoverUrl: String?,
    family: Family,
    currentUserId: String,
    isAdmin: Boolean,
    onToggleReaction: (String) -> Unit,
    onAddComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit,
    onRequestDelete: () -> Unit
) {
    val ext = LocalSquadColors.current
    val author = family.memberSnapshot(post.authorId)
    val postType = post.parsedType()
    val comments = remember(post.comments) { post.parsedComments() }
    val canDeletePost = post.authorId == currentUserId || isAdmin

    var showComments by remember(post.id) { mutableStateOf(false) }
    var commentDraft by remember(post.id) { mutableStateOf("") }

    val authorColor = parseHexColor(author.avatarColorHex, MaterialTheme.colorScheme.primary)

    SquadCard(highlightBorder = authorColor.copy(alpha = 0.50f)) {
        // Author header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayerAvatar(name = author.name, colorHex = author.avatarColorHex, size = 38.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlayerColorBadge(
                        name = if (post.authorId == currentUserId) "Você" else author.name,
                        colorHex = author.avatarColorHex,
                        compact = true
                    )
                    StatusPill(
                        text = if (postType == SocialPostType.REVIEW) "Review" else "Post",
                        color = if (postType == SocialPostType.REVIEW) Color(0xFFF9B24E) else authorColor
                    )
                }
                Text(
                    text = "${author.handle} • ${formatRelativeTime(post.createdAt?.toDate()?.time)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canDeletePost) {
                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("feed_delete_post_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Excluir post",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Embedded Review Hero Card OR Tagged Game Pill
        if (postType == SocialPostType.REVIEW && !post.gameTitle.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            ReviewGameBanner(
                gameTitle = post.gameTitle,
                coverUrl = resolvedCoverUrl,
                rating = post.rating ?: 0,
                status = post.parsedGameStatus(),
                wantCoop = post.wantCoop
            )
        } else if (!post.gameTitle.isNullOrBlank() || post.wantCoop) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!post.gameTitle.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GameCoverArtwork(
                                title = post.gameTitle,
                                coverUrl = resolvedCoverUrl,
                                watermarkSize = 12.dp,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = post.gameTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (post.wantCoop) {
                    StatusPill(text = "Chamando pra Co-op", color = ext.statusAvailable)
                }
            }
        }

        // Post body text (supports ||spoiler|| and @mentions)
        if (post.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            RichChatText(text = post.text, modifier = Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.55f))
        Spacer(Modifier.height(8.dp))

        // Reactions + Comments toggle row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FEED_REACTION_EMOJIS.forEach { emoji ->
                    val uids = post.reactions[emoji].orEmpty()
                    val active = currentUserId in uids
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else ext.cardBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onToggleReaction(emoji) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = emoji, style = MaterialTheme.typography.labelMedium)
                            if (uids.isNotEmpty()) {
                                Text(
                                    text = uids.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (showComments) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                },
                border = BorderStroke(1.dp, if (showComments) MaterialTheme.colorScheme.primary else ext.cardBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showComments = !showComments }
                    .testTag("feed_comments_toggle_${post.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "Comentários",
                        tint = if (showComments) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = comments.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showComments) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Expandable inline comments thread
        AnimatedVisibility(visible = showComments) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (comments.isEmpty()) {
                    Text(
                        text = "Seja o primeiro a comentar!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    comments.forEach { comment ->
                        val cAuthor = family.memberSnapshot(comment.authorId)
                        val cColor = parseHexColor(cAuthor.avatarColorHex, MaterialTheme.colorScheme.primary)
                        val canDeleteComment = comment.authorId == currentUserId ||
                            post.authorId == currentUserId || isAdmin
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, cColor.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerAvatar(
                                    name = cAuthor.name,
                                    colorHex = cAuthor.avatarColorHex,
                                    size = 26.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = cAuthor.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = cColor
                                        )
                                        Text(
                                            text = formatRelativeTime(comment.createdAtMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RichChatText(text = comment.text)
                                }
                                if (canDeleteComment) {
                                    IconButton(
                                        onClick = { onDeleteComment(comment.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Excluir comentário",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it.take(400) },
                        placeholder = { Text("Escreva um comentário...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("feed_comment_input_${post.id}")
                    )
                    IconButton(
                        enabled = commentDraft.trim().isNotEmpty(),
                        onClick = {
                            onAddComment(commentDraft.trim())
                            commentDraft = ""
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (commentDraft.trim().isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                            .testTag("feed_comment_send_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Enviar comentário",
                            tint = if (commentDraft.trim().isNotEmpty()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewGameBanner(
    gameTitle: String,
    coverUrl: String?,
    rating: Int,
    status: GameStatus?,
    wantCoop: Boolean
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(88.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                GameCoverArtwork(
                    title = gameTitle,
                    coverUrl = coverUrl,
                    watermarkSize = 26.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = gameTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (rating > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        (1..5).forEach { star ->
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = null,
                                tint = if (star <= rating) Color(0xFFF9B24E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "$rating/5",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF9B24E)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    status?.let { st ->
                        val statusColor = when (st) {
                            GameStatus.PLATINADO -> Color(0xFFF9B24E)
                            GameStatus.ZERADO -> ext.statusAvailable
                            GameStatus.JOGANDO -> MaterialTheme.colorScheme.primary
                            GameStatus.DROPADO -> MaterialTheme.colorScheme.error
                            GameStatus.BACKLOG -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        StatusPill(text = st.label, color = statusColor)
                    }
                    if (wantCoop) {
                        StatusPill(text = "Topo Co-op", color = ext.statusAvailable)
                    }
                }
            }
        }
    }
}

private fun formatRelativeTime(timestampMillis: Long?): String {
    if (timestampMillis == null || timestampMillis <= 0L) return "agora"
    val diffSec = ((System.currentTimeMillis() - timestampMillis) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "agora"
        diffSec < 3600 -> "${diffSec / 60}min"
        diffSec < 86400 -> "${diffSec / 3600}h"
        diffSec < 86400 * 7 -> "${diffSec / 86400}d"
        else -> SimpleDateFormat("dd/MM/yy", Locale.forLanguageTag("pt-BR")).format(Date(timestampMillis))
    }
}
