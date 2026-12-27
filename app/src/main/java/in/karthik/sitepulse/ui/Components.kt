package `in`.karthik.sitepulse.ui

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

object Palette {
    val Navy = Color(0xFF11283E)
    val NavyDeep = Color(0xFF0E2236)
    val Panel = Color(0xFF1A3450)
    val Mint = Color(0xFF7AF1D1)
    val Emerald = Color(0xFF34D399)
    val Coral = Color(0xFFF87171)
    val Amber = Color(0xFFFBBF24)
    val Muted = Color(0xFF9FB3C6)
    val Body = Color(0xFFB0C4D6)
    val Idle = Color(0xFF7D93A8)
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
        val base = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        Column(base.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = modifier)

@Composable
fun PanelTitle(text: String) = Text(text, fontWeight = FontWeight.SemiBold, color = Color.White)

@Composable
fun Caption(text: String) = Text(text, fontSize = 13.sp, color = Palette.Muted)

@Composable
fun BodyText(text: String, color: Color = Palette.Body) = Text(text, fontSize = 14.sp, color = color)

@Composable
fun Dot(color: Color) = Box(Modifier.size(12.dp).clip(CircleShape).background(color))

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
