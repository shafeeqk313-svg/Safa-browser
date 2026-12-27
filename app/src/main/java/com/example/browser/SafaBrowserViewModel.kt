package com.example.browser

import androidx.lifecycle.ViewModel
import com.example.safety.SafaSafetyPolicy
import com.example.ui.theme.SafaThemeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BrowserSurface {
    HOME,
    WEB
}

data class BrowserTabState(
    val id: Long,
    val activeSurface: BrowserSurface = BrowserSurface.HOME,
    val currentUrl: String = "",
    val pageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isBlockedDomainPage: Boolean = false,
    val errorMessage: String? = null,
    val failingUrl: String? = null,
    val isDesktopMode: Boolean = false
)

data class SafaBrowserUiState(
    val tabs: List<BrowserTabState> = listOf(BrowserTabState(id = 1L)),
    val activeTabId: Long = 1L,
    val activeSurface: BrowserSurface = BrowserSurface.HOME,
    val currentUrl: String = "",
    val addressBarInput: String = "",
    val isAddressBarFocused: Boolean = false,
    val pageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isBlockedDomainPage: Boolean = false,
    val errorMessage: String? = null,
    val failingUrl: String? = null,
    val readerState: ReaderUiState = ReaderUiState.Closed,
    val readerFontSizeSp: Float = 19f,
    val isDesktopMode: Boolean = false,
    val isFullScreen: Boolean = false,
    val isTabsSheetOpen: Boolean = false,
    val isBookmarksSheetOpen: Boolean = false,
    val isDownloadsSheetOpen: Boolean = false,
    val isThemeDialogOpen: Boolean = false,
    val selectedTheme: SafaThemeOption = SafaThemeOption.PURE_WHITE,
    val bookmarks: List<SavedBookmark> = emptyList(),
    val mostVisited: List<VisitedSite> = emptyList(),
    val downloads: List<DownloadRecord> = emptyList(),
    val homeShortcuts: List<HomeShortcutItem> = emptyList(),
    val isCurrentPageBookmarked: Boolean = false
) {
    val activeTab: BrowserTabState
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
}

class SafaBrowserViewModel : ViewModel() {

    private var nextTabId = 2L
    private var storage: BrowserStorage? = null

    private val _uiState = MutableStateFlow(SafaBrowserUiState())
    val uiState: StateFlow<SafaBrowserUiState> = _uiState.asStateFlow()

    fun attachStorage(browserStorage: BrowserStorage) {
        if (storage != null) return
        storage = browserStorage
        val loadedBookmarks = browserStorage.loadBookmarks()
        val loadedVisited = browserStorage.loadMostVisited()
        val loadedDownloads = browserStorage.loadDownloads()
        val loadedShortcuts = browserStorage.loadHomeShortcuts()
        val loadedTheme = SafaThemeOption.fromStorageKey(browserStorage.loadThemeKey())
        _uiState.update { state ->
            state.copy(
                selectedTheme = loadedTheme,
                bookmarks = loadedBookmarks,
                mostVisited = loadedVisited,
                downloads = loadedDownloads,
                homeShortcuts = loadedShortcuts,
                isCurrentPageBookmarked = isUrlBookmarkedForState(loadedBookmarks, state.activeTab)
            )
        }
    }

    private fun isUrlBookmarkedForState(bookmarks: List<SavedBookmark>, tab: BrowserTabState): Boolean {
        if (tab.activeSurface != BrowserSurface.WEB || tab.isBlockedDomainPage) return false
        return BrowserDataSerializer.isBookmarked(bookmarks, tab.currentUrl)
    }

    private fun projectActiveTab(
        state: SafaBrowserUiState,
        tabs: List<BrowserTabState> = state.tabs,
        activeTabId: Long = state.activeTabId,
        bookmarks: List<SavedBookmark> = state.bookmarks,
        mostVisited: List<VisitedSite> = state.mostVisited,
        preserveAddressInput: Boolean = state.isAddressBarFocused
    ): SafaBrowserUiState {
        val active = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
        val nextAddress = when {
            preserveAddressInput -> state.addressBarInput
            active.activeSurface == BrowserSurface.HOME -> ""
            active.isBlockedDomainPage -> "Blocked site"
            else -> SafaSafetyPolicy.formatDisplayHost(active.currentUrl)
        }
        return state.copy(
            tabs = tabs,
            activeTabId = active.id,
            activeSurface = active.activeSurface,
            currentUrl = active.currentUrl,
            addressBarInput = nextAddress,
            pageTitle = active.pageTitle,
            isLoading = active.isLoading,
            progress = active.progress,
            canGoBack = active.canGoBack,
            canGoForward = active.canGoForward,
            isBlockedDomainPage = active.isBlockedDomainPage,
            errorMessage = active.errorMessage,
            failingUrl = active.failingUrl,
            isDesktopMode = active.isDesktopMode,
            bookmarks = bookmarks,
            mostVisited = mostVisited,
            isCurrentPageBookmarked = isUrlBookmarkedForState(bookmarks, active)
        )
    }

    private fun updateTabById(
        tabId: Long,
        transform: (BrowserTabState) -> BrowserTabState
    ) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) transform(tab) else tab
            }
            projectActiveTab(
                state = state,
                tabs = updatedTabs,
                preserveAddressInput = state.isAddressBarFocused
            )
        }
    }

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
                    if (state.isBlockedDomainPage) "Blocked site" else SafaSafetyPolicy.formatDisplayHost(state.currentUrl)
                } else {
                    ""
                }
            }
            state.copy(isAddressBarFocused = focused, addressBarInput = nextInput)
        }
    }

    fun resolveSubmittedAddress(rawInput: String): String {
        val resolved = SafaSafetyPolicy.resolveUserInput(rawInput)
        val activeId = _uiState.value.activeTabId
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == activeId) {
                    tab.copy(
                        activeSurface = BrowserSurface.WEB,
                        errorMessage = null,
                        failingUrl = null
                    )
                } else tab
            }
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = false,
                    readerState = ReaderUiState.Closed,
                    isTabsSheetOpen = false,
                    isBookmarksSheetOpen = false
                ),
                tabs = updatedTabs,
                preserveAddressInput = false
            )
        }
        return resolved
    }

    fun openQuickLink(url: String, tabId: Long = _uiState.value.activeTabId): String {
        val safeUrl = SafaSafetyPolicy.resolveUserInput(url)
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        activeSurface = BrowserSurface.WEB,
                        currentUrl = safeUrl,
                        errorMessage = null,
                        failingUrl = null,
                        isBlockedDomainPage = false
                    )
                } else tab
            }
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = false,
                    readerState = ReaderUiState.Closed,
                    isTabsSheetOpen = false,
                    isBookmarksSheetOpen = false
                ),
                tabs = updatedTabs,
                activeTabId = tabId,
                preserveAddressInput = false
            )
        }
        return safeUrl
    }

    fun goHome(tabId: Long = _uiState.value.activeTabId) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        activeSurface = BrowserSurface.HOME,
                        isLoading = false,
                        progress = 0,
                        errorMessage = null,
                        failingUrl = null,
                        isBlockedDomainPage = false
                    )
                } else tab
            }
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = if (tabId == state.activeTabId) false else state.isAddressBarFocused,
                    readerState = if (tabId == state.activeTabId) ReaderUiState.Closed else state.readerState,
                    isFullScreen = if (tabId == state.activeTabId) false else state.isFullScreen
                ),
                tabs = updatedTabs,
                preserveAddressInput = tabId != state.activeTabId && state.isAddressBarFocused
            )
        }
    }

    // --- Tab Management ---

    fun createNewTab(initialUrl: String? = null): Long? {
        val currentState = _uiState.value
        if (currentState.tabs.size >= MAX_OPEN_TABS) return null

        val newId = nextTabId++
        val resolvedUrl = initialUrl?.takeIf { it.isNotBlank() }?.let { SafaSafetyPolicy.resolveUserInput(it) }
        val newTab = BrowserTabState(
            id = newId,
            activeSurface = if (resolvedUrl != null) BrowserSurface.WEB else BrowserSurface.HOME,
            currentUrl = resolvedUrl.orEmpty()
        )
        _uiState.update { state ->
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = false,
                    readerState = ReaderUiState.Closed,
                    isFullScreen = false,
                    isTabsSheetOpen = false,
                    isBookmarksSheetOpen = false
                ),
                tabs = state.tabs + newTab,
                activeTabId = newId,
                preserveAddressInput = false
            )
        }
        return newId
    }

    fun selectTab(tabId: Long) {
        _uiState.update { state ->
            if (state.tabs.none { it.id == tabId }) return@update state
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = false,
                    readerState = ReaderUiState.Closed,
                    isFullScreen = false,
                    isTabsSheetOpen = false,
                    isBookmarksSheetOpen = false
                ),
                activeTabId = tabId,
                preserveAddressInput = false
            )
        }
    }

    /**
     * Closes the given tab. Returns the closed tab ID when a WebView should be destroyed,
     * or resets the sole remaining tab back to Home so the browser always has at least 1 tab.
     */
    fun closeTab(tabId: Long): Long? {
        val current = _uiState.value
        if (current.tabs.none { it.id == tabId }) return null

        if (current.tabs.size == 1) {
            val freshTab = BrowserTabState(id = tabId)
            _uiState.update { state ->
                projectActiveTab(
                    state = state.copy(
                        isAddressBarFocused = false,
                        readerState = ReaderUiState.Closed,
                        isFullScreen = false,
                        isTabsSheetOpen = false
                    ),
                    tabs = listOf(freshTab),
                    activeTabId = tabId,
                    preserveAddressInput = false
                )
            }
            return tabId
        }

        val index = current.tabs.indexOfFirst { it.id == tabId }
        val remaining = current.tabs.filterNot { it.id == tabId }
        val nextActiveId = if (current.activeTabId == tabId) {
            remaining.getOrElse((index - 1).coerceAtLeast(0)) { remaining.first() }.id
        } else {
            current.activeTabId
        }

        _uiState.update { state ->
            projectActiveTab(
                state = state.copy(
                    isAddressBarFocused = if (current.activeTabId == tabId) false else state.isAddressBarFocused,
                    readerState = if (current.activeTabId == tabId) ReaderUiState.Closed else state.readerState,
                    isFullScreen = if (current.activeTabId == tabId) false else state.isFullScreen
                ),
                tabs = remaining,
                activeTabId = nextActiveId,
                preserveAddressInput = current.activeTabId != tabId && state.isAddressBarFocused
            )
        }
        return tabId
    }

    fun openTabsSheet() {
        _uiState.update {
            it.copy(
                isTabsSheetOpen = true,
                isBookmarksSheetOpen = false,
                isDownloadsSheetOpen = false,
                isAddressBarFocused = false,
                isFullScreen = false
            )
        }
    }

    fun closeTabsSheet() {
        _uiState.update { it.copy(isTabsSheetOpen = false) }
    }

    fun openBookmarksSheet() {
        _uiState.update {
            it.copy(
                isBookmarksSheetOpen = true,
                isTabsSheetOpen = false,
                isDownloadsSheetOpen = false,
                isAddressBarFocused = false,
                isFullScreen = false
            )
        }
    }

    fun closeBookmarksSheet() {
        _uiState.update { it.copy(isBookmarksSheetOpen = false) }
    }

    fun openDownloadsSheet() {
        _uiState.update {
            it.copy(
                isDownloadsSheetOpen = true,
                isTabsSheetOpen = false,
                isBookmarksSheetOpen = false,
                isAddressBarFocused = false,
                isFullScreen = false
            )
        }
    }

    fun closeDownloadsSheet() {
        _uiState.update { it.copy(isDownloadsSheetOpen = false) }
    }

    fun openThemeDialog() {
        _uiState.update {
            it.copy(
                isThemeDialogOpen = true,
                isTabsSheetOpen = false,
                isBookmarksSheetOpen = false,
                isDownloadsSheetOpen = false,
                isAddressBarFocused = false
            )
        }
    }

    fun closeThemeDialog() {
        _uiState.update { it.copy(isThemeDialogOpen = false) }
    }

    fun selectTheme(theme: SafaThemeOption) {
        storage?.saveThemeKey(theme.storageKey)
        _uiState.update { it.copy(selectedTheme = theme) }
    }

    // --- Downloads & Home Screen Shortcuts ---

    fun addDownloadRecord(record: DownloadRecord) {
        val next = (listOf(record) + _uiState.value.downloads.filterNot { it.id == record.id })
            .take(DownloadPolicyHelper.MAX_DOWNLOAD_RECORDS)
        storage?.saveDownloads(next)
        _uiState.update { it.copy(downloads = next) }
    }

    fun updateDownloadBySystemId(systemDownloadId: Long, status: DownloadStatus, contentUri: String) {
        val current = _uiState.value.downloads
        if (current.none { it.systemDownloadId == systemDownloadId }) return
        val next = current.map { item ->
            if (item.systemDownloadId == systemDownloadId) {
                item.copy(
                    status = status,
                    contentUri = contentUri.ifBlank { item.contentUri }
                )
            } else {
                item
            }
        }
        storage?.saveDownloads(next)
        _uiState.update { it.copy(downloads = next) }
    }

    fun removeDownloadRecord(id: Long) {
        val next = _uiState.value.downloads.filterNot { it.id == id }
        storage?.saveDownloads(next)
        _uiState.update { it.copy(downloads = next) }
    }

    fun addHomeShortcut(url: String, title: String) {
        val next = DownloadPolicyHelper.addOrUpdateShortcut(
            existing = _uiState.value.homeShortcuts,
            rawUrl = url,
            rawTitle = title,
            nowMs = System.currentTimeMillis()
        )
        storage?.saveHomeShortcuts(next)
        _uiState.update { it.copy(homeShortcuts = next) }
    }

    fun removeHomeShortcut(url: String) {
        val next = DownloadPolicyHelper.removeShortcut(_uiState.value.homeShortcuts, url)
        storage?.saveHomeShortcuts(next)
        _uiState.update { it.copy(homeShortcuts = next) }
    }

    // --- Bookmarks & Most Visited ---

    fun toggleCurrentBookmark() {
        val active = _uiState.value.activeTab
        if (active.activeSurface != BrowserSurface.WEB || active.isBlockedDomainPage) return
        val next = BrowserDataSerializer.toggleBookmark(
            existing = _uiState.value.bookmarks,
            rawUrl = active.currentUrl,
            rawTitle = active.pageTitle,
            nowMs = System.currentTimeMillis()
        )
        storage?.saveBookmarks(next)
        _uiState.update { state ->
            state.copy(
                bookmarks = next,
                isCurrentPageBookmarked = isUrlBookmarkedForState(next, state.activeTab)
            )
        }
    }

    fun removeBookmark(url: String) {
        val next = BrowserDataSerializer.removeBookmark(_uiState.value.bookmarks, url)
        storage?.saveBookmarks(next)
        _uiState.update { state ->
            state.copy(
                bookmarks = next,
                isCurrentPageBookmarked = isUrlBookmarkedForState(next, state.activeTab)
            )
        }
    }

    fun removeMostVisited(hostKey: String) {
        val next = BrowserDataSerializer.removeVisited(_uiState.value.mostVisited, hostKey)
        storage?.saveMostVisited(next)
        _uiState.update { it.copy(mostVisited = next) }
    }

    // --- Per-Tab WebView Callbacks ---

    fun onPageStarted(tabId: Long, url: String, isBlockedPage: Boolean) {
        updateTabById(tabId) { tab ->
            tab.copy(
                activeSurface = BrowserSurface.WEB,
                currentUrl = if (isBlockedPage) tab.currentUrl else url,
                isLoading = !isBlockedPage,
                progress = if (isBlockedPage) 100 else 10,
                isBlockedDomainPage = isBlockedPage,
                errorMessage = null,
                failingUrl = null
            )
        }
    }

    fun onPageFinished(tabId: Long, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        val isBlocked = SafaSafetyPolicy.isInternalBlockedPage(url)
        val shouldRecord = !isBlocked && BrowserDataSerializer.isBookmarkableUrl(url)
        val nextVisited = if (shouldRecord) {
            val updated = BrowserDataSerializer.recordVisit(
                existing = _uiState.value.mostVisited,
                rawUrl = url,
                rawTitle = title,
                nowMs = System.currentTimeMillis()
            )
            storage?.saveMostVisited(updated)
            updated
        } else {
            _uiState.value.mostVisited
        }

        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        currentUrl = if (isBlocked) tab.currentUrl else url,
                        pageTitle = title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward,
                        isBlockedDomainPage = isBlocked
                    )
                } else tab
            }
            projectActiveTab(
                state = state,
                tabs = updatedTabs,
                mostVisited = nextVisited,
                preserveAddressInput = state.isAddressBarFocused
            )
        }
    }

    fun onProgressChanged(tabId: Long, progress: Int) {
        updateTabById(tabId) { tab ->
            tab.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = progress in 1..99
            )
        }
    }

    fun onDomainBlocked(tabId: Long, host: String) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        activeSurface = BrowserSurface.WEB,
                        currentUrl = "https://$host",
                        isLoading = false,
                        progress = 100,
                        isBlockedDomainPage = true,
                        errorMessage = null
                    )
                } else tab
            }
            projectActiveTab(
                state = state.copy(
                    readerState = if (tabId == state.activeTabId) ReaderUiState.Closed else state.readerState
                ),
                tabs = updatedTabs,
                preserveAddressInput = state.isAddressBarFocused
            )
        }
    }

    fun onMainFrameError(tabId: Long, url: String, description: String) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        isLoading = false,
                        progress = 100,
                        errorMessage = description.ifBlank { "Unable to load page" },
                        failingUrl = url.ifBlank { tab.currentUrl }
                    )
                } else tab
            }
            projectActiveTab(
                state = state.copy(
                    readerState = if (tabId == state.activeTabId) ReaderUiState.Closed else state.readerState
                ),
                tabs = updatedTabs,
                preserveAddressInput = state.isAddressBarFocused
            )
        }
    }

    fun clearErrorForRetry(tabId: Long = _uiState.value.activeTabId) {
        updateTabById(tabId) { tab ->
            tab.copy(errorMessage = null, isLoading = true, progress = 10)
        }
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
        updateTabById(_uiState.value.activeTabId) { tab ->
            tab.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun toggleDesktopMode(): Boolean {
        val activeTab = _uiState.value.activeTab
        val next = !activeTab.isDesktopMode
        updateTabById(activeTab.id) { tab ->
            tab.copy(isDesktopMode = next)
        }
        return next
    }

    fun toggleFullScreen() {
        _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    fun exitFullScreen() {
        _uiState.update { it.copy(isFullScreen = false) }
    }

    companion object {
        const val MAX_OPEN_TABS = 10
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
