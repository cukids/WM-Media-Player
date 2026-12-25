package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedLabel
import android.content.Context
import android.media.MediaFormat
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import java.io.IOException

@OptIn(UnstableApi::class)
internal fun Format.hdrDisplayType(): Int? = when {
    sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION
    colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> Display.HdrCapabilities.HDR_TYPE_HLG
    colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> Display.HdrCapabilities.HDR_TYPE_HDR10
    else -> null
}

@OptIn(UnstableApi::class)
internal class PlaybackRenderersFactory(context: Context, private val preferHdr: Boolean) :
    DefaultRenderersFactory(context) {
    override fun getCodecAdapterFactory(): MediaCodecAdapter.Factory {
        val delegate = super.getCodecAdapterFactory()
        if (preferHdr || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return delegate
        return MediaCodecAdapter.Factory { configuration ->
            val format = configuration.format
            if (format.hdrDisplayType() == null && !ColorInfo.isTransferHdr(format.colorInfo)) {
                delegate.createAdapter(configuration)
            } else {
                val requestKey = MediaFormat.KEY_COLOR_TRANSFER_REQUEST
                configuration.mediaFormat.setInteger(requestKey, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                try {
                    delegate.createAdapter(configuration)
                } catch (_: IllegalArgumentException) {
                    configuration.mediaFormat.removeKey(requestKey)
                    delegate.createAdapter(configuration)
                } catch (_: IOException) {
                    configuration.mediaFormat.removeKey(requestKey)
                    delegate.createAdapter(configuration)
                }
            }
        }
    }
}

internal enum class AudioAdjustmentStatus(private val originalLabel: String) {
    OFF("꺼짐"), PREPARING("준비 중"), ACTIVE("적용 중"), UNAVAILABLE("현재 오디오 출력에서 지원하지 않음");

    val label: String get() = localizedLabel(originalLabel)

}

internal class PlaybackAudioAdjustments(
    sessionId: Int,
    boost: Boolean,
    normalize: Boolean,
    channelCount: Int
) : AutoCloseable {
    private val normalization = if (normalize && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { createDynamics(sessionId, channelCount, boost) }.getOrNull()
    } else null
    private val amplifier = if (boost && !normalize) runCatching {
        LoudnessEnhancer(sessionId).apply {
            try {
                setTargetGain(600)
                check(setEnabled(true) == android.media.audiofx.AudioEffect.SUCCESS)
            } catch (error: Exception) {
                release()
                throw error
            }
        }
    }.getOrNull() else null

    val boostApplied = boost && (normalization != null || amplifier != null)
    val normalizationApplied = normalization != null

    override fun close() {
        normalization?.release()
        amplifier?.release()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDynamics(sessionId: Int, channels: Int, boost: Boolean): DynamicsProcessing {
        val compressor = DynamicsProcessing.Mbc(true, true, 1).apply {
            setBand(0, DynamicsProcessing.MbcBand(
                true, 20_000f, 12f, 220f, 2f, -16f, 6f, -80f, 1f, 0f, if (boost) 6f else 0f
            ))
        }
        val limiter = DynamicsProcessing.Limiter(true, true, 0, 1f, 150f, 20f, -2f, 0f)
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
            channels.coerceIn(1, 8),
            false, 0,
            true, 1,
            false, 0,
            true
        ).setMbcAllChannelsTo(compressor)
            .setLimiterAllChannelsTo(limiter)
            .setInputGainAllChannelsTo(0f)
            .build()
        return DynamicsProcessing(0, sessionId, config).apply {
            try {
                check(setEnabled(true) == android.media.audiofx.AudioEffect.SUCCESS)
            } catch (error: Exception) {
                release()
                throw error
            }
        }
    }
}
