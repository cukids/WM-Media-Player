package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.displayDuration
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.components.MediaArtworkBox
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmMuted

@Composable
internal fun MediaPlaybackDialog(
    media: MediaItem,
    loadThumbnail: suspend (String) -> Bitmap?,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onShowSynopsis: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isFavorite) appText(R.string.ui_remove_from_favorites_2) else appText(R.string.ui_add_to_favorites_2),
                            tint = if (isFavorite) WmAccent else WmMuted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = appText(R.string.ui_close_playback_options), tint = WmMuted)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MediaArtworkBox(
                        uri = media.uri,
                        posterUrl = media.metadata?.posterUrl,
                        fallbackColorHex = media.posterAccentColor,
                        loadThumbnail = loadThumbnail,
                        modifier = Modifier.size(56.dp, 82.dp).clip(RoundedCornerShape(8.dp)),
                        scrimAlpha = 0f,
                        retryLocalArtwork = true,
                        showArtworkPlaceholder = true
                    ) {}
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = media.libraryTitle,
                            modifier = Modifier.semantics { heading() },
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        val duration = displayDuration(media.durationMs)
                        Text(
                            listOf(media.displaySource, duration).filter(String::isNotBlank).joinToString(" · "),
                            color = WmMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                Button(onClick = onPlay, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(21.dp))
                    Text(appText(R.string.ui_play), modifier = Modifier.padding(start = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShowSynopsis,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, WmMuted.copy(alpha = 0.6f))
                ) {
                    Text(appText(R.string.ui_view_synopsis), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
