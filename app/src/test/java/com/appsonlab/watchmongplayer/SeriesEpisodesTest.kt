package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.data.metadata.parseWatchmongSeason
import com.appsonlab.watchmongplayer.domain.model.*
import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class SeriesEpisodesTest {
    private fun file(name: String, parent: String = "") = MediaItem(id=parent+name, title=name, originalFilename=name,
        uri="content://media/$name", sourceType=MediaSourceType.LOCAL,sourceLabel="이 기기",folderLabel=parent)

    @Test fun identifiesSeasonAndEpisodeWithoutGroupingMoviesOrMusic() {
        for ((name,pair) in listOf("안개.시즌2.제3회.mkv" to (2 to 3), "안개.S02E03.mkv" to (2 to 3),
            "안개.2x03.mp4" to (2 to 3), "안개.E03.1080p.mp4" to (1 to 3), "안개.3화.mkv" to (1 to 3))) {
            val ref = file(name).seriesEpisode()!!
            assertEquals(name, "안개",ref.title); assertEquals(pair,ref.season to ref.number)
        }
        assertEquals("안개", file("03.mp4","Shows/안개/Season 2").seriesEpisode()?.title)
        assertNull(file("Movie.2025.1080p.mp4").seriesEpisode())
        assertNull(file("03.mp4","Camera").seriesEpisode())
        assertNull(file("안개.S01E01.flac").seriesEpisode())
    }

    @Test fun oneSeriesRowRetainsEveryEpisodeAndNextSkipsDuplicateEditions() {
        val a=file("Mist.S01E02.mkv"); val b=file("Mist.S01E10.mkv"); val c=file("Mist.S02E01.mkv")
        val duplicate=file("Mist.S01E02.1080p.mp4"); val movie=file("Mist.2025.mp4")
        val files=listOf(c,movie,b,duplicate,a)
        val shelves=seriesShelves(files) { it.seriesEpisode() }
        assertEquals(listOf(4,1),shelves.map { it.members.size })
        val queue=seriesFiles(a, files)
        assertEquals(listOf(2,2,10,1),queue.map { it.seriesEpisode()?.number })
        assertEquals(b.id,nextEpisode(a,queue)?.id)
        assertEquals(c.id,nextEpisode(b,queue)?.id)
        assertNull(nextEpisode(c,queue))
        assertNull(nextEpisode(movie,queue))
    }

    @Test fun readsEpisodeOverviewForRequestedSeasonAndRejectsAnotherWork() {
        val base="https://watchmong.com"
        val page="$base/movie.php?id=42&media=tv&season=2"
        val html="""<section><a href="movie.php?id=42&amp;media=tv&amp;season=2" style="background:var(--accent)">시즌 2</a>
            <p>시리즈 전체 소개</p><div id="wmEpList"><div class="wm-ep-row"><div class="wm-ep-still">
            <img src="https://image.tmdb.org/t/p/w185/example.jpg"></div><div><div><span>3화</span><span>새 출발</span></div>
            <p>세 번째 회차의 줄거리</p></div></div></div></section>"""
        val doc=Jsoup.parse(html,page)
        val result=parseWatchmongSeason(doc,base,"42",2)
        assertEquals("새 출발",result.episodes.single().title)
        assertEquals("세 번째 회차의 줄거리",result.episodes.single().synopsis)
        assertEquals(3,result.episodes.single().number)
        assertThrows(IllegalArgumentException::class.java) { parseWatchmongSeason(doc,base,"43",2) }
        assertTrue(parseWatchmongSeason(Jsoup.parse(html.replace("season=2","season=1"),page),base,"42",2).episodes.isEmpty())
    }
}
