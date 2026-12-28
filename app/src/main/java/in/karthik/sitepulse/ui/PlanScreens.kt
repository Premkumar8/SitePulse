package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.ReportPdf
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.BriefingArchive
import `in`.karthik.sitepulse.data.DependencyMap
import `in`.karthik.sitepulse.data.DoctorReport
import `in`.karthik.sitepulse.data.PastMoment
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.TimeMachine
import `in`.karthik.sitepulse.work.BriefingWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val archive = remember { BriefingArchive(PrefsKeyValueStore(context, "agents")) }
    var reports by remember { mutableStateOf(archive.all()) }
    var busy by remember { mutableStateOf(false) }
    FormPage("Reports", onClose) {
        Caption("Every morning briefing is kept here, up to ${BriefingArchive.MOST} days.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch { BriefingWorker.write(context.applicationContext, System.currentTimeMillis()); reports = archive.all(); busy = false }
            }) { Text(tr(if (busy) "Writing…" else "Write a report now")) }
            if (reports.size > 1) OutlinedButton(onClick = {
                val text = reports.take(7).joinToString("\n\n") { (at, t) -> "${formatTime(at)}\n$t" }
                Sharing.file(context, "site-pulse-week.pdf", ReportPdf.create("Last ${minOf(7, reports.size)} reports", "Site Pulse", text), "application/pdf")
            }) { Text(tr("Share the last 7 as PDF")) }
        }
        if (reports.isEmpty()) BodyText("No report yet.")
        reports.forEach { (at, text) ->
            Panel {
                PanelTitle(formatTime(at))
                BodyText(text)
                OutlinedButton(onClick = { Sharing.file(context, "site-pulse-report.pdf", ReportPdf.create("Site Pulse report", formatTime(at), text), "application/pdf") }) { Text(tr("Share as PDF")) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeMachineScreen(store: SiteStore, backend: BackendStore, onClose: () -> Unit) {
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    val now = remember { System.currentTimeMillis() }
    var days by remember { mutableStateOf(1) }
    var back by remember { mutableStateOf(0f) } // hours before now
    var moment by remember { mutableStateOf<PastMoment?>(null) }
    var first by remember { mutableStateOf<Long?>(null) }
    var source by remember { mutableStateOf("") }
    val at = now - (back * 3_600_000L).toLong()

    LaunchedEffect(at) {
        delay(300) // waits until the finger stops moving
        val (answer, problem) = if (client == null) null to "not connected" else ask { client.timeMachine(at) }
        if (answer != null) { moment = answer.first; first = answer.second; source = "From the checks of your backend" }
        else { moment = TimeMachine.at(store, at); first = TimeMachine.first(store); source = "From the checks of this phone. Backend: $problem" }
    }
    FormPage("Time machine", onClose) {
        Caption("Move back in time to see what worked at that moment.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 7, 30).forEach { d -> FilterChip(selected = days == d, onClick = { days = d; back = back.coerceAtMost(d * 24f) }, label = { Text(if (d == 1) "1 day" else "$d days") }) }
        }
        Slider(value = days * 24f - back, onValueChange = { back = days * 24f - it }, valueRange = 0f..days * 24f)
        PanelTitle(if (back < 0.05f) "Now" else formatTime(at))
        val m = moment ?: return@FormPage
        Caption(source + (first?.let { ". Oldest check: ${formatTime(it)}" } ?: ""))
        Panel {
            PanelTitle(if (m.incidents.isEmpty()) "No open incident at that moment" else "Open at that moment")
            m.incidents.forEach { BodyText(it, Palette.Coral) }
        }
        Panel {
            m.sites.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(if (!s.known) Palette.Idle else if (s.ok) Palette.Emerald else Palette.Coral)
                    BodyText("${s.name}: ${s.text}")
                }
            }
        }
    }
}

@Composable
fun DependencyScreen(site: Site, store: SiteStore, backend: BackendStore, report: DoctorReport?, onClose: () -> Unit) {
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    var database by remember { mutableStateOf<Pair<String, Boolean?>?>(null) }
    LaunchedEffect(site.url) {
        if (client == null) return@LaunchedEffect
        val known = ask { client.sites() }.first?.firstOrNull { it.url == site.url && it.recovery.supabaseRef.isNotEmpty() } ?: return@LaunchedEffect
        val status = ask { client.providerStatus(known.id) }.first?.database
        database = known.recovery.supabaseName.ifEmpty { known.recovery.supabaseRef } to status?.let { it.startsWith("ACTIVE") }
    }
    val parts = DependencyMap.of(site, store.profile(site), report, database?.first, database?.second)
    FormPage("Dependency map", onClose) {
        Caption("What ${site.name} needs to work, from the visitor's side down. Grey parts are not measured.")
        parts.forEachIndexed { i, p ->
            val color = when (p.ok) { true -> Palette.Emerald; false -> Palette.Coral; null -> Palette.Idle }
            Column {
                if (i > 0) Box(Modifier.padding(start = 21.dp).width(2.dp).height(14.dp).background(Palette.Faint))
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(color)
                        Column { PanelTitle(p.name); Caption(p.kind.label) }
                    }
                    BodyText(p.detail, if (p.ok == false) Palette.Coral else Palette.Body)
                    Caption("Without it: ${p.breaks}")
                }
            }
        }
        val shared = DependencyMap.shared(store.sites()).filter { site.name in it.second }
        shared.forEach { (host, names) -> Panel { PanelTitle("Shared with others"); BodyText("$host also runs ${(names - site.name).joinToString()}. If several fail together, look at $host first.") } }
    }
}
