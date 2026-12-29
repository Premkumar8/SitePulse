package `in`.karthik.sitepulse.data

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiSettings(val anthropic: Boolean, val url: String, val model: String, val key: String)

/** The owner's own AI account. The key is typed on the phone, encrypted with its keystore, and left out of backups. */
class AiSettingsStore(context: Context) {
    private val kv: KeyValueStore = PrefsKeyValueStore(context, "ai")

    fun load(): AiSettings? {
        val url = kv.get("url") ?: return null
        val key = kv.get("key")?.let { runCatching { VaultCrypto.decrypt(it) }.getOrNull() ?: return null }.orEmpty()
        return AiSettings(kv.get("kind") == "anthropic", url, kv.get("model").orEmpty(), key)
    }

    fun save(s: AiSettings) {
        kv.put("kind", if (s.anthropic) "anthropic" else "openai"); kv.put("url", s.url); kv.put("model", s.model)
        kv.put("key", s.key.takeIf { it.isNotEmpty() }?.let(VaultCrypto::encrypt))
    }

    fun clear() = listOf("kind", "url", "model", "key").forEach { kv.put(it, null) }

    /** Stops a mistake from using up a free allowance. */
    fun take(day: Long): Boolean {
        val used = kv.get("used")?.split(":")?.takeIf { it[0] == "$day" }?.get(1)?.toInt() ?: 0
        if (used >= DAILY) return false
        kv.put("used", "$day:${used + 1}")
        return true
    }

    companion object { const val DAILY = 50 }
}

/** Sends one text to the provider that the owner chose. Contact details and keys are removed first. */
class PhoneAi(private val settings: AiSettings, private val http: OkHttpClient = client()) {

    /** [json] asks for one JSON object and leaves room for a longer answer. */
    fun complete(system: String, text: String, json: Boolean = false): String {
        val message = JSONObject().put("role", "user").put("content", clean(text))
        val body = JSONObject().put("model", settings.model)
        val request = Request.Builder()
        if (settings.anthropic) {
            body.put("max_tokens", if (json) 4000 else 1200).put("system", system).put("messages", JSONArray().put(message))
            request.url(settings.url.trimEnd('/') + "/v1/messages").header("x-api-key", settings.key).header("anthropic-version", "2023-06-01")
        } else {
            body.put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", system)).put(message))
            if (json) body.put("response_format", JSONObject().put("type", "json_object"))
            request.url(settings.url.trimEnd('/') + "/chat/completions")
            if (settings.key.isNotEmpty()) request.header("Authorization", "Bearer ${settings.key}")
        }
        try {
            http.newCall(request.post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute().use { r ->
                if (r.code == 401 || r.code == 403) throw BackendException("The AI provider refused the key.")
                if (r.code == 429) throw BackendException("The AI provider's limit is reached. Try again later.")
                if (!r.isSuccessful) throw BackendException("The AI provider answered HTTP ${r.code}.")
                val o = JSONObject(r.body?.string().orEmpty())
                val answer = if (settings.anthropic) o.getJSONArray("content").objects().first { it.optString("type") == "text" }.getString("text")
                else o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                return answer.trim().ifEmpty { throw BackendException("The AI provider sent an empty answer.") }
            }
        } catch (e: IOException) {
            throw BackendException("The AI provider could not be reached.")
        } catch (e: JSONException) {
            throw BackendException("The AI provider's answer could not be read.")
        } catch (e: NoSuchElementException) {
            throw BackendException("The AI provider's answer could not be read.")
        }
    }

    companion object {
        /** Google's free plan, without a card. Looked up on 29 December 2026. */
        const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai"
        const val GEMINI_MODEL = "gemini-3.8-flash"
        private val SENSITIVE = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+|\+?\d(?:[\s().-]?\d){7,}|\b[A-Za-z0-9_-]{24,}\b""")
        fun clean(text: String): String = SENSITIVE.replace(text, "[removed]")
        fun client(): OkHttpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).followRedirects(false).build()

        /** Facts stay facts: numbers that were not in the original are a reason to reject the new text. */
        fun inventedNumbers(before: String, after: String): List<String> {
            fun numbers(t: String) = Regex("""\d+(?:[.,]\d+)*""").findAll(t).map { it.value }.toSet()
            return (numbers(after) - numbers(before)).toList()
        }
    }
}
