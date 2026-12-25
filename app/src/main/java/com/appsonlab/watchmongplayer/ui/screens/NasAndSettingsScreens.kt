package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.appsonlab.watchmongplayer.ui.theme.WatchmongSwitch as Switch
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import com.appsonlab.watchmongplayer.domain.model.SmbVersionPreference
import com.appsonlab.watchmongplayer.domain.model.DecoderMode
import com.appsonlab.watchmongplayer.domain.model.BufferProfile
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.domain.model.LibraryViewMode
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.model.SubtitleBackground
import com.appsonlab.watchmongplayer.domain.model.SubtitleSize
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.WatchmongViewModel
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmSurface

/** Dedicated NAS / All-Protocol Network individual page */
@Composable
fun NasNetworkPage(
    state: WatchmongUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onBack: () -> Unit,
    onOpenDiscover: () -> Unit,
    onBrowseSource: (String) -> Unit,
    onSetViewMode: (LibraryViewMode) -> Unit,
    onNetworkPosters: (Boolean) -> Unit,
    onRescanSource: (SavedNetworkSource) -> Unit,
    onRetryPosters: () -> Unit,
    onRemoveSource: (String) -> Unit,
    onAddSource: (String, NetworkProtocol, String, Int, String, String, String, SmbVersionPreference, Boolean, String, String) -> Unit,
    onUpdateSource: (String, String, NetworkProtocol, String, Int, String, String, String, SmbVersionPreference, Boolean, String, String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenPlaybackOptions: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MenuBackButton(onClick = onBack)
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        onSetViewMode(if (state.nasViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID)
                    }
                ) {
                    Icon(
                        if (state.nasViewMode == LibraryViewMode.GRID) Icons.Default.ViewList else Icons.Default.GridView,
                        contentDescription = appText(R.string.ui_switch_view),
                        tint = WmInk
                    )
                }
            }
            Text(appText(R.string.ui_network), color = WmInk, fontSize = 20.sp, fontWeight = FontWeight.Black)
            NetworkPosterChoice(state.networkAutoPosters, onNetworkPosters)
            Text(appText(R.string.ui_supports_smb_upnp_dlna_ftp_ftps_sftp_webdav), color = WmMuted, fontSize = 12.sp)
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenDiscover,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(appText(R.string.ui_discover_on_wi_fi), fontWeight = FontWeight.Black, fontSize = 12.5.sp) }
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(appText(R.string.ui_add_server_manually), color = WmInk, fontSize = 12.5.sp) }
            }
        }

        items(state.networkSources, key = { it.id }) { src ->
            val st = state.networkSourceStatus[src.id]?.let(::localizedStatus) ?: appText(R.string.ui_saved)
            Column(
                modifier = Modifier.fillMaxWidth().liquidSurface(WmSurface, RoundedCornerShape(10.dp), WmLine).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${src.name} [${src.protocol.name}]", color = WmInk, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text(st, color = Color(0xFF7FE0AC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text("${src.host}:${src.port}/${src.shareOrPath}", color = WmMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (src.protocol != NetworkProtocol.URL_STREAM) {
                        Button(
                            onClick = { onBrowseSource(src.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                            shape = RoundedCornerShape(7.dp)
                        ) { Text(appText(R.string.ui_browse_folders), fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    }
                    OutlinedButton(onClick = { onRescanSource(src) }, shape = RoundedCornerShape(7.dp)) {
                        Text(appText(R.string.ui_scan), color = WmInk, fontSize = 11.5.sp)
                    }
                    OutlinedButton(onClick = { editingSource = src }, shape = RoundedCornerShape(7.dp)) {
                        Text(appText(R.string.ui_edit), color = WmInk, fontSize = 11.5.sp)
                    }
                    TextButton(onClick = { onRemoveSource(src.id) }) { Text(appText(R.string.ui_delete), color = WmMuted, fontSize = 11.5.sp) }
                }
            }
        }

        val enrichedNetVideos = state.allLibrary.filter { it.sourceType == com.appsonlab.watchmongplayer.domain.model.MediaSourceType.NETWORK }
        if (enrichedNetVideos.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(appText(R.string.ui_network_videos, enrichedNetVideos.size), color = WmInk, fontSize = 15.5.sp, fontWeight = FontWeight.Black)
                if (state.networkAutoPosters) state.networkPosterError?.let { error ->
                    Text(localizedStatus(error), color = WmMuted, fontSize = 12.sp)
                    TextButton(onClick = onRetryPosters) { Text(appText(R.string.ui_try_again), color = WmAccent) }
                }
            }
            if (state.nasViewMode == LibraryViewMode.GRID) {
                val rows = enrichedNetVideos.chunked(3)
                items(rows.size) { idx ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows[idx].forEach { media ->
                            MediaPosterTile(media, loadThumbnail, Modifier.weight(1f)) { onOpenDetail(media.id) }
                        }
                        repeat(3 - rows[idx].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(enrichedNetVideos, key = { "nas_list_${it.id}" }) { media ->
                    MediaListRow(media, loadThumbnail) { onOpenPlaybackOptions(media.id) }
                }
            }
        }
    }

    if (showAddDialog) {
        AddNetworkSourceDialog(
            networkPosters = state.networkAutoPosters, onNetworkPosters = onNetworkPosters,
            initialProtocol = NetworkProtocol.SMB,
            initialHost = "",
            initialPort = 445,
            initialName = "",
            onDismiss = { showAddDialog = false },
            onConfirm = { n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin ->
                onAddSource(n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin)
                showAddDialog = false
            }
        )
    }

    editingSource?.let { target ->
        AddNetworkSourceDialog(
            networkPosters = state.networkAutoPosters, onNetworkPosters = onNetworkPosters,
            initialProtocol = target.protocol,
            initialHost = target.host,
            initialPort = target.port,
            initialName = target.name,
            editingSource = target,
            onDismiss = { editingSource = null },
            onConfirm = { n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin ->
                onUpdateSource(target.id, n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin)
                editingSource = null
            }
        )
    }
}

@Composable
fun DiscoverScreen(
    state: WatchmongUiState,
    onBack: () -> Unit,
    onStartDiscovery: () -> Unit,
    onBrowseSource: (String) -> Unit,
    onNetworkPosters: (Boolean) -> Unit,
    onIndexSaved: (List<com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource>) -> Unit,
    onAddSource: (String, NetworkProtocol, String, Int, String, String, String, SmbVersionPreference, Boolean, String, String) -> Unit
) {
    var pendingDevice by remember { mutableStateOf<com.appsonlab.watchmongplayer.data.network.DiscoveredDevice?>(null) }

    LaunchedEffect(Unit) { onStartDiscovery() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            MenuBackButton(onClick = onBack)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(appText(R.string.ui_discover_on_wi_fi), color = WmInk, fontSize = 19.sp, fontWeight = FontWeight.Black)
                OutlinedButton(onClick = onStartDiscovery, shape = RoundedCornerShape(8.dp)) {
                    Text(if (state.isDiscoveringLan) appText(R.string.ui_searching) else appText(R.string.ui_search_again), color = WmInk, fontSize = 12.sp)
                }
            }
            Text(
                appText(R.string.ui_scanning_wi_fi_for_smb_445_139_ftp, state.localSubnetLabel),
                color = WmMuted,
                fontSize = 12.sp
            )
        }

        if (state.discoveredDevices.isEmpty()) {
            item {
                Text(
                    if (state.isDiscoveringLan) appText(R.string.ui_looking_for_nearby_nas_pc_ftp_and_dlna) else appText(R.string.ui_no_devices_found),
                    color = WmMuted,
                    fontSize = 12.5.sp
                )
            }
        } else {
            item { NetworkPosterChoice(state.networkAutoPosters, onNetworkPosters) }
            items(state.discoveredDevices.sortedBy { if (it.protocolLabel.equals("FTP", true)) 0 else 1 }.distinctBy { "${it.protocolLabel}_${it.hostAddress}_${it.port}" }, key = { "${it.protocolLabel}_${it.hostAddress}_${it.port}" }) { dev ->
                val proto = dev.networkProtocol()
                val stored = state.networkSources.filter {
                    it.host.equals(dev.hostAddress, true) && it.protocol == proto &&
                        (it.port == dev.port || proto == NetworkProtocol.SMB && it.port == 445 && dev.port == 139)
                }
                val sameHostFtp = state.networkSources.firstOrNull {
                    it.host.equals(dev.hostAddress, true) && it.protocol in setOf(NetworkProtocol.FTP, NetworkProtocol.FTPS)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().liquidSurface(WmSurface, RoundedCornerShape(10.dp), WmLine).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("${dev.serviceName} [${dev.protocolLabel}]", color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text("${dev.hostAddress}:${dev.port} · ${dev.detailHint}", color = WmMuted, fontSize = 11.5.sp)
                        if (proto == NetworkProtocol.UPNP_DLNA) {
                            Text(appText(R.string.ui_index_the_folders_and_videos_shared_by_this), color = WmMuted, fontSize = 11.sp)
                            if (sameHostFtp != null) TextButton(onClick = { onBrowseSource(sameHostFtp.id) }) {
                                Text(appText(R.string.ui_open_ftp_folder))
                            }
                        }
                    }
                    Button(
                        onClick = { if (stored.isEmpty()) pendingDevice = dev else onIndexSaved(stored) },
                        colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                        shape = RoundedCornerShape(7.dp)
                    ) { Text(if (stored.isEmpty()) appText(R.string.ui_connect) else appText(R.string.ui_reindex), fontSize = 11.5.sp) }
                }
            }
        }
    }

    pendingDevice?.let { dev ->
        val proto = dev.networkProtocol()
        val safePort = if (proto == NetworkProtocol.SMB && (dev.port == 8200 || dev.port == 139)) 445 else dev.port
        AddNetworkSourceDialog(
            networkPosters = state.networkAutoPosters, onNetworkPosters = onNetworkPosters,
            initialProtocol = proto,
            initialHost = dev.hostAddress,
            initialPort = safePort,
            initialName = dev.serviceName,
            initialPath = if (proto == NetworkProtocol.UPNP_DLNA) dev.locationUrl else "",
            confirmLabel = appText(R.string.ui_save_and_index),
            onDismiss = { pendingDevice = null },
            onConfirm = { n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin ->
                onAddSource(n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin)
                pendingDevice = null
            }
        )
    }
}

private fun com.appsonlab.watchmongplayer.data.network.DiscoveredDevice.networkProtocol() = when {
    protocolLabel.equals("FTP", true) -> NetworkProtocol.FTP
    protocolLabel.contains("UPnP", true) || protocolLabel.contains("DLNA", true) -> NetworkProtocol.UPNP_DLNA
    else -> NetworkProtocol.SMB
}

private val NetworkPosterNotice get() = appText(R.string.ui_allow_watchmong_to_look_up_posters_using_titles)

@Composable
private fun NetworkPosterChoice(enabled: Boolean, onChange: (Boolean) -> Unit) {
    var showNotice by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                appText(R.string.ui_add_posters_after_network_indexing),
                color = WmInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false)
            )
            IconButton(
                onClick = { showNotice = true },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = appText(R.string.ui_about),
                    tint = WmMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Switch(checked = enabled, onCheckedChange = onChange)
    }
    if (showNotice) {
        AlertDialog(
            onDismissRequest = { showNotice = false },
            title = { Text(appText(R.string.ui_add_posters_after_network_indexing), fontWeight = FontWeight.Black, fontSize = 16.sp) },
            text = { Text(NetworkPosterNotice, color = WmInk, fontSize = 13.5.sp, lineHeight = 20.sp) },
            confirmButton = { TextButton(onClick = { showNotice = false }) { Text(appText(R.string.ui_close)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddNetworkSourceDialog(
    networkPosters: Boolean,
    onNetworkPosters: (Boolean) -> Unit,
    initialProtocol: NetworkProtocol,
    initialHost: String,
    initialPort: Int,
    initialName: String,
    initialPath: String? = null,
    confirmLabel: String = appText(R.string.ui_save_and_index),
    editingSource: com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, NetworkProtocol, String, Int, String, String, String, SmbVersionPreference, Boolean, String, String) -> Unit
) {
    val dialogKey = "${editingSource?.id.orEmpty()}_${initialHost}_${initialProtocol.name}"
    var protocol by remember(dialogKey) { mutableStateOf(editingSource?.protocol ?: initialProtocol) }
    var name by remember(dialogKey) { mutableStateOf(editingSource?.name ?: initialName) }
    var host by remember(dialogKey) { mutableStateOf(editingSource?.host ?: initialHost) }
    var portText by remember(dialogKey) { mutableStateOf((editingSource?.port ?: initialPort).toString()) }
    var shareOrPath by remember(dialogKey) {
        mutableStateOf(
            editingSource?.shareOrPath
                ?: initialPath
                ?: if (initialProtocol == NetworkProtocol.SMB) "" else "/"
        )
    }
    var username by remember(dialogKey) { mutableStateOf(editingSource?.username.orEmpty()) }
    var fingerprint by remember(dialogKey) { mutableStateOf(editingSource?.sftpHostKeyFingerprint.orEmpty()) }
    var password by remember(dialogKey) { mutableStateOf(editingSource?.password.orEmpty()) }
    var smbVer by remember { mutableStateOf(editingSource?.smbVersion ?: SmbVersionPreference.AUTO) }
    var ftpPassive by remember { mutableStateOf(editingSource?.ftpPassiveMode ?: true) }
    var ftpEncoding by remember { mutableStateOf(editingSource?.ftpEncoding ?: "UTF-8") }

    val securityIssue = com.appsonlab.watchmongplayer.data.network.NetworkAuthentication.problem(protocol, host.trim(), username.trim(), password, fingerprint)
    val securityNotice = com.appsonlab.watchmongplayer.data.network.NetworkAuthentication.securityNotice(protocol, host.trim(), username.trim(), password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editingSource != null) appText(R.string.ui_edit_network_server) else appText(R.string.ui_add_network_server), fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                NetworkPosterChoice(networkPosters, onNetworkPosters)
                if (protocol == NetworkProtocol.SFTP) {
                    OutlinedTextField(value = fingerprint, onValueChange = { fingerprint = it }, singleLine = true,
                        label = { Text(appText(R.string.ui_ssh_server_key_fingerprint_sha256)) })
                    Text(appText(R.string.ui_enter_the_server_fingerprint_from_your_nas_settings), color = WmMuted, fontSize = 12.sp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NetworkProtocol.entries.forEach { p ->
                        val on = protocol == p
                        Text(
                            text = p.name,
                            color = if (on) WmBg else WmMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (on) WmInk else WmSurface)
                                .border(1.dp, if (on) WmInk else WmLine, RoundedCornerShape(99.dp))
                                .clickable {
                                    protocol = p
                                    portText = p.defaultPort.toString()
                                    if (p == NetworkProtocol.SMB && shareOrPath == "/") shareOrPath = ""
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(appText(R.string.ui_display_name)) }, singleLine = true)
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(if (protocol == NetworkProtocol.URL_STREAM) appText(R.string.ui_stream_url_https) else appText(R.string.ui_ip_or_ddns_address)) },
                    singleLine = true
                )
                if (protocol != NetworkProtocol.URL_STREAM) {
                    OutlinedTextField(value = portText, onValueChange = { portText = it }, label = { Text(appText(R.string.ui_port)) }, singleLine = true)
                    OutlinedTextField(
                        value = shareOrPath,
                        onValueChange = { shareOrPath = it },
                        label = { Text(when (protocol) {
                            NetworkProtocol.SMB -> appText(R.string.ui_share_name)
                            NetworkProtocol.UPNP_DLNA -> appText(R.string.ui_upnp_device_description_xml_url)
                            else -> appText(R.string.ui_remote_path_e_g_video)
                        }) },
                        singleLine = true
                    )
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(appText(R.string.ui_username_blank_for_anonymous)) }, singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(appText(R.string.ui_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (protocol == NetworkProtocol.SMB) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SmbVersionPreference.entries.forEach { v ->
                                TextButton(onClick = { smbVer = v }) {
                                    Text(localizedLabel(v.label), color = if (smbVer == v) WmAccent else WmMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    if (protocol == NetworkProtocol.FTP || protocol == NetworkProtocol.FTPS) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (ftpPassive) appText(R.string.ui_ftp_passive_mode) else appText(R.string.ui_ftp_active_mode), color = WmInk, fontSize = 12.sp)
                            Switch(checked = ftpPassive, onCheckedChange = { ftpPassive = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("UTF-8", "EUC-KR").forEach { enc ->
                                TextButton(onClick = { ftpEncoding = enc }) {
                                    Text(appText(R.string.ui_encoding, enc), color = if (ftpEncoding == enc) WmAccent else WmMuted, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }
                }
                }
                val bannerMessage = securityIssue ?: securityNotice
                bannerMessage?.let { msg ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(WmAccent.copy(alpha = 0.12f))
                            .border(1.dp, WmAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(msg, color = WmInk, fontSize = 11.5.sp, lineHeight = 16.sp)
                        if (securityNotice != null && (protocol == NetworkProtocol.FTP || protocol == NetworkProtocol.WEBDAV)) {
                            val secureProto = if (protocol == NetworkProtocol.FTP) NetworkProtocol.FTPS else NetworkProtocol.WEBDAVS
                            OutlinedButton(
                                onClick = {
                                    protocol = secureProto
                                    portText = secureProto.defaultPort.toString()
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("${secureProto.name}로 전환 (권장)", color = WmAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = securityIssue == null && host.isNotBlank(),
                onClick = { onConfirm(name, protocol, host, portText.toIntOrNull() ?: protocol.defaultPort, shareOrPath, username, password, smbVer, ftpPassive, ftpEncoding, if (protocol == NetworkProtocol.SFTP) fingerprint.trim() else "") },
                colors = ButtonDefaults.buttonColors(containerColor = WmAccent)
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(appText(R.string.ui_cancel)) } }
    )
}

/** 10-Category Settings Screen (Section 10: 일반·목록·재생·비디오·오디오·자막·네트워크·다운로드·제스처·리모트 컨트롤) */
@Composable
fun SettingsScreen(
    state: WatchmongUiState,
    onBack: () -> Unit,
    onOpenThemeFolders: () -> Unit,
    onAddLocalFolder: () -> Unit,
    viewModel: WatchmongViewModel,
    onPickSubtitleFile: () -> Unit,
    onOpenHome: () -> Unit
) {
    var activeCategory by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var themePreview by remember { mutableStateOf<AppThemeMode?>(null) }
    val previewMovies = remember(state.watchmongFeed) { previewMovies(state.watchmongFeed) }
    val settingsListState = rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(activeCategory) {
        settingsListState.scrollToItem(0)
        if (activeCategory == "theme") viewModel.refreshWatchmongFeedIfNeeded()
    }
    BackHandler(enabled = activeCategory != null && themePreview == null) { activeCategory = null }
    var showWmLogin by remember { mutableStateOf(false) }
    var showAddNetwork by remember { mutableStateOf(false) }

    val categories = listOf(
        "general" to appText(R.string.ui_general),
        "theme" to appText(R.string.ui_theme),
        "watchmong_view" to appText(R.string.ui_watchmong_view),
        "list" to appText(R.string.ui_lists),
        "play" to appText(R.string.ui_play),
        "video" to appText(R.string.ui_video),
        "audio" to appText(R.string.ui_audio),
        "subtitle" to appText(R.string.ui_subtitles),
        "network" to appText(R.string.ui_network),
        "download" to appText(R.string.ui_downloads),
        "gesture" to appText(R.string.ui_gestures),
        "labs" to appText(R.string.ui_labs),
        "about" to appText(R.string.ui_about)
    )

    LazyColumn(
        state = settingsListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = when (activeCategory) {
            "about" -> AboutFooterArrangement
            "theme" -> Arrangement.Top
            else -> Arrangement.spacedBy(10.dp)
        }
    ) {
        if (activeCategory == null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MenuBackButton(onClick = onBack)
                    Text(appText(R.string.ui_settings), modifier = Modifier.weight(1f), color = WmInk, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    TextButton(onClick = { viewModel.resetSettingsToDefault() }) {
                        Text(appText(R.string.ui_reset_to_defaults), color = WmMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(categories, key = { it.first }) { (key, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidSurface(WmSurface, RoundedCornerShape(10.dp), WmLine)
                        .clickable { activeCategory = key }
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = WmInk, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    Text("›", color = WmMuted, fontSize = 18.sp)
                }
            }
        } else {
            val catTitle = categories.firstOrNull { it.first == activeCategory }?.second ?: appText(R.string.ui_settings)
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MenuBackButton(onClick = { activeCategory = null })
                    Text(catTitle, color = WmInk, fontSize = 19.sp, fontWeight = FontWeight.Black)
                    if (activeCategory == "theme") {
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onOpenHome) {
                            Text(appText(R.string.ui_view_on_home), color = WmAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            when (activeCategory) {
                "about" -> {
                    item { AppInformationPanel(state.playbackLabs.moments) }
                    item { DiagnosticsSettingsCard(state, viewModel) }
                    item { MediaFormatFooter() }
                }

                "general" -> {
                    item { AppLanguagePicker() }
                    item {
                        SettingsCard("재생 화면") {
                            SettingToggleRow(
                                label = "엠비언트 모드",
                                checked = state.playbackLabs.ambientMode,
                                onChange = { enabled -> viewModel.updatePlaybackLabs { it.copy(ambientMode = enabled) } }
                            )
                            Text(
                                text = "켜면 재생 화면 상·하단 여백에 앱 테마 배경이 표시됩니다. 끄면 순수 블랙 여백으로 표시됩니다.",
                                color = WmMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                    item {
                        if (BuildConfig.PLAY_RELEASE) {
                            SettingsCard(appText(R.string.ui_local_library)) {
                                Text(appText(R.string.ui_read_videos_from_the_folders_you_select_including), color = WmMuted, fontSize = 12.sp)
                                OutlinedButton(onClick = onAddLocalFolder) { Text(appText(R.string.ui_add_video_folder)) }
                            }
                        } else SettingsCard(appText(R.string.ui_watchmong_account)) {
                            if (state.watchmongEmail != null) {
                                Text(appText(R.string.ui_watchmong_account_2, state.watchmongEmail), color = Color(0xFF3FB97F), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.syncWithWatchmongNow() }, colors = ButtonDefaults.buttonColors(containerColor = WmAccent), shape = RoundedCornerShape(8.dp)) {
                                        Text(appText(R.string.ui_sync_now), fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = { viewModel.logoutWatchmongAccount() }, shape = RoundedCornerShape(8.dp)) {
                                        Text(appText(R.string.ui_unlink), color = WmInk, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                OutlinedButton(onClick = { showWmLogin = true }, shape = RoundedCornerShape(8.dp)) {
                                    Text(appText(R.string.ui_sign_in_to_watchmong), color = WmInk, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                "theme" -> {
                    item { ThemeFolderButton(state.configuredThemeFolder, onClick = onOpenThemeFolders) }
                    items(com.appsonlab.watchmongplayer.ui.theme.settingsThemeOrder, key = { it.name }) { mode ->
                        ThemeSettingsRow(
                            mode = mode,
                            selected = state.themeMode == mode,
                            movie = previewMovies.getOrNull(mode.ordinal),
                            onSelect = { viewModel.setThemeMode(mode) },
                            onPreview = { themePreview = mode }
                        )
                    }
                }

                "watchmong_view" -> item {
                    val available = com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.availableMenus(BuildConfig.PLAY_RELEASE)
                    val checkedKeys = com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
                        .resolveVisibleMenus(state.enabledWatchmongMenus, BuildConfig.PLAY_RELEASE).map { it.key }.toSet()
                    SettingsCard(appText(R.string.ui_watchmong_view_selected, checkedKeys.size)) {
                        Text(appText(R.string.ui_selected_sections_appear_at_the_top_of_watchmong), color = WmMuted, fontSize = 12.sp)
                        OutlinedButton(
                            onClick = { viewModel.refreshWatchmongFeed() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (state.isLoadingWatchmongFeed) appText(R.string.ui_loading_watchmong_data) else appText(R.string.ui_refresh_watchmong_now),
                                color = WmAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        HorizontalDivider(color = WmLine)
                        available.forEach { menu ->
                            val checked = menu.key in checkedKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(value = checked, enabled = !checked || checkedKeys.size > 4, role = Role.Checkbox) { viewModel.toggleWatchmongMenu(menu.key) }
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(localizedLabel(menu.label), color = WmInk, fontSize = 13.sp, fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal)
                                Checkbox(checked = checked, onCheckedChange = null)
                            }
                        }

                    }
                }

                "list" -> item {
                    SettingsCard(appText(R.string.ui_media_folders_selected_folders_only)) {
                        OutlinedButton(onClick = onAddLocalFolder, shape = RoundedCornerShape(8.dp)) {
                            Text(appText(R.string.ui_add_video_folder), color = WmInk, fontSize = 12.sp)
                        }
                        if (state.localFolders.isEmpty()) {
                            Text(appText(R.string.ui_no_video_folders_added), color = WmMuted, fontSize = 12.sp)
                        } else {
                            state.localFolders.forEach { folder ->
                                val checked = folder.bucketId !in state.disabledLocalFolders
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleLocalFolder(folder.bucketId) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = checked, onCheckedChange = { viewModel.toggleLocalFolder(folder.bucketId) })
                                        Text(folder.name, color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = { viewModel.removeLocalVideoFolder(folder.bucketId) }) { Text(appText(R.string.ui_disconnect)) }
                                }
                            }
                        }
                        HorizontalDivider(color = WmLine)
                        Text(appText(R.string.ui_automatic_lookup_sends_titles_extracted_from_file_names), color = WmMuted, fontSize = 12.sp)
                        NetworkPosterChoice(state.networkAutoPosters, viewModel::setNetworkAutoPosters)
                        SettingToggleRow(appText(R.string.ui_look_up_titles_using_local_file_names), state.autoMatchWatchmong, viewModel::setAutoMatchWatchmong)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.clearMetadataCache() }, shape = RoundedCornerShape(8.dp)) {
                                Text(appText(R.string.ui_clear_metadata_cache), color = WmInk, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { viewModel.clearPlaybackHistory() }, shape = RoundedCornerShape(8.dp)) {
                                Text(appText(R.string.ui_clear_viewing_history), color = WmInk, fontSize = 12.sp)
                            }
                        }
                    }
                }

                "play" -> item {
                    SettingsCard(appText(R.string.ui_playback_settings)) {
                        SettingToggleRow(appText(R.string.ui_automatically_play_the_next_episode), state.autoNextEpisode, viewModel::setAutoNextEpisode)
                        SettingToggleRow(appText(R.string.ui_save_playback_position), state.autoResumeEnabled) { viewModel.setAutoResume(it) }
                        SettingToggleRow(appText(R.string.ui_switch_to_landscape_during_playback), state.autoRotateLandscape) { viewModel.setAutoRotate(it) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_default_playback_speed), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { viewModel.cyclePlaybackSpeed() }, shape = RoundedCornerShape(7.dp)) {
                                Text("${state.playbackSpeed}×", color = WmInk, fontSize = 12.sp)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_default_video_fit), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { viewModel.cycleResizeOption() }, shape = RoundedCornerShape(7.dp)) {
                                Text(localizedLabel(state.resizeOption.label), color = WmInk, fontSize = 12.sp)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_seek_backward_forward), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row {
                                listOf(5, 10, 15, 30).forEach { sec ->
                                    TextButton(onClick = { viewModel.updateExtraSettings(state.allowCellularNetwork, state.cacheSizeMb, sec) }) {
                                        Text(appText(R.string.ui_s, sec), color = if (state.seekStepSec == sec) WmAccent else WmMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                "video" -> {
                    item {
                        SettingsCard("AI 화질 업스케일러") {
                            SettingToggleRow(
                                label = "AI 화질 업스케일러",
                                checked = state.playbackLabs.aiUpscaler,
                                onChange = { enabled ->
                                    viewModel.updatePlaybackLabs { it.copy(aiUpscaler = enabled) }
                                }
                            )
                            Text(
                                text = "SD/HD/FHD 영상을 실시간 GPU 초해상도·윤곽 복원·노이즈 저감 엔진으로 최대 4K까지 선명하게 업스케일합니다.",
                                color = WmMuted,
                                fontSize = 12.sp
                            )
                            if (state.playbackLabs.aiUpscaler) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("강도", color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    listOf(1 to "표준 (선명)", 2 to "강함 (4K AI)").forEach { (level, label) ->
                                        val selected = state.playbackLabs.aiUpscalerStrength == level
                                        OutlinedButton(
                                            onClick = { viewModel.updatePlaybackLabs { it.copy(aiUpscalerStrength = level) } },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) WmAccent else WmMuted,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                    SettingsCard(appText(R.string.ui_video_decoders_by_codec)) {
                        val d = state.videoDecoders
                        Text(appText(R.string.ui_automatic_prefers_the_device_s_hardware_decoder), color = WmMuted, fontSize = 12.sp)
                        CodecDecoderRow("H.264", d.h264) { viewModel.updateVideoDecoders(d.copy(h264 = it)) }
                        CodecDecoderRow("H.265 / HEVC", d.hevc) { viewModel.updateVideoDecoders(d.copy(hevc = it)) }
                        CodecDecoderRow("AV1", d.av1) { viewModel.updateVideoDecoders(d.copy(av1 = it)) }
                        CodecDecoderRow("VP9", d.vp9) { viewModel.updateVideoDecoders(d.copy(vp9 = it)) }
                    }
                    }
                }

                "audio" -> item {
                    val a = state.audioPassthrough
                    SettingsCard(appText(R.string.ui_audio_output)) {
                        Text(appText(R.string.ui_hdmi_output), color = Color(0xFF0E8F83), fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        SettingToggleRow("Dolby Digital (AC-3)", a.hdmiAc3) { viewModel.updateAudioPassthrough(a.copy(hdmiAc3 = it)) }
                        SettingToggleRow("Dolby Digital Plus (E-AC-3)", a.hdmiEac3) { viewModel.updateAudioPassthrough(a.copy(hdmiEac3 = it)) }
                        SettingToggleRow("Dolby TrueHD", a.hdmiTrueHd) { viewModel.updateAudioPassthrough(a.copy(hdmiTrueHd = it)) }
                        SettingToggleRow("Dolby Atmos", a.hdmiAtmos) { viewModel.updateAudioPassthrough(a.copy(hdmiAtmos = it)) }
                        SettingToggleRow("DTS", a.hdmiDts) { viewModel.updateAudioPassthrough(a.copy(hdmiDts = it)) }
                        HorizontalDivider(color = WmLine)
                        Text(appText(R.string.ui_chromecast_output), color = Color(0xFF0E8F83), fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        SettingToggleRow("Dolby Digital (AC-3)", a.castAc3) { viewModel.updateAudioPassthrough(a.copy(castAc3 = it)) }
                        SettingToggleRow("Dolby Digital Plus (E-AC-3)", a.castEac3) { viewModel.updateAudioPassthrough(a.copy(castEac3 = it)) }
                        HorizontalDivider(color = WmLine)
                        Text(appText(R.string.ui_labs), color = Color(0xFF0E8F83), fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Renderer", color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(a.rendererLabel, color = WmMuted, fontSize = 12.5.sp)
                        }
                    }
                }

                "subtitle" -> item {
                    SettingsCard(appText(R.string.ui_subtitle_sources_and_default_style)) {
                        Row(modifier = Modifier.fillMaxWidth().clickable { viewModel.setSubtitleSources(!state.enableLocalSubtitles, state.enableNetworkSubtitles, state.enableOpenSubtitles) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.enableLocalSubtitles, onCheckedChange = { viewModel.setSubtitleSources(it, state.enableNetworkSubtitles, state.enableOpenSubtitles) })
                            Text(appText(R.string.ui_search_device_for_subtitles), color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth().clickable { viewModel.setSubtitleSources(state.enableLocalSubtitles, !state.enableNetworkSubtitles, state.enableOpenSubtitles) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.enableNetworkSubtitles, onCheckedChange = { viewModel.setSubtitleSources(state.enableLocalSubtitles, it, state.enableOpenSubtitles) })
                            Text(appText(R.string.ui_search_network_smb_nas_for_subtitles), color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth().clickable { viewModel.setSubtitleSources(state.enableLocalSubtitles, state.enableNetworkSubtitles, !state.enableOpenSubtitles) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.enableOpenSubtitles, onCheckedChange = { viewModel.setSubtitleSources(state.enableLocalSubtitles, state.enableNetworkSubtitles, it) })
                            Text(appText(R.string.ui_search_opensubtitles_online), color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = onPickSubtitleFile, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                            Text(appText(R.string.ui_add_a_subtitle_file_srt_smi), color = WmInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        if (state.openSubtitlesUsername != null) {
                            TextButton(onClick = { viewModel.logoutOpenSubtitles() }) { Text(appText(R.string.ui_sign_out_of_opensubtitles)) }
                        }
                        HorizontalDivider(color = WmLine)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_default_subtitle_size), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row { SubtitleSize.entries.forEach { sz -> TextButton(onClick = { viewModel.setSubtitleSize(sz) }) { Text(localizedLabel(sz.label), color = if (state.subtitleStyle.size == sz) WmAccent else WmMuted, fontSize = 12.sp) } } }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_default_subtitle_background), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row { SubtitleBackground.entries.forEach { bg -> TextButton(onClick = { viewModel.setSubtitleBackground(bg) }) { Text(localizedLabel(bg.label), color = if (state.subtitleStyle.background == bg) WmAccent else WmMuted, fontSize = 12.sp) } } }
                        }
                        SubtitleColorPicker(state.subtitleStyle.color, viewModel::setSubtitleColor)
                    }
                }

                "network" -> item {
                    SettingsCard(appText(R.string.ui_network_buffer_and_cache)) {
                        SettingToggleRow(appText(R.string.ui_allow_cellular_data), state.allowCellularNetwork) {
                            viewModel.updateExtraSettings(it, state.cacheSizeMb, state.seekStepSec)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_connection_timeout), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row { listOf(5, 10, 15, 30).forEach { sec -> TextButton(onClick = { viewModel.setNetworkAdvancedSettings(sec, state.bufferProfile) }) { Text(appText(R.string.ui_s, sec), color = if (state.networkTimeoutSec == sec) WmAccent else WmMuted, fontSize = 12.sp) } } }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_buffer_size), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row { BufferProfile.entries.forEach { bp -> TextButton(onClick = { viewModel.setNetworkAdvancedSettings(state.networkTimeoutSec, bp) }) { Text(localizedLabel(bp.label).substringBefore(" "), color = if (state.bufferProfile == bp) WmAccent else WmMuted, fontSize = 12.sp) } } }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.ui_cache_size), color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Row { listOf(64, 128, 256).forEach { mb -> TextButton(onClick = { viewModel.updateExtraSettings(state.allowCellularNetwork, mb, state.seekStepSec) }) { Text("${mb}MB", color = if (state.cacheSizeMb == mb) WmAccent else WmMuted, fontSize = 12.sp) } } }
                        }
                        Button(onClick = { showAddNetwork = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = WmAccent), shape = RoundedCornerShape(8.dp)) {
                            Text(appText(R.string.ui_add_network_server_smb_ftp_sftp_webdav_upnp), fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }

                "download" -> item {
                    SettingsCard(appText(R.string.ui_downloads)) {
                        Text(appText(R.string.ui_download_location), color = WmInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text("/storage/emulated/0/Download", color = WmMuted, fontSize = 12.5.sp)
                    }
                }

                "gesture" -> item {
                    SettingsCard(appText(R.string.ui_gestures)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(appText(R.string.ui_double_tap), color = WmInk, fontSize = 13.sp); Text(appText(R.string.ui_seek_s, state.seekStepSec), color = WmMuted, fontSize = 12.5.sp) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(appText(R.string.ui_swipe_up_or_down), color = WmInk, fontSize = 13.sp); Text(appText(R.string.ui_brightness_and_volume), color = WmMuted, fontSize = 12.5.sp) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(appText(R.string.ui_swipe_left_or_right), color = WmInk, fontSize = 13.sp); Text(appText(R.string.ui_seek), color = WmMuted, fontSize = 12.5.sp) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(appText(R.string.ui_long_press), color = WmInk, fontSize = 13.sp); Text(appText(R.string.ui_playback_speed), color = WmMuted, fontSize = 12.5.sp) }
                    }
                }

                "labs" -> item {
                    SettingsCard(appText(R.string.ui_video)) {
                        PlaybackLabsSettings(state, viewModel)
                        SettingToggleRow(appText(R.string.ui_video_enhancement_up_to_4k), state.videoUpscalingEnabled, viewModel::setVideoUpscaling)
                        Text(appText(R.string.ui_enhance_detail_in_supported_sdr_videos_at_up), color = WmMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    themePreview?.let { ThemePreviewDialog(it, previewMovies, onDismiss = { themePreview = null }) }

    if (showAddNetwork) {
        AddNetworkSourceDialog(
            networkPosters = state.networkAutoPosters, onNetworkPosters = viewModel::setNetworkAutoPosters,
            initialProtocol = NetworkProtocol.SMB,
            initialHost = "",
            initialPort = 445,
            initialName = "",
            onDismiss = { showAddNetwork = false },
            onConfirm = { n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin ->
                viewModel.addAndScanNetworkSource(n, p, h, port, path, u, pw, smbV, ftpP, ftpE, pin)
                showAddNetwork = false
            }
        )
    }

    if (showWmLogin) {
        var email by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWmLogin = false },
            title = { Text(appText(R.string.ui_sign_in_to_watchmong), fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(appText(R.string.ui_email_2)) }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text(appText(R.string.ui_password)) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.loginWatchmongAccount(email, pass); showWmLogin = false }, colors = ButtonDefaults.buttonColors(containerColor = WmAccent)) { Text(appText(R.string.ui_sign_in)) }
            },
            dismissButton = { TextButton(onClick = { showWmLogin = false }) { Text(appText(R.string.ui_cancel)) } }
        )
    }
}

@Composable
private fun CodecDecoderRow(
    codecLabel: String,
    selected: com.appsonlab.watchmongplayer.domain.model.DecoderMode,
    onSelect: (com.appsonlab.watchmongplayer.domain.model.DecoderMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(codecLabel, color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row {
            com.appsonlab.watchmongplayer.domain.model.DecoderMode.entries.forEach { m ->
                TextButton(onClick = { onSelect(m) }) {
                    Text(localizedLabel(m.label), color = if (selected == m) WmAccent else WmMuted, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().liquidSurface(WmSurface, RoundedCornerShape(12.dp), WmLine).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = WmInk, fontSize = 14.5.sp, fontWeight = FontWeight.Black)
        content()
    }
}

@Composable
internal fun SettingToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = WmInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Switch(checked = checked, onCheckedChange = null)
    }
}




@Composable
private fun DiagnosticsSettingsCard(
    state: WatchmongUiState,
    viewModel: WatchmongViewModel
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showLogDialog by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }
    var flushMessage by remember { mutableStateOf<String?>(null) }
    var isFlushing by remember { mutableStateOf(false) }
    val pendingCount = remember(showLogDialog, flushMessage, state.playbackLabs.telemetryEnabled) {
        com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.pendingQueueCount()
    }

    SettingsCard("진단 로그 및 오류 보고") {
        Text(
            text = "재생 오류, 코덱·HDR 감지, NAS 접속 오류 코드를 기기 내부에 항상 기록합니다. 파일 제목, 폴더 경로, 서버 주소, 계정, 내부 IP는 기록하거나 전송하지 않습니다.",
            color = WmMuted,
            fontSize = 12.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    logText = com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.readLocalLog()
                    showLogDialog = true
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("진단 로그 보기", color = WmInk, fontSize = 12.sp)
            }
            Button(
                onClick = {
                    val report = com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.buildShareableReport()
                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "WM Media Player v${BuildConfig.VERSION_NAME} 진단 로그")
                        putExtra(android.content.Intent.EXTRA_TEXT, report)
                    }
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(shareIntent, "개발자에게 로그 보내기"))
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = WmAccent),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("개발자에게 로그 보내기", fontSize = 12.sp)
            }
        }
        HorizontalDivider(color = WmLine)
        SettingToggleRow(
            label = "익명 오류·진단 로그 서버 전송",
            checked = state.playbackLabs.telemetryEnabled,
            onChange = { enabled ->
                viewModel.updatePlaybackLabs { it.copy(telemetryEnabled = enabled) }
                com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.setTelemetryEnabled(enabled)
            }
        )
        Text(
            text = "켜면 재생 오류, 코덱·HDR 감지, NAS 접속 오류 코드만 watchmong.com으로 익명 전송합니다.",
            color = WmMuted,
            fontSize = 11.5.sp
        )
        if (state.playbackLabs.telemetryEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val last = com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.lastSendStatus()
                val statusStr = flushMessage ?: if (last.isNotBlank()) "대기 ${pendingCount}건 · $last" else "대기 ${pendingCount}건"
                Text(statusStr, color = WmMuted, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                OutlinedButton(
                    enabled = !isFlushing,
                    onClick = {
                        isFlushing = true
                        flushMessage = "전송 중..."
                        scope.launch {
                            val res = com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.flushNow(force = true)
                            flushMessage = res.message
                            isFlushing = false
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isFlushing) "전송 중" else "지금 전송", color = WmAccent, fontSize = 11.5.sp)
                }
            }
        }
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("진단 로그 (로컬)", fontWeight = FontWeight.Black, fontSize = 16.sp) },
            text = {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = logText.ifBlank { "진단 로그가 아직 없습니다." },
                        color = WmInk,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("닫기", color = WmAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.clearLocalLog()
                        logText = "진단 로그를 비웠습니다."
                    }) {
                        Text("비우기", color = WmMuted)
                    }
                    TextButton(onClick = {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("WM Diagnostic Log", com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.buildShareableReport()))
                    }) {
                        Text("복사", color = WmInk)
                    }
                }
            }
        )
    }
}
