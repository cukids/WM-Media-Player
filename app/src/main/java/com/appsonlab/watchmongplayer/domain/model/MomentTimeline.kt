package com.appsonlab.watchmongplayer.domain.model

/** Absolute source times. The strip shows up to two minutes around the current scene. */
internal data class MomentTimeline(val duration: Long, val first: Long, val range: MomentRange) {
    val width get() = minOf(duration, MomentRange.MAX_MS)
    val last get() = first + width
    private val minimum get() = minOf(1000L, duration)

    fun moveStart(position: Long) = copy(range = range.copy(startMs = position.coerceIn(first, range.endMs - minimum)))
    fun moveEnd(position: Long) = copy(range = range.copy(endMs = position.coerceIn(range.startMs + minimum, last)))
    fun pan(delta: Long): MomentTimeline {
        val next = (first + delta).coerceIn(0, duration - width)
        val moved = next - first
        return copy(first = next, range = MomentRange(range.startMs + moved, range.endMs + moved))
    }

    companion object {
        fun open(position: Long, duration: Long): MomentTimeline {
            val range = MomentRange.at(position, duration)
            val width = minOf(duration, MomentRange.MAX_MS)
            val first = (range.startMs - width / 5).coerceIn(0, duration - width)
            return MomentTimeline(duration, first, range)
        }
    }
}
