package `in`.karthik.sitepulse.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The message is safe to show to the user. */
class BackendException(message: String, val unpaired: Boolean = false) : Exception(message)

data class BackendConnection(val url: String, val token: String)

data class BackendStatus(
    val heartbeatAt: Long?,
    val emergencyStop: Boolean,
    val inspector: Boolean,
    val github: Boolean,
    val supabase: Boolean,
    val push: Boolean,
    val ai: Boolean,
)

data class RecoverySettings(
    val level: Int = 0,
    val repo: String = "",
    val workflow: String = "",
    val ref: String = "main",
    val supabaseRef: String = "",
    val supabaseName: String = "",
)

data class BackendSite(val id: Int, val url: String, val name: String, val state: HealthState, val recovery: RecoverySettings)

data class InspectionFinding(val component: String, val critical: Boolean, val detail: String)

data class Inspection(
    val id: Int,
    val at: Long,
    val view: String,
    val reason: String,
    val state: String,
    val findings: List<InspectionFinding>,
    val sha256: String?,
    val changed: Double?,
    val hasImage: Boolean,
    val hasDiff: Boolean,
    val hasBaseline: Boolean,
    val isBaseline: Boolean,
)

data class Recovery(val id: Int, val siteName: String, val status: String, val reason: String, val detail: String, val createdAt: Long)

data class ProviderStatus(val database: String?, val databaseError: String?, val runs: List<WorkflowRun>, val runsError: String?) {
    val lastSuccess: WorkflowRun? get() = runs.firstOrNull { it.conclusion == "success" }
    val lastFailure: WorkflowRun? get() = runs.firstOrNull { it.conclusion != null && it.conclusion != "success" }
}

data class WorkflowRun(val id: Long, val status: String, val conclusion: String?, val createdAt: Long)

data class BackendNotification(val id: Int, val severity: String, val title: String, val body: String, val at: Long = 0, val kind: String = "")

/** Public settings of the owner's Firebase project. They identify it and give no access. */
data class PushConfig(val projectId: String, val appId: String, val apiKey: String, val senderId: String)

/** One provider in the cloud overview. [error] explains why there is nothing to show. */
data class CloudPart(val name: String, val rows: List<Triple<String, String, Long?>>, val error: String?)

data class DeploymentResult(val site: String, val at: Long, val commit: String, val verdict: String, val problems: List<String>)

data class CodeEdit(val path: String, val old: String, val new: String)

data class CodeTask(val id: Int, val repo: String, val request: String, val summary: String, val risk: String, val status: String, val edits: List<CodeEdit>, val pullRequest: String?)

data class AuditEntry(val at: Long, val actor: String, val action: String, val detail: String)

/** Keeps the backend address, and its device token encrypted with the Android keystore. */
class BackendStore(context: Context) {
    private val kv: KeyValueStore = PrefsKeyValueStore(context, "backend")

    fun connection(): BackendConnection? {
        val url = kv.get("url") ?: return null
        // A token that cannot be decrypted is useless, for example after a restored phone.
        val token = runCatching { VaultCrypto.decrypt(kv.get("token")!!) }.getOrNull() ?: return null
        return BackendConnection(url, token)
    }

    fun save(connection: BackendConnection) {
        kv.put("token", VaultCrypto.encrypt(connection.token))
        kv.put("url", connection.url)
        kv.put("last_notification", null)
    }

    fun clear() = listOf("token", "url", "last_notification", "push").forEach { kv.put(it, null) }

    var pushConfig: PushConfig?
        get() = kv.get("push")?.let { JSONObject(it) }?.let { PushConfig(it.getString("project"), it.getString("app"), it.getString("key"), it.getString("sender")) }
        set(value) = kv.put("push", value?.let { JSONObject().put("project", it.projectId).put("app", it.appId).put("key", it.apiKey).put("sender", it.senderId).toString() })

    var lastNotificationId: Int?
        get() = kv.get("last_notification")?.toIntOrNull()
        set(value) = kv.put("last_notification", value?.toString())
}

/** Talks to the Site Pulse backend. The app holds only its own device token, never a provider token. */
class BackendClient(private val connection: BackendConnection, private val http: OkHttpClient = defaultClient()) {

    fun status(): BackendStatus = JSONObject(call("GET", "/v1/status")).let { o ->
        val configured = o.getJSONObject("configured")
        BackendStatus(
            heartbeatAt = if (o.isNull("heartbeat")) null else o.millis("heartbeat"),
            emergencyStop = o.getBoolean("emergency_stop"),
            inspector = configured.getBoolean("inspector"),
            github = configured.getBoolean("github"),
            supabase = configured.getBoolean("supabase"),
            push = configured.getBoolean("push"),
            ai = configured.optBoolean("ai"),
        )
    }

    fun sites(): List<BackendSite> = list("/v1/sites").map(::site)

    fun saveSite(site: Site, profile: SiteProfile): BackendSite =
        site(JSONObject(call("PUT", "/v1/sites", siteBody(site, profile))))

    fun removeSite(id: Int) { call("DELETE", "/v1/sites/$id") }

    fun saveRecovery(siteId: Int, r: RecoverySettings): BackendSite = site(
        JSONObject(
            call(
                "PUT", "/v1/sites/$siteId/recovery",
                JSONObject().put("level", r.level).put("repo", r.repo).put("workflow", r.workflow).put("ref", r.ref)
                    .put("supabase_ref", r.supabaseRef).put("supabase_name", r.supabaseName),
            )
        )
    )

    fun providerStatus(siteId: Int): ProviderStatus = JSONObject(call("GET", "/v1/sites/$siteId/provider-status")).let { o ->
        ProviderStatus(
            database = o.stringOrNull("database"),
            databaseError = o.stringOrNull("database_error"),
            runs = o.getJSONArray("runs").objects().map {
                WorkflowRun(it.getLong("id"), it.getString("status"), it.stringOrNull("conclusion"), it.millis("created_at"))
            },
            runsError = o.stringOrNull("runs_error"),
        )
    }

    fun inspect(siteId: Int, view: String): Inspection =
        inspection(JSONObject(call("POST", "/v1/sites/$siteId/inspect", JSONObject().put("view", view))))

    fun inspections(siteId: Int): List<Inspection> = list("/v1/sites/$siteId/inspections").map(::inspection)

    /** [kind] is current, baseline or diff. */
    fun image(inspectionId: Int, kind: String): ByteArray = send("GET", "/v1/inspections/$inspectionId/$kind.png", null)

    fun approveBaseline(inspectionId: Int) { call("POST", "/v1/inspections/$inspectionId/approve-baseline") }

    fun recoveries(): List<Recovery> = list("/v1/recoveries").map {
        Recovery(it.getInt("id"), it.getString("site_name"), it.getString("status"), it.getString("reason"), it.getString("detail"), it.millis("created_at"))
    }

    fun answerRecovery(id: Int, approve: Boolean) { call("POST", "/v1/recoveries/$id/" + if (approve) "approve" else "reject") }

    /** Lets the backend's AI provider pick a command. The answer is checked against [sites] and runs nothing by itself. */
    fun interpret(text: String, sites: List<Site>): ToolCall? {
        val o = JSONObject(call("POST", "/v1/assistant/route", JSONObject().put("text", text.take(300)).put("sites", JSONArray(sites.map { it.name }))))
        return CommandParser.validate(o.stringOrNull("tool"), o.stringOrNull("site"), o.stringOrNull("view"), sites)
    }

    fun cloud(): List<CloudPart> = JSONObject(call("GET", "/v1/cloud")).let { o ->
        fun part(key: String, name: String, row: (JSONObject) -> Triple<String, String, Long?>) =
            o.getJSONObject(key).let { CloudPart(name, it.getJSONArray("items").objects().map(row), it.stringOrNull("error")) }
        listOf(
            part("vercel", "Vercel") { Triple(it.getString("project"), listOf(it.getString("state").lowercase(), it.optString("commit")).filter(String::isNotBlank).joinToString(", "), it.millis("created_at")) },
            part("supabase", "Supabase") { Triple(it.getString("name"), it.getString("status").lowercase().replace('_', ' '), null) },
            part("github", "GitHub") { Triple("${it.getString("repo")}: ${it.getString("name")}", it.getString("status"), it.millis("created_at")) },
            part("oracle", "Oracle Cloud") { Triple(it.getString("name"), listOf(it.getString("status").lowercase(), it.optString("shape")).filter(String::isNotBlank).joinToString(", "), null) },
        )
    }

    /** Measured values by quota id, and reasons for missing ones. */
    fun usage(): Pair<List<Triple<String, Double, String>>, List<String>> = JSONObject(call("GET", "/v1/usage")).let { o ->
        val errors = o.getJSONArray("errors")
        o.getJSONArray("items").objects().map { Triple(it.getString("id"), it.getDouble("used"), it.getString("unit")) } to (0 until errors.length()).map(errors::getString)
    }

    /** Vercel project per backend website id, and the checks after deployments. */
    fun deployments(): Pair<Map<Int, String>, List<DeploymentResult>> = JSONObject(call("GET", "/v1/deployments")).let { o ->
        val links = o.getJSONObject("links")
        links.keys().asSequence().associate { it.toInt() to links.getString(it) } to o.getJSONArray("results").objects().map {
            val problems = it.getJSONArray("problems")
            DeploymentResult(it.getString("site"), it.millis("at"), it.optString("commit"), it.getString("verdict"), (0 until problems.length()).map(problems::getString))
        }
    }

    fun linkDeployments(siteId: Int, project: String) { call("PUT", "/v1/sites/$siteId/deployments", JSONObject().put("project", project.trim())) }

    fun codeTasks(): Pair<List<String>, List<CodeTask>> = JSONObject(call("GET", "/v1/developer")).let { o ->
        val repos = o.getJSONArray("repos")
        (0 until repos.length()).map(repos::getString) to o.getJSONArray("tasks").objects().map(::codeTask)
    }

    /** Reads the files and returns a suggestion. Nothing is changed before [answerCodeTask]. */
    fun planCode(repo: String, request: String, paths: List<String>): CodeTask =
        codeTask(JSONObject(call("POST", "/v1/developer", JSONObject().put("repo", repo).put("request", request).put("paths", JSONArray(paths)))))

    fun answerCodeTask(id: Int, approve: Boolean) { call("POST", "/v1/developer/$id/" + if (approve) "approve" else "reject") }

    private fun codeTask(o: JSONObject) = CodeTask(
        o.getInt("id"), o.getString("repo"), o.getString("request"), o.getString("summary"), o.getString("risk"), o.getString("status"),
        o.getJSONArray("edits").objects().map { CodeEdit(it.getString("path"), it.getString("old"), it.getString("new")) }, o.stringOrNull("pull_request"),
    )

    fun setEmergencyStop(on: Boolean) { call("PUT", "/v1/emergency-stop", JSONObject().put("on", on)) }

    fun sendTestNotification() { call("POST", "/v1/notifications/test") }

    /** Null when push is not set up, or the backend is older than this feature. */
    fun pushConfig(): PushConfig? = try {
        JSONObject(call("GET", "/v1/push-config")).let { PushConfig(it.getString("project_id"), it.getString("app_id"), it.getString("api_key"), it.getString("sender_id")) }
    } catch (e: BackendException) {
        null
    }

    fun savePushToken(token: String) { call("PUT", "/v1/push-token", JSONObject().put("token", token)) }

    /** Newest first. */
    fun notifications(after: Int): List<BackendNotification> = list("/v1/notifications?after=$after").map {
        BackendNotification(it.getInt("id"), it.getString("severity"), it.getString("title"), it.getString("body"), it.millis("at"), it.optString("kind"))
    }

    fun audit(): List<AuditEntry> = list("/v1/audit").map {
        AuditEntry(it.millis("at"), it.getString("actor"), it.getString("action"), it.getString("detail"))
    }

    private fun site(o: JSONObject): BackendSite {
        val r = o.getJSONObject("recovery")
        return BackendSite(
            id = o.getInt("id"),
            url = o.getString("url"),
            name = o.getString("name"),
            state = HealthState.parse(o.getString("state")),
            recovery = RecoverySettings(
                r.getInt("level"), r.getString("repo"), r.getString("workflow"), r.getString("ref"),
                r.getString("supabase_ref"), r.getString("supabase_name"),
            ),
        )
    }

    private fun inspection(o: JSONObject) = Inspection(
        id = o.getInt("id"),
        at = o.millis("at"),
        view = o.getString("profile"),
        reason = o.getString("reason"),
        state = o.getString("state"),
        findings = o.getJSONArray("findings").objects().map {
            InspectionFinding(it.getString("component"), it.getString("severity") == "critical", it.getString("detail"))
        },
        sha256 = o.stringOrNull("sha256"),
        changed = if (o.isNull("changed")) null else o.getDouble("changed"),
        hasImage = o.getBoolean("has_image"),
        hasDiff = o.getBoolean("has_diff"),
        hasBaseline = o.getBoolean("has_baseline"),
        isBaseline = o.getBoolean("is_baseline"),
    )

    private fun list(path: String): List<JSONObject> = JSONArray(call("GET", path)).objects()

    private fun call(method: String, path: String, body: JSONObject? = null): String = String(send(method, path, body), Charsets.UTF_8)

    private fun send(method: String, path: String, body: JSONObject?): ByteArray =
        execute(http, connection.url, method, path, body, connection.token)

    companion object {
        private val JSON = "application/json".toMediaType()

        /** Inspections open a real browser on the server, so an answer can take more than a minute. */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()

        /** Exchanges a one-time code for this phone's own token. */
        fun pair(url: String, code: String, deviceName: String, http: OkHttpClient = defaultClient()): BackendConnection {
            val body = JSONObject().put("code", code.trim()).put("name", deviceName.take(60).ifBlank { "Android phone" })
            val answer = JSONObject(String(execute(http, url, "POST", "/v1/pair", body, null), Charsets.UTF_8))
            return BackendConnection(url, answer.getString("token"))
        }

        /** Returns a clean https address, or null when the input is not usable. */
        fun cleanUrl(input: String): String? {
            val url = input.trim().trimEnd('/').toHttpUrlOrNull() ?: return null
            return if (url.isHttps) url.toString().trimEnd('/') else null
        }

        fun siteBody(site: Site, profile: SiteProfile): JSONObject = JSONObject()
            .put("url", site.url)
            .put("name", site.name)
            .put("maintenance_until", profile.maintenanceUntil / 1000)
            .put("profile", JSONObject()
                .put("expected_text", profile.expectedHomepageText ?: "")
                .put("slow_ms", profile.slowHomepageMs)
                .put("login_expected", profile.loginPageExpected)
                .put("min_products", profile.minProducts)
                .put("apis", JSONArray().also { array ->
                    profile.apis.forEach {
                        array.put(
                            JSONObject()
                                .put("path", it.path)
                                .put("label", it.label)
                                .put("failure_summary", it.failureSummary)
                                .put("is_list", it.expectArray)
                                .put("min_records", it.minRecords)
                                .put("required_fields", JSONArray(it.requiredFields))
                                .put("max_ms", it.maxResponseMs)
                                .put("weight", it.weight)
                        )
                    }
                }))

        private fun execute(http: OkHttpClient, base: String, method: String, path: String, body: JSONObject?, token: String?): ByteArray {
            val payload = when {
                body != null -> body.toString().toRequestBody(JSON)
                method == "POST" || method == "PUT" -> ByteArray(0).toRequestBody()
                else -> null
            }
            val request = Request.Builder().url(base + path).method(method, payload)
            if (token != null) request.header("Authorization", "Bearer $token")
            try {
                http.newCall(request.build()).execute().use { response ->
                    val bytes = response.body?.bytes() ?: ByteArray(0)
                    if (response.isSuccessful) return bytes
                    val detail = try {
                        JSONObject(String(bytes, Charsets.UTF_8)).optString("detail").takeIf { it.isNotBlank() && !it.startsWith("[") }
                    } catch (e: JSONException) {
                        null
                    }
                    throw BackendException(
                        detail ?: "The backend answered HTTP ${response.code}",
                        unpaired = response.code == 401 && token != null,
                    )
                }
            } catch (e: IOException) {
                throw BackendException("The backend could not be reached")
            }
        }
    }
}

/** The backend sends seconds as a decimal number. */
private fun JSONObject.millis(key: String): Long = (getDouble(key) * 1000).toLong()
