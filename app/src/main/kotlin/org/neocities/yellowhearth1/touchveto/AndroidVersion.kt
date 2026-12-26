package org.neocities.yellowhearth1.touchveto

import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import androidx.annotation.ChecksSdkIntAtLeast

/**
 * What a version of Android can do and how it behaves, as far as this app depends on it. The
 * version is a parameter, so the tests can ask about any of them.
 */
class AndroidVersion(private val api: Int) {
    /**
     * Android takes a swipe that begins at the top edge away from the window that holds it and
     * pulls the shade down with it. Before Android 12 such a touch stays with its window, so a
     * cover at the edge is enough.
     */
    val takesSwipes get() = api >= VERSION_CODES.S

    /** A service may close the shade alone. Before, only everything that lies over the apps at once. */
    @get:ChecksSdkIntAtLeast(api = VERSION_CODES.S)
    val closesShade get() = api >= VERSION_CODES.S

    /** The colours of the wallpaper are there for apps. */
    @get:ChecksSdkIntAtLeast(api = VERSION_CODES.S)
    val hasPalette get() = api >= VERSION_CODES.S

    /** The whole screen and its bars can be measured from a service, and windows can ignore them. */
    @get:ChecksSdkIntAtLeast(api = VERSION_CODES.R)
    val measuresScreen get() = api >= VERSION_CODES.R

    /** The screen tells where its camera is, and a touch where each of its fingers is. */
    @get:ChecksSdkIntAtLeast(api = VERSION_CODES.Q)
    val tellsPlaces get() = api >= VERSION_CODES.Q

    /** Windows stay clear of the camera unless they ask to lie under it. */
    @get:ChecksSdkIntAtLeast(api = VERSION_CODES.P)
    val avoidsCamera get() = api >= VERSION_CODES.P

    /** Whether the buttons of a phone on its side are on the left. Android 7.0 had them on the right always. */
    fun buttonsOnLeft(quarterTurns: Int) = quarterTurns == 3 && api >= VERSION_CODES.N_MR1

    /**
     * Whether a window has to be placed from the right edge of the screen. Before Android 11 the
     * place of a window counts from the edge of the button bar, but only while the bar is there.
     * So it has to count from the side without buttons.
     */
    fun placesFromRight(quarterTurns: Int) = !measuresScreen && buttonsOnLeft(quarterTurns)
}

/** The version this phone runs. */
val androidVersion = AndroidVersion(VERSION.SDK_INT)
