package com.appsonlab.watchmongplayer.data.network

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import androidx.media3.datasource.TransferListener
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session as JschSession
import okhttp3.Credentials
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.IOException
import java.io.InputStream
import java.util.EnumSet
import java.util.Properties

@UnstableApi
class SmbDataSource(
    private val sourceLookup: (String) -> SavedNetworkSource?
) : BaseDataSource(true) {
    private var currentUri: Uri? = null
    private var smbClient: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null
    private var smbFile: SmbFile? = null
    private var fileOffset = 0L
    private var bytesRemaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        val sourceId = dataSpec.uri.host ?: throw IOException("SMB 소스 ID 없음")
        val source = sourceLookup(sourceId) ?: throw IOException("SMB 소스를 찾을 수 없음")
        val remotePath = dataSpec.uri.getQueryParameter("path")?.replace('/', '\\') ?: throw IOException("SMB 경로 없음")
        val shareName = UnifiedNetworkBrowser.splitSmbShareAndSubdir(source.shareOrPath).first.ifEmpty {
            dataSpec.uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() } ?: throw IOException("SMB 공유 이름 없음")
        }

        try {
            val client = SMBClient(UnifiedNetworkBrowser.buildSmbConfig(source))
            val conn = client.connect(source.host, source.port)
            val sess = UnifiedNetworkBrowser.authenticateSmb(conn, source)
            val diskShare = sess.connectShare(shareName) as DiskShare
            val file = diskShare.openFile(
                remotePath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            smbClient = client; connection = conn; session = sess; share = diskShare; smbFile = file
            val total = file.fileInformation.standardInformation.endOfFile
            fileOffset = dataSpec.position.coerceAtLeast(0L)
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length.coerceAtMost(total - fileOffset)
            } else {
                total - fileOffset
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            closeQuietly()
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordNetworkError("smb", "stream", e)
            throw IOException("SMB 스트리밍 실패: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val read = smbFile?.read(buffer, fileOffset, offset, minOf(length.toLong(), bytesRemaining).toInt()) ?: return C.RESULT_END_OF_INPUT
        if (read <= 0) return C.RESULT_END_OF_INPUT
        fileOffset += read
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        closeQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeQuietly() {
        runCatching { smbFile?.close() }
        runCatching { share?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { smbClient?.close() }
        smbFile = null; share = null; session = null; connection = null; smbClient = null
    }
}

@UnstableApi
class FtpDataSource(
    private val sourceLookup: (String) -> SavedNetworkSource?
) : BaseDataSource(true) {
    private var currentUri: Uri? = null
    private var ftpClient: FTPClient? = null
    private var inputStream: InputStream? = null
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        val source = sourceLookup(dataSpec.uri.host.orEmpty()) ?: throw IOException("FTP 소스 없음")
        val remotePath = dataSpec.uri.getQueryParameter("path") ?: throw IOException("FTP 경로 없음")

        try {
            NetworkAuthentication.check(source)
            if (source.protocol !in setOf(NetworkProtocol.FTP, NetworkProtocol.FTPS)) throw IOException("FTP 서버 유형을 확인해 주세요.")
            val client = createFtpClient(source.protocol, source.port)
            ftpClient = client
            client.controlEncoding = source.ftpEncoding.ifBlank { "UTF-8" }
            client.connectWithFtpDiagnostics(source.host, source.port, source.protocol)
            if (!client.login(source.username.ifBlank { "anonymous" }, source.password.ifBlank { "anonymous@" })) {
                throw IOException("FTP 로그인 실패")
            }
            client.secureFtpDataChannel()
            if (source.ftpPassiveMode) client.enterLocalPassiveMode() else client.enterLocalActiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
            if (dataSpec.position > 0L) client.restartOffset = dataSpec.position
            val stream = client.retrieveFileStream(remotePath) ?: throw IOException("FTP 스트림 열기 실패")
            inputStream = stream
            opened = true
            transferStarted(dataSpec)
            return C.LENGTH_UNSET.toLong()
        } catch (e: Exception) {
            closeQuietly()
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordNetworkError("ftp", "stream", e)
            throw IOException("FTP 스트리밍 실패: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val read = inputStream?.read(buffer, offset, length) ?: return C.RESULT_END_OF_INPUT
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        closeQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeQuietly() {
        runCatching { inputStream?.close() }
        runCatching { ftpClient?.disconnect() }
        inputStream = null; ftpClient = null
    }
}

@UnstableApi
class SftpDataSource(
    private val sourceLookup: (String) -> SavedNetworkSource?
) : BaseDataSource(true) {
    private var currentUri: Uri? = null
    private var jschSession: JschSession? = null
    private var channel: ChannelSftp? = null
    private var inputStream: InputStream? = null
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        val source = sourceLookup(dataSpec.uri.host.orEmpty()) ?: throw IOException("SFTP 소스 없음")
        val remotePath = dataSpec.uri.getQueryParameter("path") ?: throw IOException("SFTP 경로 없음")

        try {
            val session = NetworkAuthentication.sftpSession(source)
            session.connect(10_000)
            val sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            val total = runCatching { sftp.lstat(remotePath).size }.getOrDefault(C.LENGTH_UNSET.toLong())
            val stream = sftp.get(remotePath, null, dataSpec.position.coerceAtLeast(0L))
            jschSession = session; channel = sftp; inputStream = stream
            opened = true
            transferStarted(dataSpec)
            return if (total > 0L) (total - dataSpec.position).coerceAtLeast(0L) else C.LENGTH_UNSET.toLong()
        } catch (e: Exception) {
            closeQuietly()
            com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.recordNetworkError("sftp", "stream", e)
            throw IOException("SFTP 스트리밍 실패: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val read = inputStream?.read(buffer, offset, length) ?: return C.RESULT_END_OF_INPUT
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        closeQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeQuietly() {
        runCatching { inputStream?.close() }
        runCatching { channel?.disconnect() }
        runCatching { jschSession?.disconnect() }
        inputStream = null; channel = null; jschSession = null
    }
}

@UnstableApi
class WatchmongDataSourceFactory(
    context: Context,
    private val sourceLookup: (String) -> SavedNetworkSource?
) : DataSource.Factory {

    private val webDavClient = OkHttpClient.Builder().followRedirects(false).build()
    private val defaultFactory = DefaultDataSource.Factory(context)

    override fun createDataSource(): DataSource {
        val defaultSource = defaultFactory.createDataSource()
        val smbSource = SmbDataSource(sourceLookup)
        val ftpSource = FtpDataSource(sourceLookup)
        val sftpSource = SftpDataSource(sourceLookup)

        return object : DataSource {
            private var active: DataSource? = null
            private val listeners = mutableListOf<TransferListener>()

            override fun addTransferListener(transferListener: TransferListener) {
                listeners.add(transferListener)
                defaultSource.addTransferListener(transferListener)
                smbSource.addTransferListener(transferListener)
                ftpSource.addTransferListener(transferListener)
                sftpSource.addTransferListener(transferListener)
            }

            override fun open(dataSpec: DataSpec): Long {
                val scheme = dataSpec.uri.scheme?.lowercase()
                if (dataSpec.uri.userInfo?.isNotEmpty() == true) throw IOException("로그인 정보가 포함된 주소는 사용할 수 없습니다.")
                return when (scheme) {
                    "smb" -> { active = smbSource; smbSource.open(dataSpec) }
                    "ftp", "ftps" -> { active = ftpSource; ftpSource.open(dataSpec) }
                    "sftp" -> { active = sftpSource; sftpSource.open(dataSpec) }
                    "webdav", "webdavs" -> {
                        val src = sourceLookup(dataSpec.uri.host.orEmpty()) ?: throw IOException("WebDAV 소스 없음")
                        val remotePath = dataSpec.uri.getQueryParameter("path") ?: "/"
                        NetworkAuthentication.check(src)
                        if (src.protocol !in setOf(NetworkProtocol.WEBDAV, NetworkProtocol.WEBDAVS)) throw IOException("WebDAV 서버 유형을 확인해 주세요.")
                        val schemeForServer = if (src.protocol == NetworkProtocol.WEBDAVS) "https" else "http"
                        val realUrl = HttpUrl.Builder().scheme(schemeForServer).host(src.host).port(src.port)
                            .encodedPath("/" + remotePath.trimStart('/')).build()
                        val realUri = Uri.parse(realUrl.toString())
                        val httpFactory = OkHttpDataSource.Factory(webDavClient)
                        if (src.username.isNotBlank()) {
                            httpFactory.setDefaultRequestProperties(
                                mapOf("Authorization" to Credentials.basic(src.username, src.password))
                            )
                        }
                        val ds = httpFactory.createDataSource()
                        listeners.forEach { ds.addTransferListener(it) }
                        active = ds
                        ds.open(dataSpec.buildUpon().setUri(realUri).build())
                    }
                    else -> { active = defaultSource; defaultSource.open(dataSpec) }
                }
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

            override fun getUri(): Uri? = active?.uri

            override fun close() {
                active?.close()
                active = null
            }
        }
    }
}
