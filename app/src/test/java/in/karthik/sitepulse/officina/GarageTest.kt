package `in`.karthik.sitepulse.officina

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Invented people and plates only. Monday 4 January 2027 is an ordinary working day. */
class GarageTest {
    private val today = LocalDate.parse("2027-01-04"); private val now = today.atTime(8, 0)
    private val anna = Client("c1", "Anna Prova", "+39 333 000 0001", consent = true)
    private val panda = Car("a1", "c1", "ab 123-cd", "Fiat", "Panda", km = 50_000, dues = mapOf(Work.INSPECTION to Due("2027-01-20"), Work.SERVICE to Due("2026-12-20")))
    private val garage = Garage(settings = Settings("Officina Prova")).saveClient(anna, today).saveCar(panda, today)
    private val two = garage.saveClient(Client("c2", "Bruno Prova"), today).saveCar(Car("a2", "c2", "EF456GH"), today).saveClient(Client("c3", "Carla Prova"), today).saveCar(Car("a3", "c3", "IJ789KL"), today)
    private fun refused(part: String, block: () -> Unit) { val e = assertThrows(Refused::class.java) { block() }; assertTrue(e.en, part in e.en); assertTrue(e.it.isNotEmpty()) }
    private fun job(id: String, car: String, at: String, work: Work = Work.REPAIR, minutes: Int = 60) = Job(id, car, work, "2027-01-05T$at", minutes)
    private fun line(cents: Long, vat: Int = 2_200, qty: Long = 1_000) = Line("Work", qty, cents * 100, vat)
    private fun Garage.arrive(id: String, lines: List<Line>) = book(job(id, "a1", "10:00"), now).move(id, Stage.ARRIVED, now).let { it.saveJob(it.job(id).copy(lines = lines), now) }

    @Test fun customers_areChecked_andTwinsNoticed() {
        assertEquals("AB123CD", garage.car("a1").plate); assertEquals("+393330000001", garage.client("c1").phone); assertEquals("2027-01-04", garage.client("c1").consentOn)
        refused("name") { garage.saveClient(Client("x", " "), today) }; refused("country code") { garage.saveClient(Client("x", "X", "3330000009"), today) }; refused("email") { garage.saveClient(Client("x", "X", email = "a@b"), today) }; refused("Codice Fiscale") { garage.saveClient(Client("x", "X", taxId = "ABC"), today) }
        refused("already exists") { garage.saveClient(Client("x", "Other", "0039 333 000 0001"), today) }; refused("already exists") { garage.saveClient(Client("x", "ANNA PROVA"), today) }
        assertEquals(2, garage.saveClient(Client("x", "ANNA PROVA"), today, sure = true).clients.size)
        refused("already saved for Anna") { garage.saveCar(Car("y", "c1", "AB 123 CD"), today) }; refused("plate") { garage.saveCar(panda.copy(plate = " - "), today) }; refused("VIN") { garage.saveCar(panda.copy(vin = "ABC"), today) }; refused("date") { garage.saveCar(panda.copy(dues = mapOf(Work.OIL to Due("2027-02-30"))), today) }
        val later = today.plusDays(9)
        assertEquals("2027-01-04", garage.saveClient(garage.client("c1").copy(note = "x"), later).client("c1").consentOn); assertEquals("2027-01-13", garage.saveClient(garage.client("c1").copy(phone = "+393330000002"), later).client("c1").consentOn)
        assertEquals("", garage.saveClient(garage.client("c1").copy(consent = false), later).client("c1").consentOn); assertEquals("", garage.client("c1").marketingOn)
    }

    @Test fun reminders_followDate_kilometres_consent_andMessages() {
        fun states(g: Garage) = g.reminders(today).associate { it.work to it.state }
        assertEquals(mapOf(Work.SERVICE to ReminderState.OVERDUE, Work.INSPECTION to ReminderState.SOON), states(garage))
        val told = garage.tell("a1", Work.SERVICE, true)
        assertEquals(ReminderState.WAITING, states(told)[Work.SERVICE]); assertEquals("still overdue on the dashboard", 1, told.overdue(today).size)
        assertEquals("a new date needs a new message", ReminderState.SOON, states(told.saveCar(told.car("a1").withDue(Work.SERVICE, told.car("a1").due(Work.SERVICE).copy(date = "2027-01-15")), today))[Work.SERVICE])
        assertEquals(setOf(ReminderState.NO_CONSENT), states(garage.saveClient(garage.client("c1").copy(consent = false), today)).values.toSet())
        fun km(at: Long) = states(garage.saveCar(panda.copy(dues = mapOf(Work.OIL to Due(km = at))), today))[Work.OIL]
        assertEquals(listOf(ReminderState.OVERDUE, ReminderState.SOON, ReminderState.LATER), listOf(50_000L, 50_900, 52_000).map(::km))
        assertFalse(garage.notices(now).any { "Anna" in it || "AB123" in it })
    }

    @Test fun appointments_respectBays_mechanics_andHours() {
        val g = two.book(job("v1", "a1", "10:00"), now)
        refused("taken") { g.book(job("v2", "a2", "10:05"), now) }; refused("taken") { g.book(job("v2", "a2", "09:30", minutes = 31), now) }
        assertEquals(2, g.book(job("v2", "a2", "11:00"), now).jobs.size); assertEquals(2, g.book(job("v2", "a2", "09:00"), now).jobs.size)
        refused("future") { g.book(job("v2", "a2", "10:00"), now.plusDays(30)) }; refused("date and time") { g.book(job("v2", "a2", "x"), now) }; refused("15 to 600") { g.book(job("v2", "a2", "15:00", minutes = 5), now) }
        refused("Outside the opening hours") { g.book(job("v2", "a2", "18:00"), now) }; refused("closed") { g.book(job("v2", "a2", "10:00").copy(starts = "2027-01-10T10:00"), now) }
        assertEquals("an emergency goes first", 2, g.book(job("v2", "a2", "10:00").copy(urgent = true), now).jobs.size)
        assertEquals("2027-01-05T10:30", g.book(job("v1", "a1", "10:30"), now).job("v1").starts)
        val bays = two.configure(two.settings.copy(bays = 2, mechanics = listOf(Mechanic("m", "Luca")))).book(job("v1", "a1", "10:00").copy(mechanic = "m"), now)
        refused("Luca is already busy") { bays.book(job("v2", "a2", "10:30").copy(mechanic = "m"), now) }
        refused("taken") { bays.book(job("v2", "a2", "10:30"), now).book(job("v3", "a3", "10:45"), now) }; refused("already has") { bays.book(job("v3", "a1", "10:45"), now) }
        // Two short jobs one after the other use one bay, so the second bay is free the whole time.
        assertEquals(3, two.configure(two.settings.copy(bays = 2)).book(job("v1", "a1", "10:00", minutes = 30), now).book(job("v2", "a2", "10:30", minutes = 30), now).book(job("v3", "a3", "10:00"), now).jobs.size)
        assertEquals(listOf("2027-01-04T08:30", "2027-01-04T09:00", "2027-01-05T08:30", "2027-01-05T09:00"), g.slots("a2", 60, "", now).map { "$it" })
        assertEquals(Capacity(600, 60), g.capacity(today.plusDays(1))); assertEquals(0, g.capacity(LocalDate.parse("2027-01-10")).open)
        val w = g.wait(Waiting("w", "a2", Work.REPAIR, since = "$today")); assertEquals("booking ends the waiting", 0, w.book(job("v2", "a2", "15:00"), now).waiting.size)
        assertEquals(Stage.CANCELLED, g.cancel("v1", now).job("v1").stage); assertEquals(1, g.cancel("v1", now).jobsOn(today.plusDays(1)).size.let { 1 - it })
        assertEquals(listOf("v1"), g.toRemind(now).map { it.id }); assertEquals(0, g.reminded("v1").toRemind(now).size); assertEquals("a moved appointment is a new one", 1, g.reminded("v1").book(job("v1", "a1", "12:00"), now).toRemind(now).size)
    }

    @Test fun totals_followTheItalianWay() {
        assertEquals(Totals(mapOf(2_200 to (10_000L to 2_200L))), Money.totals(listOf(line(10_000))))
        // Three lines of 33.33: the IVA comes from the sum and not from each line.
        assertEquals(12_199, Money.totals(List(3) { line(3_333) }).gross)
        val mixed = Money.totals(listOf(line(10_000), line(5_000, 1_000), line(2_000, 0)), discount = 1_000)
        assertEquals(mapOf(2_200 to (9_000L to 1_980L), 1_000 to (4_500L to 450L), 0 to (1_800L to 0L)), mixed.rates); assertEquals(17_730, mixed.gross)
        assertEquals("1.5 hours at 40", 6_000, Money.totals(listOf(line(4_000, qty = 1_500))).net)
        // Amounts typed with IVA come back to the cent wherever that is possible at all.
        listOf(9_950L, 12_200, 100, 5_000, 99_999).forEach { assertTrue("$it", kotlin.math.abs(Money.totals(listOf(Line("x", price = Money.withoutVat(it, 2_200)))).gross - it) <= 1) }
        assertEquals(9_950, Money.totals(listOf(Line("x", price = Money.withoutVat(9_950, 2_200)))).gross)
    }

    @Test fun jobCard_fromArrivalToPaid() {
        val g = garage.arrive("j", listOf(line(10_000)))
        assertEquals(0, g.due(g.job("j")))
        val wait = g.move("j", Stage.APPROVAL, now); refused("not approved") { wait.move("j", Stage.REPAIRING, now) }; refused("who approved") { wait.approve("j", " ", "", now) }
        val ok = wait.approve("j", "Anna", "Phone", now); assertEquals(12_200, ok.job("j").approval!!.cents)
        assertNull("a higher price needs a new approval", ok.saveJob(ok.job("j").copy(lines = listOf(line(11_000))), now).job("j").approval); assertTrue(ok.saveJob(ok.job("j").copy(lines = listOf(line(9_000))), now).job("j").approval != null)
        val deposit = ok.move("j", Stage.REPAIRING, now).pay("j", 5_000, Method.CASH, today); assertEquals("a deposit is no debt", 0, deposit.due(deposit.job("j"))); refused("Deposits") { deposit.cancel("j", now) }
        refused("50000 km") { deposit.finish("j", 49_999, Due(), now) }
        val ready = deposit.finish("j", 61_000, Due(), now); assertEquals(7_200, ready.due(ready.job("j"))); assertEquals(61_000, ready.car("a1").km); assertEquals(listOf(50_000L, 61_000L).takeLast(1), ready.car("a1").kmLog.map { it.km }.takeLast(1))
        refused("€ 72.00 is left") { ready.pay("j", 7_201, Method.CARD, today) }; refused("one step") { ready.move("j", Stage.ARRIVED, now) }
        val home = ready.move("j", Stage.DELIVERED, now); assertEquals(Stage.DELIVERED, home.job("j").stage); assertEquals(listOf("j"), home.unpaid().map { it.id }); assertEquals(7_200, home.balance("c1"))
        val paid = home.pay("j", 7_200, Method.CARD, today, id = "p2"); assertEquals(Stage.PAID, paid.job("j").stage); assertEquals(12_200, paid.income("2027-01")); assertEquals("RIC 2027/0002", paid.payments.last().number)
        refused("already recorded") { home.pay("j", 1, Method.CARD, today, id = "p2").pay("j", 1, Method.CARD, today, id = "p2") }
        val back = paid.pay("j", -2_000, Method.CASH, today); assertEquals("a refund opens the job again", Stage.DELIVERED, back.job("j").stage); refused("higher than") { paid.pay("j", -12_201, Method.CASH, today) }
        val service = garage.book(job("s", "a1", "10:00", Work.SERVICE), now).finish("s", null, Due("2028-01-05"), now); assertEquals("2028-01-05", service.car("a1").due(Work.SERVICE).date); assertEquals("2027-01-20", service.car("a1").due(Work.INSPECTION).date)
        refused("in the future") { garage.book(job("s", "a1", "10:00", Work.SERVICE), now).finish("s", null, Due("2027-01-04"), now) }; assertEquals("2029-01-31", Garage.next(Work.INSPECTION, today))
    }

    @Test fun quotation_proForma_andCreditNote() {
        val g = garage.quote("q", "a1", listOf(line(10_000), line(5_000, 1_000)), 1_000, "", today); val q = g.doc("q")
        assertEquals("PREV 2027/0001", q.number); assertEquals("2027-02-03", q.until); assertEquals(15_930, g.total(q).gross); assertTrue("Anna Prova" in q.customer)
        refused("expired") { g.acceptQuote("q", "", Work.REPAIR, today.plusDays(50).atTime(9, 0), now.plusDays(40)) }
        val a = g.acceptQuote("q", "", Work.REPAIR, today.plusDays(1).atTime(9, 0), now, "j"); assertEquals(DocState.ACCEPTED, a.doc("q").state); assertEquals(15_930, a.total(a.job("j")).gross); assertEquals("Anna Prova", a.job("j").approval!!.by); refused("already closed") { a.rejectQuote("q") }
        refused("not ready") { a.invoice("i", "j", today) }
        val ready = a.move("j", Stage.ARRIVED, now).finish("j", null, Due(), now); val i = ready.invoice("i", "j", today)
        refused("already exists") { i.invoice("i2", "j", today) }; refused("Issue the credit note first") { i.saveJob(i.job("j").copy(lines = emptyList()), now) }; assertEquals(15_930, i.due(i.job("j")))
        // The issued text does not change with the customer.
        assertTrue("Anna Prova" in i.saveClient(i.client("c1").copy(name = "Anna Nuova"), today).doc("i").customer)
        val part = i.credit("n", "i", "Discount", today, 1_000); assertEquals(1_220, part.total(part.doc("n")).gross); assertEquals(14_710, part.due(part.job("j"))); assertEquals("NC 2027/0001", part.doc("n").number)
        refused("at most € 80.00") { part.credit("n2", "i", "x", today, 8_001) }; refused("reason") { i.credit("n", "i", "", today) }
        val rest = part.credit("n2", "i", "Mistake", today); assertEquals(0, rest.left(rest.doc("i"))); assertEquals("nothing to pay", 0, rest.due(rest.job("j"))); assertEquals(0, rest.result("2027").revenue)
        val again = rest.invoice("i2", "j", today); assertEquals("PRO 2027/0002", again.doc("i2").number); assertEquals(15_930, again.due(again.job("j")))
        refused("Check the date") { again.quote("q2", "a1", listOf(line(1)), 0, "", today.minusDays(1)) }
        assertEquals("a new year starts at one", "PREV 2028/0001", again.quote("q2", "a1", listOf(line(1)), 0, "", today.plusYears(1)).docs.last().number)
    }

    @Test fun stock_movesOnce_andReturns() {
        val s = garage.savePart(Part("p", "Oil", "800", 50_000, 100_000, least = 2_000), 10_000, now); val use = Line("Oil", 4_000, 100_000, 2_200, true, "p", 50_000)
        val g = s.arrive("j", listOf(use)); assertEquals("nothing leaves before the job is done", 10_000, g.stock("p"))
        val done = g.finish("j", null, Due(), now); assertEquals(6_000, done.stock("p")); assertEquals(6_000, done.saveJob(done.job("j").copy(diagnosis = "x"), now).stock("p"))
        assertEquals(5_000, done.saveJob(done.job("j").copy(lines = listOf(use.copy(qty = 5_000))), now).stock("p")); assertEquals("one step back returns the parts", 10_000, done.move("j", Stage.REPAIRING, now).stock("p")); assertEquals(6_000, done.move("j", Stage.DELIVERED, now).stock("p"))
        val counted = done.count("p", 2_000, "Inventory", now); assertEquals(2_000, counted.stock("p")); assertEquals(1, counted.low().size); assertEquals(Why.CORRECTION, counted.moves.last().why); refused("reason") { done.count("p", 1, "", now) }
        refused("already used") { s.savePart(Part("p2", "Other", "800"), null, now) }; refused("used in jobs") { done.deletePart("p") }
        val o = counted.saveSupplier(Supplier("s", "Supplier")).order("o", "s", listOf(OrderLine("p", 10_000, 60_000)), today).orderState("o", OrderState.SENT); refused("already sent") { o.order("o", "s", listOf(OrderLine("p", 1, 1)), today) }
        val got = o.receive("o", now); assertEquals(12_000, got.stock("p")); assertEquals(60_000, got.part("p").buy); assertEquals(7_320, got.expenses.single().cents); assertEquals(1_320, got.expenses.single().vat); assertEquals("not paid yet", 0, got.spent("2027")); refused("already closed") { got.receive("o", now) }
        assertEquals("the part costs what it cost when it was used", 2_000, done.result("2027").parts)
    }

    @Test fun finances_addUp() {
        val j = garage.arrive("j", listOf(line(10_000), Line("Part", 1_000, 300_000, 2_200, true, cost = 200_000))).finish("j", null, Due(), now).pay("j", 15_860, Method.CARD, today)
        val g = j.spend(Expense("e1", "$today", 12_200, 2_200, Spend.RENT, paidOn = "$today")).spend(Expense("e2", "$today", 2_440, 440, Spend.PARTS, paidOn = "$today")).spend(Expense("e3", "$today", 5_000, 0, Spend.WAGES))
        assertEquals(15_860, g.income("2027-01")); assertEquals(14_640, g.spent("2027-01")); assertEquals(5_000, g.toPay())
        assertEquals("parts for the shelf are not counted twice", Result(13_000, 2_000, 15_000), g.result("2027")); assertEquals(-4_000, g.result("2027").profit); assertEquals(listOf(Triple(Work.REPAIR, 1, 11_000L)), g.services("2027"))
        assertEquals(listOf(0L, 15_860L), g.months(YearMonth.of(2027, 1), 2).map { it.income }); refused("IVA") { g.spend(Expense("x", "$today", 100, 101, Spend.OTHER)) }
    }

    @Test fun records_areKept_andPeopleForgotten() {
        assertEquals(0, two.deleteClient("c1").cars.count { it.clientId == "c1" })
        val paid = garage.arrive("j", listOf(line(10_000))).finish("j", null, Due(), now).move("j", Stage.DELIVERED, now).invoice("i", "j", today)
        refused("must be kept") { paid.deleteClient("c1") }; refused("unpaid") { paid.forget("c1") }
        val gone = paid.pay("j", 12_200, Method.CASH, today).forget("c1"); assertEquals(12_200, gone.income()); val text = gone.copy(docs = emptyList()).let { Store.json(it).toString() }; listOf("Anna", "AB123CD", "393330000001").forEach { assertFalse(it, it in text) }; assertEquals(gone, Store.read(Store.json(gone).toString()))
    }

    @Test fun settings_areChecked() {
        val s = garage.settings; refused("Partita IVA") { garage.configure(s.copy(vatId = "12345678901")) }; assertEquals("12345678903", garage.configure(s.copy(vatId = "IT 12345678903")).settings.vatId)
        refused("IBAN") { garage.configure(s.copy(iban = "IT60X0542811101000000123457")) }; assertEquals("IT60X0542811101000000123456", garage.configure(s.copy(iban = "IT60 X054 2811 1010 0000 0123 456")).settings.iban)
        refused("hours") { garage.configure(s.copy(hours = List(7) { "18:00-08:00" })) }; refused("placeholder") { garage.configure(s.copy(templates = mapOf("READY" to "Ciao {nome}"))) }; refused("bays") { garage.configure(s.copy(bays = 0)) }
    }

    @Test fun backup_isCheckedCompletely() {
        val g = garage.arrive("j", listOf(line(10_000))); assertEquals(g, Store.read(Store.json(g).toString()))
        refused("damaged") { Store.read("{}") }; refused("damaged") { Store.read(Store.json(g).put("clients", JSONArray()).toString()) }; refused("damaged") { Store.read(Store.json(g).toString().replace("REPAIR", "WASH")) }; refused("newer version") { Store.read(Store.json(g).put("version", 3).toString()) }
    }

    @Test fun build87_movesCompletely() {
        // Exactly as build 87 wrote it.
        val old = JSONObject("""{"bays":2,"clients":[{"id":"c","name":"Mario","phone":"+390000000002","consent":true,"consentOn":"2027-01-01","note":"n"}],
            "cars":[{"id":"a","client":"c","plate":"AB123CD","model":"Fiat Panda","km":61000,"inspectionDue":"2027-01-21","serviceDue":"2028-01-01","inspectionTold":"2027-01-21","serviceTold":""}],
            "visits":[{"id":"v1","car":"a","work":"SERVICE","starts":"2027-01-02T10:00","minutes":60,"note":"Olio","status":"DONE","km":61000,"paid":9950,"doneOn":"2027-01-01"},{"id":"v2","car":"a","work":"REPAIR","starts":"2027-01-08T11:00","minutes":45,"note":"Luce","status":"BOOKED","km":0,"paid":0,"doneOn":""},{"id":"v3","car":"a","work":"REPAIR","starts":"2027-01-02T12:00","minutes":60,"note":"","status":"CANCELLED","km":0,"paid":0,"doneOn":""}]}""")
        val g = Store.read(old.toString()); assertEquals(2, g.settings.bays); assertEquals(listOf(Stage.PAID, Stage.BOOKED, Stage.CANCELLED), g.jobs.map { it.stage })
        assertEquals(9_950, g.income("2027-01")); assertEquals(0, g.unpaid().size); assertEquals("Olio", g.job("v1").issue); assertEquals("Luce", g.job("v2").issue); assertTrue(g.car("a").told(Work.INSPECTION)); assertFalse(g.car("a").told(Work.SERVICE)); assertEquals("2028-01-01", g.car("a").due(Work.SERVICE).date)
        assertEquals(g, Store.read(Store.json(g).toString())); refused("never recorded") { g.invoice("i", "v1", today) }
    }

    @Test fun build86_movesCompletely() {
        fun row(name: String, car: String, inspection: Boolean, due: String, booking: String = "", finished: String = "", paid: Long = 0, contacted: Boolean = false) = JSONObject().put("id", "$name$due").put("name", name).put("car", car).put("phone", "+39000000000").put("inspection", inspection).put("consent", true).put("due", due).put("contacted", contacted).put("booking", booking).put("paid", paid).put("finished", finished)
        val g = Store.fromBuild86(JSONArray(listOf(row("Anna", "Fiat Panda ab123cd", false, "2027-06-01", contacted = true), row("Anna", "AB 123 CD", false, "2026-06-01", "2026-06-02T10:00", "2026-06-02", 9_900), row("Anna", "AB123CD", true, "2027-03-01", "2027-02-20T09:00"), row("Bruno", "Vespa", false, "2027-04-01"))).toString())
        assertEquals(listOf("Anna", "Bruno"), g.clients.map { it.name }); assertEquals(setOf("AB123CD", "VESPA"), g.cars.map { it.plate }.toSet()); val a = g.cars.first { it.plate == "AB123CD" }
        assertEquals("2027-06-01", a.due(Work.SERVICE).date); assertTrue(a.told(Work.SERVICE)); assertEquals(9_900, g.income("2026")); assertEquals(2, g.jobsOf(a.id).size)
    }

    @Test fun numbersAndDates_areItalian() {
        assertEquals("€ 1.234.567,80", Texts.euro(123_456_780)); assertEquals("€ 1,234.50", Texts.euro(123_450, false)); assertEquals("-€ 0,05", Texts.euro(-5)); assertEquals("€ 8,125", Texts.unit(81_250)); assertEquals("1,5", Texts.amount(1_500)); assertEquals("22%", Texts.rate(2_200)); assertEquals("85,50", Texts.field(855_000))
        assertEquals(listOf(8_500L, 8_550, 8_550, 123_450, 123_400, null, null, null), listOf("85", "85,5", "85.50", "1.234,50", "1234", "1.234", "-5", "1,234.50").map(Texts::cents)); assertEquals(81_250L, Texts.price("8,125")); assertEquals(1_500L, Texts.qty("1,5"))
        assertEquals("04/01/2027", Texts.day("2027-01-04")); assertEquals("lunedì 4 gennaio", Texts.long(today, true)); assertEquals("29/02/2028", Texts.day(Garage.next(Work.SERVICE, LocalDate.parse("2027-02-28")).let { "2028-02-29" })); assertEquals("2028-02-29", Garage.next(Work.INSPECTION, LocalDate.parse("2026-02-10")))
    }
}
