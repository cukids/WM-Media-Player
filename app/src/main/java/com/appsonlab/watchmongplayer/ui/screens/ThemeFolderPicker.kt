package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.i18n.localizedLabel
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderOption
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderSelection
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.ui.theme.WmInk
import com.appsonlab.watchmongplayer.ui.theme.WmMuted

@Composable
internal fun ThemeFolderButton(folder: ThemeFolderSelection?, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(folder?.let { appText(R.string.ui_visible_folders_2, it.name) } ?: appText(R.string.ui_visible_folders_all_folders),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ThemeFolderPicker(
    theme: AppThemeMode,
    selected: ThemeFolderSelection?,
    folders: List<ThemeFolderOption>,
    source: ThemeSourceFilter?,
    onSelectSource: (ThemeSourceFilter) -> Unit,
    onSelect: (ThemeFolderSelection?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appText(R.string.ui_theme_folders)) },
        text = {
            Column {
                Text(localizedLabel(theme.label), color = WmMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                if (theme.template != null && source != null) ThemeSourceTabs(source, onSelectSource)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp).selectableGroup()) {
                    item {
                        FolderChoice(appText(R.string.ui_all_folders), null, selected == null) { onSelect(null) }
                    }
                    val missing = selected?.takeUnless { choice -> folders.any { it.selection.id == choice.id } }
                    if (missing != null) {
                        item {
                            FolderChoice(missing.name, appText(R.string.ui_folder_missing_from_the_current_library), selected = true, enabled = false) {}
                        }
                    }
                    items(folders, key = { it.selection.id }) { folder ->
                        FolderChoice(
                            folder.selection.name,
                            listOf(folder.location, appText(R.string.ui_videos, folder.videoCount)).filter(String::isNotBlank).joinToString(" · "),
                            folder.selection.id == selected?.id
                        ) { onSelect(folder.selection) }
                    }
                    if (folders.isEmpty() && missing == null) {
                        item {
                            Text(appText(R.string.ui_scan_videos_on_your_device_or_network_to),
                                color = WmMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(appText(R.string.ui_close)) } }
    )
}

@Composable
private fun FolderChoice(
    name: String,
    detail: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, enabled = enabled, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(name, color = WmInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) {
                Text(detail, color = WmMuted, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ThemeSourceTabs(selected: ThemeSourceFilter, onSelect: (ThemeSourceFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ThemeSourceFilter.entries, key = { it.key }) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(localizedLabel(filter.label)) }
            )
        }
    }
}
