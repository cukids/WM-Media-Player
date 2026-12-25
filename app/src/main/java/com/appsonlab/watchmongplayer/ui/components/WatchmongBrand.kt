package com.appsonlab.watchmongplayer.ui.components

import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.ui.res.stringResource
import com.appsonlab.watchmongplayer.ui.theme.LocalArtworkEpoch
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.R

internal val LocalThemePreview = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun WatchmongLogo(size: Dp = 30.dp) {
    Image(
        painter = painterResource(id = R.drawable.ic_watchmong_logo),
        contentDescription = appText(R.string.ui_logo, stringResource(R.string.app_name)),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
    )
}

@Composable
fun MediaArtworkBox(
    uri: String,
    posterUrl: String?,
    fallbackColorHex: Long,
    loadThumbnail: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
    scrimAlpha: Float? = null,
    retryLocalArtwork: Boolean = false,
    showArtworkPlaceholder: Boolean = false,
    overlayContent: @Composable BoxScope.() -> Unit
) {
    var localBitmap by remember(uri, posterUrl) { mutableStateOf<Bitmap?>(null) }
    val networkEpoch = LocalArtworkEpoch.current
    var retried by remember(uri, posterUrl, networkEpoch) { mutableStateOf(false) }
    var posterFailed by remember(uri, posterUrl, networkEpoch) { mutableStateOf(false) }
    LaunchedEffect(posterFailed, uri, posterUrl, networkEpoch) {
        if (posterFailed && !retried) {
            kotlinx.coroutines.delay(2200)
            retried = true
            posterFailed = false
        }
    }
    val usePoster = !posterUrl.isNullOrBlank() && !posterFailed

    LaunchedEffect(uri, usePoster) {
        if (!usePoster && uri.isNotBlank() && (posterUrl.isNullOrBlank() || retryLocalArtwork)) {
            localBitmap = loadThumbnail(uri)
        }
    }

    Box(modifier = modifier.background(if (LocalThemePreview.current) androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant else Color(fallbackColorHex))) {
        if (showArtworkPlaceholder && !LocalThemePreview.current) {
            Icon(Icons.Default.Movie, contentDescription = null, tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.Center).size(20.dp))
        }
        if (usePoster) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { posterFailed = true }
            )
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha ?: 0.25f)))
        } else {
            localBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha ?: 0.32f)))
            }
        }
        overlayContent()
    }
}
