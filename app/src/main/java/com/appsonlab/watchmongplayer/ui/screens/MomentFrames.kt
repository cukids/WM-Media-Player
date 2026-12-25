package com.appsonlab.watchmongplayer.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.*
import java.io.IOException

/** MediaMetadataRetriever can request disjoint byte ranges, including on an authenticated NAS. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class FrameInput(val factory: DataSource.Factory, val uri: Uri, sizeHint: Long) : MediaDataSource() {
    private var sizeBytes = sizeHint.takeIf { it > 0 } ?: -1
    private var source: DataSource? = null
    private var cursor = -1L
    @Synchronized private fun openAt(at: Long) {
        close()
        val next = factory.createDataSource()
        source = next
        val length = next.open(DataSpec.Builder().setUri(uri).setPosition(at).build())
        if (length != C.LENGTH_UNSET.toLong()) sizeBytes = at + length
        cursor = at
    }
    @Synchronized override fun getSize(): Long {
        if (sizeBytes < 0 && source == null) openAt(0)
        return sizeBytes
    }
    @Synchronized override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (sizeBytes >= 0 && position >= sizeBytes) return -1
        if (source == null || cursor != position) openAt(position)
        val read = source?.read(buffer, offset, size) ?: throw IOException("closed")
        if (read > 0) cursor += read
        return read
    }
    @Synchronized override fun close() {
        try { source?.close() } finally { source = null; cursor = -1L }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun readMomentFrames(context: Context, uri: Uri, factory: DataSource.Factory, sizeBytes: Long,
    first: Long, last: Long, count: Int, onFrame: suspend (Int, Bitmap) -> Unit) = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    var remote: FrameInput? = null
    try {
        when (uri.scheme?.lowercase()) {
            "content", "file", "android.resource" -> retriever.setDataSource(context, uri)
            null -> retriever.setDataSource(uri.path)
            else -> {
                remote = FrameInput(factory, uri, sizeBytes)
                retriever.setDataSource(remote)
            }
        }
        repeat(count) { i ->
            ensureActive()
            val us = (first + ((last-first) * (i + .5) / count).toLong()) * 1000L
            // Bound decoding memory even on the API 26 compatibility path.
            val bitmap = if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(us,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 176, 100)
            else retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { full ->
                Bitmap.createScaledBitmap(full, 176, 100, true).also { if (it !== full) full.recycle() }
            }
            if (bitmap != null) onFrame(i, bitmap)
        }
    } finally {
        try { retriever.release() } finally { remote?.close() }
    }
}
