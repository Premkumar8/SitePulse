package `in`.karthik.sitepulse.work

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import `in`.karthik.sitepulse.MainActivity
import `in`.karthik.sitepulse.R
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.ui.formatTime

/** Home screen widget. It shows stored results, and says so when they are old. */
class StatusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { manager.updateAppWidget(it, views(context)) }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_CHECK) {
            CheckScheduler.runNow(context)
            show(context, views(context).apply { setTextViewText(R.id.widget_refresh, "Checking…") })
        }
    }

    companion object {
        private const val ACTION_CHECK = "in.karthik.sitepulse.CHECK_FROM_WIDGET"

        fun refresh(context: Context) = show(context, views(context))

        private fun show(context: Context, views: RemoteViews) =
            AppWidgetManager.getInstance(context).updateAppWidget(ComponentName(context, StatusWidget::class.java), views)

        internal fun views(context: Context): RemoteViews {
            val store = SiteStore(context)
            val now = System.currentTimeMillis()
            val sites = store.sites().map { it to store.latestDoctorReport(it.url) }
            val states = sites.map { (site, report) -> site to (report?.displayState(now, store.intervalMinutes) ?: HealthState.UNKNOWN) }
            val failing = states.filter { it.second.measurable && !it.second.usable }.map { it.first.name }
            val working = states.count { it.second.usable }
            val last = sites.mapNotNull { it.second?.checkedAt }.maxOrNull()
            val title = when {
                failing.isNotEmpty() -> "${failing.size} website${if (failing.size == 1) " needs" else "s need"} attention"
                working == states.size && working > 0 -> "All $working websites work"
                working == 0 -> "No current results"
                else -> "$working work, ${states.size - working} not measured"
            }
            val detail = (if (failing.isEmpty()) "" else failing.joinToString() + "\n") + if (last == null) "Not checked yet" else "Checked ${formatTime(last)}"
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return RemoteViews(context.packageName, R.layout.status_widget).apply {
                setTextViewText(R.id.widget_title, title)
                setTextColor(R.id.widget_title, if (failing.isEmpty()) 0xFFFFFFFF.toInt() else 0xFFF87171.toInt())
                setTextViewText(R.id.widget_detail, detail)
                setTextViewText(R.id.widget_refresh, context.getString(R.string.widget_check))
                setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 10, Intent(context, MainActivity::class.java), flags))
                setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(context, 11, Intent(context, StatusWidget::class.java).setAction(ACTION_CHECK), flags))
            }
        }
    }
}
