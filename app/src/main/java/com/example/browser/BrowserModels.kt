package com.example.browser

import org.json.JSONArray
import org.json.JSONObject

data class ReaderBlock(
    val tag: String,
    val text: String
)

data class ReaderArticle(
    val title: String,
    val url: String,
    val isRtl: Boolean,
    val blocks: List<ReaderBlock>
) {
    val wordCount: Int
        get() = blocks.sumOf { block ->
            block.text.split(Regex("\\s+")).count { it.isNotBlank() }
        }
}

sealed interface ReaderUiState {
    data object Closed : ReaderUiState
    data object Loading : ReaderUiState
    data class Content(val article: ReaderArticle) : ReaderUiState
    data object Empty : ReaderUiState
}

data class StudyBookmark(
    val title: String,
    val subtitle: String,
    val url: String,
    val badge: String,
    val isRtl: Boolean = false
)

object CuratedStudyLinks {
    val items: List<StudyBookmark> = listOf(
        StudyBookmark(
            title = "Wikipedia",
            subtitle = "Encyclopedia (English)",
            url = "https://en.m.wikipedia.org",
            badge = "EN"
        ),
        StudyBookmark(
            title = "اردو ویکیپیڈیا",
            subtitle = "آزاد دائرۃ المعارف",
            url = "https://ur.m.wikipedia.org",
            badge = "UR",
            isRtl = true
        ),
        StudyBookmark(
            title = "Simple Wiki",
            subtitle = "Clear student articles",
            url = "https://simple.m.wikipedia.org",
            badge = "EZ"
        ),
        StudyBookmark(
            title = "Project Gutenberg",
            subtitle = "Classic free books",
            url = "https://www.gutenberg.org",
            badge = "BK"
        ),
        StudyBookmark(
            title = "Wikibooks",
            subtitle = "Open textbooks & guides",
            url = "https://en.m.wikibooks.org",
            badge = "TB"
        ),
        StudyBookmark(
            title = "DuckDuckGo Safe",
            subtitle = "Pure text web search",
            url = "https://html.duckduckgo.com/html/?kp=1&kl=us-en",
            badge = "DD"
        )
    )
}

object ReaderJsonParser {

    /**
     * Parses the raw string returned by WebView.evaluateJavascript into a ReaderArticle.
     */
    fun parseFromWebViewResult(rawJsResult: String?): ReaderArticle? {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return null
        val jsonString = try {
            // evaluateJavascript double-encodes string return values as a JSON string literal
            JSONArray("[$rawJsResult]").getString(0)
        } catch (_: Exception) {
            rawJsResult
        }

        return try {
            val obj = JSONObject(jsonString)
            val title = obj.optString("title", "").trim()
            val url = obj.optString("url", "").trim()
            val dir = obj.optString("dir", "").lowercase()
            val array = obj.optJSONArray("blocks") ?: return null

            val blocks = buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val tag = item.optString("tag", "p").lowercase()
                    val text = item.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        add(ReaderBlock(tag = tag, text = text))
                    }
                }
            }

            if (blocks.isEmpty()) return null
            val rtlDetected = dir == "rtl" ||
                url.contains("ur.m.wikipedia.org") ||
                containsArabicOrUrdu(title) ||
                blocks.take(3).any { containsArabicOrUrdu(it.text) }

            ReaderArticle(
                title = title.ifBlank { "Article" },
                url = url,
                isRtl = rtlDetected,
                blocks = blocks
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun containsArabicOrUrdu(text: String): Boolean {
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    }
}
