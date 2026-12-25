package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.domain.model.MomentRange
import com.appsonlab.watchmongplayer.domain.model.MomentTimeline
import org.junit.Assert.*
import org.junit.Test

class MomentTimelineTest {
    @Test fun subSecondMovieIncludesItsLastSample() {
        val model = MomentTimeline.open(700, 710)
        assertEquals(MomentRange(0,710), model.range)
        assertEquals(model,model.moveEnd(22).moveStart(900).pan(200))
    }
    @Test fun startAndEndHandlesCannotCross() {
        val model = MomentTimeline.open(10_000,90_000)
        assertEquals(39_000,model.moveStart(55_000).range.startMs)
        assertEquals(11_000,model.moveEnd(2_000).range.endMs)
    }
    @Test fun panLongMovieToItsLastWindowWithoutChangingSelectionLength() {
        val initial = MomentTimeline.open(700_000,1_800_000)
        val end = initial.pan(10_000_000)
        assertEquals(1_800_000,end.last)
        assertEquals(initial.range.endMs-initial.range.startMs,end.range.endMs-end.range.startMs)
        assertEquals(0,end.pan(-10_000_000).first)
        assertEquals(end.last,end.moveEnd(Long.MAX_VALUE).range.endMs)
    }
    @Test fun noSelectionIncludesTimeOutsideItsVisibleWindowOrExceedsTwoMinutes() {
        for(duration in listOf(1L,760L,1000L,8000L,120_000L,179_999L,8_889_632L)) {
            for(position in listOf(0L,duration/2,duration-1,duration+5)) {
                val m = MomentTimeline.open(position,duration)
                for(t in listOf(m,m.moveStart(-100),m.moveEnd(duration+100),m.pan(-65_000),m.pan(250_000))) {
                    assertTrue(t.range.valid())
                    assertTrue(t.first >= 0 && t.last <= duration)
                    assertTrue(t.range.startMs >= t.first && t.range.endMs <= t.last)
                }
            }
        }
    }
}
