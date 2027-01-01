package com.example.safety

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.webkit.CookieManager
import android.webkit.WebResourceResponse
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure JVM helper rules for human-photo classification and bitmap sizing.
 * Separated from Android/ML Kit classes so unit tests run directly on JVM.
 */
object HumanImageClassifier {

    const val PRIMARY_LABEL_THRESHOLD = 0.38f
    const val SECONDARY_LABEL_THRESHOLD = 0.55f
    const val MAX_SCAN_DIMENSION_PX = 640
    const val TINY_ICON_MAX_PX = 28

    /**
     * Strong human/face/body labels — any match at or above [PRIMARY_LABEL_THRESHOLD] blocks the image.
     */
    val PRIMARY_HUMAN_LABELS: Set<String> = setOf(
        "person",
        "human",
        "people",
        "crowd",
        "audience",
        "face",
        "head",
        "portrait",
        "selfie",
        "man",
        "woman",
        "boy",
        "girl",
        "child",
        "baby",
        "toddler",
        "teen",
        "adult",
        "elderly",
        "gentleman",
        "lady",
        "smile",
        "smiling",
        "beard",
        "mustache",
        "moustache",
        "hair",
        "hairstyle",
        "eyebrow",
        "eyelash",
        "forehead",
        "jaw",
        "chin",
        "cheek",
        "nose",
        "mouth",
        "lip",
        "lips",
        "ear",
        "neck",
        "shoulder",
        "flesh",
        "skin",
        "human body",
        "body",
        "bride",
        "groom",
        "couple",
        "family",
        "team",
        "athlete",
        "player",
        "soldier",
        "officer",
        "doctor",
        "nurse",
        "chef",
        "singer",
        "dancer",
        "actor",
        "worker",
        "student",
        "cyclist",
        "pedestrian",
        "passenger",
        "avatar",
        "clown",
        "superhero"
    )

    /**
     * Secondary human-related cues — matched at a higher threshold ([SECONDARY_LABEL_THRESHOLD])
     * to catch distant bodies/portraits while minimizing false positives on buildings, flowers, or books.
     */
    val SECONDARY_HUMAN_LABELS: Set<String> = setOf(
        "clothing",
        "fashion",
        "model",
        "dress",
        "suit",
        "shirt",
        "jacket",
        "outerwear",
        "jeans",
        "hat",
        "headgear",
        "sunglasses",
        "glasses",
        "hand",
        "finger",
        "arm",
        "leg",
        "foot",
        "waist",
        "thigh",
        "knee",
        "ankle",
        "muscle",
        "standing",
        "sitting",
        "walking",
        "running",
        "jumping",
        "wedding",
        "concert",
        "statue",
        "bust",
        "mannequin",
        "doll",
        "action figure"
    )

    fun isHumanLabelMatch(labels: List<Pair<String, Float>>): Boolean {
        for ((rawLabel, confidence) in labels) {
            val label = rawLabel.trim().lowercase(Locale.ROOT)
            if (confidence >= PRIMARY_LABEL_THRESHOLD && label in PRIMARY_HUMAN_LABELS) {
                return true
            }
            if (confidence >= SECONDARY_LABEL_THRESHOLD && label in SECONDARY_HUMAN_LABELS) {
                return true
            }
        }
        return false
    }

    fun isTinyIcon(width: Int, height: Int, maxIconDim: Int = TINY_ICON_MAX_PX): Boolean {
        return width in 1..maxIconDim && height in 1..maxIconDim
    }

    /**
     * Identifies static UI icon sheets/badges (Like, Comment, Share, toolbar icons) served
     * from a site's immutable UI resource bundle (never applied to user-photo hosts).
     */
    fun isUiSpriteDimensions(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        val minSide = minOf(width, height)
        val maxSide = maxOf(width, height)
        return (width <= 96 && height <= 96) ||
            (minSide <= 256 && maxSide >= (minSide * 1.6f)) ||
            (maxSide <= 512 && minSide <= 128)
    }

    fun computeInSampleSize(width: Int, height: Int, maxDim: Int = MAX_SCAN_DIMENSION_PX): Int {
        if (width <= 0 || height <= 0 || maxDim <= 0) return 1
        var sampleSize = 1
        val largest = maxOf(width, height)
        while ((largest / sampleSize) > maxDim) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * Allows pure vector UI SVGs while rejecting SVGs that embed raster photos via <image> or data:image/.
     */
    fun isSvgSafe(svgText: String): Boolean {
        val lower = svgText.lowercase(Locale.ROOT)
        if (lower.contains("<image") || lower.contains("data:image/")) {
            return false
        }
        return true
    }
}

/**
 * On-device fail-closed human image filter powered by bundled Google ML Kit
 * Face Detection and Image Labeling. Runs synchronously on WebView's background
 * IO thread inside shouldInterceptRequest so unscreened human photos never flash on screen.
 */
class HumanImageFilter(context: Context) {

    data class FilterResult(
        val response: WebResourceResponse,
        val wasBlocked: Boolean
    )

    sealed interface SafeImageDownloadResult {
        data class Allowed(val mimeType: String, val bytes: ByteArray) : SafeImageDownloadResult
        data object BlockedHuman : SafeImageDownloadResult
        data object BlockedMedia : SafeImageDownloadResult
        data object Failed : SafeImageDownloadResult
    }

    private data class CachedImage(
        val mimeType: String,
        val bytes: ByteArray
    )

    private val appContext = context.applicationContext
    private val closed = AtomicBoolean(false)
    private val faceDetectorInitialized = AtomicBoolean(false)
    private val imageLabelerInitialized = AtomicBoolean(false)

    private val faceDetector: FaceDetector by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ensureMlKitDirectory()
        faceDetectorInitialized.set(true)
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.06f)
                .build()
        )
    }

    private val imageLabeler: ImageLabeler by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ensureMlKitDirectory()
        imageLabelerInitialized.set(true)
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.36f)
                .build()
        )
    }

    private fun ensureMlKitDirectory() {
        try {
            val dir = File(appContext.filesDir, "com.google.mlkit.acceleration")
            if (!dir.exists()) {
                dir.mkdirs()
            }
        } catch (_: Exception) {
        }
    }

    // True = blocked (contains human/face/invalid), False = verified safe non-human image
    private val verdictCache = LruCache<String, Boolean>(400)

    // Bounded in-memory cache for verified safe images (up to 12 MB total, max 1 MB per image)
    private val safeBytesCache = object : LruCache<String, CachedImage>(MAX_SAFE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: CachedImage): Int = value.bytes.size
    }

    // Short cooldown cache for failed/timed-out image URLs so scrolling doesn't choke WebView IO threads
    private val recentFailureCache = LruCache<String, Long>(200)

    // Limit simultaneous network fetches + ML Kit scans so WebView's IO threads stay free for page APIs
    private val scanSemaphore = Semaphore(3)

    fun fetchAndFilterImage(
        rawUrl: String,
        requestHeaders: Map<String, String>,
        userAgent: String?
    ): FilterResult {
        if (closed.get()) return blockedResult()
        val url = rawUrl.trim()
        if (url.isEmpty() || !SafaSafetyPolicy.isAllowedWebScheme(url)) {
            return blockedResult()
        }

        val isFbUiSpriteCandidate = SafaSafetyPolicy.isFacebookStaticUiResource(url)

        // Fast path: check cached verdict, safe bytes, and recent failure cooldown
        val cachedVerdict = verdictCache.get(url)
        if (cachedVerdict == true && !isFbUiSpriteCandidate) {
            return blockedResult()
        }
        if (cachedVerdict == false) {
            val cachedImage = safeBytesCache.get(url)
            if (cachedImage != null) {
                return allowedResult(cachedImage.mimeType, cachedImage.bytes, requestHeaders)
            }
        }
        val lastFailMs = recentFailureCache.get(url)
        if (lastFailMs != null && (System.currentTimeMillis() - lastFailMs) < FAILURE_COOLDOWN_MS) {
            return blockedResult()
        }

        // Facebook static UI icon sprites (Like/Comment/Share) must never starve behind heavy feed-photo scans
        val acquired = if (isFbUiSpriteCandidate) {
            true
        } else {
            try {
                scanSemaphore.tryAcquire(SEMAPHORE_WAIT_MS, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        }
        if (!acquired) {
            return blockedResult()
        }

        try {
            if (closed.get()) return blockedResult()

            val downloaded = downloadImageFollowingSafeRedirects(url, requestHeaders, userAgent)
            if (downloaded == null) {
                recentFailureCache.put(url, System.currentTimeMillis())
                return blockedResult()
            }

            val mimeType = downloaded.mimeType
            val bytes = downloaded.bytes

            // Permanently block videos & audio even if requested via an image tag/extension
            if (mimeType.startsWith("video/") || mimeType.startsWith("audio/")) {
                verdictCache.put(url, true)
                return blockedResult()
            }

            // Allow pure vector SVGs without embedded raster photos
            if (mimeType == "image/svg+xml") {
                val safe = bytes.size <= MAX_SVG_BYTES &&
                    HumanImageClassifier.isSvgSafe(String(bytes, Charsets.UTF_8))
                verdictCache.put(url, !safe)
                return if (safe) {
                    cacheSafeIfEligible(url, mimeType, bytes)
                    allowedResult(mimeType, bytes, requestHeaders)
                } else {
                    blockedResult()
                }
            }

            // Allow tiny favicons cleanly
            if (mimeType == "image/x-icon" || mimeType == "image/vnd.microsoft.icon") {
                verdictCache.put(url, false)
                cacheSafeIfEligible(url, mimeType, bytes)
                return allowedResult(mimeType, bytes, requestHeaders)
            }

            // Fail-closed for any non-image payload
            if (!mimeType.startsWith("image/")) {
                return blockedResult()
            }

            // Step 1: Read dimensions only
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val width = boundsOpts.outWidth
            val height = boundsOpts.outHeight
            if (width <= 0 || height <= 0) {
                // Fail-closed if image cannot be decoded (e.g. unsupported AVIF/HEIC or corrupt bytes)
                return blockedResult()
            }

            // Allow tiny UI icons/badges that cannot display a clear human face
            if (HumanImageClassifier.isTinyIcon(width, height)) {
                verdictCache.put(url, false)
                cacheSafeIfEligible(url, mimeType, bytes)
                return allowedResult(mimeType, bytes, requestHeaders)
            }

            // Allow Facebook's static UI icon sprites (Like/Comment/Share/toolbar monochrome sprites)
            // strictly from static.*.fbcdn.net/rsrc.php/ so icon sheets aren't blocked by hand/thumb labels
            if (isFbUiSpriteCandidate &&
                (mimeType == "image/png" || mimeType == "image/webp" || mimeType == "image/gif") &&
                HumanImageClassifier.isUiSpriteDimensions(width, height)
            ) {
                verdictCache.put(url, false)
                cacheSafeIfEligible(url, mimeType, bytes)
                return allowedResult(mimeType, bytes, requestHeaders)
            }

            // Step 2: Decode downsampled bitmap for fast, low-memory ML Kit screening
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = HumanImageClassifier.computeInSampleSize(width, height)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return blockedResult()

            // For non-strip transparent PNG/WebP icon sheets on static.*.fbcdn.net/rsrc.php/,
            // still allow if they carry alpha transparency and compact sprite dimensions
            val isTransparentFbSprite = isFbUiSpriteCandidate &&
                (mimeType == "image/png" || mimeType == "image/webp") &&
                maxOf(width, height) <= 1024 &&
                bitmap.hasAlpha()
            if (isTransparentFbSprite) {
                bitmap.recycle()
                verdictCache.put(url, false)
                cacheSafeIfEligible(url, mimeType, bytes)
                return allowedResult(mimeType, bytes, requestHeaders)
            }

            val containsHuman = try {
                scanBitmapForHuman(bitmap)
            } finally {
                bitmap.recycle()
            }

            // If ML Kit failed/timed out, fail closed without permanently poisoning verdict cache
            if (containsHuman == null) {
                return blockedResult()
            }

            verdictCache.put(url, containsHuman)
            if (containsHuman) {
                return blockedResult()
            }

            cacheSafeIfEligible(url, mimeType, bytes)
            return allowedResult(mimeType, bytes, requestHeaders)
        } catch (_: OutOfMemoryError) {
            return blockedResult()
        } catch (_: Exception) {
            return blockedResult()
        } finally {
            if (!isFbUiSpriteCandidate) {
                scanSemaphore.release()
            }
        }
    }

    /**
     * Downloads and verifies a static image on a background thread through the same fail-closed
     * ML Kit face & human-label pipeline before saving it to the user's Downloads folder.
     */
    fun fetchVerifiedSafeImageBytes(
        rawUrl: String,
        userAgent: String?,
        referer: String? = null
    ): SafeImageDownloadResult {
        if (closed.get()) return SafeImageDownloadResult.Failed
        val url = rawUrl.trim()
        if (url.isEmpty() || !SafaSafetyPolicy.isAllowedWebScheme(url)) {
            return SafeImageDownloadResult.Failed
        }
        if (SafaSafetyPolicy.isBlockedDomain(url)) {
            return SafeImageDownloadResult.BlockedMedia
        }

        // Fast path: reuse verified cached bytes when the user downloads an image already on screen
        val cachedVerdict = verdictCache.get(url)
        if (cachedVerdict == true) {
            return SafeImageDownloadResult.BlockedHuman
        }
        if (cachedVerdict == false) {
            val cached = safeBytesCache.get(url)
            if (cached != null) {
                return SafeImageDownloadResult.Allowed(cached.mimeType, cached.bytes)
            }
        }

        val acquired = try {
            scanSemaphore.tryAcquire(5000L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!acquired) return SafeImageDownloadResult.Failed

        try {
            if (closed.get()) return SafeImageDownloadResult.Failed
            val headers = if (!referer.isNullOrBlank()) mapOf("Referer" to referer) else emptyMap()
            val downloaded = downloadImageFollowingSafeRedirects(url, headers, userAgent)
                ?: return SafeImageDownloadResult.Failed

            val mimeType = downloaded.mimeType
            val bytes = downloaded.bytes
            if (mimeType.startsWith("video/") || mimeType.startsWith("audio/")) {
                verdictCache.put(url, true)
                return SafeImageDownloadResult.BlockedMedia
            }
            if (mimeType == "image/svg+xml") {
                val safe = bytes.size <= MAX_SVG_BYTES &&
                    HumanImageClassifier.isSvgSafe(String(bytes, Charsets.UTF_8))
                verdictCache.put(url, !safe)
                return if (safe) {
                    cacheSafeIfEligible(url, mimeType, bytes)
                    SafeImageDownloadResult.Allowed(mimeType, bytes)
                } else {
                    SafeImageDownloadResult.BlockedHuman
                }
            }
            if (!mimeType.startsWith("image/")) {
                return SafeImageDownloadResult.Failed
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val width = boundsOpts.outWidth
            val height = boundsOpts.outHeight
            if (width <= 0 || height <= 0) {
                return SafeImageDownloadResult.Failed
            }

            if (HumanImageClassifier.isTinyIcon(width, height)) {
                verdictCache.put(url, false)
                cacheSafeIfEligible(url, mimeType, bytes)
                return SafeImageDownloadResult.Allowed(mimeType, bytes)
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = HumanImageClassifier.computeInSampleSize(width, height)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return SafeImageDownloadResult.Failed

            val containsHuman = try {
                scanBitmapForHuman(bitmap)
            } finally {
                bitmap.recycle()
            }

            if (containsHuman == null) return SafeImageDownloadResult.Failed
            verdictCache.put(url, containsHuman)
            if (containsHuman) return SafeImageDownloadResult.BlockedHuman

            cacheSafeIfEligible(url, mimeType, bytes)
            return SafeImageDownloadResult.Allowed(mimeType, bytes)
        } catch (_: OutOfMemoryError) {
            return SafeImageDownloadResult.Failed
        } catch (_: Exception) {
            return SafeImageDownloadResult.Failed
        } finally {
            scanSemaphore.release()
        }
    }

    /**
     * Runs face detection and image labeling concurrently with a single bounded timeout.
     * Returns true if a human face or human label is detected, false if verified safe,
     * or null if scanning errored/timed out (caller MUST fail closed).
     */
    private fun scanBitmapForHuman(bitmap: Bitmap): Boolean? {
        if (closed.get()) return null
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            val faceTask = faceDetector.process(inputImage)
            val labelTask = imageLabeler.process(inputImage)

            Tasks.await(
                Tasks.whenAllComplete(faceTask, labelTask),
                ML_KIT_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )

            if (faceTask.isSuccessful && !faceTask.result.isNullOrEmpty()) {
                return true
            }

            if (labelTask.isSuccessful && labelTask.result != null) {
                val pairs = labelTask.result.map { it.text to it.confidence }
                if (HumanImageClassifier.isHumanLabelMatch(pairs)) {
                    return true
                }
            }

            if (!faceTask.isSuccessful || !labelTask.isSuccessful) {
                return null
            }
            false
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadImageFollowingSafeRedirects(
        startUrl: String,
        requestHeaders: Map<String, String>,
        userAgent: String?
    ): CachedImage? {
        var currentUrl = startUrl
        val referer = requestHeaders.entries
            .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
            ?.value

        for (hop in 0..MAX_REDIRECTS) {
            if (!SafaSafetyPolicy.isAllowedWebScheme(currentUrl)) return null
            if (SafaSafetyPolicy.isBlockedDomain(currentUrl)) return null
            if (SafaSafetyPolicy.shouldBlockRequest(currentUrl, method = "GET", isForMainFrame = false)) {
                return null
            }

            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = true
                    setRequestProperty("Accept-Language", SafaSafetyPolicy.ACCEPT_LANGUAGE_HEADER)
                    setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/gif,image/*,*/*;q=0.5")
                    if (!userAgent.isNullOrBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    if (!referer.isNullOrBlank()) {
                        setRequestProperty("Referer", referer)
                    }
                    requestHeaders.entries.forEach { (key, value) ->
                        if (key.equals("Origin", ignoreCase = true) ||
                            key.equals("Sec-Fetch-Site", ignoreCase = true) ||
                            key.equals("Sec-Fetch-Dest", ignoreCase = true) ||
                            key.equals("Sec-Fetch-Mode", ignoreCase = true)
                        ) {
                            if (value.isNotBlank()) {
                                setRequestProperty(key, value)
                            }
                        }
                    }
                    val cookies = try {
                        CookieManager.getInstance().getCookie(currentUrl)
                    } catch (_: Exception) {
                        null
                    }
                    if (!cookies.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookies)
                    }
                }

                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")?.trim() ?: return null
                    val nextUrl = try {
                        URI(currentUrl).resolve(location).toString()
                    } catch (_: Exception) {
                        return null
                    }
                    currentUrl = nextUrl
                    continue
                }

                if (code != HttpURLConnection.HTTP_OK) {
                    try {
                        connection.errorStream?.close()
                    } catch (_: Exception) {
                    }
                    return null
                }

                val contentTypeRaw = connection.contentType.orEmpty()
                val mimeType = contentTypeRaw
                    .substringBefore(';')
                    .trim()
                    .lowercase(Locale.ROOT)
                    .ifEmpty { guessMimeTypeFromUrl(currentUrl) }

                if (mimeType.startsWith("video/") || mimeType.startsWith("audio/")) {
                    return CachedImage(mimeType, ByteArray(0))
                }
                if (!mimeType.startsWith("image/")) {
                    return null
                }

                val contentLength = connection.contentLengthLong
                if (contentLength > MAX_IMAGE_BYTES) return null

                val maxBytes = if (mimeType == "image/svg+xml") MAX_SVG_BYTES else MAX_IMAGE_BYTES
                val bytes = readBoundedBytes(connection.inputStream, maxBytes) ?: return null
                return CachedImage(mimeType, bytes)
            } finally {
                connection?.disconnect()
            }
        }
        return null
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            return if (total > 0) output.toByteArray() else null
        }
    }

    private fun guessMimeTypeFromUrl(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return when {
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
            path.endsWith(".png") -> "image/png"
            path.endsWith(".webp") -> "image/webp"
            path.endsWith(".gif") -> "image/gif"
            path.endsWith(".bmp") -> "image/bmp"
            path.endsWith(".svg") -> "image/svg+xml"
            path.endsWith(".ico") -> "image/x-icon"
            path.endsWith(".avif") -> "image/avif"
            path.endsWith(".heic") || path.endsWith(".heif") -> "image/heic"
            else -> ""
        }
    }

    private fun cacheSafeIfEligible(url: String, mimeType: String, bytes: ByteArray) {
        if (bytes.size <= MAX_SINGLE_CACHED_IMAGE_BYTES) {
            safeBytesCache.put(url, CachedImage(mimeType, bytes))
        }
    }

    private fun allowedResult(
        mimeType: String,
        bytes: ByteArray,
        requestHeaders: Map<String, String> = emptyMap()
    ): FilterResult {
        val origin = requestHeaders.entries
            .firstOrNull { it.key.equals("Origin", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() && it != "null" }
        val headers = buildMap {
            put("Cache-Control", "public, max-age=3600")
            put("X-Safa-Image-Filter", "verified-safe")
            // Include CORS headers so CSS mask-image / cross-origin UI sprites (e.g. Facebook Like/Comment/Share icons) render properly
            put("Access-Control-Allow-Origin", origin ?: "*")
            if (origin != null) {
                put("Vary", "Origin")
                put("Access-Control-Allow-Credentials", "true")
            }
            put("Timing-Allow-Origin", "*")
        }
        return FilterResult(
            response = WebResourceResponse(
                mimeType,
                null,
                HttpURLConnection.HTTP_OK,
                "OK",
                headers,
                ByteArrayInputStream(bytes)
            ),
            wasBlocked = false
        )
    }

    private fun blockedResult(): FilterResult {
        return FilterResult(
            response = WebResourceResponse(
                "text/plain",
                "UTF-8",
                ByteArrayInputStream(ByteArray(0))
            ),
            wasBlocked = true
        )
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            if (faceDetectorInitialized.get()) {
                try {
                    faceDetector.close()
                } catch (_: Exception) {
                }
            }
            if (imageLabelerInitialized.get()) {
                try {
                    imageLabeler.close()
                } catch (_: Exception) {
                }
            }
            safeBytesCache.evictAll()
            recentFailureCache.evictAll()
        }
    }

    companion object {
        private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024 // 5 MB
        private const val MAX_SVG_BYTES = 256 * 1024 // 256 KB
        private const val MAX_SAFE_CACHE_BYTES = 12 * 1024 * 1024 // 12 MB
        private const val MAX_SINGLE_CACHED_IMAGE_BYTES = 1 * 1024 * 1024 // 1 MB
        private const val CONNECT_TIMEOUT_MS = 2500
        private const val READ_TIMEOUT_MS = 3000
        private const val SEMAPHORE_WAIT_MS = 1500L
        private const val FAILURE_COOLDOWN_MS = 15_000L
        private const val ML_KIT_TIMEOUT_SECONDS = 3L
        private const val MAX_REDIRECTS = 5
    }
}
