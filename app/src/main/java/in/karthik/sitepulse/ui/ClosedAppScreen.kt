package `in`.karthik.sitepulse.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.Delivery
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.work.AlertAlarm
import `in`.karthik.sitepulse.work.AlertPoller
import `in`.karthik.sitepulse.work.LiveWatchService
import `in`.karthik.sitepulse.work.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One thing Android can forbid, and the settings page where it can be allowed. */
private class Condition(val ok: Boolean, val good: String, val bad: String, val fix: Intent)

private fun conditions(context: Context): List<Condition> {
    val appPage = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    val battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    val restricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted
    return listOf(
        Condition(Notifier.canNotify(context), "Notifications are allowed", "Notifications are off", Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)),
        Condition(!restricted, "Background use is allowed", "Background use is restricted", appPage),
        Condition(battery, "Battery optimisation is off for Site Pulse", "Battery optimisation is on. The phone may delay alerts", Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)),
        Condition(
            AlertAlarm.canBeExact(context), "Exact timers are allowed", "Exact timers are off. Alerts can come later",
            if (android.os.Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")) else appPage,
        ),
    )
}

/** Shows whether alerts really arrive while the app is closed, with measured times. */
@Composable
fun ClosedAppScreen(backend: BackendStore, alerts: AlertStore, onConnect: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val log = remember { AlertPoller.log(context) }
    var tick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var live by remember { mutableStateOf(log.liveWatch) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); tick++ } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text(tr("Back")) }
        ScreenTitle("Alerts with the app closed")
        val connection = remember(tick) { backend.connection() }
        if (connection == null) {
            Panel {
                BodyText("Connect the cloud backend first. Without it, alerts depend on this phone's background checks, which Android can delay for hours.")
                Button(onClick = onConnect) { Text(tr("Connect the backend")) }
            }
            return@Column
        }
        val now = remember(tick) { System.currentTimeMillis() }
        val polls = remember(tick) { log.all() }

        Panel {
            PanelTitle("Automatic requests")
            BodyText("Last by itself: " + (polls.firstOrNull { it.ok && it.wake.automatic }?.let { "${formatTime(it.at)} (${it.wake.label.lowercase()})" } ?: "none yet"))
            BodyText("Next: " + (log.nextAt?.let { "around ${formatTime(it)}" } ?: "not planned"))
            log.longestGap(now - 86_400_000L, now)?.let { gap ->
                BodyText("Longest gap in 24 hours: ${formatDuration(gap)}", if (gap > 45 * 60_000L) Palette.Amber else Palette.Body)
            }
            polls.firstOrNull()?.takeIf { !it.ok }?.let { BodyText("Last problem: ${it.detail}", Palette.Amber) }
        }
        remember(tick) { log.lastStop }?.let { (from, until) ->
            Panel {
                PanelTitle("Android had stopped Site Pulse")
                BodyText("Its timers were removed between ${formatTime(from)} and ${formatTime(until)}. This happens after \"Force stop\", or when a phone maker's battery manager ends the app. Nothing could arrive in that time.", Palette.Amber)
                TextButton(onClick = { log.lastStop = null; tick++ }) { Text(tr("Understood")) }
            }
        }
        val proof = remember(tick) { alerts.all().firstOrNull { it.arrival != null } }
        Panel {
            PanelTitle("Closed-app test")
            Caption("Tap the button, close Site Pulse, and lock the phone. The test should arrive after about two minutes.")
            Button(onClick = {
                scope.launch {
                    message = try {
                        withContext(Dispatchers.IO) { BackendClient(connection).sendTestNotification() }
                        val at = System.currentTimeMillis() + 2 * 60_000
                        AlertAlarm.schedule(context, at)
                        "Close the app and lock the phone now. Expected around ${formatTime(at)}."
                    } catch (e: BackendException) {
                        e.message
                    }
                }
            }) { Text(tr("Start the test")) }
            message?.let { BodyText(it, Palette.Strong) }
            if (proof == null) Caption("No cloud alert has arrived since this version was installed.")
            else {
                BodyText("Last cloud alert, ${formatTime(proof.at)}: ${proof.title}")
                BodyText(proof.arrival!!, if (proof.handsFree) Palette.Emerald else Palette.Amber)
                if (proof.delivery != Delivery.SHOWN) Caption(proof.delivery.label)
            }
        }
        Panel {
            PanelTitle("Phone settings")
            remember(tick) { conditions(context) }.forEach { c ->
                BodyText(if (c.ok) c.good else c.bad, if (c.ok) Palette.Body else Palette.Amber)
                if (!c.ok) OutlinedButton(onClick = {
                    runCatching { context.startActivity(c.fix) }.onFailure { message = "Open Android settings, Apps, Site Pulse." }
                }) { Text(tr("Open settings")) }
            }
            Caption("On a OnePlus: Settings, Battery, Battery optimization, Site Pulse, Don't optimize. Then open the recent apps, tap the menu above Site Pulse, and choose Lock.")
        }
        Panel {
            SwitchRow("Live watch", live) { live = it; log.liveWatch = it; LiveWatchService.keep(context) }
            Caption("Keeps Site Pulse running with a small permanent notification. Use it if the longest gap is often above 45 minutes.")
        }
        Panel {
            PanelTitle("What no app can do")
            Caption("After \"Force stop\", Android delivers nothing until you open Site Pulse again. The same is true while the phone is off, has no internet, or has not been unlocked after a restart. Missed alerts are shown when the app can run again.")
            Caption("The backend checks every 15 minutes, so an alert can come up to about 20 minutes after an outage begins.")
        }
    }
}
