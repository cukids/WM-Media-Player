package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.domain.model.MomentLink
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.IntentCompat
import com.appsonlab.watchmongplayer.ui.screens.parseVideoUrl

internal sealed interface ExternalMedia {
    data class Files(val uris: List<Uri>) : ExternalMedia
    data class Scene(val link: MomentLink) : ExternalMedia
    data class Link(val url: String) : ExternalMedia
    data object Unsupported : ExternalMedia
}

internal fun sharedVideoUrl(text: CharSequence?): String? {
    val value = text?.take(16384)?.trim()?.toString().orEmpty()
    val candidate = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE).find(value)?.value ?: return null
    return parseVideoUrl(candidate)?.address?.toString()
}

internal fun isExternalMediaType(type: String?): Boolean {
    val mime = type?.substringBefore(';')?.trim()?.lowercase() ?: return false
    return mime.startsWith("video/") || mime.startsWith("audio/") ||
        mime == "application/ogg" || mime == "application/x-flac"
}

internal fun Intent.isExternalMediaRequest() = action == Intent.ACTION_VIEW ||
    action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE

internal fun Intent.externalMedia(resolvedType: String?): ExternalMedia {
    if (!isExternalMediaRequest()) return ExternalMedia.Unsupported
    if (action == Intent.ACTION_VIEW && data?.scheme == "watchmongplayer") {
        return MomentLink.parse(data.toString())?.let(ExternalMedia::Scene) ?: ExternalMedia.Unsupported
    }
    val mime = resolvedType?.substringBefore(';')?.trim()?.lowercase()
    if (action == Intent.ACTION_SEND && mime == "text/plain") {
        val text = getCharSequenceExtra(Intent.EXTRA_TEXT) ?: clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
        MomentLink.fromText(text)?.let { return ExternalMedia.Scene(it) }
        return sharedVideoUrl(text)?.let(ExternalMedia::Link) ?: ExternalMedia.Unsupported
    }
    if (!isExternalMediaType(mime)) return ExternalMedia.Unsupported
    val received = when (action) {
        Intent.ACTION_VIEW -> listOfNotNull(data)
        else -> buildList {
            if (action == Intent.ACTION_SEND_MULTIPLE) {
                IntentCompat.getParcelableArrayListExtra(this@externalMedia, Intent.EXTRA_STREAM, Uri::class.java)?.let(::addAll)
            } else {
                IntentCompat.getParcelableExtra(this@externalMedia, Intent.EXTRA_STREAM, Uri::class.java)?.let(::add)
            }
            clipData?.let { clip ->
                for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(::add)
            }
        }
    }
    val documents = received.filter { uri ->
        uri.scheme == "content" && !uri.authority.isNullOrBlank() &&
            !(DocumentsContract.isTreeUri(uri) && uri.pathSegments.size == 2)
    }.distinct()
    if (documents.isEmpty()) return ExternalMedia.Unsupported
    return ExternalMedia.Files(documents)
}
