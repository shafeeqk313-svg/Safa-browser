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
import androidx.compose.runtime.remember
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
import com.example.ui.screens.SafaErrorScreen
import com.example.ui.screens.SafaHomeScreen
import com.example.ui.screens.SafaReaderScreen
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

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            applyPermanentSafaSettings()
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    val defaultUserAgent = remember(webView) {
        webView.settings.userAgentString.orEmpty()
    }
    val humanImageFilter = remember(context) {
        HumanImageFilter(context.applicationContext)
    }
    val view = LocalView.current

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

    val navigateSafely: (String) -> Unit = remember(webView, browserViewModel) {
        { rawUrl ->
            if (SafaSafetyPolicy.isBlockedDomain(rawUrl)) {
                val host = SafaSafetyPolicy.extractHost(rawUrl) ?: rawUrl
                browserViewModel.onDomainBlocked(host)
                webView.stopLoading()
                webView.loadDataWithBaseURL(
                    SafaSafetyPolicy.INTERNAL_BLOCKED_BASE_URL,
                    BlockedPageHtml.build(host),
                    "text/html",
                    "UTF-8",
                    null
                )
            } else {
                val safeUrl = SafaSafetyPolicy.redirectSearchMediaToTextOnly(rawUrl) ?: rawUrl
                webView.requestFocus()
                webView.loadUrl(safeUrl, SafaSafetyPolicy.SAFE_REQUEST_HEADERS)
            }
        }
    }

    val onToggleDesktopMode: () -> Unit = remember(webView, browserViewModel, defaultUserAgent, navigateSafely) {
        {
            val nextDesktop = browserViewModel.toggleDesktopMode()
            webView.applyDesktopMode(nextDesktop, defaultUserAgent)
            val state = browserViewModel.uiState.value
            if (state.activeSurface == BrowserSurface.WEB && !state.isBlockedDomainPage && state.currentUrl.isNotBlank()) {
                val adaptedUrl = ViewportUrlAdapter.adapt(state.currentUrl, nextDesktop)
                navigateSafely(adaptedUrl)
            }
        }
    }

    val handleBackNavigation: () -> Unit = remember(webView, browserViewModel) {
        {
            val state = browserViewModel.uiState.value
            when {
                state.isFullScreen -> {
                    browserViewModel.exitFullScreen()
                }
                state.readerState !is ReaderUiState.Closed -> {
                    browserViewModel.closeReader()
                }
                state.errorMessage != null -> {
                    if (webView.canGoBack()) {
                        browserViewModel.clearErrorForRetry()
                        webView.goBack()
                    } else {
                        browserViewModel.goHome()
                    }
                }
                state.activeSurface == BrowserSurface.WEB && webView.canGoBack() -> {
                    webView.goBack()
                    browserViewModel.syncHistoryFlags(webView.canGoBack(), webView.canGoForward())
                }
                state.activeSurface == BrowserSurface.WEB -> {
                    browserViewModel.goHome()
                }
            }
        }
    }

    val webViewClient = remember(browserViewModel, humanImageFilter, defaultUserAgent) {
        SafaWebViewClient(
            callbacks = SafaWebViewCallbacks(
                onPageStarted = { url, isBlocked -> browserViewModel.onPageStarted(url, isBlocked) },
                onPageFinished = { url, title, canBack, canForward ->
                    browserViewModel.onPageFinished(url, title, canBack, canForward)
                },
                onProgressChanged = { progress -> browserViewModel.onProgressChanged(progress) },
                onMediaBlocked = { browserViewModel.onMediaBlocked() },
                onDomainBlocked = { host -> browserViewModel.onDomainBlocked(host) },
                onMainFrameError = { url, desc -> browserViewModel.onMainFrameError(url, desc) },
                onInternalHomeRequested = { browserViewModel.goHome() },
                onInternalBackRequested = { handleBackNavigation() }
            ),
            humanImageFilter = humanImageFilter,
            currentUserAgent = defaultUserAgent
        )
    }

    LaunchedEffect(uiState.isDesktopMode, webViewClient, webView) {
        webViewClient.currentUserAgent = webView.settings.userAgentString.orEmpty()
    }

    DisposableEffect(webView, webViewClient, humanImageFilter) {
        webView.webViewClient = webViewClient
        webView.webChromeClient = SafaWebChromeClient(webViewClient) { progress ->
            browserViewModel.onProgressChanged(progress)
        }
        onDispose {
            humanImageFilter.close()
            webView.stopLoading()
            webView.destroy()
        }
    }

    val openReaderMode: () -> Unit = remember(webView, browserViewModel) {
        {
            if (browserViewModel.uiState.value.readerState is ReaderUiState.Closed) {
                browserViewModel.startReaderExtraction()
                webView.evaluateJavascript(MediaBlockerScripts.EXTRACT_READER_TEXT_JS) { result ->
                    browserViewModel.onReaderExtracted(result)
                }
            } else {
                browserViewModel.closeReader()
            }
        }
    }

    val onSubmitAddress: (String) -> Unit = remember(browserViewModel, navigateSafely) {
        { input ->
            val resolved = browserViewModel.resolveSubmittedAddress(input)
            navigateSafely(resolved)
        }
    }

    val onHomeClick: () -> Unit = remember(webView, browserViewModel) {
        {
            webView.stopLoading()
            browserViewModel.goHome()
        }
    }

    val onReloadOrStop: () -> Unit = remember(webView, browserViewModel, navigateSafely) {
        {
            val state = browserViewModel.uiState.value
            if (state.isLoading) {
                webView.stopLoading()
                browserViewModel.onProgressChanged(100)
            } else if (state.errorMessage != null && !state.failingUrl.isNullOrBlank()) {
                browserViewModel.clearErrorForRetry()
                navigateSafely(state.failingUrl)
            } else if (!state.isBlockedDomainPage) {
                webView.reload()
            }
        }
    }

    val onForwardClick: () -> Unit = remember(webView, browserViewModel) {
        {
            if (webView.canGoForward()) {
                webView.goForward()
                browserViewModel.syncHistoryFlags(webView.canGoBack(), webView.canGoForward())
            }
        }
    }

    // Proper back-stack handling across Full Screen, Reader, Error, WebView history, and Home
    BackHandler(
        enabled = uiState.isFullScreen ||
            uiState.activeSurface == BrowserSurface.WEB ||
            uiState.readerState !is ReaderUiState.Closed ||
            uiState.errorMessage != null
    ) {
        handleBackNavigation()
    }

    val isHome = uiState.activeSurface == BrowserSurface.HOME
    val isReaderActive = uiState.readerState !is ReaderUiState.Closed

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
                        onBack = handleBackNavigation,
                        onForward = onForwardClick,
                        onReloadOrStop = onReloadOrStop,
                        onHome = onHomeClick,
                        onReaderClick = openReaderMode,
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
                        onAddressChange = browserViewModel::onAddressInputChanged,
                        onFocusChange = browserViewModel::onAddressFocusChanged,
                        onSubmitAddress = onSubmitAddress,
                        onToggleDesktopMode = onToggleDesktopMode,
                        onToggleFullScreen = browserViewModel::toggleFullScreen,
                        onReloadOrStop = onReloadOrStop,
                        onReaderClick = openReaderMode
                    )
                }
            }

            // Content Area — keeps WebView mounted so scroll & history survive Home/Reader switches
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = isHome,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150))
                ) {
                    SafaHomeScreen(
                        onSearchOrNavigate = { input ->
                            val resolved = browserViewModel.openQuickLink(input)
                            navigateSafely(resolved)
                        }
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
                            val target = uiState.failingUrl ?: uiState.currentUrl
                            browserViewModel.clearErrorForRetry()
                            if (target.isNotBlank()) navigateSafely(target)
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
}
