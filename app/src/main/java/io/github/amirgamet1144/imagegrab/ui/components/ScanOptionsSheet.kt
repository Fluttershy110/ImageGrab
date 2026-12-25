package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

enum class ScanPresetKind {
    SMART_AUTO,
    FAST,
    DEEP_MAX,
    CUSTOM
}

fun resolveCurrentScanPreset(preferences: AppPreferences): ScanPresetKind = when {
    preferences.deepScanMode == DeepScanMode.AUTO_DETECT &&
        preferences.resolveOriginals &&
        preferences.autoJsFallback -> ScanPresetKind.SMART_AUTO
    preferences.deepScanMode == DeepScanMode.OFF &&
        preferences.resolveOriginals &&
        !preferences.autoJsFallback -> ScanPresetKind.FAST
    preferences.deepScanMode == DeepScanMode.ALWAYS_ON &&
        preferences.resolveOriginals &&
        preferences.autoJsFallback -> ScanPresetKind.DEEP_MAX
    else -> ScanPresetKind.CUSTOM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanOptionsSheet(
    preferences: AppPreferences,
    onToggleDeepScan: (Boolean) -> Unit,
    onToggleResolveOriginals: (Boolean) -> Unit,
    onToggleAutoJs: (Boolean) -> Unit,
    onTogglePrivateScan: (Boolean) -> Unit,
    onApplySmartAuto: () -> Unit,
    onApplyFast: () -> Unit,
    onApplyDeepMax: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activePreset = resolveCurrentScanPreset(preferences)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = if (tokens.isGlass && !tokens.oledTrueBlack) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.scan_options_sheet_title),
                style = MaterialTheme.typography.headlineSmall
            )

            // Quick Presets segmented pill
            TonalSegmentedTabs(
                items = listOf(
                    SegmentedTabItem(stringResource(R.string.scan_preset_smart_auto)),
                    SegmentedTabItem(stringResource(R.string.scan_preset_fast)),
                    SegmentedTabItem(stringResource(R.string.scan_preset_deep_max))
                ),
                selectedIndex = when (activePreset) {
                    ScanPresetKind.SMART_AUTO -> 0
                    ScanPresetKind.FAST -> 1
                    ScanPresetKind.DEEP_MAX -> 2
                    ScanPresetKind.CUSTOM -> 0
                },
                onSelect = { idx ->
                    when (idx) {
                        0 -> onApplySmartAuto()
                        1 -> onApplyFast()
                        else -> onApplyDeepMax()
                    }
                },
                modifier = Modifier.testTag("scan_preset_segmented")
            )

            // Technical switches group
            Surface(
                shape = RoundedCornerShape(tokens.cardCorner.coerceAtMost(24.dp)),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = if (tokens.showHairlineBorder) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
                } else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    SheetToggleRow(
                        icon = Icons.Rounded.TravelExplore,
                        title = stringResource(R.string.opt_deep_scan_title),
                        subtitle = stringResource(R.string.opt_deep_scan_desc),
                        checked = preferences.deepScanEnabled,
                        onCheckedChange = onToggleDeepScan
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SheetToggleRow(
                        icon = Icons.Rounded.HighQuality,
                        title = stringResource(R.string.opt_resolve_originals_title),
                        subtitle = stringResource(R.string.opt_resolve_originals_desc),
                        checked = preferences.resolveOriginals,
                        onCheckedChange = onToggleResolveOriginals
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SheetToggleRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.opt_js_fallback_title),
                        subtitle = stringResource(R.string.opt_js_fallback_desc),
                        checked = preferences.autoJsFallback,
                        onCheckedChange = onToggleAutoJs
                    )
                }
            }

            // Private Scan (Incognito) toggle card
            Surface(
                shape = RoundedCornerShape(tokens.cardCorner.coerceAtMost(24.dp)),
                color = if (preferences.privateScanEnabled) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (tokens.isGlass) 0.85f else 1f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    tokens.borderWidth,
                    if (preferences.privateScanEnabled) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("private_scan_sheet_card")
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    SheetToggleRow(
                        icon = Icons.Rounded.PrivacyTip,
                        title = stringResource(R.string.privacy_scan_title),
                        subtitle = stringResource(R.string.privacy_scan_desc),
                        checked = preferences.privateScanEnabled,
                        onCheckedChange = onTogglePrivateScan,
                        highlight = preferences.privateScanEnabled
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun SheetToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = when {
                highlight -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                checked -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            },
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        highlight -> MaterialTheme.colorScheme.tertiary
                        checked -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
