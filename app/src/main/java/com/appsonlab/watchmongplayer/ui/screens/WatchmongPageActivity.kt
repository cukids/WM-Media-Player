package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.ui.graphics.Color
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.data.metadata.WatchmongPages
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.ui.theme.WatchmongPlayerTheme

private const val PAGE_URL = "watchmong_page_url"

internal fun Context.openWatchmongPage(link: String) {
    val target = WatchmongPages.requestedPage(BuildConfig.WATCHMONG_BASE_URL, link) ?: return
    val intent = Intent(this, WatchmongPageActivity::class.java).putExtra(PAGE_URL, target.toString())
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(this, appText(R.string.ui_couldn_t_open_the_title_url), android.widget.Toast.LENGTH_SHORT).show()
    }
}

class WatchmongPageActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.appsonlab.watchmongplayer.i18n.AppLanguage.attach(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val origin = BuildConfig.WATCHMONG_BASE_URL
        val target = WatchmongPages.requestedPage(origin, intent.getStringExtra(PAGE_URL).orEmpty())
        if (target == null) {
            finish()
            return
        }
        val stayOnWork = BuildConfig.PLAY_RELEASE && target.encodedPath in setOf("/movie.php", "/person.php")
        fun isAllowedPlayWorkOrPerson(address: String): Boolean {
            val parsed = WatchmongPages.requestedPage(origin, address) ?: return false
            return parsed.encodedPath in setOf("/movie.php", "/person.php")
        }
        val store = WatchmongStore(applicationContext)
        val themeSelection = store.themeModeFlow
        setContent {
            val theme by themeSelection.collectAsStateWithLifecycle(initialValue = AppThemeMode.DARK)
            val glass by store.liquidGlassFlow.collectAsStateWithLifecycle(initialValue = false)
            WatchmongPlayerTheme(themeMode = theme, liquidGlass = glass) {
                Surface(Modifier.fillMaxSize(), color = if (glass) Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.surface) {
                    Column(Modifier.safeDrawingPadding()) {
                        Row(modifier = Modifier.fillMaxWidth().liquidSurface(Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
                            MenuBackButton(onClick = ::finish)
                            Text(appText(R.string.ui_watchmong))
                        }
                        var attempt by remember { mutableStateOf(0) }
                        key(attempt) {
                            var loaded by remember { mutableStateOf(false) }
                            var failed by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                AndroidView(
                                    factory = { context ->
                                        WebView(context).apply {
                                            settings.apply {
                                                userAgentString = WatchmongFeedRepository.userAgent
                                                javaScriptEnabled = true
                                                domStorageEnabled = true
                                                allowFileAccess = false
                                                allowContentAccess = false
                                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            }
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                                    if (!request.isForMainFrame) return false
                                                    val address = request.url.toString()
                                                    if (WatchmongPages.matchesRequestedPage(origin, target, address)) return false
                                                    if (stayOnWork && isAllowedPlayWorkOrPerson(address)) return false
                                                    if (!loaded) {
                                                        failed = true
                                                        return true
                                                    }
                                                    return stayOnWork || WatchmongPages.siteUrl(origin, address) == null
                                                }

                                                override fun onPageFinished(view: WebView, url: String) {
                                                    val allowed = WatchmongPages.matchesRequestedPage(origin, target, url) ||
                                                        (stayOnWork && isAllowedPlayWorkOrPerson(url))
                                                    if (!loaded && !failed) {
                                                        loaded = allowed
                                                        failed = !loaded
                                                    } else if (stayOnWork && !allowed) {
                                                        failed = true
                                                    }
                                                }

                                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                                    if (request.isForMainFrame) failed = true
                                                }

                                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                                                    if (request.isForMainFrame) failed = true
                                                }
                                            }
                                            loadUrl(target.toString())
                                        }
                                    },
                                    onRelease = { webView -> webView.stopLoading(); webView.destroy() },
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (!loaded || failed) Surface(Modifier.fillMaxSize()) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (failed) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(appText(R.string.ui_couldn_t_open_the_watchmong_page))
                                                TextButton(onClick = { attempt++ }) { Text(appText(R.string.ui_try_again)) }
                                                if (!stayOnWork) {
                                                    TextButton(onClick = {
                                                        try {
                                                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.toString())))
                                                        } catch (_: android.content.ActivityNotFoundException) {
                                                            attempt++
                                                        }
                                                    }) { Text(appText(R.string.ui_open_in_browser)) }
                                                }
                                            }
                                        } else CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
