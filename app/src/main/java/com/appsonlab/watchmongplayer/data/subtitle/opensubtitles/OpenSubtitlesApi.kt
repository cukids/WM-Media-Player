package com.appsonlab.watchmongplayer.data.subtitle.opensubtitles

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface OpenSubtitlesApi {

    @GET("features")
    suspend fun searchFeatures(
        @Query("query") query: String,
        @Query("type") type: String? = null,
        @Query("year") year: Int? = null
    ): FeatureSearchResponse

    @GET("subtitles")
    suspend fun searchSubtitles(
        @Query("query") query: String? = null,
        @Query("year") year: Int? = null,
        @Query("languages") languages: String? = "ko,en",
        @Query("moviehash") movieHash: String? = null,
        @Query("season_number") seasonNumber: Int? = null,
        @Query("episode_number") episodeNumber: Int? = null,
        @Query("id") featureId: String? = null,
        @Query("imdb_id") imdbId: String? = null,
        @Query("tmdb_id") movieId: String? = null,
        @Query("parent_tmdb_id") seriesId: String? = null,
        @Query("moviehash_match") hashMatch: String? = null,
        @Query("ai_translated") aiTranslated: String = "include",
        @Query("machine_translated") machineTranslated: String = "include",
        @Query("hearing_impaired") hearingImpaired: String = "include",
        @Query("foreign_parts_only") foreignPartsOnly: String = "include",
        @Query("order_by") orderBy: String? = null,
        @Query("order_direction") orderDirection: String? = null
    ): SubtitleSearchResponse

    @POST("login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("download")
    suspend fun requestDownloadLink(@Body request: DownloadSubtitleRequest): DownloadSubtitleResponse
}
