package com.appsonlab.watchmongplayer.domain.model

import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

data class SeriesEpisode(val title: String, val year: Int?, val season: Int, val number: Int?, val workId: String? = null) {
    val key = title.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit) + "|" + (year ?: "")
    val label get() = if (number != null) "시즌 $season · ${number}화" else "시즌 $season"
    fun sameSeries(other: SeriesEpisode) = if (workId != null && other.workId != null) workId == other.workId else key == other.key
}
private val seasonFolder = Regex("""(?i)(?:season|시즌|s)\s*(\d{1,2})""")
private val bareEpisode = Regex("""(?i)(?:(?:ep?|episode)\s*)?(\d{1,3})(?:화|회)?""")
private val startsWithEpisode = Regex("""(?i)^(?:s\d{1,2}[ ._-]*e\d|ep?\d|\d{1,3}(?:화|회)|\d{1,2}x\d{1,3})""")

fun episodeIdentity(name: String, parent: String = "", storedSeason: Int? = null, storedNumber: Int? = null,
    year: Int? = null, work: WatchmongMetadata? = null): SeriesEpisode? {
    if (FilenameParser.isAudioFilename(name)) return null
    val url = work?.watchmongUrl?.toHttpUrlOrNull()
    if (url?.queryParameter("media") == "movie") return null
    val tv = url?.queryParameter("media") == "tv"
    val parts = parent.replace('\\','/').split('/').filter(String::isNotBlank)
    val sf = parts.lastOrNull()?.let(seasonFolder::matchEntire)?.groupValues?.get(1)?.toIntOrNull()
    val stem = name.substringBeforeLast('.',name).trim()
    val parsed = FilenameParser.parse(name)
    val ep = parsed.episode ?: storedNumber ?: if (sf != null) bareEpisode.matchEntire(stem)?.groupValues?.get(1)?.toIntOrNull() else null
    if (ep == null && !tv) return null
    val fallback = if (sf != null) parts.dropLast(1).lastOrNull() else parts.lastOrNull()
    val title = if (startsWithEpisode.containsMatchIn(stem) || bareEpisode.matches(stem))
        fallback ?: work?.title else parsed.cleanTitle
    if (title.isNullOrBlank() || title.none(Char::isLetterOrDigit)) return null
    return SeriesEpisode(title, parsed.year ?: year, parsed.season ?: storedSeason ?: sf ?: 1,
        ep, if (tv) url?.queryParameter("id") else null)
}

fun MediaItem.seriesEpisode(): SeriesEpisode? {
    if (mediaType == "오디오") return null
    val parent = networkRemotePath?.substringBeforeLast('/', "")?.takeIf { it.isNotBlank() }
        ?: localDocumentParentId?.substringAfter(':')?.takeIf { '/' in it } ?: folderLabel
    return episodeIdentity(originalFilename, parent, season, episode, year, metadata)
}

fun seriesFiles(media: MediaItem, library: List<MediaItem>): List<MediaItem> {
    val ref = media.seriesEpisode() ?: return emptyList()
    return (listOf(media) + library).distinctBy { it.id }.mapNotNull { item ->
        item.seriesEpisode()?.takeIf(ref::sameSeries)?.let { item to it }
    }.sortedWith(compareBy({ it.second.season }, { it.second.number ?: Int.MAX_VALUE },
        { if (it.first.networkSourceId == media.networkSourceId) 0 else 1 }, { it.first.originalFilename })).map { it.first }
}

fun nextEpisode(media: MediaItem, episodes: List<MediaItem>): MediaItem? {
    val ref = media.seriesEpisode() ?: return null
    val number = ref.number ?: return null
    return episodes.firstOrNull { item -> item.seriesEpisode()?.let {
        it.number != null && ref.sameSeries(it) && (it.season > ref.season || it.season == ref.season && it.number > number)
    } == true }
}

data class SeriesShelf<T>(val first: T, val series: SeriesEpisode?, val members: List<T>)
fun <T> seriesShelves(items: List<T>, identity: (T) -> SeriesEpisode?): List<SeriesShelf<T>> {
    val groups = LinkedHashMap<String, MutableList<Pair<T, SeriesEpisode?>>>()
    val identified = items.map { it to identity(it) }
    val knownIds = identified.mapNotNull { (_,ref) -> ref?.workId?.let { ref.key to it } }
        .groupBy({ it.first }, { it.second }).mapValues { it.value.distinct().singleOrNull() }
    identified.forEachIndexed { index, (item, ref) ->
        groups.getOrPut(if(ref == null) "file:$index" else "tv:${ref.workId ?: knownIds[ref.key] ?: ref.key}") { mutableListOf() }.add(item to ref)
    }
    return groups.values.map { group ->
        val sorted = group.sortedWith(compareBy({ it.second?.season }, { it.second?.number }))
        SeriesShelf(sorted.first().first, sorted.first().second, sorted.map { it.first })
    }
}
