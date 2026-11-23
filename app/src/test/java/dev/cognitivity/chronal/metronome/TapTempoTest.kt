package dev.cognitivity.chronal.metronome

import org.junit.Assert.*
import org.junit.Test

class TapTempoTest {
    @Test fun setsTempoFromTwoTapsAndAveragesRecentIntervals() {
        val tapper = TapTempo()
        assertNull(tapper.tap(0))
        assertEquals(120f, tapper.tap(500)!!, 0.001f)
        assertEquals(100f, tapper.tap(1200)!!, 0.001f)
    }

    @Test fun resetsAfterPause() {
        val tapper = TapTempo()
        tapper.tap(0)
        tapper.tap(500)
        assertNull(tapper.tap(4000))
        assertEquals(60f, tapper.tap(5000)!!, 0.001f)
    }

    @Test fun ignoresAccidentalDoubleTaps() {
        val tapper = TapTempo()
        tapper.tap(0)
        assertNull(tapper.tap(30))
        assertEquals(120f, tapper.tap(500)!!, 0.001f)
    }

    @Test fun retainsOnlyEightRecentIntervals() {
        val tapper = TapTempo()
        tapper.tap(0)
        tapper.tap(1000)
        repeat(8) { tapper.tap(1500L + it * 500) }
        assertEquals(120f, tapper.tap(5500)!!, 0.001f)
    }
}
