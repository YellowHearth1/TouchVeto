package org.neocities.yellowhearth1.touchveto

/**
 * What one cover does with the touch on it; the window only carries it out. Times are in
 * milliseconds of one clock.
 *
 * Android watches swipes from the top edge above all windows. It takes such a touch from the
 * window that holds it and hands it to the status bar, which pulls the shade down
 * (DisplayPolicy.requestTransientBars). A touch that no window holds cannot be handed over
 * (InputDispatcher.transferTouchOnDisplay): the shade does not move at all. So near the shade two
 * windows lie on one spot. The one that is touched hides and comes back when it has lost the
 * touch; the other catches the next one meanwhile. Before Android 12 no touch is taken away, and
 * one window is enough.
 *
 * @param swipe the distance in pixels after which Android takes a touch for a swipe.
 */
class CoverTouch(private val swipe: Float) {
    /** Whether a touch taken from this cover pulls the shade down. */
    var reachesShade = false

    /** The other cover on the same spot; null where one is enough. */
    var twin: CoverTouch? = null
    var hidden = false
        private set
    private var startY = 0f
    private var shownAt = 0L

    /** Hides only if the twin is there, or else quick touches would find neither of them. */
    fun begin(y: Float, now: Long) {
        startY = y
        hidden = twin?.isThere(now) == true
    }

    fun end(now: Long) {
        if (hidden) shownAt = now
        hidden = false
    }

    /**
     * The window has lost the touch: it hid itself, or the system took the touch away.
     *
     * @return whether the system took it to pull the shade down.
     */
    fun lose(y: Float, now: Long): Boolean {
        end(now)
        return reachesShade && y - startY > swipe
    }

    private fun isThere(now: Long) = !hidden && now - shownAt >= RETURN_MS

    companion object {
        /** Android needs up to this long to show a window again and to give it touches. */
        const val RETURN_MS = 100L
    }
}
