package `in`.karthik.sitepulse.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    /** 4.5 to 1 is the minimum of WCAG AA for normal text. */
    @Test
    fun text_isReadable_inBothLooks() {
        listOf("dark" to DARK, "light" to LIGHT).forEach { (name, c) ->
            val texts = mapOf("accent" to c.accent, "emerald" to c.emerald, "coral" to c.coral, "amber" to c.amber, "strong" to c.strong, "body" to c.body, "muted" to c.muted, "idle" to c.idle)
            val grounds = mapOf("background" to c.background, "panel" to c.panel, "bar" to c.bar)
            texts.forEach { (text, color) -> grounds.forEach { (ground, back) ->
                assertTrue("$name: $text on $ground is ${contrast(color, back)}", contrast(color, back) >= 4.5)
            } }
            assertTrue("$name: button", contrast(c.onAccent, c.accent) >= 4.5)
            assertTrue("$name: selected chip", contrast(c.strong, c.selected) >= 4.5)
        }
        assertTrue(contrast(Color.White, Palette.Said) >= 4.5)
    }
}
