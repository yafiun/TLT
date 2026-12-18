package com.tlt.translator.browser

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.URLUtil
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.util.Locale

/** A file saved on disk, or a download queued with Android's DownloadManager. */
data class SavedFile(
    val displayName: String,
    val displayPath: String,
    val uriString: String?,
    val filePath: String?,
    val sizeBytes: Long,
)

/**
 * Saves files generated inside the WebView (the TLT canvas "Download .txt"
 * button creates a Blob download) into the device's Downloads folder.
 */
object DownloadSaver {

    const val DESTINATION_LABEL = "Internal storage/Download/TLT"

    /** Decodes base64 and saves the bytes, returning the saved file details. */
    fun saveBase64(
        context: Context,
        rawFileName: String,
        rawMimeType: String,
        base64Data: String,
    ): SavedFile {
        require(base64Data.length <= MAX_BASE64_CHARS) { "File is too large" }
        val bytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT)
        return saveBytes(context, rawFileName, rawMimeType, bytes)
    }

    /**
     * Saves bytes with the given name/mime. Android 10+ uses MediaStore
     * Downloads/TLT (no storage permission needed), with a fallback to the
     * app's external Downloads directory if MediaStore fails; Android 8–9
     * always uses the app directory.
     */
    fun saveBytes(
        context: Context,
        rawFileName: String,
        rawMimeType: String,
        bytes: ByteArray,
    ): SavedFile {
        val mimeType = rawMimeType.substringBefore(';').trim()
            .ifBlank { "application/octet-stream" }
        val fileName = sanitizeFileName(rawFileName, mimeType)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { saveToMediaStore(context, fileName, mimeType, bytes) }
                .getOrElse { saveToAppDownloads(context, fileName, bytes) }
        } else {
            saveToAppDownloads(context, fileName, bytes)
        }
    }

    /** Starts an HTTP(S) download through Android's DownloadManager. */
    fun startHttpDownload(
        context: Context,
        fileName: String,
        mimeType: String,
        url: String,
    ): SavedFile {
        val cleanName = sanitizeFileName(fileName, mimeType)
        val request = DownloadManager.Request(url.toUri()).apply {
            setTitle(cleanName)
            setMimeType(mimeType)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TLT/$cleanName")
        }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        return SavedFile(
            displayName = cleanName,
            displayPath = "$DESTINATION_LABEL/$cleanName",
            uriString = null,
            filePath = null,
            sizeBytes = 0L,
        )
    }

    /** Creates a pending file name from a download request (used for HTTP files). */
    fun suggestedHttpName(url: String, contentDisposition: String?, mimeType: String?): String {
        val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
        return sanitizeFileName(
            guessed,
            mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream",
        )
    }

    /** Strips path separators/control characters and makes sure a name has an extension. */
    fun sanitizeFileName(rawName: String, mimeType: String): String {
        val noPath = rawName.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = noPath
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .trim()
            .trim('.')
        val base = cleaned.ifBlank { "TLT_download" }

        val withExtension = if (base.contains('.')) {
            base
        } else {
            "$base.${extensionForMime(mimeType)}"
        }
        return withExtension.take(MAX_FILE_NAME_CHARS)
    }

    private fun extensionForMime(mimeType: String): String =
        when (mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)) {
            "text/plain" -> "txt"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            else -> "bin"
        }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): SavedFile {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/TLT/",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create download")
        try {
            resolver.openOutputStream(uri)?.use { stream -> stream.write(bytes) }
                ?: error("Could not open download")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
        val savedName = runCatching {
            resolver.query(
                uri,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: fileName
        return SavedFile(
            displayName = savedName,
            displayPath = "$DESTINATION_LABEL/$savedName",
            uriString = uri.toString(),
            filePath = null,
            sizeBytes = bytes.size.toLong(),
        )
    }

    private fun saveToAppDownloads(
        context: Context,
        fileName: String,
        bytes: ByteArray,
    ): SavedFile {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(baseDir, "TLT").apply { mkdirs() }
        var file = File(dir, fileName)
        if (file.exists()) {
            val dot = fileName.lastIndexOf('.')
            val stem = if (dot > 0) fileName.substring(0, dot) else fileName
            val ext = if (dot > 0) fileName.substring(dot) else ""
            var index = 1
            while (file.exists()) {
                file = File(dir, "$stem ($index)$ext")
                index++
            }
        }
        file.writeBytes(bytes)
        val uriString = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            ).toString()
        }.getOrNull()
        return SavedFile(
            displayName = file.name,
            displayPath = file.absolutePath,
            uriString = uriString,
            filePath = file.absolutePath,
            sizeBytes = bytes.size.toLong(),
        )
    }

    private const val MAX_BASE64_CHARS = 24_000_000
    private const val MAX_FILE_NAME_CHARS = 120
}
