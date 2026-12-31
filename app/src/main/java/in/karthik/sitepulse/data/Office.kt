package `in`.karthik.sitepulse.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Something the owner asked for that must not happen, with a message for the screen. */
class OfficeRefused(message: String) : Exception(message)

enum class TaxMode(val label: String) { NONE("No tax"), CGST_SGST("GST, same state"), IGST("GST, other state"), OTHER("Other tax") }

/** [quantity], [discount] and [taxRate] are in hundredths: 1.5 hours are 150, 18% is 1800. */
data class Line(val description: String, val quantity: Long, val price: Long, val discount: Int = 0, val taxRate: Int = 0, val code: String = "") {
    val gross: Long get() = Billing.part(price, quantity, 100)
    val net: Long get() = gross - Billing.part(gross, discount.toLong(), 10_000)
}

data class TaxLine(val name: String, val rate: Int, val base: Long, val amount: Long)

/** [discount] contains the discounts of single lines and of the whole invoice. */
data class Totals(val gross: Long, val discount: Long, val net: Long, val taxes: List<TaxLine>, val rounding: Long, val total: Long) { val tax: Long get() = taxes.sumOf { it.amount } }

/** All sums are whole numbers of the smallest unit. Nothing here uses floating point. */
object Billing {
    fun part(amount: Long, rate: Long, of: Long): Long =
        BigDecimal(amount).multiply(BigDecimal(rate)).divide(BigDecimal(of), 0, RoundingMode.HALF_UP).longValueExact()

    fun totals(lines: List<Line>, discount: Long, mode: TaxMode, wholeUnits: Boolean): Totals = try {
        val gross = lines.fold(0L) { sum, l -> Math.addExact(sum, l.gross) }
        val before = lines.fold(0L) { sum, l -> Math.addExact(sum, l.net) }
        if (discount < 0 || discount > before) throw OfficeRefused("The discount is larger than the amount.")
        // The discount of the whole invoice lowers the taxable amount of each line in proportion, without losing a cent.
        val nets = lines.zip(spread(discount, lines.map { it.net })) { l, cut -> l.taxRate to l.net - cut }
        val net = before - discount
        val taxes = if (mode == TaxMode.NONE) emptyList() else nets.groupBy({ it.first }, { it.second }).filterKeys { it > 0 }.toSortedMap().flatMap { (rate, parts) ->
            val base = parts.sum()
            when (mode) {
                TaxMode.CGST_SGST -> part(base, rate.toLong(), 20_000).let { half -> listOf(TaxLine("CGST", rate / 2, base, half), TaxLine("SGST", rate - rate / 2, base, half)) }
                TaxMode.IGST -> listOf(TaxLine("IGST", rate, base, part(base, rate.toLong(), 10_000)))
                else -> listOf(TaxLine("Tax", rate, base, part(base, rate.toLong(), 10_000)))
            }
        }
        val exact = Math.addExact(net, taxes.sumOf { it.amount })
        val rounding = if (wholeUnits) part(exact, 1, 100) * 100 - exact else 0
        Totals(gross, gross - net, net, taxes, rounding, exact + rounding)
    } catch (e: ArithmeticException) {
        throw OfficeRefused("The amount is too large.")
    }

    /** Divides [amount] in proportion to [weights]. The parts always add up to [amount]. */
    fun spread(amount: Long, weights: List<Long>): List<Long> {
        val all = weights.fold(BigDecimal.ZERO) { s, w -> s + BigDecimal(w) }
        if (all.signum() == 0) return weights.map { 0 }
        val exact = weights.map { BigDecimal(amount).multiply(BigDecimal(it)).divide(all, 10, RoundingMode.DOWN) }
        val parts = exact.map { it.setScale(0, RoundingMode.DOWN).toLong() }.toMutableList()
        val rest = (amount - parts.sum()).toInt()
        exact.indices.sortedByDescending { exact[it] - BigDecimal(parts[it]) }.take(rest).forEach { parts[it]++ }
        return parts
    }

    /** "1.5" becomes 150. Null for anything else than a positive number with at most two decimals. */
    fun hundredths(text: String): Long? = Money.parse(text)?.takeIf { it in 1..99_999_900 }
    fun percent(text: String): Int? = if (text.isBlank()) 0 else Money.parse(text)?.takeIf { it <= 10_000 }?.toInt()
    fun plain(hundredths: Long): String = BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString()
}

/** Details for invoices. Name, phone, email, website and address stay in [Company], where the marketing uses them too. */
data class OfficeProfile(
    val gstin: String = "", val pan: String = "", val bankName: String = "", val accountName: String = "", val accountNumber: String = "", val ifsc: String = "",
    val upiId: String = "", val upiName: String = "", val terms: String = "", val instagram: String = "", val linkedin: String = "", val facebook: String = "", val whatsapp: String = "",
    val prefix: String = "INV", /** 4 for a business year from April, 1 for the calendar year. */ val yearStart: Int = 4, val dueDays: Int = 15,
    /** Names of pictures in [OfficeFiles]. */ val logo: String = "", val signature: String = "",
)

/** Checks the form of official numbers. It cannot know whether a number exists. */
object Checks {
    private const val SIGNS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    fun gstin(text: String): Boolean {
        if (!Regex("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]").matches(text)) return false
        val sum = text.take(14).withIndex().sumOf { (i, c) -> (SIGNS.indexOf(c) * (if (i % 2 == 0) 1 else 2)).let { it / 36 + it % 36 } }
        return SIGNS[(36 - sum % 36) % 36] == text[14]
    }

    fun pan(text: String) = Regex("[A-Z]{5}[0-9]{4}[A-Z]").matches(text)
    fun ifsc(text: String) = Regex("[A-Z]{4}0[A-Z0-9]{6}").matches(text)
    fun upi(text: String) = Regex("[A-Za-z0-9._-]{2,64}@[A-Za-z][A-Za-z0-9]{1,30}").matches(text)

    /** What is wrong with a profile, or an empty list. Empty fields are always allowed. */
    fun problems(p: OfficeProfile): List<String> = buildList {
        if (p.gstin.isNotEmpty() && !gstin(p.gstin)) add("The GSTIN is not valid. Compare it with your certificate.")
        if (p.pan.isNotEmpty() && !pan(p.pan)) add("The PAN is not valid. It looks like ABCDE1234F.")
        if (p.gstin.length == 15 && p.pan.isNotEmpty() && p.gstin.substring(2, 12) != p.pan) add("The PAN is not the one inside the GSTIN.")
        if (p.ifsc.isNotEmpty() && !ifsc(p.ifsc)) add("The IFSC is not valid. It has 11 characters, and the fifth is a zero.")
        if (p.accountNumber.isNotEmpty() && !Regex("[A-Z0-9 ]{5,34}").matches(p.accountNumber)) add("The account number has 5 to 34 letters and digits.")
        if (p.upiId.isNotEmpty() && !upi(p.upiId)) add("The UPI ID is not valid. It looks like name@bank.")
        if (!Regex("[A-Z0-9]{1,5}").matches(p.prefix)) add("The start of the invoice number has 1 to 5 capital letters or digits.")
        listOf("Instagram" to p.instagram, "LinkedIn" to p.linkedin, "Facebook" to p.facebook).forEach { (name, link) -> if (link.isNotEmpty() && !link.startsWith("https://")) add("The $name link starts with https://") }
        if (p.whatsapp.isNotEmpty() && !Regex("\\+[0-9 ]{8,18}").matches(p.whatsapp)) add("The WhatsApp number starts with + and the country code.")
    }
}

data class Contact(val name: String, val role: String = "", val phone: String = "", val email: String = "")
data class Entry(val at: Long, val text: String)
data class Document(val id: String, val name: String, val mime: String, val at: Long)

data class Client(
    val id: String, val name: String, val business: String = "", val phone: String = "", val email: String = "", val address: String = "", val gstin: String = "",
    val currency: Currency = Currency.INR, val leadId: String = "", val software: List<String> = emptyList(), val sites: List<String> = emptyList(),
    val contacts: List<Contact> = emptyList(), val notes: List<Entry> = emptyList(), val documents: List<Document> = emptyList(), val createdAt: Long = 0, val archived: Boolean = false,
) { val title: String get() = if (business.isBlank()) name else "$business, $name" }

/** A draft can change. After it was issued, only a cancellation can be added. */
data class Invoice(
    val id: String, val clientId: String, val currency: Currency, val lines: List<Line>, val discount: Long = 0, val taxMode: TaxMode = TaxMode.NONE, val wholeUnits: Boolean = false,
    val terms: String = "", val note: String = "", val dueDays: Int = 15, val createdAt: Long = 0, /** The quotation or the recurring period it comes from. */ val origin: String = "",
    val number: String = "", val issuedOn: LocalDate? = null, val dueOn: LocalDate? = null, /** Everything on the paper at the moment of issue. */ val paper: String = "", val seal: String = "",
    val cancelledAt: Long? = null, val cancelReason: String = "",
) {
    val issued: Boolean get() = number.isNotEmpty()
    val valid: Boolean get() = issued && cancelledAt == null
    val totals: Totals get() = Billing.totals(lines, discount, taxMode, wholeUnits)
}

enum class PayMethod(val label: String) { UPI("UPI"), BANK("Bank transfer"), CASH("Cash"), CARD("Card"), OTHER("Other") }

data class Payment(
    val id: String, val clientId: String, val amount: Long, val currency: Currency, val method: PayMethod, val reference: String, val note: String, val date: LocalDate, val createdAt: Long,
    val number: String, val paper: String, val seal: String, /** Found on the bank statement or counted in the cash box. */ val checkedOn: LocalDate? = null,
    val voidedAt: Long? = null, val voidReason: String = "",
) { val valid: Boolean get() = voidedAt == null }

data class Allocation(val paymentId: String, val invoiceId: String, val amount: Long, val at: Long)

/** Money given back. Without an invoice it comes from the unused part of the payment. */
data class Refund(val id: String, val paymentId: String, val invoiceId: String?, val amount: Long, val method: PayMethod, val reference: String, val reason: String, val date: LocalDate, val createdAt: Long, val number: String)

data class Expense(val id: String, val date: LocalDate, val amount: Long, val currency: Currency, val category: String, val note: String = "", val projectId: String = "")

enum class Every(val label: String, val months: Long) { MONTH("Every month", 1), QUARTER("Every 3 months", 3), HALF("Every 6 months", 6), YEAR("Every year", 12) }

/** [done] counts the periods for which a draft exists. Dates come from [start], so that the 31st does not wander. */
data class Recurring(
    val id: String, val clientId: String, val title: String, val lines: List<Line>, val currency: Currency, val taxMode: TaxMode, val every: Every, val start: LocalDate, val done: Int = 0,
    val end: LocalDate? = null, val dueDays: Int = 15, val active: Boolean = true,
) {
    fun date(n: Int): LocalDate = start.plusMonths(every.months * n)
    val next: LocalDate? get() = date(done).takeIf { active && (end == null || !it.isAfter(end)) }
}

enum class ProjectStatus(val label: String) { PLANNED("Planned"), ACTIVE("In progress"), PAUSED("Paused"), DELIVERED("Delivered") }
data class Task(val id: String, val title: String, val due: LocalDate? = null, val doneAt: Long? = null)
data class ClientProject(
    val id: String, val clientId: String, val title: String, val status: ProjectStatus = ProjectStatus.PLANNED, val deadline: LocalDate? = null, val tasks: List<Task> = emptyList(),
    val siteUrl: String = "", val note: String = "", val createdAt: Long = 0, val deliveredAt: Long? = null,
) { val progress: Int? get() = if (tasks.isEmpty()) null else tasks.count { it.doneAt != null } * 100 / tasks.size }

enum class Priority(val label: String) { URGENT("Urgent"), HIGH("High"), NORMAL("Normal"), LOW("Low") }
enum class TicketStatus(val label: String, val open: Boolean) { OPEN("Unsolved", true), WAITING("Waiting for the client", true), SOLVED("Solved", false) }
data class Ticket(
    val id: String, val number: String, val clientId: String, val title: String, val siteUrl: String = "", val priority: Priority = Priority.NORMAL, val status: TicketStatus = TicketStatus.OPEN,
    val history: List<Entry> = emptyList(), val createdAt: Long = 0,
)

data class OfficeState(
    val profile: OfficeProfile = OfficeProfile(), val clients: List<Client> = emptyList(), val invoices: List<Invoice> = emptyList(), val payments: List<Payment> = emptyList(),
    val allocations: List<Allocation> = emptyList(), val refunds: List<Refund> = emptyList(), val expenses: List<Expense> = emptyList(), val recurring: List<Recurring> = emptyList(),
    val projects: List<ClientProject> = emptyList(), val tickets: List<Ticket> = emptyList(), /** The last number of each series. */ val counters: Map<String, Int> = emptyMap(),
    /** Reminders that were already shown. */ val told: Set<String> = emptySet(),
) {
    fun client(id: String) = clients.firstOrNull { it.id == id }
    fun invoice(id: String) = invoices.firstOrNull { it.id == id }
    fun payment(id: String) = payments.firstOrNull { it.id == id }

    fun paid(invoiceId: String): Long {
        val good = payments.filter { it.valid }.map { it.id }.toSet()
        return allocations.filter { it.invoiceId == invoiceId && it.paymentId in good }.sumOf { it.amount } - refunds.filter { it.invoiceId == invoiceId && it.paymentId in good }.sumOf { it.amount }
    }

    fun due(i: Invoice): Long = if (i.valid) i.totals.total - paid(i.id) else 0
    fun overdue(i: Invoice, today: LocalDate): Boolean = i.dueOn != null && i.dueOn < today && due(i) > 0

    /** The part of a payment that belongs to no invoice yet. */
    fun unused(p: Payment): Long = if (!p.valid) 0 else p.amount - allocations.filter { it.paymentId == p.id }.sumOf { it.amount } - refunds.filter { it.paymentId == p.id && it.invoiceId == null }.sumOf { it.amount }

    fun label(i: Invoice, today: LocalDate): String = when {
        !i.issued -> "Draft"
        i.cancelledAt != null -> "Cancelled"
        due(i) <= 0 -> "Paid"
        overdue(i, today) -> if (paid(i.id) > 0) "Partly paid, overdue" else "Overdue"
        paid(i.id) > 0 -> "Partly paid"
        else -> "Open"
    }

    /** What a client owes, and what was paid in advance, in each currency. */
    fun balance(clientId: String): List<Pair<Money, Money>> = Currency.entries.map { c ->
        Money(invoices.filter { it.clientId == clientId && it.currency == c }.sumOf { due(it) }, c) to Money(payments.filter { it.clientId == clientId && it.currency == c }.sumOf { unused(it) }, c)
    }.filter { it.first.minor != 0L || it.second.minor != 0L }
}
