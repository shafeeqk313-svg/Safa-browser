package com.example

import com.example.safety.BlockedPageHtml
import com.example.safety.SafaSafetyPolicy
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
        }
    }

    @Test
    fun blocksAllRequiredMediaExtensions() {
        val extensions = listOf(
            ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".avif", ".bmp", ".ico", ".heic",
            ".mp4", ".webm", ".m3u8", ".ts", ".mov", ".avi", ".mkv", ".flv", ".ogg"
        )
        extensions.forEach { ext ->
            val url = "https://example.org/assets/sample$ext?v=1"
            assertTrue("Expected extension $ext to be blocked", SafaSafetyPolicy.shouldBlockRequest(url))
        }
    }

    @Test
    fun blocksAllRequiredMediaCdnHosts() {
        val hosts = listOf(
            "https://rr1---sn.googlevideo.com/videoplayback",
            "https://i.ytimg.com/vi/abc/hqdefault.jpg",
            "https://scontent.cdninstagram.com/v/t51",
            "https://video.xx.fbcdn.net/chunk",
            "https://v16.tiktokcdn.com/stream",
            "https://pbs.twimg.com/media/123",
            "https://video.twimg.com/ext_tw_video/123",
            "https://i.redd.it/photo",
            "https://v.redd.it/clip",
            "https://static.licdn.com/aero-v1/sc",
            "https://i.pinimg.com/originals/a/b/c"
        )
        hosts.forEach { url ->
            assertTrue("Expected CDN host blocked for $url", SafaSafetyPolicy.shouldBlockRequest(url))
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
        // Loop guard: calling again on the already-clean target MUST return null!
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
            "https://html.duckduckgo.com/html/?q=space&kp=1&kl=us-en",
            redirectedDdg
        )
        assertNull(SafaSafetyPolicy.redirectSearchMediaToTextOnly(redirectedDdg!!))

        assertEquals(
            "https://html.duckduckgo.com/html/?q=algebra&kp=1&kl=us-en",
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

        // German Wikipedia redirects cleanly to English Wikipedia; Urdu & English stay untouched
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
            "https://html.duckduckgo.com/html/?q=solar+system&kp=1&kl=us-en",
            SafaSafetyPolicy.resolveUserInput("solar system")
        )
        assertTrue(
            SafaSafetyPolicy.resolveUserInput("سائنس کیا ہے").contains("kl=pk-en")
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
    fun blocksDataImageUrisAndImageAcceptHeaders() {
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("data:image/png;base64,iVBORw0KGgo="))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("data:video/mp4;base64,AAAA"))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://example.org/dynamic", "image/webp,image/*,*/*;q=0.8"))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest("https://example.org/article", "text/html,application/xhtml+xml"))
    }

    @Test
    fun allowsFacebookLoginAssetsWhileBlockingFacebookMedia() {
        assertFalse(SafaSafetyPolicy.isBlockedDomain("https://www.facebook.com/login/"))
        assertFalse(SafaSafetyPolicy.isBlockedDomain("https://m.facebook.com/"))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/login.js"))
        assertFalse(SafaSafetyPolicy.shouldBlockRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/l/0,cross/styles.css"))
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
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://scontent.flhe3-1.fna.fbcdn.net/v/t39.30808-6/123"))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://video.xx.fbcdn.net/o1/v/t2/f2/chunk"))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://lookaside.fbsbx.com/lookasidecrawler/media/"))
        assertTrue(SafaSafetyPolicy.shouldBlockRequest("https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/photo.png"))
    }

    @Test
    fun blockedHtmlContainsRequiredUrduMessageAndEscapesHost() {
        val html = BlockedPageHtml.build("youtube.com<script>alert(1)</script>")
        assertTrue(html.contains("یہ ویب سائٹ اس براؤزر میں بند ہے۔ یہاں صرف تحریری اور علمی مواد کی اجازت ہے۔"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertNotNull(SafaSafetyPolicy.extractHost("https://m.youtube.com/watch?v=1"))
    }
}
