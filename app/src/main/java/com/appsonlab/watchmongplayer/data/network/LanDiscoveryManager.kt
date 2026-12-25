package com.appsonlab.watchmongplayer.data.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class DiscoveredDevice(
    val serviceName: String,
    val protocolLabel: String,
    val hostAddress: String,
    val port: Int,
    val detailHint: String = "",
    val locationUrl: String = ""
)

class LanDiscoveryManager(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    fun detectLocalIpv4Address(): String? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { iface ->
                iface.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    .map { iface.name.lowercase() to it.hostAddress.orEmpty() }
            }
        candidates.firstOrNull { (n, _) -> n.startsWith("wlan") || n.startsWith("eth") }?.second
            ?: candidates.firstOrNull()?.second
    }.getOrNull()

    fun discoverAllLanDevices(): Flow<DiscoveredDevice> = channelFlow {
        val lock = runCatching {
            wifiManager.createMulticastLock("watchmong-lan").apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val seen = mutableSetOf<String>()
        val emitMutex = Mutex()
        suspend fun emitUnique(d: DiscoveredDevice) {
            emitMutex.withLock {
                if (seen.add("${d.protocolLabel}:${d.hostAddress}:${d.port}")) trySend(d)
            }
        }

        val subnetJob = launch(Dispatchers.IO) {
            val myIp = detectLocalIpv4Address() ?: return@launch
            val parts = myIp.split(".")
            if (parts.size != 4) return@launch
            val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
            val myLast = parts[3].toIntOrNull() ?: -1
            val sem = Semaphore(36)
            coroutineScope {
                (1..254).filter { it != myLast }.map { octet ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            val ip = "$prefix.$octet"
                            val smbPort = probeTcp(ip, 445, 260)
                            if (smbPort != null) {
                                val name = queryNetBiosName(ip) ?: reverseDns(ip) ?: "SMB 서버 ($ip)"
                                emitUnique(DiscoveredDevice(name, "SMB", ip, smbPort, "포트 $smbPort 응답"))
                            }
                            if (probeTcp(ip, 21, 180) != null) {
                                val name = reverseDns(ip) ?: "FTP 서버 ($ip)"
                                emitUnique(DiscoveredDevice(name, "FTP", ip, 21, "포트 21 응답"))
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        val ssdpJob = launch(Dispatchers.IO) {
            discoverSsdp { d -> launch { emitUnique(d) } }
        }

        val nsdMutex = Mutex()
        val nsdListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                launch(Dispatchers.IO) {
                    nsdMutex.withLock {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                val host = resolved.host?.hostAddress ?: return
                                launch {
                                    emitUnique(
                                        DiscoveredDevice(
                                            resolved.serviceName,
                                            "SMB",
                                            host,
                                            resolved.port.takeIf { it > 0 } ?: 445,
                                            "mDNS 발견"
                                        )
                                    )
                                }
                            }
                        })
                    }
                }
            }
        }
        runCatching { nsdManager.discoverServices("_smb._tcp.", NsdManager.PROTOCOL_DNS_SD, nsdListener) }

        awaitClose {
            subnetJob.cancel()
            ssdpJob.cancel()
            runCatching { nsdManager.stopServiceDiscovery(nsdListener) }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }

    private fun probeTcp(ip: String, port: Int, timeoutMs: Int): Int? = runCatching {
        Socket().use { it.connect(InetSocketAddress(ip, port), timeoutMs); port }
    }.getOrNull()

    private fun reverseDns(ip: String): String? = runCatching {
        val h = InetAddress.getByName(ip).canonicalHostName
        if (h.isNullOrBlank() || h == ip) null else h.substringBefore('.')
    }.getOrNull()

    private fun queryNetBiosName(ip: String): String? = runCatching {
        val query = byteArrayOf(
            0x80.toByte(), 0x94.toByte(), 0x00, 0x00, 0x00, 0x01,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x20,
            0x43, 0x4B, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
            0x41, 0x41, 0x00, 0x00, 0x21, 0x00, 0x01
        )
        DatagramSocket().use { sock ->
            sock.soTimeout = 280
            sock.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val resp = DatagramPacket(buf, buf.size)
            sock.receive(resp)
            if (resp.length >= 75 && (buf[56].toInt() and 0xFF) > 0) {
                String(buf, 57, 15, Charsets.US_ASCII).trim().takeIf { it.isNotBlank() }
            } else null
        }
    }.getOrNull()

    private suspend fun discoverSsdp(onFound: (DiscoveredDevice) -> Unit) = withContext(Dispatchers.IO) {
        val req = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
            "MAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaServer:1\r\n\r\n").toByteArray()
        runCatching {
            DatagramSocket().use { sock ->
                sock.soTimeout = 2500
                sock.send(DatagramPacket(req, req.size, InetAddress.getByName("239.255.255.250"), 1900))
                val end = System.currentTimeMillis() + 3000L
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(p)
                        val ip = p.address?.hostAddress ?: continue
                        val payload = String(p.data, 0, p.length, Charsets.UTF_8)
                        val server = payload.lines().firstOrNull { it.startsWith("SERVER:", true) }
                            ?.substringAfter(":")?.trim()?.take(40).orEmpty()
                        val loc = payload.lines().firstOrNull { it.startsWith("LOCATION:", true) }
                            ?.substringAfter(":")?.trim().orEmpty()
                        val locPort = runCatching { java.net.URL(loc).port.takeIf { it > 0 } }.getOrNull() ?: 8200
                        val resolvedName = if (loc.startsWith("http")) {
                            runCatching { UpnpDlnaClient().resolveDeviceInfo(loc, 3).getOrNull()?.friendlyName }.getOrNull()
                        } else null
                        val displayName = resolvedName?.takeIf { it.isNotBlank() } ?: server.ifBlank { "UPnP/DLNA 서버 ($ip)" }
                        onFound(DiscoveredDevice(displayName, "UPnP/DLNA", ip, locPort, loc.ifBlank { "UPnP/DLNA" }, loc))
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
    }
}
