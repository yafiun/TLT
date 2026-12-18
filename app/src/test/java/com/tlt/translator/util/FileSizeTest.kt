package com.tlt.translator.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeTest {

    @Test
    fun formatsBytesKilobytesAndMegabytes() {
        assertEquals("", formatFileSize(0))
        assertEquals("", formatFileSize(-5))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("1.5 KB", formatFileSize(1536))
        assertEquals("2.0 MB", formatFileSize(2L * 1024L * 1024L))
    }
}
