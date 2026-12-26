package `in`.karthik.sitepulse.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Runs real HTTP checks from the phone. A site passes only on a final 2xx response. */
class SiteChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun check(url: String): CheckResult {
        val started = System.currentTimeMillis()
        val request = Request.Builder().url(url).header("User-Agent", "SitePulse/0.1 Android").get().build()
        return try {
            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - started
                val code = response.code
                CheckResult(
                    url = url,
                    ok = code in 200..299,
                    httpCode = code,
                    message = if (code in 200..299) "HTTP $code" else "HTTP $code",
                    responseMs = elapsed,
                    checkedAt = System.currentTimeMillis(),
                )
            }
        } catch (e: IOException) {
            CheckResult(
                url = url,
                ok = false,
                httpCode = null,
                message = e.javaClass.simpleName.ifBlank { "Connection failed" },
                responseMs = System.currentTimeMillis() - started,
                checkedAt = System.currentTimeMillis(),
            )
        }
    }
}
