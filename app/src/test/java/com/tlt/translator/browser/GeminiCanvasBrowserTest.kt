package com.tlt.translator.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiCanvasBrowserTest {

    @Test
    fun canvasUrlIsTheSharedGeminiCanvasLink() {
        assertEquals(
            "https://share.gemini.google/olwvcf2iaxyo",
            GeminiCanvasBrowser.CANVAS_URL,
        )
        assertTrue(GeminiCanvasBrowser.CANVAS_URL.startsWith("https://share.gemini.google/"))
    }

    @Test
    fun compatibleUserAgentRemovesWebViewMarkersOnly() {
        val webViewUa = "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/126.0.6478.122 Mobile Safari/537.36"

        val compatible = GeminiCanvasBrowser.compatibleUserAgent(webViewUa)

        assertEquals(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36",
            compatible,
        )
        assertTrue(!compatible.contains("; wv"))
        assertTrue(!compatible.contains("Version/4.0"))
    }

    @Test
    fun canvasIframeSchemesAreNotBlocked() {
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("https"))
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("http"))
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("about"))
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("blob"))
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("data"))
        assertTrue(!GeminiCanvasBrowser.shouldBlockMainFrameNavigation("javascript"))
    }

    @Test
    fun externalAppSchemesAreBlockedOnTopFrame() {
        assertTrue(GeminiCanvasBrowser.shouldBlockMainFrameNavigation("intent"))
        assertTrue(GeminiCanvasBrowser.shouldBlockMainFrameNavigation("market"))
        assertTrue(GeminiCanvasBrowser.shouldBlockMainFrameNavigation("googleapp"))
        assertTrue(GeminiCanvasBrowser.shouldBlockMainFrameNavigation(null))
    }

    @Test
    fun downloadBridgeOnlyTrustsGoogleAndGeminiHosts() {
        assertTrue(GeminiCanvasBrowser.isTrustedDownloadHost("gemini.google.com"))
        assertTrue(GeminiCanvasBrowser.isTrustedDownloadHost("share.gemini.google"))
        assertTrue(GeminiCanvasBrowser.isTrustedDownloadHost("accounts.google.com"))
        assertTrue(GeminiCanvasBrowser.isTrustedDownloadHost("foo.googleusercontent.com"))
        assertTrue(!GeminiCanvasBrowser.isTrustedDownloadHost("evil.example.com"))
        assertTrue(!GeminiCanvasBrowser.isTrustedDownloadHost("notgoogle.com"))
        assertTrue(!GeminiCanvasBrowser.isTrustedDownloadHost(null))
    }

    @Test
    fun downloadFileNamesAreSanitizedAndGetAnExtension() {
        assertEquals(
            "Manhua_Bangla_Script_2026-12-18.txt",
            DownloadSaver.sanitizeFileName("Manhua_Bangla_Script_2026-12-18.txt", "text/plain"),
        )
        assertEquals(
            "evil.txt",
            DownloadSaver.sanitizeFileName("../../evil.txt", "text/plain"),
        )
        assertEquals(
            "script.txt",
            DownloadSaver.sanitizeFileName("script", "text/plain;charset=utf-8"),
        )
        assertEquals(
            "TLT_download.txt",
            DownloadSaver.sanitizeFileName("   ", "text/plain"),
        )
    }

    @Test
    fun downloadHookCapturesBlobsAndEscapesJsStrings() {
        assertTrue(DOWNLOAD_HOOK_JS.contains("createObjectURL"))
        assertTrue(DOWNLOAD_HOOK_JS.contains("__tltBlobRelay"))
        assertTrue(DOWNLOAD_HOOK_JS.contains("__tltDownloadRequest"))
        assertTrue(DOWNLOAD_HOOK_JS.contains("TltDownloader"))
        assertEquals(
            "\"a\\\"b\\\\c\\nd\"",
            jsStringLiteral("a\"b\\c\nd"),
        )
    }
}
