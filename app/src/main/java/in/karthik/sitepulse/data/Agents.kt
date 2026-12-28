package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** The agents that exist. Each one is code that really runs, and [permission] says what it may do. */
enum class Agent(val title: String, val purpose: String, val permission: String) {
    DOCTOR("Website Doctor", "Checks every website and opens incidents.", "Reads your websites. Changes nothing."),
    VISUAL("Visual Inspector", "Opens a website in a real browser and looks for visible problems.", "Reads allowed websites through your backend. Changes nothing."),
    RECOVERY("Recovery", "Reads the state of the recovery workflow and the backend's recoveries.", "Reads only. Starting a recovery always follows the settings and approvals in Cloud backend."),
    DEPLOYMENTS("GitHub Watch", "Reads workflow runs, releases and commits.", "Reads public GitHub data. Changes nothing."),
    BRIEFING("Morning Briefing", "Writes a daily summary from real check results.", "Reads data on this phone and shows a notification."),
    MARKETING("Campaign Writer", "Prepares campaigns and advertisements for your software.", "Writes drafts on this phone. You approve and post them."),
    OPPORTUNITY("Opportunity Research", "Compares business ideas with your software, your leads and public counts of businesses.", "Sends only a city and a trade to OpenStreetMap. Contacts nobody."),
}

data class AgentRun(val agent: Agent, val at: Long, val ok: Boolean, val summary: String, val trigger: String)

class AgentStore(private val kv: KeyValueStore) {
    fun enabled(agent: Agent): Boolean = kv.get("off:${agent.name}") == null
    fun setEnabled(agent: Agent, on: Boolean) = kv.put("off:${agent.name}", if (on) null else "1")

    /** Stops all agents on this phone at once, without forgetting which ones were switched on. */
    var paused: Boolean
        get() = kv.get("paused") != null
        set(value) = kv.put("paused", if (value) "1" else null)

    fun mayRun(agent: Agent): Boolean = !paused && enabled(agent)

    /** Newest first. */
    fun runs(): List<AgentRun> = kv.get("runs")?.let { raw ->
        JSONArray(raw).objects().mapNotNull { o ->
            val agent = Agent.entries.firstOrNull { it.name == o.getString("agent") } ?: return@mapNotNull null
            AgentRun(agent, o.getLong("at"), o.getBoolean("ok"), o.getString("summary"), o.getString("trigger"))
        }
    } ?: emptyList()

    fun log(run: AgentRun) = synchronized(LOCK) { save((listOf(run) + runs()).take(MAX_RUNS)) }

    fun forget(before: Long): Int = synchronized(LOCK) {
        val all = runs()
        val keep = all.filter { it.at >= before }
        if (keep.size < all.size) save(keep)
        all.size - keep.size
    }

    private fun save(runs: List<AgentRun>) {
        val array = JSONArray()
        runs.forEach {
            array.put(JSONObject().put("agent", it.agent.name).put("at", it.at).put("ok", it.ok).put("summary", it.summary).put("trigger", it.trigger))
        }
        kv.put("runs", array.toString())
    }

    /** Hour of the daily briefing in the phone's time. */
    var briefingHour: Int
        get() = kv.get("briefing_hour")?.toIntOrNull() ?: 8
        set(value) = kv.put("briefing_hour", value.toString())

    companion object {
        const val MAX_RUNS = 150
        private val LOCK = Any()
    }
}

/** Summary built only from stored results. Anything that was not measured is named as such. */
object Briefing {
    fun write(store: SiteStore, now: Long, extra: List<String> = emptyList()): String {
        val sites = store.sites()
        val reports = sites.map { it to store.latestDoctorReport(it.url) }
        val states = reports.associate { (site, report) ->
            site to (report?.displayState(now, store.intervalMinutes) ?: HealthState.UNKNOWN)
        }
        val failing = states.filterValues { it.measurable && !it.usable }.keys
        val working = states.count { it.value.usable }
        val unknown = states.size - failing.size - working
        val since = now - DAY_MS
        val incidents = store.incidents()
        val opened = incidents.count { it.openedAt >= since }
        val resolved = incidents.count { (it.resolvedAt ?: 0) >= since }
        val certificates = reports.mapNotNull { (site, report) ->
            report?.certExpiresAt?.let { site.name to (it - now) / DAY_MS }?.takeIf { it.second <= 30 }
        }.sortedBy { it.second }
        val slowest = reports.filter { (site, report) -> report != null && states.getValue(site).usable }.maxByOrNull { it.second!!.responseMs }

        return buildList {
            add("$working of ${sites.size} websites are working." + if (unknown > 0) " $unknown have no current result." else "")
            failing.forEach { site -> add("${site.name}: ${reports.first { it.first == site }.second!!.headline.substringAfter(" — ")}.") }
            add(
                if (opened == 0 && resolved == 0) "No incidents in the last 24 hours."
                else "Last 24 hours: $opened incident${if (opened == 1) "" else "s"} opened, $resolved resolved."
            )
            slowest?.let { (site, report) -> add("Slowest: ${site.name}, ${report!!.responseMs} ms.") }
            certificates.take(3).forEach { (name, days) -> add("$name: SSL certificate expires in $days days.") }
            addAll(extra)
        }.joinToString("\n")
    }

    private const val DAY_MS = 86_400_000L
}
