package com.appsonlab.watchmongplayer.domain.model

import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import kotlinx.serialization.Serializable

@Serializable
data class PlaybackLabSettings(
    val hdr: Boolean = true,
    val spherical: Boolean = false,
    val liquidGlass: Boolean = false,
    val audioBoost: Boolean = false,
    val audioNormalize: Boolean = false,
    val playbackOverlay: Boolean = false,
    val moments: Boolean = false,
    val ambientMode: Boolean = false,
    val aiUpscaler: Boolean = false,
    val aiUpscalerStrength: Int = 1,
    val telemetryEnabled: Boolean = false
)

@Serializable
enum class NetworkProtocol(val label: String, val defaultPort: Int) {
    SMB("SMB (NAS · PC)", 445),
    FTP("FTP", 21),
    FTPS("FTPS (보안 FTP)", 21),
    SFTP("SFTP (SSH)", 22),
    WEBDAV("WebDAV (HTTP)", 5005),
    WEBDAVS("WebDAVS (HTTPS)", 5006),
    UPNP_DLNA("UPnP / DLNA", 1900),
    URL_STREAM("직접 URL 스트림", 443)
}

@Serializable
enum class MediaSourceType {
    LOCAL,
    NETWORK
}

@Serializable
enum class SmbVersionPreference(val label: String) {
    AUTO("자동 (SMB2/3)"),
    SMB2("SMB 2.x"),
    SMB3("SMB 3.x")
}

@Serializable
enum class BufferProfile(val label: String, val minBufferMs: Int, val maxBufferMs: Int) {
    LOW("낮음 (15초)", 5_000, 15_000),
    NORMAL("보통 (30초)", 15_000, 30_000),
    HIGH("높음 (60초)", 25_000, 60_000)
}

@Serializable
data class SavedNetworkSource(
    val id: String,
    val name: String,
    val protocol: NetworkProtocol = NetworkProtocol.SMB,
    val host: String,
    val port: Int = 445,
    val shareOrPath: String = "",
    val username: String = "",
    val password: String = "",
    val smbVersion: SmbVersionPreference = SmbVersionPreference.AUTO,
    val ftpPassiveMode: Boolean = true,
    val ftpEncoding: String = "UTF-8",
    val sftpHostKeyFingerprint: String = ""
)

data class RemoteBrowserEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val streamUri: String? = null
)

internal fun SavedNetworkSource.sameRegisteredFolder(other: SavedNetworkSource): Boolean {
    if (protocol != other.protocol || !host.equals(other.host, ignoreCase = true) ||
        port != other.port || username != other.username) return false
    fun normalized(path: String) = if (protocol == NetworkProtocol.SMB) path.trim().replace('\\', '/').trim('/')
        else path.trim().trimEnd('/')
    return normalized(shareOrPath).equals(normalized(other.shareOrPath), ignoreCase = protocol == NetworkProtocol.SMB)
}

@Serializable
data class WatchmongCredit(
    val name: String,
    val role: String,
    val photo: String? = null,
    val url: String? = null,
    val character: String = ""
)

@Serializable
data class WatchmongMetadata(
    val queryKey: String,
    val title: String,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val synopsis: String = "",
    val director: String = "",
    val cast: String = "",
    val rating: String = "",
    val ottSummary: String = "",
    val watchmongUrl: String = "",
    val genres: List<String> = emptyList(),
    val creditsLoaded: Boolean = false,
    val people: List<WatchmongCredit> = emptyList(),
    val peopleLoaded: Boolean = false
)

@Serializable
data class PlaybackRecord(
    val mediaId: String,
    val title: String,
    val originalFilename: String,
    val uri: String,
    val sourceType: MediaSourceType,
    val sourceLabel: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedAtMs: Long
) {
    val progressPercent: Int
        get() = if (durationMs > 0L) ((positionMs * 100L) / durationMs).toInt().coerceIn(0, 100) else 0

    val isCompleted: Boolean
        get() = progressPercent >= 90
}

data class LocalVideoFolder(
    val bucketId: String,
    val name: String,
    val videoCount: Int
)

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val originalFilename: String,
    val year: Int? = null,
    val mediaType: String = "영화",
    val season: Int? = null,
    val episode: Int? = null,
    val uri: String,
    val localFilePath: String? = null,
    val folderBucketId: String? = null,
    val folderLabel: String = "",
    val networkSourceId: String? = null,
    val networkRemotePath: String? = null,
    val sourceType: MediaSourceType,
    val sourceLabel: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val lastWatchedAtMs: Long? = null,
    val isInWatchLater: Boolean = false,
    val metadata: WatchmongMetadata? = null,
    val localDocumentParentId: String? = null
) {
    val progressPercent: Int
        get() = if (durationMs > 0L) ((positionMs * 100L) / durationMs).toInt().coerceIn(0, 100) else 0

    val isCompleted: Boolean
        get() = progressPercent >= 90

    val displayTitle: String
        get() = title.ifBlank { originalFilename }

    val libraryTitle: String
        get() = metadata?.title?.takeIf { it.isNotBlank() }
            ?: FilenameParser.parse(originalFilename).cleanTitle.ifBlank { displayTitle }

    val posterAccentColor: Long
        get() {
            val palette = listOf(0xFF6B3A2A, 0xFF2C4A63, 0xFF3A4A35, 0xFF54432C, 0xFF4A2F3D, 0xFF37455C)
            return palette[(id.hashCode() and 0x7FFFFFFF) % palette.size]
        }
}

@Serializable
data class SubtitleTrack(
    val id: String,
    val displayName: String,
    val language: String,
    val sourceLabel: String,
    val localFilePath: String? = null,
    val networkSourceId: String? = null,
    val networkRemotePath: String? = null,
    val openSubtitlesFileId: Int? = null,
    val downloadCount: Int = 0,
    val isApplied: Boolean = false,
    val localDocumentUri: String? = null
)

@Serializable
data class StoredSubtitle(
    val track: SubtitleTrack,
    val fileName: String,
    val encoding: String
)

@Serializable
enum class AppThemeMode(val label: String, val template: String? = null, val isLight: Boolean = false) {
    DARK("다크모드"),
    LIGHT("화이트모드", isLight = true),
    CINEMA("시네마 다크", "cinema"),
    GALLERY("포스터 갤러리", "gallery"),
    AIRY("라이트 에어리", "airy", isLight = true),
    MINIMAL("미니멀 리스트", "minimal"),
    CHRISTMAS("크리스마스", "christmas"),
    LIQUID_GLASS("리퀴드 글래스", "liquid_glass"),
    MIDNIGHT_NAVY("미드나잇 네이비", "midnight_navy"),
    FOREST("포레스트", "forest"),
    MONOCHROME("모노크롬", "monochrome"),
    SUNSET_AMBER("선셋 앰버", "sunset_amber"),
    WARM_SAND("샌드 라이트", "warm_sand", isLight = true),
    MIST_LAVENDER("미스트 라벤더", "mist_lavender", isLight = true),
    ICE_MINT("아이스 민트", "ice_mint", isLight = true),
    BURGUNDY_ROSE("버건디 로즈", "burgundy_rose")
}

@Serializable
enum class DecoderMode(val label: String) {
    AUTO("자동"),
    HARDWARE("하드웨어"),
    SOFTWARE("소프트웨어")
}

@Serializable
data class VideoDecoderSettings(
    val h264: DecoderMode = DecoderMode.AUTO,
    val hevc: DecoderMode = DecoderMode.HARDWARE,
    val av1: DecoderMode = DecoderMode.AUTO,
    val vp9: DecoderMode = DecoderMode.HARDWARE
)

@Serializable
data class AudioPassthroughSettings(
    val hdmiAc3: Boolean = false,
    val hdmiEac3: Boolean = false,
    val hdmiTrueHd: Boolean = false,
    val hdmiAtmos: Boolean = false,
    val hdmiDts: Boolean = false,
    val castAc3: Boolean = false,
    val castEac3: Boolean = false,
    val rendererLabel: String = "AudioTrack"
)

@Serializable
data class WatchmongFeedCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String = "",
    val url: String,
    val imageUrl: String? = null,
    val accentColorHex: Long = 0xFF2C4A63,
    val workId: String = "",
    val mediaType: String = "movie",
    val overview: String = "",
    val rating: String = "",
    val originalTitle: String = "",
    val releaseYear: Int? = null
)

enum class WatchmongMenuType(val key: String, val label: String, val isBoard: Boolean = false) {
    BOXOFFICE("boxoffice", "박스오피스"),
    WEEKLY_NEW("weekly_new", "🆕 이번 주 신작"),
    COMMUNITY_LATEST("community_latest", "💬 커뮤니티 최신글", true),
    MOVIE_OTT("movie_ott", "🎬 영화 OTT"),
    TRENDING_MOVIES("trending_movies", "🔥 실시간 트렌딩 영화"),
    TRENDING_TV("trending_tv", "📺 실시간 트렌딩 TV"),
    NOW_PLAYING("now_playing", "🎬 현재 상영작"),
    UPCOMING("upcoming", "📅 개봉 예정"),
    TOP_RATED_TV("top_rated_tv", "🏆 최고 평점 TV"),
    KR_DRAMA("kr_drama", "🇰🇷 한국 인기 예능/드라마"),
    OTT_PLATFORM_POPULAR("ott_platform_popular", "📡 OTT 플랫폼별 인기"),
    MEMBER_REVIEWS("member_reviews", "⭐ 회원리뷰", true),
    NOTICE("notice", "📢 공지사항", true),
    GREETING("greeting", "👋 가입인사", true),
    FREE_BOARD("free_board", "💬 자유게시판", true),
    GALLERY("gallery", "🖼️ 갤러리", true),
    QNA("qna", "❓ 질문답변", true),
    POINT_RANKING("point_ranking", "포인트 랭킹", true),
    POINT_SHOP("point_shop", "포인트샵", true);

    companion object {
        val DEFAULT_ENABLED_KEYS: Set<String> = setOf(
            BOXOFFICE.key,
            WEEKLY_NEW.key,
            COMMUNITY_LATEST.key,
            MOVIE_OTT.key,
            TRENDING_MOVIES.key,
            TRENDING_TV.key
        )
        const val MIN_VISIBLE_MENUS: Int = 4

        fun availableMenus(playRelease: Boolean): List<WatchmongMenuType> =
            if (playRelease) entries.filterNot { it.isBoard } else entries

        fun resolveVisibleMenus(enabledKeys: Set<String>, playRelease: Boolean = false): List<WatchmongMenuType> {
            val available = availableMenus(playRelease)
            val selected = available.filter { it.key in enabledKeys }.toMutableList()
            if (selected.size < MIN_VISIBLE_MENUS) {
                for (fallback in available) {
                    if (fallback !in selected) selected.add(fallback)
                    if (selected.size >= MIN_VISIBLE_MENUS) break
                }
            }
            return selected
        }
    }
}

enum class LibraryViewMode(val label: String) {
    GRID("썸네일"),
    LIST("리스트")
}

enum class SubtitleSize(val label: String, val textSizeSp: Float) {
    SMALL("작게", 15f),
    MEDIUM("보통", 20f),
    LARGE("크게", 26f)
}

enum class SubtitleColor(val label: String, val argb: Int?) {
    ORIGINAL("원본", null), WHITE("흰색", 0xFFFFFFFF.toInt()), YELLOW("노랑", 0xFFFFE14A.toInt()),
    CYAN("하늘", 0xFF73DEFF.toInt()), GREEN("연두", 0xFFA4EF82.toInt()), PINK("분홍", 0xFFFFA8C5.toInt())
}

enum class SubtitleBackground(val label: String) {
    TRANSLUCENT("반투명"),
    NONE("없음"),
    BLACK("검정")
}

internal val playbackSpeeds = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)

enum class VideoResizeOption(val label: String) {
    FIT("비율 맞춤"),
    ZOOM("꽉 차게"),
    FILL("화면 채움")
}

data class SubtitleStyleState(
    val enabled: Boolean = true,
    val size: SubtitleSize = SubtitleSize.MEDIUM,
    val background: SubtitleBackground = SubtitleBackground.TRANSLUCENT,
    val syncOffsetMs: Long = 0L,
    val encodingLabel: String = "자동 감지 (UTF-8 · CP949)",
    val color: SubtitleColor = SubtitleColor.ORIGINAL
)
