package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightTest {
    private val now = 1_800_000_000_000
    private val demo = Demo(now)

    private fun areas(d: Demo = demo, backup: Long? = now) = BusinessHealth.areas(d.sites, d.sales, d.marketing, d.domains, backup, now).associateBy { it.name }

    @Test
    fun demo_isInvented_andStartsWithOneSolvedIncident() {
        assertTrue(demo.sites.sites().all { it.url.endsWith(".example/") && it.name.startsWith("Sample") })
        assertTrue(demo.sales.leads().all { it.name.startsWith("Sample") && it.phone.isEmpty() && it.email.isEmpty() })
        assertEquals(listOf(IncidentStatus.RESOLVED), demo.sites.incidents().map { it.status })
        assertTrue(demo.sites.sites().all { demo.sites.latestDoctorReport(it.url)!!.state == HealthState.HEALTHY })
    }

    @Test
    fun demo_breaksAndRecovers_withTheRealEngine_andRemembersWhatHelped() {
        demo.simulate(DemoFault.MENU, now + 1_000)
        val open = demo.sites.activeIncident(Demo.RESTAURANT.url)!!
        assertTrue(open.title, "menu" in open.title.lowercase())
        val past = IncidentMemory.lookUp(open, demo.sites)
        assertEquals(1, past.sameSite.size)
        assertTrue(past.solutions.single().startsWith("The free database"))
        assertTrue(past.usualMs!! > 0)
        demo.simulate(null, now + 2_000)
        assertNull(demo.sites.activeIncident(Demo.RESTAURANT.url))
        demo.simulate(DemoFault.OFFLINE, now + 3_000)
        assertEquals(HealthState.DOWN, demo.sites.latestDoctorReport(Demo.RESTAURANT.url)!!.state)
        assertFalse(IncidentMemory.lookUp(demo.sites.activeIncident(Demo.RESTAURANT.url)!!, demo.sites).any)
    }

    @Test
    fun businessHealth_namesWhatToDo() {
        val areas = areas()
        assertEquals(listOf("Follow up: Sample customer A"), areas.getValue("Sales").actions)
        assertEquals(HealthLevel.ATTENTION, areas.getValue("Domains and certificates").level)
        assertEquals(HealthLevel.NO_DATA, areas.getValue("Marketing").level)
        assertEquals(HealthLevel.GOOD, areas.getValue("Backup").level)
        assertEquals(HealthLevel.ATTENTION, areas(backup = null).getValue("Backup").level)
        assertTrue(areas.getValue("Websites").facts.toString(), areas.getValue("Websites").facts.any { it.startsWith("Uptime over 30 days") })
        println(areas.values.joinToString("\n"))
    }

    @Test
    fun businessHealth_withoutData_claimsNothing() {
        val areas = BusinessHealth.areas(SiteStore(MemoryStore()), SalesStore(MemoryStore()), MarketingStore(MemoryStore()), emptyMap(), null, now)
        assertTrue(areas.toString(), areas.all { it.level == HealthLevel.NO_DATA && it.actions.isEmpty() })
    }

    @Test
    fun note_canBeRemoved() {
        val id = demo.sites.incidents().single().id
        demo.sites.saveSolution(id, "  ")
        assertNull(demo.sites.solution(id))
    }
}
