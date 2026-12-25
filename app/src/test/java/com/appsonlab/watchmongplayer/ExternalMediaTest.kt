package com.appsonlab.watchmongplayer

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.junit.Assert.*
import org.junit.Test

class ExternalMediaTest {
    @Test fun mediaActionsAreRegisteredOnThePlayerActivity() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        fun Element.children(tag: String): List<Element> {
            val nodes = getElementsByTagName(tag)
            return (0 until nodes.length).map { nodes.item(it) as Element }
        }
        val player = document.documentElement.children("activity").single { it.getAttribute("android:name") == ".MainActivity" }
        val filters = player.children("intent-filter")
        fun registered(action: String, type: String, scheme: String? = null) = filters.any { filter ->
            filter.children("action").any { it.getAttribute("android:name") == "android.intent.action.$action" } &&
                filter.children("category").any { it.getAttribute("android:name") == "android.intent.category.DEFAULT" } &&
                filter.children("data").any { it.getAttribute("android:mimeType") == type } &&
                (scheme == null || filter.children("data").any { it.getAttribute("android:scheme") == scheme })
        }
        for (mime in listOf("video/*", "audio/*", "application/ogg", "application/x-flac")) {
            assertTrue(registered("VIEW", mime, "content"))
            assertTrue(registered("SEND", mime))
            assertTrue(registered("SEND_MULTIPLE", mime))
        }
        assertTrue(registered("SEND", "text/plain"))
        assertFalse(registered("VIEW", "*/*"))
        assertFalse(registered("SEND_MULTIPLE", "text/plain"))
    }

    @Test fun sharedCaptionAndLinkPreserveStreamParameters() {
        assertEquals("https://cdn.example/movie.mp4?expires=12&sig=abc",
            sharedVideoUrl("영화 링크\nhttps://cdn.example/movie.mp4?expires=12&sig=abc"))
    }

    @Test fun youtubeLinksUseExistingVideoPolicy() {
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk&t=42",
            sharedVideoUrl("작품 보기 https://youtu.be/abcdefghijk?t=42"))
    }

    @Test fun nonMediaTextAndCredentialLinksAreRejected() {
        for (text in listOf(null, "영화", "file:///private/movie.mp4", "javascript:void(0)", "https://name:pass@host/video")) {
            assertNull(sharedVideoUrl(text))
        }
    }

    @Test fun mediaTypeMatchesPublishedTypes() {
        for (type in listOf("video/mp4", "video/*", "audio/flac", "application/ogg", "application/x-flac", "Audio/MPEG;version=1")) {
            assertTrue(isExternalMediaType(type))
        }
        for (type in listOf(null, "image/jpeg", "text/html", "application/pdf", "*/*")) {
            assertFalse(isExternalMediaType(type))
        }
    }
}
