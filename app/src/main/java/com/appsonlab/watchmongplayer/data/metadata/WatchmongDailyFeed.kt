package com.appsonlab.watchmongplayer.data.metadata

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.coroutineContext

private val Context.watchmongFeedCache by preferencesDataStore(name = "watchmong_feed_cache")

internal fun watchmongFeedIsDue(lastSuccessMs: Long, nowMs: Long, zone: ZoneId): Boolean {
    if (lastSuccessMs <= 0) return true
    val previousDate = Instant.ofEpochMilli(lastSuccessMs).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    return previousDate != today
}

internal object WatchmongDailyFeed {
    private val snapshot = stringPreferencesKey("daily_catalog_json")
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Mutex()

    fun cached(context: Context) = context.watchmongFeedCache.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            prefs[snapshot]?.let { runCatching { json.decodeFromString<WatchmongFeedBundle>(it) }.getOrNull() }
                ?: WatchmongFeedBundle()
        }

    suspend fun refresh(
        context: Context,
        force: Boolean = false,
        onFetching: () -> Unit = {},
        onPartial: (WatchmongFeedBundle) -> Unit = {}
    ): Result<WatchmongFeedBundle> = refreshLock.withLock {
        val previous = cached(context).first()
        if (!force && !watchmongFeedIsDue(previous.loadedAtMs, System.currentTimeMillis(), ZoneId.systemDefault())) {
            return@withLock Result.success(previous)
        }

        onFetching()
        WatchmongFeedRepository.fetchLiveFeeds(onPartial = onPartial).mapCatching { fetched ->
            coroutineContext.ensureActive()
            val updated = fetched.fillMissing(previous).copy(loadedAtMs = System.currentTimeMillis())
            context.watchmongFeedCache.edit { prefs ->
                prefs[snapshot] = json.encodeToString(WatchmongFeedBundle.serializer(), updated)
            }
            updated
        }
    }
}
