package `in`.karthik.sitepulse.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.DomainNames
import `in`.karthik.sitepulse.data.OkHttpProbe
import `in`.karthik.sitepulse.data.RdapClient
import `in`.karthik.sitepulse.data.RenewalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** When the domain has to be renewed. Shown only for domains the user pays for. */
@Composable
fun DomainPanel(url: String, renewals: RenewalStore) {
    val domain = DomainNames.registered(url) ?: return
    val context = LocalContext.current
    var record by remember(domain) { mutableStateOf(renewals.record(domain)) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(domain, round) {
        record = withContext(Dispatchers.IO) { renewals.refresh(domain, System.currentTimeMillis(), RdapClient(OkHttpProbe())::expiry, force = round > 0) }
    }
    Panel {
        PanelTitle("Domain $domain")
        val now = record
        val expiry = now?.expiresAt
        if (expiry != null) {
            val days = Math.floorDiv(expiry - System.currentTimeMillis(), 86_400_000L)
            val date = Instant.ofEpochMilli(expiry).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))
            BodyText(if (days < 0) "Expired on $date" else "Renew before $date, in $days days", if (days <= 30) Palette.Amber else Palette.Emerald)
            Caption(if (now.manual) "Date entered by you" else "Date from the registry")
        } else BodyText(if (now == null) "Looking up the renewal date…" else "The renewal date is not known.", Palette.Amber)
        now?.problem?.let { Caption(it) }
        Caption("You get a reminder 30, 14, 7, 3 and 1 day before.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { round++ }) { Text(tr("Ask the registry")) }
            if (expiry == null || now.manual) OutlinedButton(onClick = {
                val start = LocalDate.now().plusYears(1)
                DatePickerDialog(context, { _, y, m, d ->
                    renewals.setManual(domain, LocalDate.of(y, m + 1, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), System.currentTimeMillis())
                    record = renewals.record(domain)
                }, start.year, start.monthValue - 1, start.dayOfMonth).show()
            }) { Text(tr("Enter the date")) }
        }
    }
}
