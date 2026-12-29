package `in`.karthik.sitepulse.data

enum class Tool(val id: String) {
    CHECK_ALL("check_all_websites"),
    CHECK_SITE("check_website"),
    EXPLAIN_SITE("diagnose_website"),
    WHAT_IS_DOWN("list_failing_websites"),
    SLOWEST("list_slow_websites"),
    INCIDENTS("list_incidents"),
    INSPECT("inspect_website"),
    DATABASE("database_status"),
    WORKFLOWS("workflow_status"),
    REPORT("daily_report"),
    POSTS("write_posts"),
    LEADS("list_leads"),
    CAMPAIGN("prepare_campaign"),
    ADVERTISEMENT("open_advertisement_designer"),
    BUSINESS("business_report"),
    OPPORTUNITIES("business_opportunities"),
    HELP("help"),
}

data class ToolCall(val tool: Tool, val site: Site? = null, val view: String = "oneplus7", val product: Product? = null, /** The whole sentence, when it is a task of its own. */ val words: String = "")

/**
 * Turns a sentence into one allowed tool. It works without any AI provider, in English, Tamil and Tanglish.
 * It can only choose from [Tool], so no sentence can make the app do anything else.
 */
object CommandParser {

    /** Null when the sentence is not understood. */
    fun parse(text: String, sites: List<Site>, products: List<Product> = emptyList()): ToolCall? {
        val s = " " + text.lowercase().replace(Regex("[\"'?!.,:;]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        if (s.isBlank()) return null
        fun has(vararg words: String) = words.any { it in s }
        val site = findSite(s, sites)
        val view = when {
            has("desktop") -> "desktop_1440"
            has("tablet") -> "tablet_768"
            has("oneplus", "one plus") -> "oneplus7"
            has(" mobile", " phone") -> "mobile_390"
            else -> "oneplus7"
        }
        val everything = has(" all ", "every", " ellam", " ella ", "எல்லா", "அனைத்து")
        return when {
            has(" help ", "what can you", "உதவி") -> ToolCall(Tool.HELP)
            has(" post ", " posts ", "linkedin", "instagram", "facebook") -> ToolCall(Tool.POSTS, product = findProduct(s, products), words = text.trim())
            has("campaign", "பிரச்சார") -> ToolCall(Tool.CAMPAIGN, product = findProduct(s, products))
            has("advertis", " ad ", "poster", "விளம்பர") -> ToolCall(Tool.ADVERTISEMENT, product = findProduct(s, products))
            has(" lead ", " leads ", "enquir", "follow up", "follow-up", "வாடிக்கையாள") -> ToolCall(Tool.LEADS)
            has("opportunit", "business idea", "what can i sell") -> ToolCall(Tool.OPPORTUNITIES)
            has("business report", "business health", "sales report", "revenue") -> ToolCall(Tool.BUSINESS)
            has("report", "briefing", "summary", "அறிக்கை") -> ToolCall(Tool.REPORT)
            has("database", "supabase", " db ", "databases", "தரவுத்தள") -> ToolCall(Tool.DATABASE, site)
            has("deployment", "workflow", "github", "build", "commit", "release") -> ToolCall(Tool.WORKFLOWS)
            has("incident", "history of", "சம்பவ") -> ToolCall(Tool.INCIDENTS, site)
            has("inspect", "screenshot", "look like", "visual") -> if (site != null) ToolCall(Tool.INSPECT, site, view) else null
            has("slow", "fastest", "speed", "மெதுவா", "medhuva") -> ToolCall(Tool.SLOWEST)
            has(" why ", "what is wrong", "whats wrong", "what happened", "not loading", "not working", "ஏன்", " yen ") ->
                if (site != null) ToolCall(Tool.EXPLAIN_SITE, site) else ToolCall(Tool.WHAT_IS_DOWN)
            has(" down", "failing", "broken", "offline", "விழுந்த", "வேலை செய்யவில்லை", "velai seiyala") && site == null -> ToolCall(Tool.WHAT_IS_DOWN)
            everything && has("website", " site", "check", "வேலை", "velai") -> ToolCall(Tool.CHECK_ALL)
            site != null -> ToolCall(Tool.CHECK_SITE, site)
            has("check") && has("website", " sites ") -> ToolCall(Tool.CHECK_ALL)
            else -> null
        }
    }

    /** Checks an answer from an AI provider against the tools and websites that really exist. */
    fun validate(toolId: String?, siteName: String?, view: String?, sites: List<Site>): ToolCall? {
        val tool = Tool.entries.firstOrNull { it.id == toolId } ?: return null
        val site = sites.firstOrNull { it.name.equals(siteName, ignoreCase = true) }
        if (site == null && tool in setOf(Tool.CHECK_SITE, Tool.EXPLAIN_SITE, Tool.INSPECT)) return null
        return ToolCall(tool, site, view?.takeIf { it in VIEWS } ?: "oneplus7")
    }

    private fun findSite(s: String, sites: List<Site>): Site? {
        val best = sites.map { site ->
            val words = site.name.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length >= 2 && it !in COMMON }
            val exact = if (words.isNotEmpty() && words.all { " $it " in s }) 1 else 0
            site to words.count { " $it " in s } * 10 + exact
        }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
        if (best != null) return best
        // People say "my restaurant" and not the name in the list.
        val aliases = listOf(listOf("restaurant", " menu", "உணவக") to { u: Site -> RestaurantProfiles.matches(u.url) })
        return aliases.firstOrNull { (words, _) -> words.any { it in s } }?.let { (_, match) -> sites.firstOrNull(match) }
    }

    /** Null when the sentence names no product. The user then chooses. */
    fun findProduct(s: String, products: List<Product>): Product? = products.map { p ->
        p to p.name.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).count { it.length >= 3 && it !in GENERIC && " $it " in s }
    }.filter { it.second > 0 }.maxByOrNull { it.second }?.first

    private val GENERIC = setOf("software", "custom", "development", "app", "website", "management", "system")
    private val COMMON = setOf("the", "and", "crm", "main", "domain", "ai", "india", "website", "app", "web", "in")
    private val VIEWS = setOf("oneplus7", "mobile_390", "tablet_768", "desktop_1440")
}

data class AssistantReply(
    val text: String,
    /** Tools that really ran, shown under the answer. */
    val ran: List<String> = emptyList(),
    val siteUrl: String? = null,
    /** A place in the app to continue: "leads", "ads:ID", "campaign:ID" or "ideas". */
    val open: String? = null,
)

/** Things the assistant needs from outside. Each returns plain text built from a real result, or throws with a readable message. */
interface AssistantActions {
    suspend fun check(sites: List<Site>): List<SiteCheck>
    suspend fun inspect(site: Site, view: String): String
    suspend fun database(): String
    suspend fun workflows(): String
}

class Assistant(
    private val store: SiteStore,
    private val agents: AgentStore,
    private val actions: AssistantActions,
    private val clock: () -> Long = System::currentTimeMillis,
    private val marketing: MarketingStore? = null,
    private val sales: SalesStore? = null,
    private val counts: () -> List<MarketCount> = { emptyList() },
) {
    suspend fun run(call: ToolCall): AssistantReply {
        val agent = when (call.tool) {
            Tool.CHECK_ALL, Tool.CHECK_SITE, Tool.EXPLAIN_SITE -> Agent.DOCTOR
            Tool.INSPECT -> Agent.VISUAL
            Tool.DATABASE -> Agent.RECOVERY
            Tool.WORKFLOWS -> Agent.DEPLOYMENTS
            Tool.REPORT -> Agent.BRIEFING
            Tool.CAMPAIGN, Tool.ADVERTISEMENT, Tool.POSTS -> Agent.MARKETING
            Tool.OPPORTUNITIES -> Agent.OPPORTUNITY
            else -> null
        }
        if (agent != null && !agents.mayRun(agent)) {
            return AssistantReply(if (agents.paused) "All agents are paused. Resume them first." else "${agent.title} is switched off. Switch it on first.")
        }
        val reply = try {
            answer(call)
        } catch (e: BackendException) {
            agent?.let { agents.log(AgentRun(it, clock(), false, e.message.orEmpty(), "Assistant")) }
            return AssistantReply(e.message.orEmpty(), listOf(call.tool.id), call.site?.url)
        }
        agent?.let { agents.log(AgentRun(it, clock(), true, reply.text.lineSequence().first(), "Assistant")) }
        return reply
    }

    private suspend fun answer(call: ToolCall): AssistantReply {
        val now = clock()
        fun reply(text: String, site: Site? = call.site) = AssistantReply(text, listOf(call.tool.id), site?.url)
        return when (call.tool) {
            Tool.HELP -> AssistantReply(HELP)
            Tool.CHECK_ALL -> {
                val checks = actions.check(store.sites())
                val bad = checks.filter { !it.report.state.usable }
                val text = if (bad.isEmpty()) "I checked ${checks.size} websites just now. All of them work."
                else "I checked ${checks.size} websites just now. ${checks.size - bad.size} work.\n" + bad.joinToString("\n") { line(it.site, it.report) }
                reply(text, bad.firstOrNull()?.site)
            }
            Tool.CHECK_SITE, Tool.EXPLAIN_SITE -> {
                val report = actions.check(listOf(call.site!!)).firstOrNull()?.report
                    ?: return reply("The check of ${call.site.name} could not finish.")
                reply(describe(call.site, report, detailed = call.tool == Tool.EXPLAIN_SITE))
            }
            Tool.WHAT_IS_DOWN -> {
                val states = store.sites().map { it to store.latestDoctorReport(it.url) }
                val bad = states.filter { (_, r) -> r != null && r.displayState(now, store.intervalMinutes).let { it.measurable && !it.usable } }
                val unknown = states.count { (_, r) -> r == null || !r.displayState(now, store.intervalMinutes).measurable }
                val note = if (unknown > 0) "\n$unknown websites have no current result. Ask me to check all websites." else ""
                reply((if (bad.isEmpty()) "No website is failing in the latest checks." else bad.joinToString("\n") { line(it.first, it.second!!) }) + note, bad.firstOrNull()?.first)
            }
            Tool.SLOWEST -> {
                val timed = store.sites().mapNotNull { site ->
                    store.latestDoctorReport(site.url)?.takeIf { it.displayState(now, store.intervalMinutes).usable }?.let { site to it.responseMs }
                }.sortedByDescending { it.second }
                if (timed.isEmpty()) reply("There are no current results yet. Ask me to check all websites.")
                else reply("Slowest homepages in the latest checks:\n" + timed.take(3).joinToString("\n") { "${it.first.name}: ${it.second} ms" }, timed.first().first)
            }
            Tool.INCIDENTS -> {
                val list = store.incidents().filter { call.site == null || it.siteUrl == call.site.url }.take(5)
                reply(if (list.isEmpty()) "No incidents are recorded." else list.joinToString("\n") {
                    "${it.siteName}: ${it.title} (${if (it.active) "open" else "resolved"})"
                }, list.firstOrNull()?.let { i -> store.sites().firstOrNull { it.url == i.siteUrl } })
            }
            Tool.INSPECT -> reply(actions.inspect(call.site!!, call.view))
            Tool.DATABASE -> reply(actions.database())
            Tool.WORKFLOWS -> reply(actions.workflows())
            Tool.REPORT -> reply(Briefing.write(store, now))
            Tool.LEADS -> leads(now)
            Tool.POSTS -> AssistantReply("Continue there to write the posts with your AI. You read and approve them before anything is posted.", listOf(call.tool.id), open = "posts:${call.words}")
            Tool.CAMPAIGN -> campaign(call.product, now)
            Tool.ADVERTISEMENT -> AssistantReply(
                if (call.product == null) "Open the designer and choose what to advertise." else "The designer is ready for ${call.product.name}. Look at the text before you share it.",
                listOf(call.tool.id), open = "ads:${call.product?.id.orEmpty()}",
            )
            Tool.BUSINESS -> {
                if (sales == null || marketing == null) return reply("The business numbers are not available here.")
                val areas = BusinessHealth.areas(store, sales, marketing, emptyMap(), null, now).filter { it.name != "Domains and certificates" && it.name != "Backup" }
                reply(areas.joinToString("\n") { a -> "${a.name}: ${a.facts.joinToString(". ")}." + a.actions.joinToString("") { "\n  To do: $it" } })
            }
            Tool.OPPORTUNITIES -> {
                val best = OpportunityAgent.rank(marketing?.products().orEmpty(), sales?.leads().orEmpty(), counts(), now).take(3)
                AssistantReply(best.joinToString("\n") { "${it.idea.name}, ${it.score} of 100${if (it.hasEvidence) "" else ", an estimate only"}. Next: ${it.next}" }, listOf(call.tool.id), open = "ideas")
            }
        }
    }

    private fun leads(now: Long): AssistantReply {
        val all = sales?.leads().orEmpty()
        val open = all.filter { it.stage.open }
        val today = all.filter { now - it.createdAt < DAY_MS }
        val due = sales?.due(now).orEmpty()
        if (all.isEmpty()) return AssistantReply("There are no leads yet.", listOf(Tool.LEADS.id), open = "leads")
        val text = buildList {
            add("${today.size} new in the last 24 hours, ${open.size} open in total.")
            if (due.isNotEmpty()) add("Follow up now: ${due.take(5).joinToString { it.name }}.")
            open.sortedByDescending { LeadScore.score(it, now) }.take(3).forEach { add("${it.name}: ${it.stage.label}, score ${LeadScore.score(it, now)}") }
        }
        return AssistantReply(text.joinToString("\n"), listOf(Tool.LEADS.id), open = "leads")
    }

    /** Writes drafts on this phone. Nothing is approved or sent. */
    private fun campaign(product: Product?, now: Long): AssistantReply {
        val store = marketing ?: return AssistantReply("Campaigns are not available here.")
        val products = store.products()
        if (product == null) return AssistantReply("For which software? Say for example: Create a campaign for ${products.firstOrNull()?.name ?: "my software"}.\nYour list: ${products.joinToString { it.name }}")
        val c = CampaignWriter.create(product, store.company, "", "", listOf(Language.ENGLISH), 30, now)
        store.saveCampaign(c)
        return AssistantReply("A 30-day campaign for ${product.name} is ready with ${c.assets.size} drafts. Read and approve each text before you use it.", listOf(Tool.CAMPAIGN.id), open = "campaign:${c.id}")
    }

    private fun line(site: Site, report: DoctorReport) = "${site.name}: ${report.headline}"

    private fun describe(site: Site, report: DoctorReport, detailed: Boolean): String = buildString {
        append("${site.name} is ${report.state.label.lowercase()}")
        report.score?.let { append(", score $it of 100") }
        append(".")
        report.findings.filter { !it.healthy }.forEach { append("\n${it.component}: ${it.detail}") }
        val diagnosis = report.diagnosis
        if (diagnosis != null) {
            append("\nConfirmed: ${diagnosis.confirmed}")
            diagnosis.suspected?.let { append("\nPossible cause, not confirmed: $it") }
            diagnosis.nextStep?.let { append("\nNext step: $it") }
        } else if (detailed) {
            append("\nI found no problem just now:")
            report.findings.forEach { append("\n${it.component}: ${it.detail}") }
        }
    }

    companion object {
        private const val DAY_MS = 86_400_000L
        const val HELP = "You can ask me:\n" +
            "Check all my websites\nWhy is my restaurant menu not loading?\nInspect the restaurant on OnePlus 7\n" +
            "Which website is slow?\nCheck my databases\nShow recent incidents\nShow deployment failures\nGenerate my report\n" +
            "Post about my QR menu on LinkedIn\nShow today's leads\nCreate a campaign for my QR menu\nGenerate an advertisement\nBusiness report\nBusiness opportunities\n" +
            "எல்லா website-உம் வேலை செய்கிறதா?"
    }
}
