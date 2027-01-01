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
import `in`.karthik.sitepulse.data.Alert
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.AppLanguage
import `in`.karthik.sitepulse.data.Arrival
import `in`.karthik.sitepulse.data.Words
import `in`.karthik.sitepulse.data.BackendNotification
import `in`.karthik.sitepulse.data.Delivery
import `in`.karthik.sitepulse.data.IncidentChange
import `in`.karthik.sitepulse.data.Lead
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.Renewal
import `in`.karthik.sitepulse.data.RepoNews
import `in`.karthik.sitepulse.data.RenewalStore
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.SiteCheck

/** Notifications raised by this phone's own checks. They need no server. */
object Notifier {
    const val EXTRA_INCIDENT_ID = "incident_id"
    const val EXTRA_OPEN_CLOUD = "open_cloud"
    private const val CHANNEL_MONITORING = "monitoring"
    private const val CHANNEL_BACKEND = "backend"
    private const val CHANNEL_BRIEFING = "briefing"
    private const val CHANNEL_SECURITY = "security"
    private const val CHANNEL_BUSINESS = "business"
    private const val CHANNEL_MARKETING = "marketing"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(CHANNEL_MONITORING, "Checks by this phone", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Outages and recoveries found by this phone" },
            NotificationChannel(CHANNEL_BACKEND, "Cloud backend", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Alerts and approval requests from your backend" },
            NotificationChannel(CHANNEL_BRIEFING, "Morning briefing", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "The daily summary" },
            NotificationChannel(CHANNEL_SECURITY, "Renewals and security", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Domains and certificates that expire soon" },
            NotificationChannel(CHANNEL_BUSINESS, "Leads and follow-ups", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Reminders you planned for your leads" },
            NotificationChannel(CHANNEL_MARKETING, "Marketing", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Posts that could not be published" },
        ).forEach(manager::createNotificationChannel)
    }

    /** One notification per incident: opening it alerts, and resolving it replaces the alert. */
    fun notifyChange(context: Context, check: SiteCheck) {
        val incident = check.outcome.incident ?: return
        val (severity, title, body) = when (check.outcome.change) {
            IncidentChange.OPENED -> Triple(incident.severity.name, "${incident.siteName}: ${incident.title}", incident.diagnosis?.confirmed.orEmpty())
            IncidentChange.RESOLVED -> Triple("INFO", "${incident.siteName} is working again", "Recovery verified by two passing checks.")
            else -> return
        }
        val alert = Alert(
            id = "${incident.id}-${check.outcome.change}", at = System.currentTimeMillis(), severity = severity, title = title, body = body,
            source = "This phone", siteUrl = incident.siteUrl, incidentId = incident.id,
        )
        deliver(context, alert, incident.id.hashCode(), CHANNEL_MONITORING)
    }

    fun showFromBackend(context: Context, n: BackendNotification, sites: List<Site>, arrival: Arrival) {
        val site = sites.filter { n.title.startsWith(it.name) }.maxByOrNull { it.name.length }
        val alert = Alert(
            "backend-${n.id}-${n.at}", System.currentTimeMillis(), if (n.kind == "test") "TEST" else n.severity, n.title, n.body, "Backend", site?.url,
            arrival = arrival.text(), handsFree = arrival.handsFree,
        )
        deliver(context, alert, alert.id.hashCode(), if (n.kind == "marketing") CHANNEL_MARKETING else CHANNEL_BACKEND)
    }

    fun showBackendSilent(context: Context) {
        val now = System.currentTimeMillis()
        val alert = Alert("silent-$now", now, "WARNING", "Cloud backend does not answer", "Alerts from the backend cannot arrive until it answers again. This phone keeps checking by itself.", "This phone")
        deliver(context, alert, 4, CHANNEL_BACKEND)
    }

    fun showFollowUp(context: Context, lead: Lead) {
        val body = listOf(lead.business, lead.stage.label).filter { it.isNotBlank() }.joinToString(", ")
        val alert = Alert("lead-${lead.id}-${lead.followUpAt}", System.currentTimeMillis(), "INFO", "Follow up with ${lead.name}", body, "Leads")
        deliver(context, alert, alert.id.hashCode(), CHANNEL_BUSINESS)
    }

    /** Names and amounts stay out of the locked screen. The app shows them. */
    fun showOffice(context: Context, reasons: List<Pair<String, String>>) {
        if (reasons.isEmpty()) return
        val alert = Alert("office-${reasons.first().second}", System.currentTimeMillis(), "INFO", "Your business: ${reasons.size} ${if (reasons.size == 1) "reminder" else "reminders"}", "Open Marketing > My business to see ${if (reasons.size == 1) "it" else "them"}.", "Business")
        deliver(context, alert, alert.id.hashCode(), CHANNEL_BUSINESS)
    }

    /** Only how many. No names, plates or phone numbers on the locked screen. */
    fun showGarage(context: Context, count: Int, key: String, italian: Boolean) {
        val title = if (italian) "Promemoria Officina: $count novità" else "Promemoria Officina: $count new"
        val text = if (italian) "Scadenze o appuntamenti di oggi. Apri Marketing > Promemoria Officina." else "Due dates or appointments today. Open Marketing > Promemoria Officina."
        val alert = Alert("garage-$key", System.currentTimeMillis(), "INFO", title, text, "Business")
        deliver(context, alert, "garage".hashCode(), CHANNEL_BUSINESS)
    }

    fun showRenewal(context: Context, r: Renewal) {
        val time = when { r.days < 0 -> "has expired"; r.days == 0L -> "expires today"; r.days == 1L -> "expires tomorrow"; else -> "expires in ${r.days} days" }
        val advice = if (r.kind == RenewalStore.DOMAIN) "Renew it at the company where you bought the domain. The website stops working without it."
        else "It should have renewed by itself. Check the certificate at your hosting provider."
        val alert = Alert(
            "renewal-${r.kind}-${r.name}-${r.days}", System.currentTimeMillis(), if (r.days <= 3) "CRITICAL" else "WARNING",
            "${r.name}: ${if (r.kind == RenewalStore.DOMAIN) "domain" else r.kind} $time", advice, "Renewals",
        )
        deliver(context, alert, alert.id.hashCode(), CHANNEL_SECURITY)
    }

    fun showRepository(context: Context, n: RepoNews) {
        val alert = Alert("repo-${n.key}", System.currentTimeMillis(), if (n.problem) "WARNING" else "INFO", n.title, "${n.text}. Open More > GitHub and app updates.", "GitHub Watch")
        deliver(context, alert, alert.id.hashCode(), CHANNEL_SECURITY)
    }

    fun showBriefing(context: Context, text: String) {
        val alert = Alert("briefing-${System.currentTimeMillis()}", System.currentTimeMillis(), "INFO", "Your website briefing", text, "Morning Briefing")
        deliver(context, alert, 2, CHANNEL_BRIEFING)
    }

    private fun deliver(context: Context, alert: Alert, id: Int, channel: String): Delivery =
        AlertStore(PrefsKeyValueStore(context, "alerts"))
            .deliver(alert, java.time.LocalTime.now().hour) { post(context, id, it.title, it.body, it.incidentId, channel) }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showTest(context: Context): Boolean = post(context, 1, "Site Pulse test", "Notifications work on this phone.", null)

    private fun post(context: Context, id: Int, title: String, text: String, incidentId: String?, channel: String = CHANNEL_MONITORING): Boolean {
        if (!canNotify(context)) return false
        createChannels(context)
        val language = AppLanguage.entries.firstOrNull { it.name == context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("language", null) } ?: AppLanguage.ENGLISH
        val shownTitle = Words.alert(title, language)
        val shownText = Words.alert(text, language)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_INCIDENT_ID, incidentId)
            .putExtra(EXTRA_OPEN_CLOUD, channel == CHANNEL_BACKEND)
        val open = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(shownTitle)
            .setContentText(shownText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shownText))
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
