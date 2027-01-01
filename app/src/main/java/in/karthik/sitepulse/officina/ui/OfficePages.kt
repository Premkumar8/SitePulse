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
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// ---- finances ----

@Composable
fun MoneyPage(d: Desk) {
    val g = d.garage; var span by rememberSaveable { mutableIntStateOf(1) }; var back by rememberSaveable { mutableIntStateOf(0) }; val months = remember(g) { g.months(YearMonth.from(d.today)) }; val picked = months[11 - back.coerceIn(0, 11)].month
    val period = when (span) { 0 -> "${d.today}"; 1 -> "$picked"; else -> "${d.today.year}" }; val name = when (span) { 0 -> Texts.day("${d.today}"); 1 -> "${Texts.month(picked.monthValue, d.italian)} ${picked.year}"; else -> "${d.today.year}" }; val r = g.result(period)
    Sheet {
        item { SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { listOf(d.t("Oggi", "Today"), d.t("Mese", "Month"), d.t("Anno", "Year")).forEachIndexed { i, n -> SegmentedButton(span == i, { span = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(n) } } } }
        item { Tile { Bars(months.map { Triple(Texts.month(it.month.monthValue, d.italian).take(1).uppercase(), it.income, it.spent) }, d.t("Incassi", "Income"), d.t("Spese", "Costs"), selected = 11 - back.coerceIn(0, 11)) { back = 11 - it; span = 1 } } }
        item { Head(name.replaceFirstChar { it.uppercase() }) }
        item { Tile { Strong(d.t("Cassa, con IVA", "Cash, with IVA")); Pair2(d.t("Incassi", "Income"), d.euro(g.income(period)), color = good); Method.entries.forEach { m -> val x = g.payments.filter { it.on.startsWith(period) && it.method == m }.sumOf { it.cents }; if (x != 0L) Small("${m.name(d.italian)}: ${d.euro(x)}") }; Pair2(d.t("Spese pagate", "Paid costs"), d.euro(-g.spent(period)), color = bad); Pair2(d.t("Saldo", "Balance"), d.euro(g.income(period) - g.spent(period)), true) } }
        item { Tile { Strong(d.t("Risultato dei lavori finiti, senza IVA", "Result of finished jobs, without IVA")); Pair2(d.t("Ricavi", "Revenue"), d.euro(r.revenue)); Pair2(d.t("Ricambi usati", "Parts used"), d.euro(-r.parts)); Pair2(d.t("Margine", "Margin"), d.euro(r.margin), true); Pair2(d.t("Altri costi", "Other costs"), d.euro(-r.costs)); Pair2(d.t("Risultato", "Result"), d.euro(r.profit), true, if (r.profit >= 0) good else bad); Small(d.t("I ricambi contano quando vengono usati, non quando li compri.", "Parts count when they are used, not when you buy them.")) } }
        item { Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Stat(Icons.Filled.Paid, d.euro(g.unpaid().sumOf(g::due)), d.t("Da incassare", "Unpaid"), bad, Modifier.weight(1f).fillMaxHeight()) { d.go("unpaid") }; Stat(Icons.Filled.LocalShipping, d.euro(g.toPay()), d.t("Da pagare ai fornitori", "Open supplier costs"), warn, Modifier.weight(1f).fillMaxHeight()) { } } }
        val services = g.services(period); if (services.isNotEmpty()) item { Tile { Strong(d.t("Servizi per margine", "Services by margin")); val most = maxOf(1L, services.maxOf { it.third }); services.take(7).forEach { (w, n, m) -> Pair2("${w.name(d.italian)} ($n)", d.euro(m)); Meter(m.toFloat() / most) } } }
        val tips = Retention.insights(g, d.today); if (tips.isNotEmpty()) item { Tile(edge = MaterialTheme.colorScheme.primary) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Insights, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Strong(d.t("Cosa dicono i tuoi dati", "What your records say")) }; tips.forEach { Body("• " + it.text(d.italian)) } } }
        item { Head(d.t("Spese", "Costs"), action = d.t("Aggiungi", "Add")) { d.go("expense/new") } }; items(g.expenses.sortedWith(compareBy<Expense> { it.paidOn.isNotEmpty() }.thenByDescending { it.on }).take(40), key = { it.id }) { e -> Tile(onClick = { d.go("expense/${e.id}") }, edge = if (e.paidOn.isEmpty()) warn else null) { Pair2(e.text.ifEmpty { e.kind.name(d.italian) }, d.euro(e.cents)); Small("${Texts.day(e.on)} • ${e.kind.name(d.italian)}" + if (e.paidOn.isEmpty()) d.t(" • da pagare", " • unpaid") else "") } }
        item { Head(d.t("Esporta", "Export")) }; item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ d.share("Rendiconto-$period.pdf", "application/pdf", Papers.pdf { d.papers().report(period, name, it) }) }) { Text("PDF $name") }
            listOf(Triple(d.t("Incassi CSV", "Income CSV"), "Incassi", Csv::payments), Triple(d.t("Spese CSV", "Costs CSV"), "Spese", Csv::expenses), Triple(d.t("Documenti CSV", "Documents CSV"), "Documenti", Csv::docs)).forEach { (t, n, f) -> OutlinedButton({ d.share("$n-${d.today}.csv", "text/csv", f(g).toByteArray()) }) { Text(t) } }
        } }
    }
}

@Composable
fun ExpenseForm(d: Desk, old: Expense?) {
    val g = d.garage; val id = rememberSaveable { old?.id ?: Texts.id() }; var amount by remembered(old?.let { Texts.field(it.cents * 100) }.orEmpty()); var vat by remembered(old?.let { Texts.field(it.vat * 100) }.orEmpty()); var text by remembered(old?.text.orEmpty()); var kind by rememberSaveable { mutableStateOf(old?.kind ?: Spend.OTHER) }; var on by remembered(Texts.day(old?.on ?: "${d.today}")); var paid by rememberedFlag(old == null || old.paidOn.isNotEmpty()); var method by rememberSaveable { mutableStateOf(old?.method ?: Method.BANK) }; var supplier by remembered(old?.supplierId.orEmpty()); var delete by remember { mutableStateOf(false) }
    Sheet {
        item { Field(d.t("Importo totale (€)", "Total amount (€)"), amount, keys = KeyboardType.Decimal, max = 12) { amount = it } }; item { Field(d.t("Di cui IVA (€)", "IVA included (€)"), vat, keys = KeyboardType.Decimal, max = 12, trailing = { TextButton({ Texts.cents(amount)?.let { c -> vat = Texts.field((c - (Money.withoutVat(c, 2_200) + 50) / 100) * 100) } }) { Text("22%") } }) { vat = it } }
        item { Field(d.t("Descrizione", "Description"), text) { text = it } }; item { Choices(Spend.entries, kind, { it.name(d.italian) }) { kind = it } }; item { DateField(d.t("Data", "Date"), on) { on = it } }; if (g.suppliers.isNotEmpty()) item { Strong(d.t("Fornitore", "Supplier")); Choices(listOf("") + g.suppliers.map { it.id }, supplier, { s -> g.suppliers.firstOrNull { it.id == s }?.name ?: d.t("Nessuno", "None") }) { supplier = it } }
        item { Toggle(d.t("Già pagata", "Already paid"), paid) { paid = it } }; if (paid) item { Choices(Method.entries, method, { it.name(d.italian) }) { method = it } }
        item { Button({ val c = Texts.cents(amount); val v = Texts.cents(vat.ifEmpty { "0" }); val day = Texts.typed(on); if (c == null || v == null || day.isNullOrEmpty()) d.say(d.t("Controlla importo e data.", "Check the amount and date.")) else if (d.save { it.spend((old ?: Expense(id, day, c, kind = kind)).copy(on = day, cents = c, vat = v, kind = kind, text = text, supplierId = supplier, method = method, paidOn = if (!paid) "" else old?.paidOn?.ifEmpty { null } ?: if (old == null) day else "${d.today}")) }) d.back() }, Modifier.fillMaxWidth()) { Text(d.t("Salva spesa", "Save cost")) } }
        if (old != null) item { TextButton({ delete = true }) { Text(d.t("Elimina spesa", "Delete cost"), color = bad) } }
    }
    if (delete && old != null) Ask(d.t("Eliminare la spesa?", "Delete the cost?"), "${old.text} ${d.euro(old.cents)}", d.t("Sì, elimina", "Yes, delete"), "No", true, { delete = false }) { delete = false; d.save { it.unspend(old.id) } }
}

// ---- messages ----

@Composable
fun MessageTile(d: Desk, m: Message) = Tile(edge = if (m.sent) good else warn) { Row { Strong(Mail.entries.firstOrNull { it.name == m.kind }?.name(d.italian) ?: m.kind, Modifier.weight(1f)); Small(Texts.moment(m.at)) }; Small(m.channel + " • " + if (m.sent) d.t("inviato", "sent") else d.t("bozza aperta", "draft opened")); Body(m.text); if (!m.sent) TextButton({ d.save { it.log(m.copy(sent = true)) } }) { Text(d.t("Segna come inviato", "Mark as sent")) } }

@Composable
fun IdeaTile(d: Desk, i: Idea) { val ok = Templates.refusal(i.mail, i.client) == null
    Tile(onClick = { if (i.job != null) d.go("job/${i.job.id}") else if (i.doc != null) d.go("doc/${i.doc.id}") else if (i.car != null) d.go("car/${i.car.id}") else d.go("client/${i.client.id}") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(mailIcon(i.mail), null, tint = if (i.mail == Mail.PAYMENT) bad else MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f)) { Strong(i.client.name); Small(i.text(d.italian)) }; i.car?.let { PlateTag(it.plate) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (ok) FilledTonalButton({ d.go("draft/${i.mail}/${i.client.id}/${i.car?.id.orEmpty()}/${i.job?.id.orEmpty()}/${i.doc?.id.orEmpty()}/${i.work ?: ""}") }) { Text(d.t("Prepara messaggio", "Prepare message")) } else Small(d.t("Manca il consenso o il telefono: meglio una chiamata.", "Consent or phone is missing: better call."), modifier = Modifier.weight(1f)); if (i.car != null && i.job == null && i.doc == null) OutlinedButton({ d.go("book/new/${i.car.id}/${i.work ?: ""}") }) { Text(d.t("Prenota", "Book")) } }
    } }

@Composable
fun IdeasPage(d: Desk) { val ideas = Retention.ideas(d.garage, d.now); var mail by rememberSaveable { mutableStateOf<Mail?>(null) }; val kinds = ideas.map { it.mail }.distinct(); val list = ideas.filter { mail == null || it.mail == mail }
    Sheet { item { Small(d.t("Trovati nei tuoi dati. Nessun messaggio parte da solo: lo leggi, lo cambi e lo invii tu.", "Found in your records. No message goes out by itself: you read it, change it and send it.")) }; if (ideas.isNotEmpty()) item { Choices(listOf<Mail?>(null) + kinds, mail, { m -> if (m == null) d.t("Tutti (${ideas.size})", "All (${ideas.size})") else "${m.name(d.italian)} (${ideas.count { it.mail == m }})" }) { mail = it } }; if (list.isEmpty()) item { Empty(Icons.Filled.CheckCircle, d.t("Niente da seguire oggi.", "Nothing to follow up today.")) }; items(list, key = { it.key }) { IdeaTile(d, it) } } }

/** draft/mail/client/car/job/doc/work. The text can be changed, and nothing leaves the phone before the person sends it in WhatsApp. */
@Composable
fun DraftPage(d: Desk, p: List<String>) {
    val g = d.garage; fun x(n: Int) = p.getOrElse(n) { "" }
    val c = g.clients.firstOrNull { it.id == x(2) } ?: return; val car = g.cars.firstOrNull { it.id == x(3) }; val job = g.jobs.firstOrNull { it.id == x(4) }; val doc = g.docs.firstOrNull { it.id == x(5) }; val work = Work.entries.firstOrNull { it.name == x(6) }
    var mail by rememberSaveable { mutableStateOf(Mail.entries.firstOrNull { it.name == x(1) } ?: if (job == null) Mail.FEEDBACK else Mail.READY) }; 
    fun make() = try { Templates.write(mail, g, c, car, job, doc, work) } catch (e: Refused) { "" }
    var text by rememberSaveable(mail) { mutableStateOf(make()) }; val why = try { Templates.write(mail, g, c, car, job, doc, work); null } catch (e: Refused) { e }; val id = rememberSaveable { Texts.id() }; var opened by rememberedFlag(false)
    val open = Regex("\\[[^]]+]").containsMatchIn(text)
    Sheet {
        item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Strong(c.name, Modifier.weight(1f)); car?.let { PlateTag(it.plate) } } }
        val fitting = Mail.entries.filter { m -> when (m) { Mail.DUE, Mail.INSPECTION, Mail.SERVICE -> work != null && Templates.forWork(work) == m; Mail.BOOKED, Mail.REMIND -> job?.stage == Stage.BOOKED; Mail.READY -> job?.stage == Stage.READY; Mail.PAYMENT -> job != null && g.due(job) > 0; Mail.QUOTE -> doc != null; else -> true } }.let { if (mail in it) it else listOf(mail) + it }
        item { Choices(fitting, mail, { it.name(d.italian) }) { mail = it } }
        if (why != null) item { Tile(edge = bad) { Body(why.text(d.italian)); if (c.phone.isNotEmpty()) OutlinedButton({ d.call(c.phone) }) { Text(d.t("Chiama", "Call")) }; TextButton({ d.go("client/${c.id}/edit") }) { Text(d.t("Apri cliente", "Open customer")) } } } else {
            item { Field(d.t("Messaggio", "Message"), text, lines = 6, max = 1500) { text = it } }; if (open) item { Small(d.t("Completa la parte tra parentesi quadre.", "Complete the part in square brackets."), bad) }; item { Small(d.t("WhatsApp si apre con questo testo. Lo invii tu.", "WhatsApp opens with this text. You send it yourself.")) }
            item { Button({ if (d.demo) { d.save { it.log(Message(id, c.id, car?.id.orEmpty(), job?.id.orEmpty(), mail.name, text, "${LocalDateTime.now().withNano(0)}", true, d.t("Simulato", "Simulated"))) }; d.say(d.t("Demo: il messaggio è solo simulato. Nessuno lo riceve.", "Demo: the message is only simulated. Nobody receives it.")) } else if (d.whatsApp(c.phone, text)) { d.save { it.log(Message(id, c.id, car?.id.orEmpty(), job?.id.orEmpty(), mail.name, text, "${LocalDateTime.now().withNano(0)}")) }; opened = true } }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && !open) { Icon(Icons.Filled.Chat, null); Spacer(Modifier.width(8.dp)); Text(d.t("Apri in WhatsApp", "Open in WhatsApp")) } }
        }
    }
    if (opened) Ask(d.t("L'hai inviato?", "Did you send it?"), d.t("Così l'app sa che ${c.name} è stato avvisato.", "So the app knows that ${c.name} was told."), d.t("Sì, inviato", "Yes, sent"), "No", close = { opened = false }) { opened = false; if (d.save { h -> h.log(h.messages.first { it.id == id }.copy(sent = true)).let { n -> if (work != null && car != null) n.tell(car.id, work, true) else if (job != null && (mail == Mail.REMIND || mail == Mail.BOOKED)) n.reminded(job.id) else n } }) d.back() }
}

@Composable
fun TemplatesPage(d: Desk) { var edit by remember { mutableStateOf<Mail?>(null) }; val s = d.garage.settings
    Sheet { item { Small(d.t("Segnaposto: ", "Placeholders: ") + Templates.FIELDS.joinToString { "{$it}" }) }; items(Mail.entries) { m -> Tile(onClick = { edit = m }) { Row { Strong(m.name(d.italian), Modifier.weight(1f)); Small(when (m.needs) { Needs.PHONE -> d.t("per lavori in corso", "for current jobs"); Needs.CONSENT -> d.t("serve il consenso", "needs consent"); Needs.MARKETING -> d.t("serve il consenso promozioni", "needs marketing consent") }) }; Body(s.templates[m.name] ?: m.text) } } }
    edit?.let { m -> var text by remember(m) { mutableStateOf(s.templates[m.name] ?: m.text) }; Ask(m.name(d.italian), "", d.t("Salva", "Save"), d.t("Chiudi", "Close"), close = { edit = null }, content = { Field(d.t("Testo", "Text"), text, lines = 6, max = 1000) { text = it }; TextButton({ text = m.text }) { Text(d.t("Testo iniziale", "Original text")) } }) { if (d.save { it.configure(it.settings.copy(templates = if (text.trim() == m.text) it.settings.templates - m.name else it.settings.templates + (m.name to text.trim()))) }) edit = null } } }

// ---- assistant ----

@Composable
fun AssistantPage(d: Desk, first: String) {
    var words by remembered(""); var asked by remembered(Uri.decode(first)); var done by remembered(""); val reply = remember(asked, d.garage) { if (asked.isBlank()) null else Assistant.ask(asked, d.garage, d.now, d.italian) }; var confirm by remember { mutableStateOf<Proposal?>(null) }
    val tts = remember { mutableStateOf<TextToSpeech?>(null) }; DisposableEffect(Unit) { onDispose { tts.value?.shutdown() } }
    fun ask(q: String) { asked = q.trim(); words = ""; done = "" }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::ask) }
    fun listen() { val language = if (d.italian) "it-IT" else "en-GB"; try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, language).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)) } catch (e: android.content.ActivityNotFoundException) { d.say(d.t("Questo telefono non ha il riconoscimento vocale. Scrivi la domanda.", "This phone has no speech recognition. Type the question.")) } }
    Sheet {
        item { Field(d.t("Chiedi qualcosa", "Ask something"), words, max = 300, trailing = { Row { IconButton(::listen) { Icon(Icons.Filled.Mic, d.t("Parla", "Speak")) }; IconButton({ if (words.isNotBlank()) ask(words) }) { Icon(Icons.AutoMirrored.Filled.Send, d.t("Chiedi", "Ask")) } } }) { words = it } }
        if (reply == null) { item { Small(d.t("Risponde con i tuoi dati, sul telefono e senza internet. Prima di cambiare qualcosa chiede conferma.", "Answers from your records, on the phone and without internet. It asks before it changes anything.")) }; items(Assistant.EXAMPLES) { e -> val q = if (d.italian) e.first else e.second; Tile(onClick = { ask(q) }) { Body(q) } } }
        else {
            item { Small("“$asked”") }; item { Tile(edge = MaterialTheme.colorScheme.primary) { Row(verticalAlignment = Alignment.CenterVertically) { Body(reply.text, modifier = Modifier.weight(1f)); IconButton({ val say = { t: TextToSpeech -> t.language = if (d.italian) Locale.ITALIAN else Locale.UK; t.speak(reply.text, TextToSpeech.QUEUE_FLUSH, null, "officina"); Unit }; tts.value?.let(say) ?: run { var t: TextToSpeech? = null; t = TextToSpeech(d.context) { ok -> if (ok == TextToSpeech.SUCCESS) t?.let(say) else d.say(d.t("Questo telefono non ha una voce.", "This phone has no voice.")) }; tts.value = t } }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, d.t("Leggi", "Read aloud")) } }
                reply.proposal?.let { p -> if (done.isNotEmpty()) Body(done, good) else Button({ when (p) { is Proposal.Quote -> d.go("quote/new/${p.carId}//${Work.entries.firstOrNull { it.it == p.lines.firstOrNull()?.text } ?: Work.REPAIR}"); is Proposal.Write -> d.go("draft/${p.mail}/${p.clientId}/${p.carId}/${p.jobId}//${p.work ?: ""}"); else -> confirm = p } }, Modifier.fillMaxWidth()) { Text(when (p) { is Proposal.Book -> d.t("Conferma appuntamento", "Confirm appointment"); is Proposal.Cancel -> d.t("Annulla appuntamento", "Cancel appointment"); is Proposal.Pay -> d.t("Registra pagamento", "Record payment"); is Proposal.Quote -> d.t("Apri preventivo", "Open quotation"); is Proposal.Write -> d.t("Apri bozza", "Open draft") }) } } } }
            items(reply.rows) { r -> Tile(onClick = { if (r.jobId.isNotEmpty()) d.go("job/${r.jobId}") else if (r.carId.isNotEmpty()) d.go("car/${r.carId}") else if (r.detail.isEmpty()) ask(r.title) }) { Strong(r.title); if (r.detail.isNotEmpty()) Small(r.detail) } }
            item { TextButton({ asked = "" }) { Text(d.t("Altri esempi", "More examples")) } }
        }
    }
    confirm?.let { p -> Ask(d.t("Confermi?", "Confirm?"), reply?.text.orEmpty(), d.t("Sì", "Yes"), "No", p is Proposal.Cancel, { confirm = null }) { confirm = null
        val now = LocalDateTime.now(); if (d.save { when (p) { is Proposal.Book -> it.book(p.job, now); is Proposal.Cancel -> it.cancel(p.jobId, now); is Proposal.Pay -> it.pay(p.jobId, p.cents, p.method, d.today); else -> it } }) { done = d.t("Fatto.", "Done."); if (p is Proposal.Book) d.replace("job/${p.job.id}") } } }
}

// ---- settings ----

@Composable
fun SettingsPage(d: Desk) {
    val s = d.garage.settings; var name by remembered(s.name); var address by remembered(s.address); var phone by remembered(s.phone); var whats by remembered(s.whatsapp); var email by remembered(s.email); var vatId by remembered(s.vatId); var tax by remembered(s.taxId); var iban by remembered(s.iban); var review by remembered(s.review); var note by remembered(s.invoiceNote); var rate by remembered(Texts.field(s.rate)); var vat by rememberSaveable { mutableIntStateOf(s.vat) }; var flat by rememberedFlag(s.flatTax)
    var bays by rememberSaveable { mutableIntStateOf(s.bays) }; var quoteDays by remembered("${s.quoteDays}"); var payDays by remembered("${s.payDays}"); var color by rememberSaveable { mutableIntStateOf(s.color) }; val hours = s.hours.map { remembered(it) }; val names = remember { mutableStateListOf<Mechanic>().apply { addAll(s.mechanics) } }; var logo by remembered(s.logo); val context = d.context
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let { raw -> val o = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size); val small = if (o == null) null else { val k = minOf(1f, 600f / maxOf(o.width, o.height)); java.io.ByteArrayOutputStream().also { android.graphics.Bitmap.createScaledBitmap(o, maxOf(1, (o.width * k).toInt()), maxOf(1, (o.height * k).toInt()), true).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }; if (small == null) d.say(d.t("L'immagine non si apre.", "The picture cannot be opened.")) else d.keep(small)?.let { logo = it } } }
    var lock by remember { mutableStateOf(Workshop.locked(context)) }; var look by remember { mutableStateOf(Workshop.look(context)) }
    Sheet {
        item { Head(d.t("Lingua e aspetto", "Language and look")) }; item { Choices(listOf(true, false), d.italian, { if (it) "Italiano" else "English" }) { Workshop.setItalian(context, it); d.restyle() } }; item { Choices(listOf("auto", "light", "dark"), look, { when (it) { "auto" -> d.t("Come il telefono", "Like the phone"); "light" -> d.t("Chiaro", "Light"); else -> d.t("Scuro", "Dark") } }) { look = it; Workshop.setLook(context, it); d.restyle() } }
        item { Strong(d.t("Colore dell'officina", "Workshop colour")); Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { BRANDS.forEachIndexed { i, (n, c) -> Box(Modifier.size(44.dp).clip(CircleShape).background(c).then(if (i == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier).clickable { color = i }.semantics { contentDescription = n }) } } }
        item { Head(d.t("Dati dell'officina", "Workshop details")) }; item { Field(d.t("Nome dell'officina", "Workshop name"), name) { name = it } }; item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Photo(remember(logo) { d.picture(logo) }, "Logo", missing = "Logo") { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }; if (logo.isNotEmpty()) TextButton({ logo = "" }) { Text(d.t("Togli logo", "Remove logo")) } } }
        item { Field(d.t("Indirizzo", "Address"), address, max = 200) { address = it } }; item { Field(d.t("Telefono", "Phone"), phone, keys = KeyboardType.Phone) { phone = it } }; item { Field("WhatsApp", whats, keys = KeyboardType.Phone) { whats = it } }; item { Field("Email", email, keys = KeyboardType.Email) { email = it } }; item { Field("Partita IVA", vatId, max = 13) { vatId = it } }; item { Field("Codice Fiscale", tax, max = 16) { tax = it } }; item { Field("IBAN", iban, max = 40) { iban = it } }; item { Field(d.t("Link per le recensioni Google", "Google review link"), review, max = 300) { review = it } }
        item { Head(d.t("Orari di apertura", "Opening hours")); Small(d.t("Per esempio 08:30-18:30. Vuoto: chiuso.", "Such as 08:30-18:30. Empty: closed.")) }; hours.forEachIndexed { i, h -> item(key = "h$i") { Field(Texts.weekday(LocalDate.of(2027, 1, 4).plusDays(i.toLong()), d.italian).replaceFirstChar { it.uppercase() }, h.value, max = 13) { h.value = it } } }
        item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Strong(d.t("Posti di lavoro: $bays", "Work bays: $bays"), Modifier.weight(1f)); OutlinedButton({ bays-- }, enabled = bays > 1) { Text("−") }; OutlinedButton({ bays++ }, enabled = bays < 20) { Text("+") } } }
        item { Head(d.t("Meccanici", "Mechanics"), action = d.t("Aggiungi", "Add")) { names += Mechanic(Texts.id(), "") } }; names.forEachIndexed { i, m -> item(key = m.id) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(d.t("Nome", "Name"), m.name, Modifier.weight(1f)) { names[i] = names[i].copy(name = it) }; Switch(m.active, { names[i] = names[i].copy(active = it) }, Modifier.semantics { contentDescription = d.t("Attivo", "Active") }) } } }
        item { Head(d.t("Prezzi e documenti", "Prices and documents")) }; item { Field(d.t("Manodopera all'ora, senza IVA (€)", "Labour per hour, without IVA (€)"), rate, keys = KeyboardType.Decimal, max = 10) { rate = it } }; item { Strong(d.t("IVA abituale", "Usual IVA")); Choices(listOf(2_200, 1_000, 0), vat, { Texts.rate(it, d.italian) }) { vat = it } }; item { Toggle(d.t("Regime forfettario", "Flat-rate scheme (forfettario)"), flat, d.t("I documenti riportano la dicitura senza IVA. Chiedi conferma al commercialista.", "Documents show the note without IVA. Ask your accountant to confirm.")) { flat = it } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(d.t("Preventivo valido (giorni)", "Quotation valid (days)"), quoteDays, Modifier.weight(1f), KeyboardType.Number, max = 3) { quoteDays = it.filter(Char::isDigit) }; Field(d.t("Pagamento entro (giorni)", "Payment within (days)"), payDays, Modifier.weight(1f), KeyboardType.Number, max = 3) { payDays = it.filter(Char::isDigit) } } }; item { Field(d.t("Nota sui pro forma", "Note on pro formas"), note, lines = 2, max = 500) { note = it } }
        item { Button({ val r = Texts.price(rate); val n = s.copy(name = name, address = address, phone = phone, whatsapp = whats, email = email, vatId = vatId, taxId = tax, iban = iban, review = review.trim(), invoiceNote = note.trim(), rate = r ?: -1, vat = vat, flatTax = flat, bays = bays, quoteDays = quoteDays.toIntOrNull() ?: 0, payDays = payDays.toIntOrNull() ?: 0, color = color, hours = hours.map { it.value.trim() }, mechanics = names.toList(), logo = logo); if (d.save { it.configure(n.copy(templates = it.settings.templates)) }) d.back() }, Modifier.fillMaxWidth()) { Text(d.t("Salva impostazioni", "Save settings")) } }
        item { Head(d.t("Sicurezza", "Security")) }; item { Toggle(d.t("Chiedi impronta o PIN del telefono", "Ask for fingerprint or phone PIN"), lock, d.t("All'apertura e dopo un minuto fuori dall'app", "When opening, and after a minute outside the app")) { on -> if (on && BiometricManager.from(context).canAuthenticate(OfficinaActivity.LOCK) != BiometricManager.BIOMETRIC_SUCCESS) d.say(d.t("Prima imposta un blocco schermo sul telefono.", "First set a screen lock on the phone.")) else { lock = on; Workshop.setLocked(context, on) } } }
    }
}

@Composable
fun BackupPage(d: Desk) {
    val context = d.context; val scope = rememberCoroutineScope(); var password by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var file by remember { mutableStateOf<Uri?>(null) }; var csv by remember { mutableStateOf<Csv.Import?>(null) }; var csvText by remember { mutableStateOf("") }; var last by remember { mutableLongStateOf(Workshop.backedUp(context)) }
    fun error(e: Throwable) = (e as? Refused)?.text(d.italian) ?: d.t("Il file non si può leggere o scrivere.", "The file cannot be read or written.")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> if (uri != null) { busy = true; scope.launch { val why = withContext(Dispatchers.IO) { runCatching {
        val now = System.currentTimeMillis(); context.contentResolver.openOutputStream(uri, "wt")!!.use { Pack.write(it, password, d.garage, now, d::picture) }
        // Read back from the place where it was saved, so "saved" is a checked fact.
        if (context.contentResolver.openInputStream(uri)!!.use { Pack.read(it, password) } != d.garage) no("Il file salvato non è completo. Prova un altro posto.", "The saved file is not complete. Try another place."); Workshop.setBackedUp(context, now); last = now }.exceptionOrNull() }; busy = false; d.say(if (why == null) d.t("Backup salvato e controllato.", "Backup saved and checked.") else error(why)) } } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    val table = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) try { csvText = context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }; csv = Csv.import(csvText, d.garage, d.today) } catch (e: Exception) { d.say(error(e)) } }
    Sheet {
        if (d.demo) item { Empty(Icons.Filled.PlayCircle, d.t("Nella demo non servono backup. Esci dalla demo per salvare i dati veri.", "The demo needs no backup. Leave the demo to save your real data.")) } else {
            item { Tile { Strong(d.t("Backup completo con foto", "Complete backup with photos")); Small(if (last == 0L) d.t("Ancora nessun backup", "No backup yet") else d.t("Ultimo: ", "Last: ") + Texts.moment("${java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()}"), if (last == 0L) warn else soft)
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text(d.t("Password (almeno 8 caratteri)", "Password (at least 8 characters)")) }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password)); Small(d.t("Senza questa password nessuno può aprire il file. Non si può recuperare.", "Nobody can open the file without this password. It cannot be recovered."))
                Button({ save.launch("Officina-${d.today}.officina") }, Modifier.fillMaxWidth(), enabled = !busy && password.length >= Pack.PASSWORD) { Text(if (busy) d.t("Un momento…", "One moment…") else d.t("Salva backup", "Save backup")) }; OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(d.t("Ripristina da file", "Restore from file")) } } }
            item { Small(d.t("I dati dell'officina, senza foto, sono anche nel backup di Site Pulse. Inoltre il telefono tiene ogni giorno una copia cifrata: aiuta se l'archivio si rovina, non se perdi il telefono.", "The workshop data, without photos, is also in the Site Pulse backup. The phone also keeps an encrypted copy every day: it helps if the database is damaged, not if you lose the phone.")) }
            item { Tile { Strong(d.t("Clienti da un altro programma (CSV)", "Customers from another program (CSV)")); Small(d.t("Colonne: Nome, Telefono, Targa, Marca, Modello, scadenze… I doppioni vengono saltati.", "Columns: Name, Phone, Plate, Make, Model, due dates… Duplicates are skipped.")); OutlinedButton({ table.launch(arrayOf("text/*", "application/vnd.ms-excel", "application/octet-stream")) }, Modifier.fillMaxWidth()) { Text(d.t("Importa CSV", "Import CSV")) } } }
        }
        item { OutlinedButton({ d.share("Clienti-${d.today}.csv", "text/csv", Csv.clients(d.garage).toByteArray()) }, Modifier.fillMaxWidth()) { Text(d.t("Esporta clienti CSV", "Export customers CSV")) } }; item { OutlinedButton({ d.share("Magazzino-${d.today}.csv", "text/csv", Csv.parts(d.garage).toByteArray()) }, Modifier.fillMaxWidth()) { Text(d.t("Esporta magazzino CSV", "Export parts CSV")) } }
    }
    file?.let { uri -> var secret by remember(uri) { mutableStateOf("") }; var problem by remember(uri) { mutableStateOf<String?>(null) }
        Ask(d.t("Ripristinare questo backup?", "Restore this backup?"), d.t("Sostituisce tutti i dati dell'officina su questo telefono.", "It replaces all workshop data on this phone."), if (busy) d.t("Un momento…", "One moment…") else d.t("Sostituisci", "Replace"), d.t("Chiudi", "Close"), true, { if (!busy) file = null }, { OutlinedTextField(secret, { secret = it }, Modifier.fillMaxWidth(), label = { Text(d.t("Password del backup", "Password of the backup")) }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password)); problem?.let { Body(it, bad) } }) { if (!busy) { busy = true; scope.launch {
            // The whole file is opened first. Only then is anything replaced.
            val why = withContext(Dispatchers.IO) { runCatching { val g = context.contentResolver.openInputStream(uri)!!.use { Pack.read(it, secret) }; Workshop.restore(context, g); val pictures = Workshop.pictures(context, false); context.contentResolver.openInputStream(uri)!!.use { Pack.read(it, secret) { n, b -> pictures.put(b, n) } } }.exceptionOrNull() }; busy = false; if (why == null) { file = null; d.start("home"); d.reload(); d.say(d.t("Backup ripristinato.", "Backup restored.")) } else problem = error(why) } } } }
    csv?.let { i -> Ask(d.t("Importare?", "Import?"), d.t("${i.clients} clienti nuovi e ${i.cars} veicoli nuovi. ${i.skipped.size} righe saltate.", "${i.clients} new customers and ${i.cars} new vehicles. ${i.skipped.size} rows skipped.") + i.skipped.take(5).joinToString("") { "\n$it" }, d.t("Importa", "Import"), d.t("Chiudi", "Close"), close = { csv = null }) { csv = null; if (d.save { Csv.import(csvText, it, d.today).garage }) d.start("clients") } }
}

// ---- demo and sales ----

@Composable
fun DemoPage(d: Desk) {
    val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }; val context = d.context
    fun switch(on: Boolean, reset: Boolean) { busy = true; scope.launch { val why = withContext(Dispatchers.IO) { runCatching { if (on && (reset || !d.demo)) Workshop.resetDemo(context); Workshop.setDemo(context, on) }.exceptionOrNull() }; busy = false; if (why is Refused) d.say(why) else d.reload() } }
    Sheet {
        item { Tile { Text(d.t("Autofficina Demo Levante", "Autofficina Demo Levante"), style = MaterialTheme.typography.headlineSmall); Body(d.t("Un'officina inventata con 18 clienti, 20 veicoli e un anno di lavori, incassi, preventivi e ricambi. I tuoi dati veri restano separati e non vengono toccati.", "An invented workshop with 18 customers, 20 vehicles and a year of jobs, income, quotations and parts. Your real data stays separate and untouched.")); Small(d.t("Nella demo non parte nessun messaggio, chiamata, file o pagamento.", "In the demo no message, call, file or payment goes out.")) } }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (!d.demo) item { Button({ switch(true, true) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(d.t("Avvia la demo", "Start the demo")) } } else {
            item { Button({ Tour.step.intValue = 0; d.start(Demo.TOUR[0].page) }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Explore, null); Spacer(Modifier.width(8.dp)); Text(d.t("Giro guidato", "Guided tour")) } }; item { Button({ d.go("slides") }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Slideshow, null); Spacer(Modifier.width(8.dp)); Text(d.t("Presentazione per il cliente", "Sales presentation")) } }
            item { OutlinedButton({ d.say(d.t("Così avvisa il telefono, anche con l'app chiusa:\n\n", "This is how the phone tells you, even with the app closed:\n\n") + "Officina\n" + Reminders.text(d.garage.notices(d.today.atTime(9, 0)), d.italian)) }, Modifier.fillMaxWidth()) { Text(d.t("Simula il promemoria del mattino", "Simulate the morning reminder")) } }
            item { OutlinedButton({ Tour.step.intValue = -1; switch(true, true) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(d.t("Ricomincia da capo", "Reset the demo")) } }; item { OutlinedButton({ Tour.step.intValue = -1; switch(false, false) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(d.t("Esci dalla demo", "Leave the demo")) } }
        }
    }
}

object Tour { val step = mutableIntStateOf(-1) }

@Composable
fun TourCard(d: Desk, page: String, modifier: Modifier) {
    val n = Tour.step.intValue; val s = Demo.TOUR.getOrNull(n) ?: return
    Card(modifier.fillMaxWidth().padding(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface), elevation = CardDefaults.cardElevation(10.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${n + 1}/${Demo.TOUR.size}  ${if (d.italian) s.titleIt else s.titleEn}", fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(if (d.italian) s.textIt else s.textEn, fontSize = 14.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton({ Tour.step.intValue = -1 }) { Text(d.t("Chiudi", "Close"), color = MaterialTheme.colorScheme.inverseOnSurface) }; Button({ if (n + 1 < Demo.TOUR.size) { Tour.step.intValue = n + 1; d.start(Demo.TOUR[n + 1].page) } else { Tour.step.intValue = -1; d.start("slides") } }) { Text(if (n + 1 < Demo.TOUR.size) d.t("Avanti", "Next") else d.t("Fine", "Finish")) } }
    } }
}

@Composable
fun SlidesPage(d: Desk) {
    val slides = remember(d.garage) { Demo.slides(d.garage, d.now) }; var n by rememberSaveable { mutableIntStateOf(0) }; val s = slides[n.coerceIn(slides.indices)]; val g = d.garage
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary).padding(24.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().clickable { if (n < slides.lastIndex) n++ }, verticalArrangement = Arrangement.Center) {
            val on = MaterialTheme.colorScheme.onPrimary; Icon(listOf(Icons.Filled.CarRepair, Icons.Filled.Checklist, Icons.Filled.NotificationsActive, Icons.Filled.Favorite, Icons.Filled.BarChart, Icons.Filled.Shield, Icons.Filled.Handshake)[n.coerceIn(0, 6)], null, Modifier.size(72.dp), tint = on); Spacer(Modifier.height(20.dp))
            Text(if (d.italian) s.titleIt else s.titleEn, style = MaterialTheme.typography.displaySmall, color = on); Spacer(Modifier.height(14.dp)); Text(if (d.italian) s.textIt else s.textEn, fontSize = 20.sp, lineHeight = 28.sp, color = on)
            if (n == 1) { Spacer(Modifier.height(20.dp)); g.jobsOn(d.today).take(3).forEach { Spacer(Modifier.height(6.dp)); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PlateTag(g.car(it.carId).plate); Text(it.stage.name(d.italian), color = on) } } }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { val on = MaterialTheme.colorScheme.onPrimary; TextButton({ if (n > 0) n-- else d.back() }) { Text("‹ " + d.t("Indietro", "Back"), color = on) }; Text("${n + 1} / ${slides.size}", Modifier.weight(1f), textAlign = TextAlign.Center, color = on); TextButton({ if (n < slides.lastIndex) n++ else d.start("home") }) { Text((if (n < slides.lastIndex) d.t("Avanti", "Next") else d.t("Prova l'app", "Try the app")) + " ›", color = on) } }
        Text("Powered by Eagle Innovations", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp)
    }
}

@Composable
fun AboutPage(d: Desk) = Sheet {
    item { Tile { Text("Officina", style = MaterialTheme.typography.headlineMedium); Body("Powered by Eagle Innovations"); Small(runCatching { d.context.packageManager.getPackageInfo(d.context.packageName, 0).versionName }.getOrNull().orEmpty()) } }
    item { Tile { Strong(d.t("Dove stanno i dati", "Where the data is")); Body(d.t("Solo su questo telefono, cifrati. Non c'è un server e nessuno di Eagle Innovations li vede. Due telefoni non condividono la stessa officina.", "Only on this phone, encrypted. There is no server and nobody at Eagle Innovations sees them. Two phones do not share the same workshop.")) } }
    item { Tile { Strong(d.t("Lettura della targa", "Reading the plate")); Body(d.t("La foto viene letta sul telefono con Google ML Kit e poi cancellata. La libreria può inviare a Google dati tecnici sul suo funzionamento, mai la foto.", "The photo is read on the phone with Google ML Kit and then deleted. The library may send Google technical data about how it works, never the photo.")) } }
    item { Tile { Strong(d.t("Privacy dei clienti", "Customers' privacy")); Body(d.t("Registra il consenso prima dei promemoria. Su richiesta puoi eliminare un cliente o renderlo anonimo dalla sua scheda. Il titolare del trattamento è la tua officina.", "Record the consent before reminders. On request you can delete a customer or make them anonymous on their page. Your workshop is responsible for the data.")) } }
    item { Tile { Strong(d.t("Documenti", "Documents")); Body(d.t("Preventivi, pro forma, ricevute e note di credito di questa app sono documenti interni. Non sono fatture elettroniche e non vengono inviati al Sistema di Interscambio.", "Quotations, pro formas, receipts and credit notes of this app are internal documents. They are not electronic invoices and are not sent to the Sistema di Interscambio.")) } }
}
