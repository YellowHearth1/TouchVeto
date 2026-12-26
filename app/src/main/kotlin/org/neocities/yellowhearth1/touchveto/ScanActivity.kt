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
import androidx.compose.material3.LinearProgressIndicator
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
 * Finds the damaged spots: records every touch on the whole screen for a minute.
 *
 * The person moves the phone and presses the lower half meanwhile, because a loose screen fails
 * in motion and under pressure. The journal then tells the false touches from the fingers.
 */
class ScanActivity : PageActivity() {
    private enum class Stage { GET_READY, RECORDING, DONE }

    private var stage by mutableStateOf(Stage.GET_READY)
    private var secondsLeft by mutableIntStateOf(GET_READY_SECONDS)
    private var startedAt by mutableLongStateOf(Long.MAX_VALUE)
    private val systemBars by lazy { WindowCompat.getInsetsController(window, window.decorView) }
    private val tracker by lazy { TouchTracker(guardStore.found, blocked = false, recording = false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { reachUnderCamera() }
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
        tracker.releaseAll(SystemClock.uptimeMillis())
        super.onStop()
        // A scan that lost the screen saw only a part of the touches, so it does not continue.
        if (!isChangingConfigurations && stage != Stage.DONE) finish()
    }

    private suspend fun runScan() {
        countDown(GET_READY_SECONDS)
        startedAt = System.currentTimeMillis()
        stage = Stage.RECORDING
        tracker.recording = true
        countDown(RECORDING_SECONDS)
        endScan()
    }

    /** Shows what has been found, after the whole minute or when the person has had enough. */
    private fun endScan() {
        tracker.releaseAll(SystemClock.uptimeMillis())
        stage = Stage.DONE
        guardStore.scanning.value = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        systemBars.show(WindowInsetsCompat.Type.systemBars())
    }

    private suspend fun countDown(seconds: Int) {
        for (left in seconds downTo 1) {
            secondsLeft = left
            // A false swipe can bring the bars back, and then they would take the touches.
            hideSystemBars()
            delay(1_000)
        }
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
                        NoSecrets()
                        Text(secondsLeft.toString(), style = MaterialTheme.typography.displayLarge)
                        OutlinedButton(::finish) { Text(stringResource(R.string.cancel)) }
                    }

                    Stage.RECORDING -> {
                        Message(stringResource(R.string.scan_recording))
                        NoSecrets()
                        LinearProgressIndicator({ 1f - secondsLeft.toFloat() / RECORDING_SECONDS })
                        Text(pluralStringResource(R.plurals.scan_found, found.size, found.size))
                        OutlinedButton(::endScan) { Text(stringResource(R.string.scan_stop)) }
                    }

                    Stage.DONE -> Result(found.size)
                }
            }
        }
    }

    @Composable
    private fun Result(count: Int) {
        if (count == 0) {
            Message(stringResource(R.string.scan_nothing))
            Button(::finish) { Text(stringResource(R.string.close)) }
        } else {
            Message(pluralStringResource(R.plurals.scan_found, count, count))
            Text(stringResource(R.string.scan_result_hint), textAlign = TextAlign.Center)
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
    private fun FoundPoints(found: List<TouchRecord>) {
        val falseColor = MaterialTheme.colorScheme.error
        val fingerColor = MaterialTheme.colorScheme.outline
        Canvas(Modifier.fillMaxSize()) {
            found.forEach {
                val place = Offset(it.point.x * size.width, it.point.y * size.height)
                if (it.looksFalse) {
                    drawCircle(falseColor, 8.dp.toPx(), place)
                } else {
                    drawCircle(fingerColor, 7.dp.toPx(), place, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }

    private companion object {
        const val GET_READY_SECONDS = 5
        const val RECORDING_SECONDS = 60
    }
}
