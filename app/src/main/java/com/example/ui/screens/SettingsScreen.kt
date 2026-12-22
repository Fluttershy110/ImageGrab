package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferences
import com.example.domain.model.DeepScanMode
import com.example.domain.model.DeepScanResultMode
import com.example.domain.model.MaxWidthOption
import com.example.domain.model.OutputFormat
import com.example.domain.model.ProjectNameMode
import com.example.domain.model.QualityPreset
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserAgentPreset
import com.example.domain.model.VisualStyle
import com.example.ui.MainGrabViewModel
import com.example.ui.components.ExpandableSettingsSection
import com.example.ui.components.SegmentedTabItem
import com.example.ui.components.SettingSliderRow
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StyledCard
import com.example.ui.components.TonalSegmentedTabs
import com.example.ui.theme.LocalStyleTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    // Core sections open by default; advanced sections collapsed (per confirmed Phase 1 choice)
    var expandStyle by remember { mutableStateOf(true) }
    var expandDeepScan by remember { mutableStateOf(true) }
    var expandModules by remember { mutableStateOf(true) }
    var expandNetwork by remember { mutableStateOf(false) }
    var expandDownload by remember { mutableStateOf(false) }
    var expandBackup by remember { mutableStateOf(false) }
    var showGlobalResetDialog by remember { mutableStateOf(false) }

    val sectionResetMsg = stringResource(R.string.settings_section_reset_done)
    val allResetMsg = stringResource(R.string.settings_all_reset_done)
    val exportedMsg = stringResource(R.string.toast_settings_exported)
    val importedMsg = stringResource(R.string.toast_settings_imported)
    val backupErrMsg = stringResource(R.string.toast_settings_backup_error)

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setCustomBaseFolder(uri)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = runCatching {
                val json = viewModel.exportSettingsJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    ?: error("Stream null")
                true
            }.getOrDefault(false)
            Toast.makeText(context, if (ok) exportedMsg else backupErrMsg, Toast.LENGTH_SHORT).show()
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                Toast.makeText(context, backupErrMsg, Toast.LENGTH_SHORT).show()
            } else {
                viewModel.importSettingsJson(raw) { ok ->
                    Toast.makeText(context, if (ok) importedMsg else backupErrMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            // 1. Visual System, Theme & Language (Core — Expanded by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.Palette,
                    title = "${stringResource(R.string.settings_section_style)} • ${stringResource(R.string.settings_section_language)}",
                    expanded = expandStyle,
                    onToggleExpanded = { expandStyle = !expandStyle }
                ) {
                    StyleChoiceCard(
                        title = stringResource(R.string.style_expressive),
                        description = stringResource(R.string.style_expressive_desc),
                        previewBg = Color(0xFFE0F2F0),
                        previewAccent = Color(0xFF006B6B),
                        previewCorner = 24.dp,
                        selected = preferences.visualStyle == VisualStyle.EXPRESSIVE,
                        onClick = { viewModel.setVisualStyle(VisualStyle.EXPRESSIVE) },
                        testTag = "style_expressive_card"
                    )
                    StyleChoiceCard(
                        title = stringResource(R.string.style_minimalist),
                        description = stringResource(R.string.style_minimalist_desc),
                        previewBg = Color(0xFFFCFEFD),
                        previewAccent = Color(0xFF1A7A68),
                        previewCorner = 8.dp,
                        selected = preferences.visualStyle == VisualStyle.MINIMALIST,
                        onClick = { viewModel.setVisualStyle(VisualStyle.MINIMALIST) },
                        testTag = "style_minimalist_card"
                    )
                    StyleChoiceCard(
                        title = stringResource(R.string.style_oled),
                        description = stringResource(R.string.style_oled_desc),
                        previewBg = Color(0xFF000000),
                        previewAccent = Color(0xFF5CE1D8),
                        previewCorner = 16.dp,
                        selected = preferences.visualStyle == VisualStyle.OLED_BLACK,
                        onClick = { viewModel.setVisualStyle(VisualStyle.OLED_BLACK) },
                        testTag = "style_oled_card"
                    )

                    Text(stringResource(R.string.theme_mode_label), style = MaterialTheme.typography.titleSmall)
                    TonalSegmentedTabs(
                        items = listOf(
                            SegmentedTabItem(stringResource(R.string.theme_system)),
                            SegmentedTabItem(stringResource(R.string.theme_light)),
                            SegmentedTabItem(stringResource(R.string.theme_dark))
                        ),
                        selectedIndex = ThemeMode.entries.indexOf(preferences.themeMode).coerceAtLeast(0),
                        enabled = preferences.visualStyle != VisualStyle.OLED_BLACK,
                        onSelect = { idx ->
                            viewModel.setThemeMode(ThemeMode.entries.getOrElse(idx) { ThemeMode.SYSTEM })
                        }
                    )

                    SettingToggleRow(
                        title = stringResource(R.string.dynamic_color_title),
                        subtitle = stringResource(
                            if (dynamicSupported) R.string.dynamic_color_desc
                            else R.string.dynamic_color_unavailable
                        ),
                        checked = preferences.dynamicColor && dynamicSupported,
                        enabled = dynamicSupported,
                        onCheckedChange = viewModel::setDynamicColor
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_section_language), style = MaterialTheme.typography.titleSmall)
                    }
                    LanguageChoiceRow(
                        label = stringResource(R.string.language_fa),
                        selected = preferences.language == AppLanguage.PERSIAN,
                        onClick = { viewModel.setLanguage(AppLanguage.PERSIAN) },
                        testTag = "lang_fa_option"
                    )
                    LanguageChoiceRow(
                        label = stringResource(R.string.language_en),
                        selected = preferences.language == AppLanguage.ENGLISH,
                        onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                        testTag = "lang_en_option"
                    )
                }
            }

            // 2. Deep Gallery Scan (Core — Expanded by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.TravelExplore,
                    title = stringResource(R.string.settings_section_deep_scan),
                    expanded = expandDeepScan,
                    onToggleExpanded = { expandDeepScan = !expandDeepScan },
                    onResetSection = {
                        viewModel.resetDeepScanDefaults()
                        Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.deep_scan_mode_label), style = MaterialTheme.typography.titleSmall)
                    TonalSegmentedTabs(
                        items = listOf(
                            SegmentedTabItem(stringResource(R.string.deep_scan_mode_off)),
                            SegmentedTabItem(stringResource(R.string.deep_scan_mode_auto)),
                            SegmentedTabItem(stringResource(R.string.deep_scan_mode_on))
                        ),
                        selectedIndex = DeepScanMode.entries.indexOf(preferences.deepScanMode).coerceAtLeast(0),
                        onSelect = { idx ->
                            viewModel.setDeepScanMode(DeepScanMode.entries.getOrElse(idx) { DeepScanMode.AUTO_DETECT })
                        }
                    )

                    SettingToggleRow(
                        title = stringResource(R.string.deep_scan_all_pages_title),
                        subtitle = stringResource(R.string.deep_scan_all_pages_desc),
                        checked = preferences.deepScanAllPages,
                        onCheckedChange = viewModel::setDeepScanAllPages
                    )

                    if (preferences.deepScanAllPages) {
                        SettingSliderRow(
                            label = stringResource(R.string.deep_scan_max_gallery_pages_label, preferences.deepScanMaxPages),
                            value = preferences.deepScanMaxPages.toFloat(),
                            valueRange = 1f..50f,
                            onValueChange = { viewModel.setDeepScanMaxPages(it.toInt().coerceIn(1, 50)) }
                        )
                    }

                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_max_pages_label, preferences.deepScanLimit),
                        value = preferences.deepScanLimit.toFloat(),
                        valueRange = 5f..200f,
                        onValueChange = { viewModel.setDeepScanLimit(((it / 5f).toInt() * 5).coerceIn(5, 200)) }
                    )

                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_workers_label, preferences.deepScanWorkers),
                        value = preferences.deepScanWorkers.toFloat(),
                        valueRange = 1f..10f,
                        steps = 8,
                        onValueChange = { viewModel.setDeepScanWorkers(it.toInt().coerceIn(1, 10)) }
                    )

                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_timeout_label, preferences.deepScanTimeoutSec),
                        value = preferences.deepScanTimeoutSec.toFloat(),
                        valueRange = 5f..60f,
                        onValueChange = { viewModel.setDeepScanTimeoutSec(it.toInt().coerceIn(5, 60)) }
                    )

                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_delay_label, preferences.deepScanDelayMs),
                        value = preferences.deepScanDelayMs.toFloat(),
                        valueRange = 0f..2000f,
                        onValueChange = { viewModel.setDeepScanDelayMs(((it / 100f).toInt() * 100).coerceIn(0, 2000)) }
                    )

                    SettingToggleRow(
                        title = stringResource(R.string.deep_scan_same_domain_title),
                        subtitle = stringResource(R.string.deep_scan_same_domain_desc),
                        checked = preferences.deepScanSameDomainOnly,
                        onCheckedChange = viewModel::setDeepScanSameDomainOnly
                    )

                    SettingToggleRow(
                        title = stringResource(R.string.deep_scan_only_img_title),
                        subtitle = stringResource(R.string.deep_scan_only_img_desc),
                        checked = preferences.deepScanOnlyImgWrappedLinks,
                        onCheckedChange = viewModel::setDeepScanOnlyImgWrappedLinks
                    )

                    OutlinedTextField(
                        value = preferences.deepScanIncludeKeywords,
                        onValueChange = viewModel::setDeepScanIncludeKeywords,
                        label = { Text(stringResource(R.string.deep_scan_include_kw_label)) },
                        placeholder = { Text(stringResource(R.string.deep_scan_include_kw_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.inputCorner),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = preferences.deepScanExcludeKeywords,
                        onValueChange = viewModel::setDeepScanExcludeKeywords,
                        label = { Text(stringResource(R.string.deep_scan_exclude_kw_label)) },
                        placeholder = { Text(stringResource(R.string.deep_scan_exclude_kw_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.inputCorner),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(stringResource(R.string.deep_scan_result_mode_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.deepScanResultMode == DeepScanResultMode.REPLACE_THUMBNAIL,
                            onClick = { viewModel.setDeepScanResultMode(DeepScanResultMode.REPLACE_THUMBNAIL) },
                            label = { Text(stringResource(R.string.deep_scan_replace_thumb)) }
                        )
                        FilterChip(
                            selected = preferences.deepScanResultMode == DeepScanResultMode.KEEP_BOTH,
                            onClick = { viewModel.setDeepScanResultMode(DeepScanResultMode.KEEP_BOTH) },
                            label = { Text(stringResource(R.string.deep_scan_keep_both)) }
                        )
                    }
                }
            }

            // 3. Modular Extraction Engine (Core — Expanded by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.settings_section_modules),
                    expanded = expandModules,
                    onToggleExpanded = { expandModules = !expandModules },
                    onResetSection = {
                        viewModel.resetExtractionDefaults()
                        Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    SettingToggleRow(
                        title = stringResource(R.string.mod_standard_html_title),
                        subtitle = stringResource(R.string.mod_standard_html_desc),
                        checked = preferences.standardHtmlEnabled,
                        onCheckedChange = viewModel::setStandardHtmlEnabled
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.opt_resolve_originals_title),
                        subtitle = stringResource(R.string.opt_resolve_originals_desc),
                        checked = preferences.resolveOriginals,
                        onCheckedChange = viewModel::setResolveOriginals
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.opt_deep_scan_title),
                        subtitle = stringResource(R.string.opt_deep_scan_desc),
                        checked = preferences.deepScanEnabled,
                        onCheckedChange = viewModel::setDeepScanEnabled
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.opt_js_fallback_title),
                        subtitle = stringResource(R.string.opt_js_fallback_desc),
                        checked = preferences.autoJsFallback,
                        onCheckedChange = viewModel::setAutoJsFallback
                    )
                    if (preferences.autoJsFallback) {
                        SettingSliderRow(
                            label = stringResource(R.string.mod_js_wait_label, preferences.jsWaitTimeMs),
                            value = preferences.jsWaitTimeMs.toFloat(),
                            valueRange = 500f..8000f,
                            onValueChange = { viewModel.setJsWaitTimeMs(((it / 250f).toInt() * 250).coerceIn(500, 8000)) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    SettingSliderRow(
                        label = stringResource(R.string.filter_min_width_label, preferences.minImageWidthPx),
                        value = preferences.minImageWidthPx.toFloat(),
                        valueRange = 0f..1000f,
                        onValueChange = { viewModel.setMinImageWidthPx(((it / 50f).toInt() * 50).coerceIn(0, 1000)) }
                    )
                    SettingSliderRow(
                        label = stringResource(R.string.filter_min_height_label, preferences.minImageHeightPx),
                        value = preferences.minImageHeightPx.toFloat(),
                        valueRange = 0f..1000f,
                        onValueChange = { viewModel.setMinImageHeightPx(((it / 50f).toInt() * 50).coerceIn(0, 1000)) }
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.opt_hide_tracking_title),
                        subtitle = stringResource(R.string.opt_hide_tracking_desc),
                        checked = preferences.hideTrackingPixels,
                        onCheckedChange = viewModel::setHideTrackingPixels
                    )
                }
            }

            // 4. Network & Request Settings (Advanced — Collapsed by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.Public,
                    title = stringResource(R.string.settings_section_network),
                    expanded = expandNetwork,
                    onToggleExpanded = { expandNetwork = !expandNetwork },
                    onResetSection = {
                        viewModel.resetNetworkDefaults()
                        Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.ua_preset_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.userAgentPreset == UserAgentPreset.MOBILE_CHROME,
                            onClick = { viewModel.setUserAgentPreset(UserAgentPreset.MOBILE_CHROME) },
                            label = { Text(stringResource(R.string.ua_mobile_chrome)) }
                        )
                        FilterChip(
                            selected = preferences.userAgentPreset == UserAgentPreset.DESKTOP_CHROME,
                            onClick = { viewModel.setUserAgentPreset(UserAgentPreset.DESKTOP_CHROME) },
                            label = { Text(stringResource(R.string.ua_desktop_chrome)) }
                        )
                        FilterChip(
                            selected = preferences.userAgentPreset == UserAgentPreset.CUSTOM,
                            onClick = { viewModel.setUserAgentPreset(UserAgentPreset.CUSTOM) },
                            label = { Text(stringResource(R.string.ua_custom)) }
                        )
                    }
                    if (preferences.userAgentPreset == UserAgentPreset.CUSTOM) {
                        OutlinedTextField(
                            value = preferences.customUserAgent,
                            onValueChange = viewModel::setCustomUserAgent,
                            placeholder = { Text(stringResource(R.string.ua_custom_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(tokens.inputCorner),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    SettingToggleRow(
                        title = stringResource(R.string.net_send_referer_title),
                        subtitle = stringResource(R.string.net_send_referer_desc),
                        checked = preferences.sendRefererHeader,
                        onCheckedChange = viewModel::setSendRefererHeader
                    )
                    SettingSliderRow(
                        label = stringResource(R.string.net_max_retries_label, preferences.maxRetries),
                        value = preferences.maxRetries.toFloat(),
                        valueRange = 0f..5f,
                        steps = 4,
                        onValueChange = { viewModel.setMaxRetries(it.toInt().coerceIn(0, 5)) }
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.net_cookies_title),
                        subtitle = stringResource(R.string.net_cookies_desc),
                        checked = preferences.cookiesEnabled,
                        onCheckedChange = viewModel::setCookiesEnabled
                    )
                }
            }

            // 5. Download & Storage Defaults (Advanced — Collapsed by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.Download,
                    title = stringResource(R.string.settings_section_download_defaults),
                    expanded = expandDownload,
                    onToggleExpanded = { expandDownload = !expandDownload },
                    onResetSection = {
                        viewModel.resetDownloadDefaults()
                        Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.base_folder_label), style = MaterialTheme.typography.titleSmall)
                    Text(preferences.baseFolderDisplay, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { folderPicker.launch(null) }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_choose_folder))
                        }
                        if (preferences.customBaseFolderUri != null) {
                            TextButton(onClick = { viewModel.setCustomBaseFolder(null) }) {
                                Text(stringResource(R.string.btn_reset_folder))
                            }
                        }
                    }

                    Text(stringResource(R.string.dl_folder_pattern_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ProjectNameMode.PAGE_TITLE to R.string.pattern_page_title,
                            ProjectNameMode.DOMAIN to R.string.pattern_domain,
                            ProjectNameMode.DATE_TITLE to R.string.pattern_date_title,
                            ProjectNameMode.ASK_EVERY_TIME to R.string.pattern_ask_every_time
                        ).forEach { (pattern, labelRes) ->
                            FilterChip(
                                selected = preferences.projectSubfolderPattern == pattern,
                                onClick = { viewModel.setProjectSubfolderPattern(pattern) },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }

                    SettingSliderRow(
                        label = stringResource(R.string.dl_concurrent_label, preferences.concurrentDownloads),
                        value = preferences.concurrentDownloads.toFloat(),
                        valueRange = 1f..6f,
                        steps = 4,
                        onValueChange = { viewModel.setConcurrentDownloads(it.toInt().coerceIn(1, 6)) }
                    )
                    SettingSliderRow(
                        label = stringResource(R.string.dl_delay_label, preferences.downloadDelayMs),
                        value = preferences.downloadDelayMs.toFloat(),
                        valueRange = 0f..2000f,
                        onValueChange = { viewModel.setDownloadDelayMs(((it / 50f).toInt() * 50).coerceIn(0, 2000)) }
                    )

                    Text(stringResource(R.string.quality_preset_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QualityPreset.entries.forEach { preset ->
                            val labelRes = when (preset) {
                                QualityPreset.ORIGINAL -> R.string.quality_original
                                QualityPreset.HIGH -> R.string.quality_high
                                QualityPreset.MEDIUM -> R.string.quality_medium
                                QualityPreset.LOW -> R.string.quality_low
                            }
                            FilterChip(
                                selected = preferences.defaultQualityPreset == preset,
                                onClick = { viewModel.setDefaultQualityPreset(preset) },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }

                    Text(stringResource(R.string.max_width_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaxWidthOption.entries.forEach { opt ->
                            FilterChip(
                                selected = preferences.defaultMaxWidth == opt,
                                onClick = { viewModel.setDefaultMaxWidth(opt) },
                                label = { Text(opt.maxWidthPx?.let { "${it}px" } ?: stringResource(R.string.quality_original)) }
                            )
                        }
                    }

                    Text(stringResource(R.string.output_format_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutputFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = preferences.defaultOutputFormat == fmt,
                                onClick = { viewModel.setDefaultOutputFormat(fmt) },
                                label = { Text(fmt.extension?.uppercase() ?: stringResource(R.string.quality_original)) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = stringResource(R.string.skip_duplicates_label),
                        checked = preferences.skipDuplicates,
                        onCheckedChange = viewModel::setSkipDuplicates
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.dl_zip_default_title),
                        subtitle = stringResource(R.string.dl_zip_default_desc),
                        checked = preferences.exportZipByDefault,
                        onCheckedChange = viewModel::setExportZipByDefault
                    )
                    SettingToggleRow(
                        title = stringResource(R.string.dl_fgs_title),
                        subtitle = stringResource(R.string.dl_fgs_desc),
                        checked = preferences.useForegroundService,
                        onCheckedChange = viewModel::setUseForegroundService
                    )
                }
            }

            // 6. Backup (JSON Export/Import) & Global Reset (Advanced — Collapsed by default)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Rounded.Backup,
                    title = stringResource(R.string.settings_section_backup),
                    expanded = expandBackup,
                    onToggleExpanded = { expandBackup = !expandBackup }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("imagegrab-settings.json") },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_export_settings))
                        }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_import_settings))
                        }
                    }

                    Button(
                        onClick = { showGlobalResetDialog = true },
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_all_settings_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_reset_all))
                    }
                }
            }

            // About Card
            item {
                StyledCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.settings_about_title), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(R.string.settings_about_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGlobalResetDialog) {
        AlertDialog(
            onDismissRequest = { showGlobalResetDialog = false },
            shape = RoundedCornerShape(tokens.sheetCorner),
            icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.settings_reset_all_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_all_confirm_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showGlobalResetDialog = false
                        viewModel.resetAllDefaults()
                        Toast.makeText(context, allResetMsg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.settings_reset_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showGlobalResetDialog = false }) {
                    Text(stringResource(R.string.settings_cancel_btn))
                }
            }
        )
    }
}

@Composable
private fun StyleChoiceCard(
    title: String,
    description: String,
    previewBg: Color,
    previewAccent: Color,
    previewCorner: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.cardCorner)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(previewCorner.coerceAtMost(18.dp)))
                    .background(previewBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(previewAccent)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LanguageChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
