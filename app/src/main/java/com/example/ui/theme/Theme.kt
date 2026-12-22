package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.domain.model.VisualStyle

@Immutable
data class StyleTokens(
    val style: VisualStyle = VisualStyle.EXPRESSIVE,
    val cardCorner: Dp = 24.dp,
    val imageCardCorner: Dp = 22.dp,
    val sheetCorner: Dp = 28.dp,
    val buttonCorner: Dp = 999.dp,
    val inputCorner: Dp = 24.dp,
    val showHairlineBorder: Boolean = false,
    val borderWidth: Dp = 1.dp,
    val cardElevation: Dp = 0.dp,
    val gridSpacing: Dp = 12.dp,
    val screenPadding: Dp = 16.dp
)

val LocalStyleTokens = staticCompositionLocalOf { StyleTokens() }

private val LightColors = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = TealOnPrimaryLight,
    primaryContainer = TealPrimaryContainerLight,
    onPrimaryContainer = TealOnPrimaryContainerLight,
    secondary = MintSecondaryLight,
    onSecondary = MintOnSecondaryLight,
    secondaryContainer = MintSecondaryContainerLight,
    onSecondaryContainer = MintOnSecondaryContainerLight,
    tertiary = AquaTertiaryLight,
    onTertiary = AquaOnTertiaryLight,
    tertiaryContainer = AquaTertiaryContainerLight,
    onTertiaryContainer = AquaOnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight
)

private val DarkColors = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = TealOnPrimaryDark,
    primaryContainer = TealPrimaryContainerDark,
    onPrimaryContainer = TealOnPrimaryContainerDark,
    secondary = MintSecondaryDark,
    onSecondary = MintOnSecondaryDark,
    secondaryContainer = MintSecondaryContainerDark,
    onSecondaryContainer = MintOnSecondaryContainerDark,
    tertiary = AquaTertiaryDark,
    onTertiary = AquaOnTertiaryDark,
    tertiaryContainer = AquaTertiaryContainerDark,
    onTertiaryContainer = AquaOnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark
)

private fun applyStyleOverrides(
    base: ColorScheme,
    style: VisualStyle,
    isDark: Boolean
): ColorScheme = when (style) {
    VisualStyle.EXPRESSIVE -> base
    VisualStyle.MINIMALIST -> if (!isDark) {
        base.copy(
            background = MinimalBackgroundLight,
            surface = MinimalBackgroundLight,
            surfaceContainerLowest = SurfaceContainerLowestLight,
            surfaceContainerLow = MinimalSurfaceContainerLight,
            surfaceContainer = MinimalSurfaceContainerLight,
            outlineVariant = MinimalOutlineVariantLight
        )
    } else {
        base.copy(
            background = ColorSchemeNeutralDark,
            surface = ColorSchemeNeutralDark,
            surfaceContainerLow = ColorSchemeMinimalCardDark,
            surfaceContainer = ColorSchemeMinimalCardDark
        )
    }
    VisualStyle.OLED_BLACK -> base.copy(
        background = OledBackground,
        surface = OledBackground,
        surfaceContainerLowest = OledSurfaceLowest,
        surfaceContainerLow = OledSurfaceLow,
        surfaceContainer = OledSurface,
        surfaceContainerHigh = OledSurfaceHigh,
        surfaceContainerHighest = OledSurfaceHighest,
        outlineVariant = OledOutlineVariant
    )
}

private val ColorSchemeNeutralDark = androidx.compose.ui.graphics.Color(0xFF0E1212)
private val ColorSchemeMinimalCardDark = androidx.compose.ui.graphics.Color(0xFF151A1A)

private fun styleTokensFor(style: VisualStyle): StyleTokens = when (style) {
    VisualStyle.EXPRESSIVE -> StyleTokens(
        style = style,
        cardCorner = 24.dp,
        imageCardCorner = 22.dp,
        sheetCorner = 28.dp,
        buttonCorner = 999.dp,
        inputCorner = 24.dp,
        showHairlineBorder = false,
        cardElevation = 0.dp,
        gridSpacing = 12.dp,
        screenPadding = 16.dp
    )
    VisualStyle.MINIMALIST -> StyleTokens(
        style = style,
        cardCorner = 14.dp,
        imageCardCorner = 10.dp,
        sheetCorner = 20.dp,
        buttonCorner = 12.dp,
        inputCorner = 12.dp,
        showHairlineBorder = true,
        borderWidth = 1.dp,
        cardElevation = 0.dp,
        gridSpacing = 10.dp,
        screenPadding = 18.dp
    )
    VisualStyle.OLED_BLACK -> StyleTokens(
        style = style,
        cardCorner = 20.dp,
        imageCardCorner = 16.dp,
        sheetCorner = 26.dp,
        buttonCorner = 999.dp,
        inputCorner = 20.dp,
        showHairlineBorder = true,
        borderWidth = 0.7.dp,
        cardElevation = 0.dp,
        gridSpacing = 10.dp,
        screenPadding = 16.dp
    )
}

@Composable
fun ImageGrabTheme(
    visualStyle: VisualStyle = VisualStyle.EXPRESSIVE,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    language: AppLanguage = AppLanguage.fromSystemLocale(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        visualStyle == VisualStyle.OLED_BLACK -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> DarkColors
        else -> LightColors
    }

    val finalColorScheme = applyStyleOverrides(baseScheme, visualStyle, useDark)
    val tokens = styleTokensFor(visualStyle)
    val shapes = Shapes(
        small = RoundedCornerShape(if (visualStyle == VisualStyle.MINIMALIST) 8.dp else 14.dp),
        medium = RoundedCornerShape(tokens.imageCardCorner),
        large = RoundedCornerShape(tokens.cardCorner),
        extraLarge = RoundedCornerShape(tokens.sheetCorner)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalStyleTokens provides tokens) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = imageGrabTypography(language),
            shapes = shapes,
            content = content
        )
    }
}
