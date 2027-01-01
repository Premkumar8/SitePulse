package `in`.karthik.sitepulse.data

import org.json.JSONArray
import org.json.JSONObject

enum class StepKind(val label: String) { OPEN("Open the page"), SEE("Wait for this text"), TAP("Tap on this text") }

data class Step(val kind: StepKind, val text: String)

data class Journey(val id: String, val siteUrl: String, val name: String, val steps: List<Step>)

data class JourneyResult(val journeyId: String, val at: Long, val passed: Boolean, val failedStep: Int?, val detail: String, val millis: Long)

/** Paths a visitor takes through a website. A test may look and move, but never send anything. */
class JourneyStore(private val kv: KeyValueStore) {
    fun all(siteUrl: String): List<Journey> = everything().filter { it.siteUrl == siteUrl }

    private fun everything(): List<Journey> = kv.get("journeys")?.let { raw ->
        JSONArray(raw).objects().map { o -> Journey(o.getString("id"), o.getString("site"), o.getString("name"), o.getJSONArray("steps").objects().map { Step(StepKind.valueOf(it.getString("kind")), it.getString("text")) }) }
    } ?: emptyList()

    fun save(journey: Journey) = write(everything().filter { it.id != journey.id } + journey)
    fun remove(id: String) = write(everything().filter { it.id != id })

    private fun write(list: List<Journey>) = kv.put("journeys", JSONArray().also { a -> list.forEach { j ->
        a.put(JSONObject().put("id", j.id).put("site", j.siteUrl).put("name", j.name).put("steps", JSONArray().also { s -> j.steps.forEach { s.put(JSONObject().put("kind", it.kind.name).put("text", it.text)) } }))
    } }.toString())

    /** Newest first. */
    fun results(journeyId: String): List<JourneyResult> = kv.get("results:$journeyId")?.let { raw ->
        JSONArray(raw).objects().map { JourneyResult(journeyId, it.getLong("at"), it.getBoolean("ok"), if (it.isNull("step")) null else it.getInt("step"), it.getString("detail"), it.getLong("ms")) }
    } ?: emptyList()

    fun add(result: JourneyResult) = kv.put("results:${result.journeyId}", JSONArray().also { a -> (listOf(result) + results(result.journeyId)).take(20).forEach {
        a.put(JSONObject().put("at", it.at).put("ok", it.passed).put("step", it.failedStep ?: JSONObject.NULL).put("detail", it.detail).put("ms", it.millis))
    } }.toString())
}

object JourneyRules {
    private val SENDING = Regex("""\b(pay|buy|order now|place order|checkout|delete|remove|send|submit|confirm|book|subscribe|sign up|register|log ?out|paga|acquista|ordina|elimina|invia|conferma|prenota|anmelden|kaufen)\b""", RegexOption.IGNORE_CASE)

    /** Returns what is wrong, or null. */
    fun problem(name: String, steps: List<Step>): String? = when {
        name.isBlank() -> "Give the test a name."
        steps.isEmpty() || steps.first().kind != StepKind.OPEN -> "The first step must open a page."
        steps.none { it.kind == StepKind.SEE } -> "Add at least one text that must appear. Otherwise the test proves nothing."
        steps.any { it.kind != StepKind.OPEN && it.text.isBlank() } -> "Every step needs a text."
        steps.any { it.kind == StepKind.OPEN && it.text.isNotBlank() && !it.text.startsWith("/") } -> "A page starts with /, such as /menu."
        steps.any { it.kind == StepKind.TAP && SENDING.containsMatchIn(it.text) } -> "This test may not tap buttons that order, pay, send or delete."
        else -> null
    }

    /** Returns "wait" until the text is there, and "done" afterwards. The text travels as data, never as code. */
    fun script(step: Step): String {
        val wanted = JSONObject.quote(step.text.trim().lowercase())
        return if (step.kind == StepKind.SEE) "(function(){return (document.body&&document.body.innerText||'').toLowerCase().indexOf($wanted)>=0?'done':'wait'})()"
        else """(function(){var w=$wanted,best=null;document.querySelectorAll('a,button,[role=button],[role=tab],[onclick],label,summary,h2,h3,li,div').forEach(function(e){
var r=e.getBoundingClientRect(),t=(e.innerText||e.getAttribute('aria-label')||'').trim().toLowerCase();if(r.width<4||r.height<4||t.indexOf(w)<0)return;
var score=t.length+(e.matches('a,button,[role=button],[role=tab],[onclick]')?0:5000);if(!best||score<best.s)best={e:e,s:score}});
if(!best)return 'wait';var f=best.e.closest('button');if(f&&f.form&&f.type==='submit')return 'form';best.e.scrollIntoView({block:'center'});best.e.click();return 'done'})()"""
    }
}
