package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.displaySource
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.displayDuration
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.WatchmongCredit
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.components.MediaArtworkBox
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBg2
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    media: MediaItem,
    loadThumbnail: suspend (String) -> Bitmap?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onRefreshMetadata: () -> Unit,
    onLinkWork: suspend (WatchmongMetadata) -> Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val meta = media.metadata
    val workLink = WatchmongFeedRepository.mediaLink(meta?.watchmongUrl)
    var showWorkPicker by rememberSaveable(media.id) { mutableStateOf(false) }
    var selectedPerson by remember(media.id) { mutableStateOf<WatchmongCredit?>(null) }

    // Automatically load full cast/director credits when opening library detail if not yet loaded
    LaunchedEffect(media.id, meta?.peopleLoaded) {
        if (meta?.peopleLoaded != true) {
            onRefreshMetadata()
        }
    }

    if (showWorkPicker) {
        WatchmongWorkPicker(
            initialQuery = FilenameParser.parse(media.originalFilename).cleanTitle,
            onLinkWork = onLinkWork,
            onDismiss = { showWorkPicker = false }
        )
    }

    selectedPerson?.let { person ->
        LibraryPersonDetailDialog(
            person = person,
            workTitle = media.displayTitle,
            onOpenWatchmong = { url -> context.openWatchmongPage(url) },
            onDismiss = { selectedPerson = null }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            MenuBackButton(onClick = onBack)
            TextButton(onClick = onRefreshMetadata) { Text(appText(R.string.ui_refresh_watchmong_details), color = WmMuted, fontSize = 12.sp) }
        }

        MediaArtworkBox(
            uri = media.uri,
            posterUrl = meta?.backdropUrl ?: meta?.posterUrl,
            fallbackColorHex = media.posterAccentColor,
            loadThumbnail = loadThumbnail,
            modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp))
        ) {
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text(
                    text = listOfNotNull((meta?.year ?: media.year)?.toString(), localizedLabel(media.mediaType)).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = media.displayTitle, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val dur = displayDuration(media.durationMs)
            if (dur.isNotBlank()) MetaChip(dur)
            val size = FilenameParser.formatFileSize(media.sizeBytes)
            if (size.isNotBlank()) MetaChip(size)
            if (!meta?.rating.isNullOrBlank()) MetaChip("★ ${meta?.rating}")
        }

        val synopsis = meta?.synopsis.orEmpty()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(appText(R.string.ui_synopsis), color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                text = synopsis.ifBlank { appText(R.string.ui_no_synopsis_available) },
                color = if (synopsis.isBlank()) WmMuted else WmInk,
                fontSize = 13.5.sp,
                lineHeight = 20.sp
            )
        }

        // Interactive Director & Cast cards with detail view on tap
        val directorProfiles = meta?.people.orEmpty().filter { isDirectorRole(it.role) }
        val extraDirectors = meta?.director.orEmpty()
            .split(" · ", ",")
            .map { it.trim() }
            .filter { name -> name.isNotBlank() && directorProfiles.none { it.name.equals(name, ignoreCase = true) } }
            .map { WatchmongCredit(name = it, role = "감독") }
        val directorCredits = directorProfiles + extraDirectors

        val castProfiles = meta?.people.orEmpty().filter { isCastRole(it.role) }
        val extraCast = meta?.cast.orEmpty()
            .split(" · ", ",")
            .map { it.trim() }
            .filter { name -> name.isNotBlank() && castProfiles.none { it.name.equals(name, ignoreCase = true) } }
            .map { WatchmongCredit(name = it, role = "출연") }
        val castCredits = (castProfiles + extraCast).take(20)

        if (directorCredits.isNotEmpty()) {
            LibraryCreditsSection(
                heading = appText(R.string.ui_director_2),
                credits = directorCredits,
                showCharacter = false,
                onSelectPerson = { selectedPerson = it }
            )
        }

        if (castCredits.isNotEmpty()) {
            LibraryCreditsSection(
                heading = appText(R.string.ui_cast_3),
                credits = castCredits,
                showCharacter = true,
                onSelectPerson = { selectedPerson = it }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val genres = meta?.genres.orEmpty()
            if (genres.isNotEmpty()) InfoLine(appText(R.string.ui_genre), genres.joinToString(" · "))
            if (!meta?.ottSummary.isNullOrBlank()) InfoLine(appText(R.string.ui_streaming_service), meta?.ottSummary.orEmpty())
            InfoLine(appText(R.string.ui_file), media.originalFilename)
            InfoLine(appText(R.string.ui_location), media.displaySource)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPlay,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WmAccent)
            ) { Text(if (media.positionMs > 5_000L) appText(R.string.ui_resume) else appText(R.string.ui_play_2), fontWeight = FontWeight.Black) }

            OutlinedButton(
                onClick = {
                    if (workLink != null) context.openWatchmongPage(workLink) else showWorkPicker = true
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text(if (workLink != null) appText(R.string.ui_view_details_on_watchmong_2) else appText(R.string.ui_link_a_watchmong_title), color = WmInk, fontWeight = FontWeight.Bold) }
        }


        OutlinedButton(
            onClick = onToggleWatchLater,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = if (media.isInWatchLater) appText(R.string.ui_in_watch_later) else appText(R.string.ui_watch_later),
                color = if (media.isInWatchLater) Color(0xFF7FE0AC) else WmInk,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
            Text(if (isFavorite) appText(R.string.ui_remove_from_favorites) else appText(R.string.ui_add_to_favorites))
        }
        Spacer(Modifier.height(8.dp))
    }
}

internal fun isDirectorRole(role: String): Boolean {
    val r = role.trim().lowercase()
    return r == "감독" || r == "director"
}

internal fun isCastRole(role: String): Boolean {
    val r = role.trim().lowercase()
    return r == "출연" || r == "cast" || r == "actor" || !isDirectorRole(role)
}

@Composable
private fun LibraryCreditsSection(
    heading: String,
    credits: List<WatchmongCredit>,
    showCharacter: Boolean,
    onSelectPerson: (WatchmongCredit) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(heading, color = WmInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(credits, key = { "${it.role}_${it.url ?: it.name}_${it.character}" }) { person ->
                Column(
                    modifier = Modifier
                        .width(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WmBg2)
                        .border(1.dp, WmLine, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onSelectPerson(person) }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(WmSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = WmMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        if (!person.photo.isNullOrBlank()) {
                            AsyncImage(
                                model = person.photo,
                                contentDescription = person.name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Text(
                        text = person.name,
                        color = WmInk,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp
                    )
                    if (showCharacter && person.character.isNotBlank()) {
                        Text(
                            text = person.character,
                            color = WmMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPersonDetailDialog(
    person: WatchmongCredit,
    workTitle: String,
    onOpenWatchmong: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var bio by remember(person) { mutableStateOf<String?>(null) }
    LaunchedEffect(person) {
        bio = try {
            person.url?.let { WatchmongFeedRepository.personBio(it) }.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(person.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(38.dp))
                    if (!person.photo.isNullOrBlank()) {
                        AsyncImage(
                            model = person.photo,
                            contentDescription = person.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
                val subtitle = listOf(
                    if (isDirectorRole(person.role)) appText(R.string.ui_director_2) else appText(R.string.ui_cast_2),
                    person.character,
                    workTitle
                ).filter(String::isNotBlank).joinToString(" · ")
                Text(subtitle, color = WmMuted, fontSize = 12.5.sp)
                when {
                    bio == null -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    !bio.isNullOrBlank() -> Text(bio.orEmpty(), fontSize = 13.5.sp, lineHeight = 20.sp)
                    else -> Text(appText(R.string.ui_no_biography_available), color = WmMuted, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            person.url?.let { url ->
                TextButton(onClick = { onOpenWatchmong(url) }) {
                    Text(appText(R.string.ui_more_on_watchmong))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appText(R.string.ui_close))
            }
        }
    )
}

@Composable
private fun MetaChip(text: String) {
    Text(
        text = text,
        color = WmInk,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(WmSurface)
            .border(1.dp, WmLine, RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

@Composable
internal fun WatchmongCredits(directors: String, cast: String) {
    if (directors.isNotBlank()) Text(appText(R.string.ui_director, directors), color = WmMuted, fontSize = 12.sp)
    if (cast.isNotBlank()) Text(appText(R.string.ui_cast, cast), color = WmMuted, fontSize = 12.sp)
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(WmBg2).border(1.dp, WmLine, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = WmMuted, fontSize = 12.5.sp)
        Text(value, color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}
