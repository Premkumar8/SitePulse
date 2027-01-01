package `in`.karthik.sitepulse.officina

import android.content.Context
import `in`.karthik.sitepulse.data.VaultCrypto
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Encrypted pictures: photos, signatures and the logo. */
class Pictures(private val folder: File, private val db: GarageDb) {
    private fun file(name: String): File { require(Regex("[A-Za-z0-9-]{1,80}").matches(name)); return File(folder, name) }
    fun put(bytes: ByteArray, name: String = Texts.id()): String {
        if (names().sumOf { file(it).length() } + bytes.size > MOST) no("Le foto occupano già 400 MB. Elimina quelle vecchie.", "The photos already take 400 MB. Delete old ones.")
        folder.mkdirs()
        // Written beside first, so an interruption never leaves half a file.
        val new = File(folder, "$name.new")
        try { new.writeBytes(db.sealFile(name, bytes)) } catch (e: IOException) { no("La foto non è stata salvata. Lo spazio è pieno?", "The photo was not saved. Is the storage full?") }
        if (!new.renameTo(file(name))) no("La foto non è stata salvata.", "The photo was not saved.")
        return name
    }
    fun get(name: String): ByteArray? = if (name.isEmpty()) null else file(name).takeIf { it.isFile }?.let { try { db.openFile(name, it.readBytes()) } catch (e: Refused) { null } }
    fun names(): List<String> = folder.listFiles()?.map { it.name }?.filter { Regex("[A-Za-z0-9-]{1,80}").matches(it) }?.sorted().orEmpty()
    /** Pictures that nothing refers to. Young ones stay, because a form may still be open. */
    fun clean(used: Set<String>, now: Long) = names().filter { it !in used && now - file(it).lastModified() > 86_400_000L }.forEach { file(it).delete() }
    fun clear() { folder.deleteRecursively() }
    companion object { const val MOST = 400_000_000L }
}

fun Garage.pictures(): Set<String> = (clients.map { it.photo } + cars.flatMap { it.photos } + jobs.flatMap { it.before + it.after + it.signature } + settings.logo).filter { it.isNotEmpty() }.toSet()

/** The one workshop of this phone, and beside it the demo with its own database and folder. */
object Workshop {
    private val open = mutableMapOf<Boolean, GarageDb>()
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("officina_v1", Context.MODE_PRIVATE)
    private fun file(demo: Boolean) = if (demo) GarageDb.DEMO else GarageDb.NAME

    fun italian(c: Context) = prefs(c).getBoolean("it", true)
    fun setItalian(c: Context, yes: Boolean) = prefs(c).edit().putBoolean("it", yes).apply()
    /** "auto", "light" or "dark". */
    fun look(c: Context) = prefs(c).getString("look", "auto") ?: "auto"
    fun setLook(c: Context, look: String) = prefs(c).edit().putString("look", look).apply()
    fun locked(c: Context) = prefs(c).getBoolean("lock", false)
    fun setLocked(c: Context, yes: Boolean) = prefs(c).edit().putBoolean("lock", yes).apply()
    fun demo(c: Context) = prefs(c).getBoolean("demo", false)
    fun setDemo(c: Context, yes: Boolean) { prefs(c).edit().putBoolean("demo", yes).commit() }
    fun backedUp(c: Context): Long = prefs(c).getLong("backup", 0)
    fun setBackedUp(c: Context, at: Long) = prefs(c).edit().putLong("backup", at).apply()

    /** Whether this phone ever had workshop data. Opens nothing. */
    fun used(c: Context) = prefs(c).contains("jobs") || c.applicationContext.getDatabasePath(GarageDb.NAME).exists()
    /** Whether a backup contains customers. If that cannot be found out, it is treated as if it did. */
    fun filled(c: Context) = used(c) && runCatching { db(c, false).read().clients.isNotEmpty() }.getOrDefault(true)

    fun db(c: Context, demo: Boolean): GarageDb = synchronized(this) { open[demo] ?: GarageDb(c, file(demo), VaultCrypto::encrypt, VaultCrypto::decrypt).also { if (!demo) moveOldList(c, it); open[demo] = it } }
    fun pictures(c: Context, demo: Boolean) = Pictures(File(c.applicationContext.filesDir, if (demo) "garage-demo" else "garage"), db(c, demo))

    /** Build 86 kept one encrypted list. It is deleted only after the database has everything. */
    fun moveOldList(c: Context, db: GarageDb, decrypt: (String) -> String = VaultCrypto::decrypt) {
        val old = prefs(c).getString("jobs", null) ?: return
        val garage = try { Store.fromBuild86(decrypt(old)) } catch (e: Exception) { no("Le voci della versione precedente non si aprono. Non è stato cancellato nulla.", "The entries of the earlier version cannot be opened. Nothing was deleted.") }
        db.change { if (it.cars.isEmpty()) garage.copy(settings = it.settings) else it }
        prefs(c).edit().remove("jobs").commit()
    }

    /** Builds the demo again from nothing. The real workshop is never opened for this. */
    fun resetDemo(c: Context, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Garage = synchronized(this) { val db = db(c, true); pictures(c, true).clear(); Demo.build(now).also(db::replace) }

    /** For the backup of Site Pulse: everything except the pictures. */
    fun dump(c: Context): Map<String, String> = if (!used(c)) emptyMap() else mapOf("data" to Store.json(db(c, false).read()).toString())

    fun restore(c: Context, garage: Garage) = synchronized(this) {
        if (GarageDb.broken.remove(GarageDb.NAME)) { open.remove(false)?.close(); val f = c.applicationContext.getDatabasePath(GarageDb.NAME); f.renameTo(File(f.path + ".damaged")) }
        val db = open[false] ?: GarageDb(c, GarageDb.NAME, VaultCrypto::encrypt, VaultCrypto::decrypt)
        db.replace(garage.copy(settings = garage.settings.copy(demo = false)))
        open[false] = db
        prefs(c).edit().remove("jobs").remove("noticed").commit()
    }

    // ---- copies that the phone makes by itself ----

    private fun safe(c: Context) = File(c.applicationContext.filesDir, "garage-safe")
    /** One encrypted copy for each day with changes, the newest five. They help if the database file is ever damaged, not if the phone is lost. */
    fun snapshot(c: Context, today: LocalDate, lock: (String) -> String = VaultCrypto::encrypt) {
        val g = db(c, false).read(); if (g.clients.isEmpty()) return
        val folder = safe(c).apply { mkdirs() }; val file = File(folder, "$today")
        val mark = "${Store.json(g).toString().hashCode()}"
        if (prefs(c).getString("snapshot", null) == mark) return
        val new = File(folder, "new"); new.writeText(lock(Store.json(g).toString())); if (new.renameTo(file)) prefs(c).edit().putString("snapshot", mark).apply()
        snapshots(c).drop(5).forEach { File(folder, it).delete() }
    }
    fun snapshots(c: Context): List<String> = safe(c).list()?.filter { Texts.date(it) != null }?.sortedDescending().orEmpty()
    fun openSnapshot(c: Context, day: String, unlock: (String) -> String = VaultCrypto::decrypt): Garage { require(Texts.date(day) != null); return Store.read(try { unlock(File(safe(c), day).readText()) } catch (e: Exception) { Store.damaged() }) }

    fun noticed(c: Context): Set<String> = prefs(c).getStringSet("noticed", emptySet()).orEmpty()
    fun setNoticed(c: Context, keys: Set<String>) = prefs(c).edit().putStringSet("noticed", keys).apply()
}

/** One file with the whole workshop and its pictures, protected by a password. Each picture is sealed by itself, so even a large workshop needs little memory. */
object Pack {
    private const val FORMAT = "officina-backup"
    private const val ROUNDS = 210_000
    const val PASSWORD = 8

    private fun key(password: String, salt: ByteArray, rounds: Int) = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded, "AES")

    fun write(out: OutputStream, password: String, g: Garage, now: Long, picture: (String) -> ByteArray?) {
        if (password.length < PASSWORD) no("La password deve avere almeno 8 caratteri.", "The password needs at least 8 characters.")
        val salt = ByteArray(16).also(SecureRandom()::nextBytes); val key = key(password, salt, ROUNDS)
        val names = g.pictures().filter { picture(it) != null }
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            entry("officina.json", JSONObject().put("format", FORMAT).put("version", 1).put("createdAt", now).put("salt", Base64.getEncoder().encodeToString(salt)).put("rounds", ROUNDS).toString().toByteArray())
            entry("data", GarageDb.seal(key, "data", JSONObject().put("garage", Store.json(g)).put("pictures", JSONArray(names)).toString().toByteArray()))
            names.forEach { n -> picture(n)?.let { entry("p/$n", GarageDb.seal(key, "p/$n", it)) } }
        }
    }

    /** Opens everything, and gives each picture to [picture]. Refuses a file in which anything is missing or changed. */
    fun read(input: InputStream, password: String, picture: (String, ByteArray) -> Unit = { _, _ -> }): Garage {
        try {
            ZipInputStream(input).use { zip ->
                if (zip.nextEntry?.name != "officina.json") other()
                val head = JSONObject(String(zip.readBytes()))
                if (head.optString("format") != FORMAT) other()
                if (head.getInt("version") > 1) no("Questo backup viene da una versione più recente. Aggiorna prima l'app.", "This backup comes from a newer version. Update the app first.")
                val key = key(password, Base64.getDecoder().decode(head.getString("salt")), head.getInt("rounds").also { if (it !in 1..5_000_000) damaged() })
                if (zip.nextEntry?.name != "data") damaged()
                val data = JSONObject(String(try { GarageDb.open(key, "data", zip.readBytes()) } catch (e: GeneralSecurityException) { no("La password è sbagliata, oppure il file è danneggiato.", "The password is wrong, or the file is damaged.") }))
                val g = Store.read(data.getJSONObject("garage").toString()); val missing = data.texts("pictures").toMutableSet()
                while (true) { val e = zip.nextEntry ?: break; val n = e.name.removePrefix("p/"); if (!missing.remove(n)) damaged(); picture(n, GarageDb.open(key, e.name, zip.readBytes())) }
                if (missing.isNotEmpty()) damaged()
                return g
            }
        } catch (e: JSONException) { damaged() } catch (e: GeneralSecurityException) { damaged() } catch (e: ZipException) { damaged() } catch (e: java.io.EOFException) { damaged() } catch (e: IllegalArgumentException) { damaged() }
    }
    private fun other(): Nothing = no("Questo non è un backup dell'officina.", "This is not a workshop backup.")
    private fun damaged(): Nothing = no("Il file del backup è danneggiato.", "The backup file is damaged.")
}
