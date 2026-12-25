package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.AppLanguage
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.data.metadata.PrivacyPolicyParagraph
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SUPPORT_EMAIL = "support@appsonlab.com"

@Composable
internal fun AppInformationPanel(momentsEnabled: Boolean) {
    val context = LocalContext.current
    var showTutorial by rememberSaveable { mutableStateOf(false) }
    var showLegal by remember { mutableStateOf(false) }
    var showData by remember { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var launchIssue by remember { mutableStateOf<String?>(null) }

    fun launch(intent: Intent, unavailable: String) {
        try {
            context.startActivity(intent)
            launchIssue = null
        } catch (_: ActivityNotFoundException) {
            launchIssue = unavailable
        } catch (_: SecurityException) {
            launchIssue = unavailable
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(appText(R.string.ui_version), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.app_name) + " " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")", color = WmMuted, fontSize = 13.sp)
        HorizontalDivider(color = WmLine)
        TextButton(onClick = { showTutorial = true }) { Text(appText(R.string.ui_view_tutorial)) }
        TextButton(onClick = { showLegal = true }) { Text(appText(R.string.ui_legal_notices_english)) }
        TextButton(onClick = {
            launch(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + SUPPORT_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME),
                appText(R.string.ui_email) + SUPPORT_EMAIL + appText(R.string.ui_for_support)
            )
        }) { Text(appText(R.string.ui_feedback) + SUPPORT_EMAIL) }
        TextButton(onClick = { showData = true }) { Text(appText(R.string.ui_app_data_and_privacy)) }
        TextButton(onClick = { showPrivacy = true }) { Text(appText(R.string.ui_privacy_policy)) }
        launchIssue?.let { Text(it, color = WmAccent, fontSize = 12.sp) }
    }

    if (showData) {
        AlertDialog(
            onDismissRequest = { showData = false },
            title = { Text(appText(R.string.ui_app_data_and_privacy)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    AppDataDescription()
                }
            },
            confirmButton = { TextButton(onClick = { showData = false }) { Text(appText(R.string.ui_close)) } }
        )
    }
    if (showTutorial) PlayerTutorial(momentsEnabled) { showTutorial = false }
    if (showLegal) LegalNoticesDialog { showLegal = false }
    if (showPrivacy) PrivacyPolicyDialog { showPrivacy = false }
}

internal object AboutFooterArrangement : Arrangement.Vertical {
    override val spacing = 10.dp
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var top = 0
        sizes.forEachIndexed { index, height ->
            outPositions[index] = if (index == sizes.lastIndex) maxOf(top, totalSize - height) else top
            top += height + spacing.roundToPx()
        }
    }
}

@Composable
internal fun MediaFormatFooter() {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = WmLine)
        Text(appText(R.string.ui_video_codecs), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("H.264 (AVC) · H.265 (HEVC) · VP9 · AV1", color = WmInk, fontSize = 13.sp)
        Text(appText(R.string.ui_supported_resolutions_and_profiles_depend_on_your_device), color = WmMuted, fontSize = 12.sp)
        Text(appText(R.string.ui_audio_codecs), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("FLAC · ALAC · AAC · MP3 · Opus · Vorbis", color = WmInk, fontSize = 13.sp)
        Text(appText(R.string.ui_file_formats), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("MP4 · MKV · MOV · WebM · WAV", color = WmInk, fontSize = 13.sp)
        Text(appText(R.string.ui_multichannel_output_depends_on_the_file_and_your), color = WmMuted, fontSize = 12.sp)
    }
}

@Composable
private fun AppDataDescription() {
    Text(appText(R.string.ui_the_app_reads_the_videos_and_folders_you))
    Text(appText(R.string.ui_to_search_for_titles_and_add_posters_the))
    Text(appText(R.string.ui_network_playback_connects_to_the_server_you_specify))
    Text(appText(R.string.ui_if_you_have_a_saved_opensubtitles_session_downloads))
}

@Composable
private fun PrivacyPolicyDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val paragraphs = remember(context) {
        context.assets.open(if (AppLanguage.isEnglish) "legal/watchmong-player-privacy-en.html" else "legal/watchmong-player-privacy.html").bufferedReader().use { input ->
            org.jsoup.Jsoup.parse(input.readText()).select("main > p, section h2, section p").map { node ->
                node.text() to (node.tagName() == "h2")
            }
        }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text(appText(R.string.ui_privacy_policy_2, stringResource(R.string.app_name))) },
        text = {
            Column(Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                paragraphs.forEach { (text, heading) ->
                    Text(text, fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(appText(R.string.ui_close)) } }
    )
}

@Composable
private fun LegalNoticesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val notices by produceState("Loading third-party notices…") {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("legal/THIRD_PARTY_NOTICES.txt").bufferedReader().use { it.readText() } }
                .getOrDefault("For third-party notices, contact " + SUPPORT_EMAIL + ".")
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Legal Notices") },
        text = {
            Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${stringResource(R.string.app_name)} · © 2026 appsonlab", fontWeight = FontWeight.Bold)
                Text("Only play, copy, or share media that you own or have permission to use. Third-party titles, artwork and trademarks are the property of their respective owners.")
                Image(painterResource(R.drawable.tmdb_attribution), contentDescription = "The Movie Database",
                    modifier = Modifier.width(76.dp))
                Text("This product uses the TMDB API but is not endorsed or certified by TMDB.")
                Text("FFmpeg audio decoder 1.11.1+2 uses FFmpeg under LGPL 2.1 or later. Source and build instructions: https://github.com/putdotio/media3-ffmpeg-decoder/tree/v1.11.1+2")
                Text("OpenSubtitles and YouTube are third-party services. Their respective terms apply when you use those services.")
                HorizontalDivider()
                Text("Open-source software notices", fontWeight = FontWeight.Bold)
                Text(notices, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
