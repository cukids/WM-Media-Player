package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun WatchmongWorkPicker(
    initialQuery: String,
    onLinkWork: suspend (WatchmongMetadata) -> Boolean,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf<List<WatchmongMetadata>>(emptyList()) }
    val scope = rememberCoroutineScope()

    suspend fun save(work: WatchmongMetadata) {
        busy = true
        try {
            if (onLinkWork(work)) onDismiss()
            else message = appText(R.string.ui_couldn_t_save_this_title_match)
        } finally {
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appText(R.string.ui_link_a_watchmong_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(appText(R.string.ui_title_or_watchmong_url)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                if (busy) Text(appText(R.string.ui_loading))
                if (!busy && message.isNotBlank()) Text(message)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                    items(matches, key = { it.watchmongUrl }) { match ->
                        TextButton(
                            onClick = { scope.launch { save(match) } },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val type = if (match.watchmongUrl.contains("media=tv")) "TV" else appText(R.string.ui_movie)
                            Text(listOfNotNull(match.title, match.year?.toString(), type).joinToString(" · "))
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(appText(R.string.ui_close)) } },
        confirmButton = {
            Button(
                enabled = query.isNotBlank() && !busy,
                onClick = {
                    scope.launch {
                        val input = query.trim()
                        val link = WatchmongFeedRepository.mediaLink(input)
                        if (link != null) {
                            save(WatchmongMetadata(queryKey = "", title = initialQuery, watchmongUrl = link))
                            return@launch
                        }
                        if (input.startsWith("https://", true) || input.startsWith("http://", true)) {
                            message = appText(R.string.ui_enter_the_detail_url_of_a_watchmong_movie)
                            return@launch
                        }
                        busy = true
                        message = ""
                        matches = emptyList()
                        try {
                            var failure: Throwable? = null
                            matches = listOf("movie", "tv").flatMap { type ->
                                WatchmongFeedRepository.searchWorks(input, mediaType = type).fold(
                                    onSuccess = { it },
                                    onFailure = {
                                        if (it is CancellationException) throw it
                                        failure = it
                                        emptyList()
                                    }
                                )
                            }.mapNotNull { card ->
                                WatchmongFeedRepository.exactLink(card)?.let { url ->
                                    WatchmongMetadata(
                                        queryKey = "", title = card.title, year = card.releaseYear,
                                        watchmongUrl = url, posterUrl = card.imageUrl,
                                        synopsis = card.overview, rating = card.rating
                                    )
                                }
                            }.distinctBy { it.watchmongUrl }
                            if (matches.isEmpty()) message = failure?.message ?: appText(R.string.ui_no_matching_titles)
                        } finally {
                            busy = false
                        }
                    }
                }
            ) { Text(if (WatchmongFeedRepository.mediaLink(query.trim()) != null) appText(R.string.ui_link_url) else appText(R.string.ui_search)) }
        }
    )
}
