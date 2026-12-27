package `in`.karthik.sitepulse.data

import `in`.karthik.sitepulse.data.FakeProbe.Companion.broken
import `in`.karthik.sitepulse.data.FakeProbe.Companion.page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteDoctorTest {
    private val probe = FakeProbe()
    private fun diagnose(profile: SiteProfile = probe.profile()) = probe.doctor().diagnose(profile)

    @Test
    fun allChecksPass_isHealthy_with100() {
        val report = diagnose()
        assertEquals(HealthState.HEALTHY, report.state)
        assertTrue(report.findings.all { it.healthy })
        assertEquals(100, report.score)
        assertNull(report.diagnosis)
        assertEquals(1, report.attempts)
    }

    @Test
    fun homepageOk_butBackend500_isDegraded_andExplained() {
        listOf("api/items", "api/categories", "api/settings").forEach {
            probe.routes[it] = page("db error: password authentication failed", 500)
        }
        val report = diagnose()

        assertEquals(HealthState.DEGRADED, report.state)
        assertEquals("DEGRADED — Restaurant menu unavailable", report.headline)
        assertEquals(200, report.homepageCode)
        assertEquals(2, report.attempts)
        assertEquals(10, report.score)
        assertTrue(report.diagnosis!!.confirmed.contains("backend fails"))
        // A paused database is only ever a suspicion here.
        assertFalse(report.diagnosis!!.confirmed.contains("paused"))
        assertTrue(report.diagnosis!!.suspected!!.contains("only the database provider can confirm"))
        assertFalse(report.toJson().toString().contains("password"))
    }

    @Test
    fun oneBadAnswer_thatPassesOnRetry_isHealthy() {
        probe.beforeHomepage = { n -> probe.routes[""] = if (n == 1) page("", 502) else page("Amutha") }
        val report = diagnose()
        assertEquals(HealthState.HEALTHY, report.state)
        assertEquals(2, report.attempts)
    }

    @Test
    fun badApiData_isDegraded() {
        val bad = mapOf(
            "[]" to FailureCause.EMPTY_DATA,
            "<!DOCTYPE html><html>" to FailureCause.NOT_JSON,
            "[{\"name\":" to FailureCause.INVALID_JSON,
            """[{"price":10}]""" to FailureCause.MISSING_FIELDS,
            """[{"name":"  "}]""" to FailureCause.MISSING_FIELDS,
            "" to FailureCause.EMPTY_BODY,
        )
        bad.forEach { (body, cause) ->
            probe.routes["api/items"] = page(body)
            val report = diagnose()
            assertEquals(body, HealthState.DEGRADED, report.state)
            assertEquals(body, cause, report.findings.first { it.failed }.cause)
            assertEquals(body, 60, report.score)
        }
    }

    @Test
    fun emptySettingsObject_andMissingEndpoint_areDegraded() {
        probe.routes["api/settings"] = page("{}")
        assertEquals("DEGRADED — Restaurant settings unavailable", diagnose().headline)
        probe.routes.remove("api/settings")
        assertEquals(HealthState.DEGRADED, diagnose().state)
    }

    @Test
    fun expiredApiToken_isExplainedAsAccessProblem() {
        probe.routes["api/items"] = page("{}", 401)
        assertTrue(diagnose().diagnosis!!.confirmed.contains("refuses access"))
    }

    @Test
    fun homepage500_isDown_withScore0() {
        probe.routes[""] = page("", 500)
        val report = diagnose()
        assertEquals(HealthState.DOWN, report.state)
        assertEquals(0, report.score)
    }

    @Test
    fun networkFailures_areDown_withTheirOwnCause() {
        listOf(FailureCause.TLS, FailureCause.TIMEOUT, FailureCause.CONNECTION).forEach {
            probe.routes[""] = broken(it)
            val report = diagnose()
            assertEquals(HealthState.DOWN, report.state)
            assertEquals(it, report.findings.first { f -> f.failed }.cause)
        }
        probe.addresses = null
        assertEquals("DOWN — Domain name not found", diagnose().headline)
    }

    @Test
    fun phoneOffline_isNotAnOutage() {
        probe.addresses = null
        probe.phoneOnline = false
        val report = diagnose()
        assertEquals(HealthState.MONITORING_UNAVAILABLE, report.state)
        assertNull(report.score)
    }

    @Test
    fun missingExpectedText_andErrorPage_areDegraded() {
        probe.routes[""] = page("<html>Coming soon</html>")
        assertEquals(HealthState.DEGRADED, diagnose().state)
        probe.routes[""] = page("<h1>Amutha</h1> Application error: a client-side exception")
        assertEquals("DEGRADED — Website showing an error page", diagnose().headline)
    }

    @Test
    fun errorTextInsideScripts_isIgnored() {
        probe.routes[""] = page("<script>show('Internal Server Error')</script><h1>Amutha</h1>")
        assertEquals(HealthState.HEALTHY, diagnose().state)
    }

    @Test
    fun loginPage_isAFailureOnlyWhenNotExpected() {
        probe.routes[""] = page("Sign in to Amutha", finalUrl = "https://restaurant.example/login")
        assertEquals(HealthState.AUTH_REQUIRED, diagnose().state)
        assertEquals(HealthState.HEALTHY, diagnose(probe.profile().copy(loginPageExpected = true)).state)
        probe.routes[""] = page("", 401)
        assertEquals("AUTHENTICATION REQUIRED — Access refused", diagnose(probe.profile().copy(loginPageExpected = true)).headline)
    }

    @Test
    fun slowButValidMenu_isSlow_notUnavailable() {
        probe.routes["api/items"] = page("""[{"name":"Idli"}]""", ms = 9000)
        val report = diagnose()
        assertEquals(HealthState.SLOW, report.state)
        assertEquals("SLOW — Menu items API is slow", report.headline)
        assertEquals(95, report.score)
    }

    @Test
    fun certificateNearExpiry_isAWarning() {
        probe.routes[""] = page("Amutha", cert = probe.now + 5 * 86_400_000L)
        val report = diagnose()
        assertEquals(HealthState.HEALTHY, report.state)
        assertEquals("HEALTHY — SSL certificate expires soon", report.headline)
        assertEquals(90, report.score)
    }

    @Test
    fun redirects_areValidated() {
        probe.routes[""] = page("Amutha", finalUrl = "https://parked.example/")
        assertTrue(diagnose().findings.any { it.cause == FailureCause.WRONG_HOST && it.warning })
        probe.routes[""] = page("Amutha", finalUrl = "http://restaurant.example/")
        assertEquals(HealthState.DEGRADED, diagnose().state)
        probe.routes[""] = page("Amutha", finalUrl = "https://www.restaurant.example/")
        assertEquals(HealthState.HEALTHY, diagnose().state)
    }

    @Test
    fun oldResult_isShownAsStale() {
        val report = diagnose()
        assertEquals(HealthState.HEALTHY, report.displayState(probe.now + 60 * 60_000, 60))
        assertEquals(HealthState.STALE_DATA, report.displayState(probe.now + 4 * 60 * 60_000, 60))
    }
}
