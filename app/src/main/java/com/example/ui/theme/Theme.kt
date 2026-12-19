package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HoloColorScheme = darkColorScheme(
    primary = HoloCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = HoloCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = LootAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = SlateCard,
    onSecondaryContainer = TextPrimary,
    tertiary = AidEmerald,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    outline = SlateOutline,
    outlineVariant = SlateMuted,
    error = TeamRed,
    onError = TextPrimary,
)

val HoloShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun HoloStrikeTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HoloColorScheme,
        typography = HoloTypography,
        shapes = HoloShapes,
        content = content,
    )
}
