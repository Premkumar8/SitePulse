package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.GitHubClient
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.RepoCommit
import `in`.karthik.sitepulse.data.RepoRelease
import `in`.karthik.sitepulse.data.RepoRun
import `in`.karthik.sitepulse.data.RepoWatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class RepoView(val repo: String, val runs: List<RepoRun>, val commits: List<RepoCommit>, val releases: List<RepoRelease>, val error: String?)

private val REPOS = listOf(GitHubClient.APP_REPO, GitHubClient.RECOVERY_REPO, "Premkumar8/LeadAI", "Premkumar8/Eagle")

/** Workflow runs, commits and releases of the user's public repositories, and the app's own update check. */
@Composable
fun GitHubScreen(agents: AgentStore, onOpenUrl: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val installed = remember { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }
    var round by remember { mutableIntStateOf(0) }
    var views by remember { mutableStateOf<List<RepoView>?>(null) }
    val allowed = agents.mayRun(Agent.DEPLOYMENTS)

    LaunchedEffect(round) {
        if (!allowed) return@LaunchedEffect
        views = null
        val loaded = withContext(Dispatchers.IO) {
            val client = GitHubClient()
            REPOS.map { repo ->
                try {
                    val releases = if (repo == GitHubClient.APP_REPO) client.releases(repo) else emptyList()
                    RepoView(repo, client.runs(repo), client.commits(repo), releases, null)
                } catch (e: BackendException) {
                    RepoView(repo, emptyList(), emptyList(), emptyList(), e.message)
                }
            }
        }
        val failed = loaded.sumOf { view -> view.runs.count { it.failed } }
        agents.log(AgentRun(Agent.DEPLOYMENTS, System.currentTimeMillis(), loaded.any { it.error == null }, "$failed failed runs in ${loaded.count { it.error == null }} readable repositories", "You"))
        if (loaded.any { it.repo == GitHubClient.APP_REPO && it.error == null }) RepoWatch(PrefsKeyValueStore(context, "repo_watch")).answered()
        views = loaded
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text(tr("Back")) }
        ScreenTitle("GitHub")
        if (!allowed) {
            Panel { BodyText("GitHub Watch is switched off or all agents are paused.", Palette.Amber) }
            return@Column
        }
        val watch = remember(round, views) { RepoWatch(PrefsKeyValueStore(context, "repo_watch")) }
        Panel {
            PanelTitle("Site Pulse is watched automatically")
            BodyText("Every 3 hours, also with the app closed. You are told about a failed build, a repaired build, a change that waits for your review and a new stable version.")
            Caption(watch.lastLook?.let { "Last look: ${formatTime(it)}" } ?: "The first look comes with the next background check.")
            watch.problem?.let { BodyText(it, Palette.Amber); watch.problemAt?.let { at -> Caption(formatTime(at)) } }
            Caption("Public data only. No token is used or stored.")
        }
        val current = views
        if (current == null) LinearProgressIndicator()
        val newest = current?.firstOrNull { it.repo == GitHubClient.APP_REPO }?.releases?.maxByOrNull { it.build ?: 0 }
        if (newest?.build != null) Panel {
            PanelTitle("Site Pulse app")
            if (newest.build!! > installed) {
                BodyText("Build ${newest.build} is available. You have build $installed.", Palette.Amber)
                Button(onClick = { onOpenUrl(newest.apkUrl ?: newest.url) }) { Text(tr("Download the update")) }
            } else BodyText("You have the newest build, $installed.", Palette.Emerald)
        }
        current?.forEach { view ->
            Panel {
                PanelTitle(view.repo)
                if (view.error != null) BodyText(view.error, Palette.Amber)
                view.runs.take(5).forEach { run ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(if (run.failed) Palette.Coral else if (run.conclusion == "success") Palette.Emerald else Palette.Amber)
                        TextButton(onClick = { onOpenUrl(run.url) }) { Text("${formatTime(run.at)}  ${run.result}, ${run.event.replace('_', ' ')}") }
                    }
                }
                if (view.commits.isNotEmpty()) Caption("Latest commits")
                view.commits.take(3).forEach { BodyText("${it.sha}  ${it.message}") }
            }
        }
        if (current != null) TextButton(onClick = { round++ }) { Text(tr("Refresh")) }
    }
}
