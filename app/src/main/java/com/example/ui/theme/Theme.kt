package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalSquadColors = staticCompositionLocalOf {
    AppThemePreset.VAULT_DARK.toExtendedColors()
}

val SquadVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SquadVaultTheme(
    preset: AppThemePreset = AppThemePreset.VAULT_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = preset.toColorScheme()
    val extendedColors = preset.toExtendedColors()

    CompositionLocalProvider(LocalSquadColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SquadVaultTypography,
            shapes = SquadVaultShapes,
            content = content
        )
    }
}
