package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

data class Site(
    val url: String,
    val name: String,
    val workflowUrl: String? = null,
)

data class CheckResult(
    val url: String,
    val ok: Boolean,
    val httpCode: Int?,
    val message: String,
    val responseMs: Long,
    val checkedAt: Long,
)

fun CheckResult.toJson(): JSONObject = JSONObject()
    .put("url", url)
    .put("ok", ok)
    .put("httpCode", httpCode ?: JSONObject.NULL)
    .put("message", message)
    .put("responseMs", responseMs)
    .put("checkedAt", checkedAt)

fun JSONObject.toCheckResult(): CheckResult = CheckResult(
    url = getString("url"),
    ok = getBoolean("ok"),
    httpCode = if (isNull("httpCode")) null else getInt("httpCode"),
    message = getString("message"),
    responseMs = getLong("responseMs"),
    checkedAt = getLong("checkedAt"),
)

fun JSONArray.toCheckResults(): List<CheckResult> =
    (0 until length()).map { getJSONObject(it).toCheckResult() }
