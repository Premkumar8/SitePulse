package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Totals of a sales export. Rows, customer names and phone numbers are never stored. */
data class BusinessNumbers(
    val name: String,
    val from: LocalDate,
    val to: LocalDate,
    val sales: Int,
    val total: Double,
    val months: List<Pair<YearMonth, Double>>,
    val products: List<Pair<String, Double>>,
    val weekdays: List<Pair<DayOfWeek, Double>>,
    val skipped: Int,
    val importedAt: Long,
) {
    val average: Double get() = total / sales

    /** Compares the last two complete months. A month that is still running would look like a loss. */
    fun change(): String? {
        val complete = months.filter { it.first.atEndOfMonth() <= to && it.first.atDay(1) >= from }
        val (before, last) = complete.takeLast(2).takeIf { it.size == 2 && it[0].first.plusMonths(1) == it[1].first } ?: return null
        if (before.second <= 0) return null
        val percent = Math.round((last.second - before.second) * 100 / before.second)
        return "${last.first}: ${if (percent >= 0) "+" else ""}$percent% compared with ${before.first}"
    }

    fun toJson(): String = JSONObject().put("name", name).put("from", "$from").put("to", "$to").put("sales", sales).put("total", total).put("skipped", skipped).put("at", importedAt)
        .put("months", pairs(months.map { "${it.first}" to it.second })).put("products", pairs(products)).put("weekdays", pairs(weekdays.map { it.first.name to it.second })).toString()

    companion object {
        private fun pairs(list: List<Pair<String, Double>>) = JSONArray().also { a -> list.forEach { a.put(JSONObject().put("k", it.first).put("v", it.second)) } }

        fun parse(json: String): BusinessNumbers = JSONObject(json).let { o ->
            fun read(key: String) = o.getJSONArray(key).objects().map { it.getString("k") to it.getDouble("v") }
            BusinessNumbers(o.getString("name"), LocalDate.parse(o.getString("from")), LocalDate.parse(o.getString("to")), o.getInt("sales"), o.getDouble("total"),
                read("months").map { YearMonth.parse(it.first) to it.second }, read("products"), read("weekdays").map { DayOfWeek.valueOf(it.first) to it.second }, o.getInt("skipped"), o.getLong("at"))
        }
    }
}

/** Reads sales exports in the common CSV styles. */
object SalesCsv {
    class Unreadable(message: String) : Exception(message)

    private val DATE = listOf("date", "datum", "data", "day", "created", "created_at", "order date", "invoice date", "bill date")
    private val AMOUNT = listOf("amount", "total", "grand total", "net amount", "price", "importo", "totale", "value", "sales", "revenue")
    private val PRODUCT = listOf("product", "item", "category", "description", "prodotto", "articolo", "name of item", "item name")
    private val DAY_FIRST = listOf("d/M/yyyy", "d-M-yyyy", "d.M.yyyy", "d/M/yy", "d-MMM-yyyy", "d MMM yyyy").map { DateTimeFormatter.ofPattern(it, java.util.Locale.ENGLISH) }
    private val MONTH_FIRST = DateTimeFormatter.ofPattern("M/d/yyyy")

    fun read(name: String, text: String, now: Long): BusinessNumbers {
        val rows = rows(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: throw Unreadable("The file is empty.")
        fun column(names: List<String>) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val date = column(DATE) ?: throw Unreadable("No date column found. Name one column \"Date\".")
        val amount = column(AMOUNT) ?: throw Unreadable("No amount column found. Name one column \"Amount\".")
        val product = column(PRODUCT)
        val body = rows.drop(1).filter { r -> r.any { it.isNotBlank() } }
        // 03/04 is ambiguous. One date such as 25/12 or 12/25 settles it for the whole file.
        val slashed = body.mapNotNull { r -> Regex("""^(\d{1,2})/(\d{1,2})/\d{4}""").find(r.getOrElse(date) { "" }.trim())?.destructured?.let { (a, b) -> a.toInt() to b.toInt() } }
        val monthFirst = slashed.any { it.second > 12 }
        if (monthFirst && slashed.any { it.first > 12 }) throw Unreadable("The dates mix day/month and month/day. Use dates such as 2026-12-31.")

        val months = sortedMapOf<YearMonth, Double>()
        val products = mutableMapOf<String, Double>()
        val weekdays = sortedMapOf<DayOfWeek, Double>()
        var count = 0; var total = 0.0; var first: LocalDate? = null; var last: LocalDate? = null
        body.forEach { row ->
            val day = parseDate(row.getOrElse(date) { "" }, monthFirst) ?: return@forEach
            val value = parseAmount(row.getOrElse(amount) { "" }) ?: return@forEach
            count++; total += value
            first = minOf(first ?: day, day); last = maxOf(last ?: day, day)
            months.merge(YearMonth.from(day), value, Double::plus)
            weekdays.merge(day.dayOfWeek, value, Double::plus)
            product?.let { p -> row.getOrElse(p) { "" }.trim().ifEmpty { null } }?.let { products.merge(it.take(60), value, Double::plus) }
        }
        if (count == 0) throw Unreadable("No row has both a date and an amount that can be read.")
        return BusinessNumbers(name, first!!, last!!, count, total, months.toList(), products.toList().sortedByDescending { it.second }.take(10), weekdays.toList(), body.size - count, now)
    }

    /** An answer of a shop or ERP: CSV, or JSON as a list of records, possibly inside "data", "items" or "orders". */
    fun readAnswer(name: String, text: String, now: Long): BusinessNumbers {
        val t = text.trim().removePrefix("\uFEFF")
        if (!t.startsWith("[") && !t.startsWith("{")) return read(name, t, now)
        val list = try {
            if (t.startsWith("[")) JSONArray(t) else JSONObject(t).let { o -> listOf("data", "items", "orders", "sales", "results").firstNotNullOfOrNull { o.optJSONArray(it) } }
        } catch (e: org.json.JSONException) { null } ?: throw Unreadable("The answer contains no list of sales.")
        val rows = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
        fun pick(names: List<String>, what: String) = rows.firstOrNull()?.let { r -> names.firstNotNullOfOrNull { n -> r.keys().asSequence().firstOrNull { it.lowercase().replace('_', ' ') == n.replace('_', ' ') } } }
            ?: throw Unreadable("The records have no $what.")
        val date = pick(DATE, "date"); val amount = pick(AMOUNT, "amount")
        val product = runCatching { pick(PRODUCT, "product") }.getOrNull()
        // Only these three values are read. Everything else, such as customers, is dropped here.
        fun cell(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
        val csv = rows.joinToString("\n", prefix = "Date,Amount,Product\n") { r -> listOf(r.optString(date), r.optString(amount), product?.let(r::optString).orEmpty()).joinToString(",") { cell(it) } }
        return read(name, csv, now)
    }

    fun parseAmount(text: String): Double? {
        val t = text.trim()
        val digits = t.filter { it.isDigit() || it in ".,-" }.trim('.', ',')
        if (digits.none(Char::isDigit)) return null
        val comma = digits.lastIndexOf(','); val dot = digits.lastIndexOf('.')
        val plain = when {
            comma >= 0 && dot >= 0 -> if (comma > dot) digits.replace(".", "").replace(',', '.') else digits.replace(",", "")
            // 1,250 and 1,20,000 are thousands. 12,5 and 12,50 are decimals.
            comma >= 0 -> if (digits.count { it == ',' } > 1 || digits.length - comma == 4) digits.replace(",", "") else digits.replace(',', '.')
            digits.count { it == '.' } > 1 -> digits.replace(".", "")
            else -> digits
        }
        val value = plain.toDoubleOrNull() ?: return null
        return if (t.startsWith("(") && t.endsWith(")")) -value else value
    }

    /** Lower-case header and the rows that contain something. */
    fun table(text: String): Pair<List<String>, List<List<String>>> {
        val rows = rows(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: throw Unreadable("The file is empty.")
        return header to rows.drop(1).filter { r -> r.any { it.isNotBlank() } }
    }

    fun parseDay(text: String): LocalDate? = parseDate(text, monthFirst = false)

    private fun parseDate(text: String, monthFirst: Boolean): LocalDate? {
        val t = text.trim()
        fun attempt(value: String, f: DateTimeFormatter?) = try { if (f == null) LocalDate.parse(value) else LocalDate.parse(value, f) } catch (e: DateTimeParseException) { null }
        if (t.length >= 10 && t[4] == '-') return attempt(t.take(10), null)
        val day = t.substringBefore('T').let { if (it.count { c -> c == ' ' } == 1) it.substringBefore(' ') else it }
        if (monthFirst && '/' in day) return attempt(day, MONTH_FIRST)
        return DAY_FIRST.firstNotNullOfOrNull { attempt(day, it) }
    }

    private fun rows(text: String): List<List<String>> {
        val firstLine = text.lineSequence().firstOrNull().orEmpty()
        val separator = listOf(',', ';', '\t').maxByOrNull { c -> firstLine.count { it == c } }!!
        val rows = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val cell = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> cell.append(c)
                c == separator -> { row.add(cell.toString()); cell.clear() }
                c == '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows
    }
}
