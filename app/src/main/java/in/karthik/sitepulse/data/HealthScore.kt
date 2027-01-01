package `in`.karthik.sitepulse.data

/** 0 to 100, with a reason for every point taken away. */
object HealthScore {
    fun deductions(state: HealthState, findings: List<Finding>, profile: SiteProfile): List<Deduction> {
        if (state == HealthState.DOWN) {
            val why = findings.firstOrNull { it.failed }
            return listOf(Deduction("${why?.failureSummary ?: "Website unavailable"}: ${why?.detail ?: ""}".trimEnd(':', ' '), 100))
        }
        val weights = profile.apis.associate { it.label to it.weight }
        return findings.filter { !it.healthy }.map { f ->
            val points = when {
                f.cause == FailureCause.LOGIN_PAGE -> 50
                f.cause == FailureCause.SLOW -> if (f.component == "Homepage") 10 else 5
                f.cause == FailureCause.CERT_EXPIRING -> 10
                f.cause == FailureCause.WRONG_HOST -> 10
                f.component in weights -> weights.getValue(f.component)
                else -> 40
            }
            Deduction("${f.component}: ${f.detail}", points)
        }
    }

    fun score(deductions: List<Deduction>): Int = (100 - deductions.sumOf { it.points }).coerceIn(0, 100)
}

/** Turns findings into a plain explanation, and keeps proven facts apart from guesses. */
object DiagnosisEngine {
    fun explain(findings: List<Finding>, profile: SiteProfile): Diagnosis? {
        val failed = findings.filter { it.failed }
        if (failed.isEmpty()) return warningOnly(findings)
        val first = failed.first()
        val apiLabels = profile.apis.map { it.label }.toSet()
        val failedApis = failed.filter { it.component in apiLabels }

        if (failedApis.isNotEmpty() && failedApis.size == failed.size) return explainApis(failedApis, apiLabels.size)
        return when (first.cause) {
            FailureCause.DNS -> Diagnosis(
                "The domain name does not resolve.",
                "The domain expired, or its DNS records were changed or removed.",
                "Check the domain's expiry date and DNS records at the registrar.",
            )
            FailureCause.TLS -> Diagnosis(
                "A secure HTTPS connection could not be made.",
                "The SSL certificate expired or does not match this domain.",
                "Check the certificate on the hosting server.",
            )
            FailureCause.TIMEOUT -> Diagnosis(
                "The server did not answer in time, twice in a row.",
                "The server is overloaded, asleep or stopped.",
                "Check the hosting provider's status for this site.",
            )
            FailureCause.HTTP_SERVER_ERROR -> Diagnosis(
                "The web server answered with ${first.detail}.",
                "The application crashed or a recent deployment is broken.",
                "Look at the latest deployment and its logs.",
            )
            FailureCause.HTTP_CLIENT_ERROR -> Diagnosis(
                "The homepage answered with ${first.detail}.",
                "The address changed or the deployment was removed.",
                "Open the site and check its address.",
            )
            FailureCause.LOGIN_PAGE -> Diagnosis(
                "Visitors get a login or access-refused page instead of the website.",
                "Deployment protection or a sign-in rule was switched on.",
                "Check the access settings at the hosting provider.",
            )
            FailureCause.MISSING_TEXT -> Diagnosis(
                "The page loads, but \"${profile.expectedHomepageText}\" is not on it.",
                "The wrong page was deployed, or the text was changed on purpose.",
                "Open the site. If the change is intended, update the expected text.",
            )
            FailureCause.EMPTY_BODY, FailureCause.ERROR_PAGE -> Diagnosis(
                "The server answers, but the page it sends is ${if (first.cause == FailureCause.EMPTY_BODY) "empty" else "an error page"}.",
                "The application failed while building the page.",
                "Look at the latest deployment and its logs.",
            )
            else -> Diagnosis(
                "The website could not be reached: ${first.detail}.",
                "The server is stopped or its network is blocked.",
                "Check the hosting provider's status for this site.",
            )
        }
    }

    private fun explainApis(failed: List<Finding>, configured: Int): Diagnosis {
        val names = failed.joinToString(", ") { it.component }
        val all = failed.size == configured
        val causes = failed.mapNotNull { it.cause }.toSet()
        return when {
            causes == setOf(FailureCause.HTTP_SERVER_ERROR) -> Diagnosis(
                "The homepage loads, but the backend fails for: $names.",
                if (all) "The backend or its database is unavailable. A paused database looks like this, but only the database provider can confirm it."
                else "One part of the backend is broken while the rest works, so a full database outage is unlikely.",
                if (all) "Check the database project's status before restarting anything." else "Look at the backend logs for these APIs.",
            )
            FailureCause.EMPTY_DATA in causes || FailureCause.MISSING_FIELDS in causes -> Diagnosis(
                "The APIs answer, but the data is empty or incomplete for: $names.",
                "Records were deleted, or a filter or permission rule now hides them.",
                "Check the records in the database before changing code.",
            )
            FailureCause.API_AUTH in causes -> Diagnosis(
                "The backend refuses access to: $names.",
                "A key or access rule changed or expired.",
                "Check the backend's credentials and access rules.",
            )
            FailureCause.NOT_JSON in causes || FailureCause.INVALID_JSON in causes -> Diagnosis(
                "The APIs answer with something that is not valid data: $names.",
                "A route is missing in the deployment, so a web page is returned instead.",
                "Check the routing in the latest deployment.",
            )
            else -> Diagnosis(
                "The homepage loads, but these APIs do not work: $names.",
                "The backend service is down or unreachable.",
                "Check the backend service's status and logs.",
            )
        }
    }

    private fun warningOnly(findings: List<Finding>): Diagnosis? {
        val warnings = findings.filter { it.warning }
        if (warnings.isEmpty()) return null
        return Diagnosis("The website works. " + warnings.joinToString(" ") { "${it.component}: ${it.detail}." })
    }
}
