package `in`.karthik.sitepulse.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubClientTest {
    private val server = MockWebServer().apply { start() }
    private val client = GitHubClient(base = server.url("/").toString().trimEnd('/'))
    @After fun tearDown() = server.shutdown()

    @Test
    fun runs_andReleases_areRead() {
        server.enqueue(MockResponse().setBody("""{"workflow_runs":[{"name":"W","status":"completed","conclusion":"failure","event":"schedule","created_at":"2026-12-27T20:00:00Z","html_url":"u"},{"name":"W","status":"in_progress","conclusion":null,"event":"push","created_at":"2026-12-27T19:00:00Z","html_url":"u"}]}"""))
        val runs = client.runs("o/r", "w.yml")
        assertTrue(runs[0].failed)
        assertEquals("in progress", runs[1].result)
        assertEquals("/repos/o/r/actions/workflows/w.yml/runs?per_page=10", server.takeRequest().path)
        server.enqueue(MockResponse().setBody("""[{"tag_name":"build-35","published_at":"2026-12-27T20:00:00Z","html_url":"u","assets":[{"name":"app-release.apk","browser_download_url":"https://x/app.apk"}]}]"""))
        assertEquals(35, client.releases("o/r").single().build)
    }

    @Test
    fun theWatch_needsThreeRequests_andNoToken() {
        server.enqueue(MockResponse().setBody("""{"workflow_runs":[{"name":"W","head_branch":"main","status":"completed","conclusion":"success","event":"push","created_at":"2026-12-27T20:00:00Z","html_url":"u"}]}"""))
        server.enqueue(MockResponse().setBody("""[{"number":3,"title":"Change","draft":true,"html_url":"u"}]"""))
        server.enqueue(MockResponse().setBody("""[{"tag_name":"build-80","prerelease":true,"published_at":"2026-12-27T20:00:00Z","html_url":"u","assets":[]}]"""))
        val seen = client.look("o/r")
        assertEquals("main", seen.runs.single().branch)
        assertEquals(RepoPull(3, "Change", true, "u"), seen.pulls.single())
        assertTrue(seen.releases.single().trial)
        assertEquals(3, server.requestCount)
        repeat(3) { assertEquals(null, server.takeRequest().getHeader("Authorization")) }
    }

    @Test
    fun privateRepository_andRateLimit_areExplained() {
        listOf(404 to "private", 403 to "limit").forEach { (code, word) ->
            server.enqueue(MockResponse().setResponseCode(code))
            val message = runCatching { client.commits("o/r") }.exceptionOrNull()!!.message!!
            assertTrue(message, word in message)
        }
    }
}
