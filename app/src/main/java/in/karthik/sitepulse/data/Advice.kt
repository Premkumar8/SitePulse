package `in`.karthik.sitepulse.data

data class Advice(val title: String, val reason: String)

/** Recommendations from the user's own numbers. Every one names the number it comes from, and without data there is none. */
object MarketingAdvice {
    private const val DAY = 86_400_000L

    fun from(marketing: MarketingStore, sales: SalesStore, now: Long): List<Advice> = buildList {
        val leads = sales.leads()
        val campaigns = marketing.campaigns()
        val products = marketing.products()
        val recent = campaigns.filter { it.startedAt >= now - 30 * DAY }

        val quiet = leads.filter { (it.stage == Stage.PROPOSAL || it.stage == Stage.NEGOTIATION) && now - (it.notes.maxOfOrNull { n -> n.at } ?: it.createdAt) > 7 * DAY }
        if (quiet.isNotEmpty()) add(Advice("Call ${quiet.take(3).joinToString { it.name }}", "${count(quiet.size, "proposal")} without contact for more than a week. These customers are closer to buying than new ones."))

        val approved = campaigns.sumOf { c -> c.assets.count { it.status == AssetStatus.APPROVED && it.day > 0 } }
        if (approved > 0) add(Advice("Post what is ready", "${count(approved, "approved text")} not marked as posted."))

        // A product needs at least two enquiries before one of them says anything.
        val asked = leads.filter { it.product.isNotBlank() }.groupingBy { it.product }.eachCount().maxByOrNull { it.value }
        if (asked != null && asked.value >= 2 && recent.none { it.productName == asked.key }) {
            add(Advice("Start a campaign for ${asked.key}", "${asked.value} of your ${count(leads.size, "lead")} asked for it, and it had no campaign in the last 30 days."))
        } else if (campaigns.isEmpty()) {
            products.filter { it.features.isNotEmpty() }.maxByOrNull { it.features.size }?.let {
                add(Advice("Start your first campaign, for example for ${it.name}", "There is no campaign yet. This product has ${it.features.size} confirmed features to talk about."))
            }
        }

        val won = leads.filter { it.stage == Stage.WON }
        if (won.isNotEmpty() && marketing.projects().isEmpty()) add(Advice("Write your first case study", "${count(won.size, "customer")} won, but the portfolio is empty. Ask the customer for permission first."))

        val bare = products.filter { it.features.isEmpty() }
        if (bare.isNotEmpty()) add(Advice("Add features to ${bare.joinToString { it.name }}", "Without confirmed features their texts stay general."))
    }

    private fun count(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
}

/** Announcements of new versions. The user chooses and rewords the lines, because commit messages are written for programmers. */
object Announcement {
    private val INTERNAL = Regex("^(merge|bump|revert|wip)\\b|^(test|tests|ci|docs|chore|refactor|build|style)(\\(.*\\))?:|\\b(ci|tracker|trackers|readme|workflow|lint|unit test|tests)\\b", RegexOption.IGNORE_CASE)

    /** Commit titles that may matter to customers, without duplicates. */
    fun candidates(commits: List<RepoCommit>): List<String> = commits.map { it.message }
        .filter { "[skip ci]" !in it && !INTERNAL.containsMatchIn(it) }
        .map { it.replace(Regex("^(feat|fix|perf)(\\(.*?\\))?:\\s*", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*\\[[^]]*]|\\s*\\(#\\d+\\)"), "").trim() }
        .filter { it.isNotEmpty() }.map { it.replaceFirstChar(Char::uppercase) }.distinct()

    fun write(product: Product, company: Company, news: List<String>): String {
        val lines = news.map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.isNotEmpty())
        val contact = listOf(CampaignWriter.whatsApp(company, product.name)?.let { "WhatsApp: $it" } ?: company.phone, company.website).filter { it.isNotBlank() }
        return "New in ${product.name}\n\n" + lines.joinToString("\n") { "✓ $it" } + "\n\nWould you like to see it? Write to us.\n" + contact.joinToString("\n") +
            (if (company.name.isBlank()) "" else "\n\n" + listOf(company.name, company.tagline).filter { it.isNotBlank() }.joinToString("\n"))
    }
}
