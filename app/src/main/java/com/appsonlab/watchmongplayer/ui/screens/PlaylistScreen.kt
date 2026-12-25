package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.AppLanguage
import com.appsonlab.watchmongplayer.i18n.displayLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.domain.model.seriesShelves
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlaylistScreen(
    state: WatchmongUiState,
    onBack: () -> Unit,
    loadThumbnail: suspend (String) -> Bitmap?,
    onOpenPlaybackOptions: (String) -> Unit,
    onPlayMoment: (com.appsonlab.watchmongplayer.domain.model.PlaybackMoment) -> Unit,
    onDeleteMoment: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayUrl: (okhttp3.HttpUrl) -> Unit,
    onToggleFavorite: (com.appsonlab.watchmongplayer.domain.model.MediaItem) -> Unit
) {
    var tab by remember { mutableStateOf("all") }
    val series = remember(state.rawLocalVideos, state.networkVideos, state.directVideos, state.metadataCache, state.disabledLocalFolders) {
        seriesShelves(state.allLibrary) { it.seriesEpisode() }.filter { it.series != null }
    }
    val momentsEnabled = state.playbackLabs.moments
    androidx.compose.runtime.LaunchedEffect(momentsEnabled) { if (!momentsEnabled && tab == "moments") tab = "all" }
    var showVideoUrl by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MenuBackButton(onClick = onBack)
                Text(appText(R.string.ui_playlist), modifier = Modifier.weight(1f), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
                TextButton(onClick = { showVideoUrl = true }) { Text(appText(R.string.ui_video_url)) }
            }
        }
        item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("all" to appText(R.string.ui_all)) + (if (series.isNotEmpty()) listOf("series" to appText(R.string.ui_series)) else emptyList()) + (if (momentsEnabled) listOf("moments" to appText(R.string.ui_moments)) else emptyList()) + listOf( "continue" to appText(R.string.ui_continue_watching), "history" to appText(R.string.ui_history),
                    "later" to appText(R.string.ui_watch_later_2), "favorites" to appText(R.string.ui_favorites))) { (k, label) ->
                    val on = tab == k
                    Text(
                        text = label,
                        color = if (on) WmBg else WmMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (on) WmInk else WmSurface)
                            .border(1.dp, if (on) WmInk else WmLine, RoundedCornerShape(99.dp))
                            .clickable { tab = k }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        if (tab == "series") {
            series.forEach { shelf ->
                item { Text(shelf.first.metadata?.title ?: shelf.series!!.title, color=WmInk, fontWeight=FontWeight.Bold) }
                items(shelf.members, key={ "series_" + it.id }) { file ->
                    Column(Modifier.fillMaxWidth().clickable { onOpenPlaybackOptions(file.id) }.padding(10.dp)) {
                        Text(file.seriesEpisode()?.displayLabel.orEmpty(),color=WmInk)
                        Text(file.originalFilename,color=WmMuted,fontSize=12.sp)
                    }
                }
            }
        }
        if (momentsEnabled && (tab == "moments" || tab == "all" && state.moments.isNotEmpty())) {
            item { Text(appText(R.string.ui_moments_2, state.moments.size), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            if (state.moments.isEmpty()) item { Text(appText(R.string.ui_tap_the_scissors_during_playback_to_save_a), color = WmMuted) }
            items(state.moments, key = { "moment_" + it.id }) { moment ->
                MomentRow(moment, { onPlayMoment(moment) }, { onDeleteMoment(moment.id) })
            }
        }
        if (tab == "all" || tab == "favorites") {
            val favorites = state.favorites
            item { Text(appText(R.string.ui_favorites_2, favorites.size), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            items(favorites, key = { "pl_f_${it.id}" }) { media ->
                Column {
                    ContinueWatchingCard(media, loadThumbnail) { onOpenPlaybackOptions(media.id) }
                    TextButton(onClick = { onToggleFavorite(media) }) { Text(appText(R.string.ui_remove_from_favorites_2)) }
                }
            }
        }
        if (tab == "all" || tab == "continue") {
            item { Text(appText(R.string.ui_continue_watching_2, state.continueWatching.size), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            items(state.continueWatching, key = { "pl_c_${it.id}" }) { m ->
                ContinueWatchingCard(m, loadThumbnail) { onOpenPlaybackOptions(m.id) }
            }
        }
        if (tab == "all" || tab == "history") {
            item { Text(appText(R.string.ui_history_2, state.playbackRecords.size), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            val grouped = state.playbackRecords.sortedByDescending { it.lastWatchedAtMs }
                .groupBy { SimpleDateFormat(appText(R.string.ui_mmm_d_eee), AppLanguage.locale).format(Date(it.lastWatchedAtMs)) }
            grouped.forEach { (dateHeader, list) ->
                item(key = "pl_d_$dateHeader") { Text(dateHeader, color = WmMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                items(list, key = { "pl_h_${it.mediaId}" }) { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(WmSurface).border(1.dp, WmLine, RoundedCornerShape(10.dp)).clickable { onOpenPlaybackOptions(r.mediaId) }.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.title, color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        val t = SimpleDateFormat("M/d HH:mm", AppLanguage.locale).format(Date(r.lastWatchedAtMs))
                        Text("$t · ${r.sourceLabel}", color = WmMuted, fontSize = 11.5.sp)
                    }
                    Text(
                        text = if (r.isCompleted) appText(R.string.ui_watched) else "${r.progressPercent}%",
                        color = if (r.isCompleted) Color(0xFF7FE0AC) else Color(0xFFFFD9D6),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            }
            if (state.playbackRecords.isNotEmpty()) {
                item { TextButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth()) { Text(appText(R.string.ui_clear_viewing_history_2), color = WmMuted) } }
            }
        }
        if (tab == "all" || tab == "later") {
            item { Text(appText(R.string.ui_watch_later_3, state.watchLater.size), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            items(state.watchLater, key = { "pl_l_${it.id}" }) { m ->
                ContinueWatchingCard(m, loadThumbnail) { onOpenPlaybackOptions(m.id) }
            }
        }
    }
    if (showVideoUrl) VideoUrlDialog(onClose = { showVideoUrl = false }, onPlayVideo = { url ->
        showVideoUrl = false
        onPlayUrl(url)
    })
}
