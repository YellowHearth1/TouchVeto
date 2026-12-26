package org.neocities.yellowhearth1.touchveto

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Where the main screen can lead. */
class MainActions(
    val openAccessibility: () -> Unit,
    val openAppInfo: () -> Unit,
    val openSpot: (index: Int) -> Unit,
    val scan: () -> Unit,
    val openJournal: () -> Unit,
    val protectCamera: () -> Unit,
)

@Composable
fun MainScreen(store: GuardStore, cameraArea: Zone, actions: MainActions) {
    val settings by store.settings.collectAsStateWithLifecycle()
    val running by store.serviceRunning.collectAsStateWithLifecycle()
    val blocked by store.blockedTouches.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.app_name)) {
        item { Paragraph(stateInWords(running, settings, blocked)) }
        item {
            MainSwitch(
                title = stringResource(R.string.guard_switch),
                checked = running && settings.enabled,
                onChange = { on -> if (running) store.change { it.copy(enabled = on) } else actions.openAccessibility() },
            )
        }
        if (!running) item { SetupRows(actions) }
        item { SpotRows(settings.zones, cameraArea, highlighted = running && settings.enabled, actions) }
        item { SearchRows(actions) }
        item { TimeRows(store, settings) }
    }
}

/** What is protected now, whether it works and what to do next. */
@Composable
private fun stateInWords(running: Boolean, settings: GuardSettings, blocked: Int) = when {
    !running -> stringResource(R.string.protection_not_allowed)
    !settings.enabled -> stringResource(R.string.protection_off)
    settings.zones.isEmpty() -> stringResource(R.string.protection_no_spots)
    else -> pluralStringResource(R.plurals.protection_working, blocked, blocked)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupRows(actions: MainActions) = RowGroup(
    stringResource(R.string.setup),
    listOf(
        {
            ActionRow(
                it,
                stringResource(R.string.setup_open),
                stringResource(R.string.setup_open_details, stringResource(R.string.app_name)),
                actions.openAccessibility,
            )
        },
        {
            ActionRow(
                it,
                stringResource(R.string.setup_restricted),
                stringResource(R.string.setup_restricted_details),
                actions.openAppInfo,
            )
        },
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpotRows(zones: List<Zone>, cameraArea: Zone, highlighted: Boolean, actions: MainActions) {
    val names = stringArrayResource(R.array.spots)
    val rows = buildList<@Composable (ListItemShapes) -> Unit> {
        zones.forEachIndexed { index, zone ->
            add { ActionRow(it, names[zone.centre.ninth], stringResource(R.string.spot_details)) { actions.openSpot(index) } }
        }
        if (zones.none { it.covers(cameraArea) }) {
            add {
                ActionRow(it, stringResource(R.string.add_camera), stringResource(R.string.add_camera_details), actions.protectCamera)
            }
        }
    }
    RowGroup(stringResource(R.string.spots), rows)
    if (highlighted && zones.isNotEmpty()) Paragraph(stringResource(R.string.spots_highlighted))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchRows(actions: MainActions) = RowGroup(
    stringResource(R.string.search),
    listOf(
        { ActionRow(it, stringResource(R.string.find_spots), stringResource(R.string.find_spots_details), actions.scan) },
        { ActionRow(it, stringResource(R.string.journal), stringResource(R.string.journal_details), actions.openJournal) },
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimeRows(store: GuardStore, settings: GuardSettings) = RowGroup(
    stringResource(R.string.when_to_protect),
    listOf(
        {
            SwitchRow(
                it,
                stringResource(R.string.landscape_only),
                stringResource(if (settings.landscapeOnly) R.string.landscape_only_on else R.string.landscape_only_off),
                settings.landscapeOnly,
            ) { on -> store.change { old -> old.copy(landscapeOnly = on) } }
        },
        {
            SwitchRow(
                it,
                stringResource(R.string.close_shade),
                stringResource(R.string.close_shade_details),
                settings.closeShadeInLandscape,
            ) { on -> store.change { old -> old.copy(closeShadeInLandscape = on) } }
        },
        {
            SwitchRow(
                it,
                stringResource(R.string.sign),
                stringResource(R.string.sign_details),
                settings.signWhenLocked,
            ) { on -> store.change { old -> old.copy(signWhenLocked = on) } }
        },
    ),
)
