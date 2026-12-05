package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogGame
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.data.model.SocialPostType
import com.example.data.model.normalizeGameKey
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.GameDatabaseSearchSection
import com.example.ui.components.SquadBottomSheet
import com.example.ui.theme.LocalSquadColors

@Composable
fun FeedComposerSheet(
    initialMode: SocialPostType,
    catalogGames: List<CatalogGame>,
    globalProgress: List<GameProgress>,
    onDismiss: () -> Unit,
    onSubmitTextPost: (text: String, gameTitle: String?, gameCoverUrl: String?, wantCoop: Boolean) -> Unit,
    onSubmitReviewPost: (
        gameTitle: String,
        status: GameStatus,
        rating: Int,
        review: String,
        wantCoop: Boolean,
        coverUrl: String?
    ) -> Unit
) {
    val ext = LocalSquadColors.current
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var postText by remember { mutableStateOf("") }
    var selectedGameTitle by remember { mutableStateOf("") }
    var selectedCoverUrl by remember { mutableStateOf<String?>(null) }
    var showExternalSearch by remember { mutableStateOf(false) }

    // Review-specific fields
    var status by remember { mutableStateOf(GameStatus.ZERADO) }
    var rating by remember { mutableIntStateOf(5) }
    var wantCoop by remember { mutableStateOf(false) }

    val progressByKey = remember(globalProgress) {
        globalProgress.associateBy { it.gameKey.ifBlank { normalizeGameKey(it.title) } }
    }

    fun applyGameSelection(title: String, coverUrl: String?) {
        selectedGameTitle = title
        selectedCoverUrl = coverUrl
        if (mode == SocialPostType.REVIEW) {
            val existing = progressByKey[normalizeGameKey(title)]
            if (existing != null) {
                status = existing.parsedStatus()
                if (existing.rating > 0) rating = existing.rating
                if (!existing.review.isNullOrBlank() && postText.isBlank()) {
                    postText = existing.review
                }
                wantCoop = existing.wantCoop
            }
        }
    }

    val canSubmit = when (mode) {
        SocialPostType.TEXT -> postText.trim().isNotEmpty()
        SocialPostType.REVIEW -> selectedGameTitle.trim().isNotEmpty() && (rating >= 1 || postText.trim().isNotEmpty())
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = if (mode == SocialPostType.REVIEW) "Publicar Review" else "Novo Post no Feed",
        subtitle = if (mode == SocialPostType.REVIEW) {
            "Salva no seu progresso e compartilha com toda a família."
        } else {
            "Dicas, conquistas, convites ou qualquer papo com os amigos."
        },
        icon = if (mode == SocialPostType.REVIEW) Icons.Rounded.RateReview else Icons.Rounded.DynamicFeed,
        footer = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("feed_composer_cancel")
            ) {
                Text("Cancelar")
            }
            Button(
                enabled = canSubmit,
                onClick = {
                    if (mode == SocialPostType.TEXT) {
                        onSubmitTextPost(
                            postText.trim(),
                            selectedGameTitle.trim().takeIf { it.isNotBlank() },
                            selectedCoverUrl,
                            wantCoop
                        )
                    } else {
                        onSubmitReviewPost(
                            selectedGameTitle.trim(),
                            status,
                            rating,
                            postText.trim(),
                            wantCoop,
                            selectedCoverUrl
                        )
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("feed_composer_submit")
            ) {
                Text(if (mode == SocialPostType.REVIEW) "Publicar Review" else "Publicar")
            }
        }
    ) {
        // Mode switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = mode == SocialPostType.TEXT,
                onClick = { mode = SocialPostType.TEXT },
                label = { Text("Post de Texto") },
                leadingIcon = {
                    Icon(Icons.Rounded.DynamicFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("feed_mode_text")
            )
            FilterChip(
                selected = mode == SocialPostType.REVIEW,
                onClick = { mode = SocialPostType.REVIEW },
                label = { Text("Review de Jogo") },
                leadingIcon = {
                    Icon(Icons.Rounded.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("feed_mode_review")
            )
        }

        // Game picker (required for Review, optional tag for Text)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (mode == SocialPostType.REVIEW) "Jogo da review *" else "Marcar um jogo (opcional)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            FilterChip(
                selected = showExternalSearch,
                onClick = { showExternalSearch = !showExternalSearch },
                label = { Text("Buscar capa") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            )
        }

        if (catalogGames.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                catalogGames.take(15).forEach { game ->
                    val isSelected = selectedGameTitle.equals(game.title, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (isSelected && mode == SocialPostType.TEXT) {
                                    selectedGameTitle = ""
                                    selectedCoverUrl = null
                                } else {
                                    applyGameSelection(game.title, game.coverUrl)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GameCoverArtwork(
                                title = game.title,
                                coverUrl = game.coverUrl,
                                watermarkSize = 14.dp,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Text(
                                text = game.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        if (showExternalSearch) {
            GameDatabaseSearchSection(
                selectedCoverUrl = selectedCoverUrl,
                selectedTitlePreview = selectedGameTitle,
                onClearCover = { selectedCoverUrl = null },
                onSelectResult = { res, _ ->
                    applyGameSelection(res.title, res.coverUrl)
                    showExternalSearch = false
                }
            )
        }

        OutlinedTextField(
            value = selectedGameTitle,
            onValueChange = { selectedGameTitle = it.take(120) },
            label = {
                Text(if (mode == SocialPostType.REVIEW) "Nome do jogo" else "Jogo marcado (opcional)")
            },
            placeholder = { Text("Ex: Elden Ring, Hollow Knight...") },
            singleLine = true,
            trailingIcon = {
                if (selectedGameTitle.isNotBlank()) {
                    IconButton(onClick = {
                        selectedGameTitle = ""
                        selectedCoverUrl = null
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Limpar jogo")
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feed_composer_game_input")
        )

        if (mode == SocialPostType.REVIEW) {
            // Star rating selector
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sua Nota",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (rating > 0) "$rating / 5 estrelas" else "Sem nota",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { rating = star },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("feed_rating_star_$star")
                            ) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "$star estrelas",
                                    tint = if (star <= rating) Color(0xFFF9B24E) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Status pills
            Text(
                text = "Status no jogo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GameStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = { Text(st.label) }
                    )
                }
            }
        }

        // Main text input (post body or review body)
        OutlinedTextField(
            value = postText,
            onValueChange = { postText = it.take(1000) },
            label = {
                Text(if (mode == SocialPostType.REVIEW) "O que você achou do jogo?" else "O que tá rolando?")
            },
            placeholder = {
                Text(
                    if (mode == SocialPostType.REVIEW) {
                        "Conte sua experiência, pontos fortes... Use ||texto|| para esconder spoilers."
                    } else {
                        "Compartilhe uma jogada, ideia ou chame a galera... Use ||spoiler|| se precisar!"
                    }
                )
            },
            minLines = 3,
            maxLines = 6,
            supportingText = {
                Text("${postText.length}/1000 • Suporta @menções e ||spoiler||")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feed_composer_text_input")
        )

        // Co-op intent toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = wantCoop,
                onClick = { wantCoop = !wantCoop },
                label = {
                    Text(if (mode == SocialPostType.REVIEW) "Topo jogar Co-op" else "Chamando pra Co-op")
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
            if (mode == SocialPostType.REVIEW) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Sincroniza com seu catálogo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
