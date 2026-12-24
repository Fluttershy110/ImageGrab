package io.github.amirgamet1144.imagegrab

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssue
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssueType
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticSettingKeys
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.ScanState
import io.github.amirgamet1144.imagegrab.ui.MainGrabViewModel
import io.github.amirgamet1144.imagegrab.ui.components.DownloadConfigSheet
import io.github.amirgamet1144.imagegrab.ui.components.DownloadSummaryDialog
import io.github.amirgamet1144.imagegrab.ui.components.GalleryOverridesSheet
import androidx.compose.foundation.layout.Column
import io.github.amirgamet1144.imagegrab.ui.components.MiniBrowserSheet
import io.github.amirgamet1144.imagegrab.ui.components.MiniLiveStatusBar
import io.github.amirgamet1144.imagegrab.ui.components.StripSplitterSheet
import io.github.amirgamet1144.imagegrab.ui.screens.FullscreenViewerScreen
import io.github.amirgamet1144.imagegrab.ui.screens.GalleryScreen
import io.github.amirgamet1144.imagegrab.ui.screens.HomeScreen
import io.github.amirgamet1144.imagegrab.ui.screens.HistoryScreen
import io.github.amirgamet1144.imagegrab.ui.screens.QueueScreen
import io.github.amirgamet1144.imagegrab.ui.screens.SettingsScreen
import io.github.amirgamet1144.imagegrab.ui.theme.ImageGrabTheme
import io.github.amirgamet1144.imagegrab.util.ProvideAppLocale

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val GALLERY = "gallery"
    const val VIEWER = "viewer"
    const val QUEUE = "queue"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private var pendingSharedUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingSharedUrl = intent?.getStringExtra(EXTRA_SHARED_URL)

        setContent {
            val viewModel: MainGrabViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            ProvideAppLocale(language = prefs.language) {
                ImageGrabTheme(
                    visualStyle = prefs.visualStyle,
                    themeMode = prefs.themeMode,
                    dynamicColor = prefs.dynamicColor,
                    colorPalette = prefs.colorPalette,
                    language = prefs.language
                ) {
                    ImageGrabRoot(
                        viewModel = viewModel,
                        sharedUrl = pendingSharedUrl,
                        onSharedUrlConsumed = { pendingSharedUrl = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_SHARED_URL)?.let {
            pendingSharedUrl = it
        }
    }

    companion object {
        const val EXTRA_SHARED_URL = "extra_shared_url"
    }
}

@Composable
private fun ImageGrabRoot(
    viewModel: MainGrabViewModel,
    sharedUrl: String?,
    onSharedUrlConsumed: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val htmlInput by viewModel.htmlInput.collectAsStateWithLifecycle()
    val htmlBaseUrl by viewModel.htmlBaseUrl.collectAsStateWithLifecycle()
    val inputMode by viewModel.inputMode.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val visibleImages by viewModel.visibleImages.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val clipboardCandidate by viewModel.clipboardCandidate.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val bookmarkedItems by viewModel.bookmarkedItems.collectAsStateWithLifecycle()
    val isBookmarked by viewModel.isCurrentBookmarked.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val activeOverrides by viewModel.activeOverrides.collectAsStateWithLifecycle()
    val pendingDomainPrompt by viewModel.pendingDomainPrompt.collectAsStateWithLifecycle()
    val activeDiagnostics by viewModel.activeDiagnostics.collectAsStateWithLifecycle()
    val imageReloadEpoch by viewModel.imageReloadEpoch.collectAsStateWithLifecycle()
    val batchQueueState by viewModel.batchQueueState.collectAsStateWithLifecycle()
    val activeMatchedProfile by viewModel.activeMatchedProfile.collectAsStateWithLifecycle()
    val protectedDomains by viewModel.protectedDomains.collectAsStateWithLifecycle()
    val verifiedSessionDomains by viewModel.verifiedSessionDomains.collectAsStateWithLifecycle()
    val dismissedMiniBrowserTipDomains by viewModel.dismissedMiniBrowserTipDomains.collectAsStateWithLifecycle()

    val suggestMiniBrowserHome = viewModel.shouldSuggestMiniBrowser(
        rawUrl = urlInput,
        protectedSet = protectedDomains,
        verifiedSet = verifiedSessionDomains,
        dismissedSet = dismissedMiniBrowserTipDomains
    )
    val galleryTargetUrl = (scanState as? ScanState.Success)?.sourceUrl
        ?: (scanState as? ScanState.Error)?.targetUrl
        ?: (scanState as? ScanState.Scanning)?.activeUrl
        ?: urlInput
    val suggestMiniBrowserGallery = viewModel.shouldSuggestMiniBrowser(
        rawUrl = galleryTargetUrl,
        protectedSet = protectedDomains,
        verifiedSet = verifiedSessionDomains,
        dismissedSet = dismissedMiniBrowserTipDomains
    )

    var showMiniBrowser by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showOverridesSheet by remember { mutableStateOf(false) }
    var pendingHighlightSettingKey by remember { mutableStateOf<String?>(null) }
    var splitTargetImage by remember { mutableStateOf<ExtractedImage?>(null) }
    var viewerStartIndex by remember { mutableIntStateOf(0) }
    var pendingDownloadConfig by remember { mutableStateOf<DownloadConfig?>(null) }

    fun handleQuickFixDiagnostic(issue: DiagnosticIssue) {
        when (issue.type) {
            DiagnosticIssueType.DEEP_SCAN_LIMIT_HIT -> viewModel.scanRemainingGalleryLinks()
            DiagnosticIssueType.MAX_GALLERY_PAGES_HIT -> viewModel.scanMoreGalleryPages()
            DiagnosticIssueType.HIGH_ERROR_RATE -> viewModel.applySafeModeAndRetry(context)
            DiagnosticIssueType.JS_FALLBACK_OFF -> viewModel.runJsScanForCurrentGallery()
            DiagnosticIssueType.REFERER_BLOCKED -> viewModel.retryWithoutReferer(context)
            DiagnosticIssueType.SLOW_THROTTLED_BATCH -> viewModel.speedUpCurrentGallery()
        }
    }

    fun jumpToSetting(settingKey: String) {
        pendingHighlightSettingKey = settingKey
        navController.navigate(Routes.SETTINGS) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed with download regardless of notification grant status
        pendingDownloadConfig?.let { cfg ->
            viewModel.startBatchDownload(context, cfg)
            pendingDownloadConfig = null
        }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingDownloadConfig?.let { cfg ->
                viewModel.startBatchDownload(context, cfg)
                pendingDownloadConfig = null
            }
        } else {
            pendingDownloadConfig = null
        }
    }

    fun dispatchBatchDownload(config: DownloadConfig) {
        showDownloadSheet = false
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            config.customBaseFolderUri == null &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadConfig = config
            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadConfig = config
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        viewModel.startBatchDownload(context, config)
    }

    // Consume expanded URL from Quick Grab overlay
    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            onSharedUrlConsumed()
            viewModel.updateUrlInput(sharedUrl)
            viewModel.startUrlExtraction(sharedUrl)
            navController.navigate(Routes.GALLERY) { launchSingleTop = true }
        }
    }

    // Clipboard auto-detect on launch & resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                viewModel.onClipboardTextChecked(clipText)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.HOME
    val showTopLevelNav = currentRoute in setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)

    val destinations = remember {
        listOf(
            NavDestination(Routes.HOME, R.string.nav_home, Icons.Rounded.ImageSearch, Icons.Outlined.ImageSearch),
            NavDestination(Routes.HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
            NavDestination(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        io.github.amirgamet1144.imagegrab.ui.components.RateLimitDialog()

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    Column {
                        io.github.amirgamet1144.imagegrab.ui.components.RateLimitBanner()
                        MiniLiveStatusBar(
                            scanState = scanState,
                            downloadProgress = downloadProgress,
                            queueState = batchQueueState,
                            onOpenGallery = {
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onOpenQueue = {
                                navController.navigate(Routes.QUEUE) { launchSingleTop = true }
                            },
                            onToggleQueuePause = viewModel::toggleBatchQueuePause,
                            onPauseScan = { viewModel.pauseScan() }
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 0.dp
                        ) {
                            val isScanning = scanState is ScanState.Scanning
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        NavIconWithScanDot(
                                            icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                            showPulseDot = isScanning && dest.route == Routes.HOME
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                    ) {
                        val isScanning = scanState is ScanState.Scanning
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    NavIconWithScanDot(
                                        icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                        showPulseDot = isScanning && dest.route == Routes.HOME
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.weight(1f),
                    enterTransition = {
                        val topLevel = setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)
                        if (initialState.destination.route in topLevel && targetState.destination.route in topLevel) {
                            fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 18 }
                        } else {
                            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(220)) + fadeIn(tween(180))
                        }
                    },
                    exitTransition = {
                        val topLevel = setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)
                        if (initialState.destination.route in topLevel && targetState.destination.route in topLevel) {
                            fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 24 }
                        } else {
                            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(200)) + fadeOut(tween(160))
                        }
                    },
                    popEnterTransition = {
                        val topLevel = setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)
                        if (initialState.destination.route in topLevel && targetState.destination.route in topLevel) {
                            fadeIn(tween(220)) + slideInHorizontally(tween(220)) { -it / 18 }
                        } else {
                            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220)) + fadeIn(tween(180))
                        }
                    },
                    popExitTransition = {
                        val topLevel = setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)
                        if (initialState.destination.route in topLevel && targetState.destination.route in topLevel) {
                            fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { it / 24 }
                        } else {
                            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(200)) + fadeOut(tween(160))
                        }
                    }
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            urlInput = urlInput,
                            htmlInput = htmlInput,
                            htmlBaseUrl = htmlBaseUrl,
                            inputMode = inputMode,
                            preferences = prefs,
                            scanState = scanState,
                            clipboardCandidate = clipboardCandidate,
                            recentHistory = historyItems,
                            onUrlChange = viewModel::updateUrlInput,
                            onHtmlChange = viewModel::updateHtmlInput,
                            onHtmlBaseUrlChange = viewModel::updateHtmlBaseUrl,
                            onInputModeChange = viewModel::setInputMode,
                            onExtractClick = {
                                if (viewModel.isActivelyScanningUrl(urlInput)) {
                                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                                } else {
                                    viewModel.startUrlExtraction(forceRefresh = true)
                                    if (urlInput.isNotBlank()) {
                                        navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                                    }
                                }
                            },
                            onParseHtmlClick = {
                                viewModel.parsePastedHtml()
                                if (htmlInput.isNotBlank()) {
                                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                                }
                            },
                            onOpenMiniBrowser = { showMiniBrowser = true },
                            onToggleDeepScan = viewModel::setDeepScanEnabled,
                            onToggleResolveOriginals = viewModel::setResolveOriginals,
                            onToggleAutoJs = viewModel::setAutoJsFallback,
                            onAcceptClipboard = {
                                viewModel.acceptClipboardCandidate()
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onDismissClipboard = viewModel::dismissClipboardCandidate,
                            onHistoryItemClick = { entry ->
                                viewModel.updateUrlInput(entry.url)
                                viewModel.startUrlExtraction(entry.url, forceRefresh = false)
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onSeeAllHistory = {
                                navController.navigate(Routes.HISTORY) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                            onResumeActiveScan = {
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onPauseActiveScan = {
                                viewModel.pauseScan()
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            suggestMiniBrowser = suggestMiniBrowserHome,
                            onDismissMiniBrowserTip = { viewModel.dismissMiniBrowserTip(urlInput) },
                            onOpenQueue = {
                                navController.navigate(Routes.QUEUE) { launchSingleTop = true }
                            },
                            queueCount = batchQueueState.pendingCount + if (batchQueueState.isRunning) 1 else 0,
                            matchedProfileDomain = activeMatchedProfile?.first,
                            matchedProfileName = activeMatchedProfile?.second,
                            onOpenProfilesSettings = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onDismissRateLimit = viewModel::dismissRateLimitError,
                            onApplyCautiousProfile = {
                                val savedDomain = viewModel.applyCautiousProfileForCurrentDomain()
                                val msg = if (!savedDomain.isNullOrBlank()) {
                                    context.getString(R.string.rate_limit_cautious_saved_toast, savedDomain)
                                } else {
                                    context.getString(R.string.rate_limit_cautious_saved_generic_toast)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onOpenNetworkProxySettings = {
                                jumpToSetting(DiagnosticSettingKeys.NET_PROXY)
                            },
                            contentPadding = innerPadding
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            recentItems = historyItems,
                            bookmarkedItems = bookmarkedItems,
                            onRescan = { entry ->
                                viewModel.updateUrlInput(entry.url)
                                viewModel.startUrlExtraction(entry.url, forceRefresh = false)
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onToggleBookmark = viewModel::toggleHistoryBookmark,
                            onDelete = viewModel::deleteHistoryEntry,
                            onClearAll = viewModel::clearHistory,
                            contentPadding = innerPadding
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            preferences = prefs,
                            viewModel = viewModel,
                            contentPadding = innerPadding,
                            highlightSettingKey = pendingHighlightSettingKey,
                            onHighlightConsumed = { pendingHighlightSettingKey = null }
                        )
                    }

                    composable(Routes.GALLERY) {
                        GalleryScreen(
                            scanState = scanState,
                            visibleImages = visibleImages,
                            filterState = filterState,
                            isBookmarked = isBookmarked,
                            downloadProgress = downloadProgress,
                            onBack = { navController.popBackStack() },
                            onCancelScan = {
                                val pausedToGallery = viewModel.cancelScan()
                                if (!pausedToGallery) {
                                    navController.popBackStack()
                                }
                            },
                            onPauseScan = { viewModel.pauseScan() },
                            onRetryScan = { viewModel.startUrlExtraction(forceRefresh = true) },
                            onRescan = {
                                val currentUrl = (scanState as? ScanState.Success)?.sourceUrl
                                if (!currentUrl.isNullOrBlank()) {
                                    viewModel.startUrlExtraction(currentUrl, keepOverrides = true, forceRefresh = true)
                                } else {
                                    viewModel.startUrlExtraction(forceRefresh = true)
                                }
                            },
                            onOpenMiniBrowser = { showMiniBrowser = true },
                            onSearchChange = viewModel::updateSearchQuery,
                            onFormatFilterChange = viewModel::setFormatFilter,
                            onSortChange = viewModel::setSortOption,
                            onToggleTinyPixels = viewModel::toggleHideTrackingPixels,
                            onToggleSelection = viewModel::toggleImageSelection,
                            onSelectAll = viewModel::selectAllVisible,
                            onClearSelection = viewModel::clearSelection,
                            onToggleBookmark = viewModel::toggleCurrentBookmark,
                            onImageTap = { idx ->
                                viewerStartIndex = idx
                                navController.navigate(Routes.VIEWER)
                            },
                            onSplitImage = { img -> splitTargetImage = img },
                            onOpenDownloadSheet = { showDownloadSheet = true },
                            onCancelDownload = { viewModel.cancelActiveDownload(context) },
                            onScanRemaining = viewModel::scanRemainingGalleryLinks,
                            hasCustomOverrides = activeOverrides.hasAnyOverride,
                            onOpenOverridesSheet = { showOverridesSheet = true },
                            pendingDomainPrompt = pendingDomainPrompt?.first,
                            onAcceptDomainPrompt = viewModel::acceptPendingDomainProfile,
                            onDismissDomainPrompt = viewModel::dismissPendingDomainProfile,
                            diagnostics = activeDiagnostics,
                            onQuickFixDiagnostic = ::handleQuickFixDiagnostic,
                            onOpenDiagnosticSetting = ::jumpToSetting,
                            onDismissDiagnostic = { viewModel.dismissDiagnostic(it.id) },
                            imageReloadEpoch = imageReloadEpoch,
                            onImageLoadError = viewModel::reportImageLoadError,
                            matchedProfileDomain = activeMatchedProfile?.first,
                            matchedProfileName = activeMatchedProfile?.second,
                            onDismissRateLimitError = {
                                viewModel.dismissRateLimitError()
                                navController.popBackStack()
                            },
                            onApplyCautiousProfile = {
                                val savedDomain = viewModel.applyCautiousProfileForCurrentDomain()
                                val msg = if (!savedDomain.isNullOrBlank()) {
                                    context.getString(R.string.rate_limit_cautious_saved_toast, savedDomain)
                                } else {
                                    context.getString(R.string.rate_limit_cautious_saved_generic_toast)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onOpenNetworkProxySettings = {
                                jumpToSetting(DiagnosticSettingKeys.NET_PROXY)
                            },
                            onEnableHttp1SafeMode = {
                                val savedDomain = viewModel.enableHttp1SafeModeForCurrentDomain()
                                val msg = if (!savedDomain.isNullOrBlank()) {
                                    context.getString(R.string.diag_http1_saved_toast, savedDomain)
                                } else {
                                    context.getString(R.string.diag_http1_saved_generic_toast)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onRetryFailedItems = {
                                viewModel.retryFailedDownloads(context)
                            },
                            suggestMiniBrowser = suggestMiniBrowserGallery,
                            onDismissMiniBrowserTip = { viewModel.dismissMiniBrowserTip(galleryTargetUrl) }
                        )
                    }

                    composable(Routes.QUEUE) {
                        QueueScreen(
                            queueState = batchQueueState,
                            onBack = { navController.popBackStack() },
                            onAddUrls = viewModel::addUrlsToQueue,
                            onUpdateRecipe = viewModel::updateQueueRecipe,
                            onStartQueue = { viewModel.startBatchQueue(context) },
                            onTogglePause = viewModel::toggleBatchQueuePause,
                            onCancelQueue = viewModel::cancelBatchQueue,
                            onRetryAllFailed = { viewModel.retryAllFailedQueue(context) },
                            onMoveItem = viewModel::moveQueueItem,
                            onRemoveItem = viewModel::removeQueueItem,
                            onClearCompleted = viewModel::clearCompletedQueueItems
                        )
                    }

                    composable(Routes.VIEWER) {
                        FullscreenViewerScreen(
                            images = visibleImages,
                            initialIndex = viewerStartIndex,
                            onClose = { navController.popBackStack() },
                            onSplitImage = { img -> splitTargetImage = img },
                            onDownloadSingle = { image, useOriginal ->
                                viewModel.downloadSingleImage(image, useOriginal)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showMiniBrowser) {
        MiniBrowserSheet(
            initialUrl = urlInput,
            onGrabImages = { pageUrl, pageTitle, candidates, pageHtml ->
                showMiniBrowser = false
                viewModel.ingestFromMiniBrowser(pageUrl, pageTitle, candidates, pageHtml)
                if (currentRoute != Routes.GALLERY) {
                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                }
            },
            onDismiss = { showMiniBrowser = false }
        )
    }

    val downloadSuccess = scanState as? ScanState.Success
    if (showDownloadSheet && downloadSuccess != null) {
        val selectedCount = downloadSuccess.images.count { it.isSelected }
        DownloadConfigSheet(
            pageTitle = downloadSuccess.pageTitle,
            sourceUrl = downloadSuccess.sourceUrl,
            visibleCount = visibleImages.size,
            selectedCount = selectedCount,
            preferences = prefs,
            onPickCustomFolder = viewModel::setCustomBaseFolder,
            onDismiss = { showDownloadSheet = false },
            onStartDownload = { cfg -> dispatchBatchDownload(cfg) }
        )
    }

    splitTargetImage?.let { target ->
        StripSplitterSheet(
            image = target,
            onApplySplit = { cols, rows, hInset, vInset ->
                val count = viewModel.splitImageIntoTiles(
                    imageId = target.id,
                    columns = cols,
                    rows = rows,
                    horizontalInsetPct = hInset,
                    verticalInsetPct = vInset
                )
                splitTargetImage = null
                if (count >= 2) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.splitter_applied_toast, count),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    if (currentRoute == Routes.VIEWER) {
                        navController.popBackStack()
                    }
                }
            },
            onDismiss = { splitTargetImage = null }
        )
    }

    val overridesSuccess = scanState as? ScanState.Success
    if (showOverridesSheet && overridesSuccess != null) {
        val currentDomain = remember(overridesSuccess.sourceUrl) {
            UrlUtils.extractDomain(overridesSuccess.sourceUrl)
        }
        GalleryOverridesSheet(
            domain = currentDomain,
            globalPreferences = prefs,
            currentOverrides = activeOverrides,
            onApply = { ov -> viewModel.updateActiveOverrides(ov, bumpReload = true) },
            onResetToGlobal = viewModel::resetActiveOverrides,
            onSaveAsGlobal = { ov ->
                viewModel.updateActiveOverrides(ov)
                viewModel.saveActiveOverridesAsGlobal()
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.overrides_saved_global_toast),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onSaveForDomain = { ov ->
                viewModel.saveActiveOverridesForCurrentDomain(ov)
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.overrides_saved_domain_toast, currentDomain),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showOverridesSheet = false }
        )
    }

    val summaryDiagnostic = remember(activeDiagnostics) {
        activeDiagnostics.firstOrNull {
            it.type == DiagnosticIssueType.HIGH_ERROR_RATE ||
                it.type == DiagnosticIssueType.REFERER_BLOCKED ||
                it.type == DiagnosticIssueType.SLOW_THROTTLED_BATCH
        }
    }

    DownloadSummaryDialog(
        state = downloadProgress,
        onRetryFailed = { viewModel.retryFailedDownloads(context) },
        onDismiss = viewModel::dismissDownloadSummary,
        diagnosticIssue = summaryDiagnostic,
        onQuickFixDiagnostic = ::handleQuickFixDiagnostic,
        onOpenDiagnosticSetting = ::jumpToSetting,
        onUseCautiousProfile = {
            val savedDomain = viewModel.applyCautiousProfileForCurrentDomain()
            val msg = if (!savedDomain.isNullOrBlank()) {
                context.getString(R.string.rate_limit_cautious_saved_toast, savedDomain)
            } else {
                context.getString(R.string.rate_limit_cautious_saved_generic_toast)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        },
        onEnableHttp1SafeMode = {
            val savedDomain = viewModel.enableHttp1SafeModeForCurrentDomain()
            val msg = if (!savedDomain.isNullOrBlank()) {
                context.getString(R.string.diag_http1_saved_toast, savedDomain)
            } else {
                context.getString(R.string.diag_http1_saved_generic_toast)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    )
}

@Composable
private fun NavIconWithScanDot(
    icon: ImageVector,
    contentDescription: String,
    showPulseDot: Boolean
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription
        )
        if (showPulseDot) {
            val transition = rememberInfiniteTransition(label = "scanDotPulse")
            val pulseScale by transition.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 800),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseScale"
            )
            val pulseAlpha by transition.animateFloat(
                initialValue = 0.65f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 800),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseAlpha"
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-2).dp)
                    .size(8.dp)
                    .scale(pulseScale)
                    .graphicsLayer { alpha = pulseAlpha }
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

