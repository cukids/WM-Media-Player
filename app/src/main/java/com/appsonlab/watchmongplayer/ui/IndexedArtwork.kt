package com.appsonlab.watchmongplayer.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

// Catalog revisions and connectivity can change a missing artwork result even for the same scan.
internal data class IndexedArtworkInputs(
    val local: List<MediaItem>,
    val disabledFolders: Set<String>,
    val network: List<MediaItem>,
    val direct: List<MediaItem>,
    val remote: Boolean,
    val networkAutoPosters: Boolean,
    val posterSources: Set<String>,
    val catalogRevision: Long,
    val networkEpoch: Long
)

internal fun artworkConnectivity(context: Context) = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    if (manager == null) {
        close()
        return@callbackFlow
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }
        override fun onLost(network: Network) { trySend(false) }
    }
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
