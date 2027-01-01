package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class RetentionTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    @Test
    fun onlyOldFinishedHistory_isDeleted_andOnlyWhenAsked() {
        fun incident(id: String, status: IncidentStatus, opened: Long, resolved: Long?) = Incident(id, "https://a.example/", "A", "Down", Severity.CRITICAL, status, opened, resolved)
        val sites = MemoryStore()
        sites.put("incidents", JSONArray().apply {
            put(incident("recent", IncidentStatus.RESOLVED, now - 40 * day, now - 5 * day).toJson())
            put(incident("old", IncidentStatus.RESOLVED, now - 60 * day, now - 50 * day).toJson())
            put(incident("still open", IncidentStatus.OPEN, now - 400 * day, null).toJson())
        }.toString())
        val store = SiteStore(sites)
        assertEquals(3, store.incidents().size)
        val alerts = AlertStore(MemoryStore())
        listOf(1L, 31L).forEach { alerts.deliver(Alert("a$it", now - it * day, "INFO", "t", "b", "Test"), 12) { true } }
        val kv = MemoryStore()
        val agents = AgentStore(kv)
        listOf(31L, 1L).forEach { agents.log(AgentRun(Agent.DOCTOR, now - it * day, true, "ok", "Schedule")) }
        val retention = RetentionStore(kv)

        assertEquals(0, retention.apply(store, alerts, agents, now))
        retention.limit = Retention.MONTH
        assertEquals(3, retention.apply(store, alerts, agents, now))
        assertEquals(setOf("recent", "still open"), store.incidents().map { it.id }.toSet())
        assertEquals(listOf("a1"), alerts.all().map { it.id })
        assertEquals(1, agents.runs().size)
        assertEquals(0, retention.apply(store, alerts, agents, now))
    }
}
