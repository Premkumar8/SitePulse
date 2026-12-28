package `in`.karthik.sitepulse.data

enum class Retention(val label: String, val days: Int?) {
    KEEP("Keep everything", null), YEAR("1 year", 365), QUARTER("90 days", 90), MONTH("30 days", 30);
}

/** How long history is kept. Nothing is deleted until the user chooses a limit. Leads, quotations and campaigns are never touched. */
class RetentionStore(private val kv: KeyValueStore) {
    var limit: Retention
        get() = Retention.entries.firstOrNull { it.name == kv.get("retention") } ?: Retention.KEEP
        set(value) = kv.put("retention", value.name)

    /** Returns how many entries were removed. */
    fun apply(sites: SiteStore, alerts: AlertStore, agents: AgentStore, now: Long): Int {
        val days = limit.days ?: return 0
        val before = now - days * 86_400_000L
        return sites.forgetIncidents(before) + alerts.forget(before) + agents.forget(before)
    }
}
