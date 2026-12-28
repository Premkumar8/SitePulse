package `in`.karthik.sitepulse.work

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import `in`.karthik.sitepulse.data.Arrival
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.Poll
import `in`.karthik.sitepulse.data.PollLog
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.Wake
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Fetches new alerts from the backend and shows them. Used by the timer, the background check, push, and the open app. */
object AlertPoller {
    /** Set by the activity. */
    @Volatile var appOnScreen = false

    /** A timer gets only about ten seconds of network while the phone sleeps. */
    private val quick by lazy {
        OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).callTimeout(9, TimeUnit.SECONDS).followRedirects(false).build()
    }

    fun log(context: Context) = PollLog(PrefsKeyValueStore(context, "polls"))

    /** Returns false when the backend could not be asked. Blocks, so never call it on the main thread. */
    @Synchronized
    fun poll(context: Context, wake: Wake): Boolean {
        val backend = BackendStore(context)
        val connection = backend.connection() ?: return true
        val log = log(context)
        val client = BackendClient(connection, quick)
        return try {
            val last = backend.lastNotificationId
            val new = client.notifications(last ?: 0)
            // Right after pairing, older messages are history and not news.
            val news = if (last == null) emptyList() else new.reversed()
            val sites = SiteStore(context).sites()
            news.forEach { Notifier.showFromBackend(context, it, sites, arrival(context, wake, it.at)) }
            backend.lastNotificationId = new.firstOrNull()?.id ?: last ?: 0
            log.add(Poll(System.currentTimeMillis(), wake, true, news.size))
            // Best effort: it only improves the time of the next request.
            runCatching { log.heartbeat = client.status().heartbeatAt }
            true
        } catch (e: BackendException) {
            log.add(Poll(System.currentTimeMillis(), wake, false, 0, e.message.orEmpty()))
            if (log.failures() == SILENT_FAILURES) Notifier.showBackendSilent(context)
            false
        }
    }

    private fun arrival(context: Context, wake: Wake, reportedAt: Long): Arrival = Arrival(
        wake, appOnScreen,
        locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked,
        asleep = context.getSystemService(PowerManager::class.java).isDeviceIdleMode,
        delayMs = (System.currentTimeMillis() - reportedAt).coerceAtLeast(0),
    )

    /** About an hour. Then the owner should know that no cloud alert can arrive. */
    private const val SILENT_FAILURES = 6
}
