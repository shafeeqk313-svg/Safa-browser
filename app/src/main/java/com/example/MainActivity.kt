package com.example

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.browser.BrowserStorage
import com.example.browser.BrowserSurface
import com.example.browser.DownloadPolicyHelper
import com.example.browser.DownloadRecord
import com.example.browser.DownloadStatus
import com.example.browser.DownloadVerdict
import com.example.browser.ReaderUiState
import com.example.browser.SafaBrowserViewModel
import com.example.browser.SafaDownloadController
import com.example.browser.SafaShortcutHelper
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
import com.example.ui.screens.AddToHomeScreenDialog
import com.example.ui.screens.SafaBookmarksOverlay
import com.example.ui.screens.SafaDownloadsOverlay
import com.example.ui.screens.SafaErrorScreen
import com.example.ui.screens.SafaHomeScreen
import com.example.ui.screens.SafaReaderScreen
import com.example.ui.screens.SafaTabsOverlay
import com.example.ui.screens.SafaThemePickerDialog
import com.example.ui.screens.WebLongPressMenuDialog
import com.example.ui.screens.WebLongPressTarget
import com.example.ui.theme.SafaBrowserTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PendingLegacyDownload(
    val url: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?,
    val referer: String?
)

private data class ShortcutDraft(
    val title: String,
    val url: String
)

class MainActivity : ComponentActivity() {
    private val pendingShortcutUrl = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingShortcutUrl.value = SafaShortcutHelper.extractSafeShortcutUrl(intent)
        setContent {
            val browserViewModel: SafaBrowserViewModel = viewModel()
            val rootUiState by browserViewModel.uiState.collectAsStateWithLifecycle()
            SafaBrowserTheme(themeOption = rootUiState.selectedTheme) {
                val shortcutUrl by pendingShortcutUrl.collectAsStateWithLifecycle()
                SafaBrowserApp(
                    incomingShortcutUrl = shortcutUrl,
                    onConsumeShortcutUrl = { pendingShortcutUrl.value = null },
                    browserViewModel = browserViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SafaShortcutHelper.extractSafeShortcutUrl(intent)?.let { url ->
            pendingShortcutUrl.value = url
        }
    }
}

@Composable
private fun SafaBrowserApp(
    incomingShortcutUrl: String?,
    onConsumeShortcutUrl: () -> Unit,
    browserViewModel: SafaBrowserViewModel = viewModel()
) {
    val uiState by browserViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val showToastMessage: (Int) -> Unit = remember(context, scope, snackbarHostState) {
        { resId ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(resId))
            }
        }
    }

    val browserStorage = remember(context) {
        BrowserStorage(context.applicationContext)
    }
    LaunchedEffect(browserStorage) {
        browserViewModel.attachStorage(browserStorage)
    }

    val humanImageFilter = remember(context) {
        HumanImageFilter(context.applicationContext)
    }
    val urduFontBytes = remember(context) {
        try {
            context.applicationContext.resources.openRawResource(R.font.noto_nastaliq_urdu).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }
    val urduFontBase64 = remember(urduFontBytes) {
        urduFontBytes?.let {
            android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP)
        }
    }
    val downloadController = remember(context, humanImageFilter) {
        SafaDownloadController(context.applicationContext, humanImageFilter)
    }

    val webViews = remember { mutableStateMapOf<Long, WebView>() }
    val webViewClients = remember { mutableStateMapOf<Long, SafaWebViewClient>() }
    var defaultUserAgent by remember { mutableStateOf("") }
    var longPressTarget by remember { mutableStateOf<WebLongPressTarget?>(null) }
    var shortcutDraft by remember { mutableStateOf<ShortcutDraft?>(null) }
    var pendingLegacyDownload by remember { mutableStateOf<PendingLegacyDownload?>(null) }

    val executeDownloadNow: (PendingLegacyDownload) -> Unit = remember(
        browserViewModel,
        downloadController,
        scope,
        showToastMessage
    ) {
        { req ->
            when (DownloadPolicyHelper.classifyDownload(req.url, req.mimeType)) {
                DownloadVerdict.BLOCKED_DOMAIN -> showToastMessage(R.string.msg_download_blocked_domain)
                DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO -> showToastMessage(R.string.msg_download_blocked_media)
                DownloadVerdict.INVALID_URL -> showToastMessage(R.string.msg_download_failed)
                DownloadVerdict.SCAN_IMAGE_FIRST -> {
                    showToastMessage(R.string.msg_download_started)
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            downloadController.downloadAndSaveVerifiedImage(
                                url = req.url,
                                userAgent = req.userAgent,
                                referer = req.referer
                            )
                        }
                        when (outcome) {
                            is SafaDownloadController.ImageSaveOutcome.Saved -> {
                                browserViewModel.addDownloadRecord(
                                    DownloadRecord(
                                        id = System.currentTimeMillis(),
                                        fileName = outcome.fileName,
                                        url = req.url,
                                        mimeType = outcome.mimeType,
                                        contentUri = outcome.contentUri,
                                        status = DownloadStatus.COMPLETED
                                    )
                                )
                                showToastMessage(R.string.msg_download_saved)
                            }
                            SafaDownloadController.ImageSaveOutcome.BlockedHuman -> {
                                showToastMessage(R.string.msg_download_blocked_human)
                            }
                            SafaDownloadController.ImageSaveOutcome.BlockedMedia -> {
                                showToastMessage(R.string.msg_download_blocked_media)
                            }
                            SafaDownloadController.ImageSaveOutcome.Failed -> {
                                showToastMessage(R.string.msg_download_failed)
                            }
                        }
                    }
                }
                DownloadVerdict.ALLOW_DOCUMENT -> {
                    val enqueued = downloadController.enqueueDocumentDownload(
                        url = req.url,
                        userAgent = req.userAgent,
                        contentDisposition = req.contentDisposition,
                        mimeType = req.mimeType
                    )
                    if (enqueued != null) {
                        val (sysId, fileName) = enqueued
                        browserViewModel.addDownloadRecord(
                            DownloadRecord(
                                id = System.currentTimeMillis(),
                                fileName = fileName,
                                url = req.url,
                                mimeType = req.mimeType.orEmpty().substringBefore(';').trim(),
                                status = DownloadStatus.DOWNLOADING,
                                systemDownloadId = sysId
                            )
                        )
                        showToastMessage(R.string.msg_download_started)
                    } else {
                        showToastMessage(R.string.msg_download_failed)
                    }
                }
            }
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingLegacyDownload
        pendingLegacyDownload = null
        if (granted && pending != null) {
            executeDownloadNow(pending)
        } else if (!granted) {
            showToastMessage(R.string.msg_download_permission_needed)
        }
    }

    val startSafeDownload: (String, String?, String?, String?, String?) -> Unit = remember(
        context,
        executeDownloadNow,
        storagePermissionLauncher
    ) {
        { url, userAgent, contentDisposition, mimeType, referer ->
            val req = PendingLegacyDownload(url, userAgent, contentDisposition, mimeType, referer)
            val verdict = DownloadPolicyHelper.classifyDownload(url, mimeType)
            if (verdict == DownloadVerdict.BLOCKED_DOMAIN ||
                verdict == DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO ||
                verdict == DownloadVerdict.INVALID_URL
            ) {
                executeDownloadNow(req)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingLegacyDownload = req
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                executeDownloadNow(req)
            }
        }
    }

    val currentStartDownload by rememberUpdatedState(startSafeDownload)

    // Listen for Android DownloadManager completions and update Downloads list
    DisposableEffect(context, downloadController, browserViewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val sysId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (sysId < 0L) return
                val info = downloadController.queryDownloadResult(sysId) ?: return
                browserViewModel.updateDownloadBySystemId(sysId, info.first, info.second)
                if (info.first == DownloadStatus.COMPLETED) {
                    showToastMessage(R.string.msg_download_saved)
                } else if (info.first == DownloadStatus.FAILED) {
                    showToastMessage(R.string.msg_download_failed)
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    val handleBackNavigation: () -> Unit = remember(browserViewModel, webViews) {
        {
            val state = browserViewModel.uiState.value
            val activeWebView = webViews[state.activeTabId]
            when {
                state.isFullScreen -> browserViewModel.exitFullScreen()
                state.isTabsSheetOpen -> browserViewModel.closeTabsSheet()
                state.isBookmarksSheetOpen -> browserViewModel.closeBookmarksSheet()
                state.isDownloadsSheetOpen -> browserViewModel.closeDownloadsSheet()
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
                    currentUserAgent = ua,
                    urduFontBytesProvider = { urduFontBytes },
                    urduFontBase64Provider = { urduFontBase64 }
                )

                webViewClient = client
                webChromeClient = SafaWebChromeClient(client) { progress ->
                    browserViewModel.onProgressChanged(tabId, progress)
                }

                // Wire safe Downloads (PDF/DOC/ZIP via DownloadManager, images screened via ML Kit)
                setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                    currentStartDownload(url, userAgent, contentDisposition, mimeType, this.url)
                }

                // Wire long-press menu for safe image/link downloads, open-in-new-tab, and shortcuts
                setOnLongClickListener {
                    val result = hitTestResult
                    val extra = result.extra?.trim().orEmpty()
                    when (result.type) {
                        WebView.HitTestResult.IMAGE_TYPE -> {
                            if (SafaSafetyPolicy.isAllowedWebScheme(extra)) {
                                longPressTarget = WebLongPressTarget(imageUrl = extra)
                                true
                            } else {
                                false
                            }
                        }
                        WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                            if (SafaSafetyPolicy.isAllowedWebScheme(extra)) {
                                longPressTarget = WebLongPressTarget(linkUrl = extra)
                                true
                            } else {
                                false
                            }
                        }
                        WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                            val imgUrl = extra.takeIf { SafaSafetyPolicy.isAllowedWebScheme(it) }
                            val msg = Message.obtain(
                                Handler(Looper.getMainLooper()) { m ->
                                    val anchor = m.data.getString("url")?.trim()
                                        ?.takeIf { SafaSafetyPolicy.isAllowedWebScheme(it) }
                                    if (imgUrl != null || anchor != null) {
                                        longPressTarget = WebLongPressTarget(imageUrl = imgUrl, linkUrl = anchor)
                                    }
                                    true
                                }
                            )
                            requestFocusNodeHref(msg)
                            imgUrl != null
                        }
                        else -> false
                    }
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

    val onOpenInCurrentTab: (String) -> Unit = remember(browserViewModel, navigateSafely) {
        { rawUrl ->
            val tabId = browserViewModel.uiState.value.activeTabId
            val resolved = browserViewModel.openQuickLink(rawUrl, tabId)
            navigateSafely(tabId, resolved)
        }
    }

    // Handle pinned phone Home screen shortcut launch
    LaunchedEffect(incomingShortcutUrl) {
        val url = incomingShortcutUrl
        if (!url.isNullOrBlank()) {
            onConsumeShortcutUrl()
            onOpenInCurrentTab(url)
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

    val onAddCurrentPageShortcut: () -> Unit = remember(browserViewModel) {
        {
            val active = browserViewModel.uiState.value.activeTab
            if (active.activeSurface == BrowserSurface.WEB && !active.isBlockedDomainPage && active.currentUrl.isNotBlank()) {
                shortcutDraft = ShortcutDraft(
                    title = active.pageTitle.ifBlank { SafaSafetyPolicy.formatDisplayHost(active.currentUrl) },
                    url = active.currentUrl
                )
            }
        }
    }

    // Back stack across Full Screen, Tabs, Bookmarks, Downloads, Reader, Error, WebView history, and Home
    BackHandler(
        enabled = uiState.isFullScreen ||
            uiState.isTabsSheetOpen ||
            uiState.isBookmarksSheetOpen ||
            uiState.isDownloadsSheetOpen ||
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
                            onDownloadsClick = browserViewModel::openDownloadsSheet,
                            onAddToHomeScreenClick = onAddCurrentPageShortcut,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onToggleFullScreen = browserViewModel::toggleFullScreen,
                            onThemeClick = browserViewModel::openThemeDialog,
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
                            onDownloadsClick = browserViewModel::openDownloadsSheet,
                            onAddToHomeScreenClick = onAddCurrentPageShortcut,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onToggleFullScreen = browserViewModel::toggleFullScreen,
                            onThemeClick = browserViewModel::openThemeDialog,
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
                            homeShortcuts = uiState.homeShortcuts,
                            bookmarks = uiState.bookmarks,
                            mostVisited = uiState.mostVisited,
                            onSearchOrNavigate = onOpenInCurrentTab,
                            onOpenAllBookmarks = browserViewModel::openBookmarksSheet,
                            onRemoveShortcut = browserViewModel::removeHomeShortcut,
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

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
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

        // Safe Downloads Manager Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.isDownloadsSheetOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            SafaDownloadsOverlay(
                downloads = uiState.downloads,
                onOpenDownload = { record ->
                    if (!downloadController.openDownloadedFile(context, record)) {
                        showToastMessage(R.string.msg_no_app_to_open)
                    }
                },
                onDeleteDownload = browserViewModel::removeDownloadRecord,
                onOpenSystemDownloads = {
                    if (!downloadController.openSystemDownloads(context)) {
                        showToastMessage(R.string.msg_no_app_to_open)
                    }
                },
                onDismiss = browserViewModel::closeDownloadsSheet
            )
        }

        // Long-press image/link context dialog
        longPressTarget?.let { target ->
            val currentWv = webViews[uiState.activeTabId]
            WebLongPressMenuDialog(
                target = target,
                canOpenNewTab = canAddTab,
                onDownloadImage = { imgUrl ->
                    startSafeDownload(
                        imgUrl,
                        currentWv?.settings?.userAgentString,
                        null,
                        null,
                        currentWv?.url
                    )
                },
                onDownloadLink = { linkUrl ->
                    startSafeDownload(
                        linkUrl,
                        currentWv?.settings?.userAgentString,
                        null,
                        null,
                        currentWv?.url
                    )
                },
                onOpenInNewTab = onOpenInNewTab,
                onAddLinkShortcut = { linkUrl ->
                    shortcutDraft = ShortcutDraft(
                        title = SafaSafetyPolicy.formatDisplayHost(linkUrl),
                        url = linkUrl
                    )
                },
                onDismiss = { longPressTarget = null }
            )
        }

        // Add to Home screen shortcut dialog
        shortcutDraft?.let { draft ->
            AddToHomeScreenDialog(
                initialTitle = draft.title,
                url = draft.url,
                onConfirm = { chosenTitle, addToPhoneHome, addToSafaHome ->
                    if (SafaSafetyPolicy.isBlockedDomain(draft.url)) {
                        showToastMessage(R.string.msg_download_blocked_domain)
                    } else {
                        if (addToSafaHome) {
                            browserViewModel.addHomeShortcut(draft.url, chosenTitle)
                        }
                        if (addToPhoneHome) {
                            val pinned = SafaShortcutHelper.requestPinToPhoneHome(context, chosenTitle, draft.url)
                            showToastMessage(
                                if (pinned) R.string.msg_shortcut_added else R.string.msg_shortcut_launcher_unsupported
                            )
                        } else if (addToSafaHome) {
                            showToastMessage(R.string.msg_shortcut_added)
                        }
                    }
                    shortcutDraft = null
                },
                onDismiss = { shortcutDraft = null }
            )
        }

        // Appearance Theme Picker Dialog (Clean White & Black default + 3 additional themes)
        if (uiState.isThemeDialogOpen) {
            SafaThemePickerDialog(
                selectedTheme = uiState.selectedTheme,
                onSelectTheme = browserViewModel::selectTheme,
                onDismiss = browserViewModel::closeThemeDialog
            )
        }
    }
}
