package org.neocities.yellowhearth1.touchveto

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TouchJournalTest {
    private val saves = mutableListOf<String>()
    private val point = TouchPoint(0.5f, 0f)

    private fun TestScope.journal(saved: String = "") = TouchJournal(saved, backgroundScope, saves::add)

    @Test
    fun `a stream of touches without a pause is still written`() = runTest {
        val journal = journal()
        repeat(30) {
            journal.begin(point, blocked = true)
            advanceTimeBy(100)
        }
        assertTrue("written ${saves.size} times", saves.size in 2..4)
        assertTrue(decodeRecords(saves.last()).size >= 20)
    }

    @Test
    fun `the last change is written too`() = runTest {
        val journal = journal()
        val id = journal.begin(point, blocked = true)
        runCurrent()
        journal.end(id, durationMs = 400, travel = 0f)
        advanceTimeBy(TouchJournal.SAVE_INTERVAL_MS + 1)
        assertEquals(400L, decodeRecords(saves.last()).single().durationMs)
    }

    @Test
    fun `nothing is written without a change`() = runTest {
        journal(listOf(TouchRecord(7, 1_000, point, 5)).encodeRecords())
        advanceTimeBy(10_000)
        assertTrue(saves.isEmpty())
    }

    @Test
    fun `ids go on after a restart`() = runTest {
        val journal = journal(listOf(TouchRecord(7, 1_000, point, 5)).encodeRecords())
        assertEquals(8, journal.begin(point, blocked = false))
    }

    @Test
    fun `clearing ends the story of a touch still held`() = runTest {
        val journal = journal()
        val tracker = TouchTracker(journal, blocked = true)
        tracker.down(0, point, time = 1_000)
        journal.clear()
        tracker.up(0, time = 2_000)
        assertTrue(journal.records.value.isEmpty())
    }

    @Test
    fun `the finger on the stop button is not a finding, a fault that ended earlier is`() = runTest {
        val journal = journal()
        val tracker = TouchTracker(journal, blocked = false)
        tracker.down(0, point, time = 1_000)
        tracker.up(0, time = 1_100)
        tracker.down(0, TouchPoint(0.5f, 0.3f), time = 5_000)
        tracker.up(0, time = 5_080)
        assertEquals(2, tracker.written.value)
        tracker.dropLast(time = 5_090)
        assertEquals(listOf(point), journal.records.value.map { it.point })
        assertEquals(1, tracker.written.value)
        // A screen reader presses the button without a touch.
        tracker.dropLast(time = 9_000)
        assertEquals(1, journal.records.value.size)
    }

    @Test
    fun `while nobody touches the phone every touch is false, but not the hand that comes back`() = runTest {
        val finger = TouchPoint(0.5f, 0.7f)
        val journal = journal(
            listOf(500L, 1_000L, 7_900L, 8_000L).mapIndexed { i, at -> TouchRecord(i + 1L, at, finger, 80) }.encodeRecords(),
        )
        journal.markFalse(from = 1_000, until = 8_000)
        assertEquals(listOf(null, true, true, null), journal.records.value.map { it.marked })
    }

    @Test
    fun `a touch held before the recording starts is written when it does`() = runTest {
        val journal = journal()
        val tracker = TouchTracker(journal, blocked = false, recording = false)
        tracker.down(0, point, time = 1_000)
        tracker.down(1, TouchPoint(0.5f, 0.8f), time = 1_100)
        tracker.up(1, time = 1_200)
        assertTrue(journal.records.value.isEmpty())

        tracker.recording = true
        assertNull(journal.records.value.single().durationMs)
        tracker.up(0, time = 9_000)
        assertEquals(8_000L, journal.records.value.single().durationMs)
    }

    @Test
    fun `a touch the window has let go of has no end`() = runTest {
        val journal = journal()
        val tracker = TouchTracker(journal, blocked = true)
        tracker.down(0, point, time = 1_000)
        tracker.forgetAll()
        tracker.up(0, time = 2_000)
        assertNull(journal.records.value.single().durationMs)
    }

    @Test
    fun `the travel is the longest way from the start, for each finger apart`() = runTest {
        val journal = journal()
        val tracker = TouchTracker(journal, blocked = true)
        tracker.down(0, TouchPoint(0.5f, 0f), time = 0)
        tracker.down(1, TouchPoint(0.25f, 0f), time = 0)
        tracker.move(0, TouchPoint(0.5f, 0.25f))
        tracker.move(0, TouchPoint(0.5f, 0.125f))
        tracker.releaseAll(time = 50)
        assertEquals(listOf(0.25f, 0f), journal.records.value.map { it.travel })
    }
}
