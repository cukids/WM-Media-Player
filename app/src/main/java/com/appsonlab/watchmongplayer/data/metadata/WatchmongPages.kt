package com.appsonlab.watchmongplayer.data.metadata

import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.WatchmongCredit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import kotlinx.serialization.json.*

internal data class PrivacyPolicyParagraph(val text: String, val isHeading: Boolean)

internal object WatchmongPages {
    private val json = Json { ignoreUnknownKeys = true }
    private val ratingPattern = Regex("""(?:[★⭐]\s*(?:TMDB\s*)?|TMDB\s*[:：]?\s*)(10(?:\.0+)?|[0-9](?:\.[0-9]+)?)(?![\d.])""")
    private val yearPattern = Regex("""\b(?:19|20)\d{2}\b""")

    fun searchUrl(base: String, title: String): String = base.toHttpUrl().newBuilder()
        .encodedPath("/search.php").addQueryParameter("q", title).build().toString()

    fun siteUrl(base: String, raw: String): HttpUrl? {
        val origin = base.toHttpUrlOrNull() ?: return null
        return origin.resolve(Parser.unescapeEntities(raw.trim(), false))?.takeIf {
            it.scheme == origin.scheme && it.port == origin.port &&
                it.host.removePrefix("www.") == origin.host.removePrefix("www.") &&
                it.username.isEmpty() && it.password.isEmpty()
        }
    }

    fun workUrl(base: String, card: WatchmongFeedCard, candidate: String = card.url): String? {
        val saved = siteUrl(base, candidate)?.takeIf {
            it.encodedPath == "/movie.php" && it.queryParameter("id").isWorkId()
        }
        val declaredId = card.workId.takeIf { it.isWorkId() }
        val matching = saved?.takeIf { declaredId == null || it.queryParameter("id") == declaredId }
        val id = declaredId ?: matching?.queryParameter("id") ?: return null
        val type = matching?.queryParameter("media") ?: card.mediaType
        if (type !in setOf("movie", "tv")) return null
        return base.toHttpUrl().newBuilder().encodedPath("/movie.php")
            .addQueryParameter("id", id).addQueryParameter("media", type).apply {
                matching?.queryParameter("season")?.toIntOrNull()?.takeIf { it >= 0 }?.let {
                    addQueryParameter("season", it.toString())
                }
            }.build().toString()
    }

    fun isPostUrl(base: String, raw: String) = siteUrl(base, raw)?.let {
        it.encodedPath == "/board.php" && it.queryParameter("view").isWorkId()
    } == true

    fun requestedPage(base: String, raw: String): HttpUrl? = siteUrl(base, raw)?.takeIf { url ->
        url.isHttps && when (url.encodedPath) {
            "/movie.php" -> url.queryParameter("id").isWorkId() && url.queryParameter("media") in setOf("movie", "tv")
            "/person.php" -> url.queryParameter("id").isWorkId()
            "/board.php" -> !url.queryParameter("b").isNullOrBlank() && url.queryParameter("view").isWorkId()
            else -> false
        }
    }

    fun matchesRequestedPage(base: String, expected: HttpUrl, actual: String): Boolean {
        val page = requestedPage(base, actual) ?: return false
        if (page.encodedPath != expected.encodedPath) return false
        val keys = when (page.encodedPath) {
            "/movie.php" -> listOf("id", "media", "season")
            "/person.php" -> listOf("id")
            else -> listOf("b", "view")
        }
        return keys.all { page.queryParameter(it) == expected.queryParameter(it) }
    }

    fun detailLink(base: String, card: WatchmongFeedCard, candidate: String = card.url): String {
        if (card.mediaType == "post" && isPostUrl(base, candidate)) return siteUrl(base, candidate).toString()
        return workUrl(base, card, candidate) ?: searchUrl(base, card.title)
    }

    fun isBrowserCheck(html: String) = html.contains("src=\"/cupid.js", true) ||
        html.contains("src='/cupid.js", true)

    fun readPage(html: String, url: String): Document {
        val doc = Jsoup.parse(html, url)
        if (doc.selectFirst("script[src*=/cupid.js]") != null) {
            throw WatchmongConnectionException(WatchmongConnectionProblem.BROWSER_CHECK)
        }
        return doc
    }

    fun parsePrivacyPolicy(doc: Document): List<PrivacyPolicyParagraph> {
        val body = doc.selectFirst(".privacy-wrap") ?: doc.selectFirst("main") ?: return emptyList()
        val heading = body.selectFirst("h1")?.text().orEmpty().filterNot(Char::isWhitespace)
        if (!heading.contains("개인정보처리방침") && !heading.equals("PrivacyPolicy", ignoreCase = true)) {
            return emptyList()
        }
        val blocks = setOf("h2", "h3", "p", "li", "tr")
        return body.select("h2, h3, p, li, tr").mapNotNull { element ->
            if (element.parents().any { it.tagName() in blocks }) return@mapNotNull null
            val tag = element.tagName()
            val text = when (tag) {
                "li" -> "• " + element.text()
                "tr" -> element.children().joinToString(" · ") { it.text() }
                else -> element.text()
            }
            text.takeIf { it.isNotBlank() }?.let { PrivacyPolicyParagraph(it, tag == "h2" || tag == "h3") }
        }
    }

    fun parseCards(root: Element, base: String, prefix: String, badge: String, accent: Long,
        posts: Boolean = false): List<WatchmongFeedCard> {
        return root.select("a[href], [data-href], [data-url], [onclick]").mapNotNull { element ->
            val href = element.attr("href").ifBlank { element.attr("data-href") }.ifBlank { element.attr("data-url") }
                .ifBlank { Regex("""(?:movie|board)\.php\?[^'"\s)]+""").find(element.attr("onclick"))?.value.orEmpty() }
            val url = siteUrl(base, href) ?: return@mapNotNull null
            val isPost = isPostUrl(base, url.toString())
            val id = url.queryParameter(if (posts) "view" else "id")
            if (!id.isWorkId() || if (posts) !isPost else url.encodedPath != "/movie.php") return@mapNotNull null
            val media = if (posts) "post" else url.queryParameter("media")?.takeIf { it in setOf("movie", "tv") } ?: "movie"
            val title = element.selectFirst("[class*=title], h2, h3, h4, strong")?.text()
                ?: element.selectFirst("img[alt]")?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: element.attr("title").takeIf { it.isNotBlank() }
                ?: element.ownText().ifBlank { element.text() }
            val name = title.replace(ratingPattern, "").trim().take(140)
            if (name.length < 2 || name.all { it.isDigit() }) return@mapNotNull null
            val box = element.parent()?.takeIf { parent ->
                parent.select("a[href*=movie.php], a[href*=view=]").size <= 1
            } ?: element
            val score = rating(box.text())
            val year = yearPattern.find(box.text().replaceFirst(title, ""))?.value.orEmpty()
            val overview = box.selectFirst("[class*=overview], [class*=synopsis], [class*=summary], [data-overview]")
                ?.let { it.attr("data-overview").ifBlank { it.text() } }.orEmpty()
            val image = (element.selectFirst("img") ?: box.selectFirst("img"))?.let {
                resolveImage(base, it.attr("data-src").ifBlank { it.attr("src") })
            }
            val originalTitle = element.attr("data-original-title").ifBlank {
                box.selectFirst("[data-original-title], [class*=original-title], [class*=original_name]")
                    ?.let { it.attr("data-original-title").ifBlank { it.text() } }.orEmpty()
            }
            val card = WatchmongFeedCard(
                id = "${prefix}_${media}_$id", title = name,
                subtitle = listOf(year, score.takeIf { it.isNotBlank() }?.let { "★ $it" }.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" · "),
                badge = badge, url = url.toString(), imageUrl = image, accentColorHex = accent,
                workId = id.orEmpty(), mediaType = media, overview = overview, rating = score,
                originalTitle = originalTitle.take(140), releaseYear = year.toIntOrNull()
            )
            card.copy(url = detailLink(base, card))
        }.distinctBy { it.url }
    }

    fun parseDetail(doc: Document, base: String, card: WatchmongFeedCard): WatchmongWorkDetail? {
        val actual = siteUrl(base, doc.location()) ?: return null
        val expected = workUrl(base, card)?.toHttpUrl() ?: return null
        if (actual.encodedPath != expected.encodedPath ||
            actual.queryParameter("id") != expected.queryParameter("id") ||
            actual.queryParameter("media")?.let { it != expected.queryParameter("media") } == true) return null

        val structured = doc.select("script[type=application/ld+json]").asSequence().mapNotNull {
            runCatching { json.parseToJsonElement(it.data()) }.getOrNull()
        }.flatMap(::jsonObjects).firstOrNull { candidate ->
            val kind = candidate["@type"]
            (when (kind) {
                is JsonPrimitive -> listOf(kind.content)
                is JsonArray -> kind.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                else -> emptyList()
            }).any { it in setOf("Movie", "TVSeries", "TVSeason", "TVEpisode", "CreativeWork") }
        }
        fun field(key: String) = (structured?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
        val fromBody = doc.selectFirst("[itemprop=description]:not(meta), .overview, .synopsis, .plot, [class$=-overview], [class$=-synopsis]")
            ?.text().orEmpty()
        val score = ((structured?.get("aggregateRating") as? JsonObject)?.get("ratingValue") as? JsonPrimitive)
            ?.contentOrNull.orEmpty().ifBlank { rating(doc.body().text()) }
        val description = fromBody.ifBlank { field("description") }.ifBlank {
            doc.selectFirst("meta[property=og:description]")?.attr("content").orEmpty()
        }
        val plot = description.takeUnless { it.contains("줄거리 정보가 아직 없") || it.startsWith("OTT 요금제") }.orEmpty()
        val directorSection = doc.selectFirst("div:matchesOwn(^\\s*(?:🎬\\s*)?감독\\s*$)")?.parent()
        val directorProfiles = people(directorSection, base, "감독")
        val castProfiles = people(doc.getElementById("wmCastRow"), base, "출연")
        val directors = directorProfiles.map { it.name }.ifEmpty { structuredNames(structured?.get("director")) }
        val cast = castProfiles.map { it.name }.ifEmpty { structuredNames(structured?.get("actor")) }
        val genres = structuredNames(structured?.get("genre")).ifEmpty {
            doc.select("a.sm-pill[href*=genre=]").map { it.text().trim().removePrefix("#") }
                .filter(String::isNotBlank).distinct()
        }
        val originalTitle = field("alternateName").ifBlank {
            doc.selectFirst("[class*=original-title], [class*=original_title], .sub-title, .en-title")?.text()?.trim().orEmpty()
        }.ifBlank { card.originalTitle }
        return WatchmongWorkDetail(
            title = field("name").ifBlank { doc.selectFirst("h1")?.text()?.trim().orEmpty() }.ifBlank { card.title },
            overview = plot, rating = score, releaseDate = field("datePublished"),
            posterUrl = resolveImage(base, field("image").ifBlank {
                doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty()
            }), detailUrl = expected.toString(),
            genres = genres, directors = directors, cast = cast, people = directorProfiles + castProfiles,
            creditsLoaded = structured != null || doc.selectFirst("h1")?.text() == card.title,
            originalTitle = originalTitle
        )
    }

    private fun people(section: Element?, base: String, role: String): List<WatchmongCredit> =
        section?.select("a[href*=person.php]")?.mapNotNull { link ->
            val target = requestedPage(base, link.attr("href"))?.takeIf { it.encodedPath == "/person.php" } ?: return@mapNotNull null
            val labels = link.select("div,span").map { it.ownText().trim() }.filter { it.any(Char::isLetterOrDigit) }
            val name = labels.firstOrNull() ?: link.ownText().trim().ifBlank { link.selectFirst("img")?.attr("alt").orEmpty() }
            if (name.isBlank()) return@mapNotNull null
            val image = link.selectFirst("img")?.let { resolveImage(base, it.attr("data-src").ifBlank { it.attr("src") }) }
            WatchmongCredit(name, role, image, target.toString(), labels.getOrNull(1).orEmpty())
        }.orEmpty().distinctBy { it.url }

    internal fun personBio(doc: Document, base: String, link: String): String {
        val expected = requestedPage(base, link) ?: return ""
        if (expected.encodedPath != "/person.php" || !matchesRequestedPage(base, expected, doc.location())) return ""
        return doc.selectFirst(".person-profile p, [itemprop=description], .biography")?.text().orEmpty()
    }

    private fun structuredNames(value: JsonElement?): List<String> = when (value) {
        is JsonArray -> value.flatMap(::structuredNames)
        is JsonObject -> structuredNames(value["name"])
        is JsonPrimitive -> listOfNotNull(value.contentOrNull?.trim()?.takeIf(String::isNotBlank))
        else -> emptyList()
    }.distinct()

    private fun jsonObjects(value: JsonElement): Sequence<JsonObject> = when (value) {
        is JsonArray -> value.asSequence().flatMap(::jsonObjects)
        is JsonObject -> sequenceOf(value) + (value["@graph"]?.let(::jsonObjects) ?: emptySequence())
        else -> emptySequence()
    }

    fun resolveImage(base: String, raw: String): String? {
        if (raw.isBlank() || raw == "null") return null
        if (raw.matches(Regex("""/[\w-]+\.(?:jpg|jpeg|png|webp)""", RegexOption.IGNORE_CASE))) {
            return "https://image.tmdb.org/t/p/w500$raw"
        }
        return base.toHttpUrl().resolve(Parser.unescapeEntities(raw, false))
            ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()
    }

    fun rating(text: String) = ratingPattern.find(text)?.groupValues?.get(1).orEmpty()

    private fun String?.isWorkId() = this != null && this.matches(Regex("[1-9][0-9]{0,11}"))
}
