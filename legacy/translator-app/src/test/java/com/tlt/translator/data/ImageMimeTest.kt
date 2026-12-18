package com.tlt.translator.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMimeTest {

    private fun withOffset(prefix: ByteArray, size: Int): ByteArray =
        ByteArray(size).also { prefix.copyInto(it) }

    @Test
    fun normalizesDeclaredMimeAliases() {
        assertEquals(ImageMime.JPEG, ImageMime.normalizeDeclaredMime("image/jpg"))
        assertEquals(ImageMime.JPEG, ImageMime.normalizeDeclaredMime("IMAGE/JPEG; charset=binary"))
        assertEquals(ImageMime.PNG, ImageMime.normalizeDeclaredMime("image/x-png"))
        assertEquals(ImageMime.WEBP, ImageMime.normalizeDeclaredMime("image/webp"))
        assertNull(ImageMime.normalizeDeclaredMime("image/*"))
        assertNull(ImageMime.normalizeDeclaredMime("application/octet-stream"))
        assertNull(ImageMime.normalizeDeclaredMime(null))
    }

    @Test
    fun mapsFileExtensionsCaseInsensitively() {
        assertEquals(ImageMime.JPEG, ImageMime.fromFileName("Page 01.JPG"))
        assertEquals(ImageMime.HEIC, ImageMime.fromFileName("scan.heic"))
        assertEquals(ImageMime.AVIF, ImageMime.fromFileName("webtoon.avif"))
        assertNull(ImageMime.fromFileName("notes"))
        assertNull(ImageMime.fromFileName("archive.zip"))
    }

    @Test
    fun sniffsCommonImageSignatures() {
        assertEquals(
            ImageMime.JPEG,
            ImageMime.sniff(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())),
        )
        assertEquals(
            ImageMime.PNG,
            ImageMime.sniff(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00,
                ),
            ),
        )
        assertEquals(ImageMime.GIF, ImageMime.sniff("GIF89a....".toByteArray()))
        assertEquals(
            ImageMime.WEBP,
            ImageMime.sniff(withOffset("RIFF".toByteArray(), 12).also { "WEBP".toByteArray().copyInto(it, 8) }),
        )
        assertEquals(ImageMime.BMP, ImageMime.sniff("BM1234".toByteArray()))
        assertEquals(
            ImageMime.HEIC,
            ImageMime.sniff(withOffset(byteArrayOf(0, 0, 0, 0), 16).also { "ftypheic".toByteArray().copyInto(it, 4) }),
        )
        assertEquals(
            ImageMime.AVIF,
            ImageMime.sniff(withOffset(byteArrayOf(0, 0, 0, 0), 16).also { "ftypavif".toByteArray().copyInto(it, 4) }),
        )
        assertNull(ImageMime.sniff("not an image".toByteArray()))
    }

    @Test
    fun resolvesDeclaredMimeBeforeExtensionAndSniffing() {
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        assertEquals(
            ImageMime.PNG,
            ImageMime.resolve("image/png", "misleading.jpg", jpegBytes),
        )
        assertEquals(
            ImageMime.WEBP,
            ImageMime.resolve("application/octet-stream", "page.WEBP", jpegBytes),
        )
        assertEquals(
            ImageMime.JPEG,
            ImageMime.resolve(null, "no-extension", jpegBytes),
        )
        assertNull(ImageMime.resolve("application/octet-stream", "unknown.bin", "hello".toByteArray()))
    }

    @Test
    fun directUploadFormatsMatchGeminiInlineImageSupport() {
        assertTrue(ImageMime.JPEG in ImageMime.DIRECT_UPLOAD_MIMES)
        assertTrue(ImageMime.PNG in ImageMime.DIRECT_UPLOAD_MIMES)
        assertTrue(ImageMime.WEBP in ImageMime.DIRECT_UPLOAD_MIMES)
        assertTrue(ImageMime.HEIC in ImageMime.DIRECT_UPLOAD_MIMES)
        assertTrue(ImageMime.HEIF in ImageMime.DIRECT_UPLOAD_MIMES)
        assertFalse(ImageMime.GIF in ImageMime.DIRECT_UPLOAD_MIMES)
        assertFalse(ImageMime.BMP in ImageMime.DIRECT_UPLOAD_MIMES)
        assertFalse(ImageMime.AVIF in ImageMime.DIRECT_UPLOAD_MIMES)
    }
}
