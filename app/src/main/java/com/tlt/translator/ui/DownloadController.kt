package com.tlt.translator.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import com.tlt.translator.browser.DownloadSaver
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** A file waiting for the user to confirm/rename before it is saved. */
data class PendingDownload(
    val id: String,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val url: String?,
    val bytes: ByteArray?,
)

/** One entry on the Chrome-style Downloads page. */
data class DownloadRecord(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val displayPath: String,
    val uriString: String?,
    val filePath: String?,
    val timestamp: Long,
    val status: String,
)

/**
 * Owns the pending-download dialog state and the persisted Downloads list.
 * Files are saved to Downloads/TLT through [DownloadSaver].
 */
class DownloadController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("tlt_downloads", Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    val downloads = mutableStateListOf<DownloadRecord>()
    var pending by mutableStateOf<PendingDownload?>(null)
        private set

    init {
        load()
    }

    /** Called from the JavaScript bridge thread when a Blob download is intercepted. */
    fun requestBlobDownload(fileName: String, mimeType: String, base64Data: String) {
        if (base64Data.length > MAX_BASE64_CHARS) {
            showToast("Download failed: file is too large")
            return
        }
        val result = runCatching {
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)
            val mime = mimeType.substringBefore(';').trim().ifBlank { "application/octet-stream" }
            val name = DownloadSaver.sanitizeFileName(
                fileName.ifBlank { "TLT_download" },
                mime,
            )
            PendingDownload(
                id = UUID.randomUUID().toString(),
                originalName = name,
                mimeType = mime,
                sizeBytes = bytes.size.toLong(),
                url = null,
                bytes = bytes,
            )
        }
        mainHandler.post {
            result.fold(
                onSuccess = { pending = it },
                onFailure = { error ->
                    showToast(
                        "Download failed" + (error.message?.let { ": $it" } ?: ""),
                    )
                },
            )
        }
    }

    /** Called from WebView's DownloadListener for HTTP(S) files. */
    fun requestHttpDownload(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
    ) {
        val mime = mimeType?.substringBefore(';')?.trim()?.ifBlank { null }
            ?: "application/octet-stream"
        val name = DownloadSaver.suggestedHttpName(url, contentDisposition, mime)
        pending = PendingDownload(
            id = UUID.randomUUID().toString(),
            originalName = name,
            mimeType = mime,
            sizeBytes = contentLength.coerceAtLeast(0L),
            url = url,
            bytes = null,
        )
    }

    fun cancelPending() {
        pending = null
    }

    fun confirmPending(newName: String) {
        val request = pending ?: return
        val cleanName = DownloadSaver.sanitizeFileName(newName, request.mimeType)
        pending = null

        if (request.url != null) {
            runCatching {
                DownloadSaver.startHttpDownload(
                    context = appContext,
                    fileName = cleanName,
                    mimeType = request.mimeType,
                    url = request.url,
                )
            }.onSuccess { saved ->
                addRecord(
                    DownloadRecord(
                        id = UUID.randomUUID().toString(),
                        name = saved.displayName,
                        mimeType = request.mimeType,
                        sizeBytes = request.sizeBytes,
                        displayPath = saved.displayPath,
                        uriString = null,
                        filePath = null,
                        timestamp = System.currentTimeMillis(),
                        status = STATUS_DOWNLOADING,
                    ),
                )
                showToast("Downloading to ${saved.displayPath}")
            }.onFailure { error ->
                showToast("Download failed" + (error.message?.let { ": $it" } ?: ""))
            }
            return
        }

        val bytes = request.bytes
        if (bytes == null) {
            showToast("Download failed")
            return
        }
        runCatching {
            DownloadSaver.saveBytes(appContext, cleanName, request.mimeType, bytes)
        }.onSuccess { saved ->
            addRecord(
                DownloadRecord(
                    id = UUID.randomUUID().toString(),
                    name = saved.displayName,
                    mimeType = request.mimeType,
                    sizeBytes = saved.sizeBytes,
                    displayPath = saved.displayPath,
                    uriString = saved.uriString,
                    filePath = saved.filePath,
                    timestamp = System.currentTimeMillis(),
                    status = STATUS_COMPLETED,
                ),
            )
            showToast("Downloaded ${saved.displayName} to ${saved.displayPath}")
        }.onFailure { error ->
            showToast("Download failed" + (error.message?.let { ": $it" } ?: ""))
        }
    }

    fun delete(record: DownloadRecord) {
        downloads.removeAll { it.id == record.id }
        persist()
        val filePath = record.filePath
        if (filePath != null) {
            runCatching { File(filePath).delete() }
        } else {
            val uriString = record.uriString
            if (uriString != null) {
                val uri = uriString.toUri()
                if (uri.scheme == "content") {
                    runCatching { appContext.contentResolver.delete(uri, null, null) }
                }
            }
        }
        showToast("Removed from downloads")
    }

    fun open(record: DownloadRecord): Boolean {
        val uriString = record.uriString ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriString.toUri(), record.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            appContext.startActivity(Intent.createChooser(intent, "Open with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.isSuccess
        if (!opened) showToast("No app can open this file")
        return opened
    }

    fun share(record: DownloadRecord): Boolean {
        val uriString = record.uriString ?: return false
        val uri: Uri = uriString.toUri()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = record.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, record.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val shared = runCatching {
            appContext.startActivity(Intent.createChooser(intent, "Share file").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.isSuccess
        if (!shared) showToast("No app can share this file")
        return shared
    }

    fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun addRecord(record: DownloadRecord) {
        downloads.add(0, record)
        while (downloads.size > MAX_HISTORY) {
            downloads.removeAt(downloads.size - 1)
        }
        persist()
    }

    private fun persist() {
        val array = JSONArray()
        for (record in downloads) {
            array.put(
                JSONObject()
                    .put("id", record.id)
                    .put("name", record.name)
                    .put("mime", record.mimeType)
                    .put("size", record.sizeBytes)
                    .put("path", record.displayPath)
                    .put("uri", record.uriString ?: JSONObject.NULL)
                    .put("filePath", record.filePath ?: JSONObject.NULL)
                    .put("timestamp", record.timestamp)
                    .put("status", record.status),
            )
        }
        prefs.edit { putString(KEY_RECORDS, array.toString()) }
    }

    private fun load() {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val loaded = buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        DownloadRecord(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = item.optString("name", "download"),
                            mimeType = item.optString("mime", "application/octet-stream"),
                            sizeBytes = item.optLong("size", 0L),
                            displayPath = item.optString("path", ""),
                            uriString = item.optNullableString("uri"),
                            filePath = item.optNullableString("filePath"),
                            timestamp = item.optLong("timestamp", 0L),
                            status = item.optString("status", STATUS_COMPLETED),
                        ),
                    )
                }
            }
            downloads.clear()
            downloads.addAll(loaded.sortedByDescending { it.timestamp }.take(MAX_HISTORY))
        }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    companion object {
        const val STATUS_COMPLETED = "Completed"
        const val STATUS_DOWNLOADING = "Downloading"
        private const val MAX_BASE64_CHARS = 24_000_000
        private const val MAX_HISTORY = 100
        private const val KEY_RECORDS = "download_records"
    }
}
