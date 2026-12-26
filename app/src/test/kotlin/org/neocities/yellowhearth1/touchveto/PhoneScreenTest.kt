package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneScreenTest {
    @Test
    fun `the rotation decides which side is the width, whatever the order of the sizes`() {
        assertEquals(PhoneScreen(0, 1080, 2340), phoneScreen(0, 2340, 1080, naturallyWide = false))
        assertEquals(PhoneScreen(1, 2340, 1080), phoneScreen(1, 1080, 2340, naturallyWide = false))
        assertTrue(phoneScreen(3, 1080, 2340, naturallyWide = false).landscape)
    }

    @Test
    fun `a tablet is wide when it is not turned`() {
        val tablet = phoneScreen(0, 2560, 1600, naturallyWide = true)
        assertEquals(PhoneScreen(0, 2560, 1600), tablet)
        assertEquals(TouchPoint(0.5f, 0.25f), tablet.upright(1280f, 400f))
        assertFalse(phoneScreen(1, 2560, 1600, naturallyWide = true).landscape)
    }

    @Test
    fun `the upright size is the same in every rotation`() {
        for (turns in 0..3) {
            val screen = phoneScreen(turns, 1440, 3120, naturallyWide = false)
            assertEquals(1440 to 3120, screen.uprightWidth to screen.uprightHeight)
        }
    }

    @Test
    fun `one spot of the glass has one place in all rotations and resolutions`() {
        // 828, 0 of 1440 x 3120 is the damaged spot beside the camera of the phone this app was written for.
        val spot = TouchPoint(0.575f, 0f)
        assertEquals(spot, phoneScreen(0, 1440, 3120, false).upright(828f, 0f))
        assertEquals(spot, phoneScreen(0, 1080, 2340, false).upright(621f, 0f))
        val counterClockwise = phoneScreen(1, 1440, 3120, false).upright(0f, 1440f - 828f)
        assertEquals(spot.x, counterClockwise.x, 1e-6f)
        assertEquals(spot.y, counterClockwise.y, 1e-6f)
        val clockwise = phoneScreen(3, 1440, 3120, false).upright(3120f, 828f)
        assertEquals(spot.x, clockwise.x, 1e-6f)
        assertEquals(spot.y, clockwise.y, 1e-6f)
    }

    @Test
    fun `the spare strip is the status bar upright and lies beside the camera on both sides`() {
        fun spare(turns: Int, cutout: Sides) =
            screenEdges(phoneScreen(turns, 1000, 2000, naturallyWide = false), statusBar = 50, cutout, Sides()).spare
        assertEquals(Zone(0f, 0f, 1f, 0.05f), spare(0, Sides(top = 100)))
        assertEquals(Zone(0f, 0f, 1f, 0.025f), spare(0, Sides()))
        assertEquals(Zone(0f, 0f, 0.05f, 1f), spare(1, Sides(left = 100)))
        assertEquals(Zone(0.95f, 0f, 1f, 1f), spare(3, Sides(right = 100)))
        assertNull(spare(2, Sides(bottom = 100)))
        assertNull(spare(1, Sides()))
    }

    @Test
    fun `the navigation is found on every edge it can have`() {
        fun navigation(turns: Int, sides: Sides) =
            screenEdges(phoneScreen(turns, 1000, 2000, naturallyWide = false), statusBar = 50, Sides(), sides).navigation
        assertEquals(listOf(Zone(0f, 0.9f, 1f, 1f)), navigation(0, Sides(bottom = 200)))
        assertEquals(listOf(Zone(0.9f, 0f, 1f, 1f)), navigation(1, Sides(right = 200)))
        assertEquals(listOf(Zone(0f, 0f, 0.1f, 1f)), navigation(3, Sides(left = 200)))
        assertTrue(navigation(0, Sides()).isEmpty())
    }

    @Test
    fun `older versions show where the buttons are by the room that is left for apps`() {
        fun sides(api: Int, turns: Int, usableWidth: Int, usableHeight: Int, cutout: Sides = Sides()) = navigationSides(
            AndroidVersion(api), phoneScreen(turns, 1000, 2000, naturallyWide = false), usableWidth, usableHeight, cutout, swipe = 60,
        )
        assertEquals(Sides(bottom = 100), sides(24, 0, 1000, 1900))
        assertEquals(Sides(right = 100), sides(24, 1, 1900, 1000))
        assertEquals("Android 7.0 keeps the buttons on the right", Sides(right = 100), sides(24, 3, 1900, 1000))
        assertEquals(Sides(left = 100), sides(25, 3, 1900, 1000))
        assertEquals("a tablet keeps them at the bottom", Sides(bottom = 100), sides(28, 3, 2000, 900))
        assertEquals("the camera is not a bar", Sides(bottom = 100), sides(29, 0, 1000, 1820, Sides(top = 80)))
        assertEquals(Sides(left = 100), sides(29, 3, 1820, 1000, Sides(right = 80)))
        assertEquals("no bar, but maybe a swipe home", Sides(bottom = 60), sides(29, 1, 1920, 1000, Sides(left = 80)))
        assertEquals("a thin bar for the swipe home", Sides(bottom = 60), sides(29, 0, 1000, 1960))
    }

    @Test
    fun `a window lands on its spot in every version, with the bar of buttons and without it`() {
        val spot = Zone(0.32f, 0f, 0.68f, 0.06f)
        for (api in 24..37) for (turns in 0..3) for (bar in listOf(0, 126)) {
            val version = AndroidVersion(api)
            val screen = phoneScreen(turns, 1440, 3120, naturallyWide = false)
            val zone = spot.rotated(turns)
            // Before Android 11 the place counts from the edges of what the bar leaves free.
            val shift = if (screen.landscape && !version.measuresScreen) bar else 0
            val freeLeft = if (version.buttonsOnLeft(turns)) shift else 0
            val freeRight = if (version.buttonsOnLeft(turns)) screen.width else screen.width - shift
            val fromRight = version.placesFromRight(turns)
            val offset = zone.pixelsFromSide(screen, fromRight)
            val left = if (fromRight) freeRight - offset - zone.width * screen.width else (freeLeft + offset).toFloat()
            assertEquals("Android API $api, turned $turns, bar $bar", zone.left * screen.width, left, 1f)
        }
    }
}
