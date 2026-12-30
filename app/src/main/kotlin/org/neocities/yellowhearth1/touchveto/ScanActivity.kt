package org.neocities.yellowhearth1.touchveto

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/**
 * Finds the damaged spots: records every touch on the whole screen for as long as the person wants.
 *
 * Hands-off, the phone lies there alone, so every touch is a false one and nothing has to be guessed.
 * By hand, the person shakes the phone and presses the sore spots, because a loose screen fails in
 * motion and under pressure. Then the journal guesses which touches were not the fingers.
 */
class ScanActivity : PageActivity() {
    private enum class Stage { GET_READY, RECORDING, DONE }

    private val handsOff by lazy { intent.getBooleanExtra(EXTRA_HANDS_OFF, false) }
    private var stage by mutableStateOf(Stage.GET_READY)
    private var secondsLeft by mutableIntStateOf(GET_READY_SECONDS)
    private var startedAt by mutableLongStateOf(Long.MAX_VALUE)
    private val systemBars by lazy { WindowCompat.getInsetsController(window, window.decorView) }
    private val tracker by lazy { TouchTracker(guardStore.found, blocked = false, recording = false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { reachUnderCamera() }
        if (!handsOff) startRecording()
        setContent {
            GuardTheme {
                if (stage != Stage.DONE) LaunchedEffect(Unit) { runScan() }
                ScanScreen()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The person can come back to the result, and by then the spots are protected again.
        guardStore.scanning.value = stage != Stage.DONE
    }

    override fun onStop() {
        guardStore.scanning.value = false
        super.onStop()
        // Without the screen a scan sees nothing, but what it has seen waits for the person: shaking
        // the phone easily presses the power button.
        if (stage == Stage.RECORDING) endScan() else if (stage == Stage.GET_READY && !isChangingConfigurations) finish()
    }

    private fun startRecording() {
        startedAt = System.currentTimeMillis()
        stage = Stage.RECORDING
        tracker.recording = true
    }

    private suspend fun runScan() {
        while (true) {
            // A false swipe can bring the bars back, and then they would take the touches.
            hideSystemBars()
            delay(1_000)
            if (stage == Stage.GET_READY && --secondsLeft == 0) startRecording()
            if (handsOff) guardStore.found.markFalse(startedAt, System.currentTimeMillis() - HAND_COMES_BACK_MS)
        }
    }

    private fun endByButton() {
        tracker.dropLast(SystemClock.uptimeMillis())
        endScan()
    }

    private fun endScan() {
        tracker.releaseAll(SystemClock.uptimeMillis())
        stage = Stage.DONE
        guardStore.scanning.value = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        systemBars.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun hideSystemBars() {
        systemBars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        systemBars.hide(WindowInsetsCompat.Type.systemBars())
    }

    /** Sees every touch before the buttons do. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (stage != Stage.DONE) tracker.follow(event, phoneScreen())
        return super.dispatchTouchEvent(event)
    }

    private fun showFound() {
        startActivity(Intent(this, JournalActivity::class.java).putExtra(JournalActivity.EXTRA_SINCE, startedAt))
        finish()
    }

    @Composable
    private fun ScanScreen() {
        val all by guardStore.found.records.collectAsStateWithLifecycle()
        val found = all.filter { it.startedAt >= startedAt }
        val count by tracker.written.collectAsStateWithLifecycle()
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
            FoundPoints(found)
            // The lower half is for the presses the person is asked for, so the button is above it.
            val upperHalf = LocalWindowInfo.current.containerDpSize.height / 2
            Column(
                Modifier.wrapContentHeight(Alignment.Top).heightIn(min = upperHalf).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom),
            ) {
                when (stage) {
                    Stage.GET_READY -> {
                        Message(stringResource(R.string.scan_get_ready))
                        Text(secondsLeft.toString(), style = MaterialTheme.typography.displayLarge)
                        OutlinedButton(::finish) { Text(stringResource(R.string.cancel)) }
                    }

                    Stage.RECORDING -> {
                        Message(stringResource(if (handsOff) R.string.scan_leave_alone else R.string.scan_provoke))
                        Note(stringResource(if (handsOff) R.string.scan_all_false else R.string.scan_glass_mistaken))
                        if (!handsOff) NoSecrets()
                        Text(pluralStringResource(R.plurals.scan_found, count, count))
                        Button(::endByButton) { Text(stringResource(R.string.scan_done)) }
                    }

                    Stage.DONE -> Result(count, found.count { it.isFalse(emptyList()) })
                }
            }
        }
    }

    @Composable
    private fun Result(count: Int, ghosts: Int) {
        if (count == 0) {
            Message(stringResource(R.string.scan_nothing))
            Button(::finish) { Text(stringResource(R.string.close)) }
        } else {
            Message(pluralStringResource(R.plurals.scan_found, count, count))
            Note(if (ghosts == 0) stringResource(R.string.scan_no_ghosts) else pluralStringResource(R.plurals.scan_ghosts, ghosts, ghosts))
            Note(stringResource(if (handsOff) R.string.scan_result_hands_off else R.string.scan_result_by_hand))
            Button(::showFound) { Text(stringResource(R.string.scan_show)) }
        }
    }

    /** The journal keeps the places in order: a PIN typed "as if" could be read from them. */
    @Composable
    private fun NoSecrets() = Text(
        stringResource(R.string.scan_no_secrets),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center,
    )

    @Composable
    private fun Message(text: String) =
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)

    @Composable
    private fun Note(text: String) = Text(text, textAlign = TextAlign.Center)

    @Composable
    private fun FoundPoints(found: List<TouchRecord>) {
        val falseColor = MaterialTheme.colorScheme.error
        val fingerColor = MaterialTheme.colorScheme.outline
        Canvas(Modifier.fillMaxSize()) {
            found.forEach {
                val place = Offset(it.point.x * size.width, it.point.y * size.height)
                if (it.isFalse(emptyList()) || handsOff && stage == Stage.RECORDING) {
                    drawCircle(falseColor, 8.dp.toPx(), place)
                } else {
                    drawCircle(fingerColor, 7.dp.toPx(), place, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }

    companion object {
        /** True to record a phone that nobody touches. */
        const val EXTRA_HANDS_OFF = "hands_off"

        /** Enough to put the phone down. */
        private const val GET_READY_SECONDS = 10

        /** The touches of this last moment may be those of the hand that comes to end the recording. */
        private const val HAND_COMES_BACK_MS = 5_000
    }
}
