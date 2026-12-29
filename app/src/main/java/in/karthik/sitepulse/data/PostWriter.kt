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

    /** Why the last call ended before all ideas were written. */
    var stopped: String? = null
        private set

    private data class Plan(val feature: String?, val scene: String, val message: String)

    fun write(order: PostOrder, progress: (Int) -> Unit = {}): List<PostIdea> {
        progress(0)
        stopped = null
        val done = mutableListOf<PostIdea>()
        plan(order).forEachIndexed { i, p ->
            if (i > 0) progress(i)
            try {
                done += idea(order, p, done.flatMap { it.texts.values })
            } catch (e: Exception) { // for example a free limit that ends in the middle of the week
                if (done.isEmpty()) throw e
                stopped = e.message
                return done
            }
        }
        return done
    }

    /** Chooses a different feature and scene for each idea first. Otherwise a model tells its favourite story every day. */
    private fun plan(order: PostOrder): List<Plan> {
        val features = order.product?.features.orEmpty()
        val different = minOf(order.ideas, features.size)
        var hint = ""
        repeat(2) {
            val found = read(ask(PLANNER, facts(order, features.mapIndexed { i, f -> "${i + 1}. $f" }) + "\n\nPlan ${order.ideas} ideas:\n" + (0 until order.ideas).joinToString("\n") { "Idea ${it + 1}: ${ANGLES[it % ANGLES.size]}" } + hint))
                ?.optJSONArray("ideas")?.objects()?.map { Plan(features.getOrNull(it.optInt("feature") - 1), tidy(it.optString("scene")).take(400), tidy(it.optString("message")).take(200)) }.orEmpty()
            val bad = found.flatMap { claims("${it.scene} ${it.message}", facts(order)) + missingFeatures("${it.scene} ${it.message}", order) }.distinct()
            if (found.size == order.ideas && found.mapNotNull { it.feature }.toSet().size >= different && bad.isEmpty()) return found
            hint = "\n\nPlan again: exactly ${order.ideas} ideas, each with another feature number. ${bad.joinToString("; ")}"
        }
        return (0 until order.ideas).map { Plan(features.getOrNull(it % maxOf(features.size, 1)), "", "") }
    }

    private fun idea(order: PostOrder, plan: Plan, written: List<String>): PostIdea {
        val facts = facts(order, listOfNotNull(plan.feature))
        val question = facts + (if (plan.scene.isEmpty()) "" else "\n\nScene: ${plan.scene}\nMessage: ${plan.message}") + "\n\nWrite in ${tongue(order.language)}."
        val good = mutableMapOf<Network, String>()
        var faults = emptyMap<Network, List<String>>()
        var headline = ""; var subline = ""
        var hint = ""
        repeat(attempts) {
            val missing = order.networks - good.keys
            if (missing.isEmpty()) return@repeat
            val answer = read(ask(system(order.language, missing), question + hint))
            if (answer == null) { hint = "\n\nYour last answer was not a JSON object. Answer only with the JSON object."; faults = missing.associateWith { listOf("no usable answer") }; return@repeat }
            val texts = missing.associateWith { withTags(tidy(answer.optString(it.id)), it, order) }
            faults = texts.mapValues { (network, text) -> faults(text, network, facts, order.language) + missingFeatures(text, order) + sameStart(text, written + good.values + texts.filterKeys { k -> k.ordinal < network.ordinal }.values) }.filterValues { it.isNotEmpty() }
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
            "juggling", "slip through the cracks", "headache", "moving parts", "a drain on", "eats into", "how do you currently", "how do you handle", "gone are the days", "imagine a world",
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

        fun facts(o: PostOrder, features: List<String> = o.product?.features.orEmpty()): String = buildList {
            add("What the owner wants: ${o.prompt.trim()}")
            if (o.company.name.isNotBlank()) add("Company: ${o.company.name}")
            o.product?.let { p ->
                add("Product: ${p.name}"); add("For: ${p.audience}"); add("Problem it solves: ${p.problem}")
                if (features.isNotEmpty()) add("What it really does:\n" + features.joinToString("\n") { "- $it" })
                if (p.planned.isNotEmpty()) add("Does NOT exist yet, never mention or hint at it:\n" + p.planned.joinToString("\n") { "- $it" })
            }
            o.liked?.let { add("An earlier post that readers liked. Learn from its tone and rhythm, do not reuse its sentences or facts:\n\"\"\"\n${it.take(900)}\n\"\"\"") }
        }.joinToString("\n")

        private fun tongue(language: Language) = when (language) {
            Language.TANGLISH -> "Tanglish: spoken Tamil written in Latin letters, mixed with everyday English words. Example: \"Customer ketta dish theerndhu pochu, waiter kitchen-ku thirumba odraaru\". Not English"
            Language.TAMIL -> "simple spoken Tamil in Tamil letters. Keep English words that people really use, such as menu, phone or QR code"
            else -> "simple, natural ${language.label}"
        }

        private val PLANNER = """You plan social media posts for the owner of a small software company.
For each idea choose the feature that matters to this reader, and leave out features that make no sense for them, such as a language that people in that place do not speak.
Every idea needs another feature, another person and another moment of the day.
"scene": one concrete moment in the reader's ordinary day, in two short sentences. It happens in general. Nobody watched it, and it is not a true story.
"message": what the reader should remember, in one sentence, only from this feature.
Do not invent numbers, prices, customers or features.
Answer only with this JSON object: {"ideas": [{"feature": number, "scene": "text", "message": "text"}]}"""

        fun system(language: Language, networks: Set<Network>): String {
            return """You write social media posts for the owner of a small software company. You sound like a person who has worked in the reader's business, talking to a colleague. Never like an advertisement.
Language: ${tongue(language)}.

Rules:
- Use only the facts you are given. Do not invent numbers, prices, customers, quotes, results, dates or features.
- The scene happens in general. The writer did not see it. Never write that you watched, saw, met, asked or noticed something.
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
{${networks.sorted().joinToString("") { "\"${it.id}\": \"text\", " }}"headline": "text", "subline": "text"}"""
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
            val lower = text.lowercase()
            TIRED.filter { it in lower }.forEach { add("do not use \"$it\"") }
            if (wrongLanguage(body, language)) add("this is not ${tongue(language)}")
            addAll(claims(text, facts))
        }

        /** Statements that could be untrue. */
        fun claims(text: String, facts: String): List<String> = buildList {
            val lower = " ${text.lowercase()} "; val known = facts.lowercase()
            numbers(text).minus(numbers(facts)).forEach { add("the number $it was invented") }
            PROMISES.filter { it in lower && it.trim() !in known }.forEach { add("\"${it.trim()}\" is a promise nobody made") }
            WITNESS.find(text)?.let { add("\"${it.value}\" claims an experience that nobody had. Describe the scene without a witness") }
            if (Regex("https?://|www\\.").containsMatchIn(text)) add("no links")
            if (Regex("\\[[^\\]]{2,}]|\\{[^}]{2,}\\}").containsMatchIn(text)) add("no placeholders in brackets")
        }

        /** Experiences that the owner never told us. They would be published under his name. */
        private val WITNESS = Regex("(?i)\\bI(?:'ve| have)? (?:just |once |often |recently )?(?:watched|saw|seen|noticed|met|visited|spoke|talked|asked|heard|remember|built|worked)\\b|\\b(?:last|this) (?:week|month|year),? (?:I|we|a customer)\\b|\\b(?:ho visto|ho notato|ho parlato|ho incontrato|la settimana scorsa)\\b|\\b(?:my|a) colleague\\b")

        /** Small words that every real text in the language contains. */
        private val TANGLISH = setOf("la", "panna", "panni", "pannunga", "unga", "illa", "irukku", "irundhu", "oru", "enna", "thaan", "dhaan", "aana", "adhu", "idhu", "ku", "ponga", "varum", "seri", "ellam", "neenga", "namma", "thirumba", "pochu", "vandhu", "mattum", "kitchen-ku")
        private val ITALIAN = setOf("il", "la", "che", "di", "per", "un", "una", "è", "non", "con", "del", "al")

        fun wrongLanguage(text: String, language: Language): Boolean {
            val words = Regex("[\\p{L}\\p{M}]+").findAll(text.lowercase()).map { it.value }.toList()
            if (words.size < 12) return false // too little to tell
            fun share(set: Set<String>) = words.count { it in set } * 100 / maxOf(words.size, 1)
            return when (language) {
                Language.TAMIL -> text.count { it.code in 0x0B80..0x0BFF } * 3 < text.count { it.isLetter() }
                Language.HINDI -> text.count { it.code in 0x0900..0x097F } * 3 < text.count { it.isLetter() }
                Language.TANGLISH -> share(TANGLISH) < 5 || share(setOf("the", "a", "is", "are", "and", "to", "of")) > 12
                Language.ITALIAN -> share(ITALIAN) < 8
                Language.ENGLISH -> share(setOf("the", "a", "is", "are", "and", "to", "of", "you", "your", "it", "in")) < 8
            }
        }

        private fun numbers(t: String) = Regex("\\d+(?:[.,]\\d+)*").findAll(t).map { it.value }.toSet()

        private fun sameStart(text: String, others: Collection<String>): List<String> {
            fun start(t: String) = t.lines().first().lowercase().filter { it.isLetterOrDigit() || it == ' ' }.take(35)
            return if (text.isNotBlank() && others.any { start(it) == start(text) }) listOf("starts like another network's text") else emptyList()
        }

        /** Hashtags are the app's job: too many are cut, the company's name is taken out, and Instagram always gets some. */
        fun withTags(text: String, network: Network, o: PostOrder): String {
            if (text.isBlank()) return text
            val tag = Regex("#[\\p{L}\\p{M}\\p{N}_]+")
            val company = o.company.name.lowercase().filter { it.isLetterOrDigit() }.take(5)
            var tags = tag.findAll(text).map { it.value }.distinctBy { it.lowercase() }.filter { company.length < 5 || company !in it.lowercase() }.toList()
            if (network == Network.INSTAGRAM && tags.size < 3) {
                fun make(words: String) = "#" + words.split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).joinToString("") { w -> w.replaceFirstChar(Char::uppercase) }
                tags = (tags + listOfNotNull(o.product?.id, o.product?.audience, "small business").map(::make)).distinctBy { it.lowercase() }
            }
            // A hashtag inside a sentence stays there as a normal word.
            val lines = text.lines().map { line -> if (tag.replace(line, "").isBlank()) "" else line.replace(Regex("(?:\\s*#[\\p{L}\\p{M}\\p{N}_]+)+\\s*$"), "").replace("#", "") }
            return (tidy(lines.joinToString("\n")) + "\n\n" + tags.take(network.tags).joinToString(" ")).trim()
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
