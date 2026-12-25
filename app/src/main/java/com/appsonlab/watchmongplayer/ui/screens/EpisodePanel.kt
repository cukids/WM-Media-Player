package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.data.metadata.WatchmongSeason
import kotlinx.coroutines.CancellationException

@Composable
internal fun EpisodePanel(current: MediaItem, files: List<MediaItem>, load: suspend (MediaItem, Int) -> WatchmongSeason,
    onPlay: (MediaItem) -> Unit, onClose: () -> Unit) {
    val ref = current.seriesEpisode() ?: return
    var season by rememberSaveable(ref.key) { mutableIntStateOf(ref.season) }
    var retry by remember { mutableIntStateOf(0) }
    var data by remember(season,retry) { mutableStateOf<WatchmongSeason?>(null) }
    var message by remember(season,retry) { mutableStateOf<String?>(null) }
    var remoteSeasons by remember(ref.key) { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(ref.key,season,retry) {
        try { data = load(current,season); remoteSeasons = data?.seasons.orEmpty() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = appText(R.string.ui_couldn_t_load_episode_information_from_watchmong) }
    }
    val withRefs = remember(files) { files.mapNotNull { f -> f.seriesEpisode()?.let { it to f } } }
    val seasons = (withRefs.map { it.first.season } + remoteSeasons + season).distinct().sorted()
    val local = withRefs.filter { it.first.season == season && it.first.number != null }.groupBy { it.first.number!! }
    val online = data?.episodes.orEmpty().associateBy { it.number }
    val numbers = (local.keys + online.keys).sorted()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxSize().clickable(onClickLabel = appText(R.string.ui_close_episodes), onClick = onClose))
            val panelWidth = minOf(maxWidth*.86f,420.dp)
            val open = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(visibleState = open, modifier = Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it } + fadeIn()) {
              Surface(Modifier.width(panelWidth).fillMaxHeight()) {
                Column(Modifier.safeDrawingPadding().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(current.metadata?.title ?: ref.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick=onClose) { Text(appText(R.string.ui_close)) }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(seasons) { s -> FilterChip(selected = s == season, onClick = { season = s }, label = { Text(appText(R.string.ui_season, s)) }) }
                    }
                    if (data == null && message == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    message?.let { Text(it); TextButton(onClick={retry++}) { Text(appText(R.string.ui_try_again)) } }
                    LazyColumn {
                        items(numbers, key={it}) { n ->
                            val ep = online[n]
                            val copies = local[n].orEmpty().map { it.second }
                            Column(Modifier.fillMaxWidth().clickable(enabled=copies.size==1) { onPlay(copies.first()) }.padding(vertical=10.dp)) {
                                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    ep?.still?.let { AsyncImage(it,null,Modifier.width(86.dp).height(50.dp),contentScale=ContentScale.Crop) }
                                    Column(Modifier.weight(1f)) {
                                        Text(appText(R.string.ui_episode, n) + ep?.title?.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty(),
                                            style=MaterialTheme.typography.titleSmall)
                                        Text(when { copies.any { it.id==current.id } -> appText(R.string.ui_now_playing_2)
                                            copies.isEmpty() -> appText(R.string.ui_not_in_your_library)
                                            copies.size > 1 -> appText(R.string.ui_select_a_file_to_play)
                                            else -> appText(R.string.ui_play) },style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Text(ep?.synopsis?.takeIf(String::isNotBlank) ?: if(data == null) "" else appText(R.string.ui_no_synopsis_for_this_episode),
                                    maxLines=3,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                                if(copies.size>1) copies.forEach { f -> TextButton(onClick={onPlay(f)}) { Text(f.originalFilename) } }
                            }
                            HorizontalDivider()
                        }
                        if (numbers.isEmpty() && data != null) item { Text(appText(R.string.ui_no_episodes_to_show_for_this_season)) }
                    }
                }
            }
          }
        }
    }
}

@Composable
internal fun <T> FolderEpisodes(title: String, files: List<T>, label: (T) -> String, onPlay: (T) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = {
        LazyColumn(Modifier.fillMaxWidth()) { items(files.size) { i ->
            TextButton(onClick={onPlay(files[i])},modifier=Modifier.fillMaxWidth()) { Text(label(files[i]), Modifier.fillMaxWidth()) }
        } }
    }, confirmButton={ TextButton(onClick=onClose) { Text(appText(R.string.ui_close)) } })
}
