package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Overall state of a website. A 200 homepage alone never produces HEALTHY. */
enum class HealthState(val label: String) {
    HEALTHY("Healthy"),
    DEGRADED("Degraded"),
    DOWN("Down"),
    SLOW("Slow"),
    AUTH_REQUIRED("Login required"),
    RECOVERING("Recovering"),
    MAINTENANCE("Maintenance"),
    STALE_DATA("Stale data"),
    MONITORING_UNAVAILABLE("Monitoring unavailable"),
    UNKNOWN("Not checked yet");

    /** True when a customer can use the site. */
    val usable: Boolean get() = this == HEALTHY || this == SLOW || this == RECOVERING

    /** True when the check says something real about the site, so it may count towards uptime. */
    val measurable: Boolean get() = this != MAINTENANCE && this != STALE_DATA &&
        this != MONITORING_UNAVAILABLE && this != UNKNOWN

    companion object {
        fun parse(name: String?): HealthState = entries.firstOrNull { it.name == name } ?: UNKNOWN
    }
}

enum class FindingSeverity { CRITICAL, WARNING }

/** One check result. [detail] never contains raw server responses or secrets. */
data class Finding(
    val component: String,
    val healthy: Boolean,
    val detail: String,
    val failureSummary: String? = null,
    /** WARNING findings lower the score but do not make a site DEGRADED on their own. */
    val severity: FindingSeverity = FindingSeverity.CRITICAL,
    /** Machine-readable cause used by the diagnosis engine. */
    val cause: FailureCause? = null,
) {
    val failed: Boolean get() = !healthy && severity == FindingSeverity.CRITICAL
    val warning: Boolean get() = !healthy && severity == FindingSeverity.WARNING
}

enum class FailureCause {
    DNS, TLS, TIMEOUT, CONNECTION, HTTP_SERVER_ERROR, HTTP_CLIENT_ERROR, API_AUTH, LOGIN_PAGE,
    EMPTY_BODY, ERROR_PAGE, MISSING_TEXT, WRONG_HOST, NOT_JSON, INVALID_JSON, EMPTY_DATA,
    MISSING_FIELDS, SLOW, CERT_EXPIRING,
}

data class Deduction(val reason: String, val points: Int)

/** Confirmed means the check itself proves it. Suspected means it fits, but needs verifying elsewhere. */
data class Diagnosis(
    val confirmed: String,
    val suspected: String? = null,
    val nextStep: String? = null,
)

data class DoctorReport(
    val siteName: String,
    val state: HealthState,
    val findings: List<Finding>,
    val homepageCode: Int? = null,
    val responseMs: Long = 0,
    val checkedAt: Long = 0,
    /** Null when the check could not measure the site. Never shown as 0 or 100 in that case. */
    val score: Int? = null,
    val deductions: List<Deduction> = emptyList(),
    val diagnosis: Diagnosis? = null,
    val attempts: Int = 1,
    val certExpiresAt: Long? = null,
) {
    /** Headline such as "DEGRADED — Restaurant menu unavailable". */
    val headline: String
        get() {
            val failure = findings.firstOrNull { it.failed }?.failureSummary
            val warning = findings.firstOrNull { it.warning }?.failureSummary
            return when (state) {
                HealthState.HEALTHY -> if (warning == null) "HEALTHY — All checks passed" else "HEALTHY — $warning"
                HealthState.SLOW -> "SLOW — ${warning ?: "Responses are slow"}"
                HealthState.AUTH_REQUIRED -> "AUTHENTICATION REQUIRED — ${failure ?: "Login page returned"}"
                HealthState.DOWN -> "DOWN — ${failure ?: "Website unavailable"}"
                HealthState.DEGRADED -> "DEGRADED — ${failure ?: "Checks failing"}"
                HealthState.RECOVERING -> "RECOVERING — Checks pass again, verifying"
                HealthState.MAINTENANCE -> "MAINTENANCE — Alerts are paused"
                HealthState.STALE_DATA -> "STALE DATA — No recent check"
                HealthState.MONITORING_UNAVAILABLE -> "MONITORING UNAVAILABLE — This phone has no internet"
                HealthState.UNKNOWN -> "Not checked yet"
            }
        }

    /** State to show at [now]. An old result is never presented as current. */
    fun displayState(now: Long, intervalMinutes: Int): HealthState =
        if (checkedAt > 0 && now - checkedAt > intervalMinutes * 3L * 60_000L) HealthState.STALE_DATA else state
}

/** Serialises a report for on-device storage. Contains only check results, never raw responses. */
fun DoctorReport.toJson(): JSONObject = JSONObject()
    .put("siteName", siteName)
    .put("state", state.name)
    .put("homepageCode", homepageCode ?: JSONObject.NULL)
    .put("responseMs", responseMs)
    .put("checkedAt", checkedAt)
    .put("score", score ?: JSONObject.NULL)
    .put("attempts", attempts)
    .put("certExpiresAt", certExpiresAt ?: JSONObject.NULL)
    .put("diagnosis", diagnosis?.let {
        JSONObject()
            .put("confirmed", it.confirmed)
            .put("suspected", it.suspected ?: JSONObject.NULL)
            .put("nextStep", it.nextStep ?: JSONObject.NULL)
    } ?: JSONObject.NULL)
    .put("deductions", JSONArray().also { a ->
        deductions.forEach { a.put(JSONObject().put("reason", it.reason).put("points", it.points)) }
    })
    .put("findings", JSONArray().also { array ->
        findings.forEach {
            array.put(
                JSONObject()
                    .put("component", it.component)
                    .put("healthy", it.healthy)
                    .put("detail", it.detail)
                    .put("failureSummary", it.failureSummary ?: JSONObject.NULL)
                    .put("severity", it.severity.name)
                    .put("cause", it.cause?.name ?: JSONObject.NULL)
            )
        }
    })

/** Also reads reports saved by older builds, which have no score, diagnosis or severity. */
fun JSONObject.toDoctorReport(): DoctorReport = DoctorReport(
    siteName = getString("siteName"),
    state = HealthState.parse(getString("state")),
    findings = getJSONArray("findings").objects().map { o ->
        Finding(
            component = o.getString("component"),
            healthy = o.getBoolean("healthy"),
            detail = o.getString("detail"),
            failureSummary = o.stringOrNull("failureSummary"),
            severity = FindingSeverity.entries.firstOrNull { it.name == o.stringOrNull("severity") }
                ?: FindingSeverity.CRITICAL,
            cause = FailureCause.entries.firstOrNull { it.name == o.stringOrNull("cause") },
        )
    },
    homepageCode = if (isNull("homepageCode")) null else getInt("homepageCode"),
    responseMs = getLong("responseMs"),
    checkedAt = getLong("checkedAt"),
    score = if (isNull("score")) null else getInt("score"),
    deductions = optJSONArray("deductions")?.objects()
        ?.map { Deduction(it.getString("reason"), it.getInt("points")) } ?: emptyList(),
    diagnosis = optJSONObject("diagnosis")?.let {
        Diagnosis(it.getString("confirmed"), it.stringOrNull("suspected"), it.stringOrNull("nextStep"))
    },
    attempts = optInt("attempts", 1),
    certExpiresAt = if (isNull("certExpiresAt")) null else getLong("certExpiresAt"),
)

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
internal fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
