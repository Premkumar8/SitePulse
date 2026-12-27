package `in`.karthik.sitepulse.data

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WebsiteDoctorTest {
    private lateinit var server: MockWebServer
    private lateinit var routes: MutableMap<String, MockResponse>
    private val doctor = WebsiteDoctor()

    private val healthyHome = MockResponse().setResponseCode(200).setBody("<html>Amutha Surabi menu</html>")
    private val healthyItems = MockResponse().setResponseCode(200)
        .setBody("""[{"name":"Idli"},{"name":"Dosa"}]""")
    private val healthyCategories = MockResponse().setResponseCode(200)
        .setBody("""[{"name":"Tiffin"},{"name":"Meals"}]""")
    private val healthySettings = MockResponse().setResponseCode(200)
        .setBody("""{"open":true}""")

    @Before
    fun setUp() {
        routes = mutableMapOf(
            "/" to healthyHome,
            "/api/items" to healthyItems,
            "/api/categories" to healthyCategories,
            "/api/settings" to healthySettings,
        )
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                routes[request.path] ?: MockResponse().setResponseCode(404)
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun profile() = RestaurantProfiles.amuthaSurabi(server.url("/").toString())

    @Test
    fun allChecksPass_isHealthy() {
        val report = doctor.diagnose(profile())

        assertEquals(HealthState.HEALTHY, report.state)
        assertTrue(report.findings.all { it.healthy })
    }

    @Test
    fun homepageOk_butMenuApiFails_isDegraded_notHealthy() {
        routes["/api/items"] = MockResponse().setResponseCode(500).setBody("db error: password authentication failed")

        val report = doctor.diagnose(profile())

        assertEquals(HealthState.DEGRADED, report.state)
        assertEquals("DEGRADED — Restaurant menu unavailable", report.headline)
        assertFalse(report.findings.joinToString { it.detail }.contains("password"))
    }

    @Test
    fun emptyMenu_isDegraded() {
        routes["/api/items"] = MockResponse().setResponseCode(200).setBody("[]")

        val report = doctor.diagnose(profile())

        assertEquals(HealthState.DEGRADED, report.state)
    }

    @Test
    fun htmlReturnedInsteadOfJson_isDegraded() {
        routes["/api/items"] = MockResponse().setResponseCode(200).setBody("<!DOCTYPE html><html>")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }

    @Test
    fun invalidJson_isDegraded() {
        routes["/api/categories"] = MockResponse().setResponseCode(200).setBody("[{\"name\":")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }

    @Test
    fun recordsMissingRequiredField_isDegraded() {
        routes["/api/items"] = MockResponse().setResponseCode(200).setBody("""[{"price":10}]""")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }

    @Test
    fun emptySettingsObject_isDegraded() {
        routes["/api/settings"] = MockResponse().setResponseCode(200).setBody("{}")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }

    @Test
    fun homepage500_isDown() {
        routes["/"] = MockResponse().setResponseCode(500)

        val report = doctor.diagnose(profile())

        assertEquals(HealthState.DOWN, report.state)
    }

    @Test
    fun homepageWithoutExpectedContent_isDegraded() {
        routes["/"] = MockResponse().setResponseCode(200).setBody("<html>Maintenance placeholder</html>")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }

    @Test
    fun redirectToLogin_isAuthRequired() {
        routes["/"] = MockResponse().setResponseCode(302).setHeader("Location", "/login")
        routes["/login"] = MockResponse().setResponseCode(200).setBody("Sign in")

        assertEquals(HealthState.AUTH_REQUIRED, doctor.diagnose(profile()).state)
    }

    @Test
    fun missingEndpoint_isDegraded() {
        routes.remove("/api/settings")

        assertEquals(HealthState.DEGRADED, doctor.diagnose(profile()).state)
    }
}
