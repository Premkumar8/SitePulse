package `in`.karthik.sitepulse.ui

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GarageTest {
    private val today = LocalDate.of(2027,1,1)
    private val job = GarageJob(name = "Test", car = "Auto", due = "2027-01-05")
    @Test fun consentAndDates() {
        assertTrue(job.valid())
        assertFalse(job.copy(consent = true).valid())
        assertFalse(job.copy(due = "2027-02-29").valid())
        assertEquals(3, job.group(today))
        val ready = job.copy(phone = "+39000000000", consent = true)
        assertEquals(1, ready.group(today))
        assertEquals(0, ready.group(today.plusDays(5)))
        assertEquals(2, ready.copy(contacted = true).group(today))
        assertEquals(6, ready.group(today.minusDays(40)))
    }
    @Test fun bookingConflicts() {
        val slot = "2027-01-04T10:00"
        val diary = listOf(job.copy(booking = slot))
        assertFalse(job.copy(id = "other").canBook(slot, diary, today.atStartOfDay()))
        assertTrue(job.canBook(slot, diary, today.atStartOfDay()))
        assertFalse(job.canBook(slot, diary, today.plusDays(5).atStartOfDay()))
    }
    @Test fun receiptRoundTrip() {
        val booked = job.copy(booking = "2027-01-01T10:00")
        assertNull(job.complete("5", today))
        assertNull(booked.complete("-10", today))
        assertNull(booked.complete("1.234", today))
        val paid = booked.complete("19,95", today)!!
        assertEquals(1995L, paid.paid)
        assertEquals(5, paid.group(today))
        assertNull(paid.complete("2", today))
        assertEquals(listOf(paid), readGarage(JSONArray(listOf(paid.json())).toString()))
    }
}
