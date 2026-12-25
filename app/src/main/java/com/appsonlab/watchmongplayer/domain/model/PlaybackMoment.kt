package com.appsonlab.watchmongplayer.domain.model

import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
data class MomentRange(val startMs: Long, val endMs: Long) {
    fun valid() = startMs >= 0 && endMs > startMs && endMs - startMs <= MAX_MS

    companion object {
        const val MAX_MS = 120_000L

        fun at(positionMs: Long, durationMs: Long): MomentRange {
            require(durationMs > 0)
            val start = positionMs.coerceIn(0, (durationMs - 1000L).coerceAtLeast(0))
            return MomentRange(start, start + (durationMs - start).coerceAtMost(30_000L))
        }
    }
}

@Serializable
data class PlaybackMoment(
    val id: String,
    val media: MediaItem,
    val title: String,
    val range: MomentRange
)

data class MomentLink(val fingerprint: String, val size: Long, val range: MomentRange) {
    val url get() = "watchmongplayer://moment/v1/$fingerprint/$size/${range.startMs}/${range.endMs}"

    fun matches(item: MediaItem) = (size == 0L || item.sizeBytes <= 0 || item.sizeBytes == size) &&
        fingerprint == fingerprint(item)

    companion object {
        private val format = Regex("""watchmongplayer://moment/v1/([a-f0-9]{64})/([0-9]{1,19})/([0-9]{1,15})/([0-9]{1,15})""")
        private fun fingerprint(media: MediaItem): String {
            val name = media.originalFilename.substringAfterLast('/').substringAfterLast('\\').trim().lowercase(Locale.ROOT)
            return MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).joinToString("") {
                val n = it.toInt() and 255
                "${"0123456789abcdef"[n ushr 4]}${"0123456789abcdef"[n and 15]}"
            }
        }
        fun from(moment: PlaybackMoment) = MomentLink(fingerprint(moment.media), moment.media.sizeBytes.coerceAtLeast(0), moment.range)
        fun parse(value: String): MomentLink? {
            val match = format.matchEntire(value) ?: return null
            val size = match.groupValues[2].toLongOrNull() ?: return null
            val range = MomentRange(match.groupValues[3].toLong(), match.groupValues[4].toLong())
            return if (range.valid()) MomentLink(match.groupValues[1], size, range) else null
        }
        fun fromText(text: CharSequence?) = text?.take(16_384)?.splitToSequence(Regex("""\s+"""))?.firstNotNullOfOrNull(::parse)
    }
}
