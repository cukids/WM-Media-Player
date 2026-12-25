package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.displayDuration
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.theme.*

@Composable
private fun CatalogHeading(title: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = WmInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(action, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(5.dp),
            color = WmMuted, fontSize = 12.sp)
    }
}

@Composable
private fun CatalogProgress(percent: Int, modifier: Modifier = Modifier, track: Color = WmBg2) {
    Box(modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(track)) {
        if (percent > 0) Spacer(Modifier.fillMaxHeight().fillMaxWidth(percent.coerceIn(0,100) / 100f).background(WmAccent))
    }
}

@Composable
internal fun CatalogHome(
    state: WatchmongUiState, design: CatalogStyle, library: List<MediaItem>, load: suspend (String) -> Bitmap?,
    folders: () -> Unit, favorite: (String) -> Unit, navigate: (String) -> Unit, play: (String) -> Unit,
    details: (String) -> Unit, options: (String) -> Unit, pick: () -> Unit, scan: () -> Unit,
    removeLibraryItems: (Collection<String>) -> Unit = {},
    navigation: @Composable () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<Triple<String, String, List<String>>?>(null) }
    pendingDelete?.let { (title, message, ids) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title, color = WmInk, fontWeight = FontWeight.Bold) },
            text = { Text(message, color = WmMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { removeLibraryItems(ids); pendingDelete = null }) {
                    Text(appText(R.string.ui_delete), color = WmAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(appText(R.string.ui_cancel), color = WmMuted)
                }
            }
        )
    }
    val shape = RoundedCornerShape(design.radius)
    val inProgress = remember(library) { library.filter { it.positionMs > 5000 && !it.isCompleted }.sortedByDescending { it.lastWatchedAtMs ?: 0L } }
    val hero = inProgress.firstOrNull() ?: library.firstOrNull()
    val server = state.networkSources.firstOrNull()
    val filter = state.effectiveThemeSourceFilter
    Column(Modifier.fillMaxSize().background(if (LocalLiquidGlass.current) Color.Transparent else WmBg)) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(32.dp).background(WmAccent,CircleShape).clip(CircleShape)
                        .clickable(onClickLabel = appText(R.string.ui_choose_folders_and_videos_to_display), onClick = folders), contentAlignment = Alignment.Center) {
                        Text("W", color = design.onAccent, fontWeight = FontWeight.Black)
                    }
                    Text(stringResource(R.string.app_name), Modifier.weight(1f), color = WmInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { navigate("library") }, modifier = Modifier.size(40.dp).liquidSurface(WmSurface,CircleShape,WmLine)) {
                        Icon(Icons.Default.Search, appText(R.string.ui_search_library), tint = WmInk, modifier = Modifier.size(19.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f,false).liquidSurface(WmSurface,CircleShape,WmLine).clickable { navigate("nas") }
                        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Spacer(Modifier.size(8.dp).background(WmAccent,CircleShape))
                        Text(server?.let { "${it.name} · ${localizedLabel(it.protocol.label)} · ${state.networkSourceStatus[it.id]?.let(::localizedStatus) ?: appText(R.string.ui_saved)}" } ?: appText(R.string.ui_connect_to_a_server),
                            color = WmInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(state.activeThemeFolder?.name ?: if (filter == ThemeSourceFilter.ALL) appText(R.string.ui_visible_folders) else localizedLabel(filter.label),
                        Modifier.clip(CircleShape).clickable(onClick = folders).padding(5.dp), color = WmMuted, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (hero != null) item {
                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(design.radius + 6.dp))) {
                    HomeMediaArt(hero, load, Modifier.matchParentSize().liquidArtwork(), wide = true)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xD9000000)))))
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Spacer(Modifier.height(86.dp))
                        Text(hero.libraryTitle, Modifier.clickable { details(hero.id) }, color = Color.White,
                            fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull((hero.metadata?.year ?: hero.year)?.toString(), hero.metadata?.genres?.firstOrNull(),hero.displaySource)
                            .joinToString(" · "), color = Color.White, fontSize = 12.sp, maxLines = 1)
                        CatalogProgress(hero.progressPercent, Modifier.padding(top = 5.dp), Color.White.copy(alpha=.32f))
                        Text(remainingLabel(hero), color = Color.White, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { play(hero.id) }, shape = CircleShape, colors = ButtonDefaults.buttonColors(
                                containerColor = WmAccent, contentColor = design.onAccent)) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp))
                                Text(if (hero in inProgress) appText(R.string.ui_resume) else appText(R.string.ui_play))
                            }
                            val saved = state.favoriteItems.any { it.id == hero.id }
                            Text(if (saved) appText(R.string.ui_favorite) else appText(R.string.ui_favorite_2), Modifier.clip(CircleShape).background(Color(0x503F3F3F))
                                .border(1.dp,Color(0x75FFFFFF),CircleShape).clickable { favorite(hero.id) }.padding(11.dp),
                                color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            } else item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).liquidSurface(WmSurface,shape,WmLine).padding(16.dp)) {
                    Text(appText(R.string.ui_no_videos_to_show), color = WmInk)
                    Row { TextButton(onClick = pick) { Text(appText(R.string.ui_open_video_file)) }; TextButton(onClick = scan) { Text(appText(R.string.ui_add_video_folder)) } }
                }
            }
            if (inProgress.isNotEmpty()) {
                item { CatalogHeading(appText(R.string.ui_continue_watching), appText(R.string.ui_view_all)) { navigate("continue_watching") } }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        items(inProgress,key={it.id}) { media ->
                            Column(Modifier.width(172.dp).clickable { options(media.id) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(16f/9).clip(shape)) {
                                    HomeMediaArt(media,load,Modifier.matchParentSize(),wide=true)
                                    Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp).background(WmAccent,CircleShape)
                                        .clickable(onClickLabel = appText(R.string.ui_resume)) { play(media.id) },contentAlignment=Alignment.Center) {
                                        Icon(Icons.Default.PlayArrow,null,Modifier.size(15.dp),tint=design.onAccent)
                                    }
                                }
                                CatalogProgress(media.progressPercent)
                                Text(media.libraryTitle, color=WmInk, fontWeight=FontWeight.Bold, fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(remainingLabel(media), color=WmMuted,fontSize=11.sp)
                            }
                        }
                    }
                }
            }
            item { CatalogHeading(appText(R.string.ui_my_library), appText(R.string.ui_titles, library.size)) { navigate("library") } }
            if (library.isNotEmpty()) item {
                LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                    items(library,key={it.id}) { media ->
                        Column(Modifier.width(92.dp).clickable { options(media.id) }) {
                            HomeMediaArt(media,load,Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(shape))
                            Text(media.libraryTitle,Modifier.padding(top=4.dp),color=WmInk,fontWeight=FontWeight.Bold,fontSize=13.sp,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(media.metadata?.genres?.firstOrNull() ?: media.displaySource,color=WmMuted,fontSize=11.sp,maxLines=1)
                        }
                    }
                }
            }
            if (library.isNotEmpty()) {
                val recentItems = library.take(3)
                item {
                    val deleteRecentTitle = appText(R.string.ui_library_delete_recent_title)
                    val deleteRecentMsg = appText(R.string.ui_library_delete_recent_message, recentItems.size)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(appText(R.string.ui_recently_added), Modifier.weight(1f), color = WmInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            appText(R.string.ui_library_delete_all),
                            Modifier.clip(CircleShape).clickable(role = Role.Button) {
                                pendingDelete = Triple(deleteRecentTitle, deleteRecentMsg, recentItems.map { it.id })
                            }.padding(5.dp),
                            color = WmAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            appText(R.string.ui_view_all),
                            Modifier.clip(CircleShape).clickable(role = Role.Button) { navigate("library") }.padding(5.dp),
                            color = WmMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                items(recentItems,key={it.id}) { media ->
                    val deleteItemTitle = appText(R.string.ui_library_delete_item_title)
                    val deleteItemMsg = appText(R.string.ui_library_delete_item_message, media.libraryTitle.ifBlank { media.originalFilename })
                    Row(Modifier.fillMaxWidth().padding(horizontal=18.dp).liquidSurface(WmSurface,shape,WmLine).clickable { options(media.id) }
                        .padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        HomeMediaArt(media,load,Modifier.size(52.dp,34.dp).clip(RoundedCornerShape(7.dp)),wide=true)
                        Column(Modifier.weight(1f)) {
                            Text(media.originalFilename,color=WmInk,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(listOfNotNull(FilenameParser.formatFileSize(media.sizeBytes).takeIf { media.sizeBytes > 0 },
                                displayDuration(media.durationMs).takeIf { media.durationMs > 0 }).joinToString(" · "),
                                color=WmMuted,fontSize=11.sp)
                        }
                        Text(media.displaySource,Modifier.widthIn(max=76.dp),color=WmAccent,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        IconButton(
                            onClick = { pendingDelete = Triple(deleteItemTitle, deleteItemMsg, listOf(media.id)) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, appText(R.string.ui_delete), tint = WmMuted, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
            item { CatalogHeading(appText(R.string.ui_watchmong), appText(R.string.ui_explore_titles)) { navigate("watchmong") } }
            val trending = state.watchmongFeed.trendingMovies.ifEmpty { state.watchmongFeed.boxOffice }
            if (trending.isNotEmpty() && filter == ThemeSourceFilter.ALL) item {
                val context = androidx.compose.ui.platform.LocalContext.current
                LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    items(trending) { card ->
                        Column(Modifier.width(92.dp).clickable {
                            val link=com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository.exactLink(card)
                            if(link!=null) context.openWatchmongPage(link) else navigate("watchmong")
                        }) {
                            HomeFeedArt(card,Modifier.fillMaxWidth().aspectRatio(2f/3f).clip(shape))
                            Text(card.title,color=WmInk,maxLines=1,fontSize=12.sp,overflow=TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        navigation()
    }
}
