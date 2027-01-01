package `in`.karthik.sitepulse.ui

import android.content.Intent
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import `in`.karthik.sitepulse.data.VaultCrypto
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

@Composable
internal fun GarageScreen(close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("officina_v1", 0) }
    var italian by remember { mutableStateOf(prefs.getBoolean("it", true)) }
    fun t(it: String, en: String) = if (italian) it else en
    val initial = remember { runCatching { readGarage(prefs.getString("jobs", null)?.let(VaultCrypto::decrypt) ?: "[]") } }
    var failed by remember { mutableStateOf(false) }
    if (failed) AlertDialog(onDismissRequest = { failed = false },
        title = { Text(t("Salvataggio non riuscito","Could not save changes")) },
        confirmButton = { TextButton(onClick = { failed = false }) { Text("OK") } })
    var jobs by remember { mutableStateOf(initial.getOrDefault(emptyList())) }
    var tab by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<GarageJob?>(null) }
    var search by remember { mutableStateOf("") }
    val today = LocalDate.now()
    val tabs = listOf(t("Oggi","Today"), t("Clienti","Clients"), t("Agenda","Diary"), t("Incassi","Income"))
    val groups = listOf(t("Scaduti","Overdue"), t("In scadenza","Due soon"),
        t("In attesa di risposta","Awaiting reply"), t("Consenso mancante","No consent"),
        tabs[2], tabs[3], t("Più avanti","Later"))
    fun service(j: GarageJob) = if (j.inspection) t("Revisione","Inspection") else t("Tagliando","Service")
    fun money(cents: Long) = "€ " + cents.toBigDecimal().movePointLeft(2).toPlainString()
    fun update(j: GarageJob, remove: Boolean = false) {
        val next = jobs.filterNot { it.id == j.id } + if (remove) emptyList() else listOf(j)
        val saved = runCatching {
            val encrypted = VaultCrypto.encrypt(JSONArray(next.map { it.json() }).toString())
            prefs.edit().putString("jobs", encrypted).commit()
        }.getOrDefault(false)
        if (!saved) {
            failed = true
            return
        }
        jobs = next
        edit = null
        search = ""
        if (!remove) tab = when (j.group(today)) { 4 -> 2; 5 -> 3; else -> 1 }
    }
    val current = edit
    if (current != null) {
        BackHandler { edit = null }
        val exists = jobs.any { it.id == current.id }
        var j by remember(current) { mutableStateOf(current) }
        var slot by remember(current) { mutableStateOf(current.booking.replace('T',' ')) }
        var amount by remember(current) { mutableStateOf("") }
        var confirm by remember(current) { mutableStateOf(false) }
        var error by remember(current) { mutableStateOf("") }
        fun pickDate(raw: String, onPick: (LocalDate) -> Unit) {
            val date = runCatching { LocalDate.parse(raw.take(10)) }.getOrDefault(today)
            DatePickerDialog(context, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
                date.year, date.monthValue - 1, date.dayOfMonth).show()
        }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { edit = null }) { Text("‹ " + tabs[tab]) }
            ScreenTitle(service(j))
            if (j.finished.isEmpty()) {
                GarageField(t("Cliente","Client"), j.name) { j = j.copy(name = it, consent = false, contacted = false) }
                GarageField(t("Veicolo / targa","Vehicle / plate"), j.car) { j = j.copy(car = it) }
                GarageField(t("Telefono con prefisso +39","Phone with country code"), j.phone) {
                    j = j.copy(phone = it.replace(" ",""), consent = false, contacted = false)
                }
                SwitchRow(t("Revisione (off = tagliando)","Inspection (off = service)"), j.inspection) {
                    j = j.copy(inspection = it, contacted = false)
                }
                GarageField(t("Scadenza","Due") + " • YYYY-MM-DD", j.due) { j = j.copy(due = it, contacted = false) }
                TextButton(onClick = {
                    pickDate(j.due) { j = j.copy(due = it.toString(), contacted = false) }
                }) { Text(t("Scegli data","Choose date")) }
                SwitchRow(t("Consenso WhatsApp","WhatsApp consent"), j.consent) {
                    j = j.copy(consent = it, contacted = false)
                }
                if (!j.valid()) Caption(t("Inserisci nome, veicolo, data e numero valido per WhatsApp.",
                    "Enter name, vehicle, date and a valid number for WhatsApp reminders."))
                Button(enabled = j.valid(), onClick = { update(j) }) { Text(t("Salva","Save")) }
                if (j.valid() && j.consent && j.booking.isEmpty()) {
                    val message = t("Buongiorno ${j.name}, ${service(j)} per ${j.car} in scadenza il ${j.due}. Vuole prenotare?",
                        "Hello ${j.name}, ${service(j)} for ${j.car} is due on ${j.due}. Would you like an appointment?")
                    Panel {
                        BodyText(message)
                        OutlinedButton(onClick = {
                            val uri = Uri.Builder().scheme("whatsapp").authority("send")
                                .appendQueryParameter("phone", j.phone.removePrefix("+"))
                                .appendQueryParameter("text", message).build()
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp")) }
                                .onFailure { error = t("WhatsApp non disponibile","WhatsApp unavailable") }
                        }) { Text(t("Apri bozza WhatsApp","Open WhatsApp draft")) }
                        SwitchRow(t("Inviato • salva per confermare","Sent • save to confirm"), j.contacted) {
                            j = j.copy(contacted = it)
                        }
                    }
                }
                Panel {
                    PanelTitle(t("Appuntamento","Appointment"))
                    GarageField("YYYY-MM-DD HH:mm", slot) { slot = it }
                    TextButton(onClick = {
                        pickDate(slot) { date ->
                            TimePickerDialog(context, { _, h, m ->
                                slot = date.atTime(h, m).toString().replace('T', ' ')
                            }, 9, 0, true).show()
                        }
                    }) { Text(t("Scegli data e ora","Choose date and time")) }
                    Button(enabled = j.valid(), onClick = {
                        val value = slot.trim().replace(' ','T')
                        if (value.length == 16 && j.canBook(value, jobs, LocalDateTime.now())) update(j.copy(booking = value))
                        else error = t("Scegli un orario futuro libero","Choose a free future time")
                    }) { Text(t("Prenota","Book")) }
                    if (j.booking.isNotEmpty()) {
                        TextButton(onClick = { update(current.copy(booking = "")) }) { Text(t("Annulla appuntamento","Cancel booking")) }
                        GarageField(t("Incassato (€)","Received (€)"), amount) { amount = it }
                        Button(enabled = j.valid(), onClick = {
                            j.complete(amount, today)?.let { update(it) } ?: run { error = t("Importo non valido","Invalid amount") }
                        }) { Text(t("Lavoro completato","Complete job")) }
                    }
                }
                if (error.isNotEmpty()) BodyText(error, Palette.Coral)
            } else {
                PanelTitle(j.name + " • " + j.car)
                BodyText(j.finished + " • " + money(j.paid))
                Button(onClick = { edit = GarageJob(name = j.name, phone = j.phone, car = j.car, inspection = j.inspection) }) {
                    Text(t("Nuova scadenza","New reminder"))
                }
            }
            if (exists) TextButton(onClick = { confirm = true }) { Text(t("Elimina","Delete")) }
        }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
            title = { Text(t("Eliminare questa voce?","Delete this entry?")) },
            confirmButton = { TextButton(onClick = { update(current, true) }) { Text(t("Elimina","Delete")) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("Annulla","Cancel")) } })
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = close) { Text("‹ Site Pulse") }
            TextButton(onClick = {
                italian = !italian
                prefs.edit().putBoolean("it", italian).apply()
            }) { Text(t("English","Italiano")) }
        }
        ScreenTitle("Promemoria Officina")
        if (initial.isFailure) {
            BodyText(t("Archivio illeggibile. Nessuna modifica.","Storage unreadable. No changes made."), Palette.Coral)
            return@Column
        }
        TabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { index, label ->
                Tab(selected = index == tab, onClick = { tab = index; search = "" }, text = { Text(label) })
            }
        }
        val visible = jobs.filter {
            when (tab) {
                0 -> it.group(today) < 4
                1 -> (it.name + " " + it.car + " " + it.phone).contains(search, true)
                2 -> it.group(today) == 4
                else -> it.group(today) == 5
            }
        }.sortedBy { when (tab) { 1 -> it.name.lowercase(Locale.ROOT); 2 -> it.booking; 3 -> it.finished; else -> it.due } }
        key(tab) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                if (tab == 3) item {
                    Panel {
                        Caption(t("Mese corrente","This month"))
                        ScreenTitle(money(visible.filter { it.finished.take(7) == today.toString().take(7) }.sumOf { it.paid }))
                        BodyText(t("Totale","All time") + " • " + money(visible.sumOf { it.paid }))
                    }
                } else item {
                    if (tab == 0) PanelTitle("${visible.count { it.group(today) < 2 }} " + t("promemoria da inviare","reminders to send"))
                    Button(onClick = { edit = GarageJob() }) { Text(t("+ Nuova scadenza","+ New reminder")) }
                    if (tab == 1) GarageField(t("Cerca","Search"), search) { search = it }
                    Caption(t("Solo su questo dispositivo • senza backup","On this device only • no backup"))
                }
                if (visible.isEmpty()) item { BodyText(t("Nessuna voce","No entries")) }
                val sections = if (tab == 0) visible.groupBy { it.group(today) }.toSortedMap() else mapOf(-1 to visible)
                sections.forEach { (group, rows) ->
                    if (group >= 0) item { PanelTitle(groups[group] + " · " + rows.size) }
                    items(rows, key = { it.id }) { row ->
                        Panel(onClick = { edit = row }) {
                            Caption(when (row.group(today)) {
                                4 -> row.booking.replace('T',' ')
                                5 -> row.finished + " • " + money(row.paid)
                                else -> row.due + " • " + groups[row.group(today)]
                            })
                            PanelTitle(row.name)
                            BodyText(service(row) + " • " + row.car)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GarageField(title: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, onValueChange = { change(it.take(120)) }, label = { Text(title) },
        modifier = Modifier.fillMaxWidth(), singleLine = true)
}
