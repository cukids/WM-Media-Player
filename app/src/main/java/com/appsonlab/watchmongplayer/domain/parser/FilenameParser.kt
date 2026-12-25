package com.appsonlab.watchmongplayer.domain.parser

data class ParsedMediaName(
    val cleanTitle: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null
)

object FilenameParser {

    private val extensionRegex = Regex("(?i)\\.(mkv|mp4|avi|mov|wmv|ts|m4v|webm|m3u8|mpg|mpeg|3gp|3g2|flv|asf|vob|m2ts|mts|ogv|rmvb)$")
    private val seasonEpisodeRegex = Regex("""(?i)(?<![A-Za-z0-9])(?:S|Season\s*|시즌\s*)(\d{1,2})(?:[ ._\-]*(?:Episode|EP?|제)\s*|[ ._\-]+)(\d{1,3})(?:화|회)?(?!\d)""")
    private val crossEpisode = Regex("""(?i)(?<![A-Za-z0-9])(\d{1,2})x(\d{2,3})(?!\d)""")
    private val episodeRegex = Regex("""(?i)(?:^|\s|[.\[(])(?:EP?\s*(\d{1,3})(?!\d)|(?:제\s*)?(\d{1,3})\s*(?:화|회)(?=\s|$|[.\])]))""")
    private val yearRegex = Regex("""(?<![\p{L}\d])(?:19|20)\d{2}(?![\p{L}\d])""")
    private val releaseTagsRegex = Regex(
        "(?i)\\b(2160p|1080p|720p|480p|4k|uhd|web-dl|webrip|bluray|bdrip|hdr|hevc|x265|x264|h264|h265|aac|dts|ac3|10bit|remux|kor|eng)\\b.*"
    )
    private val bracketedTitle = Regex("""^\s*\[([^\]]+)]\s*(?=(?:\(|\[)?(?:19|20)\d{2}\b)""")
    private val leadingReleaseGroup = Regex("""^\s*(?:\[[^\]]+\]\s*)+(?=\p{L})""")
    private val bracketSuffixRegex = Regex("[\\(\\[].*$")

    private val audioExtension = Regex("""(?i)\.(flac|oga|ogg|opus|mp3|m4a|aac|wav|alac)$""")

    fun isAudioFilename(filename: String) = audioExtension.containsMatchIn(filename)
    fun isPlayableFilename(filename: String) = isVideoFilename(filename) || isAudioFilename(filename)

    fun isVideoFilename(filename: String): Boolean = extensionRegex.containsMatchIn(filename)

    fun parse(filename: String): ParsedMediaName {
        val withoutExt = filename.replace(extensionRegex, "").replace(audioExtension, "")
        val normalized = withoutExt.replace('.', ' ').replace('_', ' ').trim()
            .replaceFirst(bracketedTitle, "$1 ")
            .replaceFirst(leadingReleaseGroup, "")

        val seMatch = seasonEpisodeRegex.find(normalized) ?: crossEpisode.find(normalized)
        val episodeMatch = if (seMatch == null) episodeRegex.find(normalized) else null
        val season = seMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val episode = seMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: episodeMatch?.groupValues?.drop(1)?.firstNotNullOfOrNull { it.toIntOrNull() }

        val episodeStart = (seMatch ?: episodeMatch)?.range?.first
        val yearMatch = yearRegex.findAll(normalized).firstOrNull {
            normalized.take(it.range.first).any(Char::isLetterOrDigit) &&
                (episodeStart == null || it.range.first < episodeStart)
        }
        val year = yearMatch?.value?.toIntOrNull()

        val titleEnd = minOf(episodeStart ?: normalized.length, yearMatch?.range?.first ?: normalized.length)
        val titleCandidate = normalized.substring(0, titleEnd)
            .replace(releaseTagsRegex, "")
            .replace(bracketSuffixRegex, "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '.')

        return ParsedMediaName(
            cleanTitle = titleCandidate.ifBlank { withoutExt },
            year = year,
            season = season,
            episode = episode
        )
    }

    fun subtitleQuery(input: String): ParsedMediaName {
        val raw = input.trim()
        val parsed = parse(raw)
        val hasReleaseTag = releaseTagsRegex.containsMatchIn(raw.replace('.', ' '))
        val hasYearSuffix = Regex("""\((?:19|20)\d{2}\)$""").containsMatchIn(raw)
        return if (isVideoFilename(raw) || parsed.episode != null || hasReleaseTag || hasYearSuffix) parsed
        else ParsedMediaName(raw)
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalMin = (durationMs / 60_000L).toInt()
        val hours = totalMin / 60
        val mins = totalMin % 60
        return if (hours > 0) "${hours}시간 ${mins}분" else "${mins}분"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format("%.2f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("%.1f MB", mb)
    }
}
