package `in`.karthik.sitepulse.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackendClientTest {
    private val server = MockWebServer()
    private val url get() = server.url("/").toString().trimEnd('/')
    private val client get() = BackendClient(BackendConnection(url, "device-token"))

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.shutdown()

    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    private fun failure(block: () -> Unit): BackendException = try {
        block()
        throw AssertionError("expected a BackendException")
    } catch (e: BackendException) {
        e
    }

    @Test
    fun pairing_returnsThisPhonesToken() {
        answer("""{"token":"abc"}""")
        assertEquals(BackendConnection(url, "abc"), BackendClient.pair(url, " CODE ", "OnePlus 7"))
        val request = server.takeRequest()
        assertEquals("CODE", JSONObject(request.body.readUtf8()).getString("code"))
        assertNull(request.getHeader("Authorization"))
    }

    @Test
    fun wrongCode_showsTheServersMessage_andIsNotAnUnpairing() {
        answer("""{"detail":"The code is wrong or expired"}""", 401)
        val error = failure { BackendClient.pair(url, "x", "phone") }
        assertEquals("The code is wrong or expired", error.message)
        assertFalse(error.unpaired)
    }

    @Test
    fun requestsCarryTheDeviceToken_andARevokedPhoneIsRecognised() {
        answer("""{"detail":"This device is not paired"}""", 401)
        assertTrue(failure { client.status() }.unpaired)
        assertEquals("Bearer device-token", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun sites_areRead() {
        answer("""[{"id":3,"url":"https://a.example/","name":"A","state":"DEGRADED","recovery":{"level":1,"repo":"o/r","workflow":"w.yml","ref":"main","supabase_ref":"abc","supabase_name":"ams"}}]""")
        val site = client.sites().single()
        assertEquals(HealthState.DEGRADED, site.state)
        assertEquals(RecoverySettings(1, "o/r", "w.yml", "main", "abc", "ams"), site.recovery)
    }

    @Test
    fun inspection_withoutAnImage_isRead() {
        answer("""{"id":1,"site_id":1,"at":1800000000.5,"profile":"oneplus7","reason":"manual","state":"PASS","findings":[],"sha256":"ab","changed":null,"has_image":false,"has_diff":false,"has_baseline":false,"is_baseline":false}""")
        val inspection = client.inspect(1, "oneplus7")
        assertEquals(1_800_000_000_500, inspection.at)
        assertFalse(inspection.hasImage)
        assertNull(inspection.changed)
    }

    @Test
    fun providerStatus_findsTheLastSuccessAndFailure() {
        answer("""{"database":"INACTIVE","database_error":null,"runs_error":null,"runs":[
            {"id":3,"status":"in_progress","conclusion":null,"created_at":3},
            {"id":2,"status":"completed","conclusion":"failure","created_at":2},
            {"id":1,"status":"completed","conclusion":"success","created_at":1}]}""")
        val status = client.providerStatus(1)
        assertEquals(1L, status.lastSuccess!!.id)
        assertEquals(2L, status.lastFailure!!.id)
    }

    @Test
    fun aiAnswer_isValidated() {
        val sites = listOf(Site("https://e/", "ELT"))
        answer("""{"tool":"check_website","site":"ELT","view":null}""")
        assertEquals(ToolCall(Tool.CHECK_SITE, sites[0]), client.interpret("is elt ok", sites))
        answer("""{"tool":"format_phone","site":null,"view":null}""")
        assertNull(client.interpret("x", sites))
    }

    @Test
    fun siteBody_matchesWhatTheBackendExpects() {
        val site = Site("https://am-one-topaz.vercel.app/", "Amutha")
        val body = BackendClient.siteBody(site, ProfileRegistry.defaultFor(site).copy(maintenanceUntil = 5_000))
        assertEquals(5, body.getInt("maintenance_until"))
        val api = body.getJSONObject("profile").getJSONArray("apis").getJSONObject(0)
        assertEquals("/api/items", api.getString("path"))
        assertEquals("name", api.getJSONArray("required_fields").getString(0))
    }

    @Test
    fun onlyHttpsAddressesAreAccepted() {
        assertEquals("https://b.example.com", BackendClient.cleanUrl(" https://b.example.com/ "))
        assertNull(BackendClient.cleanUrl("http://b.example.com"))
        assertNull(BackendClient.cleanUrl("b.example.com"))
    }

    @Test
    fun unreachableServer_isExplained() {
        val closed = client
        server.shutdown()
        assertEquals("The backend could not be reached", failure { closed.status() }.message)
    }
}
