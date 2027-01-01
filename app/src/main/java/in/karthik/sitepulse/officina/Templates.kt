package `in`.karthik.sitepulse.officina

import java.time.LocalDate
import java.time.LocalDateTime

/** What a message needs before it may be written. Messages about a job that the customer ordered need only a phone number. */
enum class Needs { PHONE, CONSENT, MARKETING }

enum class Mail(val it: String, val en: String, val needs: Needs, val text: String) {
    DUE("Scadenza", "Due date", Needs.CONSENT, "Buongiorno {cliente}, le ricordiamo la scadenza {lavoro} della sua auto {auto}: {data}. Vuole prenotare un appuntamento? {officina}"),
    INSPECTION("Revisione", "Inspection", Needs.CONSENT, "Buongiorno {cliente}, la revisione della sua auto {auto} scade il {data}. Possiamo occuparcene noi: quando le farebbe comodo passare? {officina}"),
    SERVICE("Tagliando", "Service", Needs.CONSENT, "Buongiorno {cliente}, per la sua auto {auto} è previsto il tagliando entro il {data}. Le prenotiamo un appuntamento? {officina}"),
    BOOKED("Conferma appuntamento", "Booking confirmation", Needs.PHONE, "Buongiorno {cliente}, confermiamo l'appuntamento per {auto}: {lavoro}, {data} alle {ora}. A presto! {officina}"),
    REMIND("Promemoria appuntamento", "Appointment reminder", Needs.PHONE, "Buongiorno {cliente}, le ricordiamo l'appuntamento di {data} alle {ora} per {auto} ({lavoro}). Se non può venire, ci avvisi. Grazie! {officina}"),
    QUOTE("Preventivo", "Quotation", Needs.PHONE, "Buongiorno {cliente}, il preventivo {numero} per {auto} è di {importo} IVA inclusa. Possiamo procedere? Risponda sì per approvare. {officina}"),
    READY("Auto pronta", "Ready for collection", Needs.PHONE, "Buongiorno {cliente}, la sua auto {auto} è pronta per il ritiro. Importo da saldare: {importo}. {officina}"),
    PAYMENT("Sollecito pagamento", "Payment reminder", Needs.PHONE, "Buongiorno {cliente}, risulta ancora da saldare {importo} per il lavoro su {auto}. Se ha già pagato, ignori questo messaggio. Grazie, {officina}"),
    FEEDBACK("Come è andata?", "Feedback", Needs.MARKETING, "Buongiorno {cliente}, come va la sua auto {auto} dopo il nostro lavoro? Ci farebbe piacere sapere se è tutto a posto. {officina}"),
    REVIEW("Recensione Google", "Google review", Needs.MARKETING, "Buongiorno {cliente}, grazie per averci scelto. Se le va, può raccontare la sua esperienza qui: {recensione} {officina}"),
    INACTIVE("Cliente da ricontattare", "Inactive customer", Needs.MARKETING, "Buongiorno {cliente}, è passato un po' di tempo dall'ultima visita della sua auto {auto}. Vuole che le riserviamo un controllo? {officina}"),
    PROMO("Promozione", "Promotion", Needs.MARKETING, "Buongiorno {cliente}, questo mese in officina: [scriva qui la promozione]. Vuole un appuntamento per {auto}? {officina}");
    fun name(italian: Boolean) = if (italian) it else en
}

object Templates {
    private val FIELD = Regex("\\{([^{}]*)\\}")
    val FIELDS = listOf("cliente", "auto", "lavoro", "data", "ora", "numero", "importo", "officina", "recensione")
    fun unknown(text: String): String? = FIELD.findAll(text).map { it.groupValues[1] }.firstOrNull { it !in FIELDS }

    /** Why this customer may not get such a message, or null. */
    fun refusal(mail: Mail, c: Client): Refused? = when {
        !c.phone.startsWith("+") -> Refused("Prima aggiungi il telefono con il prefisso, per esempio +39.", "First add the phone number with the country code, such as +39.")
        mail.needs == Needs.CONSENT && !c.consent -> Refused("${c.name} non ha dato il consenso ai promemoria.", "${c.name} has not agreed to reminders.")
        mail.needs == Needs.MARKETING && !c.marketing -> Refused("${c.name} non ha dato il consenso alle comunicazioni promozionali.", "${c.name} has not agreed to promotional messages.")
        else -> null
    }

    fun write(mail: Mail, g: Garage, client: Client, car: Car? = null, job: Job? = null, doc: Doc? = null, work: Work? = null): String {
        refusal(mail, client)?.let { throw it }
        if (mail == Mail.REVIEW && g.settings.review.isEmpty()) no("Prima aggiungi il link per le recensioni nelle impostazioni.", "First add the review link in the settings.")
        val w = job?.work ?: work
        val date = job?.day ?: work?.let { car?.due(it)?.date }.orEmpty()
        val values = mapOf("cliente" to client.name, "auto" to (car?.title ?: ""), "lavoro" to (w?.it?.lowercase() ?: ""), "ora" to job?.starts?.drop(11)?.take(5).orEmpty(), "numero" to doc?.number.orEmpty(),
            "data" to (LocalDateOrNull(date)?.let { "${Texts.weekday(it, true)} ${Texts.day(date)}" } ?: if (w != null && car != null && car.due(w).km > 0) "${car.due(w).km} km" else ""),
            "importo" to (doc?.let { Texts.euro(g.total(it).gross) } ?: job?.let { Texts.euro(maxOf(0, g.due(it))) }.orEmpty()), "officina" to g.settings.name, "recensione" to g.settings.review)
        return FIELD.replace(g.settings.templates[mail.name] ?: mail.text) { values[it.groupValues[1]] ?: it.value }.replace(Regex(" +"), " ").trim()
    }
    private fun LocalDateOrNull(s: String) = Texts.date(s)
    fun forWork(w: Work) = when (w) { Work.INSPECTION -> Mail.INSPECTION; Work.SERVICE -> Mail.SERVICE; else -> Mail.DUE }
}

/** Something that could bring a customer back. Nothing is sent: each one opens a draft or an appointment. */
data class Idea(val mail: Mail, val client: Client, val car: Car?, val it: String, val en: String, val work: Work? = null, val job: Job? = null, val doc: Doc? = null) { fun text(italian: Boolean) = if (italian) it else en; val key get() = "$mail|${client.id}|${car?.id}|$work|${job?.id}|${doc?.id}" }

object Retention {
    const val QUIET_MONTHS = 6L

    fun inactive(g: Garage, today: LocalDate, months: Long = QUIET_MONTHS): List<Pair<Client, String>> = g.clients.mapNotNull { c ->
        val last = g.lastVisit(c.id) ?: return@mapNotNull null
        if (last < "${today.minusMonths(months)}" && g.jobsOfClient(c.id).none { it.stage == Stage.BOOKED || it.stage.inside }) c to last else null
    }.sortedBy { it.second }

    fun ideas(g: Garage, now: LocalDateTime): List<Idea> {
        val today = now.toLocalDate(); val out = mutableListOf<Idea>()
        g.unpaid().forEach { j -> g.payBy(j)?.let { by -> if (by < today) out += Idea(Mail.PAYMENT, g.owner(j), g.car(j.carId), "${Texts.euro(g.due(j))} da incassare dal ${Texts.day("$by")}", "${Texts.euro(g.due(j), false)} unpaid since ${Texts.day("$by")}", job = j) } }
        g.toRemind(now).forEach { out += Idea(Mail.REMIND, g.owner(it), g.car(it.carId), "Appuntamento ${Texts.moment(it.starts)}", "Appointment ${Texts.moment(it.starts)}", job = it) }
        g.reminders(today).filter { it.state == ReminderState.OVERDUE || it.state == ReminderState.SOON }.forEach { r ->
            val date = if (r.due.date.isEmpty()) "${r.due.km} km" else Texts.day(r.due.date)
            out += Idea(Templates.forWork(r.work), r.client, r.car, "${r.work.it}: $date", "${r.work.en}: $date", work = r.work)
        }
        g.docs.filter { it.kind == DocKind.QUOTE && it.state == DocState.OPEN && it.until >= "$today" && it.on <= "${today.minusDays(3)}" }.forEach { out += Idea(Mail.QUOTE, g.client(it.clientId), g.car(it.carId), "Preventivo ${it.number} senza risposta dal ${Texts.day(it.on)}", "Quotation ${it.number} unanswered since ${Texts.day(it.on)}", doc = it) }
        g.cars.forEach { a -> repeat(g, a, today)?.let { (w, date) -> out += Idea(Mail.INACTIVE, g.owner(a), a, "${w.it}: di solito torna verso il ${Texts.day("$date")}", "${w.en}: usually comes back around ${Texts.day("$date")}", work = w) } }
        inactive(g, today).forEach { (c, last) -> if (out.none { it.client.id == c.id }) out += Idea(Mail.INACTIVE, c, g.carsOf(c.id).firstOrNull(), "Ultima visita ${Texts.day(last)}", "Last visit ${Texts.day(last)}") }
        return out
    }

    /** Works out from at least three visits for the same work when the next one is likely. Only if no due date is set. */
    fun repeat(g: Garage, a: Car, today: LocalDate): Pair<Work, LocalDate>? = Work.entries.filter { it.hasDue && a.due(it).empty }.firstNotNullOfOrNull { w ->
        val visits = g.jobsOf(a.id).filter { it.work == w && it.stage.done }.mapNotNull { Texts.date(it.readyOn) }.sorted()
        if (visits.size < 3) null else visits.last().plusDays((visits.last().toEpochDay() - visits.first().toEpochDay()) / (visits.size - 1)).let { next -> if (next <= today.plusDays(31) && next >= today.minusDays(90)) w to next else null }
    }

    /** Sentences about the records, and only if there are enough of them. */
    fun insights(g: Garage, today: LocalDate): List<Refused> {
        val out = mutableListOf<Refused>(); fun say(it: String, en: String) { out += Refused(it, en) }
        val month = "$today".take(7); val last = today.minusMonths(1)
        fun until(m: String, day: Int) = g.payments.filter { it.on.startsWith(m) && it.on.takeLast(2).toInt() <= day }.sumOf { it.cents }
        val a = until(month, today.dayOfMonth); val b = until("$last".take(7), today.dayOfMonth)
        if (b > 0) ((a - b) * 100 / b).let { p -> say("Questo mese hai incassato ${Texts.euro(a)}: ${if (p >= 0) "$p% in più" else "${-p}% in meno"} dello stesso periodo del mese scorso.", "You received ${Texts.euro(a, false)} this month: ${if (p >= 0) "$p% more" else "${-p}% less"} than in the same days of last month.") }
        val year = "${today.year}"; val from = today.minusMonths(12)
        val done = g.jobs.filter { it.stage.done && it.readyOn > "$from" }
        if (done.size >= 5) {
            val best = done.groupBy { it.work }.mapValues { (_, js) -> js.sumOf { j -> g.net(j) - j.lines.filter { it.part }.sumOf(Money::cost) } }.maxBy { it.value }
            say("Il servizio con più margine negli ultimi 12 mesi: ${best.key.it}, ${Texts.euro(best.value)} senza IVA.", "The service with the highest margin in the last 12 months: ${best.key.en}, ${Texts.euro(best.value, false)} without IVA.")
            say("Un lavoro vale in media ${Texts.euro(done.sumOf(g::net) / done.size)} senza IVA (${done.size} lavori).", "A job is worth ${Texts.euro(done.sumOf(g::net) / done.size, false)} without IVA on average (${done.size} jobs).")
            val day = done.groupingBy { it.from.dayOfWeek }.eachCount().maxBy { it.value }; val d = LocalDate.of(2027, 1, 4).with(day.key)
            say("Il giorno con più lavori è ${Texts.weekday(d, true)}.", "The busiest day is ${Texts.weekday(d, false)}.")
        }
        val open = g.unpaid(); if (open.isNotEmpty()) say("${open.size} lavori non sono pagati: ${Texts.euro(open.sumOf(g::due))}.", "${open.size} jobs are unpaid: ${Texts.euro(open.sumOf(g::due), false)}.")
        val quiet = inactive(g, today); if (quiet.isNotEmpty()) say("${quiet.size} clienti non tornano da più di 6 mesi.", "${quiet.size} customers have not come back for more than 6 months.")
        if (g.low().isNotEmpty()) say("${g.low().size} ricambi sono sotto la scorta minima.", "${g.low().size} parts are below the minimum stock.")
        val quotes = g.docs.filter { it.kind == DocKind.QUOTE && it.on.startsWith(year) && it.state != DocState.OPEN }
        if (quotes.size >= 5) (quotes.count { it.state == DocState.ACCEPTED } * 100 / quotes.size).let { say("$it% dei preventivi di quest'anno è stato accettato.", "$it% of this year's quotations were accepted.") }
        return out
    }
}
