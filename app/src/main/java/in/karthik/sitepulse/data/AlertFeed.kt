package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** What woke the app up to ask the backend for alerts. */
enum class Wake(val label: String, val automatic: Boolean) {
    ALARM("Timer", true), WORKER("Background check", true), WATCH("Live watch", true), PUSH("Instant push", true),
    OPENED("App opened", false), MANUAL("Your tap", false),
}

data class Poll(val at: Long, val wake: Wake, val ok: Boolean, val alerts: Int, val detail: String = "")

/** Chooses when the phone asks the backend again. */
object PollPlan {
    /** The backend checks every 15 minutes. */
    const val BACKEND_PERIOD = 15 * 60_000L
    /** Asking shortly after each check brings alerts early, and while the free database is awake anyway. */
    const val LAG = 60_000L
    /** Android delivers such a timer at most about once in 9 minutes while the phone sleeps. */
    const val SHORTEST = 9 * 60_000L

    fun nextAt(now: Long, heartbeat: Long?): Long {
        // An old or future heartbeat says nothing about the next check.
        if (heartbeat == null || heartbeat > now + 60_000 || now - heartbeat > 2 * 3_600_000L) return now + BACKEND_PERIOD
        val earliest = now + SHORTEST
        val first = heartbeat + LAG
        val periods = Math.floorDiv(earliest - first + BACKEND_PERIOD - 1, BACKEND_PERIOD)
        return first + periods * BACKEND_PERIOD
    }
}

/** Remembers every request to the backend, so gaps can be shown instead of guessed. */
class PollLog(private val kv: KeyValueStore) {

    /** Newest first. */
    fun all(): List<Poll> = kv.get("polls")?.let { raw ->
        JSONArray(raw).objects().map { Poll(it.getLong("at"), Wake.valueOf(it.getString("wake")), it.getBoolean("ok"), it.getInt("alerts"), it.optString("detail")) }
    } ?: emptyList()

    fun add(poll: Poll) = synchronized(LOCK) {
        val list = (listOf(poll) + all()).take(MAX)
        kv.put("polls", JSONArray().also { a -> list.forEach {
            a.put(JSONObject().put("at", it.at).put("wake", it.wake.name).put("ok", it.ok).put("alerts", it.alerts).put("detail", it.detail))
        } }.toString())
    }

    /** The planned time of the next timer. Null when no timer was set. */
    var nextAt: Long?
        get() = kv.get("next")?.toLongOrNull()
        set(value) = kv.put("next", value?.toString())

    var heartbeat: Long?
        get() = kv.get("heartbeat")?.toLongOrNull()
        set(value) = kv.put("heartbeat", value?.toString())

    /** Set when the app finds out that Android had removed its timers, and until when nothing could arrive. */
    var lastStop: Pair<Long, Long>?
        get() = kv.get("stop")?.split("-")?.let { it[0].toLong() to it[1].toLong() }
        set(value) = kv.put("stop", value?.let { "${it.first}-${it.second}" })

    var liveWatch: Boolean
        get() = kv.get("live") == "on"
        set(value) = kv.put("live", if (value) "on" else null)

    /** Consecutive failures at the top of the list. */
    fun failures(): Int = all().takeWhile { !it.ok }.size

    /** The longest time without a successful automatic request since [from], in milliseconds. */
    fun longestGap(from: Long, now: Long): Long? {
        val times = all().filter { it.ok && it.wake.automatic && it.at >= from }.map { it.at }.sorted()
        if (times.isEmpty()) return null
        return (times + now).zipWithNext { a, b -> b - a }.max()
    }

    companion object {
        const val MAX = 150
        private val LOCK = Any()
    }
}

/** The circumstances in which an alert arrived, measured by the phone at that moment. */
data class Arrival(val wake: Wake, val appOnScreen: Boolean, val locked: Boolean, val asleep: Boolean, val delayMs: Long?) {
    /** True only when nobody had to touch the phone. */
    val handsFree: Boolean get() = wake.automatic && !appOnScreen

    fun text(): String {
        val how = if (handsFree) "Arrived by itself (${wake.label.lowercase()})" else "Fetched while the app was in use (${wake.label.lowercase()})"
        val phone = listOfNotNull(
            if (appOnScreen) "app open" else "app closed",
            if (locked) "phone locked" else "phone unlocked",
            if (asleep) "deep sleep" else null,
        ).joinToString(", ")
        val delay = delayMs?.let { ms -> ", " + (if (ms < 60_000) "less than a minute" else "${ms / 60_000} min") + " after the backend reported it" }.orEmpty()
        return "$how: $phone$delay"
    }
}
