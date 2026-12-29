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
    private val good = mapOf("linkedin" to words(90, "Your waiter says sorry a lot."), "facebook" to words(50, "Sold out again?"), "instagram" to words(40, "Stop reprinting.") + "\n#QRMenu #Restaurant")
    private fun json(change: Map<String, String> = emptyMap()) = JSONObject(good + mapOf("headline" to "Sold out? Say it once.", "subline" to "Mark a dish in seconds.") + change).toString()
    private fun order(ideas: Int = 1, prompt: String = "Post about the QR menu") = PostOrder(prompt, menu, Catalogue.COMPANY, Language.ENGLISH, Network.entries.toSet(), ideas)

    @Test
    fun onePrompt_givesOneTextPerNetwork_withTheOwnersContact() {
        val sent = mutableListOf<String>()
        val idea = PostWriter { s, u -> sent += s + u; "Here it is:\n" + json() }.write(order()).single()
        assertEquals(Network.entries.toSet(), idea.texts.keys)
        assertTrue(idea.texts[Network.LINKEDIN]!!.endsWith("https://eagleinnovations.in"))
        assertTrue(idea.texts[Network.INSTAGRAM]!!.contains("WhatsApp: +91 82204 88716\n\n#QRMenu #Restaurant"))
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
        val idea = PostWriter { s, u -> asked += s + u; answers.removeFirst() }.write(order()).single()
        assertEquals(3, idea.texts.size)
        assertTrue("the number 500 was invented" in asked[1] && "the number 30 was invented" in asked[1])
        assertFalse("- linkedin:" in asked[1])
    }

    @Test
    fun aTextThatStaysWrong_isLeftOutWithItsReason() {
        val idea = PostWriter { _, _ -> json(mapOf("linkedin" to words(90, "Unlock growth. We guarantee it."), "headline" to "50% off today")) }.write(order()).single()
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
    fun laterIdeas_knowWhatWasWritten() {
        val asked = mutableListOf<String>()
        PostWriter { _, u -> asked += u; json(mapOf("scene" to "Friday, a full terrace", "message" to "Sold out is one tap")) }.write(order(2))
        assertFalse("Friday, a full terrace" in asked[0])
        assertTrue("- Friday, a full terrace Message: Sold out is one tap" in asked[1])
    }

    @Test
    fun lengthHashtagsAndSameOpenings_areChecked() {
        val f = PostWriter.facts(order())
        assertTrue(PostWriter.faults("Too short.", Network.LINKEDIN, f, Language.ENGLISH).single().startsWith("too short"))
        assertTrue(PostWriter.faults(words(40) + "#a #b #c", Network.FACEBOOK, f, Language.ENGLISH).single().startsWith("3 hashtags"))
        val same = words(60, "The same opening sentence for everybody here.")
        val idea = PostWriter(1) { _, _ -> json(mapOf("linkedin" to words(90, "The same opening sentence for everybody here."), "facebook" to same)) }.write(order()).single()
        assertEquals(listOf("starts like another network's text"), idea.dropped[Network.FACEBOOK])
    }

    @Test
    fun aWeek_usesDifferentAnglesAndDays_andBadAnswersEndSafely() {
        val asked = mutableListOf<String>()
        PostWriter { _, u -> asked += u; json() }.write(order(3))
        assertEquals(3, asked.map { it.substringAfter("Idea ") }.toSet().size)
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
