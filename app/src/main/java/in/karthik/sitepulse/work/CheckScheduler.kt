package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/** Schedules the background check once. The unique name stops duplicate jobs after restarts. */
object CheckScheduler {
    const val UNIQUE_NAME = "sitepulse-hourly-checks"
    private const val RUN_NOW_NAME = "sitepulse-check-now"

    /** Android does not run periodic work more often than every 15 minutes. */
    val INTERVALS_MINUTES = listOf(15, 30, 60, 180, 360)

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** UPDATE applies a changed interval to the existing job, and keeps its timing when nothing changed. */
    fun schedule(context: Context, intervalMinutes: Int) {
        val request = PeriodicWorkRequestBuilder<CheckWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** Runs the same worker once, to prove that background checks work on this phone. */
    fun runNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            RUN_NOW_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<CheckWorker>().setConstraints(online).setInputData(workDataOf(CheckWorker.BY_HAND to true)).build(),
        )
    }

    /** Fallback for a timer that fired without network. */
    fun pollWhenOnline(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "sitepulse-alerts", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<PollWorker>().setConstraints(online).build(),
        )
    }

    fun status(context: Context): Flow<WorkInfo?> = follow(context, UNIQUE_NAME)

    fun runNowStatus(context: Context): Flow<WorkInfo?> = follow(context, RUN_NOW_NAME)

    private fun follow(context: Context, name: String): Flow<WorkInfo?> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(name).map { it.firstOrNull() }
}
