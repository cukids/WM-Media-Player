package com.appsonlab.watchmongplayer.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.AppLanguage

@Composable
internal fun AppLanguagePicker() {
    val context = LocalContext.current
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull()
    val language = context.resources.configuration.locales[0].language
    SettingsCard(stringResource(R.string.ui_app_language)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((tag, name) in listOf("ko" to "한국어", "en" to "English")) {
                FilterChip(
                    selected = language == tag,
                    enabled = activity != null,
                    onClick = { activity?.let { AppLanguage.select(it, tag) } },
                    label = { Text(name) }
                )
            }
        }
    }
}
