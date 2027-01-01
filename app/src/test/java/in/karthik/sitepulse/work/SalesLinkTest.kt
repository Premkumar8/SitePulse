package `in`.karthik.sitepulse.work

import `in`.karthik.sitepulse.data.SalesCsv
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SalesLinkTest {
    private val server = MockWebServer()
    private val http = OkHttpClient.Builder().followRedirects(false).build()

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.shutdown()

    private fun problem(response: MockResponse): String {
        server.enqueue(response)
        return try { SalesLink.fetch(server.url("/x").toString(), "k", 0, http); "" } catch (e: SalesCsv.Unreadable) { e.message!! }
    }

    @Test
    fun readsAnExport_withTheKey_andOnlyReads() {
        server.enqueue(MockResponse().setBody("Date,Total\n2026-08-01,5\n2026-08-02,7"))
        assertEquals(12.0, SalesLink.fetch(server.url("/export").toString(), "secret", 0, http).total, 0.0)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("Bearer secret", request.getHeader("Authorization"))
    }

    @Test
    fun problems_areExplained_andTheKeyNeverFollowsARedirect() {
        assertTrue("refused" in problem(MockResponse().setResponseCode(401)))
        assertTrue("somewhere else" in problem(MockResponse().setResponseCode(302).setHeader("Location", "https://other.example/")))
        assertTrue("web page" in problem(MockResponse().setBody("<html>Login</html>")))
        assertTrue("500" in problem(MockResponse().setResponseCode(500)))
        assertEquals(4, server.requestCount)
    }
}
