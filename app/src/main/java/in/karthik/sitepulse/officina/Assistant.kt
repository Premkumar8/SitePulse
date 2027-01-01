package `in`.karthik.sitepulse.officina

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** What the assistant proposes. Nothing happens before the person confirms. */
sealed interface Proposal {
    data class Book(val job: Job) : Proposal
    data class Quote(val carId: String, val lines: List<Line>) : Proposal
    data class Pay(val jobId: String, val cents: Long, val method: Method) : Proposal
    data class Write(val mail: Mail, val clientId: String, val carId: String, val jobId: String = "", val work: Work? = null) : Proposal
    data class Cancel(val jobId: String) : Proposal
}

data class Row(val title: String, val detail: String, val carId: String = "", val jobId: String = "")
data class Reply(val text: String, val rows: List<Row> = emptyList(), val proposal: Proposal? = null)

/** Understands fixed kinds of questions in Italian and English. It runs on the phone, always gives the same answer, and says so when it does not understand. */
object Assistant {
    val EXAMPLES = listOf("Mostra gli appuntamenti di domani" to "Show tomorrow's appointments", "Quali clienti hanno la revisione questo mese?" to "Which customers need an inspection this month?", "Quanto ho guadagnato questo mese?" to "How much did I earn this month?",
        "Crea un appuntamento per Mario domani alle 10" to "Create an appointment for Mario tomorrow at 10", "Prepara un preventivo per il cambio olio" to "Prepare a quotation for an oil change", "Quali clienti devono ancora pagare?" to "Which customers have unpaid bills?",
        "Chi non torna da sei mesi?" to "Show customers who haven't returned for six months", "Quali auto sono in officina?" to "Which cars are in the workshop?", "Quali ricambi stanno finendo?" to "Which parts are running low?")

    private val NUMBERS = mapOf("un" to 1, "uno" to 1, "una" to 1, "one" to 1, "a" to 1, "due" to 2, "two" to 2, "tre" to 3, "three" to 3, "quattro" to 4, "four" to 4, "cinque" to 5, "five" to 5, "sei" to 6, "six" to 6, "sette" to 7, "seven" to 7, "otto" to 8, "eight" to 8, "nove" to 9, "nine" to 9, "dieci" to 10, "ten" to 10, "undici" to 11, "eleven" to 11, "dodici" to 12, "twelve" to 12)
    private val WORKS = listOf(Work.OIL to "cambio olio|cambio dell'olio|olio|oil", Work.SERVICE to "tagliand\\w*|service|servicing", Work.INSPECTION to "revision\\w*|inspections?|mot", Work.TYRES to "gomm\\w*|pneumatic\\w*|tyres?|tires?", Work.BRAKES to "fren\\w*|pastiglie|brakes?", Work.BATTERY to "batteri\\w*|batter(?:y|ies)", Work.INSURANCE to "assicurazion\\w*|insurance", Work.DIAGNOSIS to "diagnos\\w*", Work.REPAIR to "riparazion\\w*|repairs?")

    private fun String.has(words: String) = Regex("(?<![a-z0-9])(?:$words)(?![a-z0-9])").containsMatchIn(this)
    fun work(t: String): Work? = WORKS.firstOrNull { t.has(it.second) }?.first

    fun day(t: String, today: LocalDate): LocalDate? {
        if (t.has("dopodomani|day after tomorrow")) return today.plusDays(2)
        if (t.has("domani|tomorrow|tomorrows|tomorrow's")) return today.plusDays(1)
        if (t.has("oggi|today|todays|today's")) return today
        if (t.has("ieri|yesterday")) return today.minusDays(1)
        Regex("(?<![0-9/.])([0-3]?[0-9])[/.-]([01]?[0-9])(?:[/.-](20[0-9]{2}))?(?![0-9])").find(t)?.let { m -> val (d, mo, y) = m.destructured; runCatching { LocalDate.of(y.toIntOrNull() ?: today.year, mo.toInt(), d.toInt()) }.getOrNull()?.let { return if (y.isEmpty() && it < today) it.plusYears(1) else it } }
        for (n in 1..12) { val names = Texts.fold(Texts.month(n, true)) + "|" + Texts.month(n, false).lowercase()
            Regex("(?<![0-9])([0-3]?[0-9])(?:st|nd|rd|th)? (?:di |of )?(?:$names)(?![a-z])|(?<![a-z])(?:$names) ([0-3]?[0-9])(?![0-9])").find(t)?.let { m -> val d = m.groupValues.drop(1).first { it.isNotEmpty() }.toInt(); runCatching { LocalDate.of(today.year, n, d) }.getOrNull()?.let { return if (it < today) it.plusYears(1) else it } } }
        for (d in DayOfWeek.entries) { val s = LocalDate.of(2027, 1, 4).with(d); if (t.has(Texts.fold(Texts.weekday(s, true)) + "|" + Texts.weekday(s, false).lowercase())) return today.plusDays(((d.value - today.dayOfWeek.value + 6) % 7 + 1).toLong()) }
        return null
    }

    fun time(t: String): LocalTime? {
        Regex("(?:alle|all'|ore|at) ?([0-9]{1,2}|[a-z]+)(?:[:.]([0-5][0-9]))?(?: e (mezza|un quarto))?(?: ?(am|pm|di sera|del pomeriggio))?").findAll(t).forEach { m ->
            val (h, min, half, part) = m.destructured
            val hour = h.toIntOrNull() ?: NUMBERS[h] ?: return@forEach
            val minute = min.toIntOrNull() ?: when (half) { "mezza" -> 30; "un quarto" -> 15; else -> 0 }
            val n = if ((part == "pm" || part.startsWith("d")) && hour < 12) hour + 12 else if (part == "am" && hour == 12) 0 else hour
            if (n in 0..23) return LocalTime.of(n, minute)
        }
        return Regex("(?<![0-9/])([01]?[0-9]|2[0-3]):([0-5][0-9])").find(t)?.let { LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
    }

    /** The beginning of dates in the asked time, and how to call it. */
    private fun period(t: String, today: LocalDate): Triple<String, String, String>? {
        if (t.has("mese scorso|scorso mese|last month")) return YearMonth.from(today).minusMonths(1).let { Triple("$it", "il mese scorso", "last month") }
        if (t.has("anno scorso|scorso anno|last year")) return Triple("${today.year - 1}", "l'anno scorso", "last year")
        if (t.has("anno|annuale|year|yearly")) return Triple("${today.year}", "quest'anno", "this year")
        if (t.has("mese|mensile|month|monthly")) return Triple("$today".take(7), "questo mese", "this month")
        if (t.has("ieri|yesterday")) return Triple("${today.minusDays(1)}", "ieri", "yesterday")
        if (t.has("oggi|today")) return Triple("$today", "oggi", "today")
        return null
    }

    /** Customers whose name, or a whole part of it, is in the sentence. The longest match wins. */
    fun who(t: String, g: Garage): List<Client> {
        val plates = g.cars.filter { Texts.plate(t).contains(it.plate) && it.plate.length >= 5 }
        if (plates.isNotEmpty()) return plates.map(g::owner).distinct()
        val words = t.split(Regex("[^\\p{L}\\p{N}']+")).filter { it.length > 2 }.toSet()
        val scores = g.clients.map { c -> val n = Texts.fold(c.name); c to if (t.has(Regex.escape(n))) 100 else n.split(' ').count { it.length > 2 && it in words } }.filter { it.second > 0 }
        val best = scores.maxOfOrNull { it.second } ?: return emptyList()
        return scores.filter { it.second == best }.map { it.first }
    }

    fun ask(question: String, g: Garage, now: LocalDateTime, italian: Boolean): Reply {
        val t = Texts.fold(question.replace('’', '\'')).trim(); val today = now.toLocalDate()
        fun s(it: String, en: String) = if (italian) it else en
        fun row(j: Job) = g.car(j.carId).let { Row(g.owner(it).name, "${Texts.moment(j.starts)} • ${j.work.name(italian)} • ${it.title}", it.id, j.id) }
        val make = t.has("crea|creare|fissa|fissare|prenota|prenotare|aggiungi|inserisci|nuovo|nuova|create|book|make|schedule|add|new|set up")
        val people = who(t, g)
        fun which(list: List<Client>) = Reply(s("Quale cliente intendi?", "Which customer do you mean?"), list.take(8).map { c -> Row(c.name, g.carsOf(c.id).joinToString { it.title }, g.carsOf(c.id).firstOrNull()?.id.orEmpty()) })
        val none = s("Non ho trovato il cliente. Aggiungilo prima, oppure scrivi il nome come è salvato.", "I did not find the customer. Add them first, or write the name as it is saved.")

        if (t.has("preventiv\\w*|quotations?|quotes?|estimate") && (make || t.has("prepar\\w*|fammi|fai|write|draft"))) {
            val w = work(t) ?: Work.REPAIR
            val lines = quoteLines(g, w)
            if (people.size > 1) return which(people)
            val car = people.firstOrNull()?.let { carIn(t, g, it) }
            if (people.size == 1 && car == null) return which(people)
            val total = Money.totals(lines).gross
            if (car == null) return Reply(s("Ho preparato le righe per ${w.it.lowercase()}: ${Texts.euro(total)} IVA inclusa. Scegli il cliente e controlla i prezzi.", "I prepared the lines for ${w.en.lowercase()}: ${Texts.euro(total, false)} including IVA. Choose the customer and check the prices."), proposal = Proposal.Quote("", lines))
            return Reply(s("Preventivo per ${people[0].name}, ${car.title}, ${w.it.lowercase()}: ${Texts.euro(total)} IVA inclusa. Controlla i prezzi prima di salvare.", "Quotation for ${people[0].name}, ${car.title}, ${w.en.lowercase()}: ${Texts.euro(total, false)} including IVA. Check the prices before you save."), proposal = Proposal.Quote(car.id, lines))
        }
        if (make && t.has("appuntament\\w*|prenota|prenotare|prenotazione|appointments?|booking|book|visita")) {
            if (people.isEmpty()) return Reply(none)
            if (people.size > 1) return which(people)
            val car = carIn(t, g, people[0]) ?: return Reply(s("${people[0].name} ha più auto. Scrivi anche la targa.", "${people[0].name} has several cars. Write the number plate too."), g.carsOf(people[0].id).map { Row(it.title, people[0].name, it.id) })
            val w = work(t) ?: Work.REPAIR; val day = day(t, today) ?: return Reply(s("Per quale giorno?", "For which day?")); val at = time(t)
            val job = Job(Texts.id(), car.id, w, "${day.atTime(at ?: LocalTime.of(9, 0))}", w.minutes.coerceAtLeast(15))
            if (at == null) { val slots = g.slots(car.id, job.minutes, "", maxOf(now, day.atStartOfDay()), 4).filter { it.toLocalDate() == day }; return Reply(if (slots.isEmpty()) s("Quel giorno non c'è un orario libero.", "There is no free time on that day.") else s("A che ora? Liberi: ${slots.joinToString { "${it.toLocalTime()}" }}.", "At what time? Free: ${slots.joinToString { "${it.toLocalTime()}" }}.")) }
            try { g.book(job, now) } catch (e: Refused) { val next = g.slots(car.id, job.minutes, "", now, 3).joinToString { Texts.moment("$it") }; return Reply(e.text(italian) + if (next.isEmpty()) "" else s(" Primi orari liberi: $next.", " First free times: $next.")) }
            return Reply(s("Appuntamento per ${people[0].name}, ${car.title}: ${w.it}, ${Texts.long(day, true)} alle $at. Confermi?", "Appointment for ${people[0].name}, ${car.title}: ${w.en}, ${Texts.long(day, false)} at $at. Confirm?"), proposal = Proposal.Book(job))
        }
        if (t.has("annulla|cancella|elimina|cancel|delete")) {
            val open = people.flatMap { g.jobsOfClient(it.id) }.filter { it.stage == Stage.BOOKED }
            if (people.isEmpty()) return Reply(none)
            if (open.size != 1) return Reply(if (open.isEmpty()) s("Non c'è nessun appuntamento da annullare.", "There is no appointment to cancel.") else s("Quale appuntamento? Aprilo dalla lista.", "Which appointment? Open it from the list."), open.map(::row))
            return Reply(s("Annullare l'appuntamento di ${g.owner(open[0]).name} del ${Texts.moment(open[0].starts)}?", "Cancel the appointment of ${g.owner(open[0]).name} on ${Texts.moment(open[0].starts)}?"), listOf(row(open[0])), Proposal.Cancel(open[0].id))
        }
        if (!t.has("non|not|haven't|hasn't") && t.has("ha pagato|registra\\w*|incassa|has paid|paid me|record")) {
            val cents = Regex("(?:€ ?)?([0-9][0-9.]*(?:,[0-9]{1,2})?)(?: ?(?:€|euro))?").findAll(t).firstNotNullOfOrNull { Texts.cents(it.groupValues[1]) }
            val open = people.flatMap { g.jobsOfClient(it.id) }.filter { g.due(it) > 0 }
            if (people.isEmpty()) return Reply(none)
            if (open.size != 1) return Reply(if (open.isEmpty()) s("${people[0].name} non ha importi da pagare.", "${people[0].name} has nothing to pay.") else s("Quale lavoro? Aprilo dalla lista.", "Which job? Open it from the list."), open.map(::row))
            val sum = cents ?: g.due(open[0]); val how = if (t.has("carta|bancomat|pos|card")) Method.CARD else if (t.has("bonifico|transfer|bank")) Method.BANK else Method.CASH
            return Reply(s("Registrare ${Texts.euro(sum)} (${how.it.lowercase()}) da ${g.owner(open[0]).name}? Restano ${Texts.euro(g.due(open[0]))}.", "Record ${Texts.euro(sum, false)} (${how.en.lowercase()}) from ${g.owner(open[0]).name}? ${Texts.euro(g.due(open[0]), false)} is open."), listOf(row(open[0])), Proposal.Pay(open[0].id, sum, how))
        }
        if (t.has("scrivi|messaggio|whatsapp|avvisa|ricorda a|message|write to|remind|notify")) {
            if (people.isEmpty()) return Reply(none)
            if (people.size > 1) return which(people)
            val c = people[0]; val car = carIn(t, g, c) ?: g.carsOf(c.id).firstOrNull() ?: return Reply(none); val jobs = g.jobsOf(car.id); val ready = jobs.firstOrNull { it.stage == Stage.READY }; val booked = jobs.firstOrNull { it.stage == Stage.BOOKED }; val debt = jobs.firstOrNull { g.due(it) > 0 }
            val due = g.reminders(today).firstOrNull { it.car.id == car.id && it.state != ReminderState.LATER && it.state != ReminderState.BOOKED }
            val p = when { ready != null -> Proposal.Write(Mail.READY, c.id, car.id, ready.id); booked != null -> Proposal.Write(Mail.REMIND, c.id, car.id, booked.id); debt != null -> Proposal.Write(Mail.PAYMENT, c.id, car.id, debt.id); due != null -> Proposal.Write(Templates.forWork(due.work), c.id, car.id, work = due.work); else -> Proposal.Write(Mail.INACTIVE, c.id, car.id) }
            return Reply(s("Apro una bozza per ${c.name}: ${p.mail.it.lowercase()}. La leggi e la invii tu.", "I open a draft for ${c.name}: ${p.mail.en.lowercase()}. You read it and send it yourself."), proposal = p)
        }
        if (t.has("non (?:pagat[oaie]|pagano|ha pagato|hanno pagato)|da incassare|devono (?:ancora )?pagare|deve (?:ancora )?pagare|debit\\w*|in sospeso|insolut\\w*|unpaid|owes?|outstanding|haven't paid")) {
            val open = g.unpaid()
            return Reply(if (open.isEmpty()) s("Nessuno deve pagare. Tutto incassato.", "Nobody owes anything. All is paid.") else s("${open.size} lavori da incassare, in totale ${Texts.euro(open.sumOf(g::due))}.", "${open.size} unpaid jobs, ${Texts.euro(open.sumOf(g::due), false)} in total."), open.map { j -> row(j).copy(detail = "${Texts.euro(g.due(j), italian)} • ${Texts.day(j.readyOn.ifEmpty { j.starts })} • ${g.car(j.carId).title}") })
        }
        if (t.has("non (?:torna|tornano|viene|vengono|si vede|si vedono|sono tornati|e tornato)|inattiv\\w*|haven't (?:returned|come|been)|have not (?:returned|come|been)|not returned|inactive|hasn't returned")) {
            val n = Regex("([0-9]+|[a-z]+) (mes[ei]|months?|ann[oi]|years?)").find(t)?.let { m -> (m.groupValues[1].toIntOrNull() ?: NUMBERS[m.groupValues[1]])?.let { if (m.groupValues[2].startsWith("a") || m.groupValues[2].startsWith("y")) it * 12 else it } } ?: 6
            val quiet = Retention.inactive(g, today, n.toLong())
            return Reply(if (quiet.isEmpty()) s("Nessun cliente manca da più di $n mesi.", "No customer has been away for more than $n months.") else s("${quiet.size} clienti non tornano da più di $n mesi.", "${quiet.size} customers have not returned for more than $n months."), quiet.map { (c, last) -> Row(c.name, s("Ultima visita ", "Last visit ") + Texts.day(last), g.carsOf(c.id).firstOrNull()?.id.orEmpty()) })
        }
        if (t.has("guadagn\\w*|incass\\w*|ricav\\w*|fattur\\w*|entrate|utile|profitto|earn\\w*|income|revenue|made|make|profit|turnover|takings")) {
            val (p, it, en) = period(t, today) ?: Triple("$today".take(7), "questo mese", "this month")
            val r = g.result(p)
            return Reply(s("Incassato $it: ${Texts.euro(g.income(p))}. Spese pagate: ${Texts.euro(g.spent(p))}. I lavori finiti danno un risultato di ${Texts.euro(r.profit)} senza IVA.", "Received $en: ${Texts.euro(g.income(p), false)}. Paid costs: ${Texts.euro(g.spent(p), false)}. The finished jobs give a result of ${Texts.euro(r.profit, false)} without IVA."))
        }
        if (t.has("ricamb\\w*|magazzino|scort\\w*|parts?|stock")) {
            val low = g.low()
            return Reply(if (low.isEmpty()) s("Nessun ricambio è sotto la scorta minima.", "No part is below the minimum stock.") else s("${low.size} ricambi da riordinare.", "${low.size} parts to reorder."), low.map { Row(it.name, s("Disponibili ", "In stock ") + Texts.amount(g.stock(it.id), italian)) })
        }
        if (t.has("in officina|in riparazione|in lavorazione|in the workshop|under repair|being repaired|in repair")) {
            val inside = g.jobs.filter { it.stage.inside }.sortedBy { it.starts }
            return Reply(if (inside.isEmpty()) s("Nessuna auto in officina.", "No cars in the workshop.") else s("${inside.size} auto in officina.", "${inside.size} cars in the workshop."), inside.map { j -> row(j).let { it.copy(detail = "${j.stage.name(italian)} • ${g.car(j.carId).title}") } })
        }
        val day = day(t, today)
        if (t.has("appuntament\\w*|agenda|prenotazion\\w*|appointments?|bookings?|schedule|calendar\\w*")) {
            val week = t.has("settimana|week")
            val list = if (week) g.jobs.filter { it.stage == Stage.BOOKED && it.day >= "$today" && it.day <= "${today.plusDays(7)}" }.sortedBy { it.starts } else g.jobsOn(day ?: today)
            val whenText = if (week) s("nei prossimi 7 giorni", "in the next 7 days") else Texts.long(day ?: today, italian)
            return Reply(if (list.isEmpty()) s("Nessun appuntamento $whenText.", "No appointments $whenText.") else s("${list.size} appuntamenti $whenText.", "${list.size} appointments $whenText."), list.map(::row))
        }
        val w = work(t)
        if (w != null && w.hasDue) {
            val month = "$today".take(7); val late = t.has("scadut\\w*|overdue|expired")
            val next = t.has("prossimo mese|mese prossimo|next month"); val p = if (next) "${YearMonth.from(today).plusMonths(1)}" else month
            val due = g.reminders(today).filter { it.work == w && it.state != ReminderState.BOOKED && if (late) it.due.date.isNotEmpty() && it.due.date < "$today" else if (next) it.due.date.startsWith(p) else it.due.date.isNotEmpty() && it.due.date.take(7) <= p }
            val label = if (late) s("scaduti", "overdue") else if (next) s("il mese prossimo", "next month") else s("questo mese o già scaduti", "this month or already overdue")
            return Reply(if (due.isEmpty()) s("${w.it}: nessun cliente $label.", "${w.en}: no customers $label.") else s("${w.it}: ${due.size} clienti, $label.", "${w.en}: ${due.size} customers, $label."), due.map { Row(it.client.name, "${Texts.day(it.due.date)} • ${it.car.title}", it.car.id) })
        }
        if (people.size == 1) { val c = people[0]; val b = g.balance(c.id); return Reply(s("${c.name}: ${g.carsOf(c.id).size} auto, ${g.jobsOfClient(c.id).size} lavori${if (b > 0) ", da pagare ${Texts.euro(b)}" else ""}.", "${c.name}: ${g.carsOf(c.id).size} cars, ${g.jobsOfClient(c.id).size} jobs${if (b > 0) ", ${Texts.euro(b, false)} unpaid" else ""}."), g.carsOf(c.id).map { Row(it.title, c.name, it.id) }) }
        if (people.size > 1) return which(people)
        return Reply(s("Non ho capito. Prova con una di queste domande:", "I did not understand. Try one of these questions:"), EXAMPLES.map { Row(if (italian) it.first else it.second, "") })
    }

    private fun carIn(t: String, g: Garage, c: Client): Car? { val cars = g.carsOf(c.id); val p = Texts.plate(t); return cars.firstOrNull { it.plate.length >= 5 && it.plate in p } ?: cars.singleOrNull() ?: cars.filter { a -> Texts.fold(a.model).split(' ').any { it.length > 1 && t.has(Regex.escape(it)) } }.singleOrNull() }

    /** Labour at the workshop's own rate and matching parts of its own catalogue. No invented prices. */
    fun quoteLines(g: Garage, w: Work): List<Line> {
        val words = mapOf(Work.OIL to "olio|oil|filtro olio", Work.SERVICE to "olio|oil|filtro", Work.BRAKES to "fren|pastigli|disch|brake", Work.BATTERY to "batteri|battery", Work.TYRES to "gomm|pneumatic|tyre")[w]
        val parts = if (words == null) emptyList() else g.parts.filter { Regex(words).containsMatchIn(Texts.fold(it.name)) }.take(4)
        val vat = if (g.settings.flatTax) 0 else g.settings.vat
        return listOf(Line(w.it, w.minutes * 1_000L / 60, g.settings.rate, vat)) + parts.map { Line(it.name, 1_000, it.sell, if (g.settings.flatTax) 0 else it.vat, true, it.id, it.buy) }
    }
}
