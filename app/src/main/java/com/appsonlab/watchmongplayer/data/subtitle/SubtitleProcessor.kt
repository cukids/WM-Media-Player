package com.appsonlab.watchmongplayer.data.subtitle

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

object SubtitleProcessor {

    private val cp949: Charset = runCatching { Charset.forName("x-windows-949") }
        .getOrElse { Charset.forName("EUC-KR") }

    private val srtTimeLineRegex = Regex(
        "(\\d{2}):(\\d{2}):(\\d{2}),(\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2}),(\\d{3})"
    )
    private val smiSyncRegex = Regex("(?is)<SYNC\\s+Start\\s*=\\s*\"?(\\d+)\"?[^>]*>(.*?)(?=<SYNC|</BODY|\\Z)")

    fun decodeToUtf8String(rawBytes: ByteArray): Pair<String, String> {
        if (rawBytes.size >= 3 &&
            rawBytes[0] == 0xEF.toByte() &&
            rawBytes[1] == 0xBB.toByte() &&
            rawBytes[2] == 0xBF.toByte()
        ) {
            return String(rawBytes, 3, rawBytes.size - 3, StandardCharsets.UTF_8) to "UTF-8 (BOM)"
        }

        val utf8Decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        return try {
            utf8Decoder.decode(ByteBuffer.wrap(rawBytes)).toString() to "UTF-8"
        } catch (_: CharacterCodingException) {
            String(rawBytes, cp949) to "CP949 → UTF-8"
        }
    }

    fun normalizeToUtf8SrtFile(
        rawBytes: ByteArray,
        originalFilename: String,
        outputDir: File
    ): Pair<File, String> {
        outputDir.mkdirs()
        val (decoded, encodingLabel) = decodeToUtf8String(rawBytes)
        val isSmi = originalFilename.endsWith(".smi", ignoreCase = true) ||
            decoded.contains("<SAMI", ignoreCase = true)
        val srtContent = if (isSmi) convertSmiToSrt(decoded) else decoded
        val safeBase = originalFilename
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9가-힣._-]"), "_")
            .ifBlank { "subtitle" }
        val outFile = File(outputDir, "${safeBase}.srt")
        outFile.writeText(srtContent, Charsets.UTF_8)
        return outFile to (if (isSmi) "$encodingLabel · SMI→SRT" else encodingLabel)
    }

    fun convertSmiToSrt(smiContent: String): String {
        val entries = mutableListOf<Pair<Long, String>>()
        for (match in smiSyncRegex.findAll(smiContent)) {
            val startMs = match.groupValues[1].toLongOrNull() ?: continue
            val rawBody = match.groupValues[2]
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .trim()
            entries.add(startMs to rawBody)
        }
        val sb = StringBuilder()
        var index = 1
        for (i in entries.indices) {
            val (startMs, text) = entries[i]
            if (text.isBlank()) continue
            val endMs = (entries.getOrNull(i + 1)?.first ?: (startMs + 3500L)).coerceAtLeast(startMs + 500L)
            sb.append(index++).append("\n")
            sb.append(formatSrtTime(startMs)).append(" --> ").append(formatSrtTime(endMs)).append("\n")
            sb.append(text).append("\n\n")
        }
        return sb.toString()
    }

    fun applySyncOffsetToSrt(sourceSrtFile: File, offsetMs: Long, outputFile: File): File {
        if (offsetMs == 0L) return sourceSrtFile
        val text = sourceSrtFile.readText(Charsets.UTF_8)
        val shifted = srtTimeLineRegex.replace(text) { m ->
            val start = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val end = toMillis(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            val newStart = (start + offsetMs).coerceAtLeast(0L)
            val newEnd = (end + offsetMs).coerceAtLeast(newStart + 100L)
            "${formatSrtTime(newStart)} --> ${formatSrtTime(newEnd)}"
        }
        outputFile.parentFile?.mkdirs()
        outputFile.writeText(shifted, Charsets.UTF_8)
        return outputFile
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        return String.format(
            "%02d:%02d:%02d,%03d",
            safe / 3_600_000L,
            (safe % 3_600_000L) / 60_000L,
            (safe % 60_000L) / 1_000L,
            safe % 1_000L
        )
    }
}
