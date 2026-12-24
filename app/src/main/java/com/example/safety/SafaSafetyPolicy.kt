package com.example.safety

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Permanent, hardcoded, non-configurable safety policy for Safa Browser.
 * Enforces zero media, visual social domain blocking, English/Urdu-only browsing,
 * and loop-free safe redirects. There are intentionally zero toggles or bypass APIs.
 */
object SafaSafetyPolicy {

    const val DEFAULT_SEARCH_BASE_URL = "https://html.duckduckgo.com/html/"
    const val INTERNAL_BLOCKED_BASE_URL = "https://safa.local/blocked"
    const val INTERNAL_HOME_LINK = "safa://home"
    const val INTERNAL_BACK_LINK = "safa://back"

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
     * Known image, video, and media CDN hostnames permanently blocked at network layer.
     */
    val BLOCKED_MEDIA_HOSTS: Set<String> = setOf(
        "googlevideo.com",
        "ytimg.com",
        "ggpht.com",
        "cdninstagram.com",
        "tiktokcdn.com",
        "tiktokv.com",
        "ibytedtos.com",
        "muscdn.com",
        "pbs.twimg.com",
        "video.twimg.com",
        "ton.twimg.com",
        "i.redd.it",
        "v.redd.it",
        "preview.redd.it",
        "external-preview.redd.it",
        "static.licdn.com",
        "media.licdn.com",
        "pinimg.com",
        "i.pinimg.com",
        "vimeocdn.com",
        "dmcdn.net",
        "jtvnw.net",
        "ttvnw.net",
        "sc-cdn.net",
        "snap-dev.net"
    )

    /**
     * File extensions for images, vector graphics, and video streams permanently blocked.
     */
    val BLOCKED_MEDIA_EXTENSIONS: Set<String> = setOf(
        ".jpg",
        ".jpeg",
        ".png",
        ".webp",
        ".gif",
        ".svg",
        ".avif",
        ".bmp",
        ".ico",
        ".heic",
        ".heif",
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
        ".3gp"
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

    private val MEDIA_FORMAT_QUERY_VALUES: Set<String> = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "svg", "avif", "bmp", "ico", "heic",
        "mp4", "webm", "m3u8", "mov", "avi", "mkv", "flv", "ogg"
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

    fun isBlockedMediaHost(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        return hostMatchesSet(host, BLOCKED_MEDIA_HOSTS)
    }

    fun containsUrduScript(text: String): Boolean {
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    }

    /**
     * Evaluates whether a network request should be permanently blocked with an empty response.
     * Blocks all blocked social domains, media CDN hosts, image/video extensions,
     * data/blob image/video URIs, and image/video-only Accept headers.
     */
    fun shouldBlockRequest(
        url: String,
        acceptHeader: String? = null,
        method: String? = null,
        isForMainFrame: Boolean = false
    ): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false

        // Always allow our internal blocked confirmation page base
        if (lower.startsWith(INTERNAL_BLOCKED_BASE_URL)) return false

        // Never block blocked social domains even on POST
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

        // Block inline data URIs for images, videos, or audio
        if (lower.startsWith("data:image/") ||
            lower.startsWith("data:video/") ||
            lower.startsWith("data:audio/")
        ) {
            return true
        }

        if (host != null && hostMatchesSet(host, BLOCKED_MEDIA_HOSTS)) {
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

        // For Facebook CDN (fbcdn.net / fbsbx.com): strictly block ALL images & videos
        // while allowing CSS/JS/font login & text UI bundles (e.g. static.*.fbcdn.net/rsrc.php/*.js)
        if (host != null && (hostMatchesSet(host, setOf("fbcdn.net", "fbsbx.com")))) {
            val isFbMediaSubdomain = host.contains("scontent") ||
                host.startsWith("video.") ||
                host.contains(".video.") ||
                host.contains("external") ||
                host.contains("emoji") ||
                host.contains("lookaside.fbsbx.com")
            val isFbMediaPath = path.contains("/v/t") ||
                path.contains("/t1.") ||
                path.contains("/t39.") ||
                path.contains("/t45.") ||
                path.contains("/t51.") ||
                path.contains("/o1/v/")
            val isStyleOrScript = path.endsWith(".css") || path.endsWith(".js") || path.endsWith(".mjs")
            if (isFbMediaSubdomain || (!isStyleOrScript && isFbMediaPath)) {
                return true
            }
        }

        if (BLOCKED_MEDIA_EXTENSIONS.any { ext -> path.endsWith(ext) }) {
            return true
        }

        // Guard against extensionless CDN URLs carrying an explicit media format query param
        val query = parsedUri?.rawQuery
        if (!query.isNullOrEmpty()) {
            val params = parseQueryParams(query)
            val formatValue = params["format"] ?: params["fm"] ?: params["ext"]
            if (formatValue != null && formatValue.lowercase(Locale.ROOT) in MEDIA_FORMAT_QUERY_VALUES) {
                return true
            }
            if (params["tbm"] == "isch" || params["tbm"] == "vid" || params["udm"] == "2") {
                return true
            }
        }

        // Block explicit image/video sub-resource fetches when browser declares media Accept header
        if (!safeAcceptHeader.isNullOrBlank()) {
            val acceptLower = safeAcceptHeader.lowercase(Locale.ROOT)
            val requestsHtml = acceptLower.contains("text/html") || acceptLower.contains("application/xhtml")
            if (!requestsHtml && (acceptLower.startsWith("image/") || acceptLower.startsWith("video/") || acceptLower.startsWith("audio/"))) {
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
            return DEFAULT_SEARCH_BASE_URL + "?kp=1&kl=us-en"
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
                (pathLower == "/search" && queryTerm.isNotBlank() && (currentHl == null || currentLr == null))

            if (!isMediaPath && !hasMediaParam && !needsLangFix) return null

            val targetUrl = if (queryTerm.isNotBlank()) {
                val hl = if (isUrduQuery) "ur" else "en"
                "https://www.google.com/search?q=${encodeQuery(queryTerm)}&safe=active&udm=14&hl=$hl&lr=lang_en%7Clang_ur"
            } else {
                DEFAULT_SEARCH_BASE_URL + "?kp=1&kl=us-en"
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
                "$DEFAULT_SEARCH_BASE_URL?kp=1&kl=us-en"
            }
            return if (normalizeComparable(targetUrl) != normalizeComparable(rawUrl)) targetUrl else null
        }

        // Other search engines (Bing, Yahoo, Brave): redirect media searches to DuckDuckGo HTML EN/UR
        if (!isMediaPath && !hasMediaParam) return null
        val targetUrl = if (queryTerm.isNotBlank()) {
            buildSearchUrl(queryTerm)
        } else {
            "$DEFAULT_SEARCH_BASE_URL?kp=1&kl=us-en"
        }
        return if (normalizeComparable(targetUrl) != normalizeComparable(rawUrl)) targetUrl else null
    }

    /**
     * Converts raw address-bar text into a safe HTTPS URL or DuckDuckGo HTML text-only EN/UR search.
     */
    fun resolveUserInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "$DEFAULT_SEARCH_BASE_URL?kp=1&kl=us-en"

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
        if (cleanQuery.isEmpty()) return "$DEFAULT_SEARCH_BASE_URL?kp=1&kl=us-en"
        val region = if (containsUrduScript(cleanQuery)) "pk-en" else "us-en"
        return "$DEFAULT_SEARCH_BASE_URL?q=${encodeQuery(cleanQuery)}&kp=1&kl=$region"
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
