package org.neocities.yellowhearth1.touchveto

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lays invisible windows over the damaged spots and swallows every touch that begins there.
 *
 * It has to be an accessibility service: only its windows lie above the status bar, where the
 * false touches pull the notification shade down. An ordinary overlay lies below it.
 *
 * Never rename or move this class: Android remembers by its name which services the person has
 * turned on, and after an update under another name the protection would silently be off.
 */
class GuardService : AccessibilityService(), DisplayManager.DisplayListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val covers = mutableListOf<CoverView>()
    private var shadeClosing: Job? = null
    private val pressSign = PressSign()
    private var sign: View? = null
    private var signHiding: Job? = null

    /** The covers as they were placed last; null while the service may have none. */
    private var placed: Placement? = null
    private var connected = false
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }
    private val displayManager by lazy { getSystemService(DisplayManager::class.java) }

    private data class Placement(
        val covers: List<Cover>,
        val screen: PhoneScreen,
        /** The colour of the pictures of the spots, which are there while a page of this app is open. */
        val highlight: Int,
        val watchesOutside: Boolean,
        /** Where the sign lies after a touch on a cover, see [signTop]. */
        val signTop: Float?,
    )

    /** Locking and unlocking change which covers may swallow touches. */
    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = placeCovers()
    }

    override fun onCreate() {
        super.onCreate()
        displayManager.registerDisplayListener(this, null)
        val lockChanges = IntentFilter(Intent.ACTION_USER_PRESENT).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        // Only Android itself may send these. "Not exported" would also shut out the interface of the
        // system, which tells about the unlocking, and the spots would stay unprotected after it.
        ContextCompat.registerReceiver(this, lockReceiver, lockChanges, ContextCompat.RECEIVER_EXPORTED)
        scope.launch {
            combine(guardStore.settings, guardStore.scanning, guardStore.openPages) { _, _, _ -> }
                .collect { placeCovers() }
        }
    }

    override fun onServiceConnected() {
        connected = true
        guardStore.blockedTouches.value = 0
        guardStore.serviceRunning.value = true
        placeCovers()
        scope.launch { placeCoversWithBars() }
    }

    /**
     * After a restart there are no bars yet. On the lock screen only the strip of the status bar is
     * covered, so nothing would be until the first PIN: no event tells the service about the bars.
     */
    private suspend fun placeCoversWithBars() {
        while (!hasStatusBar) delay(BARS_INTERVAL_MS)
        placeCovers()
        // The buttons may come a moment after the status bar.
        delay(BARS_INTERVAL_MS)
        placeCovers()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        guardStore.serviceRunning.value = false
        removeCovers()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        displayManager.unregisterDisplayListener(this)
        unregisterReceiver(lockReceiver)
        scope.cancel()
        super.onDestroy()
    }

    override fun onDisplayChanged(displayId: Int) {
        if (displayId == Display.DEFAULT_DISPLAY) placeCovers()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        placeCovers()
    }

    override fun onDisplayAdded(displayId: Int) = Unit
    override fun onDisplayRemoved(displayId: Int) = Unit
    override fun onInterrupt() = Unit

    /** The service asks for no events: it needs only its windows above the status bar. */
    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    private fun screenState(screen: PhoneScreen) = ScreenState(
        screen = screen,
        edges = screenEdges(screen),
        locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked,
        editing = guardStore.openPages.value > 0,
        scanning = guardStore.scanning.value,
        largeScreen = resources.configuration.smallestScreenWidthDp >= LARGE_SCREEN_DP,
    )

    /** Brings the covers in line with the phone; cheap when nothing has changed. */
    private fun placeCovers() {
        if (!connected) return
        val state = screenState(phoneScreen())
        val shadeEdge = SHADE_EDGE_DP * resources.displayMetrics.density / state.screen.height
        val next = Placement(
            covers = coversNow(guardStore.settings.value, state, shadeEdge),
            screen = state.screen,
            highlight = if (state.editing) highlightColor() else Color.TRANSPARENT,
            watchesOutside = shadeClosing?.isActive == true,
            signTop = signTop(guardStore.settings.value, state),
        )
        // Displays report a change several times a second while the refresh rate follows the content.
        if (next == placed) return
        placed = next

        // Where the shade can be pulled down, two windows lie one on the other: one hides, see CoverTouch.
        val windows = next.covers.flatMap {
            if (it.reachesShade && androidVersion.takesSwipes) listOf(it to 1, it to -1) else listOf(it to 0)
        }
        while (covers.size > windows.size) remove(covers.removeAt(covers.lastIndex))
        windows.forEachIndexed { index, (cover, _) ->
            val params = coverParams(cover, next)
            if (index < covers.size) {
                windowManager.updateViewLayout(covers[index], params)
            } else {
                covers += CoverView().also { windowManager.addView(it, params) }
            }
            covers[index].setBackgroundColor(if (cover.swallowsTouches) Color.TRANSPARENT else next.highlight)
        }
        windows.forEachIndexed { index, (cover, toTwin) ->
            covers[index].touch.reachesShade = cover.reachesShade
            covers[index].touch.twin = if (toTwin == 0) null else covers[index + toTwin].touch
        }
        updateSign()
    }

    /** Shows the sign after a touch on a cover and takes it away when its time is over. */
    private fun updateSign() {
        signHiding?.cancel()
        val place = placed
        val timeLeft = pressSign.timeLeft(SystemClock.uptimeMillis())
        if (place?.signTop == null || timeLeft == 0L) {
            sign?.let(windowManager::removeView)
            sign = null
            return
        }
        if (sign == null) {
            sign = signView(this, place.screen.width).also {
                // A window as large as its content gets 320 dp at most, too little for large fonts.
                it.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                windowManager.addView(it, signParams(it, (place.signTop * place.screen.height).roundToInt()))
            }
        }
        signHiding = scope.launch {
            delay(timeLeft)
            updateSign()
        }
    }

    private fun highlightColor() =
        phoneColors(resources.configuration.isDark).error.copy(alpha = HIGHLIGHT_ALPHA).toArgb()

    private fun removeCovers() {
        placed = null
        covers.forEach(::remove)
        covers.clear()
        updateSign()
    }

    private fun remove(cover: CoverView) {
        windowManager.removeView(cover)
        cover.tracker.releaseAll(SystemClock.uptimeMillis())
        pressSign.end(cover, SystemClock.uptimeMillis())
    }

    /** An invisible window that swallows the touches on it and writes them to the journal. */
    private inner class CoverView : View(this@GuardService) {
        val tracker = TouchTracker(guardStore.blocked, blocked = true)
        val touch = CoverTouch(SHADE_SWIPE_DP * resources.displayMetrics.density)
        private val comeBack = Runnable {
            touch.end(SystemClock.uptimeMillis())
            showOrHide()
        }

        /** See [showOrHide]. */
        private val redraw = Runnable { invalidate() }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        // The cover is not a control: a touch on it must do nothing, so there is no click to perform.
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                val onCover = placed?.run { covers.hold(event.rawX, event.rawY, screen) } == true
                if (!onCover) stopClosingShade()
                return true
            }
            if (event.actionMasked == MotionEvent.ACTION_CANCEL && touch.reachesShade) {
                tracker.forgetAll() // The window let go of the touch itself, its end is not known.
            } else {
                tracker.follow(event, phoneScreen())
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    guardStore.blockedTouches.update { it + 1 }
                    touch.begin(event.y, SystemClock.uptimeMillis())
                    showOrHide()
                    pressSign.begin(this, SystemClock.uptimeMillis())
                    // The lock screen can appear without a broadcast, for example while the phone
                    // starts. A key of the PIN hidden by a stale cover works from the second tap.
                    post {
                        placeCovers()
                        updateSign()
                    }
                }

                MotionEvent.ACTION_UP -> {
                    comeBack.run()
                    pressSign.end(this, SystemClock.uptimeMillis())
                    updateSign()
                }

                MotionEvent.ACTION_CANCEL -> {
                    pressSign.end(this, SystemClock.uptimeMillis())
                    val taken = touch.lose(event.y, SystemClock.uptimeMillis())
                    showOrHide()
                    if (taken) keepShadeClosed()
                }
            }
            return true
        }

        private fun showOrHide() {
            visibility = if (touch.hidden) INVISIBLE else VISIBLE
            removeCallbacks(comeBack)
            removeCallbacks(redraw)
            // Android gives no touches to a window without a picture, not even an empty one. A window that
            // hides and returns quickly can lose its first picture, so it draws one more when it has settled.
            if (touch.hidden) postDelayed(comeBack, COME_BACK_MS) else postDelayed(redraw, REDRAW_MS)
        }
    }

    /**
     * Undoes what the system does with a false touch that moves down from the top edge.
     *
     * Android watches such swipes above all windows: it cancels the touch here and hands it to the
     * status bar, which pulls the shade down (DisplayPolicy.requestTransientBars). No window can
     * prevent that, but the cancelled touch tells that it happened. The status bar keeps following
     * the touch for a while, so the shade is closed repeatedly, not once.
     */
    private fun keepShadeClosed() {
        shadeClosing?.cancel()
        shadeClosing = scope.launch {
            repeat(SHADE_CLOSINGS) {
                closeShade()
                delay(SHADE_CLOSING_INTERVAL_MS)
            }
            stopClosingShade()
        }
        placeCovers()
    }

    /** The broadcast needs no permission before Android 12, which has the other way instead. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun closeShade() {
        if (androidVersion.closesShade) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        }
    }

    /** Also called when the person touches the healthy screen: they may be opening the shade themselves. */
    private fun stopClosingShade() {
        val closing = shadeClosing ?: return
        shadeClosing = null
        placeCovers()
        closing.cancel()
    }

    @SuppressLint("RtlHardcoded") // The spots are places on the glass, whatever the direction of the text.
    private fun coverParams(
        cover: Cover,
        placement: Placement,
        fromRight: Boolean = androidVersion.placesFromRight(placement.screen.quarterTurns),
    ) = WindowManager.LayoutParams(
        (cover.zone.width * placement.screen.width).roundToInt().coerceAtLeast(1),
        (cover.zone.height * placement.screen.height).roundToInt().coerceAtLeast(1),
        cover.zone.pixelsFromSide(placement.screen, fromRight),
        (cover.zone.top * placement.screen.height).roundToInt(),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Not focusable: the keyboard and the back gesture stay with the app below. Touches
        // outside the cover go to the windows below it.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            // A false touch held here leaves the other fingers to the windows they are on.
            WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (cover.swallowsTouches) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) or
            (if (placement.watchesOutside) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or if (fromRight) Gravity.RIGHT else Gravity.LEFT
        // Coordinates count from the corner of the screen, under the bars and the camera too.
        if (androidVersion.measuresScreen) fitInsetsTypes = 0
        reachUnderCamera()
        title = "TouchVeto"
    }

    /** Under the status bar, in the middle; it takes no touches, so the PIN is typed as without it. */
    private fun signParams(sign: View, statusBar: Int) = WindowManager.LayoutParams(
        sign.measuredWidth,
        sign.measuredHeight,
        0,
        minOf(statusBar, (SIGN_LOWEST_DP * resources.displayMetrics.density).roundToInt() - sign.measuredHeight),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        if (androidVersion.measuresScreen) fitInsetsTypes = 0
        reachUnderCamera()
        windowAnimations = android.R.style.Animation_Toast
        title = "TouchVeto sign"
    }

    private companion object {
        const val HIGHLIGHT_ALPHA = 0.4f

        /**
         * A swipe from outside the screen begins in its first rows. A strip as high as the status
         * bar would also cover the top buttons of video players.
         */
        const val SHADE_EDGE_DP = 10

        /** A little less than Android's own distance, after which it takes a touch for a swipe. */
        const val SHADE_SWIPE_DP = 20

        /** Normally the end of the touch brings the window back; this is for an end that got lost. */
        const val COME_BACK_MS = 200L

        /** Before the other window relies on this one, see CoverTouch.RETURN_MS. */
        const val REDRAW_MS = 50L

        /** How often the service looks whether the bars of the system are there after a restart. */
        const val BARS_INTERVAL_MS = 1000L

        /** Together 1.5 s: longer than a swipe, short enough not to fight the person's own one. */
        const val SHADE_CLOSINGS = 15
        const val SHADE_CLOSING_INTERVAL_MS = 100L
    }
}
