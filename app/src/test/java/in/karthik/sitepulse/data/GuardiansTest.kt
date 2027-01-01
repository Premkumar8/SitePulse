package `in`.karthik.sitepulse.data

import `in`.karthik.sitepulse.data.FakeProbe.Companion.page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardiansTest {
    private val day = 86_400_000L
    private val renewals = RenewalStore(MemoryStore())

    @Test
    fun registeredDomain_isFound_andHostingAddressesAreSkipped() {
        assertEquals("amuthasurabirestaurant.in", DomainNames.registered("https://www.amuthasurabirestaurant.in/menu"))
        assertEquals("shop.co.in", DomainNames.registered("https://app.shop.co.in/"))
        SiteStore.DEFAULT_SITES.filter { "vercel.app" in it.url || "onrender.com" in it.url }.forEach { assertNull(it.url, DomainNames.registered(it.url)) }
    }

    private fun registry(answer: ProbeResponse) = RdapClient(object : Probe {
        override fun get(url: String) = if ("iana" in url) page("""{"services":[[["com","net"],["https://a.example/"]],[["in"],["http://old.example/","https://rdap.example/rdap/"]]]}""")
        else answer.also { assertEquals("https://rdap.example/rdap/domain/shop.in", url) }
        override fun resolve(host: String) = 1
        override fun online() = true
    })

    @Test
    fun registryAnswers_areRead_andProblemsExplained() {
        val ok = registry(page("""{"events":[{"eventAction":"registration","eventDate":"2026-01-01T00:00:00Z"},{"eventAction":"expiration","eventDate":"2027-01-01T00:00:00Z"}]}"""))
        assertEquals(1_798_761_600_000, ok.expiry("shop.in"))
        assertEquals(1_798_761_600_000, RdapClient.parse("""{"events":[{"eventAction":"expiration","eventDate":"2027-01-01T05:30:00+05:30"}]}"""))
        fun problem(client: RdapClient, domain: String = "shop.in") = runCatching { client.expiry(domain) }.exceptionOrNull()!!.message!!
        assertTrue("does not know" in problem(registry(page("", 404))))
        assertTrue("does not publish" in problem(registry(page("{}"))))
        assertTrue("no public lookup" in problem(registry(page("{}")), "shop.zz"))
    }

    @Test
    fun registryIsAskedOnceADay_andAFailureKeepsTheKnownDate() {
        var calls = 0
        fun ask(now: Long, answer: () -> Long) = renewals.refresh("a.in", now, { calls++; answer() })
        assertEquals(500L, ask(day) { 500 }.expiresAt)
        ask(day + 1000) { 600 }
        assertEquals(1, calls)
        val failed = ask(3 * day) { throw BackendException("offline") }
        assertEquals(500L, failed.expiresAt)
        assertEquals("offline", failed.problem)
    }

    @Test
    fun manualDate_survivesAFailedLookup() {
        renewals.setManual("a.in", 900, 0)
        assertTrue(renewals.refresh("a.in", 2 * day, { throw BackendException("x") }).manual)
        assertEquals(900L, renewals.record("a.in")!!.expiresAt)
    }

    @Test
    fun reminders_comeOncePerStep_andStartAgainAfterRenewal() {
        val end = 100 * day
        fun at(daysLeft: Int, kind: String = RenewalStore.DOMAIN, expiry: Long = end) = renewals.remind("a.in", kind, expiry, end - daysLeft * day)
        assertNull(at(31))
        assertEquals(30L, at(30)!!.days)
        assertNull(at(20))
        assertNotNull(at(14)); assertNotNull(at(7)); assertNull(at(5)); assertNotNull(at(3)); assertNotNull(at(1))
        assertNull(at(1, expiry = end + 365 * day))
        assertNull("certificates renew themselves at 30 days", at(30, RenewalStore.CERTIFICATE))
        assertNotNull(at(14, RenewalStore.CERTIFICATE))
    }

    private fun speed(load: Long, at: Long = 0) = SpeedResult(at, 200, 900, 1500, 0.02, load, 30, 900_000, emptyList())

    @Test
    fun speedResult_isRated_withConcreteAdvice() {
        val r = SpeedResult.parse("""{"fcp":2000,"lcp":5000,"cls":0.3,"ttfb":300,"load":6000,"requests":40,"bytes":2500000,"images":[{"n":"hero.png","b":1800000},{"n":"s.png","b":9000}]}""", 1)!!
        assertEquals(listOf(Rating.POOR, Rating.MEDIUM, Rating.GOOD, Rating.POOR), r.ratings().map { it.third })
        assertEquals(1, r.heavyImages.size)
        assertTrue("hero.png (1.8 MB)" in r.advice()[0])
        assertNull(SpeedResult.parse("""{"load":0}""", 1))
        assertNull(SpeedResult.parse("null", 1))
        assertNull("not measured is not zero", SpeedResult.parse("""{"fcp":0,"lcp":0,"cls":0,"ttfb":1,"load":5,"requests":1,"bytes":1,"images":[]}""", 1)!!.lcpMs)
    }

    @Test
    fun speedComparison_needsHistory_andIgnoresSmallChanges() {
        val store = SpeedStore(MemoryStore())
        listOf(1000L, 1100, 1050).forEach { store.add("u", speed(it)); assertNull(store.comparison("u")) }
        store.add("u", speed(1200))
        assertEquals("About as fast as usual.", store.comparison("u"))
        store.add("u", speed(4000))
        assertTrue(store.comparison("u")!!.startsWith("Slower than usual: 4.0 s instead of 1.1 s"))
        repeat(30) { store.add("u", speed(1, it.toLong())) }
        assertEquals(SpeedStore.MAX, store.history("u").size)
    }

    private fun sales() = MemoryStore().also { SalesStore(it).saveLead(Lead("1", "Kumar", phone = "+91 1"), 5) }.map.toMap()

    @Test
    fun backup_restoresLeads_withAndWithoutPassword() {
        val data = mapOf("sales" to sales(), "sitepulse" to mapOf("interval_minutes" to "30"))
        listOf("", "பாஸ்வேர்டு 123").forEach { password ->
            val file = Backup.create(data, password, 1)
            assertEquals(password.isNotEmpty(), Backup.needsPassword(file))
            assertEquals(password.isEmpty(), "Kumar" in file)
            assertEquals(data, Backup.read(file, password))
        }
        assertFalse(Backup.create(data, "x", 1) == Backup.create(data, "x", 1))
    }

    @Test
    fun badBackups_areRefused() {
        fun message(text: String, password: String = "") = (runCatching { Backup.read(text, password) }.exceptionOrNull() as Backup.Unreadable).message!!
        val good = Backup.create(mapOf("sales" to sales()), "right", 1)
        assertTrue("password is wrong" in message(good, "wrong"))
        assertTrue("not a Site Pulse backup" in message("hello"))
        assertTrue("not a Site Pulse backup" in message("{}"))
        assertTrue("newer version" in message("""{"format":"site-pulse-backup","version":2}"""))
        assertTrue("damaged" in message(Backup.create(mapOf("sales" to mapOf("leads" to "[{broken")), "", 1)))
        assertTrue("damaged" in message(Backup.create(mapOf("sales" to mapOf("leads" to """[{"id":"1"}]""")), "", 1)))
    }

    @Test
    fun ideas_becomeProducts_withoutFeatureClaims() {
        assertEquals(Ideas.ALL.size, Ideas.ALL.map { Ideas.product(it).id }.toSet().size)
        assertTrue(Ideas.ALL.all { Ideas.product(it).features.isEmpty() && it.firstSteps.size == 3 })
    }
}
