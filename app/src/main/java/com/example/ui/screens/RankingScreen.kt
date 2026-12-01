package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PlayLog
import com.example.data.model.PlayLogSource
import com.example.domain.BadgesEngine
import com.example.domain.LeaderboardEntry
import com.example.domain.RankingCategory
import com.example.domain.RankingEngine
import com.example.domain.RankingPeriod
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.SquadCard
import com.example.ui.components.SquadSegmentedBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor
import java.util.concurrent.TimeUnit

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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Placar, 1 = Perfil
    var selectedProfileUid by remember(state.currentUserId) { mutableStateOf(state.currentUserId) }
    var period by remember { mutableStateOf(RankingPeriod.MONTHLY) }
    var periodMenuOpen by remember { mutableStateOf(false) }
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

    val periodLogs = remember(state.live.playLogs, period) {
        val days = when (period) {
            RankingPeriod.WEEKLY -> 7L
            RankingPeriod.MONTHLY -> 30L
            RankingPeriod.ANNUAL -> 365L
        }
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)
        state.live.playLogs.filter { (it.playedAt?.toDate()?.time ?: 0L) >= cutoff }
    }

    val maxScore = remember(leaderboard) {
        leaderboard.maxOfOrNull { it.score }?.coerceAtLeast(1.0) ?: 1.0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Action Row: Placar | Perfil + '+ Sessão' + 'Wrapped' (Screenshot 8)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SquadSegmentedBar(
                    options = listOf("Placar", "Perfil"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = { showLogDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("ranking_manual_log_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Sessão", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }

                // Gradient Wrapped button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    Color(0xFF9C27B0).copy(alpha = 0.35f)
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenWrappedAndBadges)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("ranking_wrapped_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Wrapped", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Text("Wrapped", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // Period Dropdown Chip + Category Pills + Steam Sync
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { periodMenuOpen = true }
                                .testTag("ranking_period_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(period.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        DropdownMenu(expanded = periodMenuOpen, onDismissRequest = { periodMenuOpen = false }) {
                            RankingPeriod.entries.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.label) },
                                    onClick = {
                                        period = p
                                        periodMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    RankingCategory.entries.forEach { cat ->
                        val selected = category == cat
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else ext.cardBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { category = cat }
                                .testTag("ranking_cat_${cat.name.lowercase()}")
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Steam Sync Chip
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !state.isSyncingSteam) { onSyncSteam() }
                            .testTag("ranking_steam_sync_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (state.isSyncingSteam) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Sync, contentDescription = null, tint = Color(0xFF66C0F4), modifier = Modifier.size(15.dp))
                            }
                            Text("Sync Steam", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Visual Top-3 Podium Card (Screenshot 8)
            if (leaderboard.isNotEmpty()) {
                item {
                    PodiumCard(
                        category = category,
                        period = period,
                        entries = leaderboard.take(3),
                        periodLogs = periodLogs,
                        onOpenProfile = { uid ->
                            selectedProfileUid = uid
                            selectedTab = 1
                        }
                    )
                }
            }

            // Ranked Leaderboard Cards with progress bar & time source pills
            items(leaderboard, key = { "lb_${it.userId}" }) { entry ->
                val isMe = entry.userId == state.currentUserId
                val userLogs = remember(periodLogs, entry.userId) {
                    periodLogs.filter { it.userId == entry.userId }
                }
                val displayValue = remember(entry, category, userLogs) {
                    if (category == RankingCategory.MARATONISTA) {
                        formatMinutesHm(userLogs.sumOf { it.durationMinutes })
                    } else {
                        entry.formattedValue
                    }
                }
                val fraction = (entry.score / maxScore).toFloat().coerceIn(0.04f, 1f)
                val barColor = parseHexColor(entry.avatarColorHex, MaterialTheme.colorScheme.primary)
                val rankColor = when (entry.rank) {
                    1 -> Color(0xFFF2C94C)
                    2 -> Color(0xFFCBD5E1)
                    3 -> Color(0xFFD98A54)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                SquadCard(
                    highlightBorder = if (isMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else null,
                    onClick = {
                        selectedProfileUid = entry.userId
                        selectedTab = 1
                    },
                    modifier = Modifier.testTag("leaderboard_row_${entry.userId}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = rankColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = rankColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            PlayerAvatar(entry.displayName, entry.avatarColorHex, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.displayName.substringBefore(" "),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (isMe) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = "Você",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${userLogs.size} sessões no período",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayValue,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )

                    // Time source breakdown pills (Timer / Steam / Manual)
                    val timerMins = userLogs.filter { it.source == PlayLogSource.SESSION_TIMER.raw }.sumOf { it.durationMinutes }
                    val steamMins = userLogs.filter { it.source == PlayLogSource.STEAM_SYNC.raw }.sumOf { it.durationMinutes }
                    val manualMins = userLogs.filter { it.source == PlayLogSource.MANUAL.raw }.sumOf { it.durationMinutes }
                    if (timerMins > 0 || steamMins > 0 || manualMins > 0) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (timerMins > 0) SourcePill("Timer ${formatMinutesHm(timerMins)}")
                            if (steamMins > 0) SourcePill("Steam ${formatMinutesHm(steamMins)}")
                            if (manualMins > 0) SourcePill("Manual ${formatMinutesHm(manualMins)}")
                        }
                    }
                }
            }
        } else {
            item(key = "ranking_profile_tab_body") {
                RankingProfileTabContent(
                    state = state,
                    activeFamily = activeFamily,
                    selectedProfileUid = selectedProfileUid,
                    onSelectProfileUid = { selectedProfileUid = it }
                )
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
private fun PodiumCard(
    category: RankingCategory,
    period: RankingPeriod,
    entries: List<LeaderboardEntry>,
    periodLogs: List<PlayLog>,
    onOpenProfile: (userId: String) -> Unit
) {
    val first = entries.getOrNull(0)
    val second = entries.getOrNull(1)
    val third = entries.getOrNull(2)

    fun valueFor(e: LeaderboardEntry): String = if (category == RankingCategory.MARATONISTA) {
        formatMinutesHm(periodLogs.filter { it.userId == e.userId }.sumOf { it.durationMinutes })
    } else {
        e.formattedValue
    }

    SquadCard {
        Text(
            text = "${category.label} · ${period.label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            if (second != null) {
                PodiumColumn(
                    entry = second,
                    rankLabel = "2º",
                    valueText = valueFor(second),
                    accent = Color(0xFFCBD5E1),
                    isWinner = false,
                    blockHeight = 64.dp,
                    onClick = { onOpenProfile(second.userId) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            if (first != null) {
                PodiumColumn(
                    entry = first,
                    rankLabel = "1º",
                    valueText = valueFor(first),
                    accent = Color(0xFFF2C94C),
                    isWinner = true,
                    blockHeight = 84.dp,
                    onClick = { onOpenProfile(first.userId) },
                    modifier = Modifier.weight(1.1f)
                )
            }

            if (third != null) {
                PodiumColumn(
                    entry = third,
                    rankLabel = "3º",
                    valueText = valueFor(third),
                    accent = Color(0xFFD98A54),
                    isWinner = false,
                    blockHeight = 56.dp,
                    onClick = { onOpenProfile(third.userId) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    entry: LeaderboardEntry,
    rankLabel: String,
    valueText: String,
    accent: Color,
    isWinner: Boolean,
    blockHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isWinner) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = "1º lugar",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
        }
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .border(2.dp, accent, CircleShape)
                    .padding(2.dp)
            ) {
                PlayerAvatar(entry.displayName, entry.avatarColorHex, size = if (isWinner) 52.dp else 44.dp)
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent
            ) {
                Text(
                    text = rankLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = entry.displayName.substringBefore(" ") + if (isWinner) " ★" else "",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (isWinner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = if (isWinner) 0.18f else 0.1f),
            border = BorderStroke(1.dp, accent.copy(alpha = if (isWinner) 0.6f else 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(blockHeight)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isWinner) accent else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                Text(
                    text = "Ver perfil",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SourcePill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, LocalSquadColors.current.cardBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private fun formatMinutesHm(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

@Composable
private fun AddManualPlayLogDialog(
    suggestedGames: List<String>,
    onConfirm: (gameTitle: String, durationMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var gameTitle by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("") }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Registrar Horas Jogadas",
        subtitle = "Some sessões offline ou de console ao Ranking e Wrapped",
        icon = Icons.Rounded.EmojiEvents,
        footer = {
            val mins = minutesText.toIntOrNull() ?: 0
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    if (gameTitle.isNotBlank() && mins > 0) {
                        onConfirm(gameTitle.trim(), mins)
                        onDismiss()
                    }
                },
                enabled = gameTitle.isNotBlank() && mins > 0,
                shape = RoundedCornerShape(12.dp)
            ) { Text("Registrar") }
        }
    ) {
        OutlinedTextField(
            value = gameTitle,
            onValueChange = { gameTitle = it.take(80) },
            label = { Text("Jogo") },
            placeholder = { Text("Ex: Baldur's Gate 3") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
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
            placeholder = { Text("Ex: 90") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("playlog_minutes_input")
        )
    }
}
