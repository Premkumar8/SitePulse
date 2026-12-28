package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

enum class Currency(val symbol: String) { INR("₹"), EUR("€"), USD("$"), GBP("£") }

/** Money in the smallest unit, so sums are always exact. */
data class Money(val minor: Long, val currency: Currency) {
    override fun toString(): String {
        val whole = BigDecimal.valueOf(minor, 2).setScale(2).abs()
        val (units, cents) = whole.toPlainString().split(".")
        val grouped = if (currency == Currency.INR) indian(units) else units.reversed().chunked(3).joinToString(",").reversed()
        return (if (minor < 0) "-" else "") + currency.symbol + grouped + if (cents == "00") "" else ".$cents"
    }

    private fun indian(units: String): String {
        if (units.length <= 3) return units
        return units.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + units.takeLast(3)
    }

    companion object {
        /** Null for anything that is not a positive amount with at most two decimals. */
        fun parse(text: String): Long? = text.trim().replace(",", "").toBigDecimalOrNull()
            ?.takeIf { it.signum() >= 0 && it.stripTrailingZeros().scale() <= 2 && it < BigDecimal("1000000000000") }
            ?.movePointRight(2)?.toLong()
    }
}

enum class Stage(val label: String, val open: Boolean = true) {
    NEW("New"), CONTACTED("Contacted"), DEMO("Demo"), PROPOSAL("Proposal sent"), NEGOTIATION("Negotiation"), WON("Won", false), LOST("Lost", false)
}

data class LeadNote(val at: Long, val text: String)

data class Lead(
    val id: String,
    val name: String,
    val business: String = "",
    val phone: String = "",
    val email: String = "",
    val product: String = "",
    val need: String = "",
    val stage: Stage = Stage.NEW,
    val value: Long = 0,
    val currency: Currency = Currency.INR,
    val followUpAt: Long? = null,
    val createdAt: Long = 0,
    val closedAt: Long? = null,
    val notes: List<LeadNote> = emptyList(),
    /** The campaign and the channel that brought this lead, if known. */
    val campaignId: String = "",
    val channel: String = "",
)

/** A score with its reasons. It counts what is known about a lead and does not predict anything. */
object LeadScore {
    fun reasons(lead: Lead, now: Long): List<Pair<String, Int>> = buildList {
        if (lead.phone.isNotBlank() || lead.email.isNotBlank()) add("Can be contacted" to 20)
        if (lead.need.isNotBlank()) add("The need is known" to 20)
        if (lead.value > 0) add("The value is known" to 10)
        when (lead.stage) {
            Stage.CONTACTED -> add("Answered" to 10)
            Stage.DEMO -> add("Agreed to a demo" to 25)
            Stage.PROPOSAL -> add("Has a proposal" to 35)
            Stage.NEGOTIATION -> add("Is negotiating" to 45)
            else -> Unit
        }
        val last = lead.notes.maxOfOrNull { it.at } ?: lead.createdAt
        if (now - last < 7 * DAY_MS) add("Contact in the last week" to 5) else if (now - last > 30 * DAY_MS) add("No contact for a month" to -20)
    }

    fun score(lead: Lead, now: Long): Int = reasons(lead, now).sumOf { it.second }.coerceIn(0, 100)
    private const val DAY_MS = 86_400_000L
}

data class QuoteItem(val description: String, val quantity: Int, val price: Long) {
    val total: Long get() = quantity * price
}

enum class QuoteType(val title: String, val included: List<String>) {
    WEBSITE("Website development quotation", listOf("Design and development", "Mobile layout", "Going live on your domain")),
    ANDROID("Android application proposal", listOf("App design and development", "Testing on Android phones", "Signed app file")),
    ERP("ERP development proposal", listOf("Analysis of your processes", "Development in agreed steps", "Training")),
    CRM("CRM software quotation", listOf("Setup for your team", "Import of existing contacts", "Training")),
    AI("AI automation proposal", listOf("Analysis of the task", "Prototype with your sample data", "Setup and handover")),
    MAINTENANCE("Monthly maintenance contract", listOf("Monitoring", "Security updates", "Small changes")),
    SAAS("Software subscription", listOf("Use of the software", "Hosting", "Updates")),
}

data class Quote(
    val number: String,
    val leadId: String,
    val customer: String,
    val type: QuoteType,
    val items: List<QuoteItem>,
    val currency: Currency,
    /** In hundredths of a percent: 18% is 1800. */
    val taxRate: Int,
    val monthly: Boolean,
    val validDays: Int,
    val terms: String,
    val createdAt: Long,
) {
    val net: Long get() = items.sumOf { it.total }
    val tax: Long get() = BigDecimal(net).multiply(BigDecimal(taxRate)).divide(BigDecimal(10_000), 0, RoundingMode.HALF_UP).toLong()
    val total: Long get() = net + tax
}

data class SalesNumbers(val open: Int, val won: Int, val lost: Int, val wonValue: List<Money>, val openValue: List<Money>, val conversion: Int?)

class SalesStore(private val kv: KeyValueStore) {
    fun leads(): List<Lead> = kv.get("leads")?.let { raw ->
        JSONArray(raw).objects().map { o ->
            Lead(
                o.getString("id"), o.getString("name"), o.getString("business"), o.getString("phone"), o.getString("email"), o.getString("product"),
                o.getString("need"), Stage.valueOf(o.getString("stage")), o.getLong("value"), Currency.valueOf(o.getString("currency")),
                if (o.isNull("followUpAt")) null else o.getLong("followUpAt"), o.getLong("createdAt"), if (o.isNull("closedAt")) null else o.getLong("closedAt"),
                o.getJSONArray("notes").objects().map { LeadNote(it.getLong("at"), it.getString("text")) }, o.optString("campaign"), o.optString("channel"),
            )
        }
    } ?: emptyList()

    fun saveLead(lead: Lead, now: Long): Lead {
        val before = leads().firstOrNull { it.id == lead.id }
        val saved = when {
            lead.stage.open -> lead.copy(closedAt = null)
            before?.stage != lead.stage -> lead.copy(closedAt = now, followUpAt = null)
            else -> lead
        }.let { if (before != null && before.stage != it.stage) it.copy(notes = it.notes + LeadNote(now, "${before.stage.label} → ${it.stage.label}")) else it }
        store(if (before == null) listOf(saved) + leads() else leads().map { if (it.id == saved.id) saved else it })
        return saved
    }

    fun deleteLead(id: String) {
        store(leads().filter { it.id != id })
        saveQuotes(quotes().filter { it.leadId != id })
    }

    fun due(now: Long): List<Lead> = leads().filter { it.stage.open && it.followUpAt != null && it.followUpAt <= now }.sortedBy { it.followUpAt }

    /** Leads that need a reminder now. Each is reported once per planned follow-up. */
    fun takeReminders(now: Long): List<Lead> = due(now).filter {
        val key = "reminded:${it.id}"
        (kv.get(key) != it.followUpAt.toString()).also { new -> if (new) kv.put(key, it.followUpAt.toString()) }
    }

    fun numbers(): SalesNumbers {
        val all = leads()
        fun sums(leads: List<Lead>) = leads.filter { it.value > 0 }.groupBy { it.currency }.map { (c, l) -> Money(l.sumOf { it.value }, c) }.sortedBy { it.currency }
        val won = all.filter { it.stage == Stage.WON }
        val lost = all.count { it.stage == Stage.LOST }
        val open = all.filter { it.stage.open }
        val closed = won.size + lost
        return SalesNumbers(open.size, won.size, lost, sums(won), sums(open), if (closed < MIN_CLOSED) null else won.size * 100 / closed)
    }

    /** Newest first. */
    fun quotes(): List<Quote> = kv.get("quotes")?.let { raw ->
        JSONArray(raw).objects().map { o ->
            Quote(
                o.getString("number"), o.getString("leadId"), o.getString("customer"), QuoteType.valueOf(o.getString("type")),
                o.getJSONArray("items").objects().map { QuoteItem(it.getString("d"), it.getInt("q"), it.getLong("p")) },
                Currency.valueOf(o.getString("currency")), o.getInt("taxRate"), o.getBoolean("monthly"), o.getInt("validDays"), o.getString("terms"), o.getLong("createdAt"),
            )
        }
    } ?: emptyList()

    fun nextNumber(year: Int): String {
        val last = quotes().mapNotNull { q -> q.number.removePrefix("Q$year-").takeIf { it != q.number }?.toIntOrNull() }.maxOrNull() ?: 0
        return "Q$year-" + (last + 1).toString().padStart(3, '0')
    }

    fun addQuote(quote: Quote) = saveQuotes(listOf(quote) + quotes())

    private fun saveQuotes(quotes: List<Quote>) = kv.put("quotes", JSONArray().also { a ->
        quotes.forEach { q ->
            a.put(JSONObject().put("number", q.number).put("leadId", q.leadId).put("customer", q.customer).put("type", q.type.name)
                .put("items", JSONArray().also { i -> q.items.forEach { i.put(JSONObject().put("d", it.description).put("q", it.quantity).put("p", it.price)) } })
                .put("currency", q.currency.name).put("taxRate", q.taxRate).put("monthly", q.monthly).put("validDays", q.validDays)
                .put("terms", q.terms).put("createdAt", q.createdAt))
        }
    }.toString())

    private fun store(leads: List<Lead>) = kv.put("leads", JSONArray().also { a ->
        leads.forEach { l ->
            a.put(JSONObject().put("id", l.id).put("name", l.name).put("business", l.business).put("phone", l.phone).put("email", l.email)
                .put("product", l.product).put("need", l.need).put("stage", l.stage.name).put("value", l.value).put("currency", l.currency.name)
                .put("followUpAt", l.followUpAt ?: JSONObject.NULL).put("createdAt", l.createdAt).put("closedAt", l.closedAt ?: JSONObject.NULL).put("campaign", l.campaignId).put("channel", l.channel)
                .put("notes", JSONArray().also { n -> l.notes.forEach { n.put(JSONObject().put("at", it.at).put("text", it.text)) } }))
        }
    }.toString())

    companion object { const val MIN_CLOSED = 5 }
}
