package org.neocities.yellowhearth1.touchveto

import android.view.MotionEvent
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The latest touches of one kind, in the protected spots or during scans, oldest first.
 *
 * Android shows an app no touches that go to other apps, so nothing typed elsewhere gets here.
 *
 * @param saved what [save] was given last time.
 * @param scope where the journal is written; it has to live as long as the process.
 */
class TouchJournal(saved: String, scope: CoroutineScope, save: (String) -> Unit) {
    private val mutableRecords = MutableStateFlow(decodeRecords(saved))
    private var lastId = mutableRecords.value.maxOfOrNull { it.id } ?: 0

    val records: StateFlow<List<TouchRecord>> = mutableRecords.asStateFlow()

    init {
        val loaded = records.value
        scope.launch {
            // A change is written at once and those that follow it together, so neither a stream
            // of false touches nor the end of the process loses more than the last moment.
            records.collect {
                if (it === loaded) return@collect
                save(it.encodeRecords())
                delay(SAVE_INTERVAL_MS)
            }
        }
    }

    /** Adds a touch that has just begun and returns its id. */
    fun begin(point: TouchPoint, blocked: Boolean): Long {
        val record = TouchRecord(++lastId, System.currentTimeMillis(), point, blocked = blocked)
        mutableRecords.update { it.withAdded(record, CAPACITY) }
        return record.id
    }

    fun end(id: Long, durationMs: Long, travel: Float) =
        change(id) { it.copy(durationMs = durationMs, travel = travel) }

    fun mark(id: Long, isFalse: Boolean) = change(id) { it.copy(marked = isFalse) }

    /** Marks the touches that began in this stretch of wall-clock time as false: nobody was near the phone. */
    fun markFalse(from: Long, until: Long) = mutableRecords.update { records ->
        records.map { if (it.startedAt in from until until) it.copy(marked = true) else it }
    }

    fun remove(id: Long) = mutableRecords.update { records -> records.filter { it.id != id } }

    fun clear() = mutableRecords.update { emptyList() }

    private fun change(id: Long, transform: (TouchRecord) -> TouchRecord) =
        mutableRecords.update { records -> records.map { if (it.id == id) transform(it) else it } }

    companion object {
        const val CAPACITY = 200
        const val SAVE_INTERVAL_MS = 1_000L
    }
}

/**
 * Follows the fingers on one window and writes them to the [journal].
 *
 * @param recording while false, touches are only remembered; those still held when it turns true
 * are written then, because a stuck spot may have begun before.
 */
class TouchTracker(private val journal: TouchJournal, private val blocked: Boolean, recording: Boolean = true) {
    private class Held(val since: Long, val start: TouchPoint) {
        var travel = 0f
        var id: Long? = null
    }

    private class Ended(val id: Long, val time: Long)

    private val held = mutableMapOf<Int, Held>()
    private var ended: Ended? = null
    private val mutableWritten = MutableStateFlow(0)

    /** How many touches went to the journal, which itself keeps only the latest of them. */
    val written: StateFlow<Int> get() = mutableWritten

    var recording = recording
        set(on) {
            field = on
            if (on) held.values.forEach(::write)
        }

    fun down(pointer: Int, point: TouchPoint, time: Long) {
        val touch = Held(time, point)
        held[pointer] = touch
        if (recording) write(touch)
    }

    fun move(pointer: Int, point: TouchPoint) {
        val touch = held[pointer] ?: return
        touch.travel = maxOf(touch.travel, abs(point.x - touch.start.x), abs(point.y - touch.start.y))
    }

    fun up(pointer: Int, time: Long) {
        val touch = held.remove(pointer) ?: return
        val id = touch.id ?: return
        journal.end(id, time - touch.since, touch.travel)
        ended = Ended(id, time)
    }

    /**
     * Takes back the touch that has ended just now: a finger that pressed a button is no finding. A
     * screen reader presses it without any touch, and then an earlier one stays.
     */
    fun dropLast(time: Long) {
        val last = ended?.takeIf { time - it.time < JUST_NOW_MS } ?: return
        ended = null
        journal.remove(last.id)
        mutableWritten.update { it - 1 }
    }

    /** Ends every touch, for a window that goes away and will not hear of their end. */
    fun releaseAll(time: Long) = held.keys.toList().forEach { up(it, time) }

    /** Stops following every touch without an end, for a window that has let go of them itself. */
    fun forgetAll() = held.clear()

    private fun write(touch: Held) {
        if (touch.id != null) return
        touch.id = journal.begin(touch.start, blocked)
        mutableWritten.update { it + 1 }
    }

    private companion object {
        const val JUST_NOW_MS = 500L
    }
}

/** Passes the pointers of an event on, their places turned back to the upright [screen]. */
fun TouchTracker.follow(event: MotionEvent, screen: PhoneScreen) {
    fun pointOf(index: Int) = if (androidVersion.tellsPlaces) {
        screen.upright(event.getRawX(index), event.getRawY(index))
    } else {
        // Only the first finger has a place on the screen; the others lie as far from it as in the window.
        screen.upright(event.rawX + event.getX(index) - event.x, event.rawY + event.getY(index) - event.y)
    }
    val index = event.actionIndex
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
            down(event.getPointerId(index), pointOf(index), event.eventTime)

        MotionEvent.ACTION_MOVE -> repeat(event.pointerCount) { move(event.getPointerId(it), pointOf(it)) }
        MotionEvent.ACTION_POINTER_UP -> up(event.getPointerId(index), event.eventTime)
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> releaseAll(event.eventTime)
    }
}
