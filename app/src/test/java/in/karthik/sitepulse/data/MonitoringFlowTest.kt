package `in`.karthik.sitepulse.data

import `in`.karthik.sitepulse.data.FakeProbe.Companion.page
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real runner, store, incident engine and doctor together. Only the network is simulated. */
class MonitoringFlowTest {
    private val probe = FakeProbe()
    private val store = SiteStore(MemoryStore())
    private val site = Site(probe.base, "Restaurant")
    private val runner = CheckRunner(probe.doctor())

    init {
        store.saveProfile(site, probe.profile())
    }

    private fun breakMenu() { probe.routes["api/items"] = page("", 500) }
    private fun fixMenu() { probe.routes["api/items"] = page("""[{"name":"Idli"}]""") }

    /** Milestone 1 acceptance test. */
    @Test
    fun homepage200_withBackend500_opensAnIncident() {
        breakMenu()
        val check = runner.run(store, site)

        assertEquals(200, check.report.homepageCode)
        assertEquals(IncidentChange.OPENED, check.outcome.change)
        val incident = store.activeIncident(site.url)!!
        assertEquals("Restaurant menu unavailable", incident.title)
        assertEquals(Severity.HIGH, incident.severity)
        assertNotNull(incident.diagnosis)
        assertEquals(false, store.latest(site.url)!!.ok)
    }

    @Test
    fun repeatedFailure_keepsOneIncident_andDoesNotAlertAgain() {
        breakMenu()
        runner.run(store, site)
        val second = runner.run(store, site)
        assertEquals(IncidentChange.NONE, second.outcome.change)
        assertEquals(1, store.incidents().size)
        assertEquals(2, store.incidents().single().failedChecks)
    }

    @Test
    fun recovery_isVerifiedBeforeResolving() {
        breakMenu()
        runner.run(store, site)
        fixMenu()
        val check = runner.run(store, site)
        assertEquals(IncidentChange.RESOLVED, check.outcome.change)
        val incident = store.incidents().single()
        assertEquals(IncidentStatus.RESOLVED, incident.status)
        assertEquals(3, incident.timeline.size)
        assertEquals(HealthState.HEALTHY, check.report.state)
        assertNull(store.activeIncident(site.url))
    }

    @Test
    fun recoveryThatFailsVerification_staysOpen() {
        val report = probe.doctor().diagnose(probe.profile())
        breakMenu()
        runner.run(store, site)
        assertEquals(IncidentChange.RECOVERING, store.updateIncident(site, report, false).change)
        val again = runner.run(store, site)
        assertEquals(IncidentChange.UPDATED, again.outcome.change)
        assertEquals(IncidentStatus.OPEN, store.incidents().single().status)
    }

    @Test
    fun offlinePhone_changesNeitherIncidentsNorUptime() {
        breakMenu()
        runner.run(store, site)
        val uptime = store.uptime(site.url)
        probe.addresses = null
        probe.phoneOnline = false
        val check = runner.run(store, site)
        assertEquals(HealthState.MONITORING_UNAVAILABLE, check.report.state)
        assertEquals(uptime, store.uptime(site.url))
        assertEquals(IncidentStatus.OPEN, store.activeIncident(site.url)!!.status)
    }

    @Test
    fun maintenance_opensNoIncident_andLeavesUptimeAlone() {
        store.saveProfile(site, probe.profile().copy(maintenanceUntil = probe.now + 1000))
        breakMenu()
        val check = runner.run(store, site)
        assertEquals(HealthState.MAINTENANCE, check.report.state)
        assertTrue(store.incidents().isEmpty())
        assertTrue(store.history(site.url).isEmpty())
        probe.now += 2000
        assertEquals(IncidentChange.OPENED, runner.run(store, site).outcome.change)
    }

    @Test
    fun runAll_checksEverySite_andKeepsAllIncidents() = runBlocking {
        breakMenu()
        val sites = (1..20).map { Site("${probe.base}?s=$it", "Site $it") }
        // Unknown paths answer 404, so every one of these is down.
        val checks = runner.runAll(store, sites)
        assertEquals(20, checks.size)
        assertEquals(20, store.incidents().size)
    }

    @Test
    fun uptime_needsEnoughChecks_andCountsFailures() {
        repeat(3) { runner.run(store, site) }
        assertNull(store.uptime(site.url).percent(7, probe.now))
        breakMenu()
        runner.run(store, site)
        assertNull(store.uptime(site.url).percent(7, probe.now))
        runner.run(store, site)
        assertEquals(60.0, store.uptime(site.url).percent(7, probe.now)!!, 0.01)
        assertNull(store.uptime(site.url).percent(7, probe.now + 30 * 86_400_000L))
    }

    @Test
    fun uptime_keeps90Days() {
        var history = UptimeHistory()
        repeat(120) { history = history.record(it * 86_400_000L, true, 10) }
        assertEquals(90, history.days.size)
        assertEquals(history, UptimeHistory.parse(history.toJson().toString()))
    }

    @Test
    fun profile_survivesSaving() {
        val profile = probe.profile().copy(name = site.name, loginPageExpected = true, maintenanceUntil = 5)
        store.saveProfile(site, profile)
        assertEquals(profile, store.profile(site))
    }

    /** Data exactly as build 24 wrote it. */
    @Test
    fun dataFromTheInstalledBuild_isStillReadable() {
        val url = "https://am-one-topaz.vercel.app/"
        val old = SiteStore(MemoryStore(mutableMapOf(
            "sites" to """[{"url":"$url","name":"My restaurant","workflowUrl":null}]""",
            "history:$url" to """[{"url":"$url","ok":true,"httpCode":200,"message":"HTTP 200","responseMs":90,"checkedAt":1700000000000}]""",
            "doctor:$url" to """{"siteName":"Amutha Surabi","state":"DEGRADED","homepageCode":200,"responseMs":120,"checkedAt":1700000000000,"findings":[{"component":"Menu items","healthy":false,"detail":"HTTP 500","failureSummary":"Restaurant menu unavailable"}]}""",
        )))
        val saved = old.sites().single()
        assertEquals("My restaurant", saved.name)
        assertEquals(1, old.history(url).size)
        val report = old.latestDoctorReport(url)!!
        assertEquals("DEGRADED — Restaurant menu unavailable", report.headline)
        assertNull(report.score)
        assertEquals(3, old.profile(saved).apis.size)
        assertTrue(old.incidents().isEmpty())
    }

    @Test
    fun correctedAddress_keepsSettings_andClosesTheFalseIncident() {
        val new = "https://right.example/"
        breakMenu()
        store.saveSites(listOf(site, Site("https://other.example/", "Other")))
        runner.run(store, site)
        assertTrue(store.correctAddress(site.url, new))
        assertEquals(listOf(new, "https://other.example/"), store.sites().map { it.url })
        assertEquals(3, store.profile(Site(new, "Restaurant")).apis.size)
        assertNull(store.activeIncident(site.url))
        assertTrue(store.history(new).isEmpty())
        assertEquals(false, store.correctAddress(site.url, new))
    }

    @Test
    fun correctedAddress_worksWhenTheListWasNeverEdited() {
        assertEquals(false, store.correctAddress(SiteStore.OLD_LEADAI_URL, SiteStore.LEADAI_URL))
        runner.run(store, Site(SiteStore.OLD_LEADAI_URL, "LeadAI"))
        assertTrue(store.correctAddress(SiteStore.OLD_LEADAI_URL, SiteStore.LEADAI_URL))
        assertTrue(store.incidents().none { it.active })
        assertEquals(1, store.sites().count { it.url == SiteStore.LEADAI_URL })
    }

    @Test
    fun report_survivesJsonRoundTrip() {
        breakMenu()
        val report = probe.doctor().diagnose(probe.profile())
        assertEquals(report, JSONObject(report.toJson().toString()).toDoctorReport())
    }

    @Test
    fun customDomain_getsTheRestaurantProfile_butLookalikesDoNot() {
        assertEquals(3, ProfileRegistry.defaultFor(Site("https://amuthasurabirestaurant.in/", "A")).apis.size)
        assertEquals(0, ProfileRegistry.defaultFor(Site("https://example.com/?u=amuthasurabirestaurant.in", "B")).apis.size)
    }
}
