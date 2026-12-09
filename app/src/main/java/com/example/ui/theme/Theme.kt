package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class GoldPulseColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val bullish: Color,
    val bullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val appleBlue: Color,
    val warning: Color
)

val LocalGoldPulseColors = staticCompositionLocalOf {
    GoldPulseColors(
        isDark = false,
        cardBorder = AppleLightBorder,
        bullish = BullishGreen,
        bullishContainer = BullishGreenBgLight,
        bearish = BearishRed,
        bearishContainer = BearishRedBgLight,
        gold = ChampagneGold,
        goldContainer = GoldContainerLight,
        appleBlue = AppleBlue,
        warning = WarningAmber
    )
}

private val LightColors = lightColorScheme(
    primary = ChampagneGold,
    onPrimary = Color.White,
    primaryContainer = GoldContainerLight,
    onPrimaryContainer = ChampagneGoldDark,
    secondary = AppleBlue,
    onSecondary = Color.White,
    background = AppleLightBackground,
    onBackground = AppleLightTextPrimary,
    surface = AppleLightSurface,
    onSurface = AppleLightTextPrimary,
    surfaceVariant = AppleLightSurfaceVariant,
    onSurfaceVariant = AppleLightTextSecondary,
    outline = AppleLightBorder,
    outlineVariant = AppleLightBorder,
    error = BearishRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = LuminousGold,
    onPrimary = Color(0xFF1A1404),
    primaryContainer = GoldContainerDark,
    onPrimaryContainer = LuminousGold,
    secondary = AppleBlueDark,
    onSecondary = Color.White,
    background = AppleDarkBackground,
    onBackground = AppleDarkTextPrimary,
    surface = AppleDarkSurface,
    onSurface = AppleDarkTextPrimary,
    surfaceVariant = AppleDarkSurfaceVariant,
    onSurfaceVariant = AppleDarkTextSecondary,
    outline = AppleDarkBorder,
    outlineVariant = AppleDarkBorder,
    error = BearishRedDark,
    onError = Color.White
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

@Composable
fun GoldPulseTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColors else LightColors
    val semanticColors = if (darkTheme) {
        GoldPulseColors(
            isDark = true,
            cardBorder = AppleDarkBorder,
            bullish = BullishGreenDark,
            bullishContainer = BullishGreenBgDark,
            bearish = BearishRedDark,
            bearishContainer = BearishRedBgDark,
            gold = LuminousGold,
            goldContainer = GoldContainerDark,
            appleBlue = AppleBlueDark,
            warning = WarningAmber
        )
    } else {
        GoldPulseColors(
            isDark = false,
            cardBorder = AppleLightBorder,
            bullish = BullishGreen,
            bullishContainer = BullishGreenBgLight,
            bearish = BearishRed,
            bearishContainer = BearishRedBgLight,
            gold = ChampagneGold,
            goldContainer = GoldContainerLight,
            appleBlue = AppleBlue,
            warning = WarningAmber
        )
    }

    CompositionLocalProvider(LocalGoldPulseColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
