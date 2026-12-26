package org.neocities.yellowhearth1.touchveto

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.update

/**
 * A page of this app. While one is open, the protected spots are tinted, and those with buttons
 * below them let the touches through: the person must always be able to change or remove them.
 */
abstract class PageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    override fun onStart() {
        super.onStart()
        guardStore.openPages.update { it + 1 }
    }

    override fun onStop() {
        guardStore.openPages.update { it - 1 }
        super.onStop()
    }

    /** Protects the spots and says so if they would take too much of the screen. */
    protected fun protect(zones: List<Zone>) {
        if (!guardStore.protect(zones)) Toast.makeText(this, R.string.too_much, Toast.LENGTH_LONG).show()
    }
}

/** The colours of the phone: its palette, the light or dark theme and the contrast. Before Android 12 Material's own. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GuardTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(colorScheme = LocalContext.current.phoneColors(isSystemInDarkTheme()), content = content)
}

fun Context.phoneColors(dark: Boolean) = when {
    androidVersion.hasPalette -> if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

val Configuration.isDark get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** A page like those of Android's own settings: a large title that collapses, groups of rows below it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val scrolling = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val background = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scrolling.nestedScrollConnection),
        containerColor = background,
        topBar = {
            LargeFlexibleTopAppBar(
                // In line with the text on the page.
                title = { Text(title, Modifier.padding(start = 8.dp)) },
                navigationIcon = {
                    if (onBack != null) {
                        FilledTonalIconButton(onBack, Modifier.padding(horizontal = 8.dp)) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = background,
                    scrolledContainerColor = background,
                ),
                scrollBehavior = scrolling,
            )
        },
    ) { bars ->
        val direction = LocalLayoutDirection.current
        LazyColumn(
            contentPadding = PaddingValues(
                start = bars.calculateStartPadding(direction) + 16.dp,
                top = bars.calculateTopPadding(),
                end = bars.calculateEndPadding(direction) + 16.dp,
                bottom = bars.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            content = content,
        )
    }
}

/** A plain paragraph between the groups. */
@Composable
fun Paragraph(text: String) = Text(
    text,
    Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
    style = MaterialTheme.typography.bodyLarge,
)

/** Rows that belong together: one rounded block with thin gaps. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RowGroup(title: String?, rows: List<@Composable (ListItemShapes) -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        if (title != null) {
            Text(
                title,
                Modifier.padding(start = 8.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        rows.forEachIndexed { index, row -> row(rowShapes(index, rows.size)) }
    }
}

/** The shape of one row in its group; a row that is on keeps it, as in Android's settings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rowShapes(index: Int, count: Int): ListItemShapes {
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    return shapes.copy(selectedShape = shapes.shape)
}

/** A chosen row [standsOut] in a list; a switch that is on does not. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rowColors(standsOut: Boolean = false) = MaterialTheme.colorScheme.let {
    ListItemDefaults.segmentedColors(
        containerColor = it.surfaceBright,
        disabledContainerColor = it.surfaceBright,
        selectedContainerColor = if (standsOut) it.secondaryContainer else it.surfaceBright,
        selectedContentColor = if (standsOut) it.onSecondaryContainer else it.onSurface,
        selectedSupportingContentColor = if (standsOut) it.onSecondaryContainer else it.onSurfaceVariant,
        selectedOverlineContentColor = if (standsOut) it.onSecondaryContainer else it.onSurfaceVariant,
    )
}

/** A row that opens something. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionRow(shapes: ListItemShapes, title: String, details: String? = null, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = rowColors(),
        supportingContent = details?.let { { Text(it) } },
        content = { Text(title) },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SwitchRow(shapes: ListItemShapes, title: String, details: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = shapes,
        modifier = Modifier.spokenAsSwitch(),
        verticalAlignment = Alignment.CenterVertically,
        colors = rowColors(),
        supportingContent = { Text(details) },
        trailingContent = { SettingsSwitch(checked) },
        content = { Text(title) },
    )
}

/** The one switch that matters most, in a coloured block of its own at the top of the page. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLargeIncreased
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = ListItemDefaults.shapes(shape = shape, selectedShape = shape, pressedShape = shape),
        modifier = Modifier.spokenAsSwitch().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        colors = ListItemDefaults.segmentedColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            selectedContainerColor = colors.primaryContainer,
            selectedContentColor = colors.onPrimaryContainer,
        ),
        trailingContent = { SettingsSwitch(checked) },
        content = { Text(title, style = MaterialTheme.typography.titleMedium) },
    )
}

/** A list item that can be checked calls itself a checkbox, and then TalkBack does not say that it is off. */
private fun Modifier.spokenAsSwitch() = semantics { role = Role.Switch }

/** The row around it takes the touches and speaks for it. */
@Composable
private fun SettingsSwitch(checked: Boolean) = Switch(
    checked,
    onCheckedChange = null,
    thumbContent = {
        Icon(painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close), contentDescription = null, Modifier.padding(4.dp))
    },
)

/** Asks before something is removed for good. */
@Composable
fun RemoveDialog(title: String, text: String, button: String, onRemove: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onRemove() }) { Text(button) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)
