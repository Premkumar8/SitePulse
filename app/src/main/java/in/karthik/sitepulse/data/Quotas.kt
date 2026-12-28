package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** A free-plan limit. The numbers come from the provider's own page and are entered by the owner. */
data class Quota(val id: String, val provider: String, val what: String, val limit: Double?, val used: Double?, val unit: String, val updatedAt: Long?, val link: String) {
    val percent: Int? get() = if (limit == null || limit <= 0 || used == null) null else (used * 100 / limit).toInt()
    fun stale(now: Long): Boolean = updatedAt == null || now - updatedAt > 7 * 86_400_000L

    val advice: String? get() = percent?.let {
        when {
            it >= 100 -> "The limit is reached. Many free services stop until the next month."
            it >= 90 -> "Almost used up. Reduce use now."
            it >= 75 -> "Watch it every day until the month ends."
            it >= 50 -> "More than half is used."
            else -> null
        }
    }
}

/** Reminders about free limits. It never buys, upgrades or cancels anything. */
class QuotaStore(private val kv: KeyValueStore) {
    fun all(): List<Quota> = kv.get("quotas")?.let { raw ->
        JSONArray(raw).objects().map {
            Quota(it.getString("id"), it.getString("provider"), it.getString("what"), it.num("limit"), it.num("used"), it.getString("unit"),
                if (it.isNull("at")) null else it.getLong("at"), it.getString("link"))
        }
    } ?: STARTERS

    fun save(quota: Quota) {
        val list = all()
        write(if (list.any { it.id == quota.id }) list.map { if (it.id == quota.id) quota else it } else list + quota)
    }

    /** Writes measured values. Limits stay as the owner entered them. */
    fun apply(values: List<Triple<String, Double, String>>, now: Long) = values.forEach { (id, used, unit) ->
        val old = all().firstOrNull { it.id == id } ?: Quota(id, "Neon", if (id == "neon-storage") "Database size" else "Traffic this month", null, null, unit, null, "https://console.neon.tech")
        if (old.unit == unit) save(old.copy(used = used, updatedAt = now))
    }

    fun remove(id: String) = write(all().filter { it.id != id })

    private fun write(list: List<Quota>) = kv.put("quotas", JSONArray().also { a ->
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("provider", it.provider).put("what", it.what).put("limit", it.limit ?: JSONObject.NULL)
                .put("used", it.used ?: JSONObject.NULL).put("unit", it.unit).put("at", it.updatedAt ?: JSONObject.NULL).put("link", it.link))
        }
    }.toString())

    private fun JSONObject.num(key: String) = if (isNull(key)) null else getDouble(key)

    companion object {
        /** Only the Neon limit was looked up, on 28 December 2026. The others stay empty until the owner enters them. */
        val STARTERS = listOf(
            Quota("neon", "Neon", "Database compute this month", 100.0, null, "CU-hours", null, "https://console.neon.tech"),
            Quota("vercel", "Vercel", "Function use this month", null, null, "hours", null, "https://vercel.com/dashboard/usage"),
            Quota("supabase", "Supabase", "Database size", null, null, "MB", null, "https://supabase.com/dashboard"),
            Quota("github", "GitHub Actions", "Minutes in private repositories", null, null, "minutes", null, "https://github.com/settings/billing"),
            Quota("oracle", "Oracle Cloud", "Outgoing traffic", null, null, "GB", null, "https://cloud.oracle.com"),
        )
    }
}
