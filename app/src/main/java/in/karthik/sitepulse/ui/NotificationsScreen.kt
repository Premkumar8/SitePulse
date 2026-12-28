package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.Alert
import `in`.karthik.sitepulse.data.AlertLevel
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.Delivery
import `in`.karthik.sitepulse.data.QuietHours
import `in`.karthik.sitepulse.data.Site

private val NIGHTS = listOf(QuietHours() to "Off", QuietHours(22, 7) to "22–7", QuietHours(23, 8) to "23–8", QuietHours(0, 7) to "0–7")

/** Every alert this phone produced or received, also the silent ones, and the rules for making a sound. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationsScreen(alerts: AlertStore, sites: List<Site>, onOpen: (Alert) -> Unit, onClose: () -> Unit) {
    var list by remember { mutableStateOf(alerts.all()) }
    var quiet by remember { mutableStateOf(alerts.quietHours) }
    var showSites by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    // Shown as unread while the list is open, and read afterwards.
    DisposableEffect(Unit) { onDispose { alerts.markAllRead() } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onClose) { Text(tr("Back")) } }
        item { ScreenTitle("Notifications") }
        item {
            Panel {
                PanelTitle("Quiet hours")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NIGHTS.forEach { (hours, label) ->
                        FilterChip(selected = quiet == hours, onClick = { quiet = hours; alerts.quietHours = hours }, label = { Text(label) })
                    }
                }
                Caption("A website that is completely down still makes a sound at night.")
            }
        }
        item {
            Panel(onClick = { showSites = !showSites }) {
                PanelTitle("Alerts per website")
                Caption(if (showSites) "Tap to close" else "Tap to change them")
            }
        }
        if (showSites) items(sites, key = { "site-" + it.url }) { site ->
            val level = remember(version) { alerts.level(site.url) }
            Panel {
                BodyText(site.name, Palette.Strong)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertLevel.entries.forEach {
                        FilterChip(selected = level == it, onClick = { alerts.setLevel(site.url, it); version++ }, label = { Text(it.label) })
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Caption(if (list.isEmpty()) "No alerts yet" else "Last ${list.size} alerts") }
                if (list.isNotEmpty()) TextButton(onClick = { alerts.clear(); list = emptyList() }) { Text(tr("Clear list")) }
            }
        }
        items(list, key = { it.id + it.at }) { alert ->
            Panel(onClick = { onOpen(alert) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(when (alert.severity) {
                        "CRITICAL", "HIGH" -> Palette.Coral
                        "WARNING" -> Palette.Amber
                        else -> Palette.Emerald
                    })
                    Caption("${formatTime(alert.at)}, ${alert.source}")
                }
                Text(`in`.karthik.sitepulse.data.Words.alert(alert.title, appLanguage), color = Palette.Strong, fontWeight = if (alert.read) FontWeight.Normal else FontWeight.Bold)
                if (alert.body.isNotBlank()) BodyText(`in`.karthik.sitepulse.data.Words.alert(alert.body, appLanguage))
                alert.arrival?.let { Caption(it) }
                if (alert.delivery != Delivery.SHOWN) Caption(alert.delivery.label)
            }
        }
    }
}
