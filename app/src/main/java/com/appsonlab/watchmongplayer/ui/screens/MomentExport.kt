package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.*
import com.appsonlab.watchmongplayer.domain.model.MomentRange
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException

/** Renders in private storage. Only a completed MP4 is eligible for publication. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun exportMoment(
    context: Context, source: Uri, duration: Long, range: MomentRange, title: String,
    factory: DataSource.Factory, onProgress: (Int?) -> Unit, chooseDocument: suspend (String) -> Uri?
): Uri? {
    require(range.valid() && range.endMs <= duration)
    val dir = File(context.cacheDir, "moment-clips").apply { mkdirs() }
    val output = File.createTempFile("scene-", ".mp4", dir)
    try {
        val item = MediaItem.Builder().setUri(source).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(range.startMs)
                .setEndPositionMs(range.endMs).build()
        ).build()
        withContext(Dispatchers.Main.immediate) {
            val complete = CompletableDeferred<Unit>()
            val transformer = Transformer.Builder(context)
                .setAssetLoaderFactory(ExoPlayerAssetLoader.Factory(context,
                    DefaultDecoderFactory.Builder(context).setEnableDecoderFallback(true).build(),
                    Clock.DEFAULT, DefaultMediaSourceFactory(factory)))
                .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        complete.complete(Unit)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        complete.completeExceptionally(exportException)
                    }
                }).build()
            try {
                transformer.start(EditedMediaItem.Builder(item).build(), output.absolutePath)
                val holder = ProgressHolder()
                while (!complete.isCompleted) {
                    onProgress(if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress else null)
                    delay(180)
                }
                complete.await()
            } finally {
                if (!complete.isCompleted) transformer.cancel()
                complete.cancel()
            }
        }
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(output.absolutePath)
                val video = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
                } ?: throw IOException("no video track in exported clip")
                extractor.selectTrack(video)
                if (extractor.sampleTrackIndex != video) throw IOException("no video samples in exported clip")
            } finally { extractor.release() }
        }
        onProgress(100)
        val basename = title.replace(Regex("""[\p{Cntrl}/\\:*?"<>|]"""), "_").trim().take(70).ifBlank { appText(R.string.ui_moments) }
        val filename = "${basename}_${momentTime(range.startMs).replace(':','-')}_${momentTime(range.endMs).replace(':','-')}.mp4"
        val legacy = if (Build.VERSION.SDK_INT < 29) chooseDocument(filename) ?: return null else null
        return withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val destination = legacy ?: if (Build.VERSION.SDK_INT >= 29) {
                resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Watchmong")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }) ?: throw IOException("cannot create clip")
            } else throw IOException("no destination")
            var published = false
            try {
                val stream = resolver.openOutputStream(destination, "w") ?: throw IOException("cannot write clip")
                stream.use { target -> output.inputStream().use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        target.write(buffer, 0, n)
                    }
                } }
                ensureActive()
                if (Build.VERSION.SDK_INT >= 29 && legacy == null) {
                    val updated = resolver.update(destination, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                    if (updated != 1) throw IOException("cannot publish clip")
                }
                published = true
                destination
            } finally {
                if (!published && legacy == null) runCatching { resolver.delete(destination, null, null) }
            }
        }
    } finally {
        output.delete()
    }
}
