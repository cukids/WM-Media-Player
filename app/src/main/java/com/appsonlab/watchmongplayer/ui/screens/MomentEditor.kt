package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.net.Uri
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MomentRange
import com.appsonlab.watchmongplayer.domain.model.MomentTimeline
import kotlinx.coroutines.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun MomentEditor(player: ExoPlayer, media: MediaItem, duration: Long, origin: Long,
    factory: DataSource.Factory, onSaved: suspend (MomentRange, Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val source = remember(media.uri) { Uri.parse(media.uri) }
    val wasPlaying = rememberSaveable { player.playWhenReady }
    var scene by rememberSaveable(source.toString(), stateSaver = listSaver(
        save = { listOf(it.duration,it.first,it.range.startMs,it.range.endMs) },
        restore = { MomentTimeline(it[0],it[1],MomentRange(it[2],it[3])) }
    )) { mutableStateOf(MomentTimeline.open(origin,duration)) }
    var position by remember { mutableLongStateOf(scene.range.startMs) }
    var preview by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmCancel by remember { mutableStateOf(false) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var pickerResult by remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        pickerResult?.complete(uri)
    }
    val scope = rememberCoroutineScope()
    fun seek(ms: Long) {
        preview = false
        player.pause()
        position = ms
        if (player.currentPosition != ms) player.seekTo(ms)
    }
    fun play(fromStart: Boolean) {
        if (!fromStart && preview) { seek(player.currentPosition); return }
        val pos = player.currentPosition
        if (fromStart || pos !in scene.range.startMs until scene.range.endMs-80) {
            player.seekTo(scene.range.startMs)
            position = scene.range.startMs
        }
        preview = true
        player.play()
    }
    fun close() {
        player.seekTo(origin)
        player.playWhenReady = wasPlaying && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onClose()
    }
    fun back() { if (saving) confirmCancel = true else close() }
    BackHandler(onBack = ::back)
    DisposableEffect(player, lifecycle) {
        val previousSeek = player.seekParameters
        player.setSeekParameters(SeekParameters.EXACT)
        seek(scene.range.startMs)
        val observer = LifecycleEventObserver { _,event ->
            if (event == Lifecycle.Event.ON_STOP) { player.pause(); preview = false }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.setSeekParameters(previousSeek)
        }
    }
    LaunchedEffect(preview) {
        if (!preview) return@LaunchedEffect
        while (isActive) {
            val ms = player.currentPosition
            if (ms >= scene.range.endMs || player.playbackState == ExoPlayer.STATE_ENDED || player.playerError != null) {
                seek(scene.range.endMs-1)
                break
            }
            position = ms
            delay(20)
        }
    }
    fun save() {
        if (saving) return
        seek(player.currentPosition)
        saving = true
        percent = null
        error = null
        val selected = scene.range
        exportJob = scope.launch {
            try {
                val uri = exportMoment(context,source,duration,selected,media.libraryTitle,factory,{ percent = it }) { name ->
                    val result = CompletableDeferred<Uri?>()
                    pickerResult = result
                    try { picker.launch(name); result.await() } finally { pickerResult = null }
                }
                if (uri != null) { onSaved(selected, uri); close() }
            } catch (e: CancellationException) { throw e }
            catch (e: androidx.media3.transformer.ExportException) {
                error = appText(R.string.ui_couldn_t_export_this_range_to_mp4_check, e.errorCode)
            } catch (_: LinkageError) {
                error = appText(R.string.ui_this_device_can_t_start_the_video_converter)
            } catch (_: Exception) { error = appText(R.string.ui_couldn_t_save_check_the_source_connection_and) }
            finally { saving = false; confirmCancel = false }
        }
    }

    val bg = Brush.verticalGradient(listOf(Color(0xFF08080B),Color(0xFF15131B),Color(0xFF282430)))
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).displayCutoutPadding().systemBarsPadding()) {
        val wide = maxWidth >= 560.dp || maxWidth >= maxHeight * 1.18f
        val compact = maxHeight < 400.dp
        val margin = if(wide) maxWidth * .045f else 14.dp
        Column(Modifier.fillMaxSize().padding(horizontal=margin, vertical=if(compact) 2.dp else 8.dp)) {
            Box(Modifier.fillMaxWidth().height(if(compact) 42.dp else 54.dp)) {
                IconButton(onClick=::back,modifier=Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(R.string.ui_back), tint=Color.White)
                }
                Text(appText(R.string.ui_trim_moment),Modifier.align(Alignment.Center),color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Bold)
                Button(onClick=::save,enabled=!saving,modifier=Modifier.align(Alignment.CenterEnd),
                    shape=RoundedCornerShape(6.dp),contentPadding=PaddingValues(horizontal=15.dp,vertical=0.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFAF8FC),contentColor=Color(0xFF201E26))) {
                    Text(if(!saving) appText(R.string.ui_save) else percent?.let { "$it%" } ?: appText(R.string.ui_saving),maxLines=1)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center) {
                val controls = if (compact) 32.dp else 42.dp
                val frameWidth = minOf(maxWidth * (if(wide) .54f else 1f),
                    (maxHeight - (if(wide) 6.dp else 64.dp)).coerceAtLeast(1.dp) * (4f/3f))
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Column(Modifier.width(frameWidth).border(1.dp,Color(0xFFAFAAB5)).padding(1.dp)) {
                        AndroidView(factory={ ctx -> PlayerView(ctx).apply {
                            useController=false
                            resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT
                            subtitleView?.visibility = View.GONE
                            keepScreenOn=true
                            this.player=player
                        } },update={ if(it.player!==player) it.player=player },
                            onRelease={ it.player=null },
                            modifier=Modifier.fillMaxWidth().height((frameWidth * .75f - controls).coerceAtLeast(1.dp)).background(Color.Black))
                        Row(Modifier.fillMaxWidth().height(controls).background(Color(0xFF211F28)),
                            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            IconButton(onClick={ play(false) },enabled=!saving) {
                                Icon(if(preview) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    if(preview) appText(R.string.ui_pause_preview) else appText(R.string.ui_play_selection),tint=Color.White)
                            }
                            IconButton(onClick={ play(true) },enabled=!saving) {
                                Icon(Icons.Default.Replay,appText(R.string.ui_replay_selection),tint=Color.White)
                            }
                        }
                    }
                    if (!wide) Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        MomentClock(appText(R.string.ui_start),scene.range.startMs,StartGreen)
                        MomentClock(appText(R.string.ui_end),scene.range.endMs,EndRed)
                    }
                }
                if (wide) {
                    Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(.22f), contentAlignment=Alignment.Center) {
                        MomentClock(appText(R.string.ui_start),scene.range.startMs,StartGreen)
                    }
                    Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.22f), contentAlignment=Alignment.Center) {
                        MomentClock(appText(R.string.ui_end),scene.range.endMs,EndRed)
                    }
                }
            }
            Text(momentTime(scene.range.endMs-scene.range.startMs).padStart(5,'0'),
                Modifier.align(Alignment.CenterHorizontally),color=Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp)
            MomentFilmstrip(source,factory,media.sizeBytes,scene,position,!saving) { next, ms -> scene=next; seek(ms) }
            Spacer(Modifier.height(if(compact) 4.dp else 14.dp))
        }
    }
    if (error != null) AlertDialog(onDismissRequest={ error=null },title={Text(appText(R.string.ui_save_moment))},text={Text(error.orEmpty())},
        confirmButton={TextButton(onClick={error=null}) { Text(appText(R.string.ui_ok)) }})
    if (confirmCancel) AlertDialog(onDismissRequest={confirmCancel=false}, title={Text(appText(R.string.ui_stop_saving))},
        confirmButton={TextButton(onClick={ exportJob?.cancel(); confirmCancel=false }) { Text(appText(R.string.ui_stop_saving_2)) }},
        dismissButton={TextButton(onClick={confirmCancel=false}) { Text(appText(R.string.ui_continue_saving)) }})
}

@Composable
private fun MomentClock(label: String, ms: Long, tint: Color) {
    Column(horizontalAlignment=Alignment.CenterHorizontally) {
        Text(label,color=tint,fontSize=14.sp,fontWeight=FontWeight.Bold)
        Text(momentTime(ms).padStart(5,'0'),color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1)
    }
}
