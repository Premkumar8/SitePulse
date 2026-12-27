package `in`.karthik.sitepulse.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

data class RepoRun(val name: String, val status: String, val conclusion: String?, val event: String, val at: Long, val url: String) {
    val failed: Boolean get() = conclusion != null && conclusion !in setOf("success", "skipped", "neutral", "cancelled")
    val result: String get() = conclusion ?: status.replace('_', ' ')
}

data class RepoCommit(val sha: String, val message: String, val at: Long)

data class RepoRelease(val tag: String, val at: Long, val url: String, val apkUrl: String?) {
    /** Build number in tags like build-34. */
    val build: Int? get() = tag.substringAfter("build-", "").toIntOrNull()
}

/**
 * Reads public repositories without a token. GitHub allows 60 such requests an hour, so results are fetched
 * only when asked for. Private repositories answer "not found".
 */
class GitHubClient(private val http: OkHttpClient = OkHttpProbe.defaultClient(), private val base: String = "https://api.github.com") {

    fun runs(repo: String, workflow: String? = null, count: Int = 10): List<RepoRun> {
        val path = if (workflow == null) "actions/runs" else "actions/workflows/$workflow/runs"
        return JSONObject(get("/repos/$repo/$path?per_page=$count")).getJSONArray("workflow_runs").objects().map {
            RepoRun(it.getString("name"), it.getString("status"), it.stringOrNull("conclusion"), it.getString("event"), time(it.getString("created_at")), it.getString("html_url"))
        }
    }

    fun commits(repo: String, count: Int = 5): List<RepoCommit> = JSONArray(get("/repos/$repo/commits?per_page=$count")).objects().map {
        val commit = it.getJSONObject("commit")
        RepoCommit(it.getString("sha").take(7), commit.getString("message").lineSequence().first(), time(commit.getJSONObject("committer").getString("date")))
    }

    fun releases(repo: String, count: Int = 5): List<RepoRelease> = JSONArray(get("/repos/$repo/releases?per_page=$count")).objects().map { o ->
        val apk = o.getJSONArray("assets").objects().firstOrNull { it.getString("name").endsWith(".apk") }
        RepoRelease(o.getString("tag_name"), time(o.getString("published_at")), o.getString("html_url"), apk?.getString("browser_download_url"))
    }

    private fun time(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun get(path: String): String {
        val request = Request.Builder().url(base + path).header("Accept", "application/vnd.github+json").header("User-Agent", "SitePulse").build()
        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> return body
                    response.code == 404 -> throw BackendException("This repository is private or does not exist. Reading it needs a GitHub token on the backend.")
                    response.code == 403 || response.code == 429 -> throw BackendException("GitHub's hourly limit for requests without a token is used up. Try again later.")
                    else -> throw BackendException("GitHub answered HTTP ${response.code}")
                }
            }
        } catch (e: IOException) {
            throw BackendException("GitHub could not be reached (${WebsiteDoctor.reason(OkHttpProbe.classify(e))})")
        } catch (e: JSONException) {
            throw BackendException("GitHub sent an unexpected answer")
        }
    }

    companion object {
        const val APP_REPO = "Premkumar8/SitePulse"
        const val RECOVERY_REPO = "eaglegroupit-lgtm/AM"
        const val RECOVERY_WORKFLOW = "ams-watch.yml"
    }
}
