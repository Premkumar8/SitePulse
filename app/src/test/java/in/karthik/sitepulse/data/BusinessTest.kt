package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessTest {
    private val marketing = MarketingStore(MemoryStore())
    private val sales = SalesStore(MemoryStore())
    private val company = Company("Prem Software", "+39 333 000 1111", "info@example.com")
    private val qr = MarketingStore.DEFAULT_PRODUCTS.first()
    private val both = listOf(Language.ENGLISH, Language.TAMIL)
    private fun campaign(product: Product = qr) = CampaignWriter.create(product, company, "Restaurant owners", "Tamil Nadu", both, 30, 1000)
    private fun Campaign.of(type: AssetType) = assets.filter { it.type == type }

    @Test
    fun campaign_hasTheRequestedAssets() {
        val c = campaign()
        assertEquals(listOf(10, 10, 5, 3, 1, 1), listOf(AssetType.FACEBOOK, AssetType.INSTAGRAM, AssetType.LINKEDIN, AssetType.VIDEO, AssetType.BROCHURE, AssetType.LANDING).map { c.of(it).size })
        val days = c.assets.filter { it.day > 0 }.map { it.day }
        assertEquals(25, days.size)
        assertTrue(days.all { it in 1..30 })
        assertTrue("posts are spread out", days.groupingBy { it }.eachCount().values.max() <= 2)
        assertTrue(c.assets.all { it.status == AssetStatus.DRAFT })
        assertEquals("no post is repeated", 25, c.assets.filter { it.day > 0 }.map { it.text }.toSet().size)
        assertTrue(c.of(AssetType.FACEBOOK).any { it.language == Language.TAMIL })
    }

    @Test
    fun everyLanguage_hasItsOwnTexts_withoutRepeats() {
        Language.entries.forEach { language ->
            listOf(qr, MarketingStore.DEFAULT_PRODUCTS[1]).forEach { product ->
                val c = CampaignWriter.create(product, company, "Restaurant owners", "Bari", listOf(language), 30, 1000)
                val posts = c.of(AssetType.FACEBOOK)
                assertEquals("$language", 10, posts.map { it.text }.toSet().size)
                assertTrue("$language", posts.all { it.language == language })
                assertTrue("$language", c.assets.none { "null" in it.text })
                assertTrue("$language", c.of(AssetType.VIDEO).size == 3 && c.of(AssetType.FOLLOW_UP).size == 3)
            }
        }
        val pitches = Language.entries.map { l -> CampaignWriter.create(qr, company, "", "", listOf(l), 30, 1).of(AssetType.PITCH).single().text }
        assertEquals(Language.entries.size, pitches.toSet().size)
    }

    @Test
    fun productWithoutFeatures_makesNoFeatureClaims() {
        val crm = MarketingStore.DEFAULT_PRODUCTS.first { it.id == "erp" }
        assertTrue(crm.features.isEmpty())
        val c = campaign(crm)
        assertTrue("Only confirmed features" in c.of(AssetType.BROCHURE).single().text)
        assertFalse("<ul>" in c.of(AssetType.LANDING).single().text)
        assertTrue(c.assets.none { "null" in it.text })
    }

    @Test
    fun links_areCorrect() {
        assertEquals("https://wa.me/393330001111?text=Hello%2C%20I%20am%20interested%20in%20ERP", CampaignWriter.whatsApp(company, "ERP"))
        assertNull("a local number has no country code", CampaignWriter.whatsApp(Company(phone = "333 000 1111"), "ERP"))
        assertEquals("https://a.example/?x=1&utm_source=facebook&utm_medium=organic&utm_campaign=qr-menu", CampaignWriter.tracked("https://a.example/?x=1", "facebook", "QR Menu"))
    }

    @Test
    fun landingPage_escapesText() {
        val c = campaign(qr.copy(name = "<script>x</script>"))
        assertFalse("<script>" in c.of(AssetType.LANDING).single().text)
    }

    @Test
    fun rewriting_givesAnotherVersion_asDraft_andEverythingIsSaved() {
        val c = campaign()
        val post = c.of(AssetType.FACEBOOK).first().copy(status = AssetStatus.APPROVED)
        val again = CampaignWriter.rewrite(post, qr, company, c)
        assertNotEquals(post.text, again.text)
        assertEquals(AssetStatus.DRAFT, again.status)
        marketing.saveCampaign(c)
        val changed = c.copy(assets = c.assets.map { if (it.id == post.id) post else it })
        marketing.saveCampaign(changed)
        assertEquals(listOf(changed), marketing.campaigns())
        marketing.company = company
        assertEquals(company, marketing.company)
        marketing.saveProducts(listOf(qr))
        assertEquals(listOf(qr), marketing.products())
    }

    @Test
    fun money_isExact_andGroupedForIndia() {
        assertEquals("₹1,25,000", Money(12_500_000, Currency.INR).toString())
        assertEquals("€1,234,567.05", Money(123_456_705, Currency.EUR).toString())
        assertEquals("$999", Money(99_900, Currency.USD).toString())
        assertEquals(12_500_050L, Money.parse("1,25,000.50"))
        listOf("", "abc", "-5", "1.234").forEach { assertNull(it, Money.parse(it)) }
    }

    @Test
    fun quote_addsUp() {
        val q = Quote("Q", "l", "c", QuoteType.WEBSITE, listOf(QuoteItem("Site", 1, 2_500_000), QuoteItem("Pages", 3, 33_333)), Currency.INR, 1800, false, 30, "", 0)
        assertEquals(2_599_999, q.net)
        assertEquals(468_000, q.tax)
        assertEquals(3_067_999, q.total)
        sales.addQuote(q.copy(number = sales.nextNumber(2027)))
        assertEquals("Q2027-002", sales.nextNumber(2027))
        assertEquals("Q2028-001", sales.nextNumber(2028))
        assertEquals(q.items, sales.quotes().single().items)
    }

    @Test
    fun leads_moveThroughStages_andNumbersAreHonest() {
        var lead = sales.saveLead(Lead("1", "Kumar", phone = "+91", value = 100, createdAt = 0), 0)
        lead = sales.saveLead(lead.copy(stage = Stage.WON, followUpAt = 5), 10)
        assertEquals(10L, lead.closedAt)
        assertNull(lead.followUpAt)
        assertEquals("New → Won", lead.notes.single().text)
        assertNull("one closed lead is no conversion rate", sales.numbers().conversion)
        (2..5).forEach { sales.saveLead(Lead("$it", "x", stage = Stage.LOST), 0) }
        assertEquals(20, sales.numbers().conversion)
        assertEquals(listOf(Money(100, Currency.INR)), sales.numbers().wonValue)
    }

    @Test
    fun followUps_remindOnce_untilPlannedAgain() {
        val lead = sales.saveLead(Lead("1", "Kumar", followUpAt = 100), 0)
        assertTrue(sales.takeReminders(99).isEmpty())
        assertEquals(1, sales.takeReminders(100).size)
        assertTrue(sales.takeReminders(200).isEmpty())
        sales.saveLead(lead.copy(followUpAt = 300), 200)
        assertEquals(1, sales.takeReminders(300).size)
    }

    @Test
    fun score_explainsItself() {
        val lead = Lead("1", "K", phone = "1", need = "menu", stage = Stage.PROPOSAL, value = 5)
        assertEquals(90, LeadScore.score(lead, 1000))
        assertEquals(65, LeadScore.score(lead, 40L * 86_400_000))
        assertEquals(LeadScore.score(lead, 0), LeadScore.reasons(lead, 0).sumOf { it.second })
    }
}
