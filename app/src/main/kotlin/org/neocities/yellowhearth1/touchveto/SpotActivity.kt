package org.neocities.yellowhearth1.touchveto

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** One protected spot: its size, its exact edges and the way to remove it. */
class SpotActivity : PageActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val index = intent.getIntExtra(EXTRA_INDEX, 0)
        val screen = phoneScreen()
        val step = SIZE_STEP_DP * resources.displayMetrics.density
        setContent {
            GuardTheme {
                val settings by guardStore.settings.collectAsStateWithLifecycle()
                // Gone for a moment while the page closes after the spot was removed.
                val zone = settings.zones.getOrNull(index) ?: return@GuardTheme
                SpotScreen(
                    zone = zone,
                    zones = settings.zones,
                    aspectRatio = screen.uprightWidth.toFloat() / screen.uprightHeight,
                    resized = { steps -> zone.resized(steps * step / screen.uprightWidth, steps * step / screen.uprightHeight) },
                    onChange = { new -> guardStore.change { it.copy(zones = it.zones.replaced(index, new)) } },
                    onRemove = {
                        finish()
                        guardStore.change { it.copy(zones = it.zones - zone) }
                    },
                    onBack = ::finish,
                )
            }
        }
    }

    companion object {
        /** The place of the spot in the list. */
        const val EXTRA_INDEX = "index"

        private const val SIZE_STEP_DP = 8
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpotScreen(
    zone: Zone,
    zones: List<Zone>,
    aspectRatio: Float,
    resized: (steps: Int) -> Zone?,
    onChange: (Zone) -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    var exact by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    if (confirmRemove) {
        RemoveDialog(
            title = stringResource(R.string.spot_remove_title),
            text = stringResource(R.string.spot_remove_text),
            button = stringResource(R.string.spot_remove_button),
            onRemove = onRemove,
            onDismiss = { confirmRemove = false },
        )
    }

    SettingsPage(stringArrayResource(R.array.spots)[zone.centre.ninth], onBack) {
        item { Paragraph(stringResource(R.string.spot_hint)) }
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
                PhoneMap(stringResource(R.string.spot_map), aspectRatio, zones, selected = zone)
            }
        }
        item {
            Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                val smaller = resized(-1)
                val larger = resized(1)?.takeIf { it != zone && zones.replaced(zones.indexOf(zone), it).fits() }
                FilledTonalButton({ smaller?.let(onChange) }, Modifier.weight(1f), enabled = smaller != null) {
                    Text(stringResource(R.string.spot_smaller))
                }
                FilledTonalButton({ larger?.let(onChange) }, Modifier.weight(1f), enabled = larger != null) {
                    Text(stringResource(R.string.spot_larger))
                }
            }
        }
        item {
            RowGroup(
                null,
                listOf { shapes ->
                    SwitchRow(shapes, stringResource(R.string.spot_exact), stringResource(R.string.spot_exact_details), exact) { exact = it }
                },
            )
        }
        item { AnimatedVisibility(exact) { EdgeRows(zone, onChange) } }
        item {
            Box(Modifier.padding(top = 16.dp)) {
                RowGroup(null, listOf { shapes -> ActionRow(shapes, stringResource(R.string.spot_remove)) { confirmRemove = true } })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EdgeRows(zone: Zone, onChange: (Zone) -> Unit) = RowGroup(
    stringResource(R.string.spot_edges),
    listOf(
        { EdgeRow(it, R.string.edge_left, zone.left, 0f..zone.right - MIN_ZONE_SIZE) { x -> onChange(zone.copy(left = x)) } },
        { EdgeRow(it, R.string.edge_right, zone.right, zone.left + MIN_ZONE_SIZE..1f) { x -> onChange(zone.copy(right = x)) } },
        { EdgeRow(it, R.string.edge_top, zone.top, 0f..zone.bottom - MIN_ZONE_SIZE) { y -> onChange(zone.copy(top = y)) } },
        { EdgeRow(it, R.string.edge_bottom, zone.bottom, zone.top + MIN_ZONE_SIZE..1f) { y -> onChange(zone.copy(bottom = y)) } },
    ),
)

/** Moves one edge; the highlighted area on the screen follows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EdgeRow(
    shapes: ListItemShapes,
    label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val text = stringResource(label)
    SegmentedListItem(shapes = shapes, colors = rowColors()) {
        Column {
            Text(text)
            Slider(value, onChange, Modifier.semantics { contentDescription = text }, valueRange = range)
        }
    }
}
