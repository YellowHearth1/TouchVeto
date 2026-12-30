package org.neocities.yellowhearth1.touchveto

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

@OptIn(ExperimentalCoroutinesApi::class)
class ShadeClosingTest {
    /** The shade stayed open when a false touch slid down and was then held for longer than a swipe. */
    @Test
    fun `the shade is closed as long as nobody says that the false touch is over`() = runTest {
        val closings = mutableListOf<Long>()
        val closing = backgroundScope.launch { closeAgainAndAgain(untilStopped = true) { closings += currentTime } }
        advanceTimeBy(60_000)
        assertTrue("${closings.count { it < 1_500 }} at first", closings.count { it < 1_500 } >= 15)
        assertTrue(closings.zipWithNext().all { (one, next) -> next - one <= 500 })
        assertTrue(closings.last() >= 59_000)
        closing.cancel()
        val before = closings.size
        advanceTimeBy(5_000)
        assertEquals(before, closings.size)
    }

    @Test
    fun `where closing takes other windows along it ends with the swipe`() = runTest {
        var closings = 0
        closeAgainAndAgain(untilStopped = false) { closings++ }
        assertEquals(15, closings)
        assertEquals(1_500L, currentTime)
    }
}
