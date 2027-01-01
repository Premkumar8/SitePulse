package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

data class Bar(val label: String, val value: Long, val text: String, val color: Color? = null)

/** Bars from zero. Tapping one shows its exact value. [spoken] is what a screen reader says instead. */
@Composable
fun BarChart(bars: List<Bar>, spoken: String) {
    var chosen by remember(bars) { mutableStateOf<Int?>(null) }
    val most = bars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: return
    val normal = Palette.Mint
    val rest = Palette.Faint
    Canvas(
        Modifier.fillMaxWidth().height(96.dp).clearAndSetSemantics { contentDescription = spoken }
            .pointerInput(bars) { detectTapGestures { chosen = (it.x / size.width * bars.size).toInt().coerceIn(0, bars.size - 1) } }
    ) {
        val step = size.width / bars.size
        val gap = minOf(step * 0.2f, 6.dp.toPx())
        bars.forEachIndexed { i, bar ->
            val height = (size.height - 2.dp.toPx()) * bar.value / most
            val color = (bar.color ?: normal).copy(alpha = if (chosen == null || chosen == i) 1f else 0.45f)
            drawRoundRect(color, Offset(i * step + gap / 2, size.height - height), Size(step - gap, height), CornerRadius(3.dp.toPx()))
        }
        drawLine(rest, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
    Caption(chosen?.let { "${bars[it].label}: ${bars[it].text}" } ?: "Tap a bar for its value")
}
