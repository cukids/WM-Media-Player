package com.appsonlab.watchmongplayer.data.cast

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight local LAN HTTP/1.1 range-capable streaming proxy for casting
 * local files (content://, file://) and NAS files (SMB, FTP, FTPS, SFTP, WebDAV)
 * to Chromecast and DLNA/UPnP Smart TVs.
 */
@OptIn(UnstableApi::class)
class LocalCastMediaServer(
    private val dataSourceFactory: DataSource.Factory
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptExecutor: ExecutorService? = null
    private var clientExecutor: ExecutorService? = null

    @Volatile private var token: String = UUID.randomUUID().toString().replace("-", "")
    @Volatile private var currentUri: Uri? = null
    @Volatile private var currentMimeType: String = "video/mp4"
    @Volatile private var currentExtension: String = "mp4"
    @Volatile private var cachedTotalLength: Long = C.LENGTH_UNSET.toLong()

    fun startIfNeeded(): String? {
        val lanIp = findLanIpv4Address() ?: return null
        if (!running.get()) {
            val socket = ServerSocket(0)
            socket.reuseAddress = true
            serverSocket = socket
            running.set(true)
            acceptExecutor = Executors.newSingleThreadExecutor()
            clientExecutor = Executors.newCachedThreadPool()
            acceptExecutor?.execute { acceptLoop(socket) }
        }
        val port = serverSocket?.localPort ?: return null
        return "http://$lanIp:$port"
    }

    /**
     * Registers [mediaUri] and returns a LAN HTTP URL reachable by Chromecast / DLNA TVs.
     * For direct unauthenticated http(s) streams, returns the original URL directly unless [forceProxy] is true.
     */
    fun prepareStreamUrl(
        mediaUri: Uri,
        fileNameOrTitle: String,
        mimeType: String? = null,
        forceProxy: Boolean = false
    ): String? {
        val scheme = mediaUri.scheme?.lowercase(Locale.ROOT)
        val hasUserInfo = !mediaUri.userInfo.isNullOrBlank()
        if (!forceProxy && (scheme == "http" || scheme == "https") && !hasUserInfo) {
            return mediaUri.toString()
        }

        val base = startIfNeeded() ?: return null
        val ext = guessExtension(fileNameOrTitle, mediaUri)
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: guessMimeType(ext)
        token = UUID.randomUUID().toString().replace("-", "")
        currentUri = mediaUri
        currentExtension = ext
        currentMimeType = resolvedMime
        cachedTotalLength = probeLength(mediaUri)
        return "$base/$token/media.$ext"
    }

    fun currentMime(): String = currentMimeType

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptExecutor?.shutdownNow()
        acceptExecutor = null
        clientExecutor?.shutdownNow()
        clientExecutor = null
        currentUri = null
        cachedTotalLength = C.LENGTH_UNSET.toLong()
    }

    private fun probeLength(uri: Uri): Long {
        val ds = dataSourceFactory.createDataSource()
        return try {
            val len = ds.open(DataSpec(uri))
            if (len > 0L) len else C.LENGTH_UNSET.toLong()
        } catch (_: Throwable) {
            C.LENGTH_UNSET.toLong()
        } finally {
            runCatching { ds.close() }
        }
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running.get() && !socket.isClosed) {
            try {
                val client = socket.accept()
                clientExecutor?.execute { handleClient(client) }
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running.get()) break
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = BufferedOutputStream(sock.getOutputStream())

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.ROOT)
            val path = parts[1].substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            if (method == "OPTIONS") {
                writeStatusAndHeaders(output, "204 No Content", mapOf(
                    "Access-Control-Allow-Origin" to "*",
                    "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
                    "Access-Control-Allow-Headers" to "Range, Content-Type",
                    "Content-Length" to "0",
                    "Connection" to "close"
                ))
                output.flush()
                return
            }

            val targetUri = currentUri
            val expectedPrefix = "/$token/"
            if (targetUri == null || !path.startsWith(expectedPrefix) || (method != "GET" && method != "HEAD")) {
                writeStatusAndHeaders(output, "404 Not Found", mapOf(
                    "Content-Length" to "0",
                    "Connection" to "close"
                ))
                output.flush()
                return
            }

            val rangeHeader = headers["range"]
            val parsedRange = parseRangeHeader(rangeHeader)
            val dataSource = dataSourceFactory.createDataSource()
            try {
                val startOffset = parsedRange?.first ?: 0L
                val requestedLength = if (parsedRange != null && parsedRange.second != null) {
                    (parsedRange.second!! - startOffset + 1L).coerceAtLeast(1L)
                } else {
                    C.LENGTH_UNSET.toLong()
                }

                val spec = DataSpec.Builder()
                    .setUri(targetUri)
                    .setPosition(startOffset)
                    .setLength(requestedLength)
                    .build()

                val openedLength = dataSource.open(spec)
                val totalLength = when {
                    cachedTotalLength > 0L -> cachedTotalLength
                    startOffset == 0L && openedLength > 0L -> {
                        cachedTotalLength = openedLength
                        openedLength
                    }
                    else -> C.LENGTH_UNSET.toLong()
                }

                val isPartial = parsedRange != null
                val contentLength = when {
                    openedLength > 0L -> openedLength
                    totalLength > 0L && isPartial -> {
                        val end = (parsedRange?.second ?: (totalLength - 1L)).coerceAtMost(totalLength - 1L)
                        (end - startOffset + 1L).coerceAtLeast(0L)
                    }
                    totalLength > 0L -> totalLength
                    else -> C.LENGTH_UNSET.toLong()
                }

                val respHeaders = linkedMapOf(
                    "Content-Type" to currentMimeType,
                    "Accept-Ranges" to "bytes",
                    "Access-Control-Allow-Origin" to "*",
                    "transferMode.dlna.org" to "Streaming",
                    "contentFeatures.dlna.org" to "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000",
                    "Connection" to "close"
                )
                if (contentLength >= 0L) {
                    respHeaders["Content-Length"] = contentLength.toString()
                }
                if (isPartial && totalLength > 0L) {
                    val endByte = if (contentLength > 0L) {
                        (startOffset + contentLength - 1L).coerceAtMost(totalLength - 1L)
                    } else {
                        totalLength - 1L
                    }
                    respHeaders["Content-Range"] = "bytes $startOffset-$endByte/$totalLength"
                }

                writeStatusAndHeaders(
                    output,
                    if (isPartial) "206 Partial Content" else "200 OK",
                    respHeaders
                )
                output.flush()

                if (method == "GET") {
                    val buffer = ByteArray(64 * 1024)
                    var remaining = contentLength
                    while (running.get()) {
                        val toRead = if (remaining >= 0L) {
                            minOf(buffer.size.toLong(), remaining).toInt()
                        } else {
                            buffer.size
                        }
                        if (toRead <= 0) break
                        val read = dataSource.read(buffer, 0, toRead)
                        if (read == C.RESULT_END_OF_INPUT || read < 0) break
                        output.write(buffer, 0, read)
                        if (remaining >= 0L) remaining -= read
                    }
                    output.flush()
                }
            } catch (_: Throwable) {
                // Client disconnected or seek cancelled; close cleanly.
            } finally {
                runCatching { dataSource.close() }
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun writeStatusAndHeaders(
        output: BufferedOutputStream,
        status: String,
        headers: Map<String, String>
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append("\r\n")
        for ((k, v) in headers) {
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    private fun parseRangeHeader(header: String?): Pair<Long, Long?>? {
        if (header.isNullOrBlank() || !header.startsWith("bytes=")) return null
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val start = spec.substring(0, dash).trim().toLongOrNull() ?: return null
        val end = spec.substring(dash + 1).trim().toLongOrNull()
        return start.coerceAtLeast(0L) to end
    }

    companion object {
        fun findLanIpv4Address(): String? {
            return runCatching {
                val candidates = mutableListOf<Pair<Int, String>>()
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (ni in interfaces) {
                    if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                    val name = ni.name.lowercase(Locale.ROOT)
                    val priority = when {
                        name.startsWith("wlan") -> 0
                        name.startsWith("eth") -> 1
                        name.startsWith("ap") || name.startsWith("swlan") -> 2
                        else -> 3
                    }
                    for (addr in ni.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            addr.hostAddress?.let { candidates += priority to it }
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }

        fun guessExtension(fileNameOrTitle: String, uri: Uri): String {
            val fromPath = (uri.lastPathSegment ?: fileNameOrTitle)
                .substringBefore('?')
                .substringAfterLast('.', "")
                .lowercase(Locale.ROOT)
            return when (fromPath) {
                "mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "m3u8", "mp3", "flac", "aac", "m4a", "wav", "ogg" -> fromPath
                else -> "mp4"
            }
        }

        fun guessMimeType(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            "m3u8" -> "application/x-mpegURL"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "aac", "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            else -> "video/mp4"
        }
    }
}
