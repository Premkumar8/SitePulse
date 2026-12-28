package `in`.karthik.sitepulse.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.AuditEntry
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendSite
import `in`.karthik.sitepulse.data.BackendStatus
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.ProviderStatus
import `in`.karthik.sitepulse.data.Recovery
import `in`.karthik.sitepulse.data.RecoverySettings
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.Wake
import `in`.karthik.sitepulse.work.AlertAlarm
import `in`.karthik.sitepulse.work.AlertPoller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CloudData(
    val status: BackendStatus,
    val sites: List<BackendSite>,
    val recoveries: List<Recovery>,
    val audit: List<AuditEntry>,
)

/** Connection to the user's own backend: recovery approvals, emergency stop and settings. */
@Composable
fun CloudScreen(store: SiteStore, backend: BackendStore, onClose: () -> Unit) {
    var connection by remember { mutableStateOf(backend.connection()) }
    var data by remember { mutableStateOf<CloudData?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BackendSite?>(null) }
    var disconnecting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext

    fun run(success: String? = null, work: (BackendClient) -> Unit = {}) {
        val current = connection ?: return
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                data = withContext(Dispatchers.IO) {
                    val client = BackendClient(current)
                    work(client)
                    CloudData(client.status(), client.sites(), client.recoveries(), client.audit())
                }
                message = success
            } catch (e: BackendException) {
                message = e.message
                if (e.unpaired) {
                    backend.clear()
                    connection = null
                    data = null
                }
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(connection) { run() }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onClose) { Text(tr("Back")) }
        ScreenTitle("Cloud backend")
        if (busy) LinearProgressIndicator()
        message?.let { Panel { BodyText(it, Palette.Amber) } }

        if (connection == null) {
            PairPanel { url, code ->
                val clean = BackendClient.cleanUrl(url)
                if (clean == null) {
                    message = "Enter the full https:// address of your backend."
                } else if (!busy) {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            val paired = withContext(Dispatchers.IO) {
                                BackendClient.pair(clean, code, "${Build.MANUFACTURER} ${Build.MODEL}").also(backend::save).also {
                                    // Marks older messages as history, and starts the timer.
                                    AlertPoller.poll(context, Wake.OPENED)
                                    AlertAlarm.schedule(context)
                                }
                            }
                            busy = false
                            connection = paired
                        } catch (e: BackendException) {
                            message = e.message
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }

        data?.let { cloud ->
            StatusPanel(
                cloud.status,
                onRefresh = { run() },
                onSync = {
                    run("Websites and their checks were sent to the backend.") { client ->
                        store.sites().forEach { client.saveSite(it, store.profile(it)) }
                    }
                },
                onTest = { run("Test queued. It arrives with the next background check, or at once if push is set up.") { it.sendTestNotification() } },
            )
            EmergencyPanel(cloud.status.emergencyStop) { on -> run { it.setEmergencyStop(on) } }

            val waiting = cloud.recoveries.filter { it.status == "PENDING_APPROVAL" }
            waiting.forEach { recovery ->
                Panel {
                    PanelTitle("Approve recovery of ${recovery.siteName}?")
                    BodyText(recovery.reason)
                    Caption("This starts the website's existing GitHub recovery workflow. It resumes the database only if it is really paused.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { run("Recovery approved.") { it.answerRecovery(recovery.id, true) } }, enabled = !busy) { Text(tr("Approve")) }
                        OutlinedButton(onClick = { run("Recovery rejected.") { it.answerRecovery(recovery.id, false) } }, enabled = !busy) { Text(tr("Reject")) }
                    }
                }
            }

            cloud.sites.forEach { site ->
                Panel(onClick = { editing = site }) {
                    Text(site.name, color = Palette.Strong)
                    BodyText(site.state.label, stateColor(site.state))
                    Caption("Recovery: " + LEVELS[site.recovery.level])
                }
            }

            val finished = cloud.recoveries.filter { it.status != "PENDING_APPROVAL" }
            Panel {
                PanelTitle("Recovery history")
                if (finished.isEmpty()) Caption("No recoveries yet")
                finished.take(10).forEach {
                    BodyText("${formatTime(it.createdAt)}  ${it.siteName}: ${it.status.lowercase()}")
                    if (it.status == "SUCCEEDED" || it.status == "FAILED") Caption(it.detail)
                }
            }
            Panel {
                PanelTitle("Audit log")
                if (cloud.audit.isEmpty()) Caption("Nothing recorded yet")
                cloud.audit.take(20).forEach { Caption("${formatTime(it.at)}  ${it.action}  ${it.detail}") }
            }
        }
        if (connection != null) TextButton(onClick = { disconnecting = true }) { Text(tr("Disconnect this phone"), color = Palette.Coral) }
    }

    val site = editing
    val current = connection
    if (site != null && current != null) {
        RecoveryDialog(
            site = site,
            client = BackendClient(current),
            onDismiss = { editing = null },
            onSave = { settings -> editing = null; run("Recovery settings saved.") { it.saveRecovery(site.id, settings) } },
            onRemove = { editing = null; run("${site.name} was removed from the backend.") { it.removeSite(site.id) } },
        )
    }
    if (disconnecting) AlertDialog(
        onDismissRequest = { disconnecting = false },
        title = { Text(tr("Disconnect this phone?")) },
        text = { Text(tr("The backend keeps monitoring. You need a new pairing code to connect again.")) },
        confirmButton = {
            TextButton(onClick = {
                backend.clear()
                AlertAlarm.cancel(context)
                connection = null
                data = null
                disconnecting = false
            }) { Text(tr("Disconnect"), color = Palette.Coral) }
        },
        dismissButton = { TextButton(onClick = { disconnecting = false }) { Text(tr("Cancel")) } },
    )
}

private val LEVELS = listOf("off, monitor only", "asks for your approval", "automatic when the pause is confirmed")

@Composable
private fun PairPanel(onPair: (String, String) -> Unit) {
    var url by remember { mutableStateOf("https://") }
    var code by remember { mutableStateOf("") }
    Panel {
        PanelTitle("Not connected")
        BodyText("The backend checks your websites when this phone is off, stores screenshots and runs approved recoveries. It has to run on a server first. The setup steps are in backend/README.md in the SitePulse repository.")
        Field("Backend address", url) { url = it }
        Field("Pairing code", code) { code = it }
        Button(onClick = { onPair(url, code) }, enabled = code.isNotBlank()) { Text(tr("Connect")) }
    }
}

@Composable
private fun StatusPanel(status: BackendStatus, onRefresh: () -> Unit, onSync: () -> Unit, onTest: () -> Unit) {
    Panel {
        PanelTitle("Connected")
        val beat = status.heartbeatAt
        val alive = beat != null && System.currentTimeMillis() - beat < 30 * 60_000L
        BodyText(
            if (beat == null) "The scheduler has not run yet" else "Last scheduler run ${formatTime(beat)}",
            if (alive) Palette.Emerald else Palette.Amber,
        )
        listOf(
            "Visual inspector" to status.inspector, "GitHub workflows" to status.github,
            "Supabase status" to status.supabase, "Push notifications" to status.push, "AI provider" to status.ai,
        ).forEach { (name, ready) -> BodyText((if (ready) "✓ " else "– ") + name + if (ready) "" else ": not set up on the server") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSync) { Text(tr("Send websites")) }
            OutlinedButton(onClick = onRefresh) { Text(tr("Refresh")) }
        }
        TextButton(onClick = onTest) { Text(tr("Send a test notification")) }
    }
}

@Composable
private fun EmergencyPanel(on: Boolean, onChange: (Boolean) -> Unit) {
    Panel {
        SwitchRow("Emergency stop", on, onChange)
        Caption(if (on) "No recovery can start. Monitoring continues." else "Turn on to block every automatic action at once.")
    }
}

@Composable
private fun RecoveryDialog(
    site: BackendSite,
    client: BackendClient,
    onDismiss: () -> Unit,
    onSave: (RecoverySettings) -> Unit,
    onRemove: () -> Unit,
) {
    var level by remember { mutableStateOf(site.recovery.level) }
    var repo by remember { mutableStateOf(site.recovery.repo) }
    var workflow by remember { mutableStateOf(site.recovery.workflow) }
    var projectRef by remember { mutableStateOf(site.recovery.supabaseRef) }
    var projectName by remember { mutableStateOf(site.recovery.supabaseName) }
    var live by remember { mutableStateOf<ProviderStatus?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(site.id) {
        if (site.recovery.repo.isEmpty()) return@LaunchedEffect
        try {
            live = withContext(Dispatchers.IO) { client.providerStatus(site.id) }
        } catch (e: BackendException) {
            error = e.message
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recovery of ${site.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                live?.let { status ->
                    BodyText("Database: " + (status.database ?: status.databaseError ?: "unknown"))
                    val latest = status.runs.firstOrNull()
                    BodyText("Workflow: " + (status.runsError ?: latest?.let { it.conclusion ?: it.status } ?: "no runs yet"))
                    status.lastSuccess?.let { Caption("Last success ${formatTime(it.createdAt)}") }
                    status.lastFailure?.let { Caption("Last failure ${formatTime(it.createdAt)}") }
                }
                error?.let { BodyText(it, Palette.Coral) }
                LEVELS.forEachIndexed { index, label ->
                    FilterChip(selected = level == index, onClick = { level = index }, label = { Text(label) })
                }
                Field("GitHub repository (owner/name)", repo) { repo = it }
                Field("Workflow file", workflow) { workflow = it }
                Field("Supabase project reference", projectRef) { projectRef = it }
                Field("Supabase project name", projectName) { projectName = it }
                TextButton(onClick = onRemove) { Text(tr("Remove from the backend"), color = Palette.Coral) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(site.recovery.copy(level = level, repo = repo.trim(), workflow = workflow.trim(), supabaseRef = projectRef.trim(), supabaseName = projectName.trim()))
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
