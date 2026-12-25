package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MomentLink
import com.appsonlab.watchmongplayer.domain.model.PlaybackMoment
import java.util.Locale

internal fun momentTime(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
        else String.format(Locale.ROOT, "%d:%02d", seconds/60, seconds%60)
}

internal fun shareMoment(context: Context, moment: PlaybackMoment) {
    val text = "${moment.title} · ${momentTime(moment.range.startMs)}–${momentTime(moment.range.endMs)}\n${MomentLink.from(moment).url}"
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text), appText(R.string.ui_share_moment)))
}

@Composable
internal fun MomentRow(moment: PlaybackMoment, onPlay: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var confirmDelete by rememberSaveable(moment.id) { mutableStateOf(false) }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlay).padding(12.dp)) {
            Text(moment.title, style = MaterialTheme.typography.titleMedium)
            Text("${momentTime(moment.range.startMs)} – ${momentTime(moment.range.endMs)}")
        }
        Row {
            TextButton(onClick = onPlay) { Text(appText(R.string.ui_replay)) }
            TextButton(onClick = { shareMoment(context, moment) }) { Text(appText(R.string.ui_share)) }
            TextButton(onClick = { confirmDelete = true }) { Text(appText(R.string.ui_delete)) }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text(appText(R.string.ui_delete_this_moment)) }, confirmButton = {
            TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(appText(R.string.ui_delete)) }
        }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(appText(R.string.ui_cancel)) } })
}

@Composable
internal fun SharedMomentDialog(link: MomentLink, library: List<MediaItem>, onPlay: (MediaItem) -> Unit,
    onPickFile: () -> Unit, onClose: () -> Unit) {
    val matches = remember(library, link) { library.filter(link::matches).distinctBy { it.uri } }
    AlertDialog(onDismissRequest = onClose, title = { Text(appText(R.string.ui_shared_moment)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${momentTime(link.range.startMs)} – ${momentTime(link.range.endMs)}")
                if (matches.isEmpty()) Text(appText(R.string.ui_choose_the_source_video_for_this_scene))
                matches.forEach { item ->
                    TextButton(onClick = { onPlay(item) }) {
                        Column { Text(item.libraryTitle); Text(item.displaySource) }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onPickFile) { Text(appText(R.string.ui_select_source_file)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(appText(R.string.ui_close)) } })
}
