package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Reads and writes the business data. New fields are optional, so that older data always opens. */
internal object OfficeJson {
    private fun <T> array(items: Iterable<T>, f: (T) -> Any) = JSONArray().also { a -> items.forEach { a.put(f(it)) } }
    private fun <T> JSONObject.list(key: String, f: (JSONObject) -> T): List<T> = optJSONArray(key)?.objects()?.map(f) ?: emptyList()
    private fun JSONObject.day(key: String): LocalDate? = optString(key).takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
    private fun JSONObject.time(key: String): Long? = if (isNull(key)) null else getLong(key)
    private fun JSONObject.day(key: String, d: LocalDate?) = put(key, d?.toString() ?: "")
    private fun JSONObject.time(key: String, t: Long?) = put(key, t ?: JSONObject.NULL)
    private inline fun <reified T : Enum<T>> JSONObject.enum(key: String): T = enumValueOf(getString(key))

    fun write(s: OfficeState): String = JSONObject().put("version", 1).put("profile", profile(s.profile)).put("clients", array(s.clients, ::client)).put("invoices", array(s.invoices, ::invoice))
        .put("payments", array(s.payments, ::payment)).put("allocations", array(s.allocations) { JSONObject().put("p", it.paymentId).put("i", it.invoiceId).put("a", it.amount).put("at", it.at) })
        .put("refunds", array(s.refunds) { r ->
            JSONObject().put("id", r.id).put("payment", r.paymentId).put("invoice", r.invoiceId ?: "").put("amount", r.amount).put("method", r.method.name).put("reference", r.reference)
                .put("reason", r.reason).day("date", r.date).put("createdAt", r.createdAt).put("number", r.number)
        })
        .put("expenses", array(s.expenses) { e ->
            JSONObject().put("id", e.id).day("date", e.date).put("amount", e.amount).put("currency", e.currency.name).put("category", e.category).put("note", e.note).put("project", e.projectId)
        })
        .put("recurring", array(s.recurring) { r ->
            JSONObject().put("id", r.id).put("client", r.clientId).put("title", r.title).put("lines", lines(r.lines)).put("currency", r.currency.name).put("tax", r.taxMode.name).put("every", r.every.name)
                .day("start", r.start).put("done", r.done).day("end", r.end).put("dueDays", r.dueDays).put("active", r.active)
        })
        .put("projects", array(s.projects) { p ->
            JSONObject().put("id", p.id).put("client", p.clientId).put("title", p.title).put("status", p.status.name).day("deadline", p.deadline).put("site", p.siteUrl).put("note", p.note)
                .put("createdAt", p.createdAt).time("deliveredAt", p.deliveredAt).put("tasks", array(p.tasks) { JSONObject().put("id", it.id).put("title", it.title).day("due", it.due).time("doneAt", it.doneAt) })
        })
        .put("tickets", array(s.tickets) { t ->
            JSONObject().put("id", t.id).put("number", t.number).put("client", t.clientId).put("title", t.title).put("site", t.siteUrl).put("priority", t.priority.name).put("status", t.status.name)
                .put("history", entries(t.history)).put("createdAt", t.createdAt)
        })
        .put("counters", JSONObject(s.counters)).put("told", JSONArray(s.told.toList())).toString()

    fun read(json: String): OfficeState {
        val o = JSONObject(json)
        if (o.optInt("version") > 1) throw OfficeRefused("This data comes from a newer version. Update the app first.")
        return OfficeState(
            profile(o.getJSONObject("profile")), o.list("clients", ::client), o.list("invoices", ::invoice), o.list("payments", ::payment),
            o.list("allocations") { Allocation(it.getString("p"), it.getString("i"), it.getLong("a"), it.getLong("at")) },
            o.list("refunds") { Refund(it.getString("id"), it.getString("payment"), it.getString("invoice").ifEmpty { null }, it.getLong("amount"), it.enum("method"), it.getString("reference"), it.getString("reason"), it.day("date")!!, it.getLong("createdAt"), it.getString("number")) },
            o.list("expenses") { Expense(it.getString("id"), it.day("date")!!, it.getLong("amount"), it.enum("currency"), it.getString("category"), it.getString("note"), it.optString("project")) },
            o.list("recurring") { Recurring(it.getString("id"), it.getString("client"), it.getString("title"), lines(it.getJSONArray("lines")), it.enum("currency"), it.enum("tax"), it.enum("every"), it.day("start")!!, it.getInt("done"), it.day("end"), it.getInt("dueDays"), it.getBoolean("active")) },
            o.list("projects") { p ->
                ClientProject(p.getString("id"), p.getString("client"), p.getString("title"), p.enum("status"), p.day("deadline"), p.list("tasks") { Task(it.getString("id"), it.getString("title"), it.day("due"), it.time("doneAt")) },
                    p.getString("site"), p.getString("note"), p.getLong("createdAt"), p.time("deliveredAt"))
            },
            o.list("tickets") { Ticket(it.getString("id"), it.getString("number"), it.getString("client"), it.getString("title"), it.getString("site"), it.enum("priority"), it.enum("status"), entries(it.getJSONArray("history")), it.getLong("createdAt")) },
            o.getJSONObject("counters").let { c -> c.keys().asSequence().associateWith { c.getInt(it) } }, o.getJSONArray("told").strings().toSet(),
        )
    }

    private fun profile(p: OfficeProfile) = JSONObject().put("gstin", p.gstin).put("pan", p.pan).put("bankName", p.bankName).put("accountName", p.accountName).put("accountNumber", p.accountNumber).put("ifsc", p.ifsc)
        .put("upiId", p.upiId).put("upiName", p.upiName).put("terms", p.terms).put("instagram", p.instagram).put("linkedin", p.linkedin).put("facebook", p.facebook).put("whatsapp", p.whatsapp)
        .put("prefix", p.prefix).put("yearStart", p.yearStart).put("dueDays", p.dueDays).put("logo", p.logo).put("signature", p.signature)

    private fun profile(o: JSONObject) = OfficeProfile(o.optString("gstin"), o.optString("pan"), o.optString("bankName"), o.optString("accountName"), o.optString("accountNumber"), o.optString("ifsc"),
        o.optString("upiId"), o.optString("upiName"), o.optString("terms"), o.optString("instagram"), o.optString("linkedin"), o.optString("facebook"), o.optString("whatsapp"),
        o.optString("prefix", "INV"), o.optInt("yearStart", 4), o.optInt("dueDays", 15), o.optString("logo"), o.optString("signature"))

    private fun entries(list: List<Entry>) = array(list) { JSONObject().put("at", it.at).put("text", it.text) }
    private fun entries(a: JSONArray) = a.objects().map { Entry(it.getLong("at"), it.getString("text")) }

    private fun client(c: Client) = JSONObject().put("id", c.id).put("name", c.name).put("business", c.business).put("phone", c.phone).put("email", c.email).put("address", c.address).put("gstin", c.gstin)
        .put("currency", c.currency.name).put("lead", c.leadId).put("software", JSONArray(c.software)).put("sites", JSONArray(c.sites)).put("notes", entries(c.notes)).put("createdAt", c.createdAt).put("archived", c.archived)
        .put("contacts", array(c.contacts) { JSONObject().put("name", it.name).put("role", it.role).put("phone", it.phone).put("email", it.email) })
        .put("documents", array(c.documents) { JSONObject().put("id", it.id).put("name", it.name).put("mime", it.mime).put("at", it.at) })

    private fun client(o: JSONObject) = Client(o.getString("id"), o.getString("name"), o.getString("business"), o.getString("phone"), o.getString("email"), o.getString("address"), o.optString("gstin"), o.enum("currency"),
        o.optString("lead"), o.getJSONArray("software").strings(), o.getJSONArray("sites").strings(), o.list("contacts") { Contact(it.getString("name"), it.getString("role"), it.getString("phone"), it.getString("email")) },
        entries(o.getJSONArray("notes")), o.list("documents") { Document(it.getString("id"), it.getString("name"), it.getString("mime"), it.getLong("at")) }, o.getLong("createdAt"), o.optBoolean("archived"))

    fun lines(list: List<Line>) = array(list) { JSONObject().put("d", it.description).put("q", it.quantity).put("p", it.price).put("off", it.discount).put("tax", it.taxRate).put("code", it.code) }
    fun lines(a: JSONArray) = a.objects().map { Line(it.getString("d"), it.getLong("q"), it.getLong("p"), it.optInt("off"), it.optInt("tax"), it.optString("code")) }

    private fun invoice(i: Invoice) = JSONObject().put("id", i.id).put("client", i.clientId).put("currency", i.currency.name).put("lines", lines(i.lines)).put("discount", i.discount).put("tax", i.taxMode.name)
        .put("whole", i.wholeUnits).put("terms", i.terms).put("note", i.note).put("dueDays", i.dueDays).put("createdAt", i.createdAt).put("origin", i.origin).put("number", i.number).day("issuedOn", i.issuedOn)
        .day("dueOn", i.dueOn).put("paper", i.paper).put("seal", i.seal).time("cancelledAt", i.cancelledAt).put("cancelReason", i.cancelReason)

    private fun invoice(o: JSONObject) = Invoice(o.getString("id"), o.getString("client"), o.enum("currency"), lines(o.getJSONArray("lines")), o.getLong("discount"), o.enum("tax"), o.getBoolean("whole"), o.getString("terms"),
        o.getString("note"), o.getInt("dueDays"), o.getLong("createdAt"), o.optString("origin"), o.getString("number"), o.day("issuedOn"), o.day("dueOn"), o.getString("paper"), o.getString("seal"), o.time("cancelledAt"), o.optString("cancelReason"))

    private fun payment(p: Payment) = JSONObject().put("id", p.id).put("client", p.clientId).put("amount", p.amount).put("currency", p.currency.name).put("method", p.method.name).put("reference", p.reference).put("note", p.note)
        .day("date", p.date).put("createdAt", p.createdAt).put("number", p.number).put("paper", p.paper).put("seal", p.seal).day("checkedOn", p.checkedOn).time("voidedAt", p.voidedAt).put("voidReason", p.voidReason)

    private fun payment(o: JSONObject) = Payment(o.getString("id"), o.getString("client"), o.getLong("amount"), o.enum("currency"), o.enum("method"), o.getString("reference"), o.getString("note"), o.day("date")!!, o.getLong("createdAt"),
        o.getString("number"), o.getString("paper"), o.getString("seal"), o.day("checkedOn"), o.time("voidedAt"), o.optString("voidReason"))
}

/** What stands on an issued invoice or receipt. It is saved as text at the moment of issue and never calculated again. */
data class Paper(
    val title: String, val number: String, val date: String, val facts: List<Pair<String, String>>, val seller: String, val slogan: String, val sellerLines: List<String>,
    val buyer: String, val buyerLines: List<String>, /** Description, quantity, price, amount. */ val rows: List<List<String>>, val sums: List<Pair<String, String>>, val total: Pair<String, String>,
    val blocks: List<Pair<String, String>>, val upi: String = "", val logo: String = "", val signature: String = "",
) {
    fun write(): String {
        fun pairs(l: List<Pair<String, String>>) = JSONArray(l.map { JSONArray(listOf(it.first, it.second)) })
        return JSONObject().put("title", title).put("number", number).put("date", date).put("facts", pairs(facts)).put("seller", seller).put("slogan", slogan).put("sellerLines", JSONArray(sellerLines)).put("buyer", buyer)
            .put("buyerLines", JSONArray(buyerLines)).put("rows", JSONArray(rows.map { JSONArray(it) })).put("sums", pairs(sums)).put("total", pairs(listOf(total))).put("blocks", pairs(blocks)).put("upi", upi).put("logo", logo).put("signature", signature).toString()
    }

    companion object {
        /** Refuses a text that was changed after the document was issued. */
        fun open(text: String, seal: String): Paper {
            if (seal(text) != seal) throw OfficeRefused("This document was changed after it was issued. Restore it from a backup.")
            val o = JSONObject(text)
            fun pairs(key: String) = o.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONArray(it).strings() }.map { it[0] to it[1] } }
            return Paper(o.getString("title"), o.getString("number"), o.getString("date"), pairs("facts"), o.getString("seller"), o.getString("slogan"), o.getJSONArray("sellerLines").strings(), o.getString("buyer"), o.getJSONArray("buyerLines").strings(),
                o.getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONArray(it).strings() } }, pairs("sums"), pairs("total").first(), pairs("blocks"), o.getString("upi"), o.getString("logo"), o.getString("signature"))
        }

        fun seal(text: String): String = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
