package com.appsonlab.watchmongplayer.data.network

import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType
import com.appsonlab.watchmongplayer.domain.model.RemoteBrowserEntry
import com.appsonlab.watchmongplayer.domain.model.SavedNetworkSource
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element

data class UpnpDeviceInfo(
    val friendlyName: String,
    val contentDirectoryControlUrl: String,
    val serviceType: String = "urn:schemas-upnp-org:service:ContentDirectory:1"
)

class UpnpDlnaClient {
    private val http = OkHttpClient.Builder().build()

    suspend fun resolveDeviceInfo(locationUrl: String, timeoutSec: Int = 10): Result<UpnpDeviceInfo> =
        withContext(Dispatchers.IO) { runCatching { describe(locationUrl.toHttpUrl(), timeoutSec) } }

    private fun describe(url: HttpUrl, timeout: Int): UpnpDeviceInfo {
        val (body, finalUrl) = request(Request.Builder().url(url).build(), timeout)
        val root = xml(body)
        val service = root.descendants("service").firstOrNull {
            it.childText("serviceType").matches(serviceUrn)
        } ?: error("이 UPnP 기기는 ContentDirectory를 제공하지 않습니다.")
        val base = root.childText("URLBase").toHttpUrlOrNull() ?: finalUrl
        val control = base.resolve(service.childText("controlURL").takeIf { it.isNotBlank() }
            ?: error("UPnP 제어 주소가 없습니다.")) ?: error("UPnP 제어 주소를 해석할 수 없습니다.")
        val name = root.descendants("friendlyName").firstOrNull()?.textContent?.trim().orEmpty()
        return UpnpDeviceInfo(name.ifBlank { "UPnP/DLNA 서버" }, control.toString(), service.childText("serviceType"))
    }

    private fun server(source: SavedNetworkSource, timeout: Int): UpnpDeviceInfo {
        val host = source.host.trim()
        val origin = host.toHttpUrlOrNull() ?: HttpUrl.Builder().scheme("http")
            .host(host.removePrefix("[").removeSuffix("]")).port(source.port).build()
        val supplied = source.shareOrPath.trim().toHttpUrlOrNull()
        val endpoint = supplied ?: origin.takeIf { it.encodedPath != "/" }
        val candidates = buildList {
            if (endpoint != null) add(endpoint)
            listOf("rootDesc.xml", "DeviceDescription.xml", "description.xml").forEach {
                add(origin.newBuilder().encodedPath("/$it").query(null).build())
            }
        }.distinct()
        var failure: Throwable? = null
        for (url in candidates) {
            val result = runCatching { describe(url, timeout) }
            if (result.isSuccess) return result.getOrThrow()
            failure = result.exceptionOrNull()
            if (url == endpoint && (url.encodedPath.contains("ContentDirectory", ignoreCase = true) ||
                    url.encodedPath.contains("/ctl/"))) {
                return UpnpDeviceInfo(source.name, url.toString())
            }
        }
        throw IOException("UPnP 기기 설명을 읽지 못했습니다. 검색 결과의 UPnP 항목을 다시 연결하거나 설명 XML 주소를 확인하세요.", failure)
    }

    private data class Entry(
        val id: String,
        val name: String,
        val container: Boolean,
        val kind: String,
        val stream: HttpUrl? = null,
        val size: Long = 0
    ) {
        val storage get() = kind.startsWith("object.container.storageFolder", true)
        val category get() = kind.isNotEmpty() && !storage && kind != "object.container"
        fun external() = RemoteBrowserEntry(name, id, container, size, stream?.toString())
    }

    private class Catalog(val device: UpnpDeviceInfo, val timeout: Int) {
        val entries = mutableMapOf<String, List<Entry>>()
    }

    private suspend fun children(catalog: Catalog, id: String): List<Entry> {
        catalog.entries[id]?.let { return it }
        val control = catalog.device.contentDirectoryControlUrl.toHttpUrl()
        val service = catalog.device.serviceType
        val result = LinkedHashMap<Pair<Boolean, String>, Entry>()
        var index = 0
        val seenPages = mutableSetOf<List<Pair<String, String>>>()
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val body = """<?xml version="1.0" encoding="utf-8"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
                <u:Browse xmlns:u="$service"><ObjectID>${escape(id)}</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>
                <Filter>*</Filter><StartingIndex>$index</StartingIndex><RequestedCount>128</RequestedCount>
                <SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>""".trimIndent()
            val req = Request.Builder().url(control).header("SOAPACTION", "\"$service#Browse\"")
                .post(body.toRequestBody("text/xml; charset=utf-8".toMediaType())).build()
            val soap = xml(request(req, catalog.timeout).first)
            val response = soap.descendants("BrowseResponse").firstOrNull() ?: soap
            val payload = response.childElements().firstOrNull { it.tag() == "Result" }
                ?: throw IOException("UPnP 서버가 폴더 조회 결과를 반환하지 않았습니다.")
            val didl = payload.childElements().firstOrNull() ?: payload.textContent.trim().takeIf { it.isNotEmpty() }?.let(::xml)
            val rows = didl?.childElements().orEmpty()
            if (!seenPages.add(rows.map { row ->
                row.tag() to row.getAttribute("id").ifBlank { row.textContent }
            })) break
            for (row in rows) {
                parseEntry(row, control)?.let { item -> result.putIfAbsent(item.container to item.id, item) }
            }
            val count = response.childText("NumberReturned").toIntOrNull() ?: rows.size
            val total = response.childText("TotalMatches").toIntOrNull()
            if (count <= 0 || (total != null && total > 0 && index + count >= total) ||
                (total == null && count < 128)) break
            index += count
        }
        return result.values.toList().also { catalog.entries[id] = it }
    }

    private fun parseEntry(row: Element, control: HttpUrl): Entry? {
        val id = row.getAttribute("id")
        val kind = row.childText("class")
        val title = row.childText("title")
        return when (row.tag()) {
            "container" -> id.takeIf { it.isNotEmpty() }?.let { Entry(it, title.ifBlank { it }, true, kind) }
            "item" -> {
                val candidates = row.childElements().filter { it.tag() == "res" }.mapNotNull { resource ->
                    val url = control.resolve(resource.textContent.trim()) ?: return@mapNotNull null
                    val protocol = resource.getAttribute("protocolInfo")
                    val playable = protocol.contains(":video/", true) || protocol.contains(":audio/", true) ||
                        kind.startsWith("object.item.audioItem", true) ||
                        FilenameParser.isAudioFilename(url.pathSegments.lastOrNull().orEmpty()) ||
                        kind.startsWith("object.item.videoItem", true) ||
                        url.pathSegments.lastOrNull()?.substringAfterLast('.')?.lowercase() in extensions
                    if (playable && (protocol.isBlank() || protocol.startsWith("http-get:", true))) {
                        url to resource.getAttribute("size").toLongOrNull().orZero()
                    } else null
                }
                val (url, size) = candidates.firstOrNull() ?: return null
                Entry(id.ifEmpty { url.toString() }, title.ifBlank { url.pathSegments.lastOrNull().orEmpty() },
                    false, kind, url, size)
            }
            else -> null
        }
    }

    private suspend fun rootFolders(catalog: Catalog): List<Entry> {
        val root = children(catalog, "0")
        val folders = root.filter { it.container }
        val grouped = folders.any { it.nameKey() in videoRoots } &&
            folders.any { it.nameKey() in otherMediaRoots }
        val wrappers = ArrayDeque<Pair<Entry, Int>>()
        val routes = folders.filter { (!it.storage && it.routingName()) || (grouped && it.nameKey() in videoRoots) }
        routes.forEach { wrappers.add(it to 0) }
        val connected = folders.filter {
            it !in routes && !(grouped && it.nameKey() in otherMediaRoots) &&
                (it.storage || (!it.category && !it.virtualName()))
        }
        val found = linkedMapOf<String, Entry>()
        val visited = mutableSetOf("0")
        while (wrappers.isNotEmpty() && visited.size < 24) {
            val (folder, depth) = wrappers.removeFirst()
            if (!visited.add(folder.id)) continue
            val nested = try {
                children(catalog, folder.id)
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            for (entry in nested) {
                when {
                    entry.container && folder.nameKey() in videoRoots && entry.nameKey() in folderSelectors ->
                        wrappers.add(entry to depth + 1)
                    entry.storage || !entry.container -> found[entry.id] = entry
                    !entry.category && !entry.virtualName() && !entry.routingName() -> found[entry.id] = entry
                    entry.routingName() && depth < 3 -> wrappers.add(entry to depth + 1)
                }
            }
        }
        val real = (root.filterNot { it.container } + connected + found.values).distinctBy { it.container to it.id }
        if (real.isNotEmpty() || root.isEmpty()) return real
        error("이 UPnP 서버가 저장소 폴더를 공개하지 않습니다. NAS의 DLNA 공유 폴더 설정을 확인하거나 FTP·SMB로 연결하세요.")
    }

    private fun Entry.nameKey() = name.trim().lowercase()
    private fun Entry.routingName() = nameKey() in folderSelectors || nameKey() in videoRoots

    private fun Entry.virtualName() = name.trim().lowercase() in setOf(
        "music", "pictures", "photos", "audio", "playlists", "all", "all video", "all videos", "all movies",
        "recently added", "last played", "in progress", "by date", "by year", "by genre", "genre", "genres",
        "by actor", "actor", "director", "artist", "album", "음악", "사진", "최근 추가", "최근 추가된 항목",
        "모든 동영상", "전체 동영상", "모든 비디오", "장르", "연도", "재생 목록"
    )

    suspend fun browseUpnpDirectory(source: SavedNetworkSource, rawObjectId: String, timeoutSec: Int = 15):
        Result<List<RemoteBrowserEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val catalog = Catalog(server(source, timeoutSec), timeoutSec)
            val id = rawObjectId.ifBlank { "0" }
            val rows = if (id == "0") rootFolders(catalog) else children(catalog, id)
            rows.sortedWith(compareByDescending<Entry> { it.container }.thenBy { it.name.lowercase() })
                .map(Entry::external)
        }
    }

    suspend fun scanVideos(source: SavedNetworkSource): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val catalog = Catalog(server(source, 15), 15)
            val output = mutableListOf<MediaItem>()
            val folders = ArrayDeque<Pair<Entry, String>>()
            rootFolders(catalog).forEach { folders.add(it to source.name) }
            val visited = mutableSetOf("0")
            while (folders.isNotEmpty()) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val (entry, parent) = folders.removeFirst()
                if (entry.container) {
                    if (visited.add(entry.id)) children(catalog, entry.id).forEach { child ->
                        folders.add(child to entry.name)
                    }
                    continue
                }
                val uri = entry.stream?.toString() ?: continue
                val parsed = FilenameParser.parse(entry.name)
                output.add(MediaItem(
                    id = "dlna_${source.id}_${uri.hashCode()}", title = entry.name.substringBeforeLast('.', entry.name),
                    originalFilename = entry.name, year = parsed.year, mediaType = if (entry.kind.startsWith("object.item.audioItem", true) || FilenameParser.isAudioFilename(entry.name)) "오디오" else if (parsed.season == null) "영화" else "드라마",
                    season = parsed.season, episode = parsed.episode, uri = uri, networkSourceId = source.id,
                    sourceType = MediaSourceType.NETWORK, sourceLabel = "${source.name} (UPnP/DLNA)",
                    folderLabel = parent, sizeBytes = entry.size
                ))
            }
            output.distinctBy { it.uri }
        }
    }

    private fun request(request: Request, timeout: Int): Pair<String, HttpUrl> {
        val client = http.newBuilder().callTimeout(timeout.toLong(), TimeUnit.SECONDS).build()
        return client.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("UPnP 서버 응답 HTTP ${it.code}")
            val bytes = it.peekBody(8 * 1024 * 1024 + 1L)
            check(bytes.contentLength() <= 8 * 1024 * 1024) { "UPnP 응답 크기를 초과했습니다." }
            bytes.string() to it.request.url
        }
    }

    private fun xml(value: String): Element {
        require(!value.contains("<!DOCTYPE", true) && !value.contains("<!ENTITY", true))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
        return factory.newDocumentBuilder().parse(org.xml.sax.InputSource(value.reader())).documentElement
    }

    private fun Element.tag() = localName ?: tagName.substringAfter(':')
    private fun Element.childElements() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
    private fun Element.childText(name: String) = childElements().firstOrNull { it.tag() == name }?.textContent?.trim().orEmpty()
    private fun Element.descendants(name: String) = getElementsByTagNameNS("*", name).let { list ->
        (0 until list.length).mapNotNull { list.item(it) as? Element }
    }
    private fun Long?.orZero() = this ?: 0L
    private fun escape(value: String) = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private companion object {
        val serviceUrn = Regex("""urn:schemas-upnp-org:service:ContentDirectory:[1-9][0-9]*""")
        val folderSelectors = setOf("folder", "folders", "browse folders", "browse by folder", "by folder",
            "video folders", "folder view", "폴더", "폴더별", "폴더 탐색", "동영상 폴더")
        val videoRoots = setOf("video", "videos", "video station", "동영상", "비디오")
        val otherMediaRoots = setOf("music", "audio", "pictures", "photos", "photo", "음악", "사진")
        val extensions = setOf("mkv", "mp4", "avi", "mov", "ts", "webm", "m4v", "mpeg", "mpg")
    }
}
