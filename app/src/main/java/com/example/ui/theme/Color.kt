package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class AppThemePreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val bgHex: Long,
    val surfaceHex: Long,
    val surfaceElevatedHex: Long,
    val accentHex: Long,
    val secondaryHex: Long,
    val isDark: Boolean
) {
    VAULT_DARK(
        id = "vault_dark",
        displayName = "Vault Escuro",
        subtitle = "Padrão · Roxo Lavanda",
        bgHex = 0xFF181926,
        surfaceHex = 0xFF24273A,
        surfaceElevatedHex = 0xFF2E324B,
        accentHex = 0xFFCBA6F7,
        secondaryHex = 0xFF5EEAD4,
        isDark = true
    ),
    AMOLED_BLACK(
        id = "amoled_black",
        displayName = "AMOLED Preto",
        subtitle = "Contraste máximo OLED",
        bgHex = 0xFF07080D,
        surfaceHex = 0xFF12141F,
        surfaceElevatedHex = 0xFF1B1F30,
        accentHex = 0xFFC4B5FD,
        secondaryHex = 0xFF38BDF8,
        isDark = true
    ),
    CYBER_EMERALD(
        id = "cyber_emerald",
        displayName = "Esmeralda Cyber",
        subtitle = "Neon tático turquesa",
        bgHex = 0xFF0C1517,
        surfaceHex = 0xFF162428,
        surfaceElevatedHex = 0xFF1F3339,
        accentHex = 0xFF5EEAD4,
        secondaryHex = 0xFFA7F3D0,
        isDark = true
    ),
    NIGHT_OCEAN(
        id = "night_ocean",
        displayName = "Oceano Noturno",
        subtitle = "Azul abissal cristalino",
        bgHex = 0xFF0B1220,
        surfaceHex = 0xFF152036,
        surfaceElevatedHex = 0xFF1E2D4A,
        accentHex = 0xFF7DD3FC,
        secondaryHex = 0xFF93C5FD,
        isDark = true
    ),
    NIGHT_RUBY(
        id = "night_ruby",
        displayName = "Rubi Noturno",
        subtitle = "Carmesim e rosa vibrante",
        bgHex = 0xFF170F15,
        surfaceHex = 0xFF261822,
        surfaceElevatedHex = 0xFF362231,
        accentHex = 0xFFFDA4AF,
        secondaryHex = 0xFFFBBF24,
        isDark = true
    ),
    MODERN_LIGHT(
        id = "modern_light",
        displayName = "Claro Moderno",
        subtitle = "Limpo diurno violeta",
        bgHex = 0xFFF4F5FA,
        surfaceHex = 0xFFFFFFFF,
        surfaceElevatedHex = 0xFFEAECEF,
        accentHex = 0xFF6D28D9,
        secondaryHex = 0xFF0D9488,
        isDark = false
    );

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id == id } ?: VAULT_DARK
    }
}

@Immutable
data class SquadExtendedColors(
    val statusAvailable: Color,
    val statusInUse: Color,
    val statusOffered: Color,
    val statusUrgent: Color,
    val statusOffline: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val warningBanner: Color,
    val successContainer: Color
)

fun AppThemePreset.toColorScheme(): ColorScheme {
    val bg = Color(bgHex)
    val surface = Color(surfaceHex)
    val elevated = Color(surfaceElevatedHex)
    val primary = Color(accentHex)
    val secondary = Color(secondaryHex)

    return if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF12121A),
            primaryContainer = primary.copy(alpha = 0.18f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF0B1416),
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = secondary,
            tertiary = Color(0xFFFBBF24),
            onTertiary = Color(0xFF1F1600),
            background = bg,
            onBackground = Color(0xFFF1F5F9),
            surface = surface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = elevated,
            onSurfaceVariant = Color(0xFFA6ADC8),
            surfaceContainerLowest = bg,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = elevated,
            outline = Color(0xFF3E445E),
            outlineVariant = Color(0xFF2F3449),
            error = Color(0xFFF87171),
            onError = Color(0xFF2B0707),
            errorContainer = Color(0xFF451218),
            onErrorContainer = Color(0xFFFECACA)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.12f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondary.copy(alpha = 0.12f),
            onSecondaryContainer = secondary,
            tertiary = Color(0xFFD97706),
            onTertiary = Color.White,
            background = bg,
            onBackground = Color(0xFF111827),
            surface = surface,
            onSurface = Color(0xFF111827),
            surfaceVariant = elevated,
            onSurfaceVariant = Color(0xFF4B5563),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = Color(0xFFE2E6EE),
            outline = Color(0xFFD1D5DB),
            outlineVariant = Color(0xFFE5E7EB),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B)
        )
    }
}

fun AppThemePreset.toExtendedColors(): SquadExtendedColors = if (isDark) {
    SquadExtendedColors(
        statusAvailable = Color(0xFF34D399),
        statusInUse = Color(0xFFFBBF24),
        statusOffered = Color(0xFF38BDF8),
        statusUrgent = Color(0xFFFB7185),
        statusOffline = Color(0xFF94A3B8),
        cardBorder = Color(0xFF363B54),
        subtleSurface = Color(surfaceElevatedHex).copy(alpha = 0.65f),
        warningBanner = Color(0xFF3D2E14),
        successContainer = Color(0xFF11352B)
    )
} else {
    SquadExtendedColors(
        statusAvailable = Color(0xFF059669),
        statusInUse = Color(0xFFD97706),
        statusOffered = Color(0xFF0284C7),
        statusUrgent = Color(0xFFE11D48),
        statusOffline = Color(0xFF64748B),
        cardBorder = Color(0xFFE2E5F0),
        subtleSurface = Color(0xFFF1F3F9),
        warningBanner = Color(0xFFFEF3C7),
        successContainer = Color(0xFFD1FAE5)
    )
}

fun parseHexColor(hex: String?, fallback: Color = Color(0xFFCBA6F7)): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
