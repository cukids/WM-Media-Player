package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryRemovalTest {
    private fun item(id: String, source: MediaSourceType = MediaSourceType.LOCAL) = MediaItem(
        id = id,
        title = "Title $id",
        originalFilename = "$id.mp4",
        uri = "content://video/$id",
        sourceType = source,
        sourceLabel = if (source == MediaSourceType.LOCAL) "로컬" else "NAS"
    )

    @Test
    fun hiddenLibraryIdsFiltersIndividualAndBatchItemsAcrossSources() {
        val local1 = item("local_1", MediaSourceType.LOCAL)
        val local2 = item("local_2", MediaSourceType.LOCAL)
        val net1 = item("net_1", MediaSourceType.NETWORK)
        val direct1 = item("direct_1", MediaSourceType.LOCAL)

        val initial = WatchmongUiState(
            rawLocalVideos = listOf(local1, local2),
            networkVideos = listOf(net1),
            directVideos = listOf(direct1)
        )
        assertEquals(listOf("local_1", "local_2", "net_1", "direct_1"), initial.allLibrary.map { it.id })

        val afterSingleDelete = initial.copy(hiddenLibraryIds = setOf("local_1"))
        assertEquals(listOf("local_2", "net_1", "direct_1"), afterSingleDelete.allLibrary.map { it.id })
        assertEquals(listOf("local_2", "net_1", "direct_1"), afterSingleDelete.browsableLibrary.map { it.id })

        val afterBatchDelete = initial.copy(hiddenLibraryIds = setOf("local_1", "net_1", "direct_1"))
        assertEquals(listOf("local_2"), afterBatchDelete.allLibrary.map { it.id })
        assertEquals(emptyList<String>(), afterBatchDelete.copy(librarySourceFilter = ThemeSourceFilter.NETWORK).browsableLibrary.map { it.id })

        val afterRestore = afterBatchDelete.copy(hiddenLibraryIds = emptySet())
        assertEquals(4, afterRestore.allLibrary.size)
    }
}
