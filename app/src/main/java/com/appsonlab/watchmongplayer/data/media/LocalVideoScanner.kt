package com.appsonlab.watchmongplayer.data.media

import android.content.Context
import com.appsonlab.watchmongplayer.isExternalMediaType
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import android.util.Size
import com.appsonlab.watchmongplayer.domain.model.LocalVideoFolder
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.util.UUID

data class LocalScanResult(
    val videos: List<MediaItem>,
    val folders: List<LocalVideoFolder>
)

class LocalVideoScanner(private val context: Context) {

    private val resolver get() = context.contentResolver

    fun grantFolderAccess(uri: Uri) {
        check(DocumentsContract.isTreeUri(uri))
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun releaseFolderAccess(folderId: String) {
        val uri = resolver.persistedUriPermissions.firstOrNull { it.uri.toString() == folderId }?.uri ?: return
        resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    suspend fun scanDeviceVideosAndFolders(): LocalScanResult = withContext(Dispatchers.IO) {
        val videos = linkedMapOf<String, Pair<Long, MediaItem>>()
        val folders = mutableListOf<LocalVideoFolder>()
        val trees = resolver.persistedUriPermissions
            .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) && it.uri.pathSegments.size == 2 }
            .map { it.uri }.sortedBy(Uri::toString)

        for (tree in trees) {
            ensureActive()
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
            val rootName = runCatching {
                resolver.query(rootUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: rootId.substringAfterLast('/').substringAfterLast(':').ifBlank { "영상 폴더" }
            val folderId = tree.toString()
            val visited = mutableSetOf<String>()
            val pending = ArrayDeque<Pair<String, String>>()
            pending.add(rootId to rootName)
            var count = 0

            while (pending.isNotEmpty()) {
                ensureActive()
                val (parentId, parentName) = pending.removeFirst()
                if (!visited.add(parentId)) continue
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
                val cursor = try {
                    resolver.query(children, documentProjection, null, null, null)
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                } ?: continue
                cursor.use {
                    while (it.moveToNext()) {
                        ensureActive()
                        val documentId = it.getString(0) ?: continue
                        val name = it.getString(1) ?: continue
                        val mime = it.getString(2).orEmpty()
                        if (mime == Document.MIME_TYPE_DIR) {
                            pending.add(documentId to name)
                            continue
                        }
                        if (!mime.startsWith("video/") && !FilenameParser.isPlayableFilename(name) && !mime.startsWith("audio/")) continue
                        val identity = tree.authority.orEmpty() + ":" + documentId
                        if (identity in videos) continue
                        count++
                        val parsed = FilenameParser.parse(name)
                        val item = MediaItem(
                            id = "tree_" + UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8)),
                            title = name.substringBeforeLast('.', name),
                            originalFilename = name,
                            year = parsed.year,
                            mediaType = if (mime.startsWith("audio/") || FilenameParser.isAudioFilename(name)) "오디오" else if (parsed.season != null) "드라마" else "영화",
                            season = parsed.season,
                            episode = parsed.episode,
                            uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId).toString(),
                            folderBucketId = folderId,
                            folderLabel = parentName,
                            localDocumentParentId = parentId,
                            sourceType = MediaSourceType.LOCAL,
                            sourceLabel = "이 기기 · " + rootName,
                            sizeBytes = it.getLong(3)
                        )
                        videos[identity] = it.getLong(4) to item
                    }
                }
            }
            folders.add(LocalVideoFolder(folderId, rootName, count))
        }
        LocalScanResult(videos.values.sortedByDescending { it.first }.map { it.second },
            folders.sortedByDescending { it.videoCount })
    }

    private val documentProjection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED
    )

    suspend fun createMediaItemFromPickedUri(uri: Uri, fromExternalApp: Boolean = false): MediaItem = withContext(Dispatchers.IO) {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
        var size = 0L
        val metadata = try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        metadata?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = resolver.getType(uri)
        if (fromExternalApp) {
            val genericType = mime.isNullOrBlank() || mime == "application/octet-stream" || mime == "*/*"
            require(isExternalMediaType(mime) || genericType)
            resolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                if (size <= 0 && descriptor.length >= 0) size = descriptor.length
            } ?: throw java.io.FileNotFoundException("Media is unavailable")
        }
        val parsed = FilenameParser.parse(displayName)
        MediaItem(
            id = "picked_${uri.toString().hashCode()}",
            title = displayName.substringBeforeLast('.', displayName),
            originalFilename = displayName,
            year = parsed.year,
            mediaType = if (mime?.startsWith("audio/") == true || FilenameParser.isAudioFilename(displayName)) "오디오" else if (parsed.season != null) "드라마" else "영화",
            season = parsed.season,
            episode = parsed.episode,
            uri = uri.toString(),
            sourceType = MediaSourceType.LOCAL,
            sourceLabel = "이 기기 · 파일 열기",
            sizeBytes = size
        )
    }

    suspend fun loadThumbnail(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!uriString.startsWith("content://")) return@withContext null
        val uri = Uri.parse(uriString)
        val thumbnail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(360, 540), null) }.getOrNull()
        } else null
        thumbnail ?: videoFrame(uri)
    }

    private fun videoFrame(uri: Uri): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(-1L, option, 360, 540)
            } else {
                retriever.getFrameAtTime(-1L, option)?.let { frame ->
                    val scale = minOf(360f / frame.width, 540f / frame.height, 1f)
                    if (scale == 1f) frame else {
                        val width = (frame.width * scale).toInt().coerceAtLeast(1)
                        val height = (frame.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(frame, width, height, true).also { frame.recycle() }
                    }
                }
            }
        } finally {
            retriever.release()
        }
    }.getOrNull()
}
