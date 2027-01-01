package `in`.karthik.sitepulse.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** One HTTP response, or the reason there was none. */
data class ProbeResponse(
    val code: Int?,
    val finalUrl: String,
    val body: String,
    val elapsedMs: Long,
    val failure: FailureCause? = null,
    val certExpiresAt: Long? = null,
)

/** Network access used by the doctor. Separate so diagnosis can be tested without a network. */
interface Probe {
    fun get(url: String): ProbeResponse

    /** Number of addresses the name resolves to, or null when it does not resolve. */
    fun resolve(host: String): Int?

    /** True when the phone itself can reach the internet. */
    fun online(): Boolean
}

class OkHttpProbe(
    private val client: OkHttpClient = defaultClient(),
    private val controlUrls: List<String> = CONTROL_URLS,
) : Probe {

    override fun get(url: String): ProbeResponse {
        val started = System.currentTimeMillis()
        fun elapsed() = System.currentTimeMillis() - started
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "SitePulse/0.2 Android")
                .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val certificate = response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                ProbeResponse(
                    code = response.code,
                    finalUrl = response.request.url.toString(),
                    body = response.peekBody(MAX_BODY_BYTES).string(),
                    elapsedMs = elapsed(),
                    certExpiresAt = certificate?.notAfter?.time,
                )
            }
        } catch (e: IOException) {
            ProbeResponse(null, url, "", elapsed(), failure = classify(e))
        } catch (e: IllegalArgumentException) {
            ProbeResponse(null, url, "", elapsed(), failure = FailureCause.CONNECTION)
        }
    }

    override fun resolve(host: String): Int? = try {
        InetAddress.getAllByName(host).size
    } catch (e: UnknownHostException) {
        null
    }

    override fun online(): Boolean = controlUrls.any { url ->
        val response = get(url)
        response.code != null && response.code in 200..299
    }

    companion object {
        private const val MAX_BODY_BYTES = 5L * 1024 * 1024
        private val CONTROL_URLS = listOf(
            "https://www.gstatic.com/generate_204",
            "https://cloudflare.com/cdn-cgi/trace",
        )

        internal fun classify(e: IOException): FailureCause = when {
            e is UnknownHostException -> FailureCause.DNS
            e is SSLException -> FailureCause.TLS
            e is SocketTimeoutException -> FailureCause.TIMEOUT
            // OkHttp reports an exceeded call timeout as InterruptedIOException("timeout").
            e is java.io.InterruptedIOException -> FailureCause.TIMEOUT
            else -> FailureCause.CONNECTION
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
