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
import `in`.karthik.sitepulse.data.AssetStatus
import `in`.karthik.sitepulse.data.Briefing
import `in`.karthik.sitepulse.data.BriefingArchive
import `in`.karthik.sitepulse.data.Ledger
import `in`.karthik.sitepulse.data.MarketingAdvice
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.OpportunityAgent
import `in`.karthik.sitepulse.data.ResearchStore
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
        val text = write(applicationContext, now)
        Notifier.showBriefing(applicationContext, text)
        agents.log(AgentRun(Agent.BRIEFING, now, true, text.lineSequence().first(), "Schedule"))
        return Result.success()
    }

    companion object {
        private const val NAME = "sitepulse-briefing"

        /** Writes a report and keeps it. Used by the morning schedule and by the button under Reports. */
        suspend fun write(context: Context, now: Long): String {
            val waiting = refresh(context, now)
            val text = Briefing.write(SiteStore(context), now, waiting + business(context, now))
            BriefingArchive(PrefsKeyValueStore(context, "agents")).add(now, text)
            return text
        }

        /** Once a day: measured limits from the backend, and sales from the owner's system. Old values stay when a request fails. */
        private suspend fun refresh(context: Context, now: Long): List<String> = withContext(Dispatchers.IO) {
            val waiting = mutableListOf<String>()
            BackendStore(context).connection()?.let { BackendClient(it) }?.let { client ->
                runCatching { QuotaStore(PrefsKeyValueStore(context, "quotas")).apply(client.usage().first, now) }
                runCatching {
                    val since = now - 86_400_000L
                    val recoveries = client.recoveries()
                    val asking = recoveries.count { it.status == "PENDING_APPROVAL" }
                    if (asking > 0) waiting += "$asking ${if (asking == 1) "recovery waits" else "recoveries wait"} for your approval."
                    recoveries.filter { it.createdAt >= since && it.status == "SUCCEEDED" }.forEach { waiting += "${it.siteName} was repaired automatically." }
                    client.providerStatusLines().forEach { waiting += it }
                }
                runCatching {
                    val posts = client.social().posts
                    posts.count { it.status == "DRAFT" }.let { if (it > 0) waiting += "$it social ${if (it == 1) "post waits" else "posts wait"} for your approval." }
                    posts.filter { it.status == "FAILED" || it.status == "PARTLY" }.forEach { waiting += "A post could not be published everywhere. Look under Social media." }
                }
            }
            runCatching { SalesLink.fetch(context, now) }
            runCatching { DistributionLink.update(context, now) }
            waiting
        }

        /** Sales lines appear only when there is something to do. */
        private fun business(context: Context, now: Long): List<String> {
            val sales = SalesStore(`in`.karthik.sitepulse.work.OfficeVault.sales(context))
            val due = sales.due(now)
            val marketing = MarketingStore(PrefsKeyValueStore(context, "marketing"))
            val fresh = sales.leads().count { now - it.createdAt < 86_400_000L }
            val backup = PrefsKeyValueStore(context, "backup_info").get("last")?.toLongOrNull() ?: 0
            return buildList {
                if (fresh > 0) add("$fresh new ${if (fresh == 1) "lead" else "leads"} in the last 24 hours.")
                // Posts of a campaign that are planned for today and not posted yet.
                marketing.campaigns().forEach { c ->
                    val today = ((now - c.startedAt) / 86_400_000L).toInt() + 1
                    val planned = c.assets.count { it.day == today && it.status != AssetStatus.POSTED && it.status != AssetStatus.REJECTED }
                    if (planned > 0) add("${c.productName}: $planned ${if (planned == 1) "text is" else "texts are"} planned for today.")
                }
                MarketingAdvice.from(marketing, sales, now).firstOrNull()?.let { add("Marketing: ${it.title}. ${it.reason}") }
                // Once a week is enough for ideas.
                if (java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).dayOfWeek == java.time.DayOfWeek.MONDAY) {
                    OpportunityAgent.rank(marketing.products(), sales.leads(), ResearchStore(PrefsKeyValueStore(context, "research")).counts(), now).firstOrNull { it.hasEvidence }?.let { add("Idea of the week: ${it.idea.name}. ${it.next}") }
                }
                if (due.isNotEmpty()) add("Follow up today: " + due.take(5).joinToString { it.name } + ".")
                if (sales.leads().isNotEmpty() && now - backup > 14 * 86_400_000L) add("Your leads have no backup from the last two weeks. Save one under More > Backup.")
                val numbers = PrefsKeyValueStore(context, "business")
                if (SalesLink.address(context) != null || DistributionLink.connected(context)) numbers.get("last")
                    ?.let { runCatching { BusinessNumbers.parse(it).change() }.getOrNull() }?.let { add("Sales in $it.") }
                if (DistributionLink.connected(context)) {
                    numbers.get("invoices")?.let { runCatching { Ledger.invoicesFrom(it) }.getOrNull() }?.let { if (it.overdue > 0) add("${it.overdue} ${if (it.overdue == 1) "invoice is" else "invoices are"} overdue, total ${"%,.0f".format(java.util.Locale.ENGLISH, it.overdueTotal)}.") }
                    numbers.get("stock")?.let { runCatching { Ledger.stockFrom(it) }.getOrNull() }?.let { if (it.empty.isNotEmpty()) add("Out of stock: ${it.empty.take(5).joinToString()}.") }
                    if (DistributionLink.open(context)) add("The Eagle Distribution database can be read by strangers.")
                }
                QuotaStore(PrefsKeyValueStore(context, "quotas")).all().filter { (it.percent ?: 0) >= 75 && !it.stale(now) }
                    .forEach { add("${it.provider}: ${it.percent}% of the free limit is used.") }
            }
        }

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
