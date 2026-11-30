package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.PixEngine
import com.example.domain.QrCodeEncoder
import com.example.domain.formatBrlCents
import com.example.ui.theme.LocalSquadColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.parseHexColor

@Composable
fun SquadCard(
    modifier: Modifier = Modifier,
    highlightBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalSquadColors.current
    val baseModifier = if (onClick != null) {
        modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    } else modifier

    Surface(
        modifier = baseModifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, highlightBorder ?: ext.cardBorder),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun PlayerAvatar(
    name: String,
    colorHex: String,
    size: Dp = 32.dp,
    showOnlineDot: Boolean = false
) {
    val bg = parseHexColor(colorHex, MaterialTheme.colorScheme.primary)
    val initials = remember(name) {
        name.trim().split(Regex("\\s+")).take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "J" }
    }
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge,
                color = bg,
                fontWeight = FontWeight.Bold
            )
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(LocalSquadColors.current.statusAvailable)
            )
        }
    }
}

@Composable
fun EmptyModuleState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String = "empty_state_cta"
) {
    val ext = LocalSquadColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun PixQrDialog(
    recipientName: String,
    pixKey: String,
    pixCity: String,
    amountCents: Int,
    description: String,
    onConfirmPaid: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val brCode = remember(pixKey, recipientName, pixCity, amountCents) {
        if (pixKey.isBlank()) ""
        else PixEngine.generateBrCode(
            pixKey = pixKey,
            merchantName = recipientName,
            merchantCity = pixCity.ifBlank { "SAO PAULO" },
            amountCents = amountCents
        )
    }
    val qrMatrix = remember(brCode) {
        if (brCode.isNotBlank()) QrCodeEncoder.encode(brCode) else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Pix para $recipientName",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${formatBrlCents(amountCents)} • $description",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (qrMatrix == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$recipientName ainda não cadastrou uma Chave Pix em Editar Perfil & Pix.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(204.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size(204.dp)
                                .padding(12.dp)
                        ) {
                            val cell = size.width / qrMatrix.size
                            for (y in 0 until qrMatrix.size) {
                                for (x in 0 until qrMatrix.size) {
                                    if (qrMatrix.get(x, y)) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(x * cell, y * cell),
                                            size = Size(cell + 0.4f, cell + 0.4f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Chave: $pixKey",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(brCode))
                            copied = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("copy_pix_code_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (copied) "Pix Copia e Cola copiado!" else "Copiar Pix Copia e Cola")
                    }
                }
            }
        },
        confirmButton = {
            if (onConfirmPaid != null) {
                Button(
                    onClick = {
                        onConfirmPaid()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("confirm_pix_paid_button")
                ) {
                    Text("Marcar como Pago")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}

@Composable
fun RichChatText(
    text: String,
    modifier: Modifier = Modifier
) {
    var revealSpoilers by remember(text) { mutableStateOf(false) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val spoilerBg = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    val hasSpoiler = remember(text) { text.contains("||") }

    val annotated = remember(text, revealSpoilers, primaryColor, spoilerBg, onSurface) {
        buildAnnotatedString {
            val regex = Regex("(\\|\\|[^|]+\\|\\||@[A-Za-z0-9_]+)")
            var cursor = 0
            regex.findAll(text).forEach { match ->
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                val token = match.value
                when {
                    token.startsWith("||") && token.endsWith("||") -> {
                        val inner = token.removePrefix("||").removeSuffix("||")
                        if (revealSpoilers) {
                            withStyle(SpanStyle(background = primaryColor.copy(alpha = 0.16f), color = onSurface)) {
                                append(" $inner ")
                            }
                        } else {
                            withStyle(SpanStyle(background = spoilerBg, color = spoilerBg)) {
                                append(" [spoiler] ")
                            }
                        }
                    }
                    token.startsWith("@") -> {
                        withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.SemiBold)) {
                            append(token)
                        }
                    }
                    else -> append(token)
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }

    Column(modifier = modifier) {
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (hasSpoiler) Modifier.clickable { revealSpoilers = !revealSpoilers } else Modifier
        )
        if (hasSpoiler) {
            Text(
                text = if (revealSpoilers) "Toque para ocultar spoiler" else "Contém ||spoiler|| — toque para revelar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable { revealSpoilers = !revealSpoilers }
            )
        }
    }
}
