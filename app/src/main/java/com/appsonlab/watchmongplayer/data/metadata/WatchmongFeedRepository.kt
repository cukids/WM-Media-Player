package com.appsonlab.watchmongplayer.data.metadata

import com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType
import com.appsonlab.watchmongplayer.domain.model.WatchmongCredit
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import java.util.concurrent.ConcurrentHashMap
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.domain.model.WatchmongFeedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class WatchmongWorkDetail(
    val title: String,
    val overview: String = "",
    val posterUrl: String? = null,
    val rating: String = "",
    val releaseDate: String = "",
    val ottProviders: List<String> = emptyList(),
    val trailerUrl: String? = null,
    val detailUrl: String = "",
    val reviews: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val directors: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val creditsLoaded: Boolean = false,
    val people: List<WatchmongCredit> = emptyList(),
    val originalTitle: String = ""
)

internal enum class WatchmongConnectionProblem(val label: String) {
    BROWSER_CHECK("왓치몽 서버에 브라우저 접속 확인 화면이 표시됩니다. 앱에서 작품 정보를 가져올 수 없습니다."),
    MOBILE_PAGE_REDIRECT("왓치몽 서버가 작품 API 요청을 모바일 웹으로 연결했습니다."),
    UNAUTHORIZED("왓치몽 서버가 앱 인증을 거부했습니다 (HTTP 401)."),
    FORBIDDEN("왓치몽 서버가 앱 접근을 거부했습니다 (HTTP 403)."),
    INVALID_RESPONSE("왓치몽 작품 API가 JSON 응답을 반환하지 않았습니다."),
    RATE_LIMITED("왓치몽 서버의 조회 한도에 도달했습니다. 잠시 후 다시 시도하세요."),
    SERVER_ERROR("왓치몽 서버에서 오류가 발생했습니다."),
    TIMEOUT("왓치몽 서버 응답이 지연됐습니다. 새로고침으로 다시 시도하세요."),
    DNS("왓치몽 서버 주소를 찾지 못했습니다. 인터넷 연결을 확인해 주세요."),
    TLS("왓치몽에 보안 연결을 설정하지 못했습니다. 기기의 날짜와 인터넷 연결을 확인해 주세요."),
    CONNECTION("왓치몽 서버에서 데이터를 가져오지 못했습니다. 새로고침으로 다시 시도하세요.")
}

internal class WatchmongConnectionException(
    val problem: WatchmongConnectionProblem,
    cause: Throwable? = null
) : Exception(problem.label, cause)

internal data class WatchmongFeedPage(val cards: List<WatchmongFeedCard>, val nextPage: Int?)

@Serializable
data class WatchmongFeedBundle(
    val boxOffice: List<WatchmongFeedCard> = emptyList(),
    val weeklyNew: List<WatchmongFeedCard> = emptyList(),
    val communityPosts: List<WatchmongFeedCard> = emptyList(),
    val movieOttPosts: List<WatchmongFeedCard> = emptyList(),
    val trendingMovies: List<WatchmongFeedCard> = emptyList(),
    val trendingTv: List<WatchmongFeedCard> = emptyList(),
    val nowPlaying: List<WatchmongFeedCard> = emptyList(),
    val upcoming: List<WatchmongFeedCard> = emptyList(),
    val topRatedTv: List<WatchmongFeedCard> = emptyList(),
    val koreanDrama: List<WatchmongFeedCard> = emptyList(),
    val ottPlatformPopular: List<WatchmongFeedCard> = emptyList(),
    val memberReviews: List<WatchmongFeedCard> = emptyList(),
    val noticeBoard: List<WatchmongFeedCard> = emptyList(),
    val greetingBoard: List<WatchmongFeedCard> = emptyList(),
    val freeBoard: List<WatchmongFeedCard> = emptyList(),
    val galleryBoard: List<WatchmongFeedCard> = emptyList(),
    val qnaBoard: List<WatchmongFeedCard> = emptyList(),
    val pointRanking: List<WatchmongFeedCard> = emptyList(),
    val pointShop: List<WatchmongFeedCard> = emptyList(),
    val loadedAtMs: Long = 0L,
    val sourceMode: String = "api_player"
) {
    fun itemsForMenu(menu: com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType): List<WatchmongFeedCard> = when (menu) {
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.BOXOFFICE -> boxOffice
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.WEEKLY_NEW -> weeklyNew
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.COMMUNITY_LATEST -> communityPosts
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.MOVIE_OTT -> movieOttPosts
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.TRENDING_MOVIES -> trendingMovies
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.TRENDING_TV -> trendingTv
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.NOW_PLAYING -> nowPlaying
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.UPCOMING -> upcoming
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.TOP_RATED_TV -> topRatedTv
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.KR_DRAMA -> koreanDrama
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.OTT_PLATFORM_POPULAR -> ottPlatformPopular
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.MEMBER_REVIEWS -> memberReviews
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.NOTICE -> noticeBoard
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.GREETING -> greetingBoard
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.FREE_BOARD -> freeBoard
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.GALLERY -> galleryBoard
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.QNA -> qnaBoard
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.POINT_RANKING -> pointRanking
        com.appsonlab.watchmongplayer.domain.model.WatchmongMenuType.POINT_SHOP -> pointShop
    }
    val isEmpty: Boolean
        get() = WatchmongMenuType.entries.all { itemsForMenu(it).isEmpty() }

    val catalog: List<WatchmongFeedCard>
        get() = trendingMovies + trendingTv + boxOffice + weeklyNew + nowPlaying + upcoming +
            topRatedTv + koreanDrama + ottPlatformPopular

    internal fun append(menu: WatchmongMenuType, cards: List<WatchmongFeedCard>): WatchmongFeedBundle {
        val combined = (itemsForMenu(menu) + cards).distinctBy { it.url }
        return when (menu) {
            WatchmongMenuType.TRENDING_MOVIES -> copy(trendingMovies = combined)
            WatchmongMenuType.TRENDING_TV -> copy(trendingTv = combined)
            WatchmongMenuType.NOW_PLAYING -> copy(nowPlaying = combined)
            WatchmongMenuType.UPCOMING -> copy(upcoming = combined)
            WatchmongMenuType.TOP_RATED_TV -> copy(topRatedTv = combined)
            WatchmongMenuType.KR_DRAMA -> copy(koreanDrama = combined)
            WatchmongMenuType.WEEKLY_NEW -> copy(weeklyNew = combined)
            WatchmongMenuType.MOVIE_OTT -> copy(movieOttPosts = combined)
            else -> this
        }
    }

    fun fillMissing(other: WatchmongFeedBundle) = copy(
        boxOffice = boxOffice.ifEmpty { other.boxOffice },
        weeklyNew = weeklyNew.ifEmpty { other.weeklyNew },
        communityPosts = communityPosts.ifEmpty { other.communityPosts },
        movieOttPosts = movieOttPosts.ifEmpty { other.movieOttPosts },
        trendingMovies = trendingMovies.ifEmpty { other.trendingMovies },
        trendingTv = trendingTv.ifEmpty { other.trendingTv },
        nowPlaying = nowPlaying.ifEmpty { other.nowPlaying },
        upcoming = upcoming.ifEmpty { other.upcoming },
        topRatedTv = topRatedTv.ifEmpty { other.topRatedTv },
        koreanDrama = koreanDrama.ifEmpty { other.koreanDrama },
        ottPlatformPopular = ottPlatformPopular.ifEmpty { other.ottPlatformPopular },
        memberReviews = memberReviews.ifEmpty { other.memberReviews },
        noticeBoard = noticeBoard.ifEmpty { other.noticeBoard },
        greetingBoard = greetingBoard.ifEmpty { other.greetingBoard },
        freeBoard = freeBoard.ifEmpty { other.freeBoard },
        galleryBoard = galleryBoard.ifEmpty { other.galleryBoard },
        qnaBoard = qnaBoard.ifEmpty { other.qnaBoard },
        pointRanking = pointRanking.ifEmpty { other.pointRanking },
        pointShop = pointShop.ifEmpty { other.pointShop },
        loadedAtMs = maxOf(loadedAtMs, other.loadedAtMs)
    )

    fun pickRandomTrending(excludeId: String? = null): WatchmongFeedCard? {
        val pool = (trendingMovies + trendingTv + boxOffice + weeklyNew + nowPlaying).distinctBy { it.id }
        if (pool.isEmpty()) return null
        val filtered = pool.filterNot { it.id == excludeId }
        return (if (filtered.isNotEmpty()) filtered else pool).random()
    }
}

/**
 * Live Watchmong Player read-only API client (https://watchmong.com/api_player.php).
 * Uses BuildConfig.WATCHMONG_PLAYER_API_KEY (loaded from local.properties) for read-only discovery endpoints,
 * with automatic fallback to watchmong.com HTML parsing if an endpoint is temporarily unavailable.
 */
object WatchmongFeedRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val apiClient = client.newBuilder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(24, TimeUnit.SECONDS).build()
    // The mobile-site redirect matches platform tokens before the request reaches the PHP API.
    internal val userAgent = "WatchmongPlayer/${BuildConfig.VERSION_NAME}"
    private val details = ConcurrentHashMap<String, WatchmongWorkDetail>()
    private val previewAttempts = ConcurrentHashMap<String, Long>()
    private val previewRequests = Semaphore(3)
    private val apiPauses = ConcurrentHashMap<Pair<String, String>, Pair<Long, WatchmongConnectionProblem>>()
    private val feedRequests = Semaphore(4)
    @Volatile private var publicBrowser: WatchmongPublicBrowser? = null

    fun enablePublicBrowser(context: android.content.Context) {
        publicBrowser = WatchmongPublicBrowser(context.applicationContext)
    }

    fun exactLink(card: WatchmongFeedCard): String? {
        val base = BuildConfig.WATCHMONG_BASE_URL
        if (card.mediaType == "post") return card.url.takeIf { WatchmongPages.isPostUrl(base, it) }
        return WatchmongPages.workUrl(base, card)
    }

    fun emptyFeeds(): WatchmongFeedBundle = WatchmongFeedBundle()

    private val catalogPages = mapOf(
        WatchmongMenuType.TRENDING_MOVIES to ("trending_movie" to "movie"),
        WatchmongMenuType.TRENDING_TV to ("trending_tv" to "tv"),
        WatchmongMenuType.NOW_PLAYING to ("now_playing" to "movie"),
        WatchmongMenuType.UPCOMING to ("upcoming" to "movie"),
        WatchmongMenuType.TOP_RATED_TV to ("top_tv" to "tv"),
        WatchmongMenuType.KR_DRAMA to ("kr_dramas" to "tv")
    )

    private val releaseMenus = setOf(WatchmongMenuType.WEEKLY_NEW, WatchmongMenuType.MOVIE_OTT)

    fun supportsLoadMore(menu: WatchmongMenuType): Boolean =
        menu in catalogPages || menu in releaseMenus

    internal suspend fun fetchCatalogPage(
        menu: WatchmongMenuType,
        page: Int,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL,
        apiKey: String = apiKeyFor(baseUrl)
    ): Result<WatchmongFeedPage> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl.trimEnd('/')
            if (menu in releaseMenus) return@runCatching fetchReleaseBatch(menu, page, base, apiKey)

            val (action, type) = catalogPages.getValue(menu)
            val root = feedRequests.withPermit {
                callPlayerApi(base, apiKey, action, mapOf("page" to page.toString()))
            } ?: throw WatchmongConnectionException(WatchmongConnectionProblem.CONNECTION)
            val cards = parseCardList(root, base, menu.key, menu.label, 0xFF5B8DEF, type)
            readPage(root, page, cards)
        }
    }

    private fun readPage(root: JsonObject, page: Int, cards: List<WatchmongFeedCard>): WatchmongFeedPage {
        val servedPage = str(root, "page").toIntOrNull() ?: page
        if (servedPage != page) return WatchmongFeedPage(emptyList(), null)
        val lastPage = str(root, "total_pages", "pages").toIntOrNull()
        val nextPage = (page + 1).takeIf { cards.isNotEmpty() && lastPage != null && page < lastPage }
        return WatchmongFeedPage(cards, nextPage)
    }

    private suspend fun fetchReleaseBatch(
        menu: WatchmongMenuType,
        page: Int,
        base: String,
        apiKey: String
    ): WatchmongFeedPage {
        // The release endpoint expands a snapshot via limit and currently has no page cursor.
        val limit = when (page) {
            2 -> 40
            3 -> 50
            else -> return WatchmongFeedPage(emptyList(), null)
        }
        val root = feedRequests.withPermit {
            callPlayerApi(base, apiKey, "new_releases", mapOf("limit" to limit.toString()))
        } ?: throw WatchmongConnectionException(WatchmongConnectionProblem.CONNECTION)
        val releases = parseCardList(root, base, "weekly", "OTT 신작", 0xFF3FB97F, "movie")
        val cards = if (menu == WatchmongMenuType.MOVIE_OTT) releases.filter { it.mediaType == "movie" } else releases
        val count = extractArray(root).size
        val total = str(root, "total").toIntOrNull()
        val nextPage = (page + 1).takeIf { limit < 50 && count >= limit && (total == null || count < total) }
        return WatchmongFeedPage(cards, nextPage)
    }

    internal suspend fun fetchLiveFeeds(
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL,
        apiKey: String = apiKeyFor(baseUrl),
        playRelease: Boolean = BuildConfig.PLAY_RELEASE,
        onPartial: (WatchmongFeedBundle) -> Unit = {}
    ): Result<WatchmongFeedBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = baseUrl.trimEnd('/')
                val menus = WatchmongMenuType.availableMenus(playRelease)
                val api = if (apiKey.isBlank()) emptyFeeds() else {
                    apiPauses.entries.removeIf { (key, pause) ->
                        key.first == base && pause.second != WatchmongConnectionProblem.RATE_LIMITED
                    }
                    fetchAllFromPlayerApi(base, apiKey, playRelease, onPartial)
                }
                val missing = menus.filter { api.itemsForMenu(it).isEmpty() }
                val bundle = if (missing.isEmpty()) api else {
                    if (!api.isEmpty) onPartial(api)
                    api.fillMissing(fetchFromHtmlFallback(base, missing))
                }
                if (bundle.isEmpty) {
                    val primaryActions = listOf("boxoffice", "trending_movie", "trending_tv", "new_releases", "now_playing")
                    val problem = primaryActions.firstNotNullOfOrNull { action -> apiPauses[base to action]?.second }
                        ?: WatchmongConnectionProblem.CONNECTION
                    throw WatchmongConnectionException(problem)
                }
                bundle
            }
        }

    internal suspend fun searchWorks(
        query: String,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL,
        apiKey: String = apiKeyFor(baseUrl),
        mediaType: String = "movie"
    ): Result<List<WatchmongFeedCard>> =
        searchWorksPage(query, 1, baseUrl, apiKey, mediaType).map { it.cards }

    internal suspend fun searchWorksPage(
        query: String,
        page: Int,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL,
        apiKey: String = apiKeyFor(baseUrl),
        mediaType: String = "movie"
    ): Result<WatchmongFeedPage> = withContext(Dispatchers.IO) {
        runCatching {
            val q = query.trim()
            if (q.isEmpty()) return@runCatching WatchmongFeedPage(emptyList(), null)
            val base = baseUrl.trimEnd('/')
            val apiResult = runCatching {
                if (apiKey.isEmpty()) null else feedRequests.withPermit {
                    callPlayerApi(base, apiKey, "search", mapOf("q" to q, "type" to mediaType, "page" to page.toString()))
                }
            }
            val apiIssue = apiResult.exceptionOrNull() as? WatchmongConnectionException
            if (apiIssue?.problem == WatchmongConnectionProblem.RATE_LIMITED) throw apiIssue
            val api = apiResult.getOrNull()
            if (api != null) {
                val cards = parseCardList(api, base, "search", "검색", 0xFF5B8DEF, mediaType)
                    .filter { WatchmongPages.workUrl(base, it) != null }
                if (cards.isNotEmpty() || page > 1) return@runCatching readPage(api, page, cards)
            }
            if (page > 1) throw apiIssue ?: WatchmongConnectionException(WatchmongConnectionProblem.CONNECTION)
            val site = runCatching {
                val doc = readSitePage(base, WatchmongPages.searchUrl(base, q))
                val address = WatchmongPages.siteUrl(base, doc.location())
                check(address?.encodedPath == "/search.php" && address.queryParameter("q") == q) {
                    "왓치몽이 작품 검색 결과 페이지로 연결하지 않았습니다."
                }
                doc
            }
            val cards = site.fold(
                onSuccess = { WatchmongPages.parseCards(it, base, "search", "검색", 0xFF5B8DEF) },
                onFailure = {
                    if (api != null && extractArray(api).isEmpty() && hasResultList(api)) emptyList()
                    else throw (it as? WatchmongConnectionException)
                        ?: apiIssue
                        ?: WatchmongConnectionException(WatchmongConnectionProblem.CONNECTION)
                }
            )
            WatchmongFeedPage(cards, null)
        }
    }

    private fun apiKeyFor(baseUrl: String): String =
        if (baseUrl.trimEnd('/') == BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')) {
            BuildConfig.WATCHMONG_PLAYER_API_KEY.trim()
        } else ""

    internal suspend fun fetchPrivacyPolicy(
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL
    ): Result<List<PrivacyPolicyParagraph>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = baseUrl.toHttpUrl().newBuilder().encodedPath("/privacy.php").build()
            val request = Request.Builder().url(url).header("Accept", "text/html")
                .header("User-Agent", userAgent).build()
            apiClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Privacy policy request failed" }
                val doc = WatchmongPages.readPage(response.body?.string().orEmpty(), url.toString())
                WatchmongPages.parsePrivacyPolicy(doc).also { check(it.isNotEmpty()) { "Missing privacy policy" } }
            }
        }
    }

    fun searchLink(query: String) = WatchmongPages.searchUrl(BuildConfig.WATCHMONG_BASE_URL, query)

    fun detailLink(card: WatchmongFeedCard) = WatchmongPages.detailLink(BuildConfig.WATCHMONG_BASE_URL, card)

    fun isWorkLink(raw: String): Boolean {
        val url = WatchmongPages.siteUrl(BuildConfig.WATCHMONG_BASE_URL, raw) ?: return false
        return url.encodedPath == "/movie.php" && url.queryParameter("id")?.toLongOrNull()?.let { it > 0 } == true &&
            url.queryParameter("media") in setOf("movie", "tv")
    }

    fun mediaLink(storedUrl: String?): String? = storedUrl?.takeIf(::isWorkLink)

    suspend fun preview(card: WatchmongFeedCard): WatchmongWorkDetail? {
        if (card.mediaType == "post" || (card.overview.isNotBlank() && card.rating.isNotBlank() && !card.imageUrl.isNullOrBlank())) return null
        val url = WatchmongPages.workUrl(BuildConfig.WATCHMONG_BASE_URL, card) ?: return null
        return previewRequests.withPermit {
            details[url]?.let { return@withPermit it }
            val now = System.currentTimeMillis()
            if (now - (previewAttempts[url] ?: 0L) < 300_000L) return@withPermit null
            if (previewAttempts.size >= 256) previewAttempts.clear()
            previewAttempts[url] = now
            fetchWorkDetail(card, includeCredits = false).getOrNull()
        }
    }

    internal suspend fun personBio(url: String): String = withContext(Dispatchers.IO) {
        val base = BuildConfig.WATCHMONG_BASE_URL
        val target = WatchmongPages.requestedPage(base, url)?.takeIf { it.encodedPath == "/person.php" } ?: return@withContext ""
        WatchmongPages.personBio(readSitePage(base, target.toString(), render = false), base, url)
    }

    internal suspend fun fetchWorkDetail(
        card: WatchmongFeedCard,
        baseUrl: String = BuildConfig.WATCHMONG_BASE_URL,
        apiKey: String = apiKeyFor(baseUrl),
        includeCredits: Boolean = true
    ): Result<WatchmongWorkDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = baseUrl.trimEnd('/')
                val detailUrl = WatchmongPages.detailLink(base, card)
                val known = WatchmongWorkDetail(
                    title = card.title,
                    overview = card.overview,
                    posterUrl = card.imageUrl,
                    rating = card.rating.ifBlank { WatchmongPages.rating(card.subtitle) },
                    releaseDate = card.releaseYear?.toString().orEmpty(),
                    detailUrl = detailUrl,
                    originalTitle = card.originalTitle
                )
                if (card.mediaType == "post") return@runCatching known

                val canonical = WatchmongPages.workUrl(base, card) ?: return@runCatching known
                val cached = details[canonical]
                val completeSummary = cached != null && cached.overview.isNotBlank() && !cached.posterUrl.isNullOrBlank()
                if (cached != null && completeSummary && (!includeCredits || cached.creditsLoaded)) return@runCatching cached
                val work = canonical.toHttpUrl()
                val id = work.queryParameter("id").orEmpty()
                val type = work.queryParameter("media").orEmpty()
                val api = if (apiKey.isBlank() || completeSummary) null else runCatching {
                    callPlayerApi(base, apiKey, "movie_detail", mapOf("id" to id, "type" to type))
                }.getOrNull()
                val workData = extractPrimaryObject(api)?.takeIf {
                    val foundId = str(it, "tmdb_id", "tmdbId", "id")
                    val foundMedia = str(it, "media_type", "media", "type").lowercase()
                    (foundId.isBlank() || foundId == id) &&
                        (foundMedia !in setOf("movie", "tv") || foundMedia == type)
                }
                val fromApi = workData?.let {
                    val apiPeople = profileCredits(it, base)
                    val hasRichCredits = apiPeople.any { person -> !person.photo.isNullOrBlank() || person.character.isNotBlank() }
                    WatchmongWorkDetail(
                        title = str(it, "title", "name").ifBlank { known.title },
                        overview = str(it, "overview", "description", "synopsis", "summary", "plot"),
                        posterUrl = WatchmongPages.resolveImage(base, str(it, "poster_url", "poster", "poster_path", "image")),
                        rating = str(it, "rating", "vote_average", "score", "star"),
                        releaseDate = str(it, "release_date", "first_air_date", "date", "open_dt", "year"),
                        genres = extractStringList(it, "genres", "genre"),
                        people = apiPeople,
                        directors = extractStringList(it, "directors", "director"),
                        cast = extractStringList(it, "cast", "actors"),
                        creditsLoaded = hasRichCredits,
                        ottProviders = extractStringList(it, "ott_providers", "providers", "ott", "platforms", "watch_providers"),
                        trailerUrl = str(it, "trailer_url", "trailer", "youtube_url", "video_url")
                            .takeIf { url -> url.startsWith("https://") },
                        detailUrl = canonical,
                        reviews = extractArray(it["reviews"]?.let { value -> JsonObject(mapOf("reviews" to value)) })
                            .mapNotNull { review -> (review as? JsonObject)?.let { row ->
                                str(row, "content", "comment", "review", "body", "text").takeIf(String::isNotBlank)
                            } }.take(3),
                        originalTitle = str(it, "original_title", "original_name", "originalTitle", "originalName")
                    )
                } ?: cached
                val page = if (fromApi?.overview.isNullOrBlank() || fromApi?.rating.isNullOrBlank() ||
                    fromApi?.posterUrl.isNullOrBlank() || (includeCredits && fromApi?.creditsLoaded != true)) runCatching {
                    WatchmongPages.parseDetail(readSitePage(base, canonical), base, card)
                }.getOrNull() else null
                val combined = (fromApi ?: page ?: known).let { detail -> detail.copy(
                    overview = detail.overview.ifBlank { page?.overview.orEmpty().ifBlank { cached?.overview.orEmpty().ifBlank { known.overview } } },
                    rating = detail.rating.ifBlank { page?.rating.orEmpty().ifBlank { cached?.rating.orEmpty().ifBlank { known.rating } } },
                    posterUrl = detail.posterUrl?.takeIf(String::isNotBlank) ?: page?.posterUrl?.takeIf(String::isNotBlank) ?: cached?.posterUrl ?: known.posterUrl,
                    releaseDate = detail.releaseDate.ifBlank { page?.releaseDate.orEmpty() },
                    genres = detail.genres.ifEmpty { page?.genres.orEmpty() },
                    directors = detail.directors.ifEmpty { page?.directors.orEmpty().ifEmpty { cached?.directors.orEmpty() } },
                    cast = detail.cast.ifEmpty { page?.cast.orEmpty().ifEmpty { cached?.cast.orEmpty() } },
                    people = (page?.people.orEmpty() + detail.people + cached?.people.orEmpty())
                        .groupBy { it.role to (it.url ?: it.name) }.values.map { group ->
                            group.first().copy(photo = group.firstNotNullOfOrNull { it.photo },
                                character = group.firstOrNull { it.character.isNotBlank() }?.character.orEmpty())
                        },
                    creditsLoaded = detail.creditsLoaded || page?.creditsLoaded == true || cached?.creditsLoaded == true,
                    detailUrl = canonical,
                    originalTitle = detail.originalTitle.ifBlank { page?.originalTitle.orEmpty().ifBlank { cached?.originalTitle.orEmpty().ifBlank { known.originalTitle } } }
                ) }
                if ((fromApi != null || page != null) && (combined.overview.isNotBlank() ||
                        combined.genres.isNotEmpty() || combined.creditsLoaded)) {
                    if (details.size >= 192) details.clear()
                    details.merge(canonical, combined) { previous, updated ->
                        if (previous.creditsLoaded && !updated.creditsLoaded) previous else updated
                    }
                }
                combined
            }
        }

    private suspend fun fetchAllFromPlayerApi(
        base: String,
        apiKey: String,
        playRelease: Boolean,
        onPartial: (WatchmongFeedBundle) -> Unit
    ): WatchmongFeedBundle = coroutineScope {
        fun boardRequest(fetch: suspend () -> List<WatchmongFeedCard>) = async {
            if (playRelease) emptyList() else fetch()
        }
        val boxDef = async {
            val box = fetchFirstAction(base, apiKey, listOf("boxoffice"), "box", "박스오피스", 0xFFE94B2C, "movie", ranked = true)
            if (box.isNotEmpty()) onPartial(WatchmongFeedBundle(boxOffice = box, loadedAtMs = System.currentTimeMillis()))
            box
        }
        val trMovDef = async {
            fetchFirstAction(base, apiKey, listOf("trending_movie", "trending_movies", "trending"), "tr_movie", "트렌딩 영화", 0xFFE94B2C, "movie")
        }
        val newDef = async { fetchFirstAction(base, apiKey, listOf("new_releases", "ott_new", "weekly_new", "calendar"), "weekly", "OTT 신작", 0xFF3FB97F, "movie") }
        val commDef = boardRequest { fetchCommunity(base, apiKey) }
        val trTvDef = async { fetchFirstAction(base, apiKey, listOf("trending_tv"), "tr_tv", "트렌딩 TV", 0xFF0E8F83, "tv") }
        val nowDef = async { fetchFirstAction(base, apiKey, listOf("now_playing"), "now", "현재 상영작", 0xFF5B8DEF, "movie") }
        val upDef = async { fetchFirstAction(base, apiKey, listOf("upcoming"), "up", "개봉 예정", 0xFF8B5CF6, "movie") }
        val krDef = async { fetchFirstAction(base, apiKey, listOf("kr_dramas", "korean_drama", "kr_drama", "kdrama"), "kr", "한국 드라마", 0xFFEC4899, "tv") }

        val topTvDef = async { fetchFirstAction(base, apiKey, listOf("top_tv", "top_rated_tv"), "top_tv", "최고 평점 TV", 0xFFF59E0B, "tv") }
        val ottPlatDef = async {
            fetchFirstAction(base, apiKey, listOf("ott_popular"), "ott_p", "OTT 플랫폼별 인기", 0xFF06B6D4, "movie")
                .filter { WatchmongPages.workUrl(base, it) != null }
        }
        val revDef = boardRequest { fetchFirstAction(base, apiKey, listOf("reviews", "member_reviews"), "rev", "회원리뷰", 0xFFF59E0B, "post") }
        val noticeDef = boardRequest { fetchBoardAction(base, apiKey, "notice", "공지사항", 0xFFE94B2C) }
        val greetDef = boardRequest { fetchBoardAction(base, apiKey, "greeting", "가입인사", 0xFF10B981) }
        val freeDef = boardRequest { fetchBoardAction(base, apiKey, "free", "자유게시판", 0xFF3B82F6) }
        val galDef = boardRequest { fetchBoardAction(base, apiKey, "gallery", "갤러리", 0xFF8B5CF6) }
        val qnaDef = boardRequest { fetchBoardAction(base, apiKey, "qna", "질문답변", 0xFFEC4899) }
        val rankDef = boardRequest { fetchFirstAction(base, apiKey, listOf("ranking"), "rank", "포인트 랭킹", 0xFF0E8F83, "post", ranked = true) }
        val shopDef = boardRequest { fetchFirstAction(base, apiKey, listOf("point_shop", "shop"), "shop", "포인트샵", 0xFFF97316, "post") }

        val box = boxDef.await()
        val weekly = newDef.await()
        val comm = commDef.await()
        val trMov = trMovDef.await()
        val trTv = trTvDef.await()
        val now = nowDef.await()
        val up = upDef.await()
        val kr = krDef.await()
        val topTv = topTvDef.await()
        val ottPlat = ottPlatDef.await()
        val revList = revDef.await()
        val noticeList = noticeDef.await()
        val greetList = greetDef.await()
        val freeList = freeDef.await()
        val galList = galDef.await()
        val qnaList = qnaDef.await()
        val rankList = rankDef.await()
        val shopList = shopDef.await()

        WatchmongFeedBundle(
            boxOffice = box,
            weeklyNew = weekly,
            communityPosts = comm.take(10),
            movieOttPosts = weekly.filter { it.mediaType == "movie" },
            trendingMovies = trMov,
            trendingTv = trTv,
            nowPlaying = now,
            upcoming = up,
            topRatedTv = topTv,
            koreanDrama = kr,
            ottPlatformPopular = ottPlat,
            memberReviews = revList.take(10),
            noticeBoard = noticeList.take(8),
            greetingBoard = greetList.take(8),
            freeBoard = freeList.take(8),
            galleryBoard = galList.take(8),
            qnaBoard = qnaList.take(8),
            pointRanking = rankList.take(10),
            pointShop = shopList.take(10),
            loadedAtMs = System.currentTimeMillis(),
            sourceMode = "api_player"
        )
    }

    private suspend fun fetchCommunity(base: String, apiKey: String): List<WatchmongFeedCard> {
        val root = callFeedAction(base, apiKey, "community") ?: return emptyList()
        val boards = root["boards"] as? JsonArray
        val posts = boards?.flatMap { entry ->
            val board = entry as? JsonObject ?: return@flatMap emptyList()
            val key = str(board, "key", "board")
            if (key.isBlank()) return@flatMap emptyList()
            (board["posts"] as? JsonArray).orEmpty().mapNotNull { post ->
                (post as? JsonObject)?.let { JsonObject(it + ("board" to JsonPrimitive(key))) }
            }
        }?.sortedByDescending { str(it, "date", "created_at") }
        val payload = if (posts == null) root else JsonObject(mapOf("results" to JsonArray(posts)))
        return parseCardList(payload, base, "comm", "커뮤니티", 0xFF0E8F83, "post")
    }

    private suspend fun fetchBoardAction(
        base: String,
        apiKey: String,
        boardTable: String,
        badge: String,
        accent: Long
    ): List<WatchmongFeedCard> {
        val r1 = callFeedAction(base, apiKey, "board", mapOf("b" to boardTable, "bo_table" to boardTable, "board" to boardTable))
        if (r1 != null) {
            val parsed = parseCardList(r1, base, "bd_$boardTable", badge, accent, "post")
            if (parsed.isNotEmpty()) return parsed
        }
        val r2 = callFeedAction(base, apiKey, boardTable)
        return if (r2 != null) parseCardList(r2, base, "bd_$boardTable", badge, accent, "post") else emptyList()
    }

    private suspend fun fetchFirstAction(
        base: String,
        apiKey: String,
        actions: List<String>,
        prefix: String,
        defaultBadge: String,
        accent: Long,
        mediaType: String,
        ranked: Boolean = false
    ): List<WatchmongFeedCard> {
        for (act in actions) {
            val root = callFeedAction(base, apiKey, act) ?: continue
            val cards = parseCardList(root, base, prefix, defaultBadge, accent, mediaType, ranked)
            if (cards.isNotEmpty()) return cards
        }
        return emptyList()
    }

    private suspend fun callFeedAction(
        base: String,
        apiKey: String,
        action: String,
        extraParams: Map<String, String> = emptyMap()
    ): JsonObject? = feedRequests.withPermit {
        runCatching { callPlayerApi(base, apiKey, action, extraParams) }.getOrNull()
    }

    fun callPlayerApi(
        base: String,
        apiKey: String,
        action: String,
        extraParams: Map<String, String> = emptyMap(),
        force: Boolean = false
    ): JsonObject? {
        val operation = base to action
        if (!force) apiPauses[operation]?.let { (retryAt, problem) ->
            if (System.currentTimeMillis() < retryAt) throw WatchmongConnectionException(problem)
        }
        val url = base.toHttpUrl().newBuilder().encodedPath("/api_player.php")
            .addQueryParameter("action", action).apply {
                extraParams.forEach { (name, value) -> if (value.isNotBlank()) addQueryParameter(name, value) }
            }.build()
        val request = Request.Builder().url(url).header("Accept", "application/json").header("X-API-Key", apiKey)
            .header("User-Agent", userAgent).build()
        return try {
            readApiResponse(request, operation)
        } catch (error: IOException) {
            val problem = when (error) {
                is UnknownHostException -> WatchmongConnectionProblem.DNS
                is SSLException -> WatchmongConnectionProblem.TLS
                is InterruptedIOException -> WatchmongConnectionProblem.TIMEOUT
                else -> WatchmongConnectionProblem.CONNECTION
            }
            apiPauses[operation] = (System.currentTimeMillis() + 2_000) to problem
            throw WatchmongConnectionException(problem, error)
        }
    }

    private fun readApiResponse(request: Request, operation: Pair<String, String>): JsonObject? {
        val url = request.url
        return apiClient.newCall(request).execute().use { response ->
            val raw = response.body?.string()?.trim()?.trimStart('\uFEFF').orEmpty()
            val redirect = response.header("Location")?.takeIf { response.isRedirect }?.let(url::resolve)
            val problem = when {
                WatchmongPages.isBrowserCheck(raw) -> WatchmongConnectionProblem.BROWSER_CHECK
                response.code == 401 -> WatchmongConnectionProblem.UNAUTHORIZED
                response.code == 403 -> WatchmongConnectionProblem.FORBIDDEN
                response.code == 429 -> WatchmongConnectionProblem.RATE_LIMITED
                response.code >= 500 -> WatchmongConnectionProblem.SERVER_ERROR
                redirect?.host == "m.${url.host.removePrefix("www.")}" -> WatchmongConnectionProblem.MOBILE_PAGE_REDIRECT
                response.isRedirect -> WatchmongConnectionProblem.INVALID_RESPONSE
                response.isSuccessful && raw.startsWith("<") -> WatchmongConnectionProblem.INVALID_RESPONSE
                else -> null
            }
            if (problem != null) {
                val retrySeconds = if (problem == WatchmongConnectionProblem.RATE_LIMITED) {
                    response.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600) ?: 60L
                } else 30L
                apiPauses[operation] = (System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(retrySeconds)) to problem
                throw WatchmongConnectionException(problem)
            }
            if (!response.isSuccessful) return@use null
            apiPauses.remove(operation)
            val parsed = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            val root = when (parsed) {
                is JsonObject -> parsed
                is JsonArray -> JsonObject(mapOf("items" to parsed))
                else -> return@use null
            }
            if (listOf("ok", "success").any { str(root, it).equals("false", true) } ||
                str(root, "status") in setOf("error", "failed") || str(root, "error").isNotBlank()) null else root
        }
    }

    private fun parseCardList(
        root: JsonObject,
        base: String,
        prefix: String,
        defaultBadge: String,
        accent: Long,
        defaultMediaType: String,
        ranked: Boolean = false
    ): List<WatchmongFeedCard> {
        val arr = extractArray(root)
        val out = mutableListOf<WatchmongFeedCard>()
        arr.forEachIndexed { idx, el ->
            val obj = el as? JsonObject ?: return@forEachIndexed
            val title = if (prefix == "rank") str(obj, "user", "name", "title")
                else str(obj, "title", "name", "movieNm", "subject", "ko_title", "original_title")
            if (title.isBlank()) return@forEachIndexed

            val rank = str(obj, "rank", "rnum")
            val rating = str(obj, "rating", "vote_average", "score", "star")
            val ott = str(obj, "ott", "platform", "provider", "ott_name")
            val date = str(obj, "release_date", "first_air_date", "openDt", "open_dt", "date", "created_at", "reg_date")
            val author = str(obj, "author", "writer", "nickname")
            val audi = str(obj, "audiAcc", "audi_acc", "audience")
            val overview = str(obj, "overview", "synopsis", "summary", "description", "plot", "content", "excerpt")
            val tmdbId = str(obj, "tmdb_id", "tmdbId")
            val workId = if (prefix == "box") tmdbId else str(obj, "tmdb_id", "tmdbId", "id", "movie_id", "content_id", "wr_id")
            val mType = if (defaultMediaType == "post") "post" else when (str(obj, "media_type", "media", "type").lowercase()) {
                "tv", "series", "tvshow", "drama" -> "tv"
                "movie", "film" -> "movie"
                else -> defaultMediaType
            }

            val badge = when {
                ranked -> if (rank.isNotBlank()) "${rank}위" else "${idx + 1}위"
                ott.isNotBlank() -> ott
                else -> defaultBadge
            }

            val subParts = mutableListOf<String>()
            if (ott.isNotBlank() && !ranked) subParts.add(ott)
            if (rating.isNotBlank() && rating != "0" && rating != "0.0") subParts.add("⭐ $rating")
            if (audi.isNotBlank()) subParts.add("누적 $audi")
            if (author.isNotBlank()) subParts.add(author)
            if (prefix == "rank") str(obj, "points").takeIf(String::isNotBlank)?.let { subParts.add("${it}P") }
            if (date.isNotBlank()) subParts.add(date.take(10))
            val subtitle = subParts.joinToString(" · ").ifBlank { defaultBadge }

            val rawPoster = str(obj, "poster_url", "poster", "poster_path", "image", "thumbnail", "backdrop_url", "backdrop_path")
            val rawLink = str(obj, "detail_url", "web_url", "page_url", "watchmong_url", "url", "link", "href")
            val rawCard = WatchmongFeedCard(
                id = "${prefix}_${idx}_${workId.ifBlank { title.hashCode().toString() }}",
                title = title.take(140), subtitle = subtitle, badge = badge, url = rawLink,
                imageUrl = WatchmongPages.resolveImage(base, rawPoster), accentColorHex = accent,
                workId = workId, mediaType = mType, overview = overview, rating = rating,
                originalTitle = str(obj, "original_title", "original_name", "originalTitle", "originalName"),
                releaseYear = str(obj, "year", "release_year").toIntOrNull() ?: date.take(4).toIntOrNull()
            )
            val board = str(obj, "b", "board", "bo_table").ifBlank {
                if (prefix.startsWith("bd_")) prefix.removePrefix("bd_") else if (prefix == "rev") "review" else ""
            }
            val postUrl = if (mType == "post" && board.isNotBlank() && workId.toLongOrNull()?.let { it > 0 } == true) {
                base.toHttpUrl().newBuilder().encodedPath("/board.php").addQueryParameter("b", board)
                    .addQueryParameter("view", workId).build().toString()
            } else ""
            out.add(rawCard.copy(url = WatchmongPages.detailLink(base, rawCard,
                rawLink.takeIf { mType != "post" || WatchmongPages.isPostUrl(base, it) }.orEmpty().ifBlank { postUrl })))
        }
        return out
    }

    private fun extractPrimaryObject(root: JsonObject?): JsonObject? {
        if (root == null) return null
        for (key in listOf("data", "item", "detail", "result", "movie", "tv", "work", "content")) {
            (root[key] as? JsonObject)?.let { extractPrimaryObject(it)?.let { item -> return item } }
        }
        return root.takeIf { str(it, "title", "name", "overview", "synopsis", "plot", "rating", "vote_average").isNotBlank() }
    }

    private val listKeys = listOf("items", "data", "list", "results", "result", "boxoffice", "boxOfficeResult",
        "dailyBoxOfficeList", "daily", "weekly", "movies", "tv", "posts", "ranking", "reviews",
        "platforms", "releases", "contents", "works", "articles", "products", "boards", "rows",
        "trending_movies", "trending_tv", "now_playing", "upcoming", "top_rated_tv", "weekly_new",
        "korean_drama", "notices", "announcements", "point_shop", "ott_popular", "member_reviews")

    fun extractArray(root: JsonObject?): List<JsonElement> = listFrom(root).orEmpty()

    private fun hasResultList(root: JsonObject) = listFrom(root) != null

    private fun listFrom(root: JsonObject?, depth: Int = 0): List<JsonElement>? {
        if (root == null || depth > 5) return null
        var empty: List<JsonElement>? = null
        for (key in listKeys) {
            val found = when (val child = root[key]) {
                is JsonArray -> child.toList()
                is JsonObject -> listFrom(child, depth + 1)
                else -> null
            } ?: continue
            if (found.isNotEmpty()) return found
            empty = found
        }
        return empty
    }

    private fun profileCredits(work: JsonObject, base: String): List<WatchmongCredit> {
        val credits = work["credits"] as? JsonObject
        fun rows(value: JsonElement?): List<JsonObject> = when (value) {
            is JsonObject -> listOf(value)
            is JsonArray -> value.filterIsInstance<JsonObject>()
            else -> emptyList()
        }
        fun credit(person: JsonObject, role: String): WatchmongCredit? {
            val name = str(person, "name", "person_name")
            if (name.isBlank()) return null
            val link = str(person, "person_url", "url").let { WatchmongPages.requestedPage(base, it) }
                ?.takeIf { it.encodedPath == "/person.php" }
            val id = str(person, "tmdb_person_id", "person_id", "id").takeIf { it.matches(Regex("[1-9][0-9]{0,11}")) }
            val url = link?.toString() ?: id?.let { base.trimEnd('/') + "/person.php?id=" + it }
            val image = WatchmongPages.resolveImage(base, str(person, "profile_path", "profile_url", "photo_url", "profile", "photo", "image", "avatar"))
            return WatchmongCredit(name, role, image, url, str(person, "character", "character_name", "role_name"))
        }
        val directors = rows(work["directors"]) + rows(work["director"]) +
            rows(credits?.get("crew")).filter { str(it, "job").equals("Director", ignoreCase = true) }
        val cast = rows(work["cast"]) + rows(work["actors"]) + rows(credits?.get("cast"))
        return (directors.mapNotNull { credit(it, "감독") } + cast.mapNotNull { credit(it, "출연") })
            .distinctBy { it.role to (it.url ?: it.name) }
    }

    private fun extractStringList(obj: JsonObject, vararg keys: String): List<String> {
        for (k in keys) {
            val v = obj[k] ?: continue
            if (v is JsonArray) {
                return v.mapNotNull { el ->
                    when (el) {
                        is JsonPrimitive -> el.content.takeIf { it.isNotBlank() }
                        is JsonObject -> str(el, "name", "provider_name", "platform", "title").takeIf { it.isNotBlank() }
                        else -> null
                    }
                }.distinct()
            }
        }
        return emptyList()
    }

    private fun str(obj: JsonObject, vararg keys: String): String {
        for (k in keys) {
            val p = obj[k] as? JsonPrimitive ?: continue
            val c = p.content.trim()
            if (c.isNotBlank() && c != "null") return c
        }
        return ""
    }

    fun menuUrl(menu: WatchmongMenuType, base: String = BuildConfig.WATCHMONG_BASE_URL): String? {
        val path = when (menu) {
            WatchmongMenuType.BOXOFFICE -> "/boxoffice.php"
            WatchmongMenuType.WEEKLY_NEW, WatchmongMenuType.MOVIE_OTT -> "/calendar.php"
            WatchmongMenuType.TRENDING_MOVIES, WatchmongMenuType.TRENDING_TV -> "/trending.php"
            WatchmongMenuType.OTT_PLATFORM_POPULAR -> "/ott_ranking.php"
            WatchmongMenuType.COMMUNITY_LATEST -> "/community.php"
            WatchmongMenuType.MEMBER_REVIEWS -> "/board.php?b=review"
            WatchmongMenuType.NOTICE -> "/board.php?b=notice"
            WatchmongMenuType.GREETING -> "/board.php?b=greeting"
            WatchmongMenuType.FREE_BOARD -> "/board.php?b=free"
            WatchmongMenuType.GALLERY -> "/board.php?b=gallery"
            WatchmongMenuType.QNA -> "/board.php?b=qna"
            WatchmongMenuType.NOW_PLAYING, WatchmongMenuType.UPCOMING, WatchmongMenuType.TOP_RATED_TV,
            WatchmongMenuType.KR_DRAMA -> "/"
            WatchmongMenuType.POINT_RANKING -> "/ranking.php"
            WatchmongMenuType.POINT_SHOP -> null
        } ?: return null
        return base.trimEnd('/') + path
    }

    internal suspend fun seasonEpisodes(rawWorkUrl: String, season: Int): WatchmongSeason = withContext(Dispatchers.IO) {
        val base = BuildConfig.WATCHMONG_BASE_URL
        val work = requireNotNull(WatchmongPages.requestedPage(base, rawWorkUrl))
        require(work.queryParameter("media") == "tv" && season >= 0)
        val url = work.newBuilder().setQueryParameter("season", season.toString()).build().toString()
        parseWatchmongSeason(readSitePage(base, url), base, requireNotNull(work.queryParameter("id")), season)
    }

    private suspend fun readSitePage(base: String, url: String, render: Boolean = true): Document {
        val (final, html) = client.newCall(
            Request.Builder().url(url).header("User-Agent", userAgent).build()
        ).execute().use { response ->
            if (response.code == 403) throw WatchmongConnectionException(WatchmongConnectionProblem.FORBIDDEN)
            if (response.code >= 500) throw WatchmongConnectionException(WatchmongConnectionProblem.SERVER_ERROR)
            check(response.isSuccessful) { "왓치몽 웹 페이지 응답: HTTP ${response.code}" }
            response.request.url.toString() to response.body?.string().orEmpty()
        }
        check(WatchmongPages.siteUrl(base, final) != null) { "왓치몽 웹 페이지에 연결하지 못했습니다." }
        if (render && WatchmongPages.isBrowserCheck(html)) {
            publicBrowser?.read(url)?.let { (renderedUrl, rendered) ->
                return WatchmongPages.readPage(rendered, renderedUrl)
            }
        }
        return WatchmongPages.readPage(html, final)
    }

    private suspend fun fetchFromHtmlFallback(
        base: String,
        missing: List<WatchmongMenuType>
    ): WatchmongFeedBundle = coroutineScope {
        val pagesByUrl = missing.mapNotNull { menuUrl(it, base) }.distinct().associateWith { url ->
            async {
                val path = url.toHttpUrl().encodedPath
                val isCatalog = path in setOf("/", "/trending.php", "/calendar.php", "/boxoffice.php", "/ott_ranking.php")
                runCatching { readSitePage(base, url, render = isCatalog) }.getOrNull()
            }
        }
        suspend fun items(menu: WatchmongMenuType, vararg headings: String): List<WatchmongFeedCard> {
            if (menu !in missing) return emptyList()
            val page = pagesByUrl[menuUrl(menu, base)]?.await() ?: return emptyList()
            if (menu.isBoard) return WatchmongPages.parseCards(page, base, menu.key, menu.label, 0xFF5B8DEF, posts = true)
                .filter { card ->
                    val board = card.url.toHttpUrl().queryParameter("b")
                    val expected = menuUrl(menu, base)?.toHttpUrl()?.queryParameter("b")
                    expected == null || board == expected
                }.take(12)
            val section = if (headings.isEmpty()) page else {
                val heading = page.select("h1,h2,h3,h4,[class*=section-title]").firstOrNull { h ->
                    headings.any { h.text().contains(it, ignoreCase = true) }
                } ?: return emptyList()
                generateSequence(heading.parent()) { it.parent() }
                    .take(4).firstOrNull {
                        it.select("a[href*=movie.php], [onclick*=movie.php], [data-href*=movie.php]").isNotEmpty()
                    } ?: return emptyList()
            }
            val cards = WatchmongPages.parseCards(section, base, menu.key, menu.label, 0xFF5B8DEF)
            return when (menu) {
                WatchmongMenuType.TRENDING_MOVIES, WatchmongMenuType.MOVIE_OTT -> cards.filter { it.mediaType == "movie" }
                WatchmongMenuType.TRENDING_TV, WatchmongMenuType.TOP_RATED_TV, WatchmongMenuType.KR_DRAMA -> cards.filter { it.mediaType == "tv" }
                else -> cards
            }
        }
        WatchmongFeedBundle(
            boxOffice = items(WatchmongMenuType.BOXOFFICE),
            weeklyNew = items(WatchmongMenuType.WEEKLY_NEW),
            communityPosts = items(WatchmongMenuType.COMMUNITY_LATEST),
            movieOttPosts = items(WatchmongMenuType.MOVIE_OTT),
            trendingMovies = items(WatchmongMenuType.TRENDING_MOVIES),
            trendingTv = items(WatchmongMenuType.TRENDING_TV),
            nowPlaying = items(WatchmongMenuType.NOW_PLAYING, "현재 상영작"),
            upcoming = items(WatchmongMenuType.UPCOMING, "개봉 예정"),
            topRatedTv = items(WatchmongMenuType.TOP_RATED_TV, "최고 평점 TV"),
            koreanDrama = items(WatchmongMenuType.KR_DRAMA, "한국 인기"),
            ottPlatformPopular = items(WatchmongMenuType.OTT_PLATFORM_POPULAR),
            memberReviews = items(WatchmongMenuType.MEMBER_REVIEWS), noticeBoard = items(WatchmongMenuType.NOTICE),
            greetingBoard = items(WatchmongMenuType.GREETING), freeBoard = items(WatchmongMenuType.FREE_BOARD),
            galleryBoard = items(WatchmongMenuType.GALLERY), qnaBoard = items(WatchmongMenuType.QNA),
            loadedAtMs = System.currentTimeMillis(), sourceMode = "html_fallback"
        )
    }
}
