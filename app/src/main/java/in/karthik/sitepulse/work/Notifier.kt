package `in`.karthik.sitepulse.work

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
import `in`.karthik.sitepulse.MainActivity
import `in`.karthik.sitepulse.R
import `in`.karthik.sitepulse.data.Incident
import `in`.karthik.sitepulse.data.IncidentChange
import `in`.karthik.sitepulse.data.SiteCheck

/** Notifications raised by this phone's own checks. They need no server. */
object Notifier {
    const val EXTRA_INCIDENT_ID = "incident_id"
    private const val CHANNEL_MONITORING = "monitoring"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(CHANNEL_MONITORING, "Website monitoring", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Outages, failures and recoveries"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** One notification per incident: opening it alerts, and resolving it replaces the alert. */
    fun notifyChange(context: Context, check: SiteCheck) {
        val incident = check.outcome.incident ?: return
        when (check.outcome.change) {
            IncidentChange.OPENED -> show(context, incident, "${incident.siteName}: ${incident.title}", incident.diagnosis?.confirmed.orEmpty())
            IncidentChange.RESOLVED -> show(context, incident, "${incident.siteName} is working again", "Recovery verified by two passing checks.")
            else -> Unit
        }
    }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showTest(context: Context): Boolean = post(context, 1, "Site Pulse test", "Notifications work on this phone.", null)

    private fun show(context: Context, incident: Incident, title: String, text: String) {
        post(context, incident.id.hashCode(), title, text, incident.id)
    }

    private fun post(context: Context, id: Int, title: String, text: String, incidentId: String?): Boolean {
        if (!canNotify(context)) return false
        createChannels(context)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_INCIDENT_ID, incidentId)
        val open = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
