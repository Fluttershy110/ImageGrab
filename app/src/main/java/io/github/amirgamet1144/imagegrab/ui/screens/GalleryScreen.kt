package io.github.amirgamet1144.imagegrab.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.network.ImageRetryPipeline
import io.github.amirgamet1144.imagegrab.data.network.ImageRetryResult
import kotlinx.coroutines.launch
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssue
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.ImageFormat
import io.github.amirgamet1144.imagegrab.domain.model.ScanErrorCodes
import io.github.amirgamet1144.imagegrab.domain.model.ScanPhase
import io.github.amirgamet1144.imagegrab.domain.model.ScanState
import io.github.amirgamet1144.imagegrab.domain.model.SortOption
import io.github.amirgamet1144.imagegrab.ui.GalleryFilterState
import io.github.amirgamet1144.imagegrab.ui.components.ActiveSmartProfileBadge
import io.github.amirgamet1144.imagegrab.ui.components.DiagnosticBannerHost
import io.github.amirgamet1144.imagegrab.ui.components.DomainProfilePromptBanner
import io.github.amirgamet1144.imagegrab.ui.components.DownloadProgressBanner
import io.github.amirgamet1144.imagegrab.ui.components.MiniBadge
import io.github.amirgamet1144.imagegrab.ui.components.RateLimitDiagnosticBanner
import io.github.amirgamet1144.imagegrab.ui.components.ShimmerImageCard
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.bouncyPressScale
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    scanState: ScanState,
    visibleImages: List<ExtractedImage>,
    filterState: GalleryFilterState,
    isBookmarked: Boolean,
    downloadProgress: DownloadProgressState,
    onBack: () -> Unit,
    onCancelScan: () -> Unit,
    onRetryScan: () -> Unit,
    onRescan: () -> Unit = onRetryScan,
    onOpenMiniBrowser: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFormatFilterChange: (ImageFormat?) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleTinyPixels: () -> Unit,
    onToggleSelection: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleBookmark: () -> Unit,
    onImageTap: (Int) -> Unit,
    onSplitImage: (ExtractedImage) -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onCancelDownload: () -> Unit,
    onScanRemaining: () -> Unit = {},
    hasCustomOverrides: Boolean = false,
    onOpenOverridesSheet: () -> Unit = {},
    pendingDomainPrompt: String? = null,
    onAcceptDomainPrompt: () -> Unit = {},
    onDismissDomainPrompt: () -> Unit = {},
    diagnostics: List<DiagnosticIssue> = emptyList(),
    onQuickFixDiagnostic: (DiagnosticIssue) -> Unit = {},
    onOpenDiagnosticSetting: (String) -> Unit = {},
    onDismissDiagnostic: (DiagnosticIssue) -> Unit = {},
    imageReloadEpoch: Int = 0,
    onImageLoadError: (String, String) -> Unit = { _, _ -> },
    matchedProfileDomain: String? = null,
    matchedProfileName: String? = null,
    onDismissRateLimitError: () -> Unit = onBack,
    onApplyCautiousProfile: () -> Unit = {},
    onOpenNetworkProxySettings: () -> Unit = {},
    onEnableHttp1SafeMode: () -> Unit = {},
    onRetryFailedItems: () -> Unit = {},
    onPauseScan: () -> Unit = onCancelScan,
    suggestMiniBrowser: Boolean = false,
    onDismissMiniBrowserTip: () -> Unit = {}
) {
    BackHandler { onBack() }

    val tokens = LocalStyleTokens.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val retryScope = rememberCoroutineScope()
    val manualRetryStates = remember(imageReloadEpoch) {
        mutableStateMapOf<String, ManualRetryCardState>()
    }
    var showSortMenu by remember { mutableStateOf(false) }

    val selectedCount = (scanState as? ScanState.Success)?.images?.count { it.isSelected } ?: 0
    val hasTinyPixels = (scanState as? ScanState.Success)?.images?.any { it.isTrackingPixel } == true

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gallery_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.content_desc_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = when {
                                selectedCount > 0 -> stringResource(R.string.selection_count, selectedCount)
                                scanState is ScanState.Success -> scanState.pageTitle
                                else -> stringResource(R.string.gallery_title)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (scanState is ScanState.Success && selectedCount == 0) {
                            Text(
                                text = stringResource(R.string.scan_complete_summary, visibleImages.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (scanState is ScanState.Success) {
                        if (scanState.sourceUrl.startsWith("http", true)) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRescan()
                                },
                                modifier = Modifier.testTag("gallery_rescan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.gallery_rescan)
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenOverridesSheet,
                            modifier = Modifier.testTag("gallery_overrides_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = stringResource(R.string.overrides_sheet_title),
                                    tint = if (hasCustomOverrides) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (hasCustomOverrides) {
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
                        if (selectedCount > 0) {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.clear_selection))
                            }
                        } else {
                            IconButton(onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelectAll()
                            }) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(R.string.select_all))
                            }
                        }
                        if (scanState.sourceUrl.startsWith("http", true)) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleBookmark()
                                },
                                modifier = Modifier.testTag("bookmark_gallery_button")
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = stringResource(
                                        if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add
                                    ),
                                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_original)) },
                                    onClick = { onSortChange(SortOption.ORIGINAL); showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_largest)) },
                                    onClick = { onSortChange(SortOption.LARGEST); showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_smallest)) },
                                    onClick = { onSortChange(SortOption.SMALLEST); showSortMenu = false }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (scanState is ScanState.Success && visibleImages.isNotEmpty()) {
                val label = if (selectedCount > 0) {
                    stringResource(R.string.btn_download_selected, selectedCount)
                } else {
                    stringResource(R.string.btn_download_all, visibleImages.size)
                }
                ExtendedFloatingActionButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenDownloadSheet()
                    },
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("download_all_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            // Smart auto-applied site profile badge
            ActiveSmartProfileBadge(
                profileName = matchedProfileName,
                domain = matchedProfileDomain,
                onChangeClick = onOpenOverridesSheet,
                modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 4.dp)
            )

            // Live Download progress banner if running
            DownloadProgressBanner(
                state = downloadProgress,
                onCancel = onCancelDownload,
                modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 6.dp)
            )

            when (scanState) {
                is ScanState.Scanning -> {
                    ScanningContent(
                        scanState = scanState,
                        onPause = onPauseScan,
                        onCancel = onCancelScan,
                        bottomPadding = innerPadding.calculateBottomPadding()
                    )
                }

                is ScanState.Error -> {
                    val isSecurityVerify = scanState.message == ScanErrorCodes.SECURITY_VERIFICATION_REQUIRED
                    val isRateLimited = scanState.message == ScanErrorCodes.RATE_LIMITED
                    if (isRateLimited) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = tokens.screenPadding, vertical = 20.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            RateLimitDiagnosticBanner(
                                retryAfterSec = scanState.retryAfterSec,
                                onRetryLater = onDismissRateLimitError,
                                onUseCautiousProfile = onApplyCautiousProfile,
                                onOpenNetworkSettings = onOpenNetworkProxySettings
                            )
                        }
                    } else {
                        val errTitle = if (isSecurityVerify) {
                            stringResource(R.string.security_verify_title)
                        } else {
                            stringResource(R.string.scan_error_title)
                        }
                        val errDesc = if (isSecurityVerify) {
                            stringResource(R.string.security_verify_desc)
                        } else {
                            stringResource(R.string.scan_empty_desc)
                        }
                        ErrorOrEmptyContent(
                            title = errTitle,
                            description = errDesc,
                            onRetry = onRetryScan,
                            onOpenMiniBrowser = onOpenMiniBrowser
                        )
                    }
                }

                is ScanState.Success -> {
                    DomainProfilePromptBanner(
                        domain = pendingDomainPrompt,
                        onApplyProfile = onAcceptDomainPrompt,
                        onDismiss = onDismissDomainPrompt,
                        modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                    )

                    DiagnosticBannerHost(
                        issues = diagnostics,
                        onQuickFix = onQuickFixDiagnostic,
                        onOpenSetting = onOpenDiagnosticSetting,
                        onDismiss = onDismissDiagnostic,
                        onUseCautiousProfile = onApplyCautiousProfile,
                        onEnableHttp1SafeMode = onEnableHttp1SafeMode,
                        onRetryFailedItems = onRetryFailedItems,
                        modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                    )

                    AnimatedVisibility(
                        visible = suggestMiniBrowser,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        StyledCard(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                                .testTag("gallery_mini_browser_tip_card")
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
                                        modifier = Modifier.testTag("gallery_mini_browser_tip_dismiss")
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
                                Button(
                                    onClick = onOpenMiniBrowser,
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .height(48.dp)
                                        .testTag("gallery_mini_browser_tip_action")
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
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

                    if (scanState.isPausedCheckpoint && scanState.remainingGalleryLinks > 0) {
                        StyledCard(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                                .testTag("gallery_paused_resume_banner")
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
                                    Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_paused_resume_banner,
                                            scanState.pausedScannedCount,
                                            scanState.detectedGalleryLinks,
                                            scanState.remainingGalleryLinks
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Button(
                                    onClick = onScanRemaining,
                                    shape = RoundedCornerShape(tokens.buttonCorner),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("gallery_resume_remaining_btn")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.btn_resume_remaining, scanState.remainingGalleryLinks),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (scanState.detectedGalleryLinks >= 3 && scanState.remainingGalleryLinks == 0 && diagnostics.none { it.targetSettingKey == "deep_scan_limit" }) {
                        StyledCard(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                                .testTag("gallery_detected_banner_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.TravelExplore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.gallery_detected_banner, scanState.detectedGalleryLinks),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (scanState.skippedGalleryLinks > 0 || scanState.rateLimited) {
                        if (scanState.rateLimited) {
                            var rateLimitBannerDismissed by remember(scanState.sourceUrl, scanState.skippedGalleryLinks) {
                                mutableStateOf(false)
                            }
                            if (!rateLimitBannerDismissed) {
                                RateLimitDiagnosticBanner(
                                    foundCount = scanState.images.count { !it.isTrackingPixel },
                                    skippedCount = scanState.skippedGalleryLinks,
                                    onRetryLater = { rateLimitBannerDismissed = true },
                                    onUseCautiousProfile = onApplyCautiousProfile,
                                    onOpenNetworkSettings = onOpenNetworkProxySettings,
                                    modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                                )
                            }
                        } else if (scanState.skippedGalleryLinks > 0) {
                            StyledCard(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.screenPadding, vertical = 4.dp)
                                    .testTag("gallery_skipped_banner_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.gallery_skipped_banner,
                                            scanState.skippedGalleryLinks,
                                            scanState.images.count { !it.isTrackingPixel },
                                            scanState.skippedGalleryLinks
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Search bar
                    OutlinedTextField(
                        value = filterState.searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = tokens.screenPadding, vertical = 6.dp)
                            .testTag("gallery_search_input"),
                        placeholder = { Text(stringResource(R.string.search_images_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.inputCorner),
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filterState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.btn_clear))
                                }
                            }
                        }
                    )

                    // Format Filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = tokens.screenPadding, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = filterState.formatFilter == null,
                            onClick = { onFormatFilterChange(null) },
                            label = { Text(stringResource(R.string.filter_all)) }
                        )
                        listOf(ImageFormat.JPG, ImageFormat.PNG, ImageFormat.WEBP, ImageFormat.GIF).forEach { fmt ->
                            FilterChip(
                                selected = filterState.formatFilter == fmt,
                                onClick = {
                                    onFormatFilterChange(if (filterState.formatFilter == fmt) null else fmt)
                                },
                                label = { Text(fmt.label) }
                            )
                        }
                        if (hasTinyPixels) {
                            FilterChip(
                                selected = !filterState.hideTrackingPixels,
                                onClick = onToggleTinyPixels,
                                label = {
                                    Text(
                                        stringResource(
                                            if (filterState.hideTrackingPixels) R.string.show_tiny_pixels
                                            else R.string.hide_tiny_pixels
                                        )
                                    )
                                }
                            )
                        }
                    }

                    if (visibleImages.isEmpty()) {
                        ErrorOrEmptyContent(
                            title = stringResource(R.string.scan_empty_title),
                            description = stringResource(R.string.scan_empty_desc),
                            onRetry = onRetryScan,
                            onOpenMiniBrowser = onOpenMiniBrowser
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 152.dp),
                            contentPadding = PaddingValues(
                                start = tokens.screenPadding,
                                end = tokens.screenPadding,
                                top = 8.dp,
                                bottom = innerPadding.calculateBottomPadding() + 96.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
                            verticalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("gallery_grid")
                        ) {
                            itemsIndexed(
                                items = visibleImages,
                                key = { idx, item -> "${item.id}_${item.cropRect?.cacheKey ?: "full"}_$idx" }
                            ) { idx, image ->
                                val itemRetryState = manualRetryStates[image.id]
                                GalleryImageCard(
                                    image = image,
                                    anySelected = selectedCount > 0,
                                    reloadEpoch = imageReloadEpoch,
                                    retryState = itemRetryState,
                                    modifier = Modifier.animateItem(),
                                    onTap = {
                                        if (selectedCount > 0) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleSelection(image.id)
                                        } else {
                                            onImageTap(idx)
                                        }
                                    },
                                    onLongPress = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleSelection(image.id)
                                    },
                                    onToggleCheck = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleSelection(image.id)
                                    },
                                    onSplit = { onSplitImage(image) },
                                    onLoadError = { errLabel -> onImageLoadError(image.id, errLabel) },
                                    onManualRetry = {
                                        val prev = manualRetryStates[image.id]
                                        if (prev?.isRetrying == true) return@GalleryImageCard
                                        val nextNonce = (prev?.nonce ?: 0) + 1
                                        manualRetryStates[image.id] = ManualRetryCardState(
                                            nonce = nextNonce,
                                            isRetrying = true,
                                            memoryCacheKey = null,
                                            usedUrl = null,
                                            usedFallbackPreview = false,
                                            failureReason = null
                                        )
                                        retryScope.launch {
                                            when (val result = ImageRetryPipeline.retryImage(context, image, nextNonce)) {
                                                is ImageRetryResult.Success -> {
                                                    manualRetryStates[image.id] = ManualRetryCardState(
                                                        nonce = nextNonce,
                                                        isRetrying = false,
                                                        memoryCacheKey = result.cacheKey,
                                                        usedUrl = result.usedUrl,
                                                        usedFallbackPreview = result.usedFallbackPreview,
                                                        failureReason = null
                                                    )
                                                }
                                                is ImageRetryResult.Failure -> {
                                                    manualRetryStates[image.id] = ManualRetryCardState(
                                                        nonce = nextNonce,
                                                        isRetrying = false,
                                                        memoryCacheKey = null,
                                                        usedUrl = null,
                                                        usedFallbackPreview = false,
                                                        failureReason = result.shortReason
                                                    )
                                                    onImageLoadError(image.id, result.shortReason)
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                ScanState.Idle -> {
                    ErrorOrEmptyContent(
                        title = stringResource(R.string.scan_empty_title),
                        description = stringResource(R.string.scan_empty_desc),
                        onRetry = onBack,
                        onOpenMiniBrowser = onOpenMiniBrowser
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanningContent(
    scanState: ScanState.Scanning,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val tokens = LocalStyleTokens.current
    Column(modifier = Modifier.fillMaxSize()) {
        StyledCard(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.screenPadding, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                val statusText = when (scanState.phase) {
                    ScanPhase.CONNECTING -> stringResource(R.string.scan_connecting)
                    ScanPhase.PARSING -> stringResource(R.string.scan_parsing)
                    ScanPhase.RESOLVING_ORIGINALS -> stringResource(R.string.scan_resolving)
                    ScanPhase.DEEP_SCANNING -> when {
                        scanState.indexPageTotal > 1 && scanState.currentPage == 0 -> stringResource(
                            R.string.scan_index_page_progress,
                            scanState.indexPageCurrent,
                            scanState.indexPageTotal,
                            scanState.totalPages
                        )
                        scanState.indexPageTotal > 1 -> stringResource(
                            R.string.scan_deep_page_item_progress,
                            scanState.indexPageCurrent,
                            scanState.indexPageTotal,
                            scanState.currentPage,
                            scanState.totalPages
                        )
                        else -> stringResource(
                            R.string.scan_deep_progress,
                            scanState.currentPage,
                            scanState.totalPages
                        )
                    }
                    ScanPhase.JS_FALLBACK -> stringResource(R.string.scan_js_fallback)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (scanState.phase == ScanPhase.DEEP_SCANNING) {
                        TextButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("scan_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.scan_pause))
                        }
                    }
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("scan_cancel_button")
                    ) {
                        Text(stringResource(R.string.scan_cancel))
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (scanState.phase == ScanPhase.DEEP_SCANNING && scanState.totalPages > 0) {
                    LinearProgressIndicator(
                        progress = { scanState.currentPage.toFloat() / scanState.totalPages.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
                if (scanState.streamedImages.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.scan_streamed_count, scanState.streamedImages.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Progressive live grid while Deep Scan resolves items; shimmer cards before first image arrives
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 8.dp,
                bottom = bottomPadding + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
            modifier = Modifier.fillMaxSize()
        ) {
            if (scanState.streamedImages.isEmpty()) {
                items(8) {
                    ShimmerImageCard()
                }
            } else {
                itemsIndexed(
                    items = scanState.streamedImages,
                    key = { idx, item -> "${item.id}_$idx" }
                ) { _, image ->
                    GalleryImageCard(
                        image = image,
                        anySelected = false,
                        onTap = {},
                        onLongPress = {},
                        onToggleCheck = {},
                        onSplit = {}
                    )
                }
            }
        }
    }
}

private data class ManualRetryCardState(
    val nonce: Int = 0,
    val isRetrying: Boolean = false,
    val memoryCacheKey: String? = null,
    val usedUrl: String? = null,
    val usedFallbackPreview: Boolean = false,
    val failureReason: String? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryImageCard(
    image: ExtractedImage,
    anySelected: Boolean,
    reloadEpoch: Int = 0,
    retryState: ManualRetryCardState? = null,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onToggleCheck: () -> Unit,
    onSplit: () -> Unit,
    onLoadError: (String) -> Unit = {},
    onManualRetry: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.imageCardCorner)
    val interactionSource = remember { MutableInteractionSource() }
    val border = when {
        image.isSelected -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
        tokens.showHairlineBorder -> BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
    var detectedStrip by remember(image.id) {
        mutableStateOf(
            if (image.width != null && image.height != null && image.height > 0) {
                val r = image.width.toFloat() / image.height.toFloat()
                !image.isSpriteTile && (r >= 2.6f || r <= 0.36f)
            } else false
        )
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = border,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .bouncyPressScale(interactionSource)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onTap,
                onLongClick = onLongPress
            )
            .testTag("gallery_image_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val retryNonce = retryState?.nonce ?: 0
            val isManualRetrying = retryState?.isRetrying == true
            val cachedKey = retryState?.memoryCacheKey
            val cachedUrl = retryState?.usedUrl
            val usedFallbackPreview = retryState?.usedFallbackPreview == true && cachedKey != null

            var isLoading by remember(image.id, reloadEpoch, retryNonce, cachedKey) {
                mutableStateOf(!isManualRetrying && cachedKey == null)
            }
            var isError by remember(image.id, reloadEpoch, retryNonce, cachedKey) {
                mutableStateOf(retryState?.failureReason != null && cachedKey == null && !isManualRetrying)
            }
            var errorDetail by remember(image.id, reloadEpoch, retryNonce, cachedKey) {
                mutableStateOf(retryState?.failureReason)
            }

            if (!isManualRetrying) {
                val request = remember(
                    image.previewUrl,
                    image.cropRect,
                    image.referer,
                    retryNonce,
                    reloadEpoch,
                    cachedKey,
                    cachedUrl
                ) {
                    if (cachedKey != null && cachedUrl != null) {
                        ImageRequest.Builder(context)
                            .data(cachedUrl)
                            .memoryCacheKey(cachedKey)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .networkCachePolicy(CachePolicy.DISABLED)
                            .crossfade(true)
                            .build()
                    } else {
                        SpriteCropHelper.buildImageRequest(
                            context = context,
                            imageUrl = image.previewUrl,
                            cropRect = image.cropRect,
                            referer = image.referer,
                            isThumbnail = true,
                            retryNonce = retryNonce + (reloadEpoch * 100),
                            bypassCache = retryNonce > 0 || reloadEpoch > 0,
                            includeReferer = true
                        )
                    }
                }
                AsyncImage(
                    model = request,
                    contentDescription = image.altText.ifBlank { stringResource(R.string.content_desc_image_card) },
                    contentScale = ContentScale.Crop,
                    onLoading = {
                        if (cachedKey == null && retryState?.failureReason == null) {
                            isLoading = true
                            isError = false
                            errorDetail = null
                        }
                    },
                    onError = { state ->
                        isLoading = false
                        isError = true
                        val formatted = retryState?.failureReason
                            ?: SpriteCropHelper.formatImageLoadError(state.result.throwable)
                        errorDetail = formatted
                        onLoadError(formatted)
                    },
                    onSuccess = { state ->
                        isLoading = false
                        isError = false
                        errorDetail = null
                        if (!image.isSpriteTile) {
                            val dw = state.result.drawable.intrinsicWidth
                            val dh = state.result.drawable.intrinsicHeight
                            if (dw > 0 && dh > 0) {
                                val r = dw.toFloat() / dh.toFloat()
                                if (r >= 2.6f || r <= 0.36f) detectedStrip = true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isManualRetrying || (isLoading && !isError && retryState?.failureReason == null)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isManualRetrying) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.image_retrying_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }

            val showErrorOverlay = !isManualRetrying && cachedKey == null &&
                (isError || retryState?.failureReason != null)
            if (showErrorOverlay) {
                val displayReason = retryState?.failureReason ?: errorDetail
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onManualRetry() }
                        .padding(10.dp)
                        .testTag("gallery_image_retry_overlay"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = stringResource(R.string.image_load_failed),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.image_tap_retry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    displayReason?.takeIf { it.isNotBlank() }?.let { detail ->
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Format badge & HD/Original/Tile badges
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MiniBadge(
                    text = image.format.label,
                    containerColor = Color.Black.copy(alpha = 0.68f),
                    contentColor = Color.White
                )
                if (image.isDeepScanned) {
                    MiniBadge(
                        text = stringResource(R.string.deep_pair_badge),
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else if (image.isResolvedOriginal) {
                    MiniBadge(
                        text = stringResource(R.string.resolved_badge),
                        containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                } else if (image.isSpriteTile) {
                    MiniBadge(
                        text = stringResource(R.string.sprite_tile_badge),
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                }
            }

            // Quick split action on detected stitched strips (48dp touch target)
            if (detectedStrip && !image.isSpriteTile) {
                IconButton(
                    onClick = onSplit,
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = stringResource(R.string.btn_split_strip),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Dimensions badge & optional fallback preview badge
            if (image.dimensionText != null || usedFallbackPreview) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    image.dimensionText?.let { dim ->
                        MiniBadge(
                            text = dim,
                            containerColor = Color.Black.copy(alpha = 0.62f),
                            contentColor = Color.White
                        )
                    }
                    if (usedFallbackPreview) {
                        MiniBadge(
                            text = stringResource(R.string.image_fallback_preview_badge),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.testTag("gallery_fallback_preview_badge")
                        )
                    }
                }
            }

            // Selection checkbox (48dp touch target)
            IconButton(
                onClick = onToggleCheck,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (image.isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (image.isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (image.isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorOrEmptyContent(
    title: String,
    description: String,
    onRetry: () -> Unit,
    onOpenMiniBrowser: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(tokens.buttonCorner)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.scan_retry))
            }
            OutlinedButton(
                onClick = onOpenMiniBrowser,
                shape = RoundedCornerShape(tokens.buttonCorner)
            ) {
                Text(stringResource(R.string.btn_open_mini_browser))
            }
        }
    }
}
