package com.mahdidelavarz.finance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.mahdidelavarz.finance.R

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The user's current look. Hold it in state: changing it recolors everything. */
data class ThemeChoice(
    val palette: AppPalette = Palettes.Default,
    val mode: ThemeMode = ThemeMode.SYSTEM,
)

private val LocalAppColors = staticCompositionLocalOf { Palettes.Default.light }

object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

@Composable
fun AppTheme(choice: ThemeChoice = ThemeChoice(), content: @Composable () -> Unit) {
    val dark = choice.isDark()
    val colors = if (dark) choice.palette.dark else choice.palette.light
    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(colors.toMaterial(dark), typography = AppTypography, content = content)
    }
}

@Composable
fun ThemeChoice.isDark() = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Lets stock Material controls follow the palette. */
private fun AppColors.toMaterial(dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = action,
        onPrimary = onAction,
        secondaryContainer = action,
        onSecondaryContainer = onAction,
        background = canvas,
        onBackground = text,
        surface = surface,
        onSurface = text,
        onSurfaceVariant = textMuted,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        outline = textMuted,
        outlineVariant = line,
        error = expense,
        onError = surface,
    )

@OptIn(ExperimentalTextApi::class)
private val Vazirmatn = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold).map { weight ->
        Font(
            R.font.vazirmatn,
            weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontFamily = Vazirmatn, fontWeight = FontWeight.Bold),
        bodyLarge = bodyLarge.copy(fontFamily = Vazirmatn),
        bodyMedium = bodyMedium.copy(fontFamily = Vazirmatn),
        bodySmall = bodySmall.copy(fontFamily = Vazirmatn),
        labelLarge = labelLarge.copy(fontFamily = Vazirmatn),
        labelMedium = labelMedium.copy(fontFamily = Vazirmatn),
    )
}
