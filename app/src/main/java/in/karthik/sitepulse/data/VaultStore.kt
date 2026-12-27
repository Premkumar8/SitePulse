package `in`.karthik.sitepulse.data

import android.content.Context
import org.json.JSONObject

data class VaultEntry(val username: String, val password: String, val note: String = "")

/** Saves one login per monitored site, encrypted on the device. */
class VaultStore(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    fun get(siteUrl: String): VaultEntry? {
        val raw = prefs.getString(siteUrl, null) ?: return null
        val json = JSONObject(VaultCrypto.decrypt(raw))
        return VaultEntry(
            username = json.getString("username"),
            password = json.getString("password"),
            note = json.optString("note"),
        )
    }

    fun save(siteUrl: String, entry: VaultEntry) {
        val json = JSONObject()
            .put("username", entry.username)
            .put("password", entry.password)
            .put("note", entry.note)
        prefs.edit().putString(siteUrl, VaultCrypto.encrypt(json.toString())).apply()
    }

    /** Keeps a saved login when its website's address is corrected. Never replaces an existing login. */
    fun move(oldUrl: String, newUrl: String) {
        val saved = prefs.getString(oldUrl, null) ?: return
        if (!prefs.contains(newUrl)) prefs.edit().putString(newUrl, saved).remove(oldUrl).apply()
    }

    fun delete(siteUrl: String) {
        prefs.edit().remove(siteUrl).apply()
    }
}
