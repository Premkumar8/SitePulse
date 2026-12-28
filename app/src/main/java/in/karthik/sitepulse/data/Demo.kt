package `in`.karthik.sitepulse.data

enum class DemoFault { MENU, OFFLINE }

/**
 * A world for showing the app to customers. The websites are invented (.example never exists) and everything lives in memory,
 * so it can neither read nor change real data. The checks, diagnoses and incidents come from the same code as the real ones.
 */
class Demo(private val now: Long) {
    private class Memory : KeyValueStore {
        private val map = java.util.concurrent.ConcurrentHashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
    }

    private class Network(val certificate: Long) : Probe {
        var fault: DemoFault? = null
        override fun get(url: String): ProbeResponse {
            val restaurant = url.startsWith(RESTAURANT.url)
            if (restaurant && fault == DemoFault.OFFLINE) return ProbeResponse(null, url, "", 10_000, FailureCause.TIMEOUT)
            if (url.endsWith("/api/menu")) return if (fault == DemoFault.MENU) ProbeResponse(500, url, "", 240) else ProbeResponse(200, url, """[{"name":"Idli"},{"name":"Dosa"}]""", 180)
            return ProbeResponse(200, url, "<html><title>Sample</title><p>Welcome</p></html>", if (restaurant) 210 else 340, certExpiresAt = certificate)
        }
        override fun resolve(host: String) = 1
        override fun online() = true
    }

    private val network = Network(now + 64 * DAY)
    private var clock = now
    private val runner = CheckRunner(WebsiteDoctor(network, clock = { clock }, pause = {}))
    val sites = SiteStore(Memory())
    val sales = SalesStore(Memory())
    val marketing = MarketingStore(Memory())
    val domains = mapOf("restaurant.example" to now + 21 * DAY)
    val fault: DemoFault? get() = network.fault

    init {
        sites.saveSites(listOf(RESTAURANT, CLINIC, SHOP))
        sites.saveProfile(RESTAURANT, SiteProfile(RESTAURANT.name, RESTAURANT.url, apis = listOf(ApiExpectation("/api/menu", "Menu", "Restaurant menu unavailable"))))
        for (step in DAYS * PER_DAY downTo 1) {
            clock = now - step * DAY / PER_DAY
            network.fault = if (step in BROKEN) DemoFault.MENU else null
            sites.sites().forEach { runner.run(sites, it) }
        }
        sites.incidents().firstOrNull()?.let { sites.saveSolution(it.id, "The free database was paused. Restored it in the provider's dashboard.") }
        fun lead(id: String, name: String, need: String, stage: Stage, rupees: Long, ago: Int, followUp: Long? = null) = sales.saveLead(
            Lead(id, name, need = need, stage = stage, value = rupees * 100, followUpAt = followUp, createdAt = now - ago * DAY, notes = listOf(LeadNote(now - ago * DAY, "Sample note"))), now - ago * DAY,
        )
        lead("1", "Sample customer A", "QR menu for two restaurants", Stage.PROPOSAL, 30_000, 4, now - DAY)
        lead("2", "Sample customer B", "Website for a clinic", Stage.DEMO, 25_000, 9)
        lead("3", "Sample customer C", "Online shop", Stage.WON, 60_000, 12)
        clock = now
        sites.sites().forEach { runner.run(sites, it) }
    }

    /** Breaks or repairs the sample restaurant and checks it, exactly like a real check. */
    fun simulate(fault: DemoFault?, at: Long) {
        clock = maxOf(at, clock + 1)
        network.fault = fault
        runner.run(sites, RESTAURANT)
    }

    companion object {
        const val DAY = 86_400_000L
        private const val DAYS = 30
        private const val PER_DAY = 4
        private val BROKEN = setOf(50, 51)
        val RESTAURANT = Site("https://restaurant.example/", "Sample restaurant")
        val CLINIC = Site("https://clinic.example/", "Sample clinic")
        val SHOP = Site("https://shop.example/", "Sample shop")
    }
}
