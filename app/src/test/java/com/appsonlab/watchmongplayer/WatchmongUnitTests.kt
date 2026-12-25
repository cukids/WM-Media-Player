package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.data.subtitle.SubtitleProcessor
import com.appsonlab.watchmongplayer.domain.parser.FilenameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchmongUnitTests {
    @Test
    fun parsesTitleAndYear() {
        val parsed = FilenameParser.parse("Seoul.Spring.2023.1080p.WEB-DL.mkv")
        assertEquals("Seoul Spring", parsed.cleanTitle)
        assertEquals(2023, parsed.year)
    }

    @Test
    fun convertsSmiToSrt() {
        val smi = "<SAMI><BODY><SYNC Start=1000><P>테스트</P><SYNC Start=3000><P>&nbsp;</P></BODY></SAMI>"
        assertTrue(SubtitleProcessor.convertSmiToSrt(smi).contains("00:00:01,000 --> 00:00:03,000"))
    }

    @Test
    fun shiftsSubtitleEarlierAndLaterFromTheSameBaseFile() {
        val directory = java.nio.file.Files.createTempDirectory("subtitle-sync").toFile()
        try {
            val source = directory.resolve("base.srt").apply {
                writeText("1\n00:00:01,250 --> 00:00:02,750\n테스트\n")
            }
            val output = directory.resolve("shifted.srt")
            SubtitleProcessor.applySyncOffsetToSrt(source, 100L, output)
            assertTrue(output.readText().contains("00:00:01,350 --> 00:00:02,850"))
            SubtitleProcessor.applySyncOffsetToSrt(source, -500L, output)
            assertTrue(output.readText().contains("00:00:00,750 --> 00:00:02,250"))
            assertTrue(source.readText().contains("00:00:01,250 --> 00:00:02,750"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
