package com.example.browser

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.safety.HumanImageFilter
import com.example.safety.SafaSafetyPolicy
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED
}

enum class DownloadVerdict {
    ALLOW_DOCUMENT,
    SCAN_IMAGE_FIRST,
    BLOCKED_DOMAIN,
    BLOCKED_VIDEO_OR_AUDIO,
    INVALID_URL
}

data class DownloadRecord(
    val id: Long,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val contentUri: String = "",
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val createdAt: Long = System.currentTimeMillis(),
    val systemDownloadId: Long = -1L
)

data class HomeShortcutItem(
    val url: String,
    val title: String,
    val host: String,
    val addedAt: Long
)

/**
 * Pure JVM download safety classification, filename sanitization, and JSON serialization
 * for downloads and Home Screen shortcuts.
 */
object DownloadPolicyHelper {

    const val MAX_DOWNLOAD_RECORDS = 100
    const val MAX_HOME_SHORTCUTS = 24

    fun classifyDownload(rawUrl: String, mimeType: String? = null): DownloadVerdict {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || !SafaSafetyPolicy.isAllowedWebScheme(trimmed)) {
            return DownloadVerdict.INVALID_URL
        }
        if (SafaSafetyPolicy.isBlockedDomain(trimmed)) {
            return DownloadVerdict.BLOCKED_DOMAIN
        }

        val mimeLower = mimeType.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
        if (mimeLower.startsWith("video/") || mimeLower.startsWith("audio/")) {
            return DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO
        }
        if (SafaSafetyPolicy.shouldBlockRequest(trimmed, mimeLower.ifBlank { null }, "GET", false)) {
            return DownloadVerdict.BLOCKED_VIDEO_OR_AUDIO
        }
        if (mimeLower.startsWith("image/") ||
            SafaSafetyPolicy.shouldScanImageRequest(trimmed, mimeLower.ifBlank { null }, "GET", false)
        ) {
            return DownloadVerdict.SCAN_IMAGE_FIRST
        }
        return DownloadVerdict.ALLOW_DOCUMENT
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = "bin"): String {
        val base = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBefore('?')
            .substringBefore('#')
            .replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]"), "_")
            .trim()
            .trim('.')
        val safe = if (base.isBlank()) "safa_download_${System.currentTimeMillis()}" else base
        val capped = if (safe.length > 96) {
            val ext = safe.substringAfterLast('.', "")
            if (ext.isNotBlank() && ext.length <= 8) {
                safe.substring(0, 95 - ext.length) + "." + ext
            } else {
                safe.substring(0, 96)
            }
        } else {
            safe
        }
        val cleanExt = fallbackExt.trimStart('.').lowercase(Locale.ROOT)
        return if (!capped.contains('.') && cleanExt.isNotBlank()) {
            "$capped.$cleanExt"
        } else {
            capped
        }
    }

    fun extensionFromMime(mimeType: String?): String {
        val clean = mimeType.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
        return when (clean) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/svg+xml" -> "svg"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "text/plain" -> "txt"
            else -> "bin"
        }
    }

    fun addOrUpdateShortcut(
        existing: List<HomeShortcutItem>,
        rawUrl: String,
        rawTitle: String,
        nowMs: Long
    ): List<HomeShortcutItem> {
        if (!BrowserDataSerializer.isBookmarkableUrl(rawUrl)) return existing
        val normalized = BrowserDataSerializer.normalizeBookmarkUrl(rawUrl)
        val host = SafaSafetyPolicy.formatDisplayHost(rawUrl)
        val title = rawTitle.trim().take(48).ifBlank { host.ifBlank { rawUrl } }
        val newItem = HomeShortcutItem(
            url = rawUrl.trim(),
            title = title,
            host = host,
            addedAt = nowMs
        )
        val filtered = existing.filterNot {
            BrowserDataSerializer.normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true)
        }
        return (listOf(newItem) + filtered).take(MAX_HOME_SHORTCUTS)
    }

    fun removeShortcut(existing: List<HomeShortcutItem>, rawUrl: String): List<HomeShortcutItem> {
        val normalized = BrowserDataSerializer.normalizeBookmarkUrl(rawUrl)
        return existing.filterNot {
            BrowserDataSerializer.normalizeBookmarkUrl(it.url).equals(normalized, ignoreCase = true)
        }
    }

    fun serializeDownloads(items: List<DownloadRecord>): String = buildString {
        append('[')
        items.take(MAX_DOWNLOAD_RECORDS).forEachIndexed { index, item ->
            if (index > 0) append(',')
            append('{')
            append("\"id\":"); append(item.id); append(',')
            append("\"fileName\":"); append(BrowserDataSerializer.escapeJsonString(item.fileName)); append(',')
            append("\"url\":"); append(BrowserDataSerializer.escapeJsonString(item.url)); append(',')
            append("\"mimeType\":"); append(BrowserDataSerializer.escapeJsonString(item.mimeType)); append(',')
            append("\"contentUri\":"); append(BrowserDataSerializer.escapeJsonString(item.contentUri)); append(',')
            append("\"status\":"); append(BrowserDataSerializer.escapeJsonString(item.status.name)); append(',')
            append("\"createdAt\":"); append(item.createdAt); append(',')
            append("\"systemDownloadId\":"); append(item.systemDownloadId)
            append('}')
        }
        append(']')
    }

    fun parseDownloads(json: String?): List<DownloadRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return BrowserDataSerializer.parseJsonObjectList(json).mapNotNull { obj ->
            val id = obj["id"]?.toLongOrNull() ?: return@mapNotNull null
            val url = (obj["url"] ?: "").trim()
            if (url.isEmpty()) return@mapNotNull null
            val status = try {
                DownloadStatus.valueOf(obj["status"] ?: DownloadStatus.COMPLETED.name)
            } catch (_: Exception) {
                DownloadStatus.COMPLETED
            }
            DownloadRecord(
                id = id,
                fileName = obj["fileName"]?.ifBlank { "download" } ?: "download",
                url = url,
                mimeType = obj["mimeType"].orEmpty(),
                contentUri = obj["contentUri"].orEmpty(),
                status = status,
                createdAt = obj["createdAt"]?.toLongOrNull() ?: 0L,
                systemDownloadId = obj["systemDownloadId"]?.toLongOrNull() ?: -1L
            )
        }
    }

    fun serializeShortcuts(items: List<HomeShortcutItem>): String = buildString {
        append('[')
        items.take(MAX_HOME_SHORTCUTS).forEachIndexed { index, item ->
            if (index > 0) append(',')
            append('{')
            append("\"url\":"); append(BrowserDataSerializer.escapeJsonString(item.url)); append(',')
            append("\"title\":"); append(BrowserDataSerializer.escapeJsonString(item.title)); append(',')
            append("\"host\":"); append(BrowserDataSerializer.escapeJsonString(item.host)); append(',')
            append("\"addedAt\":"); append(item.addedAt)
            append('}')
        }
        append(']')
    }

    fun parseShortcuts(json: String?): List<HomeShortcutItem> {
        if (json.isNullOrBlank()) return emptyList()
        return BrowserDataSerializer.parseJsonObjectList(json).mapNotNull { obj ->
            val url = (obj["url"] ?: "").trim()
            if (!BrowserDataSerializer.isBookmarkableUrl(url)) return@mapNotNull null
            val host = obj["host"]?.takeIf { it.isNotBlank() } ?: SafaSafetyPolicy.formatDisplayHost(url)
            val title = obj["title"]?.takeIf { it.isNotBlank() } ?: host
            HomeShortcutItem(
                url = url,
                title = title,
                host = host,
                addedAt = obj["addedAt"]?.toLongOrNull() ?: 0L
            )
        }
    }
}

/**
 * Handles safe file downloads via Android DownloadManager and ML-Kit-verified
 * image downloads saved to Downloads/SafaBrowser.
 */
class SafaDownloadController(
    context: Context,
    private val humanImageFilter: HumanImageFilter
) {
    private val appContext = context.applicationContext
    private val downloadManager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    sealed interface ImageSaveOutcome {
        data class Saved(val fileName: String, val mimeType: String, val contentUri: String) : ImageSaveOutcome
        data object BlockedHuman : ImageSaveOutcome
        data object BlockedMedia : ImageSaveOutcome
        data object Failed : ImageSaveOutcome
    }

    fun guessSafeFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        val guessed = try {
            URLUtil.guessFileName(url, contentDisposition, mimeType)
        } catch (_: Exception) {
            url.substringAfterLast('/')
        }
        val fallbackExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: DownloadPolicyHelper.extensionFromMime(mimeType)
        return DownloadPolicyHelper.sanitizeFileName(guessed, fallbackExt)
    }

    fun enqueueDocumentDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ): Pair<Long, String>? {
        return try {
            val fileName = guessSafeFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Safa Browser download")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "$SUBFOLDER_NAME/$fileName"
                )
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType.substringBefore(';').trim())
                }
                addRequestHeader("Accept-Language", SafaSafetyPolicy.ACCEPT_LANGUAGE_HEADER)
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = try {
                    CookieManager.getInstance().getCookie(url)
                } catch (_: Exception) {
                    null
                }
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
            }
            val sysId = downloadManager.enqueue(request)
            sysId to fileName
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Screens an image through on-device ML Kit before writing it to Downloads/SafaBrowser.
     * MUST be called on a background thread (e.g. Dispatchers.IO).
     */
    fun downloadAndSaveVerifiedImage(
        url: String,
        userAgent: String?,
        referer: String?
    ): ImageSaveOutcome {
        return when (val result = humanImageFilter.fetchVerifiedSafeImageBytes(url, userAgent, referer)) {
            is HumanImageFilter.SafeImageDownloadResult.BlockedHuman -> ImageSaveOutcome.BlockedHuman
            is HumanImageFilter.SafeImageDownloadResult.BlockedMedia -> ImageSaveOutcome.BlockedMedia
            is HumanImageFilter.SafeImageDownloadResult.Failed -> ImageSaveOutcome.Failed
            is HumanImageFilter.SafeImageDownloadResult.Allowed -> {
                val ext = DownloadPolicyHelper.extensionFromMime(result.mimeType)
                val rawName = URLUtil.guessFileName(url, null, result.mimeType)
                    .takeIf { it.isNotBlank() && !it.startsWith("downloadfile") }
                    ?: "safa_image_${System.currentTimeMillis()}.$ext"
                val fileName = DownloadPolicyHelper.sanitizeFileName(rawName, ext)
                val savedUri = writeBytesToDownloads(fileName, result.mimeType, result.bytes)
                if (savedUri != null) {
                    ImageSaveOutcome.Saved(fileName, result.mimeType, savedUri)
                } else {
                    ImageSaveOutcome.Failed
                }
            }
        }
    }

    private fun writeBytesToDownloads(fileName: String, mimeType: String, bytes: ByteArray): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                val wrote = resolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                    true
                } ?: false
                if (!wrote) {
                    resolver.delete(uri, null, null)
                    return null
                }
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, doneValues, null, null)
                uri.toString()
            } else {
                @Suppress("DEPRECATION")
                val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val folder = File(root, SUBFOLDER_NAME).apply { mkdirs() }
                var target = File(folder, fileName)
                if (target.exists()) {
                    val stem = fileName.substringBeforeLast('.')
                    val ext = fileName.substringAfterLast('.', "")
                    val suffix = System.currentTimeMillis() % 10000
                    target = File(folder, if (ext.isNotBlank()) "${stem}_$suffix.$ext" else "${stem}_$suffix")
                }
                FileOutputStream(target).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(target.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Uri.fromFile(target).toString()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun queryDownloadResult(systemDownloadId: Long): Pair<DownloadStatus, String>? {
        return try {
            val query = DownloadManager.Query().setFilterById(systemDownloadId)
            downloadManager.query(query)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val statusCode = if (statusCol >= 0) cursor.getInt(statusCol) else DownloadManager.STATUS_FAILED
                val uriString = downloadManager.getUriForDownloadedFile(systemDownloadId)?.toString().orEmpty()
                val mapped = when (statusCode) {
                    DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
                    DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                    else -> DownloadStatus.DOWNLOADING
                }
                mapped to uriString
            }
        } catch (_: Exception) {
            null
        }
    }

    fun openDownloadedFile(context: Context, record: DownloadRecord): Boolean {
        return try {
            val uri = when {
                record.contentUri.isNotBlank() -> Uri.parse(record.contentUri)
                record.systemDownloadId >= 0L -> downloadManager.getUriForDownloadedFile(record.systemDownloadId)
                else -> null
            } ?: return openSystemDownloads(context)

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, record.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSystemDownloads(context: Context): Boolean {
        return try {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val SUBFOLDER_NAME = "SafaBrowser"
    }
}

/**
 * Creates pinned Android launcher shortcuts that open directly inside Safa Browser
 * with all permanent protections active.
 */
object SafaShortcutHelper {

    const val EXTRA_OPEN_URL = "com.example.safabrowser.EXTRA_OPEN_URL"

    fun extractSafeShortcutUrl(intent: Intent?): String? {
        val raw = intent?.getStringExtra(EXTRA_OPEN_URL)?.trim().orEmpty()
        if (raw.isEmpty() || !SafaSafetyPolicy.isAllowedWebScheme(raw)) return null
        return raw
    }

    fun requestPinToPhoneHome(context: Context, title: String, rawUrl: String): Boolean {
        if (!BrowserDataSerializer.isBookmarkableUrl(rawUrl)) return false
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false

        val host = SafaSafetyPolicy.formatDisplayHost(rawUrl)
        val cleanTitle = title.trim().ifBlank { host.ifBlank { "Safa Link" } }
        val badge = BrowserDataSerializer.badgeFromTitleOrHost(cleanTitle, host)
        val normalized = BrowserDataSerializer.normalizeBookmarkUrl(rawUrl)
        val shortcutId = "safa_shortcut_${abs(normalized.hashCode())}"

        val launchIntent = Intent(Intent.ACTION_VIEW).apply {
            setClassName(context.packageName, "com.example.MainActivity")
            putExtra(EXTRA_OPEN_URL, rawUrl.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        val info = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(cleanTitle.take(24))
            .setLongLabel(cleanTitle.take(48))
            .setIcon(IconCompat.createWithBitmap(createBadgeBitmap(badge)))
            .setIntent(launchIntent)
            .build()

        return try {
            ShortcutManagerCompat.requestPinShortcut(context, info, null)
        } catch (_: Exception) {
            false
        }
    }

    private fun createBadgeBitmap(badge: String): Bitmap {
        val sizePx = 192
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F6B4E")
        }
        canvas.drawRoundRect(RectF(8f, 8f, sizePx - 8f, sizePx - 8f), 44f, 44f, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8CF0C4")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(14f, 14f, sizePx - 14f, sizePx - 14f), 40f, 40f, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (badge.length <= 1) 88f else 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val textY = (sizePx / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(badge.take(2), sizePx / 2f, textY, textPaint)
        return bitmap
    }
}
