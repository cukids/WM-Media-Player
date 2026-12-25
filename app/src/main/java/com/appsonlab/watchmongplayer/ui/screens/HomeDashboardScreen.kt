package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.R
import androidx.compose.ui.res.stringResource
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.components.MediaArtworkBox
import com.appsonlab.watchmongplayer.ui.components.WatchmongLogo
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBlue
import com.appsonlab.watchmongplayer.ui.theme.WmGreen
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

/**
 * Fixed-tile Home Dashboard:
 * Fixed primary tiles (이어보기 · 내 라이브러리 · NAS/네트워크 · 왓치몽)
 * each opening its own dedicated full screen, plus quick resume strip.
 */
@Composable
fun HomeDashboardScreen(
    state: WatchmongUiState,
    hasLocalFolders: Boolean,
    onPickLocalFolder: () -> Unit,
    onPickVideoFile: () -> Unit,
    loadThumbnail: suspend (String) -> Bitmap?,
    onOpenThemeFolders: () -> Unit,
    onSetSourceFilter: (ThemeSourceFilter) -> Unit,
    onOpenContinuePage: () -> Unit,
    onOpenLibraryPage: () -> Unit,
    onOpenNasPage: () -> Unit,
    onOpenWatchmongPage: () -> Unit,
    onOpenPlaybackOptions: (String) -> Unit
) {
    val ongoing = state.themeContinueWatching
    val libraryCount = state.themeLibrary.size
    val librarySubtitle = if (state.activeThemeFolder == null) {
        appText(R.string.ui_local_and_network_videos, libraryCount)
    } else appText(R.string.ui_videos, libraryCount)
    val tiles = listOf(
        HomeTile(
            appText(R.string.ui_continue_watching), if (ongoing.isEmpty()) appText(R.string.ui_no_videos_in_progress) else appText(R.string.ui_to_resume, ongoing.size),
            WmAccent, Icons.Default.PlayCircle, onOpenContinuePage
        ),
        HomeTile(
            appText(R.string.ui_my_library), librarySubtitle,
            WmGreen, Icons.Default.VideoLibrary, onOpenLibraryPage
        ),
        HomeTile(
            appText(R.string.ui_network), appText(R.string.ui_servers_videos, state.networkSources.size, state.networkVideos.size),
            WmBlue, Icons.Default.Storage, onOpenNasPage
        ),
        HomeTile(appText(R.string.ui_watchmong), "", Color(0xFF0E8F83), Icons.Default.Public, onOpenWatchmongPage, branded = true)
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = homeTileLayout(maxWidth, maxHeight)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WatchmongLogo(size = 32.dp)
                    Text(
                        text = stringResource(R.string.app_name),
                        color = WmInk,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onPickVideoFile) {
                        Icon(Icons.Default.FolderOpen, contentDescription = appText(R.string.ui_open_file), tint = WmInk)
                    }
                }
            }

            item {
                ThemeFolderButton(state.activeThemeFolder, onClick = onOpenThemeFolders)
                if (state.themeMode.template != null) ThemeSourceTabs(state.effectiveThemeSourceFilter, onSelect = onSetSourceFilter)
            }
            if (state.effectiveThemeSourceFilter != ThemeSourceFilter.ALL) {
                val videos = state.themeLibrary
                item { Text(appText(R.string.ui_videos_2, localizedLabel(state.effectiveThemeSourceFilter.label), videos.size), color = WmInk, fontWeight = FontWeight.Bold) }
                if (videos.isEmpty()) item {
                    if (state.effectiveThemeSourceFilter == ThemeSourceFilter.LOCAL && !hasLocalFolders) {
                        TextButton(onClick = onPickLocalFolder) { Text(appText(R.string.ui_add_video_folder)) }
                    } else {
                        Text(appText(R.string.ui_no_videos_to_show), color = WmMuted, fontSize = 12.sp)
                    }
                }
                items(videos, key = { "theme_video_${it.id}" }) { video ->
                    MediaListRow(video, loadThumbnail) { onOpenPlaybackOptions(video.id) }
                }
                return@LazyColumn
            }

            if (!hasLocalFolders) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidSurface(WmSurface, RoundedCornerShape(12.dp), WmLine)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(appText(R.string.ui_add_video_folder), color = WmInk, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Text(appText(R.string.ui_videos_from_the_selected_folder_will_appear_in), color = WmMuted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickLocalFolder,
                                colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text(appText(R.string.ui_choose_folder), fontWeight = FontWeight.Black) }
                            OutlinedButton(onClick = onPickVideoFile, shape = RoundedCornerShape(8.dp)) {
                                Text(appText(R.string.ui_open_a_file), color = WmInk)
                            }
                        }
                    }
                }
            }

            tiles.chunked(layout.columns).forEachIndexed { row, tileRow ->
                item(key = "home_tiles_$row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tileRow.forEachIndexed { column, tile ->
                            HomeFixedTile(
                                tile = tile,
                                minHeight = layout.minHeight,
                                index = row * layout.columns + column,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (ongoing.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(appText(R.string.ui_recently_watched), color = WmInk, fontSize = 15.5.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = appText(R.string.ui_view_all),
                            color = WmMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onOpenContinuePage)
                        )
                    }
                }
                items(ongoing.take(3), key = { "home_cont_${it.id}" }) { media ->
                    ContinueWatchingCard(media = media, loadThumbnail = loadThumbnail, onClick = { onOpenPlaybackOptions(media.id) })
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${stringResource(R.string.app_name)} v${com.appsonlab.watchmongplayer.BuildConfig.VERSION_NAME} · © 2026 appsonlab",
                    color = WmMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

internal data class HomeTileLayout(val columns: Int, val minHeight: Dp)

internal fun homeTileLayout(width: Dp, height: Dp): HomeTileLayout {
    val columns = if (width >= 640.dp && height < 560.dp) 4 else 2
    val cellWidth = (width - 32.dp - 10.dp * (columns - 1)) / columns
    return HomeTileLayout(columns, (cellWidth / 1.18f).coerceIn(136.dp, 166.dp))
}

private data class HomeTile(
    val title: String,
    val subtitle: String,
    val accent: Color,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val branded: Boolean = false
)

@Composable
private fun HomeFixedTile(
    tile: HomeTile,
    minHeight: Dp,
    index: Int,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "home tile icon")
    val lift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350 + index * 180, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lift"
    )
    Column(
        modifier = modifier
            .heightIn(min = minHeight)
            .liquidSurface(WmSurface, RoundedCornerShape(14.dp), WmLine)
            .clickable(onClick = tile.onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tile.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.graphicsLayer {
                val motion = lift
                scaleX = 1f + motion * 0.09f
                scaleY = scaleX
                translationY = -2.dp.toPx() * motion
            }) {
                if (tile.branded) {
                    val rotation by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing)),
                        label = "brand rotation"
                    )
                    Box(Modifier.graphicsLayer { rotationZ = rotation }) { WatchmongLogo(size = 36.dp) }
                } else {
                    Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(32.dp))
                }
            }
        }
        Column(Modifier.padding(top = 8.dp)) {
            Text(tile.title, color = WmInk, fontSize = 16.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(tile.subtitle, color = WmMuted, fontSize = 11.5.sp,
                minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ContinueWatchingCard(
    media: MediaItem,
    loadThumbnail: suspend (String) -> Bitmap?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidSurface(WmSurface, RoundedCornerShape(10.dp), WmLine)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MediaArtworkBox(
            uri = media.uri,
            posterUrl = media.metadata?.posterUrl,
            fallbackColorHex = media.posterAccentColor,
            loadThumbnail = loadThumbnail,
            modifier = Modifier.width(104.dp).height(60.dp).clip(RoundedCornerShape(6.dp))
        ) {
            Text(
                text = media.displayTitle,
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = media.displayTitle,
                color = WmInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${media.displaySource} · ${media.progressPercent}%",
                color = WmMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { media.progressPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)),
                color = WmAccent,
                trackColor = Color(0xFF33373F)
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun MediaPosterTile(
    media: MediaItem,
    loadThumbnail: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onDeleteClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val tileBorder = if (isSelectionMode && isSelected) WmAccent else Color.Transparent
    Column(modifier = modifier.clickable(onClick = onClick)) {
        MediaArtworkBox(
            uri = media.uri,
            posterUrl = media.metadata?.posterUrl,
            fallbackColorHex = media.posterAccentColor,
            loadThumbnail = loadThumbnail,
            retryLocalArtwork = true,
            showArtworkPlaceholder = true,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(if (isSelectionMode && isSelected) 2.dp else 0.dp, tileBorder, RoundedCornerShape(8.dp))
        ) {
            (media.metadata?.year ?: media.year)?.let { yr ->
                Text(
                    text = yr.toString(),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                )
            }
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) WmAccent else Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (onDeleteClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable(onClick = onDeleteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = appText(R.string.ui_delete),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = media.libraryTitle,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (media.sourceType == MediaSourceType.LOCAL) WmGreen else WmBlue)
            )
            Text(
                text = media.originalFilename.ifBlank { media.displayTitle },
                color = WmMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun MediaListRow(
    media: MediaItem,
    loadThumbnail: suspend (String) -> Bitmap?,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onDeleteClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidSurface(WmSurface, RoundedCornerShape(10.dp), if (isSelectionMode && isSelected) WmAccent else WmLine)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) WmAccent else WmMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        MediaArtworkBox(
            uri = media.uri,
            posterUrl = media.metadata?.posterUrl,
            fallbackColorHex = media.posterAccentColor,
            loadThumbnail = loadThumbnail,
            modifier = Modifier.width(64.dp).height(46.dp).clip(RoundedCornerShape(6.dp))
        ) {}
        Column(modifier = Modifier.weight(1f)) {
            Text(media.libraryTitle, color = WmInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE))
            Text(
                text = "${media.displaySource} · ${media.originalFilename}",
                color = WmMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!isSelectionMode && onDeleteClick != null) {
            IconButton(onClick = onDeleteClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = appText(R.string.ui_delete),
                    tint = WmMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (media.sourceType == MediaSourceType.LOCAL) WmGreen else WmBlue)
            )
        }
    }
}
