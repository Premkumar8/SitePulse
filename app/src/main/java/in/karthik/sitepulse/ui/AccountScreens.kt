package `in`.karthik.sitepulse.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendSite
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.CloudPart
import `in`.karthik.sitepulse.data.CodeTask
import `in`.karthik.sitepulse.data.Correlation
import `in`.karthik.sitepulse.data.DeploymentResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OLD_BACKEND = "Your backend is older than this feature. It works after the backend is updated."

/** Runs a request and turns the "not found" of an older backend into a clear message. */
internal suspend fun <T> ask(work: () -> T): Pair<T?, String?> = withContext(Dispatchers.IO) {
    try {
        work() to null
    } catch (e: BackendException) {
        null to if (e.message == "Not Found" || e.message?.contains("404") == true) OLD_BACKEND else e.message
    }
}

@Composable
fun CloudAccountsScreen(backend: BackendStore, onConnect: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    var parts by remember { mutableStateOf<List<CloudPart>>(emptyList()) }
    var links by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var results by remember { mutableStateOf<List<DeploymentResult>>(emptyList()) }
    var sites by remember { mutableStateOf<List<BackendSite>>(emptyList()) }
    var linking by remember { mutableStateOf<BackendSite?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun load() = scope.launch {
        val c = client ?: return@launch
        busy = true
        val (cloud, problem) = ask { c.cloud() }
        message = problem
        if (cloud != null) {
            parts = cloud
            ask { c.deployments() }.first?.let { links = it.first; results = it.second }
            ask { c.sites() }.first?.let { sites = it }
        }
        busy = false
    }
    LaunchedEffect(Unit) { load() }
    var details by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var near by remember { mutableStateOf<List<Correlation>>(emptyList()) }
    fun show(title: String, work: () -> List<String>) = scope.launch { details = title to listOf("Loading…"); val (lines, problem) = ask { work() }; details = title to (lines ?: listOf(problem.orEmpty())) }
    LaunchedEffect(Unit) { client?.let { c -> ask { c.correlations() }.first?.let { near = it } } }
    details?.let { (title, lines) ->
        AlertDialog(
            onDismissRequest = { details = null }, title = { Text(title) }, confirmButton = { TextButton(onClick = { details = null }) { Text(tr("Close")) } },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(lines.joinToString("\n"), fontSize = 12.sp, fontFamily = FontFamily.Monospace) } },
        )
    }

    FormPage("Cloud accounts", onClose) {
        Caption("Reads your providers through the backend. It cannot change, buy or delete anything there.")
        if (client == null) { Button(onClick = onConnect) { Text(tr("Connect the backend")) }; return@FormPage }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { BodyText(it, Palette.Amber) }
        parts.forEach { part ->
            Panel {
                PanelTitle(part.name)
                part.error?.let { Caption(it) }
                part.rows.take(8).forEachIndexed { i, (name, state, at) ->
                    BodyText("$name: $state" + (at?.let { ", ${formatTime(it)}" } ?: ""))
                    part.failed[i]?.let { id -> TextButton(onClick = { show("Build log of $name") { client.buildLog(id).ifEmpty { listOf("The log is empty.") } } }) { Text(tr("Why did it fail?")) } }
                }
                if (part.name == "Vercel") part.rows.map { it.first }.distinct().take(8).let { projects ->
                    if (projects.isNotEmpty()) { Caption("Domains"); ScrollRow { projects.forEach { p -> TextButton(onClick = { show("Domains of $p") { client.domains(p).map { "${it.first}${if (it.second) "" else ", not verified"}" } } }) { Text(p) } } } }
                }
                if (part.name == "GitHub") part.rows.map { it.first.substringBefore(':') }.distinct().let { repos ->
                    if (repos.isNotEmpty()) { Caption("Pull requests, releases and security problems"); ScrollRow { repos.forEach { r -> TextButton(onClick = {
                        show(r) {
                            val d = client.repository(r)
                            d.pulls.map { "Pull request ${it.first}" } + d.releases.map { "Release ${it.first}" } + d.alerts.map { "${it.second}: ${it.first}, ${it.third}" } + d.errors +
                                if (d.alerts.isEmpty() && d.errors.none { it.startsWith("Security") }) listOf("No known security problem in its packages") else emptyList()
                        }
                    }) { Text(r) } } } }
                }
            }
        }
        if (parts.isNotEmpty()) Panel {
            PanelTitle("Checks after an update")
            Caption("Choose the Vercel project of a website, or its GitHub repository as owner/name. After each new version the backend checks the website, and warns you if it became broken or much slower. It never goes back to an older version by itself.")
            sites.forEach { site ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { TextButton(onClick = { linking = site }) { Text("${site.name}: ${links[site.id] ?: "off"}") } }
                if (linking?.id == site.id) {
                    var project by remember(site.id) { mutableStateOf(links[site.id].orEmpty()) }
                    Field("Vercel project or GitHub repository (empty turns it off)", project) { project = it }
                    Button(onClick = { scope.launch { message = ask { client.linkDeployments(site.id, project) }.second; linking = null; if (message == null) load() } }) { Text(tr("Save")) }
                }
            }
        }
        if (near.isNotEmpty()) Panel {
            PanelTitle("Problems shortly after an update")
            Caption("Being close in time is a hint and not a proof.")
            near.take(8).forEach { BodyText("${it.site}: ${it.title}, ${it.minutes} minutes after ${it.commit.ifEmpty { "an update" }}", Palette.Amber) }
        }
        results.take(10).forEach { r ->
            Panel {
                PanelTitle("${r.site}: ${when (r.verdict) { "GOOD" -> "update is fine"; "FAILED" -> "update failed"; else -> "problem after an update" }}")
                Caption(formatTime(r.at) + if (r.commit.isBlank()) "" else ", version ${r.commit}")
                r.problems.forEach { BodyText(it, Palette.Coral) }
            }
        }
        OutlinedButton(enabled = !busy, onClick = { load() }) { Text(tr("Refresh")) }
    }
}

@Composable
fun DeveloperScreen(backend: BackendStore, onConnect: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    var repos by remember { mutableStateOf<List<String>>(emptyList()) }
    var tasks by remember { mutableStateOf<List<CodeTask>>(emptyList()) }
    var repo by remember { mutableStateOf("") }
    var request by remember { mutableStateOf("") }
    var files by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var names by remember(repo) { mutableStateOf<List<String>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var checks by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    suspend fun load() {
        val (found, problem) = ask { client!!.codeTasks() }
        if (problem != null) message = problem
        found?.let { repos = it.first; tasks = it.second; if (repo.isEmpty()) repo = repos.firstOrNull().orEmpty() }
    }
    fun work(action: () -> Unit) { busy = true; message = null; scope.launch { message = ask { action() }.second; load(); busy = false } }
    LaunchedEffect(Unit) { if (client != null) load() }

    FormPage("AI developer", onClose) {
        Caption("Describe a small change. The AI suggests it, you read it, and only your approval opens a draft pull request on GitHub. It cannot merge or publish.")
        Panel {
            PanelTitle("Free, without a key")
            Caption("For the Site Pulse code itself. An open AI model runs on GitHub, so nothing is sent to an AI provider. You start it and approve it on GitHub.")
            OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FREE_DEVELOPER))) }) { Text(tr("Open on GitHub")) }
        }
        if (client == null) { Button(onClick = onConnect) { Text(tr("Connect the backend")) }; return@FormPage }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { BodyText(it, Palette.Amber) }
        if (repos.isEmpty()) BodyText("No repository is allowed yet. The backend needs an AI provider, GitHub access and the setting DEVELOPER_REPOS.")
        else Panel {
            ScrollRow { repos.forEach { FilterChip(selected = repo == it, onClick = { repo = it }, label = { Text(it) }) } }
            LongField("What should change?", request) { request = it }
            LongField("Files the AI may read and change, one per line", files) { files = it }
            TextButton(enabled = !busy, onClick = { scope.launch { val (list, problem) = ask { client.codeFiles(repo) }; if (list != null) names = list; message = problem } }) { Text(tr("Show the files")) }
            if (names.isNotEmpty()) {
                Field("Search a file", search) { search = it }
                names.filter { search.isBlank() || search.trim().lowercase() in it.lowercase() }.take(12).forEach { n -> TextButton(onClick = { if (n !in files.lines()) files = (files.lines() + n).filter { it.isNotBlank() }.joinToString("\n") }) { Text("+ $n") } }
            }
            Caption("These files are sent to your AI provider. Files with keys or settings are refused.")
            Button(enabled = !busy && request.length >= 5 && files.isNotBlank(), onClick = {
                work { client.planCode(repo, request.trim(), files.lines().map { it.trim() }.filter { it.isNotEmpty() }) }
            }) { Text(tr("Suggest a change")) }
        }
        tasks.forEach { t ->
            Panel {
                PanelTitle(t.summary)
                Caption("${t.repo}, ${t.status.lowercase()}")
                if (t.risk.isNotBlank()) BodyText("Risk: ${t.risk}")
                t.edits.forEach { e ->
                    Caption(e.path)
                    Text(e.old.lines().joinToString("\n") { "- $it" }, color = Palette.Coral, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text(e.new.lines().joinToString("\n") { "+ $it" }, color = Palette.Emerald, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                if (t.status == "WAITING") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = { work { client.answerCodeTask(t.id, true) } }) { Text(tr("Open draft on GitHub")) }
                    OutlinedButton(enabled = !busy, onClick = { work { client.answerCodeTask(t.id, false) } }) { Text(tr("Reject")) }
                }
                if (t.status == "OPENED") TextButton(enabled = !busy, onClick = { scope.launch {
                    val (list, problem) = ask { client.codeChecks(t.id) }
                    checks = checks + (t.id to (problem ?: list!!.joinToString("\n") { "${it.first}: ${it.second.replace('_', ' ')}" }.ifEmpty { "This repository has not started any test for the draft." }))
                } }) { Text(tr("Test results")) }
                checks[t.id]?.let { BodyText(it) }
                t.pullRequest?.let { link -> TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } }) { Text(tr("See it on GitHub")) } }
            }
        }
    }
}

private const val FREE_DEVELOPER = "https://github.com/Premkumar8/SitePulse/actions/workflows/developer.yml"
