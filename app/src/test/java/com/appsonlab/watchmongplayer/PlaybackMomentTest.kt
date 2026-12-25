package com.appsonlab.watchmongplayer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.appsonlab.watchmongplayer.data.storage.PrivateFields
import com.appsonlab.watchmongplayer.data.storage.ProtectedPreferences
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.domain.model.*
import java.nio.file.Files
import javax.crypto.KeyGenerator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class PlaybackMomentTest {
    private val media = MediaItem("local", "영화", "My.Movie.mp4", uri = "content://private/42",
        sourceType = MediaSourceType.LOCAL, sourceLabel = "내 파일", sizeBytes = 714L, durationMs = 240000)
    private val scene = PlaybackMoment("one", media, "영화", MomentRange(10000, 130000))

    @Test fun defaultRangeFitsShortFilesAndNearTheEnd() {
        assertEquals(MomentRange(0, 375), MomentRange.at(300,375))
        assertEquals(MomentRange(9000,10000), MomentRange.at(12000,10000))
        assertEquals(MomentRange(70000,100000), MomentRange.at(70000,150000))
        assertFalse(MomentRange(1,1).valid())
        assertFalse(MomentRange(-1,400).valid())
        assertFalse(MomentRange(1,120002).valid())
        assertTrue(scene.range.valid())
    }

    @Test fun sharesMatchTheSourceWithoutSharingItsAddress() {
        val link = MomentLink.from(scene)
        assertEquals(link, MomentLink.fromText("제목 · 0:10 – 2:10\n${link.url}"))
        assertFalse(link.url.contains("private"))
        assertFalse(link.url.contains("My.Movie", true))
        assertTrue(link.matches(media.copy(uri = "smb://other/server", originalFilename = "MY.MOVIE.MP4")))
        assertFalse(link.matches(media.copy(sizeBytes = 500)))
        assertFalse(link.matches(media.copy(originalFilename = "Other.mp4")))
        assertNull(MomentLink.parse(link.url.substringBeforeLast('/') + "/140000"))
        assertNull(MomentLink.parse(link.url + "?redirect=https://example.org"))
        assertNull(MomentLink.parse(link.url.replace("/714/", "/9999999999999999999/")))
    }

    @Test fun experimentalGatePersistenceDeletionAndEncryption() = runBlocking {
        val dir = Files.createTempDirectory("moments").toFile()
        val file = dir.resolve("test.preferences_pb")
        val secret = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        val fields = PrivateFields { secret }
        var job = Job()
        fun store() = WatchmongStore(ProtectedPreferences(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO), produceFile = { file }),fields))
        try {
            var store = store()
            assertFalse(store.stateFlow.first().playbackLabs.moments)
            assertFalse(store.stateFlow.first().autoNextEpisode)
            store.setAutoNextEpisode(true)
            assertFalse(store.saveMoment(scene))
            store.updatePlaybackLabs { it.copy(moments = true) }
            assertTrue(store.saveMoment(scene))
            assertTrue(store.saveMoment(scene.copy(id = "same")))
            assertEquals(1, store.stateFlow.first().moments.size)
            job.cancelAndJoin()
            job = Job()
            store = store()
            assertTrue(store.stateFlow.first().autoNextEpisode)
            assertEquals(scene.range, store.stateFlow.first().moments.single().range)
            assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(media.uri))
            store.updatePlaybackLabs { it.copy(moments = false) }
            store.deleteMoment("same")
            assertTrue(store.stateFlow.first().moments.isEmpty())
            store.updatePlaybackLabs { it.copy(moments = true) }
            assertEquals("same", store.stateFlow.first().moments.single().id)
            store.deleteMoment("same")
            assertTrue(store.stateFlow.first().moments.isEmpty())
        } finally { job.cancelAndJoin(); dir.deleteRecursively() }
        Unit
    }
}
