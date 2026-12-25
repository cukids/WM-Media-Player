package com.appsonlab.watchmongplayer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.SubtitleColor
import com.appsonlab.watchmongplayer.domain.model.playbackSpeeds
import com.appsonlab.watchmongplayer.ui.screens.adjustedVideoZoom
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LiquidPreferencesTest {
    @Test fun subtitleColorAndTutorialCompletionSurviveRestart() = runBlocking {
        val directory = Files.createTempDirectory("player-onboarding").toFile()
        val file = directory.resolve("settings.preferences_pb")
        var job = Job()
        fun open() = WatchmongStore(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO), produceFile = { file }))
        try {
            val first = open()
            assertEquals(false, first.stateFlow.first().tutorialCompleted)
            assertEquals(SubtitleColor.ORIGINAL, first.stateFlow.first().subtitleColor)
            first.setSubtitleColor(SubtitleColor.YELLOW)
            first.finishTutorial()
            job.cancelAndJoin()
            job = Job()
            val restored = open().stateFlow.first()
            assertEquals(true, restored.tutorialCompleted)
            assertEquals(SubtitleColor.YELLOW, restored.subtitleColor)
        } finally {
            job.cancelAndJoin()
            directory.deleteRecursively()
        }
        Unit
    }

    @Test fun supportedZoomAndSpeedLimits() {
        assertEquals(.5f, adjustedVideoZoom(1f, .02f))
        assertEquals(3f, adjustedVideoZoom(2f, 3f))
        assertEquals(1.5f, adjustedVideoZoom(1.5f, Float.NaN))
        assertEquals(4f, playbackSpeeds.last())
        assertEquals(playbackSpeeds.distinct().sorted(), playbackSpeeds)
    }

    @Test fun themeAndGlassRestoreIndependentlyAfterRestart() = runBlocking {
        val directory = Files.createTempDirectory("watchmong-theme").toFile()
        val prefs = directory.resolve("theme.preferences_pb")
        var scopeJob = Job()
        fun openStore() = WatchmongStore(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + scopeJob), produceFile = { prefs }))

        try {
            var store = openStore()
            for (enabled in listOf(true, false)) {
                store.updatePlaybackLabs { it.copy(liquidGlass = enabled) }
                for (theme in AppThemeMode.entries) {
                    store.saveThemeMode(theme)
                    scopeJob.cancelAndJoin()
                    scopeJob = Job()
                    store = openStore()
                    assertEquals(enabled, store.liquidGlassFlow.first())
                    assertEquals(theme, store.themeModeFlow.first())
                    val restored = store.stateFlow.first()
                    assertEquals(enabled, restored.playbackLabs.liquidGlass)
                    assertEquals(theme, restored.themeMode)
                }
            }
        } finally {
            scopeJob.cancelAndJoin()
            directory.deleteRecursively()
        }
        Unit
    }
}
