package io.github.amirgamet1144.imagegrab.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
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
import io.github.amirgamet1144.imagegrab.ui.components.LiquidGlassSurface
import io.github.amirgamet1144.imagegrab.ui.components.MiniBadge
import io.github.amirgamet1144.imagegrab.ui.components.RateLimitDiagnosticBanner
import io.github.amirgamet1144.imagegrab.ui.components.ShimmerImageCard
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.bouncyPressScale
import io.github.amirgamet1144.imagegrab.ui.components.liquidGlassBackdrop
import io.github.amirgamet1144.imagegrab.ui.components.rememberLiquidGlassParams
import io.github.amirgamet1144.imagegrab.ui.components.rememberLiquidGlassState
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
    onDismissMiniBrowserTip: () -> Unit = {},
    isPrivateMode: Boolean = false,
    onToggleTransparentFilter: () -> Unit = {},
    onToggleAnimatedFilter: () -> Unit = {},
    onToggleSmartDeduplicate: () -> Unit = {},
    isComputingDHashes: Boolean = false,
    hiddenDuplicateCount: Int = 0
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
    var hideSmallIcons by remember { mutableStateOf(false) }

    val selectedCount by remember(scanState) {
        derivedStateOf {
            (scanState as? ScanState.Success)?.images?.count { it.isSelected } ?: 0
        }
    }
    val hasTinyPixels by remember(scanState) {
        derivedStateOf {
            (scanState as? ScanState.Success)?.images?.any { it.isTrackingPixel } == true
        }
    }
    val hasSmallIcons by remember(visibleImages) {
        derivedStateOf {
            visibleImages.any { isSmallIconImage(it) }
        }
    }
    val visibleIndexByKey = remember(visibleImages) {
        buildMap(visibleImages.size) {
            visibleImages.forEachIndexed { idx, img ->
                val key = galleryImageStableKey(img)
                if (!containsKey(key)) put(key, idx)
            }
        }
    }
    val displayedImages by remember(visibleImages, hideSmallIcons) {
        derivedStateOf {
            val base = if (hideSmallIcons) {
                visibleImages.filterNot { isSmallIconImage(it) }
            } else {
                visibleImages
            }
            base.distinctBy { galleryImageStableKey(it) }
        }
    }

    Scaffold(
        floatingActionButtonPosition = FabPosition.Center,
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.scan_complete_summary, displayedImages.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isPrivateMode) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.gallery_private_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                }
                            }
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
            if (scanState is ScanState.Success && displayedImages.isNotEmpty()) {
                val targetCount = if (selectedCount > 0) selectedCount else displayedImages.size
                val label = stringResource(R.string.btn_download_capsule, targetCount)
                val capsuleShape = if (tokens.isGlass) {
                    RoundedCornerShape(999.dp)
                } else {
                    RoundedCornerShape(tokens.buttonCorner)
                }
                val capsuleInteraction = remember { MutableInteractionSource() }
                val capsuleColor = if (tokens.isGlass) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                } else {
                    MaterialTheme.colorScheme.primary
                }
                val capsuleBorder = if (tokens.isGlass) {
                    BorderStroke(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = if (tokens.isDark) 0.28f else 0.42f)
                    )
                } else {
                    null
                }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenDownloadSheet()
                    },
                    interactionSource = capsuleInteraction,
                    shape = capsuleShape,
                    color = capsuleColor,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    border = capsuleBorder,
                    shadowElevation = if (tokens.isUltraMinimal) 0.dp else 10.dp,
                    tonalElevation = if (tokens.isGlass) 6.dp else 0.dp,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(52.dp)
                        .bouncyPressScale(capsuleInteraction)
                        .testTag("download_all_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                }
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
                        bottomPadding = innerPadding.calculateBottomPadding(),
                        isPrivateMode = isPrivateMode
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
                            selected = filterState.formatFilter == null && !filterState.transparentOnly && !filterState.animatedOnly,
                            onClick = {
                                onFormatFilterChange(null)
                                if (filterState.transparentOnly) onToggleTransparentFilter()
                                if (filterState.animatedOnly) onToggleAnimatedFilter()
                            },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            label = { Text(stringResource(R.string.filter_all)) }
                        )
                        listOf(ImageFormat.JPG, ImageFormat.PNG, ImageFormat.WEBP, ImageFormat.GIF).forEach { fmt ->
                            FilterChip(
                                selected = filterState.formatFilter == fmt,
                                onClick = {
                                    onFormatFilterChange(if (filterState.formatFilter == fmt) null else fmt)
                                },
                                shape = RoundedCornerShape(tokens.buttonCorner),
                                label = { Text(fmt.label) }
                            )
                        }
                        FilterChip(
                            selected = filterState.transparentOnly,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTransparentFilter()
                            },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Opacity,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.filter_transparent_alpha), maxLines = 1) },
                            modifier = Modifier.testTag("gallery_filter_alpha_chip")
                        )
                        FilterChip(
                            selected = filterState.animatedOnly,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleAnimatedFilter()
                            },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Animation,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.filter_animated), maxLines = 1) },
                            modifier = Modifier.testTag("gallery_filter_animated_chip")
                        )
                        FilterChip(
                            selected = filterState.smartDeduplicate,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSmartDeduplicate()
                            },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            leadingIcon = {
                                if (isComputingDHashes) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = if (filterState.smartDeduplicate && hiddenDuplicateCount > 0) {
                                        stringResource(R.string.filter_dedup_active_count, hiddenDuplicateCount)
                                    } else {
                                        stringResource(R.string.filter_dedup_smart)
                                    },
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("gallery_smart_dedup_chip")
                        )
                        if (hasSmallIcons || hideSmallIcons) {
                            FilterChip(
                                selected = hideSmallIcons,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    hideSmallIcons = !hideSmallIcons
                                },
                                shape = RoundedCornerShape(tokens.buttonCorner),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (hideSmallIcons) R.string.show_small_icons
                                            else R.string.hide_small_icons
                                        ),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("gallery_hide_icons_chip")
                            )
                        }
                        if (hasTinyPixels) {
                            FilterChip(
                                selected = !filterState.hideTrackingPixels,
                                onClick = onToggleTinyPixels,
                                shape = RoundedCornerShape(tokens.buttonCorner),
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

                    if (displayedImages.isEmpty()) {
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
                            items(
                                items = displayedImages,
                                key = { item -> galleryImageStableKey(item) },
                                contentType = { "image_card" }
                            ) { image ->
                                val itemKey = galleryImageStableKey(image)
                                val trueIndex = visibleIndexByKey[itemKey] ?: 0
                                val itemRetryState = manualRetryStates[image.id]
                                GalleryImageCard(
                                    image = image,
                                    anySelected = selectedCount > 0,
                                    reloadEpoch = imageReloadEpoch,
                                    retryState = itemRetryState,
                                    isPrivateMode = isPrivateMode,
                                    modifier = Modifier.animateItem(),
                                    onTap = {
                                        if (selectedCount > 0) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleSelection(image.id)
                                        } else {
                                            onImageTap(trueIndex)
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

private fun galleryImageStableKey(image: ExtractedImage): String =
    "${image.id}_${image.cropRect?.cacheKey ?: "full"}"

private fun isSmallIconImage(image: ExtractedImage): Boolean {
    val w = image.width ?: return false
    val h = image.height ?: return false
    return w > 0 && h > 0 && maxOf(w, h) < 120
}

@Composable
private fun ScanningContent(
    scanState: ScanState.Scanning,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
    isPrivateMode: Boolean = false
) {
    val tokens = LocalStyleTokens.current
    val capsuleShape = when {
        tokens.isGlass -> RoundedCornerShape(28.dp)
        tokens.isUltraMinimal -> RoundedCornerShape(tokens.cardCorner)
        else -> RoundedCornerShape(20.dp)
    }
    val capsuleBg = when {
        tokens.isGlass -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (tokens.isDark) 0.78f else 0.86f
        )
        tokens.isUltraMinimal -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val capsuleBorder = when {
        tokens.isGlass -> BorderStroke(
            width = tokens.borderWidth,
            color = if (tokens.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.72f)
        )
        tokens.showHairlineBorder -> BorderStroke(
            width = tokens.borderWidth,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
        )
        else -> null
    }
    val streamedUnique by remember(scanState.streamedImages) {
        derivedStateOf { scanState.streamedImages.distinctBy { galleryImageStableKey(it) } }
    }
    val rawProgress = if (scanState.phase == ScanPhase.DEEP_SCANNING && scanState.totalPages > 0) {
        (scanState.currentPage.toFloat() / scanState.totalPages.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress ?: 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "scan_capsule_progress"
    )
    val primaryLabel = when (scanState.phase) {
        ScanPhase.DEEP_SCANNING -> if (scanState.totalPages > 0) {
            stringResource(R.string.scan_compact_progress, scanState.currentPage, scanState.totalPages)
        } else {
            stringResource(R.string.scan_resolving)
        }
        ScanPhase.CONNECTING -> stringResource(R.string.scan_connecting)
        ScanPhase.PARSING -> stringResource(R.string.scan_parsing)
        ScanPhase.RESOLVING_ORIGINALS -> stringResource(R.string.scan_resolving)
        ScanPhase.JS_FALLBACK -> stringResource(R.string.scan_js_fallback)
    }

    val pulseTransition = rememberInfiniteTransition(label = "scan_dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_dot_alpha"
    )

    val scanGlassState = rememberLiquidGlassState()
    val scanCapsuleRadius = when {
        tokens.isGlass -> 28.dp
        tokens.isUltraMinimal -> tokens.cardCorner
        else -> 20.dp
    }
    val scanGlassParams = rememberLiquidGlassParams(
        baseTintLight = MaterialTheme.colorScheme.surfaceContainerHigh,
        baseTintDark = MaterialTheme.colorScheme.surfaceContainerHigh,
        cornerRadiusDp = scanCapsuleRadius,
        extraBorderColor = when {
            tokens.isGlass && tokens.isDark -> Color.White.copy(alpha = 0.18f)
            tokens.isGlass -> Color.White.copy(alpha = 0.72f)
            tokens.showHairlineBorder -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
            else -> Color.Transparent
        },
        borderWidth = tokens.borderWidth
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Progressive live grid scrolls directly underneath the frosted progress capsule
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 74.dp,
                bottom = bottomPadding + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(tokens.gridSpacing),
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop(scanGlassState, enabled = tokens.isGlass)
        ) {
            if (streamedUnique.isEmpty()) {
                items(8, key = { "shimmer_$it" }, contentType = { "shimmer" }) {
                    ShimmerImageCard()
                }
            } else {
                items(
                    items = streamedUnique,
                    key = { item -> galleryImageStableKey(item) },
                    contentType = { "image_card" }
                ) { image ->
                    GalleryImageCard(
                        image = image,
                        anySelected = false,
                        isPrivateMode = isPrivateMode,
                        onTap = {},
                        onLongPress = {},
                        onToggleCheck = {},
                        onSplit = {}
                    )
                }
            }
        }

        // Compact frosted Liquid Glass progress capsule floating above the scrolling grid
        LiquidGlassSurface(
            shape = capsuleShape,
            glassState = scanGlassState,
            params = scanGlassParams,
            enableBlur = tokens.isGlass,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = tokens.screenPadding, vertical = 8.dp)
                .testTag("scan_progress_capsule")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer { alpha = dotAlpha }
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(10.dp))
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (streamedUnique.isNotEmpty()) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Text(
                                text = stringResource(R.string.scan_compact_found, streamedUnique.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    if (scanState.phase == ScanPhase.DEEP_SCANNING) {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("scan_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.scan_pause),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("scan_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.scan_cancel),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                val progressModifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 7.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                if (rawProgress != null) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = progressModifier
                    )
                } else {
                    LinearProgressIndicator(
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = progressModifier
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
    isPrivateMode: Boolean = false,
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
        tokens.isGlass && tokens.isDark -> BorderStroke(
            tokens.borderWidth,
            Color.White.copy(alpha = if (tokens.oledTrueBlack) 0.16f else 0.12f)
        )
        tokens.isGlass -> BorderStroke(
            tokens.borderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
        )
        tokens.isUltraMinimal -> null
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
                    cachedUrl,
                    isPrivateMode
                ) {
                    if (cachedKey != null && cachedUrl != null) {
                        ImageRequest.Builder(context)
                            .data(cachedUrl)
                            .memoryCacheKey(cachedKey)
                            .size(SpriteCropHelper.THUMBNAIL_MAX_PX, SpriteCropHelper.THUMBNAIL_MAX_PX)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .networkCachePolicy(CachePolicy.DISABLED)
                            .crossfade(140)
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

            if (isManualRetrying) {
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
            } else if (isLoading && !isError && retryState?.failureReason == null) {
                ShimmerImageCard(matchParent = true)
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
                    .padding(
                        start = 8.dp,
                        bottom = 8.dp,
                        end = if (detectedStrip && !image.isSpriteTile) 52.dp else 8.dp
                    ),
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

            // Dimensions badge & optional fallback preview badge (hidden in Ultra-Minimalist for distraction-free grid)
            val showTopBadges = (!tokens.isUltraMinimal && image.dimensionText != null) || usedFallbackPreview
            if (showTopBadges) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!tokens.isUltraMinimal) {
                        image.dimensionText?.let { dim ->
                            MiniBadge(
                                text = dim,
                                containerColor = Color.Black.copy(alpha = 0.62f),
                                contentColor = Color.White
                            )
                        }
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

            // Selection checkbox (48dp touch target; crisp scrim + white hairline ring when unselected)
            if (!tokens.isUltraMinimal || anySelected || image.isSelected) {
                val checkScale by animateFloatAsState(
                    targetValue = if (image.isSelected) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "gallery_check_scale"
                )
                IconButton(
                    onClick = onToggleCheck,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (image.isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Black.copy(alpha = 0.42f)
                        },
                        border = if (image.isSelected) {
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.65f))
                        } else {
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.72f))
                        },
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer {
                                scaleX = checkScale
                                scaleY = checkScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (image.isSelected) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.RadioButtonUnchecked
                                },
                                contentDescription = stringResource(R.string.content_desc_toggle_selection),
                                tint = if (image.isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    Color.White.copy(alpha = 0.92f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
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
