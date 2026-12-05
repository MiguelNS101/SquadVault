package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Family
import com.example.data.model.GameStatus
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.parseHexColor

sealed interface PlayerScopeFilter {
    data object All : PlayerScopeFilter
    data object Mine : PlayerScopeFilter
    data object Friends : PlayerScopeFilter
    data class Specific(val uid: String) : PlayerScopeFilter
}

@Composable
fun playerAccentColor(
    family: Family,
    uid: String,
    fallback: Color = MaterialTheme.colorScheme.primary
): Color {
    val hex = family.memberSnapshot(uid).avatarColorHex
    return parseHexColor(hex, fallback)
}

@Composable
fun PlayerColorBadge(
    name: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    suffix: String? = null,
    compact: Boolean = false
) {
    val accent = parseHexColor(colorHex, MaterialTheme.colorScheme.primary)
    val first = name.trim().substringBefore(" ").ifBlank { name }
    val label = buildString {
        if (!prefix.isNullOrBlank()) {
            append(prefix)
            append(" ")
        }
        append(first)
        if (!suffix.isNullOrBlank()) {
            append(" · ")
            append(suffix)
        }
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.50f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 3.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 6.dp else 7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MemberStatusPill(
    memberName: String,
    colorHex: String,
    status: GameStatus,
    modifier: Modifier = Modifier,
    rating: Int = 0,
    isMe: Boolean = false
) {
    val playerAccent = parseHexColor(colorHex, MaterialTheme.colorScheme.primary)
    val statusIcon = when (status) {
        GameStatus.PLATINADO -> Icons.Rounded.EmojiEvents
        GameStatus.ZERADO -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.PlayArrow
    }
    val statusTint = when (status) {
        GameStatus.PLATINADO -> Color(0xFFF2C94C)
        GameStatus.ZERADO -> LocalSquadColors.current.statusAvailable
        else -> playerAccent
    }
    val shortName = if (isMe) "Você" else memberName.trim().substringBefore(" ").ifBlank { memberName }
    val text = buildString {
        append(shortName)
        append(" · ")
        append(status.label)
        if (rating > 0) append(" ★$rating")
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = playerAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, playerAccent.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(playerAccent)
            )
            Icon(
                imageVector = statusIcon,
                contentDescription = status.label,
                tint = statusTint,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlayerFilterBar(
    family: Family,
    currentUserId: String,
    selected: PlayerScopeFilter,
    onSelect: (PlayerScopeFilter) -> Unit,
    modifier: Modifier = Modifier,
    showFriendsOption: Boolean = true,
    mineLabel: String = "Meus"
) {
    val ext = LocalSquadColors.current
    val myProfile = family.memberSnapshot(currentUserId)
    val myColor = parseHexColor(myProfile.avatarColorHex, MaterialTheme.colorScheme.primary)
    val otherMembers = family.memberUids.filter { it != currentUserId }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Todos
        val allSelected = selected == PlayerScopeFilter.All
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (allSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (allSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else ext.cardBorder
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelect(PlayerScopeFilter.All) }
                .testTag("player_filter_all")
        ) {
            Text(
                text = "Todos",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }

        // Meus / Comigo (tinted in my family color)
        val mineSelected = selected == PlayerScopeFilter.Mine
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (mineSelected) myColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (mineSelected) myColor.copy(alpha = 0.85f) else myColor.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    onSelect(if (mineSelected) PlayerScopeFilter.All else PlayerScopeFilter.Mine)
                }
                .testTag("player_filter_mine")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(myColor))
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = if (mineSelected) myColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = mineLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (mineSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (mineSelected) myColor else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Amigos (all friends != me)
        if (showFriendsOption && otherMembers.isNotEmpty()) {
            val friendsSelected = selected == PlayerScopeFilter.Friends
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (friendsSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (friendsSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f) else ext.cardBorder
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onSelect(if (friendsSelected) PlayerScopeFilter.All else PlayerScopeFilter.Friends)
                    }
                    .testTag("player_filter_friends")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = if (friendsSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Amigos",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (friendsSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (friendsSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Individual family members in their exact family color
        otherMembers.forEach { memberUid ->
            val member = family.memberSnapshot(memberUid)
            val color = parseHexColor(member.avatarColorHex, MaterialTheme.colorScheme.primary)
            val isSelected = selected is PlayerScopeFilter.Specific && selected.uid == memberUid
            val first = member.name.trim().substringBefore(" ").ifBlank { member.name }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) color.copy(alpha = 0.24f) else color.copy(alpha = 0.08f),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) color else color.copy(alpha = 0.42f)
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onSelect(if (isSelected) PlayerScopeFilter.All else PlayerScopeFilter.Specific(memberUid))
                    }
                    .testTag("player_filter_member_$memberUid")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                    Text(
                        text = first,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isSelected) color else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
