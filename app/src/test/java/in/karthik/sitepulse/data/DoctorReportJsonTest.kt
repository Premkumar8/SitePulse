package `in`.karthik.sitepulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class DoctorReportJsonTest {
    @Test
    fun reportSurvivesJsonRoundTrip() {
        val report = DoctorReport(
            siteName = "Amutha Surabi",
            state = HealthState.DEGRADED,
            findings = listOf(
                Finding("Homepage", true, "HTTP 200 in 120 ms"),
                Finding("Menu items", false, "HTTP 500", "Restaurant menu unavailable"),
            ),
            homepageCode = 200,
            responseMs = 120,
            checkedAt = 1_700_000_000_000,
        )

        val restored = JSONObject(report.toJson().toString()).toDoctorReport()

        assertEquals(report, restored)
        assertEquals("DEGRADED — Restaurant menu unavailable", restored.headline)
    }
}
