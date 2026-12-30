package `in`.karthik.sitepulse.work

import `in`.karthik.sitepulse.data.Distribution
import `in`.karthik.sitepulse.data.SalesCsv
import okhttp3.OkHttpClient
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

/** A simulated dashboard, sign-in and database on one local server. */
class DistributionLinkTest {
    private val server = MockWebServer()
    private var open = false
    private var allowed = true
    private var role = "\"ADMIN\""
    private var signIn = MockResponse().setBody("""{"refreshToken":"refresh-1","idToken":"x"}""")
    private val seen = mutableListOf<RecordedRequest>()
    private lateinit var reader: DistributionLink.Reader
    private val base get() = server.url("").toString().trimEnd('/')

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(seen) { seen += request }
                val url = request.requestUrl!!
                val login = url.queryParameter("auth") == "id-1" && allowed
                return when {
                    url.encodedPath == "/dashboard" -> MockResponse().setBody("""<script>const c = {apiKey: "web", databaseURL: "$base"}</script>""")
                    url.encodedPath.endsWith("signInWithPassword") -> signIn
                    url.encodedPath == "/v1/token" -> MockResponse().setBody("""{"id_token":"id-1","user_id":"u1"}""")
                    !login && !open -> MockResponse().setResponseCode(401)
                    url.encodedPath == "/users/u1/role.json" -> MockResponse().setBody(role)
                    url.encodedPath == "/shop_orders.json" -> MockResponse().setBody("""{"7":{"id":7,"shopName":"Secret Shop","orderDate":1798500000000,"totalAmount":120.5,"status":"Delivered","paymentStatus":"Unpaid"}}""")
                    else -> MockResponse().setBody("null")
                }
            }
        }
        server.start()
        reader = DistributionLink.Reader(OkHttpClient.Builder().followRedirects(false).build(), base, base) { it == base }
    }

    @After fun tearDown() = server.shutdown()

    private fun problem(work: () -> Unit) = try { work(); "" } catch (e: SalesCsv.Unreadable) { e.message!! }

    @Test
    fun signsIn_reads_andNeverChangesTheDatabase() {
        val access = reader.signIn("$base/dashboard", " me@example.com ", "pass-word")
        assertEquals(DistributionLink.Access(Distribution.Place(base, "web"), "refresh-1"), access)
        assertFalse("pass-word" in access.toString())
        val answer = reader.read(access, 1_798_550_000_000)
        assertEquals(120.5, answer.numbers.sales!!.total, 0.0); assertEquals(1, answer.numbers.invoices.open)
        assertFalse(answer.open)
        assertTrue(seen.filter { ".json" in it.path!! }.all { it.method == "GET" })
        // The password goes to the sign-in and nowhere else.
        assertEquals(listOf(true), seen.map { it.body.readUtf8() }.filter { "pass-word" in it }.map { "me@example.com" in it })
    }

    @Test
    fun anOpenDatabase_isReported() {
        open = true
        assertTrue(reader.read(DistributionLink.Access(Distribution.Place(base, "web"), "r"), 1_798_550_000_000).open)
    }

    @Test
    fun aDatabaseThatIgnoresRoles_isReported() {
        val access = DistributionLink.Access(Distribution.Place(base, "web"), "r")
        assertFalse(reader.read(access, 1_798_550_000_000).open)
        role = "null"
        assertTrue(reader.read(access, 1_798_550_000_000).open)
    }

    @Test
    fun problems_areExplained() {
        assertTrue("not the Eagle Distribution dashboard" in problem { DistributionLink.Reader(OkHttpClient(), base, base).signIn("$base/dashboard", "a", "b") })
        signIn = MockResponse().setResponseCode(400).setBody("""{"error":{"message":"INVALID_LOGIN_CREDENTIALS"}}""")
        assertTrue("Email or password is wrong" in problem { reader.signIn("$base/dashboard", "a", "b") })
        signIn = MockResponse().setResponseCode(400).setBody("""{"error":{"message":"PASSWORD_LOGIN_DISABLED"}}""")
        assertTrue("switched off in Firebase" in problem { reader.signIn("$base/dashboard", "a", "b") })
        allowed = false
        assertTrue("ADMIN, MANAGER or ACCOUNTANT" in problem { reader.read(DistributionLink.Access(Distribution.Place(base, "web"), "r"), 1_798_550_000_000) })
    }
}
