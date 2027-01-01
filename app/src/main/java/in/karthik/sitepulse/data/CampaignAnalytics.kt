package `in`.karthik.sitepulse.data

import java.util.Locale

/** One campaign in numbers. [leads] come from the lead list, [counted] from the statistics that the owner copied. */
data class CampaignNumbers(
    val id: String, val name: String, val planned: Int, val posted: Int, val views: Int, val clicks: Int, val counted: Int,
    val leads: Int, val demos: Int, val won: Int, val wonValue: List<Money>, val lastPost: Long?,
)

data class ChannelNumbers(val channel: String, val posts: Int, val views: Int, val clicks: Int, val leads: Int, val won: Int) {
    val clickRate: Double? get() = if (views >= 100) clicks * 100.0 / views else null
}

/** Puts campaigns, copied statistics and leads together. It never estimates a missing number. */
object CampaignAnalytics {
    const val UNKNOWN = "Not known"
    /** Where a lead can come from. */
    val SOURCES = ResultStore.CHANNELS + listOf("Website", "Recommendation", "Direct contact")
    private const val WEEK = 7 * 86_400_000L

    fun campaigns(marketing: MarketingStore, results: ResultStore, sales: SalesStore): List<CampaignNumbers> {
        val leads = sales.leads()
        return marketing.campaigns().map { c ->
            val mine = leads.filter { it.campaignId == c.id }
            val r = results.of(c.id)
            val dated = c.assets.filter { it.day > 0 }
            val posted = dated.filter { it.status == AssetStatus.POSTED }
            CampaignNumbers(
                c.id, c.productName, dated.size, posted.size, r.sumOf { it.views }, r.sumOf { it.clicks }, r.sumOf { it.leads },
                mine.size, mine.count { it.stage.ordinal >= Stage.DEMO.ordinal && it.stage != Stage.LOST }, mine.count { it.stage == Stage.WON }, value(mine), posted.maxOfOrNull { c.startedAt + (it.day - 1) * 86_400_000L },
            )
        }
    }

    fun channels(marketing: MarketingStore, results: ResultStore, sales: SalesStore): List<ChannelNumbers> {
        val copied = marketing.campaigns().flatMap { results.of(it.id) }
        val leads = sales.leads()
        return (ResultStore.CHANNELS + leads.map { it.channel }.filter { it.isNotBlank() } + UNKNOWN).distinct().map { channel ->
            val mine = leads.filter { it.channel == channel || (channel == UNKNOWN && it.channel.isBlank()) }
            val r = copied.filter { it.channel == channel }
            ChannelNumbers(channel, r.sumOf { it.posts }, r.sumOf { it.views }, r.sumOf { it.clicks }, mine.size, mine.count { it.stage == Stage.WON })
        }.filter { it.posts + it.views + it.clicks + it.leads > 0 }
    }

    /** New leads in each of the last [weeks] weeks, oldest first. */
    fun trend(sales: SalesStore, now: Long, weeks: Int = 8): List<Int> =
        (weeks - 1 downTo 0).map { w -> sales.leads().count { now - it.createdAt in w * WEEK until (w + 1) * WEEK } }

    /** What the numbers allow to say, and what they do not. */
    fun findings(campaigns: List<CampaignNumbers>, channels: List<ChannelNumbers>): List<String> = buildList {
        val total = channels.sumOf { it.leads }
        val unknown = channels.firstOrNull { it.channel == UNKNOWN }?.leads ?: 0
        if (total > 0 && unknown * 2 > total) add("For $unknown of $total leads the source is missing. Ask new customers how they found you, and choose it in the lead.")
        campaigns.filter { it.posted == 0 && it.planned > 0 }.forEach { add("${it.name}: nothing is marked as posted yet.") }
        campaigns.filter { it.counted > it.leads }.forEach { add("${it.name}: you counted ${it.counted} enquiries, but only ${it.leads} are in the lead list.") }
        val known = channels.filter { it.channel != UNKNOWN && it.leads > 0 }.sortedByDescending { it.leads }
        when {
            known.sumOf { it.leads } < 10 -> add("Fewer than 10 leads have a known source. That is too few to compare channels.")
            known.size > 1 && known[0].leads >= known[1].leads * 2 -> add("${known[0].channel} brought ${known[0].leads} leads, ${known[1].channel} ${known[1].leads}. Spend your time there first.")
            else -> add("No channel is clearly ahead yet.")
        }
    }

    fun csv(campaigns: List<CampaignNumbers>): String = (listOf("Campaign,Planned,Posted,Views,Clicks,Enquiries counted,Leads,Demos,Won,Won value") + campaigns.map { c ->
        listOf(c.name, c.planned, c.posted, c.views, c.clicks, c.counted, c.leads, c.demos, c.won, c.wonValue.joinToString(" + ") { "%.2f %s".format(Locale.ENGLISH, it.minor / 100.0, it.currency) })
            .joinToString(",") { cell("$it") }
    }).joinToString("\n")

    /** A leading sign would make a spreadsheet run the text as a formula. */
    private fun cell(text: String): String = "\"" + (if (text.firstOrNull() in setOf('=', '+', '-', '@')) "'$text" else text).replace("\"", "\"\"") + "\""

    private fun value(leads: List<Lead>) = leads.filter { it.stage == Stage.WON && it.value > 0 }.groupBy { it.currency }.map { (c, l) -> Money(l.sumOf { it.value }, c) }
}
