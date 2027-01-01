package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

enum class AlertLevel(val label: String) {
    ALL("All alerts"), CRITICAL("Only outages"), NONE("No alerts")
}

/** What happened to an alert. Every alert is kept in the list, also when the phone stayed silent. */
enum class Delivery(val label: String) {
    SHOWN("Shown"), QUIET_HOURS("Silent: quiet hours"), SITE_SETTING("Silent: website setting"),
    DUPLICATE("Silent: already reported"), BLOCKED("Blocked in Android settings"),
}

data class Alert(
    val id: String,
    val at: Long,
    /** CRITICAL, HIGH, WARNING, INFO, or TEST for a test that you asked for. */
    val severity: String,
    val title: String,
    val body: String,
    val source: String,
    val siteUrl: String? = null,
    val incidentId: String? = null,
    val delivery: Delivery = Delivery.SHOWN,
    val read: Boolean = false,
    /** How it reached the phone. Only for alerts from the backend. */
    val arrival: String? = null,
    val handsFree: Boolean = false,
)

/** Hours are in the phone's own time. The same hour twice means quiet hours are off. */
data class QuietHours(val from: Int = 0, val to: Int = 0) {
    fun contains(hour: Int): Boolean = when {
        from == to -> false
        from < to -> hour in from until to
        else -> hour >= from || hour < to
    }
}

/** Keeps the alert history and decides whether an alert may make a sound. */
class AlertStore(private val kv: KeyValueStore) {

    /** Newest first. */
    fun all(): List<Alert> = kv.get("alerts")?.let { raw -> JSONArray(raw).objects().map { it.toAlert() } } ?: emptyList()

    fun unread(): Int = all().count { !it.read }

    fun markAllRead() = synchronized(LOCK) { save(all().map { it.copy(read = true) }) }

    fun clear() = kv.put("alerts", null)

    fun forget(before: Long): Int = synchronized(LOCK) {
        val all = all()
        val keep = all.filter { it.at >= before }
        if (keep.size < all.size) save(keep)
        all.size - keep.size
    }

    var quietHours: QuietHours
        get() = kv.get("quiet")?.split("-")?.let { QuietHours(it[0].toInt(), it[1].toInt()) } ?: QuietHours()
        set(value) = kv.put("quiet", "${value.from}-${value.to}")

    fun level(siteUrl: String): AlertLevel =
        AlertLevel.entries.firstOrNull { it.name == kv.get("level:$siteUrl") } ?: AlertLevel.ALL

    fun setLevel(siteUrl: String, level: AlertLevel) = kv.put("level:$siteUrl", level.name)

    /** Records the alert once and returns how to deliver it. [show] posts it and reports whether Android accepted it. */
    fun deliver(alert: Alert, hour: Int, show: (Alert) -> Boolean): Delivery = synchronized(LOCK) {
        val history = all()
        // The timer and the background check can fetch the same message at the same moment.
        history.firstOrNull { it.id == alert.id }?.let { return@synchronized it.delivery }
        val delivery = when (val decision = decide(alert, history, hour)) {
            Delivery.SHOWN -> if (show(alert)) Delivery.SHOWN else Delivery.BLOCKED
            else -> decision
        }
        save((listOf(alert.copy(delivery = delivery)) + history).take(MAX_ALERTS))
        delivery
    }

    private fun decide(alert: Alert, history: List<Alert>, hour: Int): Delivery {
        // This phone and the backend watch the same websites, so both report the same outage.
        val repeated = history.any {
            it.title.equals(alert.title, ignoreCase = true) && it.source != alert.source && alert.at - it.at < DUPLICATE_MS
        }
        val level = alert.siteUrl?.let(::level) ?: AlertLevel.ALL
        val critical = alert.severity == "CRITICAL" || alert.severity == "TEST"
        return when {
            repeated -> Delivery.DUPLICATE
            level == AlertLevel.NONE || (level == AlertLevel.CRITICAL && !critical) -> Delivery.SITE_SETTING
            !critical && quietHours.contains(hour) -> Delivery.QUIET_HOURS
            else -> Delivery.SHOWN
        }
    }

    private fun save(alerts: List<Alert>) = kv.put("alerts", JSONArray().also { a -> alerts.forEach { a.put(it.toJson()) } }.toString())

    companion object {
        const val MAX_ALERTS = 200
        const val DUPLICATE_MS = 2 * 3_600_000L
        private val LOCK = Any()
    }
}

private fun Alert.toJson(): JSONObject = JSONObject()
    .put("id", id).put("at", at).put("severity", severity).put("title", title).put("body", body).put("source", source)
    .put("siteUrl", siteUrl ?: JSONObject.NULL).put("incidentId", incidentId ?: JSONObject.NULL)
    .put("delivery", delivery.name).put("read", read)
    .put("arrival", arrival ?: JSONObject.NULL).put("handsFree", handsFree)

private fun JSONObject.toAlert() = Alert(
    id = getString("id"), at = getLong("at"), severity = getString("severity"), title = getString("title"),
    body = getString("body"), source = getString("source"), siteUrl = stringOrNull("siteUrl"),
    incidentId = stringOrNull("incidentId"), delivery = Delivery.valueOf(getString("delivery")), read = getBoolean("read"),
    arrival = stringOrNull("arrival"), handsFree = optBoolean("handsFree"),
)
