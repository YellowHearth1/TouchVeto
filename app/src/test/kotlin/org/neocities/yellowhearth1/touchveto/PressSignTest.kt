package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertEquals
import org.junit.Test

class PressSignTest {
    private val sign = PressSign()
    private val shown = PressSign.SHOWN_MS

    @Test
    fun `there is no sign without a touch`() {
        assertEquals(0, sign.timeLeft(5))
        sign.end("a cover without a touch", 5)
        assertEquals(0, sign.timeLeft(5))
    }

    @Test
    fun `it stays for a while after a touch whose end nobody sees`() {
        sign.begin("cover", 1000)
        sign.end("cover", 1002) // The cover has hidden itself and lost the touch.
        assertEquals(shown, sign.timeLeft(1002))
        assertEquals(1, sign.timeLeft(1002 + shown - 1))
        assertEquals(0, sign.timeLeft(1002 + shown))
        assertEquals(0, sign.timeLeft(1002 + 5 * shown))
    }

    @Test
    fun `it stays as long as a cover holds the touch, and a while after`() {
        sign.begin("cover", 1000)
        assertEquals(shown, sign.timeLeft(1000 + 5 * shown))
        sign.end("cover", 1000 + 5 * shown)
        assertEquals(0, sign.timeLeft(1000 + 6 * shown))
    }

    @Test
    fun `a new touch makes the time longer, so the sign does not blink`() {
        for (time in 0..50_000L step shown / 2) {
            sign.begin("cover", time)
            sign.end("cover", time + 1)
            assertEquals(shown / 2 + 1, sign.timeLeft(time + shown / 2))
        }
    }

    @Test
    fun `the end of one touch does not end another one`() {
        sign.begin("camera", 0)
        sign.begin("its twin", 10)
        sign.end("camera", 20)
        sign.end("camera", 30)
        assertEquals(shown, sign.timeLeft(20 + 2 * shown))
        sign.end("its twin", 40)
        assertEquals(0, sign.timeLeft(40 + shown))
    }
}
