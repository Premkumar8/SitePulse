package `in`.karthik.sitepulse.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Writes real posts with a real model, for a person to read. Runs only in content-check.yml, against a model on the same machine. */
class PostWriterLiveTest {
    @Test
    fun writeSamples() {
        val url = System.getenv("AI_BASE_URL").orEmpty(); val model = System.getenv("AI_MODEL").orEmpty()
        assumeTrue(url.isNotEmpty())
        val http = OkHttpClient.Builder().readTimeout(25, TimeUnit.MINUTES).addInterceptor { chain ->
            val r = chain.request()
            val body = JSONObject(Buffer().also { r.body!!.writeTo(it) }.readUtf8()).put("reasoning_effort", "none")
            chain.proceed(r.newBuilder().post(body.toString().toRequestBody("application/json".toMediaType())).build())
        }.build()
        val ai = PhoneAi(AiSettings(false, url, model, ""), http)
        fun product(id: String) = Catalogue.PRODUCTS.first { it.id == id }
        val all = Network.entries.toSet()
        val orders = listOf(
            PostOrder("Post about my QR menu for restaurants in Bari", product("qr-menu"), Catalogue.COMPANY, Language.ENGLISH, all, 2),
            PostOrder("Jewellery shops in Coimbatore should know our CRM before the wedding season", product("jewellery-crm"), Catalogue.COMPANY, Language.ENGLISH, all, 1),
            PostOrder("Menu software for small restaurants", product("qr-menu"), Catalogue.COMPANY, Language.TANGLISH, setOf(Network.INSTAGRAM), 1),
            PostOrder("Menù QR per ristoranti a Bari", product("qr-menu"), Catalogue.COMPANY, Language.ITALIAN, setOf(Network.FACEBOOK), 1),
        )
        val out = File("build/live-posts.md").apply { parentFile.mkdirs(); writeText("# $model\n") }
        orders.forEach { o ->
            var asked = 0
            val start = System.currentTimeMillis()
            val ideas = runCatching { PostWriter { s, u -> asked++; ai.complete(s, u, json = true) }.write(o) }
            out.appendText("\n## ${o.prompt} (${o.language.label})\n${(System.currentTimeMillis() - start) / 1000} s, $asked requests\n")
            ideas.onFailure { out.appendText("Failed: ${it.message}\n") }.getOrNull()?.forEachIndexed { i, idea ->
                out.appendText("\n### Idea ${i + 1}. Picture: ${idea.headline} / ${idea.subline}\n")
                idea.texts.forEach { (n, t) -> out.appendText("\n--- ${n.label}\n$t\n") }
                idea.dropped.forEach { (n, why) -> out.appendText("\n--- ${n.label} LEFT OUT: ${why.joinToString("; ")}\n") }
            }
        }
    }
}
