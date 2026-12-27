package `in`.karthik.sitepulse.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Baseline tests that document the current HTTP-only behaviour of SiteChecker.
 * The Website Doctor work will change the "200 is healthy" rule; these tests
 * pin down what exists today so that change is deliberate and visible.
 */
class SiteCheckerTest {
    private lateinit var server: MockWebServer
    private val checker = SiteChecker()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun http200_isReportedOk() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>ok</html>"))

        val result = checker.check(server.url("/").toString())

        assertTrue(result.ok)
        assertEquals(200, result.httpCode)
        assertEquals("HTTP 200", result.message)
    }

    @Test
    fun http500_isReportedNotOk() {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = checker.check(server.url("/api/items").toString())

        assertFalse(result.ok)
        assertEquals(500, result.httpCode)
    }

    @Test
    fun http404_isReportedNotOk() {
        server.enqueue(MockResponse().setResponseCode(404))

        val result = checker.check(server.url("/missing").toString())

        assertFalse(result.ok)
        assertEquals(404, result.httpCode)
    }

    @Test
    fun redirectIsFollowed_andFinalStatusCounts() {
        server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/home"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("home"))

        val result = checker.check(server.url("/").toString())

        assertTrue(result.ok)
        assertEquals(200, result.httpCode)
    }

    @Test
    fun connectionFailure_isReportedNotOk_withoutHttpCode() {
        val closedUrl = server.url("/").toString()
        server.shutdown()

        val result = checker.check(closedUrl)

        assertFalse(result.ok)
        assertNull(result.httpCode)
        assertTrue(result.responseMs >= 0)
    }
}
