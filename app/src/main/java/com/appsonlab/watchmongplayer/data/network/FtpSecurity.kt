package com.appsonlab.watchmongplayer.data.network

import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.IOException
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException

internal fun createFtpClient(protocol: NetworkProtocol, port: Int = 21): FTPClient =
    if (protocol == NetworkProtocol.FTPS) {
        val tlsContext = SSLContext.getInstance("TLS").apply { init(null, null, null) }
        val isImplicit = port == 990
        FTPSClient(isImplicit, tlsContext).apply {
            setTrustManager(null)
            setEndpointCheckingEnabled(true)
            setRemoteVerificationEnabled(false)
        }
    } else {
        FTPClient().apply {
            setRemoteVerificationEnabled(false)
        }
    }

internal fun FTPClient.connectWithFtpDiagnostics(host: String, port: Int, protocol: NetworkProtocol) {
    try {
        connect(host, port)
        if (!FTPReply.isPositiveCompletion(replyCode)) {
            throw IOException("FTP 서버 응답 오류 (코드 $replyCode)")
        }
    } catch (e: SSLException) {
        if (protocol == NetworkProtocol.FTPS) {
            throw IOException(
                "FTPS TLS 연결 실패: 서버가 FTPS(990/AUTH TLS)를 지원하지 않거나 자체 서명 인증서·IP 주소 불일치일 수 있습니다. 공인 인증서 도메인(DDNS)을 사용하거나 일반 FTP·SFTP로 접속해 주세요.",
                e
            )
        }
        throw e
    }
}

internal fun FTPClient.secureFtpDataChannel() {
    if (this is FTPSClient) {
        execPBSZ(0)
        execPROT("P")
        if (!FTPReply.isPositiveCompletion(replyCode)) {
            execPROT("C")
        }
    }
}
