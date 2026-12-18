@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tlt.translator.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.URLUtil
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.tlt.translator.browser.DOWNLOAD_HOOK_JS
import com.tlt.translator.browser.DownloadBridge
import com.tlt.translator.browser.GeminiCanvasBrowser
import com.tlt.translator.browser.jsStringLiteral

/**
 * The app's own in-app browser. A single WebView handles the shared Gemini
 * Canvas page, Google login redirects, cookies/session, and `<input type=file>`
 * image selection (needed by the TLT canvas page).
 *
 * Browser controls live in a bottom bar; no URL/link text is shown. The WebView
 * state is saved on pause so an Activity recreation restores the current page.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeminiCanvasBrowserScreen(
    onHome: () -> Unit,
    onOpenDownloads: () -> Unit,
    downloadController: DownloadController,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    startUrl: String = GeminiCanvasBrowser.CANVAS_URL,
    initialState: Bundle? = null,
    onStateChanged: (Bundle) -> Unit = {},
) {
    var browserView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var progress by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val callback = fileCallback
        fileCallback = null
        callback?.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
    }

    fun syncNavigation(view: WebView) {
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }

    // Back navigates WebView history while active; at the first page it returns
    // to the home screen instead of exiting the app.
    BackHandler(enabled = isActive && canGoBack) {
        browserView?.goBack()
    }
    BackHandler(enabled = isActive && !canGoBack) {
        onHome()
    }

    // Persist WebView history/state whenever the app leaves the foreground
    // (opening the document picker pauses this Activity).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, browserView) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                browserView?.let { view ->
                    runCatching {
                        val state = Bundle()
                        view.saveState(state)
                        onStateChanged(state)
                    }
                }
                // Persist Google login cookies before the app can be killed.
                runCatching { CookieManager.getInstance().flush() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            fileCallback?.onReceiveValue(null)
            fileCallback = null
            browserView?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            browserView = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        if (errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            errorMessage = null
                            browserView?.reload()
                        },
                    ) {
                        Text("Retry")
                    }
                }
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { context ->
                val downloadBridge = DownloadBridge(downloadController)
                WebView(context).apply webView@ {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                        safeBrowsingEnabled = true
                        userAgentString = GeminiCanvasBrowser.compatibleUserAgent(
                            userAgentString.orEmpty(),
                        )
                    }

                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(this@webView, true)
                    }

                    // Blob/data downloads (e.g. the TLT canvas Download button)
                    // are captured in JS and handed to this bridge.
                    addJavascriptInterface(downloadBridge, "TltDownloader")

                    setDownloadListener { url, _, contentDisposition, mimetype, contentLength ->
                        when {
                            url.startsWith("blob:") || url.startsWith("data:") -> {
                                val guessed = URLUtil.guessFileName(
                                    url,
                                    contentDisposition,
                                    mimetype,
                                )
                                val js = "window.__tltDownloadBlobUrl && window.__tltDownloadBlobUrl(" +
                                    jsStringLiteral(url) + "," +
                                    jsStringLiteral(guessed) + "," +
                                    jsStringLiteral(mimetype ?: "") + ")"
                                this@webView.evaluateJavascript(js, null)
                            }

                            url.startsWith("http://") || url.startsWith("https://") -> {
                                downloadController.requestHttpDownload(
                                    url = url,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimetype,
                                    contentLength = contentLength,
                                )
                            }
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val uri = request?.url ?: return false
                            // Subframes (including Canvas iframes loaded from
                            // about:blank/blob:/data:) must load untouched.
                            if (!request.isForMainFrame) return false
                            // Block external-app handoffs only on the top frame.
                            return GeminiCanvasBrowser.shouldBlockMainFrameNavigation(uri.scheme)
                        }

                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: Bitmap?,
                        ) {
                            super.onPageStarted(view, url, favicon)
                            errorMessage = null
                            isLoading = true
                            if (progress == 0) progress = 5
                            if (url != null) {
                                downloadBridge.allowed =
                                    GeminiCanvasBrowser.isTrustedDownloadHost(url.toUri().host)
                            }
                            if (view != null) syncNavigation(view)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                            progress = 100
                            if (url != null) {
                                downloadBridge.allowed =
                                    GeminiCanvasBrowser.isTrustedDownloadHost(url.toUri().host)
                            }
                            // Install the Blob-download hook in the page and its
                            // same-origin iframes (Canvas renders the tool there).
                            view?.evaluateJavascript(DOWNLOAD_HOOK_JS, null)
                            if (view != null) syncNavigation(view)
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            if (url != null) {
                                downloadBridge.allowed =
                                    GeminiCanvasBrowser.isTrustedDownloadHost(url.toUri().host)
                            }
                            if (view != null) syncNavigation(view)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                errorMessage = error?.description?.toString()
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "Could not load the page."
                            }
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            super.onProgressChanged(view, newProgress)
                            progress = newProgress.coerceIn(0, 100)
                            if (newProgress >= 100) isLoading = false
                        }

                        override fun onShowFileChooser(
                            view: WebView?,
                            callback: ValueCallback<Array<Uri>>?,
                            params: FileChooserParams?,
                        ): Boolean {
                            if (callback == null) return false
                            fileCallback?.onReceiveValue(null)
                            fileCallback = callback
                            return runCatching {
                                filePicker.launch(
                                    arrayOf("image/*", "application/octet-stream"),
                                )
                                true
                            }.getOrElse {
                                fileCallback = null
                                callback.onReceiveValue(null)
                                false
                            }
                        }
                    }

                    // Inject the Blob-download hook at document start into EVERY
                    // frame (including sandboxed Gemini Canvas iframes) before
                    // page scripts run.
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                        runCatching {
                            WebViewCompat.addDocumentStartJavaScript(
                                this,
                                DOWNLOAD_HOOK_JS,
                                setOf("*"),
                            )
                        }
                    }

                    // Restore the previous page if the Activity was recreated
                    // while the document picker was open; otherwise load fresh.
                    val restored = initialState?.let { state ->
                        runCatching { restoreState(state) }.getOrNull()
                    }
                    if (restored == null) {
                        loadUrl(startUrl)
                    }
                    browserView = this
                }
            },
        )

        BottomBrowserBar(
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            isLoading = isLoading,
            progress = progress,
            onHome = onHome,
            onOpenDownloads = onOpenDownloads,
            onBack = { browserView?.goBack() },
            onForward = { browserView?.goForward() },
            onReload = {
                val view = browserView ?: return@BottomBrowserBar
                if (isLoading) {
                    view.stopLoading()
                    isLoading = false
                } else {
                    errorMessage = null
                    view.reload()
                }
            },
        )
    }
}

@Composable
private fun BottomBrowserBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isLoading: Boolean,
    progress: Int,
    onHome: () -> Unit,
    onOpenDownloads: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            ) {
                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = colors.surfaceContainerHighest,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onHome) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "Home",
                    )
                }
                IconButton(onClick = onBack, enabled = canGoBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                IconButton(onClick = onForward, enabled = canGoForward) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Forward",
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenDownloads) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloads",
                    )
                }
                IconButton(onClick = onReload) {
                    Icon(
                        imageVector = if (isLoading) {
                            Icons.Rounded.Close
                        } else {
                            Icons.Rounded.Refresh
                        },
                        contentDescription = if (isLoading) "Stop loading" else "Reload",
                    )
                }
            }
        }
    }
}
