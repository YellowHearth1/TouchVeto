package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneTest {
    /** Around a camera hole: top centre, a little left of the middle. Fractions exact in binary. */
    private val camera = Zone(0.375f, 0f, 0.5f, 0.0625f)

    @Test
    fun `camera moves to the left edge when the phone is turned counter-clockwise`() {
        assertEquals(Zone(0f, 0.5f, 0.0625f, 0.625f), camera.rotated(1))
    }

    @Test
    fun `camera moves to the bottom edge when the phone is upside down`() {
        assertEquals(Zone(0.5f, 0.9375f, 0.625f, 1f), camera.rotated(2))
    }

    @Test
    fun `camera moves to the right edge when the phone is turned clockwise`() {
        assertEquals(Zone(0.9375f, 0.375f, 1f, 0.5f), camera.rotated(3))
    }

    @Test
    fun `opposite turns cancel out`() {
        for (turns in 0..3) assertEquals(camera, camera.rotated(turns).rotated((4 - turns) % 4))
    }

    @Test
    fun `a zone at the edge is cut by the screen`() {
        assertEquals(Zone(0f, 0f, 0.25f, 0.125f), Zone.around(TouchPoint(0f, 0f), 0.25f, 0.125f))
    }

    @Test
    fun `a zone grows on every side but not past the screen`() {
        assertEquals(Zone(0.25f, 0f, 0.625f, 0.125f), camera.expanded(0.125f, 0.0625f))
    }

    @Test
    fun `a zone made smaller keeps its side at the edge of the screen`() {
        assertNull(camera.resized(-0.0625f, -0.03125f))
        assertEquals(Zone(0.40625f, 0f, 0.46875f, 0.03125f), camera.resized(-0.03125f, -0.03125f))
        assertEquals(Zone(0.34375f, 0f, 0.53125f, 0.09375f), camera.resized(0.03125f, 0.03125f))
    }

    @Test
    fun `a change of a zone that is gone changes nothing`() {
        assertEquals(listOf(camera), listOf(camera).replaced(1, camera.expanded(0.1f, 0.1f)))
    }

    @Test
    fun `close points give one zone and a distant point another`() {
        val zones = zonesCovering(
            listOf(TouchPoint(0.5f, 0.01f), TouchPoint(0.55f, 0.02f), TouchPoint(0.1f, 0.9f)),
            halfWidth = 0.05f,
            halfHeight = 0.02f,
        )
        assertEquals(2, zones.size)
        assertTrue(zones.any { it.left < 0.5f && it.right > 0.55f && it.top == 0f })
    }

    @Test
    fun `a zone that bridges two others joins all three`() {
        val left = Zone(0f, 0f, 0.25f, 0.125f)
        val right = Zone(0.5f, 0f, 0.75f, 0.125f)
        val bridge = Zone(0.25f, 0f, 0.5f, 0.125f)
        assertEquals(listOf(Zone(0f, 0f, 0.75f, 0.125f)), listOf(left, right).withMerged(bridge))
    }

    @Test
    fun `joining reaches zones that only the joined zone overlaps`() {
        val near = Zone(0f, 0f, 0.25f, 0.125f)
        val far = Zone(0.375f, 0f, 0.625f, 0.125f)
        val added = Zone(0.1875f, 0f, 0.375f, 0.125f)
        assertEquals(listOf(Zone(0f, 0f, 0.625f, 0.125f)), listOf(far, near).withMerged(added))
    }

    @Test
    fun `touches along two edges never cover the screen between them`() {
        val edges = (0..20).map { TouchPoint(it / 20f, 0f) } + (0..40).map { TouchPoint(0f, it / 40f) }
        val zones = zonesCovering(edges, 0.05f, 0.02f)
        assertTrue(zones.none { it.contains(TouchPoint(0.5f, 0.5f)) })
        assertTrue(zones.fits())
    }

    @Test
    fun `touches all over the screen are blocked only up to the limit`() {
        val everywhere = (0..20).flatMap { x -> (0..40).map { y -> TouchPoint(x / 20f, y / 40f) } }
        val zones = listOf(camera).withinLimit(zonesCovering(everywhere, 0.05f, 0.02f))
        assertTrue(zones.fits())
        assertTrue(zones.any { it.contains(TouchPoint(0.4f, 0.01f)) })
    }

    @Test
    fun `zones saved before the limit are cut to it and can then be removed one by one`() {
        val tooMuch = List(4) { Zone(0f, it * 0.25f, 1f, it * 0.25f + 0.125f) }
        val loaded = (listOf(camera) + tooMuch).cutToLimit()
        assertEquals(listOf(camera, tooMuch[0]), loaded)
        assertTrue((loaded - camera).fits())
        assertEquals(listOf(camera), listOf(camera).cutToLimit())
    }

    @Test
    fun `the navigation buttons are never all blocked`() {
        assertFalse(listOf(Zone(0f, 0.85f, 1f, 1f)).fits())
        // Three small spots, together less than half of the edge, but one on every button.
        assertFalse(listOf(0.23f, 0.5f, 0.77f).map { Zone(it - 0.075f, 0.94f, it + 0.075f, 1f) }.fits())
        // Of three buttons home would be left, but on a phone with other buttons that is not sure.
        assertFalse(listOf(Zone(0f, 0.94f, 0.36f, 1f), Zone(0.64f, 0.94f, 1f, 1f)).fits())
        assertTrue(listOf(Zone(0.4f, 0.95f, 0.6f, 1f)).fits())
        assertTrue(listOf(Zone(0f, 0f, 1f, 0.06f)).fits())
    }

    @Test
    fun `zones share only the area both have`() {
        val zone = Zone(0.2f, 0.2f, 0.6f, 0.6f)
        assertEquals(Zone(0.4f, 0.2f, 0.6f, 0.3f), zone.intersection(Zone(0.4f, 0f, 1f, 0.3f)))
        assertNull(zone.intersection(Zone(0.6f, 0f, 1f, 1f)))
    }

    @Test
    fun `a zone is cut off before a strip on any edge and gone when it lies inside`() {
        val zone = Zone(0.05f, 0.5f, 1f, 1f)
        assertEquals(zone.copy(bottom = 0.9f), zone.outside(Zone(0f, 0.9f, 1f, 1f)))
        assertEquals(zone.copy(right = 0.9f), zone.outside(Zone(0.9f, 0f, 1f, 1f)))
        assertEquals(zone.copy(left = 0.1f), zone.outside(Zone(0f, 0f, 0.1f, 1f)))
        assertNull(Zone(0f, 0.95f, 1f, 1f).outside(Zone(0f, 0.9f, 1f, 1f)))
    }

    @Test
    fun `no points give no zones`() {
        assertTrue(zonesCovering(emptyList(), 0.1f, 0.1f).isEmpty())
    }

    @Test
    fun `saved zones are read back unchanged`() {
        val zones = listOf(camera, Zone(0.1f, 0.2f, 0.30000001f, 1f))
        assertEquals(zones, decodeZones(zones.encode()))
        assertTrue(decodeZones(emptyList<Zone>().encode()).isEmpty())
    }

    @Test
    fun `damaged entries are skipped`() {
        assertEquals(listOf(camera), decodeZones("1,2;abc;0.5,0,0.4,1;0,0,2,1;NaN,0,1,1;${listOf(camera).encode()}"))
    }

    /** Back on the left, home in the middle, nothing on the right: Android 9, and 10 to 15 on request. */
    @Test
    fun `with two buttons back and home are never blocked together`() {
        assertFalse(listOf(Zone(0f, 0.94f, 0.64f, 1f)).fits())
        assertFalse(listOf(Zone(0.36f, 0.94f, 1f, 1f)).fits()) // The same from right to left.
        assertTrue(listOf(Zone(0f, 0.94f, 0.33f, 1f)).fits())
        assertTrue(listOf(Zone(0.34f, 0.94f, 0.66f, 1f)).fits())
    }
}
