package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StakeDarkColorScheme = darkColorScheme(
    primary = StakeBluePrimary,
    onPrimary = Color.White,
    primaryContainer = StakeBluePressed,
    onPrimaryContainer = Color.White,
    secondary = StakeGreenWin,
    onSecondary = StakeGreenTextDark,
    secondaryContainer = StakeCardElevated,
    onSecondaryContainer = StakeTextPrimary,
    tertiary = StakeRedLoss,
    onTertiary = Color.White,
    background = StakeBgApp,
    onBackground = StakeTextPrimary,
    surface = StakeBgApp,
    onSurface = StakeTextPrimary,
    surfaceVariant = StakeCardElevated,
    onSurfaceVariant = StakeTextSecondary,
    surfaceContainerLowest = StakeBgDeep,
    surfaceContainerLow = StakeCardArena,
    surfaceContainer = StakeBgApp,
    surfaceContainerHigh = StakeCardElevated,
    surfaceContainerHighest = StakeSurfaceControl,
    outline = StakeBorder,
    outlineVariant = StakeSurfaceControl,
    error = StakeRedLoss,
    onError = Color.White
)

private val StakeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun StakeDiceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StakeDarkColorScheme,
        typography = StakeTypography,
        shapes = StakeShapes,
        content = content
    )
}
