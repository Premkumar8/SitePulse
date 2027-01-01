package `in`.karthik.sitepulse.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/** Lets a real model improve drafts for invented customers. Runs only in live-check.yml, against a model on the same machine. */
class OfficeDraftingLiveTest {
    private class Memory : KeyValueStore { val map = mutableMapOf<String, String>(); override fun get(key: String) = map[key]; override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value } }

    @Test
    fun aRealModel_keepsEveryFact_orTheTextOfThePhoneStays() {
        val url = System.getenv("AI_BASE_URL").orEmpty(); val model = System.getenv("AI_MODEL").orEmpty()
        assumeTrue(url.isNotEmpty())
        val left = mutableListOf<String>()
        val http = OkHttpClient.Builder().readTimeout(20, TimeUnit.MINUTES).addInterceptor { chain ->
            val r = chain.request()
            val body = Buffer().also { r.body!!.writeTo(it) }.readUtf8()
            left += body
            chain.proceed(r.newBuilder().post(JSONObject(body).put("reasoning_effort", "none").toString().toRequestBody("application/json".toMediaType())).build())
        }.build()
        val ai = PhoneAi(AiSettings(false, url, model, ""), http)

        var day = LocalDate.parse("2026-12-10")
        val store = OfficeStore(Memory(), { day.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli() }, ZoneOffset.UTC)
        val company = Company("Example Software", "+91 90000 00001", "office@example.com", "https://example.com", "1 Test Street", tagline = "")
        store.saveProfile(OfficeProfile(upiId = "example@okbank"))
        val c = store.saveClient(Client("", "Meena Testperson", "Testperson Textiles", "+91 90000 00000"))
        val i = store.issue(store.saveDraft(Invoice("", c.id, Currency.INR, listOf(Line("Website", 100, 2_500_050)))).id, company)
        store.openTicket(c.id, "Page is slow", "The product page needs ten seconds", "", Priority.HIGH)
        val project = store.saveProject(ClientProject("", c.id, "Shop relaunch"))
        day = day.plusDays(40)
        val s = store.state()
        val leads = listOf(Lead("l", "Arun Beispiel", "Beispiel Stores", need = "a booking website", createdAt = 1))
        val drafts = listOf(Desk.COLLECTION, Desk.SUPPORT, Desk.SALES, Desk.PROJECT).flatMap { d -> OfficeAssistant.advise(d, s, leads, emptyList(), company, 2, day).filter { it.message.isNotBlank() }.take(1).map { d to it.message } }
        assertTrue(drafts.size >= 3)

        val out = File("build/live-drafts.md").apply { parentFile.mkdirs(); writeText("# Drafts by $model for invented customers\n") }
        var used = 0; var all = 0
        drafts.forEach { (desk, text) ->
            val safe = OfficeDrafting.prepare(text, s, leads, company)
            out.appendText("\n## ${desk.label}\nText of the phone:\n$text\n\nWhat the AI saw:\n${safe.sent}\n")
            Style.entries.forEach { style ->
                val d = OfficeDrafting({ true }) { system, t -> ai.complete(system, t) }.draft(text, safe, style)
                all++; if (d.note == null) used++ else assertEquals(text, d.text)
                if (d.note == null) safe.marks.values.forEach { fact -> assertTrue("$fact is missing in ${d.text}", fact in d.text) }
                out.appendText("\n### ${style.label}${if (d.note == null) "" else " (not used: ${d.note})"}\n${if (d.note == null) d.text else ""}\n")
            }
        }
        out.appendText("\nUsed $used of $all answers. The others were refused by the checks and the text of the phone stayed.\n")
        val names = listOf("Meena", "Testperson", "Arun", "Beispiel", "Example Software", "okbank", "90000", i.number, "25,000", project.title)
        left.forEach { body -> names.forEach { assertFalse("$it left the phone: $body", it in body) } }
        assertEquals("a draft never changes the books", s, store.state())
        assertTrue("no answer could be used", used > 0)
    }
}
