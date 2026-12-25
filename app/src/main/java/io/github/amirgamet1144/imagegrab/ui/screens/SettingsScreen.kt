package io.github.amirgamet1144.imagegrab.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanResultMode
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticSettingKeys
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.ProjectNameMode
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.UserAgentPreset
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import io.github.amirgamet1144.imagegrab.ui.MainGrabViewModel
import io.github.amirgamet1144.imagegrab.ui.components.SegmentedTabItem
import io.github.amirgamet1144.imagegrab.ui.components.SettingSliderRow
import io.github.amirgamet1144.imagegrab.ui.components.SettingToggleRow
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.TonalSegmentedTabs
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlinx.coroutines.delay

private enum class SettingsPage {
    HUB,
    LOOK_AND_FEEL,
    DEEP_SCAN,
    NETWORK_PROFILES,
    DOWNLOAD_NAMING,
    COOKIES,
    TROUBLESHOOTING,
    ABOUT_UPDATES
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel,
    contentPadding: PaddingValues,
    highlightSettingKey: String? = null,
    onHighlightConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalStyleTokens.current

    val domainProfiles by viewModel.domainProfiles.collectAsStateWithLifecycle()
    val customSiteProfiles by viewModel.customSiteProfiles.collectAsStateWithLifecycle()

    var currentPage by remember { mutableStateOf(SettingsPage.HUB) }
    var activeHighlightKey by remember { mutableStateOf<String?>(null) }
    var showGlobalResetDialog by remember { mutableStateOf(false) }

    var isBatteryRestricted by remember { mutableStateOf(checkBatteryRestricted(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryRestricted = checkBatteryRestricted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentPage != SettingsPage.HUB) {
        currentPage = SettingsPage.HUB
    }

    LaunchedEffect(highlightSettingKey) {
        if (!highlightSettingKey.isNullOrBlank()) {
            currentPage = when (highlightSettingKey) {
                DiagnosticSettingKeys.DEEP_SCAN_LIMIT,
                DiagnosticSettingKeys.DEEP_SCAN_MAX_PAGES,
                DiagnosticSettingKeys.DEEP_SCAN_WORKERS,
                DiagnosticSettingKeys.DEEP_SCAN_DELAY,
                DiagnosticSettingKeys.JS_FALLBACK -> SettingsPage.DEEP_SCAN
                DiagnosticSettingKeys.NET_REFERER,
                DiagnosticSettingKeys.NET_PROXY -> SettingsPage.NETWORK_PROFILES
                DiagnosticSettingKeys.DL_DELAY -> SettingsPage.DOWNLOAD_NAMING
                else -> SettingsPage.HUB
            }
            activeHighlightKey = highlightSettingKey
            delay(1800)
            activeHighlightKey = null
            onHighlightConsumed()
        }
    }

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
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportSettingsJson().toByteArray(Charsets.UTF_8))
                }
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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                val rtlSign = if (preferences.language.isRtl) -1 else 1
                if (targetState == SettingsPage.HUB) {
                    (slideInHorizontally(tween(220)) { -rtlSign * (it / 6) } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { rtlSign * (it / 6) } + fadeOut(tween(150)))
                } else {
                    (slideInHorizontally(tween(220)) { rtlSign * (it / 6) } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { -rtlSign * (it / 6) } + fadeOut(tween(150)))
                }
            },
            label = "settingsPageTransition",
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) { page ->
            val navBarBottom = WindowInsets.navigationBars
                .asPaddingValues()
                .calculateBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = tokens.screenPadding,
                    end = tokens.screenPadding,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = maxOf(
                        contentPadding.calculateBottomPadding(),
                        navBarBottom + 124.dp
                    ) + if (page == SettingsPage.HUB) 24.dp else 44.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (page == SettingsPage.HUB) {
                    item {
                        Text(
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.displaySmall,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    if (isBatteryRestricted) {
                        item {
                            StyledCard(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("battery_optimization_banner")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BatteryAlert,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.battery_banner_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                            Text(
                                                text = stringResource(R.string.battery_banner_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        FilledTonalButton(
                                            onClick = { openBatteryOptimizationSettings(context) }
                                        ) {
                                            Text(stringResource(R.string.battery_banner_action))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        StyledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsHubRow(
                                    icon = Icons.Rounded.Palette,
                                    title = stringResource(R.string.hub_look_feel_title),
                                    subtitle = stringResource(R.string.hub_look_feel_sub),
                                    onClick = { currentPage = SettingsPage.LOOK_AND_FEEL },
                                    testTag = "hub_look_feel"
                                )
                                HubDivider()
                                SettingsHubRow(
                                    icon = Icons.Rounded.TravelExplore,
                                    title = stringResource(R.string.hub_deep_scan_title),
                                    subtitle = stringResource(R.string.hub_deep_scan_sub),
                                    onClick = { currentPage = SettingsPage.DEEP_SCAN },
                                    testTag = "hub_deep_scan"
                                )
                                HubDivider()
                                SettingsHubRow(
                                    icon = Icons.Rounded.Public,
                                    title = stringResource(R.string.hub_network_title),
                                    subtitle = stringResource(R.string.hub_network_sub),
                                    onClick = { currentPage = SettingsPage.NETWORK_PROFILES },
                                    testTag = "hub_network"
                                )
                                HubDivider()
                                SettingsHubRow(
                                    icon = Icons.Rounded.FolderOpen,
                                    title = stringResource(R.string.hub_download_title),
                                    subtitle = stringResource(R.string.hub_download_sub),
                                    onClick = { currentPage = SettingsPage.DOWNLOAD_NAMING },
                                    testTag = "hub_download"
                                )
                            }
                        }
                    }

                    item {
                        StyledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsHubRow(
                                    icon = Icons.Rounded.Cookie,
                                    title = stringResource(R.string.hub_cookies_title),
                                    subtitle = stringResource(R.string.hub_cookies_sub),
                                    onClick = { currentPage = SettingsPage.COOKIES },
                                    testTag = "hub_cookies"
                                )
                                HubDivider()
                                SettingsHubRow(
                                    icon = Icons.Rounded.Build,
                                    title = stringResource(R.string.hub_troubleshoot_title),
                                    subtitle = stringResource(R.string.hub_troubleshoot_sub),
                                    onClick = { currentPage = SettingsPage.TROUBLESHOOTING },
                                    testTag = "hub_troubleshoot"
                                )
                                HubDivider()
                                SettingsHubRow(
                                    icon = Icons.Rounded.Info,
                                    title = stringResource(R.string.hub_about_title),
                                    subtitle = stringResource(R.string.hub_about_sub),
                                    onClick = { currentPage = SettingsPage.ABOUT_UPDATES },
                                    testTag = "hub_about"
                                )
                            }
                        }
                    }
                } else {
                    item {
                        val titleRes = when (page) {
                            SettingsPage.LOOK_AND_FEEL -> R.string.hub_look_feel_title
                            SettingsPage.DEEP_SCAN -> R.string.hub_deep_scan_title
                            SettingsPage.NETWORK_PROFILES -> R.string.hub_network_title
                            SettingsPage.DOWNLOAD_NAMING -> R.string.hub_download_title
                            SettingsPage.COOKIES -> R.string.hub_cookies_title
                            SettingsPage.TROUBLESHOOTING -> R.string.hub_troubleshoot_title
                            SettingsPage.ABOUT_UPDATES -> R.string.hub_about_title
                            SettingsPage.HUB -> R.string.nav_settings
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { currentPage = SettingsPage.HUB },
                                modifier = Modifier.testTag("settings_subpage_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.content_desc_back)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    when (page) {
                        SettingsPage.LOOK_AND_FEEL -> item {
                            LookAndFeelSubPage(preferences = preferences, viewModel = viewModel)
                        }

                        SettingsPage.DEEP_SCAN -> item {
                            DeepScanSubPageContent(
                                preferences = preferences,
                                viewModel = viewModel,
                                activeHighlightKey = activeHighlightKey,
                                onResetDeep = {
                                    viewModel.resetDeepScanDefaults()
                                    viewModel.resetExtractionDefaults()
                                    Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        SettingsPage.NETWORK_PROFILES -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SiteProfilesSection(
                                    customProfiles = customSiteProfiles,
                                    domainProfiles = domainProfiles,
                                    onApplyProfileGlobally = { viewModel.applySiteProfileGlobally(it) },
                                    onBindProfileToDomain = { d, p -> viewModel.bindProfileToDomain(d, p) },
                                    onRemoveDomainBinding = { viewModel.removeDomainProfile(it) },
                                    onSaveCustomProfile = { viewModel.saveCustomSiteProfile(it) },
                                    onDeleteCustomProfile = { viewModel.deleteCustomSiteProfile(it) }
                                )

                                io.github.amirgamet1144.imagegrab.ui.components.SiteRecipesSection()

                                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.NET_PROXY) {
                                    ProxySettingsCard(
                                        proxyConfig = preferences.proxyConfig,
                                        onProxyConfigChange = { viewModel.setProxyConfig(it) }
                                    )
                                }

                                StyledCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(stringResource(R.string.ua_preset_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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

                                        HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.NET_REFERER) {
                                            SettingToggleRow(
                                                title = stringResource(R.string.net_send_referer_title),
                                                subtitle = stringResource(R.string.net_send_referer_desc),
                                                checked = preferences.sendRefererHeader,
                                                onCheckedChange = viewModel::setSendRefererHeader
                                            )
                                        }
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
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = {
                                                viewModel.resetNetworkDefaults()
                                                Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                                            }) {
                                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.settings_reset_section))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsPage.DOWNLOAD_NAMING -> item {
                            DownloadNamingSubPageContent(
                                preferences = preferences,
                                viewModel = viewModel,
                                activeHighlightKey = activeHighlightKey,
                                onPickFolder = { folderPicker.launch(null) },
                                onExportJson = { exportJsonLauncher.launch("imagegrab-settings.json") },
                                onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                                onResetSection = {
                                    viewModel.resetDownloadDefaults()
                                    Toast.makeText(context, sectionResetMsg, Toast.LENGTH_SHORT).show()
                                },
                                onResetAll = { showGlobalResetDialog = true }
                            )
                        }

                        SettingsPage.COOKIES -> item { CookiesManagerSubPage() }
                        SettingsPage.TROUBLESHOOTING -> item {
                            TroubleshootingSubPage(preferences = preferences, viewModel = viewModel)
                        }
                        SettingsPage.ABOUT_UPDATES -> item {
                            AboutAndUpdatesSubPage(preferences = preferences, viewModel = viewModel)
                        }

                        SettingsPage.HUB -> Unit
                    }

                    if (page != SettingsPage.HUB) {
                        item {
                            Spacer(
                                modifier = Modifier.height(if (tokens.useFloatingNavBar) 16.dp else 8.dp)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepScanSubPageContent(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel,
    activeHighlightKey: String?,
    onResetDeep: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.deep_scan_mode_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
                    HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.DEEP_SCAN_MAX_PAGES) {
                        SettingSliderRow(
                            label = stringResource(R.string.deep_scan_max_gallery_pages_label, preferences.deepScanMaxPages),
                            value = preferences.deepScanMaxPages.toFloat(),
                            valueRange = 1f..50f,
                            onValueChange = { viewModel.setDeepScanMaxPages(it.toInt().coerceIn(1, 50)) }
                        )
                    }
                }

                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.DEEP_SCAN_LIMIT) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingToggleRow(
                            title = stringResource(R.string.deep_scan_unlimited_title),
                            subtitle = stringResource(R.string.deep_scan_unlimited_desc),
                            checked = preferences.deepScanUnlimited,
                            onCheckedChange = viewModel::setDeepScanUnlimited
                        )
                        if (!preferences.deepScanUnlimited) {
                            SettingSliderRow(
                                label = stringResource(R.string.deep_scan_max_pages_label, preferences.deepScanLimit),
                                value = preferences.deepScanLimit.toFloat(),
                                valueRange = 5f..500f,
                                onValueChange = { viewModel.setDeepScanLimit(((it / 5f).toInt() * 5).coerceIn(5, 500)) }
                            )
                        }
                    }
                }

                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.DEEP_SCAN_WORKERS) {
                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_workers_label, preferences.deepScanWorkers),
                        value = preferences.deepScanWorkers.toFloat(),
                        valueRange = 1f..10f,
                        steps = 8,
                        onValueChange = { viewModel.setDeepScanWorkers(it.toInt().coerceIn(1, 10)) }
                    )
                }

                SettingSliderRow(
                    label = stringResource(R.string.deep_scan_timeout_label, preferences.deepScanTimeoutSec),
                    value = preferences.deepScanTimeoutSec.toFloat(),
                    valueRange = 5f..60f,
                    onValueChange = { viewModel.setDeepScanTimeoutSec(it.toInt().coerceIn(5, 60)) }
                )

                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.DEEP_SCAN_DELAY) {
                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_delay_label, preferences.deepScanDelayMs),
                        value = preferences.deepScanDelayMs.toFloat(),
                        valueRange = 0f..2000f,
                        onValueChange = { viewModel.setDeepScanDelayMs(((it / 100f).toInt() * 100).coerceIn(0, 2000)) }
                    )
                }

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

        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.settings_section_modules), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.JS_FALLBACK) {
                    SettingToggleRow(
                        title = stringResource(R.string.opt_js_fallback_title),
                        subtitle = stringResource(R.string.opt_js_fallback_desc),
                        checked = preferences.autoJsFallback,
                        onCheckedChange = viewModel::setAutoJsFallback
                    )
                }
                if (preferences.autoJsFallback) {
                    SettingSliderRow(
                        label = stringResource(R.string.mod_js_wait_label, preferences.jsWaitTimeMs),
                        value = preferences.jsWaitTimeMs.toFloat(),
                        valueRange = 500f..8000f,
                        onValueChange = { viewModel.setJsWaitTimeMs(((it / 250f).toInt() * 250).coerceIn(500, 8000)) }
                    )
                }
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onResetDeep) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_reset_section))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadNamingSubPageContent(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel,
    activeHighlightKey: String?,
    onPickFolder: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onResetSection: () -> Unit,
    onResetAll: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sequential Numbered File Naming Templates
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.naming_template_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FileNamingTemplate.entries.forEach { tpl ->
                        val labelRes = when (tpl) {
                            FileNamingTemplate.ORIGINAL -> R.string.naming_original
                            FileNamingTemplate.SEQUENTIAL -> R.string.naming_sequential
                            FileNamingTemplate.PROJECT_SEQUENTIAL -> R.string.naming_project_seq
                            FileNamingTemplate.INDEX_ORIGINAL -> R.string.naming_index_original
                            FileNamingTemplate.CUSTOM -> R.string.naming_custom
                        }
                        FilterChip(
                            selected = preferences.fileNamingTemplate == tpl,
                            onClick = { viewModel.setFileNamingTemplate(tpl) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                if (preferences.fileNamingTemplate == FileNamingTemplate.CUSTOM) {
                    var patternDraft by remember(preferences.customFileNamePattern) {
                        mutableStateOf(preferences.customFileNamePattern)
                    }
                    OutlinedTextField(
                        value = patternDraft,
                        onValueChange = { next ->
                            patternDraft = next
                            viewModel.setCustomFileNamePattern(next)
                        },
                        label = { Text(stringResource(R.string.naming_custom_pattern_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.inputCorner),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("naming_custom_pattern_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        io.github.amirgamet1144.imagegrab.domain.model.FilenameTemplateFormatter.SUPPORTED_TOKENS.forEach { token ->
                            FilterChip(
                                selected = patternDraft.contains(token, ignoreCase = true),
                                onClick = {
                                    val updated = if (patternDraft.isBlank()) token else "${patternDraft.trimEnd('_', '-', ' ')}_$token"
                                    patternDraft = updated
                                    viewModel.setCustomFileNamePattern(updated)
                                },
                                shape = RoundedCornerShape(tokens.buttonCorner),
                                label = { Text(token, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    val previewName = remember(patternDraft, preferences.zeroPadWidth) {
                        io.github.amirgamet1144.imagegrab.domain.model.FilenameTemplateFormatter.buildPreview(
                            pattern = patternDraft,
                            zeroPadWidth = preferences.zeroPadWidth
                        )
                    }
                    Text(
                        text = stringResource(R.string.naming_live_preview, previewName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("naming_live_preview_text")
                    )
                }
                if (preferences.fileNamingTemplate != FileNamingTemplate.ORIGINAL) {
                    Text(stringResource(R.string.zero_pad_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ZeroPadWidth.entries.forEach { pad ->
                            val label = when (pad) {
                                ZeroPadWidth.AUTO -> stringResource(R.string.zero_pad_auto)
                                ZeroPadWidth.TWO -> "2 (01)"
                                ZeroPadWidth.THREE -> "3 (001)"
                                ZeroPadWidth.FOUR -> "4 (0001)"
                            }
                            FilterChip(
                                selected = preferences.zeroPadWidth == pad,
                                onClick = { viewModel.setZeroPadWidth(pad) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Folder, Speed & Formats
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.base_folder_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(preferences.baseFolderDisplay, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onPickFolder) {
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
                HighlightSettingBox(active = activeHighlightKey == DiagnosticSettingKeys.DL_DELAY) {
                    SettingSliderRow(
                        label = stringResource(R.string.dl_delay_label, preferences.downloadDelayMs),
                        value = preferences.downloadDelayMs.toFloat(),
                        valueRange = 0f..2000f,
                        onValueChange = { viewModel.setDownloadDelayMs(((it / 50f).toInt() * 50).coerceIn(0, 2000)) }
                    )
                }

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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onResetSection) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_reset_section))
                    }
                }
            }
        }

        // JSON Backup & Reset All
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.settings_section_backup), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportJson, shape = RoundedCornerShape(tokens.buttonCorner), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_export_settings), maxLines = 1)
                    }
                    OutlinedButton(onClick = onImportJson, shape = RoundedCornerShape(tokens.buttonCorner), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_import_settings), maxLines = 1)
                    }
                }
                Button(
                    onClick = onResetAll,
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("reset_all_settings_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_reset_all))
                }
            }
        }
    }
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HubDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
private fun HighlightSettingBox(
    active: Boolean,
    content: @Composable () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(durationMillis = 360),
        label = "highlightSettingBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else Color.Transparent,
        animationSpec = tween(durationMillis = 360),
        label = "highlightSettingBorder"
    )
    Surface(
        shape = if (active) RoundedCornerShape(14.dp) else RectangleShape,
        color = bgColor,
        border = if (active) BorderStroke(1.5.dp, borderColor) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = if (active) 8.dp else 6.dp,
                vertical = if (active) 6.dp else 4.dp
            )
        ) {
            content()
        }
    }
}

private fun checkBatteryRestricted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return !pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openBatteryOptimizationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedDirect = runCatching { context.startActivity(directIntent) }.isSuccess
        if (launchedDirect) return

        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(listIntent) }.isSuccess) return
    }
    val fallback = Intent(Settings.ACTION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(fallback) }
}
