package com.appsonlab.watchmongplayer.data.metadata

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.appsonlab.watchmongplayer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Reads public Watchmong pages in the standard Android browser engine when a site page
 * needs normal JavaScript rendering. This reader has no API keys, JavaScript bridges,
 * saved credentials or access to local files.
 */
internal class WatchmongPublicBrowser(private val context: Context) {
    private val capacity = Semaphore(3)

    suspend fun read(url: String): Pair<String, String>? {
        val expected = WatchmongPages.siteUrl(BuildConfig.WATCHMONG_BASE_URL, url) ?: return null
        val allowedPaths = setOf("/", "/index.php", "/search.php", "/movie.php", "/trending.php",
            "/calendar.php", "/boxoffice.php", "/ott_ranking.php", "/community.php", "/board.php", "/ranking.php")
        if (!expected.isHttps || expected.encodedPath !in allowedPaths ||
            expected.queryParameterNames.any { it in setOf("key", "token", "password") }) return null
        return withTimeoutOrNull(12_000L) {
            capacity.withPermit {
                withContext(Dispatchers.Main.immediate) {
                    suspendCancellableCoroutine { result ->
                        val reader = runCatching { WebView(context) }.getOrNull()
                        if (reader == null) {
                            result.resume(null)
                            return@suspendCancellableCoroutine
                        }
                        val handler = Handler(Looper.getMainLooper())
                        var disposed = false
                        fun dispose() {
                            if (disposed) return
                            disposed = true
                            reader.stopLoading()
                            reader.destroy()
                        }
                        fun finish(page: Pair<String, String>?) {
                            handler.post {
                                if (!disposed) {
                                    dispose()
                                    if (result.isActive) result.resume(page)
                                }
                            }
                        }
                        result.invokeOnCancellation { handler.post { dispose() } }
                        reader.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            blockNetworkImage = true
                            loadsImagesAutomatically = false
                        }
                        reader.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val next = WatchmongPages.siteUrl(BuildConfig.WATCHMONG_BASE_URL, request.url.toString())
                                return next == null || !next.isHttps || next.encodedPath !in allowedPaths
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) finish(null)
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (request.isForMainFrame && response.statusCode >= 400) finish(null)
                            }
                            override fun onPageFinished(view: WebView, loaded: String) {
                                val actual = WatchmongPages.siteUrl(BuildConfig.WATCHMONG_BASE_URL, loaded) ?: return
                                val samePath = actual.encodedPath == expected.encodedPath ||
                                    expected.encodedPath == "/" && actual.encodedPath == "/index.php"
                                if (!samePath || expected.queryParameterNames.any {
                                        expected.queryParameter(it) != actual.queryParameter(it)
                                    }) return
                                view.evaluateJavascript(
                                    "document.documentElement.outerHTML.length <= 2500000 ? document.documentElement.outerHTML : ''"
                                ) { encoded ->
                                    if (disposed || !result.isActive) return@evaluateJavascript
                                    val html = runCatching { JSONTokener(encoded).nextValue() as? String }.getOrNull().orEmpty()
                                    if (html.isNotBlank() && !WatchmongPages.isBrowserCheck(html)) finish(loaded to html)
                                }
                            }
                        }
                        try {
                            reader.loadUrl(expected.toString())
                        } catch (_: Exception) {
                            finish(null)
                        }
                    }
                }
            }
        }
    }
}
