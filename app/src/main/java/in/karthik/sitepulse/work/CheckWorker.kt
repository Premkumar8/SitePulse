package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.RetentionStore
import `in`.karthik.sitepulse.data.CheckRunner
import `in`.karthik.sitepulse.data.GitHubClient
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.RepoWatch
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.Wake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Background checks, run by WorkManager while the phone is online. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = SiteStore(applicationContext)
        val agents = AgentStore(PrefsKeyValueStore(applicationContext, "agents"))
        if (agents.mayRun(Agent.DOCTOR)) {
            val checks = CheckRunner().runAll(store, store.sites()) { Notifier.notifyChange(applicationContext, it) }
            val working = checks.count { it.report.state.usable }
            agents.log(AgentRun(Agent.DOCTOR, System.currentTimeMillis(), checks.isNotEmpty(), "$working of ${checks.size} websites work", "Schedule"))
        }
        withContext(Dispatchers.IO) { AlertPoller.poll(applicationContext, if (inputData.getBoolean(BY_HAND, false)) Wake.MANUAL else Wake.WORKER) }
        // Repairs the timer if anything removed it.
        AlertAlarm.schedule(applicationContext)
        LiveWatchService.keep(applicationContext)
        SalesStore(`in`.karthik.sitepulse.work.OfficeVault.sales(applicationContext)).takeReminders(System.currentTimeMillis())
            .forEach { Notifier.showFollowUp(applicationContext, it) }
        withContext(Dispatchers.IO) { OfficeVault.daily(applicationContext); `in`.karthik.sitepulse.officina.Reminders.run(applicationContext) }
        withContext(Dispatchers.IO) { RenewalCheck.run(applicationContext, store) }
        withContext(Dispatchers.IO) { watchRepository(agents) }
        RetentionStore(PrefsKeyValueStore(applicationContext, "agents")).apply(store, AlertStore(PrefsKeyValueStore(applicationContext, "alerts")), agents, System.currentTimeMillis())
        StatusWidget.refresh(applicationContext)
        store.lastBackgroundRun = System.currentTimeMillis()
        return Result.success()
    }

    /** The public repository of this app only. Needs no token, so no secret is on the phone. */
    private fun watchRepository(agents: AgentStore) {
        val watch = RepoWatch(PrefsKeyValueStore(applicationContext, "repo_watch"))
        val now = System.currentTimeMillis()
        if (!agents.mayRun(Agent.DEPLOYMENTS) || !watch.due(now) && !inputData.getBoolean(BY_HAND, false)) return
        val installed = applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).longVersionCode.toInt()
        val news = watch.look(now, installed) { GitHubClient().look(GitHubClient.APP_REPO) }
        news.forEach { Notifier.showRepository(applicationContext, it) }
        agents.log(AgentRun(Agent.DEPLOYMENTS, now, watch.problem == null, watch.problem ?: if (news.isEmpty()) "Site Pulse: nothing new" else news.joinToString("; ") { it.title }, "Schedule"))
    }

    companion object { const val BY_HAND = "by_hand" }
}

/** Asks only for alerts, as soon as Android gives the app a network. */
class PollWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (AlertPoller.poll(applicationContext, Wake.WORKER)) { AlertAlarm.schedule(applicationContext); Result.success() }
        else if (runAttemptCount < 3) Result.retry() else Result.success()
    }
}
