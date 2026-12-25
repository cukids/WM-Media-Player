package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.displayLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.playbackSpeeds
import kotlinx.coroutines.delay
import java.util.Locale

internal fun playbackBadgeTop(height: Dp, headerHit: Dp): Dp =
    maxOf(height * .103f, headerHit / 2) + headerHit / 2 + 4.dp

private val OsdBlue = Color(0xFF2B72C7)

private fun osdTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
    else String.format(Locale.ROOT, "%02d:%02d", seconds/60, seconds%60)
}

/** Places a control by its center within the safe video rectangle. */
@Composable
private fun Anchor(w: Dp, h: Dp, x: Float, y: Float, width: Dp, height: Dp, content: @Composable () -> Unit) {
    val left = (w*x - width/2).coerceIn(0.dp, (w-width).coerceAtLeast(0.dp))
    val top = (h*y - height/2).coerceIn(0.dp, (h-height).coerceAtLeast(0.dp))
    Box(Modifier.absoluteOffset(left, top).size(width, height), contentAlignment = Alignment.Center) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OsdAction(label: String, icon: ImageVector, iconSize: Dp, onClick: () -> Unit,
    enabled: Boolean = true, modifier: Modifier = Modifier, tint: Color = Color.White,
    longLabel: String? = null, longClick: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick,
        onLongClickLabel = longLabel, onLongClick = longClick), contentAlignment=Alignment.Center) {
        Box(modifier, contentAlignment=Alignment.Center) {
            Icon(icon, label, Modifier.size(iconSize), tint = tint.copy(alpha = if (enabled) 1f else .45f))
        }
    }
}

@Composable
private fun SeekTrack(fraction: Float, buffered: Float, enabled: Boolean, scale: Dp,
    onPreview: (Float?) -> Unit, onSeek: (Float) -> Unit, modifier: Modifier) {
    val preview by rememberUpdatedState(onPreview)
    val seek by rememberUpdatedState(onSeek)
    val thumb = scale * 10
    Canvas(modifier.semantics {
        contentDescription = appText(R.string.ui_playback_position)
        progressBarRangeInfo = ProgressBarRangeInfo(fraction,0f..1f)
        if (enabled) setProgress { seek(it.coerceIn(0f,1f)); true } else disabled()
    }.onKeyEvent {
        if (!enabled || it.type != KeyEventType.KeyDown) return@onKeyEvent false
        val step = when(it.key) { Key.DirectionLeft -> -.025f; Key.DirectionRight -> .025f; else -> return@onKeyEvent false }
        seek((fraction + step).coerceIn(0f,1f)); true
    }.focusable(enabled).pointerInput(enabled,thumb) {
        if (!enabled) return@pointerInput
        val radius = thumb.toPx()
        fun progress(x: Float) = ((x-radius)/(size.width-2*radius).coerceAtLeast(1f)).coerceIn(0f,1f)
        awaitEachGesture {
            val down = awaitFirstDown(); down.consume()
            preview(progress(down.position.x))
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (pointer.isConsumed) break
                    val pos = progress(pointer.position.x)
                    pointer.consume()
                    if (!pointer.pressed) { seek(pos); break }
                    preview(pos)
                }
            } finally { preview(null) }
        }
    }) {
        val r = thumb.toPx().coerceAtMost(size.width/2)
        val span = size.width-2*r
        val y = size.height/2
        val weight = (scale*5).toPx()
        fun line(end: Float, color: Color) {
            if (end>0f) drawLine(color, Offset(r,y), Offset(r+span*end,y), weight, StrokeCap.Round)
        }
        line(1f,Color.White.copy(alpha=.33f))
        line(buffered,Color.White.copy(alpha=.88f))
        line(fraction,OsdBlue)
        drawCircle(Color.White,r,Offset(r+span*fraction,y))
    }
}

@Composable
internal fun PlaybackOsd(
    player: Player, title: String, visible: Boolean, locked: Boolean, muted: Boolean, fullscreen: Boolean,
    pipAvailable: Boolean, pipReady: Boolean, speed: Float, ratio: String, seekSeconds: Int,
    previous: (() -> Unit)?, next: (() -> Unit)?, onBack: () -> Unit, onLock: () -> Unit, onMute: () -> Unit,
    onSubtitles: () -> Unit, onQueue: () -> Unit, onSettings: () -> Unit, onPip: () -> Unit,
    onSpeed: (Float) -> Unit, onRatio: () -> Unit, onFullscreen: () -> Unit, onInteract: () -> Unit,
    onHold: (Boolean) -> Unit, onAudio: () -> Unit, onVideo: () -> Unit,
    onEpisodes: (() -> Unit)?, onStory: () -> Unit, onMoment: (() -> Unit)?,
    castConnected: Boolean = false, castDeviceName: String? = null, onCast: () -> Unit = {},
    badges: @Composable () -> Unit
) {
    var dim by rememberSaveable { mutableStateOf(false) }
    if (dim) Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.38f)))
    if (!visible) {
        Box(Modifier.then(if (fullscreen) Modifier.safeDrawingPadding() else Modifier).padding(8.dp)) { badges() }
        return
    }
    var time by remember(player) { mutableLongStateOf(player.currentPosition) }
    var duration by remember(player) { mutableLongStateOf(player.duration) }
    var loaded by remember(player) { mutableLongStateOf(player.bufferedPosition) }
    var playing by remember(player) { mutableStateOf(player.playWhenReady && player.playbackState != Player.STATE_ENDED) }
    var scrubbing by remember(player) { mutableStateOf<Float?>(null) }
    var speeds by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { onHold(false) } }
    LaunchedEffect(player) {
        while (true) {
            time = player.currentPosition; duration = player.duration; loaded = player.bufferedPosition
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            delay(200)
        }
    }
    val seekable = player.isCurrentMediaItemSeekable && duration > 0
    val stepMs = seekSeconds * 1000L
    val shade = Brush.verticalGradient(0f to Color.Black.copy(alpha=.46f), .28f to Color.Transparent,
        .62f to Color.Transparent, 1f to Color.Black.copy(alpha=.56f))
    BoxWithConstraints(Modifier.fillMaxSize().then(if (locked) Modifier else Modifier.background(shade))
        .then(if(fullscreen) Modifier.safeDrawingPadding() else Modifier)) {
        val w = maxWidth
        val h = maxHeight
        val unit = minOf(w / 1086f,h / 498f).coerceIn(.64.dp,1.45.dp)
        val compact = w < 490.dp
        val hit = (unit*54).coerceAtLeast(if(compact) 32.dp else 44.dp)
        val topHit = hit.coerceAtMost(w * if (compact) .084f else .095f)
        Box(Modifier.absoluteOffset(8.dp, if (locked) 8.dp else playbackBadgeTop(h, topHit))) { badges() }
        val side = (unit*49).coerceAtLeast(28.dp)
        val sideTile = Modifier.size(side).background(Color.Black.copy(alpha=.55f),RoundedCornerShape(unit*10))
        val caption = (unit.value*17).coerceIn(10f,24f).sp
        val sideX = if(compact) .065f else .047f
        val right = 1f-sideX
        val lockTile = if (locked) sideTile.border(1.5.dp, Color(0xFFE94B2C), RoundedCornerShape(unit * 10)) else sideTile
        Anchor(w,h,sideX,.603f,hit,hit) {
            OsdAction(if(locked) appText(R.string.ui_unlock_controls) else appText(R.string.ui_lock_controls),if(locked) Icons.Default.LockOpen else TransportIcons.lock,
                unit*26,onLock,modifier=lockTile)
        }
        if(locked) return@BoxWithConstraints
        Anchor(w,h,sideX,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_back),Icons.Default.ArrowBack,unit*25,onBack) }
        val topGap = maxOf((topHit + 1.dp) / w, if (compact) .085f else .056f)
        val firstTop = right - 6f * topGap
        val start = w*sideX + topHit/2
        val titleWidth = (w*firstTop - topHit/2 - start - 4.dp).coerceAtLeast(1.dp)
        Anchor(w,h,(start+titleWidth/2)/w,.103f,titleWidth,topHit) {
            Text(title,Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if(fullscreen) appText(R.string.ui_exit_full_screen) else appText(R.string.ui_full_screen), onClick = onFullscreen)
                .semantics { contentDescription = if(fullscreen) appText(R.string.ui_exit_full_screen) else appText(R.string.ui_full_screen) },color=Color.White,fontSize=(unit.value*21).coerceIn(12f,28f).sp,
                fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        val castLabel = castDeviceName?.let { "${appText(R.string.ui_wireless_cast_title)} · $it" } ?: appText(R.string.ui_wireless_cast_title)
        Anchor(w,h,firstTop,.103f,topHit,topHit) {
            OsdAction(
                label = castLabel,
                icon = if (castConnected) Icons.Default.CastConnected else Icons.Default.Cast,
                iconSize = unit * 28,
                onClick = { onCast(); onInteract() },
                tint = if (castConnected) Color(0xFFE94B2C) else Color.White
            )
        }
        Anchor(w,h,firstTop+topGap,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_audio_settings),TransportIcons.headphones,unit*31,onAudio) }
        Anchor(w,h,firstTop+2*topGap,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_video_settings), Icons.Default.Videocam, unit*31, onVideo) }
        Anchor(w,h,firstTop+3*topGap,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_subtitle_tracks),TransportIcons.captions,unit*31,onSubtitles) }
        Anchor(w,h,firstTop+4*topGap,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_playlist),TransportIcons.queue,unit*32,onQueue) }
        Anchor(w,h,firstTop+5*topGap,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_title_information_and_synopsis), Icons.Default.Info, unit*29, onStory) }
        Anchor(w,h,right,.103f,topHit,topHit) { OsdAction(appText(R.string.ui_more_settings),Icons.Default.MoreVert,unit*30,onSettings) }
        if (onEpisodes != null) {
            Anchor(w,h,right - maxOf((hit + 4.dp) / w, .085f),.398f,hit,hit) { OsdAction(appText(R.string.ui_episodes_2), Icons.Default.VideoLibrary, unit*26, onEpisodes, modifier=sideTile) }
        }
        if (onMoment != null && seekable) {
            Anchor(w,h,sideX,.398f,hit,hit) { OsdAction(appText(R.string.ui_trim_moment), Icons.Default.ContentCut, unit*26, onMoment, modifier=sideTile) }
        }
        Anchor(w,h,right,.398f,hit,hit) { OsdAction(if(dim) appText(R.string.ui_turn_off_night_brightness) else appText(R.string.ui_night_brightness),TransportIcons.moon,
            unit*28,{ dim = !dim; onInteract() },modifier=sideTile) }
        Anchor(w,h,right,.603f,hit,hit) { OsdAction(if(muted) appText(R.string.ui_unmute) else appText(R.string.ui_mute),
            if(muted) TransportIcons.mute else TransportIcons.sound,unit*29,{ onMute(); onInteract() },modifier=sideTile) }

        val timeWidth = minOf(w*.14f, maxOf(if(duration>=3600000L || time>=3600000L) 55.dp else 37.dp,unit*62))
        val timeX = maxOf(sideX,(timeWidth/2+2.dp)/w)
        Anchor(w,h,timeX,.775f,timeWidth,hit) {
            Text(osdTime(scrubbing?.let { (it*duration).toLong() } ?: time),color=Color.White,fontSize=caption,maxLines=1)
        }
        Anchor(w,h,1f-timeX,.775f,timeWidth,hit) {
            Text(if(duration>0) osdTime(duration) else "--:--",color=Color.White,fontSize=caption,maxLines=1)
        }
        val inset = maxOf(w*.082f, w*timeX + timeWidth/2)
        val seekHeight = hit.coerceAtMost(h*.16f)
        SeekTrack(scrubbing ?: (time.toDouble()/duration.coerceAtLeast(1)).toFloat().coerceIn(0f,1f),
            (loaded.toDouble()/duration.coerceAtLeast(1)).toFloat().coerceIn(0f,1f),seekable,unit,
            onPreview={ scrubbing=it; onHold(it!=null) }, onSeek={
                player.seekTo((duration*it).toLong()); onInteract()
            },modifier=Modifier.absoluteOffset(inset,h*.775f-seekHeight/2).size((w-inset*2).coerceAtLeast(1.dp),seekHeight))
        val rowY = .902f
        val midHit = minOf(hit, w * if(compact) .094f else .062f)
        Anchor(w,h,if(compact) .155f else .118f,rowY,midHit,hit) {
            OsdAction(appText(R.string.ui_aspect_ratio, ratio),TransportIcons.ratio,unit*28,{onRatio();onInteract()},
                longLabel=if(fullscreen) appText(R.string.ui_exit_full_screen) else appText(R.string.ui_full_screen),longClick=onFullscreen)
        }
        Anchor(w,h,sideX,rowY,hit,hit) {
            OsdAction(if (fullscreen) appText(R.string.ui_exit_full_view) else appText(R.string.ui_full_view),
                if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,unit*32,onFullscreen)
        }
        Anchor(w,h,if(compact) .245f else .341f,rowY,midHit,hit) {
            OsdAction(appText(R.string.ui_previous_video),TransportIcons.previous,unit*34,{previous?.invoke()},previous!=null)
        }
        Anchor(w,h,if(compact) .369f else .407f,rowY,midHit,hit) {
            OsdAction(appText(R.string.ui_back_seconds, seekSeconds),TransportIcons.backStep,unit*33,
                {player.seekTo((player.currentPosition-stepMs).coerceAtLeast(0));onInteract()},seekable)
            Text(seekSeconds.toString(),color=Color.White.copy(alpha=if(seekable) 1f else .45f),
                fontSize=(unit.value*12).sp, lineHeight=(unit.value*13).sp, fontWeight=FontWeight.Bold,
                modifier=Modifier.clearAndSetSemantics {})
        }
        val ring = unit*64
        Anchor(w,h,.5f,rowY,ring+2.dp,ring+2.dp) {
            OsdAction(if(playing) appText(R.string.ui_pause) else appText(R.string.ui_play),if(playing) TransportIcons.pause else TransportIcons.play,unit*35,{
                if(playing) player.pause() else { if(player.playbackState==Player.STATE_ENDED) player.seekTo(0);player.play() }
                onInteract()
            },modifier=Modifier.size(ring).border(unit*3,Color.White,CircleShape))
        }
        Anchor(w,h,if(compact) .631f else .592f,rowY,midHit,hit) {
            OsdAction(appText(R.string.ui_forward_seconds, seekSeconds),TransportIcons.forwardStep,unit*33,
                {player.seekTo((player.currentPosition+stepMs).coerceAtMost(duration));onInteract()},seekable)
            Text(seekSeconds.toString(),color=Color.White.copy(alpha=if(seekable) 1f else .45f),
                fontSize=(unit.value*12).sp, lineHeight=(unit.value*13).sp, fontWeight=FontWeight.Bold,
                modifier=Modifier.clearAndSetSemantics {})
        }
        Anchor(w,h,if(compact) .735f else .666f,rowY,midHit,hit) {
            OsdAction(appText(R.string.ui_next_video),TransportIcons.next,unit*34,{next?.invoke()},next!=null)
        }
        Anchor(w,h,if(compact) .845f else .878f,rowY,minOf(w*.105f,hit*1.1f),hit) {
            Box(Modifier.fillMaxSize().clickable(role=Role.Button){speeds=true;onHold(true)}
                .semantics { contentDescription=appText(R.string.ui_playback_speed_2) },contentAlignment=Alignment.Center) {
                Text("${speed}x",color=Color.White,fontSize=(unit.value*21).coerceIn(12f,27f).sp,fontWeight=FontWeight.Bold)
                DropdownMenu(expanded=speeds,onDismissRequest={speeds=false;onHold(false);onInteract()}) {
                    playbackSpeeds.forEach { value -> DropdownMenuItem(text={Text("${value}×")},onClick={
                        onSpeed(value);speeds=false;onHold(false);onInteract()
                    }) }
                }
            }
        }
        Anchor(w,h,right,rowY,topHit,hit) {
            if (pipAvailable) OsdAction(appText(R.string.ui_picture_in_picture_pip),TransportIcons.floating,unit*33,onPip,enabled=pipReady)

        }
    }
}

@Composable
internal fun PlaybackQueue(items: List<MediaItem>, current: String, loadThumbnail: suspend (String) -> android.graphics.Bitmap?, onSelect: (String)->Unit, onClose: ()->Unit) {
    AlertDialog(onDismissRequest=onClose, title={ Text(appText(R.string.ui_playlist)) }, text={
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp), state = androidx.compose.foundation.lazy.rememberLazyListState(
            initialFirstVisibleItemIndex = items.indexOfFirst { it.id == current }.coerceAtLeast(0))) {
            items(items, key={it.id}) { media ->
                Row(Modifier.fillMaxWidth().clickable { onSelect(media.id) }.padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HomeMediaArt(media, loadThumbnail, Modifier.size(50.dp, 70.dp).clip(RoundedCornerShape(6.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(media.seriesEpisode()?.let { "${it.displayLabel} · ${media.libraryTitle}" } ?: media.libraryTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall)
                        Text(media.displaySource, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (media.id == current) Text(appText(R.string.ui_now_playing_2), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }, confirmButton={ TextButton(onClick=onClose){ Text(appText(R.string.ui_close)) } })
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun EmbeddedSubtitleTracks(player: Player, onEnable: () -> Unit) {
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(value: androidx.media3.common.Tracks) { tracks = value }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val groups = tracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }
    if (groups.isEmpty()) return
    Text(appText(R.string.ui_embedded_subtitle_track), style=MaterialTheme.typography.labelLarge)
    for (group in groups) for (index in 0 until group.length) {
        val format = group.getTrackFormat(index)
        val name = format.label ?: format.language ?: appText(R.string.ui_subtitle_track, groups.takeWhile { it != group }.sumOf { it.length } + index + 1)
        TextButton(enabled=group.isTrackSupported(index), onClick={
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT,false)
                .setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup,index)).build()
            onEnable()
        }) { Text((if (group.isTrackSelected(index)) "✓ " else "")+name) }
    }
}
