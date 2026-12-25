package com.appsonlab.watchmongplayer.data.account

import com.appsonlab.watchmongplayer.BuildConfig
import com.appsonlab.watchmongplayer.domain.model.PlaybackRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
data class WatchmongLoginPayload(val email: String, val password: String)

@Serializable
data class WatchmongSyncPayload(
    val watchHistory: List<PlaybackRecord>,
    val watchLaterIds: List<String>
)

data class WatchmongSyncResult(
    val syncedAtMs: Long,
    val syncedCount: Int,
    val message: String
)

// 1. 프로필
@Serializable
data class WmProfileInfo(
    val nickname: String = "",
    val tier: String = "베이직", // 베이직 / 프리미엄
    val avatarUrl: String? = null,
    val badges: List<String> = emptyList()
)

// 2. 프리미엄
@Serializable
data class WmPremiumInfo(
    val isPremium: Boolean = false,
    val expiresAt: String = "",
    val remainingDays: Int = 0
)

// 3. 포인트
@Serializable
data class WmPointHistoryItem(
    val date: String = "",
    val category: String = "", // 출석 · 글 · 댓글 · 리뷰
    val description: String = "",
    val delta: Int = 0
)

@Serializable
data class WmPointsInfo(
    val balance: Int = 0,
    val recentHistory: List<WmPointHistoryItem> = emptyList()
)

// 4. 출석
@Serializable
data class WmAttendanceInfo(
    val checkedInToday: Boolean = false,
    val streakDays: Int = 0,
    val monthCount: Int = 0,
    val monthTotalDays: Int = 30
)

// 5. OTT 구독
@Serializable
data class WmOttSubscriptionItem(
    val platform: String = "",
    val planName: String = "",
    val monthlyCostKrw: Int = 0,
    val billingDay: Int = 1,
    val nextBillingDate: String = ""
)

// 6. OTT 파티
@Serializable
data class WmOttPartyItem(
    val role: String = "참여", // 참여 / 판매
    val platform: String = "",
    val monthlyFeeKrw: Int = 0,
    val status: String = "",
    val recruitingSummary: String = ""
)

// 7. 내 활동
@Serializable
data class WmActivityEntry(
    val id: String = "",
    val title: String = "",
    val date: String = "",
    val rating: String = "",
    val url: String = ""
)

@Serializable
data class WmMyActivityInfo(
    val postCount: Int = 0,
    val commentCount: Int = 0,
    val myReviews: List<WmActivityEntry> = emptyList(),
    val myPosts: List<WmActivityEntry> = emptyList()
)

// 8. 알림
@Serializable
data class WmNotificationInfo(
    val unreadMessages: Int = 0,
    val unreadAlerts: Int = 0
) {
    val totalUnread: Int get() = unreadMessages + unreadAlerts
}

@Serializable
data class WatchmongMyInfoResponse(
    val profile: WmProfileInfo = WmProfileInfo(),
    val premium: WmPremiumInfo = WmPremiumInfo(),
    val points: WmPointsInfo = WmPointsInfo(),
    val attendance: WmAttendanceInfo = WmAttendanceInfo(),
    val ottSubscriptions: List<WmOttSubscriptionItem> = emptyList(),
    val ottParties: List<WmOttPartyItem> = emptyList(),
    val activity: WmMyActivityInfo = WmMyActivityInfo(),
    val notifications: WmNotificationInfo = WmNotificationInfo()
) {
    val totalMonthlyOttCostKrw: Int get() = ottSubscriptions.sumOf { it.monthlyCostKrw }
}

@Serializable
data class WmPointRankRaw(
    val rank: Int = 0,
    val nickname: String = "",
    val points: Int = 0,
    val isAdmin: Boolean = false
)

data class WmPointRankEntry(
    val rank: Int,
    val maskedNickname: String,
    val points: Int
)

/**
 * Authenticates the user directly with their own watchmong.com account (never app key for personal data),
 * fetches the 8 personal info sections for the signed-in user only, and masks public point rankings
 * (first 3 chars + "**", excluding admins).
 */
class WatchmongAccountRepository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val cookieStore = java.util.concurrent.ConcurrentHashMap<String, List<okhttp3.Cookie>>()
    private val cookieJar = object : okhttp3.CookieJar {
        override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
            val prev = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
            cookies.forEach { prev[it.name] = it }
            cookieStore[url.host] = prev.values.toList()
        }
        override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = cookieStore[url.host].orEmpty()
    }
    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .followRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun login(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')
            val body = json.encodeToString(WatchmongLoginPayload.serializer(), WatchmongLoginPayload(email, password))
                .toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("$base/api/auth/login")
                .post(body)
                .header("Accept", "application/json")
                .header("User-Agent", BuildConfig.OPENSUBTITLES_USER_AGENT)
                .build()

            client.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "왓치몽 서버 인증에 실패했습니다 (HTTP ${resp.code})." }
                val result = parseAccountJson(resp.body?.string().orEmpty())
                val token = listOf("token", "access_token").firstNotNullOfOrNull { name ->
                    (result?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                }
                check(isServerToken(token)) { "왓치몽 서버에서 로그인 토큰을 받지 못했습니다." }
                requireNotNull(token)
            }
        }
    }

    fun clearSession() = cookieStore.clear()

    suspend fun fetchMyInfo(token: String): Result<WatchmongMyInfoResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')
            // 1) Try JSON account endpoints (api_player.php?action=me or /api/me)
            for (endpoint in listOf("$base/api_player.php?action=me", "$base/api/me")) {
                val parsed = runCatching {
                    val req = Request.Builder()
                        .url(endpoint)
                        .get()
                        .header("Authorization", "Bearer $token")
                        .header("Accept", "application/json")
                        .header("User-Agent", BuildConfig.OPENSUBTITLES_USER_AGENT)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) null
                        else {
                            val raw = resp.body?.string().orEmpty().trim()
                            if (raw.firstOrNull()?.code == 123) {
                                json.decodeFromString(WatchmongMyInfoResponse.serializer(), raw)
                            } else null
                        }
                    }
                }.getOrNull()
                if (parsed != null && parsed.profile.nickname.isNotBlank()) return@runCatching parsed
            }

            error("왓치몽 서버에서 계정 정보를 확인하지 못했습니다.")
        }
    }

    suspend fun fetchMaskedPointRanking(): Result<List<WmPointRankEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')
            val apiKey = BuildConfig.WATCHMONG_PLAYER_API_KEY.trim()
            if (apiKey.isBlank()) return@runCatching emptyList()
            val root = com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository
                .callPlayerApi(base, apiKey, "ranking") ?: return@runCatching emptyList()
            val arr = com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository.extractArray(root)
            arr.mapNotNull { el ->
                val obj = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val nick = (obj["nickname"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: (obj["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: (obj["user"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: return@mapNotNull null
                val isAdmin = ((obj["is_admin"] ?: obj["isAdmin"]) as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
                if (isAdminUser(nick, isAdmin)) return@mapNotNull null
                val pts = ((obj["points"] ?: obj["point"] ?: obj["score"]) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                nick to pts
            }.mapIndexed { idx, (nick, pts) ->
                val masked = if (nick.endsWith("**")) nick else maskRankingNickname(nick)
                WmPointRankEntry(rank = idx + 1, maskedNickname = masked, points = pts)
            }
        }
    }

    suspend fun syncRecords(
        token: String,
        records: List<PlaybackRecord>,
        watchLaterIds: Set<String>
    ): Result<WatchmongSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = BuildConfig.WATCHMONG_BASE_URL.trimEnd('/')
            val payload = WatchmongSyncPayload(
                records.map { it.copy(uri = "", originalFilename = "", sourceLabel = "") },
                watchLaterIds.toList()
            )
            val body = json.encodeToString(WatchmongSyncPayload.serializer(), payload)
                .toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("$base/api/sync/playback")
                .post(body)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "왓치몽 서버 동기화에 실패했습니다 (HTTP ${resp.code})." }
                if (resp.code != 204) {
                    val result = parseAccountJson(resp.body?.string().orEmpty())
                    check(listOf("success", "ok").any { (result?.get(it) as? JsonPrimitive)?.booleanOrNull == true }) {
                        "왓치몽 서버에서 동기화 완료 응답을 받지 못했습니다."
                    }
                }
            }
            WatchmongSyncResult(
                syncedAtMs = System.currentTimeMillis(),
                syncedCount = records.size,
                message = "왓치몽 계정과 시청 기록 ${records.size}건을 동기화했습니다."
            )
        }
    }

    private fun parseAccountJson(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    companion object {
        internal fun isServerToken(token: String?): Boolean = !token.isNullOrBlank() &&
            !token.startsWith("wm_local_") && !token.startsWith("wm_session_")

        /** Masks nickname for public point ranking: first 3 characters + "**". */
        fun maskRankingNickname(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "***"
            return trimmed.take(3) + "**"
        }

        /** Excludes admin accounts from public point rankings. */
        fun isAdminUser(nickname: String, isAdminFlag: Boolean): Boolean {
            if (isAdminFlag) return true
            val lower = nickname.trim().lowercase()
            return lower.contains("관리자") || lower == "admin" || lower == "administrator" || lower == "master"
        }
    }
}
