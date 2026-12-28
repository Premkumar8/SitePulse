package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.RetentionStore
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.CheckRunner
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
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
        fetchBackendNotifications()
        SalesStore(PrefsKeyValueStore(applicationContext, "sales")).takeReminders(System.currentTimeMillis())
            .forEach { Notifier.showFollowUp(applicationContext, it) }
        withContext(Dispatchers.IO) { RenewalCheck.run(applicationContext, store) }
        RetentionStore(PrefsKeyValueStore(applicationContext, "agents")).apply(store, AlertStore(PrefsKeyValueStore(applicationContext, "alerts")), agents, System.currentTimeMillis())
        StatusWidget.refresh(applicationContext)
        store.lastBackgroundRun = System.currentTimeMillis()
        return Result.success()
    }

    /** Shows what the backend queued since the last run. Works without Firebase, but only as often as this worker runs. */
    private suspend fun fetchBackendNotifications() = withContext(Dispatchers.IO) {
        val backend = BackendStore(applicationContext)
        val connection = backend.connection() ?: return@withContext
        try {
            val sites = SiteStore(applicationContext).sites()
            val last = backend.lastNotificationId
            val new = BackendClient(connection).notifications(last ?: 0)
            // Right after pairing, older messages are history and not news.
            if (last != null) new.reversed().forEach { Notifier.showFromBackend(applicationContext, it, sites) }
            backend.lastNotificationId = new.firstOrNull()?.id ?: last ?: 0
        } catch (e: BackendException) {
            // The local checks above already ran. The backend is tried again next time.
        }
    }
}
