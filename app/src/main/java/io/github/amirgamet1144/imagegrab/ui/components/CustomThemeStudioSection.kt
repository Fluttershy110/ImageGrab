package io.github.amirgamet1144.imagegrab.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.CustomThemeConfig
import io.github.amirgamet1144.imagegrab.domain.model.ThemeBorderStyle
import io.github.amirgamet1144.imagegrab.domain.model.ThemeDensity
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMotionStyle
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import io.github.amirgamet1144.imagegrab.ui.theme.autoOnColor
import io.github.amirgamet1144.imagegrab.ui.theme.parseHexColorOrNull
import io.github.amirgamet1144.imagegrab.ui.theme.toHexRgb
import kotlin.math.roundToInt

private enum class ColorSlot(val labelRes: Int) {
    PRIMARY(R.string.theme_color_primary),
    SECONDARY(R.string.theme_color_secondary),
    BACKGROUND(R.string.theme_color_background),
    SURFACE(R.string.theme_color_surface)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomThemeStudioSection(
    customTheme: CustomThemeConfig,
    onUpdate: (CustomThemeConfig) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    var expanded by remember { mutableStateOf(customTheme.enabled) }
    var activeSlot by remember { mutableStateOf(ColorSlot.PRIMARY) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "studio_chevron"
    )

    val scheme = MaterialTheme.colorScheme
    val resolvedSlotColor = when (activeSlot) {
        ColorSlot.PRIMARY -> parseHexColorOrNull(customTheme.primaryHex) ?: scheme.primary
        ColorSlot.SECONDARY -> parseHexColorOrNull(customTheme.secondaryHex) ?: scheme.secondary
        ColorSlot.BACKGROUND -> customTheme.backgroundHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull)
            ?: scheme.background
        ColorSlot.SURFACE -> customTheme.surfaceHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull)
            ?: scheme.surfaceContainerLow
    }

    val hsvState = remember { FloatArray(3) }
    var hue by remember { mutableFloatStateOf(180f) }
    var saturation by remember { mutableFloatStateOf(0.8f) }
    var brightness by remember { mutableFloatStateOf(0.45f) }
    var hexInput by remember { mutableStateOf(resolvedSlotColor.toHexRgb()) }

    LaunchedEffect(activeSlot, customTheme.primaryHex, customTheme.secondaryHex, customTheme.backgroundHex, customTheme.surfaceHex) {
        AndroidColor.colorToHSV(resolvedSlotColor.toArgb(), hsvState)
        hue = hsvState[0]
        saturation = hsvState[1]
        brightness = hsvState[2]
        hexInput = when (activeSlot) {
            ColorSlot.PRIMARY -> customTheme.primaryHex.ifBlank { resolvedSlotColor.toHexRgb() }
            ColorSlot.SECONDARY -> customTheme.secondaryHex.ifBlank { resolvedSlotColor.toHexRgb() }
            ColorSlot.BACKGROUND -> customTheme.backgroundHex.ifBlank { scheme.background.toHexRgb() }
            ColorSlot.SURFACE -> customTheme.surfaceHex.ifBlank { scheme.surfaceContainerLow.toHexRgb() }
        }
    }

    fun applySlotHex(newHex: String) {
        val base = customTheme.copy(enabled = true, useCustomColors = true)
        val updated = when (activeSlot) {
            ColorSlot.PRIMARY -> base.copy(primaryHex = newHex)
            ColorSlot.SECONDARY -> base.copy(secondaryHex = newHex)
            ColorSlot.BACKGROUND -> base.copy(backgroundHex = newHex)
            ColorSlot.SURFACE -> base.copy(surfaceHex = newHex)
        }
        onUpdate(updated)
    }

    fun applyHsv(h: Float, s: Float, v: Float) {
        val c = Color(AndroidColor.HSVToColor(floatArrayOf(h, s, v)))
        val hex = c.toHexRgb()
        hexInput = hex
        applySlotHex(hex)
    }

    StyledCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("custom_theme_studio_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.custom_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (customTheme.enabled && customTheme.hasAnyCustomization) {
                            stringResource(R.string.custom_theme_status_active)
                        } else {
                            stringResource(R.string.custom_theme_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (customTheme.enabled && customTheme.hasAnyCustomization) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Master enable toggle
                    Box(modifier = Modifier.testTag("custom_theme_enabled_switch")) {
                        SettingToggleRow(
                            title = stringResource(R.string.custom_theme_enable_label),
                            subtitle = stringResource(R.string.custom_theme_enable_hint),
                            checked = customTheme.enabled,
                            onCheckedChange = { enabled ->
                                onUpdate(customTheme.copy(enabled = enabled))
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // --- Custom Colors ---
                    Box(modifier = Modifier.testTag("custom_theme_colors_switch")) {
                        SettingToggleRow(
                            title = stringResource(R.string.custom_theme_colors_title),
                            subtitle = stringResource(R.string.custom_theme_colors_hint),
                            checked = customTheme.enabled && customTheme.useCustomColors,
                            onCheckedChange = { on ->
                                onUpdate(
                                    customTheme.copy(
                                        enabled = customTheme.enabled || on,
                                        useCustomColors = on
                                    )
                                )
                            }
                        )
                    }

                    AnimatedVisibility(visible = customTheme.enabled && customTheme.useCustomColors) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Slot chips
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ColorSlot.entries.forEach { slot ->
                                    val dotColor = when (slot) {
                                        ColorSlot.PRIMARY -> parseHexColorOrNull(customTheme.primaryHex) ?: scheme.primary
                                        ColorSlot.SECONDARY -> parseHexColorOrNull(customTheme.secondaryHex) ?: scheme.secondary
                                        ColorSlot.BACKGROUND -> customTheme.backgroundHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull) ?: scheme.background
                                        ColorSlot.SURFACE -> customTheme.surfaceHex.takeIf { it.isNotBlank() }?.let(::parseHexColorOrNull) ?: scheme.surfaceContainerLow
                                    }
                                    FilterChip(
                                        selected = activeSlot == slot,
                                        onClick = { activeSlot = slot },
                                        shape = RoundedCornerShape(tokens.buttonCorner),
                                        label = {
                                            Text(
                                                text = stringResource(slot.labelRes),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                                    .border(
                                                        0.8.dp,
                                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                                        CircleShape
                                                    )
                                            )
                                        }
                                    )
                                }
                            }

                            // Hue slider with spectrum gradient track
                            GradientColorSlider(
                                label = stringResource(R.string.custom_theme_hue),
                                valueText = "${hue.roundToInt()}°",
                                value = hue,
                                valueRange = 0f..360f,
                                trackColors = listOf(
                                    Color(0xFFFF0000),
                                    Color(0xFFFFFF00),
                                    Color(0xFF00FF00),
                                    Color(0xFF00FFFF),
                                    Color(0xFF0000FF),
                                    Color(0xFFFF00FF),
                                    Color(0xFFFF0000)
                                ),
                                onValueChange = {
                                    hue = it
                                    applyHsv(hue, saturation, brightness)
                                }
                            )

                            // Saturation slider
                            GradientColorSlider(
                                label = stringResource(R.string.custom_theme_saturation),
                                valueText = "${(saturation * 100).roundToInt()}%",
                                value = saturation,
                                valueRange = 0f..1f,
                                trackColors = listOf(
                                    Color(AndroidColor.HSVToColor(floatArrayOf(hue, 0f, brightness))),
                                    Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, brightness)))
                                ),
                                onValueChange = {
                                    saturation = it
                                    applyHsv(hue, saturation, brightness)
                                }
                            )

                            // Brightness slider
                            GradientColorSlider(
                                label = stringResource(R.string.custom_theme_brightness),
                                valueText = "${(brightness * 100).roundToInt()}%",
                                value = brightness,
                                valueRange = 0f..1f,
                                trackColors = listOf(
                                    Color.Black,
                                    Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, 1f)))
                                ),
                                onValueChange = {
                                    brightness = it
                                    applyHsv(hue, saturation, brightness)
                                }
                            )

                            // Hex input + auto-contrast preview pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = hexInput,
                                    onValueChange = { typed ->
                                        val cleaned = typed.take(9)
                                        hexInput = cleaned
                                        val parsed = parseHexColorOrNull(cleaned)
                                        if (parsed != null && (cleaned.removePrefix("#").length == 6)) {
                                            AndroidColor.colorToHSV(parsed.toArgb(), hsvState)
                                            hue = hsvState[0]
                                            saturation = hsvState[1]
                                            brightness = hsvState[2]
                                            applySlotHex(parsed.toHexRgb())
                                        }
                                    },
                                    label = { Text(stringResource(R.string.custom_theme_hex_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    shape = RoundedCornerShape(tokens.inputCorner),
                                    modifier = Modifier.weight(1f)
                                )
                                val onSlot = autoOnColor(resolvedSlotColor)
                                Surface(
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    color = resolvedSlotColor,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = onSlot,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Aa",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = onSlot
                                        )
                                    }
                                }
                            }

                            if (activeSlot == ColorSlot.BACKGROUND || activeSlot == ColorSlot.SURFACE) {
                                TextButton(
                                    onClick = {
                                        val updated = if (activeSlot == ColorSlot.BACKGROUND) {
                                            customTheme.copy(backgroundHex = "")
                                        } else {
                                            customTheme.copy(surfaceHex = "")
                                        }
                                        onUpdate(updated)
                                    }
                                ) {
                                    Text(stringResource(R.string.custom_theme_use_mode_default))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // --- Corner Radius ---
                    val effectiveCorner = (customTheme.cornerRadiusOverrideDp ?: tokens.cardCorner.value.roundToInt()).coerceIn(6, 28)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.custom_theme_corner_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (customTheme.cornerRadiusOverrideDp == null) {
                                        stringResource(R.string.custom_theme_auto)
                                    } else {
                                        "${effectiveCorner} dp"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (customTheme.cornerRadiusOverrideDp != null) {
                                    TextButton(
                                        onClick = { onUpdate(customTheme.copy(cornerRadiusOverrideDp = null)) }
                                    ) {
                                        Text(stringResource(R.string.custom_theme_auto))
                                    }
                                }
                            }
                        }
                        Slider(
                            value = effectiveCorner.toFloat(),
                            onValueChange = {
                                onUpdate(customTheme.copy(enabled = true, cornerRadiusOverrideDp = it.roundToInt()))
                            },
                            valueRange = 6f..28f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.custom_theme_corner_sharp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.custom_theme_corner_balanced), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.custom_theme_corner_round), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // --- Card Border / Outline ---
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.custom_theme_border_label),
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                null to R.string.custom_theme_auto,
                                ThemeBorderStyle.NONE to R.string.custom_theme_border_none,
                                ThemeBorderStyle.HAIRLINE to R.string.custom_theme_border_hairline,
                                ThemeBorderStyle.CRISP to R.string.custom_theme_border_crisp
                            ).forEach { (style, labelRes) ->
                                FilterChip(
                                    selected = customTheme.borderStyle == style,
                                    onClick = {
                                        onUpdate(customTheme.copy(enabled = true, borderStyle = style))
                                    },
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    label = { Text(stringResource(labelRes), maxLines = 1) }
                                )
                            }
                        }
                    }

                    // --- Glass Translucency ---
                    val effectiveAlpha = (customTheme.glassTranslucency ?: tokens.glassSurfaceAlpha).coerceIn(0.45f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.custom_theme_glass_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (customTheme.glassTranslucency == null) {
                                        stringResource(R.string.custom_theme_auto)
                                    } else {
                                        "${(effectiveAlpha * 100).roundToInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (customTheme.glassTranslucency != null) {
                                    TextButton(
                                        onClick = { onUpdate(customTheme.copy(glassTranslucency = null)) }
                                    ) {
                                        Text(stringResource(R.string.custom_theme_auto))
                                    }
                                }
                            }
                        }
                        Slider(
                            value = effectiveAlpha,
                            onValueChange = {
                                onUpdate(customTheme.copy(enabled = true, glassTranslucency = it))
                            },
                            valueRange = 0.45f..1f
                        )
                    }

                    // --- Spacing Density ---
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.custom_theme_density_label),
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                ThemeDensity.COMPACT to R.string.custom_theme_density_compact,
                                ThemeDensity.COMFORTABLE to R.string.custom_theme_density_comfortable,
                                ThemeDensity.SPACIOUS to R.string.custom_theme_density_spacious
                            ).forEach { (densityOpt, labelRes) ->
                                FilterChip(
                                    selected = customTheme.density == densityOpt,
                                    onClick = {
                                        onUpdate(customTheme.copy(enabled = true, density = densityOpt))
                                    },
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    label = { Text(stringResource(labelRes), maxLines = 1) }
                                )
                            }
                        }
                    }

                    // --- Animation Style ---
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.custom_theme_motion_label),
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                ThemeMotionStyle.EXPRESSIVE_SPRING to R.string.custom_theme_motion_spring,
                                ThemeMotionStyle.SMOOTH to R.string.custom_theme_motion_smooth,
                                ThemeMotionStyle.MINIMAL to R.string.custom_theme_motion_minimal
                            ).forEach { (motionOpt, labelRes) ->
                                FilterChip(
                                    selected = customTheme.motionStyle == motionOpt,
                                    onClick = {
                                        onUpdate(customTheme.copy(enabled = true, motionStyle = motionOpt))
                                    },
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    label = { Text(stringResource(labelRes), maxLines = 1) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // --- Reset Theme to Default ---
                    OutlinedButton(
                        onClick = onResetAll,
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_custom_theme_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.custom_theme_reset_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun GradientColorSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    trackColors: List<Color>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .padding(horizontal = 6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(trackColors))
                    .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape)
            )
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    thumbColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}
