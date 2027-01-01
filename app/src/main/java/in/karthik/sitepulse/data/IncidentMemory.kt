package `in`.karthik.sitepulse.data

data class PastIncidents(val sameSite: List<Incident>, val otherSites: List<Incident>, /** Notes of the user about what solved them, newest first. */ val solutions: List<String>) {
    val any: Boolean get() = sameSite.isNotEmpty() || otherSites.isNotEmpty()

    /** Median, because one very long outage says little about the next one. */
    val usualMs: Long? get() = (sameSite + otherSites).mapNotNull { i -> i.resolvedAt?.minus(i.openedAt) }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
}

/** Finds earlier incidents with the same problem. It compares recorded titles and draws no other conclusion. */
object IncidentMemory {
    fun lookUp(incident: Incident, store: SiteStore): PastIncidents {
        val key = key(incident)
        val same = store.incidents().filter { it.id != incident.id && !it.active && it.openedAt < incident.openedAt && key(it) == key }.sortedByDescending { it.openedAt }
        val (here, elsewhere) = same.partition { it.siteUrl == incident.siteUrl }
        return PastIncidents(here, elsewhere, (here + elsewhere).mapNotNull { store.solution(it.id) }.distinct().take(3))
    }

    /** Numbers differ between two reports of the same problem, for example the response time. */
    private fun key(incident: Incident) = incident.title.lowercase().replace(Regex("\\d+"), "#")
}
