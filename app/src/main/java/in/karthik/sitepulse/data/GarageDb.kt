package `in`.karthik.sitepulse.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The garage database on this phone: customers, their cars, and the jobs of each car. SQLite knows how the rows belong together.
 * What they say is encrypted with a key of this database, and that key is locked by the phone's keystore.
 */
class GarageDb(context: Context, name: String = NAME, private val lock: (String) -> String = VaultCrypto::encrypt, private val unlock: (String) -> String = VaultCrypto::decrypt) :
    SQLiteOpenHelper(context.applicationContext, name, null, 1, { broken.add(name) }) {
    private var key: SecretKeySpec? = null

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE meta (name TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        db.execSQL("CREATE TABLE clients (id TEXT PRIMARY KEY NOT NULL, content TEXT NOT NULL)")
        db.execSQL("CREATE TABLE cars (id TEXT PRIMARY KEY NOT NULL, client TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE, content TEXT NOT NULL)")
        db.execSQL("CREATE TABLE visits (id TEXT PRIMARY KEY NOT NULL, car TEXT NOT NULL REFERENCES cars(id) ON DELETE CASCADE, content TEXT NOT NULL)")
        db.execSQL("CREATE INDEX cars_client ON cars(client)")
        db.execSQL("CREATE INDEX visits_car ON visits(car)")
    }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    @Synchronized
    fun read(): Garage = safely { load(writableDatabase) }

    /** Reads, changes and writes in one step. If [change] refuses or the phone stops, nothing has changed. */
    @Synchronized
    fun change(change: (Garage) -> Garage): Garage = safely {
        step { db -> val before = load(db); change(before).also { write(db, before, it) } }
    }

    /** For a backup. Works even if the old content can no longer be opened. */
    @Synchronized
    fun replace(garage: Garage) = safely {
        try { step { db -> listOf("visits", "cars", "clients", "meta").forEach { db.delete(it, null, null) }; key = null; write(db, Garage(), garage) } } finally { key = null }
    }

    private fun <T> step(work: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try { return work(db).also { db.setTransactionSuccessful() } } catch (e: Exception) { key = null; throw e } finally { db.endTransaction() }
    }

    private fun load(db: SQLiteDatabase): Garage = Garage(
        rows(db, "clients").map(Garage::client), rows(db, "cars").map(Garage::car), rows(db, "visits").map(Garage::visit), meta(db, "bays")?.toInt() ?: 1,
    )

    private fun rows(db: SQLiteDatabase, table: String): List<JSONObject> = db.query(table, arrayOf("id", "content"), null, null, null, null, "rowid").use { c ->
        val found = mutableListOf<JSONObject>()
        while (c.moveToNext()) found += JSONObject(open(db, "$table/${c.getString(0)}", c.getString(1)))
        found
    }

    private fun write(db: SQLiteDatabase, old: Garage, new: Garage) {
        if (old.bays != new.bays || meta(db, "bays") == null) db.insertWithOnConflict("meta", null, ContentValues().apply { put("name", "bays"); put("value", "${new.bays}") }, SQLiteDatabase.CONFLICT_REPLACE)
        // Children are deleted first and added last, so that every connection is valid at every moment.
        gone(db, "visits", old.visits.map { it.id }, new.visits.map { it.id })
        gone(db, "cars", old.cars.map { it.id }, new.cars.map { it.id })
        put(db, "clients", old.clients, new.clients, { it.id }, null) { Garage.write(it) }
        put(db, "cars", old.cars, new.cars, { it.id }, { "client" to it.clientId }) { Garage.write(it) }
        put(db, "visits", old.visits, new.visits, { it.id }, { "car" to it.carId }) { Garage.write(it) }
        gone(db, "clients", old.clients.map { it.id }, new.clients.map { it.id })
    }

    private fun gone(db: SQLiteDatabase, table: String, old: List<String>, new: List<String>) = (old - new.toSet()).forEach { db.delete(table, "id = ?", arrayOf(it)) }

    private fun <T> put(db: SQLiteDatabase, table: String, old: List<T>, new: List<T>, id: (T) -> String, parent: ((T) -> Pair<String, String>)?, json: (T) -> JSONObject) {
        val before = old.associateBy(id)
        new.filter { before[id(it)] != it }.forEach { item ->
            val values = ContentValues().apply { put("content", seal(db, "$table/${id(item)}", json(item).toString())); parent?.invoke(item)?.let { (column, value) -> put(column, value) } }
            if (id(item) in before) check(db.update(table, values, "id = ?", arrayOf(id(item))) == 1)
            else db.insertOrThrow(table, null, values.apply { put("id", id(item)) })
        }
    }

    private fun meta(db: SQLiteDatabase, name: String): String? = db.query("meta", arrayOf("value"), "name = ?", arrayOf(name), null, null, null).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun key(db: SQLiteDatabase): SecretKeySpec = key ?: run {
        val base64 = Base64.getEncoder()
        val text = meta(db, "key")?.let { try { unlock(it) } catch (e: Exception) { throw unreadable() } }
            ?: base64.encodeToString(ByteArray(32).also(SecureRandom()::nextBytes)).also { new -> db.insertOrThrow("meta", null, ContentValues().apply { put("name", "key"); put("value", lock(new)) }) }
        SecretKeySpec(Base64.getDecoder().decode(text), "AES").also { key = it }
    }

    /** [place] is part of the seal, so the content of one row cannot be moved to another. */
    private fun seal(db: SQLiteDatabase, place: String, text: String): String {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, key(db), GCMParameterSpec(128, iv)); updateAAD(place.toByteArray()) }
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(text.toByteArray()))
    }

    private fun open(db: SQLiteDatabase, place: String, sealed: String): String {
        val bytes = Base64.getDecoder().decode(sealed)
        val cipher = Cipher.getInstance(AES).apply { init(Cipher.DECRYPT_MODE, key(db), GCMParameterSpec(128, bytes, 0, 12)); updateAAD(place.toByteArray()) }
        return String(cipher.doFinal(bytes, 12, bytes.size - 12))
    }

    private fun unreadable() = GarageRefused("L'archivio dell'officina non si apre su questo telefono. Ripristina un backup da Altro > Backup.", "The garage database cannot be opened on this phone. Restore it from a backup under More > Backup.")

    /** Nothing is ever treated as empty because it could not be read. */
    private fun <T> safely(work: () -> T): T = try { work() } catch (e: GeneralSecurityException) { throw unreadable() } catch (e: JSONException) { throw unreadable()
    } catch (e: IllegalArgumentException) { throw unreadable() } catch (e: SQLiteDatabaseCorruptException) { throw unreadable()
    } catch (e: SQLiteException) { throw GarageRefused("Il telefono non ha potuto salvare. Lo spazio è pieno?", "The phone could not save. Is the storage full?") }

    companion object {
        const val NAME = "garage.db"
        private const val AES = "AES/GCM/NoPadding"

        /** Files that SQLite found damaged. Android would delete such a file by itself. This one waits for a backup instead. */
        val broken: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    }
}
