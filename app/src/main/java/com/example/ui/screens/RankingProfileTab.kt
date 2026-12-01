package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Family
import com.example.data.model.MemberProfileSnapshot
import com.example.domain.BadgeStatus
import com.example.domain.BadgesEngine
import com.example.domain.SquadBadge
import com.example.ui.SquadVaultUiState
import com.example.ui.components.PlayerAvatar
import com.example.ui.theme.LocalSquadColors

/**
 * Interactive Player Profile & Live Automatic Badges view inside Ranking → Perfil.
 * Allows inspecting your own stats or peeking at any squad friend's profile & achievements.
 */
@Composable
fun RankingProfileTabContent(
    state: SquadVaultUiState,
    activeFamily: Family,
    selectedProfileUid: String,
    onSelectProfileUid: (String) -> Unit
) {
    val ext = LocalSquadColors.current
    val members = remember(activeFamily, state.currentUserId) {
        val all = activeFamily.allMembers()
        val me = all.firstOrNull { it.uid == state.currentUserId }
        val others = all.filter { it.uid != state.currentUserId }
        if (me != null) listOf(me) + others else all
    }

    val effectiveUid = remember(selectedProfileUid, members) {
        if (members.any { it.uid == selectedProfileUid }) selectedProfileUid
        else members.firstOrNull()?.uid ?: state.currentUserId
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Member selector header ("Seu Perfil · Espiar outro amigo:")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Seu Perfil · Espiar outro amigo:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                members.forEach { member ->
                    val isMe = member.uid == state.currentUserId
                    val selected = member.uid == effectiveUid
                    MemberPeekChip(
                        member = member,
                        isMe = isMe,
                        selected = selected,
                        onClick = { onSelectProfileUid(member.uid) }
                    )
                }
            }
        }

        AnimatedContent(
            targetState = effectiveUid,
            transitionSpec = {
                fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(150))
            },
            label = "profile_peek_transition"
        ) { targetUid ->
            val member = remember(activeFamily, targetUid) { activeFamily.memberSnapshot(targetUid) }
            val isMe = targetUid == state.currentUserId
            val targetProgress = if (isMe) state.globalGameProgress else emptyList()

            val stats = remember(
                targetUid,
                isMe,
                state.live.playLogs,
                targetProgress,
                state.live.accounts
            ) {
                BadgesEngine.computeMemberProfileStats(
                    userId = targetUid,
                    isCurrentUser = isMe,
                    playLogs = state.live.playLogs,
                    gameProgress = targetProgress,
                    accounts = state.live.accounts
                )
            }

            val memberBadges = remember(
                targetUid,
                state.live.playLogs,
                targetProgress,
                state.live.accounts,
                state.live.crowdfundGoals,
                state.live.scheduledEvents,
                state.live.settlementPayments
            ) {
                BadgesEngine.evaluateBadges(
                    userId = targetUid,
                    playLogs = state.live.playLogs,
                    gameProgress = targetProgress,
                    accounts = state.live.accounts,
                    crowdfunds = state.live.crowdfundGoals,
                    events = state.live.scheduledEvents,
                    payments = state.live.settlementPayments
                )
            }

            val unlockedCount = remember(memberBadges) { memberBadges.count { it.unlocked } }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Profile Card with Avatar + 2x2 Stat Grid
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_hero_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PlayerAvatar(
                                name = member.name,
                                colorHex = member.avatarColorHex,
                                size = 58.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = member.name.substringBefore(" "),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                    ) {
                                        Text(
                                            text = if (isMe) "Seu Perfil" else "Squad",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${member.handle} · $unlockedCount/${memberBadges.size} badges conquistadas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 2x2 Stats Grid
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileMiniStatTile(
                                    label = "Horas no Ano",
                                    value = formatProfileMinutes(stats.totalMinutes),
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileMiniStatTile(
                                    label = "Zerados / Platinas",
                                    value = "${stats.beatenCount} · ${stats.platinatedCount} 🏆",
                                    accent = Color(0xFFF2C94C),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileMiniStatTile(
                                    label = "Horas Emprestadas",
                                    value = formatProfileMinutes(stats.lentMinutes),
                                    accent = Color(0xFF34D399),
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileMiniStatTile(
                                    label = "Pontualidade",
                                    value = if (stats.totalTimedSessions > 0) {
                                        "${stats.punctualityPct}% (${stats.onTimeSessions}/${stats.totalTimedSessions})"
                                    } else {
                                        "100% (0/0)"
                                    },
                                    accent = Color(0xFF60A5FA),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Conquistas & Badges Automáticas Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Conquistas & Badges Automáticas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Calculadas ao vivo com seu histórico no SquadVault",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "$unlockedCount/${memberBadges.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // 2-Column Rich Achievement Badge Cards
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    memberBadges.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { badgeStatus ->
                                AchievementBadgeTile(
                                    status = badgeStatus,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberPeekChip(
    member: MemberProfileSnapshot,
    isMe: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("profile_peek_${member.uid}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerAvatar(
                name = member.name,
                colorHex = member.avatarColorHex,
                size = 24.dp
            )
            Text(
                text = buildString {
                    append(member.name.substringBefore(" "))
                    if (isMe) append(" (Você)")
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProfileMiniStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AchievementBadgeTile(
    status: BadgeStatus,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    val accent = badgeAccentColor(status.badge)
    val unlocked = status.unlocked
    val borderColor = if (unlocked) accent.copy(alpha = 0.55f) else ext.cardBorder
    val baseSurface = MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(if (unlocked) 1.25.dp else 1.dp, borderColor),
        modifier = modifier.testTag("achievement_badge_${status.badge.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (unlocked) {
                        Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.22f),
                                baseSurface.copy(alpha = 0.96f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                baseSurface.copy(alpha = 0.95f),
                                baseSurface.copy(alpha = 0.98f)
                            )
                        )
                    }
                )
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Top Row: Emoji Circle + Check/Lock indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (unlocked) accent.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, if (unlocked) accent.copy(alpha = 0.65f) else ext.cardBorder),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = status.badge.emoji, fontSize = 18.sp)
                        }
                    }

                    if (unlocked) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Desbloqueada",
                                tint = Color.Black,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Em progresso",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                // Title & Description
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = status.badge.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = status.badge.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Thin Progress Bar + Progress Caption
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val fillFraction = if (unlocked) 1f else status.progressFraction.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    ) {
                        if (fillFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fillFraction)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(if (unlocked) accent else accent.copy(alpha = 0.65f))
                            )
                        }
                    }

                    Text(
                        text = status.progressLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (unlocked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun badgeAccentColor(badge: SquadBadge): Color = when (badge) {
    SquadBadge.CORUJA -> Color(0xFFA855F7)
    SquadBadge.MECENAS -> Color(0xFF10B981)
    SquadBadge.RELOGIO_SUICO -> Color(0xFF38BDF8)
    SquadBadge.PLATINADOR -> Color(0xFFF59E0B)
    SquadBadge.CRITICO -> Color(0xFFF472B6)
    SquadBadge.MARATONISTA -> Color(0xFFFB923C)
    SquadBadge.ESPIRITO_COOP -> Color(0xFF818CF8)
    SquadBadge.PARCEIRO_RATEIO -> Color(0xFF2DD4BF)
}

private fun formatProfileMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
