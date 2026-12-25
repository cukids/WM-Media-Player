package com.appsonlab.watchmongplayer.data.subtitle.opensubtitles

import android.content.Context
import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.data.subtitle.SubtitleProcessor
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

data class SubtitleDownloadResult(
    val savedFile: File,
    val detectedEncoding: String,
    val remainingQuota: Int
)

class OpenSubtitlesRepository(
    private val context: Context,
    private val apiKey: String = BuildConfig.OPENSUBTITLES_API_KEY,
    private val userAgent: String = BuildConfig.OPENSUBTITLES_USER_AGENT
) {

    @Volatile
    private var jwtToken: String? = null

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            .header("Api-Key", apiKey)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
        if (original.body != null) builder.header("Content-Type", "application/json")
        val token = jwtToken
        if (!token.isNullOrBlank() && original.url.encodedPath != "/api/v1/subtitles" && original.url.encodedPath != "/api/v1/features") {
            builder.header("Authorization", "Bearer $token")
        }
        chain.proceed(builder.build())
    }

    private val api: OpenSubtitlesApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (!request.url.isHttps || request.url.host != "api.opensubtitles.com") {
                    throw IOException("OpenSubtitles API 주소가 변경되어 요청을 중단했습니다.")
                }
                chain.proceed(request)
            }
            .addInterceptor(authInterceptor)
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.opensubtitles.com/api/v1/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenSubtitlesApi::class.java)
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    fun setJwtToken(token: String?) {
        jwtToken = token
    }

    suspend fun login(username: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.login(LoginRequest(username, password))
            jwtToken = resp.token
            resp.token
        }.recoverCatching { throw mapError(it) }
    }

    suspend fun search(
        query: String,
        year: Int? = null,
        languages: String = "ko",
        videoFile: File? = null,
        season: Int? = null,
        episode: Int? = null,
        movieId: String? = null,
        seriesId: String? = null,
        alternateTitle: String? = null
    ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalStateException("OpenSubtitles API 키가 없습니다."))
        runCatching {
            val hash = videoFile?.let { computeMovieHash(it) }
            val results = lookupSubtitles(api, query, languages, year, season, episode, movieId, seriesId, alternateTitle, hash)
            results.flatMap { item -> item.attributes.files.map { file ->
                val name = file.fileName?.takeIf { it.isNotBlank() }
                    ?: item.attributes.release
                    ?: item.attributes.featureDetails?.movieName
                    ?: "subtitle_${file.fileId}.srt"
                SubtitleTrack(
                    id = "os_${file.fileId}",
                    displayName = name,
                    language = when (item.attributes.language?.lowercase()) {
                        "ko" -> "한국어"
                        "en" -> "영어"
                        "ja" -> "일본어"
                        "zh-cn", "zh-tw", "zh" -> "중국어"
                        "es" -> "스페인어"
                        "fr" -> "프랑스어"
                        "de" -> "독일어"
                        else -> item.attributes.language?.uppercase() ?: "기타"
                    },
                    sourceLabel = "OpenSubtitles",
                    openSubtitlesFileId = file.fileId,
                    downloadCount = item.attributes.downloadCount
                )
            } }.distinctBy { it.openSubtitlesFileId }
        }.recoverCatching {
            if (it is kotlinx.coroutines.CancellationException) throw it
            throw mapError(it)
        }
    }

    suspend fun downloadSubtitle(fileId: Int, fallbackFilename: String): Result<SubtitleDownloadResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val meta = api.requestDownloadLink(DownloadSubtitleRequest(fileId))
                val bytes = downloadClient.newCall(Request.Builder().url(meta.link).get().build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("다운로드 실패 (HTTP ${r.code})")
                    r.body?.bytes() ?: throw IOException("빈 자막 파일")
                }
                val (saved, enc) = SubtitleProcessor.normalizeToUtf8SrtFile(
                    rawBytes = bytes,
                    originalFilename = meta.fileName ?: fallbackFilename,
                    outputDir = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "subtitle_").toFile()
                )
                SubtitleDownloadResult(saved, enc, meta.remaining)
            }.recoverCatching { throw mapError(it) }
        }

    private fun computeMovieHash(file: File): String? = runCatching {
        val chunk = 65536L
        if (!file.exists() || file.length() < 2 * chunk) return null
        var hash = file.length()
        RandomAccessFile(file, "r").use { raf ->
            fun sumChunk(offset: Long): Long {
                val bytes = ByteArray(chunk.toInt())
                raf.seek(offset)
                raf.readFully(bytes)
                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                var s = 0L
                while (buf.remaining() >= 8) s += buf.long
                return s
            }
            hash += sumChunk(0L)
            hash += sumChunk((file.length() - chunk).coerceAtLeast(0L))
        }
        String.format("%016x", hash)
    }.getOrNull()

    private fun mapError(t: Throwable): Throwable {
        if (t is HttpException) {
            val msg = when (t.code()) {
                401 -> "API 키 또는 OpenSubtitles 로그인 정보가 올바르지 않습니다. (401)"
                403 -> "OpenSubtitles가 앱의 검색 권한을 거부했습니다. (403)"
                406 -> "일일 다운로드 한도에 도달했습니다. 설정에서 계정 로그인을 확인하세요. (406)"
                429 -> "요청이 너무 많습니다. 잠시 후 다시 시도하세요. (429)"
                503 -> "OpenSubtitles 서버가 혼잡합니다. 잠시 후 다시 시도하세요. (503)"
                else -> "OpenSubtitles 오류 (HTTP ${t.code()})"
            }
            return IOException(msg, t)
        }
        return t
    }
}

private fun normalizeTitleKey(raw: String?): String =
    raw.orEmpty()
        .lowercase()
        .replace(Regex("[^a-z0-9가-힣]+"), " ")
        .trim()

internal suspend fun lookupSubtitles(
    api: OpenSubtitlesApi, query: String, languages: String, year: Int?, season: Int?, episode: Int?,
    movieId: String?, seriesId: String?, alternateTitle: String?, hash: String?
): List<SubtitleSearchItem> {
    val normalizedLangs = languages.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
    val allLanguagesRequested = normalizedLangs.isEmpty() || "all" in normalizedLangs
    val languageParam: String? = if (allLanguagesRequested) null else normalizedLangs.sorted().joinToString(",")
    val preferredLangs = if (allLanguagesRequested) setOf("ko", "en") else normalizedLangs.toSet()

    fun SubtitleSearchResponse.usable() = data.filter { it.attributes.files.isNotEmpty() }

    // 1. Direct TMDB ID lookup when available
    if (movieId != null || seriesId != null) {
        val byId = runCatching {
            api.searchSubtitles(
                languages = languageParam,
                movieId = movieId,
                seriesId = seriesId,
                seasonNumber = season,
                episodeNumber = episode
            ).usable()
        }.getOrDefault(emptyList())
        if (byId.isNotEmpty()) return byId

        // If user selected Korean only and exact movie has no Korean subs yet, check English/all for the same ID
        if (languageParam == "ko") {
            val byIdFallback = runCatching {
                api.searchSubtitles(
                    languages = "en",
                    movieId = movieId,
                    seriesId = seriesId,
                    seasonNumber = season,
                    episodeNumber = episode
                ).usable()
            }.getOrDefault(emptyList())
            if (byIdFallback.isNotEmpty()) return byIdFallback
        }
    }

    val titles = listOfNotNull(query, alternateTitle)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }

    val exactFeatureSubs = mutableListOf<SubtitleSearchItem>()

    // 2. Resolve exact-title features via OpenSubtitles Features API so new releases (e.g., 2026)
    //    are never buried by older high-download titles with partial keyword overlap.
    val primaryTitle = titles.firstOrNull()
    if (primaryTitle != null && season == null && episode == null) {
        val targetKey = normalizeTitleKey(primaryTitle)
        val features = runCatching {
            api.searchFeatures(query = primaryTitle, type = "movie", year = year).data
        }.getOrDefault(emptyList())
        val exactFeatures = features
            .filter { item ->
                val t1 = normalizeTitleKey(item.attributes.title)
                val t2 = normalizeTitleKey(item.attributes.originalTitle)
                t1 == targetKey || t2 == targetKey
            }
            .sortedWith(
                compareByDescending<FeatureSearchItem> { item ->
                    year != null && item.attributes.year?.toIntOrNull() == year
                }.thenByDescending { item ->
                    item.attributes.year?.toIntOrNull() ?: 0
                }
            )
            .take(3)

        for (feat in exactFeatures) {
            val tmdb = feat.attributes.tmdbId?.toString()
            val imdb = feat.attributes.imdbId?.toString()
            val fid = feat.id.takeIf { it.isNotBlank() }
            if (tmdb == null && imdb == null && fid == null) continue

            val found = runCatching {
                api.searchSubtitles(
                    languages = languageParam,
                    movieId = tmdb,
                    imdbId = if (tmdb == null) imdb else null,
                    featureId = if (tmdb == null && imdb == null) fid else null
                ).usable()
            }.getOrDefault(emptyList())
            exactFeatureSubs += found

            // If selected language (e.g. ko) has 0 subs on this exact movie, also pull English subs
            // for the exact movie so available subtitles on opensubtitles.com are still discoverable.
            if (found.isEmpty() && languageParam == "ko") {
                val enFallback = runCatching {
                    api.searchSubtitles(
                        languages = "en",
                        movieId = tmdb,
                        imdbId = if (tmdb == null) imdb else null,
                        featureId = if (tmdb == null && imdb == null) fid else null
                    ).usable()
                }.getOrDefault(emptyList())
                exactFeatureSubs += enFallback
            }
        }
    }

    // 3. Relevance-based title search (no download_count override burying new releases)
    val titleSubs = mutableListOf<SubtitleSearchItem>()
    for (title in titles) {
        val byTitle = runCatching {
            api.searchSubtitles(
                query = title,
                languages = languageParam,
                year = year,
                seasonNumber = season,
                episodeNumber = episode
            ).usable()
        }.getOrDefault(emptyList())
        if (byTitle.isNotEmpty()) {
            titleSubs += byTitle
            break
        }
        // Retry without year constraint if year filter produced 0 hits
        if (year != null) {
            val noYear = runCatching {
                api.searchSubtitles(
                    query = title,
                    languages = languageParam,
                    year = null,
                    seasonNumber = season,
                    episodeNumber = episode
                ).usable()
            }.getOrDefault(emptyList())
            if (noYear.isNotEmpty()) {
                titleSubs += noYear
                break
            }
        }
    }

    val combined = (exactFeatureSubs + titleSubs).distinctBy { it.attributes.files.firstOrNull()?.fileId ?: it.id }
    if (combined.isNotEmpty()) {
        val targetKey = normalizeTitleKey(primaryTitle)
        return combined.sortedWith(
            compareByDescending<SubtitleSearchItem> { item ->
                val rawMovie = item.attributes.featureDetails?.movieName.orEmpty()
                val stripped = rawMovie.replace(Regex("^\\d{4}\\s*-\\s*"), "")
                normalizeTitleKey(stripped) == targetKey
            }.thenByDescending { item ->
                val lang = item.attributes.language?.lowercase().orEmpty()
                lang in preferredLangs
            }.thenByDescending { item ->
                item.attributes.featureDetails?.year ?: 0
            }.thenByDescending { item ->
                item.attributes.downloadCount
            }
        )
    }

    return if (hash == null) emptyList() else api.searchSubtitles(
        languages = languageParam,
        movieHash = hash,
        hashMatch = "only",
        seasonNumber = season,
        episodeNumber = episode
    ).usable()
}
