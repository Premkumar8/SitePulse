package `in`.karthik.sitepulse.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Overall state of a website. A 200 homepage alone never produces HEALTHY. */
enum class HealthState { HEALTHY, DEGRADED, DOWN, SLOW, AUTH_REQUIRED }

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
)

/** Independent monitoring profile for one website. */
data class SiteProfile(
    val name: String,
    val baseUrl: String,
    val expectedHomepageText: String? = null,
    val apis: List<ApiExpectation> = emptyList(),
    val slowHomepageMs: Long = 2000,
)

/** One check result. [detail] never contains raw server responses or secrets. */
data class Finding(
    val component: String,
    val healthy: Boolean,
    val detail: String,
    val failureSummary: String? = null,
)

data class DoctorReport(
    val siteName: String,
    val state: HealthState,
    val findings: List<Finding>,
    val homepageCode: Int? = null,
    val responseMs: Long = 0,
    val checkedAt: Long = 0,
) {
    /** Headline such as "DEGRADED — Restaurant menu unavailable". */
    val headline: String
        get() {
            val failure = findings.firstOrNull { !it.healthy }?.failureSummary
            return when (state) {
                HealthState.HEALTHY -> "HEALTHY — All checks passed"
                HealthState.SLOW -> "SLOW — Homepage response is slow"
                HealthState.AUTH_REQUIRED -> "AUTHENTICATION REQUIRED — Login page returned"
                HealthState.DOWN -> "DOWN — ${failure ?: "Website unavailable"}"
                HealthState.DEGRADED -> "DEGRADED — ${failure ?: "Checks failing"}"
            }
        }
}

/**
 * Deterministic website diagnostics. It checks the homepage content and each
 * configured API, then aggregates the results into one state.
 */
class WebsiteDoctor(private val client: OkHttpClient = defaultClient()) {

    fun diagnose(profile: SiteProfile): DoctorReport {
        val findings = mutableListOf<Finding>()
        val homepage = fetch(profile.baseUrl)
        val homepageState = evaluateHomepage(profile, homepage, findings)

        profile.apis.forEach { api ->
            val url = join(profile.baseUrl, api.path)
            findings += evaluateApi(api, fetch(url))
        }

        val apiFailing = findings.any { !it.healthy && it.component != "Homepage" }
        val state = when {
            homepageState == HealthState.DOWN -> HealthState.DOWN
            homepageState == HealthState.AUTH_REQUIRED -> HealthState.AUTH_REQUIRED
            apiFailing || homepageState == HealthState.DEGRADED -> HealthState.DEGRADED
            homepageState == HealthState.SLOW -> HealthState.SLOW
            else -> HealthState.HEALTHY
        }
        return DoctorReport(profile.name, state, findings, homepage.code, homepage.elapsedMs, System.currentTimeMillis())
    }

    private fun evaluateHomepage(profile: SiteProfile, page: Fetched, findings: MutableList<Finding>): HealthState {
        val code = page.code
        if (page.error != null) {
            findings += Finding("Homepage", false, "Unreachable (${page.error})", "Website unavailable")
            return HealthState.DOWN
        }
        if (code == 401 || code == 403 || page.finalUrl.contains("/login") || page.finalUrl.contains("/signin")) {
            findings += Finding("Homepage", false, "Redirected to a login page", "Login page returned")
            return HealthState.AUTH_REQUIRED
        }
        if (code == null || code !in 200..299) {
            findings += Finding("Homepage", false, "HTTP ${code ?: "none"}", "Website unavailable")
            return HealthState.DOWN
        }
        if (page.body.isBlank()) {
            findings += Finding("Homepage", false, "Empty response body", "Website returned an empty page")
            return HealthState.DEGRADED
        }
        if (ERROR_MARKERS.any { page.body.contains(it, ignoreCase = true) }) {
            findings += Finding("Homepage", false, "Error page content detected", "Website showing an error page")
            return HealthState.DEGRADED
        }
        val expected = profile.expectedHomepageText
        if (expected != null && !page.body.contains(expected, ignoreCase = true)) {
            findings += Finding("Homepage", false, "Expected text not found", "Expected homepage content missing")
            return HealthState.DEGRADED
        }
        if (page.elapsedMs > profile.slowHomepageMs) {
            findings += Finding("Homepage", false, "Responded in ${page.elapsedMs} ms", "Homepage is slow")
            return HealthState.SLOW
        }
        findings += Finding("Homepage", true, "HTTP $code in ${page.elapsedMs} ms")
        return HealthState.HEALTHY
    }

    private fun evaluateApi(api: ApiExpectation, response: Fetched): Finding {
        val component = api.label
        fun fail(detail: String) = Finding(component, false, detail, api.failureSummary)

        if (response.error != null) return fail("Unreachable (${response.error})")
        if (response.code != api.expectedStatus) return fail("HTTP ${response.code ?: "none"}")
        val body = response.body.trim()
        if (body.startsWith("<")) return fail("Returned HTML instead of JSON")
        if (response.elapsedMs > api.maxResponseMs) return fail("Responded in ${response.elapsedMs} ms")

        return try {
            if (api.expectArray) {
                val array = JSONArray(body)
                if (array.length() < api.minRecords) {
                    return fail("Returned ${array.length()} records, expected at least ${api.minRecords}")
                }
                for (i in 0 until array.length()) {
                    val record = array.optJSONObject(i)
                    if (record == null || api.requiredFields.any { !record.has(it) || record.isNull(it) }) {
                        return fail("Records are missing required fields")
                    }
                }
                Finding(component, true, "${array.length()} records")
            } else {
                val obj = JSONObject(body)
                if (obj.length() < api.minRecords) return fail("Returned an empty object")
                Finding(component, true, "Object with ${obj.length()} fields")
            }
        } catch (e: org.json.JSONException) {
            fail("Invalid JSON")
        }
    }

    private fun fetch(url: String): Fetched {
        val started = System.currentTimeMillis()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SitePulse/0.2 Android")
            .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
            .get()
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                Fetched(
                    code = response.code,
                    finalUrl = response.request.url.toString(),
                    body = response.body?.string().orEmpty(),
                    elapsedMs = System.currentTimeMillis() - started,
                    error = null,
                )
            }
        } catch (e: IOException) {
            Fetched(null, url, "", System.currentTimeMillis() - started, e.javaClass.simpleName.ifBlank { "IOException" })
        }
    }

    private class Fetched(
        val code: Int?,
        val finalUrl: String,
        val body: String,
        val elapsedMs: Long,
        val error: String?,
    )

    companion object {
        private val ERROR_MARKERS = listOf("Application error", "Internal Server Error", "Database connection")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        internal fun join(base: String, path: String): String =
            base.trimEnd('/') + "/" + path.trimStart('/')
    }
}

/** Restaurant profile for Amutha Surabi. Counts are minimums, not fixed values. */
object RestaurantProfiles {
    fun amuthaSurabi(baseUrl: String = "https://am-one-topaz.vercel.app/"): SiteProfile = SiteProfile(
        name = "Amutha Surabi",
        baseUrl = baseUrl,
        expectedHomepageText = "Amutha",
        apis = listOf(
            ApiExpectation(
                path = "/api/items",
                label = "Menu items",
                failureSummary = "Restaurant menu unavailable",
                requiredFields = listOf("name"),
            ),
            ApiExpectation(
                path = "/api/categories",
                label = "Menu categories",
                failureSummary = "Restaurant menu unavailable",
                requiredFields = listOf("name"),
            ),
            ApiExpectation(
                path = "/api/settings",
                label = "Restaurant settings",
                failureSummary = "Restaurant settings unavailable",
                expectArray = false,
            ),
        ),
    )
}

/** Serialises a report for on-device storage. Contains only check results, never raw responses. */
fun DoctorReport.toJson(): JSONObject = JSONObject()
    .put("siteName", siteName)
    .put("state", state.name)
    .put("homepageCode", homepageCode ?: JSONObject.NULL)
    .put("responseMs", responseMs)
    .put("checkedAt", checkedAt)
    .put("findings", JSONArray().also { array ->
        findings.forEach {
            array.put(
                JSONObject()
                    .put("component", it.component)
                    .put("healthy", it.healthy)
                    .put("detail", it.detail)
                    .put("failureSummary", it.failureSummary ?: JSONObject.NULL)
            )
        }
    })

fun JSONObject.toDoctorReport(): DoctorReport {
    val array = getJSONArray("findings")
    val findings = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        Finding(
            component = o.getString("component"),
            healthy = o.getBoolean("healthy"),
            detail = o.getString("detail"),
            failureSummary = if (o.isNull("failureSummary")) null else o.getString("failureSummary"),
        )
    }
    return DoctorReport(
        siteName = getString("siteName"),
        state = HealthState.valueOf(getString("state")),
        findings = findings,
        homepageCode = if (isNull("homepageCode")) null else getInt("homepageCode"),
        responseMs = getLong("responseMs"),
        checkedAt = getLong("checkedAt"),
    )
}

/** Chooses which website gets a full profile. Other sites keep the plain HTTP check. */
object ProfileRegistry {
    fun profileFor(site: Site): SiteProfile? =
        if (site.url.contains("am-one-topaz.vercel.app")) RestaurantProfiles.amuthaSurabi(site.url) else null
}

/** Runs the right check for a site, stores the result, and returns the list-level result. */
class CheckRunner(
    private val doctor: WebsiteDoctor = WebsiteDoctor(),
    private val plainChecker: SiteChecker = SiteChecker(),
) {
    fun run(store: SiteStore, site: Site): CheckResult {
        val profile = ProfileRegistry.profileFor(site)
        if (profile == null) {
            return plainChecker.check(site.url).also { store.addResult(it) }
        }
        val report = doctor.diagnose(profile)
        store.saveDoctorReport(site.url, report)
        val result = CheckResult(
            url = site.url,
            ok = report.state == HealthState.HEALTHY || report.state == HealthState.SLOW,
            httpCode = report.homepageCode,
            message = report.headline,
            responseMs = report.responseMs,
            checkedAt = report.checkedAt,
        )
        store.addResult(result)
        return result
    }
}
