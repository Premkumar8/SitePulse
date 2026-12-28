package `in`.karthik.sitepulse.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import `in`.karthik.sitepulse.MainActivity
import `in`.karthik.sitepulse.R
import `in`.karthik.sitepulse.data.Wake
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Optional. Some phones end closed apps early. A visible, silent notification keeps Site Pulse running.
 * It repeats a request only when the timer is overdue, so it costs no extra traffic.
 */
class LiveWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, ID, notification(), if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (e: Exception) {
            // Android refuses this start at some moments. The timer and the background check still work.
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            scope.launch {
                while (true) {
                    delay(60_000)
                    val planned = AlertPoller.log(this@LiveWatchService).nextAt ?: continue
                    if (System.currentTimeMillis() - planned > 2 * 60_000) {
                        AlertPoller.poll(this@LiveWatchService, Wake.WATCH)
                        AlertAlarm.schedule(this@LiveWatchService)
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Live watch", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows that Site Pulse keeps running" }
        )
        val open = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Site Pulse is watching")
            .setContentText("Alerts can arrive while the app is closed.")
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val ID = 3
        private const val CHANNEL = "live"

        /** Starts or stops the service to match the setting. */
        fun keep(context: Context) {
            val intent = Intent(context, LiveWatchService::class.java)
            val wanted = AlertPoller.log(context).liveWatch
            runCatching { if (wanted) ContextCompat.startForegroundService(context, intent) else context.stopService(intent) }
        }
    }
}
