package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.data.metadata.watchmongFeedIsDue
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedBundle
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
import com.appsonlab.watchmongplayer.data.metadata.WatchmongPages
import com.appsonlab.watchmongplayer.data.metadata.WatchmongConnectionException
import com.appsonlab.watchmongplayer.data.metadata.WatchmongConnectionProblem
import com.appsonlab.watchmongplayer.data.metadata.WatchmongMetadataScraper
import com.appsonlab.watchmongplayer.data.metadata.WatchmongTitleQuery
import com.appsonlab.watchmongplayer.data.network.UpnpDlnaClient
import com.appsonlab.watchmongplayer.data.network.walkNetworkFolders
import com.appsonlab.watchmongplayer.domain.model.ThemeSourceFilter
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import com.appsonlab.watchmongplayer.domain.model.WatchmongMetadata
import com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
import com.appsonlab.watchmongplayer.ui.screens.parseVideoUrl
import com.appsonlab.watchmongplayer.ui.screens.youtubeStudioUrl
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.ui.screens.homeTileLayout
import com.appsonlab.watchmongplayer.ui.screens.canUpscale
import com.appsonlab.watchmongplayer.ui.screens.homeScreenSections
import com.appsonlab.watchmongplayer.ui.screens.homeGalleryColumns
import com.appsonlab.watchmongplayer.ui.screens.canEnhanceQuality
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.domain.model.ThemeFolderSelection
import com.appsonlab.watchmongplayer.domain.model.inThemeFolder
import com.appsonlab.watchmongplayer.domain.model.themeFolderOptions
import kotlinx.serialization.builtins.MapSerializer
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.StoredSubtitle
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import com.appsonlab.watchmongplayer.data.account.WatchmongAccountRepository
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class WatchmongRegressionTest {
    private val base = "https://watchmong.com"
    private val film = WatchmongFeedCard("film", "테스트 영화", "", url = "$base/", workId = "123")

    @Test fun canonicalWorkLinksNeverUseHomeAndKeepTvSeason() {
        assertEquals("$base/movie.php?id=123&media=movie", WatchmongPages.detailLink(base, film))
        assertEquals("$base/movie.php?id=55&media=tv&season=2",
            WatchmongPages.detailLink(base, film.copy(workId = "55", url = "/movie.php?id=55&amp;media=tv&amp;season=2")))
        assertEquals("$base/movie.php?id=123&media=movie",
            WatchmongPages.detailLink(base, film.copy(url = "/movie.php?id=55&media=tv")))
        assertTrue(WatchmongPages.detailLink(base, film.copy(workId = "")).startsWith("$base/search.php?q="))
    }

    @Test fun publicSearchParsesRealWorkLinksPlotAndRating() {
        val doc = WatchmongPages.readPage("""
            <a href="/index.php" title="홈">홈</a>
            <article><a href="/movie.php?id=123&amp;media=movie"><span class="title">테스트 영화</span>
            <img src="https://image.tmdb.org/t/p/w342/example.jpg" alt="포스터"></a>
            <div class="synopsis">짧은 &amp; 정확한 줄거리</div><span>⭐ TMDB 7.4</span></article>
        """.trimIndent(), "$base/search.php?q=test")
        val card = WatchmongPages.parseCards(doc, base, "test", "검색", 0L).single()
        assertEquals("짧은 & 정확한 줄거리", card.overview)
        assertEquals("7.4", card.rating)
        assertEquals("$base/movie.php?id=123&media=movie", card.url)
    }

    @Test fun caseOfRedirectAndGraphStructuredDetail() {
        val page = """
            <title>테스트 영화</title><h1>테스트 영화</h1>
            <script type="application/ld+json">
                {"@graph":[{"@type":"WebSite","description":"사이트 전체 설명"},
                    {"@type":"Movie","name":"테스트 영화","description":"한국어 영화 줄거리",
                    "aggregateRating":{"ratingValue":8.2}}]}
            </script>
        """.trimIndent()
        assertNull(WatchmongPages.parseDetail(WatchmongPages.readPage(page, "$base/"), base, film))
        val workUrl = "$base/movie.php?id=123&media=movie"
        val detail = WatchmongPages.parseDetail(WatchmongPages.readPage(page, workUrl), base, film)
        assertEquals("한국어 영화 줄거리", detail?.overview)
        assertEquals("8.2", detail?.rating)
    }

    @Test fun protectedHtmlIsAnExplicitAccessFailure() {
        val content = "<script src='/cupid.js'></script>"
        val error = runCatching { WatchmongPages.readPage(content, "$base/") }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("접속 확인"))
    }

    @Test fun nestedFeedsAndPerMenuFallbackPreserveExistingResults() {
        val nested = Json.parseToJsonElement("""{"data":{"boxOfficeResult":{"dailyBoxOfficeList":[{"id":123}]}}}""").jsonObject
        assertEquals(1, WatchmongFeedRepository.extractArray(nested).size)
        val other = film.copy(id = "other")
        val feed = WatchmongFeedBundle(noticeBoard = listOf(film))
        assertFalse(feed.isEmpty)
        val merged = feed.fillMissing(WatchmongFeedBundle(noticeBoard = listOf(other), boxOffice = listOf(other)))
        assertEquals(listOf(film), merged.itemsForMenu(WatchmongMenuType.NOTICE))
        assertEquals(listOf(other), merged.itemsForMenu(WatchmongMenuType.BOXOFFICE))
    }

    @Test fun validWatchmongViewChoicesAreNotReplaced() {
        val selected = setOf("notice", "gallery", "qna", "point_ranking")
        assertEquals(selected, WatchmongMenuType.resolveVisibleMenus(selected).map { it.key }.toSet())
    }

    @Test fun dlnaUsesServerFolderTreeAndReportsVirtualOnlyServers() = runBlocking {
        var allowRealTree = true
        MockWebServer().use { http ->
            http.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.path == "/desc") return MockResponse().setBody(
                        "<root><device><friendlyName>NAS</friendlyName><serviceList><service>" +
                            "<serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>" +
                            "<controlURL>/cd</controlURL></service></serviceList></device></root>"
                    )
                    val soap = request.body.readUtf8()
                    val folder = when {
                        "<ObjectID>actual</ObjectID>" in soap -> """<container id="child"><dc:title>하위 폴더</dc:title></container>"""
                        "<ObjectID>child</ObjectID>" in soap -> (1..9).joinToString("") { n ->
                            """<item id="v$n"><dc:title>Movie$n.mp4</dc:title><res protocolInfo="http-get:*:video/mp4:*">/videos/$n.mp4</res></item>"""
                        }
                        !allowRealTree -> """<container id="1"><dc:title>All Video</dc:title></container>"""
                        "<ObjectID>folders</ObjectID>" in soap ->
                            """<container id="actual"><dc:title>실제 폴더</dc:title></container>"""
                        else -> """<container id="folders"><dc:title>Browse Folders</dc:title></container>
                            <container id="recent"><dc:title>Recently Added</dc:title></container>"""
                    }
                    val didl = "<DIDL-Lite xmlns:dc='http://purl.org/dc/elements/1.1/'>$folder</DIDL-Lite>".replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                    return MockResponse().setBody("<Envelope><Result>$didl</Result></Envelope>")
                }
            }
            http.start()
            val location = http.url("/desc")
            val src = SavedNetworkSource("test", "NAS", NetworkProtocol.UPNP_DLNA, location.host,
                http.port, location.toString())
            val client = UpnpDlnaClient()
            assertEquals("실제 폴더", client.browseUpnpDirectory(src, "0", 4).getOrThrow().single().name)
            val scan = com.appsonlab.watchmongplayer.data.network.UnifiedNetworkBrowser().scanVideos(src).getOrThrow()
            assertFalse(scan.partial)
            assertEquals(9, scan.videos.size)
            assertTrue(scan.videos.all { it.folderLabel == "하위 폴더" && it.networkSourceId == src.id })
            allowRealTree = false
            assertTrue(client.browseUpnpDirectory(src, "0", 4).exceptionOrNull()?.message.orEmpty().contains("FTP"))
        }
    }

    @Test fun loadsNativeSearchPosterAndMatchingWorkDetail() = runBlocking {
        MockWebServer().use { http ->
            http.enqueue(MockResponse().setBody("""
                <div class="sm-card"><a href="movie.php?id=1473148&amp;media=movie">
                    <div><img class="sm-poster" src="https://image.tmdb.org/t/p/w500/rv3PprTMvEf317skaiTeEYAfJcr.jpg"></div>
                    <div class="sm-card-body"><div class="sm-card-title">젠틀 몬스터</div>
                      <div class="sm-card-meta"><span>⭐ 6.9</span></div>
                    </div></a><button>예고편 재생</button></div>
            """.trimIndent()))
            http.enqueue(MockResponse().setBody("""
                <h1>젠틀 몬스터</h1>
                <div class="movie-overview">피아니스트 루시가 가족과 함께 교외로 이사한다.</div>
                <span>⭐ TMDB 6.9</span>
            """.trimIndent()))
            val origin = http.url("/").toString().trimEnd('/')
            val card = WatchmongFeedRepository.searchWorks("젠틀 몬스터", origin).getOrThrow().single()
            assertTrue(card.imageUrl.orEmpty().startsWith("https://image.tmdb.org/"))
            assertEquals("1473148", card.workId)
            assertEquals("6.9", card.rating)
            val detail = WatchmongFeedRepository.fetchWorkDetail(card, origin).getOrThrow()
            assertEquals("6.9", detail.rating)
            assertTrue(detail.overview.startsWith("피아니스트 루시"))
            assertEquals("$origin/movie.php?id=1473148&media=movie", detail.detailUrl)
            assertEquals("/search.php", http.takeRequest().requestUrl?.encodedPath)
            assertEquals("/movie.php?id=1473148&media=movie", http.takeRequest().path)
        }
    }

    @Test fun networkFilenameGetsWatchmongPosterFromSearchWithoutRequestingDetail() = runBlocking {
        MockWebServer().use { http ->
            val poster = "https://image.tmdb.org/t/p/w500/rv3PprTMvEf317skaiTeEYAfJcr.jpg"
            http.enqueue(MockResponse().setBody("""
                <a href="movie.php?id=1473148&amp;media=movie">
                  <span class="title">젠틀 몬스터</span>
                  <img src="$poster"><span>2026</span>
                </a>
            """.trimIndent()))
            val origin = http.url("/").toString().trimEnd('/')
            val query = WatchmongTitleQuery.fromFilename("젠틀.몬스터.2026.1080p.WEB-DL.mkv")
            val metadata = WatchmongMetadataScraper().find(query, emptyList(), origin).getOrThrow()
            assertEquals(poster, metadata?.posterUrl)
            assertEquals("$origin/movie.php?id=1473148&media=movie", metadata?.watchmongUrl)
            assertEquals("젠틀 몬스터", http.takeRequest().requestUrl?.queryParameter("q"))
            assertEquals(1, http.requestCount)
        }
    }

    @Test fun playerSearchUsesProductUserAgentAndReturnsNetworkArtwork() = runBlocking {
        MockWebServer().use { http ->
            val poster = "https://image.tmdb.org/t/p/w500/xiBYIFWBrLD7Z7jWrt0e7YLLmfC.jpg"
            val fakeKey = "test-key"
            http.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl ?: return MockResponse().setResponseCode(400)
                    if (url.encodedPath != "/api_player.php") return MockResponse().setResponseCode(404)
                    if (request.getHeader("User-Agent") != "WatchmongPlayer/${BuildConfig.VERSION_NAME}") {
                        return MockResponse().setResponseCode(302).setHeader("Location", "http://m.localhost/")
                    }
                    if (request.getHeader("X-API-Key") != fakeKey || url.queryParameter("key") != null) {
                        return MockResponse().setResponseCode(401)
                    }
                    return MockResponse().setHeader("Content-Type", "application/json").setBody("""
                        {"ok":true,"results":[{"id":1244809,"title":"폭설","type":"movie","date":"2026-11-24","poster":"${poster}"}]}
                    """.trimIndent())
                }
            }
            val origin = http.url("/").toString().trimEnd('/')
            val cards = WatchmongFeedRepository.searchWorks("폭설", origin, fakeKey).getOrThrow()
            val query = WatchmongTitleQuery.fromFilename("폭설.2026.1080p.mkv")
            val match = WatchmongMetadataScraper().bestMatch(query, cards, origin)
            assertEquals(poster, match?.posterUrl)
            assertEquals("$origin/movie.php?id=1244809&media=movie", match?.watchmongUrl)
            val request = http.takeRequest()
            assertEquals("search", request.requestUrl?.queryParameter("action"))
            assertEquals("폭설", request.requestUrl?.queryParameter("q"))
            assertEquals("movie", request.requestUrl?.queryParameter("type"))
            assertEquals(1, http.requestCount)
        }
    }

    @Test fun mobileRedirectIsReportedWithoutFollowingIt() {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            val host = http.url("/").host
            http.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://m.$host/"))
            val error = runCatching {
                WatchmongFeedRepository.callPlayerApi(origin, "test-key", "boxoffice")
            }.exceptionOrNull() as? WatchmongConnectionException
            assertEquals(WatchmongConnectionProblem.MOBILE_PAGE_REDIRECT, error?.problem)
            assertEquals(1, http.requestCount)
        }
    }

    @Test fun playerLoadsExactWorkWithDocumentedDetailAction() = runBlocking {
        MockWebServer().use { http ->
            http.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""
                {"ok":true,"id":1244809,"type":"movie","title":"폭설","overview":"작품 줄거리",
                 "poster":"https://image.tmdb.org/t/p/w500/xiBYIFWBrLD7Z7jWrt0e7YLLmfC.jpg",
                 "date":"2026-11-24","vote_average":7.2,"providers":[{"name":"왓챠"}]}
            """.trimIndent()))
            val origin = http.url("/").toString().trimEnd('/')
            val card = film.copy(title = "폭설", workId = "1244809", url = origin)
            val detail = WatchmongFeedRepository.fetchWorkDetail(card, origin, "test-key", includeCredits = false).getOrThrow()
            assertEquals("작품 줄거리", detail.overview)
            assertEquals("7.2", detail.rating)
            assertEquals("2026-11-24", detail.releaseDate)
            assertEquals(listOf("왓챠"), detail.ottProviders)
            assertEquals("$origin/movie.php?id=1244809&media=movie", detail.detailUrl)
            val request = http.takeRequest()
            assertEquals("movie_detail", request.requestUrl?.queryParameter("action"))
            assertEquals("1244809", request.requestUrl?.queryParameter("id"))
            assertEquals("movie", request.requestUrl?.queryParameter("type"))
            assertEquals(1, http.requestCount)
        }
    }

    @Test fun workPageKeepsTheRequestedMediaTypeAndSeason() {
        val link = "$base/movie.php?id=123&media=tv&season=2"
        val show = film.copy(mediaType = "tv", url = link)
        assertEquals(link, WatchmongPages.workUrl(base, show))
        val requested = WatchmongPages.requestedPage(base, link)!!
        assertTrue(WatchmongPages.matchesRequestedPage(base, requested, "$link#overview"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, requested, "$base/movie.php?id=123&media=movie"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, requested, "$base/movie.php?id=123&media=tv&season=3"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, requested, "http://m.watchmong.com/?id=123&media=tv"))
    }

    @Test fun dailyWatchmongRefreshUsesTheDevicesCalendarDay() {
        val zone = ZoneId.of("Asia/Seoul")
        val updated = Instant.parse("2026-11-26T01:00:00Z").toEpochMilli()
        val justBeforeMidnight = Instant.parse("2026-11-26T14:59:59Z").toEpochMilli()
        val nextLocalDay = Instant.parse("2026-11-26T15:00:00Z").toEpochMilli()
        assertTrue(watchmongFeedIsDue(0, updated, zone))
        assertFalse(watchmongFeedIsDue(updated, justBeforeMidnight, zone))
        assertTrue(watchmongFeedIsDue(updated, nextLocalDay, zone))
        assertFalse(watchmongFeedIsDue(nextLocalDay, nextLocalDay + 60_000L, zone))
    }

    @Test fun dailyCachePersistsTheWorkLinkAndRefreshTime() {
        val bundle = WatchmongFeedBundle(trendingMovies = listOf(film), loadedAtMs = 8_000L)
        val serialized = Json.encodeToString(WatchmongFeedBundle.serializer(), bundle)
        assertEquals(bundle, Json.decodeFromString(WatchmongFeedBundle.serializer(), serialized))
    }

    @Test fun workLinkAndCreditsStayOnTheSelectedWork() {
        val url = "$base/movie.php?id=123&media=movie"
        val page = WatchmongPages.requestedPage(base, url)!!
        assertTrue(WatchmongPages.matchesRequestedPage(base, page, "$base/movie.php?media=movie&id=123#detail"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, page, "$base/"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, page, "$base/movie.php?id=456&media=movie"))
        assertFalse(WatchmongPages.matchesRequestedPage(base, page, "http://m.watchmong.com/?id=123&media=movie"))
        val doc = WatchmongPages.readPage("""
            <h1>테스트 영화</h1>
            <div><div>🎬 감독</div><div><a href="person.php?id=1"><span>이 감독</span></a></div></div>
            <div id="wmCastRow">
                <a href="person.php?id=2"><div>🎭</div><div>김 배우</div><div>주인공</div></a>
                <a href="person.php?id=3"><img src="face.jpg"><div>장 배우</div></a>
            </div>
            <script type="application/ld+json">{"@type":"Movie","name":"테스트 영화","genre":["드라마","스릴러"]}</script>
        """.trimIndent(), url)
        val detail = WatchmongPages.parseDetail(doc, base, film)!!
        assertEquals(listOf("이 감독"), detail.directors)
        assertEquals(listOf("김 배우", "장 배우"), detail.cast)
        assertEquals(listOf("드라마", "스릴러"), detail.genres)
        assertTrue(detail.creditsLoaded)
    }

    @Test fun moviePaginationAddsNewWorksPastTwentyAndStopsAtServerLimit() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            http.enqueue(MockResponse().setBody("""
                {"ok":true,"page":2,"total_pages":2,"results":[{"id":20,"title":"Duplicated"},{"id":21,"title":"New"}]}
            """.trimIndent()))
            val menu = WatchmongMenuType.TRENDING_MOVIES
            val first = WatchmongFeedBundle(trendingMovies = (1..20).map {
                film.copy(id = "film$it", url = "$origin/movie.php?id=$it&media=movie", workId = it.toString())
            })
            val page = WatchmongFeedRepository.fetchCatalogPage(menu, 2, origin, "test-key").getOrThrow()
            assertNull(page.nextPage)
            assertEquals(21, first.append(menu, page.cards).trendingMovies.size)
            val request = http.takeRequest().requestUrl!!
            assertEquals("trending_movie", request.queryParameter("action"))
            assertEquals("2", request.queryParameter("page"))
        }
    }

    @Test fun watchmongSearchLoadsEveryPageAndPreservesExactWorkLinks() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            fun enqueuePage(page: Int, ids: IntRange) {
                val works = ids.joinToString(",") { """{"id":${it},"title":"Film ${it}"}""" }
                http.enqueue(MockResponse().setBody("""{"ok":true,"page":${page},"total_pages":3,"results":[${works}]}"""))
            }
            enqueuePage(1, 1..20)
            enqueuePage(2, 20..39)
            enqueuePage(3, 40..46)
            val first = WatchmongFeedRepository.searchWorksPage("Film", 1, origin, "test-key").getOrThrow()
            val second = WatchmongFeedRepository.searchWorksPage("Film", first.nextPage!!, origin, "test-key").getOrThrow()
            val last = WatchmongFeedRepository.searchWorksPage("Film", second.nextPage!!, origin, "test-key").getOrThrow()

            assertEquals(20, first.cards.size)
            assertEquals(46, (first.cards + second.cards + last.cards).distinctBy { it.url }.size)
            assertEquals("$origin/movie.php?id=46&media=movie", last.cards.last().url)
            assertNull(last.nextPage)
            for (page in 1..3) {
                val request = http.takeRequest().requestUrl!!
                assertEquals("search", request.queryParameter("action"))
                assertEquals("Film", request.queryParameter("q"))
                assertEquals(page.toString(), request.queryParameter("page"))
            }
        }
    }

    @Test fun watchmongSearchReportsLaterPageFailureForRetry() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            http.enqueue(MockResponse().setResponseCode(500))
            val failure = WatchmongFeedRepository.searchWorksPage("Film", 2, origin, "test-key")
            assertTrue(failure.isFailure)
            assertEquals(1, http.requestCount)
            assertEquals("2", http.takeRequest().requestUrl!!.queryParameter("page"))
        }
    }

    @Test fun ottReleaseBatchesLoadMoreMoviesWithoutDuplicatingFirstBatch() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            fun releases(count: Int): MockResponse {
                val works = (1..count).joinToString(",") { id ->
                    val type = if (id % 5 == 0) "tv" else "movie"
                    """{"id":$id,"title":"Release $id","type":"$type"}"""
                }
                return MockResponse().setBody("""{"ok":true,"total":84,"results":[$works]}""")
            }
            val menu = WatchmongMenuType.MOVIE_OTT
            val first = WatchmongFeedBundle(movieOttPosts = (1..20).filter { it % 5 != 0 }.map {
                film.copy(id = "film$it", url = "$origin/movie.php?id=$it&media=movie", workId = it.toString())
            })
            http.enqueue(releases(40))
            http.enqueue(releases(50))
            val second = WatchmongFeedRepository.fetchCatalogPage(menu, 2, origin, "test-key").getOrThrow()
            val last = WatchmongFeedRepository.fetchCatalogPage(menu, second.nextPage!!, origin, "test-key").getOrThrow()
            assertEquals(40, first.append(menu, second.cards).append(menu, last.cards).movieOttPosts.size)
            assertTrue(last.cards.all { it.mediaType == "movie" })
            assertNull(last.nextPage)
            assertEquals("40", http.takeRequest().requestUrl!!.queryParameter("limit"))
            assertEquals("50", http.takeRequest().requestUrl!!.queryParameter("limit"))
        }
    }

    @Test fun youtubeLinksUseOfficialPlaybackAndDirectMediaCanBeDownloaded() {
        val youtube = parseVideoUrl("https://youtu.be/M7lc1UVf-VE?t=8")
        assertEquals("https://www.youtube.com/watch?v=M7lc1UVf-VE&t=8", youtube?.address.toString())
        assertTrue(youtube?.isYouTube == true)
        assertNull(youtube?.fileName)
        assertEquals("https://studio.youtube.com/video/M7lc1UVf-VE/edit", youtube?.let(::youtubeStudioUrl).toString())
        assertNull(parseVideoUrl("https://example.com/film.mp4")?.let(::youtubeStudioUrl))
        assertEquals("film.mp4", parseVideoUrl("https://example.com/film.mp4?token=test")?.fileName)
        assertNull(parseVideoUrl("https://example.com/live.m3u8")?.fileName)
        assertNull(parseVideoUrl("file:///movie.mp4"))
    }

    @Test fun upscalingAccepts1080pAndPreservesOriginal4k() {
        fun format(width: Int, height: Int) = androidx.media3.common.Format.Builder().setWidth(width).setHeight(height).build()
        assertTrue(canUpscale(format(1920, 1080)))
        assertTrue(canUpscale(format(1440, 2560)))
        assertFalse(canUpscale(format(3840, 2160)))
        assertFalse(canUpscale(format(2160, 3840)))
        assertFalse(canUpscale(format(0, 0)))
    }

    @Test fun sdrDetailFilterAlsoAcceptsNative4kButSkipsHdr() {
        val sdr = androidx.media3.common.Format.Builder().setWidth(3840).setHeight(2160).build()
        val hdr = sdr.buildUpon().setColorInfo(
            androidx.media3.common.ColorInfo.Builder()
                .setColorTransfer(androidx.media3.common.C.COLOR_TRANSFER_ST2084).build()
        ).build()
        assertTrue(canEnhanceQuality(sdr))
        assertFalse(canEnhanceQuality(hdr))
        assertFalse(canEnhanceQuality(sdr.buildUpon().setWidth(7680).setHeight(4320).build()))
    }

    @Test fun restoredNetworkLibraryKeepsSameNamedVideosFromDistinctFolders() {
        val first = MediaItem(
            id = "net_home_1", title = "작품", originalFilename = "작품.mp4",
            uri = "ftp://test/one/film.mp4", networkSourceId = "home",
            networkRemotePath = "/one/film.mp4", sourceType = MediaSourceType.NETWORK,
            sourceLabel = "내 NAS", sizeBytes = 25000L
        )
        val second = first.copy(id = "net_home_2", uri = "ftp://test/two/film.mp4", networkRemotePath = "/two/film.mp4")
        val serializer = kotlinx.serialization.builtins.ListSerializer(MediaItem.serializer())
        val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, listOf(first, second)))
        assertEquals(listOf(first.id, second.id), WatchmongUiState(networkVideos = restored).allLibrary.map { it.id })
    }

    @Test fun remembersNormalizedSubtitleAndOriginalTrackAfterSerialization() {
        val subtitle = StoredSubtitle(
            SubtitleTrack("open_173", "한국어.srt", "ko", "OpenSubtitles", openSubtitlesFileId = 173),
            "subtitle_341.srt", "CP949 → UTF-8"
        )
        val restored = Json.decodeFromString(StoredSubtitle.serializer(), Json.encodeToString(StoredSubtitle.serializer(), subtitle))
        assertEquals(subtitle, restored)
    }

    @Test fun playCatalogFiltersCommunityEvenWithRestoredMenuPreferences() {
        val saved = WatchmongMenuType.entries.filter { it.isBoard }.mapTo(mutableSetOf()) { it.key }
        val playMenus = WatchmongMenuType.resolveVisibleMenus(saved, playRelease = true)
        assertEquals(WatchmongMenuType.MIN_VISIBLE_MENUS, playMenus.size)
        assertTrue(playMenus.none { it.isBoard })
        assertTrue(WatchmongMenuType.resolveVisibleMenus(saved).any { it.isBoard })
    }

    @Test fun airyHomeShowsEveryWorkOnceAcrossItsCardsAndRecentList() {
        val works = (1..9).map { index ->
            MediaItem("net$index", "Movie $index", "Movie$index.mkv",
                uri = "smb://library/Movie$index.mkv", sourceType = MediaSourceType.NETWORK,
                sourceLabel = "서버", durationMs = 200_000L)
        }
        val active = works[3].copy(positionMs = 35_000L, lastWatchedAtMs = 100L)
        val older = works[4].copy(positionMs = 50_000L, lastWatchedAtMs = 10L)
        val completed = works[0].copy(positionMs = 198_000L)
        val items = works.map { item -> listOf(active, older, completed).firstOrNull { it.id == item.id } ?: item }
        val home = homeScreenSections(items)
        assertEquals(listOf(active, older), home.continuing)
        assertEquals(listOf(active, older), home.airyCards)
        assertEquals(items.map { it.id }.toSet(), (home.airyCards + home.airyRecent).map { it.id }.toSet())
        assertEquals(9, (home.airyCards + home.airyRecent).size)
        assertTrue(home.airyRecent.contains(completed))
        val untouched = homeScreenSections(listOf(completed) + works.drop(1))
        assertTrue(untouched.continuing.isEmpty())
        assertEquals(works.slice(1..2), untouched.airyCards)
        assertEquals(7, untouched.airyRecent.size)
    }

    @Test fun indexedPosterQueueCoversEveryEnabledSourceAcrossThemesAndGlassModes() {
        val media = MediaItem("local", "Local", "Local.mkv", uri = "content://test/local",
            folderBucketId = "enabled", sourceType = MediaSourceType.LOCAL, sourceLabel = "로컬")
        val local = (1..23).map { media.copy(id = "local_$it", originalFilename = "Local_$it.mkv") }
        val network = (1..9).map { media.copy(id = "net_$it", originalFilename = "Movie_$it.mkv",
            uri = "smb://nas/Movies/$it", networkSourceId = "nas", sourceType = MediaSourceType.NETWORK) }
        val hidden = media.copy(id = "hidden", folderBucketId = "off")
        val direct = media.copy(id = "direct_1", uri = "https://example.org/movie.mp4")
        val expected = (local + network + direct).map { it.id }.toSet()
        for (theme in AppThemeMode.entries) {
            for (glass in listOf(false, true)) {
                val state = WatchmongUiState(themeMode = theme, rawLocalVideos = local + hidden,
                    networkVideos = network, directVideos = listOf(direct), disabledLocalFolders = setOf("off"),
                    themeSourceFilter = ThemeSourceFilter.FAVORITES, searchQuery = "unrelated",
                    playbackLabs = com.appsonlab.watchmongplayer.domain.model.PlaybackLabSettings(liquidGlass = glass))
                assertEquals(expected, state.missingIndexedArtwork().map { it.id }.toSet())
            }
        }
    }

    @Test fun galleryUsesTwoPosterColumnsOnPhonesAndUnfoldedScreens() {
        assertEquals(2, homeGalleryColumns(280.dp, 560.dp))
        assertEquals(2, homeGalleryColumns(414.dp, 760.dp))
        assertEquals(2, homeGalleryColumns(690.dp, 595.dp))
        assertEquals(3, homeGalleryColumns(980.dp, 440.dp))
    }

    @Test fun dashboardTileHeightIsBoundedOnTallAndShortFoldScreens() {
        val cover = homeTileLayout(320.dp, 620.dp)
        assertEquals(2, cover.columns)
        assertEquals(136.dp, cover.minHeight)

        val unfolded = homeTileLayout(690.dp, 660.dp)
        assertEquals(2, unfolded.columns)
        assertEquals(166.dp, unfolded.minHeight)

        val shortLandscape = homeTileLayout(720.dp, 455.dp)
        assertEquals(4, shortLandscape.columns)
        assertTrue(shortLandscape.minHeight in 136.dp..166.dp)
    }

    @Test fun themeFoldersStayIndependentAndKeepSameNamedLocalFilesPlayable() {
        val camera = MediaItem(
            "local_1", "clip", "clip.mp4", uri = "content://media/1",
            folderBucketId = "camera", folderLabel = "Camera", localFilePath = "/storage/DCIM/Camera/clip.mp4",
            sourceType = MediaSourceType.LOCAL, sourceLabel = "이 기기", sizeBytes = 42
        )
        val movies = camera.copy(id = "local_2", uri = "content://media/2", folderBucketId = "movies",
            folderLabel = "Movies", localFilePath = "/storage/Movies/clip.mp4")
        val original = WatchmongUiState(rawLocalVideos = listOf(camera, movies))
        val choices = original.themeFolderChoices.associateBy { it.selection.name }
        assertEquals("/storage/Movies", choices.getValue("Movies").location)
        val selections = mapOf(
            AppThemeMode.GALLERY to choices.getValue("Movies").selection,
            AppThemeMode.MINIMAL to choices.getValue("Camera").selection
        )
        val serializer = MapSerializer(AppThemeMode.serializer(), ThemeFolderSelection.serializer())
        val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, selections))
        val gallery = original.copy(themeMode = AppThemeMode.GALLERY, themeFolders = restored)
        assertEquals(listOf("local_2"), gallery.themeLibrary.map { it.id })
        assertEquals("content://media/2", gallery.findMedia("local_2")?.uri)
        assertEquals(listOf("local_1"), gallery.copy(themeMode = AppThemeMode.MINIMAL).themeLibrary.map { it.id })
        assertEquals(gallery.allLibrary, gallery.copy(themeMode = AppThemeMode.AIRY).themeLibrary)
        assertTrue(gallery.copy(rawLocalVideos = listOf(camera)).themeLibrary.isEmpty())
    }

    @Test fun networkThemeFoldersUseServerAndFullParentDirectory() {
        val movie = MediaItem(
            "net_1", "Film", "Film.mkv", uri = "smb://1", sourceType = MediaSourceType.NETWORK,
            sourceLabel = "NAS 1", networkSourceId = "one", folderLabel = "Videos",
            networkRemotePath = "Share/Movies/Videos/Film.mkv"
        )
        val sameFolder = movie.copy(id = "net_2", networkRemotePath = "Share\\Movies\\Videos\\Other.mkv")
        val separateFolder = movie.copy(id = "net_3", networkRemotePath = "Share/Archive/Videos/Film.mkv")
        val separateServer = movie.copy(id = "net_4", sourceLabel = "NAS 2", networkSourceId = "two")
        val rows = listOf(movie, sameFolder, separateFolder, separateServer)
        val folders = rows.themeFolderOptions()
        assertEquals(3, folders.size)
        val selected = folders.single { it.videoCount == 2 }
        assertEquals("NAS 1 · Share/Movies/Videos", selected.location)
        assertEquals(listOf("net_1", "net_2"), rows.inThemeFolder(selected.selection).map { it.id })
    }

    @Test fun themeSourceTabsReturnRealFavoritesAndDistinguishTheTwoSources() {
        val local = MediaItem(
            "local1", "Local", "Local.mp4", uri = "content://test/1",
            folderBucketId = "1", sourceType = MediaSourceType.LOCAL, sourceLabel = "이 기기"
        )
        val network = MediaItem(
            "net1", "Movie", "Movie.mkv", uri = "smb://test/movie", networkSourceId = "nas",
            networkRemotePath = "/movie.mkv", sourceType = MediaSourceType.NETWORK, sourceLabel = "NAS"
        )
        for (theme in AppThemeMode.entries.filter { it.template != null }) {
            val state = WatchmongUiState(themeMode = theme, rawLocalVideos = listOf(local), networkVideos = listOf(network),
                favoriteItems = listOf(network), watchLaterIds = setOf(local.id))
            assertEquals(listOf(local.id), state.copy(themeSourceFilter = ThemeSourceFilter.LOCAL).themeLibrary.map { it.id })
            assertEquals(listOf(network.id), state.copy(themeSourceFilter = ThemeSourceFilter.NETWORK).themeLibrary.map { it.id })
            assertEquals(listOf(network.id), state.copy(themeSourceFilter = ThemeSourceFilter.FAVORITES).themeLibrary.map { it.id })
        }
    }

    @Test fun networkIndexWalksDeepFoldersAndVisitsRepeatedFoldersOnce() = runBlocking {
        val folders = listOf("/", "/movies", "/movies/new", "/movies/new/2026", "/movies/new/2026/korean")
        val reads = mutableListOf<String>()
        val videos = mutableListOf<String>()
        walkNetworkFolders("/", { path ->
            reads += path
            val child = folders.getOrNull(folders.indexOf(path) + 1)
            if (child != null) listOf(child, child) else listOf("${path}/Killing.Time.2026.mp4", "/movies")
        }) { _, entry ->
            if (entry.endsWith(".mp4")) { videos += entry; null } else entry
        }
        assertEquals(folders, reads)
        assertEquals(listOf("/movies/new/2026/korean/Killing.Time.2026.mp4"), videos)
    }

    @Test fun networkFolderSelectionIncludesItsDescendantsButNotSimilarPrefixes() {
        val parent = MediaItem(
            "net_a", "A", "A.mp4", uri = "smb://source/a", sourceType = MediaSourceType.NETWORK,
            sourceLabel = "NAS", networkSourceId = "source", networkRemotePath = "/Movies/A.mp4"
        )
        val child = parent.copy(id = "net_b", networkRemotePath = "/Movies/2026/Killing.Time.mp4")
        val other = parent.copy(id = "net_c", networkRemotePath = "/Movies2/C.mp4")
        val rows = listOf(parent, child, other)
        val selected = rows.themeFolderOptions().first { it.selection.name == "Movies" }.selection
        assertEquals(listOf("net_a", "net_b"), rows.inThemeFolder(selected).map { it.id })
    }

    @Test fun metadataMatchesOdysseyAliasAndKillingTimeProductionYear() {
        val scraper = WatchmongMetadataScraper()
        val odyssey = film.copy(title = "오디세이", originalTitle = "The Odyssey", workId = "100", releaseYear = 2026)
        val oldOdyssey = odyssey.copy(workId = "101", mediaType = "tv", releaseYear = 1997)
        val title = WatchmongTitleQuery.fromFilename("Odyssey.2026.2160p.mkv")
        assertEquals("$base/movie.php?id=100&media=movie", scraper.bestMatch(title, listOf(oldOdyssey, odyssey))?.watchmongUrl)
        val killingTime = film.copy(title = "킬링 타임", originalTitle = "", workId = "200", releaseYear = 2026)
        val other = killingTime.copy(title = "Killing Time", workId = "201", releaseYear = 1997)
        val killingQuery = WatchmongTitleQuery.fromFilename("Killing.Time.2024.1080p.mkv")
        assertEquals("$base/movie.php?id=200&media=movie", scraper.bestMatch(killingQuery, listOf(other, killingTime))?.watchmongUrl)
        assertNull(scraper.bestMatch(killingQuery, listOf(other)))
    }

    @Test fun networkMetadataRetriesLocalizedTitleAfterUnrelatedSearchResults() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            http.enqueue(MockResponse().setBody("<a href='/movie.php?id=1'>Other title</a>"))
            http.enqueue(MockResponse().setBody("""
                <a href='/movie.php?id=2' data-original-title='Killing Time'><strong>킬링타임</strong><span>2026</span></a>
            """.trimIndent()))
            val query = WatchmongTitleQuery.fromFilename("Killing.Time.2024.1080p.mp4")
            val match = WatchmongMetadataScraper().find(query, emptyList(), origin).getOrThrow()
            assertEquals("$origin/movie.php?id=2&media=movie", match?.watchmongUrl)
            assertEquals("Killing Time", http.takeRequest().requestUrl?.queryParameter("q"))
            assertEquals("킬링타임", http.takeRequest().requestUrl?.queryParameter("q"))
        }
    }

    @Test fun switchingThemeKeepsAllNineNetworkMoviesEvenWithSavedFolders() {
        val network = (1..9).map { n ->
            MediaItem(
                "net_${n}", "Movie ${n}", "m${n}.mp4", uri = "smb://source/m${n}",
                networkSourceId = "nas", networkRemotePath = "/Movies/2026/Folder${n % 3}/m${n}.mp4",
                sourceType = MediaSourceType.NETWORK, sourceLabel = "NAS"
            )
        }
        val folder = network.themeFolderOptions().first().selection
        val state = WatchmongUiState(
            networkVideos = network,
            themeSourceFilter = ThemeSourceFilter.NETWORK,
            themeFolders = mapOf(AppThemeMode.AIRY to folder, AppThemeMode.CINEMA to ThemeFolderSelection("local:camera", "Camera"))
        )
        for (theme in AppThemeMode.entries) {
            val themed = state.copy(themeMode = theme)
            assertEquals(network.map { it.id }, themed.themeLibrary.map { it.id })
            assertNull(themed.activeThemeFolder)
        }
        val backToFolder = state.copy(themeMode = AppThemeMode.AIRY, themeSourceFilter = ThemeSourceFilter.ALL)
        assertEquals(folder, backToFolder.activeThemeFolder)
        assertEquals(3, backToFolder.themeLibrary.size)
    }

    @Test fun defaultThemesIgnoreHiddenSourceFilters() {
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            for (filter in ThemeSourceFilter.entries) {
                val state = WatchmongUiState(themeMode = theme, themeSourceFilter = filter)
                assertEquals(ThemeSourceFilter.ALL, state.effectiveThemeSourceFilter)
            }
        }
    }

    @Test fun manualWorkLinkAppliesToTheSelectedVideoOnly() {
        val first = MediaItem("one", "Old", "Old.mp4", uri = "content://test/1",
            sourceType = MediaSourceType.LOCAL, sourceLabel = "Device")
        val second = first.copy(id = "two", uri = "content://test/2", sizeBytes = 1)
        val work = WatchmongMetadata("manual-work:one", "Chosen", watchmongUrl = "$base/movie.php?id=4242&media=movie")
        val state = WatchmongUiState(rawLocalVideos = listOf(first, second), metadataCache = mapOf(work.queryKey to work))
        assertEquals(work, state.findMedia(first.id)?.metadata)
        assertNull(state.findMedia(second.id)?.metadata)
    }

    @Test fun libraryNetworkFilterWorksInAllThemesWithoutChangingHomeSource() {
        val local = MediaItem("local", "Local", "Local.mp4", uri = "content://test/local", folderBucketId = "camera",
            sourceType = MediaSourceType.LOCAL, sourceLabel = "Device")
        val network = (1..9).map { index ->
            MediaItem("net$index", "Network $index", "n$index.mp4", uri = "smb://server/n$index",
                networkSourceId = "server", networkRemotePath = "/Movies/$index/n$index.mp4",
                sourceType = MediaSourceType.NETWORK, sourceLabel = "Server")
        }
        for (theme in AppThemeMode.entries) {
            val folder = listOf(local).themeFolderOptions().single().selection
            val base = WatchmongUiState(themeMode = theme, rawLocalVideos = listOf(local), networkVideos = network,
                themeSourceFilter = ThemeSourceFilter.ALL, themeFolders = mapOf(theme to folder))
            val filtered = base.copy(librarySourceFilter = ThemeSourceFilter.NETWORK)
            assertEquals(ThemeSourceFilter.NETWORK, filtered.effectiveLibrarySourceFilter)
            assertEquals(network.map { it.id }, filtered.browsableLibrary.map { it.id })
            assertEquals(listOf(local.id), filtered.themeLibrary.map { it.id })
            assertNull(filtered.activeLibraryFolder)
            assertEquals(folder, filtered.activeThemeFolder)
            val homeChanged = base.copy(themeSourceFilter = ThemeSourceFilter.NETWORK)
            assertEquals(listOf(local.id), homeChanged.browsableLibrary.map { it.id })
        }
    }

    @Test fun verifiedOdysseyLinkDoesNotDependOnSearchOrOldCachedWork() = runBlocking {
        val filenames = listOf("The.Odyssey.mkv", "The Odyssey (2026).mp4", "Odyssey.2026.UHD.mkv",
            "[Group] The.Odyssey.2026.2160p.mkv", "[The Odyssey] (2026).mkv", "오디세이.2026.mp4")
        val work = "$base/movie.php?id=1368337&media=movie"
        for (filename in filenames) {
            val query = WatchmongTitleQuery.fromFilename(filename)
            val verified = WatchmongMetadataScraper().find(query, emptyList()).getOrThrow()
            assertEquals(filename, work, verified?.watchmongUrl)
            assertTrue(verified?.posterUrl.orEmpty().isNotBlank())
            val wrong = checkNotNull(verified).copy(watchmongUrl = "$base/movie.php?id=123&media=tv")
            assertEquals(work, query.cached(mapOf(query.key to wrong), filename)?.watchmongUrl)
            val correct = verified.copy(synopsis = "할당된 작품 상세")
            assertEquals(correct, query.cached(mapOf(query.key to correct), filename))
        }
        assertNull(WatchmongTitleQuery.fromFilename("The.Odyssey.1997.S01E01.mkv").verifiedWork())
        assertNull(WatchmongTitleQuery.fromFilename("Odyssey.2025.mp4").verifiedWork())
        assertNull(WatchmongTitleQuery.fromFilename("Odyssey.mp4").verifiedWork())
    }

    @Test fun oldLocalFallbackTokensDoNotCountAsServerAuthentication() {
        assertFalse(WatchmongAccountRepository.isServerToken("wm_local_123"))
        assertFalse(WatchmongAccountRepository.isServerToken("wm_session_456"))
        assertFalse(WatchmongAccountRepository.isServerToken(null))
        assertTrue(WatchmongAccountRepository.isServerToken("server-issued-test-token"))
    }

    @Test fun networkMatchingUsesReleaseYearAndKeepsSeriesEpisodesOnOneWork() {
        val scraper = WatchmongMetadataScraper()
        val old = film.copy(title = "동명 작품", workId = "12", releaseYear = 2005)
        val recent = old.copy(workId = "21", releaseYear = 2024, originalTitle = "Same Title")
        val tv = recent.copy(workId = "22", mediaType = "tv")
        val release = WatchmongTitleQuery.fromFilename("동명.작품.2024.mkv")
        val episode1 = WatchmongTitleQuery.fromFilename("동명.작품.2024.S01E01.1080p.mkv")
        val episode2 = WatchmongTitleQuery.fromFilename("동명 작품 (2024) 2화.mp4")
        assertEquals(episode1.key, episode2.key)
        assertEquals("1917", WatchmongTitleQuery.fromFilename("1917.2019.1080p.mkv").title)
        assertEquals("$base/movie.php?id=21&media=movie", scraper.bestMatch(release, listOf(old, recent), base)?.watchmongUrl)
        assertEquals("$base/movie.php?id=22&media=tv", scraper.bestMatch(episode1, listOf(recent, tv), base)?.watchmongUrl)
        assertNotNull(scraper.bestMatch(WatchmongTitleQuery.fromFilename("Same.Title.2024.mkv"), listOf(recent), base))
        assertNull(scraper.bestMatch(WatchmongTitleQuery.fromFilename("동명 작품.mkv"), listOf(old, recent), base))
        assertNull(scraper.bestMatch(release, listOf(old), base))
    }

    @Test fun catalogPosterIsAvailableWhenWatchmongWebSearchReturnsBrowserCheck() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            val query = WatchmongTitleQuery.fromFilename("테스트.영화.2024.mp4")
            val catalog = listOf(film.copy(url = "$origin/movie.php?id=123&media=movie",
                imageUrl = "https://image.tmdb.org/t/p/w500/catalog.jpg", releaseYear = 2024))
            repeat(2) { http.enqueue(MockResponse().setBody("<script src='/cupid.js'></script>")) }
            val scraper = WatchmongMetadataScraper()
            assertEquals(catalog.single().imageUrl, scraper.find(query, catalog, origin).getOrThrow()?.posterUrl)
            val error = scraper.find(query, emptyList(), origin).exceptionOrNull() as? WatchmongConnectionException
            assertEquals(WatchmongConnectionProblem.BROWSER_CHECK, error?.problem)
        }
    }

    @Test fun playerApiIdentifiesBrowserCheckAndResumesWithJsonOnRetry() {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            val fakeKey = "test-key"
            http.enqueue(MockResponse().setHeader("Content-Type", "text/html")
                .setBody("<script src='/cupid.js'></script>"))
            http.enqueue(MockResponse().setHeader("Content-Type", "application/json")
                .setBody("""{"results":[{"title":"테스트 영화","id":123}]}"""))
            val first = runCatching {
                WatchmongFeedRepository.callPlayerApi(origin, fakeKey, "search", mapOf("q" to "테스트 영화"))
            }.exceptionOrNull() as? WatchmongConnectionException
            assertEquals(WatchmongConnectionProblem.BROWSER_CHECK, first?.problem)
            val paused = runCatching {
                WatchmongFeedRepository.callPlayerApi(origin, fakeKey, "search")
            }.exceptionOrNull() as? WatchmongConnectionException
            assertEquals(WatchmongConnectionProblem.BROWSER_CHECK, paused?.problem)
            assertEquals(1, http.requestCount)
            assertEquals(fakeKey, http.takeRequest().getHeader("X-API-Key"))
            val result = WatchmongFeedRepository.callPlayerApi(origin, fakeKey, "search", force = true)
            assertEquals(1, WatchmongFeedRepository.extractArray(result).size)
        }
    }

    @Test fun privacyPolicyLoadsTheOfficialBodyAndRejectsRedirects() = runBlocking {
        MockWebServer().use { http ->
            val origin = http.url("/").toString().trimEnd('/')
            http.enqueue(MockResponse().setResponseCode(302).addHeader("Location", http.url("/")))
            assertTrue(WatchmongFeedRepository.fetchPrivacyPolicy(origin).isFailure)
            assertEquals(1, http.requestCount)
            assertEquals("/privacy.php", http.takeRequest().path)

            http.enqueue(MockResponse().setBody("<main><h1>왓치몽</h1><p>메인 내용</p></main>"))
            assertTrue(WatchmongFeedRepository.fetchPrivacyPolicy(origin).isFailure)
            http.takeRequest()

            http.enqueue(MockResponse().setBody("""
                <nav>메인 메뉴</nav><div class="privacy-wrap"><h1>🔒 개인정보 처리방침</h1>
                <p>시행일</p><div class="privacy-sec"><h2>정보 보호</h2>
                <ul><li><p>정책 본문</p></li></ul><table><tr><th>항목</th><td>기간</td></tr></table></div></div>
            """.trimIndent()))
            val policy = WatchmongFeedRepository.fetchPrivacyPolicy(origin).getOrThrow()
            assertEquals(listOf("시행일", "정보 보호", "• 정책 본문", "항목 · 기간"), policy.map { it.text })
            assertTrue(policy[1].isHeading)
            val request = http.takeRequest()
            assertNull(request.getHeader("X-API-Key"))
            assertEquals(WatchmongFeedRepository.userAgent, request.getHeader("User-Agent"))
        }
    }

    @Test fun catalogReceivesSuccessfulResponsesSlowerThanThePreviousDeadline() {
        MockWebServer().use { http ->
            http.enqueue(MockResponse().setBodyDelay(8, TimeUnit.SECONDS)
                .setBody("""{"ok":true,"results":[{"title":"The Odyssey","id":1368337}]}"""))
            val base = http.url("/").toString().trimEnd('/')
            val result = WatchmongFeedRepository.callPlayerApi(base, "test-key", "boxoffice")
            assertEquals(1, WatchmongFeedRepository.extractArray(result).size)
        }
    }

    @Test fun boxOfficePublishesAllNineResultsWhileTrendingIsBlocked() = runBlocking {
        MockWebServer().use { http ->
            val published = CountDownLatch(1)
            val fakeKey = "test-key"
            val rows = (1..9).joinToString(",") { rank ->
                val title = if (rank == 1) "폭설" else "작품 ${rank}"
                """{"rank":"${rank}","movieNm":"${title}"}"""
            }
            http.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl ?: return MockResponse().setResponseCode(400)
                    if (url.encodedPath != "/api_player.php") return MockResponse().setResponseCode(404)
                    if (request.getHeader("X-API-Key") != fakeKey || url.queryParameter("key") != null) {
                        return MockResponse().setResponseCode(401)
                    }
                    return when (url.queryParameter("action")) {
                        "boxoffice" -> MockResponse().setHeader("Content-Type", "application/json")
                            .setBody("""{"ok":true,"date":"2026-11-24","results":[${rows}]}""")
                        "trending_movie" -> {
                            if (!published.await(4, TimeUnit.SECONDS)) return MockResponse().setResponseCode(504)
                            MockResponse().setBody("<script src='/cupid.js'></script>")
                        }
                        "community" -> MockResponse().setBody("""
                            {"ok":true,"boards":[{"key":"review","name":"리뷰",
                             "posts":[{"id":123,"title":"실제 후기","date":"2026-11-25 14:40:00"}]}]}
                        """.trimIndent())
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            val origin = http.url("/").toString().trimEnd('/')
            val events = mutableListOf<WatchmongFeedBundle>()
            val result = WatchmongFeedRepository.fetchLiveFeeds(origin, fakeKey) { partial ->
                events.add(partial)
                if (partial.boxOffice.size == 9) published.countDown()
            }.getOrThrow()

            assertEquals(9, events.first().boxOffice.size)
            assertEquals("폭설", events.first().boxOffice.first().title)
            assertEquals("1위", events.first().boxOffice.first().badge)
            assertEquals(events.first().boxOffice, result.boxOffice)
            assertTrue(result.trendingMovies.isEmpty())
            assertEquals("실제 후기", result.communityPosts.single().title)
            assertEquals("$origin/board.php?b=review&view=123", result.communityPosts.single().url)
            val failure = runCatching {
                WatchmongFeedRepository.callPlayerApi(origin, fakeKey, "trending_movie")
            }.exceptionOrNull() as? WatchmongConnectionException
            assertEquals(WatchmongConnectionProblem.BROWSER_CHECK, failure?.problem)
        }
    }

    @Test fun browsesAllPagesAndUsesContentDirectoryVersionAndOpaqueFolderId() = runBlocking {
        MockWebServer().use { http ->
            http.start()
            val dir = "urn:schemas-upnp-org:service:ContentDirectory:3"
            val origin = http.url("/")
            http.enqueue(MockResponse().setBody("""
                <root xmlns="urn:schemas-upnp-org:device-1-0">
                  <URLBase>${origin}device/</URLBase>
                  <device><friendlyName>NAS</friendlyName><serviceList>
                    <service><serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType><controlURL>wrong</controlURL></service>
                    <service><serviceType>$dir</serviceType><controlURL>catalog</controlURL></service>
                  </serviceList></device>
                </root>
            """.trimIndent()))
            fun page(didl: String, count: Int, total: Int) = MockResponse().setBody("""
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
                <s:Body><m:BrowseResponse xmlns:m="$dir"><Result><![CDATA[
                <DIDL-Lite xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
                $didl</DIDL-Lite>]]></Result><NumberReturned>$count</NumberReturned>
                <TotalMatches>$total</TotalMatches></m:BrowseResponse></s:Body></s:Envelope>
            """.trimIndent())
            http.enqueue(page("""
                <container id="1"><dc:title>Recently Added</dc:title>
                  <upnp:class>object.container.album</upnp:class></container>
            """, 1, 2))
            http.enqueue(page("""
                <container id="/disk/Media&amp;Films"><dc:title>동영상</dc:title>
                  <upnp:class>object.container.storageFolder</upnp:class></container>
            """, 1, 2))
            val source = SavedNetworkSource("nas", "NAS", NetworkProtocol.UPNP_DLNA, origin.host,
                origin.port, http.url("/desc").toString())
            val upnp = UpnpDlnaClient()
            val entry = upnp.browseUpnpDirectory(source, "0").getOrThrow().single()
            assertEquals("동영상", entry.name)
            assertEquals("/disk/Media&Films", entry.fullPath)
            assertEquals("/desc", http.takeRequest().path)
            val firstPage = http.takeRequest()
            assertEquals("/device/catalog", firstPage.path)
            assertEquals("\"$dir#Browse\"", firstPage.getHeader("SOAPACTION"))
            assertTrue(http.takeRequest().body.readUtf8().contains("<StartingIndex>1</StartingIndex>"))

            // Enter the exact nonnumeric object ID selected in the network browser.
            http.enqueue(MockResponse().setBody("""
                <root><device><serviceList><service><serviceType>$dir</serviceType>
                <controlURL>/device/catalog</controlURL></service></serviceList></device></root>
            """.trimIndent()))
            http.enqueue(page("""
                <item id="movie"><dc:title>동영상.mp4</dc:title><upnp:class>object.item.videoItem</upnp:class>
                  <res protocolInfo="rtsp-rtp-udp:*:video/mp4:*">rtsp://example.com/video</res>
                  <res protocolInfo="http-get:*:video/mp4:*" size="202">/files/video.mp4</res></item>
            """, 1, 1))
            val video = upnp.browseUpnpDirectory(source, entry.fullPath).getOrThrow().single()
            assertEquals(http.url("/files/video.mp4").toString(), video.streamUri)
            http.takeRequest()
            assertTrue(http.takeRequest().body.readUtf8().contains("<ObjectID>/disk/Media&amp;Films</ObjectID>"))
        }
    }

    @Test fun followsTypedVideoCategoriesToTheirRealFolders() = runBlocking {
        MockWebServer().use { http ->
            http.enqueue(MockResponse().setBody("""
                <root><device><serviceList><service><serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
                <controlURL>/cd</controlURL></service></serviceList></device></root>
            """.trimIndent()))
            fun folder(id: String, name: String) = """
                <container id="$id"><title>$name</title><class>object.container.storageFolder</class></container>
            """.trimIndent()
            fun page(vararg entries: String) = MockResponse().setBody(
                "<Envelope><Result><DIDL-Lite>"+entries.joinToString("")+"</DIDL-Lite></Result></Envelope>"
            )
            http.enqueue(page(folder("1","Music"), folder("2","Video"), folder("3","Pictures")))
            http.enqueue(page(folder("view","Folders"), folder("recent","Recently Added").replace("storageFolder", "album")))
            http.enqueue(page(folder("NAS01","영화 보관함"), folder("NAS02","드라마 보관함")))
            val location = http.url("/desc")
            val source = SavedNetworkSource("nas", "NAS", NetworkProtocol.UPNP_DLNA, location.host,
                location.port, location.toString())
            val entries = UpnpDlnaClient().browseUpnpDirectory(source, "0").getOrThrow()
            assertEquals(setOf("NAS01","NAS02"), entries.map { it.fullPath }.toSet())
            assertEquals(setOf("영화 보관함","드라마 보관함"), entries.map { it.name }.toSet())
        }
    }
}
