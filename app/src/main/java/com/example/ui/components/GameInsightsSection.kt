package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.GameInsights
import com.example.data.remote.GameInsightsClient
import com.example.data.remote.ItadPriceHistoryPoint
import com.example.data.remote.ItadPriceInsights
import com.example.data.remote.SteamLivePlayers
import com.example.data.remote.TimeToBeatInsights
import com.example.domain.formatBrlCents
import com.example.ui.theme.LocalSquadColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Loads and renders live Game Insights (Steam concurrent players, IGDB time-to-beat,
 * and IsThereAnyDeal BRL price & 12-month history chart).
 */
@Composable
fun GameInsightsSection(
    title: String,
    platform: String? = null,
    steamAppId: String? = null,
    showEmptyState: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalSquadColors.current
    var isLoading by remember(title, platform) { mutableStateOf(true) }
    var insights by remember(title, platform) { mutableStateOf<GameInsights?>(null) }
    var reloadNonce by remember(title, platform) { mutableIntStateOf(0) }

    LaunchedEffect(title, platform, steamAppId, reloadNonce) {
        isLoading = true
        insights = GameInsightsClient.fetchInsights(
            title = title,
            platform = platform,
            steamAppId = steamAppId,
            forceRefresh = reloadNonce > 0
        ).getOrNull()
        isLoading = false
    }

    if (isLoading && insights == null) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = modifier
                .fillMaxWidth()
                .testTag("game_insights_loading")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = "Buscando jogadores ao vivo, tempo e histórico de preços...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val data = insights
    if (data == null || !data.hasAnyData) {
        if (showEmptyState) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("game_insights_empty")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Sem dados extras disponíveis para este título no momento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { reloadNonce++ }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Tentar novamente",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("game_insights_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        data.steamPlayers?.let { live ->
            SteamLivePlayersBanner(
                players = live,
                isRefreshing = isLoading,
                onRefresh = { reloadNonce++ }
            )
        }

        data.timeToBeat?.takeIf { it.hasAnyTime }?.let { ttb ->
            TimeToBeatCard(ttb = ttb)
        }

        data.itad?.let { itad ->
            ItadPriceHistoryCard(itad = itad)
        }
    }
}

@Composable
private fun SteamLivePlayersBanner(
    players: SteamLivePlayers,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val ext = LocalSquadColors.current
    val formattedCount = remember(players.playerCount) {
        NumberFormat.getIntegerInstance(Locale("pt", "BR")).format(players.playerCount)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ext.statusAvailable.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_steam_live_players")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(ext.statusAvailable)
                )
                Icon(
                    imageVector = Icons.Rounded.People,
                    contentDescription = null,
                    tint = ext.statusAvailable,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "$formattedCount jogando agora",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.statusAvailable
                    )
                    Text(
                        text = "Jogadores ao vivo na Steam",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.size(36.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Atualizar jogadores ao vivo",
                        tint = ext.statusAvailable,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeToBeatCard(ttb: TimeToBeatInsights) {
    val ext = LocalSquadColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_time_to_beat")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Tempo para Zerar",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (ttb.count > 0) {
                    Text(
                        text = "${ttb.count} jogadores · IGDB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ttb.hastilyHours?.let { h ->
                    TimeToBeatTile(
                        label = "História",
                        hours = formatDurationHours(h),
                        accent = ext.statusAvailable,
                        modifier = Modifier.weight(1f)
                    )
                }
                ttb.normallyHours?.let { h ->
                    TimeToBeatTile(
                        label = "Com Extras",
                        hours = formatDurationHours(h),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                ttb.completelyHours?.let { h ->
                    TimeToBeatTile(
                        label = "100% / Platina",
                        hours = formatDurationHours(h),
                        accent = Color(0xFFF2C94C),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeToBeatTile(
    label: String,
    hours: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = hours,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ItadPriceHistoryCard(itad: ItadPriceInsights) {
    val ext = LocalSquadColors.current
    val isBrl = itad.currency.equals("BRL", ignoreCase = true)

    fun formatMoney(cents: Int): String = if (isBrl) {
        formatBrlCents(cents)
    } else {
        String.format(Locale.US, "%s %.2f", itad.currency, cents / 100.0)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            1.dp,
            if (itad.isAtHistoricLow) ext.statusAvailable.copy(alpha = 0.6f) else ext.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_itad_prices")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Histórico de Preços (PC)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (itad.isAtHistoricLow) {
                    StatusPill(text = "Menor histórico!", color = ext.statusAvailable)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itad.current?.let { cur ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalOffer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Melhor atual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = formatMoney(cur.priceCents),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (cur.discountPercent > 0) ext.statusAvailable else MaterialTheme.colorScheme.onSurface
                                )
                                if (cur.discountPercent > 0) {
                                    Text(
                                        text = "-${cur.discountPercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.statusAvailable
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = cur.shop,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cur.regularCents > cur.priceCents) {
                                    Text(
                                        text = formatMoney(cur.regularCents),
                                        style = MaterialTheme.typography.labelSmall,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                itad.lowest?.let { low ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.statusAvailable.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, ext.statusAvailable.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = ext.statusAvailable,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Menor histórico",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = formatMoney(low.priceCents),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ext.statusAvailable
                                )
                                if (low.discountPercent > 0) {
                                    Text(
                                        text = "-${low.discountPercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.statusAvailable
                                    )
                                }
                            }
                            val dateSuffix = formatShortMonthYear(low.timestamp)
                            Text(
                                text = if (dateSuffix.isNotBlank()) "${low.shop} · $dateSuffix" else low.shop,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (itad.history.size >= 2) {
                PriceHistoryChart(
                    points = itad.history,
                    formatMoney = ::formatMoney
                )
            }
        }
    }
}

@Composable
private fun PriceHistoryChart(
    points: List<ItadPriceHistoryPoint>,
    formatMoney: (Int) -> String
) {
    val ext = LocalSquadColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val lowColor = ext.statusAvailable
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)

    val minPrice = remember(points) { points.minOf { it.priceCents } }
    val maxPrice = remember(points) { points.maxOf { it.priceCents } }
    val minIdx = remember(points) { points.indexOfFirst { it.priceCents == minPrice }.coerceAtLeast(0) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Últimos 12 meses",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Mín ${formatMoney(minPrice)} · Máx ${formatMoney(maxPrice)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
        ) {
            val padX = 12.dp.toPx()
            val padY = 12.dp.toPx()
            val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
            val chartH = (size.height - padY * 2f).coerceAtLeast(1f)

            // Subtle horizontal reference guides
            for (step in 0..2) {
                val y = padY + (chartH * step / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(padX, y),
                    end = Offset(size.width - padX, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val range = (maxPrice - minPrice).coerceAtLeast(1)
            val coords = points.mapIndexed { idx, pt ->
                val x = padX + (chartW * idx / (points.size - 1).coerceAtLeast(1))
                val normY = if (maxPrice == minPrice) 0.5f else (pt.priceCents - minPrice).toFloat() / range.toFloat()
                val y = padY + chartH * (1f - normY)
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    lineTo(coords[i].x, coords[i].y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, padY + chartH)
                lineTo(coords.first().x, padY + chartH)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f),
                        primaryColor.copy(alpha = 0.02f)
                    ),
                    startY = padY,
                    endY = padY + chartH
                )
            )

            drawPath(
                path = linePath,
                color = primaryColor,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Highlight lowest price point & latest point
            val lowCoord = coords[minIdx]
            drawCircle(color = lowColor.copy(alpha = 0.25f), radius = 7.dp.toPx(), center = lowCoord)
            drawCircle(color = lowColor, radius = 3.8.dp.toPx(), center = lowCoord)

            val lastCoord = coords.last()
            drawCircle(color = primaryColor, radius = 3.5.dp.toPx(), center = lastCoord)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatShortMonthYear(points.first().timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatShortMonthYear(points.last().timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun WishlistInsightsBottomSheet(
    title: String,
    platform: String,
    coverUrl: String?,
    onDismiss: () -> Unit
) {
    SquadBottomSheet(
        onDismiss = onDismiss,
        title = title,
        subtitle = "Jogadores ao vivo, tempo para zerar e preços · $platform",
        icon = Icons.Rounded.AutoGraph,
        footer = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    ) {
        if (!coverUrl.isNullOrBlank()) {
            GameCoverArtwork(
                title = title,
                coverUrl = coverUrl,
                showBottomScrim = false,
                watermarkSize = 40.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.height(4.dp))
        }
        GameInsightsSection(
            title = title,
            platform = platform,
            showEmptyState = true
        )
    }
}

internal fun formatDurationHours(hours: Double): String {
    return if (hours >= 10.0) {
        "${hours.roundToInt()}h"
    } else {
        val rounded = (hours * 10.0).roundToInt() / 10.0
        if (rounded % 1.0 == 0.0) "${rounded.toInt()}h" else String.format(Locale("pt", "BR"), "%.1fh", rounded)
    }
}

private fun formatShortMonthYear(iso: String?): String {
    if (iso.isNullOrBlank() || iso.length < 7) return ""
    val year = iso.substring(0, 4)
    val month = when (iso.substring(5, 7)) {
        "01" -> "Jan"
        "02" -> "Fev"
        "03" -> "Mar"
        "04" -> "Abr"
        "05" -> "Mai"
        "06" -> "Jun"
        "07" -> "Jul"
        "08" -> "Ago"
        "09" -> "Set"
        "10" -> "Out"
        "11" -> "Nov"
        "12" -> "Dez"
        else -> return ""
    }
    return "$month/$year"
}
