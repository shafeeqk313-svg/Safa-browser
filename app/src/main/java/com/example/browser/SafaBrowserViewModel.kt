package com.example.browser

import androidx.lifecycle.ViewModel
import com.example.safety.SafaSafetyPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BrowserSurface {
    HOME,
    WEB
}

data class SafaBrowserUiState(
    val activeSurface: BrowserSurface = BrowserSurface.HOME,
    val currentUrl: String = "",
    val addressBarInput: String = "",
    val isAddressBarFocused: Boolean = false,
    val pageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedMediaCount: Int = 0,
    val isBlockedDomainPage: Boolean = false,
    val errorMessage: String? = null,
    val failingUrl: String? = null,
    val readerState: ReaderUiState = ReaderUiState.Closed,
    val readerFontSizeSp: Float = 19f,
    val isDesktopMode: Boolean = false,
    val isFullScreen: Boolean = false
)

class SafaBrowserViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SafaBrowserUiState())
    val uiState: StateFlow<SafaBrowserUiState> = _uiState.asStateFlow()

    fun onAddressInputChanged(value: String) {
        _uiState.update { it.copy(addressBarInput = value) }
    }

    fun onAddressFocusChanged(focused: Boolean) {
        _uiState.update { state ->
            val nextInput = if (focused) {
                if (state.activeSurface == BrowserSurface.WEB && !state.isBlockedDomainPage) {
                    state.currentUrl
                } else {
                    ""
                }
            } else {
                if (state.activeSurface == BrowserSurface.WEB) {
                    SafaSafetyPolicy.formatDisplayHost(state.currentUrl)
                } else {
                    ""
                }
            }
            state.copy(isAddressBarFocused = focused, addressBarInput = nextInput)
        }
    }

    fun resolveSubmittedAddress(rawInput: String): String {
        val resolved = SafaSafetyPolicy.resolveUserInput(rawInput)
        _uiState.update {
            it.copy(
                activeSurface = BrowserSurface.WEB,
                isAddressBarFocused = false,
                errorMessage = null,
                failingUrl = null,
                readerState = ReaderUiState.Closed,
                blockedMediaCount = 0
            )
        }
        return resolved
    }

    fun openQuickLink(url: String): String {
        val safeUrl = SafaSafetyPolicy.resolveUserInput(url)
        _uiState.update {
            it.copy(
                activeSurface = BrowserSurface.WEB,
                currentUrl = safeUrl,
                addressBarInput = SafaSafetyPolicy.formatDisplayHost(safeUrl),
                isAddressBarFocused = false,
                errorMessage = null,
                failingUrl = null,
                isBlockedDomainPage = false,
                readerState = ReaderUiState.Closed,
                blockedMediaCount = 0
            )
        }
        return safeUrl
    }

    fun goHome() {
        _uiState.update {
            it.copy(
                activeSurface = BrowserSurface.HOME,
                addressBarInput = "",
                isAddressBarFocused = false,
                isLoading = false,
                progress = 0,
                errorMessage = null,
                failingUrl = null,
                isBlockedDomainPage = false,
                readerState = ReaderUiState.Closed,
                isFullScreen = false
            )
        }
    }

    fun onPageStarted(url: String, isBlockedPage: Boolean) {
        _uiState.update { state ->
            state.copy(
                activeSurface = BrowserSurface.WEB,
                currentUrl = if (isBlockedPage) state.currentUrl else url,
                addressBarInput = if (state.isAddressBarFocused) {
                    state.addressBarInput
                } else if (isBlockedPage) {
                    "Blocked site"
                } else {
                    SafaSafetyPolicy.formatDisplayHost(url)
                },
                isLoading = !isBlockedPage,
                progress = if (isBlockedPage) 100 else 10,
                isBlockedDomainPage = isBlockedPage,
                errorMessage = null,
                failingUrl = null,
                blockedMediaCount = if (isBlockedPage) state.blockedMediaCount else 0
            )
        }
    }

    fun onPageFinished(url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        val isBlocked = SafaSafetyPolicy.isInternalBlockedPage(url)
        _uiState.update { state ->
            state.copy(
                currentUrl = if (isBlocked) state.currentUrl else url,
                pageTitle = title,
                addressBarInput = if (state.isAddressBarFocused) {
                    state.addressBarInput
                } else if (isBlocked) {
                    "Blocked site"
                } else {
                    SafaSafetyPolicy.formatDisplayHost(url)
                },
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                isBlockedDomainPage = isBlocked
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update {
            it.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = progress in 1..99
            )
        }
    }

    fun onMediaBlocked() {
        _uiState.update { it.copy(blockedMediaCount = it.blockedMediaCount + 1) }
    }

    fun onDomainBlocked(host: String) {
        _uiState.update {
            it.copy(
                activeSurface = BrowserSurface.WEB,
                currentUrl = "https://$host",
                addressBarInput = if (it.isAddressBarFocused) it.addressBarInput else host,
                isLoading = false,
                progress = 100,
                isBlockedDomainPage = true,
                errorMessage = null,
                readerState = ReaderUiState.Closed
            )
        }
    }

    fun onMainFrameError(url: String, description: String) {
        _uiState.update {
            it.copy(
                isLoading = false,
                progress = 100,
                errorMessage = description.ifBlank { "Unable to load page" },
                failingUrl = url.ifBlank { it.currentUrl },
                readerState = ReaderUiState.Closed
            )
        }
    }

    fun clearErrorForRetry() {
        _uiState.update { it.copy(errorMessage = null, isLoading = true, progress = 10) }
    }

    fun startReaderExtraction() {
        _uiState.update { it.copy(readerState = ReaderUiState.Loading) }
    }

    fun onReaderExtracted(rawJsResult: String?) {
        val article = ReaderJsonParser.parseFromWebViewResult(rawJsResult)
        _uiState.update {
            it.copy(
                readerState = if (article != null) {
                    ReaderUiState.Content(article)
                } else {
                    ReaderUiState.Empty
                }
            )
        }
    }

    fun closeReader() {
        _uiState.update { it.copy(readerState = ReaderUiState.Closed) }
    }

    fun increaseReaderFont() {
        _uiState.update {
            it.copy(readerFontSizeSp = (it.readerFontSizeSp + 2f).coerceAtMost(30f))
        }
    }

    fun decreaseReaderFont() {
        _uiState.update {
            it.copy(readerFontSizeSp = (it.readerFontSizeSp - 2f).coerceAtLeast(15f))
        }
    }

    fun syncHistoryFlags(canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    fun toggleDesktopMode(): Boolean {
        val next = !_uiState.value.isDesktopMode
        _uiState.update { it.copy(isDesktopMode = next) }
        return next
    }

    fun toggleFullScreen() {
        _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    fun exitFullScreen() {
        _uiState.update { it.copy(isFullScreen = false) }
    }
}

/**
 * Adapts common mobile/desktop subdomain URLs when the user switches between
 * Desktop Site and Mobile Site modes, without bypassing any safety rules.
 */
object ViewportUrlAdapter {
    fun adapt(rawUrl: String, isDesktop: Boolean): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || SafaSafetyPolicy.isInternalBlockedPage(trimmed)) return trimmed
        return if (isDesktop) {
            trimmed
                .replace(Regex("^https://m\\.facebook\\.com", RegexOption.IGNORE_CASE), "https://www.facebook.com")
                .replace(Regex("^https://mbasic\\.facebook\\.com", RegexOption.IGNORE_CASE), "https://www.facebook.com")
                .replace(Regex("^https://([a-z]+)\\.m\\.wikipedia\\.org", RegexOption.IGNORE_CASE), "https://$1.wikipedia.org")
                .replace(Regex("^https://([a-z]+)\\.m\\.wikibooks\\.org", RegexOption.IGNORE_CASE), "https://$1.wikibooks.org")
        } else {
            trimmed
                .replace(Regex("^https://www\\.facebook\\.com", RegexOption.IGNORE_CASE), "https://m.facebook.com")
                .replace(Regex("^https://([a-z]+)\\.wikipedia\\.org", RegexOption.IGNORE_CASE), "https://$1.m.wikipedia.org")
                .replace(Regex("^https://([a-z]+)\\.wikibooks\\.org", RegexOption.IGNORE_CASE), "https://$1.m.wikibooks.org")
        }
    }
}
