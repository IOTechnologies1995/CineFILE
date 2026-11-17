package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val ColorTokenHighestDark = androidx.compose.ui.graphics.Color(0xFF2B303B)

private val CineFileDarkColorScheme = darkColorScheme(
    primary = CineCyan,
    onPrimary = CineBlack,
    primaryContainer = CineCyanContainerDark,
    onPrimaryContainer = CineCyanSoft,
    secondary = CineGrey300,
    onSecondary = CineBlack,
    secondaryContainer = CineSlateElevatedDark,
    onSecondaryContainer = CineWhite,
    tertiary = CineWhite,
    onTertiary = CineBlack,
    background = CineBlack,
    onBackground = CineWhite,
    surface = CineCharcoal,
    onSurface = CineWhite,
    surfaceVariant = CineSlateDark,
    onSurfaceVariant = CineGrey300,
    surfaceContainerLowest = CineBlack,
    surfaceContainerLow = CineCharcoal,
    surfaceContainer = CineSlateDark,
    surfaceContainerHigh = CineSlateElevatedDark,
    surfaceContainerHighest = ColorTokenHighestDark,
    outline = CineBorderDark,
    outlineVariant = CineGrey700,
    error = CineErrorDark,
    onError = CineBlack
)

private val CineFileLightColorScheme = lightColorScheme(
    primary = CineCyanDeep,
    onPrimary = CineWhite,
    primaryContainer = CineCyanContainerLight,
    onPrimaryContainer = CineBlack,
    secondary = CineGrey700,
    onSecondary = CineWhite,
    secondaryContainer = CineSurfaceLight,
    onSecondaryContainer = CineBlack,
    tertiary = CineCyanMid,
    onTertiary = CineWhite,
    background = CineWhite,
    onBackground = CineBlack,
    surface = CineOffWhite,
    onSurface = CineBlack,
    surfaceVariant = CineSurfaceLight,
    onSurfaceVariant = CineGrey700,
    surfaceContainerLowest = CineWhite,
    surfaceContainerLow = CineOffWhite,
    surfaceContainer = CineSurfaceLight,
    surfaceContainerHigh = CineGrey100,
    surfaceContainerHighest = CineBorderLight,
    outline = CineBorderLight,
    outlineVariant = CineGrey300,
    error = CineErrorLight,
    onError = CineWhite
)

val CineFileShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CineFileTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CineFileDarkColorScheme else CineFileLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CineFileShapes,
        content = content
    )
}
