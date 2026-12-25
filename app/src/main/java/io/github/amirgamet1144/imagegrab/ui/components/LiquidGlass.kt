package io.github.amirgamet1144.imagegrab.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

/**
 * Shared backdrop recording state for zero-dependency Liquid Glass blur & refraction.
 *
 * - Android 13+ (API 33+): Real backdrop blur + AGSL RuntimeShader edge refraction & specular sheen.
 * - Android 12 (API 31–32): Hardware-accelerated RenderEffect backdrop blur.
 * - Android 7–11 (API 24–30): Graceful translucent frosted gradient + crisp hairline border fallback.
 *
 * Important: Place [liquidGlassBackdrop] on a SIBLING behind the glass surface, never on an ancestor.
 */
@Stable
class LiquidGlassState internal constructor(
    internal val backdropLayer: GraphicsLayer
) {
    var originInRoot by mutableStateOf(Offset.Zero)
        internal set

    var hasRecorded by mutableStateOf(false)
        internal set
}

val LocalLiquidGlassState = staticCompositionLocalOf<LiquidGlassState?> { null }

@Composable
fun rememberLiquidGlassState(): LiquidGlassState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassState(layer) }
}

/**
 * Records this composable's rendered content into [state] so sibling floating glass overlays
 * can sample, blur, and refract it in real time.
 */
fun Modifier.liquidGlassBackdrop(
    state: LiquidGlassState,
    enabled: Boolean = true
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            state.originInRoot = coords.positionInRoot()
        }
        .drawWithContent {
            state.backdropLayer.record {
                this@drawWithContent.drawContent()
            }
            if (!state.hasRecorded) {
                state.hasRecorded = true
            }
            drawLayer(state.backdropLayer)
        }
}

@Immutable
data class LiquidGlassParams(
    val tintColor: Color,
    val borderColor: Color,
    val borderWidth: Dp = 0.75.dp,
    val blurRadiusDp: Dp = 18.dp,
    val cornerRadiusDp: Dp = 999.dp,
    val refractionStrength: Float = 0.012f,
    val topHighlightAlpha: Float = 0.24f,
    val showSpecularGradient: Boolean = true
)

/**
 * Computes Liquid Glass visual intensity linked directly to the user's Customize Theme
 * **Glass Translucency** slider ([io.github.amirgamet1144.imagegrab.ui.theme.StyleTokens.glassSurfaceAlpha]).
 */
@Composable
fun rememberLiquidGlassParams(
    baseTintLight: Color = Color.White,
    baseTintDark: Color = Color(0xFF151E22),
    cornerRadiusDp: Dp = 999.dp,
    extraBorderColor: Color? = null,
    borderWidth: Dp = 0.75.dp,
    alphaOverride: Float? = null,
    minBlurDp: Float = 8f,
    maxBlurDp: Float = 26f
): LiquidGlassParams {
    val tokens = LocalStyleTokens.current
    val effectiveAlpha = (alphaOverride ?: tokens.glassSurfaceAlpha).coerceIn(0.42f, 1f)
    // Higher clarity (lower alpha on slider) -> richer liquid blur & subtle rim refraction
    val clarity = ((1f - effectiveAlpha) / 0.58f).coerceIn(0f, 1f)
    val base = if (tokens.isDark) {
        if (tokens.oledTrueBlack) Color(0xFF0E1012) else baseTintDark
    } else {
        baseTintLight
    }
    val tint = if (tokens.isGlass) {
        // Let real backdrop blur shine slightly more on API 31+ when glass alpha is lower
        val adjustedAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (effectiveAlpha * 0.86f).coerceIn(0.38f, 0.94f)
        } else {
            effectiveAlpha
        }
        base.copy(alpha = adjustedAlpha)
    } else {
        base.copy(alpha = effectiveAlpha)
    }
    val borderColor = extraBorderColor ?: if (tokens.isDark) {
        Color.White.copy(alpha = 0.16f + clarity * 0.14f)
    } else {
        Color.White.copy(alpha = 0.56f + clarity * 0.28f)
    }
    val blurDp = (minBlurDp + clarity * (maxBlurDp - minBlurDp)).dp
    val refraction = 0.008f + clarity * 0.014f
    val highlight = if (tokens.isDark) {
        0.07f + clarity * 0.11f
    } else {
        0.22f + clarity * 0.24f
    }
    return LiquidGlassParams(
        tintColor = tint,
        borderColor = borderColor,
        borderWidth = borderWidth,
        blurRadiusDp = blurDp,
        cornerRadiusDp = cornerRadiusDp,
        refractionStrength = refraction,
        topHighlightAlpha = highlight,
        showSpecularGradient = tokens.isGlass
    )
}

/**
 * Container that draws a real blurred + refracted backdrop from [glassState] (API 31+/33+),
 * falling back gracefully to a frosted translucent gradient + hairline border on API 24–30.
 */
@Composable
fun LiquidGlassSurface(
    shape: Shape,
    glassState: LiquidGlassState?,
    params: LiquidGlassParams,
    modifier: Modifier = Modifier,
    enableBlur: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val tokens = LocalStyleTokens.current
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }

    val canUseBackdropBlur = enableBlur &&
        tokens.isGlass &&
        glassState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val blurPx = with(density) { params.blurRadiusDp.toPx() }.coerceAtLeast(1f)
    val cornerPx = with(density) { params.cornerRadiusDp.toPx() }.coerceAtLeast(0f)

    val composeRenderEffect = remember(
        canUseBackdropBlur,
        blurPx,
        overlaySize,
        cornerPx,
        params.refractionStrength,
        params.topHighlightAlpha
    ) {
        if (!canUseBackdropBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            null
        } else {
            createLiquidGlassRenderEffect(
                blurPx = blurPx,
                widthPx = overlaySize.width.toFloat(),
                heightPx = overlaySize.height.toFloat(),
                cornerRadiusPx = cornerPx,
                refractionStrength = params.refractionStrength,
                highlightAlpha = params.topHighlightAlpha
            )?.asComposeRenderEffect()
        }
    }

    val specularBrush = remember(params.topHighlightAlpha, params.showSpecularGradient, tokens.isDark) {
        if (params.showSpecularGradient) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (tokens.isDark) params.topHighlightAlpha * 0.7f else params.topHighlightAlpha),
                    Color.White.copy(alpha = 0.0f),
                    Color.White.copy(alpha = if (tokens.isDark) 0.03f else 0.08f)
                )
            )
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                overlayOrigin = coords.positionInRoot()
            }
            .onSizeChanged { size ->
                overlaySize = size
            }
            .clip(shape)
    ) {
        // Real blurred & refracted backdrop layer (API 31+ / 33+ AGSL)
        if (canUseBackdropBlur && glassState != null && glassState.hasRecorded && composeRenderEffect != null) {
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        renderEffect = composeRenderEffect
                    }
                    .drawWithContent {
                        val dx = glassState.originInRoot.x - overlayOrigin.x
                        val dy = glassState.originInRoot.y - overlayOrigin.y
                        translate(left = dx, top = dy) {
                            drawLayer(glassState.backdropLayer)
                        }
                    }
            )
        }

        // Translucent frosted glass tint + specular sheen + hairline border
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(params.tintColor)
                .then(
                    if (specularBrush != null) {
                        Modifier.background(specularBrush)
                    } else {
                        Modifier
                    }
                )
                .border(BorderStroke(params.borderWidth, params.borderColor), shape)
        )

        content()
    }
}

private fun createLiquidGlassRenderEffect(
    blurPx: Float,
    widthPx: Float,
    heightPx: Float,
    cornerRadiusPx: Float,
    refractionStrength: Float,
    highlightAlpha: Float
): AndroidRenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val blurEffect = AndroidRenderEffect.createBlurEffect(
        blurPx,
        blurPx,
        Shader.TileMode.CLAMP
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || widthPx < 8f || heightPx < 8f) {
        return blurEffect
    }
    return runCatching {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL_SHADER).apply {
            setFloatUniform("size", widthPx, heightPx)
            setFloatUniform("cornerRadius", cornerRadiusPx)
            setFloatUniform("refraction", refractionStrength)
            setFloatUniform("highlightAlpha", highlightAlpha * 0.45f)
        }
        val shaderEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        AndroidRenderEffect.createChainEffect(shaderEffect, blurEffect)
    }.getOrDefault(blurEffect)
}

private const val LIQUID_GLASS_AGSL_SHADER = """
uniform shader content;
uniform float2 size;
uniform float cornerRadius;
uniform float refraction;
uniform float highlightAlpha;

half4 main(float2 fragCoord) {
    float2 safeSize = max(size, float2(1.0, 1.0));
    float2 center = safeSize * 0.5;
    float2 p = fragCoord - center;
    float r = min(cornerRadius, min(center.x, center.y));
    float2 q = abs(p) - (center - float2(r, r));
    float dist = length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;

    float edge = clamp(1.0 + dist / 24.0, 0.0, 1.0);
    float2 dir = length(p) > 0.001 ? normalize(p) : float2(0.0, 0.0);
    float2 refractedCoord = clamp(
        fragCoord - dir * (edge * edge * refraction * min(safeSize.x, safeSize.y)),
        float2(0.0, 0.0),
        safeSize - float2(1.0, 1.0)
    );

    half4 col = content.eval(refractedCoord);

    float topFactor = clamp(1.0 - fragCoord.y / max(safeSize.y * 0.55, 1.0), 0.0, 1.0);
    float rim = edge * topFactor * highlightAlpha;
    col.rgb += half3(rim);
    return col;
}
"""
