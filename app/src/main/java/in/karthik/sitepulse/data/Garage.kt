package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

/** Work in the garage. [months] is the usual time until the same work is due again. It is a suggestion that the garage can change. */
enum class GarageWork(val it: String, val en: String, val months: Long?) {
    SERVICE("Tagliando", "Service", 12), INSPECTION("Revisione", "Inspection", 24), REPAIR("Riparazione", "Repair", null)
}

enum class VisitStatus { BOOKED, DONE, CANCELLED }

/** Safe to show, in both languages of the garage page. */
class GarageRefused(val it: String, val en: String) : Exception(en)

data class GarageClient(val id: String, val name: String, val phone: String = "", val consent: Boolean = false, val consentOn: String = "", val note: String = "")

/** [inspectionTold] and [serviceTold] name the due date that the customer was told about. A new date needs a new message. */
data class GarageCar(
    val id: String, val clientId: String, val plate: String, val model: String = "", val km: Long = 0,
    val inspectionDue: String = "", val serviceDue: String = "", val inspectionTold: String = "", val serviceTold: String = "",
) {
    fun due(work: GarageWork) = when (work) { GarageWork.INSPECTION -> inspectionDue; GarageWork.SERVICE -> serviceDue; else -> "" }
    fun told(work: GarageWork) = due(work).isNotEmpty() && due(work) == when (work) { GarageWork.INSPECTION -> inspectionTold; GarageWork.SERVICE -> serviceTold; else -> "" }
    fun withDue(work: GarageWork, date: String) = when (work) { GarageWork.INSPECTION -> copy(inspectionDue = date); GarageWork.SERVICE -> copy(serviceDue = date); else -> this }
    fun withTold(work: GarageWork, yes: Boolean) = when (work) { GarageWork.INSPECTION -> copy(inspectionTold = if (yes) inspectionDue else ""); GarageWork.SERVICE -> copy(serviceTold = if (yes) serviceDue else ""); else -> this }
}

/** [paid] in cents. [starts] is local time such as 2027-01-04T10:00. */
data class GarageVisit(
    val id: String, val carId: String, val work: GarageWork, val starts: String, val minutes: Int = 60, val note: String = "",
    val status: VisitStatus = VisitStatus.BOOKED, val km: Long = 0, val paid: Long = 0, val doneOn: String = "",
) {
    val from: LocalDateTime get() = LocalDateTime.parse(starts)
    val until: LocalDateTime get() = from.plusMinutes(minutes.toLong())
}

enum class ReminderState { OVERDUE, SOON, WAITING, NO_CONSENT, BOOKED, LATER }
data class GarageReminder(val client: GarageClient, val car: GarageCar, val work: GarageWork, val due: LocalDate, val state: ReminderState)

/** Everything the garage has. Each change gives a new, checked state, and the database stores the difference in one step. */
data class Garage(val clients: List<GarageClient> = emptyList(), val cars: List<GarageCar> = emptyList(), val visits: List<GarageVisit> = emptyList(), val bays: Int = 1) {
    fun client(id: String) = clients.firstOrNull { it.id == id } ?: throw GarageRefused("Questo cliente non esiste più.", "This customer no longer exists.")
    fun car(id: String) = cars.firstOrNull { it.id == id } ?: throw GarageRefused("Questa auto non esiste più.", "This car no longer exists.")
    fun visit(id: String) = visits.firstOrNull { it.id == id } ?: throw GarageRefused("Questo lavoro non esiste più.", "This job no longer exists.")
    fun owner(car: GarageCar) = client(car.clientId)

    /** Saves a customer together with a car. The same customer can have several cars. */
    fun saveCar(client: GarageClient, car: GarageCar, today: LocalDate): Garage {
        val before = clients.firstOrNull { it.id == client.id }
        val phone = client.phone.filter { it !in " -/.()" }.let { if (it.startsWith("00")) "+" + it.drop(2) else it }
        val c = client.copy(name = client.name.trim(), phone = phone, note = client.note.trim(),
            consentOn = if (!client.consent) "" else if (before?.consent == true && before.phone == phone) before.consentOn else today.toString())
        if (c.name.isEmpty()) throw GarageRefused("Scrivi il nome del cliente.", "Enter the customer's name.")
        if (phone.isNotEmpty() && !phone.matches(PHONE)) throw GarageRefused("Scrivi il telefono con + e prefisso, per esempio +39 333 1234567.", "Enter the phone number with + and the country code, such as +39 333 1234567.")
        if (c.consent && phone.isEmpty()) throw GarageRefused("Per i promemoria WhatsApp serve il telefono.", "WhatsApp reminders need a phone number.")
        val a = car.copy(clientId = c.id, plate = plate(car.plate), model = car.model.trim())
        if (a.plate.isEmpty()) throw GarageRefused("Scrivi la targa.", "Enter the number plate.")
        if (a.km !in 0..MOST_KM) throw GarageRefused("Controlla i chilometri.", "Check the kilometres.")
        listOf(a.inspectionDue, a.serviceDue).forEach { if (it.isNotEmpty() && date(it) == null) throw GarageRefused("Controlla la data: AAAA-MM-GG.", "Check the date: YYYY-MM-DD.") }
        cars.firstOrNull { it.plate == a.plate && it.id != a.id }?.let { throw GarageRefused("La targa ${a.plate} è già salvata per ${owner(it).name}.", "The plate ${a.plate} is already saved for ${owner(it).name}.") }
        return copy(clients = clients.put(c) { it.id }, cars = cars.put(a) { it.id }).tidy()
    }

    /** Deletes the car with its visits. A customer without any car is deleted too, so that no personal data is left over. */
    fun deleteCar(id: String): Garage = copy(cars = cars.filter { it.id != id }, visits = visits.filter { it.carId != id }).tidy()
    private fun tidy() = copy(clients = clients.filter { c -> cars.any { it.clientId == c.id } })

    fun withBays(n: Int): Garage = if (n in 1..20) copy(bays = n) else throw GarageRefused("I posti di lavoro sono da 1 a 20.", "Work bays can be 1 to 20.")
    fun tell(carId: String, work: GarageWork, yes: Boolean): Garage = copy(cars = cars.put(car(carId).withTold(work, yes)) { it.id })

    fun book(visit: GarageVisit, now: LocalDateTime): Garage {
        car(visit.carId)
        val before = visits.firstOrNull { it.id == visit.id }
        if (before != null && before.status != VisitStatus.BOOKED) throw GarageRefused("Questo lavoro è già chiuso.", "This job is already closed.")
        val from = try { visit.from } catch (e: DateTimeParseException) { throw GarageRefused("Scegli data e ora.", "Choose a date and time.") }
        if (from <= now) throw GarageRefused("Scegli un orario futuro.", "Choose a future time.")
        if (visit.minutes !in 15..600) throw GarageRefused("La durata va da 15 a 600 minuti.", "The duration can be 15 to 600 minutes.")
        val others = visits.filter { it.id != visit.id && it.status == VisitStatus.BOOKED && it.from < visit.until && from < it.until }
        others.firstOrNull { it.carId == visit.carId }?.let { throw GarageRefused("Questa auto ha già un appuntamento in quell'orario.", "This car already has an appointment at that time.") }
        // With several bays, what matters is how many cars are there at the same moment.
        val most = (others.map { it.from } + from).filter { it >= from }.maxOf { moment -> others.count { it.from <= moment && moment < it.until } }
        if (most >= bays) throw GarageRefused("Orario occupato. Scegli un altro orario.", "This time is taken. Choose another one.")
        if (visit.work != GarageWork.REPAIR && visits.any { it.id != visit.id && it.status == VisitStatus.BOOKED && it.carId == visit.carId && it.work == visit.work })
            throw GarageRefused("C'è già un appuntamento per ${visit.work.it.lowercase()}.", "There is already an appointment for this ${visit.work.en.lowercase()}.")
        return copy(visits = visits.put(visit.copy(starts = from.withSecond(0).withNano(0).toString(), note = visit.note.trim(), status = VisitStatus.BOOKED, paid = 0, km = 0, doneOn = "")) { it.id })
    }

    fun cancel(id: String): Garage {
        val v = visit(id)
        if (v.status != VisitStatus.BOOKED) throw GarageRefused("Questo lavoro è già chiuso.", "This job is already closed.")
        return copy(visits = visits.put(v.copy(status = VisitStatus.CANCELLED)) { it.id })
    }

    /** Closes a job. [km] may be null if nobody looked. [nextDue] is the new date for the same work, or empty. */
    fun finish(id: String, amount: String, km: Long?, note: String, nextDue: String, today: LocalDate): Garage {
        val v = visit(id); val a = car(v.carId)
        if (v.status != VisitStatus.BOOKED) throw GarageRefused("Questo lavoro è già chiuso.", "This job is already closed.")
        val paid = cents(amount) ?: throw GarageRefused("Controlla l'importo, per esempio 85 o 85,50.", "Check the amount, such as 85 or 85.50.")
        if (km != null && km !in 0..MOST_KM) throw GarageRefused("Controlla i chilometri.", "Check the kilometres.")
        if (km != null && km < a.km) throw GarageRefused("L'ultima volta erano ${a.km} km. Controlla i chilometri.", "Last time it was ${a.km} km. Check the kilometres.")
        if (v.work != GarageWork.REPAIR && nextDue.isNotEmpty() && (date(nextDue) ?: throw GarageRefused("Controlla la data: AAAA-MM-GG.", "Check the date: YYYY-MM-DD.")) <= today)
            throw GarageRefused("La prossima scadenza deve essere futura.", "The next due date must be in the future.")
        val done = v.copy(status = VisitStatus.DONE, paid = paid, km = km ?: 0, note = note.trim(), doneOn = today.toString())
        return copy(visits = visits.put(done) { it.id }, cars = cars.put(a.copy(km = km ?: a.km).withDue(v.work, nextDue)) { it.id })
    }

    /** Work on a car that came without an appointment. */
    fun walkIn(visit: GarageVisit, amount: String, km: Long?, nextDue: String, now: LocalDateTime): Garage =
        copy(visits = visits + visit.copy(starts = now.withSecond(0).withNano(0).toString(), status = VisitStatus.BOOKED)).finish(visit.id, amount, km, visit.note, nextDue, now.toLocalDate())

    /** A typing mistake in the amount of a closed job. */
    fun correct(id: String, amount: String): Garage {
        val v = visit(id)
        if (v.status != VisitStatus.DONE) throw GarageRefused("Questo lavoro non è ancora chiuso.", "This job is not closed yet.")
        return copy(visits = visits.put(v.copy(paid = cents(amount) ?: throw GarageRefused("Controlla l'importo, per esempio 85 o 85,50.", "Check the amount, such as 85 or 85.50."))) { it.id })
    }

    fun reminders(today: LocalDate): List<GarageReminder> = cars.flatMap { a ->
        listOf(GarageWork.INSPECTION, GarageWork.SERVICE).mapNotNull { w ->
            val due = date(a.due(w)) ?: return@mapNotNull null
            val c = owner(a)
            GarageReminder(c, a, w, due, when {
                visits.any { it.carId == a.id && it.work == w && it.status == VisitStatus.BOOKED } -> ReminderState.BOOKED
                due > today.plusDays(SOON_DAYS) -> ReminderState.LATER
                !c.consent -> ReminderState.NO_CONSENT
                a.told(w) -> ReminderState.WAITING
                due < today -> ReminderState.OVERDUE
                else -> ReminderState.SOON
            })
        }
    }.sortedBy { it.due }

    fun diary(): List<GarageVisit> = visits.filter { it.status == VisitStatus.BOOKED }.sortedBy { it.starts }
    fun history(carId: String): List<GarageVisit> = visits.filter { it.carId == carId && it.status != VisitStatus.BOOKED }.sortedByDescending { it.doneOn.ifEmpty { it.starts } }
    /** [period] is the beginning of a date: "2027", "2027-01", or empty for everything. */
    fun income(period: String = ""): Long = visits.filter { it.status == VisitStatus.DONE && it.doneOn.startsWith(period) }.sumOf { it.paid }

    fun find(words: String): List<GarageCar> {
        val w = words.trim().lowercase(); val digits = plate(words).lowercase()
        return cars.filter { a -> val c = owner(a); w.isEmpty() || listOf(c.name, a.model, a.plate).any { it.lowercase().contains(w) } || digits.length > 2 && (a.plate.lowercase().contains(digits) || c.phone.contains(digits)) }
            .sortedBy { owner(it).name.lowercase() }
    }

    /** What the phone should point out: messages to send, and today's appointments. Keys contain no names. */
    fun notices(today: LocalDate): List<String> =
        reminders(today).filter { it.state == ReminderState.OVERDUE || it.state == ReminderState.SOON }.map { "${it.car.id}|${it.work}|${it.due}" } +
            diary().filter { it.starts.startsWith("$today") }.map { "${it.id}|${it.starts}" }

    fun json(): JSONObject = JSONObject().put("bays", bays).put("clients", JSONArray(clients.map(::write))).put("cars", JSONArray(cars.map(::write))).put("visits", JSONArray(visits.map(::write)))

    /** For data that comes from a file: every connection must exist and every value must be readable. */
    fun checked(): Garage {
        fun need(good: Boolean) { if (!good) throw GarageRefused("I dati dell'officina nel file sono danneggiati.", "The garage data in the file is damaged.") }
        need(bays in 1..20)
        listOf(clients.map { it.id }, cars.map { it.id }, visits.map { it.id }, cars.map { it.plate }).forEach { need(it.size == it.toSet().size) }
        clients.forEach { need(it.name.isNotBlank()) }
        cars.forEach { a -> need(clients.any { it.id == a.clientId } && a.plate.isNotEmpty() && a.km >= 0); listOf(a.inspectionDue, a.serviceDue).forEach { need(it.isEmpty() || date(it) != null) } }
        visits.forEach { v -> need(cars.any { it.id == v.carId } && runCatching { v.until }.isSuccess && v.paid >= 0 && (v.status == VisitStatus.DONE) == (date(v.doneOn) != null)) }
        return this
    }

    companion object {
        const val SOON_DAYS = 31L
        private const val MOST_KM = 2_000_000L
        private val PHONE = Regex("[+][0-9]{7,15}")
        private val AMOUNT = Regex("[0-9]{1,7}([.,][0-9]{1,2})?")
        private val ITALIAN_PLATE = Regex("\\b([A-Z]{2})[ -]?([0-9]{3})[ -]?([A-Z]{2})\\b", RegexOption.IGNORE_CASE)

        fun newId(): String = UUID.randomUUID().toString()
        fun plate(text: String) = text.uppercase().filter { it.isLetterOrDigit() }
        fun date(text: String): LocalDate? = try { LocalDate.parse(text) } catch (e: DateTimeParseException) { null }
        fun cents(text: String): Long? = text.trim().takeIf(AMOUNT::matches)?.replace(',', '.')?.toBigDecimal()?.movePointRight(2)?.longValueExact()
        fun euro(cents: Long): String = "€ " + cents.toBigDecimal().movePointLeft(2).setScale(2).toPlainString().replace('.', ',')
        fun next(work: GarageWork, today: LocalDate): String = work.months?.let { today.plusMonths(it).toString() }.orEmpty()
        private fun <T> List<T>.put(item: T, id: (T) -> String): List<T> = if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item

        fun write(c: GarageClient) = JSONObject().put("id", c.id).put("name", c.name).put("phone", c.phone).put("consent", c.consent).put("consentOn", c.consentOn).put("note", c.note)
        fun write(a: GarageCar) = JSONObject().put("id", a.id).put("client", a.clientId).put("plate", a.plate).put("model", a.model).put("km", a.km)
            .put("inspectionDue", a.inspectionDue).put("serviceDue", a.serviceDue).put("inspectionTold", a.inspectionTold).put("serviceTold", a.serviceTold)
        fun write(v: GarageVisit) = JSONObject().put("id", v.id).put("car", v.carId).put("work", v.work.name).put("starts", v.starts).put("minutes", v.minutes).put("note", v.note)
            .put("status", v.status.name).put("km", v.km).put("paid", v.paid).put("doneOn", v.doneOn)
        fun client(o: JSONObject) = GarageClient(o.getString("id"), o.getString("name"), o.getString("phone"), o.getBoolean("consent"), o.getString("consentOn"), o.getString("note"))
        fun car(o: JSONObject) = GarageCar(o.getString("id"), o.getString("client"), o.getString("plate"), o.getString("model"), o.getLong("km"), o.getString("inspectionDue"), o.getString("serviceDue"), o.getString("inspectionTold"), o.getString("serviceTold"))
        fun visit(o: JSONObject) = GarageVisit(o.getString("id"), o.getString("car"), GarageWork.valueOf(o.getString("work")), o.getString("starts"), o.getInt("minutes"), o.getString("note"), VisitStatus.valueOf(o.getString("status")), o.getLong("km"), o.getLong("paid"), o.getString("doneOn"))

        private fun <T> JSONArray.all(read: (JSONObject) -> T): List<T> = (0 until length()).map { read(getJSONObject(it)) }

        /** Reads and checks a backup. */
        fun read(text: String): Garage = try {
            val o = JSONObject(text)
            Garage(o.getJSONArray("clients").all(::client), o.getJSONArray("cars").all(::car), o.getJSONArray("visits").all(::visit), o.getInt("bays")).checked()
        } catch (e: JSONException) { throw GarageRefused("I dati dell'officina nel file sono danneggiati.", "The garage data in the file is damaged.")
        } catch (e: IllegalArgumentException) { throw GarageRefused("I dati dell'officina nel file sono danneggiati.", "The garage data in the file is damaged.") }

        /** The list of build 86, one row for each reminder. Rows of the same car become one car with its history. */
        fun fromBuild86(text: String): Garage {
            val rows = JSONArray(text).all { it }
            val clients = linkedMapOf<Pair<String, String>, GarageClient>(); val cars = linkedMapOf<String, GarageCar>(); val visits = mutableListOf<GarageVisit>()
            // Open rows last, so that their due date wins over the one of a finished job.
            rows.sortedBy { it.getString("finished").isEmpty() }.forEach { o ->
                val who = o.getString("name").trim() to o.getString("phone")
                val c = clients.getOrPut(who) { GarageClient(newId(), who.first, who.second) }.let { if (o.getBoolean("consent")) it.copy(consent = true) else it }
                clients[who] = c
                val text86 = o.getString("car").trim()
                val match = ITALIAN_PLATE.find(text86)
                val plate = plate(match?.value ?: text86).ifEmpty { "AUTO${cars.size + 1}" }
                var a = cars.getOrPut(plate) { GarageCar(newId(), c.id, plate, if (match == null) "" else text86.removeRange(match.range).trim(' ', '-', '/', '•', ',', '(', ')')) }
                val work = if (o.getBoolean("inspection")) GarageWork.INSPECTION else GarageWork.SERVICE
                val finished = o.getString("finished"); val booking = o.getString("booking")
                if (finished.isEmpty()) a = a.withDue(work, maxOf(a.due(work), o.getString("due"))).let { if (o.getBoolean("contacted")) it.withTold(work, true) else it }
                cars[plate] = a
                if (booking.isNotEmpty() || finished.isNotEmpty()) visits += GarageVisit(newId(), a.id, work, booking.ifEmpty { "${finished}T12:00" }, status = if (finished.isEmpty()) VisitStatus.BOOKED else VisitStatus.DONE, paid = o.getLong("paid"), doneOn = finished)
            }
            return Garage(clients.values.filter { c -> cars.values.any { it.clientId == c.id } }, cars.values.toList(), visits).checked()
        }
    }
}
