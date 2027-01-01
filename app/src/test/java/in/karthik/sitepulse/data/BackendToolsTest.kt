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
    fun failedDeployments_keepTheIdForTheirLog() {
        answer("""{"vercel":{"items":[{"id":"d2","project":"shop","state":"READY","created_at":1.0},{"id":"d1","project":"shop","state":"ERROR","created_at":1.0}],"error":null},"supabase":{"items":[],"error":null},"github":{"items":[],"error":null},"oracle":{"items":[],"error":null}}""")
        assertEquals(mapOf(1 to "d1"), client.cloud()[0].failed)
        answer("""["npm error"]""")
        assertEquals(listOf("npm error"), client.buildLog("d1"))
        repeat(1) { server.takeRequest() }
        assertEquals("/v1/cloud/vercel/deployments/d1/log", server.takeRequest().path)
    }

    private val post = """{"id":3,"text":"Hello","accounts":["facebook:77"],"publish_at":1800000000.0,"status":"DRAFT","created_at":1.0,"has_image":false,"fingerprint":"abc","problems":["No account"],"waiting_for":null,"results":{"facebook:77":{"ok":false,"error":"HTTP 500"},"x":{"ok":true,"ref":"1"}},"stats":{"x":{"likes":4,"comments":1,"at":1.0}}}"""

    @Test
    fun socialPosts_areReadWithoutTokens_andApprovedByTheirFingerprint() {
        answer("""{"live":false,"ready":{"facebook":true,"instagram":false,"linkedin":false},"accounts":[{"id":"facebook:77","network":"facebook","ref":"77","name":"Eagle","connected_at":1.0,"expires_at":null}],"posts":[$post]}""")
        val s = client.social()
        assertFalse(s.live)
        val p = s.posts.single()
        assertEquals(1_800_000_000_000L, p.publishAt)
        assertEquals(mapOf("facebook:77" to "HTTP 500", "x" to null), p.results)
        assertEquals(4 to 1, p.stats["x"])
        answer(post)
        client.approveSocialPost(p)
        server.takeRequest()
        val sent = server.takeRequest()
        assertEquals("/v1/social/posts/3/approve", sent.path)
        assertEquals("""{"fingerprint":"abc"}""", sent.body.readUtf8())
        answer(post)
        client.saveSocialPost(null, "Hello", emptyList(), 5000, byteArrayOf(1, 2), false)
        val draft = org.json.JSONObject(server.takeRequest().body.readUtf8())
        assertTrue(draft.isNull("id"))
        assertEquals("AQI=", draft.getString("image"))
        assertEquals(5.0, draft.getDouble("publish_at"), 0.0)
        answer("", 204)
        client.disconnectSocial("linkedin:urn:li:person:abc")
        assertEquals("/v1/social/accounts/linkedin%3Aurn%3Ali%3Aperson%3Aabc", server.takeRequest().path)
    }

    @Test
    fun timeMachine_andRepositoryDetails() {
        answer("""{"at":5.0,"first":1.0,"sites":[{"name":"A","url":"u","check":{"at":4.0,"state":"DOWN","score":1,"response_ms":9},"inspection":null},{"name":"B","url":"v","check":null,"inspection":null}],"incidents":[{"title":"T","site_name":"A"}],"recoveries":[],"changes":[]}""")
        val (moment, first) = client.timeMachine(5000)
        assertEquals(1000L, first)
        assertEquals(listOf(true to false, false to false), moment.sites.map { it.known to it.ok })
        assertEquals(listOf("A: T"), moment.incidents)
        answer("""{"pulls":{"items":[{"number":1,"title":"Fix","draft":true,"url":"u"}],"error":null},"releases":{"items":[],"error":null},"alerts":{"items":[],"error":"Permission missing"}}""")
        val d = client.repository("me/site")
        assertEquals("#1 Fix", d.pulls.single().first)
        assertEquals(listOf("Security problems: Permission missing"), d.errors)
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
