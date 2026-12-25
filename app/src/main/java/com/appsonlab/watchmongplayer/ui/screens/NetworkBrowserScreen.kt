package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.displayLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry
import com.appsonlab.watchmongplayer.domain.model.SmbVersionPreference
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBlue
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

/**
 * Interactive server & shared-folder file explorer:
 * Supports SMB, UPnP/DLNA (ObjectID stack), FTP/FTPS, SFTP, WebDAV/S + inline server editor.
 */
@Composable
fun NetworkBrowserScreen(
    sourceId: String,
    state: WatchmongUiState,
    onBack: () -> Unit,
    onLoadDir: (String, String) -> Unit,
    onRetryPosters: () -> Unit,
    onRegisterCurrentFolder: (String, String) -> Unit,
    onNetworkPosters: (Boolean) -> Unit,
    onUpdateSource: (String, String, NetworkProtocol, String, Int, String, String, String, SmbVersionPreference, Boolean, String, String) -> Unit,
    onPlayRemoteEntry: (String, RemoteBrowserEntry) -> Unit
) {
    val source = state.networkSources.firstOrNull { it.id == sourceId }
    val currentPath = state.browserCurrentPath
    val isUpnp = source?.protocol == NetworkProtocol.UPNP_DLNA
    var pathHistory by remember(sourceId) { mutableStateOf<List<String>>(emptyList()) }
    var showEditDialog by remember { mutableStateOf(false) }

    fun identify(entry: RemoteBrowserEntry) = if (entry.isDirectory) null else
        com.appsonlab.watchmongplayer.domain.model.episodeIdentity(entry.name, entry.fullPath.substringBeforeLast('/', ""))
    val shelves = remember(state.browserEntries) {
        com.appsonlab.watchmongplayer.domain.model.seriesShelves(state.browserEntries, ::identify)
    }
    var selectedSeries by remember(sourceId,currentPath) { mutableStateOf<String?>(null) }
    shelves.firstOrNull { selectedSeries != null && it.first.fullPath == selectedSeries }?.let { shelf ->
        FolderEpisodes(shelf.series!!.title, shelf.members, { "${identify(it)?.displayLabel.orEmpty()} · ${it.name}" },
            { selectedSeries = null; onPlayRemoteEntry(sourceId,it) }, { selectedSeries = null })
    }

    LaunchedEffect(sourceId, source?.protocol, source?.host, source?.port, source?.shareOrPath, source?.username) {
        val initial = if (source?.protocol == NetworkProtocol.UPNP_DLNA) "0" else source?.shareOrPath.orEmpty()
        pathHistory = emptyList()
        onLoadDir(sourceId, initial)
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
                if (source != null) {
                    OutlinedButton(onClick = { showEditDialog = true }, shape = RoundedCornerShape(8.dp)) {
                        Text(appText(R.string.ui_edit_server), color = WmInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (!isUpnp) Button(
                    onClick = { onRegisterCurrentFolder(sourceId, currentPath) },
                    enabled = source != null && !state.isBrowsingNetwork && state.browserError == null,
                    colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(appText(R.string.ui_add_this_folder), fontSize = 11.5.sp, fontWeight = FontWeight.Black) }
            }
            Text(source?.name ?: appText(R.string.ui_server_browser), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text(
                text = if (isUpnp) appText(R.string.ui_upnp_dlna_server_media_folders) else appText(R.string.ui_path, currentPath.trim('/')),
                color = WmMuted,
                fontSize = 12.sp
            )
        }

        val canGoUp = if (isUpnp) pathHistory.isNotEmpty() else currentPath.trim('/').isNotEmpty()
        if (canGoUp) {
            item {
                OutlinedButton(
                    onClick = {
                        if (isUpnp) {
                            val prev = pathHistory.lastOrNull() ?: "0"
                            pathHistory = pathHistory.dropLast(1)
                            onLoadDir(sourceId, prev)
                        } else {
                            val trimmed = currentPath.trim('/')
                            val parent = if (trimmed.contains('/')) trimmed.substringBeforeLast('/') else ""
                            onLoadDir(sourceId, parent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(appText(R.string.ui_parent_folder), color = WmInk, fontSize = 12.5.sp) }
            }
        }

        if (state.isBrowsingNetwork) {
            item { CircularProgressIndicator(color = WmAccent) }
        } else if (state.browserError != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(WmSurface)
                        .border(1.dp, WmAccent, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(appText(R.string.ui_browse_error), color = WmAccent, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                    Text(localizedStatus(state.browserError), color = WmInk, fontSize = 12.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (source != null) {
                            Button(
                                onClick = { showEditDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text(appText(R.string.ui_edit_server), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                        OutlinedButton(
                            onClick = { onLoadDir(sourceId, currentPath) },
                            shape = RoundedCornerShape(8.dp)
                        ) { Text(appText(R.string.ui_try_again), color = WmInk, fontSize = 12.sp) }
                    }
                }
            }
        } else if (state.browserEntries.isEmpty()) {
            item { Text(appText(R.string.ui_this_folder_contains_no_visible_subfolders_or_videos), color = WmMuted, fontSize = 13.sp) }
        } else {
            if (state.autoMatchWatchmong && state.browserEntries.any { !it.isDirectory }) {
                state.networkPosterError?.let { error ->
                    item {
                        Text(localizedStatus(error), color = WmMuted, fontSize = 12.sp)
                        TextButton(onClick = onRetryPosters) { Text(appText(R.string.ui_try_again), color = WmAccent) }
                    }
                }
            }
            itemsIndexed(shelves, key = { idx, shelf -> "${idx}_${shelf.first.fullPath}" }) { _, shelf ->
                val entry = shelf.first
                val poster = state.remotePosterUrl(entry)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(WmSurface)
                        .border(1.dp, WmLine, RoundedCornerShape(10.dp))
                        .clickable {
                            if (entry.isDirectory) {
                                if (isUpnp) pathHistory = pathHistory + currentPath.ifBlank { "0" }
                                onLoadDir(sourceId, entry.fullPath)
                            } else if (shelf.series != null) {
                                selectedSeries = entry.fullPath
                            } else {
                                onPlayRemoteEntry(sourceId, entry)
                            }
                        }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Movie,
                            contentDescription = null,
                            tint = if (entry.isDirectory) WmBlue else WmAccent
                        )
                        if (poster != null) AsyncImage(
                            model = poster,
                            contentDescription = appText(R.string.ui_watchmong_poster),
                            modifier = Modifier.size(width = 42.dp, height = 62.dp).clip(RoundedCornerShape(5.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shelf.series?.title ?: entry.name, color = WmInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        val meta = if (shelf.series != null) appText(R.string.ui_tv_series_episodes, shelf.members.size) else if (entry.isDirectory) appText(R.string.ui_folder) else FilenameParser.formatFileSize(entry.sizeBytes).ifBlank { appText(R.string.ui_video_file) }
                        Text(meta, color = WmMuted, fontSize = 11.5.sp)
                    }
                    Text(if (entry.isDirectory || shelf.series != null) "›" else appText(R.string.ui_play), color = if (entry.isDirectory) WmMuted else Color(0xFF7FE0AC), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showEditDialog && source != null) {
        AddNetworkSourceDialog(
            networkPosters = state.networkAutoPosters, onNetworkPosters = onNetworkPosters,
            initialProtocol = source.protocol,
            initialHost = source.host,
            initialPort = source.port,
            initialName = source.name,
            editingSource = source,
            onDismiss = { showEditDialog = false },
            onConfirm = { n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin ->
                onUpdateSource(source.id, n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin)
                showEditDialog = false
            }
        )
    }
}
