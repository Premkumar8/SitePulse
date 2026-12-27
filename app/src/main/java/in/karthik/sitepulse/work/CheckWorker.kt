package `in`.karthik.sitepulse.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.data.CheckRunner
import `in`.karthik.sitepulse.data.SiteStore

/** Background checks, run by WorkManager while the phone is online. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = SiteStore(applicationContext)
        CheckRunner().runAll(store, store.sites()) { Notifier.notifyChange(applicationContext, it) }
        store.lastBackgroundRun = System.currentTimeMillis()
        return Result.success()
    }
}
