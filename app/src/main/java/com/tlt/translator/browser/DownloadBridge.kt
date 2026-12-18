package com.tlt.translator.browser

import android.webkit.JavascriptInterface
import com.tlt.translator.ui.DownloadController

/**
 * JavaScript bridge (`window.TltDownloader`) used by the injected download hook
 * to hand Blob downloads from the in-app WebView to the Android side.
 */
class DownloadBridge(private val controller: DownloadController) {

    /** Only pages on Google origins may call the bridge (updated on navigation). */
    @Volatile
    var allowed: Boolean = true

    @JavascriptInterface
    fun saveBase64(fileName: String, mimeType: String, base64Data: String) {
        if (!allowed) {
            reportError("Download blocked")
            return
        }
        controller.requestBlobDownload(fileName, mimeType, base64Data)
    }

    @JavascriptInterface
    fun reportError(message: String) {
        controller.showToast(message.ifBlank { "Download failed" })
    }

    fun showToast(message: String) {
        controller.showToast(message)
    }
}
