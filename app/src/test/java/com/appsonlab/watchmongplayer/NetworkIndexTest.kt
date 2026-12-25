package com.appsonlab.watchmongplayer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.appsonlab.watchmongplayer.data.network.NetworkScanResult
import com.appsonlab.watchmongplayer.data.network.resolveSmbIndexedPath
import com.appsonlab.watchmongplayer.data.network.smbIndexedPath
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class NetworkIndexTest {
    @Test fun rootAndConfiguredSharePathsRoundTripWithoutCollisions() {
        val path = "Movies\\clip #1.mkv"
        val rootKey = smbIndexedPath(true, "Media", path)
        assertEquals("Media/Movies/clip #1.mkv", rootKey)
        assertEquals("Media" to path, resolveSmbIndexedPath("/", rootKey))
        assertNotEquals(rootKey, smbIndexedPath(true, "Archive", path))
        assertEquals(path, smbIndexedPath(false, "Media", path))
        assertEquals("Media" to path, resolveSmbIndexedPath("Media/Movies", path))
    }

    @Test fun savingAndIndexingRetainsEarlierFoldersAcrossRestart() = runBlocking {
        val directory = Files.createTempDirectory("watchmong-index").toFile()
        val prefs = directory.resolve("library.preferences_pb")
        var job = Job()
        fun open() = WatchmongStore(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job), produceFile = { prefs }))
        fun video(id: String, source: String) = MediaItem(id, id, "$id.mp4",
            uri = "smb://$source/$id", sourceType = MediaSourceType.NETWORK, sourceLabel = source, networkSourceId = source)
        try {
            var store = open()
            val child = SavedNetworkSource(id = "child", name = "기존 영화 폴더", protocol = NetworkProtocol.SMB,
                host = "nas.home", shareOrPath = "Movies/Archive")
            val root = child.copy(id = "root", name = "서버 전체", shareOrPath = "")
            val original = video("old", child.id)
            store.addNetworkSource(child)
            store.saveNetworkLibrary(child, NetworkScanResult(listOf(original), false))
            store.addNetworkSource(root)
            val movie = video("new", root.id)
            val second = video("subfolder", root.id)
            store.saveNetworkLibrary(root, NetworkScanResult(listOf(movie, second), false))
            val reconnected = store.addNetworkSource(root.copy(id = "duplicate", host = "NAS.HOME", shareOrPath = "/", name = "자동 검색"))
            assertEquals(root.id, reconnected.id)
            assertEquals(root.name, reconnected.name)
            val partial = store.saveNetworkLibrary(reconnected, NetworkScanResult(listOf(movie), true))
            assertEquals(setOf(movie, second), partial?.toSet())
            job.cancelAndJoin()
            job = Job()
            store = open()
            assertEquals(setOf("child","root"), store.stateFlow.first().networkSources.map { it.id }.toSet())
            assertEquals(setOf(original, movie, second), store.networkLibraryFlow.first().toSet())
            assertNull(store.saveNetworkLibrary(root, NetworkScanResult(emptyList(), false)))
            store.saveNetworkLibrary(reconnected, NetworkScanResult(listOf(second), false))
            assertEquals(setOf(original, second), store.networkLibraryFlow.first().toSet())
        } finally {
            job.cancelAndJoin()
            directory.deleteRecursively()
        }
        Unit
    }
}
