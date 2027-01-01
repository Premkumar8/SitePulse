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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.officina.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private val LANES = listOf(Stage.ARRIVED, Stage.INSPECTION, Stage.APPROVAL, Stage.REPAIRING, Stage.READY, Stage.DELIVERED)

/** The workshop floor: every open job, in the order of the work. */
@Composable
fun BoardPage(d: Desk) {
    val g = d.garage; var lane by rememberSaveable { mutableStateOf<Stage?>(null) }; val open = g.jobs.filter { it.stage in LANES }.sortedBy { it.starts }; val next = g.jobsOn(d.today).filter { it.stage == Stage.BOOKED }
    Sheet {
        item { Choices(listOf<Stage?>(null) + LANES, lane, { s -> if (s == null) d.t("Tutti (${open.size})", "All (${open.size})") else "${s.name(d.italian)} (${open.count { it.stage == s }})" }) { lane = it } }
        if (lane == null && next.isNotEmpty()) { item { Head(d.t("In arrivo oggi", "Expected today")) }; items(next, key = { it.id }) { JobTile(d, it, false) } }
        LANES.filter { lane == null || lane == it }.forEach { s -> val list = open.filter { it.stage == s }; if (list.isNotEmpty()) { item { Head(s.name(d.italian) + if (s == Stage.DELIVERED) d.t(" • da pagare", " • unpaid") else "") }; items(list, key = { it.id }) { JobTile(d, it) } } }
        if (open.isEmpty() && next.isEmpty()) item { Empty(Icons.Filled.Garage, d.t("L'officina è vuota.", "The workshop is empty."), d.t("Auto arrivata ora", "Car arrived now")) { d.go("walkin/new") } }
    }
}

@Composable
private fun Steps(d: Desk, j: Job) {
    // The step of today is always in view.
    val scroll = rememberScrollState(); val step = with(androidx.compose.ui.platform.LocalDensity.current) { 86.dp.toPx() }
    LaunchedEffect(j.stage) { scroll.animateScrollTo((maxOf(0, j.stage.ordinal - 1) * step).toInt()) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
    (Stage.BOOKED..Stage.PAID).let { r -> Stage.entries.filter { it in r } }.forEach { s ->
        val done = j.stage != Stage.CANCELLED && s <= j.stage; val c = if (done) stageColor(s) else MaterialTheme.colorScheme.outlineVariant
        if (s != Stage.BOOKED) Box(Modifier.width(14.dp).height(3.dp).background(c))
        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(if (s == j.stage) 36.dp else 28.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Icon(stageIcon(s), null, Modifier.size(if (s == j.stage) 20.dp else 16.dp), tint = if (done) MaterialTheme.colorScheme.background else soft) }
            Text(s.name(d.italian), fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center, color = if (s == j.stage) MaterialTheme.colorScheme.onSurface else soft, fontWeight = if (s == j.stage) FontWeight.Bold else null, maxLines = 2) }
    }
    }
}

@Composable
fun JobPage(d: Desk, j: Job) {
    val g = d.garage; val a = g.car(j.carId); val c = g.owner(a); val total = g.total(j); val due = g.due(j); val paid = g.paidSum(j.id); val invoice = g.activeInvoice(j.id)
    var cancel by remember { mutableStateOf(false) }; var approve by remember { mutableStateOf(false) }; var pay by remember { mutableStateOf<Int?>(null) }; var sign by remember { mutableStateOf(false) }; var plan by remember { mutableStateOf(false) }
    var diagnosis by rememberSaveable(j.diagnosis) { mutableStateOf(j.diagnosis) }; var notes by rememberSaveable(j.mechanicNote) { mutableStateOf(j.mechanicNote) }; var issue by rememberSaveable(j.issue) { mutableStateOf(j.issue) }
    val dirty = diagnosis.trim() != j.diagnosis || notes.trim() != j.mechanicNote || issue.trim() != j.issue
    fun keepText(): Boolean = !dirty || d.save { it.saveJob(it.job(j.id).copy(diagnosis = diagnosis, mechanicNote = notes, issue = issue), LocalDateTime.now()) }
    fun move(s: Stage) { if (keepText()) d.save { it.move(j.id, s, LocalDateTime.now()) } }
    Sheet {
        item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { PlateTag(a.plate, Modifier.clickable { d.go("car/${a.id}") }, big = true); Column(Modifier.weight(1f).clickable { d.go("client/${c.id}") }) { Strong(c.name); Small(a.name) } } }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip(j.work.name(d.italian), MaterialTheme.colorScheme.primary, workIcon(j.work)); if (j.urgent) Chip(d.t("Urgente", "Urgent"), bad); if (j.mechanic.isNotEmpty()) Chip(g.mechanic(j.mechanic), soft, Icons.Filled.Person); Chip(if (j.stage.done) d.t("Pronto il ", "Ready on ") + Texts.day(j.readyOn) else d.t("Pronto verso ", "Ready around ") + Texts.moment(j.expected), soft, Icons.Filled.Schedule) }; if (j.stage < Stage.READY) TextButton({ plan = true }) { Text(d.t("Meccanico e consegna prevista", "Mechanic and expected time")) } }
        if (j.stage == Stage.CANCELLED) item { Tile { Strong(d.t("Appuntamento annullato", "Cancelled appointment")); Small(Texts.moment(j.starts)) } } else item { Tile {
            Steps(d, j)
            val m = Modifier.fillMaxWidth()
            when (j.stage) {
                Stage.BOOKED -> { Strong(Texts.moment(j.starts) + " – ${j.until.toLocalTime()}"); Button({ move(Stage.ARRIVED) }, m) { Text(d.t("L'auto è arrivata", "The car has arrived")) }
                    OutlinedButton({ d.go("draft/${Mail.BOOKED}/${c.id}/${a.id}/${j.id}") }, m) { Text(d.t("Conferma su WhatsApp", "Confirm on WhatsApp")) }; Row { TextButton({ d.go("book/${j.id}") }) { Text(d.t("Sposta", "Move")) }; TextButton({ cancel = true }) { Text(d.t("Annulla appuntamento", "Cancel appointment"), color = bad) } } }
                Stage.ARRIVED -> Button({ move(Stage.INSPECTION) }, m) { Text(d.t("Inizia ispezione", "Start inspection")) }
                Stage.INSPECTION -> { Button({ move(Stage.APPROVAL) }, m) { Text(d.t("Chiedi approvazione", "Ask for approval")) }; OutlinedButton({ move(Stage.REPAIRING) }, m) { Text(d.t("Inizia subito la riparazione", "Start the repair right away")) } }
                Stage.APPROVAL -> { Button({ if (keepText()) approve = true }, m) { Text(d.t("Il cliente ha approvato", "The customer approved")) }; if (j.approval != null) Button({ move(Stage.REPAIRING) }, m) { Text(d.t("Inizia riparazione", "Start the repair")) }; OutlinedButton({ d.go("quote/new/${a.id}/${j.id}") }, m) { Text(d.t("Prepara preventivo", "Prepare quotation")) } }
                Stage.REPAIRING -> Button({ if (keepText()) d.go("finish/${j.id}") }, m) { Text(d.t("Lavoro finito", "Job finished")) }
                Stage.READY -> { OutlinedButton({ d.go("draft/${Mail.READY}/${c.id}/${a.id}/${j.id}") }, m) { Text(d.t("Avvisa: auto pronta", "Tell them: car ready")) }; Button({ move(Stage.DELIVERED) }, m) { Text(d.t("Consegnata al cliente", "Handed to the customer")) } }
                Stage.DELIVERED -> Body(d.t("Consegnata. Restano da pagare ${d.euro(due)}.", "Collected. ${d.euro(due)} is left to pay."), bad)
                else -> Body(d.t("Consegnata e pagata.", "Collected and paid."), good)
            }
            if (j.stage > Stage.ARRIVED && j.stage <= Stage.READY) TextButton({ move(Stage.entries[j.stage.ordinal - 1]) }) { Text(d.t("Un passo indietro", "One step back")) }
            if (j.stage.inside && j.stage < Stage.READY) TextButton({ cancel = true }) { Text(d.t("Annulla lavoro", "Cancel job"), color = bad) }
            j.approval?.let { Small(d.t("Approvato da ${it.by} il ${Texts.moment(it.at)}: ${d.euro(it.cents)}", "Approved by ${it.by} on ${Texts.moment(it.at)}: ${d.euro(it.cents)}"), good) }
        } }
        item { Head(d.t("Importi", "Amounts"), action = if (j.stage == Stage.CANCELLED || invoice != null) null else if (j.lines.isEmpty()) d.t("Aggiungi", "Add") else d.t("Modifica", "Edit")) { if (keepText()) d.go("lines/${j.id}") } }
        item { Tile {
            if (j.lines.isEmpty()) Small(d.t("Ancora nessuna voce. Aggiungi manodopera e ricambi.", "No entries yet. Add labour and parts."))
            j.lines.forEach { l -> Pair2("${Texts.amount(l.qty, d.italian)} × ${l.text}", d.euro(Money.net(l, 0))) }
            if (j.lines.isNotEmpty()) { HorizontalDivider(); if (j.discount > 0) Pair2(d.t("Sconto", "Discount"), Texts.rate(j.discount, d.italian)); Pair2(d.t("IVA", "VAT (IVA)"), if (j.lines.all { it.vat == Line.NO_VAT }) d.t("non registrata", "not recorded") else d.euro(total.vat)); Pair2(d.t("Totale", "Total"), d.euro(total.gross), true) }
            g.paymentsOf(j.id).forEach { p -> Row(Modifier.clickable { pay = g.payments.indexOf(p) }) { Pair2("${Texts.day(p.on)} • ${p.method.name(d.italian)} ${p.number}", d.euro(p.cents), color = good) } }
            if (due > 0) Pair2(d.t("Da pagare", "To pay"), d.euro(due), true, bad) else if (due < 0) Pair2(d.t("Pagato in più", "Paid too much"), d.euro(-due), true, warn)
            if (j.stage != Stage.CANCELLED && (due > 0 || !j.stage.done)) FilledTonalButton({ if (keepText()) pay = -1 }, Modifier.fillMaxWidth()) { Text(if (j.stage.done) d.t("Registra pagamento", "Record payment") else d.t("Registra acconto", "Record deposit")) }
            if (paid > 0) TextButton({ pay = -2 }) { Text(d.t("Registra rimborso", "Record refund")) }
        } }
        item { Head(d.t("Documenti", "Documents")) }
        items(g.docsOf(j.id), key = { it.id }) { DocTile(d, it) }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (j.stage < Stage.READY) AssistChip({ d.go("quote/new/${a.id}/${j.id}") }, { Text(d.t("Preventivo", "Quotation")) }, leadingIcon = { Icon(Icons.Filled.Description, null) })
            if (j.stage.done && invoice == null && total.gross > 0) AssistChip({ val id = Texts.id(); if (d.save { it.invoice(id, j.id, d.today) }) d.go("doc/$id") }, { Text(d.t("Crea pro forma", "Create pro forma")) }, leadingIcon = { Icon(Icons.Filled.ReceiptLong, null) })
            AssistChip({ if (keepText()) d.go("card/${j.id}") }, { Text(d.t("Scheda in PDF", "Job card as PDF")) }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) })
        } }
        item { Head(d.t("Scheda tecnica", "Workshop notes")) }
        item { Field(d.t("Problema segnalato", "Reported problem"), issue, lines = 2, max = 1000) { issue = it } }; item { Field(d.t("Diagnosi", "Diagnosis"), diagnosis, lines = 2, max = 2000) { diagnosis = it } }; item { Field(d.t("Note del meccanico", "Mechanic's notes"), notes, lines = 2, max = 2000) { notes = it } }
        if (dirty) item { Button({ keepText() }, Modifier.fillMaxWidth()) { Text(d.t("Salva note", "Save notes")) } }
        item { Photos(d, d.t("Foto prima", "Photos before"), j.before) { l -> d.save { it.saveJob(it.job(j.id).copy(before = l), LocalDateTime.now()) } } }; item { Photos(d, d.t("Foto dopo", "Photos after"), j.after) { l -> d.save { it.saveJob(it.job(j.id).copy(after = l), LocalDateTime.now()) } } }
        item { Head(d.t("Firma del cliente", "Customer's signature")); if (j.signature.isNotEmpty()) Photo(d.picture(j.signature), d.t("Firma", "Signature"), Modifier.width(200.dp), d.t("Non su questo telefono", "Not on this phone")) { sign = true } else OutlinedButton({ sign = true }) { Icon(Icons.Filled.Draw, null); Spacer(Modifier.width(8.dp)); Text(d.t("Fai firmare", "Let them sign")) } }
    }
    if (cancel) Ask(d.t("Annullare?", "Cancel?"), d.t("Il posto torna libero. Il cliente non viene avvisato dall'app.", "The place becomes free. The app does not inform the customer."), d.t("Sì, annulla", "Yes, cancel"), "No", true, { cancel = false }) { cancel = false; d.save { it.cancel(j.id, LocalDateTime.now()) } }
    if (approve) { var who by remembered(c.name); var how by remembered(d.t("Di persona", "In person")); Ask(d.t("Approvazione del cliente", "Customer's approval"), d.t("Importo approvato: ${d.euro(total.gross)} IVA inclusa.", "Approved amount: ${d.euro(total.gross)} including IVA."), d.t("Registra", "Record"), d.t("Chiudi", "Close"), close = { approve = false }, content = { Field(d.t("Chi ha approvato", "Who approved"), who) { who = it }; Choices(listOf(d.t("Di persona", "In person"), d.t("Telefono", "Phone"), "WhatsApp"), how, { it }) { how = it } }) { if (d.save { it.approve(j.id, who, how, LocalDateTime.now()).move(j.id, Stage.REPAIRING, LocalDateTime.now()) }) approve = false } }
    pay?.let { n -> if (n >= 0) { val p = g.payments[n]; Ask(p.number.ifEmpty { d.t("Pagamento", "Payment") }, "${Texts.day(p.on)} • ${p.method.name(d.italian)} • ${d.euro(p.cents)}", d.t("Ricevuta PDF", "Receipt PDF"), d.t("Chiudi", "Close"), close = { pay = null }) { pay = null; d.share("${p.number.replace(Regex("[ /]"), "-").ifEmpty { "Ricevuta" }}.pdf", "application/pdf", Papers.pdf { d.papers().receipt(p, it) }) } } else PayDialog(d, j, n == -2) { pay = null } }
    if (plan) { var day by remembered(Texts.day(j.expected)); var time by remembered(j.expected.drop(11).take(5)); var mechanic by remembered(j.mechanic); val ms = g.settings.mechanics.filter { it.active || it.id == j.mechanic }
        Ask(d.t("Consegna prevista", "Expected time"), "", d.t("Salva", "Save"), d.t("Chiudi", "Close"), close = { plan = false }, content = { DateField(d.t("Giorno", "Day"), day) { day = it }; TimeField(d.t("Ora", "Time"), time) { time = it }; if (ms.isNotEmpty()) Choices(listOf("") + ms.map { it.id }, mechanic, { if (it.isEmpty()) d.t("Da assegnare", "Not assigned") else g.mechanic(it) }) { mechanic = it } }) {
            val at = runCatching { LocalDateTime.parse(Texts.typed(day).orEmpty() + "T" + time.trim().padStart(5, '0')) }.getOrNull()
            if (at == null || at < j.from) d.say(d.t("Scegli un momento dopo l'arrivo.", "Choose a time after the arrival.")) else if (d.save { it.saveJob(it.job(j.id).copy(promised = "$at", mechanic = mechanic), LocalDateTime.now()) }) plan = false } }
    if (sign) AlertDialog({ sign = false }, { TextButton({ sign = false }) { Text(d.t("Chiudi", "Close")) } }, title = { Text(d.t("Firma qui", "Sign here")) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Small(d.t("${a.title}, totale ${d.euro(total.gross)}", "${a.title}, total ${d.euro(total.gross)}")); SignaturePad(d.t("Cancella", "Clear"), d.t("Salva firma", "Save signature")) { b -> d.keep(b)?.let { n -> if (d.save { it.saveJob(it.job(j.id).copy(signature = n), LocalDateTime.now()) }) sign = false } } } })
}

/** Money is recorded only after the person has seen the amount and the customer once more. */
@Composable
fun PayDialog(d: Desk, j: Job, refund: Boolean, close: () -> Unit) {
    val g = d.garage; val due = g.due(j); val id = rememberSaveable { Texts.id() }; var amount by remembered(if (refund || due <= 0) "" else Texts.field(due * 100)); var method by rememberSaveable { mutableStateOf(Method.CASH) }; var note by remembered(""); var sure by remember { mutableStateOf(false) }; val cents = Texts.cents(amount)
    val name = if (refund) d.t("Rimborso", "Refund") else if (j.stage.done) d.t("Pagamento", "Payment") else d.t("Acconto", "Deposit")
    if (!sure) Ask(name, if (due > 0) d.t("Da pagare: ${d.euro(due)}", "To pay: ${d.euro(due)}") else "", d.t("Continua", "Continue"), d.t("Chiudi", "Close"), close = close, content = { Field(d.t("Importo (€)", "Amount (€)"), amount, keys = KeyboardType.Decimal, max = 12) { amount = it }; Choices(Method.entries, method, { it.name(d.italian) }) { method = it }; Field(d.t("Nota", "Note"), note) { note = it } }) { if (cents == null || cents == 0L) d.say(d.t("Controlla l'importo, per esempio 85 o 85,50.", "Check the amount, such as 85 or 85.50.")) else sure = true }
    else Ask(d.t("Confermi?", "Confirm?"), "$name: ${d.euro(cents!!)}, ${method.name(d.italian).lowercase()}, ${g.owner(j).name}.", d.t("Sì, registra", "Yes, record"), d.t("Indietro", "Back"), close = { sure = false }) { if (d.save { it.pay(j.id, if (refund) -cents else cents, method, d.today, note, id) }) close() else sure = false }
}

@Composable
fun UnpaidPage(d: Desk) = Sheet { val g = d.garage; val list = g.unpaid(); item { Tile { Small(d.t("Totale da incassare", "Total unpaid")); Text(d.euro(list.sumOf(g::due)), style = MaterialTheme.typography.headlineMedium) } }; if (list.isEmpty()) item { Empty(Icons.Filled.CheckCircle, d.t("Tutto incassato.", "Everything is paid.")) }; items(list, key = { it.id }) { JobTile(d, it) } }

@Composable
fun FinishForm(d: Desk, j: Job) {
    val g = d.garage; val a = g.car(j.carId); var km by remembered(""); var next by remembered(if (j.work.hasDue) Texts.day(Garage.next(j.work, d.today)) else ""); var nextKm by remembered("")
    Sheet {
        item { JobTile(d, j) }; item { Field(d.t("Chilometri oggi", "Kilometres today"), km, keys = KeyboardType.Number, max = 7, help = if (a.km > 0) d.t("L'ultima volta: ${a.km} km", "Last time: ${a.km} km") else null) { km = it.filter(Char::isDigit) } }
        if (j.work.hasDue) { item { DateField(d.t("Prossima scadenza", "Next due date"), next) { next = it }; Small(d.t("Proposta dopo ${j.work.months} mesi. Controlla la data giusta per questa auto.", "Suggested after ${j.work.months} months. Check the right date for this car.")) }; if (j.work != Work.INSPECTION) item { Field(d.t("Oppure a km", "Or at km"), nextKm, keys = KeyboardType.Number, max = 7) { nextKm = it.filter(Char::isDigit) } } }
        val parts = j.lines.filter { it.partId.isNotEmpty() }
        if (parts.isNotEmpty()) item { Tile { Strong(d.t("Escono dal magazzino", "These leave the stock")); parts.forEach { l -> val left = g.stock(l.partId) - l.qty; Pair2("${Texts.amount(l.qty, d.italian)} × ${l.text}", d.t("restano ", "left ") + Texts.amount(left, d.italian), color = if (left < 0) bad else MaterialTheme.colorScheme.onSurface) } } }
        if (j.lines.isEmpty()) item { Small(d.t("Questo lavoro non ha ancora importi. Puoi aggiungerli anche dopo.", "This job has no amounts yet. You can add them later too."), warn) }
        item { Button({ val n = Texts.typed(next); if (n == null) d.say(d.t("Controlla la data.", "Check the date.")) else if (d.save { it.finish(j.id, km.toLongOrNull(), Due(n, nextKm.toLongOrNull() ?: 0), LocalDateTime.now()) }) d.back() }, Modifier.fillMaxWidth()) { Text(d.t("Conferma: auto pronta", "Confirm: car ready")) } }
    }
}

/** One line while it is being typed. */
private class Draft(line: Line, italian: Boolean) { var text by mutableStateOf(line.text); var qty by mutableStateOf(Texts.amount(line.qty, true).replace(".", "")); var price by mutableStateOf(if (line.price == 0L) "" else Texts.field(line.price)); var vat by mutableStateOf(line.vat); val part = line.part; val partId = line.partId; var cost by mutableStateOf(if (line.cost == 0L) "" else Texts.field(line.cost))
    fun line(): Line? { return Line(text.trim(), Texts.qty(qty) ?: return null, Texts.price(price.ifEmpty { "0" }) ?: return null, vat, part, partId, Texts.price(cost.ifEmpty { "0" }) ?: return null) } }

@Composable
private fun LineEditor(d: Desk, drafts: androidx.compose.runtime.snapshots.SnapshotStateList<Draft>, discount: String, setDiscount: (String) -> Unit) {
    val g = d.garage; val s = g.settings; val vat = if (s.flatTax) 0 else s.vat; var words by remembered(""); var catalogue by remember { mutableStateOf(false) }; var quick by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        drafts.forEachIndexed { i, x -> key(x) { Tile(edge = if (x.part) warn else MaterialTheme.colorScheme.primary) {
            Row(verticalAlignment = Alignment.CenterVertically) { Small(if (x.part) d.t("Ricambio", "Part") else d.t("Manodopera", "Labour"), modifier = Modifier.weight(1f)); IconButton({ drafts.removeAt(i) }) { Icon(Icons.Filled.Delete, d.t("Togli riga", "Remove line"), tint = soft) } }
            Field(d.t("Descrizione", "Description"), x.text, max = 200) { x.text = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(if (x.part) d.t("Quantità", "Quantity") else d.t("Ore", "Hours"), x.qty, Modifier.weight(.8f), KeyboardType.Decimal, max = 9) { x.qty = it }; Field(d.t("Prezzo senza IVA", "Price without IVA"), x.price, Modifier.weight(1.2f), KeyboardType.Decimal, max = 12) { x.price = it } }
            Row(verticalAlignment = Alignment.CenterVertically) { Choices((listOf(vat) + listOf(2_200, 1_000, 400, 0)).distinct(), x.vat, { "IVA " + Texts.rate(it, d.italian) }, Modifier.weight(1f)) { x.vat = it } }
            if (x.part && x.partId.isEmpty()) Field(d.t("Costo d'acquisto (per il margine)", "Purchase price (for the margin)"), x.cost, keys = KeyboardType.Decimal, max = 12) { x.cost = it }
            x.line()?.let { l -> Pair2(d.t("Importo", "Amount"), d.euro(Money.net(l, 0))) } ?: Small(d.t("Controlla quantità e prezzo", "Check quantity and price"), bad)
        } } }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ drafts += Draft(Line(d.t("Manodopera", "Labour"), 1_000, s.rate, vat), d.italian) }, { Text(d.t("+ Manodopera", "+ Labour")) }); AssistChip({ catalogue = !catalogue }, { Text(d.t("+ Dal magazzino", "+ From stock")) }); AssistChip({ drafts += Draft(Line("", 1_000, 0, vat, true), d.italian) }, { Text(d.t("+ Altro ricambio", "+ Other part")) }); AssistChip({ quick = true }, { Text(d.t("+ Importo IVA inclusa", "+ Amount with IVA")) })
        }
        if (catalogue) { Field(d.t("Cerca ricambio", "Search part"), words) { words = it }; g.parts.filter { Texts.fold(it.name).contains(Texts.fold(words)) || it.code.contains(words) }.take(6).forEach { p -> Tile(onClick = { drafts += Draft(Line(p.name, 1_000, p.sell, if (s.flatTax) 0 else p.vat, true, p.id, p.buy), d.italian); catalogue = false; words = "" }) { Pair2(p.name, Texts.unit(p.sell, d.italian)); Small(d.t("Disponibili ", "In stock ") + Texts.amount(g.stock(p.id), d.italian)) } } }
        Field(d.t("Sconto %", "Discount %"), discount, keys = KeyboardType.Decimal, max = 5, change = setDiscount)
        val lines = drafts.mapNotNull { it.line() }; val t = Money.totals(lines, bp(discount) ?: 0)
        Tile { Pair2(d.t("Imponibile", "Without IVA"), d.euro(t.net)); t.rates.forEach { (r, v) -> if (r > 0) Pair2("IVA ${Texts.rate(r, d.italian)}", d.euro(v.second)) }; Pair2(d.t("Totale", "Total"), d.euro(t.gross), true) }
    }
    if (quick) { var x by remembered(""); var name by remembered(""); Ask(d.t("Importo IVA inclusa", "Amount including IVA"), d.t("L'app calcola il prezzo senza IVA al ${Texts.rate(vat)}.", "The app works out the price without IVA at ${Texts.rate(vat, false)}."), d.t("Aggiungi", "Add"), d.t("Chiudi", "Close"), close = { quick = false }, content = { Field(d.t("Descrizione", "Description"), name) { name = it }; Field(d.t("Importo (€)", "Amount (€)"), x, keys = KeyboardType.Decimal, max = 12) { x = it } }) { val cents = Texts.cents(x); if (cents == null) d.say(d.t("Controlla l'importo, per esempio 85 o 85,50.", "Check the amount, such as 85 or 85.50.")) else { drafts += Draft(Line(name.ifBlank { d.t("Lavoro", "Work") }, 1_000, Money.withoutVat(cents, vat), vat), d.italian); quick = false } } }
}
private fun bp(t: String): Int? = if (t.isBlank()) 0 else Texts.cents(t)?.toInt()?.takeIf { it in 0..10_000 }

@Composable
fun LinesForm(d: Desk, j: Job) {
    val drafts = remember { mutableStateListOf<Draft>().apply { addAll(j.lines.map { Draft(if (it.vat == Line.NO_VAT) it.copy(price = Money.withoutVat(Money.net(it, 0), d.garage.settings.vat), vat = d.garage.settings.vat) else it, d.italian) }) } }; var discount by remembered(if (j.discount == 0) "" else Texts.field(j.discount * 100L))
    Sheet {
        if (j.lines.any { it.vat == Line.NO_VAT }) item { Small(d.t("L'importo della versione precedente comprendeva tutto. Ora è diviso in imponibile e IVA: controlla prima di salvare.", "The amount of the earlier version included everything. It is now split into net and IVA: check it before you save."), warn) }
        item { LineEditor(d, drafts, discount) { discount = it } }
        item { Button({ val lines = drafts.map { it.line() }; val off = bp(discount); if (null in lines || off == null) d.say(d.t("Controlla le righe segnate e lo sconto.", "Check the marked lines and the discount.")) else if (d.save { it.saveJob(it.job(j.id).copy(lines = lines.filterNotNull(), discount = off), LocalDateTime.now()) }) d.back() }, Modifier.fillMaxWidth()) { Text(d.t("Salva importi", "Save amounts")) } }
    }
}

@Composable
fun QuoteForm(d: Desk, carId: String, jobId: String, workName: String) {
    val g = d.garage; val id = rememberSaveable { Texts.id() }; var car by remembered(carId); val job = g.jobs.firstOrNull { it.id == jobId }; val work = Work.entries.firstOrNull { it.name == workName }
    val drafts = remember { mutableStateListOf<Draft>().apply { addAll((job?.lines?.ifEmpty { null } ?: work?.let { Assistant.quoteLines(g, it) }.orEmpty()).map { Draft(it, d.italian) }) } }; var discount by remembered(job?.discount?.takeIf { it > 0 }?.let { Texts.field(it * 100L) }.orEmpty()); var note by remembered("")
    Sheet {
        item { CarPicker(d, car) { car = it } }; item { LineEditor(d, drafts, discount) { discount = it } }; item { Field(d.t("Note per il cliente", "Notes for the customer"), note, lines = 2, max = 500) { note = it } }
        item { Button({ val lines = drafts.map { it.line() }; val off = bp(discount); if (car.isEmpty()) d.say(d.t("Scegli l'auto.", "Choose the car.")) else if (null in lines || off == null) d.say(d.t("Controlla le righe segnate e lo sconto.", "Check the marked lines and the discount.")) else if (d.save { it.quote(id, car, lines.filterNotNull(), off, note, d.today, job?.id.orEmpty()) }) d.replace("doc/$id") }, Modifier.fillMaxWidth()) { Text(d.t("Crea preventivo", "Create quotation")) } }
    }
}

@Composable
fun DocTile(d: Desk, x: Doc) = Tile(onClick = { d.go("doc/${x.id}") }, edge = when (x.state) { DocState.ACCEPTED -> good; DocState.REJECTED -> bad; DocState.OPEN -> warn; else -> MaterialTheme.colorScheme.primary }) {
    Row(verticalAlignment = Alignment.CenterVertically) { Text(x.number, Modifier.weight(1f), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(d.euro(d.garage.total(x).gross), fontWeight = FontWeight.Bold) }
    Small("${x.kind.name(d.italian)} • ${Texts.day(x.on)} • ${if (x.kind == DocKind.QUOTE && x.state == DocState.OPEN && x.until < "${d.today}") d.t("Scaduto", "Expired") else x.state.name(d.italian)}"); Body("${x.customer.lineSequence().firstOrNull().orEmpty()} • ${x.car}")
}

@Composable
fun DocsPage(d: Desk) { var kind by rememberSaveable { mutableStateOf<DocKind?>(null) }; val list = d.garage.docs.filter { kind == null || it.kind == kind }.sortedWith(compareByDescending<Doc> { it.on }.thenByDescending { it.seq })
    Sheet {
        item { Button({ d.go("quote/new") }, Modifier.fillMaxWidth()) { Text(d.t("Nuovo preventivo", "New quotation")) } }; item { Choices(listOf<DocKind?>(null) + DocKind.entries, kind, { it?.name(d.italian) ?: d.t("Tutti", "All") }) { kind = it } }
        item { Small(d.t("I pro forma sono documenti interni. La fattura elettronica va emessa con il tuo programma o commercialista tramite SdI.", "Pro formas are internal documents. The electronic invoice has to be issued with your accounting program through the SdI.")) }
        if (list.isEmpty()) item { Empty(Icons.Filled.Description, d.t("Ancora nessun documento.", "No documents yet.")) }; items(list, key = { it.id }) { DocTile(d, it) }
    } }

@Composable
fun DocPage(d: Desk, x: Doc) {
    val g = d.garage; val pages = remember(x, g) { Papers.images { d.papers().doc(x, it) } }; var accept by remember { mutableStateOf(false) }; var credit by remember { mutableStateOf(false) }; var official by remembered(x.official); val file = "${x.number.replace(Regex("[ /]"), "-")}.pdf"; val a = g.cars.firstOrNull { it.id == x.carId }
    fun pdf() = Papers.pdf { d.papers().doc(x, it) }
    fun sent() { if (!x.sent && !d.demo) d.save { it.sentDoc(x.id) } }
    Sheet {
        item { DocTile(d, x) }
        if (x.kind == DocKind.QUOTE && x.state == DocState.OPEN) item { Button({ accept = true }, Modifier.fillMaxWidth()) { Text(d.t("Il cliente ha accettato", "The customer accepted")) }; Row { TextButton({ d.go("draft/${Mail.QUOTE}/${x.clientId}/${x.carId}//${x.id}") }) { Text(d.t("Chiedi risposta su WhatsApp", "Ask for an answer on WhatsApp")) }; TextButton({ d.save { it.rejectQuote(x.id) } }) { Text(d.t("Rifiutato", "Rejected"), color = bad) } } }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ d.share(file, "application/pdf", pdf()); sent() }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(d.t("Condividi PDF", "Share PDF")) }
            val mail = g.clients.firstOrNull { it.id == x.clientId }?.email.orEmpty(); if (mail.isNotEmpty()) OutlinedButton({ if (d.email(mail, "${x.kind.it} ${x.number}", d.t("Buongiorno, in allegato ${x.kind.it.lowercase()} ${x.number}. ${g.settings.name}", "Buongiorno, in allegato ${x.kind.it.lowercase()} ${x.number}. ${g.settings.name}"))) sent() }) { Text("Email") }
            if (x.jobId.isNotEmpty()) OutlinedButton({ d.go("job/${x.jobId}") }) { Text(d.t("Apri lavoro", "Open job")) }
        } }
        if (x.kind == DocKind.INVOICE) { item { val left = g.left(x); Tile { Pair2(d.t("Dopo note di credito", "After credit notes"), d.euro(left)); Pair2(d.t("Incassato", "Received"), d.euro(g.paidSum(x.jobId)), color = good); Pair2(d.t("Da pagare", "To pay"), d.euro(maxOf(0, left - g.paidSum(x.jobId))), true, if (left > g.paidSum(x.jobId)) bad else good) } }
            item { Field(d.t("Numero della fattura elettronica", "Number of the electronic invoice"), official, help = d.t("Quello emesso con il tuo programma tramite SdI", "The one issued with your program through the SdI"), trailing = if (official.trim() != x.official) { { IconButton({ d.save { it.official(x.id, official) } }) { Icon(Icons.Filled.Save, d.t("Salva", "Save")) } } } else null) { official = it } }
            if (g.left(x) > 0) item { TextButton({ credit = true }) { Text(d.t("Emetti nota di credito", "Issue credit note")) } } }
        items(pages) { b -> androidx.compose.foundation.Image(remember(b) { b.asImageBitmap() }, d.t("Anteprima", "Preview"), Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant)) }
    }
    if (accept) { val job = g.jobs.firstOrNull { it.id == x.jobId }; val first = remember { g.slots(x.carId, Work.REPAIR.minutes, "", d.now, 1).firstOrNull() }; var day by remembered(first?.let { Texts.day("$it") }.orEmpty()); var time by remembered(first?.let { "${it.toLocalTime()}" }.orEmpty()); var who by remembered(x.customer.lineSequence().first()); var work by rememberSaveable { mutableStateOf(Work.REPAIR) }; val id = rememberSaveable { Texts.id() }
        Ask(d.t("Preventivo accettato", "Quotation accepted"), if (job != null) d.t("Le righe passano al lavoro già aperto.", "The lines go to the open job.") else d.t("Nasce un lavoro con queste righe. Quando?", "A job with these lines is created. When?"), d.t("Conferma", "Confirm"), d.t("Chiudi", "Close"), close = { accept = false }, content = { Field(d.t("Chi ha accettato", "Who accepted"), who) { who = it }; if (job == null) { Choices(Work.entries.filter { it.bookable }, work, { it.name(d.italian) }) { work = it }; DateField(d.t("Giorno", "Day"), day) { day = it }; TimeField(d.t("Ora", "Time"), time) { time = it } } }) {
            val at = runCatching { LocalDateTime.parse(Texts.typed(day).orEmpty() + "T" + time.trim().padStart(5, '0')) }.getOrNull()
            if (d.save { it.acceptQuote(x.id, who, work, at, LocalDateTime.now(), id) }) { accept = false; d.go("job/${job?.id ?: id}") } } }
    if (credit) { var why by remembered(""); var all by rememberedFlag(true); var net by remembered(""); val rates = g.total(x).rates.keys.toList(); var rate by rememberSaveable { mutableIntStateOf(rates.firstOrNull() ?: 2_200) }; val id = rememberSaveable { Texts.id() }
        Ask(d.t("Nota di credito interna", "Internal credit note"), d.t("Il documento ${x.number} resta com'è. La nota storna l'importo.", "The document ${x.number} stays as it is. The note takes the amount back."), d.t("Emetti", "Issue"), d.t("Chiudi", "Close"), true, { credit = false }, { Field(d.t("Motivo", "Reason"), why) { why = it }; Toggle(d.t("Tutto l'importo rimasto", "The whole remaining amount"), all) { all = it }; if (!all) { Field(d.t("Importo senza IVA (€)", "Amount without IVA (€)"), net, keys = KeyboardType.Decimal, max = 12) { net = it }; Choices(rates, rate, { "IVA " + Texts.rate(it, d.italian) }) { rate = it } } }) {
            val cents = Texts.cents(net); if (!all && cents == null) d.say(d.t("Controlla l'importo, per esempio 85 o 85,50.", "Check the amount, such as 85 or 85.50.")) else if (d.save { it.credit(id, x.id, why, d.today, if (all) null else cents, rate) }) { credit = false; d.go("doc/$id") } } }
}

@Composable
fun CardPage(d: Desk, j: Job) { val a = d.garage.car(j.carId); val pages = remember(j) { Papers.images { d.papers().jobCard(j, it) } }
    Sheet { item { FilledTonalButton({ d.share("Scheda-${a.plate}-${j.day}.pdf", "application/pdf", Papers.pdf { d.papers().jobCard(j, it) }) }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(d.t("Condividi PDF", "Share PDF")) } }
        items(pages) { b -> androidx.compose.foundation.Image(remember(b) { b.asImageBitmap() }, d.t("Anteprima", "Preview"), Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant)) } } }
