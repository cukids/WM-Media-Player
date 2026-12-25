package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.media3.datasource.DataSource
import com.appsonlab.watchmongplayer.domain.model.MomentTimeline
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.roundToLong

internal val StartGreen = Color(0xFF38E996)
internal val EndRed = Color(0xFFFF3F60)

@Composable
internal fun MomentFilmstrip(uri: Uri, factory: DataSource.Factory, sizeBytes: Long, timeline: MomentTimeline, position: Long,
    enabled: Boolean, onEdit: (MomentTimeline, Long) -> Unit) {
    val context = LocalContext.current
    val scene by rememberUpdatedState(timeline)
    val edit by rememberUpdatedState(onEdit)
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        val cap = minOf(23.dp, maxWidth * .07f)
        val track = maxWidth - cap * 2
        val count = (maxWidth.value / 62).toInt().coerceIn(5, 17)
        val frames = remember(uri, count) { mutableStateMapOf<Int, Bitmap>() }
        LaunchedEffect(uri, factory, timeline.first, count, enabled) {
            if (!enabled) return@LaunchedEffect
            delay(200) // Wait for timeline panning to settle before opening the input again.
            frames.clear()
            try {
                readMomentFrames(context, uri, factory, sizeBytes, scene.first, scene.last, count) { index, bitmap ->
                    withContext(Dispatchers.Main.immediate) { frames[index] = bitmap }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                // A source may allow playback and seeking but not hardware thumbnail extraction.
            }
        }
        fun fraction(ms: Long) = ((ms-timeline.first).toDouble()/timeline.width).coerceIn(0.0,1.0).toFloat()
        val left = cap + track * fraction(timeline.range.startMs)
        val right = cap + track * fraction(timeline.range.endMs)
        Row(Modifier.fillMaxSize().padding(vertical=5.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF24252C))) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).fillMaxHeight().border(.5.dp,Color.Black.copy(alpha=.3f))) {
                    frames[i]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale=ContentScale.Crop) }
                }
            }
        }
        Box(Modifier.offset(x=left-cap).width(right-left+cap*2).fillMaxHeight()
            .border(2.dp, Color(0xFFE9E6F0), RoundedCornerShape(7.dp)))
        Box(Modifier.offset(x=cap+track*fraction(position)-1.dp).width(2.dp).fillMaxHeight(.88f)
            .align(Alignment.CenterStart).background(Color.White, RoundedCornerShape(2.dp)))
        listOf(true,false).forEach { start ->
            val ms = if (start) timeline.range.startMs else timeline.range.endMs
            fun set(ms: Long): Boolean {
                if (!enabled) return false
                val next = if (start) scene.moveStart(ms) else scene.moveEnd(ms)
                edit(next, if(start) next.range.startMs else (next.range.endMs-1))
                return true
            }
            Box(Modifier.offset(x=if(start) left-cap else right).width(cap).fillMaxHeight()
                .padding(vertical=3.dp,horizontal=1.dp)
                .background(if(start) StartGreen else EndRed, RoundedCornerShape(5.dp))
                .semantics {
                    contentDescription = if(start) appText(R.string.ui_start_handle) else appText(R.string.ui_end_handle)
                    stateDescription = momentTime(ms)
                    progressBarRangeInfo = ProgressBarRangeInfo(ms.toFloat(), timeline.first.toFloat()..timeline.last.toFloat())
                    setProgress { set(it.roundToLong()) }
                    customActions = listOf(CustomAccessibilityAction(appText(R.string.ui_forward_1_second)) { set(ms+1000) },
                        CustomAccessibilityAction(appText(R.string.ui_back_1_second)) { set(ms-1000) })
                }, contentAlignment=Alignment.Center) {
                Canvas(Modifier.size(14.dp,10.dp)) {
                    val w=size.width; val h=size.height
                    val arrows = Path().apply {
                        moveTo(0f,h*.5f);lineTo(w*.39f,0f);lineTo(w*.39f,h);close()
                        moveTo(w,h*.5f);lineTo(w*.61f,0f);lineTo(w*.61f,h);close()
                    }
                    drawPath(arrows,Color.Black.copy(alpha=.58f))
                }
            }
        }
        if (enabled) Box(Modifier.fillMaxSize().pointerInput(cap, uri) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val base = scene
                val handle = cap.toPx()
                val width = (size.width-2*handle).coerceAtLeast(1f)
                fun x(time: Long) = handle + ((time-base.first).toDouble()/base.width*width).toFloat()
                val x0 = down.position.x
                val startDistance = abs(x0-(x(base.range.startMs)-handle/2))
                val endDistance = abs(x0-(x(base.range.endMs)+handle/2))
                val threshold = maxOf(handle*.7f,16.dp.toPx())
                val target = when {
                    minOf(startDistance,endDistance)>threshold -> 0
                    startDistance<=endDistance -> 1
                    else -> 2
                }
                var moved = false
                do {
                    val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val dx = p.position.x-x0
                    if (abs(dx)>viewConfiguration.touchSlop) moved=true
                    val delta = (dx.toDouble()/width*base.width).roundToLong()
                    when(target) {
                        1 -> base.moveStart(base.range.startMs+delta).let { edit(it,it.range.startMs) }
                        2 -> base.moveEnd(base.range.endMs+delta).let { edit(it,it.range.endMs-1) }
                        else -> if (moved && base.duration>base.width) {
                            base.pan(-delta).let { edit(it,it.range.startMs) }
                        } else {
                            val time = base.first + ((p.position.x-handle).toDouble()/width*base.width).roundToLong()
                            edit(base,time.coerceIn(base.first,base.last-1))
                        }
                    }
                    p.consume()
                } while (p.pressed)
            }
        })
    }
}
