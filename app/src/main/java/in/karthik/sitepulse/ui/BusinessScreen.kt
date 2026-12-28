package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.BusinessHealth
import `in`.karthik.sitepulse.data.Demo
import `in`.karthik.sitepulse.data.DemoFault
import `in`.karthik.sitepulse.data.HealthArea
import `in`.karthik.sitepulse.data.HealthLevel
import `in`.karthik.sitepulse.data.HealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BusinessScreen(areas: List<HealthArea>, onClose: () -> Unit) = FormPage("Business health", onClose) { HealthAreas(areas) }

@Composable
private fun HealthAreas(areas: List<HealthArea>) {
    val actions = areas.flatMap { it.actions }
    Panel {
        PanelTitle(if (actions.isEmpty()) "Nothing urgent in the data so far" else "Do this first")
        actions.forEach { BodyText("• $it", Palette.Amber) }
    }
    areas.forEach { area ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val color = when (area.level) { HealthLevel.GOOD -> Palette.Emerald; HealthLevel.ATTENTION -> Palette.Amber; HealthLevel.NO_DATA -> Palette.Idle }
                Dot(color)
                Column(Modifier.weight(1f)) { PanelTitle(area.name) }
                BodyText(area.level.label, color)
            }
            area.facts.forEach { BodyText(it) }
        }
    }
    Caption("Calculated from the data on this phone.")
}

/** Shows the app with invented data. The label at the top stays visible on every page of the demo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DemoScreen(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var demo by remember { mutableStateOf<Demo?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { demo = withContext(Dispatchers.Default) { Demo(System.currentTimeMillis()) } }

    fun simulate(fault: DemoFault?) = scope.launch {
        busy = true
        withContext(Dispatchers.Default) { demo?.simulate(fault, System.currentTimeMillis()) }
        busy = false
        version++
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Palette.Said).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("DEMO. Invented sample data"), color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text(tr("Close"), color = androidx.compose.ui.graphics.Color.White) }
        }
        TabRow(selectedTabIndex = tab, containerColor = Palette.NavyDeep) {
            listOf("Websites", "Incidents", "Business").forEachIndexed { i, label -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) }) }
        }
        val world = demo
        if (world == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
        val now = System.currentTimeMillis()
        if (tab == 1) {
            val incidents = remember(version) { world.sites.incidents() }
            IncidentsScreen(incidents, null, world.sites) { tab = 0 }
            return@Column
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tab == 2) {
                HealthAreas(remember(version) { BusinessHealth.areas(world.sites, world.sales, world.marketing, world.domains, now - 3 * Demo.DAY, now) })
                return@Column
            }
            val restaurant = remember(version) { world.sites.latestDoctorReport(Demo.RESTAURANT.url) }
            Panel {
                PanelTitle("Try it")
                Caption("Breaks the sample restaurant. The app then checks it with its real rules.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (world.fault == null) {
                        OutlinedButton(enabled = !busy, onClick = { simulate(DemoFault.MENU) }) { Text(tr("Break the menu")) }
                        OutlinedButton(enabled = !busy, onClick = { simulate(DemoFault.OFFLINE) }) { Text(tr("Take it offline")) }
                    } else Button(enabled = !busy, onClick = { simulate(null) }) { Text(tr("Repair it")) }
                }
            }
            restaurant?.let { report ->
                ScreenTitle(Demo.RESTAURANT.name)
                DoctorPanel(report, report.state)
                report.diagnosis?.let { Panel { PanelTitle("Diagnosis"); DiagnosisLines(it) } }
                UptimePanel(world.sites.uptime(Demo.RESTAURANT.url), now)
            }
            listOf(Demo.CLINIC, Demo.SHOP).forEach { site ->
                val report = world.sites.latestDoctorReport(site.url)
                val state = report?.state ?: HealthState.UNKNOWN
                Panel {
                    PanelTitle(site.name)
                    BodyText(state.label + (report?.let { ", ${it.responseMs} ms" } ?: ""), stateColor(state))
                }
            }
        }
    }
}
