package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogGame
import com.example.data.model.GameCopy
import com.example.data.model.GameProgress
import com.example.data.model.GameStatus
import com.example.domain.ConcurrencyEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors

@Composable
fun CatalogScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddGame: (String, List<String>, Int, Boolean, Int, Int, List<GameCopy>) -> Unit,
    onSaveProgress: (String, GameStatus, Int, String?, Boolean, GameProgress?) -> Unit
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var filterCoopOnly by remember { mutableStateOf(false) }
    var showAddGame by remember { mutableStateOf(false) }
    var showRoulette by remember { mutableStateOf(false) }
    var editingProgressFor by remember { mutableStateOf<CatalogGame?>(null) }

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
    val games = remember(state.live.games, filterCoopOnly) {
        state.live.games
            .filter { !filterCoopOnly || it.coop }
            .sortedBy { it.title.lowercase() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddGame = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_game")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Adicionar jogo")
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Single compact bar: Filter + Roleta do Backlog
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !filterCoopOnly,
                            onClick = { filterCoopOnly = false },
                            label = { Text("Todos (${state.live.games.size})") }
                        )
                        FilterChip(
                            selected = filterCoopOnly,
                            onClick = { filterCoopOnly = !filterCoopOnly },
                            label = { Text("Co-op") }
                        )
                    }
                    Button(
                        onClick = { showRoulette = true },
                        enabled = state.live.games.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("backlog_roulette_btn")
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Roleta")
                    }
                }
            }

            if (games.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.SportsEsports,
                        title = "Catálogo vazio",
                        subtitle = "Adicione jogos das contas da família para acompanhar disponibilidade ao vivo e seu progresso global.",
                        actionLabel = "Adicionar Jogo",
                        onAction = { showAddGame = true }
                    )
                }
            } else {
                items(games, key = { it.id }) { game ->
                    val (free, total) = remember(game, state.live.accounts, state.live.activeSessions) {
                        ConcurrencyEngine.evaluateGameCopyAvailability(game, state.live.accounts, state.live.activeSessions)
                    }
                    val myProgress = progressByKey[game.gameKey]
                    SquadCard(onClick = { editingProgressFor = game }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(game.title, style = MaterialTheme.typography.titleMedium)
                                val meta = buildString {
                                    append("${game.releaseYear} · ~${game.estimatedHours}h")
                                    if (game.coop) append(" · Co-op ${game.maxCoopPlayers}p")
                                    if (game.genres.isNotEmpty()) append(" · ${game.genres.joinToString(", ")}")
                                }
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                text = if (total == 0) "Sem cópia" else "$free/$total livre",
                                color = if (free > 0) ext.statusAvailable else ext.statusInUse
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                val st = myProgress?.parsedStatus() ?: GameStatus.BACKLOG
                                StatusPill(st.label, MaterialTheme.colorScheme.primary)
                                if ((myProgress?.rating ?: 0) > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                                        Text("${myProgress?.rating}/5", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            TextButton(onClick = { editingProgressFor = game }) {
                                Text("Meu Progresso")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGame) {
        AddCatalogGameDialog(
            state = state,
            onConfirm = { title, genres, year, coop, maxP, hrs, copies ->
                onAddGame(title, genres, year, coop, maxP, hrs, copies)
                showAddGame = false
            },
            onDismiss = { showAddGame = false }
        )
    }

    editingProgressFor?.let { game ->
        val existing = progressByKey[game.gameKey]
        GameProgressDialog(
            game = game,
            existing = existing,
            onSave = { status, rating, review, wantCoop ->
                onSaveProgress(game.title, status, rating, review, wantCoop, existing)
                editingProgressFor = null
            },
            onDismiss = { editingProgressFor = null }
        )
    }

    if (showRoulette) {
        BacklogRouletteDialog(
            games = state.live.games,
            progressByKey = progressByKey,
            onDismiss = { showRoulette = false }
        )
    }
}

@Composable
private fun AddCatalogGameDialog(
    state: SquadVaultUiState,
    onConfirm: (String, List<String>, Int, Boolean, Int, Int, List<GameCopy>) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var genreInput by remember { mutableStateOf("RPG") }
    var hoursInput by remember { mutableStateOf("25") }
    var coop by remember { mutableStateOf(false) }
    var maxCoop by remember { mutableIntStateOf(4) }
    var selectedAccountId by remember { mutableStateOf(state.live.accounts.firstOrNull()?.id.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar Jogo ao Catálogo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Título do jogo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = genreInput,
                        onValueChange = { genreInput = it.take(40) },
                        label = { Text("Gênero") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hoursInput,
                        onValueChange = { hoursInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("Horas est.") },
                        singleLine = true,
                        modifier = Modifier.width(104.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = coop, onCheckedChange = { coop = it })
                    Text("Suporta Co-op (até $maxCoop jogadores)", style = MaterialTheme.typography.bodySmall)
                }
                if (state.live.accounts.isNotEmpty()) {
                    Text("Conta onde está a cópia", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.live.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val acc = state.live.accounts.firstOrNull { it.id == selectedAccountId }
                    val copies = if (acc != null) {
                        listOf(GameCopy(acc.id, acc.platform, 1))
                    } else emptyList()
                    onConfirm(
                        title.trim(),
                        genreInput.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        2026,
                        coop,
                        if (coop) maxCoop else 1,
                        hoursInput.toIntOrNull() ?: 15,
                        copies
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("Salvar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun GameProgressDialog(
    game: CatalogGame,
    existing: GameProgress?,
    onSave: (GameStatus, Int, String?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var status by remember(existing) { mutableStateOf(existing?.parsedStatus() ?: GameStatus.BACKLOG) }
    var rating by remember(existing) { mutableIntStateOf(existing?.rating ?: 0) }
    var review by remember(existing) { mutableStateOf(existing?.review.orEmpty()) }
    var wantCoop by remember(existing) { mutableStateOf(existing?.wantCoop ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Progresso Global · ${game.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sincronizado em todas as suas famílias", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                Text("Sua nota: $rating / 5", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { star ->
                        FilterChip(
                            selected = rating == star,
                            onClick = { rating = star },
                            label = { Text("★ $star") }
                        )
                    }
                }
                OutlinedTextField(
                    value = review,
                    onValueChange = { review = it.take(600) },
                    label = { Text("Mini review (opcional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = wantCoop, onCheckedChange = { wantCoop = it })
                    Text("Quero jogar em Co-op com o squad", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(status, rating, review.ifBlank { null }, wantCoop) }) { Text("Salvar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun BacklogRouletteDialog(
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
                (g.estimatedHours <= maxHours)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Roleta do Backlog") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Sorteado!", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(win.title, style = MaterialTheme.typography.titleMedium)
                            Text("~${win.estimatedHours}h · ${win.genres.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { picked = candidates.randomOrNull() },
                enabled = candidates.isNotEmpty()
            ) { Text("Girar Roleta!") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}
