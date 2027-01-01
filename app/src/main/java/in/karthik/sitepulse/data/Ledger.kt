package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Totals of open invoices and stock. Customer names are shown once after the import and never stored. */
data class InvoiceSummary(val open: Int, val openTotal: Double, val overdue: Int, val overdueTotal: Double, val oldest: LocalDate?, val skipped: Int, val at: Long)

data class StockSummary(val items: Int, val low: List<String>, val empty: List<String>, val skipped: Int, val at: Long)

object Ledger {
    private val AMOUNT = listOf("open amount", "outstanding", "balance", "due amount", "amount due", "amount", "total", "importo", "totale")
    private val DUE = listOf("due date", "due", "payment date", "scadenza", "date", "invoice date", "data")
    private val PAID = listOf("paid", "status", "payment status", "pagato", "stato")
    private val PAID_WORDS = setOf("paid", "yes", "true", "closed", "1", "pagato", "si", "sì")
    private val ITEM = listOf("item", "product", "name", "item name", "articolo", "prodotto", "description")
    private val QUANTITY = listOf("quantity", "stock", "qty", "in stock", "available", "quantità", "quantita", "giacenza")
    private val MINIMUM = listOf("minimum", "min", "min stock", "reorder level", "minimo", "scorta minima")

    fun invoices(text: String, today: LocalDate, now: Long): InvoiceSummary {
        val (header, body) = SalesCsv.table(text)
        fun column(names: List<String>) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val amount = column(AMOUNT) ?: throw SalesCsv.Unreadable("No amount column found. Name one column \"Amount\".")
        val due = column(DUE) ?: throw SalesCsv.Unreadable("No date column found. Name one column \"Due date\".")
        val paid = column(PAID)
        var skipped = 0
        val open = body.mapNotNull { row ->
            if (paid != null && row.getOrElse(paid) { "" }.trim().lowercase() in PAID_WORDS) return@mapNotNull null
            val value = SalesCsv.parseAmount(row.getOrElse(amount) { "" })
            val day = SalesCsv.parseDay(row.getOrElse(due) { "" })
            if (value == null || day == null) { skipped++; null } else if (value <= 0) null else day to value
        }
        val late = open.filter { it.first < today }
        return InvoiceSummary(open.size, open.sumOf { it.second }, late.size, late.sumOf { it.second }, late.minOfOrNull { it.first }, skipped, now)
    }

    fun stock(text: String, now: Long): StockSummary {
        val (header, body) = SalesCsv.table(text)
        fun column(names: List<String>) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val item = column(ITEM) ?: throw SalesCsv.Unreadable("No product column found. Name one column \"Item\".")
        val quantity = column(QUANTITY) ?: throw SalesCsv.Unreadable("No quantity column found. Name one column \"Quantity\".")
        val minimum = column(MINIMUM)
        val rows = body.map { r -> Triple(r.getOrElse(item) { "" }.trim().take(60), SalesCsv.parseAmount(r.getOrElse(quantity) { "" }), minimum?.let { SalesCsv.parseAmount(r.getOrElse(it) { "" }) }) }
        val good = rows.filter { it.first.isNotEmpty() && it.second != null }
        return StockSummary(good.size, good.filter { it.second!! > 0 && it.third != null && it.second!! < it.third!! }.map { it.first }.take(20), good.filter { it.second!! <= 0 }.map { it.first }.take(20), rows.size - good.size, now)
    }

    fun toJson(s: InvoiceSummary): String = JSONObject().put("open", s.open).put("total", s.openTotal).put("late", s.overdue).put("lateTotal", s.overdueTotal).put("oldest", s.oldest?.toString() ?: JSONObject.NULL).put("skipped", s.skipped).put("at", s.at).toString()
    fun invoicesFrom(json: String): InvoiceSummary = JSONObject(json).let { InvoiceSummary(it.getInt("open"), it.getDouble("total"), it.getInt("late"), it.getDouble("lateTotal"), if (it.isNull("oldest")) null else LocalDate.parse(it.getString("oldest")), it.getInt("skipped"), it.getLong("at")) }
    fun toJson(s: StockSummary): String = JSONObject().put("items", s.items).put("low", JSONArray(s.low)).put("empty", JSONArray(s.empty)).put("skipped", s.skipped).put("at", s.at).toString()
    fun stockFrom(json: String): StockSummary = JSONObject(json).let { StockSummary(it.getInt("items"), it.getJSONArray("low").strings(), it.getJSONArray("empty").strings(), it.getInt("skipped"), it.getLong("at")) }
}

/** The last briefings, so that a day can be looked up and shared later. */
class BriefingArchive(private val kv: KeyValueStore) {
    /** Newest first. */
    fun all(): List<Pair<Long, String>> = kv.get("briefings")?.let { raw -> JSONArray(raw).objects().map { it.getLong("at") to it.getString("text") } } ?: emptyList()

    fun add(at: Long, text: String) = kv.put("briefings", JSONArray().also { a -> (listOf(at to text) + all()).take(MOST).forEach { a.put(JSONObject().put("at", it.first).put("text", it.second)) } }.toString())

    companion object { const val MOST = 60 }
}
