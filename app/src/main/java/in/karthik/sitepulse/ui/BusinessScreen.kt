package `in`.karthik.sitepulse.ui

import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.BusinessHealth
import `in`.karthik.sitepulse.data.Demo
import `in`.karthik.sitepulse.data.DemoFault
import `in`.karthik.sitepulse.data.HealthArea
import `in`.karthik.sitepulse.data.HealthLevel
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.work.DemoRecording
import `in`.karthik.sitepulse.work.RecordingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    val scroll = rememberScrollState()
    val recording by DemoRecording.state.collectAsState()
    var guided by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { demo = withContext(Dispatchers.Default) { Demo(System.currentTimeMillis()) } }

    fun simulate(fault: DemoFault?) = scope.launch {
        busy = true
        withContext(Dispatchers.Default) { demo?.simulate(fault, System.currentTimeMillis()) }
        busy = false
        version++
    }

    // The guided tour shows a problem from start to repair, and then stops the recording by itself.
    LaunchedEffect(recording is RecordingState.Running) {
        if (recording !is RecordingState.Running || !guided) return@LaunchedEffect
        delay(2500); tab = 0; scroll.animateScrollTo(500); delay(2500); scroll.animateScrollTo(0); delay(1000)
        simulate(DemoFault.MENU).join(); delay(1500); scroll.animateScrollTo(600); delay(3500)
        tab = 1; delay(4000); tab = 0; scroll.scrollTo(0); delay(1000)
        simulate(null).join(); delay(1500); simulate(null).join(); delay(1500)
        tab = 2; delay(4000); DemoRecording.stop()
    }
    DisposableEffect(Unit) { onDispose { DemoRecording.appLeft() } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Palette.Said).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("DEMO. Invented sample data"), color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text(tr("Close"), color = androidx.compose.ui.graphics.Color.White) }
        }
        RecordingBar(recording) { guided = it }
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
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

/** Consent, stop, and export of a demo recording. Android asks a second time before anything is recorded. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingBar(state: RecordingState, onGuided: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { DemoRecording.start(context, it.resultCode, it.data) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = (state as? RecordingState.Ready)?.file
        if (uri != null && file != null) scope.launch {
            saved = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess
            }.let { if (it) "Saved." else "The video could not be saved there." }
        }
    }
    fun ask(guided: Boolean) {
        asking = false
        saved = null
        onGuided(guided)
        consent.launch(context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }
    Column(Modifier.fillMaxWidth().background(Palette.NavyDeep).padding(horizontal = 20.dp, vertical = 6.dp)) {
        when (state) {
            RecordingState.Off -> TextButton(onClick = { asking = true }) { Text(tr("Record this demo")) }
            RecordingState.Starting -> BodyText("Starting the recording…")
            is RecordingState.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(Palette.Coral)
                Column(Modifier.weight(1f)) { BodyText("Recording the screen", Palette.Coral) }
                Button(onClick = { DemoRecording.stop() }) { Text(tr("Stop")) }
            }
            is RecordingState.Ready -> {
                BodyText("Recording ready: ${state.seconds} seconds, ${"%.1f".format(java.util.Locale.ENGLISH, state.file.length() / 1_000_000.0)} MB", Palette.Emerald)
                saved?.let { BodyText(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { Sharing.existing(context, state.file, "video/mp4") }) { Text(tr("Share video")) }
                    OutlinedButton(onClick = { save.launch("site-pulse-demo.mp4") }) { Text(tr("Save to phone")) }
                    TextButton(onClick = { saved = null; DemoRecording.delete() }) { Text(tr("Delete"), color = Palette.Coral) }
                }
            }
            is RecordingState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { BodyText(state.reason, Palette.Amber) }
                TextButton(onClick = { asking = true }) { Text(tr("Try again")) }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(tr("Record the screen?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BodyText("Everything on the screen is recorded, also notifications that appear. Turn on Do Not Disturb first.")
                BodyText("There is no sound. The recording ends when you tap Stop, when you leave the demo, or after 3 minutes.")
                BodyText("The video stays on this phone until you share it. Android asks you once more now.")
            }
        },
        confirmButton = {
            Column {
                TextButton(onClick = { ask(true) }) { Text(tr("I agree, play the tour")) }
                TextButton(onClick = { ask(false) }) { Text(tr("I agree, I show it myself")) }
            }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(tr("Cancel")) } },
    )
}
