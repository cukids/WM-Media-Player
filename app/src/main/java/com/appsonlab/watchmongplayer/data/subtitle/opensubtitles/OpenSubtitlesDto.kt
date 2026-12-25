package com.appsonlab.watchmongplayer.data.subtitle.opensubtitles

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeatureSearchResponse(
    @SerialName("data") val data: List<FeatureSearchItem> = emptyList()
)

@Serializable
data class FeatureSearchItem(
    @SerialName("id") val id: String = "",
    @SerialName("attributes") val attributes: FeatureSearchAttributes = FeatureSearchAttributes()
)

@Serializable
data class FeatureSearchAttributes(
    @SerialName("title") val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("year") val year: String? = null,
    @SerialName("feature_type") val featureType: String? = null,
    @SerialName("tmdb_id") val tmdbId: Int? = null,
    @SerialName("imdb_id") val imdbId: Int? = null
)

@Serializable
data class SubtitleSearchResponse(
    @SerialName("data") val data: List<SubtitleSearchItem> = emptyList()
)

@Serializable
data class SubtitleSearchItem(
    @SerialName("id") val id: String = "",
    @SerialName("attributes") val attributes: SubtitleAttributes = SubtitleAttributes()
)

@Serializable
data class SubtitleAttributes(
    @SerialName("language") val language: String? = null,
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("release") val release: String? = null,
    @SerialName("feature_details") val featureDetails: FeatureDetails? = null,
    @SerialName("files") val files: List<SubtitleFileInfo> = emptyList()
)

@Serializable
data class FeatureDetails(
    @SerialName("movie_name") val movieName: String? = null,
    @SerialName("year") val year: Int? = null,
    @SerialName("tmdb_id") val tmdbId: Int? = null
)

@Serializable
data class SubtitleFileInfo(
    @SerialName("file_id") val fileId: Int,
    @SerialName("file_name") val fileName: String? = null
)

@Serializable
data class DownloadSubtitleRequest(
    @SerialName("file_id") val fileId: Int,
    @SerialName("sub_format") val subFormat: String = "srt"
)

@Serializable
data class DownloadSubtitleResponse(
    @SerialName("link") val link: String,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("remaining") val remaining: Int = 0,
    @SerialName("reset_time") val resetTime: String? = null
)

@Serializable
data class LoginRequest(
    @SerialName("username") val username: String,
    @SerialName("password") val password: String
)

@Serializable
data class LoginResponse(
    @SerialName("token") val token: String
)
