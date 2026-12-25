package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.media3.common.Player
import kotlin.math.roundToInt

internal fun pipRatio(aspect: Float): Rational = when {
    !aspect.isFinite() || aspect <= 0f -> Rational(16, 9)
    aspect >= 2.39f -> Rational(239, 100)
    aspect <= 1f / 2.39f -> Rational(100, 239)
    else -> Rational((aspect * 10000).roundToInt().coerceIn(4185, 23900), 10000)
}

internal class PlaybackPip(private val activity: ComponentActivity?) {
    val supported = activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true
    var active by mutableStateOf(activity?.isInPictureInPictureMode == true)
        private set
    private var auto = false
    private var ratio = Rational(16, 9)
    private var bounds: Rect? = null
    private val modeListener = Consumer<PictureInPictureModeChangedInfo> { active = it.isInPictureInPictureMode }
    private val leaveListener = Runnable { if (auto && !active) enter(manual = false) }

    fun attach() {
        if (!supported) return
        activity?.addOnPictureInPictureModeChangedListener(modeListener)
        if (Build.VERSION.SDK_INT < 31) activity?.addOnUserLeaveHintListener(leaveListener)
        publish()
    }

    fun detach() {
        if (!supported) return
        activity?.removeOnPictureInPictureModeChangedListener(modeListener)
        if (Build.VERSION.SDK_INT < 31) activity?.removeOnUserLeaveHintListener(leaveListener)
        auto = false
        bounds = null
        publish()
    }

    fun update(autoEnter: Boolean, aspect: Float) {
        val next = pipRatio(aspect)
        if (auto == autoEnter && ratio == next) return
        auto = autoEnter
        ratio = next
        publish()
    }

    fun updateBounds(rect: Rect) {
        if (!supported || active || rect.isEmpty || rect == bounds) return
        bounds = rect
        publish()
    }

    private fun params() = PictureInPictureParams.Builder().apply {
        setAspectRatio(ratio)
        bounds?.let(::setSourceRectHint)
        if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(auto)
    }.build()

    private fun publish() {
        if (!supported || activity == null || activity.isFinishing || activity.isDestroyed) return
        try {
            activity.setPictureInPictureParams(params())
        } catch (_: IllegalStateException) {
            // The activity may already be stopping.
        } catch (_: UnsupportedOperationException) {
            // PiP may be disabled for this user or window.
        }
    }

    fun enter(manual: Boolean = true) {
        if (!supported || activity == null || active || activity.isFinishing || activity.isDestroyed) return
        val entered = try {
            activity.enterPictureInPictureMode(params())
        } catch (_: IllegalStateException) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        }
        if (manual && !entered) {
            Toast.makeText(activity, appText(R.string.ui_couldn_t_open_picture_in_picture_check_this), Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
internal fun rememberPlaybackPip(activity: ComponentActivity?, player: Player, aspect: Float, allowAuto: Boolean): PlaybackPip {
    val pip = remember(activity) { PlaybackPip(activity) }
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    DisposableEffect(pip) { pip.attach(); onDispose { pip.detach() } }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    SideEffect { pip.update(allowAuto && playing, aspect) }
    return pip
}
