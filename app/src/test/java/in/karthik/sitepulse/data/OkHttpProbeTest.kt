package `in`.karthik.sitepulse.data

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Real HTTP against a local server. */
class OkHttpProbeTest {
    private val server = MockWebServer()
    private val quick = OkHttpClient.Builder().readTimeout(300, TimeUnit.MILLISECONDS).build()
    private val probe = OkHttpProbe(quick)

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.shutdown()

    private fun url(path: String = "/") = server.url(path).toString()

    @Test
    fun followsRedirects_andReportsTheFinalAddress() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/login"))
        server.enqueue(MockResponse().setBody("Sign in"))
        val response = probe.get(url())
        assertEquals(200, response.code)
        assertTrue(response.finalUrl.endsWith("/login"))
        assertEquals("Sign in", response.body)
    }

    @Test
    fun errorStatus_isAnAnswer_notAConnectionFailure() {
        server.enqueue(MockResponse().setResponseCode(500))
        val response = probe.get(url())
        assertEquals(500, response.code)
        assertNull(response.failure)
    }

    @Test
    fun silentServer_isATimeout() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(FailureCause.TIMEOUT, probe.get(url()).failure)
    }

    @Test
    fun closedPort_isAConnectionFailure() {
        val closed = url()
        server.shutdown()
        assertEquals(FailureCause.CONNECTION, probe.get(closed).failure)
    }

    @Test
    fun certificateProblems_areTlsFailures() {
        assertEquals(FailureCause.TLS, OkHttpProbe.classify(javax.net.ssl.SSLHandshakeException("expired")))
        assertEquals(FailureCause.TLS, OkHttpProbe.classify(javax.net.ssl.SSLPeerUnverifiedException("wrong name")))
    }

    @Test
    fun unknownName_isADnsFailure() {
        assertNull(probe.resolve("does-not-exist.invalid"))
        assertEquals(FailureCause.DNS, probe.get("https://does-not-exist.invalid/").failure)
    }

    @Test
    fun online_dependsOnTheControlServers() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertTrue(OkHttpProbe(quick, listOf(url())).online())
        server.shutdown()
        assertFalse(OkHttpProbe(quick, listOf(url())).online())
    }
}
