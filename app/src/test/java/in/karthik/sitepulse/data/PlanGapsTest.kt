package `in`.karthik.sitepulse.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Parts of the original plan that were added after comparing it with the code. */
class PlanGapsTest {
    private fun kv() = object : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
    }
    private val now = 1_800_000_000_000L
    private val site = Site("https://am.vercel.app/", "Restaurant", "https://github.com/x/y/actions/workflows/watch.yml")
    private val sites = SiteStore(kv()).apply { saveSites(listOf(site, Site("https://b.vercel.app", "B"), Site("https://own.example", "C"))) }
    private val marketing = MarketingStore(kv()).apply { saveProducts(Catalogue.PRODUCTS) }
    private val sales = SalesStore(kv())
    private val none = object : AssistantActions {
        override suspend fun check(sites: List<Site>) = emptyList<SiteCheck>()
        override suspend fun inspect(site: Site, view: String) = ""
        override suspend fun database() = ""
        override suspend fun workflows() = ""
    }
    private fun ask(text: String): AssistantReply = runBlocking {
        Assistant(sites, AgentStore(kv()), none, { now }, marketing, sales).run(CommandParser.parse(text, sites.sites(), marketing.products())!!)
    }

    @Test
    fun everySentenceOfThePlan_isUnderstood() {
        mapOf(
            "Check all my websites." to Tool.CHECK_ALL, "Why is my restaurant menu not loading?" to Tool.EXPLAIN_SITE, "Inspect the restaurant on OnePlus 7." to Tool.INSPECT,
            "Which website is slow?" to Tool.SLOWEST, "Check my databases." to Tool.DATABASE, "Show recent incidents." to Tool.INCIDENTS, "Show today's deployment failures." to Tool.WORKFLOWS,
            "Generate my business report." to Tool.BUSINESS, "Create a marketing campaign for my software." to Tool.CAMPAIGN, "Which website is down?" to Tool.WHAT_IS_DOWN,
            "Generate an advertisement." to Tool.ADVERTISEMENT, "Show today's leads." to Tool.LEADS, "Create a marketing campaign." to Tool.CAMPAIGN,
            "எல்லா website-உம் வேலை செய்கிறதா?" to Tool.CHECK_ALL, "இன்றைய report சொல்லு." to Tool.REPORT, "என்னுடைய software-க்கு advertisement உருவாக்கு." to Tool.ADVERTISEMENT,
        ).forEach { (text, tool) -> assertEquals(text, tool, CommandParser.parse(text, sites.sites(), marketing.products())?.tool) }
    }

    @Test
    fun campaignCommand_writesDraftsOnly() {
        assertTrue(ask("Create a marketing campaign").text.startsWith("For which software?"))
        assertTrue(marketing.campaigns().isEmpty())
        val reply = ask("Create a campaign for the jewellery crm")
        val c = marketing.campaigns().single()
        assertEquals("campaign:${c.id}", reply.open)
        assertEquals("jewellery-crm", c.productId)
        assertTrue(c.assets.all { it.status == AssetStatus.DRAFT })
    }

    @Test
    fun leadsCommand_namesWhatIsDue() {
        assertEquals("There are no leads yet.", ask("Show today's leads").text)
        sales.saveLead(Lead("1", "Ravi", createdAt = now - 1000, followUpAt = now - 5), now)
        val text = ask("Show today's leads").text
        assertTrue(text, "1 new in the last 24 hours" in text && "Follow up now: Ravi" in text)
        assertTrue(ask("business report").text.contains("Sales: 1 open lead"))
        assertEquals("ideas", ask("business opportunities").open)
    }

    @Test
    fun timeMachine_saysNothingAboutUnmeasuredTimes() {
        sites.addResult(CheckResult(site.url, true, 200, "OK", 120, now - 3_600_000))
        sites.addResult(CheckResult(site.url, false, 500, "HTTP 500", 90, now))
        val before = TimeMachine.at(sites, now - 1_800_000).sites.first()
        assertTrue(before.known && before.ok)
        assertEquals("HTTP 500, 90 ms", TimeMachine.at(sites, now).sites.first().text)
        assertFalse(TimeMachine.at(sites, now + 10 * 3_600_000).sites.first().known)
        assertFalse(TimeMachine.at(sites, now - 10 * 3_600_000).sites.first().known)
        assertEquals(now - 3_600_000, TimeMachine.first(sites))
    }

    @Test
    fun dependencyMap_showsTheBrokenPartAndAdmitsGaps() {
        val profile = SiteProfile("R", site.url, apis = listOf(ApiExpectation("/api/items", "Menu", "Menu unavailable")))
        val report = DoctorReport("R", HealthState.DEGRADED, listOf(Finding("DNS", true, "ok"), Finding("Homepage", true, "HTTP 200"), Finding("Menu", false, "HTTP 500", "Menu unavailable")))
        val parts = DependencyMap.of(site, profile, report)
        assertEquals("Vercel", parts.first { it.kind == PartKind.HOSTING }.name)
        assertEquals(false, parts.first { it.kind == PartKind.DATA }.ok)
        assertEquals(true, parts.first { it.kind == PartKind.PAGE }.ok)
        assertNull(parts.first { it.kind == PartKind.DATABASE }.ok)
        assertEquals("watch.yml", parts.last().name)
        assertEquals(false, DependencyMap.of(site, profile, report, "ams", false).first { it.kind == PartKind.DATABASE }.ok)
        assertTrue(DependencyMap.of(site, profile, null).all { it.ok == null })
        assertEquals(listOf("Vercel" to listOf("Restaurant", "B")), DependencyMap.shared(sites.sites()))
    }

    @Test
    fun lighthouse_readsScoresAndRefusesOtherAnswers() {
        val url = Lighthouse.address("https://a.example/?x=1&y=2", true)
        assertTrue(url, "url=https%3A%2F%2Fa.example%2F%3Fx%3D1%26y%3D2&strategy=mobile" in url)
        val r = Lighthouse.parse("""{"lighthouseResult":{"categories":{"performance":{"score":0.456},"seo":{"score":null}},"audits":{
            "largest-contentful-paint":{"title":"LCP","displayValue":"4.1 s"},
            "modern-image-formats":{"title":"Serve images in modern formats","details":{"type":"opportunity","overallSavingsMs":1240}},
            "small":{"title":"Small","details":{"type":"opportunity","overallSavingsMs":20}}}}}""", now)!!
        assertEquals(46, r.performance)
        assertNull(r.seo)
        assertEquals(listOf("Main content" to "4.1 s"), r.metrics)
        assertEquals(listOf("Serve images in modern formats: saves about 1.2 s"), r.advice)
        assertNull(Lighthouse.parse("""{"error":{}}""", now))
        assertNull(Lighthouse.parse("<html>", now))
    }

    @Test
    fun invoicesAndStock_areTotalsWithoutCustomers() {
        val i = Ledger.invoices("Customer;Amount;Due date;Status\nA;1.250,50;01/12/2026;open\nB;100;31/12/2026;open\nC;70;01/11/2026;Paid\nD;x;01/11/2026;open", LocalDate.of(2026, 12, 28), now)
        assertEquals(listOf(2, 1, 1), listOf(i.open, i.overdue, i.skipped))
        assertEquals(1350.5, i.openTotal, 0.001)
        assertEquals(LocalDate.of(2026, 12, 1), i.oldest)
        assertFalse("Customer" in Ledger.toJson(i))
        assertEquals(i, Ledger.invoicesFrom(Ledger.toJson(i)))
        val s = Ledger.stock("Item,Quantity,Minimum\nRice,5,10\nSalt,0,2\nOil,20,10\nBad,,1", now)
        assertEquals(listOf(listOf("Rice"), listOf("Salt")), listOf(s.low, s.empty))
        assertEquals(1, s.skipped)
        assertEquals(s, Ledger.stockFrom(Ledger.toJson(s)))
    }

    @Test
    fun briefings_keepTheNewestSixty() {
        val archive = BriefingArchive(kv())
        repeat(65) { archive.add(it.toLong(), "Day $it") }
        assertEquals(60, archive.all().size)
        assertEquals(64L to "Day 64", archive.all().first())
    }
}
