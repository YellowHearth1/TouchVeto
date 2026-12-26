package org.neocities.yellowhearth1.touchveto

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/** The screen as it is turned now: its size in pixels and its quarter turns (Surface.ROTATION_*). */
data class PhoneScreen(val quarterTurns: Int, val width: Int, val height: Int) {
    private val onItsSide get() = quarterTurns % 2 == 1

    val landscape get() = width > height
    val uprightWidth get() = if (onItsSide) height else width
    val uprightHeight get() = if (onItsSide) width else height

    /** The place on the upright screen of a pixel seen on the screen as it is turned now. */
    fun upright(x: Float, y: Float) =
        TouchPoint((x / width).coerceIn(0f, 1f), (y / height).coerceIn(0f, 1f)).upright(quarterTurns)
}

/**
 * The size and the rotation come from sources that change at different moments, so only the
 * rotation decides which side is the width. [naturallyWide] is true for most tablets.
 */
fun phoneScreen(quarterTurns: Int, oneSide: Int, otherSide: Int, naturallyWide: Boolean): PhoneScreen {
    val short = minOf(oneSide, otherSide)
    val long = maxOf(oneSide, otherSide)
    val wide = naturallyWide != (quarterTurns % 2 == 1)
    return if (wide) PhoneScreen(quarterTurns, long, short) else PhoneScreen(quarterTurns, short, long)
}

/** How far this zone lies from the left edge of the [screen], or from the right one. */
fun Zone.pixelsFromSide(screen: PhoneScreen, fromRight: Boolean) =
    ((if (fromRight) 1 - right else left) * screen.width).roundToInt()

/** Widths in pixels of what Android keeps along the sides of the screen as it is turned now. */
data class Sides(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/**
 * What Android keeps along the edges of the screen as it is turned now, in fractions of it.
 *
 * @property spare the strip at the top of the glass, with the status bar or beside the camera:
 * nobody puts buttons there. Null upside down, where the lock screen has its emergency call.
 * @property navigation strips with the back, home and recents buttons or with the swipe home.
 */
data class ScreenEdges(val spare: Zone?, val navigation: List<Zone>)

fun screenEdges(screen: PhoneScreen, statusBar: Int, cutout: Sides, navigation: Sides): ScreenEdges {
    fun leftStrip(pixels: Int) = Zone(0f, 0f, pixels.toFloat() / screen.width, 1f)
    fun rightStrip(pixels: Int) = Zone(1 - pixels.toFloat() / screen.width, 0f, 1f, 1f)
    fun Zone.unlessEmpty() = takeIf { it.width > 0 && it.height > 0 }
    val spare = when (screen.quarterTurns) {
        0 -> Zone(0f, 0f, 1f, maxOf(statusBar, cutout.top).toFloat() / screen.height)
        1 -> leftStrip(cutout.left)
        3 -> rightStrip(cutout.right)
        else -> null
    }
    val bottom = Zone(0f, 1 - navigation.bottom.toFloat() / screen.height, 1f, 1f)
    return ScreenEdges(
        spare = spare?.unlessEmpty(),
        navigation = listOf(bottom, leftStrip(navigation.left), rightStrip(navigation.right)).mapNotNull { it.unlessEmpty() },
    )
}

/**
 * The sides with the back, home and recents buttons, for versions of Android that do not tell.
 *
 * @param usableWidth, usableHeight what apps get of the [screen]: all but the bar and the [cutout].
 * @param swipe the height of the strip for the swipe home, which some phones have without any bar.
 */
fun navigationSides(
    version: AndroidVersion,
    screen: PhoneScreen,
    usableWidth: Int,
    usableHeight: Int,
    cutout: Sides,
    swipe: Int,
): Sides {
    val beside = (screen.width - usableWidth - cutout.left - cutout.right).coerceAtLeast(0)
    val below = (screen.height - usableHeight - cutout.top - cutout.bottom).coerceAtLeast(0)
    return when {
        beside == 0 -> Sides(bottom = maxOf(below, swipe))
        version.buttonsOnLeft(screen.quarterTurns) -> Sides(left = beside, bottom = below)
        else -> Sides(right = beside, bottom = below)
    }
}

private val Context.screenInsets: WindowInsets
    @RequiresApi(Build.VERSION_CODES.R) get() = getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets

/** False for some seconds after a restart: the service starts before the interface of the system. */
val Context.hasStatusBar: Boolean
    get() = !androidVersion.measuresScreen ||
        screenInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top > 0

/** The edges of the built-in [screen] at this moment, also while an app hides the bars. */
fun Context.screenEdges(screen: PhoneScreen): ScreenEdges {
    if (!androidVersion.measuresScreen) return estimatedEdges(screen)
    val insets = screenInsets
    fun sidesOf(types: Int) = insets.getInsetsIgnoringVisibility(types).let { Sides(it.left, it.top, it.right, it.bottom) }
    return screenEdges(
        screen = screen,
        statusBar = sidesOf(WindowInsets.Type.statusBars()).top,
        cutout = sidesOf(WindowInsets.Type.displayCutout()),
        // With gestures the bar may be missing, but the swipe home still needs its strip.
        navigation = sidesOf(WindowInsets.Type.navigationBars() or WindowInsets.Type.mandatorySystemGestures()),
    )
}

/** The edges before Android 11, put together from what a service can learn there. */
@Suppress("DEPRECATION") // Only for the versions that have nothing else.
private fun Context.estimatedEdges(screen: PhoneScreen): ScreenEdges {
    val usable = Point().also(builtInDisplay::getSize)
    val cutout = if (androidVersion.tellsPlaces) {
        builtInDisplay.cutout?.run { Sides(safeInsetLeft, safeInsetTop, safeInsetRight, safeInsetBottom) }
    } else {
        null
    } ?: Sides()
    val density = resources.displayMetrics.density
    return screenEdges(
        screen = screen,
        statusBar = statusBarHeight() ?: (USUAL_STATUS_BAR_DP * density).roundToInt(),
        cutout = cutout,
        navigation = navigationSides(
            androidVersion, screen, usable.x, usable.y, cutout, swipe = (SWIPE_HOME_DP * density).roundToInt(),
        ),
    )
}

/** As the phone's maker has set it; no function tells it to a service before Android 11. */
@SuppressLint("DiscouragedApi", "InternalInsetResource")
private fun Context.statusBarHeight(): Int? {
    val id = resources.getIdentifier("status_bar_height", "dimen", "android")
    return if (id == 0) null else resources.getDimensionPixelSize(id)
}

val Context.builtInDisplay: Display
    get() = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)

/** The built-in screen at this moment. */
fun Context.phoneScreen(): PhoneScreen {
    val display = builtInDisplay
    val size = if (androidVersion.measuresScreen) {
        getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.run { Point(width(), height()) }
    } else {
        @Suppress("DEPRECATION")
        Point().also(display::getRealSize)
    }
    return phoneScreen(
        quarterTurns = display.rotation,
        oneSide = size.x,
        otherSide = size.y,
        naturallyWide = display.mode.physicalWidth > display.mode.physicalHeight,
    )
}

/** Lets a window lie under the camera, on every edge from Android 11 on and on the short ones before. */
fun WindowManager.LayoutParams.reachUnderCamera() {
    if (androidVersion.measuresScreen) {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else if (androidVersion.avoidsCamera) {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
}

/** Android's own height of the status bar before phones had cameras in it. */
private const val USUAL_STATUS_BAR_DP = 24

/** The height that Android 10 keeps for the swipe home. */
private const val SWIPE_HOME_DP = 32
