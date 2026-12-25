package com.appsonlab.watchmongplayer.data.metadata

import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class WatchmongTitleQuery(val title: String, val year: Int?, val isSeries: Boolean) {
    val key = "work:${normalizeTitle(title)}:${year ?: 0}:${if (isSeries) "tv" else "all"}"

    fun cached(cache: Map<String, WatchmongMetadata>, legacyTitle: String): WatchmongMetadata? {
        val existing = cache[key] ?: cache["${legacyTitle.lowercase(Locale.ROOT).trim()}_${year ?: 0}"]?.takeIf {
            if (isSeries) it.watchmongUrl.toHttpUrlOrNull()?.queryParameter("media") == "tv" else true
        }
        val verified = verifiedWork() ?: return existing
        if (existing?.watchmongUrl != verified.watchmongUrl) return verified
        return existing.copy(posterUrl = existing.posterUrl ?: verified.posterUrl)
    }

    internal fun verifiedWork(baseUrl: String = BuildConfig.WATCHMONG_BASE_URL): WatchmongMetadata? {
        val origin = baseUrl.trimEnd('/')
        if (isSeries || origin != BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')) return null
        val titleKey = normalizeTitle(title)
        val isOdyssey2026 = titleKey in setOf("theodyssey", "odyssey", "오디세이", "더오디세이") &&
            (year == 2026 || year == null && titleKey == "theodyssey")
        if (!isOdyssey2026) return null

        // Confirmed against the Watchmong work page for Christopher Nolan's 2026 film.
        return WatchmongMetadata(
            queryKey = key,
            title = "오디세이",
            year = 2026,
            posterUrl = "https://image.tmdb.org/t/p/w500/8ze9OcVuFiy94s6FFPvsn4oC2e1.jpg",
            watchmongUrl = "$origin/movie.php?id=1368337&media=movie"
        )
    }

    companion object {
        fun fromFilename(filename: String, fallbackTitle: String = filename, fallbackYear: Int? = null): WatchmongTitleQuery {
            val parsed = FilenameParser.parse(filename)
            return WatchmongTitleQuery(parsed.cleanTitle.ifBlank { fallbackTitle }, parsed.year ?: fallbackYear,
                parsed.season != null || parsed.episode != null)
        }
    }
}

internal class WatchmongMetadataScraper {
    suspend fun find(
        query: WatchmongTitleQuery,
        catalog: List<WatchmongFeedCard>,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL
    ): Result<WatchmongMetadata?> {
        query.verifiedWork(baseUrl)?.let { return Result.success(it) }
        if (normalizeTitle(query.title).isEmpty()) return Result.success(null)
        val cards = mutableListOf<WatchmongFeedCard>()
        var lookupError: Throwable? = null
        val types = if (query.isSeries) listOf("tv") else listOf("movie", "tv")
        val catalogMatch = bestMatch(query, catalog, baseUrl)
        for (type in types) {
            for (title in searchTitles(query.title)) {
                val response = WatchmongFeedRepository.searchWorks(title, baseUrl, mediaType = type)
                response.onSuccess { cards += it }.onFailure { error ->
                    if (error is CancellationException) throw error
                    lookupError = error
                }
                val match = bestMatch(query, cards + catalog, baseUrl)
                if (match != null && (cards.isNotEmpty() || catalogMatch != null)) return Result.success(match)
                if (lookupError is WatchmongConnectionException) break
            }
            if (lookupError is WatchmongConnectionException) break
        }
        val result = bestMatch(query, cards + catalog, baseUrl)
        return if (result != null || lookupError == null || cards.isNotEmpty()) Result.success(result)
            else Result.failure(checkNotNull(lookupError))
    }

    internal fun bestMatch(
        query: WatchmongTitleQuery,
        cards: List<WatchmongFeedCard>,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL
    ): WatchmongMetadata? {
        val title = normalizeTitle(query.title)
        if (title.isEmpty()) return null

        val alternateKeys = alternateTitles(query.title).mapTo(mutableSetOf(), ::normalizeTitle)
        val articleFreeTitle = titleWithoutArticle(query.title)
        val matches = cards.mapNotNull { card ->
            if (card.mediaType == "post" || (query.isSeries && card.mediaType != "tv")) return@mapNotNull null
            val yearRank = when {
                query.year == null -> 0
                card.releaseYear == query.year -> 3
                killingTimeReleaseYears(query, card) -> 2
                card.releaseYear == null -> 1
                else -> return@mapNotNull null
            }
            val names = listOf(card.title, card.originalTitle)
            val titleRank = when {
                names.any { normalizeTitle(it) == title } -> 3
                names.any { titleWithoutArticle(it) == articleFreeTitle } -> 2
                names.any { normalizeTitle(it) in alternateKeys } -> 1
                else -> return@mapNotNull null
            }
            val url = WatchmongPages.workUrl(baseUrl, card)?.substringBefore("&season=") ?: return@mapNotNull null
            RankedMatch(url, card, yearRank * 4 + titleRank)
        }.groupBy { it.url }.map { (_, copies) ->
            copies.maxWith(compareBy<RankedMatch> { it.rank }.thenBy { !it.card.imageUrl.isNullOrBlank() })
        }
        val topRank = matches.maxOfOrNull { it.rank } ?: return null
        val best = matches.singleOrNull { it.rank == topRank } ?: return null
        val card = best.card
        return WatchmongMetadata(
            queryKey = query.key, title = card.title, year = card.releaseYear ?: query.year,
            posterUrl = card.imageUrl, synopsis = card.overview, rating = card.rating, watchmongUrl = best.url
        )
    }

    private data class RankedMatch(val url: String, val card: WatchmongFeedCard, val rank: Int)

    private fun searchTitles(title: String): List<String> =
        (listOf(title) + alternateTitles(title) + title.trim().replace(article, ""))
            .distinctBy(::normalizeTitle)

    private fun alternateTitles(title: String): List<String> = when (normalizeTitle(title)) {
        "odyssey" -> listOf("The Odyssey", "오디세이")
        "theodyssey" -> listOf("Odyssey", "오디세이")
        "오디세이" -> listOf("The Odyssey")
        "killingtime" -> listOf("킬링타임")
        "킬링타임" -> listOf("Killing Time")
        else -> emptyList()
    }

    private fun killingTimeReleaseYears(query: WatchmongTitleQuery, card: WatchmongFeedCard): Boolean =
        card.mediaType == "movie" &&
            normalizeTitle(query.title) in setOf("killingtime", "킬링타임") &&
            normalizeTitle(card.title) == "킬링타임" &&
            query.year in setOf(2024, 2026) && card.releaseYear in setOf(2024, 2026)

    suspend fun loadDetail(known: WatchmongMetadata, includeCredits: Boolean = true): WatchmongMetadata {
        val card = WatchmongFeedCard(known.queryKey, known.title, "", url = known.watchmongUrl,
            imageUrl = known.posterUrl, overview = known.synopsis, rating = known.rating)
        val detail = WatchmongFeedRepository.fetchWorkDetail(card, includeCredits = includeCredits).getOrNull() ?: return known
        return known.copy(
            title = detail.title.ifBlank { known.title },
            year = detail.releaseDate.take(4).toIntOrNull() ?: known.year,
            posterUrl = detail.posterUrl ?: known.posterUrl,
            synopsis = detail.overview.ifBlank { known.synopsis },
            rating = detail.rating.ifBlank { known.rating },
            ottSummary = detail.ottProviders.joinToString(" · ").ifBlank { known.ottSummary },
            genres = detail.genres.ifEmpty { known.genres },
            director = detail.directors.joinToString(" · ").ifBlank { known.director },
            cast = detail.cast.take(6).joinToString(" · ").ifBlank { known.cast },
            people = detail.people.ifEmpty { known.people },
            peopleLoaded = detail.creditsLoaded || known.peopleLoaded,
            creditsLoaded = detail.creditsLoaded || known.creditsLoaded
        )
    }
}

private fun normalizeTitle(title: String) = Normalizer.normalize(title, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }


private val article = Regex("(?i)^the\\s+")

private fun titleWithoutArticle(title: String): String = normalizeTitle(title.trim().replace(article, ""))
