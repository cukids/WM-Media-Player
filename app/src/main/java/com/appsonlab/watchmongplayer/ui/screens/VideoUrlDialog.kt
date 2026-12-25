package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.UUID
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class VideoUrl(val address: HttpUrl, val isYouTube: Boolean = false, val fileName: String? = null)

internal fun parseVideoUrl(raw: String): VideoUrl? {
    val address = raw.trim().toHttpUrlOrNull() ?: return null
    if (address.username.isNotEmpty() || address.password.isNotEmpty()) return null
    val host = address.host
    if (host in setOf("youtu.be", "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
            "youtube-nocookie.com", "www.youtube-nocookie.com")) {
        val videoId = when {
            host == "youtu.be" -> address.pathSegments.firstOrNull()
            address.encodedPath == "/watch" -> address.queryParameter("v")
            address.pathSegments.firstOrNull() in setOf("shorts", "live", "embed") -> address.pathSegments.getOrNull(1)
            else -> null
        }?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return null
        val canonical = "https://www.youtube.com/watch".toHttpUrl().newBuilder().addQueryParameter("v", videoId)
        address.queryParameter("t")?.takeIf { it.matches(Regex("[0-9hms]+")) }?.let { canonical.addQueryParameter("t", it) }
        return VideoUrl(canonical.build(), isYouTube = true)
    }
    val name = address.pathSegments.lastOrNull()?.takeIf {
        it.substringAfterLast('.', "").lowercase() in setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "wmv", "mpg", "mpeg", "ts")
    }?.replace(Regex("""[\p{Cntrl}/\\:*?"<>|]"""), "_")
    return VideoUrl(address, fileName = name)
}

internal fun youtubeStudioUrl(video: VideoUrl): HttpUrl? {
    if (!video.isYouTube) return null
    val id = video.address.queryParameter("v") ?: return null
    return "https://studio.youtube.com".toHttpUrl().newBuilder()
        .addPathSegment("video").addPathSegment(id).addPathSegment("edit").build()
}

@Composable
internal fun VideoUrlDialog(onClose: () -> Unit, initialUrl: String = "", onPlayVideo: (HttpUrl) -> Unit) {
    val context = LocalContext.current
    var raw by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    var status by rememberSaveable(initialUrl) { mutableStateOf<String?>(null) }
    val video = parseVideoUrl(raw)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(appText(R.string.ui_video_url)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = raw, onValueChange = { raw = it; status = null },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(appText(R.string.ui_video_file_or_youtube_url)) },
                    isError = raw.isNotBlank() && video == null
                )
                status?.let { Text(it) }
                if (video?.isYouTube == true) {
                    TextButton(onClick = {
                        if (openVideoPage(context, video.address)) {
                            onClose()
                        } else status = appText(R.string.ui_couldn_t_open_the_youtube_link)
                    }) { Text(appText(R.string.ui_save_offline_in_youtube)) }
                    TextButton(onClick = {
                        val studio = youtubeStudioUrl(video)
                        if (studio == null || !openVideoPage(context, studio)) status = appText(R.string.ui_couldn_t_open_youtube_studio)
                    }) { Text(appText(R.string.ui_save_my_video_youtube_studio)) }
                    Text(appText(R.string.ui_use_youtube_s_download_feature_for_offline_viewing))
                } else if (video?.fileName != null) TextButton(onClick = {
                    status = if (startVideoDownload(context, video)) appText(R.string.ui_download_started)
                    else appText(R.string.ui_couldn_t_start_download)
                }) { Text(appText(R.string.ui_download_file)) }
            }
        },
        confirmButton = {
            TextButton(enabled = video != null, onClick = {
                val target = video ?: return@TextButton
                if (target.isYouTube) {
                    if (openVideoPage(context, target.address)) onClose() else status = appText(R.string.ui_couldn_t_open_the_youtube_link)
                } else onPlayVideo(target.address)
            }) { Text(if (video?.isYouTube == true) appText(R.string.ui_open_in_youtube) else appText(R.string.ui_play)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(appText(R.string.ui_close)) } }
    )
}

private fun openVideoPage(context: Context, address: HttpUrl): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address.toString())))
}.isSuccess

private fun startVideoDownload(context: Context, video: VideoUrl): Boolean {
    val name = video.fileName ?: return false
    val extension = name.substringAfterLast('.')
    val savedName = "${name.substringBeforeLast('.').take(100)}-${UUID.randomUUID().toString().take(8)}.${extension}"
    val manager = context.getSystemService(DownloadManager::class.java) ?: return false
    return runCatching {
        val request = DownloadManager.Request(Uri.parse(video.address.toString()))
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, savedName)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, savedName)
        }
        manager.enqueue(request)
    }.isSuccess
}
