package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URI

/**
 * Deterministic website diagnostics. It checks DNS, HTTPS, the homepage content and each
 * configured API, then aggregates the results into one state, a score and a diagnosis.
 */
class WebsiteDoctor(
    private val probe: Probe = OkHttpProbe(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = Thread::sleep,
) {
    /**
     * Checks a site and repeats a failing check once, so a single dropped request is not an outage.
     * When the site looks unreachable, the phone's own connection is tested first.
     */
    fun diagnose(profile: SiteProfile, retryDelayMs: Long = RETRY_DELAY_MS): DoctorReport {
        var report = checkOnce(profile)
        if (!report.state.usable) {
            pause(retryDelayMs)
            report = checkOnce(profile).copy(attempts = 2)
        }
        val unreachable = report.findings.any { it.failed && it.cause in NETWORK_CAUSES }
        if (unreachable && !probe.online()) {
            return DoctorReport(
                siteName = profile.name,
                state = HealthState.MONITORING_UNAVAILABLE,
                findings = listOf(Finding("This phone", false, "No internet connection", "This phone is offline")),
                checkedAt = clock(),
                attempts = report.attempts,
                diagnosis = Diagnosis("This phone could not reach the internet, so the website was not measured."),
            )
        }
        return report
    }

    fun checkOnce(profile: SiteProfile): DoctorReport {
        val findings = mutableListOf<Finding>()
        val host = hostOf(profile.baseUrl)
        val addresses = host?.let(probe::resolve)
        if (addresses == null) {
            findings += Finding("DNS", false, "The domain name does not resolve", "Domain name not found", cause = FailureCause.DNS)
            return finish(profile, HealthState.DOWN, findings, null)
        }
        findings += Finding("DNS", true, "Resolves to $addresses address${if (addresses == 1) "" else "es"}")

        val page = probe.get(profile.baseUrl)
        val homepageState = evaluateHomepage(profile, page, findings)
        page.certExpiresAt?.let { findings += certificateFinding(it) }
        // With no homepage connection at all, the APIs on the same host cannot add information.
        if (page.failure == null) {
            profile.apis.forEach { api -> findings += evaluateApi(api, probe.get(join(profile.baseUrl, api.path))) }
        }

        val state = when {
            homepageState == HealthState.DOWN || homepageState == HealthState.AUTH_REQUIRED -> homepageState
            findings.any { it.failed } -> HealthState.DEGRADED
            findings.any { it.cause == FailureCause.SLOW } -> HealthState.SLOW
            else -> HealthState.HEALTHY
        }
        return finish(profile, state, findings, page)
    }

    private fun finish(profile: SiteProfile, state: HealthState, findings: List<Finding>, page: ProbeResponse?): DoctorReport {
        val deductions = HealthScore.deductions(state, findings, profile)
        return DoctorReport(
            siteName = profile.name,
            state = state,
            findings = findings,
            homepageCode = page?.code,
            responseMs = page?.elapsedMs ?: 0,
            checkedAt = clock(),
            score = HealthScore.score(deductions),
            deductions = deductions,
            diagnosis = DiagnosisEngine.explain(findings, profile),
            certExpiresAt = page?.certExpiresAt,
        )
    }

    private fun evaluateHomepage(profile: SiteProfile, page: ProbeResponse, findings: MutableList<Finding>): HealthState {
        fun add(state: HealthState, detail: String, summary: String, cause: FailureCause): HealthState {
            findings += Finding("Homepage", false, detail, summary, cause = cause)
            return state
        }
        page.failure?.let { failure ->
            return add(HealthState.DOWN, "Unreachable (${reason(failure)})", unreachableSummary(failure), failure)
        }
        val code = page.code
        val path = runCatching { URI(page.finalUrl).path.orEmpty() }.getOrDefault("")
        val onLoginPage = LOGIN_PATHS.any { path.startsWith(it) || path.endsWith(it) }
        if (code == 401 || code == 403) {
            return add(HealthState.AUTH_REQUIRED, "HTTP $code", "Access refused", FailureCause.LOGIN_PAGE)
        }
        if (onLoginPage && !profile.loginPageExpected) {
            return add(HealthState.AUTH_REQUIRED, "Redirected to a login page", "Login page returned", FailureCause.LOGIN_PAGE)
        }
        if (code == null || code !in 200..299) {
            val cause = if (code != null && code >= 500) FailureCause.HTTP_SERVER_ERROR else FailureCause.HTTP_CLIENT_ERROR
            return add(HealthState.DOWN, "HTTP ${code ?: "none"}", "Website unavailable", cause)
        }
        if (page.body.isBlank()) {
            return add(HealthState.DEGRADED, "Empty response body", "Website returned an empty page", FailureCause.EMPTY_BODY)
        }
        val text = visibleText(page.body)
        if (ERROR_MARKERS.any { text.contains(it, ignoreCase = true) }) {
            return add(HealthState.DEGRADED, "Error page content detected", "Website showing an error page", FailureCause.ERROR_PAGE)
        }
        val expected = profile.expectedHomepageText?.takeIf { it.isNotBlank() }
        if (expected != null && !page.body.contains(expected, ignoreCase = true)) {
            return add(HealthState.DEGRADED, "Expected text not found", "Expected homepage content missing", FailureCause.MISSING_TEXT)
        }
        redirectFinding(profile, page)?.let { findings += it }
        if (page.elapsedMs > profile.slowHomepageMs) {
            findings += Finding(
                "Homepage", false, "Responded in ${page.elapsedMs} ms", "Homepage is slow",
                FindingSeverity.WARNING, FailureCause.SLOW,
            )
            return HealthState.SLOW
        }
        findings += Finding("Homepage", true, "HTTP $code in ${page.elapsedMs} ms")
        return HealthState.HEALTHY
    }

    private fun redirectFinding(profile: SiteProfile, page: ProbeResponse): Finding? {
        val expected = hostOf(profile.baseUrl)?.removePrefix("www.")
        val actual = hostOf(page.finalUrl)?.removePrefix("www.")
        if (profile.baseUrl.startsWith("https://") && page.finalUrl.startsWith("http://")) {
            return Finding("Redirect", false, "Redirected from HTTPS to HTTP", "Website lost its secure connection", cause = FailureCause.TLS)
        }
        if (actual == null || actual == expected) return null
        return Finding("Redirect", false, "Redirected to $actual", "Redirects to another domain", FindingSeverity.WARNING, FailureCause.WRONG_HOST)
    }

    private fun certificateFinding(expiresAt: Long): Finding {
        val days = Math.floorDiv(expiresAt - clock(), DAY_MS)
        return if (days > CERT_WARNING_DAYS) {
            Finding("SSL certificate", true, "Valid for $days more days")
        } else {
            Finding(
                "SSL certificate", false, "Expires in $days day${if (days == 1L) "" else "s"}",
                "SSL certificate expires soon", FindingSeverity.WARNING, FailureCause.CERT_EXPIRING,
            )
        }
    }

    private fun evaluateApi(api: ApiExpectation, response: ProbeResponse): Finding {
        fun fail(detail: String, cause: FailureCause) = Finding(api.label, false, detail, api.failureSummary, cause = cause)

        response.failure?.let { return fail("Unreachable (${reason(it)})", it) }
        if (response.code != api.expectedStatus) {
            val code = response.code ?: 0
            return fail("HTTP $code", when {
                code == 401 || code == 403 -> FailureCause.API_AUTH
                code >= 500 -> FailureCause.HTTP_SERVER_ERROR
                else -> FailureCause.HTTP_CLIENT_ERROR
            })
        }
        val body = response.body.trim()
        if (body.isEmpty()) return fail("Empty response body", FailureCause.EMPTY_BODY)
        if (body.startsWith("<")) return fail("Returned HTML instead of JSON", FailureCause.NOT_JSON)

        val summary = try {
            if (api.expectArray) {
                val array = JSONArray(body)
                if (array.length() < api.minRecords) {
                    return fail("Returned ${array.length()} records, expected at least ${api.minRecords}", FailureCause.EMPTY_DATA)
                }
                for (i in 0 until array.length()) {
                    val record = array.optJSONObject(i)
                    if (record == null || api.requiredFields.any { missing(record, it) }) {
                        return fail("Records are missing required fields", FailureCause.MISSING_FIELDS)
                    }
                }
                "${array.length()} records"
            } else {
                val obj = JSONObject(body)
                if (obj.length() < api.minRecords) return fail("Returned an empty object", FailureCause.EMPTY_DATA)
                if (api.requiredFields.any { missing(obj, it) }) return fail("Required fields are missing", FailureCause.MISSING_FIELDS)
                "Object with ${obj.length()} fields"
            }
        } catch (e: JSONException) {
            return fail("Invalid JSON", FailureCause.INVALID_JSON)
        }
        // The data is good, so a slow answer is a warning and not "menu unavailable".
        if (response.elapsedMs > api.maxResponseMs) {
            return Finding(
                api.label, false, "$summary, but took ${response.elapsedMs} ms", "${api.label} API is slow",
                FindingSeverity.WARNING, FailureCause.SLOW,
            )
        }
        return Finding(api.label, true, "$summary in ${response.elapsedMs} ms")
    }

    private fun missing(record: JSONObject, field: String): Boolean =
        !record.has(field) || record.isNull(field) || record.get(field).toString().isBlank()

    companion object {
        const val RETRY_DELAY_MS = 3_000L
        const val CERT_WARNING_DAYS = 14L
        private const val DAY_MS = 86_400_000L
        private val NETWORK_CAUSES = setOf(FailureCause.DNS, FailureCause.TIMEOUT, FailureCause.CONNECTION)
        private val ERROR_MARKERS = listOf("Application error", "Internal Server Error", "Database connection")
        private val LOGIN_PATHS = listOf("/login", "/signin", "/sign-in")
        private val HIDDEN = Regex("<(script|style)\\b[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        /** Drops scripts and styles, whose source often mentions error messages that are not on screen. */
        internal fun visibleText(html: String): String = html.replace(HIDDEN, " ")

        internal fun join(base: String, path: String): String =
            base.trimEnd('/') + "/" + path.trimStart('/')

        internal fun hostOf(url: String): String? = runCatching { URI(url).host?.lowercase() }.getOrNull()

        internal fun reason(cause: FailureCause): String = when (cause) {
            FailureCause.DNS -> "domain name not found"
            FailureCause.TLS -> "secure connection failed"
            FailureCause.TIMEOUT -> "timed out"
            else -> "connection failed"
        }

        private fun unreachableSummary(cause: FailureCause): String = when (cause) {
            FailureCause.TLS -> "Secure connection failed"
            FailureCause.TIMEOUT -> "Website timed out"
            else -> "Website unavailable"
        }
    }
}
