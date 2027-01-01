package `in`.karthik.sitepulse.work

import android.content.Context
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BusinessNumbers
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SalesCsv
import `in`.karthik.sitepulse.data.VaultCrypto
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Reads the sales export of the owner's own system. One GET request, never a change. The key stays encrypted on this phone. */
object SalesLink {
    private fun kv(context: Context) = PrefsKeyValueStore(context, "business_link")

    fun address(context: Context): String? = kv(context).get("url")

    fun save(context: Context, url: String, key: String) = kv(context).let { it.put("url", url); it.put("key", key.takeIf(String::isNotBlank)?.let(VaultCrypto::encrypt)) }

    fun clear(context: Context) = kv(context).let { it.put("url", null); it.put("key", null) }

    /** Null when nothing is connected. */
    fun fetch(context: Context, now: Long): BusinessNumbers? {
        val url = address(context) ?: return null
        val key = kv(context).get("key")?.let { runCatching { VaultCrypto.decrypt(it) }.getOrNull() }
        return fetch(url, key, now).also { PrefsKeyValueStore(context, "business").put("last", it.toJson()) }
    }

    fun fetch(url: String, key: String?, now: Long, http: OkHttpClient = client): BusinessNumbers {
        val request = Request.Builder().url(url).header("Accept", "text/csv, application/json")
        if (key != null) request.header("Authorization", "Bearer $key")
        try {
            http.newCall(request.build()).execute().use { r ->
                if (r.code == 401 || r.code == 403) throw SalesCsv.Unreadable("Your system refused the key.")
                if (r.isRedirect) throw SalesCsv.Unreadable("The address sends the request somewhere else. Enter the final address.")
                if (!r.isSuccessful) throw SalesCsv.Unreadable("Your system answered HTTP ${r.code}.")
                val text = r.peekBody(20_000_000).string()
                if (text.trimStart().startsWith("<")) throw SalesCsv.Unreadable("The address shows a web page, not an export.")
                return SalesCsv.readAnswer(url.substringAfter("//").substringBefore('/'), text, now)
            }
        } catch (e: IOException) {
            throw SalesCsv.Unreadable("Your system could not be reached.")
        }
    }

    // Redirects are not followed, so the key cannot travel to another server.
    private val client by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).followRedirects(false).build() }

    fun cleanUrl(input: String): String? = BackendClient.cleanUrl(input)
}
