package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.data.metadata.*
import com.appsonlab.watchmongplayer.data.subtitle.opensubtitles.*
import com.appsonlab.watchmongplayer.domain.model.*
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.ui.screens.playbackBadgeTop
import com.appsonlab.watchmongplayer.ui.screens.previewMovies
import com.appsonlab.watchmongplayer.ui.screens.themeMovies
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class PlaybackDiscoveryTest {
    private val base = "https://watchmong.com"
    private val card = WatchmongFeedCard("movie", "오디세이", "", url = "$base/movie.php?id=1368337&media=movie")

    @Test fun creditsKeepIdentityAndRejectWrongPersonOrHome() {
        val page = WatchmongPages.readPage("""
            <h1>오디세이</h1><section><div>감독</div><a href="person.php?id=525"><img src="/photo.jpg"><span>크리스토퍼 놀란</span></a></section>
            <div id="wmCastRow"><a href="person.php?id=1892"><img src="/actor.jpg"><div>맷 데이먼</div><div>Odysseus</div></a>
            <a href="https://example.com/person.php?id=9">외부</a></div>
        """.trimIndent(), card.url)
        val people = WatchmongPages.parseDetail(page, base, card)!!.people
        assertEquals(listOf("감독","출연"), people.map { it.role })
        val actor = people.last()
        assertEquals("Odysseus", actor.character)
        assertEquals("맷 데이먼", actor.name)
        assertNotNull(actor.photo)
        val target = WatchmongPages.requestedPage(base, actor.url!!)!!
        assertTrue(WatchmongPages.matchesRequestedPage(base, target, "$base/person.php?id=1892"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, target, "$base/person.php?id=525"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, target, base))
        val html = "<div class=person-profile><p>인물 소개</p></div>"
        assertEquals("인물 소개", WatchmongPages.personBio(WatchmongPages.readPage(html, actor.url!!), base, actor.url!!))
        assertEquals("", WatchmongPages.personBio(WatchmongPages.readPage(html, base), base, actor.url!!))
    }

    @Test fun manualTitleKeepsNumbersAndFilenamesDropReleaseTags() {
        val parser = com.appsonlab.watchmongplayer.domain.parser.FilenameParser
        assertEquals("Blade Runner 2049", parser.subtitleQuery("Blade Runner 2049").cleanTitle)
        assertEquals(2024, parser.subtitleQuery("Heretic (2024)").year)
        assertEquals("The Odyssey", parser.subtitleQuery("The.Odyssey.2026.1080p.mkv").cleanTitle)
    }

    @Test fun badgesClearBackButtonAtInlineFoldAndFullscreenHeights() {
        for (height in listOf(168, 230, 496, 788, 1200)) {
            for (hit in listOf(30, 44, 68)) {
                val top = maxOf(0.dp, height.dp * .103f - hit.dp / 2)
                assertTrue(playbackBadgeTop(height.dp, hit.dp) >= top + hit.dp + 4.dp)
            }
        }
    }

    @Test fun differentThemeCoversAndPosterlessFallback() {
        val movies = (1..AppThemeMode.entries.size).map { n -> card.copy(id = n.toString(), imageUrl = "https://example.com/$n.jpg") }
        val pool = previewMovies(WatchmongFeedBundle(nowPlaying = movies + card.copy(mediaType = "tv"), boxOffice = movies))
        assertEquals(movies, pool)
        assertEquals(movies.size, AppThemeMode.entries.map { themeMovies(it, pool).first().imageUrl }.distinct().size)
        assertTrue(themeMovies(AppThemeMode.entries.last(), pool.take(1)).isEmpty())
    }

    private fun api(server: MockWebServer) = Retrofit.Builder().baseUrl(server.url("/api/v1/"))
        .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
        .build().create(OpenSubtitlesApi::class.java)

    @Test fun subtitleFallbackKeepsEpisodeAndLanguage() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"data":[]}"""))
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"9","attributes":{"files":[{"file_id":17}]}}]}"""))
            val list = lookupSubtitles(api(server), "Example", "ko,en", null, 2, 3, null, "42", null, null)
            assertEquals(17, list.single().attributes.files.single().fileId)
            assertEquals("42", server.takeRequest().requestUrl!!.queryParameter("parent_tmdb_id"))
            val fallback = server.takeRequest().requestUrl!!
            assertEquals("en,ko", fallback.queryParameter("languages"))
            assertEquals("3", fallback.queryParameter("episode_number"))
            assertEquals("2", fallback.queryParameter("season_number"))
        }
    }

    @Test fun unauthorizedSearchSurfacesTheFirstError() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            val error = runCatching { runBlocking { lookupSubtitles(api(server), "Heretic", "ko", 2024,
                null, null, "1", null, null, null) } }.exceptionOrNull()
            assertEquals(401, (error as HttpException).code())
            assertEquals(1, server.requestCount)
        }
    }
}
