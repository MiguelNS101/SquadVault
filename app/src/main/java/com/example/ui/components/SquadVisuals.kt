package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.example.data.model.AccountRuleProfile
import com.example.ui.theme.LocalSquadColors
import kotlin.math.abs

fun platformAccentColor(profile: AccountRuleProfile): Color = when (profile) {
    AccountRuleProfile.STEAM_FAMILY -> Color(0xFF66C0F4)
    AccountRuleProfile.PSN_PRIMARY_SECONDARY -> Color(0xFF4F8EF7)
    AccountRuleProfile.XBOX_HOME_DIRECT -> Color(0xFF52C41A)
    AccountRuleProfile.SWITCH_VIRTUAL_CARD,
    AccountRuleProfile.SWITCH_CLASSIC -> Color(0xFFFF5C77)
    AccountRuleProfile.STREAMING_POOL -> Color(0xFFF9B24E)
}

fun platformIcon(profile: AccountRuleProfile): ImageVector = when (profile) {
    AccountRuleProfile.STEAM_FAMILY -> Icons.Rounded.Computer
    AccountRuleProfile.PSN_PRIMARY_SECONDARY -> Icons.Rounded.SportsEsports
    AccountRuleProfile.XBOX_HOME_DIRECT -> Icons.Rounded.Gamepad
    AccountRuleProfile.SWITCH_VIRTUAL_CARD,
    AccountRuleProfile.SWITCH_CLASSIC -> Icons.Rounded.Gamepad
    AccountRuleProfile.STREAMING_POOL -> Icons.Rounded.LiveTv
}

data class GameArtPalette(
    val start: Color,
    val end: Color,
    val accent: Color,
    val watermark: ImageVector
)

fun gameArtPalette(seed: String): GameArtPalette {
    val palettes = listOf(
        GameArtPalette(Color(0xFF6B5A2E), Color(0xFF1A1B26), Color(0xFFF2C94C), Icons.Rounded.Shield),
        GameArtPalette(Color(0xFF1F5D6B), Color(0xFF131A26), Color(0xFF56CCF2), Icons.Rounded.Shield),
        GameArtPalette(Color(0xFF284687), Color(0xFF131626), Color(0xFF7AA2F7), Icons.Rounded.Explore),
        GameArtPalette(Color(0xFF7B335E), Color(0xFF191426), Color(0xFFF5C2E7), Icons.Rounded.Explore),
        GameArtPalette(Color(0xFF236E59), Color(0xFF121C22), Color(0xFFA6E3A1), Icons.Rounded.SportsEsports),
        GameArtPalette(Color(0xFF66388A), Color(0xFF171326), Color(0xFFCBA6F7), Icons.Rounded.Star)
    )
    val idx = abs(seed.lowercase().hashCode()) % palettes.size
    return palettes[idx]
}

fun gameCoverBrush(palette: GameArtPalette): Brush = Brush.linearGradient(
    colors = listOf(
        palette.start.copy(alpha = 0.92f),
        palette.end.copy(alpha = 0.98f)
    )
)

@Composable
fun GameCoverArtwork(
    title: String,
    coverUrl: String?,
    modifier: Modifier = Modifier,
    showBottomScrim: Boolean = false,
    watermarkSize: Dp = 44.dp,
    watermarkAlignment: Alignment = Alignment.Center,
    customWatermark: ImageVector? = null
) {
    val palette = gameArtPalette(title)
    Box(
        modifier = modifier.background(gameCoverBrush(palette))
    ) {
        Icon(
            imageVector = customWatermark ?: palette.watermark,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .size(watermarkSize)
                .align(watermarkAlignment)
                .padding(end = if (watermarkAlignment == Alignment.CenterEnd) 10.dp else 0.dp)
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = "Capa de $title",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (showBottomScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.34f),
                                0.42f to Color.Black.copy(alpha = 0.18f),
                                1.0f to Color(0xFF0E1018).copy(alpha = 0.92f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
fun SquadSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = modifier.height(46.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Limpar busca",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SquadSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(idx) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
