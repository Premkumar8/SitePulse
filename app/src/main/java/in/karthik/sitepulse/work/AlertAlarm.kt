package `in`.karthik.sitepulse.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.PollPlan
import `in`.karthik.sitepulse.data.Wake
import kotlin.concurrent.thread

/**
 * Wakes the phone shortly after each check of the backend, also when the app is closed and the phone sleeps.
 * WorkManager stays active next to it as a fallback, because it survives different restrictions.
 */
object AlertAlarm {
    private const val REQUEST = 7001

    private fun intent(context: Context) = Intent(context, AlertAlarmReceiver::class.java)

    private fun existing(context: Context): PendingIntent? =
        PendingIntent.getBroadcast(context, REQUEST, intent(context), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)

    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun schedule(context: Context, at: Long? = null) {
        val log = AlertPoller.log(context)
        if (BackendStore(context).connection() == null) return cancel(context)
        val time = at ?: PollPlan.nextAt(System.currentTimeMillis(), log.heartbeat)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(context, REQUEST, intent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            if (canBeExact(context)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        } catch (e: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
        }
        log.nextAt = time
    }

    fun cancel(context: Context) {
        existing(context)?.let { context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
        AlertPoller.log(context).nextAt = null
    }

    /**
     * Force-stop is the only everyday action that removes an app's timers without telling the app.
     * So a planned timer that no longer exists means that nothing could arrive since then.
     */
    fun noticeForceStop(context: Context) {
        val log = AlertPoller.log(context)
        val planned = log.nextAt ?: return
        if (existing(context) != null) return
        val lastSign = log.all().firstOrNull()?.at ?: planned
        log.lastStop = lastSign to System.currentTimeMillis()
    }
}

class AlertAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // First the next timer, so an error or a kill during the request cannot break the chain.
        AlertAlarm.schedule(app)
        val lock = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sitepulse:alerts")
        lock.acquire(30_000)
        val pending = goAsync()
        thread {
            try {
                if (AlertPoller.poll(app, Wake.ALARM)) AlertAlarm.schedule(app) else CheckScheduler.pollWhenOnline(app)
                LiveWatchService.keep(app)
            } finally {
                if (lock.isHeld) lock.release()
                pending.finish()
            }
        }
    }
}

/** Android forgets timers at a restart, and an update may remove them. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val app = context.applicationContext
        AlertAlarm.schedule(app, System.currentTimeMillis() + 60_000)
        LiveWatchService.keep(app)
    }
}
