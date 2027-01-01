package `in`.karthik.sitepulse.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.Garage
import `in`.karthik.sitepulse.data.GarageCar
import `in`.karthik.sitepulse.data.GarageClient
import `in`.karthik.sitepulse.data.GarageRefused
import `in`.karthik.sitepulse.data.GarageReminder
import `in`.karthik.sitepulse.data.GarageVisit
import `in`.karthik.sitepulse.data.GarageWork
import `in`.karthik.sitepulse.data.ReminderState
import `in`.karthik.sitepulse.data.VisitStatus
import `in`.karthik.sitepulse.work.GarageVault
import java.time.LocalDate
import java.time.LocalDateTime

private sealed interface GaragePage {
    data object Lists : GaragePage
    /** [car] null: a new car, for [client] if there is one. */
    data class Edit(val car: String?, val client: String?) : GaragePage
    data class Car(val id: String) : GaragePage
    data class Book(val car: String, val visit: String?, val work: GarageWork) : GaragePage
    /** [visit] null: work without an appointment. */
    data class Finish(val car: String, val visit: String?) : GaragePage
}

/** What every page of the garage needs. */
private class GarageUi(val context: Context, val italian: Boolean, val garage: Garage, val save: ((Garage) -> Garage) -> Boolean, val say: (String) -> Unit) {
    val today: LocalDate = LocalDate.now()
    fun t(it: String, en: String) = if (italian) it else en
    fun name(w: GarageWork) = t(w.it, w.en)
    fun day(date: String) = Garage.date(date.take(10))?.let { "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year) } ?: "–"
    fun moment(at: String) = day(at) + " " + at.drop(11).take(5)
    fun title(a: GarageCar) = a.plate + if (a.model.isEmpty()) "" else " • " + a.model
    fun state(s: ReminderState) = when (s) {
        ReminderState.OVERDUE -> t("Scaduti", "Overdue"); ReminderState.SOON -> t("In scadenza", "Due soon"); ReminderState.WAITING -> t("In attesa di risposta", "Awaiting reply")
        ReminderState.NO_CONSENT -> t("Consenso mancante", "No consent"); ReminderState.BOOKED -> t("Prenotati", "Booked"); ReminderState.LATER -> t("Più avanti", "Later")
    }
    fun pickDate(raw: String, done: (LocalDate) -> Unit) { val d = Garage.date(raw.take(10)) ?: today; DatePickerDialog(context, { _, y, m, n -> done(LocalDate.of(y, m + 1, n)) }, d.year, d.monthValue - 1, d.dayOfMonth).show() }

    /** Opens a draft. The garage reads it and presses send itself. */
    fun whatsApp(r: GarageReminder) {
        val text = t("Buongiorno ${r.client.name}, per la sua auto ${title(r.car)} la scadenza ${r.work.it.lowercase()} è il ${day("${r.due}")}. Vuole prenotare un appuntamento?",
            "Hello ${r.client.name}, the ${r.work.en.lowercase()} of your car ${title(r.car)} is due on ${day("${r.due}")}. Would you like an appointment?")
        if (!r.client.phone.startsWith("+")) { say(t("Prima aggiungi il prefisso al telefono, per esempio +39.", "First add the country code to the phone number, such as +39.")); return }
        val uri = Uri.Builder().scheme("whatsapp").authority("send").appendQueryParameter("phone", r.client.phone.drop(1)).appendQueryParameter("text", text).build()
        val opened = listOf("com.whatsapp.w4b", "com.whatsapp").any { app -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(app)) }.isSuccess }
        if (!opened) say(t("WhatsApp non è installato su questo telefono.", "WhatsApp is not installed on this phone."))
    }
}

@Composable
internal fun GarageScreen(close: () -> Unit) {
    val context = LocalContext.current
    var italian by remember { mutableStateOf(GarageVault.italian(context)) }
    var problem by remember { mutableStateOf<String?>(null) }
    val first = remember { runCatching { GarageVault.db(context).read() } }
    var garage by remember { mutableStateOf(first.getOrDefault(Garage())) }
    var page by remember { mutableStateOf<GaragePage>(GaragePage.Lists) }
    var tab by remember { mutableIntStateOf(0) }
    fun text(e: Throwable) = (e as? GarageRefused)?.let { if (italian) it.it else it.en } ?: if (italian) "Archivio illeggibile. Nessuna modifica." else "Storage unreadable. No changes made."
    val ui = GarageUi(context, italian, garage, { change ->
        try { garage = GarageVault.db(context).change(change); true } catch (e: GarageRefused) { problem = text(e); false }
    }, { problem = it })

    problem?.let { AlertDialog(onDismissRequest = { problem = null }, text = { Text(it) }, confirmButton = { TextButton(onClick = { problem = null }) { Text("OK") } }) }
    val now = page
    when (now) {
        GaragePage.Lists -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = close) { Text("‹ Site Pulse") }
                TextButton(onClick = { italian = !italian; GarageVault.setItalian(context, italian) }) { Text(ui.t("English", "Italiano")) }
            }
            ScreenTitle("Promemoria Officina")
            first.exceptionOrNull()?.let { BodyText(text(it), Palette.Coral); return@Column }
            GarageLists(ui, tab, { tab = it }) { page = it }
        }
        is GaragePage.Edit -> GarageForm({ page = now.car?.let(GaragePage::Car) ?: GaragePage.Lists }, ui) { EditCar(ui, now) { page = it } }
        is GaragePage.Car -> if (garage.cars.none { it.id == now.id }) LaunchedEffect(now) { page = GaragePage.Lists } else GarageForm({ page = GaragePage.Lists }, ui) { CarDetails(ui, garage.car(now.id)) { page = it } }
        is GaragePage.Book -> GarageForm({ page = GaragePage.Car(now.car) }, ui) { BookVisit(ui, now) { page = GaragePage.Car(now.car) } }
        is GaragePage.Finish -> GarageForm({ page = GaragePage.Car(now.car) }, ui) { FinishVisit(ui, now) { page = GaragePage.Car(now.car) } }
    }
}

@Composable
private fun GarageForm(back: () -> Unit, ui: GarageUi, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = back) { Text("‹ " + ui.t("Indietro", "Back")) }
        content()
    }
}

@Composable
private fun GarageLists(ui: GarageUi, tab: Int, onTab: (Int) -> Unit, open: (GaragePage) -> Unit) {
    val g = ui.garage
    var search by remember { mutableStateOf("") }
    val tabs = listOf(ui.t("Oggi", "Today"), ui.t("Clienti", "Clients"), ui.t("Agenda", "Diary"), ui.t("Incassi", "Income"))
    TabRow(selectedTabIndex = tab) { tabs.forEachIndexed { i, label -> Tab(selected = i == tab, onClick = { onTab(i) }, text = { Text(label) }) } }
    key(tab) {
        LazyColumn(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            when (tab) {
                0 -> {
                    val reminders = g.reminders(ui.today); val diary = g.diary()
                    val late = diary.filter { it.until < LocalDateTime.now() }; val todays = diary.filter { it.starts.startsWith("${ui.today}") } - late.toSet()
                    item {
                        PanelTitle("${reminders.count { it.state == ReminderState.OVERDUE || it.state == ReminderState.SOON }} " + ui.t("promemoria da inviare", "reminders to send"))
                        Button(onClick = { open(GaragePage.Edit(null, null)) }) { Text(ui.t("+ Nuova auto", "+ New car")) }
                        Caption(ui.t("Cifrato su questo telefono. Salva un backup da Altro > Backup.", "Encrypted on this phone. Save a backup under More > Backup."))
                    }
                    if (todays.isNotEmpty()) item { PanelTitle(ui.t("Appuntamenti di oggi", "Appointments today") + " · ${todays.size}") }
                    items(todays, key = { it.id }) { VisitPanel(ui, it, open) }
                    if (late.isNotEmpty()) item { PanelTitle(ui.t("Da chiudere", "To close") + " · ${late.size}") }
                    items(late, key = { it.id }) { VisitPanel(ui, it, open) }
                    reminders.filter { it.state != ReminderState.LATER && it.state != ReminderState.BOOKED }.groupBy { it.state }.toSortedMap().forEach { (state, rows) ->
                        item { PanelTitle(ui.state(state) + " · ${rows.size}") }
                        items(rows, key = { it.car.id + it.work }) { r ->
                            Panel(onClick = { open(GaragePage.Car(r.car.id)) }) { Caption(ui.name(r.work) + " • " + ui.day("${r.due}")); PanelTitle(r.client.name); BodyText(ui.title(r.car)) }
                        }
                    }
                    if (g.cars.isEmpty()) item { BodyText(ui.t("Aggiungi la prima auto con il cliente e le scadenze.", "Add the first car with its customer and due dates.")) }
                }
                1 -> {
                    item {
                        Button(onClick = { open(GaragePage.Edit(null, null)) }) { Text(ui.t("+ Nuova auto", "+ New car")) }
                        GarageField(ui.t("Cerca nome, targa, modello o telefono", "Search name, plate, model or phone"), search) { search = it }
                        Caption(ui.t("${g.clients.size} clienti, ${g.cars.size} auto", "${g.clients.size} customers, ${g.cars.size} cars"))
                    }
                    val found = g.find(search)
                    if (found.isEmpty()) item { BodyText(ui.t("Nessuna voce", "No entries")) }
                    items(found, key = { it.id }) { a -> Panel(onClick = { open(GaragePage.Car(a.id)) }) { PanelTitle(g.owner(a).name); BodyText(ui.title(a)) } }
                }
                2 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(enabled = g.bays > 1, onClick = { ui.save { it.withBays(it.bays - 1) } }) { Text("−") }
                            Column(Modifier.weight(1f)) { PanelTitle(ui.t("Posti di lavoro: ${g.bays}", "Work bays: ${g.bays}")); Caption(ui.t("Quante auto insieme", "How many cars at the same time")) }
                            OutlinedButton(enabled = g.bays < 20, onClick = { ui.save { it.withBays(it.bays + 1) } }) { Text("+") }
                        }
                    }
                    val days = g.diary().groupBy { it.starts.take(10) }
                    if (days.isEmpty()) item { BodyText(ui.t("Nessun appuntamento. Aprine uno dalla pagina di un'auto.", "No appointments. Make one from the page of a car.")) }
                    days.forEach { (day, rows) -> item { PanelTitle(ui.day(day)) }; items(rows, key = { it.id }) { VisitPanel(ui, it, open) } }
                }
                else -> {
                    item {
                        Panel {
                            Caption(ui.t("Questo mese", "This month")); ScreenTitle(Garage.euro(g.income("${ui.today}".take(7))))
                            BodyText(ui.t("Quest'anno", "This year") + " • " + Garage.euro(g.income("${ui.today.year}")))
                            BodyText(ui.t("Totale", "All time") + " • " + Garage.euro(g.income()))
                        }
                        Caption(ui.t("Importi inseriti da te. Non sono fatture né scontrini.", "Amounts entered by you. These are not invoices or receipts."))
                    }
                    items(g.visits.filter { it.status == VisitStatus.DONE }.sortedByDescending { it.doneOn }, key = { it.id }) { v ->
                        Panel(onClick = { open(GaragePage.Car(v.carId)) }) { Caption(ui.day(v.doneOn) + " • " + ui.name(v.work)); PanelTitle(Garage.euro(v.paid)); BodyText(g.owner(g.car(v.carId)).name + " • " + ui.title(g.car(v.carId))) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitPanel(ui: GarageUi, v: GarageVisit, open: (GaragePage) -> Unit) {
    val a = ui.garage.car(v.carId)
    Panel(onClick = { open(GaragePage.Car(a.id)) }) { Caption("${ui.moment(v.starts)} – ${v.until.toLocalTime()} • ${ui.name(v.work)}"); PanelTitle(ui.garage.owner(a).name); BodyText(ui.title(a)) }
}

@Composable
private fun CarDetails(ui: GarageUi, a: GarageCar, open: (GaragePage) -> Unit) {
    val g = ui.garage; val c = g.owner(a)
    var delete by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf<GarageVisit?>(null) }
    var correct by remember { mutableStateOf<GarageVisit?>(null) }
    ScreenTitle(a.plate)
    Panel {
        PanelTitle(c.name); if (a.model.isNotEmpty()) BodyText(a.model)
        if (a.km > 0) BodyText("${a.km} km"); if (c.phone.isNotEmpty()) BodyText(c.phone)
        Caption(if (!c.consent) ui.t("Nessun consenso ai promemoria", "No consent to reminders") else if (c.consentOn.isEmpty()) ui.t("Consenso presente, data non registrata", "Consent given, date not recorded") else ui.t("Consenso dal", "Consent since") + " " + ui.day(c.consentOn))
        if (c.note.isNotEmpty()) Caption(c.note)
        OutlinedButton(onClick = { open(GaragePage.Edit(a.id, c.id)) }) { Text(ui.t("Modifica", "Edit")) }
    }
    g.reminders(ui.today).filter { it.car.id == a.id }.forEach { r ->
        Panel {
            PanelTitle(ui.name(r.work) + " • " + ui.day("${r.due}"))
            BodyText(ui.state(r.state), if (r.state == ReminderState.OVERDUE) Palette.Coral else Palette.Body)
            if (r.state != ReminderState.BOOKED) {
                if (r.client.consent) {
                    OutlinedButton(onClick = { ui.whatsApp(r) }) { Text(ui.t("Bozza WhatsApp", "WhatsApp draft") + " – " + ui.name(r.work)) }
                    SwitchRow(ui.t("Messaggio inviato", "Message sent") + " – " + ui.name(r.work), a.told(r.work)) { yes -> ui.save { it.tell(a.id, r.work, yes) } }
                }
                Button(onClick = { open(GaragePage.Book(a.id, null, r.work)) }) { Text(ui.t("Prenota", "Book") + " – " + ui.name(r.work)) }
            }
        }
    }
    g.diary().filter { it.carId == a.id }.forEach { v ->
        Panel {
            Caption(ui.t("Appuntamento", "Appointment")); PanelTitle("${ui.moment(v.starts)} – ${v.until.toLocalTime()}"); BodyText(ui.name(v.work)); if (v.note.isNotEmpty()) Caption(v.note)
            Button(onClick = { open(GaragePage.Finish(a.id, v.id)) }) { Text(ui.t("Lavoro completato", "Complete job")) }
            Row { TextButton(onClick = { open(GaragePage.Book(a.id, v.id, v.work)) }) { Text(ui.t("Sposta", "Move")) }; TextButton(onClick = { cancel = v }) { Text(ui.t("Annulla appuntamento", "Cancel booking")) } }
        }
    }
    OutlinedButton(onClick = { open(GaragePage.Book(a.id, null, GarageWork.REPAIR)) }) { Text(ui.t("Nuovo appuntamento", "New appointment")) }
    OutlinedButton(onClick = { open(GaragePage.Finish(a.id, null)) }) { Text(ui.t("Lavoro senza appuntamento", "Job without appointment")) }
    OutlinedButton(onClick = { open(GaragePage.Edit(null, c.id)) }) { Text(ui.t("Altra auto di questo cliente", "Another car of this customer")) }
    PanelTitle(ui.t("Storico", "History"))
    val history = g.history(a.id)
    if (history.isEmpty()) Caption(ui.t("Ancora nessun lavoro", "No jobs yet"))
    history.forEach { v ->
        Panel {
            if (v.status == VisitStatus.CANCELLED) Caption(ui.moment(v.starts) + " • " + ui.name(v.work) + " • " + ui.t("annullato", "cancelled"))
            else {
                Caption(ui.day(v.doneOn) + if (v.km > 0) " • ${v.km} km" else ""); PanelTitle(ui.name(v.work) + " • " + Garage.euro(v.paid)); if (v.note.isNotEmpty()) BodyText(v.note)
                TextButton(onClick = { correct = v }) { Text(ui.t("Correggi importo", "Correct amount")) }
            }
        }
    }
    TextButton(onClick = { delete = true }) { Text(ui.t("Elimina auto", "Delete car"), color = Palette.Coral) }
    val no = ui.t("No", "No")
    if (delete) AlertDialog(onDismissRequest = { delete = false }, title = { Text(ui.t("Eliminare ${a.plate}?", "Delete ${a.plate}?")) },
        text = { Text(ui.t("Si eliminano anche appuntamenti, storico e incassi di questa auto. Se il cliente non ha altre auto, si elimina anche il cliente.", "The appointments, history and income of this car are deleted too. If the customer has no other car, the customer is deleted as well.")) },
        confirmButton = { TextButton(onClick = { delete = false; ui.save { it.deleteCar(a.id) } }) { Text(ui.t("Sì, elimina", "Yes, delete")) } }, dismissButton = { TextButton(onClick = { delete = false }) { Text(no) } })
    cancel?.let { v -> AlertDialog(onDismissRequest = { cancel = null }, title = { Text(ui.t("Annullare l'appuntamento?", "Cancel the appointment?")) }, text = { Text(ui.t("Il cliente non viene avvisato dall'app.", "The app does not inform the customer.")) },
        confirmButton = { TextButton(onClick = { cancel = null; ui.save { it.cancel(v.id) } }) { Text(ui.t("Sì, annulla", "Yes, cancel")) } }, dismissButton = { TextButton(onClick = { cancel = null }) { Text(no) } }) }
    correct?.let { v ->
        var amount by remember(v) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { correct = null }, title = { Text(ui.t("Correggi importo", "Correct amount")) }, text = { GarageField(ui.t("Incassato (€)", "Received (€)"), amount, KeyboardType.Decimal) { amount = it } },
            confirmButton = { TextButton(onClick = { if (ui.save { it.correct(v.id, amount) }) correct = null }) { Text(ui.t("Salva", "Save")) } }, dismissButton = { TextButton(onClick = { correct = null }) { Text(ui.t("Chiudi", "Close")) } })
    }
}

@Composable
private fun EditCar(ui: GarageUi, page: GaragePage.Edit, open: (GaragePage) -> Unit) {
    val g = ui.garage
    var c by remember { mutableStateOf(page.client?.let(g::client) ?: GarageClient(Garage.newId(), "")) }
    var a by remember { mutableStateOf(page.car?.let(g::car) ?: GarageCar(Garage.newId(), c.id, "")) }
    var km by remember { mutableStateOf(if (a.km > 0) "${a.km}" else "") }
    ScreenTitle(if (page.car == null) ui.t("Nuova auto", "New car") else a.plate)
    GarageField(ui.t("Cliente", "Customer"), c.name) { c = c.copy(name = it, consent = false) }
    // A new name or number may be another person, who has to agree again.
    GarageField(ui.t("Telefono, per esempio +39…", "Phone, such as +39…"), c.phone, KeyboardType.Phone) { c = c.copy(phone = it, consent = false) }
    SwitchRow(ui.t("Il cliente accetta promemoria WhatsApp", "Customer agrees to WhatsApp reminders"), c.consent) { c = c.copy(consent = it) }
    GarageField(ui.t("Nota sul cliente", "Note about the customer"), c.note) { c = c.copy(note = it) }
    if (page.client != null && g.cars.count { it.clientId == page.client } > (if (page.car == null) 0 else 1)) Caption(ui.t("I dati del cliente valgono per tutte le sue auto.", "The customer's details apply to all of their cars."))
    GarageField(ui.t("Targa", "Number plate"), a.plate) { a = a.copy(plate = it) }
    GarageField(ui.t("Marca e modello", "Make and model"), a.model) { a = a.copy(model = it) }
    GarageField(ui.t("Chilometri", "Kilometres"), km, KeyboardType.Number) { km = it.filter(Char::isDigit).take(7) }
    DateField(ui, ui.t("Scadenza tagliando", "Service due"), a.serviceDue) { a = a.copy(serviceDue = it) }
    DateField(ui, ui.t("Scadenza revisione", "Inspection due"), a.inspectionDue) { a = a.copy(inspectionDue = it) }
    Button(onClick = { if (ui.save { it.saveCar(c, a.copy(km = km.toLongOrNull() ?: 0), ui.today) }) open(GaragePage.Car(a.id)) }) { Text(ui.t("Salva", "Save")) }
}

@Composable
private fun WorkChoice(ui: GarageUi, work: GarageWork, onChange: (GarageWork) -> Unit) = Column { GarageWork.entries.forEach { w -> ChoiceRow(ui.name(w), w == work) { onChange(w) } } }

@Composable
private fun BookVisit(ui: GarageUi, page: GaragePage.Book, done: () -> Unit) {
    val old = remember { page.visit?.let(ui.garage::visit) }
    val id = remember { old?.id ?: Garage.newId() }
    var work by remember { mutableStateOf(page.work) }
    var slot by remember { mutableStateOf(old?.starts?.replace('T', ' ').orEmpty()) }
    var minutes by remember { mutableStateOf("${old?.minutes ?: 60}") }
    var note by remember { mutableStateOf(old?.note.orEmpty()) }
    ScreenTitle(ui.t("Appuntamento", "Appointment")); BodyText(ui.title(ui.garage.car(page.car)))
    if (old == null) WorkChoice(ui, work) { work = it }
    GarageField(ui.t("Data e ora", "Date and time") + " • AAAA-MM-GG HH:MM", slot) { slot = it }
    TextButton(onClick = { ui.pickDate(slot) { d -> TimePickerDialog(ui.context, { _, h, m -> slot = d.atTime(h, m).toString().replace('T', ' ') }, 9, 0, true).show() } }) { Text(ui.t("Scegli data e ora", "Choose date and time")) }
    GarageField(ui.t("Durata in minuti", "Duration in minutes"), minutes, KeyboardType.Number) { minutes = it }
    GarageField(ui.t("Nota sul lavoro", "Note about the job"), note) { note = it }
    Button(onClick = { if (ui.save { it.book(GarageVisit(id, page.car, work, slot.trim().replace(' ', 'T'), minutes.toIntOrNull() ?: 0, note), LocalDateTime.now()) }) done() }) { Text(ui.t("Salva appuntamento", "Save appointment")) }
}

@Composable
private fun FinishVisit(ui: GarageUi, page: GaragePage.Finish, done: () -> Unit) {
    val visit = remember { page.visit?.let(ui.garage::visit) }
    val car = ui.garage.car(page.car)
    var work by remember { mutableStateOf(visit?.work ?: GarageWork.REPAIR) }
    var amount by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(visit?.note.orEmpty()) }
    var next by remember { mutableStateOf(Garage.next(work, ui.today)) }
    ScreenTitle(ui.t("Lavoro completato", "Complete job")); BodyText(ui.title(car))
    if (visit == null) WorkChoice(ui, work) { work = it; next = Garage.next(it, ui.today) } else PanelTitle(ui.name(work))
    GarageField(ui.t("Incassato (€)", "Received (€)"), amount, KeyboardType.Decimal) { amount = it }
    GarageField(ui.t("Chilometri oggi", "Kilometres today") + if (car.km > 0) " (${ui.t("prima", "before")} ${car.km})" else "", km, KeyboardType.Number) { km = it.filter(Char::isDigit).take(7) }
    GarageField(ui.t("Cosa è stato fatto", "What was done"), note) { note = it }
    if (work != GarageWork.REPAIR) {
        DateField(ui, ui.t("Prossima scadenza", "Next due date"), next) { next = it }
        Caption(ui.t("Proposta: dopo ${work.months} mesi. Controlla la data giusta per questa auto.", "Suggested: after ${work.months} months. Check the right date for this car."))
    }
    Button(onClick = {
        val saved = ui.save { g ->
            if (visit != null) g.finish(visit.id, amount, km.toLongOrNull(), note, next, ui.today)
            else g.walkIn(GarageVisit(Garage.newId(), car.id, work, "", note = note), amount, km.toLongOrNull(), next, LocalDateTime.now())
        }
        if (saved) done()
    }) { Text(ui.t("Salva lavoro", "Save job")) }
}

@Composable
private fun DateField(ui: GarageUi, title: String, value: String, change: (String) -> Unit) {
    GarageField("$title • " + ui.t("AAAA-MM-GG", "YYYY-MM-DD"), value) { change(it.trim()) }
    TextButton(onClick = { ui.pickDate(value) { change("$it") } }) { Text(ui.t("Scegli data", "Choose date") + " – " + title) }
}

@Composable
private fun GarageField(title: String, value: String, keys: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
    OutlinedTextField(value, onValueChange = { change(it.take(120)) }, label = { Text(title) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keys))
}
