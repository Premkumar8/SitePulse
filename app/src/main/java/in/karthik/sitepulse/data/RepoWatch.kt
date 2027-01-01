package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

data class RepoRun(val name: String, val status: String, val conclusion: String?, val event: String, val at: Long, val url: String, val branch: String = "") {
    val failed: Boolean get() = conclusion != null && conclusion !in setOf("success", "skipped", "neutral", "cancelled")
    val result: String get() = conclusion ?: status.replace('_', ' ')
}

data class RepoPull(val number: Int, val title: String, val draft: Boolean, val url: String)

data class RepoCommit(val sha: String, val message: String, val at: Long)

data class RepoRelease(val tag: String, val at: Long, val url: String, val apkUrl: String?, val trial: Boolean = false) {
    /** Build number in tags like build-34. */
    val build: Int? get() = tag.substringAfter("build-", "").toIntOrNull()
}

data class RepoNews(val key: String, val title: String, val text: String, val problem: Boolean)

/**
 * Watches one public repository from the phone, without a token. It tells about changes only:
 * the first look is the starting point, and a build that stays broken is reported once.
 */
class RepoWatch(private val kv: KeyValueStore) {
    /** When GitHub last answered. */
    val lastLook: Long? get() = kv.get("looked")?.toLongOrNull()
    val problem: String? get() = kv.get("problem")

    val problemAt: Long? get() = kv.get("tried")?.toLongOrNull()?.takeIf { problem != null }

    /** After a failure the next look comes sooner, because most failures are a short loss of the connection. */
    fun due(now: Long): Boolean = now - (kv.get("tried")?.toLongOrNull() ?: 0L) !in 0 until if (problem == null) EVERY else AGAIN

    /** GitHub answered somewhere else in the app, so an older failure is over. */
    fun answered() = kv.put("problem", null)

    /** [read] asks GitHub. If it fails, the reason is kept for the page and nothing is reported. */
    fun look(now: Long, installed: Int, read: () -> Seen): List<RepoNews> {
        kv.put("tried", "$now")
        val seen = try { read() } catch (e: BackendException) {
            kv.put("problem", e.message)
            return emptyList()
        }
        val old = kv.get("state")?.let { JSONObject(it) }
        val before = old?.getJSONObject("builds")
        val builds = JSONObject()
        val news = mutableListOf<RepoNews>()

        // The newest finished run decides. Cancelled and skipped runs say nothing about the code.
        seen.runs.filter { it.failed || it.conclusion == "success" }.groupBy { "${it.name}|${it.branch}" }.forEach { (key, runs) ->
            val run = runs.maxBy { it.at }
            builds.put(key, if (run.failed) "failed" else "good")
            val was = before?.optString(key).orEmpty()
            val where = if (run.branch.isEmpty()) run.name else "${run.name}, ${run.branch}"
            if (old != null && run.failed && was != "failed") news += RepoNews("run-$key-${run.at}", "Site Pulse: a build failed", where, true)
            if (run.conclusion == "success" && was == "failed") news += RepoNews("run-$key-${run.at}", "Site Pulse: the build works again", where, false)
        }
        // A quiet branch leaves GitHub's short list, but its state is still true.
        before?.keys()?.forEach { if (!builds.has(it) && builds.length() < MOST) builds.put(it, before.getString(it)) }

        val told = old?.optJSONArray("pulls")?.let { a -> (0 until a.length()).map { a.getInt(it) } }.orEmpty()
        if (old != null) seen.pulls.filter { it.number !in told }.forEach {
            news += RepoNews("pull-${it.number}", "Site Pulse: a change waits for your review", "#${it.number} ${it.title}", false)
        }
        val newest = seen.releases.filter { !it.trial }.mapNotNull { it.build }.maxOrNull() ?: 0
        val lastTold = old?.optInt("build") ?: 0
        if (newest > installed && newest > lastTold) news += RepoNews("build-$newest", "Site Pulse: build $newest is available", "You have build $installed.", false)

        kv.put("state", JSONObject().put("builds", builds).put("pulls", JSONArray((told + seen.pulls.map { it.number }).distinct().takeLast(MOST))).put("build", maxOf(newest, lastTold)).toString())
        kv.put("problem", null)
        kv.put("looked", "$now")
        return news
    }

    class Seen(val runs: List<RepoRun>, val pulls: List<RepoPull>, val releases: List<RepoRelease>)

    companion object {
        /** Three requests every three hours, far below GitHub's 60 an hour. */
        const val EVERY = 3 * 3_600_000L
        const val AGAIN = 20 * 60_000L
        private const val MOST = 60
    }
}
