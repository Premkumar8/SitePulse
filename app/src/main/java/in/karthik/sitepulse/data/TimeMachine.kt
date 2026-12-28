package `in`.karthik.sitepulse.data

data class PastSite(val name: String, val known: Boolean, val ok: Boolean, val text: String)

data class PastMoment(val at: Long, val sites: List<PastSite>, val incidents: List<String>)

/** What this phone knew at a chosen moment. The backend keeps more, and answers for itself. */
object TimeMachine {
    /** A check says something about the time after it only until the next one is overdue. */
    fun at(store: SiteStore, moment: Long): PastMoment {
        val reach = maxOf(store.intervalMinutes * 2, 30) * 60_000L
        return PastMoment(
            moment,
            store.sites().map { site ->
                val check = store.history(site.url).lastOrNull { it.checkedAt <= moment }?.takeIf { moment - it.checkedAt <= reach }
                PastSite(site.name, check != null, check?.ok == true, check?.let { (if (it.ok) "worked" else it.message) + ", ${it.responseMs} ms" } ?: "not measured then")
            },
            store.incidents().filter { it.openedAt <= moment && (it.resolvedAt ?: Long.MAX_VALUE) > moment }.map { "${it.siteName}: ${it.title}" },
        )
    }

    /** Oldest moment with a stored check. */
    fun first(store: SiteStore): Long? = store.sites().mapNotNull { store.history(it.url).firstOrNull()?.checkedAt }.minOrNull()
}

enum class PartKind(val label: String) { DOMAIN("Domain"), HOSTING("Hosting"), PAGE("Homepage"), DATA("Data"), DATABASE("Database"), RECOVERY("Recovery") }

/** [ok] is null when nothing measures this part. [breaks] says what a visitor loses without it. */
data class Part(val kind: PartKind, val name: String, val ok: Boolean?, val detail: String, val breaks: String)

/** Everything a website needs, built from its checks and settings. Nothing here is guessed: unknown parts say so. */
object DependencyMap {
    private val HOSTS = listOf("vercel.app" to "Vercel", "onrender.com" to "Render", "netlify.app" to "Netlify", "github.io" to "GitHub Pages", "pages.dev" to "Cloudflare Pages", "web.app" to "Firebase Hosting")

    fun host(url: String): String? = url.substringAfter("://").substringBefore('/').lowercase().let { h -> HOSTS.firstOrNull { h.endsWith("." + it.first) }?.second }

    fun of(site: Site, profile: SiteProfile, report: DoctorReport?, database: String? = null, databaseOk: Boolean? = null): List<Part> {
        fun finding(name: String) = report?.findings?.firstOrNull { it.component == name }
        fun ok(name: String) = finding(name)?.let { !it.failed }
        val dns = finding("DNS"); val cert = finding("SSL certificate"); val page = finding("Homepage"); val apis = profile.apis.map { it to finding(it.label) }
        return buildList {
            val address = site.url.substringAfter("://").substringBefore('/')
            add(Part(PartKind.DOMAIN, address, if (dns == null) null else ok("DNS") != false && ok("SSL certificate") != false, listOfNotNull(dns?.detail, cert?.let { "Certificate: ${it.detail.replaceFirstChar(Char::lowercase)}" }).joinToString(". ").ifEmpty { "Not checked yet" }, "The whole website"))
            val host = host(site.url)
            add(Part(PartKind.HOSTING, host ?: "Not known", page?.let { !it.failed || it.cause !in SERVER_GONE }, if (host == null) "The address does not show where the website runs" else "Recognised by the address", "The whole website"))
            add(Part(PartKind.PAGE, "Homepage", page?.let { !it.failed }, page?.detail ?: "Not checked yet", "The first page"))
            apis.forEach { (api, f) -> add(Part(PartKind.DATA, api.label, f?.let { !it.failed }, f?.detail ?: "Not checked yet", api.failureSummary)) }
            if (database != null) add(Part(PartKind.DATABASE, database, databaseOk, if (databaseOk == null) "Its state is not read by this phone" else if (databaseOk) "Active" else "Not active", if (apis.isEmpty()) "Everything that is stored" else apis.joinToString { it.first.label }))
            else if (apis.isNotEmpty()) add(Part(PartKind.DATABASE, "Behind ${apis.joinToString { it.first.label }}", null, "Not connected. If all data fails together, look here first", "All data of the website"))
            site.workflowUrl?.let { add(Part(PartKind.RECOVERY, it.substringAfterLast('/'), null, "GitHub workflow that can repair the website", "Only the automatic repair")) }
        }
    }

    /** Services that several websites share. One outage there stops all of them. */
    fun shared(sites: List<Site>): List<Pair<String, List<String>>> =
        sites.groupBy { host(it.url) ?: "Own domain" }.filter { (name, list) -> name != "Own domain" && list.size > 1 }.map { (name, list) -> name to list.map { it.name } }.sortedByDescending { it.second.size }

    private val SERVER_GONE = setOf(FailureCause.TIMEOUT, FailureCause.DNS)
}
