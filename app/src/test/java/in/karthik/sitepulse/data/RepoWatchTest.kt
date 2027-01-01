package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoWatchTest {
    private val kv = object : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
    }
    private val watch = RepoWatch(kv)
    private var now = 1_798_600_000_000L
    private fun run(result: String?, at: Long, branch: String = "main") = RepoRun("Build", if (result == null) "in_progress" else "completed", result, "push", at, "u", branch)
    private fun release(build: Int, trial: Boolean = false) = RepoRelease("build-$build", 1, "u", null, trial)
    private fun look(runs: List<RepoRun> = emptyList(), pulls: List<Int> = emptyList(), releases: List<RepoRelease> = emptyList()): List<String> {
        now += RepoWatch.EVERY
        return watch.look(now, 80) { RepoWatch.Seen(runs, pulls.map { RepoPull(it, "Change $it", true, "u") }, releases) }.map { it.title.removePrefix("Site Pulse: ") }
    }

    @Test
    fun firstLook_isTheStartingPoint() {
        assertEquals(emptyList<String>(), look(listOf(run("failure", 1)), listOf(1), listOf(release(75))))
        assertEquals("a build that was already broken is not news", emptyList<String>(), look(listOf(run("failure", 2), run("failure", 1)), listOf(1)))
        assertEquals(listOf("the build works again"), look(listOf(run("success", 3), run("failure", 2)), listOf(1)))
    }

    @Test
    fun failure_andRepair_areToldOnce_perBranch() {
        look(listOf(run("success", 1), run("success", 1, "feature")))
        assertEquals(listOf("a build failed"), look(listOf(run("failure", 2), run("success", 1), run("success", 1, "feature"))))
        assertEquals(emptyList<String>(), look(listOf(run("failure", 3), run("failure", 2))))
        assertEquals("running and cancelled runs decide nothing", emptyList<String>(), look(listOf(run(null, 5), run("cancelled", 4), run("failure", 3))))
        assertEquals("a branch that left the list keeps its state", emptyList<String>(), look(emptyList()))
        assertEquals(listOf("the build works again"), look(listOf(run("success", 6))))
        assertEquals(emptyList<String>(), look(listOf(run("success", 7), run("success", 2, "feature"))))
    }

    @Test
    fun changes_andStableVersions_areToldOnce() {
        look()
        assertEquals(listOf("a change waits for your review"), look(pulls = listOf(4)))
        assertEquals(emptyList<String>(), look(pulls = listOf(4)))
        assertEquals("a trial version is not announced", emptyList<String>(), look(releases = listOf(release(82, trial = true), release(75))))
        assertEquals(listOf("build 83 is available"), look(releases = listOf(release(83))))
        assertEquals(emptyList<String>(), look(releases = listOf(release(83))))
    }

    @Test
    fun noAnswer_isExplained_andNeverReportedAsAFailedBuild() {
        look(listOf(run("success", 1)))
        val good = watch.lastLook
        now += RepoWatch.EVERY
        assertEquals(emptyList<RepoNews>(), watch.look(now, 80) { throw BackendException("limit") })
        assertEquals("limit", watch.problem)
        assertEquals(good, watch.lastLook)
        assertEquals(now, watch.problemAt)
        assertFalse(watch.due(now + 60_000))
        assertTrue("after a failure it looks again soon", watch.due(now + RepoWatch.AGAIN))
        watch.answered()
        assertNull("an answer elsewhere ends the old warning", watch.problem)
        assertEquals(listOf("a build failed"), look(listOf(run("failure", 2))))
        assertNull(watch.problem)
    }

    @Test
    fun asksAtMostEveryThreeHours_alsoAfterAChangedClock() {
        assertTrue(watch.due(now))
        look()
        assertFalse(watch.due(now + 60_000))
        assertTrue(watch.due(now + RepoWatch.EVERY))
        assertTrue("the clock was set back", watch.due(now - 86_400_000))
    }
}
