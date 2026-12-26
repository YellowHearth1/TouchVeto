package org.neocities.yellowhearth1.touchveto

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A small picture of the upright phone with the protected spots and, in the journal, the touches:
 * a dot for a false one, a ring for one of a finger.
 */
@Composable
fun PhoneMap(
    description: String,
    aspectRatio: Float,
    zones: List<Zone>,
    selected: Zone? = null,
    touches: List<TouchRecord> = emptyList(),
    shown: TouchRecord? = null,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(Modifier.height(200.dp).aspectRatio(aspectRatio).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            fun place(point: TouchPoint) = Offset(point.x * size.width, point.y * size.height)
            zones.forEach {
                drawRect(
                    if (it == selected) colors.error else colors.errorContainer,
                    Offset(it.left * size.width, it.top * size.height),
                    Size(it.width * size.width, it.height * size.height),
                )
            }
            touches.forEach {
                if (it.isFalse(zones)) {
                    drawCircle(colors.error, 3.dp.toPx(), place(it.point))
                } else {
                    drawCircle(colors.outline, 2.5.dp.toPx(), place(it.point), style = Stroke(1.dp.toPx()))
                }
            }
            shown?.let { drawCircle(colors.primary, 8.dp.toPx(), place(it.point), style = Stroke(2.dp.toPx())) }
        }
    }
}
