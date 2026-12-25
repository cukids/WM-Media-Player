package com.appsonlab.watchmongplayer.data.cast

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WirelessDeviceType {
    CHROMECAST,
    DLNA
}

data class WirelessDevice(
    val id: String,
    val name: String,
    val subtitle: String,
    val type: WirelessDeviceType,
    val isConnected: Boolean = false,
    val routeId: String? = null,
    val dlnaDevice: DlnaRendererDevice? = null
)

data class CastMediaPayload(
    val uri: Uri,
    val title: String,
    val mimeType: String? = null,
    val posterUrl: String? = null,
    val startPositionMs: Long = 0L
)

data class WirelessCastState(
    val scanning: Boolean = false,
    val devices: List<WirelessDevice> = emptyList(),
    val connectedDevice: WirelessDevice? = null,
    val isConnecting: Boolean = false,
    val isRemotePlaying: Boolean = false,
    val remotePositionMs: Long = 0L,
    val remoteDurationMs: Long = 0L,
    val remoteVolume: Float = 0.8f,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val castSdkAvailable: Boolean = false
)

/**
 * Unified wireless casting manager supporting both:
 * 1) Google Cast (Chromecast, Google TV, Cast-enabled Smart TVs) via MediaRouter + Cast SDK
 * 2) UPnP/DLNA MediaRenderers (Samsung, LG, Sony Smart TVs, Kodi, etc.) via SSDP + SOAP
 * Backed by [LocalCastMediaServer] so local files and SMB/FTP/FTPS/SFTP/WebDAV sources stream seamlessly.
 */
@OptIn(UnstableApi::class)
class WirelessCastManager(
    context: Context,
    dataSourceFactory: DataSource.Factory
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val localServer = LocalCastMediaServer(dataSourceFactory)
    private val dlnaController = DlnaCastController()

    private val _state = MutableStateFlow(WirelessCastState())
    val state: StateFlow<WirelessCastState> = _state.asStateFlow()

    private var castContext: CastContext? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var activeCastSession: CastSession? = null
    private var activeDlnaDevice: DlnaRendererDevice? = null

    private var pendingCastPayload: CastMediaPayload? = null
    private var dlnaDevicesCache: List<DlnaRendererDevice> = emptyList()
    private var scanJob: Job? = null
    private var pollJob: Job? = null
    private var discoveryActive = false

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDeviceList()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDeviceList()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDeviceList()
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshDeviceList()
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshDeviceList()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _state.update { it.copy(isConnecting = true, errorMessage = null) }
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            onCastSessionReady(session)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "Chromecast 연결에 실패했습니다 (오류 코드 $error)."
                )
            }
        }

        override fun onSessionEnding(session: CastSession) = Unit

        override fun onSessionEnded(session: CastSession, error: Int) {
            if (activeCastSession == session) {
                activeCastSession = null
                localServer.stop()
                stopPolling()
                _state.update {
                    it.copy(
                        connectedDevice = null,
                        isConnecting = false,
                        isRemotePlaying = false,
                        remotePositionMs = 0L,
                        remoteDurationMs = 0L,
                        statusMessage = null
                    )
                }
                refreshDeviceList()
            }
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _state.update { it.copy(isConnecting = true, errorMessage = null) }
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            onCastSessionReady(session)
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            _state.update { it.copy(isConnecting = false) }
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    init {
        mainHandler.post { initGoogleCastSafely() }
    }

    private fun initGoogleCastSafely() {
        runCatching {
            val ctx = CastContext.getSharedInstance(appContext)
            val router = MediaRouter.getInstance(appContext)
            val selector = MediaRouteSelector.Builder()
                .addControlCategory(
                    CastMediaControlIntent.categoryForCast(
                        CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                    )
                )
                .build()
            castContext = ctx
            mediaRouter = router
            routeSelector = selector
            ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
            _state.update { it.copy(castSdkAvailable = true) }

            val existing = ctx.sessionManager.currentCastSession
            if (existing != null && existing.isConnected) {
                onCastSessionReady(existing)
            }
            refreshDeviceList()
        }.onFailure {
            _state.update { it.copy(castSdkAvailable = false) }
        }
    }

    fun startDiscovery() {
        mainHandler.post {
            val router = mediaRouter
            val selector = routeSelector
            if (router != null && selector != null) {
                runCatching {
                    router.removeCallback(routeCallback)
                    router.addCallback(
                        selector,
                        routeCallback,
                        MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
                    )
                    discoveryActive = true
                }
            }
            refreshDeviceList()
        }

        scanJob?.cancel()
        scanJob = scope.launch {
            _state.update { it.copy(scanning = true, errorMessage = null) }
            val discoveredDlna = runCatching {
                dlnaController.discoverRenderers(appContext, timeoutMs = 3200L)
            }.getOrDefault(emptyList())
            dlnaDevicesCache = discoveredDlna
            refreshDeviceList()
            _state.update { it.copy(scanning = false) }
        }
    }

    fun stopDiscovery() {
        scanJob?.cancel()
        scanJob = null
        mainHandler.post {
            if (discoveryActive) {
                runCatching { mediaRouter?.removeCallback(routeCallback) }
                discoveryActive = false
            }
        }
        _state.update { it.copy(scanning = false) }
    }

    fun connectAndCast(device: WirelessDevice, payload: CastMediaPayload) {
        scope.launch {
            _state.update { it.copy(isConnecting = true, errorMessage = null, statusMessage = null) }
            when (device.type) {
                WirelessDeviceType.CHROMECAST -> connectChromecast(device, payload)
                WirelessDeviceType.DLNA -> connectDlna(device, payload)
            }
        }
    }

    private suspend fun connectChromecast(device: WirelessDevice, payload: CastMediaPayload) {
        // Disconnect DLNA if previously active
        activeDlnaDevice?.let { prev ->
            runCatching { dlnaController.stop(prev) }
            activeDlnaDevice = null
        }

        val router = mediaRouter
        val route = router?.routes?.firstOrNull { it.id == device.routeId }
        if (router == null || route == null) {
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "선택한 Chromecast 기기를 찾을 수 없습니다. 다시 검색해 주세요."
                )
            }
            return
        }

        pendingCastPayload = payload
        val currentSession = castContext?.sessionManager?.currentCastSession
        if (currentSession != null && currentSession.isConnected && router.selectedRoute.id == route.id) {
            onCastSessionReady(currentSession)
        } else {
            withContext(Dispatchers.Main.immediate) {
                runCatching { router.selectRoute(route) }.onFailure { err ->
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            errorMessage = err.message ?: "Chromecast 연결을 시작하지 못했습니다."
                        )
                    }
                }
            }
        }
    }

    private fun onCastSessionReady(session: CastSession) {
        activeCastSession = session
        activeDlnaDevice = null
        val castDevice = session.castDevice
        val connected = WirelessDevice(
            id = castDevice?.deviceId ?: "chromecast-active",
            name = castDevice?.friendlyName ?: "Chromecast",
            subtitle = castDevice?.modelName?.takeIf { it.isNotBlank() } ?: "Chromecast",
            type = WirelessDeviceType.CHROMECAST,
            isConnected = true
        )
        _state.update {
            it.copy(
                connectedDevice = connected,
                isConnecting = false,
                errorMessage = null,
                statusMessage = "${connected.name}에 연결됨"
            )
        }
        refreshDeviceList()

        val payload = pendingCastPayload
        pendingCastPayload = null
        if (payload != null) {
            scope.launch { loadMediaIntoCastSession(session, payload) }
        }
        startPolling()
    }

    private suspend fun loadMediaIntoCastSession(session: CastSession, payload: CastMediaPayload) {
        val streamUrl = withContext(Dispatchers.IO) {
            localServer.prepareStreamUrl(payload.uri, payload.title, payload.mimeType)
        }
        if (streamUrl == null) {
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "Wi-Fi 네트워크 주소를 확인하지 못해 미디어를 전송할 수 없습니다."
                )
            }
            return
        }
        val mime = payload.mimeType?.takeIf { it.isNotBlank() }
            ?: localServer.currentMime()
        val metadata = MediaMetadata(
            if (mime.startsWith("audio/")) MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
            else MediaMetadata.MEDIA_TYPE_MOVIE
        ).apply {
            putString(MediaMetadata.KEY_TITLE, payload.title)
            payload.posterUrl?.takeIf { it.startsWith("http") }?.let { poster ->
                runCatching { addImage(WebImage(Uri.parse(poster))) }
            }
        }
        val mediaInfo = MediaInfo.Builder(streamUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mime)
            .setMetadata(metadata)
            .build()
        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .setCurrentTime(payload.startPositionMs.coerceAtLeast(0L))
            .build()

        withContext(Dispatchers.Main.immediate) {
            val client = session.remoteMediaClient
            if (client == null) {
                _state.update { it.copy(errorMessage = "Chromecast 미디어 클라이언트가 준비되지 않았습니다.") }
            } else {
                client.load(loadRequest)
                _state.update {
                    it.copy(
                        isRemotePlaying = true,
                        remotePositionMs = payload.startPositionMs.coerceAtLeast(0L),
                        statusMessage = "${it.connectedDevice?.name ?: "Chromecast"}에서 재생 중"
                    )
                }
            }
        }
    }

    private suspend fun connectDlna(device: WirelessDevice, payload: CastMediaPayload) {
        // Disconnect Chromecast if previously active
        if (activeCastSession != null) {
            withContext(Dispatchers.Main.immediate) {
                runCatching { castContext?.sessionManager?.endCurrentSession(true) }
            }
            activeCastSession = null
        }

        val renderer = device.dlnaDevice ?: run {
            _state.update { it.copy(isConnecting = false, errorMessage = "DLNA 기기 정보가 없습니다.") }
            return
        }

        val streamUrl = withContext(Dispatchers.IO) {
            localServer.prepareStreamUrl(payload.uri, payload.title, payload.mimeType)
        }
        if (streamUrl == null) {
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "같은 Wi-Fi에 연결되어 있어야 로컬/NAS 영상을 전송할 수 있습니다."
                )
            }
            return
        }

        val mime = payload.mimeType?.takeIf { it.isNotBlank() } ?: localServer.currentMime()
        val result = dlnaController.loadAndPlay(
            device = renderer,
            streamUrl = streamUrl,
            title = payload.title,
            mimeType = mime,
            startPositionMs = payload.startPositionMs
        )

        if (result.isSuccess) {
            activeDlnaDevice = renderer
            val connected = device.copy(isConnected = true)
            _state.update {
                it.copy(
                    connectedDevice = connected,
                    isConnecting = false,
                    isRemotePlaying = true,
                    remotePositionMs = payload.startPositionMs.coerceAtLeast(0L),
                    errorMessage = null,
                    statusMessage = "${connected.name}에서 재생 중"
                )
            }
            refreshDeviceList()
            startPolling()
        } else {
            localServer.stop()
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = result.exceptionOrNull()?.message ?: "DLNA 기기 연결에 실패했습니다."
                )
            }
        }
    }

    fun toggleRemotePlayPause() {
        val castClient = activeCastSession?.remoteMediaClient
        if (castClient != null) {
            if (castClient.isPlaying) {
                castClient.pause()
                _state.update { it.copy(isRemotePlaying = false) }
            } else {
                castClient.play()
                _state.update { it.copy(isRemotePlaying = true) }
            }
            return
        }

        val dlna = activeDlnaDevice ?: return
        scope.launch {
            val currentlyPlaying = _state.value.isRemotePlaying
            val res = if (currentlyPlaying) dlnaController.pause(dlna) else dlnaController.play(dlna)
            if (res.isSuccess) {
                _state.update { it.copy(isRemotePlaying = !currentlyPlaying) }
            }
        }
    }

    fun seekRemote(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        val castClient = activeCastSession?.remoteMediaClient
        if (castClient != null) {
            castClient.seek(target)
            _state.update { it.copy(remotePositionMs = target) }
            return
        }

        val dlna = activeDlnaDevice ?: return
        scope.launch {
            if (dlnaController.seek(dlna, target).isSuccess) {
                _state.update { it.copy(remotePositionMs = target) }
            }
        }
    }

    fun setRemoteVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        _state.update { it.copy(remoteVolume = clamped) }

        val castSession = activeCastSession
        if (castSession != null) {
            runCatching { castSession.volume = clamped.toDouble() }
            return
        }

        val dlna = activeDlnaDevice ?: return
        scope.launch {
            runCatching { dlnaController.setVolume(dlna, clamped) }
        }
    }

    fun disconnect() {
        stopPolling()
        pendingCastPayload = null

        val castSession = activeCastSession
        if (castSession != null) {
            activeCastSession = null
            mainHandler.post {
                runCatching { castContext?.sessionManager?.endCurrentSession(true) }
            }
        }

        val dlna = activeDlnaDevice
        if (dlna != null) {
            activeDlnaDevice = null
            scope.launch { runCatching { dlnaController.stop(dlna) } }
        }

        localServer.stop()
        _state.update {
            it.copy(
                connectedDevice = null,
                isConnecting = false,
                isRemotePlaying = false,
                remotePositionMs = 0L,
                remoteDurationMs = 0L,
                statusMessage = null,
                errorMessage = null
            )
        }
        refreshDeviceList()
    }

    fun release() {
        stopDiscovery()
        stopPolling()
        mainHandler.post {
            runCatching {
                castContext?.sessionManager?.removeSessionManagerListener(
                    sessionListener,
                    CastSession::class.java
                )
            }
        }
        // Stop DLNA + local proxy when player leaves, while keeping Cast session clean.
        activeDlnaDevice?.let { dlna ->
            scope.launch { runCatching { dlnaController.stop(dlna) } }
            activeDlnaDevice = null
        }
        localServer.stop()
        scope.cancel()
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val castClient: RemoteMediaClient? = activeCastSession?.remoteMediaClient
                val dlna = activeDlnaDevice
                if (castClient != null) {
                    val pos = castClient.approximateStreamPosition.coerceAtLeast(0L)
                    val dur = castClient.streamDuration.coerceAtLeast(0L)
                    val playing = castClient.playerState == MediaStatus.PLAYER_STATE_PLAYING ||
                        castClient.playerState == MediaStatus.PLAYER_STATE_BUFFERING
                    val vol = runCatching { activeCastSession?.volume?.toFloat() }.getOrNull()
                    _state.update {
                        it.copy(
                            remotePositionMs = pos,
                            remoteDurationMs = dur,
                            isRemotePlaying = playing,
                            remoteVolume = vol ?: it.remoteVolume
                        )
                    }
                } else if (dlna != null) {
                    val info = dlnaController.getPositionInfo(dlna)
                    if (info != null) {
                        _state.update {
                            it.copy(
                                remotePositionMs = info.positionMs,
                                remoteDurationMs = info.durationMs
                            )
                        }
                    }
                } else {
                    break
                }
                delay(1500L)
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun refreshDeviceList() {
        val connectedId = _state.value.connectedDevice?.id
        val list = mutableListOf<WirelessDevice>()

        val router = mediaRouter
        val selector = routeSelector
        if (router != null && selector != null) {
            val routes = runCatching { router.routes }.getOrDefault(emptyList())
            for (route in routes) {
                if (route.isDefault || !route.matchesSelector(selector)) continue
                val isSelected = route.isSelected && activeCastSession != null
                list += WirelessDevice(
                    id = route.id,
                    name = route.name.orEmpty().ifBlank { "Chromecast" },
                    subtitle = route.description?.takeIf { it.isNotBlank() } ?: "Chromecast · Google Cast",
                    type = WirelessDeviceType.CHROMECAST,
                    isConnected = isSelected || route.id == connectedId,
                    routeId = route.id
                )
            }
        }

        for (dlna in dlnaDevicesCache) {
            val detail = listOf(dlna.manufacturer, dlna.modelName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { "DLNA · UPnP TV" }
            list += WirelessDevice(
                id = dlna.id,
                name = dlna.friendlyName,
                subtitle = "DLNA · $detail",
                type = WirelessDeviceType.DLNA,
                isConnected = activeDlnaDevice?.id == dlna.id,
                dlnaDevice = dlna
            )
        }

        _state.update { it.copy(devices = list) }
    }
}
