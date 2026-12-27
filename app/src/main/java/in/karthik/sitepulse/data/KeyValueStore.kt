package `in`.karthik.sitepulse.data

import android.content.Context

/** Minimal string storage, so the stores can be tested without a device. */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

class PrefsKeyValueStore(context: Context, name: String) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}
