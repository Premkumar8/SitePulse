package `in`.karthik.sitepulse.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.AdRenderer
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.Billing
import `in`.karthik.sitepulse.data.ClientProject
import `in`.karthik.sitepulse.data.Currency
import `in`.karthik.sitepulse.data.Every
import `in`.karthik.sitepulse.data.Expense
import `in`.karthik.sitepulse.data.Invoice
import `in`.karthik.sitepulse.data.Line
import `in`.karthik.sitepulse.data.Money
import `in`.karthik.sitepulse.data.OfficeRefused
import `in`.karthik.sitepulse.data.OfficeStore
import `in`.karthik.sitepulse.data.PayMethod
import `in`.karthik.sitepulse.data.Priority
import `in`.karthik.sitepulse.data.ProjectStatus
import `in`.karthik.sitepulse.data.Recurring
import `in`.karthik.sitepulse.data.TaxMode
import `in`.karthik.sitepulse.data.TicketStatus
import `in`.karthik.sitepulse.data.Upi

// --- invoices --------------------------------------------------------------------------------------------------------

@Composable
internal fun InvoiceRow(o: Office, i: Invoice) = Panel(onClick = { o.open("invoice:${i.id}") }) {
    val label = o.state.label(i, o.today)
    PanelTitle(if (i.issued) i.number else "Draft")
    BodyText("${o.name(i.clientId)}, ${Money(i.totals.total, i.currency)}")
    BodyText(label + if (o.state.due(i) > 0) ", open ${Money(o.state.due(i), i.currency)}, due ${i.dueOn}" else "", if ("verdue" in label) Palette.Coral else if (label == "Paid") Palette.Emerald else Palette.Body)
}

@Composable
internal fun InvoicesPage(o: Office) {
    val filters = listOf<Pair<String, (Invoice) -> Boolean>>("All" to { true }, "Drafts" to { !it.issued }, "Unpaid" to { o.state.due(it) > 0 }, "Overdue" to { o.state.overdue(it, o.today) }, "Paid" to { it.valid && o.state.due(it) <= 0 })
    var filter by remember { mutableStateOf("All") }
    FormPage("Invoices", o.back) {
        Button(onClick = { o.open("newinvoice") }) { Text(tr("New invoice")) }
        Chips(filters.map { it.first }, filter, { it }) { filter = it }
        val shown = o.state.invoices.filter(filters.first { it.first == filter }.second).sortedWith(compareBy<Invoice> { it.issued }.thenByDescending { it.number })
        if (shown.isEmpty()) BodyText("No invoices here.")
        shown.take(200).forEach { InvoiceRow(o, it) }
    }
}

internal class LineDraft(l: Line? = null) {
    var description by mutableStateOf(l?.description.orEmpty()); var quantity by mutableStateOf(l?.let { Billing.plain(it.quantity) } ?: "1"); var price by mutableStateOf(l?.let { Billing.plain(it.price) }.orEmpty())
    var discount by mutableStateOf(l?.discount?.takeIf { it > 0 }?.let { Billing.plain(it.toLong()) }.orEmpty()); var tax by mutableStateOf(l?.taxRate?.takeIf { it > 0 }?.let { Billing.plain(it.toLong()) }.orEmpty()); var code by mutableStateOf(l?.code.orEmpty())

    fun line(): Line {
        fun wrong(what: String): Nothing = throw OfficeRefused(what)
        if (description.isBlank()) wrong("Each line needs a description.")
        return Line(description.trim(), Billing.hundredths(quantity) ?: wrong("Enter the quantity as a number, such as 1 or 2.5."), Money.parse(price) ?: wrong("Enter the price as a number, such as 25000."),
            Billing.percent(discount) ?: wrong("Enter the discount as a percentage from 0 to 100."), Billing.percent(tax) ?: wrong("Enter the tax as a percentage, such as 18."), code.trim())
    }
}

@Composable
internal fun LineEditor(lines: MutableList<LineDraft>, taxed: Boolean) {
    lines.forEach { l ->
        Panel {
            LongField("Description", l.description) { l.description = it }
            Field("Quantity", l.quantity, number = true) { l.quantity = it }
            Field("Price each", l.price, number = true) { l.price = it }
            Field("Discount in % (optional)", l.discount, number = true) { l.discount = it }
            if (taxed) { Field("Tax in %", l.tax, number = true) { l.tax = it }; Field("HSN or SAC code (optional)", l.code) { l.code = it } }
            if (lines.size > 1) TextButton(onClick = { lines.remove(l) }) { Text(tr("Remove"), color = Palette.Coral) }
        }
    }
    OutlinedButton(onClick = { lines.add(LineDraft()) }) { Text(tr("Add line")) }
}

@Composable
internal fun InvoiceForm(o: Office, original: Invoice?, clientId: String, amount: String) {
    var client by remember { mutableStateOf(original?.clientId ?: clientId) }
    var currency by remember { mutableStateOf(original?.currency ?: o.state.client(clientId)?.currency ?: Currency.INR) }
    val lines = remember { mutableStateListOf<LineDraft>().apply { if (original == null) add(LineDraft().also { it.price = amount }) else addAll(original.lines.map { LineDraft(it) }) } }
    var mode by remember { mutableStateOf(original?.taxMode ?: TaxMode.NONE) }
    var discount by remember { mutableStateOf(original?.discount?.takeIf { it > 0 }?.let { Billing.plain(it) }.orEmpty()) }
    var whole by remember { mutableStateOf(original?.wholeUnits ?: false) }
    var days by remember { mutableStateOf("${original?.dueDays ?: o.state.profile.dueDays}") }
    var terms by remember { mutableStateOf(original?.terms ?: o.state.profile.terms) }
    var note by remember { mutableStateOf(original?.note.orEmpty()) }
    fun build(): Invoice = (original ?: Invoice("", "", currency, emptyList())).copy(
        clientId = client, currency = currency, lines = lines.map { it.line() }, discount = if (discount.isBlank()) 0 else Money.parse(discount) ?: throw OfficeRefused("Enter the discount as an amount, such as 500."),
        taxMode = mode, wholeUnits = whole, dueDays = days.toIntOrNull()?.takeIf { it in 0..365 } ?: throw OfficeRefused("Enter the days to pay, from 0 to 365."), terms = terms.trim(), note = note.trim())
    FormPage(if (original == null) "New invoice" else "Edit draft", o.back) {
        ClientChoice(o, client) { client = it; if (original == null) currency = o.state.client(it)?.currency ?: currency }
        Chips(Currency.entries.toList(), currency, { it.name }) { currency = it }
        Caption("Tax")
        Chips(TaxMode.entries.toList(), mode, { it.label }) { mode = it }
        if (mode == TaxMode.CGST_SGST || mode == TaxMode.IGST) Caption(if (o.state.profile.gstin.isEmpty()) "GST needs your GSTIN under My company. Without a registration you may not charge GST." else "Same state: CGST and SGST. Other state: IGST. Ask your accountant if you are not sure.")
        LineEditor(lines, mode != TaxMode.NONE)
        Field("Discount on everything, as an amount (optional)", discount, number = true) { discount = it }
        SwitchRow("Round to whole units", whole) { whole = it }
        Field("Days to pay", days, number = true) { days = it }
        LongField("Note on the invoice (optional)", note) { note = it }
        LongField("Payment terms", terms) { terms = it }
        runCatching { build().totals }.getOrNull()?.let { t -> BodyText("Total ${Money(t.total, currency)}" + if (t.tax > 0) ", of which tax ${Money(t.tax, currency)}" else "", Palette.Emerald) }
        Button(onClick = { var id = ""; if (o.act { id = o.store.saveDraft(build()).id }) { o.back(); if (original == null) o.open("invoice:$id") } }) { Text(tr("Save draft")) }
        Caption("A draft has no number. You see the finished page before you issue it.")
    }
}

@Composable
internal fun InvoicePage(o: Office, id: String) {
    val context = LocalContext.current
    val i = o.state.invoice(id) ?: return FormPage("Invoice", o.back) { BodyText("This invoice does not exist.") }
    var asking by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf(false) }
    val paper = remember(o.state) { if (i.issued) paperOf(i.paper, i.seal) else runCatching { o.store.preview(id, o.company) }.getOrNull() }
    FormPage(if (i.issued) i.number else "Draft", o.back) {
        BodyText(o.state.label(i, o.today) + if (o.state.due(i) > 0) ", open ${Money(o.state.due(i), i.currency)}" else "", if (o.state.overdue(i, o.today)) Palette.Coral else Palette.Strong)
        if (i.cancelledAt != null) BodyText("Cancelled ${formatTime(i.cancelledAt)}: ${i.cancelReason}", Palette.Amber)
        if (paper == null) BodyText("This document was changed after it was issued, or cannot be shown. Restore it from a backup.", Palette.Coral) else PaperPanel(paper)
        if (!i.issued) {
            val problems = OfficeStore.issueProblems(o.state, i, o.company)
            problems.forEach { BodyText(it, Palette.Amber) }
            Buttons {
                Button(enabled = problems.isEmpty(), onClick = { asking = "issue" }) { Text(tr("Issue invoice")) }
                OutlinedButton(onClick = { o.open("editinvoice:$id") }) { Text(tr("Edit")) }
                if (paper != null) OutlinedButton(onClick = { sharePdf(context, o, paper, "DRAFT") }) { Text(tr("Preview PDF")) }
                TextButton(onClick = { asking = "delete" }) { Text(tr("Delete draft"), color = Palette.Coral) }
            }
        } else Buttons {
            if (paper != null) Button(onClick = { sharePdf(context, o, paper, if (i.cancelledAt != null) "CANCELLED" else "") }) { Text(tr("Share PDF")) }
            if (o.state.due(i) > 0) OutlinedButton(onClick = { o.open("pay:$id") }) { Text(tr("Record payment")) }
            if (i.valid && o.state.paid(id) == 0L) TextButton(onClick = { asking = "cancel" }) { Text(tr("Cancel invoice"), color = Palette.Coral) }
        }
        val due = o.state.due(i)
        if (due > 0) {
            val link = if (i.currency == Currency.INR) Upi.link(o.state.profile, o.company, due, i.number) else ""
            if (link.isNotEmpty()) Panel {
                PanelTitle("Pay by UPI")
                if (qr) remember(link) { AdRenderer.qr(link) }?.let { Image(it.asImageBitmap(), contentDescription = "UPI code for ${Money(due, i.currency)}", modifier = Modifier.size(220.dp)) }
                Buttons {
                    OutlinedButton(onClick = { qr = !qr }) { Text(tr(if (qr) "Hide code" else "Show code")) }
                    OutlinedButton(onClick = {
                        // The answer of a UPI app is ignored on purpose. Only the bank shows whether money arrived.
                        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))); o.say("Whether money arrived is shown only by your bank. Look there, and then record the payment.") } catch (e: ActivityNotFoundException) { o.say("There is no UPI app on this phone.") }
                    }) { Text(tr("Open UPI app")) }
                }
                Caption("The invoice stays open until you record the payment yourself.")
            }
            o.state.payments.filter { it.clientId == i.clientId && it.currency == i.currency && o.state.unused(it) > 0 }.forEach { p ->
                Panel { BodyText("${p.number} has ${Money(o.state.unused(p), p.currency)} left as an advance."); TextButton(onClick = { asking = "advance:${p.id}" }) { Text(tr("Use the advance")) } }
            }
        }
        val used = o.state.allocations.filter { it.invoiceId == id }
        if (used.isNotEmpty()) Panel { PanelTitle("Payments"); used.forEach { a -> val p = o.state.payment(a.paymentId)!!; TextButton(onClick = { o.open("payment:${p.id}") }) { Text("${p.number}, ${p.date}: ${Money(a.amount, i.currency)}" + if (p.valid) "" else " (taken back)") } } }
    }
    when {
        asking == "issue" -> Confirm("Issue this invoice?", "${o.name(i.clientId)}, ${Money(i.totals.total, i.currency)}, due in ${i.dueDays} days.\n\nIt gets the next number and can no longer be changed, only cancelled. Nothing is sent to the client.", "Issue", { asking = "" }) { asking = ""; o.act { o.store.issue(id, o.company) } }
        asking == "delete" -> Confirm("Delete this draft?", "It has no number and was not issued.", "Delete", { asking = "" }) { asking = ""; if (o.act { o.store.deleteDraft(id) }) o.back() }
        asking.startsWith("advance:") -> { val p = o.state.payment(asking.substringAfter(':'))!!; Confirm("Use the advance?", "${Money(minOf(o.state.unused(p), due(o, i)), i.currency)} of ${p.number} pays ${i.number}.", "Use it", { asking = "" }) { asking = ""; o.act { o.store.useAdvance(p.id, id) } } }
        asking == "cancel" -> androidx.compose.material3.AlertDialog(onDismissRequest = { asking = "" }, title = { Text(tr("Cancel this invoice?")) },
            text = { androidx.compose.foundation.layout.Column { Text("${i.number} keeps its number and stays in the list as cancelled. Write a new invoice if something was wrong."); LongField("Reason", reason) { reason = it } } },
            confirmButton = { TextButton(onClick = { asking = ""; o.act { o.store.cancel(id, reason) } }) { Text(tr("Cancel invoice"), color = Palette.Coral) } }, dismissButton = { TextButton(onClick = { asking = "" }) { Text(tr("Back")) } })
    }
}
private fun due(o: Office, i: Invoice) = o.state.due(i)

// --- payments --------------------------------------------------------------------------------------------------------

@Composable
internal fun PaymentsPage(o: Office) {
    var unchecked by remember { mutableStateOf(false) }
    FormPage("Payments", o.back) {
        Button(onClick = { o.open("newpayment") }) { Text(tr("Record payment")) }
        SwitchRow("Only those not compared with the bank or cash box", unchecked) { unchecked = it }
        val shown = o.state.payments.filter { !unchecked || (it.valid && it.checkedOn == null) }
        if (shown.isEmpty()) BodyText("No payments here.")
        shown.take(200).forEach { p ->
            Panel(onClick = { o.open("payment:${p.id}") }) {
                PanelTitle("${p.number}, ${Money(p.amount, p.currency)}")
                BodyText("${o.name(p.clientId)}, ${p.date}, ${p.method.label}")
                Caption(if (!p.valid) "Taken back: ${p.voidReason}" else (p.checkedOn?.let { "Compared on $it" } ?: "Not compared yet") + if (o.state.unused(p) > 0) ", ${Money(o.state.unused(p), p.currency)} advance" else "")
            }
        }
    }
}

@Composable
internal fun PaymentForm(o: Office, clientId: String, invoiceId: String, amount: String, method: String) {
    var client by remember { mutableStateOf(clientId) }
    var invoice by remember { mutableStateOf(o.state.invoice(invoiceId)) }
    var sum by remember { mutableStateOf(amount.ifEmpty { invoice?.let { Billing.plain(o.state.due(it)) }.orEmpty() }) }
    var how by remember { mutableStateOf(PayMethod.entries.firstOrNull { it.name == method } ?: PayMethod.UPI) }
    var currency by remember { mutableStateOf(invoice?.currency ?: o.state.client(clientId)?.currency ?: Currency.INR) }
    var reference by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("${o.today}") }
    var asking by remember { mutableStateOf(false) }
    var twin by remember { mutableStateOf<String?>(null) }
    val open = o.state.invoices.filter { it.clientId == client && it.currency == currency && o.state.due(it) > 0 }
    fun record(again: Boolean) {
        val money = Money.parse(sum) ?: return o.say("Enter the amount as a number, such as 5000.")
        val on = day(date) ?: return o.say("Enter the date as year-month-day, such as ${o.today}.")
        try {
            val p = o.store.recordPayment(client, money, currency, how, reference, note, on, invoice?.id, o.company, again)
            o.back(); o.open("payment:${p.id}")
        } catch (e: OfficeRefused) { if (e.message!!.endsWith(OfficeStore.AGAIN)) twin = e.message else o.say(e.message!!) }
    }
    FormPage("Record payment", o.back) {
        Caption("Record only money that you have seen in your bank, your UPI app or your cash box.")
        ClientChoice(o, client) { client = it; invoice = null; currency = o.state.client(it)?.currency ?: currency }
        Chips(Currency.entries.toList(), currency, { it.name }) { currency = it; invoice = null }
        Caption("For which invoice? Without one, it is an advance.")
        Chips(open, invoice, { "${it.number}: ${Money(o.state.due(it), it.currency)}" }) { invoice = if (invoice == it) null else it; if (sum.isBlank() && invoice != null) sum = Billing.plain(o.state.due(it)) }
        Field("Amount", sum, number = true) { sum = it }
        Chips(PayMethod.entries.toList(), how, { it.label }) { how = it }
        Field("Reference, such as the UTR number", reference) { reference = it }
        DateField("Date", date, listOf("Today" to o.today, "Yesterday" to o.today.minusDays(1))) { date = it }
        Field("Note (optional)", note) { note = it }
        Button(onClick = { if (o.state.client(client) == null) o.say("Choose a client.") else if (Money.parse(sum)?.takeIf { it > 0 } == null) o.say("Enter an amount above zero.") else asking = true }) { Text(tr("Check and confirm")) }
    }
    if (asking) {
        val money = Money.parse(sum) ?: 0; val used = invoice?.let { minOf(money, o.state.due(it)) } ?: 0
        Confirm("Did you receive this money?", "${Money(money, currency)} from ${o.name(client)} by ${how.label} on $date." + (if (reference.isBlank()) "" else "\nReference: $reference") + (invoice?.let { "\n\n${Money(used, currency)} pays ${it.number}." } ?: "") + (if (money > used) "\n${Money(money - used, currency)} is an advance." else "") + "\n\nA numbered receipt is written. It is not sent.", "Yes, received", { asking = false }) { asking = false; record(false) }
    }
    twin?.let { Confirm("Is this a second payment?", it, "It came twice", { twin = null }) { twin = null; record(true) } }
}

@Composable
internal fun PaymentPage(o: Office, id: String) {
    val context = LocalContext.current
    val p = o.state.payment(id) ?: return FormPage("Payment", o.back) { BodyText("This payment does not exist.") }
    val paper = remember(o.state) { paperOf(p.paper, p.seal) }
    var mode by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var sum by remember { mutableStateOf("") }
    var how by remember { mutableStateOf(p.method) }
    var reference by remember { mutableStateOf("") }
    var from by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    val used = o.state.allocations.filter { it.paymentId == id }.map { it.invoiceId }.distinct()
    FormPage(p.number, o.back) {
        if (!p.valid) BodyText("Taken back: ${p.voidReason}", Palette.Amber)
        if (paper == null) BodyText("This document was changed after it was issued, or cannot be shown. Restore it from a backup.", Palette.Coral) else PaperPanel(paper)
        if (o.state.unused(p) > 0) BodyText("${Money(o.state.unused(p), p.currency)} is not used for an invoice yet.")
        o.state.refunds.filter { it.paymentId == id }.forEach { BodyText("Refund ${it.number}, ${it.date}: ${Money(it.amount, p.currency)}, ${it.reason}", Palette.Amber) }
        if (p.valid) {
            SwitchRow("Seen on the bank statement or counted in the cash box", p.checkedOn != null) { on -> o.act { o.store.setChecked(id, if (on) o.today else null) } }
            Buttons {
                if (paper != null) Button(onClick = { sharePdf(context, o, paper) }) { Text(tr("Share receipt")) }
                OutlinedButton(onClick = { mode = if (mode == "refund") "" else "refund" }) { Text(tr("Refund")) }
                TextButton(onClick = { mode = if (mode == "void") "" else "void" }) { Text(tr("Recorded by mistake"), color = Palette.Coral) }
            }
            if (mode == "refund") Panel {
                Caption("Records money that you have given back yourself. The app sends no money.")
                Chips(listOf<String?>(null) + used, from, { i -> i?.let { "From ${o.state.invoice(it)?.number}" } ?: "From the advance" }) { from = it }
                Field("Amount", sum, number = true) { sum = it }
                Chips(PayMethod.entries.toList(), how, { it.label }) { how = it }
                Field("Reference", reference) { reference = it }
            }
            if (mode.isNotEmpty()) { LongField("Reason", reason) { reason = it }; Button(onClick = { asking = true }) { Text(tr("Check and confirm")) } }
        }
    }
    if (asking && mode == "refund") Confirm("Did you give this money back?", "${Money.parse(sum)?.let { Money(it, p.currency) } ?: "No amount"} from ${p.number} by ${how.label}." + (from?.let { "\n${o.state.invoice(it)?.number} becomes open again by this amount." } ?: ""), "Yes, refunded", { asking = false }) {
        asking = false
        if (o.act { o.store.refund(id, from, Money.parse(sum) ?: 0, how, reference, reason, o.today) }) { mode = ""; reason = ""; sum = "" }
    }
    if (asking && mode == "void") Confirm("Take this payment back?", "${p.number} stays visible as taken back. The invoices it paid are open again.", "Take it back", { asking = false }) { asking = false; if (o.act { o.store.voidPayment(id, reason) }) mode = "" }
}

// --- expenses and recurring bills ------------------------------------------------------------------------------------

private val CATEGORIES = listOf("Hosting", "Software", "Travel", "Equipment", "Marketing", "Office", "Freelancers", "Taxes and fees", "Other")

@Composable
internal fun ExpensesPage(o: Office) = FormPage("Expenses", o.back) {
    Button(onClick = { o.open("newexpense") }) { Text(tr("Add expense")) }
    if (o.state.expenses.isEmpty()) BodyText("No expenses yet.")
    o.state.expenses.take(200).forEach { e -> Panel(onClick = { o.open("expense:${e.id}") }) { PanelTitle("${Money(e.amount, e.currency)}, ${e.category}"); Caption("${e.date}" + if (e.note.isBlank()) "" else ", ${e.note}") } }
}

@Composable
internal fun ExpenseForm(o: Office, original: Expense?, amount: String, text: String) {
    var sum by remember { mutableStateOf(original?.let { Billing.plain(it.amount) } ?: amount) }
    var currency by remember { mutableStateOf(original?.currency ?: Currency.INR) }
    var category by remember { mutableStateOf(original?.category ?: CATEGORIES.firstOrNull { it.lowercase() in text.lowercase() }.orEmpty()) }
    var note by remember { mutableStateOf(original?.note ?: text) }
    var date by remember { mutableStateOf("${original?.date ?: o.today}") }
    var project by remember { mutableStateOf(original?.projectId.orEmpty()) }
    var asking by remember { mutableStateOf(false) }
    FormPage(if (original == null) "Add expense" else "Expense", o.back) {
        Field("Amount", sum, number = true) { sum = it }
        Chips(Currency.entries.toList(), currency, { it.name }) { currency = it }
        Chips(CATEGORIES, category, { it }) { category = it }
        DateField("Date", date, listOf("Today" to o.today, "Yesterday" to o.today.minusDays(1))) { date = it }
        Field("Note (optional)", note) { note = it }
        if (o.state.projects.isNotEmpty()) { Caption("Project (optional)"); Chips(o.state.projects.map { it.id }, project, { id -> o.state.projects.first { it.id == id }.title }) { project = if (project == it) "" else it } }
        Button(onClick = { if (o.act { o.store.saveExpense(Expense(original?.id.orEmpty(), day(date) ?: throw OfficeRefused("Enter the date as year-month-day."), Money.parse(sum) ?: 0, currency, category, note.trim(), project)) }) o.back() }) { Text(tr("Save")) }
        if (original != null) TextButton(onClick = { asking = true }) { Text(tr("Delete"), color = Palette.Coral) }
    }
    if (asking) Confirm("Delete this expense?", "${Money(original!!.amount, original.currency)}, ${original.category}. This cannot be undone.", "Delete", { asking = false }) { asking = false; if (o.act { o.store.deleteExpense(original.id) }) o.back() }
}

@Composable
internal fun RecurringPage(o: Office) = FormPage("Recurring bills and renewals", o.back) {
    Button(onClick = { o.open("newrecurring") }) { Text(tr("New recurring bill")) }
    if (o.state.recurring.isEmpty()) BodyText("Nothing recurring yet. Use it for maintenance, hosting and subscriptions.")
    o.state.recurring.forEach { r ->
        Panel(onClick = { o.open("editrecurring:${r.id}") }) {
            PanelTitle("${r.title}, ${o.name(r.clientId)}")
            BodyText("${Money(Billing.totals(r.lines, 0, r.taxMode, false).total, r.currency)}, ${r.every.label.lowercase()}")
            Caption(if (!r.active) "Stopped" else (r.next?.let { "Next draft on $it" } ?: "Ended") + (r.end?.let { ", contract until $it" } ?: ""))
        }
    }
}

@Composable
internal fun RecurringForm(o: Office, original: Recurring?, clientId: String) {
    var client by remember { mutableStateOf(original?.clientId ?: clientId) }
    var title by remember { mutableStateOf(original?.title ?: "Maintenance") }
    val lines = remember { mutableStateListOf<LineDraft>().apply { if (original == null) add(LineDraft().also { it.description = "Monthly maintenance" }) else addAll(original.lines.map { LineDraft(it) }) } }
    var currency by remember { mutableStateOf(original?.currency ?: o.state.client(clientId)?.currency ?: Currency.INR) }
    var mode by remember { mutableStateOf(original?.taxMode ?: TaxMode.NONE) }
    var every by remember { mutableStateOf(original?.every ?: Every.MONTH) }
    var start by remember { mutableStateOf("${original?.start ?: o.today.plusMonths(1).withDayOfMonth(1)}") }
    var end by remember { mutableStateOf(original?.end?.toString().orEmpty()) }
    var active by remember { mutableStateOf(original?.active ?: true) }
    FormPage(if (original == null) "New recurring bill" else "Recurring bill", o.back) {
        ClientChoice(o, client) { client = it }
        Field("Title", title) { title = it }
        Chips(Every.entries.toList(), every, { it.label }) { every = it }
        DateField("First bill", start, listOf("Today" to o.today, "Next month" to o.today.plusMonths(1).withDayOfMonth(1))) { start = it }
        DateField("Contract ends (optional)", end, listOf("In 1 year" to o.today.plusYears(1))) { end = it }
        Caption("You are reminded 30, 14, 7 and 1 day before the end.")
        Chips(Currency.entries.toList(), currency, { it.name }) { currency = it }
        Chips(TaxMode.entries.toList(), mode, { it.label }) { mode = it }
        LineEditor(lines, mode != TaxMode.NONE)
        if (original != null) SwitchRow("Active", active) { active = it }
        Button(onClick = {
            if (o.act {
                    o.store.saveRecurring(Recurring(original?.id.orEmpty(), client, title.trim(), lines.map { it.line() }, currency, mode, every, day(start) ?: throw OfficeRefused("Enter the first date as year-month-day."), original?.done ?: 0,
                        if (end.isBlank()) null else day(end) ?: throw OfficeRefused("Enter the end as year-month-day, or leave it empty."), o.state.profile.dueDays, active))
                }) o.back()
        }) { Text(tr("Save")) }
        Caption("Each period becomes one draft. You read and issue it yourself.")
    }
}

// --- projects and support --------------------------------------------------------------------------------------------

@Composable
internal fun ProjectsPage(o: Office) = FormPage("Projects", o.back) {
    Button(onClick = { o.open("newproject") }) { Text(tr("New project")) }
    if (o.state.projects.isEmpty()) BodyText("No projects yet.")
    o.state.projects.sortedWith(compareBy({ it.status == ProjectStatus.DELIVERED }, { it.deadline ?: java.time.LocalDate.MAX })).forEach { p ->
        val late = p.status != ProjectStatus.DELIVERED && p.deadline != null && p.deadline < o.today
        Panel(onClick = { o.open("project:${p.id}") }) {
            PanelTitle(p.title); BodyText("${o.name(p.clientId)}, ${p.status.label}" + (p.progress?.let { ", $it% done" } ?: ""))
            p.deadline?.let { BodyText("Deadline $it", if (late) Palette.Coral else Palette.Body) }
        }
    }
}

@Composable
internal fun ProjectForm(o: Office, original: ClientProject?, clientId: String) {
    val context = LocalContext.current
    var p by remember { mutableStateOf(original ?: ClientProject("", clientId, "", ProjectStatus.ACTIVE)) }
    var deadline by remember { mutableStateOf(p.deadline?.toString().orEmpty()) }
    var task by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    FormPage(if (original == null) "New project" else p.title.ifBlank { "Project" }, o.back) {
        ClientChoice(o, p.clientId) { p = p.copy(clientId = it) }
        Field("Title", p.title) { p = p.copy(title = it) }
        Chips(ProjectStatus.entries.toList(), p.status, { it.label }) { p = p.copy(status = it) }
        DateField("Deadline (optional)", deadline, listOf("1 week" to o.today.plusWeeks(1), "2 weeks" to o.today.plusWeeks(2), "1 month" to o.today.plusMonths(1))) { deadline = it }
        Panel {
            PanelTitle("Tasks" + (p.progress?.let { ", $it%" } ?: ""))
            p.tasks.forEach { t ->
                SwitchRow(t.title, t.doneAt != null) { on -> p = p.copy(tasks = p.tasks.map { if (it.id == t.id) it.copy(doneAt = if (on) System.currentTimeMillis() else null) else it }) }
                TextButton(onClick = { p = p.copy(tasks = p.tasks - t) }) { Text("${tr("Remove")} ${t.title}", color = Palette.Coral) }
            }
            Field("New task", task) { task = it }
            OutlinedButton(enabled = task.isNotBlank(), onClick = { p = p.copy(tasks = p.tasks + o.store.newTask(task, null)); task = "" }) { Text(tr("Add task")) }
        }
        LongField("Note (optional)", p.note) { p = p.copy(note = it) }
        val spent = o.state.expenses.filter { it.projectId == p.id && p.id.isNotEmpty() }.groupBy { it.currency }
        if (spent.isNotEmpty()) Caption("Expenses: " + spent.map { (c, l) -> Money(l.sumOf { it.amount }, c) }.joinToString(" + "))
        Button(onClick = { if (o.act { o.store.saveProject(p.copy(title = p.title.trim(), deadline = if (deadline.isBlank()) null else day(deadline) ?: throw OfficeRefused("Enter the deadline as year-month-day, or leave it empty."))) }) o.back() }) { Text(tr("Save")) }
        if (original != null) TextButton(onClick = { asking = true }) { Text(tr("Delete project"), color = Palette.Coral) }
    }
    if (asking) Confirm("Delete this project?", "Its tasks are deleted. Invoices and expenses stay.", "Delete", { asking = false }) { asking = false; if (o.act { o.store.deleteProject(p.id) }) o.back() }
}

@Composable
internal fun TicketsPage(o: Office) {
    var solved by remember { mutableStateOf(false) }
    FormPage("Support", o.back) {
        Button(onClick = { o.open("newticket") }) { Text(tr("New ticket")) }
        SwitchRow("Show solved tickets", solved) { solved = it }
        val shown = o.state.tickets.filter { it.status.open != solved }.sortedWith(compareBy({ it.priority }, { it.createdAt }))
        if (shown.isEmpty()) BodyText("No tickets here.")
        shown.forEach { t -> Panel(onClick = { o.open("ticket:${t.id}") }) { PanelTitle("${t.number} ${t.title}"); BodyText("${o.name(t.clientId)}, ${t.priority.label}, ${t.status.label}", if (t.priority == Priority.URGENT && t.status.open) Palette.Coral else Palette.Body) } }
    }
}

@Composable
internal fun TicketForm(o: Office, clientId: String, text: String) {
    var client by remember { mutableStateOf(clientId) }
    var title by remember { mutableStateOf(text.substringAfter(':', "").trim().take(80)) }
    var body by remember { mutableStateOf(text) }
    var priority by remember { mutableStateOf(Priority.NORMAL) }
    var site by remember { mutableStateOf(o.state.client(clientId)?.sites?.singleOrNull().orEmpty()) }
    FormPage("New ticket", o.back) {
        ClientChoice(o, client) { client = it; site = o.state.client(it)?.sites?.singleOrNull().orEmpty() }
        Field("What is the problem?", title) { title = it }
        LongField("Details", body) { body = it }
        Chips(Priority.entries.toList(), priority, { it.label }) { priority = it }
        val sites = o.sites.sites().filter { s -> o.state.client(client)?.sites.orEmpty().let { it.isEmpty() || s.url in it } }
        if (sites.isNotEmpty()) { Caption("Website (optional)"); Chips(sites.map { it.url }, site, { u -> sites.first { it.url == u }.name }) { site = if (site == it) "" else it } }
        Button(onClick = { var id = ""; if (o.act { id = o.store.openTicket(client, title, body, site, priority).id }) { o.back(); o.open("ticket:$id") } }) { Text(tr("Save")) }
    }
}

@Composable
internal fun TicketPage(o: Office, id: String) {
    val t = o.state.tickets.firstOrNull { it.id == id } ?: return FormPage("Ticket", o.back) { BodyText("This ticket does not exist.") }
    var status by remember { mutableStateOf(t.status) }
    var priority by remember { mutableStateOf(t.priority) }
    var note by remember { mutableStateOf("") }
    FormPage("${t.number} ${t.title}", o.back) {
        TextButton(onClick = { o.open("client:${t.clientId}") }) { Text(o.name(t.clientId)) }
        o.sites.sites().firstOrNull { it.url == t.siteUrl }?.let { site -> Panel { PanelTitle(site.name); BodyText(o.sites.latestDoctorReport(site.url)?.let { "${it.headline}, checked ${formatTime(it.checkedAt)}" } ?: "Not checked yet.") } }
        Chips(TicketStatus.entries.toList(), status, { it.label }) { status = it }
        Chips(Priority.entries.toList(), priority, { it.label }) { priority = it }
        LongField("Add a note", note) { note = it }
        Button(enabled = note.isNotBlank() || status != t.status || priority != t.priority, onClick = { if (o.act { o.store.updateTicket(id, status, priority, note) }) note = "" }) { Text(tr("Save")) }
        Panel { PanelTitle("History"); t.history.reversed().forEach { BodyText("${formatTime(it.at)}  ${it.text}") } }
    }
}
