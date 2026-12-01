package com.example.ui.modals

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.SquadWrappedData
import com.example.ui.SquadVaultUiState
import com.example.ui.theme.LocalSquadColors

/**
 * Full-screen interactive SquadVault Wrapped story overlay with segmented progress bars,
 * animated slide transitions, and one-tap summary sharing for WhatsApp/Discord.
 */
@Composable
fun WrappedStoryOverlay(
    state: SquadVaultUiState,
    wrapped: SquadWrappedData,
    onDismiss: () -> Unit
) {
    val totalSlides = 5
    var slideIndex by remember { mutableIntStateOf(0) }
    var copiedSummary by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val ext = LocalSquadColors.current

    val familyName = state.activeFamily?.name ?: "Seu Squad"
    val totalSessions = state.live.playLogs.size
    val uniqueGames = remember(state.live.playLogs) {
        state.live.playLogs.map { it.gameKey }.distinct().size
    }
    val totalTimeLabel = "${wrapped.totalMinutes / 60}h ${wrapped.totalMinutes % 60}m"

    val shareText = remember(wrapped, familyName, totalSessions, uniqueGames) {
        buildString {
            appendLine("✨ SquadVault Wrapped ${wrapped.year} — $familyName")
            appendLine("⏱️ Tempo total: $totalTimeLabel ($totalSessions sessões)")
            appendLine("🎮 Jogo mais jogado: ${wrapped.topGameTitle}")
            appendLine("🏆 ${wrapped.gamesBeaten} zerados · ${wrapped.gamesPlatinated} platinas")
            appendLine("🤝 Dupla favorita: ${wrapped.favoritePartnerName} (${wrapped.coopEventsJoined} co-ops)")
            appendLine("🎖️ Badges desbloqueadas: ${wrapped.unlockedBadgesCount}/8 · Pontualidade ${wrapped.punctualityPct}%")
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0E0B1A),
                            Color(0xFF080710),
                            Color(0xFF0E0B1A)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top progress bars + header
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(totalSlides) { idx ->
                            val filled = idx <= slideIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.2f)
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "SQUADVAULT WRAPPED ${wrapped.year}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fechar Wrapped",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Animated story slide card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = slideIndex,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * it / 4 } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -dir * it / 5 } +
                                    fadeOut(tween(160)))
                        },
                        label = "wrapped_slide_transition"
                    ) { currentSlide ->
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xFF151424),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                when (currentSlide) {
                                    0 -> {
                                        Text(
                                            text = "SLIDE 1 · O ANO EM NÚMEROS",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "$familyName não parou de jogar em ${wrapped.year}!",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        WrappedHeroStatBox(
                                            bigValue = totalTimeLabel,
                                            caption = "somadas em $totalSessions sessões registradas"
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WrappedMiniTile("🎮", "$uniqueGames", "Jogos\ndiferentes", Modifier.weight(1f))
                                            WrappedMiniTile("🏁", "${wrapped.gamesBeaten}", "Zerados\nno ano", Modifier.weight(1f))
                                            WrappedMiniTile("🏆", "${wrapped.gamesPlatinated}", "Platinas\n100%", Modifier.weight(1f))
                                        }
                                    }
                                    1 -> {
                                        Text(
                                            text = "SLIDE 2 · O VÍCIO OFICIAL",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "O jogo que mais dominou a biblioteca",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        WrappedHeroStatBox(
                                            bigValue = wrapped.topGameTitle,
                                            caption = "Líder absoluto nas sessões da temporada"
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WrappedMiniTile("⏱️", totalTimeLabel, "Horas\ntotais", Modifier.weight(1f))
                                            WrappedMiniTile("🔥", "${state.live.games.size}", "Jogos no\ncatálogo", Modifier.weight(1f))
                                        }
                                    }
                                    2 -> {
                                        Text(
                                            text = "SLIDE 3 · DUPLA & CO-OP",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Jogar junto sempre vale mais!",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        WrappedHeroStatBox(
                                            bigValue = wrapped.favoritePartnerName,
                                            caption = "Sua parceria mais frequente nas jogatinas"
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WrappedMiniTile("🤝", "${wrapped.coopEventsJoined}", "Jogatinas\nCo-op", Modifier.weight(1f))
                                            WrappedMiniTile("🎯", "${wrapped.punctualityPct}%", "Pontualidade\nnos slots", Modifier.weight(1f))
                                        }
                                    }
                                    3 -> {
                                        Text(
                                            text = "SLIDE 4 · CONQUISTAS & BADGES",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Suas insígnias da temporada",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        WrappedHeroStatBox(
                                            bigValue = "${wrapped.unlockedBadgesCount} / 8",
                                            caption = "badges desbloqueadas no SquadVault"
                                        )
                                        Text(
                                            text = "Continue registrando sessões, zerando jogos e mantendo a pontualidade nos slots para completar todas as 8 conquistas!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "SLIDE 5 · RESUMO DO SQUAD",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ext.statusAvailable,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Pronto para compartilhar com a galera!",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFF0E0E1A),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = shareText.trim(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.9f),
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom share CTA + Prev / Counter / Next
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(shareText))
                            copiedSummary = true
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("wrapped_copy_summary_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (copiedSummary) "Resumo copiado!" else "Copiar Resumo (WhatsApp/Discord)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { if (slideIndex > 0) slideIndex-- },
                            enabled = slideIndex > 0
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Anterior")
                        }

                        Text(
                            text = "${slideIndex + 1}/$totalSlides",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.72f)
                        )

                        OutlinedButton(
                            onClick = {
                                if (slideIndex < totalSlides - 1) slideIndex++ else onDismiss()
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                        ) {
                            Text(
                                text = if (slideIndex < totalSlides - 1) "Próximo" else "Concluir",
                                color = Color.White
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedHeroStatBox(bigValue: String, caption: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 22.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = bigValue,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WrappedMiniTile(
    emoji: String,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E0E1A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(emoji, fontSize = 20.sp)
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center
            )
        }
    }
}
