package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.displayDuration
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.R
import androidx.compose.ui.res.stringResource
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import com.appsonlab.watchmongplayer.ui.theme.LocalLiquidGlass
import com.appsonlab.watchmongplayer.ui.theme.liquidArtwork
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.text.font.FontFamily
import com.appsonlab.watchmongplayer.ui.theme.WinterBerry
import com.appsonlab.watchmongplayer.ui.theme.WinterGold
import com.appsonlab.watchmongplayer.ui.theme.WinterPalette
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.components.MediaArtworkBox

private val HomeCoral = Color(0xFFE9482C)
private val HomePeach = Color(0xFFFDEDE6)
private val MinimalPosterSize = DpSize(44.dp * 1.30f, 65.dp * 1.30f)

private data class HomeColors(val background: Color, val card: Color, val text: Color, val muted: Color, val border: Color)

private val ChristmasColors = with(WinterPalette) { HomeColors(bg, surface, ink, muted, line) }
private val GalleryColors = HomeColors(Color(0xFF12151C), Color(0xFF20242E), Color.White, Color(0xFFB0B6C3), Color(0xFF303542))
private val AiryColors = HomeColors(Color(0xFFF7F6F3), Color.White, Color(0xFF201D1B), Color(0xFF6F6962), Color(0xFFE7E3DC))
private val MinimalColors = HomeColors(Color(0xFF111317), Color(0xFF21252D), Color(0xFFF6F7F9), Color(0xFFA8AFBC), Color(0xFF262B35))

internal data class HomeScreenSections(
    val continuing: List<MediaItem>, val airyCards: List<MediaItem>, val airyRecent: List<MediaItem>
)

internal fun homeScreenSections(library: List<MediaItem>): HomeScreenSections {
    val continuing = library.filter { it.positionMs > 5_000L && !it.isCompleted }
        .sortedByDescending { it.lastWatchedAtMs ?: 0L }.take(2)
    val continuingIds = continuing.mapTo(mutableSetOf()) { it.id }
    val cards = (continuing + library.filterNot { it.isCompleted || it.id in continuingIds }).take(2)
    val cardIds = cards.mapTo(mutableSetOf()) { it.id }
    return HomeScreenSections(continuing, cards, library.filterNot { it.id in cardIds })
}

internal fun homeGalleryColumns(width: Dp, height: Dp): Int =
    if (width >= 650.dp && width.value >= height.value * 1.5f) 3 else 2

@Composable
internal fun ThemedHomeScreen(
    state: WatchmongUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onOpenThemeFolders: () -> Unit,
    onSetSourceFilter: (ThemeSourceFilter) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onPlay: (String) -> Unit,
    onDetails: (String) -> Unit,
    onOpenPlaybackOptions: (String) -> Unit,
    onPick: () -> Unit,
    onScan: () -> Unit,
    onRemoveLibraryItems: (Collection<String>) -> Unit = {},
    navigation: @Composable () -> Unit
) {
    val theme = state.themeMode
    val library = remember(
        state.rawLocalVideos, state.disabledLocalFolders, state.hiddenLibraryIds, state.networkVideos, state.directVideos,
        state.playbackRecords, state.watchLaterIds, state.metadataCache, state.favoriteItems,
        state.activeThemeFolder, state.effectiveThemeSourceFilter
    ) { state.themeLibrary }
    val sections = remember(library) { homeScreenSections(library) }
    val filter = state.effectiveThemeSourceFilter
    val design = com.appsonlab.watchmongplayer.ui.theme.catalogStyles[theme]
    if (design != null) {
        CatalogHome(state, design, library, loadThumbnail, onOpenThemeFolders, onToggleFavorite,
            onNavigate, onPlay, onDetails, onOpenPlaybackOptions, onPick, onScan, onRemoveLibraryItems, navigation)
        return
    }
    val colors = when (theme) {
        AppThemeMode.CHRISTMAS -> ChristmasColors
        AppThemeMode.GALLERY -> GalleryColors
        AppThemeMode.AIRY -> AiryColors
        AppThemeMode.MINIMAL -> MinimalColors
        else -> return
    }
    key(theme) {
        var selectedId by rememberSaveable(filter, state.activeThemeFolder?.id) { mutableStateOf<String?>(null) }
        val selected = selectedId?.let { id -> library.firstOrNull { it.id == id } }
        val sheetOpen = theme == AppThemeMode.GALLERY && selected != null
        BackHandler(enabled = sheetOpen) { selectedId = null }

        Column(Modifier.fillMaxSize().background(if (LocalLiquidGlass.current) Color.Transparent else colors.background)) {
            HomeHeader(
                colors = colors,
                title = if (theme == AppThemeMode.CHRISTMAS) appText(R.string.ui_christmas_theater) else if (theme == AppThemeMode.AIRY) stringResource(R.string.app_name) else null,
                onOpenSources = onOpenThemeFolders,
                onSearch = { onNavigate("library") }
            )

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    theme == AppThemeMode.GALLERY -> GalleryHome(
                        library, homeGalleryColumns(maxWidth, if (sheetOpen) (maxHeight - 57.dp).coerceAtLeast(1.dp) else maxHeight),
                        filter, colors, loadThumbnail,
                        onSetSourceFilter, onPick, onScan, { selectedId = it }, sheetOpen
                    )
                    theme == AppThemeMode.MINIMAL -> ListHome(
                        library, filter, colors, loadThumbnail, onSetSourceFilter, onPick, onScan,
                        onWatchmong = { onNavigate("watchmong") },
                        onSelect = onOpenPlaybackOptions
                    )
                    theme == AppThemeMode.CHRISTMAS -> ChristmasHome(
                        library, sections.continuing.firstOrNull(), filter, loadThumbnail, onSetSourceFilter,
                        onOpenPlaybackOptions, onPlay, onPick, onScan, { onNavigate("watchmong") }
                    )
                    else -> AiryHome(
                        sections, filter, colors, loadThumbnail, onPick, onScan, onOpenPlaybackOptions,
                        onOpenSources = onOpenThemeFolders, onOpenWatchmong = { onNavigate("watchmong") }, onOpenLibrary = { onNavigate("library") },
                        onRemoveLibraryItems = onRemoveLibraryItems
                    )
                }
                if (theme == AppThemeMode.GALLERY && selected != null) {
                    GallerySheet(
                        selected, colors, loadThumbnail, state.favoriteItems.any { it.id == selected.id },
                        onClose = { selectedId = null }, onPlay = { onPlay(selected.id) },
                        onShowSynopsis = { onDetails(selected.id) },
                        onFavorite = { onToggleFavorite(selected.id) },
                        modifier = Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * 0.72f)
                    )
                }
            }
            if (!sheetOpen) navigation()
        }
    }
}

@Composable
private fun HomeHeader(colors: HomeColors, title: String?, onOpenSources: () -> Unit, onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        IconButton(onClick = onOpenSources, modifier = Modifier.size(48.dp).semantics { contentDescription = appText(R.string.ui_choose_folders_and_videos_to_display) }) {
            HomeLogo(if (colors == AiryColors) Color(0xFF151922) else colors.card)
        }
        if (title != null) {
            Text(title, color = if (colors == ChristmasColors) WinterGold else colors.text, fontFamily = if (colors == ChristmasColors) FontFamily.Serif else null, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        } else Spacer(Modifier.weight(1f))
        IconButton(onClick = onSearch) {
            Box(Modifier.size(36.dp).liquidSurface(colors.card, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Search, appText(R.string.ui_search_library), Modifier.size(19.dp), tint = colors.text)
            }
        }
    }
}

@Composable
private fun HomeLogo(background: Color, size: Dp = 31.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(background), contentAlignment = Alignment.Center) {
        Text("W", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(4.dp).clip(RoundedCornerShape(1.dp)).background(HomeCoral))
    }
}

@Composable
private fun HomeHeading(title: String, count: Int, colors: HomeColors, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = colors.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(appText(R.string.ui_title_count, count), color = colors.muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun HomeFilters(filter: ThemeSourceFilter, colors: HomeColors, onSelect: (ThemeSourceFilter) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().selectableGroup(), contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(ThemeSourceFilter.entries, key = { it.key }) {
            val active = it == filter
            Text(
                localizedLabel(it.label), color = if (active) Color.White else colors.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.clip(CircleShape).background(if (active && colors == ChristmasColors) WinterBerry else if (active) HomeCoral else colors.card)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(it) }).padding(horizontal = 11.dp, vertical = 8.dp),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionHeading(title: String, action: String, colors: HomeColors, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        Text(action, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(6.dp),
            color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HomeAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(9.dp)).background(if (primary) HomeCoral else Color(0xFF2A2E37))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (primary) Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun HomeMediaArt(media: MediaItem, loadThumbnail: suspend (String) -> Bitmap?, modifier: Modifier, wide: Boolean = false) {
    val metadata = media.metadata
    MediaArtworkBox(
        uri = media.uri.takeIf { it.startsWith("content://") }.orEmpty(),
        posterUrl = if (wide) metadata?.backdropUrl ?: metadata?.posterUrl else metadata?.posterUrl,
        fallbackColorHex = media.posterAccentColor,
        loadThumbnail = loadThumbnail, modifier = modifier, scrimAlpha = 0f,
        retryLocalArtwork = true, showArtworkPlaceholder = true
    ) {}
}

@Composable
internal fun HomeFeedArt(card: WatchmongFeedCard, modifier: Modifier) {
    MediaArtworkBox("", card.imageUrl, card.accentColorHex, { null }, modifier, scrimAlpha = 0f, showArtworkPlaceholder = true) {}
}

@Composable
private fun HomeProgress(percent: Int, colors: HomeColors, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(CircleShape).background(colors.border)) {
        if (percent > 0) Box(Modifier.fillMaxWidth(percent.coerceIn(0, 100) / 100f).height(4.dp).background(HomeCoral))
    }
}

@Composable
private fun EmptyHome(filter: ThemeSourceFilter, colors: HomeColors, onPick: () -> Unit, onScan: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().liquidSurface(colors.card, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.Movie, null, tint = colors.muted, modifier = Modifier.size(30.dp))
        Text(emptyLabel(filter), fontWeight = FontWeight.Bold, color = colors.text, fontSize = 14.sp)
        if (filter == ThemeSourceFilter.ALL || filter == ThemeSourceFilter.LOCAL) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeAction(appText(R.string.ui_open_video_file), onPick)
                HomeAction(appText(R.string.ui_add_video_folder), onScan)
            }
        }
    }
}

private fun emptyLabel(filter: ThemeSourceFilter): String = when (filter) {
    ThemeSourceFilter.LOCAL -> appText(R.string.ui_no_videos_found_on_this_device)
    ThemeSourceFilter.NETWORK -> appText(R.string.ui_no_indexed_network_videos)
    ThemeSourceFilter.FAVORITES -> appText(R.string.ui_no_favorite_videos_yet)
    ThemeSourceFilter.ALL -> appText(R.string.ui_no_videos_to_show)
}

private fun mediaMeta(media: MediaItem): String = listOfNotNull(
    (media.metadata?.year ?: media.year)?.toString(),
    displayDuration(media.durationMs).takeIf(String::isNotBlank),
    media.displaySource.takeIf(String::isNotBlank)
).joinToString(" · ")

internal fun remainingLabel(media: MediaItem): String {
    if (media.positionMs <= 5_000L) return appText(R.string.ui_from_the_beginning)
    val left = (media.durationMs - media.positionMs).coerceAtLeast(0)
    val duration = displayDuration(left)
    return if (duration.isNotBlank()) appText(R.string.ui_left, duration) else if (media.durationMs > 0L) appText(R.string.ui_less_than_a_minute_left) else appText(R.string.ui_resume)
}

@Composable
private fun ChristmasHome(
    library: List<MediaItem>, resume: MediaItem?, filter: ThemeSourceFilter,
    loadThumbnail: suspend (String) -> Bitmap?, onFilter: (ThemeSourceFilter) -> Unit,
    onSelect: (String) -> Unit, onPlay: (String) -> Unit, onPick: () -> Unit,
    onScan: () -> Unit, onWatchmong: () -> Unit
) {
    val colors = ChristmasColors
    val frame = RoundedCornerShape(16.dp)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(132.dp), modifier = Modifier.fillMaxSize().winterFoliage(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { HomeFilters(filter, colors, onFilter) }
        if (resume != null) item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().liquidSurface(colors.card, frame, colors.border)
                .clickable { onPlay(resume.id) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeMediaArt(resume, loadThumbnail, Modifier.size(50.dp, 67.dp).clip(RoundedCornerShape(7.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(appText(R.string.ui_continue_watching), color = WinterGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(resume.displayTitle, color = colors.text, fontFamily = FontFamily.Serif, fontSize = 18.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(remainingLabel(resume), color = colors.muted, fontSize = 12.sp)
                }
                Box(Modifier.size(44.dp).background(WinterBerry, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, appText(R.string.ui_resume), tint = Color.White)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(appText(R.string.ui_my_watchlist), Modifier.weight(1f), fontFamily = FontFamily.Serif, color = colors.text,
                    fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text(appText(R.string.ui_titles_3, library.size), color = WinterGold, fontSize = 12.sp)
            }
        }
        if (library.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyHome(filter, colors, onPick, onScan)
        }
        items(library, key = { it.id }) { media ->
            Column(Modifier.fillMaxWidth().liquidSurface(colors.card, frame, colors.border)
                .clickable { onSelect(media.id) }) {
                HomeMediaArt(media, loadThumbnail, Modifier.fillMaxWidth().aspectRatio(.86f).liquidArtwork())
                Box(Modifier.fillMaxWidth().height(2.dp).background(WinterGold.copy(alpha = .7f)))
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(media.displayTitle, color = colors.text, fontFamily = FontFamily.Serif, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(mediaMeta(media), color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeading(appText(R.string.ui_watchmong), appText(R.string.ui_explore_titles_2), colors, onWatchmong)
        }
    }
}

@Composable
private fun GalleryHome(
    library: List<MediaItem>, columns: Int, filter: ThemeSourceFilter, colors: HomeColors,
    loadThumbnail: suspend (String) -> Bitmap?, onSetFilter: (ThemeSourceFilter) -> Unit,
    onPick: () -> Unit, onScan: () -> Unit, onSelect: (String) -> Unit, sheetOpen: Boolean
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeHeading(appText(R.string.ui_poster_gallery), library.size, colors, Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp))
        HomeFilters(filter, colors, onSetFilter)
        if (library.isEmpty()) {
            EmptyHome(filter, colors, onPick, onScan, Modifier.padding(horizontal = 16.dp))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (sheetOpen) 215.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(library, key = { it.id }) { media ->
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onSelect(media.id) },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HomeMediaArt(media, loadThumbnail, Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp)).then(if (sheetOpen) Modifier.liquidArtwork() else Modifier))
                        Text(media.displayTitle, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().liquidSurface(Color.Transparent, RoundedCornerShape(7.dp)),
                            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun GallerySheet(
    media: MediaItem, colors: HomeColors, loadThumbnail: suspend (String) -> Bitmap?, favorite: Boolean,
    onClose: () -> Unit, onPlay: () -> Unit, onShowSynopsis: () -> Unit, onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    Column(
        modifier.fillMaxWidth().liquidSurface(colors.card, shape, colors.border, floating = true)
            .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(40.dp)) {
            Box(Modifier.align(Alignment.Center).clip(CircleShape).size(38.dp, 4.dp).background(colors.muted.copy(alpha = 0.5f)))
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(Icons.Default.Close, appText(R.string.ui_close_title_details), tint = colors.muted, modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onShowSynopsis),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeMediaArt(media, loadThumbnail, Modifier.size(57.dp, 81.dp).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(media.displayTitle, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(mediaMeta(media), color = colors.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            FavoriteButton(favorite, onFavorite)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeAction(appText(R.string.ui_play), onPlay, Modifier.weight(1f).heightIn(min = 56.dp), primary = true)
            HomeAction(appText(R.string.ui_view_synopsis), onShowSynopsis, Modifier.weight(1f).heightIn(min = 56.dp))
        }
    }
}

@Composable
private fun AiryHome(
    sections: HomeScreenSections, filter: ThemeSourceFilter, colors: HomeColors, loadThumbnail: suspend (String) -> Bitmap?,
    onPick: () -> Unit, onScan: () -> Unit, onOpenPlaybackOptions: (String) -> Unit,
    onOpenSources: () -> Unit, onOpenWatchmong: () -> Unit, onOpenLibrary: () -> Unit,
    onRemoveLibraryItems: (Collection<String>) -> Unit = {}
) {
    var pendingDelete by remember { mutableStateOf<Triple<String, String, List<String>>?>(null) }
    pendingDelete?.let { (title, message, ids) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title, color = colors.text, fontWeight = FontWeight.Bold) },
            text = { Text(message, color = colors.muted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { onRemoveLibraryItems(ids); pendingDelete = null }) {
                    Text(appText(R.string.ui_delete), color = HomeCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(appText(R.string.ui_cancel), color = colors.muted)
                }
            }
        )
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (filter == ThemeSourceFilter.ALL) {
                    Text(appText(R.string.ui_home), color = colors.text, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Text(appText(R.string.ui_continue_watching_from_your_library), color = colors.muted, fontSize = 13.sp)
                } else {
                    SectionHeading(localizedLabel(filter.label), appText(R.string.ui_change_filter), colors, onOpenSources)
                }
            }
        }
        items(sections.airyCards, key = { it.id }) { media ->
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().liquidSurface(colors.card, shape, colors.border)
                    .clickable(role = Role.Button) { onOpenPlaybackOptions(media.id) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                HomeMediaArt(media, loadThumbnail, Modifier.size(54.dp, 76.dp).clip(RoundedCornerShape(9.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(media.displayTitle, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(remainingLabel(media), color = colors.muted, fontSize = 12.sp, maxLines = 1)
                    HomeProgress(media.progressPercent, colors, Modifier.fillMaxWidth())
                }
                Box(Modifier.size(36.dp, 32.dp).clip(RoundedCornerShape(8.dp)).background(HomeCoral),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, appText(R.string.ui_playback_options), tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
        }
        if (sections.airyCards.isEmpty() && sections.airyRecent.isEmpty()) {
            item { EmptyHome(filter, colors, onPick, onScan) }
        }
        item {
            Row(
                Modifier.fillMaxWidth().liquidSurface(HomePeach, RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onOpenWatchmong).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HomeLogo(Color(0xFF151922), 35.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(appText(R.string.ui_view_on_watchmong), color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(appText(R.string.ui_title_details_reviews_and_streaming_services), color = colors.muted, fontSize = 12.sp)
                }
                Text(appText(R.string.ui_open), color = Color(0xFFB93421), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (sections.airyRecent.isNotEmpty()) {
            item {
                val deleteRecentTitle = appText(R.string.ui_library_delete_recent_title)
                val deleteRecentMsg = appText(R.string.ui_library_delete_recent_message, sections.airyRecent.size)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(appText(R.string.ui_recently_added), Modifier.weight(1f), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Black)
                    Text(
                        appText(R.string.ui_library_delete_all),
                        Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) {
                            pendingDelete = Triple(deleteRecentTitle, deleteRecentMsg, sections.airyRecent.map { it.id })
                        }.padding(horizontal = 6.dp, vertical = 4.dp),
                        color = HomeCoral,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        appText(R.string.ui_view_all_2),
                        Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onOpenLibrary).padding(horizontal = 6.dp, vertical = 4.dp),
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            items(sections.airyRecent, key = { it.id }) { media ->
                val shape = RoundedCornerShape(13.dp)
                val deleteItemTitle = appText(R.string.ui_library_delete_item_title)
                val deleteItemMsg = appText(R.string.ui_library_delete_item_message, media.displayTitle)
                Row(
                    Modifier.fillMaxWidth().liquidSurface(colors.card, shape, colors.border)
                        .clickable(role = Role.Button) { onOpenPlaybackOptions(media.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeMediaArt(media, loadThumbnail, Modifier.size(43.dp, 61.dp).clip(RoundedCornerShape(7.dp)))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(media.displayTitle, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(mediaMeta(media), color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(
                        onClick = { pendingDelete = Triple(deleteItemTitle, deleteItemMsg, listOf(media.id)) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, appText(R.string.ui_delete), tint = colors.muted, modifier = Modifier.size(18.dp))
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ListHome(
    library: List<MediaItem>, filter: ThemeSourceFilter, colors: HomeColors,
    loadThumbnail: suspend (String) -> Bitmap?,
    onSetFilter: (ThemeSourceFilter) -> Unit, onPick: () -> Unit, onScan: () -> Unit,
    onWatchmong: () -> Unit, onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeHeading(appText(R.string.ui_home), library.size, colors, Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp))
        HomeFilters(filter, colors, onSetFilter)
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).liquidSurface(colors.card, RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onWatchmong).padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(appText(R.string.ui_watchmong), color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            if (library.isEmpty()) item { EmptyHome(filter, colors, onPick, onScan) }
            items(library, key = { it.id }) { media ->
                CompactRow(media, colors, loadThumbnail, MinimalPosterSize, onClick = { onSelect(media.id) })
                HorizontalDivider(color = colors.border)
            }
        }
    }
}

@Composable
private fun CompactRow(
    media: MediaItem, colors: HomeColors, loadThumbnail: suspend (String) -> Bitmap?,
    posterSize: DpSize = DpSize(44.dp, 65.dp), onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().liquidSurface(Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HomeMediaArt(media, loadThumbnail, Modifier.size(posterSize).clip(RoundedCornerShape(6.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(media.displayTitle, color = colors.text, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = mediaMeta(media)
            if (meta.isNotBlank()) Text(meta, color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (media.progressPercent > 0) HomeProgress(media.progressPercent, colors, Modifier.fillMaxWidth(0.84f))
        }
        if (media.progressPercent > 0) Text(media.progressPercent.toString() + "%", color = Color(0xFFFF9176),
            fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
        Icon(if (favorite) Icons.Default.Star else Icons.Outlined.StarBorder,
            if (favorite) appText(R.string.ui_remove_from_favorites_2) else appText(R.string.ui_add_to_favorites_2), tint = if (favorite) Color(0xFFFFBD72) else Color(0xFFD0D4DF),
            modifier = Modifier.size(18.dp))
    }
}
