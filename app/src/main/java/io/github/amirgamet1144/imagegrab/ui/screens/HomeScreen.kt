package io.github.amirgamet1144.imagegrab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.local.GalleryHistoryEntity
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.InputMode
import io.github.amirgamet1144.imagegrab.domain.model.ScanErrorCodes
import io.github.amirgamet1144.imagegrab.domain.model.ScanPhase
import io.github.amirgamet1144.imagegrab.domain.model.ScanState
import io.github.amirgamet1144.imagegrab.ui.components.ActiveSmartProfileBadge
import io.github.amirgamet1144.imagegrab.ui.components.ClipboardPillBanner
import io.github.amirgamet1144.imagegrab.ui.components.MiniBadge
import io.github.amirgamet1144.imagegrab.ui.components.SegmentedTabItem
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.RateLimitDiagnosticBanner
import io.github.amirgamet1144.imagegrab.ui.components.TonalSegmentedTabs
import io.github.amirgamet1144.imagegrab.ui.components.bouncyPressScale
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import androidx.compose.runtime.remember

@Composable
fun HomeScreen(
    urlInput: String,
    htmlInput: String,
    htmlBaseUrl: String,
    inputMode: InputMode,
    preferences: AppPreferences,
    scanState: ScanState,
    clipboardCandidate: String?,
    recentHistory: List<GalleryHistoryEntity>,
    onUrlChange: (String) -> Unit,
    onHtmlChange: (String) -> Unit,
    onHtmlBaseUrlChange: (String) -> Unit,
    onInputModeChange: (InputMode) -> Unit,
    onExtractClick: () -> Unit,
    onParseHtmlClick: () -> Unit,
    onOpenMiniBrowser: () -> Unit,
    onToggleDeepScan: (Boolean) -> Unit,
    onToggleResolveOriginals: (Boolean) -> Unit,
    onToggleAutoJs: (Boolean) -> Unit,
    onAcceptClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    onHistoryItemClick: (GalleryHistoryEntity) -> Unit,
    onSeeAllHistory: () -> Unit,
    onResumeActiveScan: () -> Unit = {},
    onPauseActiveScan: () -> Unit = {},
    suggestMiniBrowser: Boolean = false,
    onDismissMiniBrowserTip: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    queueCount: Int = 0,
    matchedProfileDomain: String? = null,
    matchedProfileName: String? = null,
    onOpenProfilesSettings: () -> Unit = {},
    onDismissRateLimit: () -> Unit = {},
    onApplyCautiousProfile: () -> Unit = {},
    onOpenNetworkProxySettings: () -> Unit = {},
    contentPadding: PaddingValues
) {
    val tokens = LocalStyleTokens.current
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // App brand header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.testTag("open_queue_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.Queue,
                                    contentDescription = stringResource(R.string.queue_title),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                                if (queueCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(tokens.cardCorner),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.ImageSearch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Auto-applied domain-aware Smart Profile badge
            item {
                ActiveSmartProfileBadge(
                    profileName = matchedProfileName,
                    domain = matchedProfileDomain,
                    onChangeClick = onOpenProfilesSettings
                )
            }

            // Clipboard auto-detect floating pill
            item {
                ClipboardPillBanner(
                    detectedUrl = clipboardCandidate,
                    onGrab = onAcceptClipboard,
                    onDismiss = onDismissClipboard
                )
            }

            // Live background active scan pill/banner
            item {
                AnimatedVisibility(
                    visible = scanState is ScanState.Scanning,
                    enter = slideInVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { -it / 2 }
                    ) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut()
                ) {
                    val activeScan = scanState as? ScanState.Scanning
                    if (activeScan != null) {
                        val statusText = when {
                            activeScan.phase == ScanPhase.DEEP_SCANNING && activeScan.indexPageTotal > 1 && activeScan.currentPage == 0 ->
                                stringResource(
                                    R.string.active_scan_banner_index,
                                    activeScan.indexPageCurrent,
                                    activeScan.indexPageTotal,
                                    activeScan.totalPages
                                )
                            activeScan.phase == ScanPhase.DEEP_SCANNING && activeScan.totalPages > 0 ->
                                stringResource(
                                    R.string.active_scan_banner_deep,
                                    activeScan.currentPage,
                                    activeScan.totalPages
                                )
                            activeScan.phase == ScanPhase.RESOLVING_ORIGINALS ->
                                stringResource(R.string.scan_resolving)
                            activeScan.phase == ScanPhase.JS_FALLBACK ->
                                stringResource(R.string.scan_js_fallback)
                            else -> stringResource(R.string.active_scan_banner_generic)
                        }
                        val progressFraction: Float? = when {
                            activeScan.phase == ScanPhase.DEEP_SCANNING && activeScan.indexPageTotal > 1 && activeScan.currentPage == 0 ->
                                (activeScan.indexPageCurrent.toFloat() / activeScan.indexPageTotal.coerceAtLeast(1)).coerceIn(0f, 1f)
                            activeScan.phase == ScanPhase.DEEP_SCANNING && activeScan.totalPages > 0 ->
                                (activeScan.currentPage.toFloat() / activeScan.totalPages.coerceAtLeast(1)).coerceIn(0f, 1f)
                            else -> null
                        }
                        val bannerInteraction = remember { MutableInteractionSource() }
                        StyledCard(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            onClick = onResumeActiveScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyPressScale(bannerInteraction)
                                .testTag("active_scan_banner")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.TravelExplore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.active_scan_tap_resume),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (activeScan.phase == ScanPhase.DEEP_SCANNING) {
                                        IconButton(
                                            onClick = onPauseActiveScan,
                                            modifier = Modifier.testTag("active_scan_banner_pause_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Pause,
                                                contentDescription = stringResource(R.string.scan_pause),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.active_scan_tap_resume),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (progressFraction != null) {
                                    LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Smart URL / Paste HTML card
            item {
                StyledCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TonalSegmentedTabs(
                            items = listOf(
                                SegmentedTabItem(
                                    label = stringResource(R.string.tab_url_mode),
                                    icon = Icons.Rounded.Link
                                ),
                                SegmentedTabItem(
                                    label = stringResource(R.string.tab_paste_html),
                                    icon = Icons.Rounded.Code
                                )
                            ),
                            selectedIndex = if (inputMode == InputMode.URL) 0 else 1,
                            onSelect = { idx ->
                                onInputModeChange(if (idx == 0) InputMode.URL else InputMode.PASTE_HTML)
                            },
                            modifier = Modifier.testTag("input_mode_tabs")
                        )

                        if (inputMode == InputMode.URL) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = onUrlChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("url_input_field"),
                                placeholder = { Text(stringResource(R.string.url_input_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(tokens.inputCorner),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailingIcon = {
                                    if (urlInput.isNotEmpty()) {
                                        IconButton(onClick = { onUrlChange("") }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Clear,
                                                contentDescription = stringResource(R.string.btn_clear),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                clipboard.getText()?.text?.let { onUrlChange(it.trim()) }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = stringResource(R.string.btn_paste),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(onGo = { onExtractClick() })
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val extractInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = onExtractClick,
                                    interactionSource = extractInteraction,
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .bouncyPressScale(extractInteraction)
                                        .testTag("extract_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.btn_extract),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenMiniBrowser,
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("mini_browser_button")
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.btn_mini_browser),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = suggestMiniBrowser,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                StyledCard(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_mini_browser_tip_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Language,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.mini_browser_tip_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = onDismissMiniBrowserTip,
                                                modifier = Modifier.testTag("home_mini_browser_tip_dismiss")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.content_desc_close),
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.mini_browser_tip_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f),
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        FilledTonalButton(
                                            onClick = onOpenMiniBrowser,
                                            shape = RoundedCornerShape(tokens.buttonCorner),
                                            modifier = Modifier
                                                .padding(end = 8.dp)
                                                .height(48.dp)
                                                .testTag("home_mini_browser_tip_action")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Language,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.mini_browser_tip_action),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = htmlBaseUrl,
                                onValueChange = onHtmlBaseUrlChange,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.html_base_url_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(tokens.inputCorner)
                            )
                            OutlinedTextField(
                                value = htmlInput,
                                onValueChange = onHtmlChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .testTag("html_input_field"),
                                placeholder = { Text(stringResource(R.string.html_input_hint)) },
                                shape = RoundedCornerShape(tokens.inputCorner)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.getText()?.text?.let { onHtmlChange(it) }
                                    },
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.btn_paste))
                                }
                                Button(
                                    onClick = onParseHtmlClick,
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("parse_html_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.btn_parse_html),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Inline validation error if present
                        AnimatedVisibility(
                            visible = scanState is ScanState.Error,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            val errState = scanState as? ScanState.Error
                            val errCode = errState?.message.orEmpty()
                            if (errCode == ScanErrorCodes.SECURITY_VERIFICATION_REQUIRED) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.security_verify_title),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stringResource(R.string.security_verify_desc),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    FilledTonalButton(
                                        onClick = onOpenMiniBrowser,
                                        shape = RoundedCornerShape(tokens.buttonCorner),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("security_verify_open_browser_btn")
                                    ) {
                                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_mini_browser))
                                    }
                                }
                            } else if (errCode == ScanErrorCodes.RATE_LIMITED) {
                                RateLimitDiagnosticBanner(
                                    retryAfterSec = errState?.retryAfterSec,
                                    onRetryLater = onDismissRateLimit,
                                    onUseCautiousProfile = onApplyCautiousProfile,
                                    onOpenNetworkSettings = onOpenNetworkProxySettings
                                )
                            } else {
                                val msg = when (errCode) {
                                    "INVALID_URL" -> stringResource(R.string.error_invalid_url)
                                    "EMPTY_HTML" -> stringResource(R.string.error_empty_html)
                                    else -> stringResource(R.string.scan_error_title)
                                }
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // Extraction method toggles
            item {
                StyledCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        ExtractionToggleRow(
                            icon = Icons.Rounded.TravelExplore,
                            title = stringResource(R.string.opt_deep_scan_title),
                            subtitle = stringResource(R.string.opt_deep_scan_desc),
                            checked = preferences.deepScanEnabled,
                            onCheckedChange = onToggleDeepScan
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ExtractionToggleRow(
                            icon = Icons.Rounded.HighQuality,
                            title = stringResource(R.string.opt_resolve_originals_title),
                            subtitle = stringResource(R.string.opt_resolve_originals_desc),
                            checked = preferences.resolveOriginals,
                            onCheckedChange = onToggleResolveOriginals
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ExtractionToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = stringResource(R.string.opt_js_fallback_title),
                            subtitle = stringResource(R.string.opt_js_fallback_desc),
                            checked = preferences.autoJsFallback,
                            onCheckedChange = onToggleAutoJs
                        )
                    }
                }
            }

            // Recent & Bookmarked quick access or Hero Empty Banner
            if (recentHistory.isEmpty()) {
                item {
                    StyledCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_gallery),
                                    contentDescription = stringResource(R.string.app_tagline),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.0f),
                                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
                                                )
                                            )
                                        )
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.history_empty_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.history_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.recent_section_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = onSeeAllHistory) {
                            Text(stringResource(R.string.see_all))
                        }
                    }
                }
                items(recentHistory.take(5), key = { it.id }) { entry ->
                    RecentHistoryCompactRow(
                        entry = entry,
                        onClick = { onHistoryItemClick(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtractionToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
            color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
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

@Composable
private fun RecentHistoryCompactRow(
    entry: GalleryHistoryEntity,
    onClick: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    StyledCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape((tokens.imageCardCorner - 6.dp).coerceAtLeast(8.dp)))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (!entry.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.thumbnailUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.domain,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            if (entry.isBookmarked) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            MiniBadge(
                text = stringResource(R.string.history_images_count, entry.imageCount),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
