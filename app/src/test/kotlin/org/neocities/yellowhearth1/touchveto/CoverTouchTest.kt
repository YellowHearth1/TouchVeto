package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverTouchTest {
    private val first = CoverTouch(swipe = 70f)
    private val second = CoverTouch(swipe = 70f)

    init {
        first.twin = second
        second.twin = first
        first.reachesShade = true
        second.reachesShade = true
    }

    @Test
    fun `near the shade the window hides from the touch until it has lost it`() {
        first.begin(0f, 1_000)
        assertTrue(first.hidden)
        assertFalse("no swipe, so the shade stays alone", first.lose(0f, 1_040))
        assertFalse(first.hidden)
    }

    @Test
    fun `a touch the system takes as a swipe closes the shade`() {
        first.begin(10f, 1_000)
        assertFalse(first.lose(80f, 1_040))
        first.begin(10f, 2_000)
        assertTrue(first.lose(81f, 2_040))
        assertFalse(first.hidden)
    }

    @Test
    fun `quick touches never find both windows gone`() {
        first.begin(0f, 1_000)
        second.begin(0f, 1_020)
        assertTrue(first.hidden)
        assertFalse(second.hidden)
        second.end(1_030)
        // The first one has been told to come back, but Android has not shown it yet.
        first.lose(0f, 1_040)
        second.begin(0f, 1_050)
        assertFalse(second.hidden)
        second.end(1_060)
        second.begin(0f, 1_040 + CoverTouch.RETURN_MS)
        assertTrue(second.hidden)
    }

    @Test
    fun `an end that comes after the time-out does no harm, and the next touch hides the window again`() {
        first.begin(0f, 1_000)
        first.end(1_200) // The time-out.
        assertFalse(first.lose(0f, 1_300))
        first.begin(0f, 1_400)
        assertTrue(first.hidden)
    }

    @Test
    fun `away from the shade the window holds the touch and never closes the shade`() {
        val alone = CoverTouch(swipe = 70f)
        alone.begin(0f, 1_000)
        assertFalse(alone.hidden)
        assertFalse(alone.lose(500f, 1_300))
    }

    @Test
    fun `where one window is enough near the shade, it holds the touch and closes the shade only after a swipe`() {
        val alone = CoverTouch(swipe = 70f).apply { reachesShade = true }
        alone.begin(0f, 1_000)
        assertFalse(alone.hidden)
        assertFalse(alone.lose(70f, 1_300))
        alone.begin(0f, 2_000)
        assertTrue(alone.lose(71f, 2_300))
    }
}
