package `in`.karthik.sitepulse.data

import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

data class LighthouseResult(val at: Long, val performance: Int?, val accessibility: Int?, val practices: Int?, val seo: Int?, val metrics: List<Pair<String, String>>, val advice: List<String>)

/** Google's own test of a public page. Google opens the page on its servers, so the address is sent to Google. */
object Lighthouse {
    private const val URL = "https://www.googleapis.com/pagespeedonline/v5/runPagespeed"
    private val METRICS = listOf("first-contentful-paint" to "First content", "largest-contentful-paint" to "Main content", "total-blocking-time" to "Blocked by scripts", "cumulative-layout-shift" to "Page jumps", "speed-index" to "Speed index")

    fun address(page: String, mobile: Boolean): String =
        URL + "?url=" + URLEncoder.encode(page, "UTF-8") + "&strategy=" + (if (mobile) "mobile" else "desktop") + listOf("performance", "accessibility", "best-practices", "seo").joinToString("") { "&category=$it" }

    /** Null when the answer is not a Lighthouse report. */
    fun parse(json: String, now: Long): LighthouseResult? = try {
        val report = JSONObject(json).getJSONObject("lighthouseResult")
        val categories = report.getJSONObject("categories")
        val audits = report.getJSONObject("audits")
        fun score(id: String) = categories.optJSONObject(id)?.let { if (it.isNull("score")) null else Math.round(it.getDouble("score") * 100).toInt() }
        val advice = audits.keys().asSequence().mapNotNull { audits.optJSONObject(it) }.mapNotNull { a ->
            val saved = a.optJSONObject("details")?.takeIf { it.optString("type") == "opportunity" }?.optDouble("overallSavingsMs", 0.0) ?: 0.0
            if (saved >= 100) a.getString("title") to saved else null
        }.sortedByDescending { it.second }.take(6).map { "${it.first}: saves about ${Math.round(it.second / 100) / 10.0} s" }.toList()
        LighthouseResult(now, score("performance"), score("accessibility"), score("best-practices"), score("seo"),
            METRICS.mapNotNull { (id, name) -> audits.optJSONObject(id)?.optString("displayValue")?.takeIf { it.isNotBlank() }?.let { name to it } }, advice)
            .takeIf { it.performance != null }
    } catch (e: JSONException) {
        null
    }

    fun problem(code: Int): String = when (code) {
        429 -> "Google's shared free limit is used up for now. Try later, or enter your own free key."
        400, 403 -> "Google refused the request. Check the key, and whether the page is public."
        else -> "Google could not test the page (HTTP $code)."
    }
}
