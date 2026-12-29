package `in`.karthik.sitepulse.data

import org.json.JSONException
import org.json.JSONObject

enum class Network(val id: String, val label: String, val words: IntRange, val tags: Int, val rule: String) {
    LINKEDIN("linkedin", "LinkedIn", 60..190, 3, "80 to 150 words in short paragraphs. For owners and managers. Tell the scene, then the thought behind it. At most 3 hashtags."),
    FACEBOOK("facebook", "Facebook", 25..120, 2, "40 to 80 words. Like one shop owner tells another over coffee. At most 2 hashtags, in the last line."),
    INSTAGRAM("instagram", "Instagram", 20..120, 8, "The first line has at most 8 words from the scene. Then 30 to 60 words that tell the rest of the scene, in short paragraphs. 5 to 8 specific hashtags in the last line."),
}

/** [avoid] are ideas that do not exist yet. [liked] is an own post that people reacted to, used for its style only. */
data class PostOrder(
    val prompt: String, val product: Product?, val company: Company, val language: Language, val networks: Set<Network>, val ideas: Int, val liked: String? = null,
)

/** One idea in a version for each network, and the words for its picture. [dropped] says why a version is missing. */
data class PostIdea(val texts: Map<Network, String>, val headline: String, val subline: String, val dropped: Map<Network, List<String>>)

/** Turns one sentence into posts. [ask] is the owner's AI provider. Nothing is posted here. */
class PostWriter(private val attempts: Int = 3, private val ask: (system: String, user: String) -> String) {

    fun write(order: PostOrder, progress: (Int) -> Unit = {}): List<PostIdea> {
        val used = mutableListOf<String>()
        return (0 until order.ideas).map { i -> progress(i); idea(order, i, used) }
    }

    private fun idea(order: PostOrder, number: Int, used: MutableList<String>): PostIdea {
        val facts = facts(order)
        val question = facts + "\n\nIdea ${number + 1}: ${ANGLES[number % ANGLES.size]}" +
            if (used.isEmpty()) "" else "\n\nAlready written this week. Choose another scene and another message:\n" + used.joinToString("\n") { "- $it" }
        val good = mutableMapOf<Network, String>()
        var faults = emptyMap<Network, List<String>>()
        var headline = ""; var subline = ""
        var hint = ""
        repeat(attempts) {
            val missing = order.networks - good.keys
            if (missing.isEmpty()) return@repeat
            val answer = read(ask(system(order.language, missing), question + hint))
            if (answer == null) { hint = "\n\nYour last answer was not a JSON object. Answer only with the JSON object."; faults = missing.associateWith { listOf("no usable answer") }; return@repeat }
            if (used.size == number) used += listOf(answer.optString("scene"), answer.optString("message")).filter { it.isNotBlank() }.joinToString(" Message: ").ifEmpty { "Idea ${number + 1}" }.take(300)
            val texts = missing.associateWith { tidy(answer.optString(it.id)) }
            faults = texts.mapValues { (network, text) -> faults(text, network, facts, order.language) + missingFeatures(text, order) + sameStart(text, good.values + texts.filterKeys { k -> k.ordinal < network.ordinal }.values) }.filterValues { it.isNotEmpty() }
            good += texts.filterKeys { it !in faults }
            // The words of the picture follow the same rules as the texts.
            val h = tidy(answer.optString("headline")).lines().first(); val s = tidy(answer.optString("subline")).lines().first()
            if (headline.isEmpty() && h.length in 3..60 && claims(h, facts).isEmpty() && missingFeatures(h, order).isEmpty()) headline = h
            if (subline.isEmpty() && s.length in 3..110 && claims(s, facts).isEmpty() && missingFeatures(s, order).isEmpty()) subline = s
            hint = "\n\nWrite again. Your last version was refused:\n" + faults.entries.joinToString("\n") { "${it.key.id}: ${it.value.joinToString("; ")}" }
        }
        return PostIdea(good.toSortedMap().mapValues { (network, text) -> signed(text, network, order) }, headline.ifEmpty { order.product?.name ?: order.company.name }, subline, faults.filterKeys { it !in good })
    }

    companion object {
        /** Different ways into the same subject, so that a week does not sound like one text. */
        private val ANGLES = listOf(
            "Start with a small moment that the reader knows from an ordinary working day. Describe it as something that happens in general, not as a true story. Then show what changes.",
            "Teach one useful thing that helps even a reader who never buys. Mention the product only near the end, in one sentence.",
            "Take one single feature and show step by step how a task gets shorter with it.",
            "Ask an honest question about how the reader does this today, and give your own short opinion on it.",
            "Name one thing that people wrongly believe about this subject, and explain calmly what is true.",
        )

        /** Words that make a text sound like advertising from a machine. */
        val TIRED = listOf(
            "unlock", "elevate", "game-changer", "game changer", "revolution", "seamless", "in today's", "fast-paced", "cutting-edge", "next level", "look no further", "say goodbye",
            "supercharge", "effortless", "transform your", "boost your", "streamline", "leverage", "empower", "harness", "delve", "ever-evolving", "digital age", "digital world", "hassle-free", "hassle", "stay ahead",
            "juggling", "slip through the cracks", "headache", "moving parts", "a drain on", "eats into", "how do you currently", "gone are the days", "imagine a world",
        )

        /** Allowed only when the owner wrote them. */
        private val PROMISES = listOf(
            "guarantee", "free trial", "for free", "discount", "limited time", "limited offer", "last chance", "number one", "#1 ", "the best ", "most trusted", "award", "our customers say", "our clients say", "trusted by",
            "case study", "proven", "% off", "double your", "money back", "risk-free",
        )

        /** Subjects that customers understand as a feature. The first word of each group is looked up in the owner's lists. */
        private val SUBJECTS = listOf(
            listOf("price", "prezz", "விலை", "कीमत"), listOf("payment", "pagament", "கட்டண"), listOf("delivery", "consegn"), listOf("booking", "prenotazion"), listOf("invoice", "fattur"), listOf("loyalty", "fedelt"),
        )

        /** A text must not talk about something that the owner only plans. Customers would ask for it. */
        fun missingFeatures(text: String, o: PostOrder): List<String> {
            val planned = o.product?.planned.orEmpty().joinToString(" ").lowercase()
            val real = (o.product?.features.orEmpty() + o.prompt).joinToString(" ").lowercase()
            return SUBJECTS.filter { it[0] in planned && it.none { w -> w in real } && it.any { w -> w in text.lowercase() } }.map { "do not speak about ${it[0]}s, the product does not have that yet" }
        }

        fun facts(o: PostOrder): String = buildList {
            add("What the owner wants: ${o.prompt.trim()}")
            if (o.company.name.isNotBlank()) add("Company: ${o.company.name}")
            o.product?.let { p ->
                add("Product: ${p.name}"); add("For: ${p.audience}"); add("Problem it solves: ${p.problem}")
                if (p.features.isNotEmpty()) add("What it really does:\n" + p.features.joinToString("\n") { "- $it" })
                if (p.planned.isNotEmpty()) add("Does NOT exist yet, never mention or hint at it:\n" + p.planned.joinToString("\n") { "- $it" })
            }
            o.liked?.let { add("An earlier post that readers liked. Learn from its tone and rhythm, do not reuse its sentences or facts:\n\"\"\"\n${it.take(900)}\n\"\"\"") }
        }.joinToString("\n")

        fun system(language: Language, networks: Set<Network>): String {
            val tongue = when (language) {
                Language.TANGLISH -> "Tanglish: spoken Tamil in Latin letters mixed with everyday English words, the way people in Tamil Nadu write on WhatsApp"
                Language.TAMIL -> "simple spoken Tamil in Tamil letters. Keep English words that people really use, such as menu, phone or QR code"
                else -> "simple, natural ${language.label}"
            }
            return """You write social media posts for the owner of a small software company. You sound like a person who has worked in the reader's business, talking to a colleague. Never like an advertisement.
Language: $tongue.

First decide, in the JSON:
- "scene": one concrete moment in the reader's day, with a place, a person and a small problem.
- "message": the one thing the reader should remember. It uses only ONE feature.
Then write every post from this scene and this message.

Rules:
- Use only the facts you are given. Do not invent numbers, prices, customers, quotes, results, dates or features.
- Leave out facts that do not matter to this reader. Example: a language that people in that place do not speak.
- The first sentence shows the scene. It does not name the product and does not explain why something is a problem.
- Never list features. Never write a row of short slogans. Write sentences that belong together.
- Say plainly what happens. Leave out judgements such as frustrating, expensive, simple, perfect.
- End with something a reader can answer in five words, or simply stop. No general questions.
- Never use: ${TIRED.take(18).joinToString()}.
- No links, phone numbers or placeholders. The app adds the contact line. No hashtag with the company's name.
- No markdown. At most 1 emoji, none on LinkedIn.
- Each network gets its own text with a different opening.

Networks:
${networks.sorted().joinToString("\n") { "- ${it.id}: ${it.rule}" }}

This is the tone, for another business (a bicycle workshop). Do not copy its words:
"${EXAMPLE.replace("\n", " ")}"

For the picture: "headline" is 3 to 7 words from the scene, "subline" is one short sentence with the message.

Answer only with this JSON object, with \n for line breaks inside texts:
{"scene": "text", "message": "text", ${networks.sorted().joinToString("") { "\"${it.id}\": \"text\", " }}"headline": "text", "subline": "text"}"""
        }

        private const val EXAMPLE = "Saturday, ten past nine. Three people stand at the counter and all ask the same thing: is my bike ready? " +
            "Marco wipes his hands, walks to the back, checks the tag, walks out again. Three times. Now the workshop sends one message when a repair is done. " +
            "The people who stand at the counter on Saturday are there to pick up, not to ask. What do your customers ask you most before ten?"

        /** Null when there is no JSON object in the answer. */
        fun read(answer: String): JSONObject? {
            val from = answer.indexOf('{'); val to = answer.lastIndexOf('}')
            if (from < 0 || to < from) return null
            return try { JSONObject(answer.substring(from, to + 1)) } catch (e: JSONException) { null }
        }

        fun tidy(text: String): String = text.replace("\\n", "\n").replace("**", "").replace("__", "").replace(Regex("(?m)^#{1,3} +"), "").replace(Regex(" *\n *"), "\n").replace(Regex("\n{3,}"), "\n\n").trim()

        /** Reasons to refuse a text. They are sent back to the AI, so each one says what to change. */
        fun faults(text: String, network: Network, facts: String, language: Language): List<String> = buildList {
            if (text.isBlank()) { add("the text is missing"); return@buildList }
            val body = text.replace(Regex("#[\\p{L}\\p{M}\\p{N}_]+"), "")
            val words = Regex("[\\p{L}\\p{M}\\p{N}'’-]+").findAll(body).count()
            // Tamil joins several words into one, so the lower limit is lower there.
            val least = if (language == Language.TAMIL) network.words.first / 2 else network.words.first
            if (words < least) add("too short, $words words")
            if (words > network.words.last) add("too long, $words words, at most ${network.words.last}")
            val tags = Regex("#[\\p{L}\\p{M}\\p{N}_]+").findAll(text).count()
            if (tags > network.tags) add("$tags hashtags, at most ${network.tags}")
            val lower = text.lowercase()
            TIRED.filter { it in lower }.forEach { add("do not use \"$it\"") }
            addAll(claims(text, facts))
        }

        /** Statements that could be untrue. */
        fun claims(text: String, facts: String): List<String> = buildList {
            val lower = " ${text.lowercase()} "; val known = facts.lowercase()
            numbers(text).minus(numbers(facts)).forEach { add("the number $it was invented") }
            PROMISES.filter { it in lower && it.trim() !in known }.forEach { add("\"${it.trim()}\" is a promise nobody made") }
            if (Regex("https?://|www\\.").containsMatchIn(text)) add("no links")
            if (Regex("\\[[^\\]]{2,}]|\\{[^}]{2,}\\}").containsMatchIn(text)) add("no placeholders in brackets")
        }

        private fun numbers(t: String) = Regex("\\d+(?:[.,]\\d+)*").findAll(t).map { it.value }.toSet()

        private fun sameStart(text: String, others: Collection<String>): List<String> {
            fun start(t: String) = t.lines().first().lowercase().filter { it.isLetterOrDigit() || it == ' ' }.take(35)
            return if (text.isNotBlank() && others.any { start(it) == start(text) }) listOf("starts like another network's text") else emptyList()
        }

        /** Adds the owner's contact before the hashtags. It never goes through the AI. */
        private fun signed(text: String, network: Network, o: PostOrder): String {
            val link = o.product?.link?.takeIf { it.startsWith("https://") }?.let { CampaignWriter.tracked(it, network.id, o.product.name) } ?: o.company.website.takeIf { it.startsWith("https://") }
            val contact = listOfNotNull(link.takeIf { network != Network.INSTAGRAM }, o.company.phone.takeIf { it.isNotBlank() && network != Network.LINKEDIN }?.let { "WhatsApp: $it" }).joinToString("\n")
            if (contact.isEmpty()) return text
            val lines = text.lines()
            val tags = lines.takeLastWhile { it.isBlank() || it.trim().startsWith("#") }
            return (lines.dropLast(tags.size).joinToString("\n").trim() + "\n\n" + contact + "\n\n" + tags.joinToString("\n").trim()).trim()
        }

        /** The own post with the most reactions, once there are enough to compare. */
        fun liked(posts: List<Pair<String, Int>>): String? = posts.takeIf { it.size >= 3 }?.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first

        /** Days after today, spread over a week. */
        fun days(ideas: Int): List<Int> = when (ideas) { 1 -> listOf(1); 2 -> listOf(1, 4); 3 -> listOf(1, 3, 5); else -> (1..ideas).toList() }
    }
}
