package com.appsonlab.watchmongplayer.data.storage

import com.appsonlab.watchmongplayer.data.network.NetworkScanResult
import com.appsonlab.watchmongplayer.domain.model.sameRegisteredFolder
import com.appsonlab.watchmongplayer.domain.model.MediaItem

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.appsonlab.watchmongplayer.data.account.WatchmongMyInfoResponse
import com.appsonlab.watchmongplayer.data.account.WmPointRankEntry
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedBundle
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderSelection
import com.appsonlab.watchmongplayer.domain.model.PlaybackMoment
import com.appsonlab.watchmongplayer.domain.model.PlaybackLabSettings
import com.appsonlab.watchmongplayer.domain.model.AudioPassthroughSettings
import com.appsonlab.watchmongplayer.domain.model.BufferProfile
import com.appsonlab.watchmongplayer.domain.model.DecoderMode
import com.appsonlab.watchmongplayer.domain.model.VideoDecoderSettings
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.PlaybackRecord
import com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.model.SmbVersionPreference
import com.appsonlab.watchmongplayer.domain.model.SubtitleColor
import com.appsonlab.watchmongplayer.domain.model.SubtitleBackground
import com.appsonlab.watchmongplayer.domain.model.StoredSubtitle
import com.appsonlab.watchmongplayer.domain.model.SubtitleSize
import com.appsonlab.watchmongplayer.domain.model.VideoResizeOption
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.watchmongDataStore by preferencesDataStore(
    name = "watchmong_player_v11_prefs", produceMigrations = { listOf(playerPrivateFields) }
)

data class PersistedAppState(
    val moments: List<PlaybackMoment> = emptyList(),
    val playbackRecords: List<PlaybackRecord> = emptyList(),
    val watchLaterIds: Set<String> = emptySet(),
    val favoriteItems: List<MediaItem> = emptyList(),
    val networkSources: List<SavedNetworkSource> = emptyList(),
    val disabledLocalFolders: Set<String> = emptySet(),
    val hiddenLibraryIds: Set<String> = emptySet(),
    val metadataCache: Map<String, WatchmongMetadata> = emptyMap(),
    val tutorialCompleted: Boolean = false,
    val subtitleColor: SubtitleColor = SubtitleColor.ORIGINAL,
    val subtitleEnabled: Boolean = true,
    val subtitleSize: SubtitleSize = SubtitleSize.MEDIUM,
    val subtitleBackground: SubtitleBackground = SubtitleBackground.TRANSLUCENT,
    val defaultSubtitleLang: String = "ko",
    val enableLocalSubtitles: Boolean = true,
    val enableNetworkSubtitles: Boolean = true,
    val enableOpenSubtitles: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultResizeOption: VideoResizeOption = VideoResizeOption.FIT,
    val videoUpscalingEnabled: Boolean = false,
    val playbackLabs: PlaybackLabSettings = PlaybackLabSettings(),
    val subtitleOffsetsMs: Map<String, Long> = emptyMap(),
    val autoNextEpisode: Boolean = false,
    val autoResumeEnabled: Boolean = true,
    val autoRotateLandscape: Boolean = false,
    val autoMatchWatchmong: Boolean = false,
    val networkAutoPosters: Boolean = false,
    val posterSources: Set<String> = emptySet(),
    val networkTimeoutSec: Int = 15,
    val bufferProfile: BufferProfile = BufferProfile.NORMAL,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val themeFolders: Map<AppThemeMode, ThemeFolderSelection> = emptyMap(),
    val homeTilePreviewEnabled: Boolean = true,
    val enabledWatchmongMenus: Set<String> = com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.DEFAULT_ENABLED_KEYS,
    val allowCellularNetwork: Boolean = false,
    val cacheSizeMb: Int = 128,
    val seekStepSec: Int = 10,
    val videoDecoders: VideoDecoderSettings = VideoDecoderSettings(),
    val audioPassthrough: AudioPassthroughSettings = AudioPassthroughSettings(),
    val openSubtitlesJwt: String? = null,
    val openSubtitlesUser: String? = null,
    val watchmongEmail: String? = null,
    val watchmongToken: String? = null,
    val lastWatchmongSyncMs: Long = 0L
)

class WatchmongStore internal constructor(private val dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) {
    constructor(context: Context) : this(ProtectedPreferences(context.applicationContext.watchmongDataStore, playerPrivateFields))


    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val keyMoments = stringPreferencesKey("playback_moments_json")
    private val momentSerializer = ListSerializer(PlaybackMoment.serializer())
    private val keyPlaybackRecords = stringPreferencesKey("playback_records_json")
    private val keyWatchLater = stringPreferencesKey("watch_later_json")
    private val keyFavorites = stringPreferencesKey("favorites_json")
    private val keyNetworkSources = stringPreferencesKey("network_sources_json")
    private val keyNetworkLibrary = stringPreferencesKey("network_library_json")
    private val keyAppliedSubtitles = stringPreferencesKey("applied_subtitles_json")
    private val keyDisabledFolders = stringPreferencesKey("disabled_local_folders_json")
    private val keyHiddenLibraryIds = stringPreferencesKey("hidden_library_ids_json")
    private val keyMetadataCache = stringPreferencesKey("watchmong_metadata_cache_json")
    private val keyTutorial = booleanPreferencesKey("tutorial_completed")
    private val keySubColor = stringPreferencesKey("sub_color")
    private val keySubEnabled = booleanPreferencesKey("sub_enabled")
    private val keySubSize = stringPreferencesKey("sub_size")
    private val keySubBg = stringPreferencesKey("sub_bg")
    private val keySubLang = stringPreferencesKey("sub_lang")
    private val keySubSrcLocal = booleanPreferencesKey("sub_src_local")
    private val keySubSrcNetwork = booleanPreferencesKey("sub_src_network")
    private val keySubSrcOpen = booleanPreferencesKey("sub_src_open")
    private val keyDefaultSpeed = floatPreferencesKey("default_speed")
    private val keyDefaultResize = stringPreferencesKey("default_resize")
    private val keyVideoUpscaling = booleanPreferencesKey("labs_video_upscaling")
    private val keyPlaybackLabs = stringPreferencesKey("playback_labs_json")
    private val keySubtitleOffsets = stringPreferencesKey("subtitle_offsets_ms")
    private val keyAutoNext = booleanPreferencesKey("auto_next_episode")
    private val keyAutoResume = booleanPreferencesKey("auto_resume")
    private val keyAutoRotate = booleanPreferencesKey("auto_rotate")
    private val keyNetworkAutoPosters = booleanPreferencesKey("network_poster_consent_v2")
    private val keyPosterSources = androidx.datastore.preferences.core.stringSetPreferencesKey("indexed_poster_sources")
    private val keyAutoMatch = booleanPreferencesKey("auto_match_watchmong")
    private val keyNetTimeout = stringPreferencesKey("net_timeout_sec")
    private val keyBufferProfile = stringPreferencesKey("buffer_profile")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyThemeFolders = stringPreferencesKey("theme_display_folders")
    private val keyHomeTilePreview = booleanPreferencesKey("home_tile_preview")
    private val keyEnabledWmMenus = stringPreferencesKey("enabled_watchmong_menus_json")
    private val keyCellular = booleanPreferencesKey("allow_cellular")
    private val keyCacheMb = stringPreferencesKey("cache_size_mb")
    private val keySeekStep = stringPreferencesKey("seek_step_sec")
    private val keyVideoDecoders = stringPreferencesKey("video_decoders_json")
    private val keyAudioPass = stringPreferencesKey("audio_passthrough_json")
    private val keyOsJwt = stringPreferencesKey("os_jwt")
    private val keyOsUser = stringPreferencesKey("os_user")
    private val keyWmEmail = stringPreferencesKey("wm_email")
    private val keyWmToken = stringPreferencesKey("wm_token")
    private val keyWmSyncMs = stringPreferencesKey("wm_sync_ms")

    private val themeFoldersSerializer = MapSerializer(AppThemeMode.serializer(), ThemeFolderSelection.serializer())
    private val networkLibrarySerializer = MapSerializer(String.serializer(), ListSerializer(MediaItem.serializer()))
    private val appliedSubtitlesSerializer = MapSerializer(String.serializer(), StoredSubtitle.serializer())

    val networkLibraryFlow: Flow<List<MediaItem>> = dataStore.data
        .map { it[keyNetworkLibrary] }
        .distinctUntilChanged()
        .map { decodeNetworkLibrary(it).values.flatten() }

    val liquidGlassFlow: Flow<Boolean> = dataStore.data
        .map { decodePlaybackLabs(it[keyPlaybackLabs]).liquidGlass }.distinctUntilChanged()

    val themeModeFlow: Flow<AppThemeMode> = dataStore.data
        .map { decodeThemeMode(it[keyThemeMode]) }
        .distinctUntilChanged()

    private fun decodeThemeMode(name: String?): AppThemeMode =
        AppThemeMode.entries.firstOrNull { it.name == name } ?: AppThemeMode.DARK

    val stateFlow: Flow<PersistedAppState> = dataStore.data.map { prefs ->
        val labs = decodePlaybackLabs(prefs[keyPlaybackLabs])
        val records = prefs[keyPlaybackRecords]?.let { raw ->
            runCatching { json.decodeFromString(ListSerializer(PlaybackRecord.serializer()), raw) }.getOrDefault(emptyList())
        }.orEmpty()

        val watchLater = prefs[keyWatchLater]?.let { raw ->
            runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
        }.orEmpty()

        val sources = prefs[keyNetworkSources]?.let { raw ->
            runCatching { json.decodeFromString(ListSerializer(SavedNetworkSource.serializer()), raw) }.getOrDefault(emptyList())
        }.orEmpty()

        val disabledFolders = prefs[keyDisabledFolders]?.let { raw ->
            runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
        }.orEmpty()

        val hiddenLibrary = prefs[keyHiddenLibraryIds]?.let { raw ->
            runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
        }.orEmpty()

        val metaCache = prefs[keyMetadataCache]?.let { raw ->
            runCatching {
                json.decodeFromString(MapSerializer(String.serializer(), WatchmongMetadata.serializer()), raw)
            }.getOrDefault(emptyMap())
        }.orEmpty()

        PersistedAppState(
            playbackRecords = records,
            watchLaterIds = watchLater,
            favoriteItems = decodeFavorites(prefs[keyFavorites]),
            networkSources = sources,
            disabledLocalFolders = disabledFolders,
            hiddenLibraryIds = hiddenLibrary,
            metadataCache = metaCache,
            tutorialCompleted = prefs[keyTutorial] ?: false,
            subtitleColor = SubtitleColor.entries.firstOrNull { it.name == prefs[keySubColor] } ?: SubtitleColor.ORIGINAL,
            subtitleEnabled = prefs[keySubEnabled] ?: true,
            subtitleSize = prefs[keySubSize]?.let { runCatching { SubtitleSize.valueOf(it) }.getOrNull() } ?: SubtitleSize.MEDIUM,
            subtitleBackground = prefs[keySubBg]?.let { runCatching { SubtitleBackground.valueOf(it) }.getOrNull() } ?: SubtitleBackground.TRANSLUCENT,
            defaultSubtitleLang = prefs[keySubLang] ?: "ko",
            enableLocalSubtitles = prefs[keySubSrcLocal] ?: true,
            enableNetworkSubtitles = prefs[keySubSrcNetwork] ?: true,
            enableOpenSubtitles = prefs[keySubSrcOpen] ?: true,
            defaultPlaybackSpeed = prefs[keyDefaultSpeed] ?: 1.0f,
            defaultResizeOption = prefs[keyDefaultResize]?.let { runCatching { VideoResizeOption.valueOf(it) }.getOrNull() } ?: VideoResizeOption.FIT,
            videoUpscalingEnabled = prefs[keyVideoUpscaling] ?: false,
            playbackLabs = labs,
            moments = if (labs.moments) readMoments(prefs[keyMoments]) else emptyList(),
            subtitleOffsetsMs = decodeSubtitleOffsets(prefs[keySubtitleOffsets]),
            autoNextEpisode = prefs[keyAutoNext] ?: false,
            autoResumeEnabled = prefs[keyAutoResume] ?: true,
            autoRotateLandscape = prefs[keyAutoRotate] ?: false,
            autoMatchWatchmong = prefs[keyAutoMatch] ?: false,
            networkAutoPosters = prefs[keyNetworkAutoPosters] ?: false,
            posterSources = prefs[keyPosterSources].orEmpty(),
            networkTimeoutSec = prefs[keyNetTimeout]?.toIntOrNull() ?: 15,
            bufferProfile = prefs[keyBufferProfile]?.let { runCatching { BufferProfile.valueOf(it) }.getOrNull() } ?: BufferProfile.NORMAL,
            themeMode = decodeThemeMode(prefs[keyThemeMode]),
            themeFolders = decodeThemeFolders(prefs[keyThemeFolders]),
            homeTilePreviewEnabled = prefs[keyHomeTilePreview] ?: true,
            enabledWatchmongMenus = prefs[keyEnabledWmMenus]?.let {
                runCatching { json.decodeFromString(SetSerializer(String.serializer()), it) }.getOrNull()
                    ?.let { stored -> com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.resolveVisibleMenus(stored)
                        .map { menu -> menu.key }.toSet() }
            }
                ?: com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.DEFAULT_ENABLED_KEYS,
            allowCellularNetwork = prefs[keyCellular] ?: false,
            cacheSizeMb = prefs[keyCacheMb]?.toIntOrNull() ?: 128,
            seekStepSec = prefs[keySeekStep]?.toIntOrNull() ?: 10,
            videoDecoders = prefs[keyVideoDecoders]?.let { raw -> runCatching { json.decodeFromString(VideoDecoderSettings.serializer(), raw) }.getOrNull() } ?: VideoDecoderSettings(),
            audioPassthrough = prefs[keyAudioPass]?.let { raw -> runCatching { json.decodeFromString(AudioPassthroughSettings.serializer(), raw) }.getOrNull() } ?: AudioPassthroughSettings(),
            openSubtitlesJwt = prefs[keyOsJwt],
            openSubtitlesUser = prefs[keyOsUser],
            watchmongEmail = prefs[keyWmEmail],
            watchmongToken = prefs[keyWmToken],
            lastWatchmongSyncMs = prefs[keyWmSyncMs]?.toLongOrNull() ?: 0L
        )
    }

    suspend fun savePlaybackRecord(record: PlaybackRecord) {
        dataStore.edit { prefs ->
            val current = prefs[keyPlaybackRecords]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(PlaybackRecord.serializer()), raw) }.getOrDefault(emptyList())
            }.orEmpty().filterNot { it.mediaId == record.mediaId }
            prefs[keyPlaybackRecords] = json.encodeToString(ListSerializer(PlaybackRecord.serializer()), (listOf(record) + current).take(200))
        }
    }

    suspend fun removePlaybackRecord(mediaId: String) {
        dataStore.edit { prefs ->
            val current = prefs[keyPlaybackRecords]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(PlaybackRecord.serializer()), raw) }.getOrDefault(emptyList())
            }.orEmpty().filterNot { it.mediaId == mediaId }
            prefs[keyPlaybackRecords] = json.encodeToString(ListSerializer(PlaybackRecord.serializer()), current)
        }
    }

    suspend fun clearPlaybackHistory() {
        dataStore.edit { it.remove(keyPlaybackRecords) }
    }

    suspend fun toggleWatchLater(mediaId: String) {
        dataStore.edit { prefs ->
            val current = prefs[keyWatchLater]?.let { raw ->
                runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
            }.orEmpty().toMutableSet()
            if (!current.add(mediaId)) current.remove(mediaId)
            prefs[keyWatchLater] = json.encodeToString(SetSerializer(String.serializer()), current)
        }
    }

    suspend fun toggleFavorite(media: MediaItem) {
        dataStore.edit { prefs ->
            val items = decodeFavorites(prefs[keyFavorites])
            val remaining = items.filterNot { it.id == media.id }
            val updated = if (items.size == remaining.size) listOf(media.copy(metadata = null)) + remaining else remaining
            prefs[keyFavorites] = json.encodeToString(ListSerializer(MediaItem.serializer()), updated)
        }
    }

    private fun decodeFavorites(raw: String?): List<MediaItem> = raw?.let {
        runCatching { json.decodeFromString(ListSerializer(MediaItem.serializer()), it) }.getOrNull()
    }.orEmpty()

    suspend fun toggleWatchmongMenu(key: String, playRelease: Boolean) {
        val menus = com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
        if (menus.availableMenus(playRelease).none { it.key == key }) return
        dataStore.edit { prefs ->
            val saved = prefs[keyEnabledWmMenus]?.let { raw ->
                runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrNull()
            } ?: menus.DEFAULT_ENABLED_KEYS
            val current = menus.resolveVisibleMenus(saved, playRelease).mapTo(mutableSetOf()) { it.key }
            if (key !in current) current.add(key)
            else if (current.size > menus.MIN_VISIBLE_MENUS) current.remove(key)
            prefs[keyEnabledWmMenus] = json.encodeToString(SetSerializer(String.serializer()), current)
        }
    }

    suspend fun setNetworkAutoPosters(enabled: Boolean) {
        dataStore.edit { it[keyNetworkAutoPosters] = enabled }
    }

    suspend fun addNetworkSource(source: SavedNetworkSource): SavedNetworkSource {
        var saved = source
        val serializer = ListSerializer(SavedNetworkSource.serializer())
        dataStore.edit { prefs ->
            val current = prefs[keyNetworkSources]?.let { json.decodeFromString(serializer, it) }.orEmpty()
            val index = current.indexOfFirst { it.sameRegisteredFolder(source) }
            val updated = current.toMutableList()
            if (index < 0) updated.add(source) else {
                saved = source.copy(id = current[index].id, name = current[index].name)
                updated[index] = saved
            }
            prefs[keyNetworkSources] = json.encodeToString(serializer, updated)
        }
        return saved
    }

    suspend fun saveNetworkSource(source: SavedNetworkSource) {
        dataStore.edit { prefs ->
            val current = prefs[keyNetworkSources]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(SavedNetworkSource.serializer()), raw) }.getOrDefault(emptyList())
            }.orEmpty().filterNot { it.id == source.id }
            prefs[keyNetworkSources] = json.encodeToString(ListSerializer(SavedNetworkSource.serializer()), current + source)
        }
    }

    suspend fun removeNetworkSource(sourceId: String) {
        dataStore.edit { prefs ->
            val current = prefs[keyNetworkSources]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(SavedNetworkSource.serializer()), raw) }.getOrDefault(emptyList())
            }.orEmpty().filterNot { it.id == sourceId }
            prefs[keyNetworkSources] = json.encodeToString(ListSerializer(SavedNetworkSource.serializer()), current)
            prefs[keyPosterSources] = prefs[keyPosterSources].orEmpty() - sourceId
            prefs[keyNetworkLibrary] = json.encodeToString(
                networkLibrarySerializer, decodeNetworkLibrary(prefs[keyNetworkLibrary]) - sourceId
            )
        }
    }

    internal suspend fun saveNetworkLibrary(source: SavedNetworkSource, scan: NetworkScanResult, includesPosterLookup: Boolean = false): List<MediaItem>? {
        var saved: List<MediaItem>? = null
        dataStore.edit { prefs ->
            val sources = prefs[keyNetworkSources]?.let {
                json.decodeFromString(ListSerializer(SavedNetworkSource.serializer()), it)
            }.orEmpty()
            if (source !in sources) return@edit
            val library = prefs[keyNetworkLibrary]?.let { json.decodeFromString(networkLibrarySerializer, it) }.orEmpty()
            val videos = scan.updateIndex(library[source.id].orEmpty())
            prefs[keyNetworkLibrary] = json.encodeToString(networkLibrarySerializer, library + (source.id to videos))
            if (includesPosterLookup && prefs[keyNetworkAutoPosters] == true) {
                prefs[keyPosterSources] = prefs[keyPosterSources].orEmpty() + source.id
            }
            saved = videos
        }
        return saved
    }

    private fun decodeNetworkLibrary(raw: String?): Map<String, List<MediaItem>> = raw?.let {
        runCatching { json.decodeFromString(networkLibrarySerializer, it) }.getOrDefault(emptyMap())
    }.orEmpty()

    suspend fun getAppliedSubtitle(mediaId: String): StoredSubtitle? =
        decodeAppliedSubtitles(dataStore.data.first()[keyAppliedSubtitles])[mediaId]

    suspend fun saveAppliedSubtitle(mediaId: String, subtitle: StoredSubtitle): StoredSubtitle? {
        var previous: StoredSubtitle? = null
        dataStore.edit { prefs ->
            val current = decodeAppliedSubtitles(prefs[keyAppliedSubtitles])
            previous = current[mediaId]
            prefs[keyAppliedSubtitles] = json.encodeToString(appliedSubtitlesSerializer, current + (mediaId to subtitle))
        }
        return previous
    }

    private fun decodeAppliedSubtitles(raw: String?): Map<String, StoredSubtitle> = raw?.let {
        runCatching { json.decodeFromString(appliedSubtitlesSerializer, it) }.getOrDefault(emptyMap())
    }.orEmpty()

    suspend fun toggleLocalFolderEnabled(bucketId: String) {
        dataStore.edit { prefs ->
            val disabled = prefs[keyDisabledFolders]?.let { raw ->
                runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
            }.orEmpty().toMutableSet()
            if (!disabled.add(bucketId)) disabled.remove(bucketId)
            prefs[keyDisabledFolders] = json.encodeToString(SetSerializer(String.serializer()), disabled)
        }
    }

    suspend fun hideLibraryItems(mediaIds: Collection<String>) {
        if (mediaIds.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[keyHiddenLibraryIds]?.let { raw ->
                runCatching { json.decodeFromString(SetSerializer(String.serializer()), raw) }.getOrDefault(emptySet())
            }.orEmpty().toMutableSet()
            current.addAll(mediaIds)
            prefs[keyHiddenLibraryIds] = json.encodeToString(SetSerializer(String.serializer()), current)
        }
    }

    suspend fun restoreHiddenLibraryItems() {
        dataStore.edit { it.remove(keyHiddenLibraryIds) }
    }

    suspend fun putMetadata(metadata: WatchmongMetadata, expectedUrl: String? = null) {
        dataStore.edit { prefs ->
            val current = prefs[keyMetadataCache]?.let { raw ->
                runCatching {
                    json.decodeFromString(MapSerializer(String.serializer(), WatchmongMetadata.serializer()), raw)
                }.getOrDefault(emptyMap())
            }.orEmpty().toMutableMap()
            if (expectedUrl != null && current[metadata.queryKey]?.watchmongUrl != expectedUrl) return@edit
            val existing = current[metadata.queryKey]?.takeIf { it.watchmongUrl == metadata.watchmongUrl }
            current[metadata.queryKey] = if (existing == null) metadata else metadata.copy(
                year = metadata.year ?: existing.year,
                posterUrl = metadata.posterUrl ?: existing.posterUrl,
                backdropUrl = metadata.backdropUrl ?: existing.backdropUrl,
                synopsis = metadata.synopsis.ifBlank { existing.synopsis },
                director = metadata.director.ifBlank { existing.director },
                cast = metadata.cast.ifBlank { existing.cast },
                rating = metadata.rating.ifBlank { existing.rating },
                ottSummary = metadata.ottSummary.ifBlank { existing.ottSummary },
                genres = metadata.genres.ifEmpty { existing.genres },
                people = metadata.people.ifEmpty { existing.people },
                peopleLoaded = metadata.peopleLoaded || existing.peopleLoaded,
                creditsLoaded = metadata.creditsLoaded || existing.creditsLoaded
            )
            prefs[keyMetadataCache] = json.encodeToString(MapSerializer(String.serializer(), WatchmongMetadata.serializer()), current)
        }
    }

    suspend fun clearMetadataCache() {
        dataStore.edit { it.remove(keyMetadataCache) }
    }

    suspend fun saveSubtitleSourceToggles(local: Boolean, network: Boolean, openSubtitles: Boolean) {
        dataStore.edit { prefs ->
            prefs[keySubSrcLocal] = local
            prefs[keySubSrcNetwork] = network
            prefs[keySubSrcOpen] = openSubtitles
        }
    }

    suspend fun finishTutorial() { dataStore.edit { it[keyTutorial] = true } }
    suspend fun setSubtitleColor(color: SubtitleColor) { dataStore.edit { it[keySubColor] = color.name } }

    suspend fun saveSubtitlePrefs(enabled: Boolean, size: SubtitleSize, bg: SubtitleBackground, lang: String) {
        dataStore.edit { prefs ->
            prefs[keySubEnabled] = enabled
            prefs[keySubSize] = size.name
            prefs[keySubBg] = bg.name
            prefs[keySubLang] = lang
        }
    }

    suspend fun saveThemeMode(theme: AppThemeMode) {
        dataStore.edit { it[keyThemeMode] = theme.name }
    }

    suspend fun saveThemeFolder(theme: AppThemeMode, folder: ThemeFolderSelection?) {
        dataStore.edit { prefs ->
            val folders = decodeThemeFolders(prefs[keyThemeFolders])
            val updated = if (folder == null) folders - theme else folders + (theme to folder)
            prefs[keyThemeFolders] = json.encodeToString(themeFoldersSerializer, updated)
        }
    }

    private fun decodeThemeFolders(raw: String?): Map<AppThemeMode, ThemeFolderSelection> =
        raw?.let { runCatching { json.decodeFromString(themeFoldersSerializer, it) }.getOrNull() }.orEmpty()

    suspend fun saveHomeTilePreview(enabled: Boolean) {
        dataStore.edit { it[keyHomeTilePreview] = enabled }
    }

    suspend fun saveVideoDecoders(decoders: VideoDecoderSettings) {
        dataStore.edit {
            it[keyVideoDecoders] = json.encodeToString(VideoDecoderSettings.serializer(), decoders)
        }
    }

    suspend fun saveAudioPassthrough(audio: AudioPassthroughSettings) {
        dataStore.edit {
            it[keyAudioPass] = json.encodeToString(AudioPassthroughSettings.serializer(), audio)
        }
    }

    suspend fun saveExtraPlaybackAndNetwork(cellular: Boolean, cacheMb: Int, seekStepSec: Int) {
        dataStore.edit {
            it[keyCellular] = cellular
            it[keyCacheMb] = cacheMb.toString()
            it[keySeekStep] = seekStepSec.toString()
        }
    }

    suspend fun setAutoNextEpisode(enabled: Boolean) { dataStore.edit { it[keyAutoNext] = enabled } }

    suspend fun resetAllSettingsToDefault() {
        dataStore.edit { prefs ->
            prefs.remove(keyThemeMode)
            prefs.remove(keyThemeFolders)
            prefs.remove(keyHomeTilePreview)
            prefs.remove(keyCellular)
            prefs.remove(keyCacheMb)
            prefs.remove(keySeekStep)
            prefs.remove(keyVideoDecoders)
            prefs.remove(keyAudioPass)
            prefs.remove(keyDefaultSpeed)
            prefs.remove(keyDefaultResize)
            prefs.remove(keyVideoUpscaling)
            prefs.remove(keyPlaybackLabs)
            prefs.remove(keySubtitleOffsets)
            prefs.remove(keyAutoNext)
            prefs.remove(keyAutoResume)
            prefs.remove(keyAutoRotate)
        }
    }

    suspend fun saveNetworkAdvancedPrefs(timeoutSec: Int, bufferProfile: BufferProfile) {
        dataStore.edit { prefs ->
            prefs[keyNetTimeout] = timeoutSec.toString()
            prefs[keyBufferProfile] = bufferProfile.name
        }
    }

    suspend fun savePlayerPrefs(
        defaultSpeed: Float? = null,
        defaultResize: VideoResizeOption? = null,
        autoResume: Boolean? = null,
        autoRotate: Boolean? = null,
        autoMatchWatchmong: Boolean? = null
    ) {
        dataStore.edit { prefs ->
            defaultSpeed?.let { prefs[keyDefaultSpeed] = it }
            defaultResize?.let { prefs[keyDefaultResize] = it.name }
            autoResume?.let { prefs[keyAutoResume] = it }
            autoRotate?.let { prefs[keyAutoRotate] = it }
            autoMatchWatchmong?.let { prefs[keyAutoMatch] = it }
        }
    }

    private fun readMoments(raw: String?): List<PlaybackMoment> =
        raw?.let { json.decodeFromString(momentSerializer, it) }.orEmpty()

    suspend fun saveMoment(moment: PlaybackMoment): Boolean {
        require(moment.range.valid() && moment.range.endMs <= moment.media.durationMs)
        var saved = false
        dataStore.edit { prefs ->
            if (decodePlaybackLabs(prefs[keyPlaybackLabs]).moments) {
                val items = readMoments(prefs[keyMoments])
                val updated = listOf(moment) + items.filterNot { it.media.id == moment.media.id && it.range == moment.range }
                prefs[keyMoments] = json.encodeToString(momentSerializer, updated)
                saved = true
            }
        }
        return saved
    }

    suspend fun deleteMoment(id: String) {
        dataStore.edit { prefs ->
            if (decodePlaybackLabs(prefs[keyPlaybackLabs]).moments) {
                val items = readMoments(prefs[keyMoments]).filterNot { it.id == id }
                prefs[keyMoments] = json.encodeToString(momentSerializer, items)
            }
        }
    }

    private fun decodePlaybackLabs(raw: String?): PlaybackLabSettings =
        raw?.let { runCatching { json.decodeFromString(PlaybackLabSettings.serializer(), it) }.getOrNull() }
            ?: PlaybackLabSettings()

    suspend fun updatePlaybackLabs(change: (PlaybackLabSettings) -> PlaybackLabSettings) {
        dataStore.edit { prefs ->
            val updated = change(decodePlaybackLabs(prefs[keyPlaybackLabs]))
            prefs[keyPlaybackLabs] = json.encodeToString(PlaybackLabSettings.serializer(), updated)
        }
    }

    suspend fun saveVideoUpscaling(enabled: Boolean) {
        dataStore.edit { it[keyVideoUpscaling] = enabled }
    }

    suspend fun saveSubtitleOffset(mediaId: String, offsetMs: Long) {
        dataStore.edit { prefs ->
            val offsets = decodeSubtitleOffsets(prefs[keySubtitleOffsets]).toMutableMap()
            offsets[mediaId] = offsetMs
            prefs[keySubtitleOffsets] = json.encodeToString(MapSerializer(String.serializer(), Long.serializer()), offsets)
        }
    }

    private fun decodeSubtitleOffsets(raw: String?): Map<String, Long> = raw?.let {
        runCatching { json.decodeFromString(MapSerializer(String.serializer(), Long.serializer()), it) }.getOrNull()
    }.orEmpty()

    suspend fun saveWatchmongAuth(email: String?, token: String?) {
        dataStore.edit { prefs ->
            if (token.isNullOrBlank()) {
                prefs.remove(keyWmEmail)
                prefs.remove(keyWmToken)
            } else {
                prefs[keyWmToken] = token
                if (!email.isNullOrBlank()) prefs[keyWmEmail] = email
            }
        }
    }

    suspend fun saveWatchmongLastSync(epochMs: Long) {
        dataStore.edit { it[keyWmSyncMs] = epochMs.toString() }
    }

    suspend fun saveOpenSubtitlesAuth(username: String?, jwt: String?) {
        dataStore.edit { prefs ->
            if (jwt.isNullOrBlank()) {
                prefs.remove(keyOsJwt)
                prefs.remove(keyOsUser)
            } else {
                prefs[keyOsJwt] = jwt
                if (!username.isNullOrBlank()) prefs[keyOsUser] = username
            }
        }
    }
}
