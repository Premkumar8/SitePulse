package `in`.karthik.sitepulse.work

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import `in`.karthik.sitepulse.data.Backup
import `in`.karthik.sitepulse.data.Garage
import `in`.karthik.sitepulse.data.GarageCar
import `in`.karthik.sitepulse.data.GarageClient
import `in`.karthik.sitepulse.data.GarageDb
import `in`.karthik.sitepulse.data.GarageRefused
import `in`.karthik.sitepulse.data.GarageVisit
import `in`.karthik.sitepulse.data.GarageWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Android's real SQLite. The keystore is replaced by turning the text around, because it exists only on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GarageDbTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.parse("2027-01-01")
    private fun db(name: String = "test.db", unlock: (String) -> String = { it.reversed() }) = GarageDb(context, name, { it.reversed() }, unlock)
    private fun Garage.sample() = saveCar(GarageClient("c1", "Anna Prova", "+393330000001", true), GarageCar("a1", "", "AB123CD", "Panda", serviceDue = "2027-01-10"), today)
        .saveCar(GarageClient("c1", "Anna Prova", "+393330000001", true), GarageCar("a2", "", "EF456GH"), today)
        .book(GarageVisit("v1", "a1", GarageWork.SERVICE, "2027-01-04T10:00"), today.atTime(8, 0))

    @Test
    fun everythingIsThere_afterClosingTheApp_andNothingIsReadable() {
        val saved = db().use { it.change { g -> g.sample() } }
        assertEquals(saved, db().use { it.read() })
        val done = db().use { it.change { g -> g.finish("v1", "99,50", 60_000, "Oil", "2028-01-04", today) } }
        assertEquals(done, db().use { it.read() }); assertEquals(9_950, done.income())
        val file = context.getDatabasePath("test.db"); val bytes = listOf(file, java.io.File(file.path + "-wal")).filter { it.exists() }.joinToString("") { it.readText(Charsets.ISO_8859_1) }
        assertTrue(bytes.length > 4_000); listOf("Anna", "AB123CD", "39333", "Panda", "9950").forEach { assertFalse(it, it in bytes) }
    }

    @Test
    fun refusedOrInterruptedChanges_leaveNothingBehind() {
        db().use { d ->
            val before = d.change { it.sample() }
            assertThrows(GarageRefused::class.java) { d.change { it.deleteCar("a2").finish("v1", "abc", null, "", "", today) } }
            assertEquals(before, d.read())
            // A wrong connection is refused by SQLite itself, and the good part of the same change is undone.
            assertThrows(GarageRefused::class.java) { d.change { it.copy(clients = it.clients + GarageClient("c9", "Lost"), cars = it.cars + GarageCar("a9", "nobody", "XX")) } }
            assertEquals(before, d.read())
            assertThrows(SQLiteConstraintException::class.java) { d.writableDatabase.execSQL("INSERT INTO visits VALUES ('x', 'nobody', '')") }
        }
    }

    @Test
    fun deleting_removesTheRows() = db().use { d ->
        d.change { it.sample() }; d.change { it.deleteCar("a1") }
        fun count(t: String) = d.readableDatabase.rawQuery("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getInt(0) }
        assertEquals(listOf(1, 1, 0), listOf("clients", "cars", "visits").map(::count))
        d.change { it.deleteCar("a2") }; assertEquals(0, count("clients"))
    }

    @Test
    fun withoutTheKey_itRefuses_andABackupStillWorks() {
        val saved = db().use { it.change { g -> g.sample() } }
        db(unlock = { error("no key") }).use { d ->
            assertThrows(GarageRefused::class.java) { d.read() }; assertThrows(GarageRefused::class.java) { d.change { Garage() } }
        }
        assertEquals("nothing was lost", saved, db().use { it.read() })
        val file = Backup.create(mapOf(Backup.GARAGE to mapOf("data" to saved.json().toString())), "longpassword", 1)
        assertFalse("Anna" in file)
        var broken = true
        db(unlock = { if (broken) error("no key") else it.reversed() }).use { d ->
            d.replace(Garage.read(Backup.read(file, "longpassword").getValue(Backup.GARAGE).getValue("data"))); broken = false
            assertEquals(saved, d.read())
        }
        assertThrows(Backup.Unreadable::class.java) { Backup.read(Backup.create(mapOf(Backup.GARAGE to mapOf("data" to "{}")), "", 1), "") }
    }

    @Test
    fun damagedFile_isNotDeletedByAndroid() {
        val path = context.getDatabasePath("bad.db").apply { parentFile!!.mkdirs(); writeText("this is not a database ".repeat(300)) }
        db("bad.db").use { assertThrows(GarageRefused::class.java) { it.read() } }
        assertTrue(path.length() > 6_000); assertTrue(path.readText().startsWith("this is not"))
    }

    @Test
    fun listOfBuild86_movesOnce() {
        val prefs = context.getSharedPreferences("officina_v1", 0)
        val row = """{"id":"1","name":"Old","car":"Punto ZZ111YY","phone":"+390000000","inspection":true,"consent":true,"due":"2027-02-01","contacted":false,"booking":"","paid":0,"finished":""}"""
        prefs.edit().putBoolean("it", false).putString("jobs", "[$row]").commit()
        db().use { d ->
            assertThrows(GarageRefused::class.java) { GarageVault.moveOldList(context, d) { error("no key") } }; assertTrue(prefs.contains("jobs"))
            GarageVault.moveOldList(context, d) { it }; GarageVault.moveOldList(context, d) { it }
            assertEquals(listOf("ZZ111YY"), d.read().cars.map { it.plate }); assertEquals("Old", d.read().clients.single().name)
        }
        assertFalse(prefs.contains("jobs")); assertTrue("the language stays", prefs.contains("it"))
    }

    /** A customer list of several years must open quickly. */
    @Test
    fun manyCars_openFast() = db().use { d ->
        val big = Garage((1..1_500).map { GarageClient("c$it", "Name $it") }, (1..1_500).map { GarageCar("a$it", "c$it", "P$it") }, (1..3_000).map { GarageVisit("v$it", "a${it % 1_500 + 1}", GarageWork.REPAIR, "2026-01-01T10:00", doneOn = "2026-01-01", status = `in`.karthik.sitepulse.data.VisitStatus.DONE) })
        d.change { big }; val start = System.nanoTime(); assertEquals(big, d.read())
        val ms = (System.nanoTime() - start) / 1_000_000; println("1500 cars and 3000 jobs opened in $ms ms"); assertTrue("$ms ms", ms < 3_000)
    }
}
