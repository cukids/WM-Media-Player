package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.domain.model.SubtitleColor
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos

private enum class GuideStep(val titleId: Int, val instructionId: Int, val illustrationId: Int) {
    LIBRARY(R.string.ui_add_videos_to_your_library, R.string.ui_choose_add_video_folder_in_settings_for_a, R.string.ui_example_showing_how_to_add_a_video_folder),
    PLAY(R.string.ui_tap_the_video_for_playback_controls, R.string.ui_tap_once_to_show_the_controls_use_the, R.string.ui_playback_controls_and_progress_bar_after_tapping_a),
    SERIES(R.string.ui_choose_an_episode, R.string.ui_during_a_tv_series_tap_episodes_on_the, R.string.ui_season_and_episode_list_opening_from_the_right),
    NEXT(R.string.ui_continue_with_the_next_episode, R.string.ui_turn_on_automatically_play_the_next_episode_in, R.string.ui_playback_setting_and_the_transition_from_episode_1),
    MOMENT(R.string.ui_save_a_scene_to_watch_again, R.string.ui_turn_on_moments_in_labs_and_tap_the, R.string.ui_moments_setting_scissors_button_and_selected_range),
    SHARE(R.string.ui_open_from_your_gallery, R.string.ui_share_a_video_from_gallery_or_use_open, R.string.ui_choosing_the_player_from_the_share_sheet),
    SWIPE(R.string.ui_swipe_along_either_side, R.string.ui_on_supported_videos_swipe_the_left_side_to, R.string.ui_a_finger_moving_along_the_sides_of_the),
    ZOOM(R.string.ui_pinch_to_zoom, R.string.ui_pinch_in_or_out_to_change_the_zoom, R.string.ui_zooming_with_two_fingers),
    PIP(R.string.ui_keep_watching_in_a_small_window, R.string.ui_tap_pip_at_the_bottom_right_on_a, R.string.ui_pip_button_and_video_moving_into_a_small)
}

@Composable
internal fun PlayerTutorial(momentsEnabled: Boolean, onFinish: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val steps = GuideStep.entries
    val resolver = LocalContext.current.contentResolver
    val scale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    Dialog(onDismissRequest = onFinish, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), contentAlignment = Alignment.Center) {
            val wide = maxWidth > maxHeight && maxWidth >= 520.dp
            Surface(Modifier.widthIn(max = 640.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(appText(R.string.ui_tutorial, page + 1, steps.size), Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = onFinish) { Text(appText(R.string.ui_skip)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(steps.size) { index ->
                            Spacer(Modifier.weight(1f).height(3.dp).background(
                                if (index <= page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(50)))
                        }
                    }
                    AnimatedContent(targetState = page, modifier = Modifier.weight(1f, fill = false),
                        transitionSpec = { fadeIn(tween(if (scale > 0f) 180 else 0)) togetherWith
                            fadeOut(tween(if (scale > 0f) 100 else 0)) }, label = appText(R.string.ui_tutorial_step)) { index ->
                        val step = steps[index]
                        if (wide) {
                            Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                GuideArt(step, scale > 0f, momentsEnabled, Modifier.weight(1.12f))
                                GuideCopy(step, Modifier.weight(1f))
                            }
                        } else {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                GuideArt(step, scale > 0f, momentsEnabled, Modifier.fillMaxWidth())
                                GuideCopy(step, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (page > 0) TextButton(onClick = { page-- }) { Text(appText(R.string.ui_previous)) } else Spacer(Modifier.size(1.dp))
                        Button(onClick = { if (page == steps.lastIndex) onFinish() else page++ }) {
                            Text(if (page == steps.lastIndex) appText(R.string.ui_get_started) else appText(R.string.ui_next))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideCopy(step: GuideStep, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(appText(step.titleId), style = MaterialTheme.typography.titleLarge)
        Text(if (step == GuideStep.SHARE) appText(step.instructionId).format(stringResource(R.string.app_name)) else appText(step.instructionId), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GuideArt(step: GuideStep, animate: Boolean, momentsEnabled: Boolean, modifier: Modifier) {
    val clock = remember(step) { Animatable(0f) }
    LaunchedEffect(step, animate) {
        if (!animate) return@LaunchedEffect
        while (isActive) {
            clock.snapTo(0f)
            clock.animateTo(1f, tween(2400, easing = LinearEasing))
            delay(500)
        }
    }
    val fraction = { if (animate) clock.value else .65f }
    val library = step == GuideStep.LIBRARY
    BoxWithConstraints(modifier.aspectRatio(if (library) 374f / 199f else 1086f / 498f)
        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF101216))
        .semantics { contentDescription = appText(step.illustrationId) }) {
        fun rise(): Float = ((fraction() - .23f) / .42f).coerceIn(0f, 1f)
        val base = when (step) {
            GuideStep.LIBRARY, GuideStep.PIP -> R.drawable.tutorial_library
            else -> R.drawable.tutorial_video
        }
        Image(painterResource(base), null, Modifier.fillMaxSize().graphicsLayer {
            if (step == GuideStep.ZOOM) {
                val zoom = 1f + .4f * wave(fraction())
                scaleX = zoom
                scaleY = zoom
            }
        }, contentScale = ContentScale.Crop)
        if (step == GuideStep.PIP) {
            val dx = maxWidth * .30f
            val dy = maxHeight * .27f
            Image(painterResource(R.drawable.tutorial_video), null, Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1f - .65f * rise(); scaleY = scaleX
                translationX = dx.toPx() * rise(); translationY = dy.toPx() * rise()
            }, contentScale = ContentScale.FillBounds)
        }
        if (step in listOf(GuideStep.PLAY, GuideStep.PIP, GuideStep.SERIES, GuideStep.MOMENT)) {
            MiniControls(step == GuideStep.SERIES, step == GuideStep.MOMENT && momentsEnabled,
                if (step == GuideStep.PIP) 1f-rise() else if(step == GuideStep.PLAY) rise() else 1f)
        }
        if (step == GuideStep.SERIES) {
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.52f)
                .graphicsLayer { translationX = size.width * (1f-rise()) }
                .background(Color(0xF51B2028)).padding(8.dp), verticalArrangement=Arrangement.SpaceEvenly) {
                MiniText(appText(R.string.ui_season_1))
                MiniText(appText(R.string.ui_episode_1_first_meeting))
                MiniText(appText(R.string.ui_now_playing_2), true)
                HorizontalDivider()
                MiniText(appText(R.string.ui_episode_2_a_new_path))
                MiniText(appText(R.string.ui_the_two_set_out_together_again), true)
            }
        }
        if (step == GuideStep.NEXT || step == GuideStep.SHARE || step == GuideStep.MOMENT && !momentsEnabled) {
            Column(Modifier.align(Alignment.Center).fillMaxWidth(.86f).background(Color(0xF51B2028),RoundedCornerShape(10.dp))
                .padding(10.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                if (step == GuideStep.SHARE) {
                    MiniText(appText(R.string.ui_share_video))
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.PlayCircle, null, Modifier.size(20.dp), tint=Color(0xFF56C7BF))
                        MiniText(stringResource(R.string.app_name))
                    }
                } else {
                    MiniText(if(step == GuideStep.NEXT) appText(R.string.ui_playback_settings) else appText(R.string.ui_labs),true)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { MiniText(if(step == GuideStep.NEXT) appText(R.string.ui_play_the_next_episode_automatically) else appText(R.string.ui_moments_trim_video)) }
                        Box(Modifier.size(26.dp,15.dp).background(if(rise()>.5f) Color(0xFFEB5944) else Color.Gray, RoundedCornerShape(20.dp))) {
                            Spacer(Modifier.offset(2.dp+11.dp*rise(),2.dp).size(11.dp).background(Color.White, RoundedCornerShape(50)))
                        }
                    }
                    if (step == GuideStep.NEXT) MiniText(if(rise()>.6f) appText(R.string.ui_season_1_episode_2) else appText(R.string.ui_season_1_episode_1),true)
                }
            }
        }
        if (step == GuideStep.MOMENT && momentsEnabled) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.80f).padding(bottom=6.dp)
                .background(Color(0xF51B2028),RoundedCornerShape(8.dp)).padding(8.dp)) {
                MiniText(appText(R.string.ui_trim_moment))
                Canvas(Modifier.fillMaxWidth().height(15.dp)) {
                    val y = size.height/2
                    drawLine(Color.Gray,Offset(0f,y),Offset(size.width,y),3.dp.toPx())
                    val l = Offset(size.width*.15f,y); val r = Offset(size.width*(.48f+.32f*rise()),y)
                    drawLine(Color(0xFF56C7BF),l,r,4.dp.toPx()); drawCircle(StartGreen,4.dp.toPx(),l); drawCircle(EndRed,4.dp.toPx(),r)
                }
                MiniText(appText(R.string.ui_start_00_15_end_00_45_save_mp4),true)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val t = fraction()
            val cycle = wave(t)
            fun xy(x: Float, y: Float) = Offset(size.width * x, size.height * y)
            when (step) {
                GuideStep.LIBRARY -> touch(xy(.198f,.784f),t)
                GuideStep.PLAY -> touch(xy(.50f,.46f),t, (1f - rise() * .78f))
                GuideStep.SERIES -> if (t < .5f) touch(xy(.86f,.398f),t)
                GuideStep.MOMENT -> if (momentsEnabled && t < .5f) touch(xy(.05f,.398f),t)
                GuideStep.SHARE, GuideStep.NEXT -> Unit
                GuideStep.SWIPE -> listOf(.17f,.83f).forEach { x ->
                    drawLine(Color.Black.copy(alpha=.55f),xy(x,.73f),xy(x,.27f),4.dp.toPx(),StrokeCap.Round)
                    drawLine(Color.White.copy(alpha=.8f),xy(x,.73f),xy(x,.27f),1.5.dp.toPx(),StrokeCap.Round)
                    touch(xy(x,.73f - .46f*cycle),t)
                }
                GuideStep.ZOOM -> {
                    val gap = .08f + .14f * cycle
                    touch(xy(.5f-gap,.56f+.09f*cycle),t)
                    touch(xy(.5f+gap,.44f-.09f*cycle),t)
                }
                GuideStep.PIP -> if (t < .52f || !animate) touch(xy(.95f,.91f), t, if(animate) 1f-rise() else .75f)
            }
        }
    }
}

@Composable
private fun MiniText(value: String, muted: Boolean = false) {
    Text(value, color=if(muted) Color(0xFFBFCBD9) else Color.White, fontSize=11.sp, lineHeight=13.sp, maxLines=2)
}

@Composable
private fun MiniControls(series: Boolean, moments: Boolean, opacity: Float) {
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha=opacity }) {
        val w = maxWidth; val h = maxHeight; val side = minOf(w*.045f,h*.095f)
        @Composable fun glyph(icon: ImageVector,x: Float,y: Float) {
            Icon(icon,null,Modifier.offset(w*x-side/2,h*y-side/2).size(side),tint=Color.White)
        }
        glyph(Icons.Default.ArrowBack,.05f,.103f)
        listOf(TransportIcons.headphones,Icons.Default.Videocam,TransportIcons.captions,TransportIcons.queue,
            Icons.Default.Info,Icons.Default.MoreVert).forEachIndexed { i,icon -> glyph(icon,.64f+i*.062f,.103f) }
        if(series) glyph(Icons.Default.VideoLibrary,.86f,.398f)
        if(moments) glyph(Icons.Default.ContentCut,.05f,.398f)
        glyph(TransportIcons.lock,.05f,.603f); glyph(TransportIcons.sound,.95f,.603f)
        Canvas(Modifier.fillMaxSize()) {
            val y=size.height*.775f
            drawLine(Color.LightGray,Offset(size.width*.09f,y),Offset(size.width*.91f,y),2.dp.toPx())
            drawLine(Color(0xFF368CED),Offset(size.width*.09f,y),Offset(size.width*.38f,y),2.dp.toPx())
            drawCircle(Color.White,3.dp.toPx(),Offset(size.width*.38f,y))
        }
        glyph(Icons.Default.Fullscreen,.05f,.902f); glyph(TransportIcons.ratio,.12f,.902f)
        glyph(TransportIcons.previous,.34f,.902f); glyph(TransportIcons.backStep,.41f,.902f)
        glyph(TransportIcons.play,.50f,.902f); glyph(TransportIcons.forwardStep,.59f,.902f)
        glyph(TransportIcons.next,.67f,.902f); glyph(Icons.Default.PictureInPictureAlt,.95f,.902f)
    }
}

private fun wave(value: Float) = ((1.0 - cos(2.0 * PI * value)) * .5).toFloat()

private fun DrawScope.touch(center: Offset, time: Float, alpha: Float = 1f) {
    val pulse = ((time * 2f) % 1f)
    val radius = size.minDimension * .048f
    drawCircle(Color.Black.copy(alpha=.38f * alpha),radius*1.15f,center)
    drawCircle(Color(0xFF2B72C7).copy(alpha=.88f * alpha),radius,center)
    drawCircle(Color.White.copy(alpha=alpha),radius,center,style=Stroke(1.5.dp.toPx()))
    drawCircle(Color.White.copy(alpha=(1f-pulse)*alpha),radius*(1.15f+pulse*.95f),center,style=Stroke(1.2.dp.toPx()))
}

@Composable
internal fun SubtitleColorPicker(selected: SubtitleColor, onSelect: (SubtitleColor) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(appText(R.string.ui_subtitle_color, localizedLabel(selected.label)), color = WmInk, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            SubtitleColor.entries.forEach { option ->
                Box(Modifier.weight(1f).height(48.dp)
                    .selectable(option == selected, role = Role.RadioButton) { onSelect(option) }
                    .semantics { contentDescription = appText(R.string.ui_subtitle_color_2, localizedLabel(option.label)) },
                    contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(26.dp)) {
                        drawCircle(Color(0xFF6D7582))
                        drawCircle(Color(option.argb ?: 0xFF475060.toInt()), size.minDimension * .44f)
                        if (option == selected) {
                            drawCircle(if (option == SubtitleColor.ORIGINAL) Color.White else Color(0xFF202328), size.minDimension * .14f)
                        }
                    }
                }
            }
        }
    }
}
