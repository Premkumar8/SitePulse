package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** One read-only API that must return usable data, not just a 2xx status. */
data class ApiExpectation(
    val path: String,
    val label: String,
    val failureSummary: String,
    val expectedStatus: Int = 200,
    val expectArray: Boolean = true,
    val minRecords: Int = 1,
    val requiredFields: List<String> = emptyList(),
    val maxResponseMs: Long = 3000,
    /** Points taken from the health score when this API fails. */
    val weight: Int = 30,
)

/** Independent monitoring profile for one website. */
data class SiteProfile(
    val name: String,
    val baseUrl: String,
    val expectedHomepageText: String? = null,
    val apis: List<ApiExpectation> = emptyList(),
    val slowHomepageMs: Long = 2000,
    /** True for apps that open on a login page, where that page is the healthy result. */
    val loginPageExpected: Boolean = false,
    /** Alerts are paused until this time. 0 means no maintenance window. */
    val maintenanceUntil: Long = 0,
    /** Products or dishes that the visual inspection must see. 0 means not checked. */
    val minProducts: Int = 0,
) {
    fun inMaintenance(now: Long): Boolean = maintenanceUntil > now
}

fun SiteProfile.toJson(): JSONObject = JSONObject()
    .put("expectedHomepageText", expectedHomepageText ?: JSONObject.NULL)
    .put("slowHomepageMs", slowHomepageMs)
    .put("loginPageExpected", loginPageExpected)
    .put("maintenanceUntil", maintenanceUntil)
    .put("minProducts", minProducts)
    .put("apis", JSONArray().also { array ->
        apis.forEach {
            array.put(
                JSONObject()
                    .put("path", it.path)
                    .put("label", it.label)
                    .put("failureSummary", it.failureSummary)
                    .put("expectedStatus", it.expectedStatus)
                    .put("expectArray", it.expectArray)
                    .put("minRecords", it.minRecords)
                    .put("requiredFields", JSONArray(it.requiredFields))
                    .put("maxResponseMs", it.maxResponseMs)
                    .put("weight", it.weight)
            )
        }
    })

fun JSONObject.toSiteProfile(site: Site): SiteProfile = SiteProfile(
    name = site.name,
    baseUrl = site.url,
    expectedHomepageText = stringOrNull("expectedHomepageText"),
    slowHomepageMs = getLong("slowHomepageMs"),
    loginPageExpected = getBoolean("loginPageExpected"),
    maintenanceUntil = getLong("maintenanceUntil"),
    minProducts = optInt("minProducts"),
    apis = getJSONArray("apis").objects().map { o ->
        val fields = o.getJSONArray("requiredFields")
        ApiExpectation(
            path = o.getString("path"),
            label = o.getString("label"),
            failureSummary = o.getString("failureSummary"),
            expectedStatus = o.getInt("expectedStatus"),
            expectArray = o.getBoolean("expectArray"),
            minRecords = o.getInt("minRecords"),
            requiredFields = (0 until fields.length()).map { fields.getString(it) },
            maxResponseMs = o.getLong("maxResponseMs"),
            weight = o.getInt("weight"),
        )
    },
)

/** Restaurant profile for Amutha Surabi. Counts are minimums, not fixed values. */
object RestaurantProfiles {
    private val HOSTS = listOf("am-one-topaz.vercel.app", "amuthasurabirestaurant.in")

    fun matches(url: String): Boolean = HOSTS.any { url.contains("//$it") || url.contains("//www.$it") }

    fun amuthaSurabi(baseUrl: String = "https://am-one-topaz.vercel.app/"): SiteProfile = SiteProfile(
        name = "Amutha Surabi",
        baseUrl = baseUrl,
        expectedHomepageText = "Amutha",
        apis = restaurantApis(),
    )

    fun restaurantApis(): List<ApiExpectation> = listOf(
        ApiExpectation(
            path = "/api/items",
            label = "Menu items",
            failureSummary = "Restaurant menu unavailable",
            requiredFields = listOf("name"),
            weight = 40,
        ),
        ApiExpectation(
            path = "/api/categories",
            label = "Menu categories",
            failureSummary = "Restaurant menu unavailable",
            requiredFields = listOf("name"),
            weight = 30,
        ),
        ApiExpectation(
            path = "/api/settings",
            label = "Restaurant settings",
            failureSummary = "Restaurant settings unavailable",
            expectArray = false,
            weight = 20,
        ),
    )
}

/** Starting profile for a site the user has not configured. */
object ProfileRegistry {
    fun defaultFor(site: Site): SiteProfile =
        if (RestaurantProfiles.matches(site.url)) {
            RestaurantProfiles.amuthaSurabi(site.url).copy(name = site.name)
        } else {
            // Unknown apps may legitimately open on a login page, so that is not a failure by default.
            SiteProfile(name = site.name, baseUrl = site.url, slowHomepageMs = 4000, loginPageExpected = true)
        }
}
