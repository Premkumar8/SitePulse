package `in`.karthik.sitepulse.officina

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import `in`.karthik.sitepulse.data.Backup
import `in`.karthik.sitepulse.officina.ui.Scan
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.Base64
import javax.crypto.spec.SecretKeySpec

/** Android's real SQLite and drawing code. The keystore is replaced by turning the text around, because it exists only on a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PhoneTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = LocalDate.parse("2027-01-04").atTime(8, 0); private val today = now.toLocalDate()
    private fun db(name: String = "test.db", unlock: (String) -> String = { it.reversed() }) = GarageDb(context, name, { it.reversed() }, unlock)
    private val demo = Demo.build(now)

    @Test fun everythingIsThere_afterClosing_andNothingIsReadable() {
        db().use { it.replace(demo) }; assertEquals(demo, db().use { it.read() })
        val job = demo.jobs.first { it.stage == Stage.REPAIRING }; val done = db().use { it.change { g -> g.finish(job.id, null, Due("2028-01-05"), now) } }
        assertEquals(done, db().use { it.read() }); assertEquals(Stage.READY, done.job(job.id).stage)
        val bytes = context.getDatabasePath("test.db").readText(Charsets.ISO_8859_1)
        assertTrue(bytes.length > 50_000); listOf("Bianchi", "Panda", "39000", "Levante", "Affitto", "PRO-", demo.cars[0].plate).forEach { assertFalse(it, it in bytes) }
    }

    @Test fun refusedOrWrongChanges_leaveNothingBehind() {
        db().use { d -> d.replace(demo)
            assertThrows(Refused::class.java) { d.change { it.saveSupplier(Supplier("x", "X")).pay(demo.jobs[0].id, 1, Method.CASH, today) } }; assertEquals(demo, d.read())
            // A wrong connection is refused by SQLite itself, and the good part of the same change is undone.
            assertThrows(Refused::class.java) { d.change { it.copy(clients = it.clients + Client("c99", "Lost"), cars = it.cars + Car("a99", "nobody", "XX")) } }; assertEquals(demo, d.read())
            assertThrows(SQLiteConstraintException::class.java) { d.writableDatabase.execSQL("DELETE FROM visits WHERE id = '${demo.payments[0].jobId}'") }
        }
    }

    @Test fun withoutTheKey_itRefuses_andARestoreStillWorks() {
        db().use { it.replace(demo) }
        db(unlock = { error("no key") }).use { d -> assertThrows(Refused::class.java) { d.read() }; assertThrows(Refused::class.java) { d.change { Garage() } } }
        assertEquals("nothing was lost", demo, db().use { it.read() })
        db(unlock = { error("no key") }).use { d -> d.replace(demo) }; assertEquals(demo, db().use { it.read() })
    }

    @Test fun damagedFile_isNotDeletedByAndroid() {
        val path = context.getDatabasePath("bad.db").apply { parentFile!!.mkdirs(); writeText("this is not a database ".repeat(300)) }
        db("bad.db").use { assertThrows(Refused::class.java) { it.read() } }; assertTrue(path.readText().startsWith("this is not"))
    }

    /** The file is made exactly as build 87 made it: tables, seal and contents. */
    private fun build87(name: String) {
        val key = ByteArray(32) { it.toByte() }; val secret = SecretKeySpec(key, "AES"); val path = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE meta (name TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)"); db.execSQL("CREATE TABLE clients (id TEXT PRIMARY KEY NOT NULL, content TEXT NOT NULL)"); db.execSQL("CREATE TABLE cars (id TEXT PRIMARY KEY NOT NULL, client TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE, content TEXT NOT NULL)")
            db.execSQL("CREATE TABLE visits (id TEXT PRIMARY KEY NOT NULL, car TEXT NOT NULL REFERENCES cars(id) ON DELETE CASCADE, content TEXT NOT NULL)"); db.execSQL("CREATE INDEX cars_client ON cars(client)"); db.execSQL("CREATE INDEX visits_car ON visits(car)")
            fun meta(n: String, v: String) = db.insertOrThrow("meta", null, ContentValues().apply { put("name", n); put("value", v) })
            fun row(t: String, id: String, parent: Pair<String, String>?, json: String) = db.insertOrThrow(t, null, ContentValues().apply { put("id", id); parent?.let { put(it.first, it.second) }; put("content", Base64.getEncoder().encodeToString(GarageDb.seal(secret, "$t/$id", json.toByteArray()))) })
            meta("key", Base64.getEncoder().encodeToString(key).reversed()); meta("bays", "2")
            row("clients", "c", null, """{"id":"c","name":"Mario Vero","phone":"+390000000002","consent":true,"consentOn":"2027-01-01","note":""}""")
            row("cars", "a", "client" to "c", """{"id":"a","client":"c","plate":"AB123CD","model":"Fiat Panda","km":61000,"inspectionDue":"2027-01-21","serviceDue":"2028-01-01","inspectionTold":"","serviceTold":""}""")
            row("visits", "v1", "car" to "a", """{"id":"v1","car":"a","work":"SERVICE","starts":"2027-01-02T10:00","minutes":60,"note":"Olio","status":"DONE","km":61000,"paid":9950,"doneOn":"2027-01-01"}""")
            row("visits", "v2", "car" to "a", """{"id":"v2","car":"a","work":"REPAIR","starts":"2027-01-08T11:00","minutes":45,"note":"Luce","status":"BOOKED","km":0,"paid":0,"doneOn":""}""")
            db.version = 1
        }
    }

    @Test fun databaseOfBuild87_isUpgraded_andKept() {
        build87("old.db")
        db("old.db", unlock = { error("no key") }).use { assertThrows(Refused::class.java) { it.read() } }
        val g = db("old.db").use { it.read() }
        assertEquals("Mario Vero", g.clients.single().name); assertEquals(2, g.settings.bays); assertEquals(listOf(Stage.PAID, Stage.BOOKED), g.jobs.map { it.stage }); assertEquals(9_950, g.income("2027")); assertEquals("2027-01-21", g.car("a").due(Work.INSPECTION).date)
        assertEquals("the second opening changes nothing", g, db("old.db").use { it.read() })
        val copy = File(context.getDatabasePath("old.db").path + ".v1"); assertTrue(copy.exists()); SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { assertEquals(1, it.version) }
        // The upgraded database works: a job goes on to the end.
        db("old.db").use { d -> assertEquals(Stage.READY, d.change { it.move("v2", Stage.ARRIVED, now).finish("v2", 62_000, Due(), now) }.job("v2").stage) }
    }

    @Test fun listOfBuild86_movesOnce() {
        val prefs = context.getSharedPreferences("officina_v1", 0)
        prefs.edit().putBoolean("it", false).putString("jobs", """[{"id":"1","name":"Old","car":"Punto ZZ111YY","phone":"+390000000","inspection":true,"consent":true,"due":"2027-02-01","contacted":false,"booking":"","paid":0,"finished":""}]""").commit()
        db().use { d -> assertThrows(Refused::class.java) { Workshop.moveOldList(context, d) { error("no key") } }; assertTrue(prefs.contains("jobs")); repeat(2) { Workshop.moveOldList(context, d) { it } }; assertEquals(listOf("ZZ111YY"), d.read().cars.map { it.plate }) }
        assertFalse(prefs.contains("jobs")); assertTrue("the language stays", prefs.contains("it"))
    }

    @Test fun completeBackup_carriesPictures_andNoticesEveryChange() {
        db().use { d ->
            val p = Pictures(File(context.filesDir, "pics"), d); val photo = ByteArray(50_000) { (it * 7).toByte() }; val name = p.put(photo); assertArrayEquals(photo, p.get(name)); assertFalse(File(context.filesDir, "pics/$name").readBytes().contentEquals(photo))
            val g = d.change { demo.saveCar(demo.cars[0].copy(photos = listOf(name)), today) }; val out = ByteArrayOutputStream(); Pack.write(out, "longpassword", g, 1, p::get); val file = out.toByteArray()
            assertFalse("Bianchi" in String(file, Charsets.ISO_8859_1)); val found = mutableMapOf<String, ByteArray>(); assertEquals(g, Pack.read(ByteArrayInputStream(file), "longpassword") { n, b -> found[n] = b }); assertArrayEquals(photo, found.getValue(name))
            fun refused(part: String, bytes: ByteArray, password: String = "longpassword") = assertThrows(Refused::class.java) { Pack.read(ByteArrayInputStream(bytes), password) }.let { assertTrue(it.en, part in it.en) }
            refused("password is wrong", file, "otherpassword"); refused("not a workshop backup", "hello".toByteArray()); refused("damaged", file.copyOf(file.size * 2 / 3)); refused("damaged", file.clone().also { it[file.size / 2] = (it[file.size / 2] + 1).toByte() })
            assertThrows(Refused::class.java) { Pack.write(ByteArrayOutputStream(), "short", g, 1) { null } }
            p.clean(emptySet(), System.currentTimeMillis() + 200_000_000); assertNull(p.get(name))
        }
    }

    @Test fun sitePulseBackup_containsTheWorkshop() {
        val file = Backup.create(mapOf(Backup.GARAGE to mapOf("data" to Store.json(demo).toString())), "longpassword", 1); assertFalse("Bianchi" in file)
        assertEquals(demo, Store.read(Backup.read(file, "longpassword").getValue(Backup.GARAGE).getValue("data"))); assertThrows(Backup.Unreadable::class.java) { Backup.read(Backup.create(mapOf(Backup.GARAGE to mapOf("data" to "{}")), "", 1), "") }
        // A backup of build 87 is still good.
        val old = """{"bays":1,"clients":[{"id":"c","name":"M","phone":"","consent":false,"consentOn":"","note":""}],"cars":[{"id":"a","client":"c","plate":"AB","model":"","km":0,"inspectionDue":"","serviceDue":"","inspectionTold":"","serviceTold":""}],"visits":[]}"""
        assertEquals("M", Store.read(Backup.read(Backup.create(mapOf(Backup.GARAGE to mapOf("data" to old)), "", 1), "").getValue(Backup.GARAGE).getValue("data")).clients.single().name)
    }

    @Test fun papers_areDrawn_withTheRightWords() {
        val folder = File("build/creative").apply { mkdirs() }; val g = demo; val papers = Papers(g, 0xFF0B57A4.toInt(), null)
        fun look(name: String, draw: ((Int) -> android.graphics.Canvas) -> Unit) { val pages = Papers.images(1.5f, draw); assertTrue(name, pages.size in 1..3); val b = pages[0]; val dark = (0 until b.width step 3).sumOf { x -> (0 until b.height step 3).count { y -> b.getPixel(x, y) and 0xFF < 120 } }; assertTrue("$name $dark", dark > 500); File(folder, "officina-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        look("quote") { papers.doc(g.docs.first { it.id == "q2" }, it) }; look("proforma") { papers.doc(g.docs.last { it.kind == DocKind.INVOICE && g.left(it) > g.paidSum(it.jobId) }, it) }; look("job") { papers.jobCard(g.jobs.first { it.stage == Stage.REPAIRING }, it) }; look("receipt") { papers.receipt(g.payments.last(), it) }; look("report") { papers.report("2026", "2026", it) }; look("order") { papers.order(g.orders[0], it) }
        val long = g.quote("long", "a0", (1..80).map { Line("Riga $it", price = 10_000) }, 0, "", today); assertTrue(Papers.images(.5f) { Papers(long, 0, null).doc(long.doc("long"), it) }.size in 3..5)
    }

    @Test fun barcodes_areRead() {
        val m = com.google.zxing.MultiFormatWriter().encode("8000000000017", com.google.zxing.BarcodeFormat.EAN_13, 500, 200); val b = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        for (x in 0 until m.width) for (y in 0 until m.height) if (m[x, y]) b.setPixel(x + 50, y + 50, 0xFF000000.toInt()); assertEquals("8000000000017", Scan.barcode(b)); assertNull(Scan.barcode(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)))
    }

    @Test fun reminderText_namesNobody() {
        val t = Reminders.text(demo.notices(now), true); assertTrue(t, "appuntament" in t && "scadenz" in t && "pagament" in t); demo.clients.forEach { assertFalse(it.name in t) }; assertEquals("1 appointment today", Reminders.text(listOf("j|2027-01-04T10:00"), false)); assertEquals("1 reminder to send, 2 parts to reorder", Reminders.text(listOf("remind|j|2027-01-04T10:00", "low|1", "low|2"), false)); assertEquals("1 due date", Reminders.text(listOf("a|SERVICE|2027-01-04/0"), false))
    }

    @Test fun largeWorkshop_opensFast() = db().use { d ->
        val big = Garage((1..2_000).map { Client("c$it", "Name $it") }, (1..2_500).map { Car("a$it", "c${it % 2_000 + 1}", "P$it") }, (1..8_000).map { Job("v$it", "a${it % 2_500 + 1}", Work.REPAIR, "2026-01-01T10:00", stage = Stage.PAID, readyOn = "2026-01-01", lines = listOf(Line("x", price = 1_000_000))) }, (1..8_000).map { Payment("p$it", "v$it", 12_200, Method.CASH, "2026-01-01") })
        d.replace(big); d.close(); val start = System.nanoTime(); val g = db().use { it.read() }; val ms = (System.nanoTime() - start) / 1_000_000; assertEquals(big, g); println("2000 customers and 8000 jobs opened in $ms ms"); assertTrue("$ms ms", ms < 6_000)
        val t = System.nanoTime(); Retention.ideas(g, now); g.unpaid(); g.find("Name 77"); val m2 = (System.nanoTime() - t) / 1_000_000; println("ideas, unpaid and search in $m2 ms"); assertTrue("$m2 ms", m2 < 2_500)
    }

    /** What makes a separate app possible later: the workshop uses almost nothing of Site Pulse. */
    @Test fun workshop_standsOnItsOwn() {
        val folder = File("src/main/java/in/karthik/sitepulse/officina"); val files = folder.walk().filter { it.extension == "kt" }.toList(); assertTrue(files.size > 10)
        val used = files.flatMap { it.readLines() }.filter { it.startsWith("import `in`.karthik.sitepulse") && !it.startsWith("import `in`.karthik.sitepulse.officina") }.toSet()
        assertEquals(setOf("import `in`.karthik.sitepulse.data.VaultCrypto", "import `in`.karthik.sitepulse.R"), used)
    }
}
