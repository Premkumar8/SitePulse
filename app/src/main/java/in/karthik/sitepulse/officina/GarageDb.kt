package `in`.karthik.sitepulse.officina

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The workshop database on this phone. SQLite knows how the rows belong together. What they say is encrypted with a key
 * of this database, and that key is locked with [lock], in the app the phone's keystore.
 */
class GarageDb(context: Context, private val name: String = NAME, private val lock: (String) -> String, private val unlock: (String) -> String) :
    SQLiteOpenHelper(context.applicationContext, name, null, VERSION, { broken.add(name) }) {
    private val file: File = context.applicationContext.getDatabasePath(name)
    private var key: SecretKeySpec? = null
    private var state: Garage? = null

    init { keepBeforeUpgrade() }

    /** Build 87 wrote version 1. Its file is kept beside the new one, so the update can never lose it. */
    private fun keepBeforeUpgrade() {
        if (!file.exists()) return
        val version = try { SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS, { }).use { it.version } } catch (e: SQLiteException) { return }
        val copy = File(file.path + ".v$version")
        if (version in 1 until VERSION && !copy.exists()) file.copyTo(copy)
    }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE meta (name TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        Store.KINDS.forEach { create(db, it) }
    }

    private fun create(db: SQLiteDatabase, k: Kind<*>) {
        // Payments must never disappear together with a job. Everything else follows its parent.
        val parent = k.parentTable?.let { ", ${column(k)} TEXT NOT NULL REFERENCES $it(id)" + if (k.table == "payments") "" else " ON DELETE CASCADE" }.orEmpty()
        db.execSQL("CREATE TABLE ${k.table} (id TEXT PRIMARY KEY NOT NULL$parent, content TEXT NOT NULL)")
        if (parent.isNotEmpty()) db.execSQL("CREATE INDEX ${k.table}_${column(k)} ON ${k.table}(${column(k)})")
    }
    private fun column(k: Kind<*>) = when (k.parentTable) { "clients" -> "client"; "cars" -> "car"; "visits" -> "job"; "parts" -> "part"; else -> "supplier" }

    /** From build 87. Runs completely or not at all, because Android puts it in one transaction. */
    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from >= 2) return
        val old = listOf("clients", "cars", "visits").associateWith { rows(db, it) }
        val bays = meta(db, "bays")?.toIntOrNull() ?: 1
        Store.KINDS.filter { it.table !in old }.forEach { create(db, it) }
        val g = Garage(old.getValue("clients").map(Store::client), old.getValue("cars").map(Store::car), old.getValue("visits").map(Store::job), old.getValue("visits").mapNotNull(Store::oldPayment), settings = Settings(bays = bays))
        listOf("visits", "cars", "clients").forEach { db.delete(it, null, null) }
        write(db, Garage(), g)
        db.delete("meta", "name = 'bays'", null)
    }

    @Synchronized
    fun read(): Garage = safely { state ?: load(writableDatabase).also { state = it } }

    /** Reads, changes and writes in one step. If [change] refuses or the phone stops, nothing has changed. */
    @Synchronized
    fun change(change: (Garage) -> Garage): Garage = safely {
        val before = state ?: load(writableDatabase)
        val after = change(before)
        if (after != before) step { write(it, before, after) }
        state = after
        after
    }

    /** For a backup. Works even if the old content can no longer be opened. */
    @Synchronized
    fun replace(garage: Garage) = safely {
        val readable = runCatching { key(writableDatabase) }.isSuccess
        step { db -> Store.KINDS.asReversed().forEach { db.delete(it.table, null, null) }; if (readable) db.delete("meta", "name <> 'key'", null) else { db.delete("meta", null, null); key = null }; write(db, Garage(settings = Settings(bays = -1)), garage) }
        state = garage
    }

    private fun step(work: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try { work(db); db.setTransactionSuccessful() } catch (e: Exception) { key = null; state = null; throw e } finally { db.endTransaction() }
    }

    private fun load(db: SQLiteDatabase): Garage = Store.garage({ k -> rows(db, k.table).map(k.read) }, meta(db, "settings")?.let { Store.settings(JSONObject(open(db, "settings", it))) } ?: Settings())

    private fun rows(db: SQLiteDatabase, table: String): List<JSONObject> = db.query(table, arrayOf("id", "content"), null, null, null, null, "rowid").use { c ->
        val found = ArrayList<JSONObject>(c.count)
        while (c.moveToNext()) found += JSONObject(open(db, "$table/${c.getString(0)}", c.getString(1)))
        found
    }

    private fun write(db: SQLiteDatabase, old: Garage, new: Garage) {
        if (old.settings != new.settings || meta(db, "settings") == null) put(db, "settings", seal(db, "settings", Store.write(new.settings).toString()))
        // Parents are added before their children and deleted after them, so that every connection is valid at every moment.
        Store.KINDS.forEach { add(db, it, old, new) }
        Store.KINDS.asReversed().forEach { remove(db, it, old, new) }
    }

    private fun <T> add(db: SQLiteDatabase, k: Kind<T>, old: Garage, new: Garage) {
        if (k.of(old) === k.of(new)) return
        val before = k.of(old).associateBy(k.id)
        k.of(new).forEach { item ->
            val id = k.id(item)
            if (before[id] == item) return@forEach
            val values = ContentValues().apply { put("content", seal(db, "${k.table}/$id", k.write(item).toString())); k.parent?.let { put(column(k), it(item)) } }
            if (id in before) check(db.update(k.table, values, "id = ?", arrayOf(id)) == 1) else db.insertOrThrow(k.table, null, values.apply { put("id", id) })
        }
    }
    private fun <T> remove(db: SQLiteDatabase, k: Kind<T>, old: Garage, new: Garage) {
        if (k.of(old) === k.of(new)) return
        val now = k.of(new).map(k.id).toSet()
        k.of(old).map(k.id).filter { it !in now }.forEach { db.delete(k.table, "id = ?", arrayOf(it)) }
    }

    private fun meta(db: SQLiteDatabase, name: String): String? = db.query("meta", arrayOf("value"), "name = ?", arrayOf(name), null, null, null).use { if (it.moveToFirst()) it.getString(0) else null }
    private fun put(db: SQLiteDatabase, name: String, value: String) { db.insertWithOnConflict("meta", null, ContentValues().apply { put("name", name); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE) }

    private fun key(db: SQLiteDatabase): SecretKeySpec = key ?: run {
        val text = meta(db, "key")?.let { try { unlock(it) } catch (e: Exception) { throw unreadable() } } ?: Base64.getEncoder().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes)).also { put(db, "key", lock(it)) }
        SecretKeySpec(Base64.getDecoder().decode(text), "AES").also { key = it }
    }

    /** [place] is part of the seal, so the content of one row cannot be moved to another. */
    private fun seal(db: SQLiteDatabase, place: String, text: String) = Base64.getEncoder().encodeToString(seal(key(db), place, text.toByteArray()))
    private fun open(db: SQLiteDatabase, place: String, sealed: String) = String(open(key(db), place, Base64.getDecoder().decode(sealed)))

    /** Pictures are files, sealed with the key of this database. */
    @Synchronized fun sealFile(name: String, bytes: ByteArray): ByteArray = safely { seal(key(writableDatabase), "file/$name", bytes) }
    @Synchronized fun openFile(name: String, sealed: ByteArray): ByteArray = safely { open(key(writableDatabase), "file/$name", sealed) }

    private fun unreadable() = Refused("L'archivio dell'officina non si apre su questo telefono. Ripristina una copia da Altro > Backup.", "The workshop database cannot be opened on this phone. Restore a copy under More > Backup.")

    /** Nothing is ever treated as empty because it could not be read. */
    private fun <T> safely(work: () -> T): T = try { work() } catch (e: GeneralSecurityException) { throw unreadable() } catch (e: JSONException) { throw unreadable() } catch (e: IllegalArgumentException) { throw unreadable() } catch (e: SQLiteDatabaseCorruptException) { throw unreadable()
    } catch (e: SQLiteException) { throw Refused("Il telefono non ha potuto salvare. Lo spazio è pieno?", "The phone could not save. Is the storage full?") }

    companion object {
        const val NAME = "garage.db"
        const val DEMO = "garage-demo.db"
        const val VERSION = 2
        private const val AES = "AES/GCM/NoPadding"

        /** Files that SQLite found damaged. Android would delete such a file by itself. This one waits for a backup instead. */
        val broken: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

        internal fun seal(key: SecretKeySpec, place: String, bytes: ByteArray): ByteArray {
            val iv = ByteArray(12).also(SecureRandom()::nextBytes)
            return iv + Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)); updateAAD(place.toByteArray()) }.doFinal(bytes)
        }
        internal fun open(key: SecretKeySpec, place: String, bytes: ByteArray): ByteArray {
            if (bytes.size < 28) throw GeneralSecurityException("too short")
            return Cipher.getInstance(AES).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12)); updateAAD(place.toByteArray()) }.doFinal(bytes, 12, bytes.size - 12)
        }
    }
}
