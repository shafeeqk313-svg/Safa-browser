package com.example

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.browser.BrowserStorage
import com.example.browser.BrowserSurface
import com.example.browser.ReaderUiState
import com.example.browser.SafaBrowserViewModel
import com.example.browser.ViewportUrlAdapter
import com.example.safety.BlockedPageHtml
import com.example.safety.HumanImageFilter
import com.example.safety.MediaBlockerScripts
import com.example.safety.SafaSafetyPolicy
import com.example.safety.SafaWebChromeClient
import com.example.safety.SafaWebViewCallbacks
import com.example.safety.SafaWebViewClient
import com.example.safety.applyDesktopMode
import com.example.safety.applyPermanentSafaSettings
import com.example.ui.components.ExitFullScreenPill
import com.example.ui.components.SafaBottomNavBar
import com.example.ui.components.SafaCompactTopBar
import com.example.ui.components.SafaWideTopBar
import com.example.ui.screens.SafaBookmarksOverlay
import com.example.ui.screens.SafaErrorScreen
import com.example.ui.screens.SafaHomeScreen
import com.example.ui.screens.SafaReaderScreen
import com.example.ui.screens.SafaTabsOverlay
import com.example.ui.theme.SafaBrowserTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SafaBrowserTheme {
                SafaBrowserApp()
            }
        }
    }
}

@Composable
private fun SafaBrowserApp(
    browserViewModel: SafaBrowserViewModel = viewModel()
) {
    val uiState by browserViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    val browserStorage = remember(context) {
        BrowserStorage(context.applicationContext)
    }
    LaunchedEffect(browserStorage) {
        browserViewModel.attachStorage(browserStorage)
    }

    val humanImageFilter = remember(context) {
        HumanImageFilter(context.applicationContext)
    }

    val webViews = remember { mutableStateMapOf<Long, WebView>() }
    val webViewClients = remember { mutableStateMapOf<Long, SafaWebViewClient>() }
    var defaultUserAgent by remember { mutableStateOf("") }

    val handleBackNavigation: () -> Unit = remember(browserViewModel, webViews) {
        {
            val state = browserViewModel.uiState.value
            val activeWebView = webViews[state.activeTabId]
            when {
                state.isFullScreen -> browserViewModel.exitFullScreen()
                state.isTabsSheetOpen -> browserViewModel.closeTabsSheet()
                state.isBookmarksSheetOpen -> browserViewModel.closeBookmarksSheet()
                state.readerState !is ReaderUiState.Closed -> browserViewModel.closeReader()
                state.errorMessage != null -> {
                    if (activeWebView?.canGoBack() == true) {
                        browserViewModel.clearErrorForRetry(state.activeTabId)
                        activeWebView.goBack()
                    } else {
                        browserViewModel.goHome(state.activeTabId)
                    }
                }
                state.activeSurface == BrowserSurface.WEB && activeWebView?.canGoBack() == true -> {
                    activeWebView.goBack()
                    browserViewModel.syncHistoryFlags(activeWebView.canGoBack(), activeWebView.canGoForward())
                }
                state.activeSurface == BrowserSurface.WEB -> {
                    browserViewModel.goHome(state.activeTabId)
                }
            }
        }
    }

    val getOrCreateWebView: (Long) -> WebView = remember(context, browserViewModel, humanImageFilter) {
        { tabId ->
            webViews[tabId] ?: WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                applyPermanentSafaSettings()
                setBackgroundColor(android.graphics.Color.TRANSPARENT)

                val ua = settings.userAgentString.orEmpty()
                if (defaultUserAgent.isEmpty() && ua.isNotEmpty()) {
                    defaultUserAgent = ua
                }

                val client = SafaWebViewClient(
                    callbacks = SafaWebViewCallbacks(
                        onPageStarted = { url, isBlocked ->
                            browserViewModel.onPageStarted(tabId, url, isBlocked)
                        },
                        onPageFinished = { url, title, canBack, canForward ->
                            browserViewModel.onPageFinished(tabId, url, title, canBack, canForward)
                        },
                        onProgressChanged = { progress ->
                            browserViewModel.onProgressChanged(tabId, progress)
                        },
                        onMediaBlocked = {
                            browserViewModel.onMediaBlocked(tabId)
                        },
                        onDomainBlocked = { host ->
                            browserViewModel.onDomainBlocked(tabId, host)
                        },
                        onMainFrameError = { url, desc ->
                            browserViewModel.onMainFrameError(tabId, url, desc)
                        },
                        onInternalHomeRequested = {
                            browserViewModel.goHome(tabId)
                        },
                        onInternalBackRequested = {
                            handleBackNavigation()
                        }
                    ),
                    humanImageFilter = humanImageFilter,
                    currentUserAgent = ua
                )

                webViewClient = client
                webChromeClient = SafaWebChromeClient(client) { progress ->
                    browserViewModel.onProgressChanged(tabId, progress)
                }

                val tabIsDesktop = browserViewModel.uiState.value.tabs
                    .firstOrNull { it.id == tabId }?.isDesktopMode == true
                if (tabIsDesktop) {
                    applyDesktopMode(true, defaultUserAgent.ifBlank { ua })
                    client.currentUserAgent = settings.userAgentString.orEmpty()
                }

                webViewClients[tabId] = client
                webViews[tabId] = this
            }
        }
    }

    val destroyTabWebView: (Long) -> Unit = remember(webViews, webViewClients) {
        { tabId ->
            webViewClients.remove(tabId)
            webViews.remove(tabId)?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    // Ensure WebView cleanup and ML Kit detector release when leaving composition
    DisposableEffect(Unit) {
        onDispose {
            humanImageFilter.close()
            webViews.values.toList().forEach { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
            webViews.clear()
            webViewClients.clear()
        }
    }

    // Toggle Android system bars cleanly when entering/exiting Full Screen mode
    LaunchedEffect(uiState.isFullScreen) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (uiState.isFullScreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val navigateSafely: (Long, String) -> Unit = remember(browserViewModel, getOrCreateWebView) {
        { tabId, rawUrl ->
            val targetWebView = getOrCreateWebView(tabId)
            if (SafaSafetyPolicy.isBlockedDomain(rawUrl)) {
                val host = SafaSafetyPolicy.extractHost(rawUrl) ?: rawUrl
                browserViewModel.onDomainBlocked(tabId, host)
                targetWebView.stopLoading()
                targetWebView.loadDataWithBaseURL(
                    SafaSafetyPolicy.INTERNAL_BLOCKED_BASE_URL,
                    BlockedPageHtml.build(host),
                    "text/html",
                    "UTF-8",
                    null
                )
            } else {
                val safeUrl = SafaSafetyPolicy.redirectSearchMediaToTextOnly(rawUrl) ?: rawUrl
                targetWebView.requestFocus()
                targetWebView.loadUrl(safeUrl, SafaSafetyPolicy.SAFE_REQUEST_HEADERS)
            }
        }
    }

    val onToggleDesktopMode: () -> Unit = remember(browserViewModel, getOrCreateWebView, webViewClients, navigateSafely) {
        {
            val tabId = browserViewModel.uiState.value.activeTabId
            val nextDesktop = browserViewModel.toggleDesktopMode()
            val targetWebView = getOrCreateWebView(tabId)
            val baseUa = defaultUserAgent.ifBlank { targetWebView.settings.userAgentString.orEmpty() }
            targetWebView.applyDesktopMode(nextDesktop, baseUa)
            webViewClients[tabId]?.currentUserAgent = targetWebView.settings.userAgentString.orEmpty()
            val state = browserViewModel.uiState.value
            if (state.activeSurface == BrowserSurface.WEB && !state.isBlockedDomainPage && state.currentUrl.isNotBlank()) {
                val adaptedUrl = ViewportUrlAdapter.adapt(state.currentUrl, nextDesktop)
                navigateSafely(tabId, adaptedUrl)
            }
        }
    }

    val openReaderMode: () -> Unit = remember(browserViewModel, getOrCreateWebView) {
        {
            if (browserViewModel.uiState.value.readerState is ReaderUiState.Closed) {
                val activeWebView = getOrCreateWebView(browserViewModel.uiState.value.activeTabId)
                browserViewModel.startReaderExtraction()
                activeWebView.evaluateJavascript(MediaBlockerScripts.EXTRACT_READER_TEXT_JS) { result ->
                    browserViewModel.onReaderExtracted(result)
                }
            } else {
                browserViewModel.closeReader()
            }
        }
    }

    val onSubmitAddress: (String) -> Unit = remember(browserViewModel, navigateSafely) {
        { input ->
            val tabId = browserViewModel.uiState.value.activeTabId
            val resolved = browserViewModel.resolveSubmittedAddress(input)
            navigateSafely(tabId, resolved)
        }
    }

    val onOpenInCurrentTab: (String) -> Unit = remember(browserViewModel, navigateSafely) {
        { rawUrl ->
            val tabId = browserViewModel.uiState.value.activeTabId
            val resolved = browserViewModel.openQuickLink(rawUrl, tabId)
            navigateSafely(tabId, resolved)
        }
    }

    val onOpenInNewTab: (String) -> Unit = remember(browserViewModel, navigateSafely) {
        { rawUrl ->
            val newId = browserViewModel.createNewTab(rawUrl)
            if (newId != null) {
                val resolved = browserViewModel.openQuickLink(rawUrl, newId)
                navigateSafely(newId, resolved)
            }
        }
    }

    val onCloseTab: (Long) -> Unit = remember(browserViewModel, destroyTabWebView) {
        { tabId ->
            val removedId = browserViewModel.closeTab(tabId)
            if (removedId != null) {
                destroyTabWebView(removedId)
            }
        }
    }

    val onHomeClick: () -> Unit = remember(browserViewModel, webViews) {
        {
            val tabId = browserViewModel.uiState.value.activeTabId
            webViews[tabId]?.stopLoading()
            browserViewModel.goHome(tabId)
        }
    }

    val onReloadOrStop: () -> Unit = remember(browserViewModel, getOrCreateWebView, navigateSafely) {
        {
            val state = browserViewModel.uiState.value
            val tabId = state.activeTabId
            val activeWebView = getOrCreateWebView(tabId)
            if (state.isLoading) {
                activeWebView.stopLoading()
                browserViewModel.onProgressChanged(tabId, 100)
            } else if (state.errorMessage != null && !state.failingUrl.isNullOrBlank()) {
                browserViewModel.clearErrorForRetry(tabId)
                navigateSafely(tabId, state.failingUrl)
            } else if (!state.isBlockedDomainPage) {
                activeWebView.reload()
            }
        }
    }

    val onForwardClick: () -> Unit = remember(browserViewModel, webViews) {
        {
            val activeWebView = webViews[browserViewModel.uiState.value.activeTabId]
            if (activeWebView?.canGoForward() == true) {
                activeWebView.goForward()
                browserViewModel.syncHistoryFlags(activeWebView.canGoBack(), activeWebView.canGoForward())
            }
        }
    }

    // Back stack across Full Screen, Tabs, Bookmarks, Reader, Error, WebView history, and Home
    BackHandler(
        enabled = uiState.isFullScreen ||
            uiState.isTabsSheetOpen ||
            uiState.isBookmarksSheetOpen ||
            uiState.activeSurface == BrowserSurface.WEB ||
            uiState.readerState !is ReaderUiState.Closed ||
            uiState.errorMessage != null
    ) {
        handleBackNavigation()
    }

    val isHome = uiState.activeSurface == BrowserSurface.HOME
    val isReaderActive = uiState.readerState !is ReaderUiState.Closed
    val canAddTab = uiState.tabs.size < SafaBrowserViewModel.MAX_OPEN_TABS

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
        ) {
            val isWideScreen = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = !uiState.isFullScreen) {
                    if (isWideScreen) {
                        SafaWideTopBar(
                            addressText = uiState.addressBarInput,
                            isFocused = uiState.isAddressBarFocused,
                            isLoading = uiState.isLoading,
                            progress = uiState.progress,
                            blockedCount = uiState.blockedMediaCount,
                            isBlockedPage = uiState.isBlockedDomainPage,
                            isHome = isHome,
                            canGoBack = uiState.canGoBack || uiState.activeSurface == BrowserSurface.WEB,
                            canGoForward = uiState.canGoForward,
                            isReaderActive = isReaderActive,
                            isDesktopMode = uiState.isDesktopMode,
                            isFullScreen = uiState.isFullScreen,
                            tabCount = uiState.tabs.size,
                            canAddTab = canAddTab,
                            isBookmarked = uiState.isCurrentPageBookmarked,
                            onBack = handleBackNavigation,
                            onForward = onForwardClick,
                            onReloadOrStop = onReloadOrStop,
                            onHome = onHomeClick,
                            onReaderClick = openReaderMode,
                            onTabsClick = browserViewModel::openTabsSheet,
                            onNewTabClick = { browserViewModel.createNewTab() },
                            onToggleBookmark = browserViewModel::toggleCurrentBookmark,
                            onBookmarksClick = browserViewModel::openBookmarksSheet,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onToggleFullScreen = browserViewModel::toggleFullScreen,
                            onAddressChange = browserViewModel::onAddressInputChanged,
                            onFocusChange = browserViewModel::onAddressFocusChanged,
                            onSubmitAddress = onSubmitAddress
                        )
                    } else {
                        SafaCompactTopBar(
                            addressText = uiState.addressBarInput,
                            isFocused = uiState.isAddressBarFocused,
                            isLoading = uiState.isLoading,
                            progress = uiState.progress,
                            blockedCount = uiState.blockedMediaCount,
                            isBlockedPage = uiState.isBlockedDomainPage,
                            isHome = isHome,
                            isDesktopMode = uiState.isDesktopMode,
                            isFullScreen = uiState.isFullScreen,
                            isReaderActive = isReaderActive,
                            tabCount = uiState.tabs.size,
                            canAddTab = canAddTab,
                            isBookmarked = uiState.isCurrentPageBookmarked,
                            onAddressChange = browserViewModel::onAddressInputChanged,
                            onFocusChange = browserViewModel::onAddressFocusChanged,
                            onSubmitAddress = onSubmitAddress,
                            onTabsClick = browserViewModel::openTabsSheet,
                            onNewTabClick = { browserViewModel.createNewTab() },
                            onToggleBookmark = browserViewModel::toggleCurrentBookmark,
                            onBookmarksClick = browserViewModel::openBookmarksSheet,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onToggleFullScreen = browserViewModel::toggleFullScreen,
                            onReloadOrStop = onReloadOrStop,
                            onReaderClick = openReaderMode
                        )
                    }
                }

                // Content Area — keeps each tab's WebView alive in webViews map so scroll & login survive switching
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    key(uiState.activeTabId) {
                        AndroidView(
                            factory = {
                                val wv = getOrCreateWebView(uiState.activeTabId)
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                wv
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isHome,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(150))
                    ) {
                        SafaHomeScreen(
                            bookmarks = uiState.bookmarks,
                            mostVisited = uiState.mostVisited,
                            onSearchOrNavigate = onOpenInCurrentTab,
                            onOpenAllBookmarks = browserViewModel::openBookmarksSheet,
                            onRemoveBookmark = browserViewModel::removeBookmark,
                            onRemoveMostVisited = browserViewModel::removeMostVisited
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isHome && uiState.errorMessage != null && !isReaderActive,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(150))
                    ) {
                        SafaErrorScreen(
                            errorDetail = uiState.errorMessage.orEmpty(),
                            failingUrl = uiState.failingUrl,
                            onRetry = {
                                val tabId = uiState.activeTabId
                                val target = uiState.failingUrl ?: uiState.currentUrl
                                browserViewModel.clearErrorForRetry(tabId)
                                if (target.isNotBlank()) navigateSafely(tabId, target)
                            },
                            onGoHome = onHomeClick
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isReaderActive,
                        enter = fadeIn(tween(200)),
                        exit = fadeOut(tween(150))
                    ) {
                        SafaReaderScreen(
                            readerState = uiState.readerState,
                            fontSizeSp = uiState.readerFontSizeSp,
                            onDecreaseFont = browserViewModel::decreaseReaderFont,
                            onIncreaseFont = browserViewModel::increaseReaderFont,
                            onClose = browserViewModel::closeReader
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.isFullScreen,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(16.dp)
                    ) {
                        ExitFullScreenPill(onExit = browserViewModel::exitFullScreen)
                    }
                }

                if (!isWideScreen) {
                    AnimatedVisibility(visible = !uiState.isFullScreen) {
                        SafaBottomNavBar(
                            isHome = isHome,
                            isLoading = uiState.isLoading,
                            canGoBack = uiState.canGoBack || uiState.activeSurface == BrowserSurface.WEB,
                            canGoForward = uiState.canGoForward,
                            isBlockedPage = uiState.isBlockedDomainPage,
                            isReaderActive = isReaderActive,
                            onBack = handleBackNavigation,
                            onForward = onForwardClick,
                            onReloadOrStop = onReloadOrStop,
                            onHome = onHomeClick,
                            onReaderClick = openReaderMode
                        )
                    }
                }
            }
        }

        // Open Tabs Switcher Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.isTabsSheetOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            SafaTabsOverlay(
                tabs = uiState.tabs,
                activeTabId = uiState.activeTabId,
                onSelectTab = browserViewModel::selectTab,
                onCloseTab = onCloseTab,
                onNewTab = { browserViewModel.createNewTab() },
                onDismiss = browserViewModel::closeTabsSheet
            )
        }

        // Bookmarks Manager Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.isBookmarksSheetOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            SafaBookmarksOverlay(
                bookmarks = uiState.bookmarks,
                canOpenNewTab = canAddTab,
                onOpenBookmark = onOpenInCurrentTab,
                onOpenInNewTab = onOpenInNewTab,
                onDeleteBookmark = browserViewModel::removeBookmark,
                onDismiss = browserViewModel::closeBookmarksSheet
            )
        }
    }
}
