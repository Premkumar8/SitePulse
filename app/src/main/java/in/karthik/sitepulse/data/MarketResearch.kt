package `in`.karthik.sitepulse.data

import org.json.JSONObject

data class Trade(val label: String, val filter: String)

data class MarketCount(val place: String, val trade: String, val total: Int, val withWebsite: Int, val withoutWebsite: List<String>, val at: Long, val capped: Boolean = false) {
    val share: Int get() = if (total == 0) 0 else withWebsite * 100 / total

    fun summary(): String = when {
        total == 0 -> "OpenStreetMap knows none in $place. Check the spelling, or use the local name of the city."
        total < 10 -> "Only $total are on the map in $place. That is too few for a conclusion."
        capped -> "More than $total on the map in $place. Of the $total that were counted, $withWebsite list a website ($share%)."
        else -> "$total on the map in $place. $withWebsite of them list a website ($share%)."
    }
}

/** Counts businesses on OpenStreetMap. Free, without an account. It reads business names only, no people and no phone numbers. */
object MarketResearch {
    const val URL = "https://overpass-api.de/api/interpreter"
    const val MOST = 600

    val TRADES = listOf(
        Trade("Restaurants", "\"amenity\"=\"restaurant\""), Trade("Cafés", "\"amenity\"=\"cafe\""), Trade("Jewellery shops", "\"shop\"=\"jewelry\""),
        Trade("Schools", "\"amenity\"=\"school\""), Trade("Clothing shops", "\"shop\"=\"clothes\""), Trade("Marble and stone", "\"craft\"=\"stonemason\""),
        Trade("Hotels", "\"tourism\"=\"hotel\""), Trade("Hairdressers", "\"shop\"=\"hairdresser\""), Trade("Pharmacies", "\"amenity\"=\"pharmacy\""), Trade("Gyms", "\"leisure\"=\"fitness_centre\""),
        Trade("Clinics and doctors", "\"amenity\"~\"^(clinic|doctors|dentist)$\""), Trade("Estate agents", "\"office\"=\"estate_agent\""),
    )

    /** Null when the place could break out of the query. */
    fun query(place: String, trade: Trade): String? {
        val clean = place.trim()
        if (clean.length !in 2..60 || clean.any { it in "\"\\;[](){}" || it.isISOControl() }) return null
        return "[out:json][timeout:40];area[\"name\"=\"$clean\"][\"boundary\"=\"administrative\"]->.a;nwr[${trade.filter}][\"name\"](area.a);out tags $MOST;"
    }

    fun parse(json: String, place: String, trade: Trade, now: Long): MarketCount {
        val found = JSONObject(json).getJSONArray("elements").objects()
        val shops = found.mapNotNull { it.optJSONObject("tags") }.distinctBy { it.optString("name").lowercase() }
        val (with, without) = shops.partition { t -> listOf("website", "contact:website", "url").any { t.optString(it).isNotBlank() } }
        return MarketCount(place.trim(), trade.label, shops.size, with.size, without.map { it.getString("name") }.distinctBy { it.lowercase() }.sorted().take(30), now, found.size >= MOST)
    }

    const val NOTE = "OpenStreetMap is kept by volunteers. A missing website can also mean that nobody entered it, so look before you call. Data © OpenStreetMap contributors."
}
