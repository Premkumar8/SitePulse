package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioTest {
    private val secret = Project("1", "Digital menu", customer = "Green Leaf", description = "A restaurant in Bari", problem = "Printed menus were outdated.")

    @Test
    fun customer_isNamed_onlyWithPermission() {
        assertEquals("A restaurant in Bari", secret.shownCustomer)
        assertEquals("A customer", secret.copy(description = "").shownCustomer)
        assertEquals("Green Leaf", secret.copy(mayName = true).shownCustomer)
        assertTrue(secret.leaks().isEmpty())
        assertEquals(listOf("Title", "Result"), secret.copy(title = "Menu for GREEN-LEAF", result = "Greenleaf saves time").leaks())
        assertTrue(secret.copy(title = "Menu for Green Leaf", mayName = true).leaks().isEmpty())
    }

    @Test
    fun projects_areStored_andInTheBackup() {
        val kv = MemoryStore()
        MarketingStore(kv).saveProjects(listOf(secret))
        assertEquals(listOf(secret), MarketingStore(kv).projects())
        val restored = Backup.read(Backup.create(mapOf("marketing" to kv.map.toMap()), "", 1), "").getValue("marketing")
        assertEquals(listOf(secret), MarketingStore(MemoryStore(restored.toMutableMap())).projects())
    }

    @Test
    fun numbers_arePrinted_onlyWhenMeasured() {
        val now = 1_800_000_000_000
        assertNull(secret.measured(SiteStore(MemoryStore()), now))
        val demo = Demo(now)
        assertNull(secret.copy(siteUrl = "https://unknown.example/").measured(demo.sites, now))
        val text = secret.copy(siteUrl = Demo.CLINIC.url).measured(demo.sites, now)!!
        assertTrue(text, text.startsWith("100.0% of the checks"))
    }

    @Test
    fun slides_containOnlyEnteredFacts() {
        val company = Company("Prem Software", "+39 333", "a@b.c")
        val full = Product("p", "QR Menu", "Restaurant owners", "Printed menus get old.", List(8) { "Feature $it" })
        val bare = full.copy(features = emptyList())
        assertEquals(10, Decks.carousel(full, company).size)
        assertEquals("1 / 10", Decks.carousel(full, company).first().contact)
        assertEquals(4, Decks.carousel(bare, company).size)
        assertTrue(Decks.presentation(bare, company, emptyList()).none { "does" in it.headline })
        val deck = Decks.presentation(full, company, listOf(secret))
        assertEquals(8, deck.flatMap { it.points }.count { it.startsWith("Feature") })
        assertTrue(deck.none { "Green Leaf" in it.toString() })
        assertTrue(deck.any { it.text == "A restaurant in Bari\nProblem: Printed menus were outdated." })
    }
}
