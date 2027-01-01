package `in`.karthik.sitepulse.officina

import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Random

/**
 * An invented workshop with a year of history. Every name, plate and number is fictional: the phone numbers start with +39 000, which nobody has.
 * It lives in its own database and is always built relative to today.
 */
object Demo {
    private val PEOPLE = listOf("Mario Bianchi", "Giulia Ferrara", "Nicola Lorusso", "Francesca De Santis", "Vito Colonna", "Chiara Moretti", "Domenico Greco", "Anna Rizzi", "Michele Santoro", "Elena Marino", "Pasquale Conte", "Sara Lombardi", "Giuseppe Serra", "Laura Fontana", "Antonio Ruggieri", "Marta Caputo", "Trasporti Levante Srl", "Roberto Silvestri")
    private val CARS = listOf(Triple("Fiat", "Panda", "Benzina"), Triple("Fiat", "500X", "Diesel"), Triple("Volkswagen", "Golf", "Diesel"), Triple("Ford", "Fiesta", "Benzina"), Triple("Renault", "Clio", "GPL"), Triple("Peugeot", "208", "Benzina"), Triple("Toyota", "Yaris", "Ibrida"), Triple("Alfa Romeo", "Giulietta", "Diesel"), Triple("Lancia", "Ypsilon", "Metano"), Triple("Opel", "Corsa", "Benzina"),
        Triple("Dacia", "Sandero", "GPL"), Triple("Citroën", "C3", "Benzina"), Triple("Audi", "A3", "Diesel"), Triple("Jeep", "Renegade", "Diesel"), Triple("Nissan", "Qashqai", "Diesel"), Triple("Hyundai", "i20", "Benzina"), Triple("Fiat", "Ducato", "Diesel"), Triple("Fiat", "Tipo", "Diesel"), Triple("BMW", "118d", "Diesel"), Triple("Iveco", "Daily", "Diesel"))
    private val PARTS = listOf(listOf("Olio 5W-30 (litro)", "8000000000019", 52_000L, 95_000L, 20L, 48L), listOf("Filtro olio", "8000000000026", 45_000L, 90_000L, 5L, 14L), listOf("Filtro aria", "8000000000033", 70_000L, 145_000L, 4L, 9L), listOf("Pastiglie freno anteriori", "8000000000040", 220_000L, 420_000L, 3L, 2L), listOf("Dischi freno (coppia)", "8000000000057", 480_000L, 850_000L, 2L, 4L), listOf("Batteria 60 Ah", "8000000000064", 550_000L, 920_000L, 2L, 1L),
        listOf("Pneumatico 185/65 R15", "8000000000071", 430_000L, 640_000L, 4L, 12L), listOf("Spazzole tergicristallo", "8000000000088", 75_000L, 160_000L, 4L, 7L), listOf("Lampadina H7", "8000000000095", 28_000L, 80_000L, 6L, 11L), listOf("Liquido freni (0,5 l)", "8000000000101", 35_000L, 80_000L, 3L, 6L))

    fun build(now: LocalDateTime): Garage {
        val today = now.toLocalDate(); val r = Random(2027)
        val mechanics = listOf(Mechanic("m1", "Luca"), Mechanic("m2", "Stefano"), Mechanic("m3", "Davide"))
        val settings = Settings("Autofficina Demo Levante", "Via degli Esempi 1, 70100 Bari (BA)", "+39 000 000 0000", "+39 000 000 0000", "demo@example.com", "00000000000", hours = List(5) { "08:30-18:30" } + "08:30-13:00" + "", bays = 3, mechanics = mechanics, rate = 420_000, review = "https://example.com/recensioni", invoiceNote = "Grazie per la fiducia.", demo = true)
        val clients = PEOPLE.mapIndexed { i, n -> Client("c$i", n, "+39000${"%07d".format(java.util.Locale.ROOT, i + 1)}", if (i % 3 == 0) "cliente${i + 1}@example.com" else "", "Via Inventata ${i + 3}, Bari", consent = i % 6 != 5, consentOn = "${today.minusMonths(10)}".takeIf { i % 6 != 5 }.orEmpty(), marketing = i % 2 == 0, marketingOn = "${today.minusMonths(10)}".takeIf { i % 2 == 0 }.orEmpty(), since = "${today.minusMonths(13)}", note = if (i == 0) "Preferisce essere chiamato dopo le 17." else "") }
        val letters = "ABCDEFGHJKLMNPRSTVWXYZ"
        fun owner(i: Int) = if (i < 18) i else if (i == 18) 4 else 16
        var cars = CARS.mapIndexed { i, (b, m, f) -> Car("a$i", "c${owner(i)}", "Z${letters[i]}${100 + i * 37 % 900}${letters[i * 5 % 22]}${letters[i * 3 % 22]}", b, m, 2012 + i * 7 % 13, fuel = f, km = 30_000L + i * 9_700 % 140_000,
            dues = mapOf(Work.INSPECTION to Due(Garage.next(Work.INSPECTION, today.minusMonths(24L - i % 12 + 2))), Work.SERVICE to Due("${today.plusDays(i * 41L % 330 - 25)}"), Work.INSURANCE to Due("${today.plusDays(i * 53L % 300 + 5)}"), Work.TYRES to Due("${today.plusDays(i * 29L % 170 + 12)}"), Work.BRAKES to Due(km = 30_000L + i * 9_700 % 140_000 + 8_000))) }
        val parts = PARTS.mapIndexed { i, p -> Part("p$i", p[0] as String, p[1] as String, p[2] as Long, p[3] as Long, 2_200, (p[4] as Long) * 1_000, if (i == 6) "s2" else "s1", "A${i + 1}") }
        val jobs = mutableListOf<Job>(); val payments = mutableListOf<Payment>(); val docs = mutableListOf<Doc>(); val moves = mutableListOf<Move>(); val expenses = mutableListOf<Expense>()
        val counters = mutableMapOf<String, Int>()
        fun seq(code: String, year: Int) = ((counters["$code-$year"] ?: 0) + 1).also { counters["$code-$year"] = it }
        fun part(i: Int, qty: Int) = parts[i].let { Line(it.name, qty * 1_000L, it.sell, 2_200, true, it.id, it.buy) }
        fun lines(w: Work): List<Line> = when (w) {
            Work.SERVICE -> listOf(Line("Manodopera tagliando", 2_000, 420_000), part(0, 4), part(1, 1), part(2, 1)); Work.OIL -> listOf(Line("Manodopera cambio olio", 750, 420_000), part(0, 4), part(1, 1)); Work.BRAKES -> listOf(Line("Manodopera freni", 2_000, 420_000), part(3, 1), part(9, 1))
            Work.TYRES -> listOf(Line("Montaggio ed equilibratura", 1_000, 420_000), part(6, 4)); Work.BATTERY -> listOf(Line("Sostituzione batteria", 500, 420_000), part(5, 1)); Work.INSPECTION -> listOf(Line("Preparazione alla revisione", 1_000, 420_000)); Work.DIAGNOSIS -> listOf(Line("Diagnosi elettronica", 1_000, 450_000)); else -> listOf(Line("Manodopera riparazione", 2_500 + r.nextInt(3) * 1_000L, 420_000), part(8, 1))
        }
        val works = listOf(Work.SERVICE, Work.OIL, Work.REPAIR, Work.BRAKES, Work.TYRES, Work.INSPECTION, Work.DIAGNOSIS, Work.REPAIR, Work.BATTERY, Work.SERVICE)
        val issues = mapOf(Work.REPAIR to "Rumore dall'avantreno sulle buche", Work.DIAGNOSIS to "Spia motore accesa", Work.BRAKES to "Freni che fischiano", Work.BATTERY to "Al mattino fatica a partire")
        fun used(j: Job) = j.lines.filter { it.partId.isNotEmpty() }.forEach { moves += Move("mj${moves.size}", it.partId, -it.qty, "${j.readyOn}T17:00", Why.JOB, j.id) }

        // A year of finished work: one to three cars on every working day.
        var n = 0
        for (back in 364 downTo 1) {
            val day = today.minusDays(back.toLong()); if (day.dayOfWeek.value == 7) continue
            repeat(if (day.dayOfWeek.value == 6) 1 else 1 + r.nextInt(3)) { k ->
                // Some customers have not come for a long time, so the retention page has something to show.
                val i = r.nextInt(20); n++
                if (owner(i) in setOf(9, 11, 13) && back < 200) return@repeat
                val w = works[r.nextInt(works.size)]; val id = "j${jobs.size}"
                val late = back in 6..60 && jobs.size % 16 == 0
                val j = Job(id, "a$i", w, "${day.atTime(if (day.dayOfWeek.value == 6) 9 else 9 + k * 3, 0)}", w.minutes.coerceAtLeast(15), if (late) Stage.DELIVERED else Stage.PAID, issues[w].orEmpty(), if (w == Work.REPAIR) "Gioco ai tiranti, sostituiti e registrati" else "", mechanic = mechanics[n % 3].id, km = cars[i].km - back * 30L, lines = lines(w), readyOn = "$day", deliveredOn = "$day")
                jobs += j; used(j)
                val total = Money.totals(j.lines).gross
                docs += Doc("d${docs.size}", DocKind.INVOICE, day.year, seq("PRO", day.year), "$day", "c${owner(i)}", "a$i", id, j.lines, until = "${day.plusDays(if (late) 5 else 30)}", customer = clients[owner(i)].let { it.name + "\n" + it.address }, car = cars[i].title, company = Garage(settings = settings).company(), note = settings.invoiceNote)
                if (!late) payments += Payment("y${payments.size}", id, total, Method.entries[n % 3], "$day", day.year, seq("RIC", day.year))
                else if (jobs.size % 2 == 0) payments += Payment("y${payments.size}", id, total / 2, Method.CARD, "$day", day.year, seq("RIC", day.year), "Acconto")
            }
        }
        for (m in 12 downTo 0) { val d = today.minusMonths(m.toLong()).withDayOfMonth(1); if (d < today || m > 0) {
            expenses += Expense("e${expenses.size}", "$d", 95_000, 17_131, Spend.RENT, "Affitto officina", "", Method.BANK, "$d"); expenses += Expense("e${expenses.size}", "$d", 260_000, 0, Spend.WAGES, "Stipendi", "", Method.BANK, "$d"); expenses += Expense("e${expenses.size}", "$d", 21_000L + m * 700, 3_787, Spend.ENERGY, "Energia elettrica", "", Method.BANK, if (m == 0) "" else "$d")
            expenses += Expense("e${expenses.size}", "$d", 178_000L + m % 4 * 9_000, 32_098, Spend.PARTS, "Ricambi", "s1", Method.BANK, if (m == 0) "" else "$d") } }
        // What is on the shelf today decides the opening stock.
        parts.forEachIndexed { i, p -> moves.add(i, Move("ms$i", p.id, (PARTS[i][5] as Long) * 1_000 - moves.filter { it.partId == p.id }.sumOf { it.qty }, "${today.minusMonths(13)}T08:00", Why.START)) }

        // Today in the workshop.
        fun live(i: Int, w: Work, stage: Stage, hour: Int, issue: String, m: String, more: (Job) -> Job = { it }) { jobs += more(Job("t${jobs.size}", "a$i", w, "${today.atTime(hour, 0)}", w.minutes.coerceAtLeast(15), stage, issue, mechanic = m, lines = lines(w), km = if (stage.done) cars[i].km else 0)) }
        live(0, Work.SERVICE, Stage.REPAIRING, 9, "Tagliando dei 90.000 km, controllare anche i tergicristalli", "m1") { it.copy(approval = Approval("${today}T09:20:00", "Mario Bianchi", "Di persona", 30_000)) }
        live(2, Work.BRAKES, Stage.APPROVAL, 9, "Freni che fischiano", "m2") { it.copy(diagnosis = "Pastiglie anteriori consumate all'80%, dischi ancora buoni") }
        live(6, Work.DIAGNOSIS, Stage.INSPECTION, 11, "Spia motore accesa", "m3")
        live(8, Work.BATTERY, Stage.ARRIVED, 14, "Al mattino fatica a partire", "m2")
        live(3, Work.OIL, Stage.READY, 8, "", "m1") { it.copy(readyOn = "$today", diagnosis = "Livelli e luci controllati") }
        used(jobs.last())
        live(9, Work.DIAGNOSIS, Stage.PAID, 8, "Controllo prima di un viaggio", "m3") { it.copy(readyOn = "$today", deliveredOn = "$today", diagnosis = "Nessun errore in memoria", lines = lines(Work.DIAGNOSIS) + part(7, 1)) }
        used(jobs.last()); payments += Payment("y${payments.size}", jobs.last().id, Money.totals(jobs.last().lines).gross, Method.CARD, "$today", today.year, seq("RIC", today.year))
        cars = cars.map { if (it.id == "a2") it.copy(km = 72_300) else it }
        var g = Garage(clients, cars, jobs, payments, docs, listOf(Supplier("s1", "Ricambi Esempio Srl", "+390000001001", "ordini@example.com"), Supplier("s2", "Gomme Inventate Snc", "+390000001002")), parts, moves, emptyList(), expenses, settings = settings.copy(counters = counters))
        // The future goes through the real rules, so it can only contain what the app would allow.
        var day = today; var placed = 0
        for ((i, w) in listOf(1 to Work.SERVICE, 5 to Work.INSPECTION, 7 to Work.BRAKES, 10 to Work.TYRES, 12 to Work.OIL, 14 to Work.REPAIR, 15 to Work.SERVICE, 17 to Work.DIAGNOSIS, 18 to Work.SERVICE, 4 to Work.BRAKES, 16 to Work.SERVICE)) {
            if (placed++ % 3 == 0) do day = day.plusDays(1) while (g.hours(day) == null)
            val m = mechanics[placed % 3].id; val at = g.slots("a$i", w.minutes, m, maxOf(now, day.atStartOfDay()), 1).firstOrNull() ?: continue
            g = g.book(Job("f$i", "a$i", w, "$at", w.minutes, issue = issues[w].orEmpty(), mechanic = m), now)
        }
        g = g.wait(Waiting("w1", "a19", Work.REPAIR, "Furgone fermo, serve per lavoro", "${today.minusDays(1)}", true)).wait(Waiting("w2", "a13", Work.TYRES, "Quando si libera un posto", "${today.minusDays(3)}"))
        fun quote(id: String, car: Int, w: Work, days: Long) { g = g.quote(id, "a$car", lines(w), if (id == "q2") 500 else 0, "Ricambi con garanzia di 24 mesi.", today.minusDays(days)) }
        quote("q1", 11, Work.BRAKES, 9); quote("q2", 16, Work.TYRES, 5); quote("q3", 2, Work.BRAKES, 0)
        g = g.order("o1", "s1", listOf(OrderLine("p3", 4_000, 220_000), OrderLine("p5", 2_000, 550_000)), today).orderState("o1", OrderState.SENT)
        fun said(c: Int, a: Int, mail: Mail, job: String, daysAgo: Long) { g = g.log(Message("g${g.messages.size}", "c$c", "a$a", job, mail.name, Templates.write(mail, g, g.client("c$c"), g.car("a$a"), g.jobs.firstOrNull { it.id == job }, work = if (mail == Mail.SERVICE) Work.SERVICE else null), "${now.minusDays(daysAgo).withNano(0)}", true)) }
        said(0, 0, Mail.SERVICE, "", 12); said(3, 3, Mail.READY, g.jobs.first { it.carId == "a3" && it.stage == Stage.READY }.id, 0); said(1, 1, Mail.BOOKED, "f1", 1)
        return g.checked()
    }

    /** The steps of the guided tour: page, title, text. */
    val TOUR = listOf(
        Step("home", "La giornata in uno sguardo", "Your day at a glance", "Appuntamenti, auto in lavorazione, scadenze e incassi. Ogni scheda si apre con un tocco.", "Appointments, cars in progress, due dates and money. Every card opens with one tap."),
        Step("calendar", "L'agenda non si sovrappone mai", "A calendar that never overlaps", "Posti di lavoro e meccanici sono controllati da soli. I colori mostrano lo stato del lavoro.", "Bays and mechanics are checked automatically. Colours show the state of the job."),
        Step("board", "Dal cancello alla consegna", "From arrival to collection", "Ogni auto ha la sua scheda: problema, diagnosi, ricambi, foto, approvazione e firma.", "Each car has its card: problem, diagnosis, parts, photos, approval and signature."),
        Step("clients", "Clienti e auto, tutto insieme", "Customers and cars together", "Cerca per nome, telefono o targa. La targa si può leggere anche con la fotocamera.", "Search by name, phone or plate. The camera can read the plate too."),
        Step("docs", "Preventivi e pro forma in PDF", "Quotations and pro formas as PDF", "Con logo, IVA, sconti e acconti. Un preventivo accettato diventa subito un lavoro.", "With logo, IVA, discounts and deposits. An accepted quotation becomes a job at once."),
        Step("money", "Sai sempre quanto guadagni", "Always know what you earn", "Incassi, spese e margine per ogni servizio, mese per mese.", "Income, costs and margin for each service, month by month."),
        Step("ideas", "I clienti tornano", "Customers come back", "L'app trova chi sta per avere una scadenza e prepara il messaggio. Lo invii tu, solo con il consenso.", "The app finds who has a due date and prepares the message. You send it, and only with consent."),
        Step("assistant", "Chiedi a voce", "Just ask", "Prova: \"Quanto ho guadagnato questo mese?\" Funziona sul telefono, senza internet.", "Try: \"How much did I earn this month?\" It works on the phone, without internet."),
    )
    data class Step(val page: String, val titleIt: String, val titleEn: String, val textIt: String, val textEn: String)

    /** Slides for a sales talk. The numbers come from the demo workshop on the phone. */
    fun slides(g: Garage, now: LocalDateTime): List<Step> {
        val today = now.toLocalDate(); val year = g.months(java.time.YearMonth.from(today)).sumOf { it.income }; val ideas = Retention.ideas(g, now)
        return listOf(
            Step("", "La tua officina, in tasca", "Your workshop in your pocket", "Agenda, clienti, lavori, preventivi e conti in una sola app. In italiano, pensata per le officine indipendenti.", "Calendar, customers, jobs, quotations and money in one app. In Italian, made for independent workshops."),
            Step("", "Meno telefonate, meno carta", "Fewer calls, less paper", "${g.jobsOn(today).size} auto oggi nell'officina demo. Ognuna con problema, ricambi, foto e firma in una scheda.", "${g.jobsOn(today).size} cars today in the demo workshop. Each with problem, parts, photos and signature on one card."),
            Step("", "Nessuna scadenza dimenticata", "No due date forgotten", "${g.overdue(today).size} scadenze passate e ${g.upcoming(today).size} in arrivo, trovate da sole. Il messaggio è già scritto: lo controlli e lo invii tu.", "${g.overdue(today).size} overdue and ${g.upcoming(today).size} coming up, found automatically. The message is already written: you check it and send it."),
            Step("", "Clienti che tornano", "Customers who come back", "${ideas.size} occasioni da seguire oggi: preventivi fermi, pagamenti, clienti che non si vedono da mesi.", "${ideas.size} opportunities today: open quotations, payments, customers not seen for months."),
            Step("", "I conti sono chiari", "Clear numbers", "${Texts.euro(year)} incassati in dodici mesi nell'officina demo. Vedi anche quale servizio rende di più.", "${Texts.euro(year, false)} received in twelve months in the demo workshop. You also see which service earns most."),
            Step("", "I dati restano tuoi", "Your data stays yours", "Cifrati sul telefono, con backup protetto da password. Funziona anche senza internet.", "Encrypted on the phone, with a password-protected backup. It works without internet too."),
            Step("", "Proviamola insieme", "Let's try it together", "Scegli un cliente qualsiasi e creiamo un appuntamento, adesso.", "Pick any customer and let's create an appointment, now."),
        )
    }
}
