package org.neocities.yellowhearth1.touchveto

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * When the sign "the screen pressed itself" is shown.
 *
 * Near the shade a cover hides as soon as it is touched (see [CoverTouch]) and never learns when the
 * touch ends, so the sign cannot say that the screen is pressed right now. It stays for a while after
 * the last thing known of any touch.
 */
class PressSign {
    private val held = mutableSetOf<Any>()
    private var last: Long? = null

    /** The [cover] has caught a touch. */
    fun begin(cover: Any, now: Long) {
        held += cover
        last = now
    }

    /** The [cover] has no touch any more; nothing happens if it had none. */
    fun end(cover: Any, now: Long) {
        if (held.remove(cover)) last = now
    }

    /** For how many milliseconds the sign stays, as far as is known [now]; 0 if there is none. */
    fun timeLeft(now: Long): Long = when {
        held.isNotEmpty() -> SHOWN_MS
        else -> last?.let { (it + SHOWN_MS - now).coerceAtLeast(0) } ?: 0
    }

    companion object {
        /** False touches come in bursts: long enough to join them, short enough not to be in the way. */
        const val SHOWN_MS = 10_000L
    }
}

/**
 * The sign itself, as wide as its text. An ordinary view with the colours of the theme: the first
 * page of Compose takes long to build, and the service would answer no touches meanwhile.
 */
fun signView(context: Context, screenWidth: Int): View = TextView(context).apply {
    val colors = context.phoneColors(resources.configuration.isDark)
    fun pixels(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()
    setText(R.string.sign_text)
    setTextColor(colors.onErrorContainer.toArgb())
    background = GradientDrawable().apply {
        setColor(colors.errorContainer.toArgb())
        cornerRadius = pixels(SIGN_CORNER_DP).toFloat()
    }
    setPadding(pixels(SIGN_SIDE_DP), pixels(SIGN_TOP_DP), pixels(SIGN_SIDE_DP), pixels(SIGN_TOP_DP))
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    // One line and not much larger than usual, or else it could reach the texts of the PIN page.
    isSingleLine = true
    setTextSize(TypedValue.COMPLEX_UNIT_SP, SIGN_TEXT_SP)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, minOf(textSize, pixels(SIGN_LARGEST_TEXT_DP).toFloat()))
    val room = screenWidth - pixels(4 * SIGN_SIDE_DP)
    val needed = paint.measureText(text.toString())
    // Rounded down: the width of letters does not follow their size exactly.
    if (needed > room) setTextSize(TypedValue.COMPLEX_UNIT_PX, floor(textSize * room / needed))
}

/**
 * How low the sign may reach: Android writes "Enter PIN" from 72 dp on. Under a high status bar the
 * sign begins a little inside it, below the camera and the icons.
 */
const val SIGN_LOWEST_DP = 72

/** The size of labels in Material 3. */
private const val SIGN_TEXT_SP = 14f
private const val SIGN_LARGEST_TEXT_DP = 18
private const val SIGN_SIDE_DP = 16
private const val SIGN_TOP_DP = 4
private const val SIGN_CORNER_DP = 28
