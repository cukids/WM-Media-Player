package com.appsonlab.watchmongplayer.data.cast

import android.content.Context
import android.net.wifi.WifiManager
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element

data class DlnaRendererDevice(
    val id: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String,
    val locationUrl: String,
    val avTransportControlUrl: String,
    val avTransportServiceType: String = "urn:schemas-upnp-org:service:AVTransport:1",
    val renderingControlUrl: String? = null,
    val renderingControlServiceType: String = "urn:schemas-upnp-org:service:RenderingControl:1"
)

data class DlnaPositionInfo(
    val positionMs: Long,
    val durationMs: Long
)

/**
 * Discovers UPnP/DLNA MediaRenderer devices (Samsung, LG, Sony TVs, Kodi, etc.)
 * via SSDP M-SEARCH and controls remote playback over AVTransport / RenderingControl SOAP.
 */
class DlnaCastController {
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun discoverRenderers(
        context: Context,
        timeoutMs: Long = 3200L
    ): List<DlnaRendererDevice> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifi?.createMulticastLock("watchmong-dlna-cast")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val locations = linkedSetOf<String>()
        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 500
                val group = InetAddress.getByName("239.255.255.250")
                val searchTargets = listOf(
                    "urn:schemas-upnp-org:device:MediaRenderer:1",
                    "urn:schemas-upnp-org:service:AVTransport:1"
                )
                for (st in searchTargets) {
                    val payload = buildString {
                        append("M-SEARCH * HTTP/1.1\r\n")
                        append("HOST: 239.255.255.250:1900\r\n")
                        append("MAN: \"ssdp:discover\"\r\n")
                        append("MX: 2\r\n")
                        append("ST: ").append(st).append("\r\n\r\n")
                    }.toByteArray(Charsets.UTF_8)
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, group, 1900))
                    }
                }

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        extractHeader(text, "LOCATION")?.let { loc ->
                            if (loc.startsWith("http://", ignoreCase = true) ||
                                loc.startsWith("https://", ignoreCase = true)
                            ) {
                                locations.add(loc)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        // Continue until deadline
                    } catch (_: IOException) {
                        break
                    }
                }
            }
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }

        val devices = mutableListOf<DlnaRendererDevice>()
        val seenIds = mutableSetOf<String>()
        for (loc in locations) {
            val device = runCatching { describeRenderer(loc) }.getOrNull() ?: continue
            if (seenIds.add(device.id)) {
                devices += device
            }
        }
        devices
    }

    suspend fun loadAndPlay(
        device: DlnaRendererDevice,
        streamUrl: String,
        title: String,
        mimeType: String,
        startPositionMs: Long = 0L
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val didl = buildDidlLite(streamUrl, title, mimeType)
            val setUriBody = """
                <u:SetAVTransportURI xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                    <CurrentURI>${escapeXml(streamUrl)}</CurrentURI>
                    <CurrentURIMetaData>${escapeXml(didl)}</CurrentURIMetaData>
                </u:SetAVTransportURI>
            """.trimIndent()
            soapCall(device.avTransportControlUrl, device.avTransportServiceType, "SetAVTransportURI", setUriBody)

            val playBody = """
                <u:Play xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                    <Speed>1</Speed>
                </u:Play>
            """.trimIndent()
            soapCall(device.avTransportControlUrl, device.avTransportServiceType, "Play", playBody)

            if (startPositionMs > 3_000L) {
                runCatching { seekInternal(device, startPositionMs) }
            }
            Unit
        }
    }

    suspend fun play(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = """
                <u:Play xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                    <Speed>1</Speed>
                </u:Play>
            """.trimIndent()
            soapCall(device.avTransportControlUrl, device.avTransportServiceType, "Play", body)
            Unit
        }
    }

    suspend fun pause(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = """
                <u:Pause xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                </u:Pause>
            """.trimIndent()
            soapCall(device.avTransportControlUrl, device.avTransportServiceType, "Pause", body)
            Unit
        }
    }

    suspend fun stop(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = """
                <u:Stop xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                </u:Stop>
            """.trimIndent()
            soapCall(device.avTransportControlUrl, device.avTransportServiceType, "Stop", body)
            Unit
        }
    }

    suspend fun seek(device: DlnaRendererDevice, positionMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { seekInternal(device, positionMs) }
    }

    suspend fun setVolume(device: DlnaRendererDevice, volumeFraction: Float): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val controlUrl = device.renderingControlUrl ?: return@runCatching
            val percent = (volumeFraction.coerceIn(0f, 1f) * 100f).toInt()
            val body = """
                <u:SetVolume xmlns:u="${device.renderingControlServiceType}">
                    <InstanceID>0</InstanceID>
                    <Channel>Master</Channel>
                    <DesiredVolume>$percent</DesiredVolume>
                </u:SetVolume>
            """.trimIndent()
            soapCall(controlUrl, device.renderingControlServiceType, "SetVolume", body)
            Unit
        }
    }

    suspend fun getPositionInfo(device: DlnaRendererDevice): DlnaPositionInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val body = """
                <u:GetPositionInfo xmlns:u="${device.avTransportServiceType}">
                    <InstanceID>0</InstanceID>
                </u:GetPositionInfo>
            """.trimIndent()
            val response = soapCall(device.avTransportControlUrl, device.avTransportServiceType, "GetPositionInfo", body)
            val relTime = extractXmlTag(response, "RelTime")
            val trackDuration = extractXmlTag(response, "TrackDuration")
            DlnaPositionInfo(
                positionMs = parseHmsToMs(relTime),
                durationMs = parseHmsToMs(trackDuration)
            )
        }.getOrNull()
    }

    private fun seekInternal(device: DlnaRendererDevice, positionMs: Long) {
        val target = formatMsToHms(positionMs.coerceAtLeast(0L))
        val body = """
            <u:Seek xmlns:u="${device.avTransportServiceType}">
                <InstanceID>0</InstanceID>
                <Unit>REL_TIME</Unit>
                <Target>$target</Target>
            </u:Seek>
        """.trimIndent()
        soapCall(device.avTransportControlUrl, device.avTransportServiceType, "Seek", body)
    }

    private fun describeRenderer(locationUrl: String): DlnaRendererDevice? {
        val req = Request.Builder().url(locationUrl).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val xml = resp.body?.string().orEmpty()
            if (xml.isBlank()) return null

            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val doc = factory.newDocumentBuilder().parse(xml.byteInputStream())
            val root = doc.documentElement ?: return null

            val base = root.firstChildText("URLBase").toHttpUrlOrNull() ?: resp.request.url
            val services = root.descendants("service")
            val avService = services.firstOrNull {
                it.firstChildText("serviceType").contains("AVTransport", ignoreCase = true)
            } ?: return null

            val avControlPath = avService.firstChildText("controlURL").takeIf { it.isNotBlank() } ?: return null
            val avControlUrl = base.resolve(avControlPath)?.toString() ?: return null
            val avType = avService.firstChildText("serviceType")
                .ifBlank { "urn:schemas-upnp-org:service:AVTransport:1" }

            val rcService = services.firstOrNull {
                it.firstChildText("serviceType").contains("RenderingControl", ignoreCase = true)
            }
            val rcControlUrl = rcService?.firstChildText("controlURL")
                ?.takeIf { it.isNotBlank() }
                ?.let { base.resolve(it)?.toString() }
            val rcType = rcService?.firstChildText("serviceType")
                ?.ifBlank { "urn:schemas-upnp-org:service:RenderingControl:1" }
                ?: "urn:schemas-upnp-org:service:RenderingControl:1"

            val friendlyName = root.descendants("friendlyName").firstOrNull()?.textContent?.trim().orEmpty()
            val manufacturer = root.descendants("manufacturer").firstOrNull()?.textContent?.trim().orEmpty()
            val modelName = root.descendants("modelName").firstOrNull()?.textContent?.trim().orEmpty()
            val udn = root.descendants("UDN").firstOrNull()?.textContent?.trim().orEmpty()

            return DlnaRendererDevice(
                id = udn.ifBlank { avControlUrl },
                friendlyName = friendlyName.ifBlank { modelName.ifBlank { "DLNA TV" } },
                manufacturer = manufacturer,
                modelName = modelName,
                locationUrl = locationUrl,
                avTransportControlUrl = avControlUrl,
                avTransportServiceType = avType,
                renderingControlUrl = rcControlUrl,
                renderingControlServiceType = rcType
            )
        }
    }

    private fun soapCall(controlUrl: String, serviceType: String, action: String, innerXml: String): String {
        val envelope = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
                <s:Body>
                    $innerXml
                </s:Body>
            </s:Envelope>
        """.trimIndent()
        val req = Request.Builder()
            .url(controlUrl)
            .header("SOAPACTION", "\"$serviceType#$action\"")
            .header("Content-Type", "text/xml; charset=\"utf-8\"")
            .post(envelope.toRequestBody("text/xml; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("DLNA $action 실패 (HTTP ${resp.code})")
            }
            return body
        }
    }

    private fun buildDidlLite(streamUrl: String, title: String, mimeType: String): String {
        val isAudio = mimeType.startsWith("audio/")
        val upnpClass = if (isAudio) "object.item.audioItem.musicTrack" else "object.item.videoItem.movie"
        val protocolInfo = "http-get:*:$mimeType:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        return """
            <DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
                <item id="0" parentID="-1" restricted="1">
                    <dc:title>${escapeXml(title)}</dc:title>
                    <upnp:class>$upnpClass</upnp:class>
                    <res protocolInfo="$protocolInfo">${escapeXml(streamUrl)}</res>
                </item>
            </DIDL-Lite>
        """.trimIndent()
    }

    private fun extractHeader(raw: String, name: String): String? {
        return raw.lineSequence()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("<(?:\\w+:)?$tag[^>]*>([^<]*)</(?:\\w+:)?$tag>", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun parseHmsToMs(hms: String?): Long {
        if (hms.isNullOrBlank()) return 0L
        val parts = hms.substringBefore('.').split(':')
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: return 0L
        val m = parts[1].toLongOrNull() ?: return 0L
        val s = parts[2].toLongOrNull() ?: return 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L
    }

    private fun formatMsToHms(ms: Long): String {
        val sec = ms / 1000L
        val h = sec / 3600L
        val m = (sec % 3600L) / 60L
        val s = sec % 60L
        return String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s)
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun Element.descendants(tag: String): List<Element> {
        val list = getElementsByTagName(tag)
        return (0 until list.length).mapNotNull { list.item(it) as? Element }
    }

    private fun Element.firstChildText(tag: String): String {
        val nodes = getElementsByTagName(tag)
        return if (nodes.length > 0) nodes.item(0)?.textContent?.trim().orEmpty() else ""
    }
}
