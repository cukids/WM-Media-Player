package com.appsonlab.watchmongplayer.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.data.cast.WirelessCastState
import com.appsonlab.watchmongplayer.data.cast.WirelessDevice
import com.appsonlab.watchmongplayer.data.cast.WirelessDeviceType
import com.appsonlab.watchmongplayer.i18n.appText
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import java.util.Locale

private fun formatCastTime(ms: Long): String {
    val sec = ms.coerceAtLeast(0L) / 1000L
    return if (sec >= 3600L) String.format(Locale.ROOT, "%d:%02d:%02d", sec / 3600L, (sec / 60L) % 60L, sec % 60L)
    else String.format(Locale.ROOT, "%02d:%02d", sec / 60L, sec % 60L)
}

@Composable
internal fun PlaybackMirroringDialog(
    castState: WirelessCastState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (WirelessDevice) -> Unit,
    onDisconnect: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var fallbackMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onStartScan()
        onDispose { onStopScan() }
    }

    fun openSystemActivity(intent: Intent, unavailable: String) {
        try {
            context.startActivity(intent)
            onDismiss()
        } catch (_: ActivityNotFoundException) {
            fallbackMessage = unavailable
        } catch (_: SecurityException) {
            fallbackMessage = unavailable
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (castState.connectedDevice != null) Icons.Default.CastConnected else Icons.Default.Cast,
                        contentDescription = null,
                        tint = if (castState.connectedDevice != null) WmAccent else MaterialTheme.colorScheme.onSurface
                    )
                    Text(appText(R.string.ui_wireless_cast_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onStartScan, enabled = !castState.scanning) {
                    if (castState.scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = WmAccent)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = appText(R.string.ui_wireless_cast_rescan))
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                castState.connectedDevice?.let { connected ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(WmAccent.copy(alpha = 0.14f))
                            .border(1.dp, WmAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CastConnected, contentDescription = null, tint = WmAccent, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text(connected.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    castState.statusMessage ?: connected.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onTogglePlayPause, modifier = Modifier.weight(1f)) {
                                Icon(
                                    if (castState.isRemotePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (castState.isRemotePlaying) appText(R.string.ui_pause) else appText(R.string.ui_play))
                            }
                            OutlinedButton(onClick = onDisconnect, modifier = Modifier.weight(1f)) {
                                Text(appText(R.string.ui_wireless_cast_disconnect), color = WmAccent)
                            }
                        }
                    }
                }

                if (castState.isConnecting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = WmAccent)
                        Text(appText(R.string.ui_wireless_cast_connecting), style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text(
                    text = appText(R.string.ui_wireless_cast_devices_header),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (castState.devices.isEmpty()) {
                    Text(
                        text = if (castState.scanning) {
                            appText(R.string.ui_wireless_cast_scanning)
                        } else {
                            appText(R.string.ui_wireless_cast_empty)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(castState.devices, key = { "${it.type}_${it.id}" }) { device ->
                            val isSelected = castState.connectedDevice?.id == device.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) WmAccent.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .clickable(enabled = !castState.isConnecting) {
                                        onConnect(device)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isSelected -> Icons.Default.CastConnected
                                        device.type == WirelessDeviceType.CHROMECAST -> Icons.Default.Cast
                                        else -> Icons.Default.Tv
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) WmAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = device.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isSelected) appText(R.string.ui_wireless_cast_connected) else appText(R.string.ui_wireless_cast_connect),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) WmAccent else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                castState.errorMessage?.let { err ->
                    Text(err, color = WmAccent, style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = appText(R.string.ui_cast_screen),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        openSystemActivity(
                            Intent(Settings.ACTION_CAST_SETTINGS),
                            appText(R.string.ui_couldn_t_open_cast_settings_use_cast_or)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(appText(R.string.ui_device_cast_settings)) }
                OutlinedButton(
                    onClick = {
                        openSystemActivity(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_LAUNCHER)
                                .setPackage("com.google.android.apps.chromecast.app"),
                            appText(R.string.ui_couldn_t_open_google_home_check_that_the)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Chromecast · Google Home") }

                fallbackMessage?.let { Text(it, color = WmAccent, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(appText(R.string.ui_close)) }
        }
    )
}

/**
 * Compact remote playback controller shown over the video surface while casting
 * to a Chromecast or DLNA Smart TV.
 */
@Composable
internal fun RemoteCastControlOverlay(
    castState: WirelessCastState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDisconnect: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val device = castState.connectedDevice ?: return
    val duration = castState.remoteDurationMs.coerceAtLeast(0L)
    val position = castState.remotePositionMs.coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xD812141A))
            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.clickable(onClick = onOpenPicker)
        ) {
            Icon(Icons.Default.CastConnected, contentDescription = null, tint = WmAccent, modifier = Modifier.size(20.dp))
            Column {
                Text(
                    text = device.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (device.type == WirelessDeviceType.CHROMECAST) "Chromecast" else "DLNA TV",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp
                )
            }
        }

        if (duration > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(formatCastTime(position), color = Color.White, fontSize = 11.sp)
                Slider(
                    value = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac -> onSeek((duration * frac).toLong()) },
                    colors = SliderDefaults.colors(thumbColor = WmAccent, activeTrackColor = WmAccent),
                    modifier = Modifier.weight(1f)
                )
                Text(formatCastTime(duration), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IconButton(onClick = { onSeek((position - 10_000L).coerceAtLeast(0L)) }) {
                Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(WmAccent)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (castState.isRemotePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (castState.isRemotePlaying) appText(R.string.ui_pause) else appText(R.string.ui_play),
                    tint = Color.White
                )
            }
            IconButton(onClick = {
                val target = if (duration > 0L) (position + 10_000L).coerceAtMost(duration) else position + 10_000L
                onSeek(target)
            }) {
                Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            Slider(
                value = castState.remoteVolume,
                onValueChange = onVolumeChange,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDisconnect) {
                Text(appText(R.string.ui_wireless_cast_disconnect), color = WmAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
