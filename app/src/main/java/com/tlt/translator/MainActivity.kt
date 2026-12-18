package com.tlt.translator

import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.tlt.translator.ui.DownloadController
import com.tlt.translator.ui.DownloadDialog
import com.tlt.translator.ui.DownloadsScreen
import com.tlt.translator.ui.GeminiCanvasBrowserScreen
import com.tlt.translator.ui.HomeScreen
import com.tlt.translator.ui.theme.TltTheme

/**
 * Flow:
 * 1. App opens on [HomeScreen] with an "Open Tool" button.
 * 2. Tapping it opens the in-app [GeminiCanvasBrowserScreen] (WebView).
 * 3. Downloads from the page open [DownloadDialog] (rename + storage path),
 *    then appear on the Chrome-style [DownloadsScreen].
 */
class MainActivity : ComponentActivity() {

    private var restoredWebViewState: Bundle? = null
    private var latestWebViewState: Bundle? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        restoredWebViewState = savedInstanceState?.getBundle(KEY_WEBVIEW_STATE)

        setContent {
            TltTheme {
                TltRoot(
                    initialState = restoredWebViewState,
                    onStateChanged = { state -> latestWebViewState = state },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        latestWebViewState?.let { state ->
            outState.putBundle(KEY_WEBVIEW_STATE, state)
        }
    }

    override fun onPause() {
        super.onPause()
        flushCookies()
    }

    override fun onStop() {
        super.onStop()
        flushCookies()
    }

    override fun onDestroy() {
        flushCookies()
        super.onDestroy()
    }

    /** Writes WebView cookies (Google login session) to persistent storage. */
    private fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    private companion object {
        const val KEY_WEBVIEW_STATE = "tlt_webview_state"
    }
}

@Composable
private fun TltRoot(
    initialState: Bundle?,
    onStateChanged: (Bundle) -> Unit,
) {
    val context = LocalContext.current
    val downloadController = remember { DownloadController(context.applicationContext) }

    var browserStarted by rememberSaveable { mutableStateOf(false) }
    var showHome by rememberSaveable { mutableStateOf(true) }
    var showDownloads by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (browserStarted) {
            GeminiCanvasBrowserScreen(
                onHome = {
                    showDownloads = false
                    showHome = true
                },
                onOpenDownloads = { showDownloads = true },
                downloadController = downloadController,
                isActive = !showHome && !showDownloads && downloadController.pending == null,
                initialState = initialState,
                onStateChanged = onStateChanged,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (showHome) {
            HomeScreen(
                onOpenTool = {
                    browserStarted = true
                    showDownloads = false
                    showHome = false
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (showDownloads) {
            DownloadsScreen(
                controller = downloadController,
                onBack = { showDownloads = false },
                isActive = showDownloads && downloadController.pending == null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    downloadController.pending?.let { pending ->
        DownloadDialog(
            pending = pending,
            onConfirm = { name -> downloadController.confirmPending(name) },
            onDismiss = { downloadController.cancelPending() },
        )
    }
}
