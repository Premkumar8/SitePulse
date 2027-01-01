package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsTest {
    private val alerts = AlertStore(MemoryStore())
    private var shown = 0
    private fun alert(title: String = "A: down", severity: String = "HIGH", source: String = "phone", at: Long = 0, site: String? = "https://a/") =
        Alert("$source$title$at", at, severity, title, "", source, site)
    private fun send(alert: Alert, hour: Int = 12) = alerts.deliver(alert, hour) { shown++; true }

    @Test
    fun sameOutageFromPhoneAndBackend_soundsOnce() {
        assertEquals(Delivery.SHOWN, send(alert()))
        assertEquals(Delivery.DUPLICATE, send(alert(source = "backend", at = 60_000)))
        assertEquals(Delivery.SHOWN, send(alert(source = "backend", at = AlertStore.DUPLICATE_MS + 1)))
        assertEquals(2, shown)
        assertEquals(3, alerts.all().size)
    }

    @Test
    fun quietHours_silenceEverythingButOutages_acrossMidnight() {
        alerts.quietHours = QuietHours(22, 7)
        assertEquals(Delivery.QUIET_HOURS, send(alert("1"), 23))
        assertEquals(Delivery.QUIET_HOURS, send(alert("2"), 6))
        assertEquals(Delivery.SHOWN, send(alert("3"), 7))
        assertEquals(Delivery.SHOWN, send(alert("4", "CRITICAL"), 3))
        assertEquals(QuietHours(22, 7), alerts.quietHours)
    }

    @Test
    fun siteSettings_apply() {
        alerts.setLevel("https://a/", AlertLevel.CRITICAL)
        assertEquals(Delivery.SITE_SETTING, send(alert("1")))
        assertEquals(Delivery.SHOWN, send(alert("2", "CRITICAL")))
        alerts.setLevel("https://a/", AlertLevel.NONE)
        assertEquals(Delivery.SITE_SETTING, send(alert("3", "CRITICAL")))
        assertEquals(Delivery.SHOWN, send(alert("4", site = null)))
    }

    @Test
    fun blockedNotifications_areRecordedHonestly_andReadStateIsKept() {
        assertEquals(Delivery.BLOCKED, alerts.deliver(alert(), 12) { false })
        assertEquals(1, alerts.unread())
        alerts.markAllRead()
        assertEquals(0, alerts.unread())
        assertTrue(alerts.all().single().read)
    }
}
