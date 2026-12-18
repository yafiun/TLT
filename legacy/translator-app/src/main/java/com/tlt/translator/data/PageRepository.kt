package com.tlt.translator.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif",
)
private val REJECTED_GENERIC_EXTENSIONS = setOf("pdf", "txt", "zip")

/**
 * Mirrors the HTML app's permissive Android DocumentsUI validation: image MIME
 * types pass, known image extensions pass, and unknown/generic binaries pass
 * unless they are PDF/TXT/ZIP. Actual decodability is verified later by
 * [ImagePreparer] so non-images fail with a clear message instead of crashing.
 */
fun isAcceptedPageSelection(mimeType: String?, fileName: String): Boolean {
    val lowerName = fileName.lowercase(Locale.ROOT)
    val extension = lowerName.substringAfterLast('.', missingDelimiterValue = "")
    val isImageMime = mimeType?.startsWith("image/") == true
    val hasImageExtension = extension in IMAGE_EXTENSIONS
    val isGenericBinary = mimeType.isNullOrBlank() || mimeType == "application/octet-stream"
    return isImageMime || hasImageExtension || (isGenericBinary && extension !in REJECTED_GENERIC_EXTENSIONS)
}

class PageRepository(context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    data class AddResult(
        val added: List<PageImage>,
        val rejectedCount: Int,
    )

    private data class Metadata(
        val name: String,
        val sizeBytes: Long,
        val mimeType: String?,
    )

    /** Resolves picked document URIs, validates them and persists read access. */
    suspend fun addPages(uris: List<Uri>): AddResult = withContext(Dispatchers.IO) {
        val added = mutableListOf<PageImage>()
        var rejected = 0

        for (uri in uris) {
            val metadata = runCatching { readMetadata(uri) }.getOrNull()
            if (metadata == null || !isAcceptedPageSelection(metadata.mimeType, metadata.name)) {
                rejected++
                continue
            }
            persistReadPermission(uri)
            added += PageImage(
                id = UUID.randomUUID().toString(),
                uri = uri,
                name = metadata.name,
                sizeBytes = metadata.sizeBytes,
                mimeType = metadata.mimeType,
            )
        }
        AddResult(added = added, rejectedCount = rejected)
    }

    /** Keeps only restored pages whose persisted read permission is still held. */
    fun retainedPages(saved: List<PageImage>): List<PageImage> {
        if (saved.isEmpty()) return emptyList()
        val persistedUris = runCatching {
            resolver.persistedUriPermissions
                .filter { it.isReadPermission }
                .mapTo(mutableSetOf()) { it.uri }
        }.getOrDefault(emptySet())
        return saved.filter { it.uri in persistedUris }
    }

    /** Best-effort release of persistable grants for pages the user removed. */
    suspend fun releasePermissions(uris: Collection<Uri>) = withContext(Dispatchers.IO) {
        for (uri in uris.distinct()) {
            runCatching {
                resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun persistReadPermission(uri: Uri) {
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun readMetadata(uri: Uri): Metadata {
        var displayName: String? = null
        var sizeBytes: Long = -1L

        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        displayName = cursor.getString(nameIndex)
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex)
                    }
                }
            }
        }

        if (sizeBytes < 0) {
            sizeBytes = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                    descriptor.length.takeIf { it >= 0 } ?: -1L
                } ?: -1L
            }.getOrDefault(-1L)
        }

        val name = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Page_${System.currentTimeMillis()}.jpg"

        return Metadata(
            name = name,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeType = runCatching { resolver.getType(uri) }.getOrNull(),
        )
    }
}
