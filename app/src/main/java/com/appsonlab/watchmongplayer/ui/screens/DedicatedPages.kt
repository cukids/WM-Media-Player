package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.i18n.displayLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.ui.theme.liquidPopup
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.ensureActive
import com.appsonlab.watchmongplayer.domain.model.seriesEpisode
import com.appsonlab.watchmongplayer.domain.model.seriesShelves
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.WatchmongCredit
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.safeDrawingPadding
import com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.LibraryViewMode
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.components.WatchmongLogo
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBg2
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

/** Dedicated Continue Watching individual page */
@Composable
fun ContinueWatchingPage(
    state: WatchmongUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onBack: () -> Unit,
    onOpenPlaybackOptions: (String) -> Unit,
    onRemoveRecord: (String) -> Unit
) {
    val continuing = state.themeContinueWatching
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            MenuBackButton(onClick = onBack)
            Text(appText(R.string.ui_continue_watching_2, continuing.size), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        if (continuing.isEmpty()) {
            item { Text(appText(R.string.ui_nothing_to_resume_yet_your_position_is_saved), color = WmMuted, fontSize = 13.sp) }
        } else {
            items(continuing, key = { "cp_${it.id}" }) { media ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ContinueWatchingCard(media = media, loadThumbnail = loadThumbnail, onClick = { onOpenPlaybackOptions(media.id) })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onRemoveRecord(media.id) }) {
                            Text(appText(R.string.ui_remove_from_continue_watching), color = WmMuted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Dedicated Library individual page with Grid(썸네일) / List(리스트) toggle + source filter */
private data class LibraryDeletePrompt(val title: String, val message: String, val ids: List<String>)

@Composable
fun LibraryPage(
    state: WatchmongUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onBack: () -> Unit,
    onOpenThemeFolders: () -> Unit,
    onSetSourceFilter: (ThemeSourceFilter) -> Unit,
    onSetViewMode: (LibraryViewMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenPlaybackOptions: (String) -> Unit,
    onLoadGenres: () -> Unit,
    onRefreshLibrary: () -> Unit = {},
    onRemoveLibraryItems: (Collection<String>) -> Unit = {},
    onRestoreHiddenLibraryItems: () -> Unit = {}
) {
    var sortBy by remember { mutableStateOf("title") }
    var groupMode by rememberSaveable { mutableStateOf("title") }
    var selectedGenre by rememberSaveable { mutableStateOf<String?>(null) }
    val library = state.browsableLibrary
    val sourceFilter = state.effectiveLibrarySourceFilter
    val posterColumns = if (state.themeMode == AppThemeMode.GALLERY) 2 else 3
    androidx.compose.runtime.LaunchedEffect(state.activeLibraryFolder?.id, sourceFilter) {
        selectedGenre = null
    }
    val sorted = remember(library, sortBy, state.searchQuery) {
        val searched = if (state.searchQuery.isBlank()) library
        else {
            val q = state.searchQuery.lowercase()
            library.filter { it.libraryTitle.lowercase().contains(q) || it.originalFilename.lowercase().contains(q) }
        }
        when (sortBy) {
            "recent" -> searched.sortedByDescending { it.lastWatchedAtMs }
            "size" -> searched.sortedByDescending { it.sizeBytes }
            "duration" -> searched.sortedByDescending { it.durationMs }
            else -> searched.sortedBy { it.libraryTitle.lowercase() }
        }
    }
    val genres = remember(sorted) { sorted.flatMap { it.metadata?.genres.orEmpty() }.toSortedSet().toList() }
    val matchingFiles = if (groupMode == "genre" && selectedGenre != null) {
        sorted.filter { item ->
            val tags = item.metadata?.genres.orEmpty()
            if (selectedGenre == UNCATEGORIZED) tags.isEmpty() else selectedGenre in tags
        }
    } else sorted
    val shelves = remember(matchingFiles) { seriesShelves(matchingFiles) { it.seriesEpisode() } }
    val byId = remember(shelves) { shelves.associateBy { it.first.id } }
    var openSeries by rememberSaveable { mutableStateOf<String?>(null) }
    val filtered = remember(shelves) { shelves.map { shelf ->
        val series = shelf.series
        if (series == null) shelf.first else {
            val name = shelf.first.metadata?.title ?: series.title
            shelf.first.copy(title = name, originalFilename = appText(R.string.ui_episodes, name, shelf.members.size))
        }
    } }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var deletePrompt by remember { mutableStateOf<LibraryDeletePrompt?>(null) }

    fun shelfMemberIds(id: String): List<String> = byId[id]?.members?.map { it.id } ?: listOf(id)

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    val deleteItemTitle = appText(R.string.ui_library_delete_item_title)
    val deleteManyTitle = appText(R.string.ui_library_delete_many_title)

    fun requestSingleDelete(media: MediaItem) {
        val ids = shelfMemberIds(media.id)
        val label = media.libraryTitle.ifBlank { media.originalFilename }
        deletePrompt = LibraryDeletePrompt(
            title = deleteItemTitle,
            message = if (ids.size > 1) "$label (${ids.size})" else label,
            ids = ids
        )
    }

    fun open(id: String, single: (String) -> Unit) {
        if (selectionMode) {
            toggleSelection(id)
        } else if (byId[id]?.series != null) {
            openSeries = id
        } else {
            single(id)
        }
    }

    deletePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { deletePrompt = null },
            title = { Text(prompt.title, color = WmInk, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (prompt.ids.size == 1) appText(R.string.ui_library_delete_item_message, prompt.message)
                    else appText(R.string.ui_library_delete_many_message, prompt.ids.size),
                    color = WmMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveLibraryItems(prompt.ids)
                        selectedIds = selectedIds - prompt.ids.toSet()
                        if (selectedIds.isEmpty()) selectionMode = false
                        deletePrompt = null
                    }
                ) { Text(appText(R.string.ui_delete), color = WmAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deletePrompt = null }) {
                    Text(appText(R.string.ui_cancel), color = WmMuted)
                }
            }
        )
    }
    openSeries?.let(byId::get)?.let { shelf ->
        FolderEpisodes(shelf.first.metadata?.title ?: shelf.series!!.title, shelf.members,
            { "${it.seriesEpisode()?.displayLabel.orEmpty()} · ${it.originalFilename}" },
            { openSeries = null; onOpenPlaybackOptions(it.id) }, { openSeries = null })
    }
    androidx.compose.runtime.LaunchedEffect(groupMode, library.size, state.autoMatchWatchmong) {
        if (groupMode == "genre" && library.isNotEmpty()) onLoadGenres()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuBackButton(onClick = onBack)
                Spacer(Modifier.weight(1f))
                if (filtered.isNotEmpty() || selectionMode) {
                    OutlinedButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            if (selectionMode) appText(R.string.ui_library_done) else appText(R.string.ui_library_edit_list),
                            color = if (selectionMode) WmInk else WmAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                OutlinedButton(onClick = onRefreshLibrary, shape = RoundedCornerShape(8.dp)) { Text(appText(R.string.ui_refresh), color = WmAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                IconButton(
                    onClick = {
                        onSetViewMode(
                            if (state.libraryViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
                        )
                    }
                ) {
                    Icon(
                        if (state.libraryViewMode == LibraryViewMode.GRID) Icons.Default.ViewList else Icons.Default.GridView,
                        contentDescription = appText(R.string.ui_switch_view),
                        tint = WmInk
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(appText(R.string.ui_my_library_2, filtered.size), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
                if (state.hiddenLibraryIds.isNotEmpty()) {
                    TextButton(onClick = onRestoreHiddenLibraryItems) {
                        Text(appText(R.string.ui_library_restore_hidden, state.hiddenLibraryIds.size), color = WmAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            ThemeFolderButton(state.activeLibraryFolder, onClick = onOpenThemeFolders)
        }
        if (selectionMode) {
            item {
                val visibleIds = filtered.map { it.id }.toSet()
                val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidSurface(WmSurface, RoundedCornerShape(10.dp), WmLine)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        appText(R.string.ui_library_selected_count, selectedIds.size),
                        color = WmInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { selectedIds = if (allSelected) emptySet() else visibleIds }
                    ) {
                        Text(
                            if (allSelected) appText(R.string.ui_library_clear_selection) else appText(R.string.ui_library_select_all),
                            color = WmInk,
                            fontSize = 11.5.sp
                        )
                    }
                    TextButton(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val idsToDelete = selectedIds.flatMap(::shelfMemberIds).distinct()
                            if (idsToDelete.isNotEmpty()) {
                                deletePrompt = LibraryDeletePrompt(deleteManyTitle, "", idsToDelete)
                            }
                        }
                    ) {
                        Text(
                            appText(R.string.ui_library_delete_selected),
                            color = if (selectedIds.isNotEmpty()) WmAccent else WmMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        enabled = filtered.isNotEmpty(),
                        onClick = {
                            val idsToDelete = filtered.flatMap { shelfMemberIds(it.id) }.distinct()
                            if (idsToDelete.isNotEmpty()) {
                                deletePrompt = LibraryDeletePrompt(deleteManyTitle, "", idsToDelete)
                            }
                        }
                    ) {
                        Text(
                            appText(R.string.ui_library_delete_all),
                            color = WmAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            if (state.themeMode.template != null) {
                ThemeSourceTabs(sourceFilter, onSelect = onSetSourceFilter)
            } else {
                val networkSelected = sourceFilter == ThemeSourceFilter.NETWORK
                FilterChip(
                    selected = networkSelected,
                    onClick = { onSetSourceFilter(if (networkSelected) ThemeSourceFilter.ALL else ThemeSourceFilter.NETWORK) },
                    label = { Text(appText(R.string.ui_network)) }
                )
            }
        }

        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(appText(R.string.ui_search_by_title_or_file_name), fontSize = 13.sp) }
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("title" to appText(R.string.ui_by_title), "folder" to appText(R.string.ui_by_folder), "genre" to appText(R.string.ui_by_genre)).forEach { (mode, title) ->
                    androidx.compose.material3.FilterChip(
                        selected = groupMode == mode,
                        onClick = { groupMode = mode },
                        label = { Text(title) }
                    )
                }
            }
        }
        if (groupMode == "genre") item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val tags = listOf<String?>(null) + genres +
                    if (sorted.any { it.metadata?.genres.isNullOrEmpty() }) listOf(UNCATEGORIZED) else emptyList()
                items(tags, key = { it ?: "" }) { genre ->
                    androidx.compose.material3.FilterChip(
                        selected = selectedGenre == genre,
                        onClick = { selectedGenre = genre },
                        label = { Text(genre?.let { if (it == UNCATEGORIZED) appText(R.string.ui_uncategorized) else it } ?: appText(R.string.ui_all)) }
                    )
                }
            }
            if (state.isLoadingLibraryGenres) Text(appText(R.string.ui_loading_genres_from_watchmong), color = WmMuted, fontSize = 12.sp)
            else if (state.autoMatchWatchmong && sorted.any { it.metadata?.genres.isNullOrEmpty() }) {
                TextButton(onClick = onLoadGenres) { Text(appText(R.string.ui_reload_genres)) }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(appText(R.string.ui_sort), color = WmMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                listOf("title" to appText(R.string.ui_title), "recent" to appText(R.string.ui_newest), "size" to appText(R.string.ui_file_size), "duration" to appText(R.string.ui_duration)).forEach { (key, label) ->
                    val on = sortBy == key
                    Text(
                        text = label,
                        color = if (on) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else WmMuted,
                        fontSize = 11.sp,
                        fontWeight = if (on) FontWeight.Black else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (on) WmAccent else WmSurface)
                            .border(1.dp, if (on) WmAccent else WmLine, RoundedCornerShape(99.dp))
                            .clickable { sortBy = key }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item { Text(if (groupMode == "genre" && selectedGenre != null) appText(R.string.ui_no_videos_in_this_genre)
                else if (sourceFilter == ThemeSourceFilter.NETWORK) appText(R.string.ui_no_indexed_network_videos)
                else if (state.activeLibraryFolder != null) appText(R.string.ui_no_videos_in_the_selected_folders)
                else appText(R.string.ui_no_videos_to_show_check_your_video_folders), color = WmMuted, fontSize = 13.sp) }
        } else if (groupMode == "folder") {
            val byFolder = filtered.groupBy { it.folderLabel.ifBlank { it.sourceLabel } }
            byFolder.forEach { (folderName, itemsInFolder) ->
                item(key = "grp_$folderName") {
                    Text("$folderName (${itemsInFolder.size})", color = WmInk, fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                }
                items(itemsInFolder, key = { "grp_item_${it.id}" }) { media ->
                    MediaListRow(
                        media = media,
                        loadThumbnail = loadThumbnail,
                        isSelectionMode = selectionMode,
                        isSelected = media.id in selectedIds,
                        onDeleteClick = { requestSingleDelete(media) },
                        onClick = { open(media.id, onOpenPlaybackOptions) }
                    )
                }
            }
        } else if (state.libraryViewMode == LibraryViewMode.GRID) {
            val rows = filtered.chunked(posterColumns)
            items(rows.size) { idx ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows[idx].forEach { media ->
                        MediaPosterTile(
                            media = media,
                            loadThumbnail = loadThumbnail,
                            modifier = Modifier.weight(1f),
                            isSelectionMode = selectionMode,
                            isSelected = media.id in selectedIds,
                            onDeleteClick = { requestSingleDelete(media) },
                            onClick = { open(media.id, onOpenDetail) }
                        )
                    }
                    repeat(posterColumns - rows[idx].size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            items(filtered, key = { "lib_list_${it.id}" }) { media ->
                MediaListRow(
                    media = media,
                    loadThumbnail = loadThumbnail,
                    isSelectionMode = selectionMode,
                    isSelected = media.id in selectedIds,
                    onDeleteClick = { requestSingleDelete(media) },
                    onClick = { open(media.id, onOpenPlaybackOptions) }
                )
            }
        }
    }


}

@Composable
fun WatchmongHubPage(
    state: WatchmongUiState,
    onBack: () -> Unit,
    onRefreshFeed: () -> Unit,
    onLoadMore: (WatchmongMenuType) -> Unit,
    onOpenMyInfo: () -> Unit = {}
) {
    var selectedCard by remember { mutableStateOf<WatchmongFeedCard?>(null) }
    val visibleMenus = remember(state.enabledWatchmongMenus) {
        WatchmongMenuType.resolveVisibleMenus(state.enabledWatchmongMenus, BuildConfig.PLAY_RELEASE)
    }
    var selectedKey by rememberSaveable { mutableStateOf(visibleMenus.first().key) }
    val menu = visibleMenus.firstOrNull { it.key == selectedKey } ?: visibleMenus.first()
    val focusManager = LocalFocusManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var searchAttempt by remember { mutableStateOf(0) }
    var requestedSearchPage by remember { mutableStateOf(1) }
    var searchNextPage by remember { mutableStateOf<Int?>(null) }
    var searchResults by remember { mutableStateOf<List<WatchmongFeedCard>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }

    fun resetSearch() {
        requestedSearchPage = 1
        searchNextPage = null
        searchResults = emptyList()
        searchError = null
    }
    fun submitSearch() {
        val query = searchQuery.trim()
        if (query.isEmpty()) return
        focusManager.clearFocus()
        resetSearch()
        submittedQuery = query
        searchAttempt++
    }

    LaunchedEffect(submittedQuery, searchAttempt, requestedSearchPage) {
        val query = submittedQuery
        if (query.isBlank()) {
            isSearching = false
            return@LaunchedEffect
        }
        searchError = null
        isSearching = true
        val result = WatchmongFeedRepository.searchWorksPage(query, requestedSearchPage)
        kotlin.coroutines.coroutineContext.ensureActive()
        result.onSuccess { page ->
            searchResults = (searchResults + page.cards).distinctBy { it.url }
            searchNextPage = page.nextPage
        }.onFailure { error ->
            searchError = error.message ?: appText(R.string.ui_couldn_t_load_search_results)
        }
        isSearching = false
    }

    val searching = submittedQuery.isNotBlank()
    val cards = if (searching) searchResults else state.watchmongFeed.itemsForMenu(menu)
    val loading = if (searching) isSearching else state.isLoadingWatchmongFeed || menu in state.watchmongLoadingMore
    val pageFailed = if (searching) searchError != null else menu in state.watchmongPageErrors
    val nextPage = if (searching) searchNextPage else {
        (state.watchmongNextPages[menu] ?: 2).takeIf { it > 0 && WatchmongFeedRepository.supportsLoadMore(menu) }
    }
    val requestNext: (() -> Unit)? = nextPage?.takeIf { !loading && !pageFailed && cards.isNotEmpty() }?.let { page ->
        { if (searching) requestedSearchPage = page else onLoadMore(menu) }
    }
    val retry: (() -> Unit)? = when {
        searching && pageFailed -> ({ searchAttempt++ })
        pageFailed -> ({ onLoadMore(menu) })
        !searching && cards.isEmpty() && !loading -> onRefreshFeed
        else -> null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuBackButton(onClick = onBack)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WatchmongLogo(size = 34.dp)
                Text(appText(R.string.ui_watchmong), modifier = Modifier.weight(1f), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
                if (!BuildConfig.PLAY_RELEASE) {
                    val unread = state.watchmongMyInfo?.notifications?.totalUnread ?: 0
                    TextButton(onClick = onOpenMyInfo) { Text(if (unread > 0) appText(R.string.ui_my_account, unread) else appText(R.string.ui_my_account_2)) }
                }
                OutlinedButton(onClick = onRefreshFeed, enabled = !state.isLoadingWatchmongFeed) {
                    Text(appText(R.string.ui_refresh))
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                trailingIcon = {
                    IconButton(onClick = ::submitSearch, enabled = searchQuery.isNotBlank()) {
                        Icon(Icons.Default.Search, contentDescription = appText(R.string.ui_search), tint = WmAccent)
                    }
                },
                placeholder = { Text(appText(R.string.ui_search_watchmong), color = WmMuted, fontSize = 13.sp) }
            )
        }
        if (searching) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(appText(R.string.ui_search_results), color = WmInk, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    focusManager.clearFocus()
                    searchQuery = ""
                    submittedQuery = ""
                    resetSearch()
                }) { Text(appText(R.string.ui_clear_search)) }
            }
        }
        val menuStrip = rememberLazyListState()
        var showMenus by remember { mutableStateOf(false) }
        LaunchedEffect(menu.key, visibleMenus) { menuStrip.scrollToItem(visibleMenus.indexOf(menu)) }
        fun chooseMenu(type: WatchmongMenuType) {
            submittedQuery = ""
            searchQuery = ""
            resetSearch()
            selectedKey = type.key
            showMenus = false
        }
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(modifier = Modifier.weight(1f), state = menuStrip, contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleMenus, key = { it.key }) { item ->
                    FilterChip(selected = !searching && item == menu, onClick = { chooseMenu(item) },
                        label = { Text(localizedLabel(item.label), maxLines = 1) })
                }
            }
            Box {
                IconButton(onClick = { showMenus = true }) {
                    Icon(androidx.compose.material.icons.Icons.Default.ArrowDropDown, contentDescription = appText(R.string.ui_show_all_selected_watchmong_sections))
                }
                androidx.compose.material3.DropdownMenu(expanded = showMenus, onDismissRequest = { showMenus = false }) {
                    visibleMenus.forEach { item ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(localizedLabel(item.label)) }, onClick = { chooseMenu(item) })
                    }
                }
            }
        }
        key(if (searching) "search:$submittedQuery" else menu.key) {
            WatchmongWorkGrid(
                modifier = Modifier.weight(1f),
                cards = cards,
                nextPage = nextPage,
                onLoadMore = requestNext,
                onRetryMore = retry,
                isLoading = loading,
                emptyText = if (searching) searchError?.let(::localizedStatus) ?: appText(R.string.ui_no_results_found)
                    else state.watchmongFeedError?.let(::localizedStatus) ?: appText(R.string.ui_nothing_to_show_yet),
                onSelect = { selectedCard = it }
            )
        }
    }

    selectedCard?.let { WatchmongWorkDialog(it) { selectedCard = null } }
}

@Composable
internal fun WatchmongWorkDialog(
    card: WatchmongFeedCard,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var selectedDetail by remember(card.url, card.id) {
        mutableStateOf<com.appsonlab.watchmongplayer.data.metadata.WatchmongWorkDetail?>(null)
    }
    var isLoadingDetail by remember(card.url, card.id) { mutableStateOf(true) }
    var synopsisExpanded by remember(card.url, card.id) { mutableStateOf(false) }

    LaunchedEffect(card.url, card.id) {
        val detail = WatchmongFeedRepository.fetchWorkDetail(card).getOrNull()
        kotlin.coroutines.coroutineContext.ensureActive()
        selectedDetail = detail
        isLoadingDetail = false
    }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure {
                android.widget.Toast.makeText(
                    context,
                    appText(R.string.ui_couldn_t_open_the_browser),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
    }

    val detail = selectedDetail
    val displayTitle = detail?.title?.ifBlank { card.title } ?: card.title
    val originalTitle = (detail?.originalTitle?.ifBlank { card.originalTitle } ?: card.originalTitle)
        .takeIf { it.isNotBlank() && !it.equals(displayTitle, ignoreCase = true) }
        .orEmpty()
    val posterUrl = detail?.posterUrl?.takeIf(String::isNotBlank) ?: card.imageUrl
    val releaseDate = detail?.releaseDate?.ifBlank { card.releaseYear?.toString().orEmpty() }
        ?: card.releaseYear?.toString().orEmpty()
    val rating = (detail?.rating?.ifBlank { card.rating } ?: card.rating)
        .takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
        .orEmpty()
    val genres = detail?.genres.orEmpty()
    val overviewText = detail?.overview?.ifBlank { card.overview } ?: card.overview

    val directorProfiles = detail?.people.orEmpty().filter { it.role == "감독" }
    val extraDirectors = detail?.directors.orEmpty()
        .filter { name -> name.isNotBlank() && directorProfiles.none { it.name.equals(name, ignoreCase = true) } }
        .map { WatchmongCredit(name = it, role = "감독") }
    val directorCredits = directorProfiles + extraDirectors

    val castProfiles = detail?.people.orEmpty().filter { it.role == "출연" }
    val extraCast = detail?.cast.orEmpty()
        .filter { name -> name.isNotBlank() && castProfiles.none { it.name.equals(name, ignoreCase = true) } }
        .map { WatchmongCredit(name = it, role = "출연") }
    val castCredits = (castProfiles + extraCast).take(20)

    val link = WatchmongFeedRepository.exactLink(card)
    val accentBlue = Color(0xFF5FA8FF)
    val characterBlue = Color(0xFF6B8BB8)
    val ratingAmber = Color(0xFFF5A623)

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar: circular translucent '<' back button + centered title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = appText(R.string.ui_go_back),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = displayTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    )
                    Spacer(Modifier.size(38.dp))
                }

                // Scrollable detail body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Header: Left rounded vertical poster + Right metadata stack
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(114.dp)
                                .height(166.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A1D24)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!posterUrl.isNullOrBlank()) {
                                coil.compose.AsyncImage(
                                    model = posterUrl,
                                    contentDescription = displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = displayTitle,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = displayTitle,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 25.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (originalTitle.isNotBlank()) {
                                Text(
                                    text = originalTitle,
                                    color = Color(0xFFD0D4DC),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (releaseDate.isNotBlank()) {
                                Text(
                                    text = releaseDate,
                                    color = Color(0xFFE5E8EF),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (rating.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "★",
                                        color = ratingAmber,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = rating,
                                        color = ratingAmber,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (genres.isNotEmpty()) {
                                Text(
                                    text = genres.joinToString(" · "),
                                    color = Color(0xFFAEB4C0),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Loading state
                    if (isLoadingDetail && overviewText.isBlank() && directorCredits.isEmpty() && castCredits.isEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentBlue
                            )
                            Text(
                                text = appText(R.string.ui_loading_synopsis_streaming_services_and_reviews),
                                color = Color(0xFF9AA1AF),
                                fontSize = 13.sp
                            )
                        }
                    }

                    // Expandable synopsis (4 lines collapsed, tap to expand)
                    if (overviewText.isNotBlank()) {
                        Text(
                            text = overviewText,
                            color = Color(0xFFECEFF4),
                            fontSize = 15.sp,
                            lineHeight = 23.sp,
                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { synopsisExpanded = !synopsisExpanded }
                        )
                    } else if (!isLoadingDetail) {
                        Text(
                            text = appText(R.string.ui_the_synopsis_is_unavailable_here_open_the_title),
                            color = Color(0xFF8E95A4),
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    }

                    // OTT providers (if available)
                    if (!detail?.ottProviders.isNullOrEmpty()) {
                        Text(
                            text = appText(R.string.ui_available_on, detail!!.ottProviders.joinToString(" · ")),
                            color = Color(0xFF3FD0B3),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // 감독 section
                    if (directorCredits.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = appText(R.string.ui_director_2),
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(directorCredits, key = { "dir_${it.url ?: it.name}" }) { person ->
                                    WatchmongPersonPortraitCard(
                                        person = person,
                                        showCharacter = false,
                                        nameColor = accentBlue,
                                        characterColor = characterBlue,
                                        onClick = { person.url?.let { context.openWatchmongPage(it) } }
                                    )
                                }
                            }
                        }
                    }

                    // 출연 section
                    if (castCredits.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = appText(R.string.ui_watchmong_cast_heading),
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(castCredits, key = { "cast_${it.url ?: it.name}_${it.character}" }) { person ->
                                    WatchmongPersonPortraitCard(
                                        person = person,
                                        showCharacter = true,
                                        nameColor = accentBlue,
                                        characterColor = characterBlue,
                                        onClick = { person.url?.let { context.openWatchmongPage(it) } }
                                    )
                                }
                            }
                        }
                    }

                    // Trailer link (if available)
                    if (!detail?.trailerUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { openUrl(detail!!.trailerUrl!!) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = appText(R.string.ui_watch_trailer),
                                color = accentBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Bottom "왓치몽에서 보기" link matching reference layout
                    if (link != null) {
                        Text(
                            text = if (card.mediaType == "post") {
                                appText(R.string.ui_read_the_original_on_watchmong)
                            } else {
                                appText(R.string.ui_view_on_watchmong)
                            },
                            color = accentBlue,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { context.openWatchmongPage(link) }
                                .padding(vertical = 6.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun WatchmongPersonPortraitCard(
    person: WatchmongCredit,
    showCharacter: Boolean,
    nameColor: Color,
    characterColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !person.url.isNullOrBlank(), onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(132.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1D24)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = Color(0xFF5A6170),
                modifier = Modifier.size(38.dp)
            )
            if (!person.photo.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = person.photo,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = person.name,
                color = nameColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showCharacter && person.character.isNotBlank()) {
                Text(
                    text = person.character,
                    color = characterColor,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WatchmongWorkGrid(
    modifier: Modifier,
    cards: List<WatchmongFeedCard>,
    nextPage: Int?,
    onLoadMore: (() -> Unit)?,
    onRetryMore: (() -> Unit)?,
    isLoading: Boolean,
    emptyText: String,
    onSelect: (WatchmongFeedCard) -> Unit
) {
    val grid = rememberLazyGridState()
    val loadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(grid, cards.size, nextPage, onLoadMore != null) {
        if (cards.isEmpty() || loadMore == null) return@LaunchedEffect
        snapshotFlow {
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= (cards.size - 3).coerceAtLeast(0)
        }.collect { nearEnd -> if (nearEnd) loadMore?.invoke() }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(120.dp),
        state = grid,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(cards.size, span = { index ->
            GridItemSpan(if (cards[index].mediaType == "post") maxLineSpan else 1)
        }) { index ->
            val card = cards[index]
            if (card.mediaType == "post") {
                WatchmongFeedItemRow(card) { onSelect(card) }
            } else {
                WatchmongPosterCard(card, Modifier.fillMaxWidth()) { onSelect(card) }
            }
        }
        if (cards.isEmpty() || isLoading || onRetryMore != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (cards.isEmpty() && !isLoading) Text(emptyText, color = WmMuted, fontSize = 12.sp)
                    if (isLoading) {
                        Text(if (cards.isEmpty()) appText(R.string.ui_loading_titles) else appText(R.string.ui_loading_more_titles), color = WmMuted, fontSize = 12.sp)
                    }
                    onRetryMore?.let { retry ->
                        TextButton(onClick = retry) { Text(if (cards.isEmpty()) appText(R.string.ui_try_again) else appText(R.string.ui_retry_loading_more)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchmongPosterCard(card: WatchmongFeedCard, modifier: Modifier, onClick: () -> Unit) {
    val preview = rememberWatchmongPreview(card)
    val posterUrl = card.imageUrl ?: preview?.posterUrl
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier.liquidSurface(WmSurface, shape, WmLine).clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(116f / 160f).background(Color(card.accentColorHex))) {
            if (!posterUrl.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = posterUrl,
                    contentDescription = card.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(card.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp))
            }
            if (card.badge.isNotBlank()) {
                Text(
                    text = localizedStatus(card.badge), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xDD12141A)).padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        WatchmongCardSummary(card, preview)
    }
}

@Composable
private fun rememberWatchmongPreview(card: WatchmongFeedCard):
    com.appsonlab.watchmongplayer.data.metadata.WatchmongWorkDetail? {
    var preview by remember(card.id, card.url) { mutableStateOf<com.appsonlab.watchmongplayer.data.metadata.WatchmongWorkDetail?>(null) }
    androidx.compose.runtime.LaunchedEffect(card.id, card.url) {
        val result = WatchmongFeedRepository.preview(card)
        kotlin.coroutines.coroutineContext.ensureActive()
        preview = result
    }
    return preview
}

@Composable
private fun WatchmongCardSummary(
    card: WatchmongFeedCard,
    preview: com.appsonlab.watchmongplayer.data.metadata.WatchmongWorkDetail?
) {
    Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(card.title, color = WmInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        val meta = card.rating.ifBlank { preview?.rating.orEmpty() }.takeIf { it.isNotBlank() }?.let { "★ $it" } ?: card.subtitle
        if (meta.isNotBlank()) Text(meta, color = WmMuted, fontSize = 10.sp, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        val overview = card.overview.ifBlank { preview?.overview.orEmpty() }
        if (overview.isNotBlank()) Text(overview, color = WmMuted, fontSize = 10.sp, maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun WatchmongFeedItemRow(
    card: WatchmongFeedCard,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WmBg2)
            .border(1.dp, WmLine, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (card.badge.isNotBlank()) {
            Text(localizedStatus(card.badge), color = WmAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(card.title, color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(card.subtitle, color = WmMuted, fontSize = 10.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Text("›", color = WmMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

private const val UNCATEGORIZED = "미분류"
