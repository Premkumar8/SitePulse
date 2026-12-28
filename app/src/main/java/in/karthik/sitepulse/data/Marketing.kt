package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Something the user sells. [features] must be true today, because campaigns repeat them as facts. */
data class Product(
    val id: String,
    val name: String,
    val audience: String,
    val problem: String,
    val features: List<String>,
    val link: String = "",
)

/** The user's own business, printed on ads, campaigns and proposals. */
data class Company(val name: String = "", val phone: String = "", val email: String = "", val website: String = "", val address: String = "", val taxId: String = "")

enum class Language(val label: String) { ENGLISH("English"), TAMIL("Tamil"), TANGLISH("Tanglish"), HINDI("Hindi"), ITALIAN("Italian") }

enum class AssetType(val label: String) {
    STRATEGY("Strategy"), PERSONAS("Customer personas"), FACEBOOK("Facebook post"), INSTAGRAM("Instagram post"), LINKEDIN("LinkedIn post"),
    VIDEO("Video script"), BROCHURE("Brochure text"), LANDING("Landing page"), PITCH("Sales pitch"), FOLLOW_UP("Follow-up message"),
}

enum class AssetStatus(val label: String) { DRAFT("Draft"), APPROVED("Approved"), REJECTED("Rejected"), POSTED("Posted by you") }

data class Asset(
    val id: Int,
    val type: AssetType,
    val language: Language,
    val text: String,
    /** Day of the campaign, starting at 1. 0 for material without a date. */
    val day: Int = 0,
    val variant: Int = 0,
    val status: AssetStatus = AssetStatus.DRAFT,
)

data class Campaign(
    val id: String,
    val productId: String,
    val productName: String,
    val audience: String,
    val place: String,
    val languages: List<Language>,
    val days: Int,
    val startedAt: Long,
    val assets: List<Asset>,
)

/** Writes campaigns from templates. Nothing is sent anywhere, and nothing costs money. */
object CampaignWriter {
    private const val FACEBOOK = 10
    private const val INSTAGRAM = 10
    private const val LINKEDIN = 5
    private const val VIDEOS = 3

    fun create(product: Product, company: Company, audience: String, place: String, languages: List<Language>, days: Int, now: Long): Campaign {
        val langs = languages.ifEmpty { listOf(Language.ENGLISH) }
        val assets = mutableListOf<Asset>()
        fun add(type: AssetType, language: Language, variant: Int, day: Int = 0) {
            assets += Asset(assets.size + 1, type, language, write(type, language, variant, day, product, company, audience, place), day, variant)
        }
        add(AssetType.STRATEGY, Language.ENGLISH, 0)
        add(AssetType.PERSONAS, Language.ENGLISH, 0)
        // Posts are spread over the whole campaign, so that no day is crowded.
        val posts = buildList {
            repeat(FACEBOOK) { add(AssetType.FACEBOOK to it) }
            repeat(INSTAGRAM) { add(AssetType.INSTAGRAM to it) }
            repeat(LINKEDIN) { add(AssetType.LINKEDIN to it) }
        }.sortedBy { (type, i) -> (i + 0.5) / when (type) { AssetType.LINKEDIN -> LINKEDIN; else -> FACEBOOK } }
        posts.forEachIndexed { index, (type, i) ->
            // LinkedIn stays in English, the language of business contacts there.
            val language = if (type == AssetType.LINKEDIN) Language.ENGLISH else langs[i % langs.size]
            add(type, language, if (type == AssetType.INSTAGRAM) i + 5 else i, 1 + index * days / posts.size)
        }
        repeat(VIDEOS) { add(AssetType.VIDEO, langs[it % langs.size], it) }
        langs.forEach { add(AssetType.PITCH, it, 0) }
        langs.forEach { language -> repeat(3) { add(AssetType.FOLLOW_UP, language, it) } }
        add(AssetType.BROCHURE, Language.ENGLISH, 0)
        add(AssetType.LANDING, Language.ENGLISH, 0)
        return Campaign("c$now", product.id, product.name, audience, place, langs, days, now, assets)
    }

    /** Another version of the same asset. Edited text is replaced. */
    fun rewrite(asset: Asset, product: Product, company: Company, campaign: Campaign): Asset {
        val variant = asset.variant + 1
        return asset.copy(
            text = write(asset.type, asset.language, variant, asset.day, product, company, campaign.audience, campaign.place),
            variant = variant, status = AssetStatus.DRAFT,
        )
    }

    fun whatsApp(company: Company, product: String): String? {
        val number = company.phone.filter { it.isDigit() }
        // wa.me needs the country code, so a local number would open the wrong chat.
        if (!company.phone.trim().startsWith("+") || number.length < 9) return null
        return "https://wa.me/$number?text=" + encode("Hello, I am interested in $product")
    }

    fun tracked(link: String, source: String, campaign: String): String {
        if (!link.startsWith("https://")) return link
        val separator = if ("?" in link) "&" else "?"
        return "$link${separator}utm_source=${encode(source)}&utm_medium=organic&utm_campaign=${encode(campaign.lowercase().replace(' ', '-'))}"
    }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun write(type: AssetType, language: Language, variant: Int, day: Int, p: Product, c: Company, audience: String, place: String): String {
        val tamil = language == Language.TAMIL
        val who = audience.ifBlank { p.audience }
        val feature = if (p.features.isEmpty()) null else p.features[variant % p.features.size]
        val source = type.name.lowercase()
        val words = CampaignTexts.of(language, p.name, place, feature)
        val contact = buildList {
            if (p.link.isNotBlank()) add(tracked(p.link, source, p.name))
            whatsApp(c, p.name)?.let { add("WhatsApp: $it") }
            if (isEmpty()) add(words?.contact ?: if (tamil) "விவரங்களுக்கு எங்களுக்கு message அனுப்புங்கள்." else "Send us a message to see it.")
        }.joinToString("\n")
        val tags = "#" + p.name.filter { it.isLetterOrDigit() } + " #SmallBusiness" + place.split(",").first().filter { it.isLetterOrDigit() }.let { if (it.isEmpty()) "" else " #$it" }
        val list = p.features.joinToString("\n") { "• $it" }
        return when (type) {
            AssetType.FACEBOOK, AssetType.INSTAGRAM -> {
                val texts = words?.posts ?: if (tamil) tamilPosts(p, who, place, feature) else englishPosts(p, who, place, feature)
                texts[variant % texts.size] + "\n\n" + contact + if (type == AssetType.INSTAGRAM) "\n\n$tags" else ""
            }
            AssetType.LINKEDIN -> linkedIn(p, who, feature).let { it[variant % it.size] } + "\n\n" + contact
            AssetType.VIDEO -> video(p, feature, tamil, words, variant) + "\n" + contact
            AssetType.PITCH ->
                if (words != null) words.pitch
                else if (tamil) "வணக்கம். நாங்கள் ${p.name} உருவாக்குகிறோம்.\n${p.problem}\nஇதற்கான தீர்வை 10 நிமிடத்தில் உங்களுக்கு நேரில் காட்ட விரும்புகிறேன். இந்த வாரம் எந்த நேரம் உங்களுக்கு வசதி?"
                else "Hello, I build ${p.name} for ${who.lowercase()}.\n${p.problem}\n" + (if (list.isEmpty()) "" else "What it does today:\n$list\n") +
                    "I would like to show it to you in 10 minutes, with your own business as the example. Which day this week suits you?"
            AssetType.FOLLOW_UP -> (words?.followUps ?: followUps(p, tamil)).let { it[variant % it.size] }
            AssetType.STRATEGY -> "Goal: demo meetings with ${who.lowercase()}" + (if (place.isBlank()) "" else " in $place") + ".\nBudget: 0. Only your own accounts and direct contacts.\n\n" +
                "Week 1: show the problem. \"${p.problem}\"\nWeek 2: show the product with real screenshots and a short screen recording.\n" +
                "Week 3: answer common doubts and invite people to a demo.\nWeek 4: follow up with everyone who answered.\n\n" +
                "Every day: answer comments and messages the same day, and add each enquiry under Leads.\n" +
                "Measure: enquiries, demos and proposals. Likes do not count."
            AssetType.PERSONAS -> "These are assumptions to test in your first conversations, not research.\n\n" +
                "1. The owner. Decides alone, cares about cost and daily trouble. Show the result first, then the price.\n" +
                "2. The manager. Works with it every day, cares about simple use. Let this person try it in the demo.\n" +
                "3. The next generation. Wants the business to look modern. Often sees your post first and shows it to the owner."
            AssetType.BROCHURE -> "${p.name.uppercase()}\nFor ${who.lowercase()}\n\n${p.problem}\n\n" + (if (list.isEmpty()) "[Add the features under Software catalogue. Only confirmed features belong here.]" else "What you get\n$list") +
                "\n\nHow it starts\n1. A short demo\n2. A written quotation\n3. Setup and training\n\n" + listOf(c.name, c.phone, c.email, c.website).filter { it.isNotBlank() }.joinToString("\n")
            AssetType.LANDING -> landing(p, c, who)
        }
    }

    private fun englishPosts(p: Product, who: String, place: String, feature: String?): List<String> {
        val here = if (place.isBlank()) "" else " in $place"
        return listOf(
            "${p.problem}\n\nWe built ${p.name} to solve exactly this.",
            "A question for ${who.lowercase()}$here: how much time does this cost you every week?\n\n${p.problem}\n\nTell us in the comments.",
            if (feature == null) "Every business works a little differently. We adapt ${p.name} to the way yours works." else "One thing people like to see first in ${p.name}:\n\n$feature",
            "See it before you decide. We show you ${p.name} in 10 minutes, using your own business as the example.",
            "How it works:\n1. We look at how you work today\n2. We show you ${p.name}\n3. You get a written price\n4. We set it up and train your team",
            "\"I am not good with computers.\" We hear this often. If you can use WhatsApp, we can show you ${p.name}.",
            "Before you buy any software, ask these three questions:\n• Who helps me when it stops working?\n• Can I get my data out?\n• What does it cost every year?\n\nAsk us too.",
            if (feature == null) "Still doing it on paper? Let us look at one task that could be easier." else "Small detail, daily use:\n\n$feature\n\nThat is ${p.name}.",
            "You talk directly to the people who write the software. No call centre.",
            "This week we have time for new demos of ${p.name}$here. Send a message with the name of your business.",
        )
    }

    private fun tamilPosts(p: Product, who: String, place: String, feature: String?): List<String> {
        val here = if (place.isBlank()) "" else " ($place)"
        return listOf(
            "உங்கள் தொழிலில் தினமும் நேரம் வீணாகிறதா?\n\n${p.name} அந்த வேலையை எளிதாக்குகிறது.",
            "ஒரு கேள்வி$here: இந்த வேலைக்கு வாரம் எவ்வளவு நேரம் செலவாகிறது?\n\nComment-ல் சொல்லுங்கள்.",
            if (feature == null) "ஒவ்வொரு தொழிலும் வேறு. உங்கள் முறைக்கு ஏற்ப ${p.name} அமைத்துத் தருகிறோம்." else "${p.name} என்ன செய்யும்?\n\n$feature",
            "முதலில் பாருங்கள், பிறகு முடிவு செய்யுங்கள். 10 நிமிடத்தில் ${p.name} demo காட்டுகிறோம்.",
            "எப்படி தொடங்குவது?\n1. உங்கள் தேவையை கேட்கிறோம்\n2. Demo காட்டுகிறோம்\n3. விலையை எழுத்தில் தருகிறோம்\n4. அமைத்து, பயிற்சி தருகிறோம்",
            "\"எனக்கு computer தெரியாது\" என்று நினைக்கிறீர்களா? WhatsApp பயன்படுத்த தெரிந்தால் போதும், நாங்கள் காட்டுகிறோம்.",
            "Software வாங்கும் முன் மூன்று கேள்விகள்:\n• பிரச்சனை வந்தால் யார் உதவுவார்கள்?\n• என் data எனக்கு கிடைக்குமா?\n• வருடத்திற்கு எவ்வளவு செலவு?\n\nஎங்களிடமும் கேளுங்கள்.",
            if (feature == null) "இன்னும் நோட்டில் எழுதுகிறீர்களா? ஒரு வேலையை எளிதாக்கலாம், வாருங்கள்." else "தினமும் பயன்படும் ஒரு வசதி:\n\n$feature",
            "Software எழுதுபவர்களிடமே நேரடியாக பேசுங்கள்.",
            "இந்த வாரம் ${p.name} demo-க்கு நேரம் உள்ளது$here. உங்கள் தொழிலின் பெயருடன் message அனுப்புங்கள்.",
        )
    }

    private fun linkedIn(p: Product, who: String, feature: String?) = listOf(
        "${p.problem}\n\nI kept seeing this with ${who.lowercase()}, so I built ${p.name}. If this sounds familiar, I would like to hear how you handle it today.",
        "What I learned while building ${p.name}: the hard part is not the code. It is understanding how people really work, and leaving out what they do not need." + (feature?.let { "\n\nOne thing that stayed in: $it." } ?: ""),
        "A useful first software project for a small business is one task that hurts every day, not a complete system.\n\nFor ${who.lowercase()}, that is often this one: ${p.problem}",
        "I am looking for ${who.lowercase()} who want to see ${p.name} and tell me honestly what is missing. The demo takes 10 minutes.",
        "Buying software from a small team has one clear advantage: you talk to the person who builds it. It also has a risk: ask for a written agreement about support and your data. I offer both.",
    )

    private fun video(p: Product, feature: String?, tamil: Boolean, words: CampaignTexts?, variant: Int): String {
        val shown = feature ?: "the main screen"
        val (hook, end) = if (words != null) words.hook to words.end else if (tamil) "\"இந்த வேலை தினமும் உங்கள் நேரத்தை எடுக்கிறதா?\"" to "\"Demo பார்க்க message அனுப்புங்கள்.\""
        else "\"${p.problem}\"" to "\"Send us a message for a demo.\""
        return when (variant % 3) {
            0 -> "30 SECONDS: THE PROBLEM\n0–5 s: You, looking at the camera. $hook\n5–12 s: The old way: paper, calls, waiting.\n12–24 s: Screen recording of ${p.name}: $shown.\n24–30 s: $end"
            1 -> "45 SECONDS: SCREEN TOUR\n0–5 s: The phone in your hand with ${p.name} open. $hook\n5–35 s: Three short screen recordings. Start with: $shown. Add one sentence each.\n35–45 s: $end\nUse test data only. Never show a real customer's details."
            else -> "20 SECONDS: BEFORE AND AFTER\n0–8 s: \"Before\" on the left: the task done by hand.\n8–16 s: \"After\" on the right: $shown.\n16–20 s: $end"
        }
    }

    private fun followUps(p: Product, tamil: Boolean) = if (tamil) listOf(
        "வணக்கம், ${p.name} பற்றி கேட்டிருந்தீர்கள். இந்த வாரம் 10 நிமிட demo-க்கு எந்த நேரம் வசதி?",
        "வணக்கம், demo-க்கு பிறகு ஏதாவது கேள்வி உள்ளதா? விலை விவரம் வேண்டுமென்றால் அனுப்புகிறேன்.",
        "வணக்கம், இது என் கடைசி message. பிறகு தேவைப்பட்டால் எப்போது வேண்டுமானாலும் அழைக்கலாம். நன்றி.",
    ) else listOf(
        "Hello, you asked about ${p.name}. Would you have 10 minutes for a demo this week? I can adapt to your opening hours.",
        "Hello, do you have any questions after the demo? If it helps, I will send you a written quotation for exactly what we discussed.",
        "Hello, this is my last message about ${p.name}, so I do not disturb you. If it becomes useful later, just write to me. Thank you for your time.",
    )

    private fun html(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun landing(p: Product, c: Company, who: String): String {
        val button = whatsApp(c, p.name) ?: c.email.takeIf { it.isNotBlank() }?.let { "mailto:$it" }
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${html(p.name)}</title>
<style>
body{font-family:system-ui,sans-serif;margin:0;color:#11283e;line-height:1.6}
header{background:#11283e;color:#fff;padding:4rem 1.5rem}main,header>div{max-width:44rem;margin:auto}main{padding:2rem 1.5rem}
h1{font-size:2.2rem;margin:0 0 1rem}a.button{display:inline-block;background:#34d399;color:#06281c;padding:.9rem 1.6rem;border-radius:2rem;text-decoration:none;font-weight:600}
</style>
</head>
<body>
<header><div><h1>${html(p.name)}</h1><p>${html(p.problem)}</p>${if (button == null) "" else "<a class=\"button\" href=\"${html(button)}\">Book a demo</a>"}</div></header>
<main>
<h2>For ${html(who.lowercase())}</h2>
${if (p.features.isEmpty()) "" else "<ul>\n" + p.features.joinToString("\n") { "<li>${html(it)}</li>" } + "\n</ul>"}
<h2>How it starts</h2>
<ol><li>A short demo</li><li>A written quotation</li><li>Setup and training</li></ol>
<p>${listOf(c.name, c.phone, c.email).filter { it.isNotBlank() }.joinToString("<br>") { html(it) }}</p>
</main>
</body>
</html>"""
    }
}

class MarketingStore(private val kv: KeyValueStore) {
    var company: Company
        get() = kv.get("company")?.let { JSONObject(it) }?.let {
            Company(it.getString("name"), it.getString("phone"), it.getString("email"), it.getString("website"), it.getString("address"), it.getString("taxId"))
        } ?: Company()
        set(c) = kv.put("company", JSONObject().put("name", c.name).put("phone", c.phone).put("email", c.email).put("website", c.website)
            .put("address", c.address).put("taxId", c.taxId).toString())

    fun products(): List<Product> = kv.get("products")?.let { raw ->
        JSONArray(raw).objects().map {
            Product(it.getString("id"), it.getString("name"), it.getString("audience"), it.getString("problem"), it.getJSONArray("features").strings(), it.getString("link"))
        }
    } ?: DEFAULT_PRODUCTS

    fun saveProducts(products: List<Product>) = kv.put("products", JSONArray().also { a ->
        products.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("audience", it.audience).put("problem", it.problem)
                .put("features", JSONArray(it.features)).put("link", it.link))
        }
    }.toString())

    /** Newest first. */
    fun projects(): List<Project> = kv.get("projects")?.let { raw ->
        JSONArray(raw).objects().map {
            Project(it.getString("id"), it.getString("title"), it.getString("customer"), it.getString("description"), it.getBoolean("mayName"),
                it.getString("problem"), it.getString("solution"), it.getString("result"), it.getString("year"), it.getString("siteUrl"))
        }
    } ?: emptyList()

    fun saveProjects(projects: List<Project>) = kv.put("projects", JSONArray().also { a ->
        projects.forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("customer", it.customer).put("description", it.description).put("mayName", it.mayName)
                .put("problem", it.problem).put("solution", it.solution).put("result", it.result).put("year", it.year).put("siteUrl", it.siteUrl))
        }
    }.toString())

    fun campaigns(): List<Campaign> = kv.get("campaigns")?.let { raw ->
        JSONArray(raw).objects().map { o ->
            Campaign(
                o.getString("id"), o.getString("productId"), o.getString("productName"), o.getString("audience"), o.getString("place"),
                o.getJSONArray("languages").strings().map { Language.valueOf(it) }, o.getInt("days"), o.getLong("startedAt"),
                o.getJSONArray("assets").objects().map {
                    Asset(it.getInt("id"), AssetType.valueOf(it.getString("type")), Language.valueOf(it.getString("language")), it.getString("text"),
                        it.getInt("day"), it.getInt("variant"), AssetStatus.valueOf(it.getString("status")))
                },
            )
        }
    } ?: emptyList()

    fun saveCampaign(campaign: Campaign) = save(campaigns().let { all ->
        if (all.any { it.id == campaign.id }) all.map { if (it.id == campaign.id) campaign else it } else listOf(campaign) + all
    })

    fun deleteCampaign(id: String) = save(campaigns().filter { it.id != id })

    private fun save(campaigns: List<Campaign>) = kv.put("campaigns", JSONArray().also { a ->
        campaigns.forEach { c ->
            a.put(JSONObject().put("id", c.id).put("productId", c.productId).put("productName", c.productName).put("audience", c.audience)
                .put("place", c.place).put("languages", JSONArray(c.languages.map { it.name })).put("days", c.days).put("startedAt", c.startedAt)
                .put("assets", JSONArray().also { list ->
                    c.assets.forEach {
                        list.put(JSONObject().put("id", it.id).put("type", it.type.name).put("language", it.language.name).put("text", it.text)
                            .put("day", it.day).put("variant", it.variant).put("status", it.status.name))
                    }
                }))
        }
    }.toString())

    companion object {
        /** Features are listed only where this app or its checks prove them. The others are for the user to fill in. */
        val DEFAULT_PRODUCTS = listOf(
            Product("qr-menu", "Restaurant QR Menu Software", "Restaurant owners", "Printed menus are out of date the day a price changes.",
                listOf("Digital menu with items and categories", "Opens in the guest's phone browser, with no app to install")),
            Product("jewellery-crm", "Jewellery CRM", "Jewellery shop owners", "Customer enquiries get lost between WhatsApp, calls and paper notes.", emptyList()),
            Product("erp", "Custom ERP Development", "Small manufacturers and distributors", "Stock, orders and invoices live in separate Excel files that never agree.", emptyList()),
            Product("site-pulse", "Site Pulse Website Monitoring", "Businesses that depend on their website", "Most owners hear from a customer that their website is down.",
                listOf("Checks that the website really works, not only that it opens", "Explains the problem in plain words", "Alerts on your phone")),
            Product("custom-ai", "Custom AI Software Development", "Business owners with repeated office work", "The same office work is done by hand again every day.", emptyList()),
        )
    }
}

internal fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
