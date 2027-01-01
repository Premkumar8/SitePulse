package `in`.karthik.sitepulse.officina

import java.time.LocalDate

/** Tables for Excel and for moving customers from another program. */
object Csv {
    data class Import(val garage: Garage, val clients: Int, val cars: Int, val skipped: List<String>)

    private fun cell(text: String): String {
        // A cell that starts like a formula could run as one in Excel. Phone numbers are harmless.
        val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r" && !text.matches(Regex("[+-]?[0-9 .,]+"))) "'$text" else text
        return if (safe.any { it in ";\"\n\r" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
    /** With a mark at the beginning, so that Excel reads accents correctly. */
    fun write(head: List<String>, rows: List<List<String>>) = "\uFEFF" + (listOf(head) + rows).joinToString("\r\n") { r -> r.joinToString(";", transform = ::cell) } + "\r\n"

    fun read(text: String): List<List<String>> {
        val t = text.removePrefix("\uFEFF"); val first = t.lineSequence().firstOrNull().orEmpty()
        val sep = listOf(';', ',', '\t').maxBy { s -> first.count { it == s } }
        val rows = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val c = StringBuilder(); var quoted = false; var i = 0
        fun cell() { row += c.toString().trim().removePrefix("'"); c.clear() }
        fun line() { cell(); if (row.any { it.isNotEmpty() }) rows += row; row = mutableListOf() }
        while (i < t.length) {
            val x = t[i]
            when {
                quoted && x == '"' && t.getOrNull(i + 1) == '"' -> { c.append('"'); i++ }
                x == '"' -> quoted = !quoted
                quoted -> c.append(x)
                x == sep -> cell()
                x == '\n' -> line()
                x != '\r' -> c.append(x)
            }
            i++
        }
        line(); return rows
    }

    private val HEAD = listOf("Nome", "Telefono", "Email", "Indirizzo", "Codice Fiscale", "Partita IVA", "Consenso promemoria", "Consenso promozioni", "Targa", "Marca", "Modello", "Anno", "Telaio", "Alimentazione", "Km", "Scadenza revisione", "Scadenza tagliando", "Scadenza assicurazione", "Note")
    fun clients(g: Garage) = write(HEAD, g.clients.flatMap { c -> (g.carsOf(c.id).ifEmpty { listOf(null) }).map { a -> listOf(c.name, c.phone, c.email, c.address, c.taxId, c.vatId, if (c.consent) "sì" else "no", if (c.marketing) "sì" else "no", a?.plate.orEmpty(), a?.brand.orEmpty(), a?.model.orEmpty(), a?.year?.takeIf { it > 0 }?.toString().orEmpty(), a?.vin.orEmpty(), a?.fuel.orEmpty(), a?.km?.takeIf { it > 0 }?.toString().orEmpty(),
        a?.due(Work.INSPECTION)?.date?.ifEmpty { null }?.let(Texts::day).orEmpty(), a?.due(Work.SERVICE)?.date?.ifEmpty { null }?.let(Texts::day).orEmpty(), a?.due(Work.INSURANCE)?.date?.ifEmpty { null }?.let(Texts::day).orEmpty(), c.note) } })

    private fun euro(c: Long) = c.toBigDecimal().movePointLeft(2).setScale(2).toPlainString().replace('.', ',')
    fun payments(g: Garage) = write(listOf("Data", "Ricevuta", "Cliente", "Targa", "Lavoro", "Metodo", "Importo", "Nota"), g.payments.sortedBy { it.on }.map { p -> val j = g.job(p.jobId); listOf(Texts.day(p.on), p.number, g.owner(j).name, g.car(j.carId).plate, j.work.it, p.method.it, euro(p.cents), p.note) })
    fun expenses(g: Garage) = write(listOf("Data", "Categoria", "Descrizione", "Fornitore", "Totale", "IVA", "Metodo", "Pagata il"), g.expenses.sortedBy { it.on }.map { e -> listOf(Texts.day(e.on), e.kind.it, e.text, g.suppliers.firstOrNull { it.id == e.supplierId }?.name.orEmpty(), euro(e.cents), euro(e.vat), e.method.it, if (e.paidOn.isEmpty()) "" else Texts.day(e.paidOn)) })
    fun docs(g: Garage) = write(listOf("Tipo", "Numero", "Data", "Cliente", "Imponibile", "IVA", "Totale", "Stato", "Fattura elettronica"), g.docs.sortedBy { it.on }.map { d -> val t = g.total(d); listOf(d.kind.it, d.number, Texts.day(d.on), d.customer.lineSequence().first(), euro(t.net), euro(t.vat), euro(t.gross), d.state.it, d.official) })
    fun parts(g: Garage) = write(listOf("Codice", "Nome", "Disponibili", "Minimo", "Acquisto", "Vendita", "Scaffale"), g.parts.map { p -> listOf(p.code, p.name, Texts.amount(g.stock(p.id)), Texts.amount(p.least), Texts.field(p.buy), Texts.field(p.sell), p.shelf) })

    private val NAMES = mapOf("name" to "nome|cliente|nome cliente|ragione sociale|name|customer", "surname" to "cognome|surname|last name", "phone" to "telefono|cellulare|tel|phone|mobile", "email" to "email|e-mail|mail", "address" to "indirizzo|address", "tax" to "codice fiscale|cf|c.f.|tax code", "vat" to "partita iva|p.iva|p iva|piva|vat|vat number",
        "consent" to "consenso promemoria|consenso|consent|reminder consent", "marketing" to "consenso promozioni|consenso marketing|marketing|marketing consent", "plate" to "targa|plate|number plate|registration", "brand" to "marca|make|brand|manufacturer", "model" to "modello|veicolo|auto|model|vehicle|car", "year" to "anno|year", "vin" to "telaio|vin", "fuel" to "alimentazione|carburante|fuel",
        "km" to "km|chilometri|mileage|kilometres", "inspection" to "scadenza revisione|revisione|inspection|inspection due", "service" to "scadenza tagliando|tagliando|service|service due", "insurance" to "scadenza assicurazione|assicurazione|insurance", "note" to "note|nota|notes")

    private fun day(t: String): String? = if (t.isEmpty()) "" else Texts.date(t)?.toString() ?: Regex("([0-3]?[0-9])[/.-]([01]?[0-9])[/.-]([0-9]{4})").matchEntire(t)?.let { val (d, m, y) = it.destructured; runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()).toString() }.getOrNull() }

    /**
     * Adds customers and cars of a file. Plates and numbers that exist are not added twice, and nothing that exists is changed.
     * Consent is taken over only if the file says so explicitly.
     */
    fun import(text: String, g: Garage, today: LocalDate): Import {
        val rows = read(text); if (rows.size < 2) no("Il file è vuoto.", "The file is empty.")
        val at = rows[0].map { Texts.fold(it) }.let { head -> NAMES.mapValues { (_, n) -> val names = n.split('|'); head.indexOfFirst { it in names } } }
        if (at.getValue("name") < 0) no("Manca la colonna Nome.", "The column Nome or Name is missing.")
        var out = g; var clients = 0; var cars = 0; val skipped = mutableListOf<String>()
        rows.drop(1).forEachIndexed { i, r ->
            fun v(k: String) = at.getValue(k).let { if (it < 0) "" else r.getOrNull(it).orEmpty().trim() }
            fun yes(k: String) = Texts.fold(v(k)) in setOf("si", "yes", "y", "1", "true", "x")
            try {
                val phone = v("phone").filter { it.isDigit() || it == '+' }.let { p -> if (p.isEmpty() || p.startsWith("+") || p.startsWith("00")) p else if (p.length in 8..11 && p[0] in "03") "+39$p" else "+$p" }
                val c = Client(Texts.id(), listOf(v("name"), v("surname")).filter { it.isNotEmpty() }.joinToString(" "), phone, v("email"), v("address"), v("tax"), v("vat"), yes("consent") && phone.isNotEmpty(), marketing = yes("marketing") && phone.isNotEmpty(), note = v("note"))
                val known = out.twins(c).firstOrNull { if (c.phone.isEmpty()) true else it.phone.isEmpty() || it.phone.takeLast(9) == c.phone.takeLast(9) }
                var next = if (known != null) out else out.saveClient(c, today, sure = true)
                val plate = Texts.plate(v("plate")); var added = false
                if (plate.isNotEmpty() && out.cars.none { it.plate == plate }) {
                    val dues = listOf(Work.INSPECTION to "inspection", Work.SERVICE to "service", Work.INSURANCE to "insurance").associate { (w, k) -> w to Due(day(v(k)) ?: no("data ${v(k)}", "date ${v(k)}")) }
                    next = next.saveCar(Car(Texts.id(), (known ?: c).id, plate, v("brand"), v("model"), v("year").toIntOrNull() ?: 0, vin = v("vin"), fuel = v("fuel"), km = v("km").filter(Char::isDigit).toLongOrNull() ?: 0, dues = dues), today); added = true
                }
                if (known != null && !added) skipped += "${i + 2}: ${c.name}"
                out = next; if (known == null) clients++; if (added) cars++
            } catch (e: Refused) { skipped += "${i + 2}: ${e.it}" }
        }
        return Import(out, clients, cars, skipped)
    }
}

/** Finds an Italian number plate in the text that the camera read. */
object Plate {
    private val TO_LETTER = mapOf('0' to 'D', '1' to 'T', '8' to 'B', '5' to 'S', '2' to 'Z', '6' to 'G', '4' to 'A', '7' to 'T')
    private val TO_DIGIT = mapOf('O' to '0', 'D' to '0', 'Q' to '0', 'I' to '1', 'L' to '1', 'B' to '8', 'S' to '5', 'Z' to '2', 'G' to '6', 'A' to '4', 'T' to '7')

    /** Exact plates first, then plates with letters and digits that look alike. */
    fun find(text: String): List<String> {
        val up = text.uppercase(); val tokens = up.split('\n').flatMap { line -> val t = line.split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }; t + t.zipWithNext { a, b -> a + b } + t.windowed(3) { it.joinToString("") } + line.filter(Char::isLetterOrDigit) }
        val exact = tokens.filter { it.matches(Regex("[A-HJ-NPR-TV-Z]{2}[0-9]{3}[A-HJ-NPR-TV-Z]{2}")) }
        val close = tokens.filter { it.length == 7 }.mapNotNull { t -> t.mapIndexed { i, c -> if (i in 2..4) { if (c.isDigit()) c else TO_DIGIT[c] } else if (c.isLetter() && c !in "IOQU") c else TO_LETTER[c] }.takeIf { null !in it && t.count(Char::isDigit) in 2..4 }?.joinToString("") }
        return (exact + close).distinct().take(4)
    }
}
