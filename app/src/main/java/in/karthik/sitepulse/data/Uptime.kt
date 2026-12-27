package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Totals for one UTC day. [day] is days since 1970-01-01. */
data class UptimeDay(val day: Long, val checks: Int, val passed: Int, val totalMs: Long)

/** Daily totals for up to 90 days, built only from checks that really ran. */
data class UptimeHistory(val days: List<UptimeDay> = emptyList()) {

    fun record(at: Long, passed: Boolean, responseMs: Long): UptimeHistory {
        val day = at / DAY_MS
        val existing = days.firstOrNull { it.day == day } ?: UptimeDay(day, 0, 0, 0)
        val updated = existing.copy(
            checks = existing.checks + 1,
            passed = existing.passed + if (passed) 1 else 0,
            totalMs = existing.totalMs + responseMs,
        )
        return UptimeHistory((days.filter { it.day != day } + updated).sortedBy { it.day }.takeLast(MAX_DAYS))
    }

    /** Percentage of passed checks, or null when there are too few to be meaningful. */
    fun percent(lastDays: Int, now: Long): Double? {
        val recent = recent(lastDays, now)
        val checks = recent.sumOf { it.checks }
        return if (checks < MIN_CHECKS) null else recent.sumOf { it.passed } * 100.0 / checks
    }

    fun averageMs(lastDays: Int, now: Long): Long? {
        val recent = recent(lastDays, now)
        val checks = recent.sumOf { it.checks }
        return if (checks < MIN_CHECKS) null else recent.sumOf { it.totalMs } / checks
    }

    private fun recent(lastDays: Int, now: Long) = days.filter { it.day > now / DAY_MS - lastDays }

    fun toJson(): JSONArray = JSONArray().also { a ->
        days.forEach { a.put(JSONObject().put("d", it.day).put("c", it.checks).put("p", it.passed).put("t", it.totalMs)) }
    }

    companion object {
        const val MAX_DAYS = 90
        const val MIN_CHECKS = 5
        private const val DAY_MS = 86_400_000L

        fun parse(raw: String?): UptimeHistory = if (raw == null) UptimeHistory() else UptimeHistory(
            JSONArray(raw).objects().map { UptimeDay(it.getLong("d"), it.getInt("c"), it.getInt("p"), it.getLong("t")) },
        )
    }
}
