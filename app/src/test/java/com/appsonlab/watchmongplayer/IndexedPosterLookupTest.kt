package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import org.junit.Assert.*
import org.junit.Test

class IndexedPosterLookupTest {
    private val media = MediaItem("nas1", "Heretic", "Heretic.2024.mkv", uri = "smb://sample/Heretic.mkv",
        networkSourceId = "server", sourceType = MediaSourceType.NETWORK, sourceLabel = "NAS")

    @Test fun foregroundIndexEnablesOnlyThatSource() {
        assertFalse(WatchmongUiState(posterSources = setOf("server")).mayLookupPoster(media))
        val state = WatchmongUiState(networkAutoPosters = true, posterSources = setOf("server"))
        assertTrue(state.mayLookupPoster(media))
        assertFalse(state.mayLookupPoster(media.copy(networkSourceId = "other")))
        assertFalse(state.mayLookupPoster(media.copy(sourceType = MediaSourceType.LOCAL)))
        assertFalse(WatchmongUiState().mayLookupPoster(media))
    }

    @Test fun disablingNetworkLookupsAlsoStopsPreviouslyIndexedSources() {
        val state = WatchmongUiState(autoMatchWatchmong = true, networkAutoPosters = false, posterSources = setOf("server"))
        assertFalse(state.mayLookupPoster(media))
        assertTrue(state.mayLookupPoster(media.copy(sourceType = MediaSourceType.LOCAL)))
    }

    @Test fun audioFilesArePlayableAndNeverTriggerFilmTitleSearches() {
        val state = WatchmongUiState(posterSources = setOf("server"), autoMatchWatchmong = true, networkAutoPosters = true)
        listOf("Track.FLAC", "Track.alac", "Track.ogg", "Track.opus", "Track.m4a", "Track.wav").forEach { name ->
            assertTrue(FilenameParser.isPlayableFilename(name))
            assertFalse(FilenameParser.isVideoFilename(name))
            assertEquals("Track", FilenameParser.parse(name).cleanTitle)
            assertFalse(state.mayLookupPoster(media.copy(originalFilename = name)))
        }
        assertFalse(state.mayLookupPoster(media.copy(mediaType = "오디오")))
        assertFalse(FilenameParser.isPlayableFilename("notes.txt"))
    }
}
