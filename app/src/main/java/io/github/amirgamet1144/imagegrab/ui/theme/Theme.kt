package io.github.amirgamet1144.imagegrab.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
import io.github.amirgamet1144.imagegrab.domain.model.CustomThemeConfig
import io.github.amirgamet1144.imagegrab.domain.model.ThemeBorderStyle
import io.github.amirgamet1144.imagegrab.domain.model.ThemeDensity
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMode
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMotionStyle
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import java.util.Locale

@Immutable
data class StyleTokens(
    val style: VisualStyle = VisualStyle.IOS_GLASS,
    val isDark: Boolean = false,
    val oledTrueBlack: Boolean = false,
    val cardCorner: Dp = 26.dp,
    val imageCardCorner: Dp = 20.dp,
    val sheetCorner: Dp = 32.dp,
    val buttonCorner: Dp = 999.dp,
    val inputCorner: Dp = 999.dp,
    val showHairlineBorder: Boolean = true,
    val borderWidth: Dp = 0.75.dp,
    val borderAlpha: Float = 0.42f,
    val cardElevation: Dp = 2.dp,
    val glassSurfaceAlpha: Float = 0.86f,
    val gridSpacing: Dp = 10.dp,
    val screenPadding: Dp = 18.dp,
    val springDamping: Float = 0.78f,
    val springStiffness: Float = Spring.StiffnessMediumLow
) {
    val isGlass: Boolean get() = style == VisualStyle.IOS_GLASS
    val isUltraMinimal: Boolean get() = style == VisualStyle.ULTRA_MINIMALIST
    val isClassic: Boolean get() = style == VisualStyle.CLASSIC
    val useFloatingNavBar: Boolean get() = style == VisualStyle.IOS_GLASS
    val useTopIsland: Boolean get() = style == VisualStyle.IOS_GLASS
}

val LocalStyleTokens = staticCompositionLocalOf { StyleTokens() }

data class PalettePreviewColors(
    val seed: ColorPaletteSeed,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val container: Color
)

val CuratedPalettePreviews: List<PalettePreviewColors> = listOf(
    PalettePreviewColors(ColorPaletteSeed.TEAL, TealPrimaryLight, MintSecondaryLight, AquaTertiaryLight, TealPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.OCEAN, OceanPrimaryLight, OceanSecondaryLight, OceanTertiaryLight, OceanPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.INDIGO, IndigoPrimaryLight, IndigoSecondaryLight, IndigoTertiaryLight, IndigoPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.FOREST, ForestPrimaryLight, ForestSecondaryLight, ForestTertiaryLight, ForestPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.ROSE, RosePrimaryLight, RoseSecondaryLight, RoseTertiaryLight, RosePrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.CRIMSON, CrimsonPrimaryLight, CrimsonSecondaryLight, CrimsonTertiaryLight, CrimsonPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.CORAL, CoralPrimaryLight, CoralSecondaryLight, CoralTertiaryLight, CoralPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.AMBER, AmberPrimaryLight, AmberSecondaryLight, AmberTertiaryLight, AmberPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.GOLD, GoldPrimaryLight, GoldSecondaryLight, GoldTertiaryLight, GoldPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.EMERALD, EmeraldPrimaryLight, EmeraldSecondaryLight, EmeraldTertiaryLight, EmeraldPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.SAGE, SagePrimaryLight, SageSecondaryLight, SageTertiaryLight, SagePrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.MINT, MintPrimaryLight, MintPaletteSecondaryLight, MintTertiaryLight, MintPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.CYAN, CyanPrimaryLight, CyanSecondaryLight, CyanTertiaryLight, CyanPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.VIOLET, VioletPrimaryLight, VioletSecondaryLight, VioletTertiaryLight, VioletPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.LAVENDER, LavenderPrimaryLight, LavenderSecondaryLight, LavenderTertiaryLight, LavenderPrimaryContainerLight),
    PalettePreviewColors(ColorPaletteSeed.SLATE, SlatePrimaryLight, SlateSecondaryLight, SlateTertiaryLight, SlatePrimaryContainerLight)
)

fun parseHexColorOrNull(raw: String): Color? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    return Color(argb.toInt())
}

fun Color.toHexRgb(): String {
    val rgb = toArgb() and 0xFFFFFF
    return String.format(Locale.US, "#%06X", rgb)
}

fun autoOnColor(background: Color): Color =
    if (background.luminance() > 0.42f) Color(0xFF121516) else Color(0xFFFFFFFF)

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

private fun buildTonalPalette(
    base: ColorScheme,
    isDark: Boolean,
    primaryLight: Color,
    primaryContainerLight: Color,
    secondaryLight: Color,
    tertiaryLight: Color,
    primaryDark: Color,
    primaryContainerDark: Color,
    onPrimaryDark: Color,
    secondaryDark: Color,
    tertiaryDark: Color
): ColorScheme {
    return if (isDark) {
        val secContainer = lerp(primaryContainerDark, SurfaceDark, 0.35f)
        base.copy(
            primary = primaryDark,
            onPrimary = onPrimaryDark,
            primaryContainer = primaryContainerDark,
            onPrimaryContainer = primaryContainerLight,
            secondary = secondaryDark,
            onSecondary = autoOnColor(secondaryDark),
            secondaryContainer = secContainer,
            onSecondaryContainer = autoOnColor(secContainer),
            tertiary = tertiaryDark,
            onTertiary = autoOnColor(tertiaryDark)
        )
    } else {
        val secContainer = lerp(primaryContainerLight, Color.White, 0.25f)
        base.copy(
            primary = primaryLight,
            onPrimary = autoOnColor(primaryLight),
            primaryContainer = primaryContainerLight,
            onPrimaryContainer = autoOnColor(primaryContainerLight),
            secondary = secondaryLight,
            onSecondary = autoOnColor(secondaryLight),
            secondaryContainer = secContainer,
            onSecondaryContainer = autoOnColor(secContainer),
            tertiary = tertiaryLight,
            onTertiary = autoOnColor(tertiaryLight)
        )
    }
}

private fun paletteColorScheme(palette: ColorPaletteSeed, isDark: Boolean): ColorScheme {
    val base = if (isDark) DarkColors else LightColors
    return when (palette) {
        ColorPaletteSeed.TEAL -> base
        ColorPaletteSeed.OCEAN -> buildTonalPalette(
            base, isDark, OceanPrimaryLight, OceanPrimaryContainerLight, OceanSecondaryLight, OceanTertiaryLight,
            OceanPrimaryDark, OceanPrimaryContainerDark, OceanOnPrimaryDark, OceanSecondaryDark, OceanTertiaryDark
        )
        ColorPaletteSeed.INDIGO -> buildTonalPalette(
            base, isDark, IndigoPrimaryLight, IndigoPrimaryContainerLight, IndigoSecondaryLight, IndigoTertiaryLight,
            IndigoPrimaryDark, IndigoPrimaryContainerDark, IndigoOnPrimaryDark, IndigoSecondaryDark, IndigoTertiaryDark
        )
        ColorPaletteSeed.FOREST -> buildTonalPalette(
            base, isDark, ForestPrimaryLight, ForestPrimaryContainerLight, ForestSecondaryLight, ForestTertiaryLight,
            ForestPrimaryDark, ForestPrimaryContainerDark, ForestOnPrimaryDark, ForestSecondaryDark, ForestTertiaryDark
        )
        ColorPaletteSeed.ROSE -> buildTonalPalette(
            base, isDark, RosePrimaryLight, RosePrimaryContainerLight, RoseSecondaryLight, RoseTertiaryLight,
            RosePrimaryDark, RosePrimaryContainerDark, RoseOnPrimaryDark, RoseSecondaryDark, RoseTertiaryDark
        )
        ColorPaletteSeed.CRIMSON -> buildTonalPalette(
            base, isDark, CrimsonPrimaryLight, CrimsonPrimaryContainerLight, CrimsonSecondaryLight, CrimsonTertiaryLight,
            CrimsonPrimaryDark, CrimsonPrimaryContainerDark, CrimsonOnPrimaryDark, CrimsonSecondaryDark, CrimsonTertiaryDark
        )
        ColorPaletteSeed.CORAL -> buildTonalPalette(
            base, isDark, CoralPrimaryLight, CoralPrimaryContainerLight, CoralSecondaryLight, CoralTertiaryLight,
            CoralPrimaryDark, CoralPrimaryContainerDark, CoralOnPrimaryDark, CoralSecondaryDark, CoralTertiaryDark
        )
        ColorPaletteSeed.AMBER -> buildTonalPalette(
            base, isDark, AmberPrimaryLight, AmberPrimaryContainerLight, AmberSecondaryLight, AmberTertiaryLight,
            AmberPrimaryDark, AmberPrimaryContainerDark, AmberOnPrimaryDark, AmberSecondaryDark, AmberTertiaryDark
        )
        ColorPaletteSeed.GOLD -> buildTonalPalette(
            base, isDark, GoldPrimaryLight, GoldPrimaryContainerLight, GoldSecondaryLight, GoldTertiaryLight,
            GoldPrimaryDark, GoldPrimaryContainerDark, GoldOnPrimaryDark, GoldSecondaryDark, GoldTertiaryDark
        )
        ColorPaletteSeed.EMERALD -> buildTonalPalette(
            base, isDark, EmeraldPrimaryLight, EmeraldPrimaryContainerLight, EmeraldSecondaryLight, EmeraldTertiaryLight,
            EmeraldPrimaryDark, EmeraldPrimaryContainerDark, EmeraldOnPrimaryDark, EmeraldSecondaryDark, EmeraldTertiaryDark
        )
        ColorPaletteSeed.SAGE -> buildTonalPalette(
            base, isDark, SagePrimaryLight, SagePrimaryContainerLight, SageSecondaryLight, SageTertiaryLight,
            SagePrimaryDark, SagePrimaryContainerDark, SageOnPrimaryDark, SageSecondaryDark, SageTertiaryDark
        )
        ColorPaletteSeed.MINT -> buildTonalPalette(
            base, isDark, MintPrimaryLight, MintPrimaryContainerLight, MintPaletteSecondaryLight, MintTertiaryLight,
            MintPrimaryDark, MintPrimaryContainerDark, MintOnPrimaryDark, MintPaletteSecondaryDark, MintTertiaryDark
        )
        ColorPaletteSeed.CYAN -> buildTonalPalette(
            base, isDark, CyanPrimaryLight, CyanPrimaryContainerLight, CyanSecondaryLight, CyanTertiaryLight,
            CyanPrimaryDark, CyanPrimaryContainerDark, CyanOnPrimaryDark, CyanSecondaryDark, CyanTertiaryDark
        )
        ColorPaletteSeed.VIOLET -> buildTonalPalette(
            base, isDark, VioletPrimaryLight, VioletPrimaryContainerLight, VioletSecondaryLight, VioletTertiaryLight,
            VioletPrimaryDark, VioletPrimaryContainerDark, VioletOnPrimaryDark, VioletSecondaryDark, VioletTertiaryDark
        )
        ColorPaletteSeed.LAVENDER -> buildTonalPalette(
            base, isDark, LavenderPrimaryLight, LavenderPrimaryContainerLight, LavenderSecondaryLight, LavenderTertiaryLight,
            LavenderPrimaryDark, LavenderPrimaryContainerDark, LavenderOnPrimaryDark, LavenderSecondaryDark, LavenderTertiaryDark
        )
        ColorPaletteSeed.SLATE -> buildTonalPalette(
            base, isDark, SlatePrimaryLight, SlatePrimaryContainerLight, SlateSecondaryLight, SlateTertiaryLight,
            SlatePrimaryDark, SlatePrimaryContainerDark, SlateOnPrimaryDark, SlateSecondaryDark, SlateTertiaryDark
        )
    }
}

private val GlassBackgroundLight = Color(0xFFF2F6F7)
private val GlassSurfaceLowLight = Color(0xFFFFFFFF)
private val GlassSurfaceLight = Color(0xFFF7FAFB)
private val GlassBackgroundDark = Color(0xFF0C1113)
private val GlassSurfaceLowDark = Color(0xFF151C1F)
private val GlassSurfaceDark = Color(0xFF1A2226)
private val MinimalDarkBackground = Color(0xFF0D1011)
private val MinimalDarkCard = Color(0xFF131718)

private fun applyStyleOverrides(
    base: ColorScheme,
    style: VisualStyle,
    isDark: Boolean,
    oledTrueBlack: Boolean
): ColorScheme {
    val styled = when (style) {
        VisualStyle.IOS_GLASS -> if (!isDark) {
            base.copy(
                background = GlassBackgroundLight,
                surface = GlassBackgroundLight,
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = GlassSurfaceLowLight,
                surfaceContainer = GlassSurfaceLight,
                outlineVariant = base.outlineVariant.copy(alpha = 0.65f)
            )
        } else {
            base.copy(
                background = GlassBackgroundDark,
                surface = GlassBackgroundDark,
                surfaceContainerLowest = Color(0xFF090D0E),
                surfaceContainerLow = GlassSurfaceLowDark,
                surfaceContainer = GlassSurfaceDark,
                outlineVariant = Color(0xFF2E3A3E)
            )
        }
        VisualStyle.ULTRA_MINIMALIST -> if (!isDark) {
            base.copy(
                background = MinimalBackgroundLight,
                surface = MinimalBackgroundLight,
                surfaceContainerLowest = SurfaceContainerLowestLight,
                surfaceContainerLow = MinimalBackgroundLight,
                surfaceContainer = MinimalSurfaceContainerLight,
                outlineVariant = MinimalOutlineVariantLight
            )
        } else {
            base.copy(
                background = MinimalDarkBackground,
                surface = MinimalDarkBackground,
                surfaceContainerLowest = MinimalDarkBackground,
                surfaceContainerLow = MinimalDarkBackground,
                surfaceContainer = MinimalDarkCard,
                outlineVariant = Color(0xFF23292B)
            )
        }
        VisualStyle.CLASSIC -> base
    }

    return if (isDark && oledTrueBlack) {
        styled.copy(
            background = OledBackground,
            surface = OledBackground,
            surfaceContainerLowest = OledSurfaceLowest,
            surfaceContainerLow = if (style == VisualStyle.IOS_GLASS) Color(0xFF0C0D0E) else OledSurfaceLow,
            surfaceContainer = OledSurface,
            surfaceContainerHigh = OledSurfaceHigh,
            surfaceContainerHighest = OledSurfaceHighest,
            outlineVariant = OledOutlineVariant
        )
    } else {
        styled
    }
}

private fun applyCustomColorOverrides(
    base: ColorScheme,
    custom: CustomThemeConfig,
    isDark: Boolean
): ColorScheme {
    if (!custom.enabled || !custom.useCustomColors) return base
    val primaryColor = parseHexColorOrNull(custom.primaryHex) ?: base.primary
    val secondaryColor = parseHexColorOrNull(custom.secondaryHex) ?: base.secondary
    val customBg = custom.backgroundHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull)
    val customSurface = custom.surfaceHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull)

    val primaryContainer = if (isDark) {
        lerp(primaryColor, Color.Black, 0.58f)
    } else {
        lerp(primaryColor, Color.White, 0.78f)
    }
    val secondaryContainer = if (isDark) {
        lerp(secondaryColor, Color.Black, 0.58f)
    } else {
        lerp(secondaryColor, Color.White, 0.80f)
    }

    var result = base.copy(
        primary = primaryColor,
        onPrimary = autoOnColor(primaryColor),
        primaryContainer = primaryContainer,
        onPrimaryContainer = autoOnColor(primaryContainer),
        secondary = secondaryColor,
        onSecondary = autoOnColor(secondaryColor),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = autoOnColor(secondaryContainer)
    )

    if (customBg != null) {
        val onBg = autoOnColor(customBg)
        result = result.copy(
            background = customBg,
            onBackground = onBg,
            surface = customBg,
            onSurface = onBg,
            onSurfaceVariant = onBg.copy(alpha = 0.74f),
            outlineVariant = onBg.copy(alpha = 0.22f)
        )
    }

    if (customSurface != null) {
        val onCard = autoOnColor(customSurface)
        val high = if (customSurface.luminance() > 0.5f) {
            lerp(customSurface, Color.Black, 0.06f)
        } else {
            lerp(customSurface, Color.White, 0.08f)
        }
        val highest = if (customSurface.luminance() > 0.5f) {
            lerp(customSurface, Color.Black, 0.11f)
        } else {
            lerp(customSurface, Color.White, 0.14f)
        }
        result = result.copy(
            surfaceContainerLowest = customSurface,
            surfaceContainerLow = customSurface,
            surfaceContainer = customSurface,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
            onSurface = onCard,
            onSurfaceVariant = onCard.copy(alpha = 0.74f),
            outlineVariant = onCard.copy(alpha = 0.22f)
        )
    }

    return result
}

private fun styleTokensFor(
    style: VisualStyle,
    isDark: Boolean,
    oledTrueBlack: Boolean,
    custom: CustomThemeConfig
): StyleTokens {
    val base = when (style) {
        VisualStyle.IOS_GLASS -> StyleTokens(
            style = style,
            isDark = isDark,
            oledTrueBlack = oledTrueBlack,
            cardCorner = 26.dp,
            imageCardCorner = 20.dp,
            sheetCorner = 32.dp,
            buttonCorner = 999.dp,
            inputCorner = 999.dp,
            showHairlineBorder = true,
            borderWidth = 0.75.dp,
            borderAlpha = if (isDark) 0.48f else 0.62f,
            cardElevation = 0.dp,
            glassSurfaceAlpha = if (isDark) 0.86f else 0.90f,
            gridSpacing = 10.dp,
            screenPadding = 18.dp,
            springDamping = 0.78f,
            springStiffness = Spring.StiffnessMediumLow
        )
        VisualStyle.ULTRA_MINIMALIST -> StyleTokens(
            style = style,
            isDark = isDark,
            oledTrueBlack = oledTrueBlack,
            cardCorner = 10.dp,
            imageCardCorner = 6.dp,
            sheetCorner = 20.dp,
            buttonCorner = 8.dp,
            inputCorner = 10.dp,
            showHairlineBorder = true,
            borderWidth = 0.6.dp,
            borderAlpha = 0.42f,
            cardElevation = 0.dp,
            glassSurfaceAlpha = 1f,
            gridSpacing = 4.dp,
            screenPadding = 16.dp,
            springDamping = 0.90f,
            springStiffness = Spring.StiffnessMedium
        )
        VisualStyle.CLASSIC -> StyleTokens(
            style = style,
            isDark = isDark,
            oledTrueBlack = oledTrueBlack,
            cardCorner = 24.dp,
            imageCardCorner = 22.dp,
            sheetCorner = 28.dp,
            buttonCorner = 999.dp,
            inputCorner = 24.dp,
            showHairlineBorder = isDark && oledTrueBlack,
            borderWidth = 0.7.dp,
            borderAlpha = 0.6f,
            cardElevation = 0.dp,
            glassSurfaceAlpha = 1f,
            gridSpacing = 12.dp,
            screenPadding = 16.dp,
            springDamping = Spring.DampingRatioNoBouncy,
            springStiffness = Spring.StiffnessMediumLow
        )
    }

    if (!custom.enabled) return base

    val cornerDp = custom.cornerRadiusOverrideDp?.coerceIn(6, 28)
    val cardCorner = cornerDp?.dp ?: base.cardCorner
    val imageCardCorner = cornerDp?.let { (it - 4).coerceAtLeast(4).dp } ?: base.imageCardCorner
    val sheetCorner = cornerDp?.let { (it + 4).coerceAtLeast(14).dp } ?: base.sheetCorner
    val buttonCorner = cornerDp?.let { if (it >= 24) 999.dp else it.dp } ?: base.buttonCorner
    val inputCorner = cornerDp?.let { if (it >= 22) 999.dp else it.dp } ?: base.inputCorner

    val (showBorder, borderWidth, borderAlpha) = when (custom.borderStyle) {
        ThemeBorderStyle.NONE -> Triple(false, 0.dp, 0f)
        ThemeBorderStyle.HAIRLINE -> Triple(true, 0.7.dp, if (isDark) 0.45f else 0.58f)
        ThemeBorderStyle.CRISP -> Triple(true, 1.35.dp, if (isDark) 0.78f else 0.85f)
        null -> Triple(base.showHairlineBorder, base.borderWidth, base.borderAlpha)
    }

    val glassAlpha = custom.glassTranslucency?.coerceIn(0.45f, 1f) ?: base.glassSurfaceAlpha

    val (gridSpacing, screenPadding) = when (custom.density) {
        ThemeDensity.COMPACT -> 6.dp to 12.dp
        ThemeDensity.COMFORTABLE -> base.gridSpacing to base.screenPadding
        ThemeDensity.SPACIOUS -> 14.dp to 22.dp
    }

    val (damping, stiffness) = when (custom.motionStyle) {
        ThemeMotionStyle.EXPRESSIVE_SPRING -> 0.68f to Spring.StiffnessMediumLow
        ThemeMotionStyle.SMOOTH -> 0.88f to Spring.StiffnessMedium
        ThemeMotionStyle.MINIMAL -> Spring.DampingRatioNoBouncy to Spring.StiffnessHigh
    }

    return base.copy(
        cardCorner = cardCorner,
        imageCardCorner = imageCardCorner,
        sheetCorner = sheetCorner,
        buttonCorner = buttonCorner,
        inputCorner = inputCorner,
        showHairlineBorder = showBorder,
        borderWidth = borderWidth,
        borderAlpha = borderAlpha,
        glassSurfaceAlpha = glassAlpha,
        gridSpacing = gridSpacing,
        screenPadding = screenPadding,
        springDamping = damping,
        springStiffness = stiffness
    )
}

@Composable
fun ImageGrabTheme(
    visualStyle: VisualStyle = VisualStyle.IOS_GLASS,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    oledTrueBlack: Boolean = false,
    dynamicColor: Boolean = true,
    colorPalette: ColorPaletteSeed = ColorPaletteSeed.TEAL,
    customTheme: CustomThemeConfig = CustomThemeConfig(),
    language: AppLanguage = AppLanguage.fromSystemLocale(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> paletteColorScheme(colorPalette, useDark)
    }

    val styledScheme = applyStyleOverrides(baseScheme, visualStyle, useDark, oledTrueBlack)
    val finalColorScheme = applyCustomColorOverrides(styledScheme, customTheme, useDark)
    val tokens = styleTokensFor(visualStyle, useDark, oledTrueBlack, customTheme)
    val shapes = Shapes(
        small = RoundedCornerShape(
            (tokens.imageCardCorner - 4.dp).coerceAtLeast(6.dp)
        ),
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
