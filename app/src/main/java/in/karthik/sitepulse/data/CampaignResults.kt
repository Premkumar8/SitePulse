package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Numbers of one channel, copied by the owner from the app where the posts were published. */
data class ChannelResult(val channel: String, val posts: Int, val views: Int, val clicks: Int, val leads: Int) {
    val clickRate: Double? get() = if (views > 0) clicks * 100.0 / views else null
    val leadRate: Double? get() = if (clicks > 0) leads * 100.0 / clicks else null
}

class ResultStore(private val kv: KeyValueStore) {
    fun of(campaignId: String): List<ChannelResult> = kv.get("results:$campaignId")?.let { raw ->
        JSONArray(raw).objects().map { ChannelResult(it.getString("c"), it.getInt("p"), it.getInt("v"), it.getInt("k"), it.getInt("l")) }
    } ?: emptyList()

    fun save(campaignId: String, result: ChannelResult) = kv.put("results:$campaignId", JSONArray().also { a ->
        (of(campaignId).filter { it.channel != result.channel } + result).forEach { a.put(JSONObject().put("c", it.channel).put("p", it.posts).put("v", it.views).put("k", it.clicks).put("l", it.leads)) }
    }.toString())

    companion object {
        val CHANNELS = listOf("Facebook", "Instagram", "LinkedIn", "WhatsApp", "Poster or QR code")
        const val ENOUGH_CLICKS = 30

        fun problem(r: ChannelResult): String? = when {
            minOf(r.posts, r.views, r.clicks, r.leads) < 0 -> "Numbers cannot be negative."
            r.views in 1 until r.clicks -> "There cannot be more clicks than views."
            r.leads > r.clicks && r.clicks > 0 -> "There cannot be more enquiries than clicks."
            else -> null
        }

        /** Says nothing until the numbers can carry a conclusion. */
        fun conclusion(results: List<ChannelResult>): String {
            val solid = results.filter { it.clicks >= ENOUGH_CLICKS }
            if (solid.size < 2) return "Too early to compare. At least two channels need $ENOUGH_CLICKS clicks."
            val ranked = solid.sortedByDescending { it.leadRate }
            val (best, next) = ranked
            if (best.leads < 5) return "Too early to compare. No channel has 5 enquiries yet."
            if (best.leadRate!! < next.leadRate!! * 1.5) return "${best.channel} and ${next.channel} bring enquiries at a similar rate."
            return "${best.channel} brings the most enquiries per click: ${"%.1f".format(java.util.Locale.ENGLISH, best.leadRate)}%, against ${"%.1f".format(java.util.Locale.ENGLISH, next.leadRate)}% on ${next.channel}."
        }
    }
}
