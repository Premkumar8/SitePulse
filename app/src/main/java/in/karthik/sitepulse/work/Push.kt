package `in`.karthik.sitepulse.work

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.PushConfig
import `in`.karthik.sitepulse.data.Wake
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Instant push through the owner's own Firebase project. It stays off until the backend sends its public settings.
 * Nothing about Firebase is built into the app, so no key can leak from the APK.
 */
object Push {
    fun start(context: Context, config: PushConfig? = BackendStore(context).pushConfig): Boolean {
        if (config == null) return false
        if (FirebaseApp.getApps(context).isNotEmpty()) return true
        return runCatching {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder().setProjectId(config.projectId).setApplicationId(config.appId)
                    .setApiKey(config.apiKey).setGcmSenderId(config.senderId).build(),
            )
        }.isSuccess
    }

    /** Gives the backend the current address of this phone. Blocks, so never call it on the main thread. */
    fun register(context: Context, client: BackendClient): Boolean = runCatching {
        val config = client.pushConfig() ?: return false
        BackendStore(context).pushConfig = config
        if (!start(context, config)) return false
        client.savePushToken(Tasks.await(FirebaseMessaging.getInstance().token, 20, TimeUnit.SECONDS))
        true
    }.getOrDefault(false)
}

class PushService : FirebaseMessagingService() {
    /** The message only says that something is new. The content comes from the backend, so quiet hours and duplicates are handled once. */
    override fun onMessageReceived(message: RemoteMessage) {
        if (!AlertPoller.poll(applicationContext, Wake.PUSH)) CheckScheduler.pollWhenOnline(applicationContext)
        AlertAlarm.schedule(applicationContext)
    }

    override fun onNewToken(token: String) {
        val connection = BackendStore(applicationContext).connection() ?: return
        thread { runCatching { BackendClient(connection).savePushToken(token) } }
    }
}
