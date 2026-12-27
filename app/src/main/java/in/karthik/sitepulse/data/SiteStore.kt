package `in`.karthik.sitepulse.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores the monitored sites and the last 24 results for each, on the device. */
class SiteStore(context: Context) {
    private val prefs = context.getSharedPreferences("sitepulse", Context.MODE_PRIVATE)

    fun sites(): List<Site> {
        val raw = prefs.getString(KEY_SITES, null) ?: return DEFAULT_SITES
        val array = JSONArray(raw)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Site(
                url = o.getString("url"),
                name = o.getString("name"),
                workflowUrl = if (o.isNull("workflowUrl")) null else o.getString("workflowUrl"),
            )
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
        prefs.edit().putString(KEY_SITES, array.toString()).apply()
    }

    fun history(url: String): List<CheckResult> {
        val raw = prefs.getString(KEY_HISTORY_PREFIX + url, null) ?: return emptyList()
        return JSONArray(raw).toCheckResults()
    }

    fun addResult(result: CheckResult) {
        val list = (history(result.url) + result).takeLast(MAX_HISTORY)
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_HISTORY_PREFIX + result.url, array.toString()).apply()
    }

    fun latest(url: String): CheckResult? = history(url).lastOrNull()

    fun saveDoctorReport(url: String, report: DoctorReport) {
        prefs.edit().putString(KEY_DOCTOR_PREFIX + url, report.toJson().toString()).apply()
    }

    fun latestDoctorReport(url: String): DoctorReport? =
        prefs.getString(KEY_DOCTOR_PREFIX + url, null)?.let { JSONObject(it).toDoctorReport() }

    companion object {
        const val MAX_HISTORY = 24
        private const val KEY_SITES = "sites"
        private const val KEY_HISTORY_PREFIX = "history:"
        private const val KEY_DOCTOR_PREFIX = "doctor:"

        val DEFAULT_SITES = listOf(
            Site(
                url = "https://am-one-topaz.vercel.app/",
                name = "Amutha Surabi",
                workflowUrl = "https://github.com/eaglegroupit-lgtm/AM/actions/workflows/ams-watch.yml",
            ),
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
                url = "https://lead-ai-frontend-premkumarsuresh-7981s-projects.vercel.app/",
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
