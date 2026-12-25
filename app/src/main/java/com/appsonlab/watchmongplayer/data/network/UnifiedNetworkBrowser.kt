package com.appsonlab.watchmongplayer.data.network

import android.net.Uri
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.model.SmbVersionPreference
import com.appsonlab.watchmongplayer.domain.model.SubtitleTrack
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMB2ImpersonationLevel
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.SftpException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Duration
import java.util.EnumSet
import java.util.Properties
import java.util.Vector
import java.util.concurrent.TimeUnit

class UnifiedNetworkBrowser {

    private val subtitleExtensions = setOf("srt", "smi", "ass", "ssa", "vtt")
    private val upnpDlnaClient = UpnpDlnaClient()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    internal suspend fun scanVideos(source: SavedNetworkSource): Result<NetworkScanResult> = withContext(Dispatchers.IO) {
        runCatching {
            NetworkAuthentication.check(source)
            var partial = false
            val skipped = { partial = true }
            val videos = when (source.protocol) {
                NetworkProtocol.SMB -> scanSmb(source, skipped)
                NetworkProtocol.FTP, NetworkProtocol.FTPS -> scanFtp(source, skipped)
                NetworkProtocol.SFTP -> scanSftp(source, skipped)
                NetworkProtocol.WEBDAV, NetworkProtocol.WEBDAVS -> scanWebDav(source, skipped)
                NetworkProtocol.UPNP_DLNA -> upnpDlnaClient.scanVideos(source).getOrThrow()
                NetworkProtocol.URL_STREAM -> listOf(createUrlStreamItem(source))
            }
            NetworkScanResult(videos, partial)
        }
    }

    suspend fun findSubtitlesNearNetworkVideo(
        source: SavedNetworkSource,
        remoteVideoPath: String
    ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
        if (source.protocol != NetworkProtocol.SMB) return@withContext Result.success(emptyList())
        runCatching {
            val (shareName, norm) = resolveSmbIndexedPath(source.shareOrPath, remoteVideoPath)
            val parent = norm.substringBeforeLast('\\', "")
            SMBClient(buildSmbConfig(source)).use { client ->
                client.connect(source.host, source.port).use { conn ->
                    authenticateSmb(conn, source).use { sess ->
                        (sess.connectShare(shareName) as DiskShare).use { share ->
                            share.list(parent)
                                .filter { it.fileName != "." && it.fileName != ".." }
                                .filter { (it.fileAttributes and 0x10L) == 0L }
                                .filter { it.fileName.substringAfterLast('.', "").lowercase() in subtitleExtensions }
                                .map { info ->
                                    val subPath = if (parent.isBlank()) info.fileName else "$parent\\${info.fileName}"
                                    SubtitleTrack(
                                        id = "net_sub_${source.id}_${subPath.hashCode()}",
                                        displayName = info.fileName,
                                        language = if (info.fileName.lowercase().contains("ko")) "한국어" else "자동",
                                        sourceLabel = "${source.name} (같은 폴더)",
                                        networkSourceId = source.id,
                                        networkRemotePath = smbIndexedPath(splitSmbShareAndSubdir(source.shareOrPath).first.isEmpty(), shareName, subPath)
                                    )
                                }
                        }
                    }
                }
            }
        }
    }

    suspend fun readSmbSubtitleBytes(source: SavedNetworkSource, remotePath: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (shareName, relativePath) = resolveSmbIndexedPath(source.shareOrPath, remotePath)
                SMBClient(buildSmbConfig(source)).use { client ->
                    client.connect(source.host, source.port).use { conn ->
                        authenticateSmb(conn, source).use { sess ->
                            (sess.connectShare(shareName) as DiskShare).use { share ->
                                share.openFile(
                                    relativePath,
                                    EnumSet.of(AccessMask.GENERIC_READ),
                                    null,
                                    SMB2ShareAccess.ALL,
                                    SMB2CreateDisposition.FILE_OPEN,
                                    null
                                ).use { f ->
                                    f.inputStream.use { inp ->
                                        val out = ByteArrayOutputStream()
                                        inp.copyTo(out)
                                        out.toByteArray()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

    private suspend fun scanSmb(source: SavedNetworkSource, skipped: () -> Unit): List<MediaItem> {
        val (selectedShare, subDir) = splitSmbShareAndSubdir(source.shareOrPath)
        val serverRoot = selectedShare.isEmpty()
        val shares = if (serverRoot) listRealSmbShares(source, source.port, 15).map { it.name }
            else listOf(selectedShare)
        val videos = mutableListOf<MediaItem>()
        SMBClient(buildSmbConfig(source)).use { client ->
            client.connect(source.host, source.port).use { connection ->
                authenticateSmb(connection, source).use { session ->
                    var readable = 0
                    for (shareName in shares) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        try {
                            (session.connectShare(shareName) as DiskShare).use { share ->
                                walkNetworkFolders(subDir, { share.list(it) },
                                    { it is SMBApiException && it.statusCode == 0xC0000022L }, skipped) { folder, entry ->
                                    val name = entry.fileName
                                    val path = if (folder.isBlank()) name else "$folder\\$name"
                                    when {
                                        name == "." || name == ".." -> null
                                        (entry.fileAttributes and 0x10L) != 0L ->
                                            path.takeIf { (entry.fileAttributes and 0x400L) == 0L }
                                        else -> {
                                            if (isPlayable(name)) {
                                                val uri = "smb://${source.id}/${Uri.encode(shareName)}?path=${Uri.encode(path.replace('\\', '/'))}"
                                                val indexedPath = smbIndexedPath(serverRoot, shareName, path)
                                                val label = if (serverRoot && folder.isBlank()) shareName else folder
                                                videos.add(buildNetworkItem(source, name, indexedPath, uri, entry.endOfFile, label))
                                            }
                                            null
                                        }
                                    }
                                }
                            }
                            readable++
                        } catch (error: SMBApiException) {
                            if (!serverRoot || error.statusCode != 0xC0000022L) throw error
                            skipped()
                        }
                    }
                    if (readable == 0) throw IOException("읽을 수 있는 SMB 공유 폴더가 없습니다.")
                }
            }
        }
        return videos
    }

    private suspend fun scanFtp(source: SavedNetworkSource, skipped: () -> Unit): List<MediaItem> {
        val videos = mutableListOf<MediaItem>()
        NetworkAuthentication.check(source)
        val client = createFtpClient(source.protocol, source.port)
        try {
            client.controlEncoding = source.ftpEncoding.ifBlank { "UTF-8" }
            client.connectTimeout = 15_000
            client.defaultTimeout = 20_000
            client.setDataTimeout(Duration.ofSeconds(20))
            client.connectWithFtpDiagnostics(source.host, source.port, source.protocol)
            val user = source.username.ifBlank { "anonymous" }
            val pass = source.password.ifBlank { "anonymous@" }
            if (!client.login(user, pass)) error("FTP 로그인 실패")
            client.secureFtpDataChannel()
            if (source.ftpPassiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)

            val root = source.shareOrPath.ifBlank { "/" }
            val scheme = if (source.protocol == NetworkProtocol.FTPS) "ftps" else "ftp"
            walkNetworkFolders(root, { folder ->
                val files = client.listFiles(folder)
                if (!FTPReply.isPositiveCompletion(client.replyCode)) throw FtpFolderError(client.replyCode)
                files.toList()
            }, { error -> error is FtpFolderError && error.code == 550 }, skipped) { folder, file ->
                val name = file.name.orEmpty()
                val path = folder.trimEnd('/') + "/" + name
                when {
                    name.isBlank() || name == "." || name == ".." || file.isSymbolicLink -> null
                    file.isDirectory -> path
                    else -> {
                        if (isPlayable(name)) {
                            val uri = "$scheme://${source.id}?path=${Uri.encode(path)}"
                            videos.add(buildNetworkItem(source, name, path, uri, file.size, folder))
                        }
                        null
                    }
                }
            }
        } finally {
            runCatching { client.logout() }
            runCatching { client.disconnect() }
        }
        return videos
    }

    private class FtpFolderError(val code: Int) : IOException("FTP 폴더 조회 실패 ($code)")

    private suspend fun scanSftp(source: SavedNetworkSource, skipped: () -> Unit): List<MediaItem> {
        val videos = mutableListOf<MediaItem>()
        val session = NetworkAuthentication.sftpSession(source)
        session.timeout = 20_000
        session.connect(10_000)
        try {
            val channel = session.openChannel("sftp") as ChannelSftp
            try {
                channel.connect(10_000)
                val root = source.shareOrPath.ifBlank { "/" }
                walkNetworkFolders(root, { folder ->
                    @Suppress("UNCHECKED_CAST")
                    (channel.ls(folder) as Vector<ChannelSftp.LsEntry>).toList()
                }, { error -> error is SftpException && error.id == ChannelSftp.SSH_FX_PERMISSION_DENIED }, skipped) { folder, entry ->
                    val name = entry.filename
                    val path = folder.trimEnd('/') + "/" + name
                    when {
                        name == "." || name == ".." || entry.attrs.isLink -> null
                        entry.attrs.isDir -> path
                        else -> {
                            if (isPlayable(name)) {
                                val uri = "sftp://${source.id}?path=${Uri.encode(path)}"
                                videos.add(buildNetworkItem(source, name, path, uri, entry.attrs.size, folder))
                            }
                            null
                        }
                    }
                }
            } finally {
                channel.disconnect()
            }
        } finally {
            session.disconnect()
        }
        return videos
    }

    private suspend fun scanWebDav(source: SavedNetworkSource, skipped: () -> Unit): List<MediaItem> {
        val videos = mutableListOf<MediaItem>()
        val root = webDavFolderUrl(source, source.shareOrPath)
        val client = buildHttpClient()
        walkNetworkFolders(root.toString(), { address -> webDavItems(source, client, address.toHttpUrl()) },
            { error -> error is WebDavFolderError && error.code in setOf(403, 404) }, skipped
        ) { folder, entry ->
            if (entry.isDirectory) entry.url.toString()
            else {
                if (isPlayable(entry.name)) {
                    videos.add(buildNetworkItem(source, entry.name, entry.url.encodedPath, webDavStream(source, entry.url),
                        entry.size, folder.toHttpUrl().pathSegments.filter(String::isNotBlank).joinToString("/")))
                }
                null
            }
        }
        return videos
    }

    private fun createUrlStreamItem(source: SavedNetworkSource): MediaItem {
        val url = if (source.host.startsWith("http://") || source.host.startsWith("https://")) {
            source.host
        } else {
            "https://${source.host}"
        }
        val filename = url.substringAfterLast('/').substringBefore('?').ifBlank { source.name }
        val parsed = FilenameParser.parse(filename)
        return MediaItem(
            id = "url_${source.id}",
            title = source.name.ifBlank { parsed.cleanTitle },
            originalFilename = filename,
            year = parsed.year,
            uri = url,
            networkSourceId = source.id,
            sourceType = MediaSourceType.NETWORK,
            sourceLabel = "URL 스트림 · ${source.name}"
        )
    }

    private fun buildNetworkItem(
        source: SavedNetworkSource,
        filename: String,
        remotePath: String,
        uri: String,
        sizeBytes: Long,
        folder: String
    ): MediaItem {
        val parsed = FilenameParser.parse(filename)
        return MediaItem(
            id = "net_${source.id}_${remotePath.hashCode()}",
            title = filename.substringBeforeLast('.', filename),
            originalFilename = filename,
            year = parsed.year,
            mediaType = if (FilenameParser.isAudioFilename(filename)) "오디오" else if (parsed.season != null) "드라마" else "영화",
            season = parsed.season,
            episode = parsed.episode,
            uri = uri,
            networkSourceId = source.id,
            networkRemotePath = remotePath,
            sourceType = MediaSourceType.NETWORK,
            sourceLabel = "${source.name} (${source.protocol.name})",
            folderLabel = folder,
            sizeBytes = sizeBytes
        )
    }

    private fun isPlayable(name: String): Boolean = FilenameParser.isPlayableFilename(name)

    suspend fun browseDirectory(
        source: SavedNetworkSource,
        path: String,
        timeoutSec: Int = 15
    ): Result<List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            when (source.protocol) {
                NetworkProtocol.UPNP_DLNA -> upnpDlnaClient.browseUpnpDirectory(source, path, timeoutSec).getOrThrow()
                NetworkProtocol.SMB -> browseSmbDir(source, path, timeoutSec)
                NetworkProtocol.FTP, NetworkProtocol.FTPS -> browseFtpDir(source, path, timeoutSec)
                NetworkProtocol.SFTP -> browseSftpDir(source, path, timeoutSec)
                NetworkProtocol.WEBDAV, NetworkProtocol.WEBDAVS -> browseWebDavDir(source, path, timeoutSec)
                NetworkProtocol.URL_STREAM -> emptyList()
            }.sortedWith(compareByDescending<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    /**
     * Lists REAL shared folders on an SMB2/3 server using DCE/RPC NetShareEnumAll over IPC$/srvsvc.
     * Never invents or displays fake folders that do not exist on the NAS.
     */
    private fun listRealSmbShares(
        source: SavedNetworkSource,
        port: Int,
        timeoutSec: Int
    ): List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> {
        val found = linkedSetOf<String>()
        SMBClient(buildSmbConfig(source, timeoutSec)).use { client ->
            client.connect(source.host, port).use { conn ->
                val sess = authenticateSmb(conn, source)
                sess.use { s ->
                    // 1) Try standard SMB2 IPC$/srvsvc DCE/RPC NetShareEnumAll (level 1)
                    runCatching {
                        val pipeShare = s.connectShare("IPC$") as? com.hierynomus.smbj.share.PipeShare
                        pipeShare?.use { ipc ->
                            val pipe = ipc.open(
                                "srvsvc",
                                SMB2ImpersonationLevel.Impersonation,
                                EnumSet.of(AccessMask.GENERIC_READ, AccessMask.GENERIC_WRITE),
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null
                            )
                            pipe.use { np ->
                                // DCE/RPC Bind to SRVSVC (4b324fc8-1670-01d3-1278-5a47bf6ee188 v3.0)
                                val bindPdu = byteArrayOf(
                                    0x05, 0x00, 0x0b, 0x03, 0x10, 0x00, 0x00, 0x00,
                                    0x48, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00,
                                    0xb8.toByte(), 0x10, 0xb8.toByte(), 0x10, 0x00, 0x00, 0x00, 0x00,
                                    0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00,
                                    0xc8.toByte(), 0x4f, 0x32, 0x4b, 0x70, 0x16, 0xd3.toByte(), 0x01,
                                    0x12, 0x78, 0x5a, 0x47, 0xbf.toByte(), 0x6e, 0xe1.toByte(), 0x88.toByte(),
                                    0x03, 0x00, 0x00, 0x00,
                                    0x04, 0x5d, 0x88.toByte(), 0x8a.toByte(), 0xeb.toByte(), 0x1c, 0xc9.toByte(), 0x11,
                                    0x9f.toByte(), 0xe8.toByte(), 0x08, 0x00, 0x2b, 0x10, 0x48, 0x60,
                                    0x02, 0x00, 0x00, 0x00
                                )
                                check(np.write(bindPdu) == bindPdu.size)
                                val bindAck = ByteArray(1024)
                                check(np.read(bindAck) >= 24 && bindAck[2].toInt() == 12)

                                // NetShareEnumAll (opnum 15, level 1, server = \host)
                                val srv = "\\\\${source.host}\u0000"
                                val utf16 = srv.toByteArray(Charsets.UTF_16LE)
                                val padLen = (4 - (utf16.size % 4)) % 4
                                val stub = ByteArrayOutputStream().apply {
                                    // Referent ID + MaxCount + Offset + ActualCount
                                    write(byteArrayOf(0x00, 0x00, 0x02, 0x00))
                                    val charLen = srv.length
                                    fun writeIntLE(v: Int) {
                                        write(v and 0xFF); write((v ushr 8) and 0xFF)
                                        write((v ushr 16) and 0xFF); write((v ushr 24) and 0xFF)
                                    }
                                    writeIntLE(charLen); writeIntLE(0); writeIntLE(charLen)
                                    write(utf16)
                                    repeat(padLen) { write(0) }
                                    // Level = 1, Union switch = 1, Container ptr + count=0 + array=null
                                    writeIntLE(1); writeIntLE(1); writeIntLE(0x00020004); writeIntLE(0); writeIntLE(0)
                                    // PreferredMaxLen = -1, ResumeHandle = null
                                    writeIntLE(-1); writeIntLE(0)
                                }.toByteArray()

                                val totalLen = 24 + stub.size
                                val reqPdu = ByteArrayOutputStream().apply {
                                    write(byteArrayOf(0x05, 0x00, 0x00, 0x03, 0x10, 0x00, 0x00, 0x00))
                                    write(totalLen and 0xFF); write((totalLen ushr 8) and 0xFF)
                                    write(byteArrayOf(0x00, 0x00, 0x02, 0x00, 0x00, 0x00))
                                    write(stub.size and 0xFF); write((stub.size ushr 8) and 0xFF)
                                    write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x0f, 0x00))
                                    write(stub)
                                }.toByteArray()

                                check(np.write(reqPdu) == reqPdu.size)
                                val respBuf = ByteArray(16384)
                                val readBytes = np.read(respBuf)
                                if (readBytes > 48 && respBuf[2].toInt() == 2) {
                                    val textUtf16 = String(respBuf, 24, readBytes - 24, Charsets.UTF_16LE)
                                    val candidateRegex = Regex("[A-Za-z0-9가-힣 _-]{2,40}")
                                    for (m in candidateRegex.findAll(textUtf16)) {
                                        val cand = m.value.trim()
                                        if (cand.isBlank() || cand.endsWith("$") || cand.equals(source.host, true) || cand.equals("IPC", true)) continue
                                        // Verify every candidate is a genuine openable DiskShare on this NAS!
                                        val opens = runCatching {
                                            (s.connectShare(cand) as? DiskShare)?.use { true } ?: false
                                        }.getOrDefault(false)
                                        if (opens) found.add(cand)
                                    }
                                }
                            }
                        }
                    }


                }
            }
        }
        if (found.isEmpty()) {
            error("NAS(${source.host}:$port)에서 접근 가능한 실제 공유 폴더를 찾지 못했습니다. '서버 편집'에서 NAS 아이디·비밀번호와 공유 폴더 이름을 입력해 주세요.")
        }
        return found.map { share ->
            com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry(
                name = share,
                fullPath = share,
                isDirectory = true,
                sizeBytes = 0L,
                streamUri = null
            )
        }
    }

    private fun browseSmbDir(
        source: SavedNetworkSource,
        dirPath: String,
        timeoutSec: Int
    ): List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> {
        if (source.port == 8200 || source.port == 1900) {
            error("포트 ${source.port}은 UPnP/DLNA 포트입니다. '서버 편집'에서 프로토콜을 UPnP/DLNA로 변경하거나 SMB 포트 445로 수정해 주세요.")
        }
        val cleanedRaw = source.shareOrPath.trim().replace('\\', '/').trim('/')
        val cleanedDir = dirPath.trim().replace('\\', '/').trim('/')
        val effective = cleanedDir.ifBlank { cleanedRaw }
        val port = if (source.port == 139 || source.port <= 0) 445 else source.port
        if (effective.isBlank()) {
            return listRealSmbShares(source, port, timeoutSec)
        }
        val shareName = cleanedRaw.substringBefore('/').ifBlank { effective.substringBefore('/') }
        val targetDir = when {
            cleanedDir.isBlank() -> if (cleanedRaw.contains('/')) cleanedRaw.substringAfter('/') else ""
            cleanedDir == shareName -> ""
            cleanedDir.startsWith("$shareName/") -> cleanedDir.removePrefix("$shareName/")
            else -> cleanedDir
        }.replace('/', '\\').trim('\\')

        val out = mutableListOf<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry>()
        try {
            SMBClient(buildSmbConfig(source, timeoutSec)).use { client ->
                client.connect(source.host, port).use { conn ->
                    val sess = if (source.username.isBlank()) {
                        runCatching { conn.authenticate(AuthenticationContext.guest()) }
                            .getOrElse { conn.authenticate(AuthenticationContext.anonymous()) }
                    } else {
                        conn.authenticate(buildSmbAuth(source))
                    }
                    sess.use { s ->
                        (s.connectShare(shareName) as DiskShare).use { share ->
                            for (info in share.list(targetDir)) {
                                val name = info.fileName
                                if (name == "." || name == "..") continue
                                val isDir = (info.fileAttributes and 0x10L) != 0L
                                val relSub = if (targetDir.isBlank()) name else "$targetDir\\$name"
                                val fullNav = "$shareName/${relSub.replace('\\', '/')}"
                                if (isDir || isPlayable(name)) {
                                    val uri = if (isDir) null else "smb://${source.id}/${Uri.encode(shareName)}?path=${Uri.encode(relSub.replace('\\', '/'))}"
                                    out.add(com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry(name, fullNav, isDir, info.endOfFile, uri))
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordNetworkError(source.protocol.name, "browse", e)
            val msg = e.message.orEmpty()
            val hint = when {
                msg.contains("STATUS_BAD_NETWORK_NAME", true) -> "공유 폴더 '$shareName'을(를) 찾을 수 없습니다. '서버 편집'에서 정확한 공유 폴더명을 입력해 주세요."
                msg.contains("STATUS_LOGON_FAILURE", true) || msg.contains("STATUS_ACCESS_DENIED", true) -> "로그인 실패: '서버 편집'에서 NAS 아이디·비밀번호를 확인해 주세요."
                msg.contains("connection abort", true) || msg.contains("Timeout", true) -> "SMB 연결이 거부되거나 시간 초과되었습니다(${source.host}:$port). '서버 편집'에서 포트(445), 공유 폴더명, 아이디·비밀번호 또는 SMB 버전을 확인해 주세요."
                else -> "SMB 탐색 오류(${source.host}:$port/$shareName): ${e.message}"
            }
            throw IllegalStateException(hint, e)
        }
        return out
    }

    private fun browseFtpDir(
        source: SavedNetworkSource,
        dirPath: String,
        timeoutSec: Int
    ): List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> {
        val out = mutableListOf<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry>()
        NetworkAuthentication.check(source)
        val client = createFtpClient(source.protocol, source.port)
        try {
            client.controlEncoding = source.ftpEncoding.ifBlank { "UTF-8" }
            client.connectTimeout = timeoutSec * 1000
            client.connectWithFtpDiagnostics(source.host, source.port, source.protocol)
            if (!client.login(source.username.ifBlank { "anonymous" }, source.password.ifBlank { "anonymous@" })) {
                error("FTP 로그인 실패")
            }
            client.secureFtpDataChannel()
            if (source.ftpPassiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
            val target = dirPath.ifBlank { source.shareOrPath.ifBlank { "/" } }
            val scheme = if (source.protocol == NetworkProtocol.FTPS) "ftps" else "ftp"
            val children = client.listFiles(target)
            check(FTPReply.isPositiveCompletion(client.replyCode)) { "FTP 폴더를 읽을 수 없습니다. 경로와 권한을 확인해 주세요." }
            for (f in children) {
                val name = f.name ?: continue
                if (name == "." || name == "..") continue
                val full = if (target.endsWith("/")) "$target$name" else "$target/$name"
                if (f.isDirectory || isPlayable(name)) {
                    val uri = if (f.isDirectory) null else "$scheme://${source.id}?path=${Uri.encode(full)}"
                    out.add(com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry(name, full, f.isDirectory, f.size, uri))
                }
            }
        } finally {
            runCatching { client.logout() }
            runCatching { client.disconnect() }
        }
        return out
    }

    private fun browseSftpDir(
        source: SavedNetworkSource,
        dirPath: String,
        timeoutSec: Int
    ): List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> {
        val out = mutableListOf<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry>()
        val session = NetworkAuthentication.sftpSession(source)
        session.connect(timeoutSec * 1000)
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(timeoutSec * 1000)
        try {
            val target = dirPath.ifBlank { source.shareOrPath.ifBlank { "/" } }
            @Suppress("UNCHECKED_CAST")
            val entries = channel.ls(target) as Vector<ChannelSftp.LsEntry>
            for (e in entries) {
                val name = e.filename
                if (name == "." || name == "..") continue
                val full = if (target.endsWith("/")) "$target$name" else "$target/$name"
                if (e.attrs.isDir || isPlayable(name)) {
                    val uri = if (e.attrs.isDir) null else "sftp://${source.id}?path=${Uri.encode(full)}"
                    out.add(com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry(name, full, e.attrs.isDir, e.attrs.size, uri))
                }
            }
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
        return out
    }

    private data class WebDavItem(val name: String, val url: HttpUrl, val isDirectory: Boolean, val size: Long)
    private class WebDavFolderError(val code: Int) : IOException("WebDAV 연결 실패 (HTTP $code)")

    private fun webDavFolderUrl(source: SavedNetworkSource, path: String): HttpUrl =
        HttpUrl.Builder().scheme(if (source.protocol == NetworkProtocol.WEBDAVS) "https" else "http")
            .host(source.host).port(source.port).addPathSegments(path.trim('/').let { if (it.isBlank()) "" else "$it/" }).build()

    private fun webDavStream(source: SavedNetworkSource, url: HttpUrl): String {
        val scheme = if (source.protocol == NetworkProtocol.WEBDAVS) "webdavs" else "webdav"
        return "$scheme://${source.id}?path=${Uri.encode(url.encodedPath)}"
    }

    private fun webDavItems(source: SavedNetworkSource, client: OkHttpClient, folder: HttpUrl): List<WebDavItem> {
        NetworkAuthentication.check(source)
        val query = Request.Builder().url(folder)
            .method("PROPFIND", "".toRequestBody("application/xml".toMediaType())).header("Depth", "1")
        if (source.username.isNotBlank()) query.header("Authorization", Credentials.basic(source.username, source.password))
        val xml = client.newCall(query.build()).execute().use { response ->
            if (!response.isSuccessful) throw WebDavFolderError(response.code)
            response.body?.string().orEmpty()
        }
        val parent = folder.pathSegments.dropLastWhile(String::isBlank)
        return Jsoup.parse(xml, "", Parser.xmlParser()).allElements
            .filter { it.tagName().substringAfter(':') == "response" }
            .mapNotNull { response ->
                val href = response.children().firstOrNull { it.tagName().substringAfter(':') == "href" }?.text()
                val resolved = href?.let(folder::resolve) ?: return@mapNotNull null
                if (resolved.username.isNotEmpty() || resolved.password.isNotEmpty()) return@mapNotNull null
                if (resolved.host != folder.host || resolved.port != folder.port || resolved.scheme != folder.scheme) return@mapNotNull null
                val path = resolved.pathSegments.dropLastWhile(String::isBlank)
                if (path.size != parent.size + 1 || path.dropLast(1) != parent) return@mapNotNull null
                val children = response.allElements
                val directory = resolved.encodedPath.endsWith('/') || children.any { it.tagName().substringAfter(':') == "collection" }
                val url = if (directory && !resolved.encodedPath.endsWith('/')) resolved.newBuilder().addPathSegment("").build() else resolved
                val size = children.firstOrNull { it.tagName().substringAfter(':') == "getcontentlength" }
                    ?.text()?.toLongOrNull() ?: 0L
                WebDavItem(path.last(), url, directory, size)
            }.distinctBy { it.url.encodedPath }
    }

    private fun browseWebDavDir(
        source: SavedNetworkSource,
        dirPath: String,
        timeoutSec: Int
    ): List<com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry> {
        val folder = webDavFolderUrl(source, dirPath.ifBlank { source.shareOrPath })
        return webDavItems(source, buildHttpClient(timeoutSec), folder)
            .filter { it.isDirectory || isPlayable(it.name) }
            .map { entry ->
                com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry(
                    entry.name, entry.url.pathSegments.dropLastWhile(String::isBlank).joinToString("/"),
                    entry.isDirectory, entry.size, if (entry.isDirectory) null else webDavStream(source, entry.url)
                )
            }
    }

    companion object {
        fun buildSmbConfig(source: SavedNetworkSource, timeoutSec: Int = 15): SmbConfig {
            val builder = SmbConfig.builder()
                .withSecurityProvider(com.hierynomus.security.bc.BCSecurityProvider())
                .withAuthenticators(com.hierynomus.smbj.auth.NtlmAuthenticator.Factory())
                .withMultiProtocolNegotiate(true)
                .withDfsEnabled(false)
                .withTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
                .withSoTimeout((timeoutSec + 5).toLong(), TimeUnit.SECONDS)
            when (source.smbVersion) {
                SmbVersionPreference.SMB2 -> builder.withDialects(SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2)
                SmbVersionPreference.SMB3 -> builder.withDialects(SMB2Dialect.SMB_3_1_1, SMB2Dialect.SMB_3_0_2, SMB2Dialect.SMB_3_0)
                SmbVersionPreference.AUTO -> Unit
            }
            return builder.build()
        }

        private fun buildHttpClient(timeoutSec: Int = 15): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .connectTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
            .readTimeout((timeoutSec + 5).toLong(), TimeUnit.SECONDS)
            .build()

        internal fun authenticateSmb(connection: com.hierynomus.smbj.connection.Connection, source: SavedNetworkSource): com.hierynomus.smbj.session.Session {
            if (source.username.isNotBlank()) return connection.authenticate(buildSmbAuth(source))
            return try {
                connection.authenticate(AuthenticationContext.guest())
            } catch (error: SMBApiException) {
                connection.authenticate(AuthenticationContext.anonymous())
            }
        }

        fun buildSmbAuth(source: SavedNetworkSource): AuthenticationContext =
            if (source.username.isBlank()) AuthenticationContext.guest()
            else AuthenticationContext(source.username, source.password.toCharArray(), "")

        fun splitSmbShareAndSubdir(raw: String): Pair<String, String> {
            val cleaned = raw.trim().replace('\\', '/').trim('/')
            val share = cleaned.substringBefore('/')
            val sub = if (cleaned.contains('/')) cleaned.substringAfter('/').replace('/', '\\') else ""
            return share to sub
        }
    }
}
