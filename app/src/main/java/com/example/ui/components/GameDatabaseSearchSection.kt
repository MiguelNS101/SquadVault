package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.GameDatabaseClient
import com.example.data.remote.GameDetailsMetadata
import com.example.data.remote.GameSearchResult
import com.example.data.remote.GameSearchSource
import com.example.domain.formatBrlCents
import com.example.ui.theme.LocalSquadColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Multi-platform live autocomplete search box (Steam BR, Nintendo eShop, Xbox, PlayStation).
 * Selecting a result auto-fills title, platform, real cover artwork URL, BRL price, and metadata.
 */
@Composable
fun GameDatabaseSearchSection(
    selectedCoverUrl: String?,
    selectedTitlePreview: String,
    onClearCover: () -> Unit,
    onSelectResult: (GameSearchResult, GameDetailsMetadata?) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf(GameSearchSource.ALL) }
    var isSearching by remember { mutableStateOf(false) }
    var isFetchingDetails by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<GameSearchResult>>(emptyList()) }

    LaunchedEffect(query, selectedSource) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            results = emptyList()
            errorMsg = null
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        errorMsg = null
        delay(500L)
        GameDatabaseClient.searchGames(trimmed, selectedSource)
            .onSuccess { list ->
                results = list.take(6)
                errorMsg = if (list.isEmpty()) "Nenhum jogo encontrado nessa plataforma." else null
            }
            .onFailure {
                results = emptyList()
                errorMsg = "Não foi possível consultar a base de jogos agora."
            }
        isSearching = false
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(80) },
            label = { Text("Buscar jogo (Steam, Switch, Xbox, PSN)") },
            placeholder = { Text("Ex: Zelda, Elden Ring, Spider-Man...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                when {
                    isSearching || isFetchingDetails -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    query.isNotEmpty() -> IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Limpar busca", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("game_db_search_input")
        )

        // Platform filter strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GameSearchSource.entries.forEach { src ->
                FilterChip(
                    selected = selectedSource == src,
                    onClick = { selectedSource = src },
                    label = { Text(src.label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        if (!errorMsg.isNullOrBlank()) {
            Text(
                text = errorMsg.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (results.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    results.forEach { res ->
                        val platformBadgeColor = when {
                            res.sourcePlatform.contains("Switch", true) -> Color(0xFFE53935)
                            res.sourcePlatform.contains("PlayStation", true) -> Color(0xFF42A5F5)
                            res.sourcePlatform.contains("Xbox", true) -> Color(0xFF66BB6A)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val prefilled = if (res.prefilledGenres.isNotEmpty() || res.prefilledYear != null || res.prefilledCoop) {
                                        GameDetailsMetadata(
                                            releaseYear = res.prefilledYear,
                                            genres = res.prefilledGenres,
                                            coop = res.prefilledCoop,
                                            coverUrl = res.coverUrl.ifBlank { null }
                                        )
                                    } else null
                                    onSelectResult(res, prefilled)
                                    query = ""
                                    results = emptyList()
                                    val steamId = res.steamAppId
                                        ?: res.appId.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                                    if (steamId != null) {
                                        scope.launch {
                                            isFetchingDetails = true
                                            val details = GameDatabaseClient.fetchGameDetails(steamId)
                                            if (details != null) {
                                                val merged = GameDetailsMetadata(
                                                    releaseYear = details.releaseYear ?: res.prefilledYear,
                                                    genres = details.genres.ifEmpty { res.prefilledGenres },
                                                    coop = details.coop || res.prefilledCoop,
                                                    coverUrl = res.coverUrl.ifBlank { details.coverUrl.orEmpty() }.ifBlank { null }
                                                )
                                                onSelectResult(res, merged)
                                            }
                                            isFetchingDetails = false
                                        }
                                    }
                                }
                                .testTag("game_db_result_${res.appId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GameCoverArtwork(
                                    title = res.title,
                                    coverUrl = res.thumbnailUrl.ifBlank { res.coverUrl }.ifBlank { null },
                                    watermarkSize = 20.dp,
                                    modifier = Modifier
                                        .width(68.dp)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = res.title,
                                        style = MaterialTheme.typography.labelLarge,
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
                                            color = platformBadgeColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = res.sourcePlatform,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = platformBadgeColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        val priceLabel = when (val p = res.priceCentsBrl) {
                                            null -> null
                                            0 -> "Grátis"
                                            else -> formatBrlCents(p)
                                        }
                                        if (priceLabel != null) {
                                            Text(
                                                text = priceLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ext.statusAvailable
                                            )
                                        }
                                        if (res.discountPercent > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = ext.statusAvailable.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = "-${res.discountPercent}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ext.statusAvailable,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Preencher automaticamente",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!selectedCoverUrl.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GameCoverArtwork(
                        title = selectedTitlePreview.ifBlank { "Jogo" },
                        coverUrl = selectedCoverUrl,
                        watermarkSize = 20.dp,
                        modifier = Modifier
                            .width(84.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Capa oficial carregada",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Será exibida nos cards do app",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onClearCover, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remover capa",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
