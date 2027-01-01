package `in`.karthik.sitepulse.work

import android.content.Context
import `in`.karthik.sitepulse.data.Garage
import `in`.karthik.sitepulse.data.GarageDb
import `in`.karthik.sitepulse.data.GarageRefused
import `in`.karthik.sitepulse.data.OfficeRefused
import `in`.karthik.sitepulse.data.VaultCrypto
import java.time.LocalDateTime

/** The one garage database of the app. */
object GarageVault {
    private var open: GarageDb? = null
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("officina_v1", Context.MODE_PRIVATE)

    fun italian(context: Context) = prefs(context).getBoolean("it", true)
    fun setItalian(context: Context, yes: Boolean) = prefs(context).edit().putBoolean("it", yes).apply()

    /** Whether this phone ever had garage data. Opens nothing. */
    fun used(context: Context) = prefs(context).contains("jobs") || context.applicationContext.getDatabasePath(GarageDb.NAME).exists()

    /** Whether a backup contains customers. If that cannot be found out, it is treated as if it did. */
    fun filled(context: Context) = used(context) && runCatching { db(context).read().cars.isNotEmpty() }.getOrDefault(true)

    fun db(context: Context): GarageDb = synchronized(this) {
        open ?: GarageDb(context).also { moveOldList(context, it); open = it }
    }

    /** Build 86 kept one encrypted list. It is deleted only after the database has everything. */
    fun moveOldList(context: Context, db: GarageDb, decrypt: (String) -> String = VaultCrypto::decrypt) {
        val old = prefs(context).getString("jobs", null) ?: return
        val garage = try { Garage.fromBuild86(decrypt(old)) } catch (e: Exception) {
            throw GarageRefused("Le voci della versione precedente non si aprono. Non è stato cancellato nulla.", "The entries of the earlier version cannot be opened. Nothing was deleted.")
        }
        db.change { if (it.cars.isEmpty()) garage.copy(bays = it.bays) else it }
        prefs(context).edit().remove("jobs").commit()
    }

    fun dump(context: Context): Map<String, String> = if (!used(context)) emptyMap() else try {
        mapOf("data" to db(context).read().json().toString())
    } catch (e: GarageRefused) { throw OfficeRefused(e.en) }

    /** [data] was checked by the backup. */
    fun restore(context: Context, data: String): Boolean = synchronized(this) {
        try {
            if (GarageDb.broken.remove(GarageDb.NAME)) { open?.close(); open = null; context.applicationContext.deleteDatabase(GarageDb.NAME) }
            val db = open ?: GarageDb(context)
            db.replace(Garage.read(data))
            prefs(context).edit().remove("jobs").remove("noticed").commit()
            open = db
            true
        } catch (e: GarageRefused) { false }
    }

    /** One message for everything new, in the morning at the earliest. Sends nothing to customers. */
    fun daily(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        if (!used(context) || now.hour < 7 || !Notifier.canNotify(context)) return
        val due = try { db(context).read().notices(now.toLocalDate()) } catch (e: GarageRefused) { return /* the page shows the reason */ }
        val known = prefs(context).getStringSet("noticed", emptySet()).orEmpty()
        val new = due - known
        if (new.isNotEmpty()) Notifier.showGarage(context, new.size, "${now.toLocalDate()}-${new.first()}", italian(context))
        if (known != due.toSet()) prefs(context).edit().putStringSet("noticed", due.toSet()).apply()
    }
}
