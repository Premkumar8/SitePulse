package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.Retention
import `in`.karthik.sitepulse.data.RetentionStore
import `in`.karthik.sitepulse.data.SiteStore

@Composable
fun RetentionPanel() {
    val context = LocalContext.current
    val agents = remember { PrefsKeyValueStore(context, "agents") }
    val retention = remember { RetentionStore(agents) }
    var limit by remember { mutableStateOf(retention.limit) }
    var asked by remember { mutableStateOf<Retention?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun choose(choice: Retention) {
        retention.limit = choice
        limit = choice
        val removed = retention.apply(SiteStore(context), AlertStore(PrefsKeyValueStore(context, "alerts")), AgentStore(agents), System.currentTimeMillis())
        message = if (removed > 0) "$removed old entries deleted." else null
    }

    Panel {
        PanelTitle("Keep history for")
        Caption("Applies to resolved incidents, alerts and agent activity. Leads, quotations and campaigns are never deleted.")
        Column(Modifier.selectableGroup()) {
            Retention.entries.forEach { choice ->
                ChoiceRow(choice.label, limit == choice) { if (choice.days == null) choose(choice) else if (choice != limit) asked = choice }
            }
        }
        message?.let { BodyText(it) }
    }
    asked?.let { choice ->
        AlertDialog(
            onDismissRequest = { asked = null },
            title = { Text("Delete history older than ${choice.label}?") },
            text = { Text(tr("Older entries are deleted now, and again whenever they pass this age. This cannot be undone.")) },
            confirmButton = { TextButton(onClick = { choose(choice); asked = null }) { Text(tr("Delete"), color = Palette.Coral) } },
            dismissButton = { TextButton(onClick = { asked = null }) { Text(tr("Cancel")) } },
        )
    }
}
