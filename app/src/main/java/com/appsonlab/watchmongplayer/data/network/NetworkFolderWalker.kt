package com.appsonlab.watchmongplayer.data.network

import com.appsonlab.watchmongplayer.domain.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun <T> walkNetworkFolders(
    root: String,
    list: suspend (String) -> List<T>,
    skipInaccessible: (Exception) -> Boolean = { false },
    onSkipped: () -> Unit = {},
    childFolder: (String, T) -> String?
) {
    val pending = ArrayDeque(listOf(root))
    val visited = mutableSetOf<String>()
    while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        val path = pending.removeFirst()
        if (!visited.add(path)) continue
        val entries = try {
            list(path)
        } catch (error: Exception) {
            if (error is CancellationException || path == root || !skipInaccessible(error)) throw error
            onSkipped()
            continue
        }
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            childFolder(path, entry)?.let(pending::addLast)
        }
    }
}

internal data class NetworkScanResult(val videos: List<MediaItem>, val partial: Boolean) {
    fun updateIndex(previous: List<MediaItem>): List<MediaItem> =
        if (partial) (videos + previous).distinctBy { it.id } else videos
}

// A server-wide index must distinguish equally named files on different SMB shares.
// Entries from an explicitly configured share retain their original relative path and ID.
internal fun smbIndexedPath(serverRoot: Boolean, share: String, path: String): String =
    if (serverRoot) "$share/${path.replace('\\', '/').trimStart('/')}" else path

internal fun resolveSmbIndexedPath(configuredRoot: String, indexedPath: String): Pair<String, String> {
    val share = UnifiedNetworkBrowser.splitSmbShareAndSubdir(configuredRoot).first
    return if (share.isEmpty()) UnifiedNetworkBrowser.splitSmbShareAndSubdir(indexedPath)
        else share to indexedPath.replace('/', '\\')
}
