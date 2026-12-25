package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.components.MediaArtworkBox
import com.appsonlab.watchmongplayer.ui.components.WatchmongLogo
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.WmBg2
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

/**
 * Android TV 10-foot UI:
 * - 5% overscan safe padding (48dp horizontal, 27dp vertical on 1080p)
 * - Left vertical D-Pad sidebar: 홈 / 라이브러리 / 소스 / 재생목록 / 왓치몽 / 설정
 * - Right vertical list of horizontal rows:
 *   Hero Banner -> 이어보기 (progress bar) -> 내 라이브러리 -> 왓치몽 연동 행들
 * - Clear focus scale + accent border on every focusable item, >=24sp titles, >=18sp body
 */
@Composable
fun TvHomeScreen(
    state: WatchmongUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onPlayNow: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenNas: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenWatchmong: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitTvMode: () -> Unit
) {
    var selectedWork by remember { mutableStateOf<WatchmongFeedCard?>(null) }

    val heroMedia: MediaItem? = state.continueWatching.firstOrNull() ?: state.allLibrary.firstOrNull()
    val heroWatchmong: WatchmongFeedCard? = state.randomTrendingTile ?: state.watchmongFeed.trendingMovies.firstOrNull()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(WmBg)
            // 5% TV overscan safe margin (1920x1080 -> 96x54px = 48x27dp)
            .padding(horizontal = 48.dp, vertical = 27.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // Left vertical D-Pad sidebar
        Column(
            modifier = Modifier
                .width(220.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(WmBg2)
                .border(1.dp, WmLine, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                WatchmongLogo(size = 38.dp)
                Text(appText(R.string.ui_watchmong_tv), color = WmInk, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }

            TvSidebarItem(appText(R.string.ui_home), selected = true, onClick = {})
            TvSidebarItem(appText(R.string.ui_library), selected = false, onClick = onOpenLibrary)
            TvSidebarItem(appText(R.string.ui_sources), selected = false, onClick = onOpenNas)
            TvSidebarItem(appText(R.string.ui_playlist), selected = false, onClick = onOpenPlaylist)
            TvSidebarItem(appText(R.string.ui_watchmong), selected = false, onClick = onOpenWatchmong)
            TvSidebarItem(appText(R.string.ui_settings), selected = false, onClick = onOpenSettings)

            Spacer(Modifier.weight(1f))
            TvSidebarItem(appText(R.string.ui_back_2), selected = false, onClick = onExitTvMode)
        }

        // Right horizontal-row content area
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(28.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // 1. Hero Banner (대표작 백드롭 + 제목 + 재생 / 상세정보 버튼)
            item {
                TvHeroBanner(
                    heroMedia = heroMedia,
                    heroWatchmong = heroWatchmong,
                    loadThumbnail = loadThumbnail,
                    onPlayNow = { heroMedia?.let { onPlayNow(it.id) } ?: onOpenNas() },
                    onOpenDetail = {
                        if (heroMedia != null) onOpenDetail(heroMedia.id)
                        else if (heroWatchmong != null) selectedWork = heroWatchmong
                        else onOpenWatchmong()
                    }
                )
            }

            // 2. 이어보기 (진행률 바 포함)
            if (state.continueWatching.isNotEmpty()) {
                item {
                    TvSectionTitle(appText(R.string.ui_continue_watching))
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        items(state.continueWatching, key = { "tv_cw_${it.id}" }) { media ->
                            TvMediaCard(
                                media = media,
                                showProgress = true,
                                loadThumbnail = loadThumbnail,
                                onClick = { onPlayNow(media.id) }
                            )
                        }
                    }
                }
            }

            // 3. 내 라이브러리
            if (state.allLibrary.isNotEmpty()) {
                item {
                    TvSectionTitle(appText(R.string.ui_my_library))
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        items(state.allLibrary.take(24), key = { "tv_lib_${it.id}" }) { media ->
                            TvMediaCard(
                                media = media,
                                showProgress = false,
                                loadThumbnail = loadThumbnail,
                                onClick = { onOpenDetail(media.id) }
                            )
                        }
                    }
                }
            }

            // 4. 왓치몽 연동 행들 (실시간 watchmong.com 데이터)
            val feed = state.watchmongFeed
            item {
                TvActionButton(appText(R.string.ui_search_watchmong), primary = false, onClick = onOpenWatchmong)
            }

        if (feed.boxOffice.isNotEmpty()) {
                item { TvFeedRow(appText(R.string.ui_box_office), feed.boxOffice) { selectedWork = it } }
            }
            if (feed.weeklyNew.isNotEmpty()) {
                item { TvFeedRow(appText(R.string.ui_new_this_week), feed.weeklyNew) { selectedWork = it } }
            }
            if (feed.trendingMovies.isNotEmpty()) {
                item { TvFeedRow(appText(R.string.ui_trending_movies), feed.trendingMovies) { selectedWork = it } }
            }
            if (feed.trendingTv.isNotEmpty()) {
                item { TvFeedRow(appText(R.string.ui_trending_tv), feed.trendingTv) { selectedWork = it } }
            }
        }
    }
    selectedWork?.let { WatchmongWorkDialog(it) { selectedWork = null } }
}

@Composable
private fun TvSectionTitle(title: String) {
    Text(
        text = title,
        color = WmInk,
        fontSize = 24.sp,
        fontWeight = FontWeight.Black
    )
}

@Composable
private fun TvSidebarItem(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.05f else 1f, label = "tv_side_scale")
    val bg = when {
        focused -> WmAccent
        selected -> WmSurface
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (focused) 3.dp else if (selected) 1.5.dp else 0.dp,
                color = if (focused) Color.White else if (selected) WmAccent else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp && (e.key == Key.DirectionCenter || e.key == Key.Enter)) {
                    onClick(); true
                } else false
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = label,
            color = if (focused) Color.White else WmInk,
            fontSize = 19.sp,
            fontWeight = if (focused || selected) FontWeight.Black else FontWeight.SemiBold
        )
    }
}

@Composable
private fun TvHeroBanner(
    heroMedia: MediaItem?,
    heroWatchmong: WatchmongFeedCard?,
    loadThumbnail: suspend (String) -> Bitmap?,
    onPlayNow: () -> Unit,
    onOpenDetail: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(WmSurface)
            .border(1.5.dp, WmLine, RoundedCornerShape(18.dp))
    ) {
        if (heroMedia != null) {
            MediaArtworkBox(
                uri = heroMedia.uri,
                posterUrl = heroMedia.metadata?.posterUrl,
                fallbackColorHex = heroMedia.posterAccentColor,
                loadThumbnail = loadThumbnail,
                modifier = Modifier.fillMaxSize()
            ) {}
        } else if (!heroWatchmong?.imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = heroWatchmong?.imageUrl,
                contentDescription = heroWatchmong?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xEE12141A), Color(0xBB12141A), Color(0x3312141A))
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val badge = when {
                heroMedia != null -> heroMedia.displaySource
                heroWatchmong != null -> appText(R.string.ui_watchmong_2, localizedStatus(heroWatchmong.badge))
                else -> "${stringResource(R.string.app_name)} TV"
            }
            val title = heroMedia?.displayTitle ?: heroWatchmong?.title ?: appText(R.string.ui_choose_a_video_or_connect_your_nas)
            val subtitle = when {
                heroMedia != null -> heroMedia.metadata?.synopsis.orEmpty().ifBlank { heroMedia.originalFilename }
                heroWatchmong != null -> heroWatchmong.subtitle
                else -> appText(R.string.ui_open_library_or_sources_on_the_left_to)
            }

            Text(badge, color = WmAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color(0xFFD5DAE0), fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TvActionButton(label = if (heroMedia != null) appText(R.string.ui_play_3) else appText(R.string.ui_connect_a_source), primary = true, onClick = onPlayNow)
                TvActionButton(label = appText(R.string.ui_details), primary = false, onClick = onOpenDetail)
            }
        }
    }
}

@Composable
private fun TvActionButton(label: String, primary: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.08f else 1f, label = "tv_btn_scale")
    Box(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(10.dp))
            .background(if (primary) WmAccent else Color(0xCC232730))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) Color.White else Color(0x66FFFFFF),
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp && (e.key == Key.DirectionCenter || e.key == Key.Enter)) {
                    onClick(); true
                } else false
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 14.dp)
    ) {
        Text(label, color = if (primary) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun TvMediaCard(
    media: MediaItem,
    showProgress: Boolean,
    loadThumbnail: suspend (String) -> Bitmap?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.07f else 1f, label = "tv_media_scale")
    Column(
        modifier = Modifier
            .width(260.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(WmSurface)
            .border(
                width = if (focused) 3.5.dp else 1.dp,
                color = if (focused) WmAccent else WmLine,
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp && (e.key == Key.DirectionCenter || e.key == Key.Enter)) {
                    onClick(); true
                } else false
            }
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MediaArtworkBox(
            uri = media.uri,
            posterUrl = media.metadata?.posterUrl,
            fallbackColorHex = media.posterAccentColor,
            loadThumbnail = loadThumbnail,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
        ) {}
        Text(
            text = media.displayTitle,
            color = WmInk,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = media.displaySource,
            color = WmMuted,
            fontSize = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showProgress && media.durationMs > 0L) {
            val progress = (media.positionMs.toFloat() / media.durationMs.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = WmAccent,
                trackColor = WmLine
            )
        }
    }
}

@Composable
private fun TvFeedRow(
    title: String,
    itemsList: List<WatchmongFeedCard>,
    onClick: (WatchmongFeedCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvSectionTitle(title)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
        ) {
            items(itemsList, key = { "tv_feed_${it.id}" }) { card ->
                var focused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(targetValue = if (focused) 1.07f else 1f, label = "tv_feed_scale")
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(RoundedCornerShape(14.dp))
                        .background(WmSurface)
                        .border(
                            width = if (focused) 3.5.dp else 1.dp,
                            color = if (focused) WmAccent else WmLine,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .onKeyEvent { e ->
                            if (e.type == KeyEventType.KeyUp && (e.key == Key.DirectionCenter || e.key == Key.Enter)) {
                                onClick(card); true
                            } else false
                        }
                        .clickable { onClick(card) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!card.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = card.imageUrl,
                            contentDescription = card.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(card.accentColorHex))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(card.accentColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(localizedStatus(card.badge).ifBlank { appText(R.string.ui_watchmong) }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Text(card.title, color = WmInk, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(card.subtitle, color = WmMuted, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
