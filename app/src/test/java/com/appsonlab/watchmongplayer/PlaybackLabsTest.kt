package com.appsonlab.watchmongplayer

import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.appsonlab.watchmongplayer.domain.model.PlaybackLabSettings
import com.appsonlab.watchmongplayer.ui.screens.hdrDisplayType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackLabsTest {
    @Test fun hdrBadgeDistinguishesSdrHlgPqAndDolbyVision() {
        fun format(mime: String, transfer: Int) = Format.Builder().setSampleMimeType(mime)
            .setColorInfo(ColorInfo.Builder().setColorTransfer(transfer).build()).build()

        assertNull(format(MimeTypes.VIDEO_H265, C.COLOR_TRANSFER_SDR).hdrDisplayType())
        assertEquals(Display.HdrCapabilities.HDR_TYPE_HLG, format(MimeTypes.VIDEO_H265, C.COLOR_TRANSFER_HLG).hdrDisplayType())
        assertEquals(Display.HdrCapabilities.HDR_TYPE_HDR10, format(MimeTypes.VIDEO_H265, C.COLOR_TRANSFER_ST2084).hdrDisplayType())
        assertEquals(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION,
            format(MimeTypes.VIDEO_DOLBY_VISION, C.COLOR_TRANSFER_ST2084).hdrDisplayType())
    }

    @Test fun labPreferencesRoundTripAndLoadDefaultsWhenMissing() {
        val selected = PlaybackLabSettings(hdr = false, spherical = true, liquidGlass = true, audioBoost = true,
            audioNormalize = true, playbackOverlay = true)
        val serializer = PlaybackLabSettings.serializer()
        assertEquals(selected, Json.decodeFromString(serializer, Json.encodeToString(serializer, selected)))
        assertEquals(PlaybackLabSettings(), Json.decodeFromString(serializer, "{}"))
    }
}
