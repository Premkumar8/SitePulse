package `in`.karthik.sitepulse.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** [revenue] is what was invoiced without tax. [cash] is what really moved: received minus refunds and expenses. */
data class Period(
    val currency: Currency, val revenue: Long, val tax: Long, val received: Long, val refunded: Long, val expenses: Long, val receivable: Long, val overdue: Long, val advances: Long,
    /** Open money by days late: not due, 1 to 30, 31 to 60, more. */ val ages: List<Long>,
) {
    val profit: Long get() = revenue - expenses
    val cash: Long get() = received - refunded - expenses
}

enum class Span(val label: String) { MONTH("This month"), LAST_MONTH("Last month"), QUARTER("This quarter"), YEAR("Business year"), ALL("All") }

object OfficeReports {
    fun range(span: Span, today: LocalDate, yearStart: Int): Pair<LocalDate, LocalDate> = when (span) {
        Span.MONTH -> today.withDayOfMonth(1) to today
        Span.LAST_MONTH -> today.withDayOfMonth(1).minusMonths(1) to today.withDayOfMonth(1).minusDays(1)
        Span.QUARTER -> today.withDayOfMonth(1).minusMonths((today.monthValue - 1) % 3L) to today
        Span.YEAR -> LocalDate.of(if (today.monthValue >= yearStart) today.year else today.year - 1, yearStart, 1) to today
        Span.ALL -> LocalDate.of(2000, 1, 1) to today
    }

    /** One result for each currency. Different currencies are never added together. */
    fun periods(s: OfficeState, from: LocalDate, to: LocalDate, today: LocalDate): List<Period> = Currency.entries.mapNotNull { c ->
        val invoices = s.invoices.filter { it.valid && it.currency == c }
        val inside = invoices.filter { it.issuedOn!! in from..to }
        val payments = s.payments.filter { it.valid && it.currency == c }
        val refunds = s.refunds.filter { r -> payments.any { it.id == r.paymentId } && r.date in from..to }
        val expenses = s.expenses.filter { it.currency == c && it.date in from..to }
        val open = invoices.map { it to s.due(it) }.filter { it.second > 0 }
        val ages = LongArray(4)
        open.forEach { (i, due) -> val late = ChronoUnit.DAYS.between(i.dueOn, today); ages[when { late <= 0 -> 0; late <= 30 -> 1; late <= 60 -> 2; else -> 3 }] += due }
        if (invoices.isEmpty() && payments.isEmpty() && s.expenses.none { it.currency == c }) return@mapNotNull null
        Period(c, inside.sumOf { it.totals.net + it.totals.rounding }, inside.sumOf { it.totals.tax }, payments.filter { it.date in from..to }.sumOf { it.amount }, refunds.sumOf { it.amount }, expenses.sumOf { it.amount },
            open.sumOf { it.second }, open.filter { it.first.dueOn!! < today }.sumOf { it.second }, payments.sumOf { s.unused(it) }, ages.toList())
    }

    /** Revenue without tax of the last months, oldest first. */
    fun months(s: OfficeState, currency: Currency, today: LocalDate, count: Int = 12): List<Pair<String, Long>> = (count - 1 downTo 0).map { back ->
        val m = java.time.YearMonth.from(today).minusMonths(back.toLong())
        "$m" to s.invoices.filter { it.valid && it.currency == currency && java.time.YearMonth.from(it.issuedOn) == m }.sumOf { it.totals.net + it.totals.rounding }
    }

    /** Everything that happened with a client, newest first. */
    fun timeline(s: OfficeState, clientId: String): List<Entry> {
        val c = s.client(clientId) ?: return emptyList()
        val payments = s.payments.filter { it.clientId == clientId }
        return (c.notes + c.documents.map { Entry(it.at, "Document added: ${it.name}") } +
            s.invoices.filter { it.clientId == clientId && it.issued }.flatMap { i -> listOfNotNull(Entry(i.issuedOn!!.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), "Invoice ${i.number}: ${Money(i.totals.total, i.currency)}"), i.cancelledAt?.let { Entry(it, "Invoice ${i.number} cancelled: ${i.cancelReason}") }) } +
            payments.flatMap { p -> listOfNotNull(Entry(p.createdAt, "Payment ${p.number}: ${Money(p.amount, p.currency)}, ${p.method.label}"), p.voidedAt?.let { Entry(it, "Payment ${p.number} taken back: ${p.voidReason}") }) } +
            s.refunds.filter { r -> payments.any { it.id == r.paymentId } }.map { r -> Entry(r.createdAt, "Refund ${r.number}: ${Money(r.amount, payments.first { it.id == r.paymentId }.currency)}, ${r.reason}") } +
            s.projects.filter { it.clientId == clientId }.flatMap { p -> listOfNotNull(Entry(p.createdAt, "Project: ${p.title}"), p.deliveredAt?.let { Entry(it, "Delivered: ${p.title}") }) } +
            s.tickets.filter { it.clientId == clientId }.map { Entry(it.createdAt, "${it.number}: ${it.title}") }).sortedByDescending { it.at }
    }

    // A cell that starts like a formula would be calculated by a spreadsheet. The apostrophe keeps it a text.
    private fun cell(v: String): String = (if (v.isNotEmpty() && v[0] in "=+-@\t\r" && v.toBigDecimalOrNull() == null) "'$v" else v).let { "\"" + it.replace("\"", "\"\"") + "\"" }
    private fun table(rows: List<List<String>>) = rows.joinToString("\r\n", "\uFEFF") { it.joinToString(",") { c -> cell(c) } } + "\r\n"
    private fun amount(v: Long) = java.math.BigDecimal.valueOf(v, 2).toPlainString()

    fun invoicesCsv(s: OfficeState, from: LocalDate, to: LocalDate, today: LocalDate): String = table(
        listOf(listOf("Number", "Date", "Due date", "Client", "GSTIN", "Currency", "Net", "Tax", "Rounding", "Total", "Paid", "Open amount", "Status")) +
            s.invoices.filter { it.issued && it.issuedOn!! in from..to }.sortedBy { it.number }.map { i ->
                val t = i.totals; val c = s.client(i.clientId)
                listOf(i.number, "${i.issuedOn}", "${i.dueOn}", c?.title.orEmpty(), c?.gstin.orEmpty(), i.currency.name, amount(t.net), amount(t.tax), amount(t.rounding), amount(t.total), amount(s.paid(i.id)), amount(s.due(i)), s.label(i, today))
            })

    fun paymentsCsv(s: OfficeState, from: LocalDate, to: LocalDate): String = table(
        listOf(listOf("Number", "Date", "Client", "Kind", "Currency", "Amount", "Method", "Reference", "Seen on the statement", "Status")) +
            s.payments.filter { it.date in from..to }.sortedBy { it.number }.map { p -> listOf(p.number, "${p.date}", s.client(p.clientId)?.title.orEmpty(), "Payment", p.currency.name, amount(p.amount), p.method.label, p.reference, p.checkedOn?.toString().orEmpty(), if (p.valid) "Valid" else "Taken back") } +
            s.refunds.filter { it.date in from..to }.map { r -> val p = s.payment(r.paymentId)!!; listOf(r.number, "${r.date}", s.client(p.clientId)?.title.orEmpty(), "Refund", p.currency.name, amount(-r.amount), r.method.label, r.reference, "", "Valid") })

    fun expensesCsv(s: OfficeState, from: LocalDate, to: LocalDate): String = table(
        listOf(listOf("Date", "Category", "Currency", "Amount", "Note", "Project")) + s.expenses.filter { it.date in from..to }.sortedBy { it.date }.map { e -> listOf("${e.date}", e.category, e.currency.name, amount(e.amount), e.note, s.projects.firstOrNull { it.id == e.projectId }?.title.orEmpty()) })
}
