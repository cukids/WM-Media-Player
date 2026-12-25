package com.appsonlab.watchmongplayer.data.network

import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object NetworkAuthentication {
    fun fingerprint(value: String): ByteArray? {
        val text = value.trim()
        if (!text.startsWith("SHA256:")) return null
        return runCatching { Base64.getDecoder().decode(text.removePrefix("SHA256:")) }
            .getOrNull()?.takeIf { it.size == 32 }
    }

    fun problem(protocol: NetworkProtocol, host: String, username: String, password: String, pin: String): String? {
        if (protocol == NetworkProtocol.URL_STREAM || protocol == NetworkProtocol.UPNP_DLNA) {
            val url = host.toHttpUrlOrNull()
            if (url != null && (url.username.isNotEmpty() || url.password.isNotEmpty()))
                return "주소에 포함된 로그인 정보를 제거해 주세요."
        }
        // External FTP/WebDAV credentials are allowed with a non-blocking security notice (see securityNotice).
        if (protocol == NetworkProtocol.SFTP && fingerprint(pin) == null)
            return "서버 편집에서 NAS 관리자가 제공한 SSH 서버 키 지문(SHA256)을 입력해 주세요."
        return null
    }

    fun securityNotice(protocol: NetworkProtocol, host: String, username: String, password: String): String? {
        if (protocol == NetworkProtocol.FTP || protocol == NetworkProtocol.WEBDAV) {
            if (host.isNotBlank() && (username.isNotEmpty() || password.isNotEmpty()) && !isPrivateLanHost(host)) {
                return "안내: 외부 주소에서 일반 ${protocol.name}로 로그인하면 아이디·비밀번호가 암호화되지 않습니다. 보안상 FTPS·WebDAVS 사용을 권장합니다."
            }
        }
        return null
    }

    internal fun isPrivateLanHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase().removePrefix("http://").removePrefix("https://").substringBefore('/').substringBefore(':')
        if (h == "localhost" || h.endsWith(".local") || h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("127.")) return true
        if (h.startsWith("172.")) {
            val second = h.split('.').getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }

    fun check(source: SavedNetworkSource) {
        problem(source.protocol, source.host, source.username, source.password, source.sftpHostKeyFingerprint)?.let { throw IOException(it) }
    }

    fun sftpSession(source: SavedNetworkSource): Session {
        if (source.protocol != NetworkProtocol.SFTP) throw IOException("SFTP 서버 유형을 확인해 주세요.")
        val pin = fingerprint(source.sftpHostKeyFingerprint) ?: throw IOException("SFTP 서버 편집에서 SSH 키 지문을 등록해 주세요.")
        val jsch = JSch()
        jsch.hostKeyRepository = PinnedHostKey(pin)
        return jsch.getSession(source.username, source.host, source.port).apply {
            setConfig("StrictHostKeyChecking", "yes")
            setPassword(source.password)
        }
    }
}

// A repository belongs to exactly one new session and its configured endpoint.
internal class PinnedHostKey(private val expected: ByteArray) : HostKeyRepository {
    override fun check(host: String, key: ByteArray): Int =
        if (MessageDigest.isEqual(expected, MessageDigest.getInstance("SHA-256").digest(key))) HostKeyRepository.OK
        else HostKeyRepository.CHANGED
    override fun getKnownHostsRepositoryID() = "Watchmong pinned server"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    override fun add(hostkey: HostKey, ui: UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
}
