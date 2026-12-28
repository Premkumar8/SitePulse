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

class BackendToolsTest {
    private val server = MockWebServer()
    private val url get() = server.url("/").toString().trimEnd('/')
    private val client get() = BackendClient(BackendConnection(url, "t"))

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.shutdown()

    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    @Test
    fun olderBackend_withoutPush_isNoError() {
        answer("""{"detail":"Not Found"}""", 404)
        assertNull(client.pushConfig())
        answer("""{"project_id":"p","app_id":"a","api_key":"k","sender_id":"s"}""")
        assertEquals(PushConfig("p", "a", "k", "s"), client.pushConfig())
    }

    @Test
    fun notifications_keepTheirTimeAndKind() {
        answer("""[{"id":5,"at":1798464673.37,"kind":"resolved","severity":"INFO","title":"T","body":"B","link":""}]""")
        val n = client.notifications(4).single()
        assertEquals(1798464673370L, n.at)
        assertEquals("resolved", n.kind)
    }

    @Test
    fun cloudOverview_showsRowsAndReasons() {
        answer("""{"vercel":{"items":[{"project":"shop","state":"READY","commit":"abc","created_at":1.0}],"error":null},"supabase":{"items":[],"error":"No access token is configured"},"github":{"items":[],"error":null},"oracle":{"items":[],"error":"Not connected"}}""")
        val parts = client.cloud()
        assertEquals("ready, abc", parts[0].rows.single().second)
        assertEquals("No access token is configured", parts[1].error)
    }

    @Test
    fun codeTask_isReadWithItsEdits() {
        answer("""{"repos":["me/site"],"tasks":[{"id":1,"repo":"me/site","request":"r","summary":"s","risk":"","status":"WAITING","edits":[{"path":"a","old":"x","new":"y"}],"pull_request":null}]}""")
        val (repos, tasks) = client.codeTasks()
        assertEquals(listOf("me/site"), repos)
        assertEquals(CodeEdit("a", "x", "y"), tasks.single().edits.single())
        assertNull(tasks.single().pullRequest)
    }

    @Test
    fun ai_sendsNoContactDetails_andReportsProblemsPlainly() {
        val ai = PhoneAi(AiSettings(false, url, "m", "secret"))
        answer("""{"choices":[{"message":{"content":" Hello "}}]}""")
        assertEquals("Hello", ai.complete("s", "Call Ravi on +91 98765 43210 or ravi@example.com"))
        val sent = server.takeRequest()
        val body = sent.body.readUtf8()
        assertFalse("98765" in body || "ravi@example.com" in body)
        assertEquals("Bearer secret", sent.getHeader("Authorization"))
        answer("", 429)
        try { ai.complete("s", "x"); throw AssertionError() } catch (e: BackendException) { assertTrue("limit" in e.message!!) }
        answer("<html>")
        try { ai.complete("s", "x"); throw AssertionError() } catch (e: BackendException) { assertTrue("could not be read" in e.message!!) }
    }

    @Test
    fun ai_mayNotInventNumbers() {
        assertEquals(listOf("95"), PhoneAi.inventedNumbers("Saves time in 2 steps", "Saves 95% in 2 steps"))
        assertTrue(PhoneAi.inventedNumbers("Price 5,000", "Only 5,000").isEmpty())
    }
}
