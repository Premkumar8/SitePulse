package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class Rating(val label: String) { GOOD("good"), MEDIUM("needs work"), POOR("poor") }

data class HeavyFile(val name: String, val bytes: Long)

/** One page load, measured in this phone's own browser. */
data class SpeedResult(
    val at: Long,
    val ttfbMs: Long,
    val fcpMs: Long?,
    val lcpMs: Long?,
    val cls: Double,
    val loadMs: Long,
    val requests: Int,
    val bytes: Long,
    val heavyImages: List<HeavyFile>,
) {
    fun ratings(): List<Triple<String, String, Rating>> = buildList {
        lcpMs?.let { add(Triple("Main content visible", seconds(it), rate(it.toDouble(), 2500.0, 4000.0))) }
        fcpMs?.let { add(Triple("First content visible", seconds(it), rate(it.toDouble(), 1800.0, 3000.0))) }
        add(Triple("Server answered", seconds(ttfbMs), rate(ttfbMs.toDouble(), 800.0, 1800.0)))
        add(Triple("Layout jumps", String.format(Locale.ENGLISH, "%.2f", cls), rate(cls, 0.1, 0.25)))
    }

    fun advice(): List<String> = buildList {
        if (heavyImages.isNotEmpty()) add("Make these images smaller, for example as WebP: " + heavyImages.joinToString { "${it.name} (${kilobytes(it.bytes)})" })
        if (ttfbMs > 1800) add("The server is slow to answer. Look at the hosting plan, cold starts and database queries.")
        if (cls > 0.1) add("The page jumps while loading. Give images and banners a fixed size.")
        if (requests > 100) add("The page loads $requests files. Remove scripts that are not needed.")
        if (lcpMs != null && lcpMs > 2500 && ttfbMs <= 1800 && heavyImages.isEmpty()) add("The main content appears late although the server is quick. Large scripts are the usual reason.")
    }

    private fun rate(value: Double, good: Double, poor: Double) = if (value <= good) Rating.GOOD else if (value <= poor) Rating.MEDIUM else Rating.POOR

    companion object {
        const val HEAVY_BYTES = 300_000L
        fun seconds(ms: Long): String = String.format(Locale.ENGLISH, "%.1f s", ms / 1000.0)
        fun kilobytes(bytes: Long): String = if (bytes < 1_000_000) "${bytes / 1000} kB" else String.format(Locale.ENGLISH, "%.1f MB", bytes / 1e6)

        /** Reads what [SCRIPT] collected. Null when the page never finished loading. */
        fun parse(json: String, now: Long): SpeedResult? = runCatching {
            val o = JSONObject(json)
            val load = o.getLong("load")
            if (load <= 0) return null
            SpeedResult(
                now, o.getLong("ttfb").coerceAtLeast(0), o.optLong("fcp").takeIf { it > 0 }, o.optLong("lcp").takeIf { it > 0 }, o.getDouble("cls"), load,
                o.getInt("requests"), o.getLong("bytes"),
                o.getJSONArray("images").objects().map { HeavyFile(it.getString("n"), it.getLong("b")) }.filter { it.bytes >= HEAVY_BYTES }.sortedByDescending { it.bytes }.take(3),
            )
        }.getOrNull()

        /** Runs in the page after loading. Buffered observers also report what happened before the script started. Waits up to 8 s for the main content. */
        const val SCRIPT = """
(function(){
  var r = {fcp:0, lcp:0, cls:0};
  function watch(type, each){ try { new PerformanceObserver(function(l){ l.getEntries().forEach(each); }).observe({type:type, buffered:true}); } catch(e){} }
  watch('paint', function(e){ if(e.name==='first-contentful-paint') r.fcp=Math.round(e.startTime); });
  watch('largest-contentful-paint', function(e){ r.lcp=Math.round(e.startTime); });
  watch('layout-shift', function(e){ if(!e.hadRecentInput) r.cls+=e.value; });
  var tries = 0;
  function collect(){
    if (!r.lcp && ++tries < 12) { setTimeout(collect, 500); return; }
    var n = performance.getEntriesByType('navigation')[0] || {}, f = performance.getEntriesByType('resource');
    r.ttfb = Math.round(n.responseStart||0); r.load = Math.round(n.loadEventEnd||n.loadEventStart||performance.now());
    r.requests = f.length+1; r.bytes = f.reduce(function(s,e){return s+(e.transferSize||0);}, n.transferSize||0);
    r.images = f.filter(function(e){return e.initiatorType==='img'||/\.(png|jpe?g|webp|gif|avif)(\?|$)/i.test(e.name);})
      .map(function(e){return {n:e.name.split('?')[0].split('/').pop().slice(0,60), b:e.transferSize||0};});
    SitePulse.done(JSON.stringify(r));
  }
  setTimeout(collect, 2500);
})();"""
    }
}

class SpeedStore(private val kv: KeyValueStore) {
    /** Oldest first. */
    fun history(url: String): List<SpeedResult> = kv.get("speed:$url")?.let { raw ->
        JSONArray(raw).objects().map { o ->
            SpeedResult(o.getLong("at"), o.getLong("ttfb"), if (o.isNull("fcp")) null else o.getLong("fcp"), if (o.isNull("lcp")) null else o.getLong("lcp"),
                o.getDouble("cls"), o.getLong("load"), o.getInt("requests"), o.getLong("bytes"),
                o.getJSONArray("images").objects().map { HeavyFile(it.getString("n"), it.getLong("b")) })
        }
    } ?: emptyList()

    fun add(url: String, r: SpeedResult) = kv.put("speed:$url", JSONArray().also { a ->
        (history(url) + r).takeLast(MAX).forEach {
            a.put(JSONObject().put("at", it.at).put("ttfb", it.ttfbMs).put("fcp", it.fcpMs ?: JSONObject.NULL).put("lcp", it.lcpMs ?: JSONObject.NULL)
                .put("cls", it.cls).put("load", it.loadMs).put("requests", it.requests).put("bytes", it.bytes)
                .put("images", JSONArray().also { i -> it.heavyImages.forEach { f -> i.put(JSONObject().put("n", f.name).put("b", f.bytes)) } }))
        }
    }.toString())

    /** Compares with the median of earlier tests, because a single test on a mobile network varies a lot. */
    fun comparison(url: String): String? {
        val all = history(url)
        val now = all.lastOrNull()?.loadMs ?: return null
        val before = all.dropLast(1).takeLast(5).map { it.loadMs }.sorted()
        if (before.size < 3) return null
        val usual = before[before.size / 2]
        return when {
            now > usual * 1.5 && now - usual > 500 -> "Slower than usual: ${SpeedResult.seconds(now)} instead of ${SpeedResult.seconds(usual)}. Test again before you look for a cause."
            now < usual * 0.67 && usual - now > 500 -> "Faster than usual: ${SpeedResult.seconds(now)} instead of ${SpeedResult.seconds(usual)}."
            else -> "About as fast as usual."
        }
    }

    companion object { const val MAX = 20 }
}
