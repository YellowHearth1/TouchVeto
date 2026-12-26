package org.neocities.yellowhearth1.touchveto

/**
 * One touch in the journal.
 *
 * @property startedAt wall-clock time in milliseconds.
 * @property point where the touch began, on the upright screen.
 * @property durationMs how long it was held; null while it is held and when nobody saw its end.
 * @property travel the longest way from the start along one side, as a fraction of that side.
 * @property blocked true when a protected spot stopped it, false when a scan recorded it.
 * @property marked the person's own verdict: true for a false touch, null when not given.
 */
data class TouchRecord(
    val id: Long,
    val startedAt: Long,
    val point: TouchPoint,
    val durationMs: Long? = null,
    val travel: Float = 0f,
    val blocked: Boolean = false,
    val marked: Boolean? = null,
) {
    /** Unlike [id], different for every record of both journals. */
    val key get() = if (blocked) id else -id

    /**
     * Whether the touch looks like a fault of the screen and not like a finger.
     *
     * A finger never stays perfectly still for long, and it hardly ever hits the very last row of
     * the screen. The faults measured on a Pixel 6 Pro did both. It is a guess the person can correct.
     */
    val looksFalse: Boolean
        get() {
            // In the lower half the scan asks for presses, so a long one there says nothing.
            val held = point.y < 0.5f && (durationMs == null || durationMs >= LONG_HOLD_MS)
            val atEdge = listOf(point.x, point.y).any { it < EDGE || it > 1 - EDGE }
            return travel < STILL && (held || atEdge)
        }

    /**
     * The person's verdict, or else the best guess. A touch blocked in one of the protected [zones]
     * is false, because the person has said that the glass is damaged there. Blocked elsewhere, by
     * the strip that keeps the shade closed, it may well be the person's own swipe.
     */
    fun isFalse(zones: List<Zone>) = marked ?: if (blocked) zones.any { it.contains(point) } else looksFalse

    private companion object {
        const val STILL = 0.002f
        const val EDGE = 0.005f
        const val LONG_HOLD_MS = 2_000L
    }
}

/** The ninth of the screen the point is in, counted by rows from the top left corner: 0..8. */
val TouchPoint.ninth: Int
    get() {
        fun third(position: Float) = (position * 3).toInt().coerceIn(0, 2)
        return third(y) * 3 + third(x)
    }

/**
 * Adds a record and keeps at most [capacity]. Of the touches a scan has seen, the oldest that look like
 * a finger go first, they matter least. Of blocked ones simply the oldest goes: if the short ones went
 * first, a journal full of long ones would lose every new short one as soon as the next came.
 */
fun List<TouchRecord>.withAdded(added: TouchRecord, capacity: Int): List<TouchRecord> {
    if (size < capacity) return this + added
    val victim = firstOrNull { !(it.marked ?: (it.blocked || it.looksFalse)) } ?: first()
    return this - victim + added
}

/** The places of the touches judged false that no zone covers yet. */
fun List<TouchRecord>.unprotectedPoints(zones: List<Zone>): List<TouchPoint> =
    filter { record -> record.isFalse(zones) && zones.none { it.contains(record.point) } }.map { it.point }

fun List<TouchRecord>.encodeRecords(): String = joinToString("\n") {
    listOf(it.id, it.startedAt, it.point.x, it.point.y, it.durationMs ?: "", it.travel, it.blocked, it.marked ?: "")
        .joinToString(",")
}

/** Reads what [encodeRecords] wrote; a damaged line is skipped, the others are kept. */
fun decodeRecords(text: String): List<TouchRecord> = text.lines().mapNotNull { line ->
    val parts = line.split(',')
    if (parts.size != 8) return@mapNotNull null
    TouchRecord(
        id = parts[0].toLongOrNull() ?: return@mapNotNull null,
        startedAt = parts[1].toLongOrNull() ?: return@mapNotNull null,
        point = TouchPoint(
            parts[2].toFloatOrNull() ?: return@mapNotNull null,
            parts[3].toFloatOrNull() ?: return@mapNotNull null,
        ),
        durationMs = parts[4].toLongOrNull(),
        travel = parts[5].toFloatOrNull() ?: return@mapNotNull null,
        blocked = parts[6].toBoolean(),
        marked = parts[7].toBooleanStrictOrNull(),
    )
}
