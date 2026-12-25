package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.appsonlab.watchmongplayer.ReferenceThemeNavigationBar
import com.appsonlab.watchmongplayer.domain.model.*
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.theme.WatchmongPlayerTheme
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.catalogStyles
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

internal fun previewMovies(feed: com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedBundle): List<WatchmongFeedCard> =
    (feed.nowPlaying + feed.weeklyNew + feed.boxOffice + feed.upcoming)
        .filter { it.mediaType == "movie" && it.title.isNotBlank() && it.imageUrl?.startsWith("https://") == true }
        .distinctBy { it.imageUrl }

internal fun themeMovies(mode: AppThemeMode, movies: List<WatchmongFeedCard>): List<WatchmongFeedCard> {
    if (mode.ordinal >= movies.size) return emptyList()
    return (movies.drop(mode.ordinal) + movies.take(mode.ordinal)).take(5)
}

@Composable
internal fun ThemeSettingsRow(
    mode: AppThemeMode,
    selected: Boolean,
    movie: WatchmongFeedCard?,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val accent = catalogStyles[mode]?.palette?.accent ?: if (mode == AppThemeMode.CHRISTMAS) androidx.compose.ui.graphics.Color(0xFFB5A66F) else WmAccent
            Box(Modifier.size(34.dp, 44.dp).clip(RoundedCornerShape(5.dp)).border(1.dp, accent, RoundedCornerShape(5.dp))) {
                Icon(Icons.Outlined.Visibility, null, Modifier.align(Alignment.Center).size(16.dp), tint = WmMuted)
                if (movie != null) coil.compose.AsyncImage(movie.imageUrl, movie.title, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
                Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(accent))
            }
            Text(localizedLabel(mode.label), Modifier.weight(1f), color = WmInk, fontWeight = if(selected) FontWeight.Bold else FontWeight.Normal)
            if (selected) Icon(Icons.Default.Check, appText(R.string.ui_selected), tint = WmAccent)
        }
        IconButton(onClick = onPreview) { Icon(Icons.Outlined.Visibility, appText(R.string.ui_enlarge_preview, localizedLabel(mode.label)), tint = WmMuted) }
    }
    HorizontalDivider(color = WmLine)
}

@Composable
internal fun ThemePreviewDialog(mode: AppThemeMode, movies: List<WatchmongFeedCard>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appText(R.string.ui_preview, localizedLabel(mode.label)), fontWeight = FontWeight.Bold) },
        text = {
            val samples = remember(mode, movies) {
                val selections = themeMovies(mode, movies)
                val items = List(if (selections.isEmpty()) 3 else selections.size) { index ->
                    val card = selections.getOrNull(index)
                    val title = card?.title ?: listOf(appText(R.string.ui_continue_watching_3), appText(R.string.ui_recently_added_2), appText(R.string.ui_library_titles))[index]
                    val id = "preview-$index"
                    MediaItem(id, title, "$title.mp4", year = card?.releaseYear,
                        uri = "", sourceType = MediaSourceType.LOCAL, sourceLabel = appText(R.string.ui_local),
                        positionMs = if (index < 2) (index + 1) * 1_100_000L else 0L, durationMs = 5_000_000L,
                        metadata = WatchmongMetadata(id, title, posterUrl = card?.imageUrl, backdropUrl = card?.imageUrl))
                }
                WatchmongUiState(themeMode = mode, rawLocalVideos = items,
                    watchmongFeed = com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedBundle(trendingMovies = selections))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 440.dp).aspectRatio(390f / 820f)
                .clip(RoundedCornerShape(12.dp)).clearAndSetSemantics { contentDescription = appText(R.string.ui_screen_preview, localizedLabel(mode.label)) }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }) {
                val density = LocalDensity.current
                val previewDensity = Density(density.density * (maxWidth / 390.dp), 1f)
                CompositionLocalProvider(LocalDensity provides previewDensity, com.appsonlab.watchmongplayer.ui.components.LocalThemePreview provides true) {
                    WatchmongPlayerTheme(mode, updateWindow = false) {
                        Column(Modifier.fillMaxSize().background(WmBg)) {
                            if (mode.template == null) {
                                Box(Modifier.weight(1f)) {
                                    HomeDashboardScreen(samples, true, {}, {}, { null }, {}, {}, {}, {}, {}, {}, {})
                                }
                                ReferenceThemeNavigationBar("home", mode.isLight, true) {}
                            } else {
                                ThemedHomeScreen(samples, { null }, {}, {}, {}, {}, {}, {}, {}, {}, {}) {
                                    ReferenceThemeNavigationBar("home", mode.isLight) {}
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(appText(R.string.ui_close)) } }
    )
}
