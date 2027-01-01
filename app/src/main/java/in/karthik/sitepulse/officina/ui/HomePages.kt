package `in`.karthik.sitepulse.officina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.officina.*
import `in`.karthik.sitepulse.officina.Retention
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

@Composable
fun JobTile(d: Desk, j: Job, day: Boolean = true) {
    val g = d.garage; val a = g.car(j.carId); val due = g.due(j)
    Tile(onClick = { d.go("job/${j.id}") }, edge = stageColor(j.stage)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (day) Texts.moment(j.starts) else "${j.from.toLocalTime()}–${j.until.toLocalTime()}", Modifier.weight(1f), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (j.urgent) { Chip(d.t("Urgente", "Urgent"), bad, Icons.Filled.PriorityHigh); Spacer(Modifier.width(6.dp)) }
            Chip(j.stage.name(d.italian), stageColor(j.stage), stageIcon(j.stage))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { PlateTag(a.plate); Strong(g.owner(a).name) }
        Small(listOf(j.work.name(d.italian), a.name, g.mechanic(j.mechanic)).filter { it.isNotEmpty() }.joinToString(" • "))
        if (due > 0) Body(d.t("Da pagare ", "To pay ") + d.euro(due), bad)
    }
}

@Composable
fun ReminderTile(d: Desk, r: Reminder) = Tile(onClick = { d.go("car/${r.car.id}") }, edge = if (r.state == ReminderState.OVERDUE) bad else warn) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(workIcon(r.work), null, tint = soft); Strong(r.work.name(d.italian), Modifier.weight(1f)); Text(listOf(if (r.due.date.isEmpty()) "" else Texts.day(r.due.date), if (r.due.km == 0L) "" else "${r.due.km} km").filter { it.isNotEmpty() }.joinToString(" / "), fontFamily = Narrow, fontWeight = FontWeight.Bold) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { PlateTag(r.car.plate); Body(r.client.name, modifier = Modifier.weight(1f)); Small(r.state.name(d.italian)) }
}

@Composable
fun HomePage(d: Desk) {
    val g = d.garage; val it = d.italian; val jobs = g.jobsOn(d.today); val inside = g.jobs.filter { j -> j.stage.inside }; val late = g.overdue(d.today); val soon = g.upcoming(d.today); val unpaid = g.unpaid(); val cap = g.capacity(d.today); val ideas = Retention.ideas(g, d.now)
    val day = "${d.today}"; val months = remember(g) { g.months(YearMonth.from(d.today), 6) }
    Sheet {
        if (g.clients.isEmpty()) item {
            Tile { Head(d.t("Benvenuto in Officina", "Welcome to Officina")); Body(d.t("Aggiungi il primo cliente con la sua auto, oppure prova prima l'officina demo con dati inventati.", "Add the first customer with their car, or first try the demo workshop with invented data."))
                Button({ d.go("client/new") }, Modifier.fillMaxWidth()) { Text(d.t("Aggiungi un cliente", "Add a customer")) }; OutlinedButton({ d.go("demo") }, Modifier.fillMaxWidth()) { Text(d.t("Prova l'officina demo", "Try the demo workshop")) }; TextButton({ d.go("settings") }) { Text(d.t("Inserisci i dati dell'officina", "Enter the workshop details")) } }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary), onClick = { d.go("money") }) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(d.t("Incassato oggi", "Received today"), fontSize = 14.sp); Text(d.euro(g.income(day)), style = MaterialTheme.typography.displaySmall, maxLines = 1)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Column { Text(d.t("Questo mese", "This month"), fontSize = 13.sp); Text(d.euro(g.income(day.take(7))), fontWeight = FontWeight.Bold) }; Column(horizontalAlignment = Alignment.End) { Text(d.t("Quest'anno", "This year"), fontSize = 13.sp); Text(d.euro(g.income(day.take(4))), fontWeight = FontWeight.Bold) } }
                }
            }
        }
        val cells = listOf<@Composable (Modifier) -> Unit>(
            { m -> Stat(Icons.Filled.Event, "${jobs.size}", d.t("Appuntamenti oggi", "Appointments today"), stageColor(Stage.BOOKED), m) { d.start("calendar") } }, { m -> Stat(Icons.Filled.CarRepair, "${inside.size}", d.t("Auto in officina", "Cars in the workshop"), stageColor(Stage.REPAIRING), m) { d.start("board") } },
            { m -> Stat(Icons.Filled.Warning, "${late.size}", d.t("Scadenze passate", "Overdue"), bad, m) { d.go("dues/late") } }, { m -> Stat(Icons.Filled.Schedule, "${soon.size}", d.t("In scadenza", "Coming up"), warn, m) { d.go("dues/soon") } },
            { m -> Stat(Icons.Filled.Paid, d.euro(unpaid.sumOf(g::due)), d.t("Da incassare (${unpaid.size})", "Unpaid (${unpaid.size})"), if (unpaid.isEmpty()) good else bad, m) { d.go("unpaid") } }, { m -> Stat(Icons.Filled.HourglassTop, "${g.pendingReplies(d.today)}", d.t("In attesa di risposta", "Awaiting a reply"), warn, m) { d.go("ideas") } },
            { m -> Stat(Icons.Filled.Garage, if (cap.open == 0) d.t("Chiuso", "Closed") else "${cap.free / 60} h ${cap.free % 60}", d.t("Tempo libero oggi", "Free time today"), good, m) { d.go("book/new") } }, { m -> Stat(Icons.Filled.Favorite, "${g.returning()}", d.t("Clienti tornati", "Returning customers"), good, m) { d.start("clients") } })
        cells.chunked(2).forEach { row -> item { Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { c -> c(Modifier.weight(1f).fillMaxHeight()) } } } }
        if (jobs.isNotEmpty()) { item { Head(d.t("Programma di oggi", "Today's schedule"), action = d.t("Agenda", "Calendar")) { d.start("calendar") } }; items(jobs.take(6), key = { j -> j.id }) { j -> JobTile(d, j, false) } }
        if (ideas.isNotEmpty()) { item { Head(d.t("Da fare", "To do"), action = d.t("Tutti (${ideas.size})", "All (${ideas.size})")) { d.go("ideas") } }; items(ideas.take(3), key = { i -> i.key }) { i -> IdeaTile(d, i) } }
        if (months.any { m -> m.income != 0L || m.spent != 0L }) item { Tile(onClick = { d.go("money") }) { Strong(d.t("Ultimi 6 mesi", "Last 6 months")); Bars(months.map { m -> Triple(Texts.month(m.month.monthValue, it).take(3), m.income, m.spent) }, d.t("Incassi", "Income"), d.t("Spese", "Costs")) { d.go("money") } } }
        val low = g.low(); if (low.isNotEmpty()) item { Tile(onClick = { d.go("stock") }, edge = warn) { Strong(d.t("${low.size} ricambi da riordinare", "${low.size} parts to reorder")); Small(low.take(4).joinToString { p -> p.name }) } }
    }
}

@Composable
fun MorePage(d: Desk) = Sheet {
    val g = d.garage
    val rows = listOf(listOf("docs", d.t("Preventivi e documenti", "Quotations and documents"), d.t("${g.docs.count { it.kind == DocKind.QUOTE && it.state == DocState.OPEN }} preventivi aperti", "${g.docs.count { it.kind == DocKind.QUOTE && it.state == DocState.OPEN }} open quotations")) to Icons.Filled.Description, listOf("money", d.t("Conti", "Finances"), d.t("Incassi, spese e margine", "Income, costs and margin")) to Icons.Filled.BarChart,
        listOf("stock", d.t("Magazzino", "Parts"), d.t("${g.parts.size} ricambi, ordini e fornitori", "${g.parts.size} parts, orders and suppliers")) to Icons.Filled.Inventory2, listOf("ideas", d.t("Clienti da seguire", "Customers to follow up"), d.t("Scadenze, preventivi fermi, clienti assenti", "Due dates, open quotations, absent customers")) to Icons.Filled.Campaign,
        listOf("waiting", d.t("Lista d'attesa", "Waiting list"), d.t("${g.waiting.size} auto", "${g.waiting.size} cars")) to Icons.Filled.HourglassTop, listOf("assistant", d.t("Assistente", "Assistant"), d.t("Chiedi a voce o per iscritto", "Ask by voice or in writing")) to Icons.Filled.Mic,
        listOf("templates", d.t("Testi dei messaggi", "Message texts"), d.t("WhatsApp, da personalizzare", "WhatsApp, editable")) to Icons.Filled.Chat, listOf("settings", d.t("La mia officina", "My workshop"), d.t("Dati, orari, meccanici, IVA, logo", "Details, hours, mechanics, IVA, logo")) to Icons.Filled.Storefront,
        listOf("backup", "Backup", d.t("Salva, ripristina, importa clienti", "Save, restore, import customers")) to Icons.Filled.CloudDone, listOf("demo", d.t("Officina demo", "Demo workshop"), d.t("Dati inventati e presentazione", "Invented data and presentation")) to Icons.Filled.PlayCircle, listOf("about", d.t("Informazioni e privacy", "About and privacy"), "Powered by Eagle Innovations") to Icons.Filled.Info)
    items(rows) { (r, icon) -> Tile(onClick = { d.go(r[0]) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f)) { Strong(r[1]); Small(r[2]) }; Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = soft) } } }
}

@Composable
fun DuesPage(d: Desk, what: String) {
    var late by rememberSaveable { mutableStateOf(what != "soon") }; val list = if (late) d.garage.overdue(d.today) else d.garage.upcoming(d.today)
    Sheet { item { Choices(listOf(true, false), late, { if (it) d.t("Passate", "Overdue") else d.t("Entro 31 giorni", "Within 31 days") }) { late = it } }; if (list.isEmpty()) item { Empty(Icons.Filled.CheckCircle, d.t("Nessuna scadenza qui.", "No due dates here.")) }; items(list, key = { it.car.id + it.work }) { ReminderTile(d, it) } }
}

// ---- calendar ----

@Composable
fun CalendarPage(d: Desk) {
    var view by rememberSaveable { mutableIntStateOf(0) }; var at by rememberSaveable { mutableStateOf("${d.today}") }; var mechanic by remembered(""); val g = d.garage; val day = LocalDate.parse(at)
    fun mine(l: List<Job>) = l.filter { mechanic.isEmpty() || it.mechanic == mechanic }
    Sheet {
        item { SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { listOf(d.t("Giorno", "Day"), d.t("Settimana", "Week"), d.t("Mese", "Month")).forEachIndexed { i, n -> SegmentedButton(view == i, { view = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(n) } } } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ at = "${when (view) { 0 -> day.minusDays(1); 1 -> day.minusWeeks(1); else -> day.minusMonths(1) }}" }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, d.t("Precedente", "Previous")) }
                Text(when (view) { 0 -> Texts.long(day, d.italian); 1 -> day.minusDays(day.dayOfWeek.value - 1L).let { "${Texts.day("$it").take(5)} – ${Texts.day("${it.plusDays(6)}").take(5)}" }; else -> "${Texts.month(day.monthValue, d.italian)} ${day.year}" }.replaceFirstChar { it.uppercase() }, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                IconButton({ at = "${when (view) { 0 -> day.plusDays(1); 1 -> day.plusWeeks(1); else -> day.plusMonths(1) }}" }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, d.t("Successivo", "Next")) }
                TextButton({ at = "${d.today}" }) { Text(d.t("Oggi", "Today")) }
            }
        }
        if (g.settings.mechanics.any { it.active }) item { Choices(listOf("") + g.settings.mechanics.filter { it.active }.map { it.id }, mechanic, { if (it.isEmpty()) d.t("Tutti", "All") else g.mechanic(it) }) { mechanic = it } }
        when (view) {
            0 -> {
                item { Load(d, day) }; val list = mine(g.jobsOn(day)); if (list.isEmpty()) item { Empty(Icons.Filled.EventAvailable, if (g.hours(day) == null) d.t("L'officina è chiusa.", "The workshop is closed.") else d.t("Nessun appuntamento.", "No appointments."), if (day >= d.today) d.t("Prenota", "Book") else null) { d.go("book/new///${day}T09:00") } }
                items(list, key = { it.id }) { JobTile(d, it, false) }
            }
            1 -> (0L..6L).map { day.minusDays(day.dayOfWeek.value - 1L).plusDays(it) }.forEach { x ->
                item(key = "$x") { Tile(onClick = { at = "$x"; view = 0 }, edge = if (x == d.today) MaterialTheme.colorScheme.primary else null) {
                    Strong(Texts.long(x, d.italian).replaceFirstChar { it.uppercase() }); Load(d, x)
                    mine(g.jobsOn(x)).forEach { j -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(10.dp).clip(CircleShape).background(stageColor(j.stage))); Text("${j.from.toLocalTime()}", fontFamily = Narrow, fontWeight = FontWeight.Bold); Body("${g.owner(j).name} • ${j.work.name(d.italian)}", modifier = Modifier.weight(1f)) } }
                } }
            }
            else -> {
                item { Row { (1..7).forEach { n -> Text(Texts.weekday(LocalDate.of(2027, 1, 3).plusDays(n.toLong()), d.italian).take(3), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = soft) } } }
                val first = day.withDayOfMonth(1); val from = first.minusDays(first.dayOfWeek.value - 1L)
                (0 until 6).map { w -> (0 until 7).map { from.plusDays(w * 7L + it) } }.filter { w -> w.any { it.month == day.month } }.forEach { week ->
                    item(key = "${week[0]}") { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { week.forEach { x ->
                        val list = mine(g.jobsOn(x)); val inMonth = x.month == day.month
                        Column(Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(10.dp)).background(if (x == d.today) MaterialTheme.colorScheme.primaryContainer else if (inMonth) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent).clickable { at = "$x"; view = 0 }.semantics { contentDescription = "${Texts.long(x, d.italian)}, ${list.size}" }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${x.dayOfMonth}", fontWeight = if (x == d.today) FontWeight.Bold else FontWeight.Normal, color = if (inMonth) MaterialTheme.colorScheme.onSurface else soft)
                            if (list.isNotEmpty()) { Text("${list.size}", fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary); Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { list.take(4).forEach { Box(Modifier.size(6.dp).clip(CircleShape).background(stageColor(it.stage))) } } }
                        }
                    } } }
                }
            }
        }
        if (g.waiting.isNotEmpty()) item { Tile(onClick = { d.go("waiting") }, edge = warn) { Strong(d.t("Lista d'attesa: ${g.waiting.size}", "Waiting list: ${g.waiting.size}")) } }
    }
}

@Composable
private fun Load(d: Desk, day: LocalDate) { val c = d.garage.capacity(day); if (c.open > 0) { LinearProgressIndicator({ (c.booked.toFloat() / c.open).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = if (c.booked >= c.open) bad else MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant); Small(d.t("Occupato ${c.booked / 60} h ${c.booked % 60} su ${c.open / 60} h", "Booked ${c.booked / 60} h ${c.booked % 60} of ${c.open / 60} h")) } else Small(d.t("Chiuso", "Closed")) }

/** Chooses a car by typing a name or plate. */
@Composable
fun CarPicker(d: Desk, selected: String, pick: (String) -> Unit) {
    val g = d.garage; var words by remembered(""); val a = g.cars.firstOrNull { it.id == selected }
    if (a != null) Tile(onClick = { pick("") }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PlateTag(a.plate); Column(Modifier.weight(1f)) { Strong(g.owner(a).name); Small(a.name) }; Small(d.t("Cambia", "Change"), MaterialTheme.colorScheme.primary) } }
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(d.t("Cliente o targa", "Customer or plate"), words, trailing = { Icon(Icons.Filled.Search, null) }) { words = it }
        g.find(words).flatMap { c -> g.carsOf(c.id).filter { Texts.plate(words).let { w -> w.length < 2 || !words.any(Char::isDigit) || it.plate.contains(w) } }.map { c to it } }.take(if (words.isBlank()) 4 else 8).forEach { (c, x) -> Tile(onClick = { pick(x.id) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PlateTag(x.plate); Column { Strong(c.name); Small(x.name) } } } }
        TextButton({ d.go("client/new") }) { Text(d.t("+ Nuovo cliente", "+ New customer")) }
    }
}

@Composable
fun BookForm(d: Desk, old: Job?, carId: String, workName: String, starts: String) {
    val g = d.garage; val id = rememberSaveable { old?.id ?: Texts.id() }; var car by remembered(old?.carId ?: carId); var work by rememberSaveable { mutableStateOf(old?.work ?: Work.entries.firstOrNull { it.name == workName } ?: Work.SERVICE) }
    var day by remembered((old?.starts ?: starts).takeIf { it.isNotEmpty() }?.let(Texts::day).orEmpty()); var time by remembered((old?.starts ?: starts).drop(11).take(5)); var minutes by remembered("${old?.minutes ?: work.minutes}"); var mechanic by remembered(old?.mechanic.orEmpty()); var issue by remembered(old?.issue.orEmpty()); var urgent by rememberedFlag(old?.urgent ?: false)
    Sheet {
        item { if (old == null) CarPicker(d, car) { car = it } else JobTile(d, old) }
        if (old == null) item { Strong(d.t("Lavoro", "Work")); Choices(Work.entries.filter { it.bookable }, work, { it.name(d.italian) }, icon = ::workIcon) { work = it; minutes = "${it.minutes}" } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { DateField(d.t("Giorno", "Day"), day, Modifier.weight(1.3f)) { day = it }; TimeField(d.t("Ora", "Time"), time, Modifier.weight(1f)) { time = it } } }
        val m = minutes.toIntOrNull() ?: 0
        if (car.isNotEmpty() && m in 15..600) item {
            val from = Texts.typed(day)?.let(Texts::date)?.atStartOfDay()?.let { maxOf(it, d.now) } ?: d.now; val free = remember(car, m, mechanic, day, g) { g.slots(car, m, mechanic, from) }
            Small(d.t("Primi orari liberi", "First free times")); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { free.forEach { s -> AssistChip({ day = Texts.day("$s"); time = "${s.toLocalTime()}" }, { Text(Texts.moment("$s").let { it.take(5) + it.drop(10) }) }) } }
        }
        item { Field(d.t("Durata in minuti", "Duration in minutes"), minutes, keys = KeyboardType.Number, max = 3) { minutes = it.filter(Char::isDigit) } }
        val ms = g.settings.mechanics.filter { it.active }; if (ms.isNotEmpty()) item { Strong(d.t("Meccanico", "Mechanic")); Choices(listOf("") + ms.map { it.id }, mechanic, { if (it.isEmpty()) d.t("Da assegnare", "Not assigned") else g.mechanic(it) }) { mechanic = it } }
        item { Field(d.t("Problema segnalato", "Reported problem"), issue, lines = 2, max = 500) { issue = it } }
        item { Toggle(d.t("Urgenza", "Emergency"), urgent, d.t("Si può prenotare anche fuori orario o con i posti pieni.", "Can be booked outside the hours or when all bays are full.")) { urgent = it } }
        item { Button({
            if (car.isEmpty()) d.say(d.t("Scegli l'auto.", "Choose the car.")) else {
                val at = Texts.typed(day).orEmpty() + "T" + time.trim().padStart(5, '0'); val j = (old ?: Job(id, car, work, at)).copy(starts = at, minutes = m, mechanic = mechanic, issue = issue, urgent = urgent)
                if (d.save { it.book(j, LocalDateTime.now()) }) d.replace("job/$id")
            }
        }, Modifier.fillMaxWidth()) { Text(d.t("Salva appuntamento", "Save appointment")) } }
        if (old == null && car.isNotEmpty()) item { TextButton({ if (d.save { it.wait(Waiting(Texts.id(), car, work, issue, "${d.today}", urgent)) }) d.replace("waiting") }) { Text(d.t("Nessun orario va bene? Metti in lista d'attesa", "No time fits? Put on the waiting list")) } }
    }
}

@Composable
fun WalkInForm(d: Desk, carId: String) {
    val id = rememberSaveable { Texts.id() }; var car by remembered(carId); var work by rememberSaveable { mutableStateOf(Work.REPAIR) }; var issue by remembered(""); var mechanic by remembered("")
    Sheet {
        item { CarPicker(d, car) { car = it } }; item { Choices(Work.entries.filter { it.bookable }, work, { it.name(d.italian) }, icon = ::workIcon) { work = it } }
        val ms = d.garage.settings.mechanics.filter { it.active }; if (ms.isNotEmpty()) item { Strong(d.t("Meccanico", "Mechanic")); Choices(listOf("") + ms.map { it.id }, mechanic, { if (it.isEmpty()) d.t("Da assegnare", "Not assigned") else d.garage.mechanic(it) }) { mechanic = it } }
        item { Field(d.t("Problema segnalato", "Reported problem"), issue, lines = 2, max = 500) { issue = it } }
        item { Button({ if (car.isEmpty()) d.say(d.t("Scegli l'auto.", "Choose the car.")) else if (d.save { it.walkIn(Job(id, car, work, "", work.minutes.coerceAtLeast(15), issue = issue, mechanic = mechanic), LocalDateTime.now()) }) d.replace("job/$id") }, Modifier.fillMaxWidth()) { Text(d.t("Apri scheda lavoro", "Open job card")) } }
    }
}

@Composable
fun WaitingPage(d: Desk) = Sheet {
    val g = d.garage; val list = g.waitingInOrder(); if (list.isEmpty()) item { Empty(Icons.Filled.HourglassEmpty, d.t("Nessuno aspetta un posto.", "Nobody is waiting for a place."), d.t("Nuovo appuntamento", "New appointment")) { d.go("book/new") } }
    items(list, key = { it.id }) { w -> val a = g.car(w.carId)
        Tile(edge = if (w.urgent) bad else warn) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { PlateTag(a.plate); Strong(g.owner(a).name, Modifier.weight(1f)); if (w.urgent) Chip(d.t("Urgente", "Urgent"), bad) }
            Small("${w.work.name(d.italian)} • ${d.t("dal", "since")} ${Texts.day(w.since)}"); if (w.note.isNotEmpty()) Body(w.note)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ d.go("book/new/${w.carId}/${w.work}") }) { Text(d.t("Prenota", "Book")) }; TextButton({ d.save { it.unwait(w.id) } }) { Text(d.t("Togli", "Remove")) } }
        }
    }
}
