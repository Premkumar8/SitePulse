package `in`.karthik.sitepulse.officina

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import `in`.karthik.sitepulse.R
import `in`.karthik.sitepulse.officina.ui.OfficinaActivity
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Tells the workshop that there is something to do. It sends nothing to customers and shows no names on the locked screen. */
object Reminders {
    private const val CHANNEL = "officina"
    private const val ID = 0x0FF1

    fun schedule(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork("officina", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<OfficinaWorker>(2, TimeUnit.HOURS).build())

    fun allowed(c: Context) = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(c).areNotificationsEnabled()

    /** Safe to call at any time and as often as wanted: the same thing is never announced twice. */
    fun run(c: Context, now: LocalDateTime = LocalDateTime.now()) {
        if (!Workshop.used(c)) return
        val g = try { Workshop.db(c, false).read() } catch (e: Refused) { return /* the workshop shows the reason */ }
        runCatching { Workshop.snapshot(c, now.toLocalDate()); Workshop.pictures(c, false).clean(g.pictures(), System.currentTimeMillis()) }
        if (now.hour !in 7..20 || !allowed(c)) return
        val due = g.notices(now); val known = Workshop.noticed(c); val new = due - known
        if (new.isNotEmpty() && !show(c, text(new, Workshop.italian(c)))) return
        if (known != due.toSet()) Workshop.setNoticed(c, due.toSet())
    }

    fun text(new: List<String>, it: Boolean): String {
        fun n(count: Int, one: String, many: String, oneEn: String, manyEn: String) = if (count == 0) null else "$count " + if (it) (if (count == 1) one else many) else (if (count == 1) oneEn else manyEn)
        val remind = new.count { k -> k.startsWith("remind|") }; val low = new.count { k -> k.startsWith("low|") }; val unpaid = new.count { k -> k.startsWith("unpaid|") }
        val due = new.count { k -> k.count { c -> c == '|' } == 2 && !k.startsWith("remind|") }; val jobs = new.size - remind - low - unpaid - due
        return listOfNotNull(n(jobs, "appuntamento oggi", "appuntamenti oggi", "appointment today", "appointments today"), n(remind, "promemoria da inviare", "promemoria da inviare", "reminder to send", "reminders to send"), n(due, "scadenza", "scadenze", "due date", "due dates"),
            n(unpaid, "pagamento in ritardo", "pagamenti in ritardo", "late payment", "late payments"), n(low, "ricambio da riordinare", "ricambi da riordinare", "part to reorder", "parts to reorder")).joinToString(", ")
    }

    private fun show(c: Context, text: String): Boolean {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Officina", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, ID, Intent(c, OfficinaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return try {
            NotificationManagerCompat.from(c).notify(ID, NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle("Officina").setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()); true
        } catch (e: SecurityException) { false }
    }
}

class OfficinaWorker(context: Context, params: WorkerParameters) : Worker(context, params) { override fun doWork(): Result { Reminders.run(applicationContext); return Result.success() } }
