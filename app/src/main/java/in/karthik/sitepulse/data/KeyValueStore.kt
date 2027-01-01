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

    /** Only text values, which is everything the stores of this app write. */
    fun dump(): Map<String, String> = prefs.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()

    /** Replaces everything in one step, so an interruption leaves either the old or the new data. */
    fun replaceAll(values: Map<String, String>): Boolean =
        prefs.edit().clear().apply { values.forEach { (key, value) -> putString(key, value) } }.commit()
}
