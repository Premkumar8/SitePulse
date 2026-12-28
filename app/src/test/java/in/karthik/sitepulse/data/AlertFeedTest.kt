package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertFeedTest {
    private val min = 60_000L
    private val t = 1_800_000_000_000L

    @Test
    fun nextRequest_comesShortlyAfterTheNextBackendCheck() {
        assertEquals(t + 16 * min, PollPlan.nextAt(t + min, t))
        // Too close for a sleeping phone, so the check after that one is used.
        assertEquals(t + 31 * min, PollPlan.nextAt(t + 10 * min, t))
        // The exact moment counts as reachable.
        assertEquals(t + 16 * min, PollPlan.nextAt(t + 7 * min, t))
    }

    @Test
    fun missedBackendChecks_keepTheRhythm_andAnOldHeartbeatIsIgnored() {
        assertEquals(t + 61 * min, PollPlan.nextAt(t + 50 * min, t))
        assertEquals(t + 200 * min + PollPlan.BACKEND_PERIOD, PollPlan.nextAt(t + 200 * min, t))
        assertEquals(t + PollPlan.BACKEND_PERIOD, PollPlan.nextAt(t, null))
        assertEquals(t + PollPlan.BACKEND_PERIOD, PollPlan.nextAt(t, t + 30 * min))
    }

    @Test
    fun nextRequest_isAlwaysInTheFuture_andNeverMoreThanTwoPeriodsAway() {
        for (offset in 0..120) {
            val now = t + offset * min
            val wait = PollPlan.nextAt(now, t) - now
            assertTrue("$offset: $wait", wait >= PollPlan.SHORTEST && wait < 2 * PollPlan.BACKEND_PERIOD)
        }
    }

    @Test
    fun gaps_countOnlySuccessfulAutomaticRequests() {
        val log = PollLog(MemoryStore())
        assertNull(log.longestGap(0, t))
        log.add(Poll(t, Wake.ALARM, true, 0))
        log.add(Poll(t + 20 * min, Wake.OPENED, true, 0))
        log.add(Poll(t + 25 * min, Wake.ALARM, false, 0, "no network"))
        log.add(Poll(t + 40 * min, Wake.WORKER, true, 1))
        assertEquals(40 * min, log.longestGap(t, t + 50 * min))
        assertEquals(60 * min, log.longestGap(t, t + 100 * min))
        assertEquals(0, log.failures())
        assertEquals("no network", log.all()[1].detail)
    }

    @Test
    fun arrival_isOnlyHandsFree_whenNobodyTouchedThePhone() {
        val closed = Arrival(Wake.ALARM, appOnScreen = false, locked = true, asleep = true, delayMs = 3 * min)
        assertTrue(closed.handsFree)
        assertEquals("Arrived by itself (timer): app closed, phone locked, deep sleep, 3 min after the backend reported it", closed.text())
        assertFalse(closed.copy(appOnScreen = true).handsFree)
        assertFalse(closed.copy(wake = Wake.MANUAL).handsFree)
        assertFalse(closed.copy(wake = Wake.OPENED).handsFree)
    }

    @Test
    fun sameBackendMessage_isShownOnce_andTestsIgnoreQuietHours() {
        val alerts = AlertStore(MemoryStore())
        alerts.quietHours = QuietHours(0, 23)
        var shown = 0
        val test = Alert("backend-2-5", t, "TEST", "Test", "", "Backend", arrival = "x", handsFree = true)
        repeat(2) { assertEquals(Delivery.SHOWN, alerts.deliver(test, 12) { shown++; true }) }
        assertEquals(1, shown)
        assertEquals("x", alerts.all().single().arrival)
        assertTrue(alerts.all().single().handsFree)
    }
}
