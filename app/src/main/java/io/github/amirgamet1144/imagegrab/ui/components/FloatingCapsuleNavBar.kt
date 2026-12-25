package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class CapsuleNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val kind: NavIconKind
)

enum class NavIconKind {
    EXTRACT,
    HISTORY,
    SETTINGS
}

/**
 * Floating rounded frosted capsule bottom navigation bar for iOS Glass mode.
 * Supports instant single-tap navigation AND RTL-aware press-and-hold/horizontal
 * finger scrubbing with Liquid Glass lens lift, haptic ticks, and live tint preview.
 */
@Composable
fun FloatingCapsuleNavBar(
    items: List<CapsuleNavItem>,
    selectedRoute: String,
    isScanning: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val tokens = LocalStyleTokens.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestSelectedRoute by rememberUpdatedState(selectedRoute)
    val latestItems by rememberUpdatedState(items)

    val capsuleShape = RoundedCornerShape(999.dp)
    val borderColor = if (tokens.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.09f)
    }
    val basePillBg = if (tokens.isDark) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragLogicalOffsetPx by remember { mutableFloatStateOf(0f) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }

    val visualActiveIndex = if (isDragging) hoveredIndex else selectedIndex

    val glassState = LocalLiquidGlassState.current
    val glassParams = rememberLiquidGlassParams(
        baseTintLight = Color.White,
        baseTintDark = if (tokens.oledTrueBlack) Color(0xFF101112) else Color(0xFF151E22),
        cornerRadiusDp = 999.dp,
        extraBorderColor = borderColor,
        borderWidth = 0.75.dp
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            shape = capsuleShape,
            glassState = glassState,
            params = glassParams,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_capsule_nav_bar")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val slotWidth = maxWidth / items.size
                val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
                val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val maxOffsetPx = (slotWidthPx * (items.size - 1)).coerceAtLeast(0f)

                val targetOffsetPx = if (isDragging) {
                    dragLogicalOffsetPx.coerceIn(0f, maxOffsetPx)
                } else {
                    (selectedIndex * slotWidthPx).coerceIn(0f, maxOffsetPx)
                }

                val pillOffsetPx by animateFloatAsState(
                    targetValue = targetOffsetPx,
                    animationSpec = if (isDragging) {
                        spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessHigh)
                    } else {
                        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
                    },
                    label = "floating_nav_pill_offset_px"
                )

                val pillScaleX by animateFloatAsState(
                    targetValue = if (isDragging) 1.08f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                    label = "floating_nav_pill_scale_x"
                )
                val pillScaleY by animateFloatAsState(
                    targetValue = if (isDragging) 1.06f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                    label = "floating_nav_pill_scale_y"
                )
                val pillBorderWidth by animateDpAsState(
                    targetValue = if (isDragging) 1.2.dp else 0.6.dp,
                    animationSpec = tween(160),
                    label = "floating_nav_pill_border_w"
                )
                val pillBorderColor by animateColorAsState(
                    targetValue = if (isDragging) {
                        if (tokens.isDark) Color.White.copy(alpha = 0.44f)
                        else Color.White.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (tokens.isDark) 0.28f else 0.16f)
                    },
                    animationSpec = tween(150),
                    label = "floating_nav_pill_border_color"
                )
                val pillBgColor by animateColorAsState(
                    targetValue = if (isDragging) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.95f else 0.98f)
                    } else {
                        basePillBg
                    },
                    animationSpec = tween(150),
                    label = "floating_nav_pill_bg"
                )

                // Interactive scrub-gesture layer supporting both press-and-hold + drag and immediate horizontal drag
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(items.size, slotWidthPx, totalWidthPx, isRtl) {
                            val touchSlop = viewConfiguration.touchSlop
                            val longPressLiftMs = 140L
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                val startX = down.position.x
                                var scrubActive = false
                                var gestureEnded = false
                                var lastZone = latestSelectedIndex
                                var lastDispatchedRoute = latestSelectedRoute

                                fun updateFromPointerX(rawX: Float, triggerInitialHaptic: Boolean = false) {
                                    val clampedRaw = rawX.coerceIn(0f, totalWidthPx)
                                    val logicalX = if (isRtl) (totalWidthPx - clampedRaw) else clampedRaw
                                    val centeredOffset = (logicalX - slotWidthPx / 2f).coerceIn(0f, maxOffsetPx)
                                    dragLogicalOffsetPx = centeredOffset
                                    val zone = (logicalX / slotWidthPx).toInt().coerceIn(0, latestItems.lastIndex)
                                    val crossedZone = zone != lastZone
                                    if (crossedZone || triggerInitialHaptic) {
                                        lastZone = zone
                                        hoveredIndex = zone
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val route = latestItems[zone].route
                                        if (crossedZone && route != lastDispatchedRoute) {
                                            lastDispatchedRoute = route
                                            latestOnSelect(route)
                                        }
                                    }
                                }

                                val holdJob = scope.launch {
                                    delay(longPressLiftMs)
                                    if (!scrubActive && !gestureEnded) {
                                        scrubActive = true
                                        lastZone = latestSelectedIndex
                                        hoveredIndex = latestSelectedIndex
                                        isDragging = true
                                        updateFromPointerX(startX, triggerInitialHaptic = true)
                                    }
                                }

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                        if (!change.pressed) {
                                            if (scrubActive) {
                                                change.consume()
                                                val targetIdx = hoveredIndex.coerceIn(0, latestItems.lastIndex)
                                                val targetRoute = latestItems[targetIdx].route
                                                isDragging = false
                                                // Only navigate on release if live switch hasn't already moved here
                                                if (targetRoute != lastDispatchedRoute) {
                                                    lastDispatchedRoute = targetRoute
                                                    latestOnSelect(targetRoute)
                                                }
                                            }
                                            break
                                        }

                                        val movedX = abs(change.position.x - startX)
                                        if (!scrubActive && movedX > touchSlop) {
                                            holdJob.cancel()
                                            scrubActive = true
                                            lastZone = latestSelectedIndex
                                            hoveredIndex = latestSelectedIndex
                                            isDragging = true
                                            updateFromPointerX(change.position.x, triggerInitialHaptic = true)
                                            change.consume()
                                        } else if (scrubActive) {
                                            updateFromPointerX(change.position.x)
                                            change.consume()
                                        }
                                    }
                                } finally {
                                    gestureEnded = true
                                    holdJob.cancel()
                                    if (isDragging) {
                                        isDragging = false
                                    }
                                }
                            }
                        }
                ) {
                    // Sliding / scrubbing Liquid Glass active pill indicator (auto-mirrored in RTL via IntOffset)
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(x = pillOffsetPx.roundToInt(), y = 0) }
                            .width(slotWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = pillScaleX
                                scaleY = pillScaleY
                            },
                        shape = capsuleShape,
                        color = pillBgColor,
                        border = BorderStroke(pillBorderWidth, pillBorderColor)
                    ) {
                        // Subtle Liquid Glass top specular highlight inside the active pill
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(
                                                alpha = if (isDragging) {
                                                    if (tokens.isDark) 0.20f else 0.55f
                                                } else {
                                                    if (tokens.isDark) 0.09f else 0.28f
                                                }
                                            ),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { index, item ->
                            val isSelected = item.route == selectedRoute
                            val isVisuallyActive = index == visualActiveIndex
                            val interaction = remember { MutableInteractionSource() }
                            val tint by animateColorAsState(
                                targetValue = if (isVisuallyActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(if (isDragging) 90 else 180),
                                label = "nav_item_tint"
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(capsuleShape)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) { onSelect(item.route) }
                                    .bouncyPressScale(interaction, pressedScale = 0.94f)
                                    .testTag("nav_tab_${item.route}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AnimatedNavIcon(
                                    icon = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes),
                                    kind = item.kind,
                                    selected = isSelected,
                                    tint = tint,
                                    showPulseDot = isScanning && item.kind == NavIconKind.EXTRACT
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(item.labelRes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isVisuallyActive) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Calm, flat bottom navigation bar for Ultra-Minimalist mode.
 * Ultra-subtle top hairline divider, crisp icons, and a minimal active dot.
 */
@Composable
fun UltraMinimalBottomBar(
    items: List<CapsuleNavItem>,
    selectedRoute: String,
    isScanning: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .testTag("ultra_minimal_nav_bar")
    ) {
        HorizontalDivider(
            thickness = 0.6.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            items.forEach { item ->
                val isSelected = item.route == selectedRoute
                val interaction = remember { MutableInteractionSource() }
                val tint by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
                    },
                    animationSpec = tween(160),
                    label = "min_nav_tint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interaction,
                            indication = null
                        ) { onSelect(item.route) }
                        .bouncyPressScale(interaction, pressedScale = 0.95f)
                        .testTag("nav_tab_${item.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AnimatedNavIcon(
                        icon = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = stringResource(item.labelRes),
                        kind = item.kind,
                        selected = isSelected,
                        tint = tint,
                        showPulseDot = isScanning && item.kind == NavIconKind.EXTRACT
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = if (isSelected) 16.dp else 4.dp, height = 3.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            )
                    )
                }
            }
        }
    }
}

/**
 * Expressive, longer (~520–700ms feel) per-icon choreography for BOTH select and deselect:
 * - EXTRACT: Smooth lift + magnifying-glass inspect wobble (-14° → +10° → 0°, scale 1 → 1.18 → 1.08)
 * - HISTORY: Expressive rewind sweep (0° → -360° decelerating spring overshoot; unwind to 0° on deselect)
 * - SETTINGS: Mechanical gear spin (0° → +120° soft spring overshoot + scale lift; unwind to 0° on deselect)
 */
@Composable
fun AnimatedNavIcon(
    icon: ImageVector,
    contentDescription: String,
    kind: NavIconKind,
    selected: Boolean,
    tint: Color,
    showPulseDot: Boolean
) {
    val density = LocalDensity.current
    val liftPx = with(density) { (-3.5).dp.toPx() }

    // Skip unsolicited choreography on initial cold-start render
    var hasComposed by remember { mutableStateOf(false) }

    val rotationAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(if (selected && kind == NavIconKind.EXTRACT) 1.08f else 1f) }
    val translateYAnim = remember { Animatable(0f) }

    LaunchedEffect(selected, kind) {
        if (!hasComposed) {
            hasComposed = true
            return@LaunchedEffect
        }
        coroutineScope {
            if (selected) {
                when (kind) {
                    NavIconKind.EXTRACT -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = keyframes {
                                    durationMillis = 580
                                    0f at 0 using FastOutSlowInEasing
                                    -14f at 165 using FastOutSlowInEasing
                                    10f at 360 using FastOutSlowInEasing
                                    0f at 580 using FastOutSlowInEasing
                                }
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1.08f,
                                animationSpec = keyframes {
                                    durationMillis = 560
                                    1f at 0 using FastOutSlowInEasing
                                    1.18f at 210 using FastOutSlowInEasing
                                    1.08f at 560 using FastOutSlowInEasing
                                }
                            )
                        }
                        launch {
                            translateYAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = keyframes {
                                    durationMillis = 520
                                    0f at 0 using FastOutSlowInEasing
                                    liftPx at 190 using FastOutSlowInEasing
                                    0f at 520 using FastOutSlowInEasing
                                }
                            )
                        }
                    }

                    NavIconKind.HISTORY -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = -360f,
                                animationSpec = spring(
                                    dampingRatio = 0.62f,
                                    stiffness = 210f
                                )
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1.06f,
                                animationSpec = keyframes {
                                    durationMillis = 600
                                    1f at 0 using FastOutSlowInEasing
                                    1.14f at 200 using FastOutSlowInEasing
                                    1.06f at 600 using FastOutSlowInEasing
                                }
                            )
                        }
                        launch {
                            translateYAnim.animateTo(0f, tween(220))
                        }
                    }

                    NavIconKind.SETTINGS -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = 120f,
                                animationSpec = spring(
                                    dampingRatio = 0.58f,
                                    stiffness = 230f
                                )
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1.06f,
                                animationSpec = keyframes {
                                    durationMillis = 580
                                    1f at 0 using FastOutSlowInEasing
                                    1.12f at 210 using FastOutSlowInEasing
                                    1.06f at 580 using FastOutSlowInEasing
                                }
                            )
                        }
                        launch {
                            translateYAnim.animateTo(0f, tween(220))
                        }
                    }
                }
            } else {
                // Graceful deselect settle / unwind back to neutral resting state
                when (kind) {
                    NavIconKind.EXTRACT -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 280f)
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                            )
                        }
                        launch {
                            translateYAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                            )
                        }
                    }

                    NavIconKind.HISTORY -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 230f)
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                            )
                        }
                        launch {
                            translateYAnim.animateTo(0f, tween(200))
                        }
                    }

                    NavIconKind.SETTINGS -> {
                        launch {
                            rotationAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.76f, stiffness = 240f)
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                            )
                        }
                        launch {
                            translateYAnim.animateTo(0f, tween(200))
                        }
                    }
                }
            }
        }
    }

    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    rotationZ = rotationAnim.value
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationY = translateYAnim.value
                }
        )
        if (showPulseDot) {
            val pulseTransition = rememberInfiniteTransition(label = "nav_dot_pulse")
            val pulseScale by pulseTransition.animateFloat(
                initialValue = 0.85f,
                targetValue = 1.25f,
                animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
                label = "nav_dot_scale"
            )
            val pulseAlpha by pulseTransition.animateFloat(
                initialValue = 0.65f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
                label = "nav_dot_alpha"
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-2).dp)
                    .size(7.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                        alpha = pulseAlpha
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}
