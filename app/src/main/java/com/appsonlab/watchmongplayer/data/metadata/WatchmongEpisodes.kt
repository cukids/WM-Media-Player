package com.appsonlab.watchmongplayer.data.metadata

import org.jsoup.nodes.Document

data class WatchmongEpisode(val number: Int, val title: String, val synopsis: String, val still: String?)
data class WatchmongSeason(val seasons: List<Int>, val episodes: List<WatchmongEpisode>)
internal fun parseWatchmongSeason(doc: Document, base: String, expectedId: String, season: Int): WatchmongSeason {
    val page = WatchmongPages.requestedPage(base, doc.location())
    require(page?.queryParameter("media") == "tv" && page.queryParameter("id") == expectedId &&
        page.queryParameter("season") == season.toString()) { "요청한 시즌을 확인할 수 없습니다." }
    val list = doc.getElementById("wmEpList")
    val links = list?.parent()?.select("a[href*=season]")?.mapNotNull { anchor ->
        val url = WatchmongPages.siteUrl(base,anchor.attr("href")) ?: return@mapNotNull null
        if (url.queryParameter("id") != expectedId || url.queryParameter("media") != "tv") return@mapNotNull null
        url.queryParameter("season")?.toIntOrNull()?.let { it to anchor }
    }.orEmpty()
    val active = links.firstOrNull { (_,a) -> a.attr("style").replace(" ","").contains("background:var(--accent)") || a.attr("aria-current") == "page" }?.first
    val rows = if (active != null && active != season) emptyList() else list?.select(".wm-ep-row")?.mapNotNull { row ->
        val spans = row.select("span")
        val header = spans.firstOrNull { Regex("""\d+\s*화""").matches(it.text().trim()) } ?: return@mapNotNull null
        val number = header.text().takeWhile(Char::isDigit).toIntOrNull() ?: return@mapNotNull null
        val title = header.nextElementSibling()?.text().orEmpty()
        WatchmongEpisode(number,title,row.selectFirst("p")?.text().orEmpty(),
            WatchmongPages.resolveImage(base,row.selectFirst(".wm-ep-still img")?.attr("src").orEmpty()))
    }.orEmpty()
    return WatchmongSeason((links.map { it.first } + season).distinct().sorted(), rows.distinctBy { it.number }.sortedBy { it.number })
}
