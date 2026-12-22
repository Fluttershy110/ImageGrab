package com.example

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import com.example.domain.model.DownloadConfig
import com.example.domain.model.ExtractedImage
import com.example.domain.model.ScanState
import com.example.ui.MainGrabViewModel
import com.example.ui.components.DownloadConfigSheet
import com.example.ui.components.DownloadSummaryDialog
import com.example.ui.components.MiniBrowserSheet
import com.example.ui.components.StripSplitterSheet
import com.example.ui.screens.FullscreenViewerScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ImageGrabTheme
import com.example.util.ProvideAppLocale

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val GALLERY = "gallery"
    const val VIEWER = "viewer"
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

    var showMiniBrowser by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var splitTargetImage by remember { mutableStateOf<ExtractedImage?>(null) }
    var viewerStartIndex by remember { mutableIntStateOf(0) }
    var pendingDownloadConfig by remember { mutableStateOf<DownloadConfig?>(null) }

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

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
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
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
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
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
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
                                viewModel.startUrlExtraction()
                                if (urlInput.isNotBlank()) {
                                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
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
                                viewModel.startUrlExtraction(entry.url)
                                navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                            },
                            onSeeAllHistory = {
                                navController.navigate(Routes.HISTORY) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                }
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
                                viewModel.startUrlExtraction(entry.url)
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
                            contentPadding = innerPadding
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
                                viewModel.cancelScan()
                                navController.popBackStack()
                            },
                            onRetryScan = { viewModel.startUrlExtraction() },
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
                            onCancelDownload = { viewModel.cancelActiveDownload(context) }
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
            onGrabImages = { pageUrl, pageTitle, candidates ->
                showMiniBrowser = false
                viewModel.ingestFromMiniBrowser(pageUrl, pageTitle, candidates)
                if (currentRoute != Routes.GALLERY) {
                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                }
            },
            onDismiss = { showMiniBrowser = false }
        )
    }

    if (showDownloadSheet && scanState is ScanState.Success) {
        val success = scanState as ScanState.Success
        val selectedCount = success.images.count { it.isSelected }
        DownloadConfigSheet(
            pageTitle = success.pageTitle,
            sourceUrl = success.sourceUrl,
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

    DownloadSummaryDialog(
        state = downloadProgress,
        onRetryFailed = { viewModel.retryFailedDownloads(context) },
        onDismiss = viewModel::dismissDownloadSummary
    )
}
