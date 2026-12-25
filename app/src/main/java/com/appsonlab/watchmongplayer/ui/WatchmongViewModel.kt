package com.appsonlab.watchmongplayer.ui

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import android.app.Application
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.domain.model.SmbVersionPreference
import com.appsonlab.watchmongplayer.domain.model.BufferProfile
import com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.VideoDecoderSettings
import com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.domain.model.seriesFiles
import com.appsonlab.watchmongplayer.domain.model.PlaybackMoment
import com.appsonlab.watchmongplayer.domain.model.MomentRange
import com.appsonlab.watchmongplayer.domain.model.PlaybackLabSettings
import com.appsonlab.watchmongplayer.domain.model.AudioPassthroughSettings
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderOption
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderSelection
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.inThemeFolder
import com.appsonlab.watchmongplayer.domain.model.themeFolderOptions
import com.appsonlab.watchmongplayer.data.account.WmPointRankEntry
import com.appsonlab.watchmongplayer.data.account.WatchmongMyInfoResponse
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.appsonlab.watchmongplayer.data.account.WatchmongAccountRepository
import com.appsonlab.watchmongplayer.data.media.LocalVideoScanner
import com.appsonlab.watchmongplayer.data.metadata.WatchmongDailyFeed
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedBundle
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.data.metadata.WatchmongMetadataScraper
import com.appsonlab.watchmongplayer.data.metadata.WatchmongConnectionException
import com.appsonlab.watchmongplayer.data.metadata.WatchmongConnectionProblem
import com.appsonlab.watchmongplayer.data.metadata.WatchmongTitleQuery
import com.appsonlab.watchmongplayer.data.network.DiscoveredDevice
import com.appsonlab.watchmongplayer.data.network.LanDiscoveryManager
import com.appsonlab.watchmongplayer.data.network.UnifiedNetworkBrowser
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.data.subtitle.LocalSubtitleScanner
import com.appsonlab.watchmongplayer.data.subtitle.SubtitleProcessor
import com.appsonlab.watchmongplayer.data.subtitle.opensubtitles.OpenSubtitlesRepository
import com.appsonlab.watchmongplayer.domain.model.LibraryViewMode
import com.appsonlab.watchmongplayer.domain.model.LocalVideoFolder
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.PlaybackRecord
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.model.SubtitleColor
import com.appsonlab.watchmongplayer.domain.model.SubtitleBackground
import com.appsonlab.watchmongplayer.domain.model.SubtitleSize
import com.appsonlab.watchmongplayer.domain.model.SubtitleStyleState
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import com.appsonlab.watchmongplayer.domain.model.StoredSubtitle
import com.appsonlab.watchmongplayer.domain.model.VideoResizeOption
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID

data class WatchmongUiState(
    val rawLocalVideos: List<MediaItem> = emptyList(),
    val localFolders: List<LocalVideoFolder> = emptyList(),
    val disabledLocalFolders: Set<String> = emptySet(),
    val hiddenLibraryIds: Set<String> = emptySet(),
    val networkVideos: List<MediaItem> = emptyList(),
    val networkSources: List<SavedNetworkSource> = emptyList(),
    val networkSourceStatus: Map<String, String> = emptyMap(),
    val networkPosterError: String? = null,
    val moments: List<PlaybackMoment> = emptyList(),
    val playbackRecords: List<PlaybackRecord> = emptyList(),
    val watchLaterIds: Set<String> = emptySet(),
    val favoriteItems: List<MediaItem> = emptyList(),
    val directVideos: List<MediaItem> = emptyList(),
    val metadataCache: Map<String, WatchmongMetadata> = emptyMap(),
    val isLoadingLibraryGenres: Boolean = false,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val isDiscoveringLan: Boolean = false,
    val localSubnetLabel: String = "",
    val isScanningLocal: Boolean = false,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val nasViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val searchQuery: String = "",
    val selectedMediaId: String? = null,
    val activeMoment: PlaybackMoment? = null,
    val preferencesLoaded: Boolean = false,
    val tutorialPending: Boolean = false,
    val subtitleStyle: SubtitleStyleState = SubtitleStyleState(),
    val localSubtitles: List<SubtitleTrack> = emptyList(),
    val openSubtitlesResults: List<SubtitleTrack> = emptyList(),
    val appliedSubtitle: SubtitleTrack? = null,
    val activeSrtFilePath: String? = null,
    val subtitleQuery: String = "",
    val subtitleLanguage: String = "ko",
    val enableLocalSubtitles: Boolean = true,
    val enableNetworkSubtitles: Boolean = true,
    val enableOpenSubtitles: Boolean = true,
    val isSearchingSubtitles: Boolean = false,
    val isDownloadingSubtitleId: Int? = null,
    val subtitleStatusMessage: String? = null,
    val remainingDownloadQuota: Int? = null,
    val openSubtitlesUsername: String? = null,
    val watchmongEmail: String? = null,
    val watchmongToken: String? = null,
    val lastWatchmongSyncMs: Long = 0L,
    val isSyncingWatchmong: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val resizeOption: VideoResizeOption = VideoResizeOption.FIT,
    val videoUpscalingEnabled: Boolean = false,
    val playbackLabs: PlaybackLabSettings = PlaybackLabSettings(),
    val autoNextEpisode: Boolean = false,
    val startEpisodeAtZero: Boolean = false,
    val autoResumeEnabled: Boolean = true,
    val autoRotateLandscape: Boolean = false,
    val autoMatchWatchmong: Boolean = false,
    val networkAutoPosters: Boolean = false,
    val posterSources: Set<String> = emptySet(),
    val artworkEpoch: Long = 0,
    val bannerMessage: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val themeFolders: Map<AppThemeMode, ThemeFolderSelection> = emptyMap(),
    val themeSourceFilter: ThemeSourceFilter = ThemeSourceFilter.ALL,
    val librarySourceFilter: ThemeSourceFilter = ThemeSourceFilter.ALL,
    val homeTilePreviewEnabled: Boolean = true,
    val enabledWatchmongMenus: Set<String> = WatchmongMenuType.DEFAULT_ENABLED_KEYS,
    val watchmongFeed: WatchmongFeedBundle = WatchmongFeedRepository.emptyFeeds(),
    val randomTrendingTile: WatchmongFeedCard? = null,
    val isLoadingWatchmongFeed: Boolean = false,
    val watchmongFeedError: String? = null,
    val watchmongNextPages: Map<WatchmongMenuType, Int> = emptyMap(),
    val watchmongLoadingMore: Set<WatchmongMenuType> = emptySet(),
    val watchmongPageErrors: Set<WatchmongMenuType> = emptySet(),
    val watchmongMyInfo: WatchmongMyInfoResponse? = null,
    val isLoadingMyInfo: Boolean = false,
    val watchmongMyInfoError: String? = null,
    val pointRanking: List<WmPointRankEntry> = emptyList(),
    val allowCellularNetwork: Boolean = false,
    val cacheSizeMb: Int = 128,
    val seekStepSec: Int = 10,
    val videoDecoders: VideoDecoderSettings = VideoDecoderSettings(),
    val audioPassthrough: AudioPassthroughSettings = AudioPassthroughSettings(),
    val browserCurrentPath: String = "",
    val browserEntries: List<RemoteBrowserEntry> = emptyList(),
    val isBrowsingNetwork: Boolean = false,
    val browserError: String? = null,
    val networkTimeoutSec: Int = 15,
    val bufferProfile: BufferProfile = BufferProfile.NORMAL
) {
    val enabledLocalVideos: List<MediaItem>
        get() = rawLocalVideos.filter { (it.folderBucketId == null || it.folderBucketId !in disabledLocalFolders) && it.id !in hiddenLibraryIds }

    private val visibleNetworkVideos: List<MediaItem>
        get() = networkVideos.filterNot { it.id in hiddenLibraryIds }

    private val visibleDirectVideos: List<MediaItem>
        get() = directVideos.filterNot { it.id in hiddenLibraryIds }

    private val libraryCandidates: List<MediaItem> get() = enabledLocalVideos + visibleNetworkVideos + visibleDirectVideos

    val allLibrary: List<MediaItem> get() = libraryFrom(libraryCandidates)

    internal fun mayLookupPoster(media: MediaItem): Boolean {
        if (media.mediaType == "오디오" || FilenameParser.isAudioFilename(media.originalFilename)) return false
        return if (media.sourceType == MediaSourceType.NETWORK) {
            networkAutoPosters && media.networkSourceId != null && (media.networkSourceId in posterSources || networkSources.any { it.id == media.networkSourceId })
        } else autoMatchWatchmong
    }

    internal fun missingIndexedArtwork(): List<MediaItem> =
        allLibrary.filter { it.metadata?.posterUrl.isNullOrBlank() && it.mediaType != "오디오" && !FilenameParser.isAudioFilename(it.originalFilename) }

    val configuredThemeFolder: ThemeFolderSelection? get() = themeFolders[themeMode]

    val effectiveThemeSourceFilter: ThemeSourceFilter
        get() = if (themeMode.template != null) themeSourceFilter else ThemeSourceFilter.ALL

    val effectiveLibrarySourceFilter: ThemeSourceFilter
        get() = if (themeMode.template != null || librarySourceFilter == ThemeSourceFilter.NETWORK) {
            librarySourceFilter
        } else ThemeSourceFilter.ALL

    val activeThemeFolder: ThemeFolderSelection?
        get() = folderFor(effectiveThemeSourceFilter)
    val activeLibraryFolder: ThemeFolderSelection?
        get() = folderFor(effectiveLibrarySourceFilter)

    val themeLibrary: List<MediaItem>
        get() = libraryFor(effectiveThemeSourceFilter)
    val browsableLibrary: List<MediaItem>
        get() = libraryFor(effectiveLibrarySourceFilter)

    private fun folderFor(filter: ThemeSourceFilter): ThemeFolderSelection? =
        configuredThemeFolder.takeUnless { filter == ThemeSourceFilter.NETWORK }

    private fun libraryFor(filter: ThemeSourceFilter): List<MediaItem> {
        val folder = folderFor(filter)
        val candidates = when (filter) {
            ThemeSourceFilter.LOCAL -> enabledLocalVideos
            ThemeSourceFilter.NETWORK -> (visibleNetworkVideos + visibleDirectVideos).filter { it.sourceType == MediaSourceType.NETWORK }
            ThemeSourceFilter.FAVORITES -> return favorites.inThemeFolder(folder)
            ThemeSourceFilter.ALL -> libraryCandidates
        }
        return libraryFrom(candidates.inThemeFolder(folder))
    }

    val themeFolderChoices: List<ThemeFolderOption> get() = libraryCandidates.themeFolderOptions()

    private fun libraryFrom(candidates: List<MediaItem>): List<MediaItem> {
        val recMap = playbackRecords.associateBy { it.mediaId }
        return candidates.distinctBy {
            when {
                it.networkSourceId != null -> "${it.networkSourceId}/${it.networkRemotePath ?: it.uri}"
                it.id.startsWith("direct_") -> it.id
                else -> "${it.sourceType.name}_${it.originalFilename.lowercase()}_${it.sizeBytes}"
            }
        }.map { item ->
            val rec = recMap[item.id] ?: item.legacyBrowsedVideoId()?.let(recMap::get)
            item.copy(
                positionMs = rec?.positionMs ?: item.positionMs,
                durationMs = if (item.durationMs > 0L) item.durationMs else (rec?.durationMs ?: 0L),
                lastWatchedAtMs = rec?.lastWatchedAtMs,
                isInWatchLater = item.id in watchLaterIds,
                metadata = resolvedMetadata(item)
            )
        }
    }

    private fun resolvedMetadata(item: MediaItem): WatchmongMetadata? =
        metadataCache[manualWatchmongKey(item.id)]
            ?: item.watchmongQuery().cached(metadataCache, item.title)
            ?: item.metadata

    fun findMedia(mediaId: String): MediaItem? {
        val item = libraryCandidates.firstOrNull { it.id == mediaId }
        return if (item != null) libraryFrom(listOf(item)).single() else favorites.firstOrNull { it.id == mediaId }
    }

    val selectedMedia: MediaItem? get() = activeMoment?.media ?: selectedMediaId?.let(::findMedia)

    val favorites: List<MediaItem>
        get() {
            val byId = allLibrary.associateBy { it.id }
            return favoriteItems.map { item -> byId[item.id] ?: item.copy(
                metadata = resolvedMetadata(item)
            ) }
        }

    val continueWatching: List<MediaItem> get() = allLibrary.ongoingVideos()

    val themeContinueWatching: List<MediaItem> get() = themeLibrary.ongoingVideos()

    private fun List<MediaItem>.ongoingVideos(): List<MediaItem> =
        filter { it.positionMs > 5_000L && !it.isCompleted }.sortedByDescending { it.lastWatchedAtMs ?: 0L }

    val watchLater: List<MediaItem>
        get() = allLibrary.filter { it.isInWatchLater }

    fun remotePosterUrl(entry: RemoteBrowserEntry): String? {
        if (entry.isDirectory) return null
        val originalTitle = entry.name.substringBeforeLast('.', entry.name)
        return WatchmongTitleQuery.fromFilename(entry.name).cached(metadataCache, originalTitle)?.posterUrl
    }
}

private fun MediaItem.legacyBrowsedVideoId(): String? =
    if (networkSourceId != null && networkRemotePath != null) "browse_${networkSourceId}_${networkRemotePath.hashCode()}" else null

private fun MediaItem.watchmongQuery() = WatchmongTitleQuery.fromFilename(originalFilename, title, year)

class WatchmongViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    @Suppress("DEPRECATION")
    private val newInstallation = appContext.packageManager.getPackageInfo(appContext.packageName, 0).let {
        it.firstInstallTime == it.lastUpdateTime
    }
    private val store = WatchmongStore(appContext)
    private val localVideoScanner = LocalVideoScanner(appContext)
    private val networkBrowser = UnifiedNetworkBrowser()
    private val lanDiscoveryManager = LanDiscoveryManager(appContext)
    private val localSubtitleScanner = LocalSubtitleScanner(appContext)
    private val openSubtitlesRepo = OpenSubtitlesRepository(appContext)
    private val watchmongScraper = WatchmongMetadataScraper()
    private val watchmongAccountRepo = WatchmongAccountRepository()

    private val _uiState = MutableStateFlow(WatchmongUiState())
    val uiState: StateFlow<WatchmongUiState> = _uiState.asStateFlow()

    private var lanDiscoveryJob: Job? = null
    private var browserJob: Job? = null
    private val networkScanJobs = mutableMapOf<String, Job>()
    private var feedJob: Job? = null
    private var appliedWatchmongRefreshMs = 0L
    private val nextPageJobs = mutableMapOf<WatchmongMenuType, Job>()
    private val metadataJobs = mutableMapOf<Pair<String, Boolean>, Job>()
    private var genreJob: Job? = null
    private val posterLookups = Semaphore(3)
    private val posterBatches = Mutex()
    private var folderPosterJob: Job? = null
    private var baseAppliedSrtFile: File? = null
    private var subtitleOffsetsMs: Map<String, Long> = emptyMap()
    private var subtitleSyncJob: Job? = null
    private var subtitleApplyJob: Job? = null
    private var subtitleSearchJob: Job? = null
    private var subtitleScanJob: Job? = null
    private val appliedSubtitleDir = File(appContext.filesDir, "applied_subtitles")

    init {
        viewModelScope.launch {
            artworkConnectivity(appContext).collect { online ->
                if (online) _uiState.update { it.copy(artworkEpoch = it.artworkEpoch + 1) }
            }
        }
        viewModelScope.launch {
            _uiState.map { state -> IndexedArtworkInputs(
                state.rawLocalVideos, state.disabledLocalFolders, state.networkVideos, state.directVideos,
                state.autoMatchWatchmong, state.networkAutoPosters, state.posterSources, state.watchmongFeed.loadedAtMs, state.artworkEpoch
            ) }.distinctUntilChanged().collectLatest {
                val state = _uiState.value
                val items = state.missingIndexedArtwork()
                val (online, offline) = items.partition(state::mayLookupPoster)
                val issue = loadLibraryPosters(online)
                _uiState.update { it.copy(networkPosterError = issue) }
                if (offline.isNotEmpty()) {
                    val catalog = state.watchmongFeed.catalog
                    if (catalog.isNotEmpty()) withContext(Dispatchers.Default) {
                        for (item in offline) {
                            if (state.metadataCache.containsKey(manualWatchmongKey(item.id))) continue
                            val query = item.watchmongQuery()
                            val match = watchmongScraper.bestMatch(query, catalog) ?: continue
                            if (!match.posterUrl.isNullOrBlank()) store.putMetadata(match.copy(queryKey = query.key))
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            WatchmongDailyFeed.cached(appContext).collect(::applyWatchmongSnapshot)
        }
        viewModelScope.launch {
            store.networkLibraryFlow.collect { scanned ->
                _uiState.update { state ->
                    val browsed = state.networkVideos.filter { it.id.startsWith("browse_") }
                    state.copy(networkVideos = browsed + scanned)
                }
            }
        }
        viewModelScope.launch {
            store.stateFlow.collect { p ->
                subtitleOffsetsMs = p.subtitleOffsetsMs
                openSubtitlesRepo.setJwtToken(p.openSubtitlesJwt)
                val validWatchmongToken = p.watchmongToken?.takeIf { !BuildConfig.PLAY_RELEASE && WatchmongAccountRepository.isServerToken(it) }
                _uiState.update { s ->
                    s.copy(
                        playbackRecords = p.playbackRecords,
                        watchLaterIds = p.watchLaterIds,
                        favoriteItems = p.favoriteItems,
                        networkSources = p.networkSources,
                        disabledLocalFolders = p.disabledLocalFolders,
                        hiddenLibraryIds = p.hiddenLibraryIds,
                        metadataCache = p.metadataCache.filterValues { WatchmongFeedRepository.isWorkLink(it.watchmongUrl) },
                        openSubtitlesUsername = p.openSubtitlesUser,
                        watchmongEmail = p.watchmongEmail?.takeIf { validWatchmongToken != null },
                        watchmongToken = validWatchmongToken,
                        lastWatchmongSyncMs = p.lastWatchmongSyncMs,
                        tutorialPending = newInstallation && !p.tutorialCompleted,
                        subtitleLanguage = p.defaultSubtitleLang,
                        enableLocalSubtitles = p.enableLocalSubtitles,
                        enableNetworkSubtitles = p.enableNetworkSubtitles,
                        enableOpenSubtitles = p.enableOpenSubtitles,
                        playbackSpeed = p.defaultPlaybackSpeed,
                        resizeOption = p.defaultResizeOption,
                        videoUpscalingEnabled = p.videoUpscalingEnabled,
                        playbackLabs = p.playbackLabs,
                        preferencesLoaded = true,
                        moments = p.moments,
                        activeMoment = s.activeMoment.takeIf { p.playbackLabs.moments },
                        autoNextEpisode = p.autoNextEpisode,
                        autoResumeEnabled = p.autoResumeEnabled,
                        autoRotateLandscape = p.autoRotateLandscape,
                        autoMatchWatchmong = p.autoMatchWatchmong,
                        networkAutoPosters = p.networkAutoPosters,
                        posterSources = p.posterSources,
                        networkTimeoutSec = p.networkTimeoutSec,
                        bufferProfile = p.bufferProfile,
                        themeMode = p.themeMode,
                        themeFolders = p.themeFolders,
                        homeTilePreviewEnabled = p.homeTilePreviewEnabled,
                        enabledWatchmongMenus = p.enabledWatchmongMenus,
                        allowCellularNetwork = p.allowCellularNetwork,
                        cacheSizeMb = p.cacheSizeMb,
                        seekStepSec = p.seekStepSec,
                        videoDecoders = p.videoDecoders,
                        audioPassthrough = p.audioPassthrough,
                        subtitleStyle = s.subtitleStyle.copy(
                            color = p.subtitleColor,
                            enabled = p.subtitleEnabled,
                            size = p.subtitleSize,
                            background = p.subtitleBackground
                        )
                    )
                }
            }
        }
    }

    fun findNetworkSource(sourceId: String): SavedNetworkSource? =
        _uiState.value.networkSources.firstOrNull { it.id == sourceId }

    suspend fun loadThumbnail(uri: String): Bitmap? = localVideoScanner.loadThumbnail(uri)

    fun clearBanner() = _uiState.update { it.copy(bannerMessage = null) }
    fun updateSearchQuery(q: String) = _uiState.update { it.copy(searchQuery = q) }
    fun setLibraryViewMode(mode: LibraryViewMode) = _uiState.update { it.copy(libraryViewMode = mode) }
    fun setNasViewMode(mode: LibraryViewMode) = _uiState.update { it.copy(nasViewMode = mode) }

    fun addLocalVideoFolder(uri: Uri) {
        runCatching { localVideoScanner.grantFolderAccess(uri) }.fold(
            onSuccess = { scanDeviceVideos() },
            onFailure = { _uiState.update { it.copy(bannerMessage = "선택한 폴더에 대한 접근을 저장할 수 없습니다.") } }
        )
    }

    fun removeLocalVideoFolder(folderId: String) {
        runCatching { localVideoScanner.releaseFolderAccess(folderId) }.fold(
            onSuccess = { scanDeviceVideos() },
            onFailure = { _uiState.update { it.copy(bannerMessage = "폴더 연결을 해제하지 못했습니다.") } }
        )
    }

    private var localScan: kotlinx.coroutines.Job? = null

    fun scanDeviceVideos() {
        localScan?.cancel()
        localScan = viewModelScope.launch {
            _uiState.update { it.copy(isScanningLocal = true) }
            val result = try {
                localVideoScanner.scanDeviceVideosAndFolders()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (result != null) {
                _uiState.update { s ->
                    val picked = s.rawLocalVideos.filter { it.id.startsWith("picked_") }
                    s.copy(isScanningLocal = false, rawLocalVideos = result.videos + picked, localFolders = result.folders)
                }
            } else {
                _uiState.update { it.copy(isScanningLocal = false) }
            }
        }
    }

    fun toggleLocalFolder(bucketId: String) {
        viewModelScope.launch { store.toggleLocalFolderEnabled(bucketId) }
    }

    fun openPickedVideoUri(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            if (openPickedMedia(listOf(uri))) onReady()
        }
    }

    suspend fun openPickedMedia(uris: List<Uri>, fromExternalApp: Boolean = false): Boolean {
        val items = uris.mapNotNull { uri ->
            try {
                localVideoScanner.createMediaItemFromPickedUri(uri, fromExternalApp)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        val first = items.firstOrNull()
        val message = when {
            first == null -> "파일을 읽을 수 없습니다. 원래 앱에서 파일을 다시 공유해 주세요."
            items.size < uris.size -> "일부 파일을 읽을 수 없습니다."
            else -> null
        }
        val ids = items.map { it.id }.toSet()
        _uiState.update { s ->
            s.copy(rawLocalVideos = items + s.rawLocalVideos.filterNot { it.id in ids }, bannerMessage = message)
        }
        if (first == null) return false
        selectMedia(first.id)
        return true
    }

    fun addAndScanNetworkSource(
        name: String,
        protocol: NetworkProtocol,
        host: String,
        port: Int,
        shareOrPath: String,
        username: String,
        password: String,
        smbVersion: SmbVersionPreference = SmbVersionPreference.AUTO,
        ftpPassiveMode: Boolean = true,
        ftpEncoding: String = "UTF-8",
        sftpHostKeyFingerprint: String = ""
    ) = saveNewNetworkSource(name, protocol, host, port, shareOrPath, username, password,
        smbVersion, ftpPassiveMode, ftpEncoding, sftpHostKeyFingerprint, null)

    fun connectDiscoveredSource(
        name: String,
        protocol: NetworkProtocol,
        host: String,
        port: Int,
        shareOrPath: String,
        username: String,
        password: String,
        smbVersion: SmbVersionPreference,
        ftpPassiveMode: Boolean,
        ftpEncoding: String,
        sftpHostKeyFingerprint: String,
        onSaved: () -> Unit
    ) = saveNewNetworkSource(name, protocol, host, port, shareOrPath, username, password,
        smbVersion, ftpPassiveMode, ftpEncoding, sftpHostKeyFingerprint, onSaved)

    private fun saveNewNetworkSource(
        name: String, protocol: NetworkProtocol, host: String, port: Int, shareOrPath: String,
        username: String, password: String, smbVersion: SmbVersionPreference, ftpPassiveMode: Boolean,
        ftpEncoding: String, sftpHostKeyFingerprint: String, onSaved: (() -> Unit)?
    ) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            _uiState.update { it.copy(bannerMessage = "서버 주소를 입력해 주세요.") }
            return
        }
        val source = SavedNetworkSource(
            id = "net_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "${protocol.name} · $cleanHost" },
            protocol = protocol,
            host = cleanHost,
            port = port,
            shareOrPath = shareOrPath.trim(),
            username = username.trim(),
            password = password,
            smbVersion = smbVersion,
            ftpPassiveMode = ftpPassiveMode,
            ftpEncoding = ftpEncoding,
            sftpHostKeyFingerprint = sftpHostKeyFingerprint
        )
        viewModelScope.launch {
            try {
                val saved = store.addNetworkSource(source)
                _uiState.update { it.copy(bannerMessage = "${saved.name} 연결을 저장했습니다.") }
                scanNetworkSource(saved)
                onSaved?.invoke()
            } catch (error: java.io.IOException) {
                _uiState.update { it.copy(bannerMessage = "네트워크 연결을 저장하지 못했습니다: ${error.message ?: "저장 오류"}") }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            try {
                store.saveThemeMode(mode)
                _uiState.update { it.copy(themeMode = mode) }
            } catch (error: java.io.IOException) {
                _uiState.update { it.copy(bannerMessage = "테마를 저장하지 못했습니다.") }
            }
        }
    }

    fun setThemeSourceFilter(filter: ThemeSourceFilter) = _uiState.update { it.copy(themeSourceFilter = filter) }

    fun setLibrarySourceFilter(filter: ThemeSourceFilter) = _uiState.update { it.copy(librarySourceFilter = filter) }

    fun setThemeFolder(theme: AppThemeMode, folder: ThemeFolderSelection?, fromLibrary: Boolean) {
        viewModelScope.launch {
            try {
                store.saveThemeFolder(theme, folder)
                if (fromLibrary) setLibrarySourceFilter(ThemeSourceFilter.ALL)
                else setThemeSourceFilter(ThemeSourceFilter.ALL)
            } catch (error: java.io.IOException) {
                _uiState.update { it.copy(bannerMessage = "테마 폴더를 저장하지 못했습니다.") }
            }
        }
    }

    fun toggleWatchmongMenu(key: String) {
        viewModelScope.launch { store.toggleWatchmongMenu(key, BuildConfig.PLAY_RELEASE) }
    }

    fun setNetworkAutoPosters(enabled: Boolean) {
        if (!enabled) {
            folderPosterJob?.cancel()
            _uiState.update { it.copy(networkAutoPosters = false) }
        }
        viewModelScope.launch { store.setNetworkAutoPosters(enabled) }
    }

    fun setHomeTilePreview(enabled: Boolean) {
        _uiState.update { it.copy(homeTilePreviewEnabled = enabled) }
        viewModelScope.launch { store.saveHomeTilePreview(enabled) }
    }

    fun refreshAllLibraries() {
        scanDeviceVideos()
        val sources = _uiState.value.networkSources
        sources.forEach { scanNetworkSource(it, includesPosterLookup = false) }
        _uiState.update { it.copy(artworkEpoch = it.artworkEpoch + 1, bannerMessage = "로컬 및 네트워크 라이브러리를 새로고침합니다.") }
    }

    fun refreshWatchmongFeed() = requestWatchmongRefresh(force = true)

    fun refreshWatchmongFeedIfNeeded() = requestWatchmongRefresh(force = false)

    private fun requestWatchmongRefresh(force: Boolean) {
        if (feedJob?.isActive == true) return
        feedJob = viewModelScope.launch {
            WatchmongDailyFeed.refresh(
                appContext,
                force = force,
                onFetching = {
                    _uiState.update { it.copy(isLoadingWatchmongFeed = true, watchmongFeedError = null) }
                },
                onPartial = { bundle ->
                    if (_uiState.value.watchmongFeed.isEmpty) publishWatchmongFeed(bundle, loading = true)
                }
            ).also { kotlin.coroutines.coroutineContext.ensureActive() }.fold(
                onSuccess = { bundle ->
                    applyWatchmongSnapshot(bundle)
                    _uiState.update { it.copy(isLoadingWatchmongFeed = false, watchmongFeedError = null) }
                },
                onFailure = { error ->
                    _uiState.update { state ->
                        state.copy(
                            isLoadingWatchmongFeed = false,
                            watchmongFeedError = error.message ?: "왓치몽 서버 연결 실패"
                        )
                    }
                }
            )
        }
    }

    private fun applyWatchmongSnapshot(bundle: WatchmongFeedBundle) {
        if (bundle.isEmpty || bundle.loadedAtMs == appliedWatchmongRefreshMs) return
        appliedWatchmongRefreshMs = bundle.loadedAtMs
        nextPageJobs.values.forEach { it.cancel() }
        nextPageJobs.clear()
        _uiState.update { state ->
            state.copy(
                watchmongFeed = bundle,
                randomTrendingTile = bundle.pickRandomTrending(state.randomTrendingTile?.id),
                watchmongNextPages = emptyMap(),
                watchmongLoadingMore = emptySet(),
                watchmongPageErrors = emptySet(),
                watchmongFeedError = null
            )
        }
        if (_uiState.value.networkAutoPosters) prefetchNetworkPosters(_uiState.value.browserEntries.videoFilenames())
    }

    fun loadMoreWatchmong(menu: WatchmongMenuType) {
        val state = _uiState.value
        val next = state.watchmongNextPages[menu] ?: 2
        if (state.isLoadingWatchmongFeed || next == 0 || state.watchmongFeed.itemsForMenu(menu).isEmpty() ||
            !WatchmongFeedRepository.supportsLoadMore(menu) || nextPageJobs[menu]?.isActive == true) return
        nextPageJobs[menu] = viewModelScope.launch {
            _uiState.update { it.copy(watchmongLoadingMore = it.watchmongLoadingMore + menu,
                watchmongPageErrors = it.watchmongPageErrors - menu) }
            val result = WatchmongFeedRepository.fetchCatalogPage(menu, next)
            kotlin.coroutines.coroutineContext.ensureActive()
            result.fold(
                onSuccess = { page ->
                    _uiState.update { current -> current.copy(
                        watchmongFeed = current.watchmongFeed.append(menu, page.cards),
                        watchmongNextPages = current.watchmongNextPages + (menu to (page.nextPage ?: 0)),
                        watchmongLoadingMore = current.watchmongLoadingMore - menu
                    ) }
                },
                onFailure = {
                    _uiState.update { it.copy(watchmongLoadingMore = it.watchmongLoadingMore - menu,
                        watchmongPageErrors = it.watchmongPageErrors + menu) }
                }
            )
        }
    }

    private fun publishWatchmongFeed(bundle: WatchmongFeedBundle, loading: Boolean) {
        _uiState.update { state ->
            val merged = bundle.fillMissing(state.watchmongFeed)
            state.copy(
                watchmongFeed = merged,
                randomTrendingTile = state.randomTrendingTile?.takeIf { loading }
                    ?: merged.pickRandomTrending(state.randomTrendingTile?.id),
                isLoadingWatchmongFeed = loading,
                watchmongFeedError = null
            )
        }
    }

    fun shuffleTrendingTile() {
        _uiState.update { s ->
            s.copy(randomTrendingTile = s.watchmongFeed.pickRandomTrending(s.randomTrendingTile?.id))
        }
    }

    fun updateNetworkSource(
        existingId: String,
        name: String,
        protocol: NetworkProtocol,
        host: String,
        port: Int,
        shareOrPath: String,
        username: String,
        password: String,
        smbVersion: SmbVersionPreference = SmbVersionPreference.AUTO,
        ftpPassiveMode: Boolean = true,
        ftpEncoding: String = "UTF-8",
        sftpHostKeyFingerprint: String = ""
    ) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            _uiState.update { it.copy(bannerMessage = "서버 주소를 입력해 주세요.") }
            return
        }
        val updated = SavedNetworkSource(
            id = existingId,
            name = name.trim().ifBlank { "${protocol.name} · $cleanHost" },
            protocol = protocol,
            host = cleanHost,
            port = port,
            shareOrPath = shareOrPath.trim(),
            username = username.trim(),
            password = password,
            smbVersion = smbVersion,
            ftpPassiveMode = ftpPassiveMode,
            ftpEncoding = ftpEncoding,
            sftpHostKeyFingerprint = sftpHostKeyFingerprint
        )
        viewModelScope.launch {
            store.saveNetworkSource(updated)
            _uiState.update {
                it.copy(
                    browserError = null,
                    bannerMessage = "${updated.name} 설정을 저장했습니다."
                )
            }
            scanNetworkSource(updated)
        }
    }

    fun updateVideoDecoders(decoders: VideoDecoderSettings) {
        _uiState.update { it.copy(videoDecoders = decoders) }
        viewModelScope.launch { store.saveVideoDecoders(decoders) }
    }

    fun updateAudioPassthrough(audio: AudioPassthroughSettings) {
        _uiState.update { it.copy(audioPassthrough = audio) }
        viewModelScope.launch { store.saveAudioPassthrough(audio) }
    }

    fun updateExtraSettings(cellular: Boolean, cacheMb: Int, seekStepSec: Int) {
        _uiState.update { it.copy(allowCellularNetwork = cellular, cacheSizeMb = cacheMb, seekStepSec = seekStepSec) }
        viewModelScope.launch { store.saveExtraPlaybackAndNetwork(cellular, cacheMb, seekStepSec) }
    }

    fun resetSettingsToDefault() {
        viewModelScope.launch {
            store.resetAllSettingsToDefault()
            _uiState.update { it.copy(bannerMessage = "설정을 기본값으로 초기화했습니다.") }
        }
    }

    fun setNetworkAdvancedSettings(timeoutSec: Int, bufferProfile: BufferProfile) {
        _uiState.update { it.copy(networkTimeoutSec = timeoutSec, bufferProfile = bufferProfile) }
        viewModelScope.launch { store.saveNetworkAdvancedPrefs(timeoutSec, bufferProfile) }
    }

    fun loadRemoteDirectory(sourceId: String, path: String) {
        val source = findNetworkSource(sourceId)
        if (source == null) {
            _uiState.update { it.copy(isBrowsingNetwork = false, browserError = "저장된 네트워크 서버를 찾을 수 없습니다.") }
            return
        }
        browserJob?.cancel()
        folderPosterJob?.cancel()
        browserJob = viewModelScope.launch {
            _uiState.update { it.copy(isBrowsingNetwork = true, browserCurrentPath = path, browserError = null, browserEntries = emptyList()) }
            try {
                val result = networkBrowser.browseDirectory(source, path, _uiState.value.networkTimeoutSec)
                kotlin.coroutines.coroutineContext.ensureActive()
                result.fold(
                    onSuccess = { list ->
                        _uiState.update { it.copy(isBrowsingNetwork = false, browserEntries = list, browserError = null) }
                        if (_uiState.value.networkAutoPosters) {
                            folderPosterJob = prefetchNetworkPosters(list.videoFilenames())
                        }
                    },
                    onFailure = { err -> _uiState.update { it.copy(isBrowsingNetwork = false, browserError = err.message ?: err.javaClass.simpleName) } }
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update { it.copy(isBrowsingNetwork = false, browserError = "폴더 탐색 중 오류: ${t.message ?: t.javaClass.simpleName}") }
            }
        }
    }

    fun registerBrowsedSubfolder(sourceId: String, subfolderPath: String) {
        val base = findNetworkSource(sourceId) ?: return
        val folderName = subfolderPath.trim('/').substringAfterLast('/').ifBlank { base.name }
        addAndScanNetworkSource(
            name = "${base.name} · $folderName",
            protocol = base.protocol,
            host = base.host,
            port = base.port,
            shareOrPath = subfolderPath,
            username = base.username,
            password = base.password,
            smbVersion = base.smbVersion,
            ftpPassiveMode = base.ftpPassiveMode,
            ftpEncoding = base.ftpEncoding,
            sftpHostKeyFingerprint = base.sftpHostKeyFingerprint
        )
    }

    fun playRemoteEntry(sourceId: String, entry: RemoteBrowserEntry, onReady: () -> Unit) {
        val source = findNetworkSource(sourceId) ?: return
        val uri = entry.streamUri ?: return
        val siblings = _uiState.value.browserEntries.filter { !it.isDirectory && it.streamUri != null }
        val indexed = _uiState.value.networkVideos.filter { it.networkSourceId == sourceId }.associateBy { it.networkRemotePath }
        val target = indexed[entry.fullPath] ?: browserMedia(source, entry, uri)
        val ref = target.seriesEpisode()
        val additions = if (ref == null) listOf(target) else (listOf(target) + siblings.map { sibling ->
            indexed[sibling.fullPath] ?: browserMedia(source, sibling, requireNotNull(sibling.streamUri))
        }.filter { it.seriesEpisode()?.let(ref::sameSeries) == true }).distinctBy { it.id }
        _uiState.update { state ->
            val ids = state.networkVideos.mapTo(hashSetOf()) { it.id }
            state.copy(networkVideos = additions.filterNot { it.id in ids } + state.networkVideos)
        }
        selectMedia(target.id)
        onReady()
    }

    private fun browserMedia(source: SavedNetworkSource, entry: RemoteBrowserEntry, uri: String): MediaItem {
        val sourceId = source.id
        val parsed = FilenameParser.parse(entry.name)
        return MediaItem(
            id = "browse_${sourceId}_${entry.fullPath.hashCode()}",
            title = entry.name.substringBeforeLast('.', entry.name),
            originalFilename = entry.name,
            year = parsed.year,
            mediaType = if (FilenameParser.isAudioFilename(entry.name)) "오디오" else if (parsed.season != null) "드라마" else "영화",
            season = parsed.season,
            episode = parsed.episode,
            uri = uri,
            networkSourceId = sourceId,
            networkRemotePath = entry.fullPath,
            sourceType = com.appsonlab.watchmongplayer.domain.model.MediaSourceType.NETWORK,
            sourceLabel = "${source.name} (${source.protocol.name})",
            sizeBytes = entry.sizeBytes
        )
    }

    fun scanNetworkSource(source: SavedNetworkSource) = scanNetworkSource(source, includesPosterLookup = true)

    private fun scanNetworkSource(source: SavedNetworkSource, includesPosterLookup: Boolean) {
        networkScanJobs[source.id]?.cancel()
        networkScanJobs[source.id] = viewModelScope.launch {
            _uiState.update { it.copy(networkSourceStatus = it.networkSourceStatus + (source.id to "스캔 중...")) }
            val result = networkBrowser.scanVideos(source)
            ensureActive()
            result.fold(
                onSuccess = { scan ->
                    val saved = runCatching { store.saveNetworkLibrary(source, scan, includesPosterLookup) }
                    ensureActive()
                    val videos = saved.getOrNull()
                    if (videos != null) {
                        val status = if (scan.partial) "일부 폴더 접근 제한" else "색인 완료"
                        _uiState.update { state ->
                            state.copy(
                                networkVideos = state.networkVideos.filter {
                                    it.networkSourceId != source.id || it.id.startsWith("browse_")
                                } + videos,
                                networkSourceStatus = state.networkSourceStatus + (source.id to "$status · 영상 ${videos.size}개"),
                                bannerMessage = "${source.name}에서 영상 ${videos.size}개를 불러왔습니다."
                            )
                        }
                    } else if (saved.isFailure) {
                        _uiState.update { state ->
                            state.copy(
                                networkSourceStatus = state.networkSourceStatus + (source.id to "저장 실패"),
                                bannerMessage = "${source.name}의 스캔 결과를 저장하지 못했습니다."
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            networkSourceStatus = state.networkSourceStatus + (source.id to "연결 실패"),
                            bannerMessage = "${source.name} 연결 실패: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun removeNetworkSource(sourceId: String) {
        networkScanJobs.remove(sourceId)?.cancel()
        viewModelScope.launch {
            store.removeNetworkSource(sourceId)
            _uiState.update { state ->
                state.copy(
                    networkVideos = state.networkVideos.filterNot { it.networkSourceId == sourceId },
                    networkSourceStatus = state.networkSourceStatus - sourceId
                )
            }
        }
    }

    fun startLanDiscovery() {
        lanDiscoveryJob?.cancel()
        lanDiscoveryJob = viewModelScope.launch {
            val myIp = withContext(Dispatchers.IO) { lanDiscoveryManager.detectLocalIpv4Address() }
            val subnet = myIp?.split(".")?.takeIf { it.size == 4 }?.let { "${it[0]}.${it[1]}.${it[2]}.x" } ?: "Wi-Fi 미연결"
            _uiState.update { it.copy(isDiscoveringLan = true, localSubnetLabel = subnet, discoveredDevices = emptyList()) }
            val job = launch {
                lanDiscoveryManager.discoverAllLanDevices().collect { dev ->
                    _uiState.update { s ->
                        if (s.discoveredDevices.any { it.hostAddress == dev.hostAddress && it.protocolLabel == dev.protocolLabel && it.port == dev.port }) s
                        else s.copy(discoveredDevices = s.discoveredDevices + dev)
                    }
                }
            }
            delay(10_000L)
            job.cancel()
            _uiState.update { it.copy(isDiscoveringLan = false) }
        }
    }

    suspend fun saveMoment(media: MediaItem, range: MomentRange, durationMs: Long): PlaybackMoment? {
        if (!_uiState.value.playbackLabs.moments || !range.valid() || range.endMs > durationMs) return null
        val moment = PlaybackMoment(UUID.randomUUID().toString(), media.copy(metadata = null, durationMs = durationMs),
            media.libraryTitle, range)
        return if (store.saveMoment(moment)) moment else null
    }

    fun deleteMoment(id: String) {
        viewModelScope.launch { store.deleteMoment(id) }
    }

    suspend fun openSharedMomentFile(uri: Uri, link: com.appsonlab.watchmongplayer.domain.model.MomentLink): Boolean {
        if (!_uiState.value.playbackLabs.moments) return false
        val media = try { localVideoScanner.createMediaItemFromPickedUri(uri, fromExternalApp = true) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { return false }
        if (!link.matches(media)) return false
        return playMoment(PlaybackMoment(link.url, media, media.libraryTitle, link.range))
    }

    fun playMoment(moment: PlaybackMoment): Boolean {
        if (!_uiState.value.playbackLabs.moments || !moment.range.valid()) return false
        val state = _uiState.value
        val identity = com.appsonlab.watchmongplayer.domain.model.MomentLink.from(moment)
        val indexed = state.findMedia(moment.media.id)?.takeIf(identity::matches)
            ?: state.allLibrary.filter(identity::matches).singleOrNull()
        val target = indexed ?: moment.media
        selectForPlayback(target, moment.copy(media = target))
        return true
    }

    fun selectMedia(mediaId: String) {
        val target = _uiState.value.findMedia(mediaId) ?: return
        selectForPlayback(target, null)
    }

    private fun selectForPlayback(target: MediaItem, moment: PlaybackMoment?, fromStart: Boolean = false) {
        val mediaId = target.id
        val parsed = FilenameParser.parse(target.originalFilename)
        subtitleSearchJob?.cancel()
        subtitleSyncJob?.cancel()
        subtitleApplyJob?.cancel()
        subtitleScanJob?.cancel()
        baseAppliedSrtFile = null

        _uiState.update {
            it.copy(
                selectedMediaId = mediaId,
                activeMoment = moment,
                startEpisodeAtZero = fromStart,
                subtitleQuery = parsed.cleanTitle.ifBlank { target.title },
                isSearchingSubtitles = false,
                openSubtitlesResults = emptyList(),
                localSubtitles = emptyList(),
                isDownloadingSubtitleId = null,
                appliedSubtitle = null,
                activeSrtFilePath = null,
                subtitleStyle = it.subtitleStyle.copy(syncOffsetMs = subtitleOffsetsMs[target.subtitleStorageId()] ?: subtitleOffsetsMs[mediaId]
                    ?: target.legacyBrowsedVideoId()?.let(subtitleOffsetsMs::get) ?: 0L),
                subtitleStatusMessage = null
            )
        }
        scanSubtitlesFor(target)
        if (_uiState.value.mayLookupPoster(target) &&
            (target.metadata?.synopsis.isNullOrBlank() || target.metadata?.creditsLoaded != true)) {
            fetchMetadataFor(target, showStatus = false)
        }
    }

    private fun List<RemoteBrowserEntry>.videoFilenames() =
        filter { !it.isDirectory && it.streamUri != null }.map { it.name }

    fun retryNetworkPosters() {
        val state = _uiState.value
        _uiState.update { it.copy(networkPosterError = null) }
        viewModelScope.launch {
            val issue = loadLibraryPosters(state.networkVideos.filter(state::mayLookupPoster))
            _uiState.update { it.copy(networkPosterError = issue) }
        }
    }

    private fun prefetchNetworkPosters(filenames: List<String>) = viewModelScope.launch {
        loadMissingPosters(filenames) { _uiState.value.networkAutoPosters }
            ?.let { issue -> _uiState.update { it.copy(networkPosterError = issue.message) } }
    }

    private suspend fun loadLibraryPosters(items: List<MediaItem>): String? {
        val state = _uiState.value
        val (linked, unlinked) = items.filter { it.metadata?.posterUrl.isNullOrBlank() }
            .partition { state.metadataCache.containsKey(manualWatchmongKey(it.id)) }
        for (media in linked) {
            if (!_uiState.value.mayLookupPoster(media)) continue
            val work = _uiState.value.metadataCache[manualWatchmongKey(media.id)] ?: continue
            if (work.posterUrl.isNullOrBlank()) posterLookups.withPermit { refreshLinkedWork(work, includeCredits = false) }
        }
        val byName = unlinked.groupBy { it.originalFilename }
        return loadMissingPosters(byName.keys.toList()) { name -> byName[name].orEmpty().any(_uiState.value::mayLookupPoster) }?.message
    }

    private suspend fun loadMissingPosters(filenames: List<String>, allowed: (String) -> Boolean): WatchmongConnectionException? = posterBatches.withLock {
        val filenamesByWork = filenames.filterNot(FilenameParser::isAudioFilename).associateBy { WatchmongTitleQuery.fromFilename(it).key }
        var failure: WatchmongConnectionException? = null
        for (filename in filenamesByWork.values) {
            if (!allowed(filename)) continue
            val query = WatchmongTitleQuery.fromFilename(filename)
            posterLookups.withPermit {
                val state = _uiState.value
                if (!allowed(filename)) return@withPermit
                val cached = query.cached(state.metadataCache, filename.substringBeforeLast('.', filename))
                if (!cached?.posterUrl.isNullOrBlank()) return@withPermit
                val catalog = state.watchmongFeed.catalog
                val canReachWatchmong = failure?.problem !in setOf(
                    WatchmongConnectionProblem.TLS, WatchmongConnectionProblem.DNS,
                    WatchmongConnectionProblem.TIMEOUT, WatchmongConnectionProblem.UNAUTHORIZED,
                    WatchmongConnectionProblem.FORBIDDEN, WatchmongConnectionProblem.RATE_LIMITED
                )
                val known = cached ?: if (canReachWatchmong) {
                    watchmongScraper.find(query, catalog).fold(
                        onSuccess = { it },
                        onFailure = {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            failure = it as? WatchmongConnectionException
                            null
                        }
                    )
                } else {
                    watchmongScraper.bestMatch(query, catalog)
                }
                if (known != null) {
                    val metadata = if (known.posterUrl.isNullOrBlank() && canReachWatchmong) watchmongScraper.loadDetail(known, includeCredits = false) else known
                    store.putMetadata(metadata.copy(queryKey = query.key))
                }
            }
        }
        failure
    }

    fun loadLibraryGenres() {
        if ((!_uiState.value.autoMatchWatchmong && !_uiState.value.networkAutoPosters) || genreJob?.isActive == true) return
        genreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLibraryGenres = true) }
            try {
                val items = _uiState.value.allLibrary.filter { _uiState.value.mayLookupPoster(it) && it.metadata?.genres.isNullOrEmpty() }
                    .distinctBy { it.watchmongQuery().key }
                for (item in items) {
                    val state = _uiState.value
                    if (!state.autoMatchWatchmong && !state.networkAutoPosters) break
                    val known = item.watchmongQuery().cached(state.metadataCache, item.title)
                    if (known?.genres.isNullOrEmpty()) {
                        fetchMetadataFor(item, showStatus = false, includeCredits = false)?.join()
                    }
                }
            } finally {
                _uiState.update { it.copy(isLoadingLibraryGenres = false) }
            }
        }
    }

    suspend fun linkWatchmongWork(item: MediaItem, work: WatchmongMetadata): Boolean {
        if (WatchmongFeedRepository.mediaLink(work.watchmongUrl) == null) return false
        return try {
            val pinned = work.copy(queryKey = manualWatchmongKey(item.id))
            store.putMetadata(pinned)
            viewModelScope.launch { refreshLinkedWork(pinned, includeCredits = true) }
            true
        } catch (_: java.io.IOException) {
            false
        }
    }

    private suspend fun refreshLinkedWork(work: WatchmongMetadata, includeCredits: Boolean) {
        val updated = watchmongScraper.loadDetail(work, includeCredits)
        store.putMetadata(updated, expectedUrl = work.watchmongUrl)
    }

    fun fetchMetadataFor(item: MediaItem, showStatus: Boolean = true, includeCredits: Boolean = true): Job? {
        _uiState.value.metadataCache[manualWatchmongKey(item.id)]?.let { linked ->
            return viewModelScope.launch { posterLookups.withPermit {
                if (showStatus || _uiState.value.mayLookupPoster(item)) refreshLinkedWork(linked, includeCredits)
            } }
        }
        val query = item.watchmongQuery()
        val key = query.key
        val request = key to includeCredits
        metadataJobs[key to true]?.takeIf { it.isActive }?.let { return it }
        metadataJobs[request]?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch {
            posterLookups.withPermit {
                val state = _uiState.value
                if (!showStatus && !state.mayLookupPoster(item)) return@withPermit
                val cached = query.cached(state.metadataCache, item.title)
                val result = if (cached == null) watchmongScraper.find(query, state.watchmongFeed.catalog) else Result.success(cached)
                result.fold(
                    onSuccess = { known ->
                        if (known != null) store.putMetadata(watchmongScraper.loadDetail(known, includeCredits).copy(queryKey = key))
                        else if (showStatus) _uiState.update { it.copy(bannerMessage = "파일명과 일치하는 왓치몽 작품을 찾지 못했습니다.") }
                    },
                    onFailure = { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        if (showStatus) _uiState.update {
                            it.copy(bannerMessage = (error as? WatchmongConnectionException)?.message ?: "왓치몽 작품 정보를 가져오지 못했습니다.")
                        }
                    }
                )
            }
        }.also { job ->
            metadataJobs[request] = job
            job.invokeOnCompletion {
                if (metadataJobs[request] === job) metadataJobs.remove(request)
            }
        }
    }

    fun clearMetadataCache() {
        viewModelScope.launch {
            store.clearMetadataCache()
            _uiState.update { it.copy(bannerMessage = "작품 인식 메타데이터 캐시를 초기화했습니다.") }
        }
    }

    fun savePlaybackProgress(media: MediaItem, positionMs: Long, durationMs: Long) {
        if (!_uiState.value.autoResumeEnabled || positionMs < 1_000L) return
        viewModelScope.launch {
            store.savePlaybackRecord(
                PlaybackRecord(
                    mediaId = media.id,
                    title = media.displayTitle,
                    originalFilename = media.originalFilename,
                    uri = media.uri,
                    sourceType = media.sourceType,
                    sourceLabel = media.sourceLabel,
                    positionMs = positionMs,
                    durationMs = if (durationMs > 0L) durationMs else media.durationMs,
                    lastWatchedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun removePlaybackRecord(mediaId: String) = viewModelScope.launch { store.removePlaybackRecord(mediaId) }

    fun removeLibraryItems(mediaIds: Collection<String>) {
        val ids = mediaIds.filter { it.isNotBlank() }.toSet()
        if (ids.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                directVideos = state.directVideos.filterNot { it.id in ids },
                networkVideos = state.networkVideos.filterNot { it.id.startsWith("browse_") && it.id in ids },
                hiddenLibraryIds = state.hiddenLibraryIds + ids,
                bannerMessage = "${ids.size}개 항목을 라이브러리에서 삭제했습니다."
            )
        }
        viewModelScope.launch {
            store.hideLibraryItems(ids)
        }
    }

    fun restoreHiddenLibraryItems() {
        _uiState.update {
            it.copy(
                hiddenLibraryIds = emptySet(),
                bannerMessage = "삭제된 라이브러리 항목을 복원했습니다."
            )
        }
        viewModelScope.launch {
            store.restoreHiddenLibraryItems()
        }
    }
    fun clearPlaybackHistory() = viewModelScope.launch {
        store.clearPlaybackHistory()
        _uiState.update { it.copy(bannerMessage = "시청 기록을 모두 지웠습니다.") }
    }
    fun toggleWatchLater(mediaId: String) = viewModelScope.launch { store.toggleWatchLater(mediaId) }

    fun toggleFavorite(media: MediaItem) = viewModelScope.launch { store.toggleFavorite(media) }

    fun openDirectVideo(address: okhttp3.HttpUrl, onReady: () -> Unit) {
        val title = address.pathSegments.lastOrNull()?.ifBlank { address.host } ?: address.host
        val parsed = FilenameParser.parse(title)
        val uri = address.toString()
        val media = MediaItem(
            id = "direct_${UUID.nameUUIDFromBytes(uri.toByteArray())}", title = parsed.cleanTitle,
            originalFilename = title, year = parsed.year, season = parsed.season, episode = parsed.episode,
            mediaType = if (FilenameParser.isAudioFilename(title)) "오디오" else if (parsed.season != null) "드라마" else "영화",
            uri = uri, sourceType = com.appsonlab.watchmongplayer.domain.model.MediaSourceType.NETWORK,
            sourceLabel = address.host
        )
        _uiState.update { it.copy(directVideos = listOf(media) + it.directVideos.filterNot { item -> item.id == media.id }) }
        selectMedia(media.id)
        onReady()
    }

    fun updateSubtitleQuery(q: String) {
        subtitleSearchJob?.cancel()
        _uiState.update { it.copy(subtitleQuery = q, isSearchingSubtitles = false, openSubtitlesResults = emptyList(), subtitleStatusMessage = null) }
    }
    fun updateSubtitleLanguage(code: String) {
        subtitleSearchJob?.cancel()
        _uiState.update { it.copy(subtitleLanguage = code, isSearchingSubtitles = false, openSubtitlesResults = emptyList(), subtitleStatusMessage = null) }
        val st = _uiState.value.subtitleStyle
        viewModelScope.launch { store.saveSubtitlePrefs(st.enabled, st.size, st.background, code) }
    }

    fun toggleSubtitlesEnabled() {
        val st = _uiState.value.subtitleStyle.copy(enabled = !_uiState.value.subtitleStyle.enabled)
        _uiState.update { it.copy(subtitleStyle = st) }
        viewModelScope.launch { store.saveSubtitlePrefs(st.enabled, st.size, st.background, _uiState.value.subtitleLanguage) }
    }

    fun finishTutorial() { viewModelScope.launch { store.finishTutorial() } }

    fun setSubtitleColor(color: SubtitleColor) { viewModelScope.launch { store.setSubtitleColor(color) } }

    fun setSubtitleSize(size: SubtitleSize) {
        val st = _uiState.value.subtitleStyle.copy(size = size)
        _uiState.update { it.copy(subtitleStyle = st) }
        viewModelScope.launch { store.saveSubtitlePrefs(st.enabled, st.size, st.background, _uiState.value.subtitleLanguage) }
    }

    fun setSubtitleBackground(bg: SubtitleBackground) {
        val st = _uiState.value.subtitleStyle.copy(background = bg)
        _uiState.update { it.copy(subtitleStyle = st) }
        viewModelScope.launch { store.saveSubtitlePrefs(st.enabled, st.size, st.background, _uiState.value.subtitleLanguage) }
    }

    fun adjustSubtitleSync(deltaMs: Long) {
        val state = _uiState.value
        val media = state.selectedMedia ?: return
        val mediaId = media.id
        val storageId = media.subtitleStorageId()
        val next = state.subtitleStyle.syncOffsetMs + deltaMs
        _uiState.update { it.copy(subtitleStyle = it.subtitleStyle.copy(syncOffsetMs = next)) }
        subtitleOffsetsMs = subtitleOffsetsMs + (storageId to next)
        viewModelScope.launch { store.saveSubtitleOffset(storageId, next) }
        subtitleSyncJob?.cancel()
        val base = baseAppliedSrtFile ?: return
        subtitleSyncJob = viewModelScope.launch {
            val applied = subtitleWithOffset(base, next)
            _uiState.update {
                if (it.selectedMediaId == mediaId && baseAppliedSrtFile == base && it.subtitleStyle.syncOffsetMs == next) {
                    it.copy(activeSrtFilePath = applied.absolutePath)
                } else it
            }
        }
    }

    private suspend fun subtitleWithOffset(base: File, offset: Long): File {
        if (offset == 0L) return base
        return withContext(Dispatchers.IO) {
            val out = File.createTempFile("synced_", ".srt", appContext.cacheDir)
            SubtitleProcessor.applySyncOffsetToSrt(base, offset, out)
        }
    }

    fun cyclePlaybackSpeed() {
        val speeds = com.appsonlab.watchmongplayer.domain.model.playbackSpeeds
        setPlaybackSpeed(speeds[(speeds.indexOf(_uiState.value.playbackSpeed) + 1) % speeds.size])
    }

    fun setPlaybackSpeed(speed: Float) {
        if (speed !in com.appsonlab.watchmongplayer.domain.model.playbackSpeeds) return
        _uiState.update { it.copy(playbackSpeed = speed) }
        viewModelScope.launch { store.savePlayerPrefs(defaultSpeed = speed) }
    }

    fun cycleResizeOption() {
        val all = VideoResizeOption.entries
        val next = all[(all.indexOf(_uiState.value.resizeOption) + 1) % all.size]
        _uiState.update { it.copy(resizeOption = next) }
        viewModelScope.launch { store.savePlayerPrefs(defaultResize = next) }
    }

    fun setAutoNextEpisode(enabled: Boolean) { viewModelScope.launch { store.setAutoNextEpisode(enabled) } }

    suspend fun loadSeason(media: MediaItem, season: Int): com.appsonlab.watchmongplayer.data.metadata.WatchmongSeason {
        val ref = requireNotNull(media.seriesEpisode())
        val state = _uiState.value
        val known = seriesFiles(media,state.allLibrary).firstOrNull { it.seriesEpisode()?.workId != null }?.metadata
        val work = known ?: watchmongScraper.find(
            com.appsonlab.watchmongplayer.data.metadata.WatchmongTitleQuery(ref.title, ref.year, true),
            state.watchmongFeed.catalog).getOrThrow() ?: error("왓치몽에서 이 시리즈를 찾지 못했습니다.")
        return WatchmongFeedRepository.seasonEpisodes(work.watchmongUrl, season)
    }

    fun playNextEpisode(item: MediaItem) { selectForPlayback(item, null, fromStart = true) }

    fun setAutoResume(enabled: Boolean) {
        _uiState.update { it.copy(autoResumeEnabled = enabled) }
        viewModelScope.launch { store.savePlayerPrefs(autoResume = enabled) }
    }

    fun setAutoRotate(enabled: Boolean) {
        _uiState.update { it.copy(autoRotateLandscape = enabled) }
        viewModelScope.launch { store.savePlayerPrefs(autoRotate = enabled) }
    }

    fun setAutoMatchWatchmong(enabled: Boolean) {
        _uiState.update { it.copy(autoMatchWatchmong = enabled) }
        viewModelScope.launch { store.savePlayerPrefs(autoMatchWatchmong = enabled) }
        if (enabled) prefetchNetworkPosters(_uiState.value.browserEntries.videoFilenames())
    }

    fun updatePlaybackLabs(change: (PlaybackLabSettings) -> PlaybackLabSettings) {
        viewModelScope.launch { store.updatePlaybackLabs(change) }
    }

    fun setVideoUpscaling(enabled: Boolean) {
        _uiState.update { it.copy(videoUpscalingEnabled = enabled) }
        viewModelScope.launch { store.saveVideoUpscaling(enabled) }
    }

    fun setSubtitleSources(local: Boolean, network: Boolean, openSub: Boolean) {
        _uiState.update {
            it.copy(
                enableLocalSubtitles = local,
                enableNetworkSubtitles = network,
                enableOpenSubtitles = openSub
            )
        }
        viewModelScope.launch { store.saveSubtitleSourceToggles(local, network, openSub) }
    }

    private fun MediaItem.subtitleStorageId(): String =
        if (networkSourceId != null && networkRemotePath != null) {
            "net_${networkSourceId}_${networkRemotePath.hashCode()}"
        } else id

    private fun scanSubtitlesFor(media: MediaItem) {
        subtitleScanJob = viewModelScope.launch {
            val saved = runCatching { store.getAppliedSubtitle(media.subtitleStorageId()) }.getOrNull()
            ensureActive()
            if (saved != null && subtitleApplyJob?.isActive != true) {
                val file = File(appliedSubtitleDir, saved.fileName)
                if (file.parentFile == appliedSubtitleDir && file.isFile) {
                    runCatching { setAppliedSubtitle(media.id, saved.track, file, saved.encoding) }
                    ensureActive()
                }
            }
            val state = _uiState.value
            val found = mutableListOf<SubtitleTrack>()
            if (state.enableLocalSubtitles) {
                found += localSubtitleScanner.findNearbySubtitles(media)
            }
            if (state.enableNetworkSubtitles && media.networkSourceId != null && media.networkRemotePath != null) {
                findNetworkSource(media.networkSourceId)?.let { source ->
                    networkBrowser.findSubtitlesNearNetworkVideo(source, media.networkRemotePath).onSuccess { found += it }
                }
            }
            ensureActive()
            if (_uiState.value.selectedMediaId != media.id) return@launch
            _uiState.update { current ->
                val applied = current.appliedSubtitle
                current.copy(localSubtitles = (found + listOfNotNull(applied?.takeIf { it.openSubtitlesFileId == null }))
                    .distinctBy { it.id }.map { it.copy(isApplied = it.id == applied?.id) })
            }
            if (_uiState.value.appliedSubtitle == null && subtitleApplyJob?.isActive != true) {
                found.firstOrNull()?.let(::applyLocalOrNetworkSubtitle)
            }
        }
    }

    private fun chooseSubtitle(load: suspend () -> Triple<SubtitleTrack, File, String>) {
        val media = _uiState.value.selectedMedia ?: return
        subtitleApplyJob?.cancel()
        subtitleApplyJob = viewModelScope.launch {
            try {
                val (track, file, encoding) = load()
                ensureActive()
                if (_uiState.value.selectedMediaId != media.id) return@launch
                val stored = withContext(Dispatchers.IO) {
                    appliedSubtitleDir.mkdirs()
                    val target = File.createTempFile("subtitle_", ".srt", appliedSubtitleDir)
                    try {
                        file.copyTo(target, overwrite = true)
                    } finally {
                        file.delete()
                        file.parentFile?.delete()
                    }
                    target
                }
                val previous = store.saveAppliedSubtitle(
                    media.subtitleStorageId(),
                    StoredSubtitle(track.copy(localFilePath = null, localDocumentUri = null, isApplied = false), stored.name, encoding)
                )
                setAppliedSubtitle(media.id, track, stored, encoding)
                if (previous != null) withContext(Dispatchers.IO) {
                    val old = File(appliedSubtitleDir, previous.fileName)
                    if (old.parentFile == appliedSubtitleDir) old.delete()
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(subtitleStatusMessage = "자막 적용 실패 ${error.message.orEmpty()}") }
            } finally {
                if (isActive && _uiState.value.selectedMediaId == media.id) {
                    _uiState.update { it.copy(isDownloadingSubtitleId = null) }
                }
            }
        }
    }

    private suspend fun setAppliedSubtitle(mediaId: String, track: SubtitleTrack, file: File, encoding: String) {
        var offset = _uiState.value.subtitleStyle.syncOffsetMs
        var synced = subtitleWithOffset(file, offset)
        while (_uiState.value.selectedMediaId == mediaId && _uiState.value.subtitleStyle.syncOffsetMs != offset) {
            offset = _uiState.value.subtitleStyle.syncOffsetMs
            synced = subtitleWithOffset(file, offset)
        }
        if (_uiState.value.selectedMediaId != mediaId) return
        subtitleSyncJob?.cancel()
        baseAppliedSrtFile = file
        val applied = track.copy(localFilePath = file.absolutePath, isApplied = true)
        _uiState.update { state ->
            val local = if (track.openSubtitlesFileId == null) listOf(applied) + state.localSubtitles.filterNot { it.id == track.id }
                else state.localSubtitles
            state.copy(
                appliedSubtitle = applied,
                activeSrtFilePath = synced.absolutePath,
                localSubtitles = local.map { it.copy(isApplied = it.id == track.id) },
                openSubtitlesResults = state.openSubtitlesResults.map { it.copy(isApplied = it.id == track.id) },
                subtitleStyle = state.subtitleStyle.copy(encodingLabel = encoding),
                subtitleStatusMessage = "${track.displayName} 적용됨 ($encoding)"
            )
        }
    }

    fun applyLocalOrNetworkSubtitle(track: SubtitleTrack) = chooseSubtitle {
        withContext(Dispatchers.IO) {
            val bytes = when {
                track.localDocumentUri != null -> appContext.contentResolver.openInputStream(Uri.parse(track.localDocumentUri))
                    ?.use { it.readBytes() } ?: error("자막 읽기 실패")
                track.localFilePath != null -> File(track.localFilePath).readBytes()
                track.networkSourceId != null && track.networkRemotePath != null -> {
                    val source = findNetworkSource(track.networkSourceId) ?: error("네트워크 소스 없음")
                    networkBrowser.readSmbSubtitleBytes(source, track.networkRemotePath).getOrThrow()
                }
                else -> error("자막 경로 없음")
            }
            normalizeSubtitle(track, bytes)
        }
    }

    fun importPickedSubtitleUri(uri: Uri) = chooseSubtitle {
        withContext(Dispatchers.IO) {
            val filename = appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            } ?: "picked_subtitle.srt"
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("자막 읽기 실패")
            val track = SubtitleTrack("picked_sub_${uri.hashCode()}", filename, "직접 선택", "기기 파일")
            normalizeSubtitle(track, bytes)
        }
    }

    private fun normalizeSubtitle(track: SubtitleTrack, bytes: ByteArray): Triple<SubtitleTrack, File, String> {
        val directory = kotlin.io.path.createTempDirectory(appContext.cacheDir.toPath(), "subtitle_").toFile()
        val (file, encoding) = SubtitleProcessor.normalizeToUtf8SrtFile(bytes, track.displayName, directory)
        return Triple(track, file, encoding)
    }

    fun searchOpenSubtitles() {
        val s = _uiState.value
        val media = s.selectedMedia
        if (!s.enableOpenSubtitles) return
        val raw = s.subtitleQuery.trim().ifBlank { media?.title.orEmpty() }
        val parsed = FilenameParser.subtitleQuery(raw)
        val query = parsed.cleanTitle
        if (query.isBlank()) return
        val isSameTitle = media != null && listOf(media.title, media.libraryTitle, FilenameParser.parse(media.originalFilename).cleanTitle)
            .any { it.equals(query, ignoreCase = true) } && (parsed.year == null || parsed.year == media.year) &&
            (parsed.episode == null || parsed.episode == media.episode) && (parsed.season == null || parsed.season == media.season)
        val work = media?.metadata?.watchmongUrl?.takeIf { isSameTitle }?.let { WatchmongFeedRepository.mediaLink(it) }?.let(Uri::parse)
        subtitleSearchJob?.cancel()
        subtitleSearchJob = viewModelScope.launch {
            val langCode = s.subtitleLanguage.ifBlank { "ko" }
            _uiState.update { it.copy(isSearchingSubtitles = true, openSubtitlesResults = emptyList(), subtitleStatusMessage = "'$query' ($langCode) 검색 중...") }
            val localFile = if (isSameTitle) media?.localFilePath?.let { File(it) }?.takeIf { it.exists() } else null
            openSubtitlesRepo.search(
                query = query,
                year = if (parsed.episode != null || (isSameTitle && media?.episode != null)) null else parsed.year ?: media?.year?.takeIf { isSameTitle },
                languages = langCode,
                videoFile = localFile,
                season = parsed.season ?: media?.season?.takeIf { isSameTitle },
                episode = parsed.episode ?: media?.episode?.takeIf { isSameTitle },
                movieId = work?.takeIf { it.getQueryParameter("media") == "movie" }?.getQueryParameter("id"),
                seriesId = work?.takeIf { it.getQueryParameter("media") == "tv" }?.getQueryParameter("id"),
                alternateTitle = media?.metadata?.title?.takeIf { isSameTitle }
            ).fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            isSearchingSubtitles = false,
                            openSubtitlesResults = list,
                            subtitleStatusMessage = if (list.isEmpty()) {
                                "'$query' ($langCode) 검색 결과가 없습니다. 영문 제목이나 짧은 키워드로 검색해 보세요."
                            } else {
                                "'$query' 검색 결과 ${list.size}개"
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSearchingSubtitles = false, subtitleStatusMessage = err.message ?: "검색 오류") }
                }
            )
        }
    }

    fun downloadAndApplyOpenSubtitle(track: SubtitleTrack) {
        val fileId = track.openSubtitlesFileId ?: return
        chooseSubtitle {
            _uiState.update { it.copy(isDownloadingSubtitleId = fileId, subtitleStatusMessage = "${track.displayName} 받는 중...") }
            val download = openSubtitlesRepo.downloadSubtitle(fileId, track.displayName).getOrThrow()
            _uiState.update { it.copy(remainingDownloadQuota = download.remainingQuota) }
            Triple(track, download.savedFile, download.detectedEncoding)
        }
    }

    fun loginOpenSubtitles(user: String, pass: String) {
        if (user.isBlank() || pass.isBlank()) return
        viewModelScope.launch {
            openSubtitlesRepo.login(user.trim(), pass).fold(
                onSuccess = { jwt ->
                    store.saveOpenSubtitlesAuth(user.trim(), jwt)
                    _uiState.update { it.copy(bannerMessage = "OpenSubtitles 계정에 로그인되었습니다.") }
                },
                onFailure = { err -> _uiState.update { it.copy(bannerMessage = "로그인 실패: ${err.message}") } }
            )
        }
    }

    fun refreshWatchmongMyInfo() {
        val token = _uiState.value.watchmongToken
        viewModelScope.launch {
            watchmongAccountRepo.fetchMaskedPointRanking().onSuccess { ranks ->
                _uiState.update { it.copy(pointRanking = ranks) }
            }
            if (token.isNullOrBlank()) {
                _uiState.update { it.copy(watchmongMyInfo = null, isLoadingMyInfo = false, watchmongMyInfoError = null) }
                return@launch
            }
            _uiState.update { it.copy(isLoadingMyInfo = true, watchmongMyInfoError = null) }
            watchmongAccountRepo.fetchMyInfo(token).fold(
                onSuccess = { info ->
                    _uiState.update { it.copy(watchmongMyInfo = info, isLoadingMyInfo = false, watchmongMyInfoError = null) }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMyInfo = false, watchmongMyInfoError = err.message ?: "내 정보 조회 실패") }
                }
            )
        }
    }

    fun loginWatchmongAccount(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) return
        viewModelScope.launch {
            watchmongAccountRepo.login(email.trim(), password).fold(
                onSuccess = { token ->
                    store.saveWatchmongAuth(email.trim(), token)
                    refreshWatchmongMyInfo()
                    _uiState.update { it.copy(bannerMessage = "왓치몽 계정이 연결되었습니다.") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(bannerMessage = "왓치몽 로그인 실패: ${err.message}") }
                }
            )
        }
    }

    fun logoutWatchmongAccount() = viewModelScope.launch {
        watchmongAccountRepo.clearSession()
        store.saveWatchmongAuth(null, null)
        _uiState.update {
            it.copy(
                watchmongMyInfo = null,
                watchmongMyInfoError = null,
                bannerMessage = "왓치몽 계정 연동을 해제했습니다."
            )
        }
    }

    fun syncWithWatchmongNow() {
        val token = _uiState.value.watchmongToken ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWatchmong = true) }
            watchmongAccountRepo.syncRecords(token, _uiState.value.playbackRecords, _uiState.value.watchLaterIds).fold(
                onSuccess = { res ->
                    store.saveWatchmongLastSync(res.syncedAtMs)
                    _uiState.update { it.copy(isSyncingWatchmong = false, bannerMessage = res.message) }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSyncingWatchmong = false, bannerMessage = "동기화 실패: ${err.message}") }
                }
            )
        }
    }

    fun logoutOpenSubtitles() = viewModelScope.launch {
        openSubtitlesRepo.setJwtToken(null)
        store.saveOpenSubtitlesAuth(null, null)
        _uiState.update { it.copy(bannerMessage = "OpenSubtitles 로그아웃 완료") }
    }
}

private fun manualWatchmongKey(mediaId: String): String = "manual-work:$mediaId"
