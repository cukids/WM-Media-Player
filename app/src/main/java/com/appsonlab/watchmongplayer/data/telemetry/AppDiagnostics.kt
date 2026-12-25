package com.appsonlab.watchmongplayer.data.telemetry

import android.content.Context
import android.os.Build
import com.appsonlab.watchmongplayer.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@Serializable
private data class TelemetryApiResponse(
    @SerialName("ok") val ok: Boolean = false,
    @SerialName("saved") val saved: Int = 0
)

data class TelemetryFlushResult(
    val ok: Boolean,
    val saved: Int = 0,
    val message: String
)

/**
 * Local diagnostic logger (always on) + opt-in self-hosted telemetry client (watchmong.com).
 *
 * Privacy rules:
 * - Never accepts or transmits file titles, folder paths, server hosts, credentials, or internal IPs.
 * - All string fields pass through an allowlist + regex sanitizer.
 * - Server transmission runs ONLY when telemetryEnabled == true.
 */
object AppDiagnostics {
    private const val ENDPOINT = "https://watchmong.com/api_telemetry.php"
    private const val LOCAL_LOG_NAME = "app_diagnostics.log"
    private const val QUEUE_FILE_NAME = "telemetry_queue.jsonl"
    private const val MAX_LOCAL_LOG_BYTES = 512 * 1024
    private const val TRIM_LOCAL_LOG_BYTES = 320 * 1024
    private const val MAX_SHARE_CHARS = 36_000
    private const val MAX_BATCH_EVENTS = 200
    private const val MAX_PAYLOAD_BYTES = 240 * 1024 // Safely below 256 KB server limit
    private const val MAX_QUEUE_LINES = 600
    private const val AUTO_FLUSH_INTERVAL_MS = 30_000L

    private val initialized = AtomicBoolean(false)
    private val flushing = AtomicBoolean(false)
    private val lastFlushMs = AtomicLong(0L)
    @Volatile private var telemetryEnabled = false
    @Volatile private var appContext: Context? = null
    @Volatile private var lastSendSummary: String = ""

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val ipv4Regex = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b""")
    private val ipv6Regex = Regex("""\b[0-9a-fA-F]{0,4}(?::[0-9a-fA-F]{0,4}){2,7}\b""")
    private val urlRegex = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://\S+""")
    private val pathRegex = Regex("""(?:/[\w.\-%+]+){2,}""")
    private val emailRegex = Regex("""[\w.%+-]+@[\w.-]+\.[a-zA-Z]{2,}""")
    private val allowedEventTypes = setOf(
        "app_launch",
        "playback_start",
        "playback_error",
        "codec_detect",
        "hdr_detect",
        "network_error"
    )
    private val allowedFieldKeys = setOf(
        "error_code",
        "codec",
        "audio_codec",
        "resolution",
        "hdr",
        "protocol",
        "source_type",
        "stage",
        "display_supported",
        "ai_upscaler",
        "decoder"
    )

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized.compareAndSet(false, true)) {
            installCrashHook()
            recordEvent("app_launch")
        }
    }

    fun setTelemetryEnabled(enabled: Boolean) {
        val changed = telemetryEnabled != enabled
        telemetryEnabled = enabled
        appendLocalLine("INFO", "telemetry_toggle enabled=$enabled")
        if (enabled && changed) {
            flushAsync(force = true)
        }
    }

    fun isTelemetryEnabled(): Boolean = telemetryEnabled

    fun pendingQueueCount(): Int {
        val file = queueFile() ?: return 0
        return synchronized(lock) {
            if (!file.exists()) 0
            else runCatching { file.readLines().count { it.isNotBlank() } }.getOrDefault(0)
        }
    }

    fun lastSendStatus(): String = lastSendSummary

    fun recordEvent(
        type: String,
        fields: Map<String, String?> = emptyMap(),
        flushImmediately: Boolean = false
    ) {
        if (type !in allowedEventTypes) return
        val ts = isoTimestampNow()
        val safeFields = linkedMapOf<String, String>()
        for ((k, v) in fields) {
            if (k !in allowedFieldKeys || v.isNullOrBlank()) continue
            val clean = sanitizeToken(v)
            if (clean.isNotEmpty()) safeFields[k] = clean
        }

        // 1. Always record to local diagnostic log
        val detail = safeFields.entries.joinToString(" ") { "${it.key}=${it.value}" }
        val level = if (type.endsWith("_error")) "ERROR" else "INFO"
        appendLocalLine(level, if (detail.isBlank()) type else "$type $detail", ts)

        // 2. Queue for self-hosted telemetry ONLY when toggle is ON
        if (!telemetryEnabled) return

        val eventObj = buildJsonObject {
            put("type", type)
            put("ts", ts)
            for ((k, v) in safeFields) {
                put(k, v)
            }
        }
        enqueueTelemetryEvent(json.encodeToString(JsonObject.serializer(), eventObj))

        val now = System.currentTimeMillis()
        val shouldFlush = flushImmediately ||
            type == "playback_error" ||
            type == "network_error" ||
            pendingQueueCount() >= 15 ||
            (now - lastFlushMs.get() >= AUTO_FLUSH_INTERVAL_MS)
        if (shouldFlush) {
            flushAsync(force = flushImmediately)
        }
    }

    fun recordPlaybackStart(
        sourceType: String,
        aiUpscaler: Boolean
    ) {
        recordEvent(
            type = "playback_start",
            fields = mapOf(
                "source_type" to sourceType.lowercase(Locale.US),
                "ai_upscaler" to aiUpscaler.toString()
            )
        )
    }

    fun recordCodecDetect(
        videoCodec: String?,
        audioCodec: String?,
        resolution: String?,
        hdr: String?
    ) {
        recordEvent(
            type = "codec_detect",
            fields = mapOf(
                "codec" to videoCodec,
                "audio_codec" to audioCodec,
                "resolution" to resolution,
                "hdr" to hdr
            )
        )
    }

    fun recordHdrDetect(
        hdr: String,
        displaySupported: Boolean,
        videoCodec: String?,
        resolution: String?
    ) {
        recordEvent(
            type = "hdr_detect",
            fields = mapOf(
                "hdr" to hdr,
                "display_supported" to displaySupported.toString(),
                "codec" to videoCodec,
                "resolution" to resolution
            )
        )
    }

    fun recordPlaybackError(
        errorCode: String,
        videoCodec: String?,
        audioCodec: String?,
        resolution: String?,
        hdr: String?,
        sourceType: String?
    ) {
        recordEvent(
            type = "playback_error",
            fields = mapOf(
                "error_code" to errorCode,
                "codec" to videoCodec,
                "audio_codec" to audioCodec,
                "resolution" to resolution,
                "hdr" to hdr,
                "source_type" to sourceType
            ),
            flushImmediately = true
        )
    }

    fun recordNetworkError(
        protocol: String,
        stage: String,
        throwable: Throwable
    ) {
        recordEvent(
            type = "network_error",
            fields = mapOf(
                "protocol" to protocol.lowercase(Locale.US),
                "stage" to stage.lowercase(Locale.US),
                "error_code" to classifyNetworkError(throwable)
            ),
            flushImmediately = true
        )
    }

    fun readLocalLog(maxChars: Int = MAX_SHARE_CHARS): String {
        val file = localLogFile() ?: return "진단 로그가 아직 없습니다."
        return synchronized(lock) {
            if (!file.exists() || file.length() == 0L) return "진단 로그가 아직 없습니다."
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            if (text.length <= maxChars) text else "...(이전 로그 생략)\n" + text.takeLast(maxChars)
        }
    }

    fun buildShareableReport(): String {
        val header = buildString {
            appendLine("=== WM Media Player 진단 로그 ===")
            appendLine("app_version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("platform: android")
            appendLine("device_model: ${Build.MODEL}")
            appendLine("os_version: ${Build.VERSION.RELEASE}")
            appendLine("generated_at: ${isoTimestampNow()}")
            appendLine("server_telemetry: ${if (telemetryEnabled) "ON" else "OFF"}")
            appendLine("---------------------------------")
        }
        return header + readLocalLog(MAX_SHARE_CHARS - header.length)
    }

    fun clearLocalLog() {
        val file = localLogFile() ?: return
        synchronized(lock) {
            runCatching { file.writeText("", Charsets.UTF_8) }
        }
    }

    fun flushAsync(force: Boolean = false) {
        if (!telemetryEnabled) return
        scope.launch {
            flushNow(force)
        }
    }

    suspend fun flushNow(force: Boolean = true): TelemetryFlushResult = withContext(Dispatchers.IO) {
        if (!telemetryEnabled) {
            return@withContext TelemetryFlushResult(false, 0, "서버 로그 전송이 꺼져 있습니다.")
        }
        val apiKey = BuildConfig.WATCHMONG_PLAYER_API_KEY.trim()
        if (apiKey.isBlank()) {
            lastSendSummary = "API 키 없음"
            return@withContext TelemetryFlushResult(false, 0, "API 키가 설정되지 않았습니다.")
        }
        if (!flushing.compareAndSet(false, true)) {
            return@withContext TelemetryFlushResult(false, 0, "이미 전송 중입니다.")
        }
        try {
            val file = queueFile() ?: return@withContext TelemetryFlushResult(false, 0, "로그 큐를 열 수 없습니다.")
            val allLines = synchronized(lock) {
                if (!file.exists()) emptyList()
                else runCatching { file.readLines(Charsets.UTF_8).filter { it.isNotBlank() } }.getOrDefault(emptyList())
            }
            if (allLines.isEmpty()) {
                return@withContext TelemetryFlushResult(true, 0, "전송할 대기 로그가 없습니다.")
            }

            // Build batch respecting MAX_BATCH_EVENTS (200) and MAX_PAYLOAD_BYTES (< 256KB)
            val parsedBatch = mutableListOf<JsonObject>()
            var consumedCount = 0
            var estimatedBytes = 256 // envelope overhead
            for (line in allLines) {
                if (parsedBatch.size >= MAX_BATCH_EVENTS) break
                val lineBytes = line.toByteArray(Charsets.UTF_8).size + 2
                if (parsedBatch.isNotEmpty() && estimatedBytes + lineBytes > MAX_PAYLOAD_BYTES) break
                val obj = runCatching { json.decodeFromString(JsonObject.serializer(), line) }.getOrNull()
                consumedCount++
                if (obj != null) {
                    parsedBatch.add(obj)
                    estimatedBytes += lineBytes
                }
            }

            if (parsedBatch.isEmpty()) {
                synchronized(lock) {
                    val remaining = allLines.drop(consumedCount)
                    runCatching { file.writeText(remaining.joinToString("\n") + if (remaining.isNotEmpty()) "\n" else "", Charsets.UTF_8) }
                }
                return@withContext TelemetryFlushResult(true, 0, "전송할 유효 로그가 없습니다.")
            }

            val payloadObj = buildJsonObject {
                put("app_version", BuildConfig.VERSION_NAME)
                put("platform", "android")
                put("device_model", Build.MODEL.orEmpty())
                put("os_version", Build.VERSION.RELEASE.orEmpty())
                put("events", buildJsonArray { parsedBatch.forEach { add(it) } })
            }
            val payloadStr = json.encodeToString(JsonObject.serializer(), payloadObj)
            val request = Request.Builder()
                .url(ENDPOINT)
                .header("X-Api-Key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(payloadStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            if (!request.url.isHttps || request.url.host != "watchmong.com") {
                return@withContext TelemetryFlushResult(false, 0, "허용되지 않은 전송 주소입니다.")
            }

            lastFlushMs.set(System.currentTimeMillis())
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = "전송 실패 (HTTP ${resp.code})"
                    lastSendSummary = msg
                    appendLocalLine("WARN", "telemetry_flush_failed http=${resp.code}")
                    return@withContext TelemetryFlushResult(false, 0, msg)
                }
                val parsedResp = runCatching { json.decodeFromString(TelemetryApiResponse.serializer(), body) }.getOrNull()
                if (parsedResp?.ok == true) {
                    synchronized(lock) {
                        val current = if (file.exists()) runCatching { file.readLines(Charsets.UTF_8).filter { it.isNotBlank() } }.getOrDefault(emptyList()) else emptyList()
                        val remaining = current.drop(consumedCount.coerceAtMost(current.size))
                        runCatching { file.writeText(remaining.joinToString("\n") + if (remaining.isNotEmpty()) "\n" else "", Charsets.UTF_8) }
                    }
                    val saved = parsedResp.saved
                    lastSendSummary = "${saved}건 전송 완료"
                    appendLocalLine("INFO", "telemetry_flushed saved=$saved")
                    return@withContext TelemetryFlushResult(true, saved, "${saved}건 전송 완료")
                } else {
                    val msg = "서버 응답 오류"
                    lastSendSummary = msg
                    appendLocalLine("WARN", "telemetry_flush_invalid_response")
                    return@withContext TelemetryFlushResult(false, 0, msg)
                }
            }
        } catch (e: Exception) {
            val code = classifyNetworkError(e)
            lastSendSummary = "전송 오류 ($code)"
            appendLocalLine("WARN", "telemetry_flush_error code=$code")
            TelemetryFlushResult(false, 0, "전송 오류 ($code)")
        } finally {
            flushing.set(false)
        }
    }

    private fun installCrashHook() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val cls = throwable.javaClass.simpleName
                val topFrames = throwable.stackTrace.take(5).joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
                appendLocalLine("CRASH", "thread=${sanitizeToken(thread.name)} ex=$cls frames=$topFrames")
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun enqueueTelemetryEvent(line: String) {
        val file = queueFile() ?: return
        synchronized(lock) {
            runCatching {
                file.appendText(line + "\n", Charsets.UTF_8)
                val lines = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
                if (lines.size > MAX_QUEUE_LINES) {
                    val trimmed = lines.takeLast(MAX_QUEUE_LINES)
                    file.writeText(trimmed.joinToString("\n") + "\n", Charsets.UTF_8)
                }
            }
        }
    }

    private fun appendLocalLine(level: String, message: String, ts: String = isoTimestampNow()) {
        val file = localLogFile() ?: return
        val safeMsg = sanitizeFreeText(message)
        val line = "[$ts] [$level] $safeMsg\n"
        synchronized(lock) {
            runCatching {
                file.appendText(line, Charsets.UTF_8)
                if (file.length() > MAX_LOCAL_LOG_BYTES) {
                    val text = file.readText(Charsets.UTF_8)
                    val trimmed = text.takeLast(TRIM_LOCAL_LOG_BYTES).substringAfter('\n', text.takeLast(TRIM_LOCAL_LOG_BYTES))
                    file.writeText(trimmed, Charsets.UTF_8)
                }
            }
        }
    }

    private fun localLogFile(): File? = appContext?.filesDir?.let { File(it, LOCAL_LOG_NAME) }
    private fun queueFile(): File? = appContext?.filesDir?.let { File(it, QUEUE_FILE_NAME) }

    private fun isoTimestampNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        fmt.timeZone = TimeZone.getDefault()
        return fmt.format(Date())
    }

    private fun sanitizeToken(raw: String): String {
        val cleaned = sanitizeFreeText(raw)
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
        return cleaned.take(64)
    }

    private fun sanitizeFreeText(raw: String): String =
        raw.replace(urlRegex, "[url]")
            .replace(emailRegex, "[email]")
            .replace(ipv4Regex, "[ip]")
            .replace(ipv6Regex, "[ip]")
            .replace(pathRegex, "[path]")

    internal fun classifyNetworkError(t: Throwable): String {
        val msg = (t.message.orEmpty() + " " + t.cause?.message.orEmpty()).lowercase(Locale.US)
        return when {
            msg.contains("logon_failure") || msg.contains("access_denied") || msg.contains("auth") || msg.contains("530") || msg.contains("401") || msg.contains("403") -> "auth_failed"
            msg.contains("bad_network_name") || msg.contains("404") || msg.contains("no such file") -> "not_found"
            msg.contains("timeout") || msg.contains("timed out") -> "timeout"
            msg.contains("refused") || msg.contains("unreachable") || msg.contains("reset") || msg.contains("abort") -> "connection_failed"
            msg.contains("ssl") || msg.contains("tls") || msg.contains("cert") || msg.contains("handshake") -> "tls_error"
            msg.contains("unknownhost") || msg.contains("dns") -> "dns_error"
            else -> t.javaClass.simpleName.lowercase(Locale.US).take(40).ifBlank { "io_error" }
        }
    }
}
