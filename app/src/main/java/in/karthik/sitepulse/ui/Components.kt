package `in`.karthik.sitepulse.ui

import `in`.karthik.sitepulse.data.AppLanguage
import `in`.karthik.sitepulse.data.Words
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.data.Severity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The colours of one look. Text colours keep a contrast of at least 4.5 to 1 on every background they are used on (PaletteTest). */
data class Shades(
    val background: Color, val bar: Color, val panel: Color, val accent: Color, val onAccent: Color, val selected: Color,
    val emerald: Color, val coral: Color, val amber: Color, val strong: Color, val body: Color, val muted: Color, val idle: Color, val faint: Color,
)

val DARK = Shades(
    background = Color(0xFF11283E), bar = Color(0xFF0E2236), panel = Color(0xFF1A3450), accent = Color(0xFF7AF1D1), onAccent = Color(0xFF0E2236), selected = Color(0xFF2A5674),
    emerald = Color(0xFF34D399), coral = Color(0xFFFA8A8A), amber = Color(0xFFFBBF24), strong = Color.White, body = Color(0xFFB0C4D6), muted = Color(0xFF9FB3C6),
    idle = Color(0xFF8FA5B9), faint = Color(0xFF3F5A73),
)

val LIGHT = Shades(
    background = Color(0xFFF1F5F9), bar = Color(0xFFE2E9F0), panel = Color(0xFFFFFFFF), accent = Color(0xFF0F6B5F), onAccent = Color.White, selected = Color(0xFFC5E8E0),
    emerald = Color(0xFF04704F), coral = Color(0xFFB4232A), amber = Color(0xFF8A4B08), strong = Color(0xFF0F2233), body = Color(0xFF33485C), muted = Color(0xFF4A6075),
    idle = Color(0xFF566B7F), faint = Color(0xFFB4C2CF),
)

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Like the phone") }

/** Colours of the current look. Everything that reads them is drawn again when the look changes. */
object Palette {
    var dark by mutableStateOf(true)
    private val now get() = if (dark) DARK else LIGHT
    val Navy get() = now.background
    val NavyDeep get() = now.bar
    val Panel get() = now.panel
    val Mint get() = now.accent
    val Emerald get() = now.emerald
    val Coral get() = now.coral
    val Amber get() = now.amber
    val Strong get() = now.strong
    val Body get() = now.body
    val Muted get() = now.muted
    val Idle get() = now.idle
    val Faint get() = now.faint

    /** Purple for what the user said to the assistant. White text is readable on it in both looks. */
    val Said = Color(0xFF4C3F91)
}

@Composable
fun SitePulseTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
    if (Palette.dark != dark) Palette.dark = dark
    val c = if (dark) DARK else LIGHT
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.selected, onPrimaryContainer = c.strong,
            secondaryContainer = c.selected, onSecondaryContainer = c.strong, background = c.background, onBackground = c.strong,
            surface = c.panel, onSurface = c.strong, surfaceVariant = c.bar, onSurfaceVariant = c.body, outline = c.idle, outlineVariant = c.faint,
            surfaceContainerHigh = c.panel, surfaceContainerHighest = c.bar, error = c.coral, onError = c.panel,
        ),
        content = content,
    )
}

fun stateColor(state: HealthState): Color = when (state) {
    HealthState.HEALTHY -> Palette.Emerald
    HealthState.SLOW, HealthState.AUTH_REQUIRED, HealthState.RECOVERING -> Palette.Amber
    HealthState.DEGRADED, HealthState.DOWN -> Palette.Coral
    else -> Palette.Idle
}

fun severityColor(severity: Severity): Color = if (severity == Severity.WARNING) Palette.Amber else Palette.Coral

fun formatTime(at: Long): String = SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(Date(at))

fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes < 1 -> "under a minute"
        minutes < 60 -> "$minutes min"
        minutes < 48 * 60 -> "${minutes / 60} h ${minutes % 60} min"
        else -> "${minutes / 1440} days"
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Palette.Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        val base = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
        Column(base.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** The language of the app. Reading it inside a screen redraws that screen when it changes. */
var appLanguage by mutableStateOf(AppLanguage.ENGLISH)

fun tr(text: String): String = Words.translate(text, appLanguage)

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) =
    Text(tr(text), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.Strong, modifier = modifier.semantics { heading() })

@Composable
fun PanelTitle(text: String) = Text(tr(text), fontWeight = FontWeight.SemiBold, color = Palette.Strong, modifier = Modifier.semantics { heading() })

@Composable
fun Caption(text: String) = Text(tr(text), fontSize = 13.sp, color = Palette.Muted)

@Composable
fun BodyText(text: String, color: Color = Palette.Body) = Text(tr(text), fontSize = 14.sp, color = color)

@Composable
fun Dot(color: Color) = Box(Modifier.size(12.dp).clip(CircleShape).background(color))

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is the switch, so a screen reader names it and it is easy to hit.
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(label), color = Palette.Strong, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Text(tr(label), color = Palette.Strong, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
    }
}
