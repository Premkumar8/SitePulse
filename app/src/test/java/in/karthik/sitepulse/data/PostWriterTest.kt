package `in`.karthik.sitepulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostWriterTest {
    private val menu = Catalogue.PRODUCTS.first { it.id == "qr-menu" }
    private val filler = "A guest asks for a dish that is already sold out and the waiter has to walk back to the kitchen again while other tables are waiting for him. "
    private fun words(n: Int, start: String = "") = start + " " + filler.split(" ").let { w -> (0 until n).joinToString(" ") { w[it % w.size] } }
    private val good = mapOf("linkedin" to words(90, "Your waiter says sorry a lot."), "facebook" to words(50, "Sold out again?"), "instagram" to words(40, "Stop reprinting.") + "\n#QRMenu #Restaurant #Bari")
    private fun json(change: Map<String, String> = emptyMap()) = JSONObject(good + mapOf("headline" to "Sold out? Say it once.", "subline" to "Mark a dish in seconds.") + change).toString()
    private fun isPlan(system: String) = "You plan" in system
    private fun plan(n: Int = 1, feature: (Int) -> Int = { it + 1 }) = """{"ideas":[""" + (0 until n).joinToString { """{"feature":${feature(it)},"scene":"Scene ${"abcde"[it]} on a terrace","message":"Remember it"}""" } + "]}"
    private fun order(ideas: Int = 1, prompt: String = "Post about the QR menu") = PostOrder(prompt, menu, Catalogue.COMPANY, Language.ENGLISH, Network.entries.toSet(), ideas)

    @Test
    fun onePrompt_givesOneTextPerNetwork_withTheOwnersContact() {
        val sent = mutableListOf<String>()
        val idea = PostWriter { s, u -> if (isPlan(s)) plan() else { sent += s + u; "Here it is:\n" + json() } }.write(order()).single()
        assertEquals(Network.entries.toSet(), idea.texts.keys)
        assertTrue(idea.texts[Network.LINKEDIN]!!.endsWith("https://eagleinnovations.in"))
        assertTrue(idea.texts[Network.INSTAGRAM]!!.contains("WhatsApp: +91 82204 88716\n\n#QRMenu #Restaurant #Bari"))
        assertFalse("https://" in idea.texts[Network.INSTAGRAM]!!)
        assertEquals("Sold out? Say it once.", idea.headline)
        // Contact details stay on the phone. What does not exist is named as forbidden.
        assertFalse(sent.single().contains("82204"))
        assertTrue("Does NOT exist yet" in sent.single() && "Order by WhatsApp" in sent.single())
    }

    @Test
    fun inventedFacts_areSentBack_andOnlyTheBadTextIsWrittenAgain() {
        val asked = mutableListOf<String>()
        val answers = ArrayDeque(listOf(json(mapOf("facebook" to words(50, "Over 500 restaurants save 30% with us."))), JSONObject(mapOf("facebook" to good["facebook"])).toString()))
        val idea = PostWriter { s, u -> if (isPlan(s)) plan() else { asked += s + u; answers.removeFirst() } }.write(order()).single()
        assertEquals(3, idea.texts.size)
        assertTrue("the number 500 was invented" in asked[1] && "the number 30 was invented" in asked[1])
        assertFalse("- linkedin:" in asked[1])
    }

    @Test
    fun aTextThatStaysWrong_isLeftOutWithItsReason() {
        val idea = PostWriter { s, _ -> if (isPlan(s)) plan() else json(mapOf("linkedin" to words(90, "Unlock growth. We guarantee it."), "headline" to "50% off today")) }.write(order()).single()
        assertNull(idea.texts[Network.LINKEDIN])
        assertEquals(listOf("do not use \"unlock\"", "\"guarantee\" is a promise nobody made"), idea.dropped[Network.LINKEDIN])
        assertEquals(menu.name, idea.headline)
    }

    @Test
    fun ownersOwnOffer_isAllowed() {
        val facts = PostWriter.facts(order(prompt = "20% discount until 15 January"))
        assertTrue(PostWriter.claims("Until 15 January there is a 20% discount.", facts).isEmpty())
        assertEquals(1, PostWriter.claims("Until 16 January there is a 20% discount.", facts).size)
        assertEquals(2, PostWriter.claims("See www.x.in or [your link]", facts).size)
    }

    @Test
    fun plannedFeatures_areNeverPromised() {
        assertEquals(listOf("do not speak about prices, the product does not have that yet"), PostWriter.missingFeatures("Change your prices in seconds", order()))
        assertEquals(1, PostWriter.missingFeatures("Quando cambia il prezzo", order()).size)
        assertTrue(PostWriter.missingFeatures("Mark a dish as sold out", order()).isEmpty())
        // The owner may speak about a price himself.
        assertTrue(PostWriter.missingFeatures("Same price until January", order(prompt = "Same price until January")).isEmpty())
    }

    @Test
    fun aWeek_usesAnotherFeatureAndSceneEachDay_andNoRepeatedOpening() {
        val plans = ArrayDeque(listOf(plan(3) { 4 }, plan(3) { it + 3 })) // the first plan uses one feature three times
        val asked = mutableListOf<String>(); val planned = mutableListOf<String>()
        val ideas = PostWriter(1) { s, u -> if (isPlan(s)) { planned += u; plans.removeFirst() } else { asked += u; json() } }.write(order(3))
        assertTrue("each with another feature number" in planned[1])
        assertEquals(3, asked.map { q -> menu.features.single { "- $it" in q } }.toSet().size)
        assertTrue("Scene b on a terrace" in asked[1])
        assertEquals(3, ideas[0].texts.size)
        assertTrue(ideas[1].dropped.values.all { "starts like" in it.last() })
        // Without a usable plan the features are taken in order.
        val simple = mutableListOf<String>()
        PostWriter(1) { s, u -> if (isPlan(s)) "no" else { simple += u; json() } }.write(order(2))
        assertTrue(menu.features[0] in simple[0] && menu.features[1] in simple[1] && menu.features[1] !in simple[0])
    }

    @Test
    fun hashtags_areRepairedByTheApp() {
        val o = order()
        assertEquals("A dish is gone.\n\n#QrMenu #RestaurantOwners #SmallBusiness", PostWriter.withTags("A dish is gone.", Network.INSTAGRAM, o))
        assertEquals("Text here.\n\n#bari #menu", PostWriter.withTags("Text here. #bari #menu #food\n#EagleInnovations", Network.FACEBOOK, o))
        assertEquals("Our menu today is short.\n\n#menu #x", PostWriter.withTags("Our #menu today is short. #x", Network.LINKEDIN, o))
    }

    @Test
    fun aLimitInTheMiddle_keepsWhatIsFinished() {
        var calls = 0
        val writer = PostWriter(1) { s, _ -> if (isPlan(s)) plan(3) else if (++calls == 2) throw IllegalStateException("limit") else json() }
        assertEquals(1, writer.write(order(3)).size)
        assertEquals("limit", writer.stopped)
    }

    @Test
    fun inventedExperiences_areRefused() {
        val f = PostWriter.facts(order())
        listOf("I watched this happen a few times last week.", "I saw it while talking to owners.", "I have noticed that notes get lost.", "I watched a colleague print.", "Last week a customer called.", "La settimana scorsa ho visto un cameriere.").forEach {
            assertEquals(it, 1, PostWriter.claims(it, f).size)
        }
        assertTrue(PostWriter.claims("A waiter walks to the kitchen. I think that is one walk too many.", f).isEmpty())
    }

    @Test
    fun theLanguage_isChecked() {
        val english = "A guest is looking at their plate. They just ordered a dish that is finished. Now the server has to go back and explain it to the table."
        assertFalse(PostWriter.wrongLanguage(english, Language.ENGLISH))
        assertTrue(PostWriter.wrongLanguage(english, Language.TANGLISH) && PostWriter.wrongLanguage(english, Language.ITALIAN) && PostWriter.wrongLanguage(english, Language.TAMIL))
        assertFalse(PostWriter.wrongLanguage("Menu card print panni thirumba panradhu kashtam. But QR menu use panna adhu thevai illa. Unga phone la sold out mark pannunga.", Language.TANGLISH))
        assertFalse(PostWriter.wrongLanguage("Mentre il cameriere porta il menù al tavolo, si rende conto che il piatto scelto è finito.", Language.ITALIAN))
        assertFalse(PostWriter.wrongLanguage("இன்று waiter மேசைக்கு வந்து அந்த dish முடிந்துவிட்டது என்று waiter சொல்கிறார்", Language.TAMIL))
    }

    @Test
    fun lengthHashtagsAndSameOpenings_areChecked() {
        val f = PostWriter.facts(order())
        assertTrue(PostWriter.faults("Too short.", Network.LINKEDIN, f, Language.ENGLISH).single().startsWith("too short"))
        val same = words(60, "The same opening sentence for everybody here.")
        val idea = PostWriter(1) { s, _ -> if (isPlan(s)) plan() else json(mapOf("linkedin" to words(90, "The same opening sentence for everybody here."), "facebook" to same)) }.write(order()).single()
        assertEquals(listOf("starts like another network's text"), idea.dropped[Network.FACEBOOK])
    }

    @Test
    fun daysAreSpread_andBadAnswersEndSafely() {
        assertEquals(listOf(1, 3, 5), PostWriter.days(3))
        val idea = PostWriter { _, _ -> "I cannot do that" }.write(order()).single()
        assertTrue(idea.texts.isEmpty() && idea.dropped.size == 3)
        assertEquals("Line one\nLine two", PostWriter.tidy("**Line one** \\n Line two"))
        assertNull(PostWriter.liked(listOf("a" to 5, "b" to 1)))
        assertEquals("a", PostWriter.liked(listOf("a" to 5, "b" to 1, "c" to 0)))
    }

    @Test
    fun assistant_understandsAPostRequest() {
        val sentence = "Post about my QR menu on LinkedIn, 3 posts this week"
        val call = CommandParser.parse(sentence, emptyList(), Catalogue.PRODUCTS)!!
        assertEquals(Tool.POSTS, call.tool)
        assertEquals(sentence, call.words)
        assertEquals(Tool.INSPECT, CommandParser.parse("Take a screenshot of the restaurant", listOf(Site("https://a.example", "Restaurant")))?.tool)
    }
}
