package `in`.karthik.sitepulse.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Desk(val label: String, val purpose: String) {
    SALES("Sales", "Who to contact next, with a message."), QUOTE("Quotations", "Quotations that wait for an answer."), INVOICE("Invoices", "What stops or waits before an invoice."),
    COLLECTION("Collections", "Friendly reminders for open invoices."), SUPPORT("Support", "Answers for open tickets."), PROJECT("Projects", "Progress reports for clients."), GROWTH("Growth", "What a client could use next."),
}

/** [reason] names the records behind the advice. [message] is a draft that the owner reads, changes and shares. */
data class Hint(val title: String, val reason: String, val message: String = "", val phone: String = "", val open: String = "")

/**
 * Seven helpers that only read the records on this phone. They work without internet and without any AI.
 * They never send, issue or book anything.
 */
object OfficeAssistant {
    fun advise(desk: Desk, s: OfficeState, leads: List<Lead>, quotes: List<Quote>, company: Company, now: Long, today: LocalDate, siteStates: Map<String, String> = emptyMap()): List<Hint> {
        val me = company.name.ifBlank { "us" }
        val sign = if (company.name.isBlank()) "" else "\n${company.name}"
        fun name(c: Client?) = c?.name ?: "there"
        return when (desk) {
            Desk.SALES -> leads.filter { it.stage.open }.sortedByDescending { LeadScore.score(it, now) }.take(5).map { l ->
                val last = l.notes.maxOfOrNull { it.at } ?: l.createdAt
                val days = (now - last) / 86_400_000
                val about = l.product.ifBlank { "your enquiry" }
                Hint("${l.name}: ${nextStep(l.stage)}", "${l.stage.label}, score ${LeadScore.score(l, now)}, last contact ${if (days == 0L) "today" else "$days days ago"}." + if (l.need.isBlank()) " The need is not written down yet." else " Need: ${l.need.take(120)}",
                    when (l.stage) {
                        Stage.NEW -> "Hello ${l.name}, thank you for asking about $about. What would you like to improve first? I can show you a short demo when it suits you.$sign"
                        Stage.CONTACTED, Stage.DEMO -> "Hello ${l.name}, did you have time to think about $about? If something is unclear, I am happy to show it to you again.$sign"
                        else -> "Hello ${l.name}, do you have questions about the quotation for $about? Tell me what should change, and I will adjust it.$sign"
                    }, l.phone, "leads")
            }
            Desk.QUOTE -> quotes.filter { q -> s.invoices.none { it.origin == "quote:${q.number}" } && leads.any { it.id == q.leadId && it.stage != Stage.LOST } }.map { q ->
                val left = ChronoUnit.DAYS.between(today, java.time.Instant.ofEpochMilli(q.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().plusDays(q.validDays.toLong()))
                val lead = leads.first { it.id == q.leadId }
                Hint("${q.number}, ${q.customer}", "${Money(q.total, q.currency)}, " + if (left < 0) "no longer valid since ${-left} days. Write a new one." else "valid for $left more days. Tap Accepted when the customer agrees.",
                    if (left < 0) "" else "Hello ${lead.name}, our quotation ${q.number} over ${Money(q.total, q.currency)} is valid for $left more days. Shall we start?$sign", lead.phone, "workflow")
            }
            Desk.INVOICE -> s.invoices.filter { !it.issued }.map { i ->
                val problems = OfficeStore.issueProblems(s, i, company)
                Hint("Draft for ${s.client(i.clientId)?.title}, ${Money(i.totals.total, i.currency)}", problems.firstOrNull() ?: "Complete. Read it and issue it.", open = "invoice:${i.id}")
            } + s.projects.filter { p -> p.status == ProjectStatus.DELIVERED && s.invoices.none { it.clientId == p.clientId && it.createdAt >= p.createdAt } }.map { p -> Hint("${p.title} is delivered", "There is no invoice for ${s.client(p.clientId)?.title} since this project began.", open = "newinvoice:${p.clientId}") }
            Desk.COLLECTION -> s.invoices.filter { s.due(it) > 0 && it.dueOn!! <= today.plusDays(3) }.sortedBy { it.dueOn }.map { i ->
                val late = ChronoUnit.DAYS.between(i.dueOn, today); val c = s.client(i.clientId); val open = Money(s.due(i), i.currency)
                val pay = if (i.currency == Currency.INR && s.profile.upiId.isNotEmpty()) " You can pay by UPI to ${s.profile.upiId}." else ""
                Hint("${i.number}, ${c?.title}: $open", if (late > 0) "$late days overdue, due on ${OfficeStore.show(i.dueOn!!)}." else "Due on ${OfficeStore.show(i.dueOn!!)}.",
                    when {
                        late <= 0 -> "Hello ${name(c)}, a short note: invoice ${i.number} over $open is due on ${OfficeStore.show(i.dueOn!!)}.$pay Thank you.$sign"
                        late <= 14 -> "Hello ${name(c)}, invoice ${i.number} over $open was due on ${OfficeStore.show(i.dueOn!!)}. Perhaps it was overlooked.$pay If you have paid already, please tell me the date. Thank you.$sign"
                        else -> "Hello ${name(c)}, invoice ${i.number} over $open has been open for $late days since its due date. Please tell me by when you will pay it, or if something is wrong with it.$pay$sign"
                    }, c?.phone.orEmpty(), "invoice:${i.id}")
            }
            Desk.SUPPORT -> s.tickets.filter { it.status.open }.sortedWith(compareBy({ it.priority }, { it.createdAt })).map { t ->
                val c = s.client(t.clientId); val site = siteStates[t.siteUrl]
                Hint("${t.number} ${t.title}", "${c?.title}, ${t.priority.label.lowercase()}, ${t.status.label.lowercase()}, open for ${(now - t.createdAt) / 86_400_000} days." + (site?.let { " Website now: $it." } ?: ""),
                    "Hello ${name(c)}, about ${t.number} (${t.title}): " + (if (t.status == TicketStatus.WAITING) "I still need your answer to continue. Could you send it to me?" else "I have received it and am working on it. I will write to you as soon as there is news.") + sign, c?.phone.orEmpty(), "ticket:${t.id}")
            }
            Desk.PROJECT -> s.projects.filter { it.status == ProjectStatus.ACTIVE || it.status == ProjectStatus.PLANNED }.map { p ->
                val c = s.client(p.clientId); val done = p.tasks.filter { it.doneAt != null }; val next = p.tasks.filter { it.doneAt == null }
                Hint("${p.title}, ${c?.title}", listOfNotNull(p.progress?.let { "${done.size} of ${p.tasks.size} tasks done" } ?: "no tasks written down yet", p.deadline?.let { "deadline ${OfficeStore.show(it)}" }).joinToString(", ") + ".",
                    if (p.tasks.isEmpty()) "" else "Hello ${name(c)}, here is where ${p.title} stands: ${done.size} of ${p.tasks.size} steps are done." + (if (done.isEmpty()) "" else "\nDone: ${done.takeLast(3).joinToString { it.title }}.") + (next.firstOrNull()?.let { "\nNext: ${it.title}." } ?: "") + (p.deadline?.let { "\nPlanned date: ${OfficeStore.show(it)}." } ?: "") + sign,
                    c?.phone.orEmpty(), "project:${p.id}")
            }
            Desk.GROWTH -> s.clients.filter { !it.archived }.mapNotNull { c ->
                val care = s.recurring.any { it.clientId == c.id && it.active }; val delivered = s.projects.any { it.clientId == c.id && it.status == ProjectStatus.DELIVERED }
                val late = s.invoices.any { it.clientId == c.id && s.overdue(it, today) }; val open = s.tickets.any { it.clientId == c.id && it.status.open }
                when {
                    late || open -> null // first solve what is open
                    delivered && !care -> Hint("${c.title}: maintenance", "A project is delivered, and there is no maintenance contract.", "Hello ${c.name}, your project is running. Would you like us to look after updates and monitoring from now on? I can send you an offer for a fixed monthly price.$sign", c.phone, "client:${c.id}")
                    c.sites.isEmpty() && c.software.isNotEmpty() -> Hint("${c.title}: website", "They use ${c.software.joinToString()}, and no website is linked.", "Hello ${c.name}, do you already have a website for your business? If you like, I can show you what others in your trade use.$sign", c.phone, "client:${c.id}")
                    else -> null
                }
            }
        }.take(20).also { check(me.isNotEmpty()) }
    }

    private fun nextStep(stage: Stage) = when (stage) { Stage.NEW -> "write the first message"; Stage.CONTACTED -> "offer a demo"; Stage.DEMO -> "send a quotation"; Stage.PROPOSAL, Stage.NEGOTIATION -> "ask for a decision"; else -> "" }

    /** For an outside AI: the words of the message without anything that names the customer. [restore] puts the names back on the phone. */
    data class Masked(val text: String, private val names: Map<String, String>) { fun restore(answer: String) = names.entries.fold(answer) { t, (mark, real) -> t.replace(mark, real) } }
    fun mask(text: String, s: OfficeState, leads: List<Lead>): Masked {
        val names = (s.clients.flatMap { listOf(it.business, it.name) + it.contacts.map { c -> c.name } } + leads.flatMap { listOf(it.business, it.name) } + s.profile.upiId).filter { it.length >= 2 }.distinct().sortedByDescending { it.length }
        val used = mutableMapOf<String, String>()
        var out = text
        names.forEach { n -> if (out.contains(n, ignoreCase = true)) { val mark = "[NAME${used.size + 1}]"; used[mark] = n; out = out.replace(n, mark, ignoreCase = true) } }
        return Masked(out, used)
    }
}

/** One step on the way from an enquiry to support, for one client or lead. */
data class FlowStep(val title: String, val done: Boolean, val open: String = "")

object Workflow {
    fun steps(s: OfficeState, lead: Lead?, client: Client?, quotes: List<Quote>): List<FlowStep> {
        val q = quotes.filter { it.leadId == (lead?.id ?: client?.leadId) && it.leadId.isNotEmpty() }
        val mine = s.invoices.filter { it.clientId == client?.id }
        val projects = s.projects.filter { it.clientId == client?.id }
        return listOf(
            FlowStep("Enquiry", lead != null || client != null, "leads"), FlowStep("Quotation", q.isNotEmpty(), "leads"), FlowStep("Client", client != null, "workflow"),
            FlowStep("Invoice", mine.any { it.valid }, mine.firstOrNull { !it.issued }?.let { "invoice:${it.id}" } ?: client?.let { "newinvoice:${it.id}" } ?: "workflow"),
            FlowStep("Payment", mine.any { it.valid } && mine.filter { it.valid }.all { s.due(it) <= 0 }, mine.firstOrNull { s.due(it) > 0 }?.let { "pay:${it.id}" } ?: "payments"),
            FlowStep("Project", projects.isNotEmpty(), client?.let { "newproject:${it.id}" } ?: "projects"), FlowStep("Delivery", projects.isNotEmpty() && projects.all { it.status == ProjectStatus.DELIVERED }, projects.firstOrNull { it.status != ProjectStatus.DELIVERED }?.let { "project:${it.id}" } ?: "projects"),
            FlowStep("Support", client != null && s.recurring.any { it.clientId == client.id && it.active }, client?.let { "newrecurring:${it.id}" } ?: "tickets"),
        )
    }
}

/** What a sentence asks for. [open] is a page with the fields filled in. Nothing is saved before the owner confirms there. */
data class OfficeIntent(val text: String, val open: String)

/** Understands business sentences in English, and the most common ones in Tamil and Tanglish, without any AI. */
object OfficeCommands {
    private val AMOUNT = Regex("""(?:₹|rs\.?|inr|€|\$|£)?\s*(\d[\d,]*(?:\.\d{1,2})?)(?!\d*%)""")

    fun parse(sentence: String, s: OfficeState, today: LocalDate): OfficeIntent? {
        val t = " " + sentence.lowercase().replace(Regex("[?!;:\"]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        fun has(vararg w: String) = w.any { it in t }
        // These belong to the websites or to the marketing.
        if (has("supabase", "vercel", "database", "deployment", "github", "website is", " post ", " posts ", "linkedin", "instagram", "facebook", "campaign", "advert", "poster") && !has("ticket", "complaint")) return null
        val client = client(t, s)
        val amount = AMOUNT.findAll(t.replace(Regex("\\b(inv|rcp|rfd|t|q)-?\\d[\\w-]*"), " ")).mapNotNull { m -> Money.parse(m.groupValues[1])?.takeIf { it > 0 } }.firstOrNull()
        val method = when { has(" upi", "gpay", "phonepe", "paytm") -> "UPI"; has(" cash", "பணமாக") -> "CASH"; has(" bank", "transfer", "neft", "imps") -> "BANK"; else -> "" }
        val who = client?.title ?: ""
        fun page(name: String, vararg v: Pair<String, String?>) = name + v.filter { !it.second.isNullOrEmpty() }.joinToString("&", "?") { "${it.first}=${java.net.URLEncoder.encode(it.second, "UTF-8")}" }.takeIf { it != "?" }.orEmpty()
        val money = amount?.let { Billing.plain(it) }
        return when {
            has("who owes", "outstanding", "receivable", "unpaid", "overdue", "பாக்கி", "baaki", "bakki") -> {
                val open = s.invoices.filter { s.due(it) > 0 && (client == null || it.clientId == client.id) }
                val sums = open.groupBy { it.currency }.map { (c, l) -> Money(l.sumOf { s.due(it) }, c) }
                OfficeIntent(if (open.isEmpty()) "Nobody owes you money${if (client == null) "" else ", including $who"}." else "${open.size} open: ${sums.joinToString(" + ")}.\n" + open.sortedBy { it.dueOn }.take(5).joinToString("\n") { "${it.number}, ${s.client(it.clientId)?.title}: ${Money(s.due(it), it.currency)}, ${s.label(it, today).lowercase()}" }, "invoices")
            }
            has("refund") -> OfficeIntent("Open the payment there and choose Refund. Nothing is booked before you confirm.", "payments")
            has("payment", " paid ", "received", "பணம் வந்த", "panam vandh") -> OfficeIntent("I prepared the payment${if (who.isEmpty()) "" else " of $who"}. Check it against your bank or cash, then confirm.", page("newpayment", "client" to client?.id, "amount" to money, "method" to method))
            has("expense", " spent ", "செலவு", "selavu") -> OfficeIntent("I prepared the expense. Check it and save.", page("newexpense", "amount" to money, "note" to Regex("(?:for|on) ([\\p{L} ]{3,40})").find(t)?.groupValues?.get(1)?.trim()))
            has("invoice", " bill ", "பில்") && has("create", "make", "write", "new ", " add ", "prepare", "podu", "போடு") -> OfficeIntent("I prepared an invoice draft${if (who.isEmpty()) "" else " for $who"}. It gets its number only when you issue it.", page("newinvoice", "client" to client?.id, "amount" to money))
            has("invoice", " bills ", "பில்") -> OfficeIntent("${s.invoices.count { !it.issued }} drafts, ${s.invoices.count { s.due(it) > 0 }} open, ${s.invoices.count { s.overdue(it, today) }} overdue.", "invoices")
            has("ticket", "complaint", "support request", "புகார்") -> if (has("new", "create", "open", " add ", "complaint", "புகார்")) OfficeIntent("I prepared a ticket${if (who.isEmpty()) "" else " for $who"}. Check it and save.", page("newticket", "client" to client?.id, "text" to sentence.trim()))
                else OfficeIntent("${s.tickets.count { it.status.open }} open tickets, ${s.tickets.count { it.status.open && it.priority == Priority.URGENT }} urgent.", "tickets")
            has("project", "deadline", "திட்ட") -> OfficeIntent(s.projects.filter { it.status != ProjectStatus.DELIVERED }.let { l -> if (l.isEmpty()) "No open projects." else l.take(5).joinToString("\n") { "${it.title}: ${it.progress?.let { p -> "$p% done" } ?: "no tasks yet"}${it.deadline?.let { d -> ", due ${OfficeStore.show(d)}" } ?: ""}" } }, "projects")
            has("renewal", "recurring", "maintenance contract") -> OfficeIntent("${s.recurring.count { it.active }} active recurring bills.", "recurring")
            has("profit", "revenue", "expenses", "income", "லாபம்", "laabam") -> {
                val (from, to) = OfficeReports.range(Span.MONTH, today, s.profile.yearStart)
                OfficeIntent(OfficeReports.periods(s, from, to, today).joinToString("\n") { "This month: invoiced ${Money(it.revenue, it.currency)}, expenses ${Money(it.expenses, it.currency)}, profit ${Money(it.profit, it.currency)}. Open ${Money(it.receivable, it.currency)}." }.ifEmpty { "There are no invoices or expenses yet." }, "reports")
            }
            has("enquiry", "inquiry", "விசாரணை") && has("new", " add ", "from", "புதிய") -> OfficeIntent("I prepared a new lead. Check it and save.", page("newlead", "text" to sentence.trim()))
            has(" client", " customer") && has(" all ", "list", "show", "how many") -> OfficeIntent("${s.clients.count { !it.archived }} clients.", "clients")
            client != null && has("balance", "account", "history", " show ", "open ", "கணக்கு", "kanakku") -> OfficeIntent("$who: " + s.balance(client.id).joinToString("; ") { (owes, ahead) -> listOfNotNull("owes $owes".takeIf { owes.minor > 0 }, "paid $ahead in advance".takeIf { ahead.minor > 0 }).joinToString(", ") }.ifEmpty { "nothing open" } + ".", "client:${client.id}")
            has("business dashboard", "my business", "business overview", "office") -> OfficeIntent("Here is your business.", "home")
            else -> null
        }
    }

    /** Only a clear match counts. Two clients with the same first name are left for the owner to choose. */
    fun client(t: String, s: OfficeState): Client? {
        val scores = s.clients.filter { !it.archived }.map { c -> c to "${c.name} ${c.business}".lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length >= 3 && it !in COMMON }.toSet().count { " $it " in t || " $it's " in t || " $it, " in t || " $it. " in t } }.filter { it.second > 0 }
        val best = scores.maxOfOrNull { it.second } ?: return null
        return scores.filter { it.second == best }.singleOrNull()?.first
    }
    private val COMMON = setOf("the", "and", "for", "from", "shop", "store", "stores", "new", "traders", "company", "ltd", "pvt", "invoice", "payment", "cash", "bank", "bill")
}
