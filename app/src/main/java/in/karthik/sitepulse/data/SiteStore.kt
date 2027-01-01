package `in`.karthik.sitepulse.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores monitored sites, profiles, results, uptime and incidents on the device.
 * Keys used by earlier builds are unchanged, so saved data survives an update.
 */
class SiteStore(private val kv: KeyValueStore) {
    constructor(context: Context) : this(PrefsKeyValueStore(context, "sitepulse"))

    fun sites(): List<Site> {
        val raw = kv.get(KEY_SITES) ?: return DEFAULT_SITES
        return JSONArray(raw).objects().map { o ->
            Site(url = o.getString("url"), name = o.getString("name"), workflowUrl = o.stringOrNull("workflowUrl"))
        }
    }

    fun saveSites(sites: List<Site>) {
        val array = JSONArray()
        sites.forEach {
            array.put(
                JSONObject()
                    .put("url", it.url)
                    .put("name", it.name)
                    .put("workflowUrl", it.workflowUrl ?: JSONObject.NULL)
            )
        }
        kv.put(KEY_SITES, array.toString())
    }

    /**
     * Replaces an address that was wrong in the default list. Settings move to the new address. Results do not,
     * because they describe the old one, and its open incident is closed.
     */
    fun correctAddress(old: String, new: String): Boolean {
        val sites = sites()
        val saved = kv.get(KEY_SITES) != null
        if (saved && sites.none { it.url == old }) return false
        if (!saved && listOf(KEY_HISTORY_PREFIX, KEY_DOCTOR_PREFIX, KEY_PROFILE_PREFIX).all { kv.get(it + old) == null }) return false
        if (saved) saveSites(sites.map { if (it.url == old) it.copy(url = new) else it }.distinctBy { it.url })
        kv.get(KEY_PROFILE_PREFIX + old)?.let { if (kv.get(KEY_PROFILE_PREFIX + new) == null) kv.put(KEY_PROFILE_PREFIX + new, it) }
        listOf(KEY_PROFILE_PREFIX, KEY_HISTORY_PREFIX, KEY_DOCTOR_PREFIX, KEY_UPTIME_PREFIX).forEach { kv.put(it + old, null) }
        synchronized(LOCK) {
            val now = System.currentTimeMillis()
            val array = JSONArray()
            incidents().forEach {
                val closed = if (it.siteUrl == old && it.active) it.copy(
                    status = IncidentStatus.RESOLVED,
                    resolvedAt = now,
                    timeline = it.timeline + IncidentEvent(now, "Closed: the app was checking the wrong address"),
                ) else it
                array.put(closed.toJson())
            }
            kv.put(KEY_INCIDENTS, array.toString())
        }
        return true
    }

    fun profile(site: Site): SiteProfile =
        kv.get(KEY_PROFILE_PREFIX + site.url)?.let { JSONObject(it).toSiteProfile(site) } ?: ProfileRegistry.defaultFor(site)

    fun saveProfile(site: Site, profile: SiteProfile) = kv.put(KEY_PROFILE_PREFIX + site.url, profile.toJson().toString())

    fun history(url: String): List<CheckResult> =
        kv.get(KEY_HISTORY_PREFIX + url)?.let { JSONArray(it).toCheckResults() } ?: emptyList()

    fun addResult(result: CheckResult) = synchronized(LOCK) {
        val array = JSONArray()
        (history(result.url) + result).takeLast(MAX_HISTORY).forEach { array.put(it.toJson()) }
        kv.put(KEY_HISTORY_PREFIX + result.url, array.toString())
        kv.put(
            KEY_UPTIME_PREFIX + result.url,
            uptime(result.url).record(result.checkedAt, result.ok, result.responseMs).toJson().toString(),
        )
    }

    fun latest(url: String): CheckResult? = history(url).lastOrNull()

    fun uptime(url: String): UptimeHistory = UptimeHistory.parse(kv.get(KEY_UPTIME_PREFIX + url))

    fun saveDoctorReport(url: String, report: DoctorReport) = kv.put(KEY_DOCTOR_PREFIX + url, report.toJson().toString())

    fun latestDoctorReport(url: String): DoctorReport? =
        kv.get(KEY_DOCTOR_PREFIX + url)?.let { JSONObject(it).toDoctorReport() }

    /** Newest first. */
    fun incidents(): List<Incident> =
        kv.get(KEY_INCIDENTS)?.let { raw -> JSONArray(raw).objects().map { it.toIncident() } } ?: emptyList()

    /** What the user wrote about how an incident was solved. */
    fun solution(incidentId: String): String? = kv.get("solution:$incidentId")
    fun saveSolution(incidentId: String, text: String) = kv.put("solution:$incidentId", text.trim().take(500).ifEmpty { null })

    fun activeIncident(url: String): Incident? = incidents().firstOrNull { it.siteUrl == url && it.active }

    /** Applies one report to the site's incident as a single step, so parallel checks cannot lose updates. */
    fun updateIncident(site: Site, report: DoctorReport, inMaintenance: Boolean): IncidentOutcome = synchronized(LOCK) {
        val all = incidents()
        val current = all.firstOrNull { it.siteUrl == site.url && it.active }
        val outcome = IncidentEngine.apply(site, report, current, inMaintenance)
        val incident = outcome.incident
        if (incident != null && incident != current) {
            val array = JSONArray()
            (listOf(incident) + all.filter { it.id != incident.id })
                .sortedByDescending { it.openedAt }
                .take(MAX_INCIDENTS)
                .forEach { array.put(it.toJson()) }
            kv.put(KEY_INCIDENTS, array.toString())
        }
        outcome
    }

    /** Removes resolved incidents that ended before [before]. Open ones always stay. */
    fun forgetIncidents(before: Long): Int = synchronized(LOCK) {
        val all = incidents()
        val keep = all.filter { it.active || (it.resolvedAt ?: it.openedAt) >= before }
        (all - keep.toSet()).forEach { kv.put("solution:${it.id}", null) }
        if (keep.size < all.size) kv.put(KEY_INCIDENTS, JSONArray().also { a -> keep.forEach { a.put(it.toJson()) } }.toString())
        all.size - keep.size
    }

    var intervalMinutes: Int
        get() = kv.get(KEY_INTERVAL)?.toIntOrNull() ?: DEFAULT_INTERVAL_MINUTES
        set(value) = kv.put(KEY_INTERVAL, value.toString())

    /** When the background worker last finished, as proof that scheduling works. */
    var lastBackgroundRun: Long?
        get() = kv.get(KEY_LAST_BACKGROUND)?.toLongOrNull()
        set(value) = kv.put(KEY_LAST_BACKGROUND, value?.toString())

    companion object {
        const val MAX_HISTORY = 24
        const val MAX_INCIDENTS = 200
        const val DEFAULT_INTERVAL_MINUTES = 60
        private val LOCK = Any()

        /** Vercel team address of LeadAI. It asks visitors to sign in to Vercel, unlike the public address. */
        const val OLD_LEADAI_URL = "https://lead-ai-frontend-premkumarsuresh-7981s-projects.vercel.app/"
        const val LEADAI_URL = "https://lead-ai-frontend-mu.vercel.app/"
        private const val KEY_SITES = "sites"
        private const val KEY_HISTORY_PREFIX = "history:"
        private const val KEY_DOCTOR_PREFIX = "doctor:"
        private const val KEY_PROFILE_PREFIX = "profile:"
        private const val KEY_UPTIME_PREFIX = "uptime:"
        private const val KEY_INCIDENTS = "incidents"
        private const val KEY_INTERVAL = "interval_minutes"
        private const val KEY_LAST_BACKGROUND = "last_background_run"

        val DEFAULT_SITES = listOf(
            Site(
                url = "https://am-one-topaz.vercel.app/",
                name = "Amutha Surabi",
                workflowUrl = "https://github.com/eaglegroupit-lgtm/AM/actions/workflows/ams-watch.yml",
            ),
            Site(url = "https://amuthasurabirestaurant.in/", name = "Amutha Surabi (main domain)"),
            Site(url = "https://eagle-hub-alpha.vercel.app/", name = "Eagle Hub"),
            Site(url = "https://ams-eight-topaz.vercel.app/", name = "AMS"),
            Site(url = "https://elt-nu.vercel.app/", name = "ELT"),
            Site(url = "https://kovai-erp.vercel.app/", name = "Kovai ERP"),
            Site(url = "https://renovate-ai-india.vercel.app/", name = "Renovate AI India"),
            Site(
                url = "https://eagleweb-1.onrender.com/",
                name = "Eagle Innovations",
                workflowUrl = "https://github.com/Premkumar8/Eagle/actions/workflows/site-status.yml",
            ),
            Site(
                url = "https://lead-ai-frontend-mu.vercel.app/",
                name = "Swamy Jewellery CRM (LeadAI)",
                workflowUrl = "https://github.com/Premkumar8/LeadAI/actions/workflows/site-status.yml",
            ),
            Site(url = "https://eagle-distribution.vercel.app/", name = "Eagle Distribution"),
            Site(url = "https://tn-election.vercel.app/", name = "TN Election"),
            Site(url = "https://cr-alpha-neon.vercel.app/", name = "CR"),
            Site(url = "https://lakshmi-jewelery1.vercel.app/", name = "Lakshmi Jewellery"),
        )
    }
}
