package com.appsonlab.watchmongplayer.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.appsonlab.watchmongplayer.R

internal const val CODEC_LOGO_DISPLAY_MS = 20_000L
internal const val CODEC_LOGO_REPEAT_INTERVAL_MS = 30L * 60L * 1000L

internal sealed class CodecLogoBadge {
    // Resolution
    data object Uhd4k : CodecLogoBadge()

    // HDR / Dynamic Range
    data object DolbyVision : CodecLogoBadge()
    data object Hdr10Plus : CodecLogoBadge()
    data object Hdr10 : CodecLogoBadge()
    data object Hlg : CodecLogoBadge()
    data object HdrGeneric : CodecLogoBadge()

    // Video Codecs
    data object Av1 : CodecLogoBadge()
    data object Hevc : CodecLogoBadge()
    data object Avc : CodecLogoBadge()
    data object Vp9 : CodecLogoBadge()
    data object Vp8 : CodecLogoBadge()
    data object Mpeg2 : CodecLogoBadge()
    data object Mpeg4 : CodecLogoBadge()
    data object Vc1 : CodecLogoBadge()
    data class VideoOther(val label: String) : CodecLogoBadge()

    // Audio Codecs
    data object DolbyAtmos : CodecLogoBadge()
    data object DolbyTrueHd : CodecLogoBadge()
    data object DolbyDigitalPlus : CodecLogoBadge()
    data object DolbyDigital : CodecLogoBadge()
    data object DtsX : CodecLogoBadge()
    data object DtsHdMa : CodecLogoBadge()
    data object Dts : CodecLogoBadge()
    data object Flac : CodecLogoBadge()
    data object Alac : CodecLogoBadge()
    data object Opus : CodecLogoBadge()
    data object Aac : CodecLogoBadge()
    data object Pcm : CodecLogoBadge()
    data object Mp3 : CodecLogoBadge()
    data object Vorbis : CodecLogoBadge()
    data object Ac4 : CodecLogoBadge()
    data class AudioOther(val label: String) : CodecLogoBadge()
}

internal data class PlaybackCodecLogoSet(
    val resolutionBadge: CodecLogoBadge? = null,
    val hdrBadge: CodecLogoBadge? = null,
    val videoBadge: CodecLogoBadge? = null,
    val audioBadge: CodecLogoBadge? = null
) {
    val isEmpty: Boolean
        get() = resolutionBadge == null && hdrBadge == null && videoBadge == null && audioBadge == null
}

internal fun detectResolutionBadgeFromMetadata(
    width: Int?,
    height: Int?,
    fileName: String
): CodecLogoBadge? {
    val w = width ?: 0
    val h = height ?: 0
    if (w >= 3600 || h >= 2160) {
        return CodecLogoBadge.Uhd4k
    }
    val lower = fileName.lowercase()
    val tokens = lower.split('.', '_', ' ', '-', '[', ']', '(', ')').filter { it.isNotBlank() }.toSet()
    if ("4k" in tokens || "2160p" in tokens || "uhd" in tokens || "ultrahd" in tokens || lower.contains("ultra hd")) {
        return CodecLogoBadge.Uhd4k
    }
    return null
}

internal fun detectHdrBadgeFromMetadata(
    mimeType: String?,
    codecs: String?,
    colorTransfer: Int?,
    fileName: String
): CodecLogoBadge? {
    val mime = mimeType.orEmpty().lowercase()
    val c = codecs.orEmpty().lowercase()
    val lower = fileName.lowercase()
    val tokens = lower.split('.', '_', ' ', '-', '[', ']', '(', ')').filter { it.isNotBlank() }.toSet()

    if (mime == MimeTypes.VIDEO_DOLBY_VISION ||
        c.startsWith("dvhe") || c.startsWith("dvh1") || c.startsWith("dav1") || c.startsWith("dva1") ||
        lower.contains("dolby.vision") || lower.contains("dolby vision") ||
        "dovi" in tokens || "dv" in tokens
    ) {
        return CodecLogoBadge.DolbyVision
    }

    if (c.contains("hdr10+") || c.contains("hdr10plus") || c.contains("2094") ||
        lower.contains("hdr10+") || lower.contains("hdr10plus") || "hdr10p" in tokens
    ) {
        return CodecLogoBadge.Hdr10Plus
    }

    if (colorTransfer == C.COLOR_TRANSFER_ST2084 || "hdr10" in tokens) {
        return CodecLogoBadge.Hdr10
    }

    if (colorTransfer == C.COLOR_TRANSFER_HLG || "hlg" in tokens) {
        return CodecLogoBadge.Hlg
    }

    if ("hdr" in tokens) {
        return CodecLogoBadge.HdrGeneric
    }

    return null
}

internal fun detectVideoCodecBadgeFromMetadata(
    mimeType: String?,
    codecs: String?,
    fileName: String
): CodecLogoBadge? {
    val mime = mimeType.orEmpty().lowercase()
    val c = codecs.orEmpty().lowercase()
    val lower = fileName.lowercase()
    val tokens = lower.split('.', '_', ' ', '-', '[', ']', '(', ')').filter { it.isNotBlank() }.toSet()

    return when {
        mime == MimeTypes.VIDEO_AV1 || c.startsWith("av01") || "av1" in tokens -> CodecLogoBadge.Av1
        mime == MimeTypes.VIDEO_H265 || c.startsWith("hvc1") || c.startsWith("hev1") ||
            "hevc" in tokens || "h265" in tokens || "x265" in tokens || lower.contains("h.265") -> CodecLogoBadge.Hevc
        mime == MimeTypes.VIDEO_H264 || c.startsWith("avc1") || c.startsWith("avc3") ||
            "h264" in tokens || "x264" in tokens || "avc" in tokens || lower.contains("h.264") -> CodecLogoBadge.Avc
        mime == MimeTypes.VIDEO_VP9 || c.startsWith("vp09") || "vp9" in tokens -> CodecLogoBadge.Vp9
        mime == MimeTypes.VIDEO_VP8 || "vp8" in tokens -> CodecLogoBadge.Vp8
        mime == MimeTypes.VIDEO_MPEG2 || "mpeg2" in tokens -> CodecLogoBadge.Mpeg2
        mime == MimeTypes.VIDEO_MP4V || "mpeg4" in tokens || "mp4v" in tokens || "xvid" in tokens || "divx" in tokens -> CodecLogoBadge.Mpeg4
        mime == MimeTypes.VIDEO_VC1 || "vc1" in tokens || lower.contains("vc-1") -> CodecLogoBadge.Vc1
        mime == MimeTypes.VIDEO_DOLBY_VISION -> CodecLogoBadge.Hevc
        mime.startsWith("video/") -> CodecLogoBadge.VideoOther(mime.substringAfter("video/").uppercase())
        lower.endsWith(".mp4") || lower.endsWith(".m4v") -> CodecLogoBadge.Mpeg4
        else -> null
    }
}

internal fun detectAudioCodecBadgeFromMetadata(
    mimeType: String?,
    codecs: String?,
    label: String?,
    fileName: String
): CodecLogoBadge? {
    val mime = mimeType.orEmpty().lowercase()
    val c = codecs.orEmpty().lowercase()
    val lbl = label.orEmpty().lowercase()
    val lower = fileName.lowercase()
    val tokens = lower.split('.', '_', ' ', '-', '[', ']', '(', ')').filter { it.isNotBlank() }.toSet()

    return when {
        mime == MimeTypes.AUDIO_E_AC3_JOC || c.contains("ec+3") || c.contains("joc") || lbl.contains("atmos") ||
            ((mime == MimeTypes.AUDIO_TRUEHD || mime == MimeTypes.AUDIO_E_AC3 || mime.isBlank()) && lower.contains("atmos")) ->
            CodecLogoBadge.DolbyAtmos
        mime == MimeTypes.AUDIO_TRUEHD || c.contains("mlpa") || lbl.contains("truehd") || "truehd" in tokens ->
            CodecLogoBadge.DolbyTrueHd
        mime == MimeTypes.AUDIO_E_AC3 || c.startsWith("ec-3") || lbl.contains("dd+") || lbl.contains("eac3") ||
            "eac3" in tokens || "ddp" in tokens || lower.contains("dd+") || lower.contains("ddp5") ->
            CodecLogoBadge.DolbyDigitalPlus
        mime == MimeTypes.AUDIO_AC3 || c.startsWith("ac-3") || lbl.contains("ac3") ||
            "ac3" in tokens || lower.contains("dd5.1") ->
            CodecLogoBadge.DolbyDigital
        mime == MimeTypes.AUDIO_AC4 || c.startsWith("ac-4") || "ac4" in tokens ->
            CodecLogoBadge.Ac4
        mime == MimeTypes.AUDIO_DTS_X || c.contains("dtsx") || lbl.contains("dts:x") || lbl.contains("dts-x") ||
            lower.contains("dts:x") || lower.contains("dts-x") || "dtsx" in tokens ->
            CodecLogoBadge.DtsX
        mime == MimeTypes.AUDIO_DTS_HD || c.contains("dtshd") || lbl.contains("dts-hd") ||
            lower.contains("dts-hd") || "dtshd" in tokens ->
            CodecLogoBadge.DtsHdMa
        mime == MimeTypes.AUDIO_DTS || mime == MimeTypes.AUDIO_DTS_EXPRESS || c.contains("dts") || lbl.contains("dts") ||
            "dts" in tokens ->
            CodecLogoBadge.Dts
        mime == MimeTypes.AUDIO_FLAC || "flac" in tokens -> CodecLogoBadge.Flac
        mime == MimeTypes.AUDIO_ALAC || "alac" in tokens -> CodecLogoBadge.Alac
        mime == MimeTypes.AUDIO_OPUS || "opus" in tokens -> CodecLogoBadge.Opus
        mime == MimeTypes.AUDIO_AAC || c.startsWith("mp4a") || "aac" in tokens -> CodecLogoBadge.Aac
        mime.startsWith("audio/raw") || "pcm" in tokens || "lpcm" in tokens -> CodecLogoBadge.Pcm
        mime == MimeTypes.AUDIO_MPEG || "mp3" in tokens -> CodecLogoBadge.Mp3
        mime == MimeTypes.AUDIO_VORBIS || "vorbis" in tokens -> CodecLogoBadge.Vorbis
        mime.startsWith("audio/") -> CodecLogoBadge.AudioOther(mime.substringAfter("audio/").uppercase())
        else -> null
    }
}

@OptIn(UnstableApi::class)
internal fun detectPlaybackLogoSet(
    videoFormat: Format?,
    tracks: Tracks,
    fileName: String
): PlaybackCodecLogoSet {
    val resolution = detectResolutionBadgeFromMetadata(
        width = videoFormat?.width,
        height = videoFormat?.height,
        fileName = fileName
    )
    val hdr = detectHdrBadgeFromMetadata(
        mimeType = videoFormat?.sampleMimeType,
        codecs = videoFormat?.codecs,
        colorTransfer = videoFormat?.colorInfo?.colorTransfer,
        fileName = fileName
    )
    val videoCodec = detectVideoCodecBadgeFromMetadata(
        mimeType = videoFormat?.sampleMimeType,
        codecs = videoFormat?.codecs,
        fileName = fileName
    )

    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.sortedByDescending { it.isSelected }
    var audioBadge: CodecLogoBadge? = null
    for (group in audioGroups) {
        for (i in 0 until group.length) {
            if (group.isSelected && !group.isTrackSelected(i)) continue
            val fmt = group.getTrackFormat(i)
            audioBadge = detectAudioCodecBadgeFromMetadata(fmt.sampleMimeType, fmt.codecs, fmt.label, fileName)
            if (audioBadge != null) break
        }
        if (audioBadge != null) break
    }
    if (audioBadge == null) {
        audioBadge = detectAudioCodecBadgeFromMetadata(null, null, null, fileName)
    }

    return PlaybackCodecLogoSet(
        resolutionBadge = resolution,
        hdrBadge = hdr,
        videoBadge = videoCodec,
        audioBadge = audioBadge
    )
}

@Composable
internal fun PlaybackBottomMarginLogos(
    visible: Boolean,
    logoSet: PlaybackCodecLogoSet,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && !logoSet.isEmpty,
        enter = fadeIn(animationSpec = tween(durationMillis = 400)),
        exit = fadeOut(animationSpec = tween(durationMillis = 650)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val leftBadges = listOfNotNull(logoSet.resolutionBadge, logoSet.hdrBadge, logoSet.videoBadge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                leftBadges.forEachIndexed { index, badge ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(Color.White.copy(alpha = 0.24f))
                        )
                    }
                    CinemaOriginalLogo(badge)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                logoSet.audioBadge?.let { CinemaOriginalLogo(it) }
            }
        }
    }
}

@Composable
private fun DrawableCodecLogo(
    @DrawableRes resId: Int,
    contentDescription: String,
    height: Dp
) {
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        contentScale = ContentScale.FillHeight,
        modifier = Modifier.height(height)
    )
}

@Composable
private fun CinemaOriginalLogo(badge: CodecLogoBadge) {
    val ink = Color.White.copy(alpha = 0.92f)
    val subInk = Color.White.copy(alpha = 0.65f)
    when (badge) {
        CodecLogoBadge.Uhd4k -> DrawableCodecLogo(R.drawable.codec_logo_4k_uhd, "4K Ultra HD", 24.dp)

        CodecLogoBadge.DolbyVision -> DolbyHorizontalLogo("DOLBY", "VISION", outlined = false, ink = ink)
        CodecLogoBadge.Hdr10Plus -> Hdr10PlusCinemaLogo(ink)
        CodecLogoBadge.Hdr10 -> HdrCinemaLogo("HDR", "10", ink)
        CodecLogoBadge.Hlg -> HdrCinemaLogo("HDR", "HLG", ink)
        CodecLogoBadge.HdrGeneric -> HdrCinemaLogo("HDR", null, ink)

        CodecLogoBadge.Av1 -> DrawableCodecLogo(R.drawable.codec_logo_av1, "AV1", 22.dp)
        CodecLogoBadge.Hevc -> StackedWordmark("HEVC", "H.265", ink, subInk, alignEnd = false)
        CodecLogoBadge.Avc -> DrawableCodecLogo(R.drawable.codec_logo_h264, "H.264 MPEG-4/AVC", 24.dp)
        CodecLogoBadge.Vp9 -> StackedWordmark("VP9", "VIDEO", ink, subInk, alignEnd = false)
        CodecLogoBadge.Vp8 -> StackedWordmark("VP8", "VIDEO", ink, subInk, alignEnd = false)
        CodecLogoBadge.Mpeg2 -> StackedWordmark("MPEG-2", "VIDEO", ink, subInk, alignEnd = false)
        CodecLogoBadge.Mpeg4 -> DrawableCodecLogo(R.drawable.codec_logo_mp4, "MP4 Video", 22.dp)
        CodecLogoBadge.Vc1 -> StackedWordmark("VC-1", "VIDEO", ink, subInk, alignEnd = false)
        is CodecLogoBadge.VideoOther -> StackedWordmark(badge.label, "VIDEO", ink, subInk, alignEnd = false)

        CodecLogoBadge.DolbyAtmos -> DrawableCodecLogo(R.drawable.codec_logo_dolby_atmos, "Dolby Atmos", 26.dp)
        CodecLogoBadge.DolbyTrueHd -> DolbyHorizontalLogo("DOLBY", "TRUEHD", outlined = false, ink = ink)
        CodecLogoBadge.DolbyDigitalPlus -> DolbyStackedLogo("DOLBY", "DIGITAL+", outlined = false, ink = ink)
        CodecLogoBadge.DolbyDigital -> DrawableCodecLogo(R.drawable.codec_logo_dolby_digital, "Dolby Digital", 24.dp)
        CodecLogoBadge.Ac4 -> DrawableCodecLogo(R.drawable.codec_logo_dolby, "Dolby AC-4", 24.dp)
        CodecLogoBadge.DtsX -> DtsCinemaLogo(":X", accent = Color(0xFFFF7A1A), ink = ink)
        CodecLogoBadge.DtsHdMa -> DrawableCodecLogo(R.drawable.codec_logo_dts_hd, "DTS-HD", 20.dp)
        CodecLogoBadge.Dts -> DrawableCodecLogo(R.drawable.codec_logo_dts, "DTS Digital Sound", 26.dp)
        CodecLogoBadge.Aac -> DrawableCodecLogo(R.drawable.codec_logo_aac, "AAC", 26.dp)
        CodecLogoBadge.Flac -> StackedWordmark("FLAC", "LOSSLESS", ink, subInk, alignEnd = true)
        CodecLogoBadge.Alac -> StackedWordmark("ALAC", "LOSSLESS", ink, subInk, alignEnd = true)
        CodecLogoBadge.Opus -> StackedWordmark("OPUS", "AUDIO", ink, subInk, alignEnd = true)
        CodecLogoBadge.Pcm -> StackedWordmark("LPCM", "AUDIO", ink, subInk, alignEnd = true)
        CodecLogoBadge.Mp3 -> StackedWordmark("MP3", "AUDIO", ink, subInk, alignEnd = true)
        CodecLogoBadge.Vorbis -> StackedWordmark("VORBIS", "AUDIO", ink, subInk, alignEnd = true)
        is CodecLogoBadge.AudioOther -> StackedWordmark(badge.label, "AUDIO", ink, subInk, alignEnd = true)
    }
}

@Composable
private fun DolbyDoubleDMark(
    outlined: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 15.dp)) {
        val w = size.width
        val h = size.height
        val pad = if (outlined) 1.dp.toPx() else 0f
        val gap = w * 0.10f
        val halfW = (w - gap - pad * 2f) / 2f

        val leftPath = Path().apply {
            moveTo(pad, pad)
            lineTo(pad + halfW * 0.36f, pad)
            arcTo(
                rect = Rect(Offset(pad, pad), Size(halfW * 2f - halfW * 0.32f, h - pad * 2f)),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(pad, h - pad)
            close()
        }
        val rightPath = Path().apply {
            moveTo(w - pad, pad)
            lineTo(w - pad - halfW * 0.36f, pad)
            arcTo(
                rect = Rect(
                    Offset(w - pad - (halfW * 2f - halfW * 0.32f), pad),
                    Size(halfW * 2f - halfW * 0.32f, h - pad * 2f)
                ),
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false
            )
            lineTo(w - pad, h - pad)
            close()
        }

        if (outlined) {
            val stroke = Stroke(width = 1.25.dp.toPx())
            drawPath(leftPath, color = color, style = stroke)
            drawPath(rightPath, color = color, style = stroke)
        } else {
            drawPath(leftPath, color = color)
            drawPath(rightPath, color = color)
        }
    }
}

@Composable
private fun DolbyHorizontalLogo(brand: String, product: String, outlined: Boolean, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        DolbyDoubleDMark(outlined = outlined, color = ink)
        Column(verticalArrangement = Arrangement.spacedBy((-1).dp)) {
            Text(
                text = brand,
                color = ink.copy(alpha = 0.88f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.6.sp,
                lineHeight = 9.5.sp
            )
            Text(
                text = product,
                color = ink,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.0.sp,
                lineHeight = 11.sp
            )
        }
    }
}

@Composable
private fun DolbyStackedLogo(brand: String, product: String, outlined: Boolean, ink: Color) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DolbyDoubleDMark(outlined = outlined, color = ink, modifier = Modifier.size(width = 20.dp, height = 13.dp))
            Text(
                text = brand,
                color = ink,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                lineHeight = 10.sp
            )
        }
        Text(
            text = product,
            color = ink.copy(alpha = 0.85f),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 3.0.sp,
            lineHeight = 8.5.sp
        )
    }
}

@Composable
private fun Hdr10PlusCinemaLogo(ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "HDR",
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp
        )
        Text(
            text = "10",
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Light
        )
        Canvas(modifier = Modifier.size(10.dp).padding(start = 1.dp, bottom = 2.dp)) {
            val stroke = 1.9.dp.toPx()
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(ink, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = stroke, cap = StrokeCap.Square)
            drawLine(ink, Offset(0f, cy), Offset(size.width, cy), strokeWidth = stroke, cap = StrokeCap.Square)
        }
    }
}

@Composable
private fun HdrCinemaLogo(main: String, suffix: String?, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = main,
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp
        )
        if (!suffix.isNullOrBlank()) {
            Text(
                text = suffix,
                color = ink.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@Composable
private fun DtsCinemaLogo(suffix: String?, accent: Color, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "dts",
            color = ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            letterSpacing = (-0.5).sp
        )
        if (!suffix.isNullOrBlank()) {
            Spacer(Modifier.width(1.dp))
            Text(
                text = suffix,
                color = accent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun StackedWordmark(
    main: String,
    sub: String,
    ink: Color,
    subInk: Color,
    alignEnd: Boolean
) {
    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = main,
            color = ink,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            lineHeight = 12.sp
        )
        Text(
            text = sub,
            color = subInk,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
            lineHeight = 8.5.sp
        )
    }
}
