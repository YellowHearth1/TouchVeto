package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidVersionTest {
    private fun since(ability: AndroidVersion.() -> Boolean) = (24..37).first { AndroidVersion(it).ability() }

    @Test
    fun `every ability is used from the version that has it`() {
        assertEquals(31, since { takesSwipes })
        assertEquals(31, since { closesShade })
        assertEquals(31, since { hasPalette })
        assertEquals(30, since { measuresScreen })
        assertEquals(29, since { tellsPlaces })
        assertEquals(28, since { avoidsCamera })
    }

    @Test
    fun `newer versions keep every ability of the older ones`() {
        val counts = (24..37).map { api ->
            AndroidVersion(api).run { listOf(takesSwipes, closesShade, hasPalette, measuresScreen, tellsPlaces, avoidsCamera) }
                .count { it }
        }
        assertEquals(counts.sorted(), counts)
        assertEquals(0, counts.first())
        assertEquals(6, counts.last())
    }

    @Test
    fun `the buttons are on the left only when the phone is turned clockwise, from Android 7_1 on`() {
        assertEquals(emptyList<Int>(), (0..3).filter(AndroidVersion(24)::buttonsOnLeft))
        for (api in 25..37) assertEquals(listOf(3), (0..3).filter(AndroidVersion(api)::buttonsOnLeft))
    }

    @Test
    fun `windows count from the right only where the bar of buttons would shift them`() {
        val versions = (24..37).filter { AndroidVersion(it).placesFromRight(quarterTurns = 3) }
        assertEquals((25..29).toList(), versions)
        for (api in 24..37) for (turns in 0..2) assertEquals(false, AndroidVersion(api).placesFromRight(turns))
    }
}
