package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val now = 1_800_000_000_000
    private val day = 86_400_000L

    @Test
    fun plannedFeatures_neverReachCustomers() {
        Catalogue.PRODUCTS.forEach { p ->
            val campaign = CampaignWriter.create(p, Catalogue.COMPANY, "", "", Language.entries, 30, now).assets.joinToString("\n") { it.text }
            val slides = (Decks.carousel(p, Catalogue.COMPANY) + Decks.presentation(p, Catalogue.COMPANY, emptyList())).toString()
            p.planned.forEach { assertFalse("${p.id}: $it", it in campaign || it in slides) }
            assertTrue(p.features.none { it in p.planned })
        }
        assertTrue(CampaignWriter.whatsApp(Catalogue.COMPANY, "x")!!.startsWith("https://wa.me/918220488716?"))
    }

    @Test
    fun upgrade_addsWhatIsNew_andKeepsWhatTheUserWrote() {
        val kv = MemoryStore()
        val store = MarketingStore(kv)
        store.company = Company("My own name", phone = "+39 1")
        store.saveProducts(listOf(
            Product("qr-menu", "QR", "a", "Printed menus are out of date the day a price changes.", listOf("Digital menu with items and categories", "Opens in the guest's phone browser, with no app to install")),
            Product("jewellery-crm", "CRM", "a", "own problem", listOf("My own feature")),
        ))
        store.upgrade()
        assertEquals("My own name", store.company.name)
        assertEquals("+39 1", store.company.phone)
        assertEquals("Technology of Tomorrow", store.company.tagline)
        val products = store.products().associateBy { it.id }
        assertEquals(6, products.getValue("qr-menu").features.size)
        assertFalse("price" in products.getValue("qr-menu").problem)
        assertEquals(listOf("My own feature"), products.getValue("jewellery-crm").features)
        assertEquals("own problem", products.getValue("jewellery-crm").problem)
        assertEquals("removed products stay removed", setOf("qr-menu", "jewellery-crm", "distribution", "marble-showroom"), products.keys)
        store.saveProducts(store.products().filter { it.id == "qr-menu" })
        store.upgrade()
        assertEquals("runs only once", 1, store.products().size)
    }

    @Test
    fun advice_comesFromNumbers() {
        val marketing = MarketingStore(MemoryStore())
        val sales = SalesStore(MemoryStore())
        assertEquals(listOf("Start your first campaign, for example for Jewellery CRM", "Add features to Custom ERP Development, Custom AI Software Development"), MarketingAdvice.from(marketing, sales, now).map { it.title })
        sales.saveLead(Lead("1", "Ravi", product = "Jewellery CRM", stage = Stage.PROPOSAL, createdAt = now - 20 * day), now - 20 * day)
        sales.saveLead(Lead("2", "Meena", product = "Jewellery CRM", stage = Stage.WON, createdAt = now - 5 * day), now)
        val titles = MarketingAdvice.from(marketing, sales, now).map { it.title }
        assertEquals("Call Ravi", titles.first())
        assertTrue("Start a campaign for Jewellery CRM" in titles && "Write your first case study" in titles)
    }

    @Test
    fun announcement_leavesOutInternalWork() {
        val commits = listOf("Merge pull request #11 from x", "feat(menu): add daily specials (#4)", "Update trackers for build 3 [skip ci]", "ci: cache", "Light mode for the menu [device]", "Light mode for the menu").map { RepoCommit("a", it, now) }
        assertEquals(listOf("Add daily specials", "Light mode for the menu"), Announcement.candidates(commits))
        val text = Announcement.write(Catalogue.PRODUCTS.first(), Catalogue.COMPANY, listOf("Daily specials", " "))
        assertTrue(text, "✓ Daily specials\n\n" in text && text.endsWith("Eagle Innovations\nTechnology of Tomorrow"))
    }
}
