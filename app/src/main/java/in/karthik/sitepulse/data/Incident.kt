package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

enum class IncidentStatus { OPEN, RECOVERING, RESOLVED }
enum class Severity(val label: String) { CRITICAL("Critical"), HIGH("High"), WARNING("Warning") }

data class IncidentEvent(val at: Long, val text: String)

data class Incident(
    val id: String,
    val siteUrl: String,
    val siteName: String,
    val title: String,
    val severity: Severity,
    val status: IncidentStatus,
    val openedAt: Long,
    val resolvedAt: Long? = null,
    val failedChecks: Int = 1,
    val diagnosis: Diagnosis? = null,
    val timeline: List<IncidentEvent> = emptyList(),
) {
    val active: Boolean get() = status != IncidentStatus.RESOLVED
    fun durationMs(now: Long): Long = (resolvedAt ?: now) - openedAt
}

enum class IncidentChange { NONE, OPENED, UPDATED, RECOVERING, RESOLVED }

data class IncidentOutcome(val incident: Incident?, val change: IncidentChange)

/**
 * Decides when an incident opens, changes and closes. One passing check is not a recovery:
 * the incident closes only after a second passing check.
 */
object IncidentEngine {
    private const val MAX_TIMELINE = 40

    fun apply(site: Site, report: DoctorReport, current: Incident?, inMaintenance: Boolean): IncidentOutcome {
        val open = current?.takeIf { it.active }
        val now = report.checkedAt
        // The site was not measured, so nothing about the incident may change.
        if (!report.state.measurable) return IncidentOutcome(open, IncidentChange.NONE)

        val failing = report.state == HealthState.DOWN || report.state == HealthState.DEGRADED ||
            report.state == HealthState.AUTH_REQUIRED
        if (failing) {
            val title = title(report)
            if (open == null) {
                if (inMaintenance) return IncidentOutcome(null, IncidentChange.NONE)
                val incident = Incident(
                    id = "${site.url.hashCode().toUInt().toString(16)}-$now",
                    siteUrl = site.url,
                    siteName = site.name,
                    title = title,
                    severity = severity(report.state),
                    status = IncidentStatus.OPEN,
                    openedAt = now,
                    diagnosis = report.diagnosis,
                    timeline = listOf(IncidentEvent(now, "Failure confirmed by ${report.attempts} checks: ${report.headline}")),
                )
                return IncidentOutcome(incident, IncidentChange.OPENED)
            }
            val changed = open.title != title || open.status == IncidentStatus.RECOVERING
            return IncidentOutcome(
                open.copy(
                    title = title,
                    severity = minOf(severity(report.state), open.severity),
                    status = IncidentStatus.OPEN,
                    failedChecks = open.failedChecks + 1,
                    diagnosis = report.diagnosis,
                    timeline = if (changed) open.timeline.log(now, "Still failing: ${report.headline}") else open.timeline,
                ),
                if (changed) IncidentChange.UPDATED else IncidentChange.NONE,
            )
        }

        return when (open?.status) {
            null -> IncidentOutcome(null, IncidentChange.NONE)
            IncidentStatus.OPEN -> IncidentOutcome(
                open.copy(status = IncidentStatus.RECOVERING, timeline = open.timeline.log(now, "Checks pass again. Verifying.")),
                IncidentChange.RECOVERING,
            )
            else -> IncidentOutcome(
                open.copy(
                    status = IncidentStatus.RESOLVED,
                    resolvedAt = now,
                    timeline = open.timeline.log(now, "Recovery verified by a second passing check"),
                ),
                IncidentChange.RESOLVED,
            )
        }
    }

    private fun List<IncidentEvent>.log(at: Long, text: String): List<IncidentEvent> =
        (this + IncidentEvent(at, text)).let { if (it.size > MAX_TIMELINE) listOf(it.first()) + it.takeLast(MAX_TIMELINE - 1) else it }

    private fun title(report: DoctorReport): String = report.headline.substringAfter(" — ")

    private fun severity(state: HealthState): Severity = when (state) {
        HealthState.DOWN -> Severity.CRITICAL
        HealthState.DEGRADED -> Severity.HIGH
        else -> Severity.WARNING
    }
}

fun Incident.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("siteUrl", siteUrl)
    .put("siteName", siteName)
    .put("title", title)
    .put("severity", severity.name)
    .put("status", status.name)
    .put("openedAt", openedAt)
    .put("resolvedAt", resolvedAt ?: JSONObject.NULL)
    .put("failedChecks", failedChecks)
    .put("confirmed", diagnosis?.confirmed ?: JSONObject.NULL)
    .put("suspected", diagnosis?.suspected ?: JSONObject.NULL)
    .put("nextStep", diagnosis?.nextStep ?: JSONObject.NULL)
    .put("timeline", JSONArray().also { a -> timeline.forEach { a.put(JSONObject().put("at", it.at).put("text", it.text)) } })

fun JSONObject.toIncident(): Incident = Incident(
    id = getString("id"),
    siteUrl = getString("siteUrl"),
    siteName = getString("siteName"),
    title = getString("title"),
    severity = Severity.valueOf(getString("severity")),
    status = IncidentStatus.valueOf(getString("status")),
    openedAt = getLong("openedAt"),
    resolvedAt = if (isNull("resolvedAt")) null else getLong("resolvedAt"),
    failedChecks = getInt("failedChecks"),
    diagnosis = stringOrNull("confirmed")?.let { Diagnosis(it, stringOrNull("suspected"), stringOrNull("nextStep")) },
    timeline = getJSONArray("timeline").objects().map { IncidentEvent(it.getLong("at"), it.getString("text")) },
)
