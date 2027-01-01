package `in`.karthik.sitepulse.data

import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Saves the app's data in one file. Saved logins and the backend token are left out on purpose: they are locked to
 * this phone's keystore and would be unreadable or unsafe anywhere else.
 */
object Backup {
    /** Clients, invoices and bank details. In the file they are protected only by its password. */
    const val OFFICE = "office"
    const val OFFICE_FILES = "office_files"

    /** Customers, cars and jobs of the garage. */
    const val GARAGE = "garage"

    /** Names of the stores in a backup. */
    val STORES = listOf("sitepulse", "alerts", "agents", "marketing", "sales", "renewals", "speed", "quotas", "business", "journeys", "campaign_results", "research", OFFICE, OFFICE_FILES, GARAGE)
    private const val FORMAT = "site-pulse-backup"
    private const val ROUNDS = 210_000

    class Unreadable(message: String) : Exception(message)

    fun create(stores: Map<String, Map<String, String>>, password: String, now: Long): String {
        val data = JSONObject()
        stores.forEach { (name, values) -> data.put(name, JSONObject(values)) }
        val file = JSONObject().put("format", FORMAT).put("version", 1).put("createdAt", now)
        if (password.isEmpty()) return file.put("data", data).toString()
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val secret = cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(data.toString().toByteArray())
        val base64 = Base64.getEncoder()
        return file.put("salt", base64.encodeToString(salt)).put("iv", base64.encodeToString(iv)).put("secret", base64.encodeToString(secret)).toString()
    }

    fun needsPassword(text: String): Boolean = header(text).has("secret")

    /** Reads and checks the whole file before anything on the phone is replaced. */
    fun read(text: String, password: String): Map<String, Map<String, String>> {
        val file = header(text)
        try {
            val data = if (file.has("secret")) {
                val base64 = Base64.getDecoder()
                val plain = try {
                    cipher(Cipher.DECRYPT_MODE, password, base64.decode(file.getString("salt")), base64.decode(file.getString("iv"))).doFinal(base64.decode(file.getString("secret")))
                } catch (e: GeneralSecurityException) {
                    throw Unreadable("The password is wrong, or the file is damaged.")
                }
                JSONObject(String(plain))
            } else file.getJSONObject("data")
            val stores = STORES.filter { data.has(it) }.associateWith { name ->
                val o = data.getJSONObject(name)
                o.keys().asSequence().associateWith { o.getString(it) }
            }
            verify(stores)
            return stores
        } catch (e: JSONException) {
            throw Unreadable("The file is damaged.")
        } catch (e: IllegalArgumentException) {
            throw Unreadable("The file is damaged.")
        }
    }

    private fun header(text: String): JSONObject {
        val file = try { JSONObject(text) } catch (e: JSONException) { throw Unreadable("This is not a Site Pulse backup.") }
        if (file.optString("format") != FORMAT) throw Unreadable("This is not a Site Pulse backup.")
        if (file.optInt("version") > 1) throw Unreadable("This backup comes from a newer version. Update the app first.")
        return file
    }

    /** Opens every list once with the real code, so that a broken file can never replace good data. */
    private fun verify(stores: Map<String, Map<String, String>>) {
        fun kv(name: String) = object : KeyValueStore {
            override fun get(key: String) = stores[name]?.get(key)
            override fun put(key: String, value: String?) = Unit
        }
        SiteStore(kv("sitepulse")).apply { sites().forEach { profile(it); history(it.url); latestDoctorReport(it.url); uptime(it.url) }; incidents() }
        SalesStore(kv("sales")).apply { leads(); quotes() }
        MarketingStore(kv("marketing")).apply { company; products(); campaigns(); projects() }
        if (OFFICE in stores) try {
            OfficeStore(kv(OFFICE)).state().let { s ->
                OfficeStore.guard(s, s)
                s.invoices.filter { it.issued }.forEach { Paper.open(it.paper, it.seal) }; s.payments.forEach { Paper.open(it.paper, it.seal) }
            }
        } catch (e: OfficeRefused) { throw Unreadable("The invoices in this file are damaged. ${e.message}") }
        stores[OFFICE_FILES]?.forEach { (name, value) -> require(Regex("[a-z0-9-]{1,80}").matches(name)); Base64.getDecoder().decode(value) }
        try { stores[GARAGE]?.get("data")?.let(`in`.karthik.sitepulse.officina.Store::read) } catch (e: `in`.karthik.sitepulse.officina.Refused) { throw Unreadable(e.en) }
        AlertStore(kv("alerts")).all()
        AgentStore(kv("agents")).runs()
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray): Cipher {
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }
    }
}
