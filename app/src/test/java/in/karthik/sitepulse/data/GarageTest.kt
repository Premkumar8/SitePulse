package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Invented people and plates only. */
class GarageTest {
    private val today = LocalDate.parse("2027-01-01"); private val now = today.atTime(9, 0)
    private val anna = GarageClient("c1", "Anna Prova", "+39 333 000 0001", consent = true)
    private val panda = GarageCar("a1", "", "ab 123-cd", "Fiat Panda", 50_000, inspectionDue = "2027-01-20", serviceDue = "2026-12-20")
    private val garage = Garage().saveCar(anna, panda, today)
    private fun refused(part: String, block: () -> Unit) { val e = assertThrows(GarageRefused::class.java) { block() }; assertTrue(e.en, part in e.en); assertTrue(e.it.isNotEmpty()) }
    private fun visit(id: String, car: String, at: String, work: GarageWork = GarageWork.REPAIR, minutes: Int = 60) = GarageVisit(id, car, work, "2027-01-04T$at", minutes)
    private fun two(bays: Int = 1) = garage.saveCar(GarageClient("c2", "Bruno Prova"), GarageCar("a2", "", "EF456GH"), today).saveCar(GarageClient("c3", "Carla Prova"), GarageCar("a3", "", "IJ789KL"), today).withBays(bays)

    @Test
    fun customersAndCars_areChecked() {
        assertEquals("AB123CD", garage.car("a1").plate); assertEquals("+393330000001", garage.client("c1").phone); assertEquals("2027-01-01", garage.client("c1").consentOn)
        refused("name") { garage.saveCar(anna.copy(id = "x", name = " "), panda.copy(id = "y", plate = "ZZ"), today) }
        refused("already saved for Anna") { garage.saveCar(GarageClient("x", "Other"), GarageCar("y", "", "AB 123 CD"), today) }
        refused("country code") { garage.saveCar(anna.copy(phone = "12"), panda, today) }
        refused("country code") { garage.saveCar(anna.copy(phone = "3330000001"), panda, today) }
        refused("need a phone") { garage.saveCar(anna.copy(phone = ""), panda, today) }
        refused("date") { garage.saveCar(anna, panda.copy(serviceDue = "2027-02-29"), today) }
        refused("plate") { garage.saveCar(anna, panda.copy(plate = " - "), today) }
        val second = garage.saveCar(anna, GarageCar("a9", "", "XX000XX"), today.plusDays(5))
        assertEquals(1, second.clients.size); assertEquals(2, second.cars.size); assertEquals("the day of the consent stays", "2027-01-01", second.client("c1").consentOn)
        assertEquals("a new number needs a new consent date", "2027-01-06", garage.saveCar(anna.copy(phone = "+393330000002"), panda, today.plusDays(5)).client("c1").consentOn)
        assertEquals("", garage.saveCar(anna.copy(consent = false), panda, today).client("c1").consentOn)
    }

    @Test
    fun reminders_followDates_consent_andMessages() {
        fun states(g: Garage, day: LocalDate = today) = g.reminders(day).associate { it.work to it.state }
        assertEquals(mapOf(GarageWork.SERVICE to ReminderState.OVERDUE, GarageWork.INSPECTION to ReminderState.SOON), states(garage))
        assertEquals(ReminderState.LATER, states(garage, today.minusDays(13))[GarageWork.INSPECTION])
        val told = garage.tell("a1", GarageWork.SERVICE, true)
        assertEquals(ReminderState.WAITING, states(told)[GarageWork.SERVICE]); assertEquals("only this work", ReminderState.SOON, states(told)[GarageWork.INSPECTION])
        assertEquals("a new date needs a new message", ReminderState.SOON, states(told.saveCar(anna, told.car("a1").copy(serviceDue = "2027-01-15"), today))[GarageWork.SERVICE])
        assertEquals(setOf(ReminderState.NO_CONSENT), states(garage.saveCar(anna.copy(consent = false), panda, today)).values.toSet())
        assertEquals(2, garage.notices(today).size); assertEquals(1, told.notices(today).size)
        assertFalse(garage.notices(today).any { "Anna" in it || "AB123" in it })
    }

    @Test
    fun appointments_neverOverlap_moreThanTheBays() {
        val g = two().book(visit("v1", "a1", "10:00"), now)
        refused("taken") { g.book(visit("v2", "a2", "10:05"), now) }
        refused("taken") { g.book(visit("v2", "a2", "09:30", minutes = 31), now) }
        assertEquals("directly after is fine", 2, g.book(visit("v2", "a2", "11:00"), now).diary().size)
        assertEquals("directly before is fine", 2, g.book(visit("v2", "a2", "09:00"), now).diary().size)
        refused("future") { g.book(visit("v2", "a2", "10:00"), now.plusDays(30)) }; refused("date and time") { g.book(visit("v2", "a2", "x"), now) }; refused("15 to 600") { g.book(visit("v2", "a2", "15:00", minutes = 5), now) }
        assertEquals("moving the same appointment", "2027-01-04T10:30", g.book(visit("v1", "a1", "10:30"), now).visit("v1").starts)
        val bays = two(2).book(visit("v1", "a1", "10:00"), now).book(visit("v2", "a2", "10:30"), now)
        refused("taken") { bays.book(visit("v3", "a3", "10:45"), now) }; refused("already has") { bays.book(visit("v3", "a1", "10:45"), now) }
        // Two short jobs one after the other use one bay, so the second bay is free the whole time.
        val row = two(2).book(visit("v1", "a1", "10:00", minutes = 30), now).book(visit("v2", "a2", "10:30", minutes = 30), now)
        assertEquals(3, row.book(visit("v3", "a3", "10:00"), now).diary().size)
        val s = garage.book(visit("s1", "a1", "10:00", GarageWork.SERVICE), now)
        refused("already an appointment") { s.book(visit("s2", "a1", "15:00", GarageWork.SERVICE), now) }
        assertEquals(ReminderState.BOOKED, s.reminders(today).first { it.work == GarageWork.SERVICE }.state)
        assertEquals("a cancelled one frees the time", ReminderState.OVERDUE, s.cancel("s1").reminders(today).first { it.work == GarageWork.SERVICE }.state)
        assertEquals(1, s.cancel("s1").book(visit("s2", "a1", "10:00", GarageWork.SERVICE), now).diary().size)
    }

    @Test
    fun finishedJob_countsMoney_andSetsTheNextDate() {
        val g = garage.book(visit("s1", "a1", "10:00", GarageWork.SERVICE), now); val day = LocalDate.parse("2027-01-04")
        refused("amount") { g.finish("s1", "-5", null, "", "", day) }; refused("amount") { g.finish("s1", "1.234", null, "", "", day) }
        refused("50000 km") { g.finish("s1", "80", 49_999, "", "", day) }; refused("future") { g.finish("s1", "80", null, "", "2027-01-04", day) }
        val done = g.finish("s1", "119,95", 61_000, " Oil ", Garage.next(GarageWork.SERVICE, day), day)
        assertEquals(11_995, done.income("2027-01")); assertEquals(0, done.income("2026")); assertEquals("€ 119,95", Garage.euro(done.income()))
        assertEquals(61_000, done.car("a1").km); assertEquals("2028-01-04", done.car("a1").serviceDue); assertEquals("the other date stays", "2027-01-20", done.car("a1").inspectionDue)
        assertEquals("Oil", done.history("a1").single().note); assertEquals(ReminderState.LATER, done.reminders(day).first { it.work == GarageWork.SERVICE }.state)
        refused("already closed") { done.finish("s1", "1", null, "", "", day) }; refused("already closed") { done.cancel("s1") }; refused("already closed") { done.book(visit("s1", "a1", "12:00"), now) }
        assertEquals(12_000, done.correct("s1", "120").income())
        val walk = garage.walkIn(GarageVisit("w1", "a1", GarageWork.REPAIR, "", note = "Lamp"), "15", null, "", now)
        assertEquals(1_500, walk.income("2027-01-01")); assertEquals("2026-12-20", walk.car("a1").serviceDue); assertEquals(walk, Garage.read(walk.json().toString()))
        assertEquals("2029-01-04", Garage.next(GarageWork.INSPECTION, day)); assertEquals("", Garage.next(GarageWork.REPAIR, day))
    }

    @Test
    fun search_deleting_andBackup() {
        val g = two().book(visit("v1", "a1", "10:00"), now)
        listOf("anna", "panda", "AB 123", "ab123cd", "333 0000001").forEach { assertEquals(it, listOf("a1"), g.find(it).map(GarageCar::id)) }
        assertEquals(3, g.find("").size); assertEquals(0, g.find("nobody").size)
        val less = g.deleteCar("a1"); assertEquals(listOf("c2", "c3"), less.clients.map { it.id }); assertEquals(0, less.visits.size)
        assertEquals(g, Garage.read(g.json().toString()))
        refused("damaged") { Garage.read("{}") }
        refused("damaged") { Garage.read(g.json().put("clients", JSONArray()).toString()) }
        refused("damaged") { Garage.read(g.json().toString().replace("REPAIR", "WASH")) }
    }

    @Test
    fun entriesOfBuild86_becomeCustomersCarsAndHistory() {
        fun row(name: String, car: String, inspection: Boolean, due: String, booking: String = "", finished: String = "", paid: Long = 0, contacted: Boolean = false) = JSONObject().put("id", "$name$due").put("name", name).put("car", car).put("phone", "+39000000000")
            .put("inspection", inspection).put("consent", true).put("due", due).put("contacted", contacted).put("booking", booking).put("paid", paid).put("finished", finished)
        val g = Garage.fromBuild86(JSONArray(listOf(row("Anna", "Fiat Panda ab123cd", false, "2027-06-01", contacted = true), row("Anna", "AB 123 CD", false, "2026-06-01", "2026-06-02T10:00", "2026-06-02", 9_900),
            row("Anna", "AB123CD", true, "2027-03-01", "2027-02-20T09:00"), row("Bruno", "Vespa", false, "2027-04-01"))).toString())
        assertEquals(listOf("Anna", "Bruno"), g.clients.map { it.name }); assertEquals(setOf("AB123CD", "VESPA"), g.cars.map { it.plate }.toSet())
        val a = g.cars.first { it.plate == "AB123CD" }
        assertEquals("2027-06-01", a.serviceDue); assertTrue(a.told(GarageWork.SERVICE)); assertEquals("2027-03-01", a.inspectionDue)
        assertEquals(9_900, g.income("2026")); assertEquals(1, g.diary().size); assertEquals(1, g.history(a.id).size)
    }
}
