package `in`.karthik.sitepulse.data

/** Answers from a table of paths, so every failure can be simulated exactly. */
class FakeProbe(var now: Long = 1_800_000_000_000) : Probe {
    val base = "https://restaurant.example/"
    val routes = mutableMapOf(
        "" to page("<html>Amutha Surabi menu</html>"),
        "api/items" to page("""[{"name":"Idli"},{"name":"Dosa"}]"""),
        "api/categories" to page("""[{"name":"Tiffin"},{"name":"Meals"}]"""),
        "api/settings" to page("""{"open":true}"""),
    )
    var addresses: Int? = 1
    var phoneOnline = true
    val requested = mutableListOf<String>()

    /** Runs before each homepage request, to change the answer between attempts. */
    var beforeHomepage: (Int) -> Unit = {}
    private var homepageRequests = 0

    override fun get(url: String): ProbeResponse {
        requested += url
        val path = url.removePrefix(base)
        if (path.isEmpty()) beforeHomepage(++homepageRequests)
        val response = routes[path] ?: page("", 404)
        return if (response.finalUrl.isEmpty()) response.copy(finalUrl = url) else response
    }

    override fun resolve(host: String): Int? = addresses
    override fun online(): Boolean = phoneOnline

    fun doctor() = WebsiteDoctor(this, clock = { now }, pause = {})
    fun profile() = RestaurantProfiles.amuthaSurabi(base)

    companion object {
        fun page(body: String, code: Int = 200, ms: Long = 100, finalUrl: String = "", cert: Long? = null) =
            ProbeResponse(code, finalUrl, body, ms, certExpiresAt = cert)
        fun broken(cause: FailureCause) = ProbeResponse(null, "", "", 100, failure = cause)
    }
}

class MemoryStore(val map: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}
