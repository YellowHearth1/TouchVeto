package org.neocities.yellowhearth1.touchveto

import android.hardware.display.DisplayManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date

/** The journal of touches: which of them were false, and the button that blocks their places. */
class JournalActivity : PageActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = phoneScreen()
        val margin = SPOT_MARGIN_DP * resources.displayMetrics.density
        setContent {
            GuardTheme {
                JournalScreen(
                    store = guardStore,
                    since = intent.getLongExtra(EXTRA_SINCE, 0),
                    aspectRatio = screen.uprightWidth.toFloat() / screen.uprightHeight,
                    onBlock = { protect(zonesCovering(it, margin / screen.uprightWidth, margin / screen.uprightHeight)) },
                    onBack = ::finish,
                )
            }
        }
    }

    companion object {
        /** Show only the touches from this wall-clock time on; used after a scan. */
        const val EXTRA_SINCE = "since"

        /** False touches wander around the damaged spot, so it is covered with a reserve. */
        private const val SPOT_MARGIN_DP = 20
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun JournalScreen(
    store: GuardStore,
    since: Long,
    aspectRatio: Float,
    onBlock: (List<TouchPoint>) -> Unit,
    onBack: () -> Unit,
) {
    val blocked by store.blocked.records.collectAsStateWithLifecycle()
    val found by store.found.records.collectAsStateWithLifecycle()
    val all = remember(blocked, found) { (blocked + found).sortedBy { it.startedAt } }
    val settings by store.settings.collectAsStateWithLifecycle()
    val running by store.serviceRunning.collectAsStateWithLifecycle()
    val records = remember(all, since) { all.filter { it.startedAt >= since }.asReversed() }
    val toBlock = remember(records, settings.zones) { records.unprotectedPoints(settings.zones) }
    var shownKey by rememberSaveable { mutableStateOf<Long?>(null) }
    val shown = records.find { it.key == shownKey }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val blockLabel = when {
        records.none { it.isFalse(settings.zones) } -> R.string.journal_none_ticked
        toBlock.isNotEmpty() -> R.string.journal_block
        !running || !settings.enabled -> R.string.journal_guard_off
        else -> R.string.journal_all_blocked
    }

    if (confirmClear) {
        RemoveDialog(
            title = stringResource(R.string.journal_clear_title),
            text = stringResource(R.string.journal_clear_text),
            button = stringResource(R.string.journal_clear),
            onRemove = store::clearJournal,
            onDismiss = { confirmClear = false },
        )
    }

    Box {
        SettingsPage(
            title = stringResource(R.string.journal),
            onBack = onBack,
            actions = {
                TextButton({ confirmClear = true }, enabled = all.isNotEmpty()) { Text(stringResource(R.string.journal_clear)) }
            },
        ) {
            item {
                Row(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PhoneMap(
                        stringResource(R.string.journal_map),
                        aspectRatio,
                        settings.zones,
                        touches = records,
                        shown = shown,
                    )
                    Text(stringResource(if (records.isEmpty()) R.string.journal_empty else R.string.journal_hint))
                }
            }
            if (records.isNotEmpty()) {
                item {
                    Button({ onBlock(toBlock) }, Modifier.fillMaxWidth().padding(vertical = 8.dp), enabled = toBlock.isNotEmpty()) {
                        Text(stringResource(blockLabel))
                    }
                }
            }
            itemsIndexed(records, key = { _, record -> record.key }) { index, record ->
                RecordRow(
                    record = record,
                    isFalse = record.isFalse(settings.zones),
                    shapes = rowShapes(index, records.size),
                    shown = record.key == shownKey,
                    onShow = { shownKey = if (record.key == shownKey) null else record.key },
                    onMark = { store.mark(record, it) },
                )
            }
        }
        if (shown != null) PlaceOnScreen(shown.point)
    }
}

/** A bright spot over the whole window at the very place of the touch, however the phone is turned. */
@Composable
private fun PlaceOnScreen(point: TouchPoint) {
    val color = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    var rotation by remember { mutableIntStateOf(context.builtInDisplay.rotation) }
    DisposableEffect(context) {
        // Turning from one side straight to the other does not recreate the screen.
        val displays = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                rotation = context.builtInDisplay.rotation
            }

            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
        }
        displays.registerDisplayListener(listener, null)
        onDispose { displays.unregisterDisplayListener(listener) }
    }
    val now = Zone(point.x, point.y, point.x, point.y).rotated(rotation)
    Canvas(Modifier.fillMaxSize()) {
        val place = Offset(now.left * size.width, now.top * size.height)
        drawCircle(color.copy(alpha = 0.4f), 48.dp.toPx(), place)
        drawCircle(color, 48.dp.toPx(), place, style = Stroke(4.dp.toPx()))
        drawCircle(color, 10.dp.toPx(), place)
    }
}

/** A touch on the row lights its place up on the screen, the tick is the person's verdict. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecordRow(
    record: TouchRecord,
    isFalse: Boolean,
    shapes: ListItemShapes,
    shown: Boolean,
    onShow: () -> Unit,
    onMark: (Boolean) -> Unit,
) {
    val time = remember(record.startedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(record.startedAt))
    }
    val place = stringArrayResource(R.array.places)[record.point.ninth]
    val falseTouch = stringResource(R.string.touch_false, place)
    SegmentedListItem(
        selected = shown,
        onClick = onShow,
        shapes = shapes,
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(standsOut = true),
        overlineContent = { Text(time) },
        supportingContent = { Text(record.inWords().joinToString()) },
        trailingContent = {
            Checkbox(isFalse, onMark, Modifier.semantics { contentDescription = falseTouch })
        },
        content = { Text(place) },
    )
}

@Composable
private fun TouchRecord.inWords(): List<String> {
    val source = stringResource(if (blocked) R.string.touch_blocked else R.string.touch_scanned)
    val duration = durationMs ?: return if (blocked) listOf(source) else listOf(source, stringResource(R.string.touch_no_end))
    return listOf(
        source,
        if (duration < 100) stringResource(R.string.touch_short) else stringResource(R.string.touch_seconds, duration / 1000f),
        stringResource(if (travel < VISIBLE_TRAVEL) R.string.touch_still else R.string.touch_moved),
    )
}

private const val VISIBLE_TRAVEL = 0.002f
