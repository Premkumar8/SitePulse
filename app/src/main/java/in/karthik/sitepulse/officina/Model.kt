package `in`.karthik.sitepulse.officina

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

/** Safe to show, in both languages of the workshop. */
class Refused(val it: String, val en: String) : Exception(en) { fun text(italian: Boolean) = if (italian) it else en }
internal fun no(it: String, en: String): Nothing = throw Refused(it, en)

/** [months] is the usual time until the same work is due again. It is a suggestion that the workshop can change. */
enum class Work(val it: String, val en: String, val months: Long?, val minutes: Int) {
    SERVICE("Tagliando", "Service", 12, 120), INSPECTION("Revisione", "Inspection", 24, 45), OIL("Cambio olio", "Oil change", 12, 45), TYRES("Pneumatici", "Tyres", 6, 60),
    BRAKES("Freni", "Brakes", 24, 120), BATTERY("Batteria", "Battery", 48, 30), INSURANCE("Assicurazione", "Insurance", 12, 0), REPAIR("Riparazione", "Repair", null, 180), DIAGNOSIS("Diagnosi", "Diagnosis", null, 60);
    val hasDue get() = months != null
    val bookable get() = this != INSURANCE
    fun name(italian: Boolean) = if (italian) it else en
}

enum class Stage(val it: String, val en: String) {
    BOOKED("Prenotato", "Booked"), ARRIVED("Arrivato", "Arrived"), INSPECTION("Ispezione", "Inspection"), APPROVAL("Attesa approvazione", "Awaiting approval"), REPAIRING("In riparazione", "Repairing"),
    READY("Pronto", "Ready"), DELIVERED("Consegnato", "Delivered"), PAID("Pagato", "Paid"), CANCELLED("Annullato", "Cancelled");
    /** The car is in the workshop. */
    val inside get() = this in ARRIVED..READY
    val done get() = this in READY..PAID
    fun name(italian: Boolean) = if (italian) it else en
}

enum class Method(val it: String, val en: String) { CASH("Contanti", "Cash"), CARD("Carta", "Card"), BANK("Bonifico", "Bank transfer"), OTHER("Altro", "Other"); fun name(italian: Boolean) = if (italian) it else en }
enum class DocKind(val code: String, val it: String, val en: String) {
    QUOTE("PREV", "Preventivo", "Quotation"), INVOICE("PRO", "Pro forma", "Pro forma"), CREDIT("NC", "Nota di credito interna", "Internal credit note");
    fun name(italian: Boolean) = if (italian) it else en
}
enum class DocState(val it: String, val en: String) { OPEN("In attesa", "Waiting"), ACCEPTED("Accettato", "Accepted"), REJECTED("Rifiutato", "Rejected"), ISSUED("Emesso", "Issued"); fun name(italian: Boolean) = if (italian) it else en }
enum class Spend(val it: String, val en: String) { PARTS("Ricambi", "Parts"), RENT("Affitto", "Rent"), WAGES("Personale", "Wages"), TOOLS("Attrezzatura", "Tools"), ENERGY("Utenze", "Utilities"), OTHER("Altro", "Other"); fun name(italian: Boolean) = if (italian) it else en }
enum class OrderState(val it: String, val en: String) { DRAFT("Bozza", "Draft"), SENT("Ordinato", "Ordered"), RECEIVED("Ricevuto", "Received"), CANCELLED("Annullato", "Cancelled"); fun name(italian: Boolean) = if (italian) it else en }
enum class Why(val it: String, val en: String) { START("Giacenza iniziale", "Opening stock"), CORRECTION("Correzione", "Correction"), JOB("Lavoro", "Job"), ORDER("Ordine ricevuto", "Order received"); fun name(italian: Boolean) = if (italian) it else en }

data class Client(
    val id: String, val name: String, val phone: String = "", val email: String = "", val address: String = "", val taxId: String = "", val vatId: String = "",
    val consent: Boolean = false, val consentOn: String = "", val marketing: Boolean = false, val marketingOn: String = "", val note: String = "", val since: String = "", val photo: String = "",
)

/** [told] names the date that the customer was told about. A new date needs a new message. [km] 0: only the date counts. */
data class Due(val date: String = "", val km: Long = 0, val told: String = "") { val empty get() = date.isEmpty() && km == 0L; val key get() = "$date/$km" }
data class KmEntry(val on: String, val km: Long)
data class Car(
    val id: String, val clientId: String, val plate: String, val brand: String = "", val model: String = "", val year: Int = 0, val registered: String = "", val vin: String = "", val fuel: String = "",
    val km: Long = 0, val kmLog: List<KmEntry> = emptyList(), val dues: Map<Work, Due> = emptyMap(), val photos: List<String> = emptyList(), val note: String = "",
) {
    fun due(w: Work) = dues[w] ?: Due()
    fun told(w: Work) = due(w).let { !it.empty && it.told == it.key }
    fun withDue(w: Work, d: Due) = copy(dues = if (d.empty) dues - w else dues + (w to d))
    val name get() = listOf(brand, model).filter { it.isNotEmpty() }.joinToString(" ")
    val title get() = if (name.isEmpty()) plate else "$plate • $name"
}

/**
 * One line of a job or document. [qty] in thousandths, [price] and [cost] per unit in ten-thousandths of a euro without IVA,
 * so that a price typed with IVA does not lose a cent. [vat] in hundredths of a percent, or [NO_VAT] if it was never recorded.
 */
data class Line(val text: String, val qty: Long = 1_000, val price: Long = 0, val vat: Int = 2_200, val part: Boolean = false, val partId: String = "", val cost: Long = 0) {
    companion object { const val NO_VAT = -1 }
}

data class Approval(val at: String, val by: String, val how: String, val cents: Long)

/** An appointment and, once the car is there, its job card. [starts] is local time such as 2027-01-04T10:00. */
data class Job(
    val id: String, val carId: String, val work: Work, val starts: String, val minutes: Int = 60, val stage: Stage = Stage.BOOKED, val issue: String = "", val diagnosis: String = "", val mechanicNote: String = "",
    val urgent: Boolean = false, val mechanic: String = "", val promised: String = "", val km: Long = 0, val lines: List<Line> = emptyList(), val discount: Int = 0, val approval: Approval? = null,
    val before: List<String> = emptyList(), val after: List<String> = emptyList(), val signature: String = "", val readyOn: String = "", val deliveredOn: String = "", val quoteId: String = "", val reminded: String = "",
) {
    val from: LocalDateTime get() = LocalDateTime.parse(starts)
    val until: LocalDateTime get() = from.plusMinutes(minutes.toLong())
    val day get() = starts.take(10)
    /** When the customer can expect the car. */
    val expected: String get() = promised.ifEmpty { until.toString() }
}

/** Issued documents keep their own copy of names, addresses and lines and never change. */
data class Doc(
    val id: String, val kind: DocKind, val year: Int, val seq: Int, val on: String, val clientId: String, val carId: String, val jobId: String = "", val lines: List<Line> = emptyList(), val discount: Int = 0,
    val state: DocState = DocState.ISSUED, val until: String = "", val customer: String = "", val car: String = "", val company: String = "", val note: String = "", val ref: String = "", val official: String = "", val sent: Boolean = false,
) { val number get() = "${kind.code} $year/${seq.toString().padStart(4, '0')}" }

/** [cents] below zero is money given back. */
data class Payment(val id: String, val jobId: String, val cents: Long, val method: Method, val on: String, val year: Int = 0, val seq: Int = 0, val note: String = "") { val number get() = if (seq == 0) "" else "RIC $year/${seq.toString().padStart(4, '0')}" }
/** [cents] with IVA, [vat] the IVA inside it. [paidOn] empty: still to be paid. */
data class Expense(val id: String, val on: String, val cents: Long, val vat: Long = 0, val kind: Spend, val text: String = "", val supplierId: String = "", val method: Method = Method.BANK, val paidOn: String = "", val orderId: String = "")
/** Prices in ten-thousandths of a euro without IVA, [least] in thousandths. */
data class Part(val id: String, val name: String, val code: String = "", val buy: Long = 0, val sell: Long = 0, val vat: Int = 2_200, val least: Long = 0, val supplierId: String = "", val shelf: String = "")
data class Move(val id: String, val partId: String, val qty: Long, val at: String, val why: Why, val ref: String = "", val note: String = "")
data class Supplier(val id: String, val name: String, val phone: String = "", val email: String = "", val note: String = "")
data class OrderLine(val partId: String, val qty: Long, val cost: Long)
data class Order(val id: String, val year: Int, val seq: Int, val supplierId: String, val lines: List<OrderLine>, val state: OrderState = OrderState.DRAFT, val on: String, val receivedOn: String = "") { val number get() = "ORD $year/${seq.toString().padStart(4, '0')}" }
data class Message(val id: String, val clientId: String, val carId: String = "", val jobId: String = "", val kind: String, val text: String, val at: String, val sent: Boolean = false, val channel: String = "WhatsApp")
data class Waiting(val id: String, val carId: String, val work: Work, val note: String = "", val since: String, val urgent: Boolean = false)
data class Mechanic(val id: String, val name: String, val active: Boolean = true)

/** [hours] has seven entries from Monday, each such as 08:30-18:30, or empty for a closed day. [rate] per hour in ten-thousandths without IVA. */
data class Settings(
    val name: String = "", val address: String = "", val phone: String = "", val whatsapp: String = "", val email: String = "", val vatId: String = "", val taxId: String = "", val iban: String = "", val logo: String = "", val color: Int = 0,
    val hours: List<String> = List(5) { "08:30-18:30" } + "08:30-12:30" + "", val bays: Int = 1, val mechanics: List<Mechanic> = emptyList(), val rate: Long = 400_000, val vat: Int = 2_200, val flatTax: Boolean = false,
    val quoteDays: Int = 30, val payDays: Int = 30, val invoiceNote: String = "", val review: String = "", val templates: Map<String, String> = emptyMap(), val counters: Map<String, Int> = emptyMap(), val demo: Boolean = false,
)

object Texts {
    private val PLAIN = Regex("[0-9]{1,7}([.,][0-9]{1,2})?")
    private val GROUPED = Regex("[0-9]{1,3}(\\.[0-9]{3})+,[0-9]{1,2}")
    private val PRICE = Regex("[0-9]{1,7}([.,][0-9]{1,4})?")
    fun id(): String = UUID.randomUUID().toString()
    fun plate(text: String) = text.uppercase().filter { it.isLetterOrDigit() }
    fun date(text: String): LocalDate? = try { LocalDate.parse(text) } catch (e: DateTimeParseException) { null }

    /** Reads 4/1/2027, 04.01.27 and 2027-01-04. Empty stays empty, anything else is null. */
    fun typed(text: String): String? = text.trim().let { t -> if (t.isEmpty()) "" else date(t)?.toString() ?: Regex("([0-3]?[0-9])[/. -]([01]?[0-9])[/. -]([0-9]{4}|[0-9]{2})").matchEntire(t)?.let { m -> val (d, mo, y) = m.destructured; runCatching { LocalDate.of(if (y.length == 2) 2000 + y.toInt() else y.toInt(), mo.toInt(), d.toInt()).toString() }.getOrNull() } }

    /** Reads 85, 85,50, 85.50 and 1.234,50. Refuses 1.234, because it could mean two things. */
    fun cents(text: String): Long? = text.trim().removePrefix("€").trim().let { t -> when { PLAIN.matches(t) -> t.replace(',', '.'); GROUPED.matches(t) -> t.replace(".", "").replace(',', '.'); else -> null } }?.toBigDecimal()?.movePointRight(2)?.longValueExact()
    /** Up to four decimals, for prices of one piece. */
    fun price(text: String): Long? = text.trim().let { t -> if (GROUPED.matches(t)) cents(t)?.times(100) else t.takeIf(PRICE::matches)?.replace(',', '.')?.toBigDecimal()?.movePointRight(4)?.longValueExact() }
    fun qty(text: String): Long? = text.trim().takeIf { Regex("[0-9]{1,5}([.,][0-9]{1,3})?").matches(it) }?.replace(',', '.')?.toBigDecimal()?.movePointRight(3)?.longValueExact()

    private fun number(value: java.math.BigDecimal, italian: Boolean, least: Int): String {
        val plain = value.abs().stripTrailingZeros().let { if (it.scale() < least) it.setScale(least) else it }.toPlainString()
        val whole = plain.substringBefore('.').reversed().chunked(3).joinToString(if (italian) "." else ",").reversed()
        return (if (value.signum() < 0) "-" else "") + whole + plain.substringAfter('.', "").let { if (it.isEmpty()) "" else (if (italian) "," else ".") + it }
    }
    fun euro(cents: Long, italian: Boolean = true) = (if (cents < 0) "-" else "") + "€ " + number(cents.toBigDecimal().movePointLeft(2).abs(), italian, 2)
    fun unit(price: Long, italian: Boolean = true) = "€ " + number(price.toBigDecimal().movePointLeft(4), italian, 2)
    fun amount(qty: Long, italian: Boolean = true) = number(qty.toBigDecimal().movePointLeft(3), italian, 0)
    fun rate(vat: Int, italian: Boolean = true) = if (vat == Line.NO_VAT) "–" else number(vat.toBigDecimal().movePointLeft(2), italian, 0) + "%"
    /** For an input field: 85,5 becomes 85,50 and nothing is grouped. */
    fun field(price: Long) = price.toBigDecimal().movePointLeft(4).stripTrailingZeros().let { if (it.scale() < 2) it.setScale(2) else it }.toPlainString().replace('.', ',')
    fun day(date: String) = date(date.take(10))?.let { "%02d/%02d/%d".format(java.util.Locale.ROOT, it.dayOfMonth, it.monthValue, it.year) } ?: "–"
    fun moment(at: String) = day(at) + " " + at.drop(11).take(5)
    private val MONTHS = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre") to listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private val DAYS = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica") to listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    fun month(n: Int, italian: Boolean) = (if (italian) MONTHS.first else MONTHS.second)[n - 1]
    fun weekday(d: LocalDate, italian: Boolean) = (if (italian) DAYS.first else DAYS.second)[d.dayOfWeek.value - 1]
    fun long(d: LocalDate, italian: Boolean) = "${weekday(d, italian)} ${d.dayOfMonth} ${month(d.monthValue, italian)}"
    /** Lower case without accents, for searching. */
    fun fold(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}

/** One kind of entry: how it is written, read and told apart. */
class Kind<T>(val table: String, val parentTable: String?, val of: (Garage) -> List<T>, val id: (T) -> String, val parent: ((T) -> String)?, val write: (T) -> JSONObject, val read: (JSONObject) -> T)

internal fun JSONObject.long(k: String) = optLong(k, 0)
internal inline fun <reified E : Enum<E>> JSONObject.enum(k: String): E = enumValueOf(getString(k))
internal fun JSONObject.texts(k: String): List<String> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
internal fun <T> JSONObject.list(k: String, read: (JSONObject) -> T): List<T> = optJSONArray(k)?.let { a -> (0 until a.length()).map { read(a.getJSONObject(it)) } }.orEmpty()
private fun json(vararg p: Pair<String, Any?>) = JSONObject().apply { p.forEach { (k, v) -> when (v) { null, "", 0, 0L, false -> Unit; is Enum<*> -> put(k, v.name); is List<*> -> if (v.isNotEmpty()) put(k, JSONArray(v)); else -> put(k, v) } } }

/** Everything is stored without empty values, and missing values are read as empty. That is how older entries keep working. */
object Store {
    fun write(l: Line) = json("text" to l.text, "qty" to l.qty, "price" to l.price, "part" to l.part, "partId" to l.partId, "cost" to l.cost).put("vat", l.vat)
    fun line(o: JSONObject) = Line(o.optString("text"), o.long("qty"), o.long("price"), o.getInt("vat"), o.optBoolean("part"), o.optString("partId"), o.long("cost"))

    fun write(c: Client) = json("id" to c.id, "name" to c.name, "phone" to c.phone, "email" to c.email, "address" to c.address, "taxId" to c.taxId, "vatId" to c.vatId, "consent" to c.consent, "consentOn" to c.consentOn, "marketing" to c.marketing, "marketingOn" to c.marketingOn, "note" to c.note, "since" to c.since, "photo" to c.photo)
    fun client(o: JSONObject) = Client(o.getString("id"), o.getString("name"), o.optString("phone"), o.optString("email"), o.optString("address"), o.optString("taxId"), o.optString("vatId"), o.optBoolean("consent"), o.optString("consentOn"), o.optBoolean("marketing"), o.optString("marketingOn"), o.optString("note"), o.optString("since"), o.optString("photo"))

    fun write(a: Car) = json("id" to a.id, "client" to a.clientId, "plate" to a.plate, "brand" to a.brand, "model" to a.model, "year" to a.year, "registered" to a.registered, "vin" to a.vin, "fuel" to a.fuel, "km" to a.km, "note" to a.note, "photos" to a.photos,
        "kmLog" to a.kmLog.map { json("on" to it.on, "km" to it.km) }).put("dues", JSONObject().apply { a.dues.forEach { (w, d) -> put(w.name, json("date" to d.date, "km" to d.km, "told" to d.told)) } })
    fun car(o: JSONObject): Car {
        val dues = linkedMapOf<Work, Due>()
        o.optJSONObject("dues")?.let { d -> d.keys().forEach { k -> d.getJSONObject(k).let { dues[Work.valueOf(k)] = Due(it.optString("date"), it.long("km"), it.optString("told")) } } }
        // Build 87 had exactly two dates.
        listOf(Work.INSPECTION to "inspection", Work.SERVICE to "service").forEach { (w, k) -> o.optString(k + "Due").takeIf { it.isNotEmpty() }?.let { date -> dues[w] = Due(date).let { d -> if (o.optString(k + "Told") == date) d.copy(told = d.key) else d } } }
        return Car(o.getString("id"), o.getString("client"), o.getString("plate"), o.optString("brand"), o.optString("model"), o.optInt("year"), o.optString("registered"), o.optString("vin"), o.optString("fuel"), o.long("km"), o.list("kmLog") { KmEntry(it.getString("on"), it.long("km")) }, dues, o.texts("photos"), o.optString("note"))
    }

    fun write(j: Job) = json("id" to j.id, "car" to j.carId, "work" to j.work, "starts" to j.starts, "minutes" to j.minutes, "stage" to j.stage, "issue" to j.issue, "diagnosis" to j.diagnosis, "mechanicNote" to j.mechanicNote, "urgent" to j.urgent, "mechanic" to j.mechanic, "promised" to j.promised,
        "km" to j.km, "lines" to j.lines.map(::write), "discount" to j.discount, "approval" to j.approval?.let { json("at" to it.at, "by" to it.by, "how" to it.how, "cents" to it.cents) }, "before" to j.before, "after" to j.after, "signature" to j.signature, "readyOn" to j.readyOn, "deliveredOn" to j.deliveredOn, "quoteId" to j.quoteId, "reminded" to j.reminded)
    fun job(o: JSONObject): Job {
        // Build 87 knew only booked, done and cancelled, and one amount without IVA details.
        val old = o.optString("status"); val paid = o.long("paid"); val done = o.optString("doneOn")
        val stage = when (old) { "" -> o.enum<Stage>("stage"); "DONE" -> Stage.PAID; else -> Stage.valueOf(old) }
        return Job(o.getString("id"), o.getString("car"), o.enum("work"), o.getString("starts"), o.getInt("minutes"), stage, o.optString("issue").ifEmpty { o.optString("note") }, o.optString("diagnosis"), o.optString("mechanicNote"), o.optBoolean("urgent"), o.optString("mechanic"), o.optString("promised"), o.long("km"),
            if (old == "DONE" && paid > 0) listOf(Line(o.optString("note").ifEmpty { o.enum<Work>("work").it }, price = paid * 100, vat = Line.NO_VAT)) else o.list("lines", ::line), o.optInt("discount"),
            o.optJSONObject("approval")?.let { Approval(it.optString("at"), it.optString("by"), it.optString("how"), it.long("cents")) }, o.texts("before"), o.texts("after"), o.optString("signature"), o.optString("readyOn").ifEmpty { done }, o.optString("deliveredOn").ifEmpty { done }, o.optString("quoteId"), o.optString("reminded"))
    }
    /** The money of a finished job of build 87. */
    fun oldPayment(o: JSONObject): Payment? = if (o.optString("status") == "DONE" && o.long("paid") > 0) Payment("${o.getString("id")}-87", o.getString("id"), o.long("paid"), Method.OTHER, o.getString("doneOn")) else null

    fun write(d: Doc) = json("id" to d.id, "kind" to d.kind, "year" to d.year, "seq" to d.seq, "on" to d.on, "client" to d.clientId, "car" to d.carId, "job" to d.jobId, "lines" to d.lines.map(::write), "discount" to d.discount, "state" to d.state, "until" to d.until, "customer" to d.customer, "carText" to d.car, "company" to d.company, "note" to d.note, "ref" to d.ref, "official" to d.official, "sent" to d.sent)
    fun doc(o: JSONObject) = Doc(o.getString("id"), o.enum("kind"), o.getInt("year"), o.getInt("seq"), o.getString("on"), o.optString("client"), o.optString("car"), o.optString("job"), o.list("lines", ::line), o.optInt("discount"), o.enum("state"), o.optString("until"), o.optString("customer"), o.optString("carText"), o.optString("company"), o.optString("note"), o.optString("ref"), o.optString("official"), o.optBoolean("sent"))

    fun write(p: Payment) = json("id" to p.id, "job" to p.jobId, "cents" to p.cents, "method" to p.method, "on" to p.on, "year" to p.year, "seq" to p.seq, "note" to p.note)
    fun payment(o: JSONObject) = Payment(o.getString("id"), o.getString("job"), o.long("cents"), o.enum("method"), o.getString("on"), o.optInt("year"), o.optInt("seq"), o.optString("note"))
    fun write(e: Expense) = json("id" to e.id, "on" to e.on, "cents" to e.cents, "vat" to e.vat, "kind" to e.kind, "text" to e.text, "supplier" to e.supplierId, "method" to e.method, "paidOn" to e.paidOn, "order" to e.orderId)
    fun expense(o: JSONObject) = Expense(o.getString("id"), o.getString("on"), o.long("cents"), o.long("vat"), o.enum("kind"), o.optString("text"), o.optString("supplier"), o.enum("method"), o.optString("paidOn"), o.optString("order"))
    fun write(p: Part) = json("id" to p.id, "name" to p.name, "code" to p.code, "buy" to p.buy, "sell" to p.sell, "least" to p.least, "supplier" to p.supplierId, "shelf" to p.shelf).put("vat", p.vat)
    fun part(o: JSONObject) = Part(o.getString("id"), o.getString("name"), o.optString("code"), o.long("buy"), o.long("sell"), o.getInt("vat"), o.long("least"), o.optString("supplier"), o.optString("shelf"))
    fun write(m: Move) = json("id" to m.id, "part" to m.partId, "qty" to m.qty, "at" to m.at, "why" to m.why, "ref" to m.ref, "note" to m.note)
    fun move(o: JSONObject) = Move(o.getString("id"), o.getString("part"), o.long("qty"), o.getString("at"), o.enum("why"), o.optString("ref"), o.optString("note"))
    fun write(s: Supplier) = json("id" to s.id, "name" to s.name, "phone" to s.phone, "email" to s.email, "note" to s.note)
    fun supplier(o: JSONObject) = Supplier(o.getString("id"), o.getString("name"), o.optString("phone"), o.optString("email"), o.optString("note"))
    fun write(r: Order) = json("id" to r.id, "year" to r.year, "seq" to r.seq, "supplier" to r.supplierId, "state" to r.state, "on" to r.on, "receivedOn" to r.receivedOn, "lines" to r.lines.map { json("part" to it.partId, "qty" to it.qty, "cost" to it.cost) })
    fun order(o: JSONObject) = Order(o.getString("id"), o.getInt("year"), o.getInt("seq"), o.getString("supplier"), o.list("lines") { OrderLine(it.getString("part"), it.long("qty"), it.long("cost")) }, o.enum("state"), o.getString("on"), o.optString("receivedOn"))
    fun write(m: Message) = json("id" to m.id, "client" to m.clientId, "car" to m.carId, "job" to m.jobId, "kind" to m.kind, "text" to m.text, "at" to m.at, "sent" to m.sent, "channel" to m.channel)
    fun message(o: JSONObject) = Message(o.getString("id"), o.getString("client"), o.optString("car"), o.optString("job"), o.getString("kind"), o.optString("text"), o.getString("at"), o.optBoolean("sent"), o.optString("channel"))
    fun write(w: Waiting) = json("id" to w.id, "car" to w.carId, "work" to w.work, "note" to w.note, "since" to w.since, "urgent" to w.urgent)
    fun waiting(o: JSONObject) = Waiting(o.getString("id"), o.getString("car"), o.enum("work"), o.optString("note"), o.getString("since"), o.optBoolean("urgent"))

    fun write(s: Settings) = json("name" to s.name, "address" to s.address, "phone" to s.phone, "whatsapp" to s.whatsapp, "email" to s.email, "vatId" to s.vatId, "taxId" to s.taxId, "iban" to s.iban, "logo" to s.logo, "color" to s.color, "bays" to s.bays, "rate" to s.rate, "flatTax" to s.flatTax, "quoteDays" to s.quoteDays, "payDays" to s.payDays,
        "invoiceNote" to s.invoiceNote, "review" to s.review, "demo" to s.demo, "mechanics" to s.mechanics.map { json("id" to it.id, "name" to it.name, "active" to it.active) }).put("vat", s.vat).put("hours", JSONArray(s.hours)).put("templates", JSONObject(s.templates)).put("counters", JSONObject(s.counters))
    fun settings(o: JSONObject): Settings {
        val d = Settings()
        fun map(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.get(it) } }.orEmpty()
        return Settings(o.optString("name"), o.optString("address"), o.optString("phone"), o.optString("whatsapp"), o.optString("email"), o.optString("vatId"), o.optString("taxId"), o.optString("iban"), o.optString("logo"), o.optInt("color"), o.texts("hours").ifEmpty { d.hours }, o.optInt("bays", 1), o.list("mechanics") { Mechanic(it.getString("id"), it.getString("name"), it.optBoolean("active")) },
            o.long("rate"), o.optInt("vat", 2_200), o.optBoolean("flatTax"), o.optInt("quoteDays", 30), o.optInt("payDays", 30), o.optString("invoiceNote"), o.optString("review"), map("templates").mapValues { "${it.value}" }, map("counters").mapValues { (it.value as Number).toInt() }, o.optBoolean("demo"))
    }

    /** Parents before children. The database writes in this order and deletes in the opposite one. */
    val KINDS: List<Kind<*>> = listOf(
        Kind("clients", null, { it.clients }, { it.id }, null, ::write, ::client),
        Kind("cars", "clients", { it.cars }, { it.id }, { it.clientId }, ::write, ::car),
        Kind("visits", "cars", { it.jobs }, { it.id }, { it.carId }, ::write, ::job),
        Kind("payments", "visits", { it.payments }, { it.id }, { it.jobId }, ::write, ::payment),
        Kind("docs", null, { it.docs }, { it.id }, null, ::write, ::doc),
        Kind("suppliers", null, { it.suppliers }, { it.id }, null, ::write, ::supplier),
        Kind("parts", null, { it.parts }, { it.id }, null, ::write, ::part),
        Kind("moves", "parts", { it.moves }, { it.id }, { it.partId }, ::write, ::move),
        Kind("orders", "suppliers", { it.orders }, { it.id }, { it.supplierId }, ::write, ::order),
        Kind("expenses", null, { it.expenses }, { it.id }, null, ::write, ::expense),
        Kind("messages", "clients", { it.messages }, { it.id }, { it.clientId }, ::write, ::message),
        Kind("waiting", "cars", { it.waiting }, { it.id }, { it.carId }, ::write, ::waiting),
    )
    @Suppress("UNCHECKED_CAST")
    fun garage(rows: (Kind<*>) -> List<Any?>, settings: Settings): Garage {
        val r = KINDS.associate { it.table to rows(it) }
        fun <T> of(t: String) = r.getValue(t) as List<T>
        return Garage(of("clients"), of("cars"), of("visits"), of("payments"), of("docs"), of("suppliers"), of("parts"), of("moves"), of("orders"), of("expenses"), of("messages"), of("waiting"), settings)
    }

    fun json(g: Garage): JSONObject = JSONObject().put("version", 2).put("settings", write(g.settings)).apply { KINDS.forEach { put(it.table, rows(it, g)) } }
    private fun <T> rows(k: Kind<T>, g: Garage) = JSONArray(k.of(g).map(k.write))

    /** Reads and checks a backup of this version or of build 87. */
    fun read(text: String): Garage = try {
        val o = JSONObject(text)
        if (o.optInt("version", 1) > 2) no("Questo backup viene da una versione più recente. Aggiorna prima l'app.", "This backup comes from a newer version. Update the app first.")
        o.getJSONArray("clients"); o.getJSONArray("cars"); o.getJSONArray("visits")
        val g = garage({ k -> o.list(k.table, k.read) }, o.optJSONObject("settings")?.let(::settings) ?: Settings(bays = o.optInt("bays", 1)))
        (if (o.has("version")) g else g.copy(payments = o.list("visits") { it }.mapNotNull(::oldPayment))).checked()
    } catch (e: org.json.JSONException) { damaged() } catch (e: IllegalArgumentException) { damaged() }

    fun damaged(): Nothing = no("I dati dell'officina nel file sono danneggiati.", "The workshop data in the file is damaged.")

    private val ITALIAN_PLATE = Regex("\\b([A-Z]{2})[ -]?([0-9]{3})[ -]?([A-Z]{2})\\b", RegexOption.IGNORE_CASE)

    /** The list of build 86, one row for each reminder. Rows of the same car become one car with its history. */
    fun fromBuild86(text: String): Garage {
        val rows = JSONArray(text).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val clients = linkedMapOf<Pair<String, String>, Client>(); val cars = linkedMapOf<String, Car>(); val jobs = mutableListOf<Job>(); val payments = mutableListOf<Payment>()
        // Open rows last, so that their due date wins over the one of a finished job.
        rows.sortedBy { it.getString("finished").isEmpty() }.forEach { o ->
            val who = o.getString("name").trim() to o.getString("phone")
            val c = clients.getOrPut(who) { Client(Texts.id(), who.first, who.second) }.let { if (o.getBoolean("consent")) it.copy(consent = true) else it }
            clients[who] = c
            val words = o.getString("car").trim(); val match = ITALIAN_PLATE.find(words)
            val plate = Texts.plate(match?.value ?: words).ifEmpty { "AUTO${cars.size + 1}" }
            var a = cars.getOrPut(plate) { Car(Texts.id(), c.id, plate, model = if (match == null) "" else words.removeRange(match.range).trim(' ', '-', '/', '•', ',', '(', ')')) }
            val work = if (o.getBoolean("inspection")) Work.INSPECTION else Work.SERVICE
            val finished = o.getString("finished"); val booking = o.getString("booking"); val paid = o.getLong("paid")
            if (finished.isEmpty()) a = a.withDue(work, Due(maxOf(a.due(work).date, o.getString("due"))).let { if (o.getBoolean("contacted")) it.copy(told = it.key) else it })
            cars[plate] = a
            if (booking.isNotEmpty() || finished.isNotEmpty()) {
                val j = Job(Texts.id(), a.id, work, booking.ifEmpty { "${finished}T12:00" }, stage = if (finished.isEmpty()) Stage.BOOKED else Stage.PAID, readyOn = finished, deliveredOn = finished, lines = if (paid > 0) listOf(Line(work.it, price = paid * 100, vat = Line.NO_VAT)) else emptyList())
                jobs += j
                if (finished.isNotEmpty() && paid > 0) payments += Payment(Texts.id(), j.id, paid, Method.OTHER, finished)
            }
        }
        return Garage(clients.values.filter { c -> cars.values.any { it.clientId == c.id } }, cars.values.toList(), jobs, payments).checked()
    }
}
