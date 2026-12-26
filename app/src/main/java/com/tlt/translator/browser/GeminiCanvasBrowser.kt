package com.tlt.translator.browser

/**
 * Configuration for the in-app WebView browser.
 *
 * The app itself is the browser: no Chrome Custom Tabs, no external browser
 * handoff, no Gemini API key and no backend. Login/session cookies are kept
 * inside this app's WebView cookie store.
 */
object GeminiCanvasBrowser {

    const val CANVAS_URL = "https://share.gemini.google/wlBum4FzW7Zr"

    /**
     * Makes the WebView's user agent Chrome-compatible for sites that reject
     * the Android WebView marker. Keeps the real WebView Chrome version.
     */
    fun compatibleUserAgent(defaultUserAgent: String): String =
        defaultUserAgent
            .replace("; wv", "")
            .replace("Version/4.0 ", "")

    /**
     * Only block non-web scheme handoffs on the top-level frame. Subframes
     * (Gemini Canvas renders the shared app inside an iframe, often starting
     * at `about:blank`, `blob:` or `data:`) must never be intercepted or they
     * stay blank.
     */
    fun shouldBlockMainFrameNavigation(scheme: String?): Boolean {
        return when (scheme?.lowercase()) {
            "http", "https", "about", "blob", "data", "javascript" -> false
            else -> true
        }
    }

    /** Only Google/Gemini pages may call the download JavaScript bridge. */
    fun isTrustedDownloadHost(host: String?): Boolean {
        val normalized = host?.lowercase()?.trimEnd('.') ?: return false
        return normalized == "google.com" ||
            normalized.endsWith(".google.com") ||
            normalized.endsWith(".googleusercontent.com") ||
            normalized.endsWith(".gemini.google")
    }
}
