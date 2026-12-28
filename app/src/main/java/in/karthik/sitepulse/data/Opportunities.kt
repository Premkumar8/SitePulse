package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

enum class Proof(val label: String) { MEASURED("Measured"), OWN("Your own data"), ESTIMATE("Estimate") }

data class Reason(val text: String, val points: Int, val proof: Proof)

data class Opportunity(val idea: Idea, val reasons: List<Reason>, val next: String) {
    val score: Int get() = reasons.sumOf { it.points }.coerceIn(0, 100)
    /** True when at least one reason does not rest on experience alone. */
    val hasEvidence: Boolean get() = reasons.any { it.proof != Proof.ESTIMATE && it.points > 0 }
}

/** Keeps the counts from OpenStreetMap, so that ideas can be compared later. */
class ResearchStore(private val kv: KeyValueStore) {
    /** Newest first. One count per city and trade. */
    fun counts(): List<MarketCount> = kv.get("counts")?.let { raw ->
        JSONArray(raw).objects().map { o ->
            val names = o.getJSONArray("names")
            MarketCount(o.getString("place"), o.getString("trade"), o.getInt("total"), o.getInt("with"), (0 until names.length()).map(names::getString), o.getLong("at"), o.getBoolean("capped"))
        }
    } ?: emptyList()

    fun add(c: MarketCount) = kv.put("counts", JSONArray().also { a ->
        (listOf(c) + counts().filter { it.trade != c.trade || !it.place.equals(c.place, ignoreCase = true) }).take(60).forEach {
            a.put(JSONObject().put("place", it.place).put("trade", it.trade).put("total", it.total).put("with", it.withWebsite).put("names", JSONArray(it.withoutWebsite)).put("at", it.at).put("capped", it.capped))
        }
    }.toString())

    /** What one working day costs the owner, in the smallest unit of money. */
    var dayRate: Money?
        get() = kv.get("rate")?.split(" ")?.let { Money(it[0].toLong(), Currency.valueOf(it[1])) }
        set(value) = kv.put("rate", value?.let { "${it.minor} ${it.currency}" })
}

/**
 * Compares business ideas with what is really known: the owner's software, leads, and counts of businesses.
 * It reads no names or contacts of people, and it does not look for buyers.
 */
object OpportunityAgent {
    private const val DAY = 86_400_000L
    private const val OLD = 180 * DAY

    /** Trades worth counting, because an idea depends on them. */
    val TRADES: List<Trade> get() = Ideas.ALL.mapNotNull { it.trade }.distinct().mapNotNull { name -> MarketResearch.TRADES.firstOrNull { it.label == name } }

    fun rank(products: List<Product>, leads: List<Lead>, counts: List<MarketCount>, now: Long): List<Opportunity> =
        Ideas.ALL.map { judge(it, products, leads, counts, now) }.sortedByDescending { it.score }

    private fun judge(idea: Idea, products: List<Product>, leads: List<Lead>, counts: List<MarketCount>, now: Long): Opportunity {
        val base = products.filter { it.id in idea.products && it.features.isNotEmpty() }
        val asked = leads.filter { l -> val text = " ${l.product} ${l.need} ${l.business} ".lowercase(); idea.words.any { it in text } }
        val market = counts.filter { it.trade == idea.trade && now - it.at < OLD }.maxByOrNull { it.total }
        val reasons = buildList {
            if (base.isNotEmpty()) add(Reason("You already have ${base.joinToString { it.name }} with ${base.sumOf { it.features.size }} working features", 30, Proof.OWN))
            else add(Reason("None of your confirmed software covers it yet", 0, Proof.OWN))
            add(Reason("Effort: ${idea.effort}", if (idea.days.last <= 20) 20 else if (idea.days.last <= 40) 10 else 5, Proof.ESTIMATE))
            if (asked.isNotEmpty()) add(Reason("${asked.size} of your leads asked for something like it" + asked.count { it.stage == Stage.WON }.let { if (it > 0) ", $it bought" else "" }, minOf(30, asked.size * 10), Proof.OWN))
            if (market != null) {
                val size = if (market.total >= 100) 10 else if (market.total >= 30) 6 else 0
                add(Reason("${if (market.capped) "More than " else ""}${market.total} ${market.trade.lowercase()} on the map in ${market.place}", size, Proof.MEASURED))
                if (market.total >= 10) add(Reason("${100 - market.share}% of them list no website", if (market.share <= 40) 10 else if (market.share <= 70) 5 else 0, Proof.MEASURED))
            }
        }
        val next = when {
            idea.trade != null && market == null -> "Count ${idea.trade.lowercase()} in your city under Business ideas."
            asked.any { it.stage.open } -> "Talk to ${asked.first { it.stage.open }.name} first."
            else -> idea.firstSteps.first()
        }
        return Opportunity(idea, reasons, next)
    }

    /** Uses only the owner's own day rate and the estimated effort. Null without a rate. */
    fun price(idea: Idea, rate: Money?): String? {
        if (rate == null || rate.minor <= 0) return null
        fun cost(days: Int) = Money(rate.minor * days, rate.currency)
        val shared = Money(rate.minor * idea.days.last / 5, rate.currency)
        return "Development costs you ${cost(idea.days.first)} to ${cost(idea.days.last)}. Shared by the first 5 customers, the setup fee must be at least $shared. A monthly fee comes on top for hosting and support."
    }

    fun pitch(idea: Idea) = "${idea.problem} We are preparing a solution: ${idea.solution.replaceFirstChar(Char::lowercase)} May I ask you three questions about how you do it today?"

    fun report(list: List<Opportunity>, rate: Money?): String = list.joinToString("\n\n") { o ->
        val i = o.idea
        (listOf("${i.name}: ${o.score} of 100${if (o.hasEvidence) "" else ", estimate only"}", "For: ${i.industry}", "Problem: ${i.problem}", "Solution: ${i.solution}", "Reuse: ${i.reuse}", "Income: ${i.earning}") +
            listOfNotNull(price(i, rate)?.let { "Price: $it" }) + o.reasons.map { "${it.proof.label}: ${it.text} (+${it.points})" } + i.firstSteps.mapIndexed { n, s -> "${n + 1}. $s" } + "Pitch: ${pitch(i)}").joinToString("\n")
    }
}
