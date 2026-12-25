package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@Composable
fun Modifier.bouncyPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier {
    val tokens = LocalStyleTokens.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = tokens.springDamping,
            stiffness = tokens.springStiffness
        ),
        label = "bouncyPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun StyledCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.cardCorner)
    val resolvedColor = if (tokens.isGlass) {
        containerColor.copy(alpha = (containerColor.alpha * tokens.glassSurfaceAlpha).coerceIn(0.82f, 0.96f))
    } else {
        containerColor
    }
    val border = when {
        tokens.isGlass && tokens.isDark -> BorderStroke(
            tokens.borderWidth,
            Color.White.copy(alpha = if (tokens.oledTrueBlack) 0.16f else 0.12f)
        )
        tokens.isGlass -> BorderStroke(
            tokens.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
        )
        tokens.showHairlineBorder -> BorderStroke(
            tokens.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
        )
        else -> null
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = resolvedColor,
            border = border,
            tonalElevation = 0.dp,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = resolvedColor,
            border = border,
            tonalElevation = 0.dp,
            content = content
        )
    }
}

@Composable
fun ShimmerImageCard(
    modifier: Modifier = Modifier,
    matchParent: Boolean = false
) {
    val tokens = LocalStyleTokens.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(progress * 400f, 0f),
        end = Offset((progress + 1f) * 400f, 400f)
    )

    val sizedModifier = if (matchParent) {
        modifier.fillMaxWidth().fillMaxHeight()
    } else {
        modifier.fillMaxWidth().aspectRatio(0.84f)
    }

    Box(
        modifier = sizedModifier
            .clip(RoundedCornerShape(tokens.imageCardCorner))
            .background(brush)
    )
}

@Composable
fun ClipboardPillBanner(
    detectedUrl: String?,
    onGrab: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    AnimatedVisibility(
        visible = detectedUrl != null,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = tokens.springDamping, stiffness = tokens.springStiffness),
            initialOffsetY = { -it }
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        if (detectedUrl != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clipboard_pill"),
                shape = RoundedCornerShape(tokens.buttonCorner),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isGlass) 0.90f else 1f),
                border = if (tokens.showHairlineBorder) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                } else null,
                tonalElevation = if (tokens.isGlass) 2.dp else 4.dp,
                shadowElevation = if (tokens.isUltraMinimal) 0.dp else 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.clipboard_pill_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = detectedUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onGrab,
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("clipboard_grab_button")
                    ) {
                        Text(
                            text = stringResource(R.string.clipboard_pill_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clipboard_dismiss),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadProgressBanner(
    state: DownloadProgressState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    AnimatedVisibility(
        visible = state.isRunning,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("download_progress_banner"),
            shape = RoundedCornerShape(tokens.cardCorner),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (tokens.isGlass) 0.88f else 1f),
            border = if (tokens.showHairlineBorder) {
                BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
            } else null,
            shadowElevation = if (tokens.isUltraMinimal) 0.dp else 4.dp
        ) {
            Column(
                modifier = Modifier
                    .animateContentSize(animationSpec = spring(dampingRatio = tokens.springDamping, stiffness = tokens.springStiffness))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(
                                    R.string.download_in_progress,
                                    state.completedCount,
                                    state.totalCount
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (state.currentFile.isNotBlank()) {
                                Text(
                                    text = state.currentFile,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    TextButton(onClick = onCancel) {
                        Text(
                            text = stringResource(R.string.notif_action_cancel),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val progress = if (state.totalCount > 0) {
                    state.completedCount.toFloat() / state.totalCount.toFloat()
                } else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f)
                )
            }
        }
    }
}

@Composable
fun MiniBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

data class SegmentedTabItem(
    val label: String,
    val icon: ImageVector? = null
)

@Composable
fun TonalSegmentedTabs(
    items: List<SegmentedTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (items.isEmpty()) return
    val tokens = LocalStyleTokens.current
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)

    val outerRadius = when (tokens.style) {
        VisualStyle.IOS_GLASS -> 999.dp
        VisualStyle.ULTRA_MINIMALIST -> 10.dp
        VisualStyle.CLASSIC -> 999.dp
    }
    val innerRadius = when (tokens.style) {
        VisualStyle.IOS_GLASS -> 999.dp
        VisualStyle.ULTRA_MINIMALIST -> 8.dp
        VisualStyle.CLASSIC -> 999.dp
    }
    val trackColor = when (tokens.style) {
        VisualStyle.IOS_GLASS -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(
            alpha = if (enabled) (if (tokens.isDark) 0.56f else 0.72f) else 0.30f
        )
        VisualStyle.ULTRA_MINIMALIST -> MaterialTheme.colorScheme.surfaceContainer
        VisualStyle.CLASSIC -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(
            alpha = if (enabled) 0.72f else 0.35f
        )
    }
    val trackBorder = if (tokens.showHairlineBorder) {
        BorderStroke(
            tokens.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) tokens.borderAlpha else 0.25f)
        )
    } else null

    val pillColor = when {
        !enabled -> Color.Transparent
        tokens.isGlass -> if (tokens.isDark) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f) else Color.White
        tokens.isUltraMinimal -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val pillBorder = when {
        !enabled -> null
        tokens.isGlass -> BorderStroke(
            0.7.dp,
            if (tokens.isDark) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else Color.Black.copy(alpha = 0.06f)
        )
        tokens.isUltraMinimal -> BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        tokens.oledTrueBlack -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        else -> null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(outerRadius),
        color = trackColor,
        border = trackBorder
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(4.dp)
        ) {
            val count = items.size
            val slotWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * safeIndex,
                animationSpec = spring(
                    dampingRatio = tokens.springDamping,
                    stiffness = tokens.springStiffness
                ),
                label = "seg_indicator_offset"
            )

            // Smooth sliding capsule indicator
            Surface(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(innerRadius),
                color = pillColor,
                border = pillBorder,
                shadowElevation = if (tokens.isGlass && enabled && !tokens.isDark) 3.dp else 0.dp
            ) {}

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == safeIndex
                    val targetContentColor = when {
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        isSelected && tokens.isGlass && !tokens.isDark -> MaterialTheme.colorScheme.onSurface
                        isSelected && tokens.isUltraMinimal -> MaterialTheme.colorScheme.onBackground
                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val contentColor by animateColorAsState(
                        targetValue = targetContentColor,
                        animationSpec = tween(180),
                        label = "seg_content_color"
                    )
                    val interaction = remember { MutableInteractionSource() }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(innerRadius))
                            .clickable(
                                enabled = enabled,
                                interactionSource = interaction,
                                indication = null
                            ) {
                                if (!isSelected) onSelect(index)
                            }
                            .bouncyPressScale(interaction, pressedScale = 0.96f)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.icon != null) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
