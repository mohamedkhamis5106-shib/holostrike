package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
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
    small = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
    medium = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
    large = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp),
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
