package com.tlt.translator.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageValidationTest {

    @Test
    fun acceptsImageMimeTypes() {
        assertTrue(isAcceptedPageSelection("image/jpeg", "page.bin"))
        assertTrue(isAcceptedPageSelection("image/heic", "IMG_0001"))
        assertTrue(isAcceptedPageSelection("image/avif", "scan"))
    }

    @Test
    fun acceptsKnownImageExtensionsEvenWithGenericOrMissingMime() {
        assertTrue(isAcceptedPageSelection(null, "Page 1.PNG"))
        assertTrue(isAcceptedPageSelection("", "page.webp"))
        assertTrue(isAcceptedPageSelection("application/octet-stream", "chapter1-page09.jpg"))
        assertTrue(isAcceptedPageSelection("application/octet-stream", "cover.heic"))
        assertTrue(isAcceptedPageSelection("application/octet-stream", "cover.avif"))
    }

    @Test
    fun acceptsGenericBinaryWithoutBadExtensionLikeHtml() {
        assertTrue(isAcceptedPageSelection("application/octet-stream", "unknown-file"))
        assertTrue(isAcceptedPageSelection(null, "provider-download"))
    }

    @Test
    fun rejectsPdfTxtZipWhenMimeIsGenericAndNotImage() {
        assertFalse(isAcceptedPageSelection("application/octet-stream", "chapter.pdf"))
        assertFalse(isAcceptedPageSelection(null, "notes.txt"))
        assertFalse(isAcceptedPageSelection("application/zip", "pages.zip"))
        assertFalse(isAcceptedPageSelection("text/plain", "page.txt"))
    }
}
