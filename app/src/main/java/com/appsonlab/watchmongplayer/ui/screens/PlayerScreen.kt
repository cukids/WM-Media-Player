package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.ui.theme.liquidPopup
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import com.appsonlab.watchmongplayer.ui.theme.WatchmongSwitch as Switch
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.domain.model.seriesFiles
import com.appsonlab.watchmongplayer.domain.model.nextEpisode
import androidx.compose.runtime.rememberUpdatedState
import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.view.LayoutInflater
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.runtime.collectAsState
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import androidx.activity.compose.LocalActivity
import androidx.activity.ComponentActivity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.media3.session.MediaSession
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.effect.Contrast
import androidx.media3.effect.LanczosResample
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.data.network.WatchmongDataSourceFactory
import com.appsonlab.watchmongplayer.data.cast.CastMediaPayload
import com.appsonlab.watchmongplayer.data.cast.WirelessCastManager
import com.appsonlab.watchmongplayer.data.cast.WirelessDeviceType

import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.SubtitleBackground
import com.appsonlab.watchmongplayer.domain.model.SubtitleSize
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import com.appsonlab.watchmongplayer.domain.model.VideoResizeOption
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.WatchmongViewModel
import com.appsonlab.watchmongplayer.ui.components.WatchmongLogo
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBg2
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    state: WatchmongUiState,
    viewModel: WatchmongViewModel,
    onPickSubtitleFile: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val media = state.selectedMedia ?: return
    val series = remember(media.originalFilename,media.metadata,media.folderLabel,media.id) { media.seriesEpisode() }
    val labs = state.playbackLabs
    val activeMoment = state.activeMoment?.takeIf { labs.moments && it.media.id == media.id }
    var editorOrigin by rememberSaveable(media.id, activeMoment?.id) { mutableStateOf<Long?>(null) }
    val editingMoment = editorOrigin != null
    var justSaved by remember(media.id, labs.moments) { mutableStateOf<Uri?>(null) }
    LaunchedEffect(justSaved) { if (justSaved != null) { delay(6000); justSaved = null } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }

    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showPlayerSettings by remember { mutableStateOf(false) }
    var playerSettingsTab by remember { mutableStateOf("decoder") }
    var activeSubtitleTab by remember { mutableStateOf("open") }
    var isFullscreen by rememberSaveable(series?.key ?: media.id) { mutableStateOf(state.autoRotateLandscape) }
    var videoAspectRatio by remember(media.id) { mutableStateOf(16f / 9f) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var isControllerVisible by remember(media.id) { mutableStateOf(true) }
    var locked by rememberSaveable(media.id) { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var interaction by remember { mutableStateOf(0) }
    var holdControls by remember { mutableStateOf(false) }
    var playing by remember(media.id) { mutableStateOf(false) }
    var showEpisodes by rememberSaveable(media.id) { mutableStateOf(false) }
    var showStory by rememberSaveable(media.id) { mutableStateOf(false) }
    var dedicatedPanel by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showMirroring by rememberSaveable(media.id) { mutableStateOf(false) }
    var upscaleFailed by remember(media.id, state.videoUpscalingEnabled, labs.aiUpscaler, labs.aiUpscalerStrength, labs.spherical) { mutableStateOf(false) }
    var contrast by rememberSaveable(media.id) { mutableStateOf(0f) }
    var previewContrast by remember(media.id) { mutableStateOf(0f) }
    var gestureStart by remember(media.id) { mutableStateOf(0f) }
    var seekGestureBaseMs by remember(media.id) { mutableStateOf(0L) }
    var seekGestureTargetMs by remember(media.id) { mutableStateOf<Long?>(null) }
    var zoom by rememberSaveable(media.id) { mutableStateOf(1f) }
    var gestureLabel by remember(media.id) { mutableStateOf<String?>(null) }
    var gestureInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(gestureInProgress, gestureLabel) {
        if (!gestureInProgress && gestureLabel != null) {
            delay(900)
            gestureLabel = null
        }
    }
    var videoFormat by remember(media.id) { mutableStateOf<Format?>(null) }
    var audioFormat by remember(media.id) { mutableStateOf<Format?>(null) }
    var audioSession by remember(media.id) { mutableStateOf(C.AUDIO_SESSION_ID_UNSET) }
    var firstFrameReady by remember(media.id) { mutableStateOf(false) }
    var isPreparingVideo by remember(media.id) { mutableStateOf(true) }
    var nativePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var qualityStatus by remember(media.id, state.videoUpscalingEnabled, labs.aiUpscaler, labs.aiUpscalerStrength) { mutableStateOf(QualityStatus.PREPARING) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var retainedPosition by remember(media.id, activeMoment?.id) { mutableStateOf<Long?>(null) }
    var retainedPlayWhenReady by remember(media.id, activeMoment?.id) { mutableStateOf(true) }

    LaunchedEffect(media.id) {
        if (state.mayLookupPoster(media) && media.metadata?.peopleLoaded != true) {
            viewModel.fetchMetadataFor(media, showStatus = false)
        }
    }
    var resizeToastLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(resizeToastLabel) {
        if (resizeToastLabel != null) {
            delay(1_400L)
            resizeToastLabel = null
        }
    }
    var spatialAudioBadge by remember(media.id) { mutableStateOf(detectSpatialAudioFromName(media.originalFilename)) }
    var codecLogoSet by remember(media.id) {
        mutableStateOf(
            PlaybackCodecLogoSet(
                resolutionBadge = detectResolutionBadgeFromMetadata(null, null, media.originalFilename),
                hdrBadge = detectHdrBadgeFromMetadata(null, null, null, media.originalFilename),
                videoBadge = detectVideoCodecBadgeFromMetadata(null, null, media.originalFilename),
                audioBadge = detectAudioCodecBadgeFromMetadata(null, null, null, media.originalFilename)
            )
        )
    }
    var showCodecLogos by remember(media.id) { mutableStateOf(false) }
    LaunchedEffect(media.id, firstFrameReady) {
        if (!firstFrameReady) {
            showCodecLogos = false
            return@LaunchedEffect
        }
        while (true) {
            showCodecLogos = true
            delay(CODEC_LOGO_DISPLAY_MS)
            showCodecLogos = false
            delay(CODEC_LOGO_REPEAT_INTERVAL_MS)
        }
    }

    val view = LocalView.current
    val exitFullscreen: () -> Unit = {
        showPlayerSettings = false
        isFullscreen = false
    }
    BackHandler(enabled = isFullscreen && !locked, onBack = exitFullscreen)
    BackHandler(enabled = locked) { isControllerVisible = true; interaction++ }
    DisposableEffect(activity, view, isFullscreen, editingMoment, state.autoRotateLandscape) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousOrientation = activity?.requestedOrientation
        val previousBehavior = controller?.systemBarsBehavior
        if (isFullscreen || editingMoment) {
            if (isFullscreen && state.autoRotateLandscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (isFullscreen || editingMoment) {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                previousBehavior?.let { controller?.systemBarsBehavior = it }
                previousOrientation?.let { activity?.requestedOrientation = it }
            }
        }
    }

    val decoderPrefKey = "${state.videoDecoders.h264}_${state.videoDecoders.hevc}_${state.videoDecoders.av1}_${state.videoDecoders.vp9}"
    val useAiUpscaler = labs.aiUpscaler && !upscaleFailed && !labs.spherical
    val useUpscaling = state.videoUpscalingEnabled && !upscaleFailed && !labs.spherical
    val allowEffects = !upscaleFailed && !labs.spherical
    val exoPlayer = remember(context, media.id, activeMoment?.id, state.bufferProfile, decoderPrefKey, useUpscaling, useAiUpscaler, allowEffects, labs.hdr, labs.spherical) {
        val factory = WatchmongDataSourceFactory(context) { id -> viewModel.findNetworkSource(id) }
        val renderersFactory = PlaybackRenderersFactory(context, labs.hdr).apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            setMediaCodecSelector { mime, secure, tunneling ->
                val candidates = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                    .getDecoderInfos(mime, secure, tunneling)
                val preference = when (mime) {
                    MimeTypes.VIDEO_H264 -> state.videoDecoders.h264
                    MimeTypes.VIDEO_H265 -> state.videoDecoders.hevc
                    MimeTypes.VIDEO_AV1 -> state.videoDecoders.av1
                    MimeTypes.VIDEO_VP9 -> state.videoDecoders.vp9
                    else -> null
                }
                when (preference) {
                    com.appsonlab.watchmongplayer.domain.model.DecoderMode.SOFTWARE -> candidates.sortedByDescending { it.softwareOnly }
                    com.appsonlab.watchmongplayer.domain.model.DecoderMode.HARDWARE -> candidates.sortedByDescending { it.hardwareAccelerated }
                    else -> candidates
                }
            }
            setEnableDecoderFallback(true)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                state.bufferProfile.minBufferMs,
                state.bufferProfile.maxBufferMs,
                1_500,
                3_000
            )
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                playWhenReady = retainedPlayWhenReady
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onRenderedFirstFrame() { firstFrameReady = true }
                    override fun onAudioSessionIdChanged(audioSessionId: Int) { audioSession = audioSessionId }

                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                        if (ratio.isFinite() && ratio > 0f) videoAspectRatio = ratio
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (allowEffects && (useUpscaling || useAiUpscaler || contrast != 0f) && error.errorCode in setOf(
                                PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED,
                                PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
                                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                            )) {
                            upscaleFailed = true
                            return
                        }
                        val errRes = videoFormat?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width}x${it.height}" }
                        val errHdr = telemetryHdrToken(videoFormat)
                        val errSource = telemetrySourceToken(media.uri)
                        com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordPlaybackError(
                            errorCode = error.errorCodeName.lowercase(),
                            videoCodec = telemetryCodecToken(videoFormat?.sampleMimeType),
                            audioCodec = telemetryCodecToken(audioFormat?.sampleMimeType),
                            resolution = errRes,
                            hdr = errHdr,
                            sourceType = errSource
                        )
                        playbackError = appText(R.string.ui_playback_error, error.localizedMessage?.let(::localizedStatus) ?: error.errorCodeName)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        isPreparingVideo = playbackState == Player.STATE_BUFFERING
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        videoFormat = tracks.selectedFormat(C.TRACK_TYPE_VIDEO)
                        audioFormat = tracks.selectedFormat(C.TRACK_TYPE_AUDIO)
                        if ((useUpscaling || useAiUpscaler) && videoFormat == null) qualityStatus = QualityStatus.PREPARING
                        val detected = detectSpatialAudioBadge(tracks, media.originalFilename)
                        if (detected != null) {
                            spatialAudioBadge = detected
                        }
                        codecLogoSet = detectPlaybackLogoSet(videoFormat, tracks, media.originalFilename)
                    }
                })
            }
    }

    LaunchedEffect(exoPlayer, media.uri, state.activeSrtFilePath) {
        playbackError = null
        isPreparingVideo = true
        if (exoPlayer.mediaItemCount == 0) {
            firstFrameReady = false
            videoFormat = null
            audioFormat = null
            audioSession = exoPlayer.audioSessionId
        }
        val resumePos = exoPlayer.currentPosition.takeIf { exoPlayer.mediaItemCount > 0 }
            ?: retainedPosition
            ?: if (activeMoment == null && !state.startEpisodeAtZero && state.autoResumeEnabled) media.positionMs else 0L
        val builder = ExoMediaItem.Builder().setUri(Uri.parse(media.uri))
        if (activeMoment != null) {
            builder.setClippingConfiguration(ExoMediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(activeMoment.range.startMs).setEndPositionMs(activeMoment.range.endMs).build())
        }
        val subPath = state.activeSrtFilePath
        if (!subPath.isNullOrBlank() && File(subPath).exists()) {
            builder.setSubtitleConfigurations(
                listOf(
                    ExoMediaItem.SubtitleConfiguration.Builder(Uri.fromFile(File(subPath)))
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setLanguage(state.subtitleLanguage)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        if (exoPlayer.mediaItemCount == 0) exoPlayer.playWhenReady = retainedPlayWhenReady
        exoPlayer.setMediaItem(builder.build(), resumePos)
        exoPlayer.prepare()
    }

    val castManager = remember(context) {
        WirelessCastManager(
            context = context,
            dataSourceFactory = WatchmongDataSourceFactory(context) { id -> viewModel.findNetworkSource(id) }
        )
    }
    val castState by castManager.state.collectAsState()
    DisposableEffect(castManager) {
        onDispose { castManager.release() }
    }
    LaunchedEffect(castState.connectedDevice?.id) {
        if (castState.connectedDevice != null && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    val pip = rememberPlaybackPip(activity as? ComponentActivity, exoPlayer, videoAspectRatio,
        allowAuto = firstFrameReady && !showSubtitleSheet && !showPlayerSettings && !showMirroring && !showQueue && !showStory && !showEpisodes && !editingMoment && playbackError == null)
    val videoOnly = isFullscreen || pip.active
    DisposableEffect(exoPlayer, pip.active) {
        val session = if (pip.active) MediaSession.Builder(context, exoPlayer).setId("watchmong-pip").build() else null
        onDispose { session?.release() }
    }

    val canAdjustContrast = allowEffects && videoFormat?.let(::canEnhanceQuality) == true
    LaunchedEffect(exoPlayer, videoFormat, contrast, useUpscaling, useAiUpscaler, labs.aiUpscalerStrength, canAdjustContrast) {
        val format = videoFormat ?: return@LaunchedEffect
        val runAiUpscaler = useAiUpscaler && canEnhanceQuality(format)
        val improveQuality = !runAiUpscaler && useUpscaling && canEnhanceQuality(format)
        val effects = mutableListOf<Effect>()
        if (canAdjustContrast && contrast != 0f) effects += Contrast(contrast)
        if (runAiUpscaler) {
            qualityStatus = QualityStatus.PREPARING
            if (canUpscale(format)) effects += LanczosResample.scaleToFitWithFlexibleOrientation(UPSCALE_WIDTH, UPSCALE_HEIGHT)
            val aiStrength = if (labs.aiUpscalerStrength >= 2) 1.0f else 0.65f
            effects += AiVideoUpscalerEffect(strength = aiStrength) {
                mainHandler.post {
                    if (videoFormat == format) qualityStatus = QualityStatus.ACTIVE
                }
            }
        } else if (improveQuality) {
            qualityStatus = QualityStatus.PREPARING
            if (canUpscale(format)) effects += LanczosResample.scaleToFitWithFlexibleOrientation(UPSCALE_WIDTH, UPSCALE_HEIGHT)
            effects += VideoDetailEffect {
                mainHandler.post {
                    if (videoFormat == format) qualityStatus = QualityStatus.ACTIVE
                }
            }
        } else if (useUpscaling || useAiUpscaler) qualityStatus = QualityStatus.UNSUPPORTED
        exoPlayer.setVideoEffects(effects)
    }

    var audioEffects by remember(exoPlayer) { mutableStateOf<PlaybackAudioAdjustments?>(null) }
    val channels = audioFormat?.channelCount?.takeIf { it > 0 } ?: 2
    val opticalOrHdmiPassthrough = state.audioPassthrough.let { it.hdmiAtmos || it.hdmiDts || it.hdmiTrueHd ||
        it.hdmiAc3 || it.hdmiEac3 || it.castAc3 || it.castEac3 }
    DisposableEffect(exoPlayer, audioSession, labs.audioBoost, labs.audioNormalize, channels, opticalOrHdmiPassthrough) {
        audioEffects = if (audioSession > 0 && !opticalOrHdmiPassthrough && (labs.audioBoost || labs.audioNormalize)) {
            PlaybackAudioAdjustments(audioSession, labs.audioBoost, labs.audioNormalize, channels)
        } else null
        val activeEffects = audioEffects
        onDispose { activeEffects?.close() }
    }
    val boostStatus = audioAdjustmentStatus(labs.audioBoost, audioSession, audioEffects?.boostApplied == true)
    val normalizeStatus = audioAdjustmentStatus(labs.audioNormalize, audioSession, audioEffects?.normalizationApplied == true)
    val hdrType = videoFormat?.hdrDisplayType()
    val hdrOnDisplay = labs.hdr && !labs.spherical && firstFrameReady && hdrType != null &&
        view.display?.hdrCapabilities?.supportedHdrTypes?.contains(hdrType) == true
    val hdrLabel = when {
        hdrOnDisplay && hdrType == android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "DOLBY VISION"
        hdrOnDisplay && hdrType == android.view.Display.HdrCapabilities.HDR_TYPE_HLG -> "HDR · HLG"
        hdrOnDisplay -> "HDR10"
        else -> null
    }
    val resolution = videoFormat?.let { format ->
        if (format.width > 0 && format.height > 0) "${format.width}×${format.height}" else null
    }
    LaunchedEffect(media.id, firstFrameReady) {
        if (firstFrameReady) {
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordPlaybackStart(
                sourceType = telemetrySourceToken(media.uri),
                aiUpscaler = useAiUpscaler
            )
        }
    }
    LaunchedEffect(media.id, videoFormat?.sampleMimeType, audioFormat?.sampleMimeType, videoFormat?.width, videoFormat?.height) {
        val vf = videoFormat
        val af = audioFormat
        if (vf != null || af != null) {
            val resToken = vf?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width}x${it.height}" }
            val vCodec = telemetryCodecToken(vf?.sampleMimeType)
            val aCodec = telemetryCodecToken(af?.sampleMimeType)
            val hdrToken = telemetryHdrToken(vf)
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordCodecDetect(
                videoCodec = vCodec,
                audioCodec = aCodec,
                resolution = resToken,
                hdr = hdrToken
            )
            if (hdrToken != null && hdrToken != "sdr") {
                com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordHdrDetect(
                    hdr = hdrToken,
                    displaySupported = hdrOnDisplay,
                    videoCodec = vCodec,
                    resolution = resToken
                )
            }
        }
    }
    val frameRate = videoFormat?.frameRate?.takeIf { it > 0f }?.let { "${it.roundToInt()} fps" }
    val bitrate = videoFormat?.averageBitrate?.takeIf { it > 0 }?.let {
        "${String.format(java.util.Locale.ROOT, "%.1f", it / 1_000_000f)} Mb/s"
    }
    LaunchedEffect(exoPlayer, muted) { exoPlayer.volume = if (muted) 0f else 1f }
    LaunchedEffect(isControllerVisible, playing, interaction, holdControls, showSubtitleSheet, showPlayerSettings, showQueue, showStory) {
        if (isControllerVisible && playing && !holdControls && !showSubtitleSheet && !showPlayerSettings && !showQueue && !showStory) {
            delay(3600)
            isControllerVisible = false
        }
    }
    DisposableEffect(nativePlayerView, lifecycle, exoPlayer) {
        val pv = nativePlayerView
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) pv?.onResume()
            if (event == Lifecycle.Event.ON_STOP) {
                pv?.onPause()
                if (pip.active || activity?.isFinishing == true) exoPlayer.pause()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            pv?.onPause()
        }
    }

    LaunchedEffect(exoPlayer, state.playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(state.playbackSpeed)
    }

    LaunchedEffect(exoPlayer, media.id, activeMoment?.id, editingMoment) {
        if (activeMoment != null || editingMoment) return@LaunchedEffect
        while (true) {
            delay(4_000L)
            if (exoPlayer.isPlaying && exoPlayer.currentPosition > 1_000L) {
                viewModel.savePlaybackProgress(media, exoPlayer.currentPosition, exoPlayer.duration)
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            if (exoPlayer.mediaItemCount > 0) {
                retainedPosition = exoPlayer.currentPosition
                retainedPlayWhenReady = exoPlayer.playWhenReady
                if (activeMoment == null) viewModel.savePlaybackProgress(media, editorOrigin ?: exoPlayer.currentPosition, exoPlayer.duration)
            }
            exoPlayer.release()
        }
    }
    val currentQuality = when {
        !state.videoUpscalingEnabled && !labs.aiUpscaler -> QualityStatus.OFF
        upscaleFailed -> QualityStatus.FAILED
        !useUpscaling && !useAiUpscaler -> QualityStatus.UNSUPPORTED
        else -> qualityStatus
    }

    val episodes = remember(series, media.id, state.rawLocalVideos, state.networkVideos, state.directVideos, state.metadataCache, state.disabledLocalFolders) {
        if (series == null) emptyList() else seriesFiles(media, state.allLibrary)
    }
    val onEpisodeEnded by rememberUpdatedState {
        if (state.autoNextEpisode && activeMoment == null && !editingMoment && exoPlayer.playWhenReady) {
            nextEpisode(media, episodes)?.let(viewModel::playNextEpisode)
        }
    }
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) onEpisodeEnded()
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }
    val queue = if (series != null) episodes else state.allLibrary.let { if (it.any { item -> item.id == media.id }) it else listOf(media) + it }
    val currentIndex = queue.indexOfFirst { it.id == media.id }
    val editDuration = exoPlayer.duration
    if (editingMoment && labs.moments && activeMoment == null && editDuration > 0) {
        val sourceFactory = remember(context, viewModel) { WatchmongDataSourceFactory(context, viewModel::findNetworkSource) }
        MomentEditor(exoPlayer, media, editDuration, editorOrigin ?: 0L, sourceFactory,
            onSaved = { range, uri ->
                justSaved = uri
                // The completed MP4 is independent of the optional playlist bookmark.
                try { viewModel.saveMoment(media, range, editDuration) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { /* Clip is already published. */ }
            }, onClose = { editorOrigin = null; isControllerVisible = true; interaction++ })
        return
    }
    val playerBgModifier = if (videoOnly || !labs.ambientMode) Modifier.background(Color.Black) else Modifier
    BoxWithConstraints(
        Modifier.fillMaxSize().then(playerBgModifier).then(if (videoOnly) Modifier else Modifier.safeDrawingPadding())
    ) {
        val availableWidth = (maxWidth - 32.dp).coerceAtLeast(1.dp)
        val displayAspect = if (labs.spherical) 16f / 9f else videoAspectRatio
        val defaultHeight = minOf(availableWidth / displayAspect, maxHeight * 0.68f)
        val inlineHeight = defaultHeight.coerceAtLeast(minOf(168.dp, maxHeight * .8f))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (videoOnly) Modifier else Modifier.verticalScroll(rememberScrollState()).padding(16.dp)),
            verticalArrangement = if (videoOnly) Arrangement.spacedBy(10.dp) else Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
        ) {
            Box(
                modifier = (if (videoOnly) Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color.Black)
                else Modifier.fillMaxWidth().height(inlineHeight).clip(RoundedCornerShape(10.dp)).background(Color.Black))
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInWindow()
                        pip.updateBounds(android.graphics.Rect(bounds.left.roundToInt(), bounds.top.roundToInt(),
                            bounds.right.roundToInt(), bounds.bottom.roundToInt()))
                    }

            ) {
                key(labs.spherical) {
                    AndroidView(
                        factory = { ctx ->
                            val videoView = if (labs.spherical) {
                                LayoutInflater.from(ctx).inflate(R.layout.player_spherical, null) as PlayerView
                            } else PlayerView(ctx)
                            videoView.apply {
                                nativePlayerView = this
                                player = exoPlayer
                                useController = false
                                keepScreenOn = true
                            }
                        },
                        update = { pv ->
                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                            pv.useController = false
                            val scale = if (pip.active || labs.spherical) 1f else zoom
                            pv.findViewById<android.view.ViewGroup>(androidx.media3.ui.R.id.exo_content_frame)?.apply {
                                clipChildren = scale <= 1f
                                clipToPadding = scale <= 1f
                            }
                            pv.videoSurfaceView?.let { surface ->
                                surface.scaleX = scale
                                surface.scaleY = scale
                            }
                            pv.resizeMode = if (pip.active && !labs.spherical) AspectRatioFrameLayout.RESIZE_MODE_FIT
                                else if (labs.spherical) AspectRatioFrameLayout.RESIZE_MODE_FILL else when (state.resizeOption) {
                                VideoResizeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                VideoResizeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                VideoResizeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            }
                            pv.subtitleView?.let { sv ->
                                sv.visibility = if (state.subtitleStyle.enabled) View.VISIBLE else View.GONE
                                sv.applyPlayerSubtitleStyle(state)
                            }
                        },
                        onRelease = { released ->
                            released.player = null
                            if (nativePlayerView === released) nativePlayerView = null
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (!pip.active) {
                    Box(
                        modifier = Modifier.fillMaxSize().playbackSideGestures(
                            locked = locked,
                            onTap = { isControllerVisible = !isControllerVisible; interaction++ },
                            onZoom = { factor ->
                                if (!pip.active && !labs.spherical) {
                                    zoom = adjustedVideoZoom(zoom, factor)
                                    gestureLabel = appText(R.string.ui_video_scale, (zoom * 100).roundToInt())
                                }
                            },
                            enableZoom = !pip.active && !labs.spherical,
                            onBegin = { side ->
                                gestureInProgress = true
                                when (side) {
                                    PlaybackGesture.VOLUME -> {
                                        gestureStart = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: 0f
                                    }
                                    PlaybackGesture.CONTRAST -> {
                                        gestureStart = if (canAdjustContrast) {
                                            contrast.also { previewContrast = it }
                                        } else {
                                            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f
                                        }
                                    }
                                    PlaybackGesture.SEEK -> {
                                        seekGestureBaseMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        seekGestureTargetMs = seekGestureBaseMs
                                    }
                                }
                            },
                            onChange = { side, distance ->
                                when (side) {
                                    PlaybackGesture.VOLUME -> if (audioManager != null) {
                                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) else 0
                                        val value = (gestureStart + (max - min) * distance).roundToInt().coerceIn(min, max)
                                        if (value != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                                            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
                                        }
                                        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        gestureLabel = appText(R.string.ui_volume, (current * 100f / max.coerceAtLeast(1)).roundToInt())
                                    }
                                    PlaybackGesture.CONTRAST -> {
                                        if (canAdjustContrast) {
                                            previewContrast = (gestureStart + distance * 0.7f).coerceIn(-0.65f, 0.65f)
                                            gestureLabel = appText(R.string.ui_contrast, (100 + previewContrast * 100).roundToInt())
                                        } else {
                                            val nextBright = (gestureStart + distance).coerceIn(0.05f, 1.0f)
                                            activity?.window?.let { w ->
                                                val lp = w.attributes
                                                lp.screenBrightness = nextBright
                                                w.attributes = lp
                                            }
                                            gestureLabel = "밝기 ${(nextBright * 100).roundToInt()}%"
                                        }
                                    }
                                    PlaybackGesture.SEEK -> {
                                        val dur = exoPlayer.duration
                                        if (exoPlayer.isCurrentMediaItemSeekable && dur > 0L) {
                                            val deltaMs = (distance * 90_000f).toLong()
                                            val target = (seekGestureBaseMs + deltaMs).coerceIn(0L, dur)
                                            seekGestureTargetMs = target
                                            val deltaSec = (target - seekGestureBaseMs) / 1000L
                                            val sign = if (deltaSec >= 0L) "+" else ""
                                            val sec = (target / 1000L).coerceAtLeast(0L)
                                            val timeStr = if (sec >= 3600L) "%d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60)
                                            else "%02d:%02d".format(sec / 60, sec % 60)
                                            gestureLabel = "${sign}${deltaSec}초 ($timeStr)"
                                        }
                                    }
                                }
                            },
                            onFinish = { side ->
                                if (side == PlaybackGesture.CONTRAST && canAdjustContrast) contrast = previewContrast
                                if (side == PlaybackGesture.SEEK) {
                                    seekGestureTargetMs?.let { target ->
                                        if (exoPlayer.isCurrentMediaItemSeekable) exoPlayer.seekTo(target)
                                    }
                                    seekGestureTargetMs = null
                                }
                                gestureInProgress = false
                            }
                        )
                    )
                }
                if (pip.active) return@Box
                if (audioFormat != null && videoFormat == null && !isPreparingVideo && playbackError == null) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                        Text(spatialAudioBadge ?: appText(R.string.ui_audio), color = Color.White, fontSize = 12.sp)
                    }
                }
                if (isPreparingVideo && !firstFrameReady && playbackError == null) {
                    Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xD012141A)).padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = WmAccent, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
                gestureLabel?.let { label ->
                    Box(Modifier.align(Alignment.Center)) { PlaybackFormatBadge(label) }
                }
                if (castState.connectedDevice != null && !locked) {
                    RemoteCastControlOverlay(
                        castState = castState,
                        onTogglePlayPause = castManager::toggleRemotePlayPause,
                        onSeek = castManager::seekRemote,
                        onVolumeChange = castManager::setRemoteVolume,
                        onDisconnect = castManager::disconnect,
                        onOpenPicker = { showMirroring = true },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp)
                            .widthIn(max = 360.dp)
                    )
                }
                PlaybackOsd(exoPlayer, media.libraryTitle, isControllerVisible, locked, muted, isFullscreen,
                    pip.supported, firstFrameReady && playbackError == null, state.playbackSpeed, localizedLabel(state.resizeOption.label),
                    state.seekStepSec,
                    queue.getOrNull(currentIndex-1)?.let { item -> { viewModel.selectMedia(item.id) } },
                    queue.getOrNull(currentIndex+1)?.let { item -> { viewModel.selectMedia(item.id) } },
                    onBack = if (isFullscreen) exitFullscreen else onBack,
                    onLock = { locked = !locked; isControllerVisible = true; interaction++ },
                    onMute = { muted = !muted }, onSubtitles = { showSubtitleSheet = true },
                    onEpisodes = if (series != null) { { showEpisodes = true } } else null,
                    onMoment = if (labs.moments && activeMoment == null && videoFormat != null && exoPlayer.isCurrentMediaItemSeekable && exoPlayer.duration > 0 && !exoPlayer.isCurrentMediaItemLive
                        && videoFormat?.drmInitData == null && audioFormat?.drmInitData == null)
                        { { editorOrigin = exoPlayer.currentPosition; justSaved = null } } else null,
                    onQueue = { showQueue = true }, onStory = { showStory = true }, onSettings = { dedicatedPanel = false; playerSettingsTab = "playback"; showPlayerSettings = true },
                    onVideo = { dedicatedPanel = true; playerSettingsTab = "video"; showPlayerSettings = true },
                    onAudio = { dedicatedPanel = true; playerSettingsTab = "audio"; showPlayerSettings = true },
                    onPip = { pip.enter() }, onSpeed = viewModel::setPlaybackSpeed,
                    onRatio = { zoom = 1f; viewModel.cycleResizeOption()
                        resizeToastLabel = localizedLabel(VideoResizeOption.entries[(state.resizeOption.ordinal+1)%VideoResizeOption.entries.size].label) },
                    onFullscreen = { isFullscreen = !isFullscreen; interaction++ }, onInteract = { interaction++ },
                    onHold = { holdControls = it },
                    castConnected = castState.connectedDevice != null,
                    castDeviceName = castState.connectedDevice?.name,
                    onCast = { showMirroring = true },
                    badges = {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                castState.connectedDevice?.let { dev ->
                                    val proto = if (dev.type == WirelessDeviceType.CHROMECAST) "Chromecast" else "DLNA"
                                    PlaybackFormatBadge("$proto · ${dev.name}")
                                }
                                if (useAiUpscaler && qualityStatus == QualityStatus.ACTIVE && firstFrameReady) {
                                    PlaybackFormatBadge(if (labs.aiUpscalerStrength >= 2) "AI 4K" else "AI HD")
                                }
                                if (hdrLabel != null || (labs.hdr && isControllerVisible)) PlaybackFormatBadge("HDR")
                                if (labs.spherical) PlaybackFormatBadge("360°")
                                if (activeMoment != null) PlaybackFormatBadge(appText(R.string.ui_moments))
                            }
                            if (labs.playbackOverlay && firstFrameReady) {
                                val info = listOfNotNull(resolution, frameRate, bitrate, spatialAudioBadge)
                                if (info.isNotEmpty()) PlaybackFormatBadge(info.joinToString(" · "))
                            }
                        }
                    })
                justSaved?.let { uri ->
                    androidx.compose.material3.Snackbar(modifier = Modifier.align(Alignment.Center).padding(12.dp).widthIn(max = 360.dp),
                        action = { TextButton(onClick = {
                            justSaved = null
                            val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                clipData = android.content.ClipData.newRawUri(appText(R.string.ui_moments), uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(share, appText(R.string.ui_share_video)))
                        }) { Text(appText(R.string.ui_share_file)) } }) {
                        Text(if (Build.VERSION.SDK_INT >= 29) appText(R.string.ui_video_saved_to_movies_watchmong) else appText(R.string.ui_video_saved_to_the_selected_location))
                    }
                }
                resizeToastLabel?.let { label ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xB312141A))
                            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(99.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = appText(R.string.ui_aspect_ratio_2, label),
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (pip.active) return@Column
            if (showEpisodes && series != null) EpisodePanel(media, episodes, viewModel::loadSeason,
                { item -> showEpisodes = false; viewModel.playNextEpisode(item) }, { showEpisodes = false })
            if (showStory) PlaybackStoryDialog(media, state.favoriteItems.any { it.id == media.id },
                onFavorite = { viewModel.toggleFavorite(media) }, onClose = { showStory = false })

            playbackError?.let { Text(it, color = WmAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            if (showQueue) PlaybackQueue(queue, media.id, viewModel::loadThumbnail, { id -> showQueue = false; viewModel.selectMedia(id) }) { showQueue = false }
            if (showMirroring) PlaybackMirroringDialog(
                castState = castState,
                onStartScan = castManager::startDiscovery,
                onStopScan = castManager::stopDiscovery,
                onConnect = { device ->
                    castManager.connectAndCast(
                        device = device,
                        payload = CastMediaPayload(
                            uri = Uri.parse(media.uri),
                            title = media.libraryTitle,
                            mimeType = videoFormat?.sampleMimeType ?: audioFormat?.sampleMimeType,
                            posterUrl = media.metadata?.posterUrl,
                            startPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        )
                    )
                },
                onDisconnect = castManager::disconnect,
                onTogglePlayPause = castManager::toggleRemotePlayPause,
                onDismiss = { showMirroring = false }
            )
            if (showPlayerSettings) {
                androidx.compose.ui.window.Dialog(onDismissRequest = { showPlayerSettings = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    Box(Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth()
                        .liquidPopup(WmBg2, RoundedCornerShape(16.dp), WmLine).verticalScroll(rememberScrollState())) {
                        InPlayerSettingsPanel(state, playerSettingsTab, dedicatedPanel, listOfNotNull(videoFormat?.sampleMimeType, resolution, frameRate, bitrate, hdrLabel).joinToString(" · "), spatialAudioBadge, currentQuality,
                            boostStatus, normalizeStatus, pip.supported, firstFrameReady && playbackError == null,
                            { showPlayerSettings = false; pip.enter() },
                            { showPlayerSettings = false; showMirroring = true }, { playerSettingsTab = it },
                            onPickSubtitleFile, { showPlayerSettings = false }, viewModel)
                    }
                }
            }

            if (showSubtitleSheet) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showSubtitleSheet = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.94f)
                            .heightIn(max = 620.dp)
                    ) {
                        SubtitleSheetCard(
                            player = exoPlayer, state = state,
                            activeTab = activeSubtitleTab,
                            onSelectTab = { activeSubtitleTab = it },
                            onPickSubtitleFile = onPickSubtitleFile,
                            onClose = { showSubtitleSheet = false },
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
        if (!pip.active) {
            PlaybackBottomMarginLogos(
                visible = showCodecLogos && (!videoOnly || !isControllerVisible),
                logoSet = codecLogoSet,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = if (videoOnly) 12.dp else 18.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun Tracks.selectedFormat(trackType: Int): Format? = groups.firstNotNullOfOrNull { group ->
    if (group.type != trackType) null
    else (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat)
}

private fun audioAdjustmentStatus(requested: Boolean, session: Int, active: Boolean): AudioAdjustmentStatus = when {
    !requested -> AudioAdjustmentStatus.OFF
    active -> AudioAdjustmentStatus.ACTIVE
    session <= 0 -> AudioAdjustmentStatus.PREPARING
    else -> AudioAdjustmentStatus.UNAVAILABLE
}

@OptIn(UnstableApi::class)
private fun SubtitleView.applyPlayerSubtitleStyle(state: WatchmongUiState) {
    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleStyle.size.textSizeSp)
    val bg = when (state.subtitleStyle.background) {
        SubtitleBackground.TRANSLUCENT -> AndroidColor.argb(175, 0, 0, 0)
        SubtitleBackground.NONE -> AndroidColor.TRANSPARENT
        SubtitleBackground.BLACK -> AndroidColor.BLACK
    }
    val foreground = state.subtitleStyle.color.argb
    setApplyEmbeddedStyles(foreground == null)
    setStyle(CaptionStyleCompat(foreground ?: AndroidColor.WHITE, bg, AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE, AndroidColor.BLACK, null))
}

@Composable
private fun PlaybackFormatBadge(label: String) {
    Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xD0161820))
            .border(1.dp, Color(0x50FFFFFF), RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp))
}

private const val UPSCALE_WIDTH = 3840
private const val UPSCALE_HEIGHT = 2160

internal fun canUpscale(format: Format): Boolean {
    val longSide = maxOf(format.width, format.height)
    val shortSide = minOf(format.width, format.height)
    return canEnhanceQuality(format) && longSide < UPSCALE_WIDTH && shortSide < UPSCALE_HEIGHT
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun canEnhanceQuality(format: Format): Boolean {
    val transfer = format.colorInfo?.colorTransfer
    return minOf(format.width, format.height) > 0 &&
        maxOf(format.width, format.height) <= UPSCALE_WIDTH &&
        minOf(format.width, format.height) <= UPSCALE_HEIGHT &&
        format.drmInitData == null && transfer != C.COLOR_TRANSFER_ST2084 && transfer != C.COLOR_TRANSFER_HLG &&
        format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION
}

private enum class QualityStatus(private val originalLabel: String) {
    OFF("화질 개선 꺼짐"),
    PREPARING(""),
    ACTIVE("화질 개선 적용 중"),
    UNSUPPORTED("화질 개선 미지원"),
    FAILED("화질 개선 오류 · 기본 재생 중");

    val label: String get() = localizedLabel(originalLabel)

}



@Composable
private fun SubtitleSyncControls(state: WatchmongUiState, viewModel: WatchmongViewModel) {
    val offset = state.subtitleStyle.syncOffsetMs
    val enabled = state.appliedSubtitle != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = if (enabled) appText(R.string.ui_subtitle_timing_s, String.format("%+.2f", offset / 1000.0)) else appText(R.string.ui_select_external_subtitles_to_adjust_timing)
        Text(label, color = WmInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        TextButton(enabled = enabled && offset != 0L, onClick = { viewModel.adjustSubtitleSync(-offset) }) {
            Text(appText(R.string.ui_reset), fontSize = 11.sp)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(-500L to appText(R.string.ui_0_5_s), -100L to appText(R.string.ui_0_1_s), 100L to appText(R.string.ui_0_1_s_2), 500L to appText(R.string.ui_0_5_s_2)).forEach { (step, label) ->
            OutlinedButton(
                enabled = enabled,
                onClick = { viewModel.adjustSubtitleSync(step) },
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                shape = RoundedCornerShape(7.dp)
            ) {
                Text(label, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
    if (enabled) Text(appText(R.string.ui_earlier_later), color = WmMuted, fontSize = 10.5.sp)
}

@Composable
private fun InPlayerSettingsPanel(
    state: WatchmongUiState,
    activeTab: String,
    dedicated: Boolean,
    videoSummary: String,
    spatialAudioBadge: String?,
    quality: QualityStatus,
    boost: AudioAdjustmentStatus,
    normalize: AudioAdjustmentStatus,
    pipSupported: Boolean,
    pipReady: Boolean,
    enterPip: () -> Unit,
    showMirroring: () -> Unit,
    onSelectTab: (String) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onClose: () -> Unit,
    viewModel: WatchmongViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidSurface(WmSurface, RoundedCornerShape(12.dp), WmLine)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (!dedicated) appText(R.string.ui_playback_settings) else if (activeTab == "audio") appText(R.string.ui_audio_settings) else appText(R.string.ui_video_settings), color = WmInk, fontSize = 14.sp, fontWeight = FontWeight.Black)
            TextButton(onClick = onClose) { Text(appText(R.string.ui_close), color = WmMuted, fontSize = 12.sp) }
        }
        if (!dedicated) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("video" to appText(R.string.ui_video), "audio" to appText(R.string.ui_audio), "subtitle" to appText(R.string.ui_subtitles), "playback" to appText(R.string.ui_play)).forEach { (key, label) ->
                androidx.compose.material3.FilterChip(selected = activeTab == key, onClick = { onSelectTab(key) },
                    label = { Text(label, maxLines = 1, softWrap = false) })
            }
        }
        HorizontalDivider(color = WmLine)
        when (activeTab) {
            "video" -> {
                if (videoSummary.isNotBlank()) Text(videoSummary, color = WmMuted, fontSize = 12.sp)
                SettingToggleRow(appText(R.string.ui_hdr_playback), state.playbackLabs.hdr) { enabled -> viewModel.updatePlaybackLabs { it.copy(hdr = enabled) } }
                SettingToggleRow(appText(R.string.ui_360_playback), state.playbackLabs.spherical) { enabled -> viewModel.updatePlaybackLabs { it.copy(spherical = enabled) } }
                SettingToggleRow("AI 화질 업스케일러", state.playbackLabs.aiUpscaler) { enabled ->
                    viewModel.updatePlaybackLabs { it.copy(aiUpscaler = enabled) }
                }
                if (state.playbackLabs.aiUpscaler) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to "표준 (선명)", 2 to "강함 (4K AI)").forEach { (level, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = state.playbackLabs.aiUpscalerStrength == level,
                                onClick = { viewModel.updatePlaybackLabs { it.copy(aiUpscalerStrength = level) } },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    if (quality != QualityStatus.PREPARING) {
                        val aiStatusText = when (quality) {
                            QualityStatus.ACTIVE -> if (state.playbackLabs.aiUpscalerStrength >= 2) "AI 화질 업스케일러 적용 중 · 강함 (4K AI)" else "AI 화질 업스케일러 적용 중 · 표준"
                            QualityStatus.UNSUPPORTED -> "AI 화질 업스케일러 미지원 (HDR/DRM/360°)"
                            QualityStatus.FAILED -> "AI 화질 업스케일러 오류 · 기본 재생 중"
                            else -> quality.label
                        }
                        Text(aiStatusText, color = WmAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                SettingToggleRow(appText(R.string.ui_4k_upscaler), state.videoUpscalingEnabled, viewModel::setVideoUpscaling)
                if (state.videoUpscalingEnabled && !state.playbackLabs.aiUpscaler && quality != QualityStatus.PREPARING) Text(quality.label, color = WmMuted, fontSize = 12.sp)
                HorizontalDivider(color = WmLine)
                Text(appText(R.string.ui_video_decoder), color = WmInk, fontWeight = FontWeight.Bold)
                val dec = state.videoDecoders
                listOf(
                    Triple("H.264", dec.h264) { m: com.appsonlab.watchmongplayer.domain.model.DecoderMode -> viewModel.updateVideoDecoders(dec.copy(h264 = m)) },
                    Triple("H.265 / HEVC", dec.hevc) { m: com.appsonlab.watchmongplayer.domain.model.DecoderMode -> viewModel.updateVideoDecoders(dec.copy(hevc = m)) },
                    Triple("AV1", dec.av1) { m: com.appsonlab.watchmongplayer.domain.model.DecoderMode -> viewModel.updateVideoDecoders(dec.copy(av1 = m)) },
                    Triple("VP9", dec.vp9) { m: com.appsonlab.watchmongplayer.domain.model.DecoderMode -> viewModel.updateVideoDecoders(dec.copy(vp9 = m)) }
                ).forEach { (codec, current, onPick) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(codec, color = WmInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            com.appsonlab.watchmongplayer.domain.model.DecoderMode.entries.forEach { mode ->
                                androidx.compose.material3.FilterChip(selected = current == mode, onClick = { onPick(mode) },
                                    label = { Text(localizedLabel(mode.label), maxLines = 1, softWrap = false) })
                            }
                        }
                    }
                }
            }
            "subtitle" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.ui_show_subtitles), color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = state.subtitleStyle.enabled, onCheckedChange = { viewModel.toggleSubtitlesEnabled() })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtitleSize.entries.forEach { sz ->
                        OutlinedButton(onClick = { viewModel.setSubtitleSize(sz) }, contentPadding = PaddingValues(horizontal = 3.dp), modifier = Modifier.weight(1f), shape = RoundedCornerShape(7.dp)) {
                            Text(localizedLabel(sz.label), color = if (state.subtitleStyle.size == sz) WmAccent else WmMuted, fontSize = 11.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtitleBackground.entries.forEach { bg ->
                        OutlinedButton(onClick = { viewModel.setSubtitleBackground(bg) }, contentPadding = PaddingValues(horizontal = 3.dp), modifier = Modifier.weight(1f), shape = RoundedCornerShape(7.dp)) {
                            Text(localizedLabel(bg.label), color = if (state.subtitleStyle.background == bg) WmAccent else WmMuted, fontSize = 11.sp)
                        }
                    }
                }
                SubtitleColorPicker(state.subtitleStyle.color, viewModel::setSubtitleColor)
                SubtitleSyncControls(state, viewModel)
                Button(onClick = onPickSubtitleFile, colors = ButtonDefaults.buttonColors(containerColor = WmAccent), shape = RoundedCornerShape(7.dp)) {
                    Text(appText(R.string.ui_choose_subtitle_file), fontSize = 11.sp)
                }
            }
            "audio" -> {
                Text(appText(R.string.ui_volume_boost_nvolume_normalization, boost.label, normalize.label), color = WmMuted, fontSize = 12.sp)
                SettingToggleRow(appText(R.string.ui_volume_boost_6_db), state.playbackLabs.audioBoost) { value ->
                    viewModel.updatePlaybackLabs { it.copy(audioBoost = value) }
                }
                SettingToggleRow(appText(R.string.ui_volume_normalization), state.playbackLabs.audioNormalize) { value ->
                    viewModel.updatePlaybackLabs { it.copy(audioNormalize = value) }
                }
                val aud = state.audioPassthrough
                Text(appText(R.string.ui_detected_audio, spatialAudioBadge ?: appText(R.string.ui_standard_audio)), color = WmInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.ui_hdmi_dolby_atmos_passthrough), color = WmInk, fontSize = 12.sp)
                    Switch(checked = aud.hdmiAtmos, onCheckedChange = { viewModel.updateAudioPassthrough(aud.copy(hdmiAtmos = it)) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.ui_hdmi_dts_passthrough), color = WmInk, fontSize = 12.sp)
                    Switch(checked = aud.hdmiDts, onCheckedChange = { viewModel.updateAudioPassthrough(aud.copy(hdmiDts = it)) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("HDMI TrueHD / E-AC-3", color = WmInk, fontSize = 12.sp)
                    Switch(checked = aud.hdmiTrueHd, onCheckedChange = { viewModel.updateAudioPassthrough(aud.copy(hdmiTrueHd = it, hdmiEac3 = it)) })
                }
            }
            else -> {
                if (pipSupported) TextButton(onClick = enterPip, enabled = pipReady) { Text(appText(R.string.ui_picture_in_picture_pip)) }
                TextButton(onClick = showMirroring) { Text(appText(R.string.ui_cast_or_mirror)) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.ui_aspect_ratio_3, localizedLabel(state.resizeOption.label)), color = WmInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { viewModel.cycleResizeOption() }, shape = RoundedCornerShape(7.dp)) {
                        Text(appText(R.string.ui_switch), color = WmAccent, fontSize = 11.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.ui_playback_speed_3, state.playbackSpeed), color = WmInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { viewModel.cyclePlaybackSpeed() }, shape = RoundedCornerShape(7.dp)) {
                        Text(appText(R.string.ui_change_speed), color = WmAccent, fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        val on = state.seekStepSec == sec
                        OutlinedButton(
                            onClick = { viewModel.updateExtraSettings(state.allowCellularNetwork, state.cacheSizeMb, sec) },
                            contentPadding = PaddingValues(horizontal = 3.dp), modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Text(appText(R.string.ui_s, sec), color = if (on) WmAccent else WmMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun detectSpatialAudioFromName(fileName: String): String? {
    val lower = fileName.lowercase()
    return when {
        lower.contains("atmos") -> "DOLBY ATMOS"
        lower.contains("dts:x") || lower.contains("dts-x") || lower.contains("dtsx") -> "DTS:X"
        lower.contains("dts-hd") || lower.contains("dtshd") -> "DTS-HD"
        lower.split('.', '_', ' ', '-', '[', ']', '(', ')').contains("dts") -> "DTS"
        else -> null
    }
}

@OptIn(UnstableApi::class)
private fun detectSpatialAudioBadge(tracks: Tracks, fileName: String): String? {
    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val selectedFirst = audioGroups.sortedByDescending { it.isSelected }
    val lowerName = fileName.lowercase()
    for (group in selectedFirst) {
        for (i in 0 until group.length) {
            if (group.isSelected && !group.isTrackSelected(i)) continue
            val fmt = group.getTrackFormat(i)
            val mime = fmt.sampleMimeType.orEmpty().lowercase()
            val codecs = fmt.codecs.orEmpty().lowercase()
            val label = fmt.label.orEmpty().lowercase()
            val chSuffix = when (fmt.channelCount) {
                8 -> " 7.1"
                6 -> " 5.1"
                else -> ""
            }
            return when {
                mime == MimeTypes.AUDIO_E_AC3_JOC ||
                    codecs.contains("ec+3") ||
                    codecs.contains("joc") ||
                    label.contains("atmos") ||
                    ((mime == MimeTypes.AUDIO_TRUEHD || mime == MimeTypes.AUDIO_E_AC3) && lowerName.contains("atmos")) ->
                    "DOLBY ATMOS"
                mime == MimeTypes.AUDIO_DTS_X || codecs.contains("dtsx") || label.contains("dts:x") || label.contains("dts-x") ->
                    "DTS:X"
                mime == MimeTypes.AUDIO_DTS_HD || codecs.contains("dtshd") || label.contains("dts-hd") ->
                    "DTS-HD$chSuffix"
                mime == MimeTypes.AUDIO_DTS || mime == MimeTypes.AUDIO_DTS_EXPRESS || codecs.contains("dts") || label.contains("dts") ->
                    "DTS$chSuffix"
                mime == MimeTypes.AUDIO_TRUEHD -> "DOLBY TRUEHD$chSuffix"
                mime == MimeTypes.AUDIO_E_AC3 -> "DD+$chSuffix"
                mime == MimeTypes.AUDIO_AC3 -> "DOLBY DIGITAL$chSuffix"
                mime == MimeTypes.AUDIO_AAC -> "AAC$chSuffix"
                mime == MimeTypes.AUDIO_FLAC -> "FLAC$chSuffix"
                mime == MimeTypes.AUDIO_VORBIS -> "Vorbis$chSuffix"
                mime == MimeTypes.AUDIO_ALAC -> "ALAC$chSuffix"
                mime == MimeTypes.AUDIO_OPUS -> "OPUS$chSuffix"
                mime == MimeTypes.AUDIO_MPEG -> "MP3"
                mime.startsWith("audio/raw") -> "PCM$chSuffix"
                mime.startsWith("audio/") -> mime.substringAfter("audio/").uppercase() + chSuffix
                else -> detectSpatialAudioFromName(fileName)
            }
        }
    }
    return detectSpatialAudioFromName(fileName)
}

@Composable
private fun SubtitleSheetCard(
    player: Player,
    state: WatchmongUiState,
    activeTab: String,
    onSelectTab: (String) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onClose: () -> Unit = {},
    viewModel: WatchmongViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidPopup(WmBg2, RoundedCornerShape(12.dp), WmLine)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.ui_subtitle_settings_and_search), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black)
            TextButton(onClick = onClose) { Text(appText(R.string.ui_close), color = WmMuted, fontSize = 12.sp) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.ui_show_subtitles), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Switch(checked = state.subtitleStyle.enabled, onCheckedChange = { viewModel.toggleSubtitlesEnabled() })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.ui_size), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row {
                SubtitleSize.entries.forEach { sz ->
                    TextButton(onClick = { viewModel.setSubtitleSize(sz) }) {
                        Text(localizedLabel(sz.label), color = if (state.subtitleStyle.size == sz) WmAccent else WmMuted, fontSize = 12.sp)
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.ui_background), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row {
                SubtitleBackground.entries.forEach { bg ->
                    TextButton(onClick = { viewModel.setSubtitleBackground(bg) }) {
                        Text(localizedLabel(bg.label), color = if (state.subtitleStyle.background == bg) WmAccent else WmMuted, fontSize = 12.sp)
                    }
                }
            }
        }
        EmbeddedSubtitleTracks(player) { if (!state.subtitleStyle.enabled) viewModel.toggleSubtitlesEnabled() }
        SubtitleColorPicker(state.subtitleStyle.color, viewModel::setSubtitleColor)
        SubtitleSyncControls(state, viewModel)
        HorizontalDivider(color = WmLine)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSelectTab("inner") },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (activeTab == "inner") WmSurface else WmBg2),
                shape = RoundedCornerShape(8.dp)
            ) { Text(appText(R.string.ui_find_on_device), color = if (activeTab == "inner") WmInk else WmMuted, fontSize = 12.sp) }
            Button(
                onClick = { onSelectTab("open") },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (activeTab == "open") WmSurface else WmBg2),
                shape = RoundedCornerShape(8.dp)
            ) { Text("OpenSubtitles", color = if (activeTab == "open") WmAccent else WmMuted, fontSize = 12.sp) }
        }

        if (activeTab == "inner") {
            OutlinedButton(onClick = onPickSubtitleFile, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Text(appText(R.string.ui_choose_a_subtitle_file_srt_smi), color = WmInk, fontSize = 12.sp)
            }
            state.localSubtitles.forEach { t ->
                SubRow(t, false, if (t.isApplied) appText(R.string.ui_active) else appText(R.string.ui_apply)) { viewModel.applyLocalOrNetworkSubtitle(t) }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(appText(R.string.ui_language), color = WmMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                listOf("ko" to appText(R.string.ui_korean), "ko,en" to appText(R.string.ui_korean_english), "en" to appText(R.string.ui_english), "all" to "전체").forEach { (code, label) ->
                    val on = state.subtitleLanguage == code
                    OutlinedButton(onClick = { viewModel.updateSubtitleLanguage(code) }, shape = RoundedCornerShape(7.dp)) {
                        Text(label, color = if (on) WmAccent else WmMuted, fontSize = 11.sp, fontWeight = if (on) FontWeight.Black else FontWeight.Medium)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.subtitleQuery,
                    onValueChange = viewModel::updateSubtitleQuery,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(appText(R.string.ui_enter_a_movie_or_tv_title), color = WmMuted, fontSize = 12.sp) }
                )
                Button(onClick = { viewModel.searchOpenSubtitles() }, enabled = state.enableOpenSubtitles && !state.isSearchingSubtitles, colors = ButtonDefaults.buttonColors(containerColor = WmAccent), shape = RoundedCornerShape(8.dp)) {
                    Text(if (state.isSearchingSubtitles) appText(R.string.ui_searching_2) else appText(R.string.ui_search))
                }
            }
            state.subtitleStatusMessage?.let { Text(localizedStatus(it), color = WmMuted, fontSize = 12.sp) }
            if (state.isSearchingSubtitles) CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(appText(R.string.ui_search_by_title_id_or_name_language_and), color = WmMuted, fontSize = 11.sp)
            if (state.openSubtitlesResults.isNotEmpty()) {
                Text(
                    text = appText(R.string.ui_results_scroll_to_select, state.openSubtitlesResults.size),
                    color = WmAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.openSubtitlesResults.forEach { t ->
                    val busy = state.isDownloadingSubtitleId == t.openSubtitlesFileId
                    SubRow(t, busy, when { t.isApplied -> appText(R.string.ui_applied); busy -> appText(R.string.ui_downloading); else -> appText(R.string.ui_download) }) {
                        viewModel.downloadAndApplyOpenSubtitle(t)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubRow(track: SubtitleTrack, busy: Boolean, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().liquidSurface(WmSurface, RoundedCornerShape(8.dp)).padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(track.displayName, color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text("${track.sourceLabel} · ${track.language}", color = WmMuted, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onClick, enabled = !busy && !track.isApplied, shape = RoundedCornerShape(7.dp)) {
            Text(label, color = if (track.isApplied) Color(0xFF7FE0AC) else WmInk, fontSize = 12.sp)
        }
    }
}


@OptIn(UnstableApi::class)
private fun telemetryCodecToken(mimeType: String?): String? {
    val m = mimeType?.lowercase() ?: return null
    return when {
        m == MimeTypes.VIDEO_H265 -> "hevc"
        m == MimeTypes.VIDEO_H264 -> "h264"
        m == MimeTypes.VIDEO_AV1 -> "av1"
        m == MimeTypes.VIDEO_VP9 -> "vp9"
        m == MimeTypes.VIDEO_VP8 -> "vp8"
        m == MimeTypes.VIDEO_DOLBY_VISION -> "dolby_vision"
        m == MimeTypes.VIDEO_MPEG2 -> "mpeg2"
        m == MimeTypes.VIDEO_MP4V -> "mpeg4"
        m == MimeTypes.AUDIO_E_AC3_JOC -> "dolby_atmos"
        m == MimeTypes.AUDIO_E_AC3 -> "eac3"
        m == MimeTypes.AUDIO_AC3 -> "ac3"
        m == MimeTypes.AUDIO_TRUEHD -> "truehd"
        m == MimeTypes.AUDIO_DTS_HD -> "dts_hd"
        m == MimeTypes.AUDIO_DTS -> "dts"
        m == MimeTypes.AUDIO_AAC -> "aac"
        m == MimeTypes.AUDIO_FLAC -> "flac"
        m == MimeTypes.AUDIO_OPUS -> "opus"
        m == MimeTypes.AUDIO_MPEG -> "mp3"
        else -> m.substringAfter('/').take(24)
    }
}

@OptIn(UnstableApi::class)
private fun telemetryHdrToken(format: Format?): String? {
    if (format == null) return null
    val mime = format.sampleMimeType?.lowercase().orEmpty()
    val codecs = format.codecs?.lowercase().orEmpty()
    val transfer = format.colorInfo?.colorTransfer
    return when {
        mime == MimeTypes.VIDEO_DOLBY_VISION || codecs.startsWith("dvhe") || codecs.startsWith("dvh1") -> "dolby_vision"
        codecs.contains("hdr10+") || codecs.contains("2094") -> "hdr10_plus"
        transfer == C.COLOR_TRANSFER_ST2084 -> "hdr10"
        transfer == C.COLOR_TRANSFER_HLG -> "hlg"
        else -> "sdr"
    }
}

private fun telemetrySourceToken(uri: String): String {
    val lower = uri.lowercase()
    return when {
        lower.startsWith("smb://") -> "smb"
        lower.startsWith("ftps://") -> "ftps"
        lower.startsWith("ftp://") -> "ftp"
        lower.startsWith("sftp://") -> "sftp"
        lower.startsWith("webdavs://") -> "webdavs"
        lower.startsWith("webdav://") -> "webdav"
        lower.startsWith("http://") || lower.startsWith("https://") -> "http"
        else -> "local"
    }
}
