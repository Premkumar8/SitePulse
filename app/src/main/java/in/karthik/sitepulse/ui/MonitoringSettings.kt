package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.work.CheckScheduler
import `in`.karthik.sitepulse.work.Notifier

/** Shows what Android's scheduler really reports, not what the app hopes for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonitoringSettings(store: SiteStore) {
    val context = LocalContext.current
    var interval by remember { mutableStateOf(store.intervalMinutes) }
    var message by remember { mutableStateOf<String?>(null) }
    val status by remember { CheckScheduler.status(context) }.collectAsState(initial = null)
    val manual by remember { CheckScheduler.runNowStatus(context) }.collectAsState(initial = null)
    val manualActive = manual?.state?.isFinished == false
    // Read again whenever either job changes, so a finished run updates the time shown.
    val lastRun = remember(status, manual) { store.lastBackgroundRun }

    Panel {
        PanelTitle("Background checks")
        Caption("How often this phone checks all websites. Android may delay checks to save battery.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckScheduler.INTERVALS_MINUTES.forEach { minutes ->
                FilterChip(
                    selected = interval == minutes,
                    onClick = {
                        interval = minutes
                        store.intervalMinutes = minutes
                        CheckScheduler.schedule(context, minutes)
                    },
                    label = { Text(if (minutes < 60) "$minutes min" else "${minutes / 60} h") },
                )
            }
        }
        BodyText(
            when (status?.state) {
                null -> "Schedule: not registered"
                WorkInfo.State.RUNNING -> "Schedule: checking now"
                WorkInfo.State.ENQUEUED -> "Schedule: active, next check around ${formatTime(status!!.nextScheduleTimeMillis)}"
                WorkInfo.State.BLOCKED -> "Schedule: waiting"
                else -> "Schedule: stopped"
            }
        )
        BodyText("Last background check: " + (lastRun?.let { formatTime(it) } ?: "none yet"))
        OutlinedButton(onClick = { CheckScheduler.runNow(context) }, enabled = !manualActive) {
            Text(tr(if (manualActive) "Checking in the background…" else "Run a background check"))
        }
    }
    Panel {
        PanelTitle("Notifications on this phone")
        Caption("You get one alert when an incident opens and one when it is resolved.")
        OutlinedButton(onClick = {
            message = if (Notifier.showTest(context)) "Test notification sent." else "Notifications are off for Site Pulse in Android settings."
        }) { Text(tr("Send a test notification")) }
        message?.let { BodyText(it) }
    }
}
