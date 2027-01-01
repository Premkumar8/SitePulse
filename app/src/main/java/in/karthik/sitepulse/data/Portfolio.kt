package `in`.karthik.sitepulse.data

import java.util.Locale

/** Finished work for a customer. The customer is named only after they allowed it. */
data class Project(
    val id: String,
    val title: String,
    val customer: String = "",
    /** Shown instead of the name, for example "A restaurant in Bari". */
    val description: String = "",
    val mayName: Boolean = false,
    val problem: String = "",
    val solution: String = "",
    val result: String = "",
    val year: String = "",
    /** A monitored website. Its measured numbers can be printed. */
    val siteUrl: String = "",
) {
    val shownCustomer: String get() = if (mayName && customer.isNotBlank()) customer else description.ifBlank { "A customer" }

    /** Names of the texts that would reveal a customer who has not agreed to be named. */
    fun leaks(): List<String> {
        if (mayName || customer.isBlank()) return emptyList()
        // "The Green Leaf Restaurant" is also given away by "Green Leaf", so spaces and signs do not matter.
        fun plain(text: String) = text.lowercase().filter { it.isLetterOrDigit() }
        val name = plain(customer)
        if (name.isEmpty()) return emptyList()
        return listOf("Title" to title, "Description" to description, "Problem" to problem, "Solution" to solution, "Result" to result).filter { name in plain(it.second) }.map { it.first }
    }

    /** Only numbers that Site Pulse measured itself. */
    fun measured(sites: SiteStore, now: Long): String? {
        if (siteUrl.isBlank()) return null
        val uptime = sites.uptime(siteUrl)
        val percent = uptime.percent(30, now) ?: return null
        val speed = uptime.averageMs(30, now)
        return String.format(Locale.ENGLISH, "%.1f%% of the checks in the last 30 days passed", percent) + (speed?.let { ", average response $it ms" } ?: "") + ". Measured by Site Pulse."
    }
}

data class Slide(val headline: String, val text: String = "", val points: List<String> = emptyList(), val button: String = "", val contact: String = "")

/** Builds slides from what the user entered. Missing facts lead to fewer slides and never to invented ones. */
object Decks {
    /** A video turns its pages by itself, so "swipe" and page numbers would confuse. */
    fun forVideo(slides: List<Slide>): List<Slide> = slides.map { s ->
        s.copy(button = if (s.button.startsWith("Swipe")) "" else s.button, contact = if (Regex("""\d+ / \d+""").matches(s.contact)) "" else s.contact)
    }

    private const val POINTS = 5

    fun presentation(product: Product, company: Company, projects: List<Project>): List<Slide> = buildList {
        val contact = contact(company)
        add(Slide(product.name, "For ${product.audience.lowercase()}", contact = contact))
        add(Slide("The problem", product.problem))
        product.features.chunked(POINTS).forEachIndexed { i, part -> add(Slide(if (i == 0) "What it does today" else "What else it does", points = part)) }
        projects.forEach { p -> add(Slide(p.title, (listOf(p.shownCustomer) + listOf("Problem" to p.problem, "What we did" to p.solution, "Result" to p.result).filter { it.second.isNotBlank() }.map { "${it.first}: ${it.second}" }).joinToString("\n"))) }
        add(Slide("How we start", STEPS))
        add(Slide("Shall we look at your business together?", company.tagline, button = "Book a free demo", contact = contact))
    }

    fun carousel(product: Product, company: Company): List<Slide> {
        val contact = contact(company, "\n")
        val slides = buildList {
            add(Slide(product.problem, button = "Swipe →"))
            add(Slide(product.name, "Made for ${product.audience.lowercase()}"))
            // Instagram allows 10 pictures in posts of every account.
            product.features.take(6).forEach { add(Slide(it)) }
            add(Slide("How we start", STEPS))
            add(Slide("See it before you decide", "The demo takes 10 minutes and is free.", button = "Send us a message", contact = contact))
        }
        return slides.mapIndexed { i, s -> if (i == slides.lastIndex) s else s.copy(contact = "${i + 1} / ${slides.size}") }
    }

    private val STEPS = "1. A short demo\n2. A written quotation\n3. Setup and training"
    private fun contact(c: Company, separator: String = "  ·  ") = listOf(c.phone, c.email, c.website.removePrefix("https://").trimEnd('/')).filter { it.isNotBlank() }.joinToString(separator)
}
