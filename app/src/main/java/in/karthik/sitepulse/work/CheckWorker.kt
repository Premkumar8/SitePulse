package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.data.SiteChecker
import `in`.karthik.sitepulse.data.SiteStore

/** Hourly background checks, run by WorkManager while the phone is online. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = SiteStore(applicationContext)
        val checker = SiteChecker()
        store.sites().forEach { store.addResult(checker.check(it.url)) }
        return Result.success()
    }
}
