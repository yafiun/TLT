package com.tlt.translator.data

import java.util.Locale

/**
 * Pure MIME helpers used by [ImagePreparer]. Declared provider MIME types win
 * when they are specific image types; otherwise the file extension and, as a
 * last resort, magic bytes are consulted.
 */
object ImageMime {

    const val JPEG = "image/jpeg"
    const val PNG = "image/png"
    const val WEBP = "image/webp"
    const val HEIC = "image/heic"
    const val HEIF = "image/heif"
    const val GIF = "image/gif"
    const val BMP = "image/bmp"
    const val AVIF = "image/avif"

    /** Formats Gemini accepts directly as inline image data. */
    val DIRECT_UPLOAD_MIMES: Set<String> = setOf(JPEG, PNG, WEBP, HEIC, HEIF)

    private val extensionToMime = mapOf(
        "jpg" to JPEG,
        "jpeg" to JPEG,
        "jpe" to JPEG,
        "png" to PNG,
        "webp" to WEBP,
        "gif" to GIF,
        "bmp" to BMP,
        "avif" to AVIF,
        "heic" to HEIC,
        "heif" to HEIF,
    )

    fun normalizeDeclaredMime(declared: String?): String? {
        val base = declared?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (!base.startsWith("image/") || base == "image/*") return null
        return when (base) {
            "image/jpg", "image/pjpeg" -> JPEG
            "image/x-png" -> PNG
            else -> base
        }
    }

    fun fromFileName(fileName: String): String? {
        val lower = fileName.lowercase(Locale.ROOT)
        val extension = lower.substringAfterLast('.', missingDelimiterValue = "")
        return extensionToMime[extension]
    }

    fun sniff(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return JPEG
        }
        if (bytes.size >= 8 && bytes.matchesPrefix(0, PNG_SIGNATURE)) return PNG
        if (bytes.size >= 6) {
            val header = bytes.ascii(0, 6)
            if (header == "GIF87a" || header == "GIF89a") return GIF
        }
        if (bytes.size >= 12 && bytes.ascii(0, 4) == "RIFF" && bytes.ascii(8, 4) == "WEBP") {
            return WEBP
        }
        if (bytes.size >= 2 && bytes.ascii(0, 2) == "BM") return BMP
        if (bytes.size >= 12 && bytes.ascii(4, 4) == "ftyp") {
            val brandCount = ((bytes.size - 8) / 4).coerceAtMost(8)
            for (index in 0 until brandCount) {
                when (bytes.ascii(8 + index * 4, 4)) {
                    "avif", "avis" -> return AVIF
                    "heic", "heix", "hevc", "hevx", "heim", "heis" -> return HEIC
                }
            }
            when (bytes.ascii(8, 4)) {
                "mif1", "msf1" -> return HEIF
            }
        }
        return null
    }

    fun resolve(declaredMime: String?, fileName: String, bytes: ByteArray): String? =
        normalizeDeclaredMime(declaredMime)
            ?: fromFileName(fileName)
            ?: sniff(bytes)

    private fun ByteArray.matchesPrefix(offset: Int, expected: ByteArray): Boolean {
        if (offset + expected.size > size) return false
        for (i in expected.indices) {
            if (this[offset + i] != expected[i]) return false
        }
        return true
    }

    private fun ByteArray.ascii(offset: Int, length: Int): String {
        if (offset < 0 || offset + length > size) return ""
        val chars = CharArray(length) { index ->
            (this[offset + index].toInt() and 0xFF).toChar()
        }
        return String(chars)
    }

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )
}
