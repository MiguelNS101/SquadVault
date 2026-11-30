package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PlayLogSource
import com.example.domain.RankingCategory
import com.example.domain.RankingEngine
import com.example.domain.RankingPeriod
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors

@Composable
fun RankingScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onAddManualPlayLog: (gameTitle: String, durationMinutes: Int) -> Unit,
    onSyncSteam: () -> Unit,
    onOpenWrappedAndBadges: () -> Unit
) {
    val activeFamily = state.activeFamily
    val ext = LocalSquadColors.current
    var period by remember { mutableStateOf(RankingPeriod.MONTHLY) }
    var category by remember { mutableStateOf(RankingCategory.MARATONISTA) }
    var showLogDialog by remember { mutableStateOf(false) }

    if (activeFamily == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.EmojiEvents,
                title = "Ranking do Squad vazio",
                subtitle = "Crie ou entre em uma família para acompanhar horas jogadas, platinas, pontualidade e SquadVault Wrapped.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily,
                testTag = "empty_ranking_no_family_cta"
            )
        }
        return
    }

    val leaderboard = remember(
        activeFamily,
        category,
        period,
        state.live.playLogs,
        state.live.accounts,
        state.live.crowdfundGoals,
        state.globalGameProgress
    ) {
        RankingEngine.computeLeaderboard(
            family = activeFamily,
            category = category,
            period = period,
            playLogs = state.live.playLogs,
            accounts = state.live.accounts,
            crowdfunds = state.live.crowdfundGoals,
            currentUserProgress = state.globalGameProgress,
            currentUserId = state.currentUserId
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact actions bar: Log Manual, Sync Steam, Wrapped/Badges
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { showLogDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("ranking_manual_log_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Manual", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSyncSteam,
                    enabled = !state.isSyncingSteam,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("ranking_steam_sync_btn")
                ) {
                    if (state.isSyncingSteam) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Steam", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenWrappedAndBadges,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("ranking_wrapped_btn")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Wrapped e Badges", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Wrapped")
                }
            }
        }

        // Single compact horizontal strip for Period + Category
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RankingPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = { period = p },
                            label = { Text(p.label) },
                            modifier = Modifier.testTag("ranking_period_${p.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RankingCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("ranking_cat_${cat.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Leaderboard entries immediately above the fold
        items(leaderboard, key = { "lb_${it.userId}" }) { entry ->
            val isMe = entry.userId == state.currentUserId
            val medal = when (entry.rank) {
                1 -> "🥇"
                2 -> "🥈"
                3 -> "🥉"
                else -> "#${entry.rank}"
            }

            SquadCard(
                highlightBorder = if (isMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else null,
                modifier = Modifier.testTag("leaderboard_row_${entry.userId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = medal,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(34.dp)
                        )
                        PlayerAvatar(entry.displayName, entry.avatarColorHex, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = entry.displayName + if (isMe) " (Você)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = entry.handle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = entry.formattedValue,
                        color = if (entry.rank == 1) ext.statusAvailable else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Recent Play Logs feed
        if (state.live.playLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Registros Recentes (${state.live.playLogs.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(state.live.playLogs.take(10), key = { "log_${it.id}" }) { log ->
                val member = activeFamily.memberSnapshot(log.userId)
                val sourceLabel = PlayLogSource.entries.firstOrNull { it.raw == log.source }?.label ?: "Manual"
                SquadCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.gameTitle, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${member.name} · ${log.durationMinutes} min · $sourceLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (log.source == PlayLogSource.SESSION_TIMER.raw) {
                            StatusPill(
                                text = if (log.wasOnTime) "No prazo" else "Atraso",
                                color = if (log.wasOnTime) ext.statusAvailable else ext.statusInUse
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogDialog) {
        AddManualPlayLogDialog(
            suggestedGames = state.live.games.map { it.title },
            onConfirm = onAddManualPlayLog,
            onDismiss = { showLogDialog = false }
        )
    }
}

@Composable
private fun AddManualPlayLogDialog(
    suggestedGames: List<String>,
    onConfirm: (gameTitle: String, durationMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var gameTitle by remember { mutableStateOf(suggestedGames.firstOrNull().orEmpty()) }
    var minutesText by remember { mutableStateOf("90") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Horas Jogadas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = gameTitle,
                    onValueChange = { gameTitle = it.take(80) },
                    label = { Text("Jogo") },
                    placeholder = { Text("Ex: Baldur's Gate 3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("playlog_game_input")
                )
                if (suggestedGames.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestedGames.take(6).forEach { title ->
                            FilterChip(
                                selected = gameTitle == title,
                                onClick = { gameTitle = title },
                                label = { Text(title) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Duração (minutos)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("playlog_minutes_input")
                )
            }
        },
        confirmButton = {
            val mins = minutesText.toIntOrNull() ?: 0
            Button(
                onClick = {
                    if (gameTitle.isNotBlank() && mins > 0) {
                        onConfirm(gameTitle.trim(), mins)
                        onDismiss()
                    }
                },
                enabled = gameTitle.isNotBlank() && mins > 0
            ) { Text("Registrar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
