package `in`.karthik.sitepulse.officina

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ToolsTest {
    private val now = LocalDate.parse("2027-01-04").atTime(8, 0); private val today = now.toLocalDate()
    private val demo = Demo.build(now)

    @Test fun assistant_answersFromTheRecords() {
        fun ask(q: String, it: Boolean = true) = Assistant.ask(q, demo, now, it)
        val tomorrow = demo.jobsOn(today.plusDays(1)).size; assertTrue(tomorrow > 0)
        listOf("Mostra gli appuntamenti di domani" to true, "Show tomorrow's appointments" to false).forEach { (q, i) -> ask(q, i).let { assertEquals(q, tomorrow, it.rows.size); assertTrue(it.text, it.text.startsWith("$tomorrow app")) } }
        val due = demo.reminders(today).count { it.work == Work.INSPECTION && it.state != ReminderState.BOOKED && it.due.date.take(7) <= "2027-01" }
        listOf("Which customers need an inspection this month?" to false, "Quali clienti hanno la revisione questo mese?" to true).forEach { (q, i) -> assertEquals(q, due, ask(q, i).rows.size) }
        listOf("Quanto ho guadagnato questo mese?" to true, "How much did I earn this month?" to false).forEach { (q, i) -> assertTrue(ask(q, i).text, Texts.euro(demo.income("2027-01"), i) in ask(q, i).text) }
        assertTrue(Texts.euro(demo.income("2026-12")) in ask("Quanto ho incassato il mese scorso?").text)
        listOf("Which customers have unpaid bills?", "Quali clienti devono ancora pagare?", "chi non ha pagato").forEach { assertEquals(it, demo.unpaid().size, ask(it).rows.size) }
        listOf("Show customers who haven't returned for six months", "Chi non torna da sei mesi?", "clienti inattivi").forEach { assertEquals(it, Retention.inactive(demo, today).size, ask(it).rows.size) }; assertTrue(Retention.inactive(demo, today).isNotEmpty())
        assertEquals(demo.jobs.count { it.stage.inside }, ask("Quali auto sono in officina?").rows.size); assertEquals(demo.low().size, ask("Quali ricambi stanno finendo?").rows.size)
        assertEquals("says that it does not understand", Assistant.EXAMPLES.size, ask("Che tempo fa?").rows.size)
        // Every example that the app shows must be understood.
        Assistant.EXAMPLES.forEach { (i, e) -> listOf(i to true, e to false).forEach { (q, l) -> assertFalse(q, ask(q, l).text.let { "Non ho capito" in it || "did not understand" in it }) } }
    }

    @Test fun assistant_proposes_andNeverActs() {
        val g = Garage().saveClient(Client("c", "Mario Bianchi", "+390000000001"), today).saveCar(Car("a", "c", "AB123CD"), today)
        listOf("Create an appointment for Mario tomorrow at 10", "Crea un appuntamento per Mario domani alle 10", "prenota Mario domani alle dieci").forEach { q -> val p = Assistant.ask(q, g, now, true).proposal as Proposal.Book; assertEquals(q, "2027-01-05T10:00", p.job.starts); assertEquals(1, g.book(p.job, now).jobs.size) }
        assertEquals(Work.BRAKES, (Assistant.ask("Fissa un appuntamento per Mario venerdì alle 15:30 per i freni", g, now, true).proposal as Proposal.Book).job.let { assertEquals("2027-01-08T15:30", it.starts); it.work })
        val busy = g.saveClient(Client("d", "Anna"), today).saveCar(Car("b", "d", "EF456GH"), today).book(Job("x", "b", Work.REPAIR, "2027-01-05T10:00"), now)
        Assistant.ask("Crea un appuntamento per Mario domani alle 10", busy, now, true).let { assertNull(it.proposal); assertTrue(it.text, "occupato" in it.text && "Primi orari liberi" in it.text) }
        assertNull(Assistant.ask("Crea un appuntamento per Zeno domani alle 10", g, now, true).proposal); assertTrue("A che ora?" in Assistant.ask("Crea un appuntamento per Mario domani", g, now, true).text)
        listOf("Prepare a quotation for an oil change", "Prepara un preventivo per il cambio olio").forEach { q -> val p = Assistant.ask(q, demo, now, true).proposal as Proposal.Quote; assertEquals("", p.carId); assertTrue(p.lines.any { "Olio" in it.text && it.price == 95_000L }) }
        assertEquals("a", (Assistant.ask("Prepara un preventivo per Mario, tagliando", g, now, true).proposal as Proposal.Quote).carId)
        val debt = g.walkIn(Job("j", "a", Work.REPAIR, "", lines = listOf(Line("x", price = 1_000_000))), now).finish("j", null, Due(), now)
        (Assistant.ask("Mario ha pagato 50 euro con la carta", debt, now, true).proposal as Proposal.Pay).let { assertEquals(5_000, it.cents); assertEquals(Method.CARD, it.method) }
        assertTrue(Assistant.ask("Annulla l'appuntamento di Anna", busy, now, true).proposal is Proposal.Cancel); assertTrue(Assistant.ask("Scrivi a Mario", debt, now, true).proposal is Proposal.Write)
    }

    @Test fun assistant_readsDatesAndTimes() {
        mapOf("domani" to "2027-01-05", "dopodomani" to "2027-01-06", "venerdi" to "2027-01-08", "monday" to "2027-01-11", "il 15 gennaio" to "2027-01-15", "15/1" to "2027-01-15", "3/1" to "2028-01-03", "january 20" to "2027-01-20", "20/02/2027" to "2027-02-20").forEach { (t, d) -> assertEquals(t, d, "${Assistant.day(t, today)}") }
        mapOf("alle 10" to "10:00", "alle 9 e mezza" to "09:30", "at 3 pm" to "15:00", "alle dieci" to "10:00", "alle 15.30" to "15:30", "14:45" to "14:45", "alle 4 del pomeriggio" to "16:00").forEach { (t, h) -> assertEquals(t, LocalTime.parse(h), Assistant.time(t)) }; assertNull(Assistant.time("domani"))
    }

    @Test fun messages_needConsent_andHaveNoGaps() {
        val g = demo; val c = g.client("c0"); val a = g.car("a0")
        Mail.entries.forEach { m -> val t = Templates.write(m, g, c.copy(consent = true, marketing = true), a, g.jobs.first { it.carId == "a0" }, g.docs.first(), Work.SERVICE); assertFalse(t, "{" in t); assertTrue(t, "Mario Bianchi" in t) }
        fun refused(m: Mail, who: Client) = assertThrows(Refused::class.java) { Templates.write(m, g, who, a) }
        refused(Mail.SERVICE, c.copy(consent = false)); refused(Mail.PROMO, c.copy(marketing = false)); refused(Mail.REVIEW, c.copy(marketing = false)); refused(Mail.READY, c.copy(phone = "")); refused(Mail.READY, c.copy(phone = "3331234567"))
        Templates.write(Mail.READY, g, c.copy(consent = false, marketing = false), a, g.jobs.first { it.carId == "a0" })
        assertEquals("Ciao Mario Bianchi", Templates.write(Mail.READY, g.configure(g.settings.copy(templates = mapOf("READY" to "Ciao {cliente}"))), c, a, g.jobs.first { it.carId == "a0" }))
    }

    @Test fun demo_isComplete_onEveryDay() {
        val days = (0L..27).map { today.plusDays(it * 13) } + listOf(LocalDate.parse("2027-01-10"), LocalDate.parse("2028-02-29"), LocalDate.parse("2027-08-01"))
        for (d in days) for (h in listOf(7, 12, 20)) { val g = Demo.build(d.atTime(h, 0)); val at = d.atTime(h, 0)
            assertEquals(g, Store.read(Store.json(g).toString())); assertTrue(g.jobs.size > 80); assertTrue("$d ${g.jobs.count { it.stage == Stage.BOOKED }}", g.jobs.count { it.stage == Stage.BOOKED } >= 8); assertTrue("$d", g.overdue(d).isNotEmpty() && g.upcoming(d).isNotEmpty() && g.unpaid().isNotEmpty() && Retention.inactive(g, d).isNotEmpty() && g.low().isNotEmpty())
            assertTrue(g.parts.all { p -> g.stock(p.id) >= 0 }); assertTrue(Retention.ideas(g, at).map { it.mail }.toSet().size >= 4); assertTrue(Retention.insights(g, d).size >= 4)
            assertTrue("fictional numbers only", g.clients.all { it.phone.startsWith("+39000") } && g.suppliers.all { it.phone.startsWith("+390000") }) }
        val y = demo.result("2026"); println("Demo 2026: revenue ${Texts.euro(y.revenue)}, parts ${Texts.euro(y.parts)}, costs ${Texts.euro(y.costs)}, profit ${Texts.euro(y.profit)}; jobs ${demo.jobs.size}; January ${Texts.euro(demo.income("2027-01"))}"); assertTrue(y.profit > 0)
    }

    @Test fun csv_goesOutAndIn() {
        val out = Csv.clients(demo); val back = Csv.import(out, Garage(), today); assertEquals(demo.clients.size, back.clients); assertEquals(demo.cars.size, back.cars); assertEquals(0, back.skipped.size)
        assertEquals(demo.clients.map { it.name to it.consent }, back.garage.clients.map { it.name to it.consent }); assertEquals(demo.car("a0").due(Work.INSPECTION).date, back.garage.cars.first { it.plate == demo.car("a0").plate }.due(Work.INSPECTION).date)
        val twice = Csv.import(out, back.garage, today); assertEquals(0 to 0, twice.clients to twice.cars); assertEquals(back.garage, twice.garage)
        val other = Csv.import("Name,Phone,Plate,Consent\n\"Rossi, Ugo\",333 1234567,ZZ 000 ZZ,\nBad,12,,\n", Garage(), today); assertEquals("Rossi, Ugo", other.garage.clients.single().name); assertEquals("+393331234567", other.garage.clients.single().phone); assertFalse("no consent unless the file says so", other.garage.clients.single().consent); assertEquals(1, other.skipped.size)
        val evil = Csv.clients(Garage().saveClient(Client("c", "=HYPERLINK(\"x\")", "+390000000001"), today)); assertTrue(evil, "'=HYPERLINK" in evil); assertTrue(";+390000000001;" in evil)
        listOf(Csv.payments(demo), Csv.expenses(demo), Csv.docs(demo), Csv.parts(demo)).forEach { assertTrue(Csv.read(it).let { r -> r.size > 5 && r.all { x -> x.size == r[0].size } }) }; assertTrue("1,00" in Csv.parts(demo) || "," in Csv.parts(demo))
    }

    @Test fun plates_areFound() {
        assertEquals("AB123CD", Plate.find("I\nAB 123 CD\n2019 BA").first()); assertEquals("AB123CD", Plate.find("AB·123·CD").first()); assertEquals("FG508ZK", Plate.find("FG 5O8 ZK").first()); assertEquals("GB120AZ", Plate.find("6B12OAZ").first()); assertEquals(emptyList<String>(), Plate.find("Officina Bari 2027"))
    }

    @Test fun regularVisits_arePredicted() {
        fun at(vararg d: String) = Garage().saveClient(Client("c", "A"), today).saveCar(Car("a", "c", "P"), today).let { g -> g.copy(jobs = d.mapIndexed { i, x -> Job("$i", "a", Work.OIL, "${x}T10:00", stage = Stage.PAID, readyOn = x, deliveredOn = x) }) }
        val g = at("2024-01-21", "2025-01-20", "2026-01-20")
        assertEquals(Work.OIL to LocalDate.parse("2027-01-20"), Retention.repeat(g, g.car("a"), today))
        assertNull("two visits are not enough", Retention.repeat(at("2025-01-20", "2026-01-20"), at().car("a"), today))
    }
}
