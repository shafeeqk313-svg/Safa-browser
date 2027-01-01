package com.example

import com.example.browser.BrowserDataSerializer
import com.example.browser.DownloadPolicyHelper
import com.example.browser.DownloadRecord
import com.example.browser.DownloadStatus
import com.example.browser.DownloadVerdict
import com.example.browser.ViewportUrlAdapter
import com.example.safety.BlockedPageHtml
import com.example.safety.HumanImageClassifier
import com.example.safety.MediaBlockerScripts
import com.example.safety.SafaSafetyPolicy
import com.example.ui.theme.SafaThemeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafaSafetyPolicyTest {

    @Test
    fun blocksAllRequiredVisualSocialDomainsAndSubdomains() {
        val blocked = listOf(
            "https://youtube.com/watch?v=123",
            "https://www.youtube.com",
            "https://m.youtube.com/results?search_query=test",
            "https://youtu.be/abc123",
            "https://instagram.com/explore",
            "https://www.instagram.com/reels/",
            "https://tiktok.com/@user",
            "https://vm.tiktok.com/xyz",
            "https://snapchat.com/add/someone",
            "https://pinterest.com/ideas",
            "https://vimeo.com/123456",
            "https://dailymotion.com/video/x1",
            "https://twitch.tv/directory",
            "https://likee.video/@creator"
        )
        blocked.forEach { url ->
            assertTrue("Expected blocked domain for $url", SafaSafetyPolicy.isBlockedDomain(url))
            assertTrue("Expected request blocked for $url", SafaSafetyPolicy.shouldBlockRequest(url))
        }
    }

    @Test
    fun allowsEducationalTextDomains() {
        val allowed = listOf(
            "https://en.m.wikipedia.org/wiki/Mathematics",
            "https://ur.m.wikipedia.org/wiki/پاکستان",
            "https://www.gutenberg.org/ebooks/1342",
            "https://html.duckduckgo.com/html/?q=physics&kp=1&kl=us-en",
            "https://simple.m.wikipedia.org/wiki/Science"
        )
        allowed.forEach { url ->
            assertFalse("Should NOT block educational site $url", SafaSafetyPolicy.isBlockedDomain(url))
            assertFalse("Should NOT block HTML request $url", SafaSafetyPolicy.shouldBlockRequest(url, "text/html"))
            assertFalse("Should NOT scan main-frame HTML $url", SafaSafetyPolicy.shouldScanImageRequest(url, "text/html", "GET", true))
        }
    }

    @Test
    fun permanentlyBlocksAllVideoAndAudioExtensions() {
        val videoExtensions = listOf(
            ".mp4", ".webm", ".m3u8", ".ts", ".m4s", ".mov", ".avi", ".mkv", ".flv",
            ".ogg", ".ogv", ".mpeg", ".mpg", ".3gp", ".mp3", ".wav", ".aac", ".m4a"
        )
        videoExtensions.forEach { ext ->
            val url = "https://example.org/assets/sample$ext?v=1"
            assertTrue("Expected video/audio extension $ext to be permanently blocked", SafaSafetyPolicy.shouldBlockRequest(url))
        }
    }

    @Test
    fun routesStaticImageExtensionsToMlKitScan() {
        val imageExtensions = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".bmp", ".heic", ".heif")
        imageExtensions.forEach { ext ->
            val url = "https://example.org/assets/photo$ext?v=1"
            assertFalse("Static image $ext should be scanned rather than blindly blocked", SafaSafetyPolicy.shouldBlockRequest(url))
            assertTrue("Static image $ext MUST route to ML Kit scan", SafaSafetyPolicy.shouldScanImageRequest(url))
        }
        // Tiny favicon allowed without heavy scan
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://example.org/favicon.ico"))
    }

    @Test
    fun permanentlyBlocksVideoHostsAndScansImageCdnHosts() {
        val videoHosts = listOf(
            "https://rr1---sn.googlevideo.com/videoplayback",
            "https://v16.tiktokcdn.com/stream",
            "https://video.twimg.com/ext_tw_video/123",
            "https://v.redd.it/clip",
            "https://vod.vimeocdn.com/file",
            "https://video.xx.fbcdn.net/chunk"
        )
        videoHosts.forEach { url ->
            assertTrue("Expected video CDN host blocked for $url", SafaSafetyPolicy.shouldBlockRequest(url))
        }

        val imageHosts = listOf(
            "https://pbs.twimg.com/media/123",
            "https://i.redd.it/photo",
            "https://static.licdn.com/aero-v1/sc",
            "https://i.pinimg.com/originals/a/b/c",
            "https://scontent.flhe3-1.fna.fbcdn.net/v/t39.30808-6/123"
        )
        imageHosts.forEach { url ->
            assertFalse("Static image host should be screened, not blindly dropped: $url", SafaSafetyPolicy.shouldBlockRequest(url))
            assertTrue("Static image host MUST route to ML Kit scan: $url", SafaSafetyPolicy.shouldScanImageRequest(url))
        }
    }

    @Test
    fun redirectsSearchMediaAndForeignLanguagesToEnglishOrUrduWithoutLoops() {
        val googleImages = "https://www.google.com/search?q=flowers&tbm=isch&hl=de"
        val googleUdm2 = "https://www.google.com/search?q=cats&udm=2"
        val googleVideo = "https://www.google.com/search?q=history&tbm=vid"
        val ddgImages = "https://duckduckgo.com/?q=space&ia=images&iax=images&kl=de-de"
        val ddgVideos = "https://duckduckgo.com/?q=algebra&ia=videos"

        val redirectedGoogleImages = SafaSafetyPolicy.redirectSearchMediaToTextOnly(googleImages)
        assertEquals(
            "https://www.google.com/search?q=flowers&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            redirectedGoogleImages
        )
        assertNull(SafaSafetyPolicy.redirectSearchMediaToTextOnly(redirectedGoogleImages!!))

        assertEquals(
            "https://www.google.com/search?q=cats&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            SafaSafetyPolicy.redirectSearchMediaToTextOnly(googleUdm2)
        )
        assertEquals(
            "https://www.google.com/search?q=history&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            SafaSafetyPolicy.redirectSearchMediaToTextOnly(googleVideo)
        )

        val redirectedDdg = SafaSafetyPolicy.redirectSearchMediaToTextOnly(ddgImages)
        assertEquals(
            "https://www.google.com/search?q=space&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            redirectedDdg
        )
        assertNull(SafaSafetyPolicy.redirectSearchMediaToTextOnly(redirectedDdg!!))

        assertEquals(
            "https://www.google.com/search?q=algebra&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            SafaSafetyPolicy.redirectSearchMediaToTextOnly(ddgVideos)
        )
    }

    @Test
    fun bypassesGoogleConsentWallAndForeignWikipedia() {
        val consentUrl = "https://consent.google.com/m?continue=https%3A%2F%2Fwww.google.com%2Fsearch%3Fq%3Dscience%26hl%3Dde&gl=DE"
        assertEquals(
            "https://www.google.com/search?q=science&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            SafaSafetyPolicy.redirectSearchMediaToTextOnly(consentUrl)
        )

        assertEquals(
            "https://en.m.wikipedia.org/wiki/Physik",
            SafaSafetyPolicy.redirectSearchMediaToTextOnly("https://de.wikipedia.org/wiki/Physik")
        )
        assertNull(SafaSafetyPolicy.redirectSearchMediaToTextOnly("https://ur.m.wikipedia.org/wiki/سائنس"))
        assertNull(SafaSafetyPolicy.redirectSearchMediaToTextOnly("https://en.m.wikipedia.org/wiki/Science"))
    }

    @Test
    fun resolvesUserQueriesForEnglishAndUrdu() {
        assertEquals(
            "https://www.google.com/search?q=solar+system&safe=active&udm=14&hl=en&lr=lang_en%7Clang_ur",
            SafaSafetyPolicy.resolveUserInput("solar system")
        )
        assertTrue(
            SafaSafetyPolicy.resolveUserInput("سائنس کیا ہے").contains("safe=active&udm=14&hl=ur")
        )
        assertEquals(
            "https://en.wikipedia.org",
            SafaSafetyPolicy.resolveUserInput("en.wikipedia.org")
        )
        assertEquals(
            "https://example.org",
            SafaSafetyPolicy.resolveUserInput("http://example.org")
        )
        assertTrue(
            SafaSafetyPolicy.ACCEPT_LANGUAGE_HEADER.startsWith("en-US") &&
                SafaSafetyPolicy.ACCEPT_LANGUAGE_HEADER.contains("ur")
        )
    }

    @Test
    fun blocksDataVideoAndLargeInlineDataImagesAndRoutesImageAcceptHeader() {
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("data:video/mp4;base64,AAAA"))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("data:audio/mpeg;base64,AAAA"))
        val largeDataImage = "data:image/png;base64," + "A".repeat(600)
        assertTrue(SafaSafetyPolicy.shouldBlockRequest(largeDataImage))
        assertTrue(SafaSafetyPolicy.shouldScanImageRequest("https://example.org/dynamic", "image/webp,image/*,*/*;q=0.8"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://example.org/article", "text/html,application/xhtml+xml"))
    }

    @Test
    fun allowsFacebookLoginAssetsBlocksFacebookVideosAndScansFacebookPhotos() {
        assertFalse(SafaSafetyPolicy.isBlockedDomain("https://www.facebook.com/login/"))
        assertFalse(SafaSafetyPolicy.isBlockedDomain("https://m.facebook.com/"))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/login.js"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/login.js"))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/l/0,cross/styles.css"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/l/0,cross/styles.css"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/manifest.json"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://www.facebook.com/api/graphql/?doc_id=123"))
        assertFalse(SafaSafetyPolicy.shouldScanImageRequest("https://m.facebook.com/ajax/bz"))
        assertFalse(
            SafaSafetyPolicy.shouldBlockRequest(
                url = "https://m.facebook.com/login/device-based/regular/login/",
                acceptHeader = "text/html,application/xhtml+xml",
                method = "POST",
                isForMainFrame = true
            )
        )
        assertFalse(
            SafaSafetyPolicy.shouldBlockRequest(
                url = "https://www.facebook.com/api/graphql/",
                acceptHeader = "*/*",
                method = "POST",
                isForMainFrame = false
            )
        )
        // Blocked social media domains stay blocked even on POST
        assertTrue(
            SafaSafetyPolicy.shouldBlockRequest(
                url = "https://www.youtube.com/youtubei/v1/player",
                acceptHeader = "application/json",
                method = "POST",
                isForMainFrame = false
            )
        )
        // Facebook videos stay permanently blocked
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://video.xx.fbcdn.net/o1/v/t2/f2/chunk"))
        // Facebook static photos MUST pass through ML Kit scanner
        assertTrue(SafaSafetyPolicy.shouldScanImageRequest("https://scontent.flhe3-1.fna.fbcdn.net/v/t39.30808-6/123"))
        assertTrue(SafaSafetyPolicy.shouldScanImageRequest("https://lookaside.fbsbx.com/lookasidecrawler/media/"))
        assertTrue(SafaSafetyPolicy.shouldScanImageRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/photo.png"))
    }

    @Test
    fun humanImageClassifierBlocksHumansAndAllowsNonHumanObjects() {
        // Human labels blocked
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Person" to 0.45f)))
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Selfie" to 0.40f)))
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Smile" to 0.62f, "Flower" to 0.70f)))
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Crowd" to 0.50f)))
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Portrait" to 0.42f)))
        assertTrue(HumanImageClassifier.isHumanLabelMatch(listOf("Statue" to 0.60f)))

        // Non-human labels allowed (buildings, flowers, nature, books, diagrams)
        assertFalse(HumanImageClassifier.isHumanLabelMatch(listOf("Building" to 0.92f, "Architecture" to 0.85f, "Sky" to 0.70f)))
        assertFalse(HumanImageClassifier.isHumanLabelMatch(listOf("Flower" to 0.95f, "Plant" to 0.88f, "Petal" to 0.72f)))
        assertFalse(HumanImageClassifier.isHumanLabelMatch(listOf("Book" to 0.81f, "Paper" to 0.65f, "Text" to 0.77f)))
        assertFalse(HumanImageClassifier.isHumanLabelMatch(listOf("Mountain" to 0.90f, "Tree" to 0.80f)))
        // Weak low-confidence secondary label should not falsely block a building/room
        assertFalse(HumanImageClassifier.isHumanLabelMatch(listOf("Building" to 0.90f, "Clothing" to 0.40f)))

        // Bitmap downsampling & tiny icon helpers
        assertEquals(4, HumanImageClassifier.computeInSampleSize(2400, 1600, 640))
        assertEquals(1, HumanImageClassifier.computeInSampleSize(400, 300, 640))
        assertTrue(HumanImageClassifier.isTinyIcon(24, 24))
        assertFalse(HumanImageClassifier.isTinyIcon(128, 128))

        // SVG safety check
        assertTrue(HumanImageClassifier.isSvgSafe("<svg><path d='M0 0h10v10H0z'/></svg>"))
        assertFalse(HumanImageClassifier.isSvgSafe("<svg><image href='https://evil.test/face.jpg'/></svg>"))
        assertFalse(HumanImageClassifier.isSvgSafe("<svg><rect fill='url(data:image/png;base64,AAA)'/></svg>"))
    }

    @Test
    fun adaptsMobileAndDesktopUrlsSafely() {
        assertEquals(
            "https://www.facebook.com/login/",
            ViewportUrlAdapter.adapt("https://m.facebook.com/login/", isDesktop = true)
        )
        assertEquals(
            "https://m.facebook.com/login/",
            ViewportUrlAdapter.adapt("https://www.facebook.com/login/", isDesktop = false)
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Science",
            ViewportUrlAdapter.adapt("https://en.m.wikipedia.org/wiki/Science", isDesktop = true)
        )
        assertEquals(
            "https://ur.m.wikipedia.org/wiki/سائنس",
            ViewportUrlAdapter.adapt("https://ur.wikipedia.org/wiki/سائنس", isDesktop = false)
        )
        assertEquals(
            SafaSafetyPolicy.INTERNAL_BLOCKED_BASE_URL,
            ViewportUrlAdapter.adapt(SafaSafetyPolicy.INTERNAL_BLOCKED_BASE_URL, isDesktop = true)
        )
    }

    @Test
    fun bookmarksAndMostVisitedSerializerWorkSafely() {
        // Bookmarks toggle, deduplicate trailing slash/fragment, and round-trip JSON
        var bookmarks = BrowserDataSerializer.toggleBookmark(emptyList(), "https://en.m.wikipedia.org/wiki/Islam/", "Islam", 100L)
        assertEquals(1, bookmarks.size)
        assertTrue(BrowserDataSerializer.isBookmarked(bookmarks, "https://en.m.wikipedia.org/wiki/Islam#History"))

        // Toggling again removes it
        val removed = BrowserDataSerializer.toggleBookmark(bookmarks, "https://en.m.wikipedia.org/wiki/Islam", "Islam", 200L)
        assertTrue(removed.isEmpty())

        // Blocked domains can never be bookmarked
        bookmarks = BrowserDataSerializer.toggleBookmark(bookmarks, "https://www.youtube.com/watch?v=1", "YouTube", 300L)
        assertEquals(1, bookmarks.size)

        val roundTripBookmarks = BrowserDataSerializer.parseBookmarks(BrowserDataSerializer.serializeBookmarks(bookmarks))
        assertEquals(1, roundTripBookmarks.size)
        assertEquals("Islam", roundTripBookmarks.first().title)

        // Most visited groups mobile/desktop variants and ignores auth/blocked pages
        var visited = BrowserDataSerializer.recordVisit(emptyList(), "https://m.facebook.com/", "Facebook", 100L)
        visited = BrowserDataSerializer.recordVisit(visited, "https://www.facebook.com/", "Facebook", 200L)
        visited = BrowserDataSerializer.recordVisit(visited, "https://en.m.wikipedia.org/wiki/Math", "Math", 300L)
        visited = BrowserDataSerializer.recordVisit(visited, "https://m.facebook.com/login/", "Log in", 400L)
        visited = BrowserDataSerializer.recordVisit(visited, "https://www.youtube.com/", "YouTube", 500L)

        assertEquals(2, visited.size)
        assertEquals("facebook.com", visited.first().hostKey)
        assertEquals(2, visited.first().visitCount)

        val roundTripVisited = BrowserDataSerializer.parseVisited(BrowserDataSerializer.serializeVisited(visited))
        assertEquals(2, roundTripVisited.size)
        assertEquals("facebook.com", roundTripVisited.first().hostKey)
    }

    @Test
    fun downloadAndShortcutHelpersEnforceSafetyAndRoundTrip() {
        // Documents allowed
        assertEquals(
            DownloadVerdict.ALLOW_DOCUMENT,
            DownloadPolicyHelper.classifyDownload("https://example.org/files/book.pdf", "application/pdf")
        )
        // Images MUST be scanned first by ML Kit
        assertEquals(
            DownloadVerdict.SCAN_IMAGE_FIRST,
            DownloadPolicyHelper.classifyDownload("https://scontent.flhe3-1.fna.fbcdn.net/v/t39.30808-6/123", "image/jpeg")
        )
        assertEquals(
            DownloadVerdict.SCAN_IMAGE_FIRST,
            DownloadPolicyHelper.classifyDownload("https://example.org/flyer.png", null)
        )
        // Videos, audio, and blocked domains strictly refused
        assertEquals(
            DownloadVerdict.BLOCKED_DOMAIN,
            DownloadPolicyHelper.classifyDownload("https://www.youtube.com/watch?v=abc", "text/html")
        )
        assertEquals(
            DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO,
            DownloadPolicyHelper.classifyDownload("https://example.org/clip.mp4", "video/mp4")
        )
        assertEquals(
            DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO,
            DownloadPolicyHelper.classifyDownload("https://example.org/stream", "audio/mpeg")
        )

        // Filename sanitization keeps clean extension and strips unsafe chars
        assertEquals("my_file.pdf", DownloadPolicyHelper.sanitizeFileName("dir/my:file?.pdf", "pdf"))
        assertEquals("poster.jpg", DownloadPolicyHelper.sanitizeFileName("poster", "jpg"))

        // Download records JSON round-trip
        val records = listOf(
            DownloadRecord(
                id = 10L,
                fileName = "quran_notes.pdf",
                url = "https://example.org/quran_notes.pdf",
                mimeType = "application/pdf",
                contentUri = "content://downloads/10",
                status = DownloadStatus.COMPLETED,
                createdAt = 1234L,
                systemDownloadId = 77L
            )
        )
        val parsedRecords = DownloadPolicyHelper.parseDownloads(DownloadPolicyHelper.serializeDownloads(records))
        assertEquals(1, parsedRecords.size)
        assertEquals("quran_notes.pdf", parsedRecords.first().fileName)
        assertEquals(DownloadStatus.COMPLETED, parsedRecords.first().status)

        // Home shortcuts reject blocked domains and round-trip cleanly
        var shortcuts = DownloadPolicyHelper.addOrUpdateShortcut(
            emptyList(),
            "https://www.facebook.com/groups/studygroup",
            "Study Group",
            100L
        )
        shortcuts = DownloadPolicyHelper.addOrUpdateShortcut(
            shortcuts,
            "https://www.tiktok.com/@blocked",
            "TikTok",
            200L
        )
        assertEquals(1, shortcuts.size)
        val parsedShortcuts = DownloadPolicyHelper.parseShortcuts(DownloadPolicyHelper.serializeShortcuts(shortcuts))
        assertEquals(1, parsedShortcuts.size)
        assertEquals("Study Group", parsedShortcuts.first().title)
    }

    @Test
    fun blockedHtmlContainsRequiredUrduMessageAndEscapesHost() {
        val html = BlockedPageHtml.build("youtube.com<script>alert(1)</script>")
        assertTrue(html.contains("یہ ویب سائٹ اس براؤزر میں بند ہے۔ یہاں صرف تحریری اور علمی مواد کی اجازت ہے۔"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertNotNull(SafaSafetyPolicy.extractHost("https://m.youtube.com/watch?v=1"))
    }

    @Test
    fun themeOptionDefaultsToPureWhiteAndParsesKeys() {
        assertEquals(SafaThemeOption.PURE_WHITE, SafaThemeOption.fromStorageKey(null))
        assertEquals(SafaThemeOption.PURE_WHITE, SafaThemeOption.fromStorageKey("unknown_theme"))
        assertEquals(SafaThemeOption.PURE_WHITE, SafaThemeOption.fromStorageKey("pure_white"))
        assertEquals(SafaThemeOption.EMERALD_LIGHT, SafaThemeOption.fromStorageKey("emerald_light"))
        assertEquals(SafaThemeOption.WARM_SEPIA, SafaThemeOption.fromStorageKey("warm_sepia"))
        assertEquals(SafaThemeOption.MIDNIGHT_DARK, SafaThemeOption.fromStorageKey("midnight_dark"))
        assertFalse(SafaThemeOption.PURE_WHITE.isDark)
        assertTrue(SafaThemeOption.MIDNIGHT_DARK.isDark)
    }

    @Test
    fun urduWebViewFontInjectorUsesCspSafeFontFaceAndUrduTagger() {
        val loaderJs = MediaBlockerScripts.buildUrduFontFaceLoaderJs("AAAA")
        assertTrue(loaderJs.contains("new FontFace('SafaNastaliqUrdu'"))
        assertTrue(loaderJs.contains("document.fonts.add(face)"))
        assertTrue(loaderJs.contains("unicodeRange"))
        assertTrue(MediaBlockerScripts.INJECT_MEDIA_BLOCKER_JS.contains("safa-urdu-text"))
        assertTrue(MediaBlockerScripts.INJECT_MEDIA_BLOCKER_JS.contains("tagUrduElements"))
        assertTrue(MediaBlockerScripts.INJECT_MEDIA_BLOCKER_JS.contains("[dir=\\\"auto\\\"]"))
    }

    @Test
    fun allowsFacebookUiSpritesAndVectorSvgIconsWithoutWeakeningPhotoBlocking() {
        // Static UI bundle on static.*.fbcdn.net/rsrc.php/ matched for fast sprite handling
        assertTrue(SafaSafetyPolicy.isFacebookStaticUiResource("https://static.xx.fbcdn.net/rsrc.php/v4/yA/r/icons.png"))
        assertTrue(SafaSafetyPolicy.isFacebookStaticUiResource("https://static.fbcdn.net/rsrc.php/v3/yB/r/sprite.webp"))
        // Real user photo/video hosts strictly NEVER match
        assertFalse(SafaSafetyPolicy.isFacebookStaticUiResource("https://scontent.flhe3-1.fna.fbcdn.net/v/t39.30808-6/123.jpg"))
        assertFalse(SafaSafetyPolicy.isFacebookStaticUiResource("https://video.xx.fbcdn.net/rsrc.php/clip.mp4"))
        assertFalse(SafaSafetyPolicy.isFacebookStaticUiResource("https://lookaside.fbsbx.com/lookasidecrawler/media/"))

        // Sprite dimensions recognized cleanly; full-frame photos rejected
        assertTrue(HumanImageClassifier.isUiSpriteDimensions(24, 800))
        assertTrue(HumanImageClassifier.isUiSpriteDimensions(48, 48))
        assertTrue(HumanImageClassifier.isUiSpriteDimensions(120, 420))
        assertFalse(HumanImageClassifier.isUiSpriteDimensions(640, 480))
        assertFalse(HumanImageClassifier.isUiSpriteDimensions(1200, 900))

        // Pure vector SVG data URIs allowed; embedded raster images & large PNG data URIs stay blocked
        val safeSvgIcon = "data:image/svg+xml;charset=utf-8," +
            "%3Csvg%20xmlns%3D'http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg'%20viewBox%3D'0%200%2024%2024'%3E" +
            "%3Cpath%20d%3D'" + "M1,1".repeat(150) + "'%2F%3E%3C%2Fsvg%3E"
        assertTrue(safeSvgIcon.length > SafaSafetyPolicy.MAX_INLINE_DATA_IMAGE_LENGTH)
        assertTrue(SafaSafetyPolicy.isSafeInlineSvgDataUri(safeSvgIcon))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest(safeSvgIcon))

        val unsafeSvgWithPhoto = "data:image/svg+xml;utf8,<svg><image href='https://evil.test/face.jpg'/></svg>"
        assertFalse(SafaSafetyPolicy.isSafeInlineSvgDataUri(unsafeSvgWithPhoto))
        val unsafeNestedRaster = "data:image/svg+xml;utf8,<svg><image href='data:image/png;base64,AAAA'/></svg>"
        assertFalse(SafaSafetyPolicy.isSafeInlineSvgDataUri(unsafeNestedRaster))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("data:image/png;base64," + "A".repeat(600)))
    }
}
