package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun PlaybackStoryDialog(media: MediaItem, favorite: Boolean, onFavorite: () -> Unit, onClose: () -> Unit) {
    val meta = media.metadata
    val context = LocalContext.current
    var selected by remember(media.id) { mutableStateOf<WatchmongCredit?>(null) }
    val person = selected
    val workUrl = WatchmongFeedRepository.mediaLink(meta?.watchmongUrl)
    if (person != null) {
        var bio by remember(person) { mutableStateOf<String?>(null) }
        LaunchedEffect(person) {
            bio = try { person.url?.let { WatchmongFeedRepository.personBio(it) }.orEmpty() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { "" }
        }
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(person.name) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CreditPortrait(person, Modifier.size(82.dp))
                val roleLabel = if (isDirectorRole(person.role)) appText(R.string.ui_director_2) else appText(R.string.ui_cast_2)
                Text(listOf(roleLabel, person.character, media.libraryTitle).filter(String::isNotBlank).joinToString(" · "))
                when {
                    bio == null -> CircularProgressIndicator(Modifier.size(20.dp))
                    !bio.isNullOrBlank() -> Text(bio.orEmpty())
                    else -> Text(appText(R.string.ui_no_biography_available))
                }
            } }, confirmButton = { person.url?.let { url ->
                TextButton(onClick = { context.openWatchmongPage(url) }) { Text(appText(R.string.ui_more_on_watchmong)) }
            } }, dismissButton = { TextButton(onClick = { selected = null }) { Text(appText(R.string.ui_back_to_synopsis)) } })
        return
    }
    AlertDialog(onDismissRequest = onClose, title = { Text(media.libraryTitle) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(listOf(appText(R.string.ui_synopsis), meta?.rating?.takeIf(String::isNotBlank)?.let { "★ " + it }).filterNotNull().joinToString(" · "),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onFavorite) { Text(if (favorite) appText(R.string.ui_favorite_3) else appText(R.string.ui_favorite_4)) }
            }
            Text(meta?.synopsis?.takeIf(String::isNotBlank) ?: appText(R.string.ui_no_synopsis_available_2))
            listOf(
                Triple(true, appText(R.string.ui_director_2), meta?.director),
                Triple(false, appText(R.string.ui_cast_3), meta?.cast)
            ).forEach { (isDirector, heading, names) ->
                val profiles = meta?.people.orEmpty().filter { if (isDirector) isDirectorRole(it.role) else isCastRole(it.role) }
                val canonicalRole = if (isDirector) "감독" else "출연"
                val extras = names.orEmpty().split(" · ", ",").map { it.trim() }
                    .filter { it.isNotBlank() && profiles.none { p -> p.name.equals(it, ignoreCase = true) } }
                val credits = profiles + extras.map { WatchmongCredit(it, canonicalRole) }
                if (credits.isNotEmpty()) {
                    Text(heading, style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(credits) { credit ->
                            Column(Modifier.width(80.dp).clickable(role = Role.Button) { selected = credit }.padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                CreditPortrait(credit, Modifier.size(54.dp))
                                Text(credit.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        } }, confirmButton = { workUrl?.let { url ->
            TextButton(onClick = { context.openWatchmongPage(url) }) { Text(appText(R.string.ui_more_about_this_title)) }
        } }, dismissButton = { TextButton(onClick = onClose) { Text(appText(R.string.ui_close)) } })
}

@Composable
private fun CreditPortrait(person: WatchmongCredit, modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Person, null)
        if (!person.photo.isNullOrBlank()) AsyncImage(model = person.photo, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
