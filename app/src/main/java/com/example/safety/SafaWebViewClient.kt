package com.example.safety

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/**
 * Callbacks emitted from the hardened WebView into the Compose UI/ViewModel.
 */
data class SafaWebViewCallbacks(
    val onPageStarted: (url: String, isBlockedPage: Boolean) -> Unit,
    val onPageFinished: (url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onProgressChanged: (progress: Int) -> Unit,
    val onDomainBlocked: (host: String) -> Unit,
    val onMainFrameError: (url: String, description: String) -> Unit,
    val onInternalHomeRequested: () -> Unit,
    val onInternalBackRequested: () -> Unit
)

/**
 * Permanently applies media-free, smooth, non-stalling WebView settings with
 * cookies enabled for normal navigation and a standard mobile UA without `; wv`.
 */
@SuppressLint("SetJavaScriptEnabled")
fun WebView.applyPermanentSafaSettings() {
    settings.apply {
        // Image requests are enabled ONLY so shouldInterceptRequest can fetch & screen every
        // static image with on-device ML Kit before any pixel reaches WebView (fail-closed).
        loadsImagesAutomatically = true
        blockNetworkImage = false
        mediaPlaybackRequiresUserGesture = true
        javaScriptEnabled = true // Needed for modern text websites and DOM cleanup
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setSupportMultipleWindows(false)
        javaScriptCanOpenWindowsAutomatically = false
        builtInZoomControls = true
        displayZoomControls = false
        setSupportZoom(true)
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = WebSettings.LOAD_DEFAULT
        // Keep authentic WebView User-Agent so it matches Chromium Sec-CH-UA client hints
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            safeBrowsingEnabled = true
        }
    }

    // Enable cookies so Facebook and other sites can complete login and session redirects cleanly
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(this, true)

    // Pre-seed DuckDuckGo SafeSearch + English preference cookies cleanly
    cookieManager.setCookie("https://html.duckduckgo.com", "kp=1; Path=/; Secure")
    cookieManager.setCookie("https://duckduckgo.com", "kp=1; Path=/; Secure")

    // Enable focus so password & email fields reliably accept keyboard input
    isFocusable = true
    isFocusableInTouchMode = true

    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
}

/**
 * Switches between Desktop Site and Mobile Site viewports while keeping all
 * permanent media-blocking and domain-blocking rules strictly active.
 */
fun WebView.applyDesktopMode(enabled: Boolean, defaultUserAgent: String) {
    val chromeVersion = Regex("Chrome/[\\d.]+").find(defaultUserAgent)?.value ?: "Chrome/124.0.0.0"
    settings.userAgentString = if (enabled) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeVersion Safari/537.36"
    } else {
        defaultUserAgent
    }
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.textZoom = if (enabled) 95 else 100
    // Re-assert permanent safety flags so desktop switching can never weaken protection
    settings.loadsImagesAutomatically = true
    settings.blockNetworkImage = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
}

/**
 * Hardened WebViewClient that permanently blocks videos, audio, video CDNs,
 * visual social media domains, foreign-language search/wiki redirects, and
 * screens every static image through on-device ML Kit (fail-closed) before display.
 */
class SafaWebViewClient(
    private val callbacks: SafaWebViewCallbacks,
    private val humanImageFilter: HumanImageFilter? = null,
    @Volatile var currentUserAgent: String = "",
    private val urduFontBytesProvider: (() -> ByteArray?)? = null,
    private val urduFontBase64Provider: (() -> String?)? = null
) : WebViewClient() {

    private val fatalErrorCodes = setOf(
        ERROR_HOST_LOOKUP,
        ERROR_CONNECT,
        ERROR_TIMEOUT,
        ERROR_IO,
        ERROR_FAILED_SSL_HANDSHAKE
    )

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url?.toString().orEmpty()
        return handleNavigationUrl(view, url)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView, url: String?): Boolean {
        return handleNavigationUrl(view, url.orEmpty())
    }

    private fun handleNavigationUrl(view: WebView, rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (url.isEmpty()) return true

        // Safe internal links inside the local blocked HTML page
        when {
            url.equals(SafaSafetyPolicy.INTERNAL_HOME_LINK, ignoreCase = true) -> {
                callbacks.onInternalHomeRequested()
                return true
            }
            url.equals(SafaSafetyPolicy.INTERNAL_BACK_LINK, ignoreCase = true) -> {
                callbacks.onInternalBackRequested()
                return true
            }
            SafaSafetyPolicy.isInternalBlockedPage(url) -> return false
        }

        // Reject all non-HTTP(S) schemes (javascript:, file:, content:, intent:, etc.)
        if (!SafaSafetyPolicy.isAllowedWebScheme(url)) {
            return true
        }

        // Permanently block visual/video social networks
        if (SafaSafetyPolicy.isBlockedDomain(url)) {
            val host = SafaSafetyPolicy.extractHost(url) ?: url
            showBlockedPage(view, host)
            return true
        }

        // Enforce text-only search, consent bypass, and English/Urdu ONLY (with loop guard)
        val safeRedirect = SafaSafetyPolicy.redirectSearchMediaToTextOnly(url)
        if (safeRedirect != null && safeRedirect != url) {
            view.loadUrl(safeRedirect, SafaSafetyPolicy.SAFE_REQUEST_HEADERS)
            return true
        }

        return false
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val url = request.url?.toString().orEmpty()
        val headers = request.requestHeaders ?: emptyMap()
        val accept = headers.entries
            .firstOrNull { it.key.equals("Accept", ignoreCase = true) }
            ?.value

        if (url.equals(SafaSafetyPolicy.INTERNAL_URDU_FONT_URL, ignoreCase = true)) {
            return localUrduFontResponse() ?: emptyBlockedResponse()
        }

        if (SafaSafetyPolicy.shouldBlockRequest(url, accept, request.method, request.isForMainFrame)) {
            return emptyBlockedResponse()
        }

        if (SafaSafetyPolicy.shouldScanImageRequest(url, accept, request.method, request.isForMainFrame)) {
            val filter = humanImageFilter ?: return emptyBlockedResponse()
            return filter.fetchAndFilterImage(url, headers, currentUserAgent).response
        }

        return super.shouldInterceptRequest(view, request)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldInterceptRequest(view: WebView, url: String?): WebResourceResponse? {
        val target = url.orEmpty()
        if (target.equals(SafaSafetyPolicy.INTERNAL_URDU_FONT_URL, ignoreCase = true)) {
            return localUrduFontResponse() ?: emptyBlockedResponse()
        }
        if (SafaSafetyPolicy.shouldBlockRequest(target)) {
            return emptyBlockedResponse()
        }
        if (SafaSafetyPolicy.shouldScanImageRequest(target)) {
            val filter = humanImageFilter ?: return emptyBlockedResponse()
            return filter.fetchAndFilterImage(target, emptyMap(), currentUserAgent).response
        }
        return super.shouldInterceptRequest(view, target)
    }

    private fun localUrduFontResponse(): WebResourceResponse? {
        val bytes = urduFontBytesProvider?.invoke() ?: return null
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "public, max-age=31536000, immutable"
        )
        return WebResourceResponse(
            "font/ttf",
            null,
            200,
            "OK",
            headers,
            ByteArrayInputStream(bytes)
        )
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        val currentUrl = url.orEmpty()

        // Guard against direct loadUrl/redirect landing on a blocked domain
        if (!SafaSafetyPolicy.isInternalBlockedPage(currentUrl) && SafaSafetyPolicy.isBlockedDomain(currentUrl)) {
            view.stopLoading()
            val host = SafaSafetyPolicy.extractHost(currentUrl) ?: currentUrl
            showBlockedPage(view, host)
            return
        }

        // Bypass consent.google.com or foreign-language search/wiki pages immediately
        val safeRedirect = SafaSafetyPolicy.redirectSearchMediaToTextOnly(currentUrl)
        if (!SafaSafetyPolicy.isInternalBlockedPage(currentUrl) && safeRedirect != null && safeRedirect != currentUrl) {
            view.stopLoading()
            view.loadUrl(safeRedirect, SafaSafetyPolicy.SAFE_REQUEST_HEADERS)
            return
        }

        if (!SafaSafetyPolicy.isInternalBlockedPage(currentUrl)) {
            injectMediaBlocker(view)
        }
        try {
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }

        callbacks.onPageStarted(
            currentUrl,
            SafaSafetyPolicy.isInternalBlockedPage(currentUrl)
        )
    }

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        val currentUrl = url.orEmpty()
        if (!SafaSafetyPolicy.isInternalBlockedPage(currentUrl)) {
            injectMediaBlocker(view)
        }
        try {
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }
        callbacks.onPageFinished(
            currentUrl,
            view.title.orEmpty(),
            view.canGoBack(),
            view.canGoForward()
        )
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError
    ) {
        super.onReceivedError(view, request, error)
        if (!request.isForMainFrame) return

        val failingUrl = request.url?.toString().orEmpty()
        if (SafaSafetyPolicy.isInternalBlockedPage(failingUrl)) return

        val desc = error.description?.toString().orEmpty()
        // Ignore benign aborted/redirect/cache transitions so websites never get stuck on an error overlay
        if (desc.contains("ERR_ABORTED", ignoreCase = true) ||
            desc.contains("ERR_BLOCKED_BY_RESPONSE", ignoreCase = true) ||
            desc.contains("ERR_CACHE_MISS", ignoreCase = true) ||
            !fatalErrorCodes.contains(error.errorCode)
        ) {
            return
        }

        callbacks.onMainFrameError(failingUrl, desc)
    }

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        // Recover cleanly instead of freezing or crashing
        callbacks.onInternalHomeRequested()
        return true
    }

    private fun showBlockedPage(view: WebView, host: String) {
        callbacks.onDomainBlocked(host)
        val html = BlockedPageHtml.build(host)
        view.loadDataWithBaseURL(
            SafaSafetyPolicy.INTERNAL_BLOCKED_BASE_URL,
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    fun injectMediaBlocker(view: WebView) {
        view.evaluateJavascript(MediaBlockerScripts.INJECT_MEDIA_BLOCKER_JS, null)
        ensureUrduFontLoaded(view)
    }

    /**
     * Checks via a tiny JS probe whether SafaNastaliqUrdu is already registered in this
     * document. Only transfers the base64 font payload once per document lifecycle.
     */
    private fun ensureUrduFontLoaded(view: WebView) {
        val b64 = urduFontBase64Provider?.invoke() ?: return
        if (b64.isBlank()) return
        view.evaluateJavascript(
            "(function(){return window.__safaUrduFontState||'none';})()"
        ) { state ->
            val clean = state?.trim()?.trim('"') ?: "none"
            if (clean == "none" || clean == "retry" || clean == "null") {
                view.evaluateJavascript(MediaBlockerScripts.buildUrduFontFaceLoaderJs(b64), null)
            }
        }
    }

    private fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
}

/**
 * Hardened WebChromeClient that disables fullscreen video, removes default video poster,
 * tracks loading progress, and re-applies the DOM blocker cleanly.
 */
class SafaWebChromeClient(
    private val webViewClient: SafaWebViewClient,
    private val onProgressChanged: (Int) -> Unit
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        onProgressChanged(newProgress)
        if (view != null && (newProgress == 50 || newProgress == 100)) {
            val currentUrl = view.url.orEmpty()
            if (!SafaSafetyPolicy.isInternalBlockedPage(currentUrl)) {
                webViewClient.injectMediaBlocker(view)
            }
        }
    }

    override fun getDefaultVideoPoster(): Bitmap? {
        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
        callback?.onCustomViewHidden()
    }
}
