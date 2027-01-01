package com.example.safety

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Permanent, hardcoded, non-configurable safety policy for Safa Browser.
 * Enforces 100% video/audio & visual social domain blocking, routes all static
 * images through on-device ML Kit human-photo screening (fail-closed), enforces
 * English/Urdu-only browsing, and performs loop-free safe redirects.
 * There are intentionally zero toggles or bypass APIs.
 */
object SafaSafetyPolicy {

    const val DEFAULT_SEARCH_BASE_URL = "https://www.google.com/search"
    const val DEFAULT_SEARCH_HOME_URL = "https://www.google.com/?safe=active&hl=en"
    const val INTERNAL_BLOCKED_BASE_URL = "https://safa.local/blocked"
    const val INTERNAL_URDU_FONT_URL = "https://safa.local/fonts/noto_nastaliq_urdu.ttf"
    const val INTERNAL_HOME_LINK = "safa://home"
    const val INTERNAL_BACK_LINK = "safa://back"
    const val MAX_INLINE_DATA_IMAGE_LENGTH = 512
    const val MAX_INLINE_SVG_DATA_URI_LENGTH = 16_384

    /**
     * Request headers sent on every navigation to enforce English & Urdu ONLY.
     */
    const val ACCEPT_LANGUAGE_HEADER = "en-US,en;q=0.9,ur-PK;q=0.8,ur;q=0.7"
    val SAFE_REQUEST_HEADERS: Map<String, String> = mapOf(
        "Accept-Language" to ACCEPT_LANGUAGE_HEADER
    )

    private val ALLOWED_GOOGLE_HL = setOf("en", "en-us", "en-gb", "ur", "ur-pk")
    private val ALLOWED_DDG_KL = setOf("us-en", "uk-en", "pk-en")
    private val ALLOWED_WIKI_LANGS = setOf("en", "simple", "ur", "meta", "commons")

    /**
     * Permanently blocked visual and video social media domains.
     * Subdomains are automatically matched as well.
     */
    val BLOCKED_DOMAINS: Set<String> = setOf(
        "youtube.com",
        "youtu.be",
        "m.youtube.com",
        "music.youtube.com",
        "studio.youtube.com",
        "youtube-nocookie.com",
        "instagram.com",
        "tiktok.com",
        "vm.tiktok.com",
        "vt.tiktok.com",
        "snapchat.com",
        "pinterest.com",
        "pin.it",
        "vimeo.com",
        "dailymotion.com",
        "twitch.tv",
        "likee.video"
    )

    /**
     * Video/streaming CDN hostnames permanently blocked at the network layer.
     */
    val BLOCKED_VIDEO_HOSTS: Set<String> = setOf(
        "googlevideo.com",
        "video.twimg.com",
        "v.redd.it",
        "tiktokcdn.com",
        "tiktokv.com",
        "ibytedtos.com",
        "muscdn.com",
        "vimeocdn.com",
        "dmcdn.net",
        "jtvnw.net",
        "ttvnw.net",
        "sc-cdn.net",
        "snap-dev.net"
    )

    /**
     * Image CDN hostnames whose static images MUST pass through on-device ML Kit screening.
     * (Videos served from any of these hosts are still permanently blocked.)
     */
    val IMAGE_SCAN_HOSTS: Set<String> = setOf(
        "ytimg.com",
        "ggpht.com",
        "cdninstagram.com",
        "pbs.twimg.com",
        "ton.twimg.com",
        "i.redd.it",
        "preview.redd.it",
        "external-preview.redd.it",
        "static.licdn.com",
        "media.licdn.com",
        "pinimg.com",
        "i.pinimg.com"
    )

    /**
     * Video and audio file extensions permanently blocked at the network layer.
     */
    val BLOCKED_VIDEO_EXTENSIONS: Set<String> = setOf(
        ".mp4",
        ".webm",
        ".m3u8",
        ".ts",
        ".m4s",
        ".mov",
        ".avi",
        ".mkv",
        ".flv",
        ".ogg",
        ".ogv",
        ".mpeg",
        ".mpg",
        ".3gp",
        ".mp3",
        ".wav",
        ".aac",
        ".m4a"
    )

    /**
     * Static raster image extensions intercepted and scanned on-device for humans/faces.
     */
    val STATIC_IMAGE_EXTENSIONS: Set<String> = setOf(
        ".jpg",
        ".jpeg",
        ".png",
        ".webp",
        ".gif",
        ".avif",
        ".bmp",
        ".heic",
        ".heif"
    )

    private val SEARCH_MEDIA_PARAM_VALUES: Map<String, Set<String>> = mapOf(
        "tbm" to setOf("isch", "vid", "shop", "nws"),
        "udm" to setOf("2", "7", "28", "39"),
        "ia" to setOf("images", "videos", "shortvideos", "products", "shopping"),
        "iax" to setOf("images", "videos", "shopping"),
        "type" to setOf("image", "images", "video", "videos"),
        "view" to setOf("images", "videos")
    )

    private val SEARCH_MEDIA_PARAM_KEYS: Set<String> = setOf(
        "tbm",
        "udm",
        "ia",
        "iax",
        "iai",
        "source"
    )

    private val SEARCH_ENGINE_HOSTS: Set<String> = setOf(
        "google.com",
        "duckduckgo.com",
        "bing.com",
        "search.yahoo.com",
        "search.brave.com"
    )

    private val VIDEO_FORMAT_QUERY_VALUES: Set<String> = setOf(
        "mp4", "webm", "m3u8", "mov", "avi", "mkv", "flv", "ogg", "ogv", "3gp", "m4s", "mp3", "wav"
    )

    private val IMAGE_FORMAT_QUERY_VALUES: Set<String> = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "heic", "heif"
    )

    fun extractHost(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return try {
            URI(candidate).host?.lowercase(Locale.ROOT)?.trimEnd('.')
        } catch (_: Exception) {
            null
        }
    }

    private fun hostMatchesSet(host: String, domains: Set<String>): Boolean {
        val normalized = host.lowercase(Locale.ROOT).trimEnd('.')
        return domains.any { blocked ->
            normalized == blocked || normalized.endsWith(".$blocked")
        }
    }

    fun isAllowedWebScheme(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    fun isInternalBlockedPage(url: String?): Boolean {
        return url != null && url.startsWith(INTERNAL_BLOCKED_BASE_URL, ignoreCase = true)
    }

    fun isBlockedDomain(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        return hostMatchesSet(host, BLOCKED_DOMAINS)
    }

    fun getMatchedBlockedDomain(urlOrHost: String): String? {
        val host = extractHost(urlOrHost) ?: return null
        return BLOCKED_DOMAINS.firstOrNull { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
    }

    fun isBlockedVideoHost(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        return hostMatchesSet(host, BLOCKED_VIDEO_HOSTS)
    }

    fun isImageScanHost(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        return hostMatchesSet(host, IMAGE_SCAN_HOSTS)
    }

    fun containsUrduScript(text: String): Boolean {
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    }

    /**
     * Allows pure vector SVG icons (e.g. Like/Comment/Share UI icons) encoded as inline
     * data:image/svg+xml URIs while strictly rejecting any embedded raster photos.
     */
    fun isSafeInlineSvgDataUri(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase(Locale.ROOT)
        if (!lower.startsWith("data:image/svg+xml") || lower.length > MAX_INLINE_SVG_DATA_URI_LENGTH) {
            return false
        }
        val payload = lower.substringAfter(',', "")
        if (payload.isEmpty()) return false
        return !payload.contains("<image") &&
            !payload.contains("%3cimage") &&
            !payload.contains("data:image/") &&
            !payload.contains("data%3aimage")
    }

    /**
     * Matches Facebook's immutable static UI asset bundle (icons, sprites, buttons) on
     * static.*.fbcdn.net/rsrc.php/ — never user-uploaded photos (scontent.*, external.*, lookaside.*).
     */
    fun isFacebookStaticUiResource(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase(Locale.ROOT)
        val host = extractHost(lower) ?: return false
        val isStaticFbHost = host == "static.fbcdn.net" ||
            (host.startsWith("static.") && host.endsWith(".fbcdn.net"))
        if (!isStaticFbHost) return false
        val path = try {
            URI(lower).path ?: lower.substringBefore('?').substringBefore('#')
        } catch (_: Exception) {
            lower.substringBefore('?').substringBefore('#')
        }
        return path.startsWith("/rsrc.php/")
    }

    /**
     * Evaluates whether a network request MUST be permanently blocked with an empty response.
     * Permanently blocks visual/video social domains, video/audio CDNs, video/audio extensions,
     * video/audio data URIs, large inline data:image/ URIs, media search tabs, and video/audio Accept headers.
     */
    fun shouldBlockRequest(
        url: String,
        acceptHeader: String? = null,
        method: String? = null,
        isForMainFrame: Boolean = false
    ): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false

        // Always allow our internal blocked confirmation page and bundled Nastaliq font
        if (lower.startsWith(INTERNAL_BLOCKED_BASE_URL) || lower == INTERNAL_URDU_FONT_URL) return false

        // Always block blocked social domains even on POST
        val host = extractHost(lower)
        if (host != null && hostMatchesSet(host, BLOCKED_DOMAINS)) {
            return true
        }

        // Never intercept form submissions / auth / login API requests (POST, PUT, PATCH, DELETE)
        // to non-blocked domains so logins (e.g. Facebook password verification) work properly
        if (!method.isNullOrBlank()) {
            val upperMethod = method.uppercase(Locale.ROOT)
            if (upperMethod != "GET" && upperMethod != "HEAD") {
                return false
            }
        }

        // Permanently block inline video/audio data URIs and large unscreened raster data:image/ URIs
        // while allowing safe pure-vector inline SVG UI icons (no embedded raster images).
        if (lower.startsWith("data:video/") || lower.startsWith("data:audio/")) {
            return true
        }
        if (lower.startsWith("data:image/") &&
            lower.length > MAX_INLINE_DATA_IMAGE_LENGTH &&
            !isSafeInlineSvgDataUri(lower)
        ) {
            return true
        }

        if (host != null && hostMatchesSet(host, BLOCKED_VIDEO_HOSTS)) {
            return true
        }

        // Do not reject normal main-frame HTML page navigations due to Accept header quirks
        val safeAcceptHeader = if (isForMainFrame) null else acceptHeader

        // Parse path and query safely
        val parsedUri = try {
            URI(lower)
        } catch (_: Exception) {
            null
        }
        val path = (parsedUri?.path ?: lower.substringBefore('?').substringBefore('#'))

        // For Facebook CDN (fbcdn.net / fbsbx.com): ALWAYS block video subdomains/paths
        if (host != null && hostMatchesSet(host, setOf("fbcdn.net", "fbsbx.com"))) {
            val isFbVideoSubdomain = host.startsWith("video.") || host.contains(".video.")
            val isFbVideoPath = path.contains("/o1/v/")
            if (isFbVideoSubdomain || isFbVideoPath) {
                return true
            }
        }

        if (BLOCKED_VIDEO_EXTENSIONS.any { ext -> path.endsWith(ext) }) {
            return true
        }

        // Guard against extensionless CDN URLs carrying an explicit video/audio format query param
        val query = parsedUri?.rawQuery
        if (!query.isNullOrEmpty()) {
            val params = parseQueryParams(query)
            val formatValue = params["format"] ?: params["fm"] ?: params["ext"]
            if (formatValue != null && formatValue.lowercase(Locale.ROOT) in VIDEO_FORMAT_QUERY_VALUES) {
                return true
            }
            if (params["tbm"] == "isch" || params["tbm"] == "vid" || params["udm"] == "2") {
                return true
            }
        }

        // Block explicit video/audio sub-resource fetches when browser declares video/audio Accept header
        if (!safeAcceptHeader.isNullOrBlank()) {
            val acceptLower = safeAcceptHeader.lowercase(Locale.ROOT)
            val requestsHtml = acceptLower.contains("text/html") || acceptLower.contains("application/xhtml")
            if (!requestsHtml && (acceptLower.startsWith("video/") || acceptLower.startsWith("audio/"))) {
                return true
            }
        }

        return false
    }

    /**
     * Evaluates whether a request is a candidate static image that MUST be fetched
     * and scanned by on-device ML Kit before any pixel is allowed into WebView.
     */
    fun shouldScanImageRequest(
        url: String,
        acceptHeader: String? = null,
        method: String? = null,
        isForMainFrame: Boolean = false
    ): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty() || isForMainFrame) return false
        if (!isAllowedWebScheme(lower)) return false
        if (shouldBlockRequest(url, acceptHeader, method, isForMainFrame)) return false

        if (!method.isNullOrBlank()) {
            val upperMethod = method.uppercase(Locale.ROOT)
            if (upperMethod != "GET" && upperMethod != "HEAD") {
                return false
            }
        }

        val host = extractHost(lower)
        val parsedUri = try {
            URI(lower)
        } catch (_: Exception) {
            null
        }
        val path = (parsedUri?.path ?: lower.substringBefore('?').substringBefore('#'))

        // Never intercept CSS/JS/font/JSON bundles or tiny .ico favicons
        if (path.endsWith(".css") ||
            path.endsWith(".js") ||
            path.endsWith(".mjs") ||
            path.endsWith(".json") ||
            path.endsWith(".map") ||
            path.endsWith(".woff") ||
            path.endsWith(".woff2") ||
            path.endsWith(".ttf") ||
            path.endsWith(".ico")
        ) {
            return false
        }

        // Never intercept SPA pagination/GraphQL/beacon endpoints as images
        if (path.contains("/graphql") || path.contains("/ajax/bz") || path.contains("/a/bz")) {
            return false
        }

        // Scan known image CDN hosts
        if (host != null && hostMatchesSet(host, IMAGE_SCAN_HOSTS)) {
            return true
        }

        // Scan Facebook static image subdomains/paths (while login JS/CSS already returned false above)
        if (host != null && hostMatchesSet(host, setOf("fbcdn.net", "fbsbx.com"))) {
            val isFbImageSubdomain = host.contains("scontent") ||
                host.contains("external") ||
                host.contains("lookaside.fbsbx.com")
            val isFbImagePath = path.contains("/v/t") ||
                path.contains("/t1.") ||
                path.contains("/t39.") ||
                path.contains("/t45.") ||
                path.contains("/t51.")
            if (isFbImageSubdomain || isFbImagePath) {
                return true
            }
        }

        if (STATIC_IMAGE_EXTENSIONS.any { ext -> path.endsWith(ext) }) {
            return true
        }

        val query = parsedUri?.rawQuery
        if (!query.isNullOrEmpty()) {
            val params = parseQueryParams(query)
            val formatValue = params["format"] ?: params["fm"] ?: params["ext"]
            if (formatValue != null && formatValue.lowercase(Locale.ROOT) in IMAGE_FORMAT_QUERY_VALUES) {
                return true
            }
        }

        // Scan sub-resource fetches declaring image/* Accept header (except pure vector .svg icons)
        if (!acceptHeader.isNullOrBlank()) {
            val acceptLower = acceptHeader.lowercase(Locale.ROOT)
            val requestsHtml = acceptLower.contains("text/html") || acceptLower.contains("application/xhtml")
            if (!requestsHtml && acceptLower.startsWith("image/") && !path.endsWith(".svg")) {
                return true
            }
        }

        return false
    }

    /**
     * Checks if a URL needs redirection to:
     * 1) Escape EU/German Google consent walls (`consent.google.com?continue=...`) so pages never freeze.
     * 2) Redirect image/video/shopping search tabs back to text-only web search.
     * 3) Enforce English & Urdu ONLY on search engines and Wikipedia (no German, French, etc.).
     *
     * Returns null when the URL is already clean (preventing redirect loops).
     */
    fun redirectSearchMediaToTextOnly(rawUrl: String): String? {
        val uri = try {
            URI(rawUrl.trim())
        } catch (_: Exception) {
            return null
        }

        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        val pathLower = (uri.path ?: "").lowercase(Locale.ROOT)
        val params = parseQueryParams(uri.rawQuery)

        // 1) Bypass consent.google.com interstitial so browsing never gets stuck on a foreign consent screen
        if (host == "consent.google.com" || host.endsWith(".consent.google.com")) {
            val continueUrl = params["continue"]
            if (!continueUrl.isNullOrBlank() && isAllowedWebScheme(continueUrl)) {
                val safeTarget = redirectSearchMediaToTextOnly(continueUrl) ?: continueUrl
                return if (safeTarget != rawUrl) safeTarget else null
            }
            return DEFAULT_SEARCH_HOME_URL
        }

        // 2) Keep Wikipedia strictly in English or Urdu (never German, French, etc.)
        if (host.endsWith(".wikipedia.org")) {
            val subdomain = host.removeSuffix(".wikipedia.org").substringBefore('.')
            if (subdomain.isNotEmpty() && subdomain !in ALLOWED_WIKI_LANGS && subdomain != "www" && subdomain != "m") {
                val targetPath = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
                val targetQuery = uri.rawQuery?.let { "?$it" } ?: ""
                return "https://en.m.wikipedia.org$targetPath$targetQuery"
            }
            return null
        }

        // 3) Guard search engines: text-only + English/Urdu ONLY
        val isGoogleHost = host == "google.com" || host.endsWith(".google.com") ||
            host.startsWith("www.google.") || host.startsWith("google.")
        val isDuckHost = host == "duckduckgo.com" || host.endsWith(".duckduckgo.com")
        val isOtherSearchHost = hostMatchesSet(host, SEARCH_ENGINE_HOSTS) && !isGoogleHost && !isDuckHost

        if (!isGoogleHost && !isDuckHost && !isOtherSearchHost) return null

        val isMediaPath = pathLower.contains("/images/search") ||
            pathLower.contains("/videos/search") ||
            pathLower.contains("/imghp") ||
            pathLower.contains("/videohp") ||
            pathLower.contains("/shopping")

        val hasMediaParam = params.any { (key, value) ->
            val lowerKey = key.lowercase(Locale.ROOT)
            val lowerVal = value.lowercase(Locale.ROOT)
            val forbiddenValues = SEARCH_MEDIA_PARAM_VALUES[lowerKey]
            (forbiddenValues != null && lowerVal in forbiddenValues) ||
                (lowerKey == "source" && lowerVal == "lnms" && params.containsKey("tbm")) ||
                (lowerKey == "iax" && lowerVal.isNotEmpty()) ||
                (lowerKey == "iai" && lowerVal.isNotEmpty())
        }

        val queryTerm = params["q"] ?: params["query"] ?: params["p"] ?: ""
        val isUrduQuery = containsUrduScript(queryTerm)

        if (isGoogleHost) {
            val currentHl = params["hl"]?.lowercase(Locale.ROOT)
            val currentLr = params["lr"]?.lowercase(Locale.ROOT)
            val isForeignGoogleDomain = host.startsWith("www.google.") && !host.endsWith(".google.com") && !host.endsWith(".google.com.pk")
            val needsLangFix = (currentHl != null && currentHl !in ALLOWED_GOOGLE_HL) ||
                isForeignGoogleDomain ||
                (pathLower == "/search" && queryTerm.isNotBlank() && (currentHl == null || currentLr == null || params["safe"] != "active"))

            if (!isMediaPath && !hasMediaParam && !needsLangFix) return null

            val targetUrl = if (queryTerm.isNotBlank()) {
                buildSearchUrl(queryTerm)
            } else {
                DEFAULT_SEARCH_HOME_URL
            }
            return if (normalizeComparable(targetUrl) != normalizeComparable(rawUrl)) targetUrl else null
        }

        if (isDuckHost) {
            val currentKl = params["kl"]?.lowercase(Locale.ROOT)
            val needsKlFix = currentKl != null && currentKl !in ALLOWED_DDG_KL
            if (!isMediaPath && !hasMediaParam && !needsKlFix) return null

            val targetUrl = if (queryTerm.isNotBlank()) {
                buildSearchUrl(queryTerm)
            } else {
                DEFAULT_SEARCH_HOME_URL
            }
            return if (normalizeComparable(targetUrl) != normalizeComparable(rawUrl)) targetUrl else null
        }

        // Other search engines (Bing, Yahoo, Brave): redirect media searches to Google SafeSearch EN/UR
        if (!isMediaPath && !hasMediaParam) return null
        val targetUrl = if (queryTerm.isNotBlank()) {
            buildSearchUrl(queryTerm)
        } else {
            DEFAULT_SEARCH_HOME_URL
        }
        return if (normalizeComparable(targetUrl) != normalizeComparable(rawUrl)) targetUrl else null
    }

    /**
     * Converts raw address-bar text into a safe HTTPS URL or Google SafeSearch text-only EN/UR search.
     */
    fun resolveUserInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return DEFAULT_SEARCH_HOME_URL

        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return redirectSearchMediaToTextOnly(trimmed) ?: trimmed
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            val upgraded = "https://" + trimmed.substring(7)
            return redirectSearchMediaToTextOnly(upgraded) ?: upgraded
        }

        val hasWhitespace = trimmed.any { it.isWhitespace() }
        val looksLikeHost = !hasWhitespace &&
            trimmed.contains('.') &&
            !trimmed.contains(':') &&
            !trimmed.startsWith(".") &&
            !trimmed.endsWith(".")

        if (looksLikeHost) {
            val candidate = "https://$trimmed"
            return redirectSearchMediaToTextOnly(candidate) ?: candidate
        }

        return buildSearchUrl(trimmed)
    }

    fun buildSearchUrl(query: String): String {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return DEFAULT_SEARCH_HOME_URL
        val hl = if (containsUrduScript(cleanQuery)) "ur" else "en"
        return "$DEFAULT_SEARCH_BASE_URL?q=${encodeQuery(cleanQuery)}&safe=active&udm=14&hl=$hl&lr=lang_en%7Clang_ur"
    }

    fun formatDisplayHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        if (isInternalBlockedPage(url)) return "Blocked site"
        val host = extractHost(url) ?: return url
        return host.removePrefix("www.")
    }

    private fun normalizeComparable(url: String): String =
        url.trim().lowercase(Locale.ROOT).replace("%7c", "|")

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isNotBlank()) {
                val idx = pair.indexOf('=')
                if (idx >= 0) {
                    val key = decodeQuery(pair.substring(0, idx))
                    val value = decodeQuery(pair.substring(idx + 1))
                    result[key] = value
                } else {
                    result[decodeQuery(pair)] = ""
                }
            }
        }
        return result
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decodeQuery(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    fun stripMediaSearchKeysForTest(params: Map<String, String>): Map<String, String> =
        params.filterKeys { it.lowercase(Locale.ROOT) !in SEARCH_MEDIA_PARAM_KEYS }
}
