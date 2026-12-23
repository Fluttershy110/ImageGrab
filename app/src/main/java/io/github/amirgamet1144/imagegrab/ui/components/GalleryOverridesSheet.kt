package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.GalleryOverrides
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryOverridesSheet(
    domain: String,
    globalPreferences: AppPreferences,
    currentOverrides: GalleryOverrides,
    onApply: (GalleryOverrides) -> Unit,
    onResetToGlobal: () -> Unit,
    onSaveAsGlobal: (GalleryOverrides) -> Unit,
    onSaveForDomain: (GalleryOverrides) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialEffective = remember(globalPreferences, currentOverrides) {
        currentOverrides.applyTo(globalPreferences)
    }

    var scanUnlimited by remember { mutableStateOf(initialEffective.deepScanUnlimited) }
    var scanLimit by remember { mutableIntStateOf(initialEffective.deepScanLimit) }
    var maxGalleryPages by remember { mutableIntStateOf(initialEffective.deepScanMaxPages) }
    var concurrentWorkers by remember { mutableIntStateOf(initialEffective.deepScanWorkers) }
    var requestDelayMs by remember { mutableIntStateOf(initialEffective.deepScanDelayMs) }
    var http1SafeMode by remember { mutableStateOf(currentOverrides.http1SafeMode ?: false) }
    var sendReferer by remember { mutableStateOf(initialEffective.sendRefererHeader) }
    var useProxy by remember { mutableStateOf(currentOverrides.useProxy) }

    fun buildOverrides(): GalleryOverrides = GalleryOverrides(
        scanUnlimited = scanUnlimited.takeIf { it != globalPreferences.deepScanUnlimited },
        scanLimit = scanLimit.takeIf { !scanUnlimited && it != globalPreferences.deepScanLimit },
        maxGalleryPages = maxGalleryPages.takeIf { it != globalPreferences.deepScanMaxPages },
        concurrentWorkers = concurrentWorkers.takeIf { it != globalPreferences.deepScanWorkers },
        requestDelayMs = requestDelayMs.takeIf { it != globalPreferences.deepScanDelayMs },
        http1SafeMode = http1SafeMode.takeIf { it },
        sendReferer = sendReferer.takeIf { it != globalPreferences.sendRefererHeader },
        useProxy = useProxy
    )

    val draft = buildOverrides()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overrides_sheet_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (domain.isNotBlank()) {
                        Text(
                            text = domain,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (draft.hasAnyOverride || currentOverrides.hasAnyOverride) {
                    MiniBadge(
                        text = stringResource(R.string.overrides_custom_badge),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = stringResource(R.string.overrides_sheet_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingToggleRow(
                title = stringResource(R.string.deep_scan_unlimited_title),
                subtitle = stringResource(R.string.deep_scan_unlimited_desc),
                checked = scanUnlimited,
                onCheckedChange = { scanUnlimited = it }
            )
            if (!scanUnlimited) {
                SettingSliderRow(
                    label = stringResource(R.string.deep_scan_max_pages_label, scanLimit),
                    value = scanLimit.toFloat(),
                    valueRange = 5f..500f,
                    onValueChange = { scanLimit = ((it / 5f).toInt() * 5).coerceIn(5, 500) }
                )
            }

            SettingSliderRow(
                label = stringResource(R.string.deep_scan_max_gallery_pages_label, maxGalleryPages),
                value = maxGalleryPages.toFloat(),
                valueRange = 1f..50f,
                onValueChange = { maxGalleryPages = it.toInt().coerceIn(1, 50) }
            )

            SettingSliderRow(
                label = stringResource(R.string.deep_scan_workers_label, concurrentWorkers),
                value = concurrentWorkers.toFloat(),
                valueRange = 1f..10f,
                steps = 8,
                onValueChange = { concurrentWorkers = it.toInt().coerceIn(1, 10) }
            )

            SettingSliderRow(
                label = stringResource(R.string.deep_scan_delay_label, requestDelayMs),
                value = requestDelayMs.toFloat(),
                valueRange = 0f..2000f,
                onValueChange = { requestDelayMs = ((it / 50f).toInt() * 50).coerceIn(0, 2000) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingToggleRow(
                title = stringResource(R.string.overrides_http1_safe_title),
                subtitle = stringResource(R.string.overrides_http1_safe_desc),
                checked = http1SafeMode,
                onCheckedChange = { http1SafeMode = it }
            )

            SettingToggleRow(
                title = stringResource(R.string.net_send_referer_title),
                subtitle = stringResource(R.string.net_send_referer_desc),
                checked = sendReferer,
                onCheckedChange = { sendReferer = it }
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.overrides_use_proxy_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.overrides_use_proxy_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = useProxy == null,
                        onClick = { useProxy = null },
                        label = { Text(stringResource(R.string.overrides_proxy_default)) },
                        modifier = Modifier.testTag("overrides_proxy_default_chip")
                    )
                    FilterChip(
                        selected = useProxy == false,
                        onClick = { useProxy = false },
                        label = { Text(stringResource(R.string.overrides_proxy_direct)) },
                        modifier = Modifier.testTag("overrides_proxy_direct_chip")
                    )
                    FilterChip(
                        selected = useProxy == true,
                        onClick = { useProxy = true },
                        label = { Text(stringResource(R.string.overrides_proxy_use)) },
                        modifier = Modifier.testTag("overrides_proxy_use_chip")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Button(
                onClick = {
                    onApply(draft)
                    onDismiss()
                },
                shape = RoundedCornerShape(tokens.buttonCorner),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("overrides_apply_button")
            ) {
                Text(stringResource(R.string.overrides_apply_gallery))
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (domain.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            onSaveForDomain(draft)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.overrides_save_domain))
                    }
                }
                OutlinedButton(
                    onClick = {
                        onSaveAsGlobal(draft)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.overrides_save_global))
                }
                TextButton(
                    onClick = {
                        onResetToGlobal()
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.overrides_reset_global))
                }
            }
        }
    }
}

@Composable
fun DomainProfilePromptBanner(
    domain: String?,
    onApplyProfile: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    AnimatedVisibility(
        visible = !domain.isNullOrBlank(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (!domain.isNullOrBlank()) {
            val border = if (tokens.showHairlineBorder) {
                BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            } else null
            Surface(
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = border,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("domain_profile_prompt")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdded,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.domain_profile_prompt_msg, domain),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = onApplyProfile,
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("domain_profile_apply_button")
                    ) {
                        Text(
                            text = stringResource(R.string.domain_profile_apply_btn),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clipboard_dismiss),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
