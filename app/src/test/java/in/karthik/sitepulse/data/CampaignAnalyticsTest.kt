package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampaignAnalyticsTest {
    private fun kv() = object : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
    }
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val sales = SalesStore(kv())
    private val marketing = MarketingStore(kv())
    private val results = ResultStore(kv())
    private val product = Product("qr-menu", "QR Menu", "Restaurants", "Paper menus", listOf("Photos", "Search"))

    private fun lead(id: String, stage: Stage = Stage.NEW, campaign: String = "", channel: String = "", need: String = "", ago: Int = 1) =
        sales.saveLead(Lead(id, "Lead $id", need = need, value = 10_000, createdAt = now - ago * day, campaignId = campaign, channel = channel, stage = stage), now)

    @Test
    fun campaigns_countOnlyTheirOwnLeads() {
        val c = CampaignWriter.create(product, Company(), "", "", listOf(Language.ENGLISH), 30, now - 5 * day)
        val posted = c.assets.first { it.day > 0 }
        marketing.saveCampaign(c.copy(assets = c.assets.map { if (it.id == posted.id) it.copy(status = AssetStatus.POSTED) else it }))
        results.save(c.id, ChannelResult("Facebook", 1, 200, 10, 4))
        lead("a", Stage.WON, c.id, "Facebook"); lead("b", Stage.DEMO, c.id, "Facebook"); lead("c")
        val n = CampaignAnalytics.campaigns(marketing, results, sales).single()
        assertEquals(listOf(25, 1, 200, 10, 4, 2, 2, 1), listOf(n.planned, n.posted, n.views, n.clicks, n.counted, n.leads, n.demos, n.won))
        assertEquals("₹100", n.wonValue.single().toString())
        val channels = CampaignAnalytics.channels(marketing, results, sales)
        assertEquals(listOf("Facebook" to 2, CampaignAnalytics.UNKNOWN to 1), channels.map { it.channel to it.leads })
        assertEquals(5.0, channels.first().clickRate!!, 0.01)
        val found = CampaignAnalytics.findings(listOf(n), channels).joinToString()
        assertTrue(found, "you counted 4 enquiries, but only 2" in found && "too few to compare" in found)
        assertTrue(CampaignAnalytics.csv(listOf(n.copy(name = "=1+1"))).contains("\"'=1+1\""))
    }

    @Test
    fun trend_andClearWinner() {
        repeat(8) { lead("f$it", channel = "Facebook", ago = 2) }
        repeat(3) { lead("l$it", channel = "LinkedIn", ago = 9) }
        assertEquals(listOf(0, 0, 3, 8), CampaignAnalytics.trend(sales, now, 4))
        assertTrue(CampaignAnalytics.findings(emptyList(), CampaignAnalytics.channels(marketing, results, sales)).single().startsWith("Facebook brought 8 leads"))
    }

    @Test
    fun oldLeads_withoutSourceStillOpen() {
        val store = kv()
        store.put("leads", """[{"id":"1","name":"Old","business":"","phone":"","email":"","product":"","need":"","stage":"NEW","value":0,"currency":"INR","followUpAt":null,"createdAt":1,"closedAt":null,"notes":[]}]""")
        assertEquals("", SalesStore(store).leads().single().channel)
    }

    @Test
    fun opportunities_separateFactsFromEstimates() {
        val empty = OpportunityAgent.rank(emptyList(), emptyList(), emptyList(), now)
        assertEquals(Ideas.ALL.size, empty.size)
        assertTrue(empty.none { it.hasEvidence })
        lead("a", need = "Menu for my restaurant")
        val count = MarketCount("Bari", "Restaurants", 300, 90, listOf("X"), now)
        val best = OpportunityAgent.rank(listOf(product), sales.leads(), listOf(count), now).first()
        assertEquals("QR menu for more restaurants", best.idea.name)
        assertTrue(best.hasEvidence)
        assertEquals(30 + 20 + 10 + 10 + 10, best.score)
        assertEquals(setOf(Proof.OWN, Proof.ESTIMATE, Proof.MEASURED), best.reasons.map { it.proof }.toSet())
        val stale = OpportunityAgent.rank(listOf(product), emptyList(), listOf(count.copy(at = now - 200 * day)), now).first { it.idea == best.idea }
        assertTrue(stale.reasons.none { it.proof == Proof.MEASURED })
    }

    @Test
    fun everyIdea_isCompleteAndItsReferencesExist() {
        val trades = MarketResearch.TRADES.map { it.label }
        val products = Catalogue.PRODUCTS.map { it.id }
        Ideas.ALL.forEach { i ->
            assertTrue(i.name, i.trade == null || i.trade in trades)
            assertTrue(i.name, products.containsAll(i.products))
            assertTrue(i.name, i.firstSteps.size >= 3 && i.days.first > 0 && i.words.all { it == it.lowercase() })
        }
        assertTrue(OpportunityAgent.TRADES.size >= 5)
    }

    @Test
    fun price_needsTheOwnersOwnRate() {
        val idea = Ideas.ALL.first { it.days == 10..20 }
        assertNull(OpportunityAgent.price(idea, null))
        val text = OpportunityAgent.price(idea, Money(500_000, Currency.INR))!!
        assertTrue(text, "₹50,000 to ₹1,00,000" in text && "at least ₹20,000" in text)
    }

    @Test
    fun counts_areKeptOncePerCityAndTrade() {
        val store = ResearchStore(kv())
        store.add(MarketCount("Bari", "Hotels", 10, 5, listOf("A", "B"), 1))
        store.add(MarketCount("bari", "Hotels", 12, 6, listOf("A"), 2, true))
        assertEquals(MarketCount("bari", "Hotels", 12, 6, listOf("A"), 2, true), store.counts().single())
        store.dayRate = Money(100, Currency.EUR)
        assertEquals(Money(100, Currency.EUR), store.dayRate)
        assertFalse(store.counts().single().withoutWebsite.isEmpty())
    }
}
