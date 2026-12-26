package org.neocities.yellowhearth1.touchveto

/** A point on the screen in fractions (0..1) of its width and height, phone held upright. */
data class TouchPoint(val x: Float, val y: Float)

/**
 * A rectangle of the screen where touches are blocked.
 *
 * Kept in fractions of the upright screen, so it stays over the same physical spot after the
 * screen is rotated or its resolution is changed in the system settings.
 */
data class Zone(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width * height

    val centre get() = TouchPoint((left + right) / 2, (top + bottom) / 2)

    fun contains(point: TouchPoint) = point.x in left..right && point.y in top..bottom

    fun covers(other: Zone) =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    fun overlaps(other: Zone) =
        left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom

    /** The part inside [other]; null when they do not share any area. */
    fun intersection(other: Zone) = Zone(
        maxOf(left, other.left),
        maxOf(top, other.top),
        minOf(right, other.right),
        minOf(bottom, other.bottom),
    ).takeIf { it.width > 0 && it.height > 0 }

    /** The part beside a [strip] that lies along the bottom, the right or the left edge of the screen. */
    fun outside(strip: Zone) = when {
        strip.top > 0 -> copy(bottom = minOf(bottom, strip.top))
        strip.left > 0 -> copy(right = minOf(right, strip.left))
        else -> copy(left = maxOf(left, strip.right))
    }.takeIf { it.width > 0 && it.height > 0 }

    /** The three equal parts of a long strip, one after another. */
    fun thirds() = List(3) {
        if (width > height) {
            copy(left = left + width * it / 3, right = left + width * (it + 1) / 3)
        } else {
            copy(top = top + height * it / 3, bottom = top + height * (it + 1) / 3)
        }
    }

    fun union(other: Zone) = Zone(
        minOf(left, other.left),
        minOf(top, other.top),
        maxOf(right, other.right),
        maxOf(bottom, other.bottom),
    )

    /** A zone larger by the given amounts on each side, cut at the screen edges. */
    fun expanded(horizontal: Float, vertical: Float) = Zone(
        (left - horizontal).coerceIn(0f, 1f),
        (top - vertical).coerceIn(0f, 1f),
        (right + horizontal).coerceIn(0f, 1f),
        (bottom + vertical).coerceIn(0f, 1f),
    )

    /**
     * This zone, larger by the given amounts on each side, or smaller if they are negative; null
     * when nothing would be left. A side at the edge of the screen stays there: that is where
     * damaged screens touch themselves.
     */
    fun resized(horizontal: Float, vertical: Float) = Zone(
        if (left == 0f) 0f else (left - horizontal).coerceIn(0f, 1f),
        if (top == 0f) 0f else (top - vertical).coerceIn(0f, 1f),
        if (right == 1f) 1f else (right + horizontal).coerceIn(0f, 1f),
        if (bottom == 1f) 1f else (bottom + vertical).coerceIn(0f, 1f),
    ).takeIf { it.width >= MIN_ZONE_SIZE && it.height >= MIN_ZONE_SIZE }

    /** The same physical spot on a screen turned by [quarterTurns] (the values of Surface.ROTATION_*). */
    fun rotated(quarterTurns: Int) = when (quarterTurns) {
        1 -> Zone(top, 1 - right, bottom, 1 - left)
        2 -> Zone(1 - right, 1 - bottom, 1 - left, 1 - top)
        3 -> Zone(1 - bottom, left, 1 - top, right)
        else -> this
    }

    companion object {
        /** A zone of the given size around a point, cut at the screen edges. */
        fun around(point: TouchPoint, halfWidth: Float, halfHeight: Float) =
            Zone(point.x, point.y, point.x, point.y).expanded(halfWidth, halfHeight)
    }
}

/** The place on the upright screen of a point seen on a screen turned by [quarterTurns]. */
fun TouchPoint.upright(quarterTurns: Int): TouchPoint =
    Zone(x, y, x, y).rotated((4 - quarterTurns) % 4).let { TouchPoint(it.left, it.top) }

/**
 * Zones that cover every point with a margin; zones that overlap become one.
 *
 * Only the points where touches begin matter: Android gives the whole gesture to the window
 * that was under its first point.
 */
fun zonesCovering(points: List<TouchPoint>, halfWidth: Float, halfHeight: Float): List<Zone> =
    points.fold(emptyList()) { zones, point ->
        zones.withMerged(Zone.around(point, halfWidth, halfHeight))
    }

/**
 * Adds [added], joining it with the zones it overlaps, also with those the joined one reaches.
 *
 * Zones that would only make a big rectangle of mostly healthy screen stay apart: touches along
 * two edges must not grow into a zone over everything between them.
 */
fun List<Zone>.withMerged(added: Zone): List<Zone> {
    var merged = added
    var rest = this
    while (true) {
        val partner = rest.find { it.overlaps(merged) && it.union(merged).area <= MAX_WASTE * (it.area + merged.area) }
            ?: return rest + merged
        merged = merged.union(partner)
        rest = rest - partner
    }
}

/** Adds as many of [added] as fit into the part of the screen that may be blocked. */
fun List<Zone>.withinLimit(added: List<Zone>): List<Zone> = added.fold(this) { zones, zone ->
    zones.withMerged(zone).takeIf { it.fits() } ?: zones
}

/** The list with another zone at [index]; unchanged if the zone there has been removed meanwhile. */
fun List<Zone>.replaced(index: Int, zone: Zone): List<Zone> = mapIndexed { i, old -> if (i == index) zone else old }

/** The first of these zones that fit together, for a list saved before there was a limit. */
fun List<Zone>.cutToLimit(): List<Zone> = fold(emptyList()) { zones, zone ->
    (zones + zone).takeIf { it.fits() } ?: zones
}

/** Whether enough of the screen is left to use the phone and to leave any app with its buttons. */
fun List<Zone>.fits() = sumOf { it.area.toDouble() } <= MAX_BLOCKED && leaveButtonIn(UPRIGHT_NAVIGATION)

/**
 * Whether the zones leave at least one button of a navigation [strip] usable, on a phone.
 *
 * Android has a home button in the middle of the strip and others beside it, each in its own third and
 * about half as wide. But the bar with two buttons, known since Android 9, leaves one outer third
 * empty, and which one depends on the language. So two thirds have to stay free: one of them has a button.
 */
fun List<Zone>.leaveButtonIn(strip: Zone): Boolean = strip.thirds().count { third ->
    sumOf { (it.intersection(third)?.area ?: 0f).toDouble() } <= third.area * MAX_BLOCKED_BUTTON
} >= FREE_THIRDS

/** The smallest side of a zone the person can set, as a fraction of the screen. */
const val MIN_ZONE_SIZE = 0.01f

private const val MAX_WASTE = 1.25f
private const val MAX_BLOCKED = 0.2

/** Where most phones have the navigation; [coversNow] checks the real place, however the phone is turned. */
private val UPRIGHT_NAVIGATION = Zone(0f, 0.94f, 1f, 1f)

/** Of the third with a button. Even if all of it lies on the button, a good part of the button is left. */
private const val MAX_BLOCKED_BUTTON = 1 / 3f
private const val FREE_THIRDS = 2

fun List<Zone>.encode(): String =
    joinToString(";") { "${it.left},${it.top},${it.right},${it.bottom}" }

/** Reads what [encode] wrote; a damaged entry is skipped, the others are kept. */
fun decodeZones(text: String): List<Zone> = text.split(';').mapNotNull { entry ->
    val sides = entry.split(',').mapNotNull(String::toFloatOrNull)
    if (sides.size != 4 || sides.any { it !in 0f..1f }) return@mapNotNull null
    Zone(sides[0], sides[1], sides[2], sides[3]).takeIf { it.width > 0 && it.height > 0 }
}
