package `in`.karthik.sitepulse.data

import java.util.Locale

enum class HealthLevel(val label: String) { ATTENTION("Needs attention"), GOOD("Good"), NO_DATA("Not enough data") }

data class HealthArea(val name: String, val level: HealthLevel, val facts: List<String>, val actions: List<String> = emptyList())

/** Puts the stored numbers of all areas next to each other. There is no total score, because it would mix unrelated things. */
object BusinessHealth {
    private const val DAY = 86_400_000L
    private const val GOOD_UPTIME = 99.0

    fun areas(store: SiteStore, sales: SalesStore, marketing: MarketingStore, domains: Map<String, Long>, lastBackup: Long?, now: Long): List<HealthArea> =
        listOf(websites(store, now), renewals(store, domains, now), sales(sales, now), marketing(marketing, now), backup(sales, lastBackup, now))

    private fun websites(store: SiteStore, now: Long): HealthArea {
        val sites = store.sites()
        val states = sites.associateWith { store.latestDoctorReport(it.url)?.displayState(now, store.intervalMinutes) ?: HealthState.UNKNOWN }
        val failing = states.filterValues { it.measurable && !it.usable }.keys
        val uptime = sites.mapNotNull { site -> store.uptime(site.url).percent(30, now)?.let { site to it } }
        val weak = uptime.filter { it.second < GOOD_UPTIME }.sortedBy { it.second }
        val recent = store.incidents().filter { it.openedAt >= now - 30 * DAY }
        val repair = recent.mapNotNull { i -> i.resolvedAt?.minus(i.openedAt) }
        return HealthArea(
            "Websites",
            when {
                failing.isNotEmpty() || weak.isNotEmpty() -> HealthLevel.ATTENTION
                uptime.isEmpty() -> HealthLevel.NO_DATA
                else -> HealthLevel.GOOD
            },
            buildList {
                add("${states.count { it.value.usable }} of ${sites.size} work now")
                if (uptime.isNotEmpty()) add("Uptime over 30 days: ${percent(uptime.map { it.second }.average())} on average, ${uptime.size} of ${sites.size} websites measured")
                add(if (recent.isEmpty()) "No incidents in 30 days" else "${count(recent.size, "incident")} in 30 days")
                if (repair.isNotEmpty()) add("Average time to repair: ${duration(repair.average().toLong())}")
            },
            failing.map { "${it.name} does not work now" } + weak.filter { it.first !in failing }.take(3).map { "${it.first.name}: uptime only ${percent(it.second)}" },
        )
    }

    private fun renewals(store: SiteStore, domains: Map<String, Long>, now: Long): HealthArea {
        val certificates = store.sites().mapNotNull { site -> store.latestDoctorReport(site.url)?.certExpiresAt?.let { site.name to it } }
        fun days(at: Long) = Math.floorDiv(at - now, DAY)
        val soon = domains.filter { days(it.value) <= 30 }.map { "Domain ${it.key}: ${left(days(it.value))}" } +
            certificates.filter { days(it.second) <= 7 }.map { "Certificate of ${it.first}: ${left(days(it.second))}" }
        return HealthArea(
            "Domains and certificates",
            if (soon.isNotEmpty()) HealthLevel.ATTENTION else if (domains.isEmpty() && certificates.isEmpty()) HealthLevel.NO_DATA else HealthLevel.GOOD,
            buildList {
                domains.minByOrNull { it.value }?.let { add("Next domain renewal: ${it.key}, ${left(days(it.value))}") }
                if (certificates.isNotEmpty()) add("${count(certificates.size, "certificate")} known")
            },
            soon,
        )
    }

    private fun sales(sales: SalesStore, now: Long): HealthArea {
        val leads = sales.leads()
        val numbers = sales.numbers()
        val due = sales.due(now)
        val quiet = leads.filter { l -> l.stage.open && l !in due && now - (l.notes.maxOfOrNull { it.at } ?: l.createdAt) > 30 * DAY }
        val won = leads.filter { it.stage == Stage.WON && (it.closedAt ?: 0) >= now - 30 * DAY }
        return HealthArea(
            "Sales",
            if (leads.isEmpty()) HealthLevel.NO_DATA else if (due.isNotEmpty() || quiet.isNotEmpty() || numbers.open == 0) HealthLevel.ATTENTION else HealthLevel.GOOD,
            if (leads.isEmpty()) listOf("No leads yet") else buildList {
                add("${count(numbers.open, "open lead")}" + if (numbers.openValue.isEmpty()) "" else ", worth ${numbers.openValue.joinToString()}")
                add("Won in 30 days: ${won.size}")
                add(numbers.conversion?.let { "$it% of closed leads were won" } ?: "Too few closed leads for a success rate")
            },
            due.take(3).map { "Follow up: ${it.name}" } + quiet.take(3).map { "No contact for a month: ${it.name}" } +
                if (leads.isNotEmpty() && numbers.open == 0) listOf("No open leads. New customers need new contacts") else emptyList(),
        )
    }

    private fun marketing(marketing: MarketingStore, now: Long): HealthArea {
        val campaigns = marketing.campaigns()
        val current = campaigns.filter { it.startedAt >= now - 30 * DAY }
        val posted = current.sumOf { c -> c.assets.count { it.status == AssetStatus.POSTED } }
        val waiting = current.sumOf { c -> c.assets.count { it.status == AssetStatus.APPROVED } }
        return HealthArea(
            "Marketing",
            if (campaigns.isEmpty()) HealthLevel.NO_DATA else if (posted == 0) HealthLevel.ATTENTION else HealthLevel.GOOD,
            if (campaigns.isEmpty()) listOf("No campaigns yet") else listOf("${count(current.size, "campaign")} started in 30 days", "$posted texts marked as posted"),
            if (campaigns.isNotEmpty() && posted == 0) listOf(if (waiting > 0) "$waiting approved texts are waiting to be posted" else "Nothing was posted in the last 30 days") else emptyList(),
        )
    }

    private fun backup(sales: SalesStore, last: Long?, now: Long): HealthArea {
        val old = last == null || now - last > 14 * DAY
        val needed = sales.leads().isNotEmpty()
        return HealthArea(
            "Backup", if (old && needed) HealthLevel.ATTENTION else if (old) HealthLevel.NO_DATA else HealthLevel.GOOD,
            listOf(if (last == null) "No backup yet" else "Last backup: " + ((now - last) / DAY).toInt().let { if (it == 0) "today" else "${count(it, "day")} ago" }),
            if (old && needed) listOf("Save a backup under More. Your leads are only on this phone") else emptyList(),
        )
    }

    private fun percent(v: Double) = String.format(Locale.ENGLISH, "%.1f%%", v)
    private fun count(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
    private fun left(days: Long) = if (days < 0) "expired" else "${count(days.toInt(), "day")} left"
    private fun duration(ms: Long) = (ms / 60_000).let { m -> if (m < 60) "$m min" else if (m < 2880) "${m / 60} h" else "${m / 1440} days" }
}
