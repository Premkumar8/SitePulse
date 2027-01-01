package `in`.karthik.sitepulse.data

import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

object DomainNames {
    /** Addresses that belong to a hosting company. Their registration is not the user's concern. */
    private val HOSTING = setOf("vercel.app", "onrender.com", "netlify.app", "github.io", "pages.dev", "web.app", "firebaseapp.com", "duckdns.org", "herokuapp.com")
    private val TWO_PART = setOf("co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in", "co.uk", "org.uk", "com.au", "com.sg", "co.za", "com.br", "com.my")

    /** The domain somebody pays for, or null for a hosting address. */
    fun registered(url: String): String? {
        val host = WebsiteDoctor.hostOf(url) ?: return null
        val parts = host.split(".")
        if (parts.size < 2 || HOSTING.any { host == it || host.endsWith(".$it") }) return null
        val two = parts.takeLast(2).joinToString(".")
        return if (two in TWO_PART) parts.takeLast(3).joinToString(".").takeIf { parts.size >= 3 } else two
    }
}

/** Reads the expiry date from the registry's public RDAP service, found through IANA's official list. */
class RdapClient(private val probe: Probe, private val listUrl: String = "https://data.iana.org/rdap/dns.json") {

    /** Throws a readable reason when the registry gives no date. */
    fun expiry(domain: String): Long {
        val list = probe.get(listUrl)
        if (list.code != 200) throw BackendException("The list of domain registries could not be loaded")
        val server = server(list.body, domain.substringAfterLast(".")) ?: throw BackendException("The registry of .${domain.substringAfterLast(".")} has no public lookup")
        val answer = probe.get("${server.trimEnd('/')}/domain/$domain")
        if (answer.code == 404) throw BackendException("The registry does not know $domain")
        if (answer.code != 200) throw BackendException("The registry did not answer (${answer.code ?: "no connection"})")
        return parse(answer.body) ?: throw BackendException("The registry does not publish the expiry date")
    }

    companion object {
        internal fun server(list: String, ending: String): String? = runCatching {
            val services = JSONObject(list).getJSONArray("services")
            (0 until services.length()).map { services.getJSONArray(it) }
                .firstOrNull { ending in it.getJSONArray(0).strings() }
                ?.getJSONArray(1)?.strings()?.firstOrNull { it.startsWith("https://") }
        }.getOrNull()

        internal fun parse(body: String): Long? = runCatching {
            JSONObject(body).getJSONArray("events").objects().firstOrNull { it.getString("eventAction") == "expiration" }
                ?.getString("eventDate")?.let { runCatching { Instant.parse(it) }.getOrElse { _ -> OffsetDateTime.parse(it).toInstant() }.toEpochMilli() }
        }.getOrNull()
    }
}

data class DomainRecord(val domain: String, val expiresAt: Long?, val checkedAt: Long, val problem: String?, val manual: Boolean)

data class Renewal(val name: String, val kind: String, val days: Long)

/** Expiry dates of domains, and reminders that come once per step. */
class RenewalStore(private val kv: KeyValueStore) {
    fun record(domain: String): DomainRecord? = kv.get("domain:$domain")?.let { JSONObject(it) }?.let {
        DomainRecord(domain, if (it.isNull("expiresAt")) null else it.getLong("expiresAt"), it.getLong("checkedAt"), it.stringOrNull("problem"), it.getBoolean("manual"))
    }

    fun setManual(domain: String, expiresAt: Long?, now: Long) =
        if (expiresAt == null) kv.put("domain:$domain", null) else save(DomainRecord(domain, expiresAt, now, null, true))

    /** Asks the registry at most once a day. A date the user entered is only replaced by a real answer. */
    fun refresh(domain: String, now: Long, lookup: (String) -> Long, force: Boolean = false): DomainRecord {
        val old = record(domain)
        if (old != null && !force && now - old.checkedAt < DAY_MS) return old
        val new = try {
            DomainRecord(domain, lookup(domain), now, null, false)
        } catch (e: BackendException) {
            // The last known date stays valid: a registry that is offline does not change it.
            DomainRecord(domain, old?.expiresAt, now, e.message, old?.manual ?: false)
        }
        save(new)
        return new
    }

    private fun save(r: DomainRecord) = kv.put("domain:${r.domain}", JSONObject().put("expiresAt", r.expiresAt ?: JSONObject.NULL)
        .put("checkedAt", r.checkedAt).put("problem", r.problem ?: JSONObject.NULL).put("manual", r.manual).toString())

    /** The reminder that is due now, or null when this step was already announced for this expiry date. */
    fun remind(name: String, kind: String, expiresAt: Long, now: Long): Renewal? {
        val days = Math.floorDiv(expiresAt - now, DAY_MS)
        // Certificates normally renew by themselves about 30 days before the end, so 30 days is no news for them.
        val step = (if (kind == CERTIFICATE) CERTIFICATE_STEPS else DOMAIN_STEPS).filter { days <= it }.minOrNull() ?: return null
        val key = "reminded:$kind:$name"
        val value = "$expiresAt:$step"
        if (kv.get(key) == value) return null
        kv.put(key, value)
        return Renewal(name, kind, days)
    }

    companion object {
        const val DOMAIN = "Domain"
        const val CERTIFICATE = "SSL certificate"
        val DOMAIN_STEPS = listOf(30, 14, 7, 3, 1, 0)
        val CERTIFICATE_STEPS = listOf(14, 7, 3, 1, 0)
        private const val DAY_MS = 86_400_000L
    }
}
