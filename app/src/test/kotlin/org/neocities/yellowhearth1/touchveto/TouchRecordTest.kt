package org.neocities.yellowhearth1.touchveto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRecordTest {
    private fun touch(x: Float, y: Float, durationMs: Long?, travel: Float = 0f) =
        TouchRecord(id = 1, startedAt = 1_000, point = TouchPoint(x, y), durationMs = durationMs, travel = travel)

    @Test
    fun `the touches measured on the damaged phone look false`() {
        assertTrue(touch(840 / 1440f, 0f, 5_000).looksFalse)
        assertTrue(touch(843 / 1440f, 0f, 110).looksFalse)
        assertTrue(touch(828 / 1440f, 0f, null).looksFalse)
    }

    @Test
    fun `a tap and a swipe look like a finger`() {
        assertFalse(touch(0.5f, 0.7f, 80).looksFalse)
        assertFalse(touch(0.5f, 0f, 250, travel = 0.4f).looksFalse)
        assertFalse(touch(0.5f, 0.7f, 5_000, travel = 0.01f).looksFalse)
    }

    /** A person ran a finger along the curved edges of a healthy glass, and every touch was called false. */
    @Test
    fun `fingers on the edges that hands hold are not taken for a fault`() {
        for (along in listOf(0.001f, 0.1f, 0.5f, 0.9f, 1f)) {
            assertFalse(touch(1f, along, 100).looksFalse)
            assertFalse(touch(0f, along, 200).looksFalse)
            assertFalse(touch(along, 1f, 100).looksFalse)
            // A hand may rest there as long as it holds the phone.
            assertFalse(touch(0.02f, along, 60_000).looksFalse)
            assertFalse(touch(0.98f, along, 60_000).looksFalse)
        }
    }

    @Test
    fun `a firm press is a finger, but nobody keeps still for five seconds`() {
        assertFalse(touch(0.5f, 0.3f, 3_000).looksFalse)
        assertTrue(touch(0.5f, 0.3f, 5_000).looksFalse)
        assertTrue(touch(0.5f, 0.7f, 5_000).looksFalse)
    }

    @Test
    fun `a finger still on the glass is not called false before it has been held long`() {
        assertFalse(touch(0.5f, 0.3f, null).looksFalse)
    }

    @Test
    fun `a full journal drops fingers before false touches`() {
        val fault = touch(0.5f, 0f, 5_000)
        val fingers = (2L..3L).map { touch(0.5f, 0.7f, 80).copy(id = it) }
        val added = touch(0.5f, 0.7f, null).copy(id = 4)
        assertEquals(listOf(1L, 3L, 4L), (listOf(fault) + fingers).withAdded(added, 3).map { it.id })
        assertEquals(listOf(4L), listOf(fault).withAdded(added, 1).map { it.id })
    }

    /** A short tap on a protected spot looks like a finger, but there every touch is a false one. */
    @Test
    fun `a full journal of blocked touches loses the oldest and never the newest`() {
        val stuck = (1L..3L).map { touch(0.5f, 0f, null).copy(id = it, blocked = true) }
        val short = (4L..5L).map { touch(0.5f, 0.01f, 50).copy(id = it, blocked = true) }
        assertEquals(listOf(3L, 4L, 5L), short.fold(stuck) { all, added -> all.withAdded(added, 3) }.map { it.id })
    }

    @Test
    fun `the records of both journals have different keys although their numbers are the same`() {
        val blocked = (1L..3L).map { touch(0.5f, 0f, 80).copy(id = it, blocked = true) }
        val found = (1L..3L).map { touch(0.5f, 0.7f, 80).copy(id = it) }
        assertEquals(6, (blocked + found).map { it.key }.toSet().size)
    }

    @Test
    fun `a place is named by its ninth of the screen`() {
        assertEquals(1, TouchPoint(828 / 1440f, 0f).ninth)
        assertEquals(0, TouchPoint(0f, 0f).ninth)
        assertEquals(4, TouchPoint(0.5f, 0.5f).ninth)
        assertEquals(8, TouchPoint(1f, 1f).ninth)
    }

    @Test
    fun `the verdict of the person wins`() {
        assertFalse(touch(0.5f, 0f, 5_000).copy(marked = false).isFalse(emptyList()))
        assertTrue(touch(0.5f, 0.7f, 80).copy(marked = true).isFalse(emptyList()))
        assertFalse(touch(0.5f, 0f, null).copy(blocked = true, marked = false).isFalse(listOf(Zone(0.4f, 0f, 0.6f, 0.1f))))
    }

    @Test
    fun `the person's own swipe stopped at the healthy edge does not get that edge blocked`() {
        // The window has let go of it, so nobody knows how long it was or how far it went.
        val swipe = touch(0f, 0.4f, null).copy(blocked = true)
        val inSpot = touch(0.5f, 0f, null).copy(blocked = true)
        val zones = listOf(Zone(0.4f, 0f, 0.6f, 0.1f))
        assertFalse(swipe.isFalse(zones))
        assertTrue(inSpot.isFalse(zones))
        assertTrue(listOf(swipe, inSpot).unprotectedPoints(zones).isEmpty())
        assertEquals(listOf(swipe.point), listOf(swipe.copy(marked = true)).unprotectedPoints(zones))
    }

    @Test
    fun `only false touches outside the zones are left to block`() {
        val covered = touch(0.5f, 0f, 5_000)
        val finger = touch(0.5f, 0.7f, 80)
        val open = touch(0.1f, 0f, 5_000)
        assertEquals(
            listOf(open.point),
            listOf(covered, finger, open).unprotectedPoints(listOf(Zone(0.4f, 0f, 0.6f, 0.1f))),
        )
    }

    @Test
    fun `saved records are read back unchanged`() {
        val records = listOf(
            touch(0.123f, 0f, 5_000).copy(blocked = true, marked = false),
            touch(1f, 0.5f, 7, travel = 1.0E-5f).copy(id = 2),
        )
        assertEquals(records, decodeRecords(records.encodeRecords()))
    }

    @Test
    fun `damaged lines are skipped and an unknown end stays unknown`() {
        val held = touch(0.5f, 0f, null)
        assertEquals(
            listOf(held),
            decodeRecords("abc\n1,2,3\n${listOf(held).encodeRecords()}\n"),
        )
    }

    @Test
    fun `a point seen on a turned screen returns to its upright place`() {
        val point = TouchPoint(0.25f, 0.125f)
        for (turns in 0..3) {
            val seen = Zone(point.x, point.y, point.x, point.y).rotated(turns)
            assertEquals(point, TouchPoint(seen.left, seen.top).upright(turns))
        }
    }
}
