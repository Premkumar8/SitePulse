package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsTest {
    private val now = 1_800_000_000_000L

    @Test
    fun security_findsPublishedPasswordsAndKeys_withoutRepeatingThem() {
        val html = "<script>const users=[{name:'a', password:'Marble#77'}]; const k='ghp_${"a".repeat(36)}'</script>"
        val found = SecurityCheck.judge(emptyMap(), emptyList(), html)
        assertEquals(2, found.count { it.serious })
        assertFalse(found.any { "Marble#77" in it.title + it.advice || "ghp_" in it.title + it.advice })
        val form = "<input type=\"password\" placeholder=\"Password\"><label>Password: </label><script>t={password:'Enter your password'}</script>"
        assertEquals(0, SecurityCheck.judge(emptyMap(), emptyList(), form).count { it.serious })
    }

    @Test
    fun security_judgesHeadersAndCookies() {
        val good = mapOf("strict-transport-security" to "max-age=63072000", "content-security-policy" to "default-src 'self'; frame-ancestors 'none'", "x-content-type-options" to "nosniff", "referrer-policy" to "no-referrer", "server" to "Vercel")
        assertTrue(SecurityCheck.judge(good, listOf("s=1; Secure; HttpOnly"), "<img src=\"https://a/b.png\">").all { it.good })
        val bad = SecurityCheck.judge(mapOf("strict-transport-security" to "max-age=60", "server" to "nginx/1.18.0"), listOf("s=1"), "<img src='http://a/b.png'><form action=\"http://x\">")
        assertEquals("A form sends data without encryption", bad.first().title)
        assertEquals(0, bad.count { it.good })
        assertEquals(9, bad.size)
    }

    @Test
    fun quotas_warnInSteps_andStayEmptyWithoutNumbers() {
        val store = QuotaStore(MemoryStore())
        val neon = store.all().first()
        assertNull(neon.percent)
        assertNull(store.all()[1].limit)
        store.save(neon.copy(used = 91.0, updatedAt = now))
        assertEquals(91, store.all().first().percent)
        assertEquals("Almost used up. Reduce use now.", store.all().first().advice)
        assertTrue(store.all().first().stale(now + 8 * 86_400_000L))
        assertNull(neon.copy(used = 20.0).advice)
    }

    @Test
    fun amounts_inIndianItalianAndEnglishStyle() {
        mapOf("₹1,20,000.50" to 120000.5, "1.234,56 €" to 1234.56, "1,250" to 1250.0, "12,5" to 12.5, "Rs. 300" to 300.0, "(45.00)" to -45.0, "1.234.567" to 1234567.0, "-7" to -7.0)
            .forEach { (text, value) -> assertEquals(text, value, SalesCsv.parseAmount(text)!!, 0.001) }
        assertNull(SalesCsv.parseAmount("free"))
    }

    @Test
    fun sales_areTotalled_andCustomersAreForgotten() {
        val csv = "\uFEFFDate;Customer;Item;Amount\n05/10/2026;Ravi;Ring;1.000,00\n25/10/2026;Priya;\"Chain; gold\";500\n30/11/2026;Ravi;Ring;3.000,00\nbad;x;y;z\n\n"
        val n = SalesCsv.read("shop.csv", csv, now)
        assertEquals(3, n.sales); assertEquals(1, n.skipped); assertEquals(4500.0, n.total, 0.01)
        assertEquals("Ring", n.products.first().first)
        assertEquals("Chain; gold", n.products[1].first)
        assertEquals("2026-10-05", n.from.toString())
        assertFalse("Ravi" in n.toJson())
        assertEquals(n, BusinessNumbers.parse(n.toJson()))
    }

    @Test
    fun monthComparison_ignoresRunningAndPartialMonths() {
        val full = "Date,Amount\n2026-08-01,100\n2026-09-15,150\n2026-09-30,50\n2026-10-03,5"
        assertEquals("2026-09: +100% compared with 2026-08", SalesCsv.read("a", full, now).change())
        assertNull(SalesCsv.read("a", "Date,Amount\n2026-08-20,100\n2026-09-30,150", now).change())
    }

    @Test
    fun ambiguousDates_areSettledByTheFile_orRefused() {
        assertEquals("2026-03-04", SalesCsv.read("a", "Date,Total\n3/4/2026,1\n12/25/2026,1", now).from.toString())
        assertEquals("2026-04-03", SalesCsv.read("a", "Date,Total\n3/4/2026,1\n25/12/2026,1", now).from.toString())
        listOf("Date,Total\n13/1/2026,1\n1/13/2026,1", "Day of sale,Total\n1,1", "Date,Name\n2026-01-01,x", "Date,Total\nx,y", "").forEach { bad ->
            try { SalesCsv.read("a", bad, now); throw AssertionError("accepted: $bad") } catch (e: SalesCsv.Unreadable) { assertNotNull(e.message) }
        }
    }

    @Test
    fun journeys_mayLookButNeverSend() {
        val open = Step(StepKind.OPEN, "/")
        val see = Step(StepKind.SEE, "Menu")
        assertNull(JourneyRules.problem("Menu", listOf(open, see, Step(StepKind.TAP, "Dinner"), see)))
        listOf("Place order", "Pay now", "Delete", "Invia", "Log out").forEach { assertNotNull(it, JourneyRules.problem("x", listOf(open, see, Step(StepKind.TAP, it)))) }
        assertNotNull(JourneyRules.problem("x", listOf(open)))
        assertNotNull(JourneyRules.problem("x", listOf(see, open)))
        assertNotNull(JourneyRules.problem("x", listOf(Step(StepKind.OPEN, "https://other"), see)))
        assertTrue("\\\"" in JourneyRules.script(Step(StepKind.SEE, "a\"+alert(1)+\"")))
    }

    @Test
    fun journeys_andResults_areStored() {
        val store = JourneyStore(MemoryStore())
        val j = Journey("1", "https://a/", "Menu", listOf(Step(StepKind.OPEN, "/"), Step(StepKind.SEE, "x")))
        store.save(j); store.save(j.copy(name = "New"))
        assertEquals("New", store.all("https://a/").single().name)
        assertTrue(store.all("https://b/").isEmpty())
        store.add(JourneyResult("1", now, false, 2, "x", 5)); store.add(JourneyResult("1", now + 1, true, null, "", 5))
        assertEquals(listOf(true, false), store.results("1").map { it.passed })
    }

    @Test
    fun marketResearch_countsWebsites_andRefusesBrokenPlaces() {
        assertNull(MarketResearch.query("Bari\"];out;", MarketResearch.TRADES[0]))
        assertTrue("\"name\"=\"Bari\"" in MarketResearch.query(" Bari ", MarketResearch.TRADES[0])!!)
        val json = """{"elements":[{"tags":{"name":"A","website":"https://a"}},{"tags":{"name":"B","phone":"123"}},{"tags":{"name":"b"}},{"type":"node"}]}"""
        val r = MarketResearch.parse(json, "Bari", MarketResearch.TRADES[0], now)
        assertEquals(2, r.total); assertEquals(1, r.withWebsite); assertEquals(listOf("B"), r.withoutWebsite)
        assertTrue("too few" in r.summary())
    }

    @Test
    fun campaignResults_doNotJumpToConclusions() {
        fun r(c: String, clicks: Int, leads: Int) = ChannelResult(c, 1, 1000, clicks, leads)
        assertTrue("Too early" in ResultStore.conclusion(listOf(r("A", 100, 10), r("B", 5, 5))))
        assertTrue("Too early" in ResultStore.conclusion(listOf(r("A", 100, 3), r("B", 100, 1))))
        assertTrue("similar" in ResultStore.conclusion(listOf(r("A", 100, 10), r("B", 100, 9))))
        assertEquals("A brings the most enquiries per click: 10.0%, against 2.0% on B.", ResultStore.conclusion(listOf(r("B", 100, 2), r("A", 100, 10))))
        assertNotNull(ResultStore.problem(ChannelResult("A", 1, 10, 11, 0)))
        assertNotNull(ResultStore.problem(ChannelResult("A", 1, 100, 10, 11)))
    }

    @Test
    fun video_hasNoSwipeButtonsOrPageNumbers() {
        val slides = Decks.forVideo(Decks.carousel(Product("1", "Menu", "Owners", "A problem.", listOf("QR code", "Search")), Company("Eagle", "+39 1")))
        assertTrue(slides.none { "Swipe" in it.button || Regex("""\d+ / \d+""").matches(it.contact) })
        assertTrue(slides.last().button.isNotBlank())
    }

    @Test
    fun jsonFromAShop_isReadWithoutCustomers() {
        val json = """{"orders":[{"created_at":"2026-08-01T10:00:00Z","Total":"100","customer":"Ravi","item":"Ring, gold"},{"created_at":"2026-09-30","Total":250.5,"item":"Chain"}]}"""
        val n = SalesCsv.readAnswer("shop", json, now)
        assertEquals(350.5, n.total, 0.01)
        assertEquals("Ring, gold", n.products[1].first)
        assertFalse("Ravi" in n.toJson())
        assertEquals(1, SalesCsv.readAnswer("shop", "Date,Total\n2026-08-01,5", now).sales)
        listOf("{\"error\":1}", "[{\"a\":1}]", "{broken").forEach { bad ->
            try { SalesCsv.readAnswer("x", bad, now); throw AssertionError("accepted $bad") } catch (e: SalesCsv.Unreadable) { assertNotNull(e.message) }
        }
    }

    @Test
    fun measuredUsage_keepsTheOwnersLimits() {
        val store = QuotaStore(MemoryStore())
        store.apply(listOf(Triple("neon", 75.0, "CU-hours"), Triple("neon-storage", 12.5, "MB"), Triple("supabase", 1.0, "GB")), now)
        assertEquals(75, store.all().first { it.id == "neon" }.percent)
        assertEquals(12.5, store.all().first { it.id == "neon-storage" }.used!!, 0.0)
        assertNull(store.all().first { it.id == "supabase" }.used) // another unit is never mixed in
    }

    @Test
    fun marketResearch_saysWhenItStoppedCounting() {
        assertTrue(MarketCount("Roma", "Restaurants", 590, 300, emptyList(), now, capped = true).summary().startsWith("More than 590"))
    }
}
