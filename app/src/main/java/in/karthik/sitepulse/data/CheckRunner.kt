package `in`.karthik.sitepulse.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class SiteCheck(val site: Site, val report: DoctorReport, val outcome: IncidentOutcome)

/** Checks sites with their profiles, then stores the result, uptime and incident. */
class CheckRunner(private val doctor: WebsiteDoctor = WebsiteDoctor()) {

    fun run(store: SiteStore, site: Site): SiteCheck {
        val first = runOnce(store, site)
        // Verify a recovery straight away instead of waiting for the next scheduled check.
        return if (first.outcome.change == IncidentChange.RECOVERING) runOnce(store, site) else first
    }

    private fun runOnce(store: SiteStore, site: Site): SiteCheck {
        val profile = store.profile(site)
        val measured = doctor.diagnose(profile)
        val maintenance = profile.inMaintenance(measured.checkedAt)
        val outcome = store.updateIncident(site, measured, maintenance)
        val state = when {
            maintenance && measured.state.measurable -> HealthState.MAINTENANCE
            outcome.incident?.status == IncidentStatus.RECOVERING -> HealthState.RECOVERING
            else -> measured.state
        }
        val report = measured.copy(state = state)
        store.saveDoctorReport(site.url, report)
        // Checks that did not measure the site must not change its uptime.
        if (state.measurable) {
            store.addResult(
                CheckResult(
                    url = site.url,
                    ok = state.usable,
                    httpCode = report.homepageCode,
                    message = report.headline,
                    responseMs = report.responseMs,
                    checkedAt = report.checkedAt,
                )
            )
        }
        return SiteCheck(site, report, outcome)
    }

    /** Checks all sites, a few at a time. One site's unexpected error never stops the others. */
    suspend fun runAll(
        store: SiteStore,
        sites: List<Site>,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        onDone: (SiteCheck) -> Unit = {},
    ): List<SiteCheck> = coroutineScope {
        val gate = Semaphore(PARALLEL_CHECKS)
        sites.map { site ->
            async(dispatcher) {
                gate.withPermit { runCatching { run(store, site) }.getOrNull()?.also(onDone) }
            }
        }.awaitAll().filterNotNull()
    }

    companion object {
        private const val PARALLEL_CHECKS = 4
    }
}
