package `in`.karthik.sitepulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Clients, invoices, payments and everything around them. Each change is saved as a whole or not at all, and checked before. */
class OfficeStore(private val kv: KeyValueStore, private val clock: () -> Long = System::currentTimeMillis, private val zone: ZoneId = ZoneId.systemDefault()) {
    fun state(): OfficeState = kv.get(KEY)?.let(OfficeJson::read) ?: OfficeState()
    fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    private fun <T> change(block: (OfficeState) -> Pair<OfficeState, T>): T = synchronized(LOCK) {
        val before = state()
        val (after, result) = block(before)
        if (after != before) { guard(before, after); kv.put(KEY, OfficeJson.write(after)) }
        result
    }

    private fun id(kind: String) = "$kind-${UUID.randomUUID().toString().take(12)}"

    // --- profile and clients ---------------------------------------------------------------------------------------
    fun saveProfile(p: OfficeProfile) {
        Checks.problems(p).firstOrNull()?.let { throw OfficeRefused(it) }
        change { it.copy(profile = p) to Unit }
    }

    fun saveClient(c: Client): Client = change { s ->
        if (c.name.isBlank()) throw OfficeRefused("Enter a name.")
        if (c.gstin.isNotEmpty() && !Checks.gstin(c.gstin)) throw OfficeRefused("The GSTIN of the client is not valid.")
        val old = s.client(c.id)
        val saved = if (old == null) c.copy(id = id("c"), createdAt = clock()) else c
        s.copy(clients = if (old == null) listOf(saved) + s.clients else s.clients.map { if (it.id == saved.id) saved else it }) to saved
    }

    /** A lead becomes a client once. A second call returns the same client. */
    fun fromLead(lead: Lead): Client = change { s ->
        s.clients.firstOrNull { it.leadId == lead.id }?.let { return@change s to it }
        val c = Client(id("c"), lead.name, lead.business, lead.phone, lead.email, currency = lead.currency, leadId = lead.id, software = listOf(lead.product).filter { it.isNotBlank() },
            notes = (if (lead.need.isBlank()) emptyList() else listOf(Entry(lead.createdAt, "Enquiry: ${lead.need}"))) + lead.notes.map { Entry(it.at, it.text) }, createdAt = clock())
        s.copy(clients = listOf(c) + s.clients) to c
    }

    fun note(clientId: String, text: String) = change { s ->
        if (text.isBlank()) throw OfficeRefused("The note is empty.")
        s.copy(clients = s.clients.map { if (it.id == clientId) it.copy(notes = it.notes + Entry(clock(), text.trim())) else it }) to Unit
    }

    /** Clients with invoices or payments stay in the books and are only hidden. */
    fun removeClient(clientId: String): Boolean = change { s ->
        val books = s.invoices.any { it.clientId == clientId && it.issued } || s.payments.any { it.clientId == clientId }
        if (books) s.copy(clients = s.clients.map { if (it.id == clientId) it.copy(archived = true) else it }, recurring = s.recurring.map { if (it.clientId == clientId) it.copy(active = false) else it }) to false
        else s.copy(clients = s.clients.filter { it.id != clientId }, invoices = s.invoices.filter { it.clientId != clientId }, recurring = s.recurring.filter { it.clientId != clientId },
            projects = s.projects.filter { it.clientId != clientId }, tickets = s.tickets.filter { it.clientId != clientId }) to true
    }

    // --- invoices --------------------------------------------------------------------------------------------------
    fun saveDraft(i: Invoice): Invoice = change { s ->
        val old = s.invoice(i.id)
        if (old?.issued == true || i.issued) throw OfficeRefused("An issued invoice cannot be changed. Cancel it and write a new one.")
        if (s.client(i.clientId) == null) throw OfficeRefused("Choose a client.")
        i.totals
        val saved = if (old == null) i.copy(id = id("i"), createdAt = clock()) else i
        s.copy(invoices = if (old == null) listOf(saved) + s.invoices else s.invoices.map { if (it.id == saved.id) saved else it }) to saved
    }

    fun deleteDraft(invoiceId: String) = change { s ->
        if (s.invoice(invoiceId)?.issued == true) throw OfficeRefused("An issued invoice stays in the books. Cancel it instead.")
        s.copy(invoices = s.invoices.filter { it.id != invoiceId }) to Unit
    }

    /** The customer said yes. Makes one draft invoice, however often it is called. */
    fun acceptQuote(quote: Quote, lead: Lead): Invoice {
        val client = fromLead(lead)
        return change { s ->
            val origin = "quote:${quote.number}"
            s.invoices.firstOrNull { it.origin == origin && it.cancelledAt == null }?.let { return@change s to it }
            val gst = quote.taxRate > 0 && s.profile.gstin.isNotEmpty() && quote.currency == Currency.INR
            val i = Invoice(id("i"), client.id, quote.currency, quote.items.map { Line(it.description, it.quantity * 100L, it.price, taxRate = quote.taxRate) },
                taxMode = when { quote.taxRate == 0 -> TaxMode.NONE; gst && sameState(s.profile, client) -> TaxMode.CGST_SGST; gst -> TaxMode.IGST; else -> TaxMode.OTHER },
                terms = quote.terms.ifBlank { s.profile.terms }, dueDays = s.profile.dueDays, createdAt = clock(), origin = origin)
            s.copy(invoices = listOf(i) + s.invoices) to i
        }
    }

    private fun sameState(p: OfficeProfile, c: Client) = c.gstin.isEmpty() || c.gstin.take(2) == p.gstin.take(2)

    /** What would be printed, without a number. Shown before the invoice is issued. */
    fun preview(invoiceId: String, company: Company): Paper = state().let { s -> paper(s, s.invoice(invoiceId) ?: throw OfficeRefused("This invoice does not exist."), company, "DRAFT", today()) }

    /** Gives the number and freezes everything on the paper. Cannot be undone, only cancelled. */
    fun issue(invoiceId: String, company: Company): Invoice = change { s ->
        val i = s.invoice(invoiceId) ?: throw OfficeRefused("This invoice does not exist.")
        if (i.issued) return@change s to i
        val problem = issueProblems(s, i, company).firstOrNull()
        if (problem != null) throw OfficeRefused(problem)
        val day = today()
        val (number, counters) = next(s, s.profile.prefix, day)
        val text = paper(s, i, company, number, day).write()
        val issued = i.copy(number = number, issuedOn = day, dueOn = day.plusDays(i.dueDays.toLong()), paper = text, seal = Paper.seal(text))
        s.copy(invoices = s.invoices.map { if (it.id == i.id) issued else it }, counters = counters) to issued
    }

    fun cancel(invoiceId: String, reason: String) = change { s ->
        val i = s.invoice(invoiceId)?.takeIf { it.valid } ?: throw OfficeRefused("Only an issued invoice can be cancelled.")
        if (reason.isBlank()) throw OfficeRefused("Write down why it is cancelled.")
        if (s.paid(i.id) != 0L) throw OfficeRefused("Money was received for this invoice. Refund it first.")
        s.copy(invoices = s.invoices.map { if (it.id == i.id) it.copy(cancelledAt = clock(), cancelReason = reason.trim()) else it }) to Unit
    }

    // --- payments --------------------------------------------------------------------------------------------------
    /**
     * Records money that the owner has really seen. It goes to [invoiceId] first; what is left over is an advance.
     * [sameAgain] confirms a payment that looks like one that was already recorded.
     */
    fun recordPayment(clientId: String, amount: Long, currency: Currency, method: PayMethod, reference: String, note: String, date: LocalDate, invoiceId: String?, company: Company, sameAgain: Boolean = false): Payment = change { s ->
        val client = s.client(clientId) ?: throw OfficeRefused("Choose a client.")
        if (amount <= 0) throw OfficeRefused("Enter an amount above zero.")
        if (date > today()) throw OfficeRefused("The date is in the future.")
        val ref = reference.trim()
        val twin = s.payments.firstOrNull { it.valid && ((ref.isNotEmpty() && it.method == method && it.reference.equals(ref, true)) || (it.clientId == clientId && it.amount == amount && it.currency == currency && it.date == date && it.method == method)) }
        if (twin != null && !sameAgain) throw OfficeRefused("This looks like payment ${twin.number}, which is already recorded.$AGAIN")
        val invoice = invoiceId?.let { s.invoice(it)?.takeIf { i -> i.valid && i.clientId == clientId && i.currency == currency } ?: throw OfficeRefused("This invoice does not belong to the client, or has another currency.") }
        val used = invoice?.let { minOf(amount, s.due(it)) } ?: 0
        val (number, counters) = next(s, "RCP", date)
        val money = Money(amount, currency).toString()
        val text = Paper("Receipt", number, show(date), listOfNotNull("Paid by" to method.label, ref.takeIf { it.isNotEmpty() }?.let { "Reference" to it }), company.name, company.tagline, sellerLines(s.profile, company), client.business.ifBlank { client.name }, buyerLines(client),
            listOfNotNull(invoice?.takeIf { used > 0 }?.let { listOf("Payment for invoice ${it.number}", "1", Money(used, currency).toString(), Money(used, currency).toString()) },
                (amount - used).takeIf { it > 0 }?.let { listOf("Advance payment", "1", Money(it, currency).toString(), Money(it, currency).toString()) }),
            emptyList(), "Received" to money, listOf("Note" to note.trim()).filter { it.second.isNotEmpty() }, logo = s.profile.logo, signature = s.profile.signature).write()
        val p = Payment(id("p"), clientId, amount, currency, method, ref, note.trim(), date, clock(), number, text, Paper.seal(text))
        s.copy(payments = listOf(p) + s.payments, counters = counters, allocations = if (used > 0) s.allocations + Allocation(p.id, invoice!!.id, used, clock()) else s.allocations) to p
    }

    /** Uses an advance for an invoice. Returns the amount that was used. */
    fun useAdvance(paymentId: String, invoiceId: String): Long = change { s ->
        val p = s.payment(paymentId) ?: throw OfficeRefused("This payment does not exist.")
        val i = s.invoice(invoiceId)?.takeIf { it.valid } ?: throw OfficeRefused("This invoice is not open.")
        if (p.clientId != i.clientId || p.currency != i.currency) throw OfficeRefused("The payment and the invoice have different clients or currencies.")
        val amount = minOf(s.unused(p), s.due(i))
        if (amount <= 0) throw OfficeRefused("There is nothing left to use.")
        s.copy(allocations = s.allocations + Allocation(p.id, i.id, amount, clock())) to amount
    }

    /** Records money that was given back. The app itself never sends money. */
    fun refund(paymentId: String, invoiceId: String?, amount: Long, method: PayMethod, reference: String, reason: String, date: LocalDate): Refund = change { s ->
        val p = s.payment(paymentId)?.takeIf { it.valid } ?: throw OfficeRefused("This payment does not exist.")
        if (reason.isBlank()) throw OfficeRefused("Write down why the money goes back.")
        if (date > today()) throw OfficeRefused("The date is in the future.")
        val most = if (invoiceId == null) s.unused(p) else s.allocations.filter { it.paymentId == p.id && it.invoiceId == invoiceId }.sumOf { it.amount } - s.refunds.filter { it.paymentId == p.id && it.invoiceId == invoiceId }.sumOf { it.amount }
        if (amount <= 0 || amount > most) throw OfficeRefused("At most ${Money(most, p.currency)} can be refunded here.")
        val (number, counters) = next(s, "RFD", date)
        val r = Refund(id("r"), p.id, invoiceId, amount, method, reference.trim(), reason.trim(), date, clock(), number)
        s.copy(refunds = s.refunds + r, counters = counters) to r
    }

    /** For a payment that was recorded by mistake. It stays visible. */
    fun voidPayment(paymentId: String, reason: String) = change { s ->
        val p = s.payment(paymentId)?.takeIf { it.valid } ?: throw OfficeRefused("This payment does not exist.")
        if (reason.isBlank()) throw OfficeRefused("Write down what was wrong.")
        if (s.refunds.any { it.paymentId == p.id }) throw OfficeRefused("This payment has a refund and cannot be taken back.")
        s.copy(payments = s.payments.map { if (it.id == p.id) it.copy(voidedAt = clock(), voidReason = reason.trim()) else it }) to Unit
    }

    fun setChecked(paymentId: String, on: LocalDate?) = change { s -> s.copy(payments = s.payments.map { if (it.id == paymentId && it.valid) it.copy(checkedOn = on) else it }) to Unit }

    // --- expenses, recurring bills, projects, tickets --------------------------------------------------------------
    fun saveExpense(e: Expense): Expense = change { s ->
        if (e.amount <= 0) throw OfficeRefused("Enter an amount above zero.")
        if (e.category.isBlank()) throw OfficeRefused("Choose a category.")
        val new = s.expenses.none { it.id == e.id }
        val saved = if (new) e.copy(id = id("e")) else e
        s.copy(expenses = (if (new) listOf(saved) + s.expenses else s.expenses.map { if (it.id == saved.id) saved else it }).sortedByDescending { it.date }) to saved
    }
    fun deleteExpense(expenseId: String) = change { s -> s.copy(expenses = s.expenses.filter { it.id != expenseId }) to Unit }

    fun saveRecurring(r: Recurring): Recurring = change { s ->
        if (s.client(r.clientId) == null) throw OfficeRefused("Choose a client.")
        if (r.title.isBlank() || r.lines.isEmpty()) throw OfficeRefused("Enter a title and an amount.")
        val old = s.recurring.firstOrNull { it.id == r.id }
        // A new rhythm or start must not write the bills of the past again.
        val saved = if (old == null) r.copy(id = id("m")) else if (old.start != r.start || old.every != r.every) r.copy(done = generateSequence(0) { it + 1 }.first { r.date(it) >= today() }) else r.copy(done = old.done)
        s.copy(recurring = if (old == null) listOf(saved) + s.recurring else s.recurring.map { if (it.id == saved.id) saved else it }) to saved
    }

    /** Writes one draft for each period that has begun. Nothing is issued or sent. Safe to call as often as you like. */
    fun runRecurring(): List<Invoice> = change { s ->
        val day = today()
        var state = s
        val drafts = mutableListOf<Invoice>()
        s.recurring.forEach { start ->
            var r = start
            while (drafts.size < MOST_DRAFTS) {
                val due = r.next?.takeIf { it <= day } ?: break
                val origin = "recurring:${r.id}:$due"
                if (state.invoices.none { it.origin == origin }) {
                    val until = r.date(r.done + 1).minusDays(1)
                    drafts += Invoice(id("i"), r.clientId, r.currency, r.lines, taxMode = r.taxMode, terms = state.profile.terms, note = "${r.title}, ${show(due)} to ${show(until)}", dueDays = r.dueDays, createdAt = clock(), origin = origin)
                    state = state.copy(invoices = listOf(drafts.last()) + state.invoices)
                }
                r = r.copy(done = r.done + 1)
            }
            state = state.copy(recurring = state.recurring.map { if (it.id == r.id) r else it })
        }
        state to drafts
    }

    fun saveProject(p: ClientProject): ClientProject = change { s ->
        if (p.title.isBlank()) throw OfficeRefused("Enter a title.")
        if (s.client(p.clientId) == null) throw OfficeRefused("Choose a client.")
        val old = s.projects.firstOrNull { it.id == p.id }
        val saved = (if (old == null) p.copy(id = id("j"), createdAt = clock()) else p).let { if (it.status == ProjectStatus.DELIVERED) it.copy(deliveredAt = it.deliveredAt ?: clock()) else it.copy(deliveredAt = null) }
        s.copy(projects = if (old == null) listOf(saved) + s.projects else s.projects.map { if (it.id == saved.id) saved else it }) to saved
    }
    fun newTask(title: String, due: LocalDate?) = Task(id("t"), title.trim(), due)
    fun deleteProject(projectId: String) = change { s -> s.copy(projects = s.projects.filter { it.id != projectId }, expenses = s.expenses.map { if (it.projectId == projectId) it.copy(projectId = "") else it }) to Unit }

    fun openTicket(clientId: String, title: String, text: String, siteUrl: String, priority: Priority): Ticket = change { s ->
        if (s.client(clientId) == null) throw OfficeRefused("Choose a client.")
        if (title.isBlank()) throw OfficeRefused("Enter what the problem is.")
        val n = (s.counters["T"] ?: 0) + 1
        val t = Ticket(id("s"), "T-%03d".format(Locale.ENGLISH, n), clientId, title.trim(), siteUrl, priority, history = listOf(Entry(clock(), text.trim().ifEmpty { "Opened" })), createdAt = clock())
        s.copy(tickets = listOf(t) + s.tickets, counters = s.counters + ("T" to n)) to t
    }

    fun updateTicket(ticketId: String, status: TicketStatus, priority: Priority, note: String): Ticket = change { s ->
        val t = s.tickets.firstOrNull { it.id == ticketId } ?: throw OfficeRefused("This ticket does not exist.")
        val added = listOfNotNull(if (status != t.status) "${t.status.label} → ${status.label}" else null, if (priority != t.priority) "Priority ${t.priority.label} → ${priority.label}" else null, note.trim().ifEmpty { null })
        val saved = t.copy(status = status, priority = priority, history = t.history + added.map { Entry(clock(), it) })
        s.copy(tickets = s.tickets.map { if (it.id == t.id) saved else it }) to saved
    }

    /** Reminders that are due and were not shown before. Marks them as shown. */
    fun takeReminders(): List<Pair<String, String>> = change { s ->
        val found = OfficeReminders.all(s, today()).filter { it.first !in s.told }
        // Only keys that can still come back are kept, so the list does not grow for ever.
        s.copy(told = (s.told + found.map { it.first }).toList().takeLast(2000).toSet()) to found.map { it.second to it.first }
    }

    // --- paper -----------------------------------------------------------------------------------------------------
    private fun next(s: OfficeState, prefix: String, day: LocalDate): Pair<String, Map<String, Int>> {
        val year = if (s.profile.yearStart == 4) (if (day.monthValue >= 4) day.year else day.year - 1).let { "%02d%02d".format(Locale.ENGLISH, it % 100, (it + 1) % 100) } else "${day.year}"
        val series = "$prefix-$year"
        val n = (s.counters[series] ?: 0) + 1
        return "$series-%03d".format(Locale.ENGLISH, n) to s.counters + (series to n)
    }

    private fun sellerLines(p: OfficeProfile, c: Company) = listOf(c.address, listOf(c.phone, c.email).filter { it.isNotBlank() }.joinToString("  ·  "), c.website,
        listOfNotNull(p.gstin.takeIf { it.isNotEmpty() }?.let { "GSTIN $it" }, p.pan.takeIf { it.isNotEmpty() }?.let { "PAN $it" }, c.taxId.takeIf { it.isNotBlank() && it != p.gstin }?.let { "Tax ID $it" }).joinToString("  ·  ")).filter { it.isNotBlank() }

    private fun buyerLines(c: Client) = listOf(if (c.business.isBlank()) "" else c.name, c.address, listOf(c.phone, c.email).filter { it.isNotBlank() }.joinToString("  ·  "), if (c.gstin.isEmpty()) "" else "GSTIN ${c.gstin}").filter { it.isNotBlank() }

    private fun paper(s: OfficeState, i: Invoice, company: Company, number: String, day: LocalDate): Paper {
        val t = i.totals; val p = s.profile; val client = s.client(i.clientId) ?: throw OfficeRefused("Choose a client.")
        fun money(v: Long) = Money(v, i.currency).toString()
        val gst = i.taxMode == TaxMode.CGST_SGST || i.taxMode == TaxMode.IGST
        val bank = listOf("Account name" to p.accountName, "Account number" to p.accountNumber, "Bank" to p.bankName, "IFSC" to p.ifsc, "UPI" to p.upiId).filter { it.second.isNotBlank() }
        return Paper(
            if (gst) "Tax invoice" else "Invoice", number, show(day), listOf("Due" to show(day.plusDays(i.dueDays.toLong()))), company.name, company.tagline, sellerLines(p, company), client.business.ifBlank { client.name }, buyerLines(client),
            i.lines.map { l -> listOf(l.description + (if (l.code.isBlank()) "" else "\nHSN/SAC ${l.code}") + (if (l.discount > 0) "\nDiscount ${Billing.plain(l.discount.toLong())}%" else "") + if (i.taxMode != TaxMode.NONE && l.taxRate > 0) "\nTax ${Billing.plain(l.taxRate.toLong())}%" else "", Billing.plain(l.quantity), money(l.price), money(l.net)) },
            buildList {
                if (t.discount > 0) { add("Sum" to money(t.gross)); add("Discount" to money(-t.discount)) }
                if (t.taxes.isNotEmpty()) add("Taxable amount" to money(t.net))
                t.taxes.forEach { add("${it.name} ${Billing.plain(it.rate.toLong())}% on ${money(it.base)}" to money(it.amount)) }
                if (t.rounding != 0L) add("Rounding" to money(t.rounding))
            },
            "Total" to money(t.total),
            listOf("Note" to i.note, "Payment" to bank.joinToString("\n") { "${it.first}: ${it.second}" }, "Terms" to i.terms).filter { it.second.isNotBlank() },
            if (i.currency == Currency.INR && p.upiId.isNotEmpty()) Upi.link(p, company, t.total, number) else "", p.logo, p.signature,
        )
    }

    companion object {
        private const val KEY = "state"
        private const val MOST_DRAFTS = 24
        const val AGAIN = " Record it anyway only if the money came twice."
        private val LOCK = Any()
        private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
        fun issueProblems(s: OfficeState, i: Invoice, company: Company): List<String> = buildList {
            if (company.name.isBlank()) add("Your business name is missing. Add it under My company.")
            if (i.lines.isEmpty() || i.lines.any { it.description.isBlank() }) add("Each line needs a description.")
            val total = i.totals.total
            if (total <= 0) add("The total must be more than zero.")
            if (i.taxMode in setOf(TaxMode.CGST_SGST, TaxMode.IGST)) {
                if (s.profile.gstin.isEmpty()) add("GST needs your GSTIN. Add it under My company, or choose no tax.")
                if (i.currency != Currency.INR) add("GST invoices are in rupees.")
                if (company.address.isBlank()) add("A GST invoice needs your address. Add it under My company.")
            }
            if (i.taxMode != TaxMode.NONE && i.lines.all { it.taxRate == 0 }) add("A tax is chosen, but no line has a tax rate.")
        }

        fun show(day: LocalDate): String = DAY.format(day)

        /** The books only grow. Whatever a screen or a later mistake in this code asks for, an issued document stays as it is. */
        internal fun guard(before: OfficeState, after: OfficeState) {
            fun wrong(): Nothing = throw OfficeRefused("This would change a document that was already issued.")
            before.invoices.filter { it.issued }.forEach { old ->
                val new = after.invoice(old.id) ?: wrong()
                if (old.cancelledAt != null && new != old) wrong()
                if (new.copy(cancelledAt = null, cancelReason = "") != old.copy(cancelledAt = null, cancelReason = "")) wrong()
            }
            before.payments.forEach { old ->
                val new = after.payment(old.id) ?: wrong()
                if (!old.valid && new != old) wrong()
                if (new.copy(voidedAt = null, voidReason = "", checkedOn = null) != old.copy(voidedAt = null, voidReason = "", checkedOn = null)) wrong()
            }
            if (after.allocations.take(before.allocations.size) != before.allocations || after.refunds.take(before.refunds.size) != before.refunds) wrong()
            if (before.counters.any { (k, n) -> (after.counters[k] ?: 0) < n }) wrong()
            val numbers = after.invoices.filter { it.issued }.map { it.number } + after.payments.map { it.number } + after.refunds.map { it.number }
            if (numbers.toSet().size != numbers.size) wrong()
            after.payments.filter { it.valid }.forEach { if (after.unused(it) < 0) throw OfficeRefused("More was used than was paid.") }
            after.invoices.filter { it.issued }.forEach { i -> val paid = after.paid(i.id); if (paid < 0 || paid > i.totals.total) throw OfficeRefused("More was paid than the invoice asks for.") }
        }
    }
}

/** The standard payment link of India. Opening it proves nothing: only the owner's bank shows whether money came. */
object Upi {
    fun link(p: OfficeProfile, company: Company, amount: Long, number: String): String {
        if (!Checks.upi(p.upiId) || amount <= 0) return ""
        fun e(t: String) = java.net.URLEncoder.encode(t, "UTF-8").replace("+", "%20")
        return "upi://pay?pa=${p.upiId}&pn=${e(p.upiName.ifBlank { company.name })}&am=${java.math.BigDecimal.valueOf(amount, 2).toPlainString()}&cu=INR&tn=${e(number)}"
    }
}

/** What the owner should be reminded of. The first part names the reason, so that each is shown once. */
object OfficeReminders {
    private val BEFORE = listOf(30L, 14L, 7L, 1L)

    fun all(s: OfficeState, today: LocalDate): List<Pair<String, String>> = buildList {
        fun name(id: String) = s.client(id)?.title ?: "a client"
        s.invoices.filter { it.origin.startsWith("recurring:") && !it.issued }.forEach { add("draft:${it.origin}" to "A recurring bill for ${name(it.clientId)} is ready as a draft.") }
        s.invoices.filter { s.overdue(it, today) }.forEach { i ->
            val late = java.time.temporal.ChronoUnit.DAYS.between(i.dueOn, today)
            val step = listOf(30L, 14L, 7L, 1L).first { late >= it }
            add("overdue:${i.id}:$step" to "${i.number} of ${name(i.clientId)} is $late ${if (late == 1L) "day" else "days"} overdue: ${Money(s.due(i), i.currency)}.")
        }
        s.recurring.filter { it.active && it.end != null }.forEach { r ->
            val left = java.time.temporal.ChronoUnit.DAYS.between(today, r.end)
            BEFORE.lastOrNull { left in 0..it }?.let { add("renewal:${r.id}:${r.end}:$it" to "${r.title} for ${name(r.clientId)} ends on ${OfficeStore.show(r.end!!)}. Offer a renewal.") }
        }
        s.projects.filter { it.status != ProjectStatus.DELIVERED && it.status != ProjectStatus.PAUSED }.forEach { p ->
            p.deadline?.let { d ->
                val left = java.time.temporal.ChronoUnit.DAYS.between(today, d)
                val step = when { left < 0 -> "late"; left <= 1 -> "1"; left <= 7 -> "7"; else -> null }
                if (step != null) add("project:${p.id}:$d:$step" to if (left < 0) "${p.title} for ${name(p.clientId)} is past its deadline." else "${p.title} for ${name(p.clientId)} is due on ${OfficeStore.show(d)}.")
            }
        }
        s.tickets.filter { it.status == TicketStatus.OPEN && it.priority == Priority.URGENT }.forEach { add("ticket:${it.id}" to "Urgent: ${it.number} ${it.title}, ${name(it.clientId)}.") }
    }
}
