package `in`.karthik.sitepulse.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Reads answers that CI downloaded from the real GitHub API shortly before. Skipped elsewhere. */
class GitHubLiveDataTest {
    @Test
    fun realAnswers_areUnderstood() {
        val folder = File(System.getenv("GITHUB_SAMPLES") ?: "missing")
        assumeTrue(folder.isDirectory)
        val server = MockWebServer().apply { start() }
        listOf("runs", "commits", "releases").forEach { server.enqueue(MockResponse().setBody(File(folder, "$it.json").readText())) }
        val client = GitHubClient(base = server.url("/").toString().trimEnd('/'))
        val run = client.runs(GitHubClient.RECOVERY_REPO, GitHubClient.RECOVERY_WORKFLOW).first()
        assertTrue(run.name.isNotBlank() && run.url.startsWith("https://github.com/"))
        assertEquals(7, client.commits(GitHubClient.RECOVERY_REPO).first().sha.length)
        val release = client.releases(GitHubClient.APP_REPO).first()
        assertTrue(release.build!! >= 34 && release.apkUrl!!.endsWith(".apk"))
        println("Real data: watchdog ${run.result} at ${run.at}, newest app build ${release.build}")
        server.shutdown()
    }
}
