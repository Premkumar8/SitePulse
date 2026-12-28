package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.Briefing
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.BusinessNumbers
import `in`.karthik.sitepulse.data.QuotaStore
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Posts the daily summary. Android decides the exact minute. */
class BriefingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val agents = AgentStore(PrefsKeyValueStore(applicationContext, "agents"))
        if (!agents.mayRun(Agent.BRIEFING)) return Result.success()
        val now = System.currentTimeMillis()
        refresh(now)
        val text = Briefing.write(SiteStore(applicationContext), now, business(now))
        Notifier.showBriefing(applicationContext, text)
        agents.log(AgentRun(Agent.BRIEFING, now, true, text.lineSequence().first(), "Schedule"))
        return Result.success()
    }

    /** Once a day: measured limits from the backend, and sales from the owner's system. Old values stay when a request fails. */
    private suspend fun refresh(now: Long) = withContext(Dispatchers.IO) {
        runCatching {
            BackendStore(applicationContext).connection()?.let { QuotaStore(PrefsKeyValueStore(applicationContext, "quotas")).apply(BackendClient(it).usage().first, now) }
        }
        runCatching { SalesLink.fetch(applicationContext, now) }
    }

    /** Sales lines appear only when there is something to do. */
    private fun business(now: Long): List<String> {
        val sales = SalesStore(PrefsKeyValueStore(applicationContext, "sales"))
        val due = sales.due(now)
        val backup = PrefsKeyValueStore(applicationContext, "backup_info").get("last")?.toLongOrNull() ?: 0
        return buildList {
            if (due.isNotEmpty()) add("Follow up today: " + due.take(5).joinToString { it.name } + ".")
            if (sales.leads().isNotEmpty() && now - backup > 14 * 86_400_000L) add("Your leads have no backup from the last two weeks. Save one under More > Backup.")
            if (SalesLink.address(applicationContext) != null) PrefsKeyValueStore(applicationContext, "business").get("last")
                ?.let { runCatching { BusinessNumbers.parse(it).change() }.getOrNull() }?.let { add("Sales in $it.") }
            QuotaStore(PrefsKeyValueStore(applicationContext, "quotas")).all().filter { (it.percent ?: 0) >= 75 && !it.stale(now) }
                .forEach { add("${it.provider}: ${it.percent}% of the free limit is used.") }
        }
    }

    companion object {
        private const val NAME = "sitepulse-briefing"

        /** [changed] moves an existing schedule to the new hour. Otherwise the running schedule is left alone. */
        fun schedule(context: Context, hour: Int, changed: Boolean = false) {
            val now = LocalDateTime.now()
            val today = now.toLocalDate().atTime(hour, 0)
            val next = if (today.isAfter(now)) today else today.plusDays(1)
            val request = PeriodicWorkRequestBuilder<BriefingWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME,
                if (changed) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun status(context: Context): Flow<WorkInfo?> =
            WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NAME).map { it.firstOrNull() }
    }
}
