package `in`.karthik.sitepulse.work

import android.content.Context
import `in`.karthik.sitepulse.data.Distribution
import `in`.karthik.sitepulse.data.DistributionNumbers
import `in`.karthik.sitepulse.data.Ledger
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SalesCsv
import `in`.karthik.sitepulse.data.VaultCrypto
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Reads the Eagle Distribution database with the owner's own login. Only GET requests reach the database. */
object DistributionLink {
    /** What stays on the phone: the public settings and an access that can be withdrawn in Firebase. Never the password. */
    data class Access(val place: Distribution.Place, val refresh: String)

    data class Answer(val numbers: DistributionNumbers, val open: Boolean)

    private fun kv(context: Context) = PrefsKeyValueStore(context, "distribution_link")

    fun connected(context: Context): Boolean = kv(context).get("refresh") != null

    /** True when the database answered without any login at the last look. */
    fun open(context: Context): Boolean = kv(context).get("open") == "yes"

    fun samples(context: Context): Int = kv(context).get("samples")?.toIntOrNull() ?: 0

    fun clear(context: Context) = kv(context).let { k -> listOf("database", "key", "refresh", "open", "samples").forEach { k.put(it, null) } }

    /** Signs in, reads once, and saves the access only if both worked. */
    fun connect(context: Context, dashboard: String, email: String, password: String, now: Long) {
        val access = Reader().signIn(dashboard, email, password)
        val answer = Reader().read(access, now)
        kv(context).apply { put("database", access.place.database); put("key", access.place.webKey); put("refresh", VaultCrypto.encrypt(access.refresh)) }
        // Two sources for the same totals would overwrite each other every day.
        SalesLink.clear(context)
        store(context, answer)
    }

    /** False when nothing is connected. */
    fun update(context: Context, now: Long): Boolean {
        val k = kv(context)
        val refresh = k.get("refresh")?.let { runCatching { VaultCrypto.decrypt(it) }.getOrNull() } ?: return false
        store(context, Reader().read(Access(Distribution.Place(k.get("database") ?: return false, k.get("key") ?: return false), refresh), now))
        return true
    }

    private fun store(context: Context, answer: Answer) {
        val numbers = answer.numbers
        PrefsKeyValueStore(context, "business").apply {
            // Without orders the last totals would be those of another source.
            put("last", numbers.sales?.toJson()); put("invoices", Ledger.toJson(numbers.invoices)); put("stock", Ledger.toJson(numbers.stock))
        }
        kv(context).apply { put("open", if (answer.open) "yes" else "no"); put("samples", "${numbers.samples}") }
    }

    class Reader(
        private val http: OkHttpClient = client,
        private val identity: String = "https://identitytoolkit.googleapis.com",
        private val token: String = "https://securetoken.googleapis.com",
        private val allowed: (String) -> Boolean = Distribution::isFirebase,
    ) {
        fun signIn(dashboard: String, email: String, password: String): Access {
            val (code, page) = call(Request.Builder().url(dashboard).build(), "The dashboard")
            if (code !in 200..299) throw SalesCsv.Unreadable("The dashboard answered HTTP $code. Enter the address that opens it in the browser.")
            val place = Distribution.place(page, allowed) ?: throw SalesCsv.Unreadable("This page is not the Eagle Distribution dashboard.")
            val body = JSONObject().put("email", email.trim()).put("password", password).put("returnSecureToken", true).toString().toRequestBody("application/json".toMediaType())
            val (status, answer) = call(Request.Builder().url("$identity/v1/accounts:signInWithPassword".toHttpUrl().newBuilder().addQueryParameter("key", place.webKey).build()).post(body).build(), "Google's sign-in")
            if (status != 200) throw SalesCsv.Unreadable(
                when {
                    "PASSWORD_LOGIN_DISABLED" in answer || "OPERATION_NOT_ALLOWED" in answer || "CONFIGURATION_NOT_FOUND" in answer -> "Sign-in with email is still switched off in Firebase. See steps 2 to 4 in SECURITY_SETUP.md of the distribution app."
                    "TOO_MANY_ATTEMPTS" in answer -> "Too many attempts. Try again later."
                    status == 400 -> "Email or password is wrong, or this account does not exist yet."
                    else -> "The sign-in answered HTTP $status."
                }
            )
            return Access(place, field(answer, "refreshToken"))
        }

        fun read(access: Access, now: Long): Answer {
            val form = FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", access.refresh).build()
            val (status, answer) = call(Request.Builder().url("$token/v1/token".toHttpUrl().newBuilder().addQueryParameter("key", access.place.webKey).build()).post(form).build(), "Google's sign-in")
            if (status in 400..403) throw SalesCsv.Unreadable("The access has ended. Remove the connection and sign in again.")
            if (status != 200) throw SalesCsv.Unreadable("The sign-in answered HTTP $status.")
            val id = field(answer, "id_token")
            val numbers = Distribution.read(table(access, "shop_orders", id), table(access, "order_items", id), table(access, "products", id), now)
            return Answer(numbers, isOpen(access) || hasNoRole(access, answer, id))
        }

        private fun table(access: Access, name: String, id: String): String {
            val (status, text) = call(Request.Builder().url("${access.place.database}/$name.json".toHttpUrl().newBuilder().addQueryParameter("auth", id).build()).build(), "The database")
            if (status == 401 || status == 403) throw SalesCsv.Unreadable("This account may not read the numbers. It needs the role ADMIN, MANAGER or ACCOUNTANT.")
            if (status != 200) throw SalesCsv.Unreadable("The database answered HTTP $status.")
            return text
        }

        /** The orders were readable. If this account has no role, the database does not look at roles, and any account can read it. */
        private fun hasNoRole(access: Access, answer: String, id: String): Boolean {
            val user = JSONObject(answer).optString("user_id").takeIf { Regex("[A-Za-z0-9]{1,128}").matches(it) } ?: return false
            val (status, text) = try { call(Request.Builder().url("${access.place.database}/users/$user/role.json".toHttpUrl().newBuilder().addQueryParameter("auth", id).build()).build(), "The database") } catch (e: SalesCsv.Unreadable) { return false }
            return status == 200 && text.trim() == "null"
        }

        /** One look without a login. It asks for the keys only, not for any record. */
        private fun isOpen(access: Access): Boolean = try {
            call(Request.Builder().url("${access.place.database}/shop_orders.json?shallow=true").build(), "The database").first == 200
        } catch (e: SalesCsv.Unreadable) { false }

        private fun field(json: String, name: String): String = try { JSONObject(json).getString(name) } catch (e: JSONException) { throw SalesCsv.Unreadable("The sign-in sent an answer that could not be read.") }

        private fun call(request: Request, who: String): Pair<Int, String> = try {
            http.newCall(request).execute().use { r -> r.code to r.peekBody(20_000_000).string() }
        } catch (e: IOException) {
            throw SalesCsv.Unreadable("$who could not be reached.")
        }
    }

    // Redirects are not followed, so the login cannot travel to another server.
    private val client by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).followRedirects(false).build() }
}
