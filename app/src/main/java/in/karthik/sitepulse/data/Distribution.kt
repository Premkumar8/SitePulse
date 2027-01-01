package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Totals of the Eagle Distribution app. Names of shops are never kept. */
data class DistributionNumbers(val sales: BusinessNumbers?, val invoices: InvoiceSummary, val stock: StockSummary, val samples: Int)

/** Reads what the distribution app and its dashboard store in their Firebase database. */
object Distribution {
    /** The dashboard's page carries the public settings of its own database. */
    data class Place(val database: String, val webKey: String)

    /** The dashboard shows a product as low from this quantity on. */
    private const val LOW = 10

    /** An order has no due date. After this time without payment it counts as overdue. */
    const val DAYS_TO_PAY = 30L

    /** Shops that older versions of the app wrote into the database as examples. */
    private val SAMPLES = setOf("supermart plaza", "eagle eye grocery", "downtown general store")

    fun place(page: String, allowed: (String) -> Boolean = ::isFirebase): Place? {
        fun setting(name: String) = Regex("""["']?\b$name["']?\s*:\s*["']([^"'\s]+)["']""").find(page)?.groupValues?.get(1)
        val database = setting("databaseURL")?.trimEnd('/')?.takeIf(allowed) ?: return null
        return Place(database, setting("apiKey") ?: return null)
    }

    /** The sign-in is sent only to a database of Google, whatever the page says. */
    fun isFirebase(url: String): Boolean = Regex("""https://[a-z0-9-]+(\.[a-z0-9-]+)?\.(firebasedatabase\.app|firebaseio\.com)""").matches(url)

    /** Firebase answers with a list instead of an object when the keys are small numbers, and with gaps as null. */
    fun records(json: String): List<JSONObject> = try {
        when (val value = JSONTokener(json).nextValue()) {
            is JSONArray -> (0 until value.length()).mapNotNull { value.optJSONObject(it) }
            is JSONObject -> value.keys().asSequence().mapNotNull { value.optJSONObject(it) }.toList()
            JSONObject.NULL -> emptyList()
            else -> throw JSONException("No records")
        }
    } catch (e: JSONException) {
        throw SalesCsv.Unreadable("The database sent an answer that could not be read.")
    }

    fun read(orders: String, items: String, products: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): DistributionNumbers {
        val all = records(orders).filter { !it.optString("status").equals("Cancelled", ignoreCase = true) }
        val good = all.filter { it.optLong("orderDate") > 0 && it.optDouble("totalAmount").let { v -> !v.isNaN() && v > 0 } }
        fun day(o: JSONObject): LocalDate = Instant.ofEpochMilli(o.getLong("orderDate")).atZone(zone).toLocalDate()
        fun total(o: JSONObject) = o.getDouble("totalAmount")
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

        val counted = good.map { it.optInt("id") }.toSet()
        val best = records(items).filter { it.optInt("orderId") in counted && it.optString("productName").isNotBlank() && !it.optDouble("totalPrice").isNaN() }
            .groupBy { it.getString("productName").trim().take(60) }.map { (name, rows) -> name to rows.sumOf { it.getDouble("totalPrice") } }.sortedByDescending { it.second }.take(10)
        val sales = if (good.isEmpty()) null else BusinessNumbers(
            "Eagle Distribution", good.minOf(::day), good.maxOf(::day), good.size, good.sumOf(::total),
            good.groupBy { YearMonth.from(day(it)) }.toSortedMap().map { (m, rows) -> m to rows.sumOf(::total) }, best,
            good.groupBy { day(it).dayOfWeek }.toSortedMap().map { (d, rows) -> d to rows.sumOf(::total) }, all.size - good.size, now,
        )

        val open = good.filter { !it.optString("paymentStatus").equals("Paid", ignoreCase = true) }
            .map { day(it) to total(it) - it.optDouble("paidAmount", 0.0) }.filter { it.second > 0.005 }
        val late = open.filter { it.first.plusDays(DAYS_TO_PAY) < today }
        val invoices = InvoiceSummary(open.size, open.sumOf { it.second }, late.size, late.sumOf { it.second }, late.minOfOrNull { it.first.plusDays(DAYS_TO_PAY) }, all.size - good.size, now)

        val goods = records(products)
        val known = goods.filter { it.optString("name").isNotBlank() && it.has("stockQuantity") && !it.optDouble("stockQuantity").isNaN() }
        fun names(rows: List<JSONObject>) = rows.map { it.getString("name").trim().take(60) }.take(20)
        val stock = StockSummary(known.size, names(known.filter { it.getDouble("stockQuantity") > 0 && it.getDouble("stockQuantity") <= LOW }), names(known.filter { it.getDouble("stockQuantity") <= 0 }), goods.size - known.size, now)
        return DistributionNumbers(sales, invoices, stock, good.count { it.optString("shopName").trim().lowercase() in SAMPLES })
    }
}
