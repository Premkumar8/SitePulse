package `in`.karthik.sitepulse.officina

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeParseException

enum class ReminderState(val it: String, val en: String) { OVERDUE("Scaduto", "Overdue"), SOON("In scadenza", "Due soon"), WAITING("In attesa di risposta", "Awaiting reply"), NO_CONSENT("Consenso mancante", "No consent"), BOOKED("Prenotato", "Booked"), LATER("Più avanti", "Later"); fun name(italian: Boolean) = if (italian) it else en }
data class Reminder(val client: Client, val car: Car, val work: Work, val due: Due, val state: ReminderState)

/** Amounts in cents. [rates]: for each IVA rate the net amount and the IVA. */
data class Totals(val rates: Map<Int, Pair<Long, Long>>) {
    val net get() = rates.values.sumOf { it.first }
    val vat get() = rates.values.sumOf { it.second }
    val gross get() = net + vat
}

object Money {
    fun net(l: Line, discount: Int): Long = (BigDecimal(l.qty) * BigDecimal(l.price) * BigDecimal(10_000 - discount)).movePointLeft(9).setScale(0, RoundingMode.HALF_UP).toLong()
    fun cost(l: Line): Long = (BigDecimal(l.qty) * BigDecimal(l.cost)).movePointLeft(5).setScale(0, RoundingMode.HALF_UP).toLong()
    /** As on Italian invoices: lines are rounded, added for each rate, and the IVA is worked out once for each rate. */
    fun totals(lines: List<Line>, discount: Int = 0) = Totals(lines.groupBy { it.vat }.toSortedMap(reverseOrder()).mapValues { (rate, ls) ->
        val net = ls.sumOf { net(it, discount) }
        net to if (rate <= 0) 0 else share(net, rate)
    })
    private fun share(net: Long, rate: Int) = (BigDecimal(net) * BigDecimal(rate)).movePointLeft(4).setScale(0, RoundingMode.HALF_UP).toLong()
    /** The price without IVA of an amount that includes it, with four decimals. */
    fun withoutVat(grossCents: Long, rate: Int): Long = if (rate <= 0) grossCents * 100 else BigDecimal(grossCents).multiply(BigDecimal(1_000_000)).divide(BigDecimal(10_000 + rate), 0, RoundingMode.HALF_UP).toLong()
}

data class Capacity(val open: Int, val booked: Int) { val free get() = maxOf(0, open - booked) }
data class MonthSum(val month: YearMonth, val income: Long, val spent: Long)
/** Work finished in a period, without IVA. */
data class Result(val revenue: Long, val parts: Long, val costs: Long) { val margin get() = revenue - parts; val profit get() = margin - costs }

/** Everything the workshop has. Each change gives a new, checked state, and the database stores the difference in one step. */
data class Garage(
    val clients: List<Client> = emptyList(), val cars: List<Car> = emptyList(), val jobs: List<Job> = emptyList(), val payments: List<Payment> = emptyList(), val docs: List<Doc> = emptyList(), val suppliers: List<Supplier> = emptyList(),
    val parts: List<Part> = emptyList(), val moves: List<Move> = emptyList(), val orders: List<Order> = emptyList(), val expenses: List<Expense> = emptyList(), val messages: List<Message> = emptyList(), val waiting: List<Waiting> = emptyList(), val settings: Settings = Settings(),
) {
    private val clientOf by lazy { clients.associateBy { it.id } }
    private val carOf by lazy { cars.associateBy { it.id } }
    private val jobOf by lazy { jobs.associateBy { it.id } }
    private val carsOf by lazy { cars.groupBy { it.clientId } }
    private val jobsOf by lazy { jobs.groupBy { it.carId } }
    private val paidOf by lazy { payments.groupBy { it.jobId } }
    private val docsOf by lazy { docs.filter { it.jobId.isNotEmpty() }.groupBy { it.jobId } }
    private val creditOf by lazy { docs.filter { it.kind == DocKind.CREDIT }.groupBy { it.ref } }
    private val stockOf by lazy { moves.groupBy { it.partId }.mapValues { (_, m) -> m.sumOf { it.qty } } }

    fun client(id: String) = clientOf[id] ?: no("Questo cliente non esiste più.", "This customer no longer exists.")
    fun car(id: String) = carOf[id] ?: no("Questa auto non esiste più.", "This car no longer exists.")
    fun job(id: String) = jobOf[id] ?: no("Questo lavoro non esiste più.", "This job no longer exists.")
    fun doc(id: String) = docs.firstOrNull { it.id == id } ?: no("Questo documento non esiste più.", "This document no longer exists.")
    fun part(id: String) = parts.firstOrNull { it.id == id } ?: no("Questo ricambio non esiste più.", "This part no longer exists.")
    fun owner(car: Car) = client(car.clientId)
    fun owner(job: Job) = owner(car(job.carId))
    fun carsOf(client: String) = carsOf[client].orEmpty()
    fun jobsOf(car: String) = jobsOf[car].orEmpty().sortedByDescending { it.readyOn.ifEmpty { it.starts } }
    fun jobsOfClient(client: String) = carsOf(client).flatMap { jobsOf(it.id) }.sortedByDescending { it.starts }
    fun paymentsOf(job: String) = paidOf[job].orEmpty()
    fun docsOf(job: String) = docsOf[job].orEmpty()
    fun messagesOf(client: String) = messages.filter { it.clientId == client }.sortedByDescending { it.at }
    fun stock(part: String) = stockOf[part] ?: 0L
    fun mechanic(id: String) = settings.mechanics.firstOrNull { it.id == id }?.name.orEmpty()

    // ---- customers and cars ----

    /** Other customers who are probably the same person: the same number, or the same name. */
    fun twins(c: Client): List<Client> {
        val number = c.phone.filter(Char::isDigit).takeLast(9); val name = Texts.fold(c.name.trim())
        return clients.filter { it.id != c.id && (number.length >= 7 && it.phone.filter(Char::isDigit).takeLast(9) == number || name.isNotEmpty() && Texts.fold(it.name) == name) }
    }

    /** [sure]: the workshop has seen that a similar customer exists. */
    fun saveClient(client: Client, today: LocalDate, sure: Boolean = false): Garage {
        val before = clientOf[client.id]
        val phone = client.phone.filter { it !in " -/.()" }.let { if (it.startsWith("00")) "+" + it.drop(2) else it }
        fun since(yes: Boolean, had: Boolean?, on: String?) = if (!yes) "" else if (had == true && before?.phone == phone) on.orEmpty() else "$today"
        val c = client.copy(name = client.name.trim(), phone = phone, email = client.email.trim(), address = client.address.trim(), taxId = client.taxId.trim().uppercase(), vatId = vatNumber(client.vatId), note = client.note.trim(),
            consentOn = since(client.consent, before?.consent, before?.consentOn), marketingOn = since(client.marketing, before?.marketing, before?.marketingOn), since = before?.since ?: "$today")
        if (c.name.isEmpty()) no("Scrivi il nome del cliente.", "Enter the customer's name.")
        if (phone.isNotEmpty() && !phone.matches(PHONE) && phone != before?.phone) no("Scrivi il telefono con + e prefisso, per esempio +39 333 1234567.", "Enter the phone number with + and the country code, such as +39 333 1234567.")
        if ((c.consent || c.marketing) && phone.isEmpty()) no("Per i messaggi WhatsApp serve il telefono.", "WhatsApp messages need a phone number.")
        if (c.email.isNotEmpty() && !c.email.matches(EMAIL)) no("Controlla l'indirizzo email.", "Check the email address.")
        if (c.taxId.isNotEmpty() && !c.taxId.matches(TAX_ID) && c.taxId != before?.taxId) no("Il Codice Fiscale ha 16 caratteri, oppure 11 cifre per le aziende.", "The Codice Fiscale has 16 characters, or 11 digits for companies.")
        if (!sure) twins(c).firstOrNull()?.let { if (before == null || before.phone != c.phone || before.name != c.name) no("Esiste già ${it.name}${if (it.phone.isEmpty()) "" else " (${it.phone})"}. Tocca di nuovo Salva se è un'altra persona.", "${it.name}${if (it.phone.isEmpty()) "" else " (${it.phone})"} already exists. Tap Save again if this is another person.") }
        return copy(clients = clients.put(c) { it.id })
    }

    fun saveCar(car: Car, today: LocalDate): Garage {
        client(car.clientId)
        val before = carOf[car.id]
        val a = car.copy(plate = Texts.plate(car.plate), brand = car.brand.trim(), model = car.model.trim(), vin = car.vin.trim().uppercase().filter(Char::isLetterOrDigit), fuel = car.fuel.trim(), note = car.note.trim(), dues = car.dues.filterValues { !it.empty })
        if (a.plate.isEmpty()) no("Scrivi la targa.", "Enter the number plate.")
        if (a.km !in 0..MOST_KM) no("Controlla i chilometri.", "Check the kilometres.")
        if (a.year != 0 && a.year !in 1900..today.year + 1) no("Controlla l'anno.", "Check the year.")
        if (a.vin.isNotEmpty() && !a.vin.matches(VIN) && a.vin != before?.vin) no("Il telaio (VIN) ha 17 caratteri, senza I, O e Q.", "The VIN has 17 characters, without I, O and Q.")
        (a.dues.values.map { it.date } + a.registered).forEach { if (it.isNotEmpty() && Texts.date(it) == null) no("Controlla la data.", "Check the date.") }
        cars.firstOrNull { it.plate == a.plate && it.id != a.id }?.let { no("La targa ${a.plate} è già salvata per ${owner(it).name}.", "The plate ${a.plate} is already saved for ${owner(it).name}.") }
        if (a.vin.isNotEmpty()) cars.firstOrNull { it.vin == a.vin && it.id != a.id }?.let { no("Questo telaio è già salvato per ${it.plate}.", "This VIN is already saved for ${it.plate}.") }
        return copy(cars = cars.put(a.logKm(before?.km ?: 0, today)) { it.id })
    }

    private fun Car.logKm(before: Long, on: LocalDate) = if (km == 0L || km == before) this else copy(kmLog = (kmLog.filter { it.on != "$on" } + KmEntry("$on", km)).takeLast(60))

    private fun Car.records() = jobsOf(id).any { j -> paymentsOf(j.id).isNotEmpty() || docsOf(j.id).isNotEmpty() } || docs.any { it.carId == id }

    /** Payments and issued documents have to be kept, so such a customer can only be made anonymous with [forget]. */
    fun deleteCar(id: String): Garage {
        if (car(id).records()) no("Quest'auto ha pagamenti o documenti, che vanno conservati. Puoi rendere anonimo il cliente dalla sua scheda.", "This car has payments or documents that must be kept. You can make the customer anonymous on their page.")
        val gone = jobsOf(id).map { it.id }.toSet()
        return copy(cars = cars.filter { it.id != id }, jobs = jobs.filter { it.carId != id }, waiting = waiting.filter { it.carId != id }, moves = moves.filter { it.ref.isEmpty() || it.ref !in gone }, messages = messages.map { if (it.carId == id) it.copy(carId = "", jobId = "") else it })
    }

    fun deleteClient(id: String): Garage = carsOf(client(id).id).fold(this) { g, a -> g.deleteCar(a.id) }.let { g -> g.copy(clients = g.clients.filter { it.id != id }, messages = g.messages.filter { it.clientId != id }) }

    /** Removes everything personal and keeps the amounts. Issued documents keep their text, because the law asks for them. */
    fun forget(id: String): Garage {
        val cs = carsOf(client(id).id).map { it.id }.toSet()
        if (jobs.any { it.carId in cs && (it.stage == Stage.BOOKED || it.stage.inside || due(it) > 0) }) no("Ci sono lavori aperti o importi da incassare.", "There are open jobs or unpaid amounts.")
        return copy(clients = clients.map { if (it.id == id) Client(id, "Cliente rimosso") else it }, messages = messages.filter { it.clientId != id }, waiting = waiting.filter { it.carId !in cs },
            cars = cars.map { if (it.id in cs) Car(it.id, id, "X" + it.id.filter(Char::isLetterOrDigit).take(6).uppercase(), it.brand, it.model, it.year, fuel = it.fuel) else it },
            jobs = jobs.map { if (it.carId in cs) it.copy(issue = "", diagnosis = "", mechanicNote = "", before = emptyList(), after = emptyList(), signature = "", approval = it.approval?.copy(by = "")) else it })
    }

    fun find(words: String): List<Client> {
        val w = Texts.fold(words.trim()); val code = Texts.plate(words)
        return clients.filter { c -> w.isEmpty() || Texts.fold(c.name).contains(w) || c.email.contains(w, true) || code.length > 2 && c.phone.contains(code) || carsOf(c.id).any { a -> Texts.fold(a.name).contains(w) || code.length > 1 && (a.plate.contains(code) || a.vin.contains(code)) } }.sortedBy { Texts.fold(it.name) }
    }

    fun tell(carId: String, work: Work, yes: Boolean): Garage = car(carId).let { a -> copy(cars = cars.put(a.withDue(work, a.due(work).let { it.copy(told = if (yes) it.key else "") })) { it.id }) }

    // ---- calendar ----

    /** Opening and closing time, or null on a closed day. */
    fun hours(day: LocalDate): Pair<LocalTime, LocalTime>? = hours(settings.hours.getOrNull(day.dayOfWeek.value - 1).orEmpty())
    fun capacity(day: LocalDate): Capacity {
        val h = hours(day)?.let { (a, b) -> (b.toSecondOfDay() - a.toSecondOfDay()) / 60 } ?: 0
        return Capacity(h * settings.bays, jobsOn(day).filter { !it.stage.done }.sumOf { it.minutes })
    }
    fun jobsOn(day: LocalDate) = jobs.filter { it.day == "$day" && it.stage != Stage.CANCELLED }.sortedBy { it.starts }

    private fun clash(job: Job): Refused? {
        val from = job.from; val until = job.until
        val others = jobs.filter { it.id != job.id && it.stage < Stage.READY && it.from < until && from < it.until }
        if (others.any { it.carId == job.carId }) return Refused("Questa auto ha già un appuntamento in quell'orario.", "This car already has an appointment at that time.")
        if (job.mechanic.isNotEmpty() && others.any { it.mechanic == job.mechanic }) return Refused("${mechanic(job.mechanic)} è già occupato in quell'orario.", "${mechanic(job.mechanic)} is already busy at that time.")
        // With several bays, what matters is how many cars are there at the same moment.
        val most = (others.map { it.from } + from).filter { it >= from }.maxOf { moment -> others.count { it.from <= moment && moment < it.until } }
        return if (most >= settings.bays) Refused("Orario occupato. Scegli un altro orario.", "This time is taken. Choose another one.") else null
    }

    /** The next free times within the opening hours. */
    fun slots(carId: String, minutes: Int, mechanic: String, now: LocalDateTime, count: Int = 4): List<LocalDateTime> {
        val found = mutableListOf<LocalDateTime>()
        for (d in 0L..60L) {
            val day = now.toLocalDate().plusDays(d); val (open, close) = hours(day) ?: continue
            var at = day.atTime(open)
            while (!at.plusMinutes(minutes.toLong()).isAfter(day.atTime(close))) {
                if (at > now && clash(Job("", carId, Work.REPAIR, "$at", minutes, mechanic = mechanic)) == null) { found += at; if (found.size == count) return found; if (found.count { it.toLocalDate() == day } == 2) break }
                at = at.plusMinutes(30)
            }
        }
        return found
    }

    /** Saves a new appointment or moves one. An urgent one may ignore the opening hours and the number of bays. */
    fun book(job: Job, now: LocalDateTime): Garage {
        car(job.carId)
        val before = jobOf[job.id]
        if (before != null && before.stage != Stage.BOOKED) no("L'auto è già in officina. L'appuntamento non si può più spostare.", "The car is already in the workshop. The appointment can no longer be moved.")
        val from = try { job.from } catch (e: DateTimeParseException) { no("Scegli data e ora.", "Choose a date and time.") }
        if (from <= now && !(job.urgent && from.toLocalDate() == now.toLocalDate())) no("Scegli un orario futuro.", "Choose a future time.")
        if (job.minutes !in 15..600) no("La durata va da 15 a 600 minuti.", "The duration can be 15 to 600 minutes.")
        val j = job.copy(starts = from.withSecond(0).withNano(0).toString(), issue = job.issue.trim(), stage = Stage.BOOKED, reminded = if (before?.starts == job.starts) job.reminded else "")
        if (!j.urgent) {
            val h = hours(from.toLocalDate()) ?: no("L'officina è chiusa quel giorno.", "The workshop is closed on that day.")
            if (from.toLocalTime() < h.first || j.until > from.toLocalDate().atTime(h.second)) no("Fuori orario: quel giorno siete aperti ${h.first}–${h.second}.", "Outside the opening hours: on that day you are open ${h.first}–${h.second}.")
            clash(j)?.let { throw it }
        }
        if (j.work.hasDue && jobs.any { it.id != j.id && it.stage == Stage.BOOKED && it.carId == j.carId && it.work == j.work }) no("C'è già un appuntamento: ${j.work.it.lowercase()}.", "There is already an appointment: ${j.work.en.lowercase()}.")
        return copy(jobs = jobs.put(j) { it.id }, waiting = waiting.filter { !(it.carId == j.carId && it.work == j.work) })
    }

    fun cancel(id: String, now: LocalDateTime): Garage {
        val j = job(id)
        if (j.stage >= Stage.READY) no("Questo lavoro è già chiuso.", "This job is already closed.")
        if (paidSum(id) != 0L) no("Ci sono acconti registrati. Prima registra il rimborso.", "Deposits were recorded. Record the refund first.")
        if (activeInvoice(id) != null) no("Esiste un pro forma. Prima emetti la nota di credito.", "There is a pro forma. Issue the credit note first.")
        return copy(jobs = jobs.put(j.copy(stage = Stage.CANCELLED)) { it.id }).stockFor(id, now)
    }

    fun wait(w: Waiting): Garage { car(w.carId); return copy(waiting = waiting.put(w.copy(note = w.note.trim())) { it.id }) }
    fun unwait(id: String) = copy(waiting = waiting.filter { it.id != id })
    fun waitingInOrder() = waiting.sortedWith(compareBy({ !it.urgent }, { it.since }))

    // ---- job cards ----

    /** A car that is here now, without an appointment. */
    fun walkIn(job: Job, now: LocalDateTime): Garage { car(job.carId); return copy(jobs = jobs + job.copy(starts = now.withSecond(0).withNano(0).toString(), stage = Stage.ARRIVED, issue = job.issue.trim())) }

    /** Texts, photos and lines of a job. Lines are fixed while a pro forma is valid. */
    fun saveJob(job: Job, now: LocalDateTime): Garage {
        val before = job(job.id)
        if (before.stage == Stage.CANCELLED) no("Questo lavoro è annullato.", "This job is cancelled.")
        val changed = before.lines != job.lines || before.discount != job.discount
        if (changed && activeInvoice(job.id) != null) no("Il pro forma è già emesso. Prima emetti la nota di credito.", "The pro forma is already issued. Issue the credit note first.")
        checkLines(job.lines, job.discount)
        if (job.km !in 0..MOST_KM) no("Controlla i chilometri.", "Check the kilometres.")
        // An approval counts for the amount that the customer agreed to, not for more.
        val approval = before.approval?.takeIf { !changed || Money.totals(job.lines, job.discount).gross <= it.cents }
        val j = job.copy(stage = before.stage, starts = before.starts, approval = approval, issue = job.issue.trim(), diagnosis = job.diagnosis.trim(), mechanicNote = job.mechanicNote.trim())
        return copy(jobs = jobs.put(j) { it.id }).stockFor(job.id, now).settle(job.id)
    }

    private fun checkLines(lines: List<Line>, discount: Int) {
        if (discount !in 0..10_000) no("Lo sconto va da 0 a 100%.", "The discount can be 0 to 100%.")
        lines.forEach { l ->
            if (l.text.isBlank()) no("Ogni riga ha bisogno di una descrizione.", "Every line needs a description.")
            if (l.qty <= 0 || l.price < 0 || l.cost < 0) no("Controlla quantità e prezzo: ${l.text}", "Check quantity and price: ${l.text}")
            if (l.vat != Line.NO_VAT && l.vat !in 0..3_000) no("Controlla l'aliquota IVA.", "Check the IVA rate.")
            if (l.partId.isNotEmpty()) part(l.partId)
        }
    }

    fun approve(id: String, by: String, how: String, now: LocalDateTime): Garage {
        val j = job(id)
        if (!j.stage.inside && j.stage != Stage.BOOKED) no("Questo lavoro è già chiuso.", "This job is already closed.")
        if (by.isBlank()) no("Scrivi chi ha approvato.", "Enter who approved.")
        return copy(jobs = jobs.put(j.copy(approval = Approval(now.withNano(0).toString(), by.trim(), how.trim(), total(j).gross))) { it.id })
    }

    /** One step or several steps forward, or one step back while the car is in the workshop. */
    fun move(id: String, to: Stage, now: LocalDateTime): Garage {
        val j = job(id)
        if (j.stage == Stage.CANCELLED) no("Questo lavoro è annullato.", "This job is cancelled.")
        if (to == Stage.PAID || to == Stage.CANCELLED || to == Stage.BOOKED || to == j.stage) no("Questo passaggio non è possibile.", "This step is not possible.")
        if (to < j.stage && (j.stage >= Stage.DELIVERED || to.ordinal != j.stage.ordinal - 1)) no("Si può tornare indietro di un solo passo, prima della consegna.", "You can go back one step only, before the collection.")
        if (to > Stage.APPROVAL && j.stage == Stage.APPROVAL && j.approval == null) no("Manca l'approvazione del cliente.", "The customer has not approved yet.")
        val today = "${now.toLocalDate()}"
        val n = j.copy(stage = to, readyOn = if (to < Stage.READY) "" else j.readyOn.ifEmpty { today }, deliveredOn = if (to == Stage.DELIVERED) today else "")
        return copy(jobs = jobs.put(n) { it.id }).stockFor(id, now).settle(id)
    }

    /** The work is finished: kilometres, next due date, and the parts leave the stock. [km] may be null if nobody looked. */
    fun finish(id: String, km: Long?, next: Due, now: LocalDateTime): Garage {
        val j = job(id); val a = car(j.carId); val today = now.toLocalDate()
        if (j.stage >= Stage.READY) no("Questo lavoro è già chiuso.", "This job is already closed.")
        if (km != null && km !in 0..MOST_KM) no("Controlla i chilometri.", "Check the kilometres.")
        if (km != null && km < a.km) no("L'ultima volta erano ${a.km} km. Controlla i chilometri.", "Last time it was ${a.km} km. Check the kilometres.")
        if (j.work.hasDue && next.date.isNotEmpty() && (Texts.date(next.date) ?: no("Controlla la data.", "Check the date.")) <= today) no("La prossima scadenza deve essere futura.", "The next due date must be in the future.")
        val moved = move(id, Stage.READY, now)
        val car = a.copy(km = km ?: a.km).logKm(a.km, today).let { if (j.work.hasDue) it.withDue(j.work, next.copy(told = "")) else it }
        return moved.copy(cars = cars.put(car) { it.id }, jobs = moved.jobs.put(moved.job(id).copy(km = km ?: j.km)) { it.id })
    }

    /** A delivered job without anything left to pay is paid, and the other way round. */
    private fun settle(id: String): Garage {
        val j = job(id); val due = due(j)
        val stage = when { j.stage == Stage.DELIVERED && due <= 0 -> Stage.PAID; j.stage == Stage.PAID && due > 0 -> Stage.DELIVERED; else -> j.stage }
        return if (stage == j.stage) this else copy(jobs = jobs.put(j.copy(stage = stage)) { it.id })
    }

    // ---- money ----

    fun total(j: Job) = Money.totals(j.lines, j.discount)
    fun total(d: Doc) = Money.totals(d.lines, d.discount)
    fun creditsOf(invoice: String) = creditOf[invoice].orEmpty()
    fun left(invoice: Doc) = total(invoice).gross - creditsOf(invoice.id).sumOf { total(it).gross }
    fun activeInvoice(job: String) = docsOf(job).firstOrNull { it.kind == DocKind.INVOICE && left(it) > 0 }
    fun paidSum(job: String) = paymentsOf(job).sumOf { it.cents }
    /** What the customer has to pay in the end. After a full credit note it is nothing, until a new pro forma is issued. */
    fun billed(j: Job): Long {
        val invoices = docsOf(j.id).filter { it.kind == DocKind.INVOICE }
        return if (invoices.isNotEmpty()) invoices.sumOf(::left) else if (j.stage.done) total(j).gross else 0
    }
    /** Still to be paid. Below zero: the customer has paid too much. Deposits of open jobs are not a debt. */
    fun due(j: Job): Long = if (j.stage == Stage.CANCELLED) 0 else billed(j).let { b -> if (b == 0L && !j.stage.done) 0 else b - paidSum(j.id) }
    fun unpaid() = jobs.filter { due(it) > 0 }.sortedBy { it.readyOn.ifEmpty { it.starts } }
    fun balance(client: String) = carsOf(client).sumOf { a -> jobsOf(a.id).sumOf { due(it) } }
    fun payBy(j: Job): LocalDate? = (docsOf(j.id).firstOrNull { it.kind == DocKind.INVOICE && left(it) > 0 }?.until?.let(Texts::date)) ?: Texts.date(j.readyOn)

    private fun next(code: String, year: Int): Pair<Int, Settings> { val key = "$code-$year"; val n = (settings.counters[key] ?: 0) + 1; return n to settings.copy(counters = settings.counters + (key to n)) }

    fun pay(job: String, cents: Long, method: Method, on: LocalDate, note: String = "", id: String = Texts.id()): Garage {
        val j = job(job)
        if (cents == 0L) no("Scrivi un importo.", "Enter an amount.")
        if (j.stage == Stage.CANCELLED && cents > 0) no("Questo lavoro è annullato.", "This job is cancelled.")
        if (payments.any { it.id == id }) no("Questo pagamento è già registrato.", "This payment is already recorded.")
        if (cents < 0 && paidSum(job) + cents < 0) no("Il rimborso è più alto di quanto incassato.", "The refund is higher than the money received.")
        if (cents > 0 && billed(j) > 0 && cents > due(j)) no("Restano da pagare ${Texts.euro(maxOf(0, due(j)))}.", "${Texts.euro(maxOf(0, due(j)), false)} is left to pay.")
        val (n, s) = next("RIC", on.year)
        return copy(payments = payments + Payment(id, job, cents, method, "$on", on.year, n, note.trim()), settings = s).settle(job)
    }

    private fun address(c: Client) = listOf(c.name, c.address, if (c.taxId.isEmpty()) "" else "C.F. ${c.taxId}", if (c.vatId.isEmpty()) "" else "P.IVA ${c.vatId}").filter { it.isNotEmpty() }.joinToString("\n")
    fun company() = settings.let { s -> listOf(s.name, s.address, listOf(s.phone, s.email).filter { it.isNotEmpty() }.joinToString(" • "), listOf(if (s.vatId.isEmpty()) "" else "P.IVA ${s.vatId}", if (s.taxId.isEmpty()) "" else "C.F. ${s.taxId}").filter { it.isNotEmpty() }.joinToString(" • ")).filter { it.isNotEmpty() }.joinToString("\n") }

    private fun issue(d: Doc): Garage {
        val day = Texts.date(d.on)!!
        docs.filter { it.kind == d.kind }.maxOfOrNull { it.on }?.let { if (it > d.on) no("L'ultimo documento è del ${Texts.day(it)}. Controlla la data del telefono.", "The last document is from ${Texts.day(it)}. Check the date of the phone.") }
        checkLines(d.lines, d.discount)
        if (d.lines.isEmpty()) no("Aggiungi almeno una riga.", "Add at least one line.")
        val (n, s) = next(d.kind.code, day.year); val a = car(d.carId)
        return copy(docs = docs + d.copy(year = day.year, seq = n, clientId = a.clientId, customer = address(owner(a)), car = a.title + if (a.km > 0) " • ${a.km} km" else "", company = company()), settings = s)
    }

    fun quote(id: String, carId: String, lines: List<Line>, discount: Int, note: String, today: LocalDate, jobId: String = ""): Garage =
        issue(Doc(id, DocKind.QUOTE, 0, 0, "$today", "", carId, jobId, lines, discount, DocState.OPEN, "${today.plusDays(settings.quoteDays.toLong())}", note = note.trim()))

    fun rejectQuote(id: String): Garage = doc(id).let { d -> if (d.state != DocState.OPEN) no("Questo preventivo è già chiuso.", "This quotation is already closed."); copy(docs = docs.put(d.copy(state = DocState.REJECTED)) { it.id }) }

    /** The quotation becomes the lines of its job, or of a new job that waits for an appointment. */
    fun acceptQuote(id: String, by: String, work: Work, starts: LocalDateTime?, now: LocalDateTime, newJob: String = Texts.id()): Garage {
        val d = doc(id)
        if (d.kind != DocKind.QUOTE || d.state != DocState.OPEN) no("Questo preventivo è già chiuso.", "This quotation is already closed.")
        if (d.until < "${now.toLocalDate()}") no("Il preventivo è scaduto il ${Texts.day(d.until)}. Fanne uno nuovo.", "The quotation expired on ${Texts.day(d.until)}. Make a new one.")
        val approval = Approval(now.withNano(0).toString(), by.ifBlank { client(d.clientId).name }.trim(), d.number, total(d).gross)
        val old = jobOf[d.jobId]
        val g = if (old != null) saveJob(old.copy(lines = d.lines, discount = d.discount, quoteId = id), now) else book(Job(newJob, d.carId, work, "${starts ?: no("Scegli data e ora.", "Choose a date and time.")}", work.minutes.coerceAtLeast(15), issue = d.lines.joinToString(", ") { it.text }.take(200), lines = d.lines, discount = d.discount, quoteId = id), now)
        val target = old?.id ?: newJob
        return g.copy(docs = g.docs.put(d.copy(state = DocState.ACCEPTED, jobId = target)) { it.id }, jobs = g.jobs.put(g.job(target).copy(approval = approval)) { it.id })
    }

    fun invoice(id: String, jobId: String, today: LocalDate): Garage {
        val j = job(jobId)
        if (!j.stage.done) no("Il lavoro non è ancora pronto.", "The job is not ready yet.")
        if (activeInvoice(jobId) != null) no("Il pro forma esiste già.", "The pro forma already exists.")
        if (total(j).gross <= 0) no("Il lavoro non ha importi.", "The job has no amounts.")
        if (j.lines.any { it.vat == Line.NO_VAT }) no("Per questo lavoro l'IVA non è mai stata registrata. Correggi prima le righe.", "The IVA of this job was never recorded. Correct the lines first.")
        if (settings.name.isBlank()) no("Prima inserisci i dati dell'officina nelle impostazioni.", "First enter the workshop details in the settings.")
        return issue(Doc(id, DocKind.INVOICE, 0, 0, "$today", "", j.carId, jobId, j.lines, j.discount, until = "${today.plusDays(settings.payDays.toLong())}", note = settings.invoiceNote)).settle(jobId)
    }

    /** Takes back the whole rest, or the given net amount at one rate. */
    fun credit(id: String, invoiceId: String, reason: String, today: LocalDate, netCents: Long? = null, rate: Int = settings.vat): Garage {
        val d = doc(invoiceId)
        if (d.kind != DocKind.INVOICE || left(d) <= 0) no("Questo documento è già stornato.", "This document is already credited.")
        if (reason.isBlank()) no("Scrivi il motivo.", "Enter the reason.")
        val credits = creditsOf(invoiceId)
        val lines = if (netCents == null && credits.isEmpty()) d.lines else {
            val before = credits.flatMap { c -> total(c).rates.entries }.groupBy({ it.key }, { it.value.first })
            val open = total(d).rates.mapValues { (r, v) -> v.first - before[r].orEmpty().sum() }.filterValues { it > 0 }
            if (netCents == null) open.map { (r, n) -> Line(reason.trim(), price = n * 100, vat = r) }
            else { if (netCents <= 0 || netCents > (open[rate] ?: 0)) no("A questa aliquota si possono stornare al massimo ${Texts.euro(open[rate] ?: 0)}.", "At this rate at most ${Texts.euro(open[rate] ?: 0, false)} can be credited."); listOf(Line(reason.trim(), price = netCents * 100, vat = rate)) }
        }
        val discount = if (netCents == null && credits.isEmpty()) d.discount else 0
        return issue(Doc(id, DocKind.CREDIT, 0, 0, "$today", "", d.carId, d.jobId, lines, discount, note = reason.trim(), ref = invoiceId)).settle(d.jobId)
    }

    /** The number of the real e-invoice, which another program sends to the SdI. */
    fun official(id: String, number: String) = copy(docs = docs.put(doc(id).copy(official = number.trim())) { it.id })
    fun sentDoc(id: String) = copy(docs = docs.put(doc(id).copy(sent = true)) { it.id })

    fun spend(e: Expense): Garage {
        if (e.cents <= 0) no("Scrivi un importo.", "Enter an amount.")
        if (e.vat < 0 || e.vat > e.cents) no("Controlla l'IVA.", "Check the IVA.")
        if (Texts.date(e.on) == null || e.paidOn.isNotEmpty() && Texts.date(e.paidOn) == null) no("Controlla la data.", "Check the date.")
        return copy(expenses = expenses.put(e.copy(text = e.text.trim())) { it.id })
    }
    fun unspend(id: String) = copy(expenses = expenses.filter { it.id != id })

    /** Money received. [period] is the beginning of a date: "2027", "2027-01", or empty for everything. */
    fun income(period: String = "") = payments.filter { it.on.startsWith(period) }.sumOf { it.cents }
    fun spent(period: String = "") = expenses.filter { it.paidOn.isNotEmpty() && it.paidOn.startsWith(period) }.sumOf { it.cents }
    fun toPay() = expenses.filter { it.paidOn.isEmpty() }.sumOf { it.cents }
    fun net(j: Job): Long { val inv = docsOf(j.id).filter { it.kind == DocKind.INVOICE }; return if (inv.isEmpty()) total(j).net else inv.sumOf { d -> total(d).net - creditsOf(d.id).sumOf { total(it).net } } }
    fun finished(period: String) = jobs.filter { it.stage.done && it.readyOn.startsWith(period) }
    /** Parts count when they are used, so orders for the stock are not counted a second time. */
    fun result(period: String) = finished(period).let { js -> Result(js.sumOf(::net), js.sumOf { j -> j.lines.filter { it.part }.sumOf(Money::cost) }, expenses.filter { it.on.startsWith(period) && it.kind != Spend.PARTS }.sumOf { it.cents - it.vat }) }
    fun services(period: String): List<Triple<Work, Int, Long>> = finished(period).groupBy { it.work }.map { (w, js) -> Triple(w, js.size, js.sumOf { j -> net(j) - j.lines.filter { it.part }.sumOf(Money::cost) }) }.sortedByDescending { it.third }
    fun months(until: YearMonth, count: Int = 12) = (count - 1 downTo 0).map { until.minusMonths(it.toLong()) }.map { MonthSum(it, income("$it"), spent("$it")) }

    // ---- parts ----

    fun savePart(p: Part, start: Long?, at: LocalDateTime): Garage {
        val n = p.copy(name = p.name.trim(), code = p.code.trim(), shelf = p.shelf.trim())
        if (n.name.isEmpty()) no("Scrivi il nome del ricambio.", "Enter the name of the part.")
        if (n.code.isNotEmpty()) parts.firstOrNull { it.code == n.code && it.id != n.id }?.let { no("Il codice è già usato per ${it.name}.", "The code is already used for ${it.name}.") }
        val g = copy(parts = parts.put(n) { it.id })
        return if (start == null || start == 0L || moves.any { it.partId == n.id }) g else g.copy(moves = moves + Move(Texts.id(), n.id, start, stamp(at), Why.START))
    }
    fun deletePart(id: String): Garage {
        if (jobs.any { j -> j.lines.any { it.partId == id } } || orders.any { o -> o.lines.any { it.partId == id } }) no("Il ricambio è usato in lavori o ordini.", "The part is used in jobs or orders.")
        return copy(parts = parts.filter { it.id != id }, moves = moves.filter { it.partId != id })
    }
    /** What is really on the shelf. The difference stays in the history with its reason. */
    fun count(part: String, really: Long, reason: String, at: LocalDateTime): Garage {
        part(part); if (really < 0) no("Controlla la quantità.", "Check the quantity.")
        if (reason.isBlank()) no("Scrivi il motivo.", "Enter the reason.")
        val diff = really - stock(part)
        return if (diff == 0L) this else copy(moves = moves + Move(Texts.id(), part, diff, stamp(at), Why.CORRECTION, note = reason.trim()))
    }
    fun low() = parts.filter { it.least > 0 && stock(it.id) <= it.least }.sortedBy { it.name }

    /** Books exactly the difference between what a job uses and what it already took. Safe to repeat. */
    private fun stockFor(job: String, at: LocalDateTime): Garage {
        val j = job(job)
        val used = if (j.stage.done) j.lines.filter { it.partId.isNotEmpty() }.groupBy { it.partId }.mapValues { (_, l) -> l.sumOf { it.qty } } else emptyMap()
        val taken = moves.filter { it.why == Why.JOB && it.ref == job }.groupBy { it.partId }.mapValues { (_, m) -> -m.sumOf { it.qty } }
        val new = (used.keys + taken.keys).mapNotNull { p -> ((taken[p] ?: 0) - (used[p] ?: 0)).takeIf { it != 0L }?.let { Move(Texts.id(), p, it, stamp(at), Why.JOB, job) } }
        return if (new.isEmpty()) this else copy(moves = moves + new)
    }

    fun saveSupplier(s: Supplier): Garage { if (s.name.isBlank()) no("Scrivi il nome del fornitore.", "Enter the supplier's name."); return copy(suppliers = suppliers.put(s.copy(name = s.name.trim())) { it.id }) }

    fun order(id: String, supplier: String, lines: List<OrderLine>, today: LocalDate): Garage {
        if (suppliers.none { it.id == supplier }) no("Scegli un fornitore.", "Choose a supplier.")
        if (lines.isEmpty() || lines.any { it.qty <= 0 || it.cost < 0 }) no("Aggiungi almeno un ricambio con la quantità.", "Add at least one part with its quantity.")
        lines.forEach { part(it.partId) }
        val old = orders.firstOrNull { it.id == id }
        if (old != null && old.state != OrderState.DRAFT) no("L'ordine è già inviato.", "The order was already sent.")
        if (old != null) return copy(orders = orders.put(old.copy(supplierId = supplier, lines = lines)) { it.id })
        val (n, s) = next("ORD", today.year)
        return copy(orders = orders + Order(id, today.year, n, supplier, lines, on = "$today"), settings = s)
    }
    fun orderState(id: String, to: OrderState): Garage {
        val o = orders.firstOrNull { it.id == id } ?: no("Questo ordine non esiste più.", "This order no longer exists.")
        if (o.state == OrderState.RECEIVED || o.state == OrderState.CANCELLED || to == OrderState.RECEIVED) no("Questo passaggio non è possibile.", "This step is not possible.")
        return copy(orders = orders.put(o.copy(state = to)) { it.id })
    }
    /** The parts are there: stock up, purchase price updated, and a supplier cost that still has to be paid. */
    fun receive(id: String, at: LocalDateTime, vat: Int = 2_200): Garage {
        val o = orders.firstOrNull { it.id == id } ?: no("Questo ordine non esiste più.", "This order no longer exists.")
        if (o.state == OrderState.RECEIVED || o.state == OrderState.CANCELLED) no("Questo ordine è già chiuso.", "This order is already closed.")
        val t = Money.totals(o.lines.map { Line("x", it.qty, it.cost, vat) }); val today = "${at.toLocalDate()}"
        val g = copy(orders = orders.put(o.copy(state = OrderState.RECEIVED, receivedOn = today)) { it.id }, moves = moves + o.lines.map { Move(Texts.id(), it.partId, it.qty, stamp(at), Why.ORDER, id) },
            parts = parts.map { p -> o.lines.lastOrNull { it.partId == p.id && it.cost > 0 }?.let { p.copy(buy = it.cost) } ?: p })
        return if (t.gross == 0L) g else g.spend(Expense(Texts.id(), today, t.gross, t.vat, Spend.PARTS, o.number, o.supplierId, orderId = id))
    }

    // ---- messages and settings ----

    fun log(m: Message): Garage { client(m.clientId); return copy(messages = messages.put(m) { it.id }) }
    fun reminded(job: String) = job(job).let { j -> copy(jobs = jobs.put(j.copy(reminded = j.starts)) { it.id }) }

    fun configure(s: Settings): Garage {
        if (s.bays !in 1..20) no("I posti di lavoro sono da 1 a 20.", "Work bays can be 1 to 20.")
        if (s.hours.size != 7 || s.hours.any { it.isNotEmpty() && hours(it) == null }) no("Controlla gli orari, per esempio 08:30-18:30.", "Check the opening hours, such as 08:30-18:30.")
        if (!settings.demo && s.vatId.isNotEmpty() && !validVat(vatNumber(s.vatId))) no("La Partita IVA non è valida: controlla le 11 cifre.", "The Partita IVA is not valid: check the 11 digits.")
        if (s.taxId.isNotEmpty() && !s.taxId.trim().uppercase().matches(TAX_ID)) no("Il Codice Fiscale ha 16 caratteri, oppure 11 cifre per le aziende.", "The Codice Fiscale has 16 characters, or 11 digits for companies.")
        if (s.iban.isNotEmpty() && !validIban(s.iban)) no("L'IBAN non è valido.", "The IBAN is not valid.")
        if (s.email.isNotEmpty() && !s.email.trim().matches(EMAIL)) no("Controlla l'indirizzo email.", "Check the email address.")
        if (s.review.isNotEmpty() && !s.review.startsWith("https://")) no("Il link per le recensioni inizia con https://", "The review link starts with https://")
        if (s.vat !in 0..3_000 || s.rate < 0 || s.quoteDays !in 1..365 || s.payDays !in 0..365) no("Controlla IVA, tariffa e giorni.", "Check IVA, rate and days.")
        if (s.mechanics.any { it.name.isBlank() }) no("Ogni meccanico ha bisogno di un nome.", "Every mechanic needs a name.")
        s.templates.forEach { (k, v) -> Templates.unknown(v)?.let { no("Segnaposto sconosciuto in $k: $it", "Unknown placeholder in $k: $it") } }
        return copy(settings = s.copy(name = s.name.trim(), address = s.address.trim(), vatId = vatNumber(s.vatId), taxId = s.taxId.trim().uppercase(), iban = s.iban.filter { !it.isWhitespace() }.uppercase(), email = s.email.trim(), counters = settings.counters, demo = settings.demo))
    }

    // ---- reminders ----

    fun reminders(today: LocalDate): List<Reminder> = cars.flatMap { a ->
        a.dues.map { (w, d) ->
            val date = Texts.date(d.date); val c = owner(a)
            val late = date != null && date < today || d.km > 0 && a.km >= d.km
            val soon = date != null && date <= today.plusDays(SOON_DAYS) || d.km > 0 && a.km >= d.km - SOON_KM
            Reminder(c, a, w, d, when {
                jobsOf[a.id].orEmpty().any { it.work == w && (it.stage == Stage.BOOKED || it.stage.inside) } -> ReminderState.BOOKED
                !late && !soon -> ReminderState.LATER
                !c.consent -> ReminderState.NO_CONSENT
                a.told(w) -> ReminderState.WAITING
                late -> ReminderState.OVERDUE
                else -> ReminderState.SOON
            })
        }
    }.sortedBy { it.due.date.ifEmpty { "0" } }

    /** Overdue work whatever the consent says: what the dashboard counts. */
    fun overdue(today: LocalDate) = reminders(today).filter { r -> r.state != ReminderState.BOOKED && r.state != ReminderState.LATER && (Texts.date(r.due.date)?.let { it < today } == true || r.due.km > 0 && r.car.km >= r.due.km) }
    fun upcoming(today: LocalDate) = reminders(today).filter { it.state != ReminderState.BOOKED && it.state != ReminderState.LATER } - overdue(today).toSet()
    fun toRemind(now: LocalDateTime) = jobs.filter { it.stage == Stage.BOOKED && it.from > now && it.day <= "${now.toLocalDate().plusDays(1)}" && it.reminded != it.starts }.sortedBy { it.starts }
    fun pendingReplies(today: LocalDate) = docs.count { it.kind == DocKind.QUOTE && it.state == DocState.OPEN && it.until >= "$today" } + reminders(today).count { it.state == ReminderState.WAITING } + jobs.count { it.stage == Stage.APPROVAL }
    fun returning() = clients.count { c -> carsOf(c.id).sumOf { a -> jobsOf[a.id].orEmpty().count { it.stage.done } } > 1 }
    fun lastVisit(client: String) = jobsOfClient(client).filter { it.stage.done }.maxOfOrNull { it.readyOn }

    /** What the phone should point out. Keys contain no names. */
    fun notices(now: LocalDateTime): List<String> {
        val today = now.toLocalDate()
        return reminders(today).filter { it.state == ReminderState.OVERDUE || it.state == ReminderState.SOON }.map { "${it.car.id}|${it.work}|${it.due.key}" } +
            jobs.filter { it.stage == Stage.BOOKED && it.day == "$today" }.map { "${it.id}|${it.starts}" } + toRemind(now).map { "remind|${it.id}|${it.starts}" } +
            low().map { "low|${it.id}" } + unpaid().filter { j -> payBy(j)?.let { it < today } == true }.map { "unpaid|${it.id}" }
    }

    /** For data that comes from a file: every connection must exist and every value must be readable. */
    fun checked(): Garage {
        fun need(good: Boolean) { if (!good) Store.damaged() }
        need(settings.bays in 1..20 && settings.hours.size == 7)
        Store.KINDS.forEach { it.check(this, ::need) }
        need(cars.map { it.plate }.let { it.size == it.toSet().size }); need(docs.map { it.number }.let { it.size == it.toSet().size })
        clients.forEach { need(it.name.isNotBlank()) }
        cars.forEach { a -> need(a.plate.isNotEmpty() && a.km >= 0); a.dues.values.forEach { need(it.date.isEmpty() || Texts.date(it.date) != null) } }
        jobs.forEach { j -> need(runCatching { j.until }.isSuccess && j.stage.done == (Texts.date(j.readyOn) != null)); j.lines.forEach { l -> need(l.partId.isEmpty() || parts.any { it.id == l.partId }) } }
        docs.forEach { d -> need(Texts.date(d.on) != null && (d.kind != DocKind.CREDIT || docs.any { it.id == d.ref })) }
        payments.forEach { need(Texts.date(it.on) != null) }
        return this
    }
    private fun <T> Kind<T>.check(g: Garage, need: (Boolean) -> Unit) {
        val ids = of(g).map(id); need(ids.size == ids.toSet().size)
        if (parent != null) { val p = Store.KINDS.first { it.table == parentTable }.ids(g); of(g).forEach { need(parent.invoke(it) in p) } }
    }
    private fun <T> Kind<T>.ids(g: Garage): Set<String> = of(g).map(id).toSet()

    companion object {
        const val SOON_DAYS = 31L
        const val SOON_KM = 1_000L
        const val MOST_KM = 2_000_000L
        private val PHONE = Regex("[+][0-9]{7,15}")
        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}")
        private val TAX_ID = Regex("[A-Z]{6}[0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{3}[A-Z]|[0-9]{11}")
        private val VIN = Regex("[A-HJ-NPR-Z0-9]{17}")
        private fun stamp(at: LocalDateTime) = at.withNano(0).toString()
        private fun <T> List<T>.put(item: T, id: (T) -> String): List<T> = if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item

        fun hours(text: String): Pair<LocalTime, LocalTime>? = try { text.split('-').takeIf { it.size == 2 }?.let { LocalTime.parse(it[0].trim()) to LocalTime.parse(it[1].trim()) }?.takeIf { it.first < it.second } } catch (e: DateTimeParseException) { null }
        fun vatNumber(text: String) = text.uppercase().filter(Char::isLetterOrDigit).removePrefix("IT")
        /** The check digit of a Partita IVA. */
        fun validVat(n: String): Boolean = n.length == 11 && n.all(Char::isDigit) && n.any { it != '0' } && n.mapIndexed { i, c -> (c - '0').let { d -> if (i % 2 == 0) d else (d * 2).let { if (it > 9) it - 9 else it } } }.sum() % 10 == 0
        fun validIban(text: String): Boolean {
            val t = text.filter { !it.isWhitespace() }.uppercase()
            if (!t.matches(Regex("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}")) || t.startsWith("IT") && t.length != 27) return false
            return (t.drop(4) + t.take(4)).map { if (it.isDigit()) "$it" else "${it - 'A' + 10}" }.joinToString("").toBigInteger().mod(97.toBigInteger()).toInt() == 1
        }
        /** The inspection is valid until the end of its month. */
        fun next(work: Work, today: LocalDate): String = work.months?.let { m -> today.plusMonths(m).let { if (work == Work.INSPECTION) it.withDayOfMonth(it.lengthOfMonth()) else it }.toString() }.orEmpty()
    }
}
