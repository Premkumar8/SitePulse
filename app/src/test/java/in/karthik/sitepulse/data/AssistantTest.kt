package `in`.karthik.sitepulse.data

import `in`.karthik.sitepulse.data.FakeProbe.Companion.page
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTest {
    private val sites = SiteStore.DEFAULT_SITES
    private fun parse(text: String) = CommandParser.parse(text, sites)

    @Test
    fun requestedCommands_areUnderstood() {
        val expected = mapOf(
            "Check all my websites." to Tool.CHECK_ALL,
            "Why is my restaurant menu not loading?" to Tool.EXPLAIN_SITE,
            "Inspect the restaurant on OnePlus 7." to Tool.INSPECT,
            "Which website is slow?" to Tool.SLOWEST,
            "Check my databases." to Tool.DATABASE,
            "Show recent incidents." to Tool.INCIDENTS,
            "Show today's deployment failures." to Tool.WORKFLOWS,
            "Generate my business report." to Tool.BUSINESS,
            "Which website is down?" to Tool.WHAT_IS_DOWN,
            "எல்லா website-உம் வேலை செய்கிறதா?" to Tool.CHECK_ALL,
            "இன்றைய report சொல்லு." to Tool.REPORT,
            "ella website um velai seiyudha" to Tool.CHECK_ALL,
            "help" to Tool.HELP,
        )
        expected.forEach { (text, tool) -> assertEquals(text, tool, parse(text)?.tool) }
    }

    @Test
    fun websites_areFoundByName() {
        assertEquals("Kovai ERP", parse("check kovai erp")!!.site!!.name)
        assertEquals("Swamy Jewellery CRM (LeadAI)", parse("why is LeadAI down?")!!.site!!.name)
        assertEquals("Lakshmi Jewellery", parse("is lakshmi jewellery ok")!!.site!!.name)
        assertEquals("AMS", parse("check ams")!!.site!!.name)
        assertEquals("CR", parse("check cr")!!.site!!.name)
        assertTrue(RestaurantProfiles.matches(parse("why is my restaurant menu not loading")!!.site!!.url))
        assertEquals("desktop_1440", parse("inspect eagle hub on desktop")!!.view)
    }

    @Test
    fun anythingElse_isNotGuessed() {
        listOf("", "hello", "delete the database now please and drop everything", "send money").forEach {
            val tool = parse(it)?.tool
            assertTrue("$it -> $tool", tool == null || tool == Tool.DATABASE)
        }
    }

    @Test
    fun aiAnswers_canOnlyChooseExistingToolsAndWebsites() {
        assertEquals(Tool.CHECK_SITE, CommandParser.validate("check_website", "elt", null, sites)!!.tool)
        assertNull(CommandParser.validate("run_shell", "ELT", null, sites))
        assertNull(CommandParser.validate("check_website", "unknown", null, sites))
        assertEquals("oneplus7", CommandParser.validate("inspect_website", "ELT", "../x", sites)!!.view)
    }

    // --- answers come from real checks
    private val probe = FakeProbe()
    private val store = SiteStore(MemoryStore()).also { it.saveSites(listOf(Site(probe.base, "Restaurant"))) }
    private val agents = AgentStore(MemoryStore())
    private val assistant = Assistant(store, agents, object : AssistantActions {
        override suspend fun check(sites: List<Site>) = sites.map { CheckRunner(probe.doctor()).run(store, it) }
        override suspend fun inspect(site: Site, view: String): String = throw BackendException("The backend is not connected")
        override suspend fun database() = "ok"
        override suspend fun workflows() = "ok"
    }, clock = { probe.now })
    private fun ask(tool: Tool) = runBlocking { assistant.run(ToolCall(tool, store.sites().first())) }

    init { store.saveProfile(store.sites().first(), probe.profile()) }

    @Test
    fun explanation_namesTheProblem_andKeepsGuessesApart() {
        probe.routes["api/items"] = page("", 500)
        val reply = ask(Tool.EXPLAIN_SITE)
        assertTrue(reply.text, "Menu items: HTTP 500" in reply.text)
        assertTrue("Possible cause, not confirmed" in reply.text)
        assertEquals(listOf("diagnose_website"), reply.ran)
        assertEquals(Agent.DOCTOR, agents.runs().single().agent)
    }

    @Test
    fun failedTool_isReported_notInvented() {
        assertEquals("The backend is not connected", ask(Tool.INSPECT).text)
        assertFalse(agents.runs().single().ok)
    }

    @Test
    fun switchedOffAndPausedAgents_doNotRun() {
        agents.setEnabled(Agent.DOCTOR, false)
        assertTrue("switched off" in ask(Tool.CHECK_ALL).text)
        agents.setEnabled(Agent.DOCTOR, true)
        agents.paused = true
        assertTrue("paused" in ask(Tool.CHECK_ALL).text)
        assertTrue(probe.requested.isEmpty())
        assertTrue(agents.runs().isEmpty())
    }

    @Test
    fun report_usesOnlyMeasuredData() {
        assertTrue(ask(Tool.REPORT).text.startsWith("0 of 1 websites are working. 1 have no current result."))
        probe.routes["api/items"] = page("", 500)
        ask(Tool.CHECK_ALL)
        val text = ask(Tool.REPORT).text
        assertTrue(text, "Restaurant: Restaurant menu unavailable." in text)
        assertTrue(text, "1 incident opened, 0 resolved" in text)
        probe.now += 10 * 3_600_000L
        assertTrue("1 have no current result" in ask(Tool.REPORT).text)
    }
}
