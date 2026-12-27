package com.example.browser

import android.content.Context
import com.example.safety.SafaSafetyPolicy
import java.net.URI
import java.util.Locale

data class SavedBookmark(
    val url: String,
    val title: String,
    val host: String,
    val savedAt: Long
)

data class VisitedSite(
    val hostKey: String,
    val url: String,
    val title: String,
    val host: String,
    val visitCount: Int,
    val lastVisitedAt: Long
)

/**
 * Pure JVM helper for normalizing, deduplicating, sorting, and serializing
 * bookmarks and most-visited sites. Separated from SharedPreferences for unit testing.
 */
object BrowserDataSerializer {

    const val MAX_BOOKMARKS = 100
    const val MAX_VISITED_SITES = 30
    const val HOME_MOST_VISITED_LIMIT = 6
    const val HOME_BOOKMARKS_LIMIT = 6

    private val IGNORED_VISIT_PATH_FRAGMENTS = listOf(
        "/login",
        "/signin",
        "/signup",
        "/register",
        "/r.php",
        "/checkpoint",
        "/two_step",
        "/recover",
        "/confirm",
        "/verify"
    )

    fun normalizeBookmarkUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().substringBefore('#')
        if (trimmed.length > 8 && trimmed.endsWith("/")) {
            return trimmed.trimEnd('/')
        }
        return trimmed
    }

    fun isBookmarkableUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        if (!SafaSafetyPolicy.isAllowedWebScheme(rawUrl)) return false
        if (SafaSafetyPolicy.isInternalBlockedPage(rawUrl)) return false
        if (SafaSafetyPolicy.isBlockedDomain(rawUrl)) return false
        return true
    }

    fun toggleBookmark(
        existing: List<SavedBookmark>,
        rawUrl: String,
        rawTitle: String,
        nowMs: Long
    ): List<SavedBookmark> {
        if (!isBookmarkableUrl(rawUrl)) return existing
        val normalized = normalizeBookmarkUrl(rawUrl)
        val alreadyExists = existing.any { normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true) }
        return if (alreadyExists) {
            existing.filterNot { normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true) }
        } else {
            val host = SafaSafetyPolicy.formatDisplayHost(rawUrl)
            val title = rawTitle.trim().take(80).ifBlank { host.ifBlank { rawUrl } }
            val added = SavedBookmark(
                url = rawUrl.trim(),
                title = title,
                host = host,
                savedAt = nowMs
            )
            (listOf(added) + existing).take(MAX_BOOKMARKS)
        }
    }

    fun isBookmarked(existing: List<SavedBookmark>, rawUrl: String?): Boolean {
        if (!isBookmarkableUrl(rawUrl)) return false
        val normalized = normalizeBookmarkUrl(rawUrl.orEmpty())
        return existing.any { normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true) }
    }

    fun removeBookmark(existing: List<SavedBookmark>, rawUrl: String): List<SavedBookmark> {
        val normalized = normalizeBookmarkUrl(rawUrl)
        return existing.filterNot { normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true) }
    }

    /**
     * Produces a canonical host key that groups mobile/desktop variants together
     * (e.g. m.facebook.com and www.facebook.com -> facebook.com; en.m.wikipedia.org -> en.wikipedia.org).
     */
    fun canonicalVisitHostKey(rawUrl: String): String? {
        val host = SafaSafetyPolicy.extractHost(rawUrl) ?: return null
        return host
            .lowercase(Locale.ROOT)
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mbasic.")
            .replace(".m.wikipedia.org", ".wikipedia.org")
            .replace(".m.wikibooks.org", ".wikibooks.org")
    }

    fun recordVisit(
        existing: List<VisitedSite>,
        rawUrl: String,
        rawTitle: String,
        nowMs: Long
    ): List<VisitedSite> {
        if (!isBookmarkableUrl(rawUrl)) return existing
        val host = SafaSafetyPolicy.extractHost(rawUrl) ?: return existing
        if (host.contains("consent.google.com")) return existing

        val pathLower = try {
            (URI(rawUrl.trim()).path ?: "").lowercase(Locale.ROOT)
        } catch (_: Exception) {
            ""
        }
        // Skip noisy auth/login redirects and blank DuckDuckGo homepage
        if (IGNORED_VISIT_PATH_FRAGMENTS.any { pathLower.contains(it) }) {
            return existing
        }

        val hostKey = canonicalVisitHostKey(rawUrl) ?: return existing
        val displayHost = host.removePrefix("www.")
        val cleanTitle = cleanSiteTitle(rawTitle, displayHost)

        val current = existing.firstOrNull { it.hostKey == hostKey }
        val updatedEntry = if (current != null) {
            current.copy(
                url = cleanLandingUrl(rawUrl, current.url, pathLower),
                title = if (cleanTitle.isNotBlank() && cleanTitle != displayHost) cleanTitle else current.title,
                host = displayHost,
                visitCount = current.visitCount + 1,
                lastVisitedAt = nowMs
            )
        } else {
            VisitedSite(
                hostKey = hostKey,
                url = cleanLandingUrl(rawUrl, rawUrl.trim(), pathLower),
                title = cleanTitle,
                host = displayHost,
                visitCount = 1,
                lastVisitedAt = nowMs
            )
        }

        return (listOf(updatedEntry) + existing.filterNot { it.hostKey == hostKey })
            .sortedWith(compareByDescending<VisitedSite> { it.visitCount }.thenByDescending { it.lastVisitedAt })
            .take(MAX_VISITED_SITES)
    }

    private fun cleanLandingUrl(rawUrl: String, fallback: String, pathLower: String): String {
        val trimmed = rawUrl.trim().substringBefore('#')
        // For Google or DuckDuckGo search result pages, store the clean SafeSearch root
        if (trimmed.contains("google.", ignoreCase = true) && pathLower.startsWith("/search")) {
            return SafaSafetyPolicy.DEFAULT_SEARCH_HOME_URL
        }
        if (trimmed.contains("duckduckgo.com", ignoreCase = true)) {
            return "https://html.duckduckgo.com/html/?kp=1&kl=us-en"
        }
        // If it's a clean root path, prefer it over deep query-heavy pages
        return if (pathLower.isEmpty() || pathLower == "/") {
            val host = SafaSafetyPolicy.extractHost(trimmed) ?: return fallback
            "https://$host"
        } else {
            trimmed
        }
    }

    private fun cleanSiteTitle(rawTitle: String, displayHost: String): String {
        val cleaned = rawTitle.trim().take(50)
        if (cleaned.isBlank() || cleaned.startsWith("http", ignoreCase = true)) {
            return displayHost
        }
        return cleaned
    }

    fun removeVisited(existing: List<VisitedSite>, hostKey: String): List<VisitedSite> {
        return existing.filterNot { it.hostKey == hostKey }
    }

    fun badgeFromTitleOrHost(title: String, host: String): String {
        val source = host.removePrefix("www.").removePrefix("m.").ifBlank { title }.trim()
        return source.take(2).uppercase(Locale.ROOT).ifBlank { "W" }
    }

    fun serializeBookmarks(items: List<SavedBookmark>): String = buildString {
        append('[')
        items.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append('{')
            append("\"url\":"); append(escapeJsonString(item.url)); append(',')
            append("\"title\":"); append(escapeJsonString(item.title)); append(',')
            append("\"host\":"); append(escapeJsonString(item.host)); append(',')
            append("\"savedAt\":"); append(item.savedAt)
            append('}')
        }
        append(']')
    }

    fun parseBookmarks(json: String?): List<SavedBookmark> {
        if (json.isNullOrBlank()) return emptyList()
        return parseJsonObjectList(json).mapNotNull { obj ->
            val url = (obj["url"] ?: "").trim()
            if (!isBookmarkableUrl(url)) return@mapNotNull null
            val host = obj["host"]?.takeIf { it.isNotBlank() } ?: SafaSafetyPolicy.formatDisplayHost(url)
            val title = obj["title"]?.takeIf { it.isNotBlank() } ?: host
            SavedBookmark(
                url = url,
                title = title,
                host = host,
                savedAt = obj["savedAt"]?.toLongOrNull() ?: 0L
            )
        }
    }

    fun serializeVisited(items: List<VisitedSite>): String = buildString {
        append('[')
        items.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append('{')
            append("\"hostKey\":"); append(escapeJsonString(item.hostKey)); append(',')
            append("\"url\":"); append(escapeJsonString(item.url)); append(',')
            append("\"title\":"); append(escapeJsonString(item.title)); append(',')
            append("\"host\":"); append(escapeJsonString(item.host)); append(',')
            append("\"visitCount\":"); append(item.visitCount); append(',')
            append("\"lastVisitedAt\":"); append(item.lastVisitedAt)
            append('}')
        }
        append(']')
    }

    fun parseVisited(json: String?): List<VisitedSite> {
        if (json.isNullOrBlank()) return emptyList()
        return parseJsonObjectList(json).mapNotNull { obj ->
            val url = (obj["url"] ?: "").trim()
            if (!isBookmarkableUrl(url)) return@mapNotNull null
            val host = obj["host"]?.takeIf { it.isNotBlank() } ?: SafaSafetyPolicy.formatDisplayHost(url)
            val hostKey = obj["hostKey"]?.takeIf { it.isNotBlank() } ?: canonicalVisitHostKey(url) ?: return@mapNotNull null
            VisitedSite(
                hostKey = hostKey,
                url = url,
                title = obj["title"]?.takeIf { it.isNotBlank() } ?: host,
                host = host,
                visitCount = (obj["visitCount"]?.toIntOrNull() ?: 1).coerceAtLeast(1),
                lastVisitedAt = obj["lastVisitedAt"]?.toLongOrNull() ?: 0L
            )
        }.sortedWith(compareByDescending<VisitedSite> { it.visitCount }.thenByDescending { it.lastVisitedAt })
    }

    internal fun escapeJsonString(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    internal fun parseJsonObjectList(json: String): List<Map<String, String>> {
        return try {
            val parser = SimpleJsonParser(json)
            parser.parseArrayOfFlatObjects()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private class SimpleJsonParser(private val input: String) {
        private var pos = 0

        fun parseArrayOfFlatObjects(): List<Map<String, String>> {
            val result = mutableListOf<Map<String, String>>()
            skipWhitespace()
            if (pos >= input.length || input[pos] != '[') return emptyList()
            pos++ // '['
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') return emptyList()

            while (pos < input.length) {
                skipWhitespace()
                if (pos >= input.length || input[pos] != '{') break
                result.add(parseObject())
                skipWhitespace()
                if (pos >= input.length) break
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        break
                    }
                    else -> break
                }
            }
            return result
        }

        private fun parseObject(): Map<String, String> {
            val map = mutableMapOf<String, String>()
            pos++ // '{'
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                if (pos >= input.length || input[pos] != '"') break
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') break
                pos++ // ':'
                skipWhitespace()
                val value = if (pos < input.length && input[pos] == '"') {
                    parseString()
                } else {
                    parsePrimitive()
                }
                map[key] = value
                skipWhitespace()
                if (pos >= input.length) break
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        break
                    }
                    else -> break
                }
            }
            return map
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\' && pos < input.length) {
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (pos + 4 <= input.length) {
                            val hex = input.substring(pos, pos + 4)
                            pos += 4
                            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parsePrimitive(): String {
            val start = pos
            while (pos < input.length) {
                val ch = input[pos]
                if (ch == ',' || ch == '}' || ch.isWhitespace()) break
                pos++
            }
            return input.substring(start, pos)
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }
    }
}

/**
 * Lightweight on-device persistence for bookmarks and most-visited sites using SharedPreferences.
 */
class BrowserStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadBookmarks(): List<SavedBookmark> {
        return BrowserDataSerializer.parseBookmarks(prefs.getString(KEY_BOOKMARKS, null))
    }

    fun saveBookmarks(items: List<SavedBookmark>) {
        prefs.edit().putString(KEY_BOOKMARKS, BrowserDataSerializer.serializeBookmarks(items)).apply()
    }

    fun loadMostVisited(): List<VisitedSite> {
        return BrowserDataSerializer.parseVisited(prefs.getString(KEY_MOST_VISITED, null))
    }

    fun saveMostVisited(items: List<VisitedSite>) {
        prefs.edit().putString(KEY_MOST_VISITED, BrowserDataSerializer.serializeVisited(items)).apply()
    }

    fun loadDownloads(): List<DownloadRecord> {
        return DownloadPolicyHelper.parseDownloads(prefs.getString(KEY_DOWNLOADS, null))
    }

    fun saveDownloads(items: List<DownloadRecord>) {
        prefs.edit().putString(KEY_DOWNLOADS, DownloadPolicyHelper.serializeDownloads(items)).apply()
    }

    fun loadHomeShortcuts(): List<HomeShortcutItem> {
        return DownloadPolicyHelper.parseShortcuts(prefs.getString(KEY_SHORTCUTS, null))
    }

    fun saveHomeShortcuts(items: List<HomeShortcutItem>) {
        prefs.edit().putString(KEY_SHORTCUTS, DownloadPolicyHelper.serializeShortcuts(items)).apply()
    }

    fun loadThemeKey(): String? {
        return prefs.getString(KEY_THEME, null)
    }

    fun saveThemeKey(themeKey: String) {
        prefs.edit().putString(KEY_THEME, themeKey).apply()
    }

    companion object {
        private const val PREFS_NAME = "safa_browser_data"
        private const val KEY_BOOKMARKS = "saved_bookmarks_json"
        private const val KEY_MOST_VISITED = "most_visited_json"
        private const val KEY_DOWNLOADS = "downloads_history_json"
        private const val KEY_SHORTCUTS = "home_shortcuts_json"
        private const val KEY_THEME = "appearance_theme_key"
    }
}
