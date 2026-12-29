package `in`.karthik.sitepulse.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.AdRenderer
import `in`.karthik.sitepulse.creative.InvoicePdf
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.AiSettingsStore
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.Billing
import `in`.karthik.sitepulse.data.Client
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Currency
import `in`.karthik.sitepulse.data.Desk
import `in`.karthik.sitepulse.data.Document
import `in`.karthik.sitepulse.data.Hint
import `in`.karthik.sitepulse.data.Lead
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Money
import `in`.karthik.sitepulse.data.OfficeAssistant
import `in`.karthik.sitepulse.data.OfficeCommands
import `in`.karthik.sitepulse.data.OfficeDrafting
import `in`.karthik.sitepulse.data.OfficeFiles
import `in`.karthik.sitepulse.data.OfficeRefused
import `in`.karthik.sitepulse.data.OfficeReminders
import `in`.karthik.sitepulse.data.OfficeReports
import `in`.karthik.sitepulse.data.OfficeState
import `in`.karthik.sitepulse.data.OfficeStore
import `in`.karthik.sitepulse.data.Paper
import `in`.karthik.sitepulse.data.PhoneAi
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.Span
import `in`.karthik.sitepulse.data.Stage
import `in`.karthik.sitepulse.data.Style
import `in`.karthik.sitepulse.data.TicketStatus
import `in`.karthik.sitepulse.data.Workflow
import `in`.karthik.sitepulse.work.OfficeVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** What every page of the business area needs. [act] runs a change, shows a refusal, and draws the page again. */
class Office(
    val store: OfficeStore, val files: OfficeFiles, val state: OfficeState, val marketing: MarketingStore, val sales: SalesStore, val sites: SiteStore, val today: LocalDate,
    val open: (String) -> Unit, val back: () -> Unit, val act: (() -> Unit) -> Boolean, val say: (String) -> Unit,
) {
    val company: Company get() = marketing.company
    fun name(clientId: String) = state.client(clientId)?.title ?: "Unknown client"
}

/** "newpayment?client=c-1&amount=50" or "invoice:i-1". */
internal class Route(text: String) {
    val name = text.substringBefore('?').substringBefore(':')
    val id = text.substringBefore('?').substringAfter(':', "")
    private val values = text.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    operator fun get(key: String) = values[key].orEmpty()
}

@Composable
fun OfficeScreen(marketing: MarketingStore, sales: SalesStore, sites: SiteStore, start: String, onLeads: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { OfficeVault.store(context) }
    val files = remember { OfficeVault.files(context) }
    val pages = remember { mutableStateListOf("home").apply { if (start.isNotEmpty() && start != "home") add(start) } }
    var version by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val loaded = remember(version) { runCatching { store.runRecurring(); store.state() } }
    val back: () -> Unit = { message = null; if (pages.size > 1) { pages.removeAt(pages.lastIndex); version++ } else onClose() }
    BackHandler(onBack = back)
    val state = loaded.getOrNull()
    if (state == null) {
        FormPage("My business", onClose) { BodyText(loaded.exceptionOrNull()?.takeIf { it is OfficeRefused }?.message ?: "The business data could not be read. Nothing was changed.", Palette.Coral) }
        return
    }
    val office = Office(store, files, state, marketing, sales, sites, store.today(),
        open = { message = null; if (it == "leads") onLeads() else { pages.add(it); version++ } }, back = back,
        act = { work -> try { work(); message = null; version++; true } catch (e: OfficeRefused) { message = e.message; false } }, say = { message = it })
    val page = pages.last()
    val route = Route(page)
    message?.let { text ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text(tr("Please check")) }, text = { Text(text) }, confirmButton = { TextButton(onClick = { message = null }) { Text(tr("Understood")) } })
    }
    androidx.compose.runtime.key(page, pages.size) {
        when (route.name) {
            "company" -> CompanyPage(office)
            "clients" -> ClientsPage(office)
            "client" -> ClientPage(office, route.id)
            "newclient" -> ClientForm(office, null)
            "editclient" -> ClientForm(office, state.client(route.id))
            "invoices" -> InvoicesPage(office)
            "invoice" -> InvoicePage(office, route.id)
            "newinvoice" -> InvoiceForm(office, null, route["client"].ifEmpty { route.id }, route["amount"])
            "editinvoice" -> InvoiceForm(office, state.invoice(route.id), "", "")
            "payments" -> PaymentsPage(office)
            "payment" -> PaymentPage(office, route.id)
            "newpayment" -> PaymentForm(office, route["client"], "", route["amount"], route["method"])
            "pay" -> PaymentForm(office, state.invoice(route.id)?.clientId.orEmpty(), route.id, "", "")
            "expenses" -> ExpensesPage(office)
            "newexpense" -> ExpenseForm(office, null, route["amount"], route["note"])
            "expense" -> ExpenseForm(office, state.expenses.firstOrNull { it.id == route.id }, "", "")
            "recurring" -> RecurringPage(office)
            "newrecurring" -> RecurringForm(office, null, route.id)
            "editrecurring" -> RecurringForm(office, state.recurring.firstOrNull { it.id == route.id }, "")
            "projects" -> ProjectsPage(office)
            "newproject" -> ProjectForm(office, null, route.id)
            "project" -> ProjectForm(office, state.projects.firstOrNull { it.id == route.id }, "")
            "tickets" -> TicketsPage(office)
            "newticket" -> TicketForm(office, route["client"].ifEmpty { route.id }, route["text"])
            "ticket" -> TicketPage(office, route.id)
            "newlead" -> LeadForm(office, route["text"])
            "reports" -> ReportsPage(office)
            "helpers" -> HelpersPage(office)
            "workflow" -> WorkflowPage(office)
            else -> HomePage(office)
        }
    }
}

// --- shared pieces ---------------------------------------------------------------------------------------------------

/** Asks once more before anything that concerns money or cannot be undone. */
@Composable
internal fun Confirm(title: String, text: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, title = { Text(tr(title)) }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
    confirmButton = { TextButton(onClick = onYes) { Text(tr(yes)) } }, dismissButton = { TextButton(onClick = onNo) { Text(tr("Cancel")) } },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(options: List<T>, chosen: T?, label: (T) -> String, onChoose: (T) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { o -> FilterChip(selected = o == chosen, onClick = { onChoose(o) }, label = { Text(tr(label(o))) }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Buttons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
internal fun ClientChoice(o: Office, chosen: String, onChoose: (String) -> Unit) {
    Caption("Client")
    val clients = o.state.clients.filter { !it.archived || it.id == chosen }
    if (clients.isEmpty()) BodyText("There is no client yet. Add one first.", Palette.Amber)
    Chips(clients.map { it.id }, chosen, { o.name(it) }, onChoose)
    TextButton(onClick = { o.open("newclient") }) { Text(tr("Add client")) }
}

/** A date as text, with the usual choices. Null text means no date. */
@Composable
internal fun DateField(label: String, text: String, choices: List<Pair<String, LocalDate>>, onChange: (String) -> Unit) {
    Field("$label (year-month-day)", text) { onChange(it) }
    Chips(choices, choices.firstOrNull { "${it.second}" == text }, { it.first }) { onChange("${it.second}") }
}
internal fun day(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim()) }.getOrNull()

internal fun paperOf(text: String, seal: String): Paper? = try { Paper.open(text, seal) } catch (e: OfficeRefused) { null }

@Composable
internal fun PaperPanel(p: Paper) = Panel {
    PanelTitle("${p.title} ${p.number}")
    Caption((listOf(p.date) + p.facts.map { "${it.first} ${it.second}" }).joinToString(", "))
    BodyText((if (p.title == "Receipt") "From " else "To ") + p.buyer, Palette.Strong)
    p.rows.forEach { BodyText("${it[0].replace("\n", ", ")}\n${it[1]} × ${it[2]} = ${it[3]}") }
    p.sums.forEach { Caption("${it.first}: ${it.second}") }
    BodyText("${p.total.first}: ${p.total.second}", Palette.Emerald)
    p.blocks.forEach { Caption("${it.first}: ${it.second.replace("\n", ", ")}") }
}

internal fun sharePdf(context: Context, o: Office, p: Paper, stamp: String = "") = Sharing.file(context, "${p.number}.pdf", InvoicePdf.create(p, { o.files.get(it) }, stamp), "application/pdf")

/** Opens WhatsApp or the share sheet with a text. The owner sends it there. */
internal fun shareMessage(context: Context, phone: String, text: String) {
    val digits = phone.filter { it.isDigit() }
    if (phone.trim().startsWith("+") && digits.length in 8..15) try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
    } catch (e: ActivityNotFoundException) { /* the share sheet below */ }
    Sharing.text(context, text)
}

// --- dashboard -------------------------------------------------------------------------------------------------------

@Composable
private fun HomePage(o: Office) {
    var span by remember { mutableStateOf(Span.MONTH) }
    var words by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    val s = o.state
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { words = it } }
    fun listen(language: String) = try {
        voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, language))
    } catch (e: ActivityNotFoundException) { answer = "This phone has no speech recognition app." }

    FormPage("My business", o.back) {
        if (o.company.name.isBlank() || (s.profile.upiId.isEmpty() && s.profile.accountNumber.isEmpty())) Panel(onClick = { o.open("company") }) { BodyText("Add your bank or UPI details, logo and terms under My company. They are printed on invoices.", Palette.Amber) }
        Field("What do you want to do?", words) { words = it }
        Buttons {
            Button(enabled = words.isNotBlank(), onClick = {
                val found = OfficeCommands.parse(words, s, o.today)
                if (found == null) answer = "I did not understand that, so I did nothing. Say for example: Payment of 5000 received from a client's name by UPI. Who owes me money? Create an invoice for a client's name."
                else { answer = found.text; words = ""; if ('?' in found.open) o.open(found.open) }
            }) { Text(tr("Prepare")) }
            OutlinedButton(onClick = { listen("en-IN") }) { Text(tr("Speak English")) }
            OutlinedButton(onClick = { listen("ta-IN") }) { Text(tr("Speak Tamil")) }
        }
        answer?.let { Panel { BodyText(it) } }
        val reminders = remember(s) { OfficeReminders.all(s, o.today).map { it.second } }
        if (reminders.isNotEmpty()) Panel { PanelTitle("Needs attention"); reminders.take(8).forEach { BodyText("• $it", Palette.Amber) }; if (reminders.size > 8) Caption("and ${reminders.size - 8} more") }
        Chips(Span.entries.toList(), span, { it.label }) { span = it }
        PeriodPanels(o, span)
        listOf(
            Triple("workflow", "From enquiry to support", "The next step for each lead and client."),
            Triple("clients", "Clients", "${s.clients.count { !it.archived }} clients with contacts, documents and history."),
            Triple("invoices", "Invoices", "${s.invoices.count { !it.issued }} drafts, ${s.invoices.count { s.due(it) > 0 }} open, ${s.invoices.count { s.overdue(it, o.today) }} overdue"),
            Triple("payments", "Payments", "${s.payments.count { it.valid && it.checkedOn == null }} not compared with the bank or cash box yet"),
            Triple("expenses", "Expenses", "What your business spends."),
            Triple("recurring", "Recurring bills and renewals", "${s.recurring.count { it.active }} active. Each period becomes a draft."),
            Triple("projects", "Projects", "${s.projects.count { it.status.name != "DELIVERED" }} open"),
            Triple("tickets", "Support", "${s.tickets.count { it.status.open }} open tickets"),
            Triple("helpers", "Helpers", "Next steps and message drafts from your records. Works without internet."),
            Triple("reports", "Reports and exports", "Revenue, profit, open money, and tables for your accountant."),
            Triple("company", "My company", "Address, tax numbers, bank, UPI, logo, signature and terms."),
        ).forEach { (page, title, text) -> Panel(onClick = { o.open(page) }) { PanelTitle(title); Caption(text) } }
        Caption("Stored encrypted on this phone only. Save a backup under More > Backup.")
    }
}

@Composable
internal fun PeriodPanels(o: Office, span: Span) {
    val (from, to) = OfficeReports.range(span, o.today, o.state.profile.yearStart)
    val all = remember(o.state, span) { OfficeReports.periods(o.state, from, to, o.today) }
    if (all.isEmpty()) Panel { BodyText("There are no invoices, payments or expenses yet.") }
    all.forEach { p ->
        fun m(v: Long) = Money(v, p.currency).toString()
        Panel {
            PanelTitle("${p.currency.name}, ${tr(span.label).lowercase()}")
            BodyText("Invoiced without tax ${m(p.revenue)}\nExpenses ${m(p.expenses)}")
            BodyText("Profit ${m(p.profit)}", if (p.profit >= 0) Palette.Emerald else Palette.Coral)
            BodyText("Received ${m(p.received)}" + (if (p.refunded > 0) ", refunded ${m(p.refunded)}" else "") + ", cash result ${m(p.cash)}")
            BodyText("Open now ${m(p.receivable)}" + (if (p.overdue > 0) ", overdue ${m(p.overdue)}" else "") + if (p.advances > 0) ", advances ${m(p.advances)}" else "", if (p.overdue > 0) Palette.Amber else Palette.Body)
            if (p.tax > 0) Caption("Tax on these invoices: ${m(p.tax)}. It is not your revenue.")
        }
    }
}

@Composable
private fun ReportsPage(o: Office) {
    val context = LocalContext.current
    var span by remember { mutableStateOf(Span.YEAR) }
    val (from, to) = OfficeReports.range(span, o.today, o.state.profile.yearStart)
    FormPage("Reports and exports", o.back) {
        Chips(Span.entries.toList(), span, { it.label }) { span = it }
        Caption("$from to $to")
        PeriodPanels(o, span)
        OfficeReports.periods(o.state, from, to, o.today).forEach { p ->
            val months = OfficeReports.months(o.state, p.currency, o.today)
            Panel {
                PanelTitle("Invoiced per month, ${p.currency.name}")
                if (months.any { it.second > 0 }) BarChart(months.map { (m, v) -> Bar(m, v.coerceAtLeast(0) / 100, Money(v, p.currency).toString()) }, "Invoiced per month in ${p.currency.name}") else BodyText("Nothing in the last 12 months.")
            }
            if (p.receivable > 0) Panel { PanelTitle("Open money by age, ${p.currency.name}"); listOf("Not due yet", "1 to 30 days late", "31 to 60 days late", "More than 60 days late").zip(p.ages).forEach { (l, v) -> BodyText("$l: ${Money(v, p.currency)}") } }
        }
        fun share(name: String, text: String) = Sharing.file(context, "$name-$from-$to.csv", text.toByteArray(), "text/csv")
        Buttons {
            OutlinedButton(onClick = { share("invoices", OfficeReports.invoicesCsv(o.state, from, to, o.today)) }) { Text(tr("Export invoices")) }
            OutlinedButton(onClick = { share("payments", OfficeReports.paymentsCsv(o.state, from, to)) }) { Text(tr("Export payments")) }
            OutlinedButton(onClick = { share("expenses", OfficeReports.expensesCsv(o.state, from, to)) }) { Text(tr("Export expenses")) }
        }
        Caption("The tables contain names of clients. Share them only with people who may see them. Profit is invoiced money without tax minus expenses, before income tax.")
    }
}

// --- workflow and helpers --------------------------------------------------------------------------------------------

@Composable
private fun WorkflowPage(o: Office) {
    val leads = remember(o.state) { o.sales.leads() }
    val quotes = remember(o.state) { o.sales.quotes() }
    var accepting by remember { mutableStateOf<String?>(null) }
    FormPage("From enquiry to support", o.back) {
        Buttons { Button(onClick = { o.open("newlead") }) { Text(tr("New enquiry")) }; OutlinedButton(onClick = { o.open("leads") }) { Text(tr("Leads and quotations")) } }
        val waiting = quotes.filter { q -> o.state.invoices.none { it.origin == "quote:${q.number}" && it.cancelledAt == null } && leads.any { it.id == q.leadId } }
        if (waiting.isNotEmpty()) Caption("Quotations without an answer")
        waiting.forEach { q ->
            Panel {
                PanelTitle("${q.number}, ${q.customer}")
                BodyText("${q.type.title}, ${Money(q.total, q.currency)}")
                Button(onClick = { accepting = q.number }) { Text(tr("The customer accepted")) }
            }
        }
        val rows = o.state.clients.filter { !it.archived }.map { c -> c.title to Workflow.steps(o.state, leads.firstOrNull { it.id == c.leadId }, c, quotes) } +
            leads.filter { l -> l.stage != Stage.LOST && o.state.clients.none { it.leadId == l.id } }.map { l -> l.name to Workflow.steps(o.state, l, null, quotes) }
        if (rows.isEmpty()) BodyText("Nothing here yet. Begin with a new enquiry.")
        rows.forEach { (name, steps) ->
            val next = steps.firstOrNull { !it.done }
            Panel {
                PanelTitle(name)
                BodyText(steps.joinToString("  ") { (if (it.done) "✓ " else "○ ") + tr(it.title) })
                if (next == null) BodyText("Everything is running.", Palette.Emerald) else TextButton(onClick = { o.open(next.open) }) { Text("${tr("Next")}: ${tr(next.title)}") }
            }
        }
    }
    accepting?.let { number ->
        val q = quotes.first { it.number == number }; val lead = leads.first { it.id == q.leadId }
        Confirm("Did the customer accept?", "${q.number}, ${q.customer}, ${Money(q.total, q.currency)}.\n\nThe lead becomes a client and is marked as won. An invoice draft is written. It is not issued and not sent.", "Yes, accepted", { accepting = null }) {
            accepting = null
            var id = ""
            if (o.act { id = o.store.acceptQuote(q, lead).id; o.sales.saveLead(lead.copy(stage = Stage.WON), System.currentTimeMillis()) }) o.open("invoice:$id")
        }
    }
}

@Composable
private fun LeadForm(o: Office, text: String) {
    var name by remember { mutableStateOf(Regex("(?i)from ([\\p{L}\\p{M} .]{2,40}?)(?: about| for| on|,|$)").find(text)?.groupValues?.get(1)?.trim().orEmpty()) }
    var phone by remember { mutableStateOf(Regex("\\+?\\d[\\d ]{8,15}").find(text)?.value?.trim().orEmpty()) }
    var need by remember { mutableStateOf(text) }
    var product by remember { mutableStateOf(`in`.karthik.sitepulse.data.CommandParser.findProduct(" ${text.lowercase()} ", o.marketing.products())?.name.orEmpty()) }
    FormPage("New enquiry", o.back) {
        Field("Name", name) { name = it }
        Field("Phone with country code", phone) { phone = it }
        LongField("What does the customer need?", need) { need = it }
        Caption("Interested in")
        Chips(o.marketing.products().map { it.name }, product, { it }) { product = if (product == it) "" else it }
        Button(onClick = {
            if (name.isBlank()) o.say("Enter a name.") else {
                val now = System.currentTimeMillis()
                o.sales.saveLead(Lead("l$now", name.trim(), phone = phone.trim(), need = need.trim(), product = product, createdAt = now), now); o.back()
            }
        }) { Text(tr("Save")) }
    }
}

@Composable
private fun HelpersPage(o: Office) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var desk by remember { mutableStateOf(Desk.COLLECTION) }
    val leads = remember(o.state) { o.sales.leads() }
    val now = System.currentTimeMillis()
    val hints = remember(o.state, desk) {
        OfficeAssistant.advise(desk, o.state, leads, o.sales.quotes(), o.company, now, o.today, o.sites.sites().mapNotNull { site -> o.sites.latestDoctorReport(site.url)?.let { site.url to it.headline } }.toMap())
    }
    var texts by remember(hints) { mutableStateOf(hints.map { it.message }) }
    var asking by remember(hints) { mutableStateOf<Int?>(null) }
    // Off until the owner allows it. The choice is not part of a backup, so a new phone asks again.
    val ai = remember { `in`.karthik.sitepulse.data.PrefsKeyValueStore(context, "office_ai") }
    var allowed by remember { mutableStateOf(ai.get("office") == "1") }
    var style by remember { mutableStateOf(Style.CLEARER) }
    var busy by remember { mutableStateOf(false) }
    FormPage("Helpers", o.back) {
        Caption("They read your records on this phone and write drafts. They never send, issue or book anything.")
        Chips(Desk.entries.toList(), desk, { it.label }) { desk = it }
        BodyText(desk.purpose)
        SwitchRow("Allow drafting with my AI", allowed) { allowed = it; ai.put("office", if (it) "1" else null) }
        Caption(if (allowed) "Before each request you see the exact text that is sent. Nothing is sent to customers." else "Off. All drafts are written on this phone without internet.")
        if (allowed) Chips(Style.entries.toList(), style, { it.label }) { style = it }
        if (hints.isEmpty()) Panel { BodyText("Nothing to do here at the moment.", Palette.Emerald) }
        hints.forEachIndexed { i, h: Hint ->
            Panel {
                PanelTitle(h.title)
                Caption(h.reason)
                val message = texts.getOrElse(i) { "" }
                if (h.message.isNotEmpty()) LongField("Message", message) { new -> texts = texts.mapIndexed { n, t -> if (n == i) new else t } }
                Buttons {
                    if (h.message.isNotEmpty()) Button(onClick = { shareMessage(context, h.phone, message) }) { Text(tr("Share")) }
                    if (allowed && h.message.isNotEmpty()) TextButton(enabled = !busy, onClick = { asking = i }) { Text(tr(if (busy) "Working…" else "Improve with AI")) }
                    if (h.open.isNotEmpty()) TextButton(onClick = { o.open(h.open) }) { Text(tr("Open")) }
                }
            }
        }
    }
    asking?.let { i ->
        val safe = remember(i, texts[i]) { OfficeDrafting.prepare(texts[i], o.state, leads, o.company) }
        Confirm("Send this text to your AI?", "${safe.sent}\n\nThis is everything that is sent. The marks stand for names, amounts, dates and numbers, which stay on this phone. Look for anything else that is private. On a free plan the provider may read the text.", "Send to my AI", { asking = null }) {
            asking = null
            val settings = AiSettingsStore(context).load()
            if (settings == null) { o.say("Connect an AI provider under More first. Your draft works without it."); return@Confirm }
            busy = true
            scope.launch {
                val drafting = OfficeDrafting({ allowed }) { system, text ->
                    if (!AiSettingsStore(context).take(System.currentTimeMillis() / 86_400_000)) throw BackendException("Today's limit of ${AiSettingsStore.DAILY} AI requests is reached.")
                    PhoneAi(settings).complete(system, text)
                }
                val result = withContext(Dispatchers.IO) { drafting.draft(texts[i], safe, style) }
                texts = texts.mapIndexed { n, t -> if (n == i) result.text else t }
                o.say(result.note ?: "The draft is ready. Read it before you share it.")
                busy = false
            }
        }
    }
}

// --- clients ---------------------------------------------------------------------------------------------------------

@Composable
private fun ClientsPage(o: Office) {
    var search by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(false) }
    val leads = remember(o.state) { o.sales.leads().filter { l -> l.stage != Stage.LOST && o.state.clients.none { it.leadId == l.id } } }
    FormPage("Clients", o.back) {
        Button(onClick = { o.open("newclient") }) { Text(tr("Add client")) }
        if (o.state.clients.size > 5) Field("Search", search) { search = it }
        val shown = o.state.clients.filter { it.archived == hidden && search.trim().lowercase() in "${it.title} ${it.phone} ${it.email}".lowercase() }
        if (shown.isEmpty()) BodyText("No clients here.")
        shown.forEach { c -> Panel(onClick = { o.open("client:${c.id}") }) { PanelTitle(c.title); Balance(o, c) } }
        if (o.state.clients.any { it.archived }) TextButton(onClick = { hidden = !hidden }) { Text(tr(if (hidden) "Show current clients" else "Show hidden clients")) }
        if (leads.isNotEmpty()) {
            Caption("Leads that are not clients yet")
            leads.take(10).forEach { l -> TextButton(onClick = { var id = ""; if (o.act { id = o.store.fromLead(l).id }) o.open("client:$id") }) { Text("${l.name}: ${tr("make a client")}") } }
        }
    }
}

@Composable
private fun Balance(o: Office, c: Client) {
    val all = o.state.balance(c.id)
    if (all.isEmpty()) Caption("Nothing open") else all.forEach { (owes, ahead) -> BodyText(listOfNotNull("Owes $owes".takeIf { owes.minor > 0 }, "Paid $ahead in advance".takeIf { ahead.minor > 0 }).joinToString(", "), if (owes.minor > 0) Palette.Amber else Palette.Emerald) }
}

@Composable
private fun ClientForm(o: Office, original: Client?) {
    var c by remember { mutableStateOf(original ?: Client("", "")) }
    FormPage(if (original == null) "New client" else "Edit client", o.back) {
        Field("Name of the person", c.name) { c = c.copy(name = it) }
        Field("Business", c.business) { c = c.copy(business = it) }
        Field("Phone with country code", c.phone) { c = c.copy(phone = it) }
        Field("Email", c.email) { c = c.copy(email = it) }
        LongField("Address", c.address) { c = c.copy(address = it) }
        Field("GSTIN of the client (optional)", c.gstin) { c = c.copy(gstin = it.uppercase().trim()) }
        Caption("Currency")
        Chips(Currency.entries.toList(), c.currency, { it.name }) { c = c.copy(currency = it) }
        Button(onClick = { if (o.act { o.store.saveClient(c.copy(name = c.name.trim(), business = c.business.trim(), phone = c.phone.trim(), email = c.email.trim(), address = c.address.trim())) }) o.back() }) { Text(tr("Save")) }
    }
}

@Composable
private fun ClientPage(o: Office, id: String) {
    val context = LocalContext.current
    val c = o.state.client(id) ?: return FormPage("Client", o.back) { BodyText("This client does not exist.") }
    var note by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf<`in`.karthik.sitepulse.data.Contact?>(null) }
    var removing by remember { mutableStateOf(false) }
    val leads = remember(o.state) { o.sales.leads() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) o.act {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Document"
            val bytes = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readNBytes(OfficeFiles.MOST + 1) } }.getOrNull() ?: throw OfficeRefused("The file could not be opened.")
            val key = "doc-${java.util.UUID.randomUUID()}"
            o.files.put(key, bytes)
            o.store.saveClient(c.copy(documents = c.documents + Document(key, name.take(120), context.contentResolver.getType(uri) ?: "application/octet-stream", System.currentTimeMillis())))
        }
    }
    FormPage(c.title, o.back) {
        Panel {
            if (c.phone.isNotBlank()) BodyText(c.phone); if (c.email.isNotBlank()) BodyText(c.email); if (c.address.isNotBlank()) BodyText(c.address); if (c.gstin.isNotBlank()) Caption("GSTIN ${c.gstin}")
            Balance(o, c)
            Buttons {
                TextButton(onClick = { o.open("editclient:$id") }) { Text(tr("Edit")) }
                if (c.phone.isNotBlank()) TextButton(onClick = { try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(c.phone)))) } catch (e: ActivityNotFoundException) { o.say("No app on this phone can do this.") } }) { Text(tr("Call")) }
            }
        }
        val steps = Workflow.steps(o.state, leads.firstOrNull { it.id == c.leadId }, c, o.sales.quotes())
        Panel { PanelTitle("From enquiry to support"); BodyText(steps.joinToString("  ") { (if (it.done) "✓ " else "○ ") + tr(it.title) }) }
        Buttons {
            Button(onClick = { o.open("newinvoice:$id") }) { Text(tr("New invoice")) }
            OutlinedButton(onClick = { o.open("newpayment?client=$id") }) { Text(tr("Record payment")) }
            OutlinedButton(onClick = { o.open("newproject:$id") }) { Text(tr("New project")) }
            OutlinedButton(onClick = { o.open("newticket:$id") }) { Text(tr("New ticket")) }
            OutlinedButton(onClick = { o.open("newrecurring:$id") }) { Text(tr("New recurring bill")) }
        }
        o.state.invoices.filter { it.clientId == id }.forEach { i -> InvoiceRow(o, i) }
        o.state.projects.filter { it.clientId == id }.forEach { p -> Panel(onClick = { o.open("project:${p.id}") }) { PanelTitle(p.title); Caption(p.status.label + (p.progress?.let { ", $it%" } ?: "")) } }
        o.state.tickets.filter { it.clientId == id && it.status.open }.forEach { t -> Panel(onClick = { o.open("ticket:${t.id}") }) { PanelTitle("${t.number} ${t.title}"); Caption("${t.priority.label}, ${t.status.label}") } }
        Panel {
            PanelTitle("Contacts")
            c.contacts.forEach { p -> BodyText(listOf(p.name, p.role, p.phone, p.email).filter { it.isNotBlank() }.joinToString(", ")); TextButton(onClick = { o.act { o.store.saveClient(c.copy(contacts = c.contacts - p)) } }) { Text("${tr("Remove")} ${p.name}", color = Palette.Coral) } }
            val new = contact
            if (new == null) TextButton(onClick = { contact = `in`.karthik.sitepulse.data.Contact("") }) { Text(tr("Add contact")) } else {
                Field("Name", new.name) { contact = new.copy(name = it) }; Field("Role", new.role) { contact = new.copy(role = it) }; Field("Phone", new.phone) { contact = new.copy(phone = it) }; Field("Email", new.email) { contact = new.copy(email = it) }
                Button(enabled = new.name.isNotBlank(), onClick = { if (o.act { o.store.saveClient(c.copy(contacts = c.contacts + new)) }) contact = null }) { Text(tr("Save")) }
            }
        }
        Panel {
            PanelTitle("Software and websites")
            Chips(o.marketing.products().map { it.name }.plus(c.software).distinct(), null, { (if (it in c.software) "✓ " else "") + it }) { n -> o.act { o.store.saveClient(c.copy(software = if (n in c.software) c.software - n else c.software + n)) } }
            Caption("Monitored websites of this client")
            Chips(o.sites.sites(), null, { (if (it.url in c.sites) "✓ " else "") + it.name }) { site -> o.act { o.store.saveClient(c.copy(sites = if (site.url in c.sites) c.sites - site.url else c.sites + site.url)) } }
        }
        Panel {
            PanelTitle("Documents")
            c.documents.forEach { d ->
                BodyText(d.name)
                Buttons {
                    TextButton(onClick = { o.files.get(d.id)?.let { Sharing.file(context, d.name, it, d.mime) } ?: o.say("This document cannot be opened on this phone.") }) { Text(tr("Share")) }
                    TextButton(onClick = { o.act { o.store.saveClient(c.copy(documents = c.documents - d)); o.files.delete(d.id) } }) { Text(tr("Delete"), color = Palette.Coral) }
                }
            }
            OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text(tr("Add document")) }
            Caption("Encrypted on this phone, at most 5 MB each.")
        }
        Panel {
            PanelTitle("History")
            LongField("Add a note", note) { note = it }
            Button(enabled = note.isNotBlank(), onClick = { if (o.act { o.store.note(id, note) }) note = "" }) { Text(tr("Save note")) }
            OfficeReports.timeline(o.state, id).take(40).forEach { BodyText("${formatTime(it.at)}  ${it.text}") }
        }
        if (c.archived) TextButton(onClick = { o.act { o.store.saveClient(c.copy(archived = false)) } }) { Text(tr("Show this client again")) } else TextButton(onClick = { removing = true }) { Text(tr("Remove client"), color = Palette.Coral) }
    }
    if (removing) Confirm("Remove this client?", "A client with invoices or payments is only hidden, because the books must stay complete. Otherwise the client, its drafts, projects, tickets and documents are deleted.", "Remove", { removing = false }) {
        removing = false
        if (o.act { if (o.store.removeClient(id)) c.documents.forEach { o.files.delete(it.id) } }) o.back()
    }
}

// --- my company ------------------------------------------------------------------------------------------------------

@Composable
private fun CompanyPage(o: Office) {
    val context = LocalContext.current
    var c by remember { mutableStateOf(o.company) }
    var p by remember { mutableStateOf(o.state.profile) }
    var due by remember { mutableStateOf("${p.dueDays}") }
    var target by remember { mutableStateOf("logo") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) o.act {
            val image = loadPicture(context, uri) ?: throw OfficeRefused("The picture could not be opened.")
            val scale = minOf(600f / image.width, 300f / image.height, 1f)
            val small = android.graphics.Bitmap.createScaledBitmap(image, (image.width * scale).toInt().coerceAtLeast(1), (image.height * scale).toInt().coerceAtLeast(1), true)
            val bytes = Sharing.encode(small, `in`.karthik.sitepulse.creative.ImageFormat.PNG)
            val key = OfficeFiles.pictureName(bytes)
            o.files.put(key, bytes)
            p = if (target == "logo") p.copy(logo = key) else p.copy(signature = key)
        }
    }
    @Composable fun Picture(label: String, key: String, which: String) {
        Caption(label)
        remember(key) { o.files.get(key)?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } }?.let { Image(it.asImageBitmap(), contentDescription = label, modifier = Modifier.size(160.dp, 80.dp)) }
        Buttons {
            OutlinedButton(onClick = { target = which; pick.launch("image/*") }) { Text(tr("Choose picture")) }
            if (key.isNotEmpty()) TextButton(onClick = { p = if (which == "logo") p.copy(logo = "") else p.copy(signature = "") }) { Text(tr("Remove"), color = Palette.Coral) }
        }
    }
    FormPage("My company", o.back) {
        Caption("Empty fields are not printed. Issued invoices keep the details they were issued with.")
        Field("Business name", c.name) { c = c.copy(name = it) }
        Field("Slogan", c.tagline) { c = c.copy(tagline = it) }
        Field("Phone with country code", c.phone) { c = c.copy(phone = it) }
        if (c.phone.isNotBlank() && `in`.karthik.sitepulse.data.CampaignWriter.whatsApp(c, "x") == null) BodyText("Start with + and the country code, otherwise there is no WhatsApp link.", Palette.Amber)
        Field("Email", c.email) { c = c.copy(email = it) }
        Field("Website", c.website) { c = c.copy(website = it) }
        LongField("Address", c.address) { c = c.copy(address = it) }
        Picture("Logo", p.logo, "logo"); Picture("Signature", p.signature, "signature")
        Field("GSTIN (only if you are registered)", p.gstin) { p = p.copy(gstin = it.uppercase().trim()) }
        Field("PAN", p.pan) { p = p.copy(pan = it.uppercase().trim()) }
        Field("Tax number on quotations (optional)", c.taxId) { c = c.copy(taxId = it) }
        Caption("Bank and UPI. Never enter a PIN or password here.")
        Field("Account name", p.accountName) { p = p.copy(accountName = it) }
        Field("Account number or IBAN", p.accountNumber) { p = p.copy(accountNumber = it.uppercase()) }
        Field("Bank", p.bankName) { p = p.copy(bankName = it) }
        Field("IFSC", p.ifsc) { p = p.copy(ifsc = it.uppercase().trim()) }
        Field("UPI ID", p.upiId) { p = p.copy(upiId = it.trim()) }
        Field("Name for UPI (empty: business name)", p.upiName) { p = p.copy(upiName = it) }
        Caption("Links")
        Field("WhatsApp number", p.whatsapp) { p = p.copy(whatsapp = it.trim()) }
        Field("Instagram", p.instagram) { p = p.copy(instagram = it.trim()) }
        Field("LinkedIn", p.linkedin) { p = p.copy(linkedin = it.trim()) }
        Field("Facebook", p.facebook) { p = p.copy(facebook = it.trim()) }
        Caption("Invoices")
        LongField("Payment terms", p.terms) { p = p.copy(terms = it) }
        Field("Days to pay", due, number = true) { due = it }
        Field("Start of the invoice number", p.prefix) { p = p.copy(prefix = it.uppercase().trim()) }
        Chips(listOf(4, 1), p.yearStart, { if (it == 4) "Business year from April" else "Calendar year" }) { p = p.copy(yearStart = it) }
        Button(onClick = {
            val days = due.toIntOrNull()?.takeIf { it in 0..365 }
            if (days == null) o.say("Enter how many days your clients have to pay, from 0 to 365.")
            else if (o.act { o.store.saveProfile(p.copy(dueDays = days, accountName = p.accountName.trim(), accountNumber = p.accountNumber.trim(), bankName = p.bankName.trim(), upiName = p.upiName.trim(), terms = p.terms.trim())) }) {
                o.marketing.company = Company(c.name.trim(), c.phone.trim(), c.email.trim(), c.website.trim(), c.address.trim(), c.taxId.trim(), c.tagline.trim()); o.back()
            }
        }) { Text(tr("Save")) }
    }
}
