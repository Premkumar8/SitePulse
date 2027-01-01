package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.data.Diagnosis
import `in`.karthik.sitepulse.data.DoctorReport
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.data.Incident
import `in`.karthik.sitepulse.data.IncidentMemory
import `in`.karthik.sitepulse.data.IncidentStatus
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.UptimeHistory
import java.util.Locale

@Composable
fun DoctorPanel(report: DoctorReport, state: HealthState) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dot(stateColor(state))
            Text(state.label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = stateColor(state), modifier = Modifier.weight(1f))
            report.score?.let { Text("$it / 100", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.Strong) }
        }
        BodyText(report.headline)
        Caption("Checked ${formatTime(report.checkedAt)}" + if (report.attempts > 1) ", ${report.attempts} attempts" else "")
        report.findings.forEach { f ->
            val color = if (f.healthy) Palette.Body else if (f.warning) Palette.Amber else Palette.Coral
            BodyText((if (f.healthy) "✓ " else if (f.warning) "! " else "✗ ") + f.component + ": " + f.detail, color)
        }
        if (report.deductions.isNotEmpty()) {
            Caption("Why the score is not 100")
            report.deductions.forEach { BodyText("−${it.points}  ${it.reason}") }
        }
    }
}

@Composable
fun DiagnosisLines(diagnosis: Diagnosis) {
    Caption("Confirmed")
    BodyText(diagnosis.confirmed, Palette.Strong)
    diagnosis.suspected?.let {
        Caption("Possible cause, not confirmed")
        BodyText(it)
    }
    diagnosis.nextStep?.let {
        Caption("What to do next")
        BodyText(it)
    }
}

@Composable
fun UptimePanel(history: UptimeHistory, now: Long) {
    Panel {
        PanelTitle("Uptime")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1 to "Today", 7 to "7 days", 30 to "30 days", 90 to "90 days").forEach { (days, label) ->
                Column {
                    Text(
                        history.percent(days, now)?.let { String.format(Locale.ENGLISH, "%.1f%%", it) } ?: "–",
                        fontWeight = FontWeight.Bold, color = Palette.Strong,
                    )
                    Caption(label)
                }
            }
        }
        val average = history.averageMs(30, now)
        Caption(
            if (average == null) "Not enough checks yet to show uptime"
            else "Average response over 30 days: $average ms"
        )
    }
}

@Composable
fun IncidentsScreen(incidents: List<Incident>, highlighted: String?, store: SiteStore, onOpenSite: (String) -> Unit) {
    val ordered = incidents.sortedWith(compareByDescending<Incident> { it.id == highlighted }.thenByDescending { it.active })
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Incidents") }
        if (incidents.isEmpty()) item { Panel { BodyText("No incidents yet. One opens when a failure is confirmed by two checks.") } }
        items(ordered, key = { it.id }) { incident -> IncidentPanel(incident, store, onOpenSite) }
    }
}

@Composable
private fun IncidentPanel(incident: Incident, store: SiteStore, onOpenSite: (String) -> Unit) {
    val now = System.currentTimeMillis()
    val past = remember(incident) { IncidentMemory.lookUp(incident, store) }
    var solution by remember(incident.id) { mutableStateOf(store.solution(incident.id)) }
    var writing by remember(incident.id) { mutableStateOf(false) }
    Panel(onClick = { onOpenSite(incident.siteUrl) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dot(if (incident.active) severityColor(incident.severity) else Palette.Emerald)
            Caption(
                when (incident.status) {
                    IncidentStatus.OPEN -> "${incident.severity.label}, open for ${formatDuration(incident.durationMs(now))}"
                    IncidentStatus.RECOVERING -> "Recovering, being verified"
                    IncidentStatus.RESOLVED -> "Resolved after ${formatDuration(incident.durationMs(now))}"
                }
            )
        }
        Text("${incident.siteName}: ${incident.title}", fontWeight = FontWeight.SemiBold, color = Palette.Strong)
        incident.diagnosis?.let { DiagnosisLines(it) }
        if (past.any) {
            Caption("Seen before")
            val times = listOfNotNull(
                past.sameSite.size.takeIf { it > 0 }?.let { "$it× on this website, last on ${formatTime(past.sameSite.first().openedAt)}" },
                past.otherSites.size.takeIf { it > 0 }?.let { "$it× on other websites" },
            ).joinToString(". ")
            BodyText(times + (past.usualMs?.let { ". Usually over after ${formatDuration(it)}" } ?: "") + ".")
            past.solutions.forEach { BodyText("What helped: $it", Palette.Emerald) }
        }
        solution?.let { Caption("What solved it"); BodyText(it) }
        TextButton(onClick = { writing = true }) { Text(tr(if (solution == null) "Write down what solved it" else "Change the note")) }
        Caption("Timeline, ${incident.failedChecks} failed check${if (incident.failedChecks == 1) "" else "s"}")
        incident.timeline.forEach { BodyText("${formatTime(it.at)}  ${it.text}") }
    }
    if (writing) {
        var text by remember { mutableStateOf(solution ?: "") }
        AlertDialog(
            onDismissRequest = { writing = false },
            title = { Text(tr("What solved it?")) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, label = { Text(tr("Shown when it happens again")) }) },
            confirmButton = { TextButton(onClick = { store.saveSolution(incident.id, text); solution = store.solution(incident.id); writing = false }) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { writing = false }) { Text(tr("Cancel")) } },
        )
    }
}
