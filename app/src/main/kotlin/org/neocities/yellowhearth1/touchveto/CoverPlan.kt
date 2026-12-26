package org.neocities.yellowhearth1.touchveto

/** What the service knows about the phone at the moment. */
data class ScreenState(
    val screen: PhoneScreen,
    val edges: ScreenEdges,
    val locked: Boolean,
    /** A page of this app is open and shows the zones. */
    val editing: Boolean,
    val scanning: Boolean,
    /** A tablet or an unfolded phone, see [LARGE_SCREEN_DP]. */
    val largeScreen: Boolean = false,
)

/**
 * From this smallest width on, Android may put all buttons together at one end or in the middle of
 * the bar (Launcher3, WindowManagerProxy.MIN_TABLET_WIDTH). Where they are, a service is not told.
 */
const val LARGE_SCREEN_DP = 600

/**
 * One window to lay over the screen, in fractions of the screen as it is turned now. A cover that
 * lets the touches through is only the picture of a protected spot.
 */
data class Cover(val zone: Zone, val swallowsTouches: Boolean) {
    /** Whether a touch sliding off this cover can pull the notification shade down. */
    val reachesShade get() = swallowsTouches && zone.top < SHADE_SWIPE_START
}

/**
 * Decides what is covered now. [shadeEdge] is the height of the strip that keeps the shade closed.
 *
 * The person must never be locked out by their own zones. So on the lock screen, where the PIN is
 * typed, and in this app, where zones are removed, only the part of a zone in the spare strip
 * blocks touches, and in every position of the phone some of the navigation stays free.
 */
fun coversNow(settings: GuardSettings, state: ScreenState, shadeEdge: Float): List<Cover> {
    if (!settings.enabled || state.scanning) return emptyList()
    val screen = state.screen
    val shown = state.editing || screen.landscape || !settings.landscapeOnly
    val spots = if (shown) settings.zones.map { it.rotated(screen.quarterTurns) } else emptyList()

    // On its side, the phone has the shade behind another edge than the damaged spots.
    val edge = Zone(0f, 0f, 1f, shadeEdge).takeIf { screen.landscape && settings.closeShadeInLandscape }
    val blocking = if (state.locked || state.editing) {
        spots.mapNotNull { spot -> state.edges.spare?.let(spot::intersection) }
    } else {
        spots
    }
    val free = state.edges.navigation.fold(listOfNotNull(edge) + blocking) { zones, strip ->
        if (state.largeScreen) zones.mapNotNull { it.outside(strip) } else zones.leavingFree(strip)
    }
    val pictures = if (state.editing) spots else emptyList()
    return free.map { Cover(it, swallowsTouches = true) } + pictures.map { Cover(it, swallowsTouches = false) }
}

/**
 * The top of the sign [PressSign] in fractions of the screen, or null where it does not belong: it
 * is for typing the PIN, and only upright there is free room between the status bar and the clock.
 */
fun signTop(settings: GuardSettings, state: ScreenState): Float? {
    val upright = state.screen.quarterTurns == 0 && !state.screen.landscape
    return state.edges.spare?.bottom?.takeIf { settings.enabled && settings.signWhenLocked && state.locked && upright }
}

/** These zones; one that would take the last button of a navigation [strip] is cut off before it. */
private fun List<Zone>.leavingFree(strip: Zone): List<Zone> = fold(emptyList()) { kept, zone ->
    if ((kept + zone).leaveButtonIn(strip)) kept + zone else kept + listOfNotNull(zone.outside(strip))
}

/**
 * Whether a touch, given by its pixel on the [screen], lies on a cover.
 *
 * Android tells a window that a touch landed outside it, but hides the place if it is in another
 * app: it gives the corner from which the upright screen is counted. That is not a place.
 */
fun List<Cover>.hold(x: Float, y: Float, screen: PhoneScreen): Boolean {
    val origin = TouchPoint(0f, 0f)
    val point = TouchPoint(x / screen.width, y / screen.height)
    if (point == origin || screen.upright(x, y) == origin) return false
    return any { it.swallowsTouches && it.zone.contains(point) }
}

/** Android takes a swipe for the shade only when it begins near the top edge. */
private const val SHADE_SWIPE_START = 0.1f
