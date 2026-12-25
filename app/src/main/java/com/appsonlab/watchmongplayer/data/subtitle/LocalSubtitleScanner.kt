package com.appsonlab.watchmongplayer.data.subtitle

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalSubtitleScanner(private val context: Context) {
    private val extensions = setOf("srt", "smi", "ass", "ssa", "vtt")

    suspend fun findNearbySubtitles(media: MediaItem): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val parent = media.localDocumentParentId ?: return@withContext emptyList()
        val tree = media.folderBucketId?.let(Uri::parse) ?: return@withContext emptyList()
        if (!DocumentsContract.isTreeUri(tree)) return@withContext emptyList()
        val videoName = media.originalFilename.substringBeforeLast('.')
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val subtitles = mutableListOf<SubtitleTrack>()
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                if (cursor.getString(2) == Document.MIME_TYPE_DIR || name.substringAfterLast('.', "").lowercase() !in extensions) continue
                subtitles.add(SubtitleTrack(
                    id = "tree_subtitle:" + tree.authority.orEmpty() + ":" + id,
                    displayName = name,
                    language = "자동",
                    sourceLabel = "영상과 같은 폴더",
                    localDocumentUri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                ))
            }
        }
        subtitles.sortedWith(compareByDescending<SubtitleTrack> { it.displayName.startsWith(videoName, ignoreCase = true) }
            .thenBy { it.displayName.lowercase() })
    }
}
