package `in`.karthik.sitepulse.ui

import android.content.Intent
import android.net.Uri
import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.karthik.sitepulse.data.AiSettings
import `in`.karthik.sitepulse.data.AiSettingsStore
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BusinessNumbers
import `in`.karthik.sitepulse.data.Journey
import `in`.karthik.sitepulse.data.JourneyResult
import `in`.karthik.sitepulse.data.JourneyRules
import `in`.karthik.sitepulse.data.JourneyStore
import `in`.karthik.sitepulse.data.Ledger
import `in`.karthik.sitepulse.data.MarketCount
import `in`.karthik.sitepulse.data.MarketResearch
import `in`.karthik.sitepulse.data.OkHttpProbe
import `in`.karthik.sitepulse.data.PhoneAi
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.QuotaStore
import `in`.karthik.sitepulse.data.SalesCsv
import `in`.karthik.sitepulse.data.SecurityCheck
import `in`.karthik.sitepulse.data.SecurityFinding
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.Step
import `in`.karthik.sitepulse.data.StepKind
import `in`.karthik.sitepulse.work.DistributionLink
import `in`.karthik.sitepulse.work.SalesLink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.FormBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.Locale

@Composable
fun SecurityScreen(site: Site, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<List<SecurityFinding>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage("Security check", onClose) {
        Caption(site.name)
        Caption("Opens the page once, like a visitor, and reads the answer. It attacks nothing and tries no passwords.")
        Button(enabled = !busy, onClick = {
            busy = true; error = null
            scope.launch {
                try {
                    found = withContext(Dispatchers.IO) {
                        OkHttpProbe.defaultClient().newCall(Request.Builder().url(site.url).header("User-Agent", "SitePulse/0.2 Android").build()).execute().use { r ->
                            SecurityCheck.judge(r.headers.toMultimap().mapValues { it.value.joinToString(", ") }, r.headers("Set-Cookie"), r.peekBody(2_000_000).string())
                        }
                    }
                } catch (e: IOException) {
                    error = "The page could not be opened."
                } finally {
                    busy = false
                }
            }
        }) { Text(tr(if (busy) "Checking…" else "Check now")) }
        error?.let { BodyText(it, Palette.Coral) }
        found?.let { list ->
            val serious = list.count { it.serious }
            BodyText(if (serious > 0) "$serious serious problem${if (serious == 1) "" else "s"}" else "No serious problem visible in this page", if (serious > 0) Palette.Coral else Palette.Emerald)
            list.filter { !it.good }.forEach { f ->
                Panel {
                    BodyText(f.title, if (f.serious) Palette.Coral else Palette.Amber)
                    Caption(f.advice)
                }
            }
            val good = list.filter { it.good }
            if (good.isNotEmpty()) Panel { PanelTitle("In order"); good.forEach { BodyText("✓ ${it.title}") } }
            Caption("This is a first look at one public page. It does not replace a security audit.")
        }
    }
}

private class Runner(private val host: String?) : WebViewClient() {
    var loaded = CompletableDeferred<Boolean>()
    var blocked = false
    override fun onPageFinished(view: WebView, url: String) { loaded.complete(true) }
    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) { if (request.isForMainFrame) loaded.complete(false) }
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.url.host != host || request.url.scheme != "https"
    /** The page may read, but nothing that could send or change data leaves the phone. */
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.method.uppercase() in setOf("GET", "HEAD", "OPTIONS")) return null
        blocked = true
        return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), "".byteInputStream())
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun JourneyScreen(site: Site, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { JourneyStore(PrefsKeyValueStore(context, "journeys")) }
    var journeys by remember { mutableStateOf(store.all(site.url)) }
    var editing by remember { mutableStateOf<Journey?>(null) }
    var running by remember { mutableStateOf<Journey?>(null) }
    var progress by remember { mutableStateOf("") }

    editing?.let { journey ->
        JourneyEditor(journey, onCancel = { editing = null }, onDelete = { store.remove(journey.id); journeys = store.all(site.url); editing = null }) {
            store.save(it); journeys = store.all(site.url); editing = null
        }
        return
    }

    suspend fun run(view: WebView, runner: Runner, journey: Journey) {
        val started = System.currentTimeMillis()
        var failed: Int? = null
        var detail = ""
        for ((i, step) in journey.steps.withIndex()) {
            progress = "Step ${i + 1} of ${journey.steps.size}: ${step.kind.label.lowercase()} ${step.text}"
            val ok = when (step.kind) {
                StepKind.OPEN -> {
                    runner.loaded = CompletableDeferred()
                    view.loadUrl(site.url.trimEnd('/') + step.text.ifBlank { "/" })
                    withTimeoutOrNull(30_000) { runner.loaded.await() } == true
                }
                else -> withTimeoutOrNull(12_000) {
                    while (true) {
                        val answer = CompletableDeferred<String>()
                        view.evaluateJavascript(JourneyRules.script(step)) { answer.complete(it.trim('"')) }
                        when (answer.await()) { "done" -> return@withTimeoutOrNull true; "form" -> { detail = "This button sends a form, so it was not tapped."; return@withTimeoutOrNull false } }
                        delay(400)
                    }
                    @Suppress("UNREACHABLE_CODE") false
                } == true
            }
            if (!ok) {
                failed = i + 1
                if (detail.isEmpty()) detail = when (step.kind) { StepKind.OPEN -> "The page did not open."; StepKind.SEE -> "\"${step.text}\" did not appear."; StepKind.TAP -> "\"${step.text}\" was not found." }
                break
            }
            if (step.kind == StepKind.TAP) delay(700)
        }
        if (failed != null && runner.blocked) detail += " The page tried to send data, and the test blocked that."
        store.add(JourneyResult(journey.id, System.currentTimeMillis(), failed == null, failed, detail, System.currentTimeMillis() - started))
        running = null
    }

    FormPage("Visitor tests", onClose) {
        Caption(site.name)
        Caption("Follows a visitor's path in this phone's browser. It can look and tap, but it cannot send forms, orders or payments.")
        running?.let { journey ->
            LinearProgressIndicator(Modifier.fillMaxWidth())
            BodyText(progress)
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(520.dp),
                factory = { c ->
                    WebView(c).apply {
                        val runner = Runner(Uri.parse(site.url).host)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = runner
                        // Every test starts as a new visitor.
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        scope.launch { run(this@apply, runner, journey) }
                    }
                },
                onRelease = { it.stopLoading(); it.destroy() },
            )
        }
        journeys.forEach { j ->
            Panel {
                PanelTitle(j.name)
                val results = remember(running, journeys) { store.results(j.id) }
                results.firstOrNull()?.let { r ->
                    BodyText(if (r.passed) "Passed ${formatTime(r.at)}, ${r.millis / 1000} s" else "Failed at step ${r.failedStep}: ${r.detail}", if (r.passed) Palette.Emerald else Palette.Coral)
                    if (results.size > 1) Caption("${results.count { it.passed }} of the last ${results.size} tests passed")
                } ?: Caption("Not tested yet")
                FlowButtons {
                    Button(enabled = running == null, onClick = { running = j }) { Text(tr("Run test")) }
                    TextButton(onClick = { editing = j }) { Text(tr("Edit")) }
                }
            }
        }
        OutlinedButton(onClick = { editing = Journey("j${System.currentTimeMillis()}", site.url, "", listOf(Step(StepKind.OPEN, "/"), Step(StepKind.SEE, ""))) }) { Text(tr("Add a test")) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowButtons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun JourneyEditor(journey: Journey, onCancel: () -> Unit, onDelete: () -> Unit, onSave: (Journey) -> Unit) {
    var name by remember { mutableStateOf(journey.name) }
    val steps = remember { mutableStateListOf<Step>().apply { addAll(journey.steps) } }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage(if (journey.name.isEmpty()) "Add a test" else "Edit test", onCancel) {
        Field("Name, such as Dinner menu opens", name) { name = it }
        steps.forEachIndexed { i, step ->
            Panel {
                FlowButtons { StepKind.entries.forEach { k -> FilterChip(selected = step.kind == k, onClick = { steps[i] = step.copy(kind = k) }, label = { Text(k.label) }) } }
                Field(if (step.kind == StepKind.OPEN) "Page, such as /menu" else "Text", step.text) { steps[i] = step.copy(text = it) }
                if (i > 0) TextButton(onClick = { steps.removeAt(i) }) { Text(tr("Remove step")) }
            }
        }
        OutlinedButton(onClick = { steps.add(Step(StepKind.TAP, "")) }) { Text(tr("Add step")) }
        error?.let { BodyText(it, Palette.Coral) }
        Button(onClick = {
            error = JourneyRules.problem(name, steps)
            if (error == null) onSave(journey.copy(name = name.trim(), steps = steps.map { it.copy(text = it.text.trim()) }))
        }) { Text(tr("Save")) }
        if (journey.name.isNotEmpty()) TextButton(onClick = onDelete) { Text(tr("Delete test"), color = Palette.Coral) }
    }
}

@Composable
fun QuotaScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { QuotaStore(PrefsKeyValueStore(context, "quotas")) }
    var list by remember { mutableStateOf(store.all()) }
    val now = remember { System.currentTimeMillis() }
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    FormPage("Free plan limits", onClose) {
        val connection = remember { `in`.karthik.sitepulse.data.BackendStore(context).connection() }
        if (connection != null) {
            Button(onClick = {
                note = "…"
                scope.launch {
                    note = try {
                        val (values, missing) = withContext(Dispatchers.IO) { BackendClient(connection).usage() }
                        store.apply(values, System.currentTimeMillis()); list = store.all()
                        (listOf("${values.size} values measured by the backend.") + missing).joinToString("\n")
                    } catch (e: BackendException) {
                        if (e.message == "Not Found") "Your backend is older than this feature. It works after the backend is updated." else e.message.orEmpty()
                    }
                }
            }) { Text(tr("Get the numbers from the backend")) }
            if (note.isNotBlank()) BodyText(note)
        }
        Caption("Open the provider's page, then enter what it shows. Site Pulse warns at 50, 75, 90 and 100%. It never buys or changes a plan.")
        list.forEach { q ->
            var used by remember(q.id, q.used) { mutableStateOf(q.used?.let { plain(it) } ?: "") }
            var limit by remember(q.id) { mutableStateOf(q.limit?.let { plain(it) } ?: "") }
            Panel {
                PanelTitle(q.provider)
                Caption(q.what)
                val percent = q.percent
                BodyText(if (percent == null) "Not entered yet" else "$percent% used", if (percent == null) Palette.Muted else if (percent >= 90) Palette.Coral else if (percent >= 75) Palette.Amber else Palette.Emerald)
                q.advice?.let { BodyText(it) }
                if (percent != null && q.stale(now)) Caption("Entered more than a week ago")
                Field("Used (${q.unit})", used, number = true) { used = it }
                Field("Limit (${q.unit})", limit, number = true) { limit = it }
                FlowButtons {
                    Button(onClick = {
                        store.save(q.copy(used = used.replace(',', '.').toDoubleOrNull(), limit = limit.replace(',', '.').toDoubleOrNull(), updatedAt = System.currentTimeMillis())); list = store.all()
                    }) { Text(tr("Save")) }
                    TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(q.link))) } }) { Text(tr("Open the provider")) }
                }
            }
        }
        Caption("Neon's limit was looked up on 28 December 2026. Enter the other limits from your own account pages.")
    }
}

private fun plain(value: Double) = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

@Composable
fun SalesDataScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kv = remember { PrefsKeyValueStore(context, "business") }
    var numbers by remember { mutableStateOf(kv.get("last")?.let { runCatching { BusinessNumbers.parse(it) }.getOrNull() }) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            error = null
            try {
                numbers = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { input -> input.readBytes().also { if (it.size > 20_000_000) throw SalesCsv.Unreadable("The file is larger than 20 MB.") }.toString(Charsets.UTF_8) }.orEmpty()
                    SalesCsv.read(uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "Export", text, System.currentTimeMillis()).also { kv.put("last", it.toJson()) }
                }
            } catch (e: SalesCsv.Unreadable) {
                error = e.message
            } catch (e: IOException) {
                error = "The file could not be opened."
            }
        }
    }
    fun money(v: Double) = "%,.0f".format(Locale.ENGLISH, v)
    FormPage("Sales numbers", onClose) {
        Caption("Import a CSV export from your shop, ERP or restaurant system. It needs a date and an amount column; a product column is optional. The file stays on this phone, and only totals are saved, never customer names.")
        Button(onClick = { pick.launch("*/*") }) { Text(tr("Choose a CSV file")) }
        var url by remember { mutableStateOf(SalesLink.address(context) ?: "") }
        var key by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var round by remember { mutableStateOf(0) }
        var other by remember { mutableStateOf(0) }
        Panel {
            PanelTitle("Connect your system")
            Caption("If your shop, ERP or restaurant system offers a sales export at a web address, Site Pulse can read it once a day. It accepts CSV, or JSON as a list. It only reads.")
            Field("Address, starting with https://", url) { url = it }
            SecretField("Key (optional)", key) { key = it }
            FlowButtons {
                Button(enabled = !busy && url.isNotBlank(), onClick = {
                    val clean = SalesLink.cleanUrl(url)
                    if (clean == null) error = "Enter a full https:// address." else scope.launch {
                        busy = true; error = null
                        try {
                            numbers = withContext(Dispatchers.IO) {
                                // Tested before it is saved. An empty key keeps the saved one for the same address.
                                if (key.isNotBlank() || clean != SalesLink.address(context)) {
                                    SalesLink.fetch(clean, key.trim().ifEmpty { null }, System.currentTimeMillis())
                                    SalesLink.save(context, clean, key.trim())
                                    DistributionLink.clear(context)
                                }
                                SalesLink.fetch(context, System.currentTimeMillis())
                            }
                            key = ""; other++
                        } catch (e: SalesCsv.Unreadable) {
                            error = e.message
                        }
                        busy = false
                    }
                }) { Text(tr(if (busy) "Working…" else "Get sales now")) }
                if (SalesLink.address(context) != null) TextButton(onClick = { SalesLink.clear(context); url = "" }) { Text(tr("Remove the connection")) }
            }
        }
        error?.let { BodyText(it, Palette.Coral) }
        androidx.compose.runtime.key(other) { DistributionPanel { round++; numbers = kv.get("last")?.let { runCatching { BusinessNumbers.parse(it) }.getOrNull() } } }
        androidx.compose.runtime.key(round) { LedgerPanels(kv) }
        numbers?.let { n ->
            Panel {
                PanelTitle(n.name)
                Caption("${n.from} to ${n.to}, imported ${formatTime(n.importedAt)}")
                BodyText("${n.sales} sales, total ${money(n.total)}, average ${money(n.average)}")
                if (n.skipped > 0) BodyText("${n.skipped} rows were skipped, because the date or amount could not be read.", Palette.Amber)
                BodyText(n.change() ?: "A comparison needs two complete months.")
            }
            Panel { PanelTitle("Per month"); BarChart(n.months.takeLast(12).map { (m, v) -> Bar("$m", v.toLong().coerceAtLeast(0), money(v)) }, "Sales per month"); n.months.takeLast(12).forEach { (m, v) -> BodyText("$m   ${money(v)}") } }
            if (n.products.isNotEmpty()) Panel { PanelTitle("Best products"); n.products.forEach { (p, v) -> BodyText("$p   ${money(v)}") } }
            Panel { PanelTitle("Per weekday"); n.weekdays.forEach { (d, v) -> BodyText("${d.name.lowercase().replaceFirstChar(Char::uppercase)}   ${money(v)}") } }
        }
    }
}

/** Asks OpenStreetMap once. Throws an [IOException] when the free service does not answer. */
internal suspend fun countOnMap(place: String, trade: `in`.karthik.sitepulse.data.Trade): MarketCount = withContext(Dispatchers.IO) {
    val query = MarketResearch.query(place, trade) ?: throw IOException("Not a city")
    val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    http.newCall(Request.Builder().url(MarketResearch.URL).header("User-Agent", "SitePulse/0.2 Android (Eagle Innovations)").post(FormBody.Builder().add("data", query).build()).build()).execute().use { r ->
        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        try { MarketResearch.parse(r.body?.string().orEmpty(), place, trade, System.currentTimeMillis()) } catch (e: org.json.JSONException) { throw IOException("Unknown answer") }
    }
}

/** The owner's own distribution app as a source, with the owner's own login. */
@Composable
private fun DistributionPanel(onRead: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var connected by remember { mutableStateOf(DistributionLink.connected(context)) }
    var address by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(work: () -> Unit) = scope.launch {
        busy = true
        error = try { withContext(Dispatchers.IO) { work() }; password = ""; onRead(); null } catch (e: SalesCsv.Unreadable) { e.message }
        connected = DistributionLink.connected(context)
        busy = false
    }
    Panel {
        PanelTitle("Eagle Distribution")
        Caption("Reads orders, invoices and stock of your distribution app once a day. It only reads. Names of shops are never stored.")
        if (connected) {
            BodyText(tr("Connected"), Palette.Emerald)
            if (DistributionLink.open(context)) BodyText("Your database is open: anyone on the internet can read it. Finish the steps in SECURITY_SETUP.md.", Palette.Coral)
            DistributionLink.samples(context).let { if (it > 0) BodyText("$it orders belong to example shops of an older version. They are part of these totals until you delete them there.", Palette.Amber) }
            Caption("An order counts as overdue after ${`in`.karthik.sitepulse.data.Distribution.DAYS_TO_PAY} days without full payment.")
            FlowButtons {
                Button(enabled = !busy, onClick = { run { DistributionLink.update(context, System.currentTimeMillis()) } }) { Text(tr(if (busy) "Working…" else "Read the numbers now")) }
                TextButton(enabled = !busy, onClick = { DistributionLink.clear(context); connected = false }) { Text(tr("Remove the connection")) }
            }
        } else {
            Field("Address of the dashboard", address) { address = it }
            Field("Email", email) { email = it }
            SecretField("Password", password) { password = it }
            Caption("The password is used once to sign in and is not stored.")
            Button(enabled = !busy && address.isNotBlank() && email.isNotBlank() && password.isNotEmpty(), onClick = {
                val clean = SalesLink.cleanUrl(address)
                if (clean == null) error = "Enter a full https:// address." else run { DistributionLink.connect(context, clean, email, password, System.currentTimeMillis()) }
            }) { Text(tr(if (busy) "Working…" else "Connect")) }
        }
        error?.let { BodyText(it, Palette.Coral) }
    }
}

/** Open invoices and stock from CSV exports. Only totals and item names are kept. */
@Composable
private fun LedgerPanels(kv: PrefsKeyValueStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var invoices by remember { mutableStateOf(kv.get("invoices")?.let { runCatching { Ledger.invoicesFrom(it) }.getOrNull() }) }
    var stock by remember { mutableStateOf(kv.get("stock")?.let { runCatching { Ledger.stockFrom(it) }.getOrNull() }) }
    var forStock by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            error = try {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { input -> input.readBytes().also { if (it.size > 20_000_000) throw SalesCsv.Unreadable("The file is larger than 20 MB.") }.toString(Charsets.UTF_8) }.orEmpty()
                    val now = System.currentTimeMillis()
                    if (forStock) Ledger.stock(text, now).also { kv.put("stock", Ledger.toJson(it)); stock = it }
                    else Ledger.invoices(text, java.time.LocalDate.now(), now).also { kv.put("invoices", Ledger.toJson(it)); invoices = it }
                }
                null
            } catch (e: SalesCsv.Unreadable) { e.message } catch (e: IOException) { "The file could not be opened." }
        }
    }
    fun money(v: Double) = "%,.0f".format(Locale.ENGLISH, v)
    Panel {
        PanelTitle("Open invoices")
        invoices?.let { i ->
            BodyText("${i.open} open, total ${money(i.openTotal)}")
            if (i.overdue > 0) BodyText("${i.overdue} overdue, total ${money(i.overdueTotal)}, the oldest since ${i.oldest}", Palette.Coral)
            Caption("Imported ${formatTime(i.at)}" + if (i.skipped > 0) ", ${i.skipped} rows could not be read" else "")
        } ?: Caption("A CSV file with the columns Amount and Due date, and optionally Paid.")
        OutlinedButton(onClick = { forStock = false; pick.launch("*/*") }) { Text(tr("Import invoices")) }
    }
    Panel {
        PanelTitle("Stock")
        stock?.let { s ->
            BodyText("${s.items} items, ${s.empty.size} empty, ${s.low.size} below the minimum")
            if (s.empty.isNotEmpty()) BodyText("Empty: ${s.empty.joinToString()}", Palette.Coral)
            if (s.low.isNotEmpty()) BodyText("Low: ${s.low.joinToString()}", Palette.Amber)
            Caption("Imported ${formatTime(s.at)}" + if (s.skipped > 0) ", ${s.skipped} rows could not be read" else "")
        } ?: Caption("A CSV file with the columns Item and Quantity, and optionally Minimum.")
        OutlinedButton(onClick = { forStock = true; pick.launch("*/*") }) { Text(tr("Import stock")) }
    }
    error?.let { BodyText(it, Palette.Coral) }
}

@Composable
fun ResearchScreen(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var place by remember { mutableStateOf("") }
    var trade by remember { mutableStateOf(MarketResearch.TRADES.first()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val store = remember { `in`.karthik.sitepulse.data.ResearchStore(PrefsKeyValueStore(context, "research")) }
    val results = remember { mutableStateListOf<MarketCount>().apply { addAll(store.counts()) } }
    FormPage("Market research", onClose) {
        Caption("Counts businesses in a city, and how many of them list a website. Free, from OpenStreetMap. Only the city and the trade are sent.")
        Field("City, in its local spelling", place) { place = it }
        ScrollRow { MarketResearch.TRADES.forEach { t -> FilterChip(selected = trade == t, onClick = { trade = t }, label = { Text(t.label) }) } }
        Button(enabled = !busy && place.isNotBlank(), onClick = {
            val query = MarketResearch.query(place, trade)
            if (query == null) error = "Enter only the name of the city." else {
                busy = true; error = null
                scope.launch {
                    try {
                        val count = countOnMap(place, trade)
                        store.add(count)
                        results.removeAll { it.trade == count.trade && it.place.equals(count.place, ignoreCase = true) }
                        results.add(0, count)
                    } catch (e: IOException) {
                        error = "OpenStreetMap did not answer. The free service is sometimes busy, so try again in a few minutes."
                    } finally {
                        busy = false
                    }
                }
            }
        }) { Text(tr(if (busy) "Counting…" else "Count")) }
        error?.let { BodyText(it, Palette.Coral) }
        results.forEach { r ->
            Panel {
                PanelTitle(r.trade)
                Caption(formatTime(r.at))
                BodyText(r.summary())
                if (r.withoutWebsite.isNotEmpty()) Caption("Without a website on the map: ${r.withoutWebsite.joinToString()}")
            }
        }
        Caption(MarketResearch.NOTE)
    }
}

@Composable
fun AiSettingsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AiSettingsStore(context) }
    val saved = remember { store.load() }
    var anthropic by remember { mutableStateOf(saved?.anthropic ?: false) }
    var url by remember { mutableStateOf(saved?.url ?: "") }
    var model by remember { mutableStateOf(saved?.model ?: "") }
    var key by remember { mutableStateOf("") }
    var message by remember { mutableStateOf(if (saved == null) "Not connected. Everything works without AI." else "Connected to ${saved.url}") }
    FormPage("AI provider", onClose) {
        BodyText(message)
        Caption("Optional. Used only for sentences the assistant does not know, when you tap \"Improve with AI\", and to write posts. Names of websites and texts you choose are sent. Email addresses, phone numbers and long codes are removed first. At most ${AiSettingsStore.DAILY} requests a day.")
        FlowButtons {
            FilterChip(selected = !anthropic, onClick = { anthropic = false }, label = { Text(tr("OpenAI-compatible")) })
            FilterChip(selected = anthropic, onClick = { anthropic = true }, label = { Text(tr("Anthropic")) })
            OutlinedButton(onClick = { anthropic = false; url = PhoneAi.GEMINI_URL; model = PhoneAi.GEMINI_MODEL; message = "Now enter your free key from Google AI Studio, then tap Test and save." }) { Text(tr("Google Gemini, free plan")) }
        }
        if (url == PhoneAi.GEMINI_URL) Caption("On the free plan Google may read and use what you send. Never enter customer data. Do not add a card in Google AI Studio, then nothing can be charged.")
        Field("Address, starting with https://", url) { url = it }
        Field("Model", model) { model = it }
        SecretField(if (saved?.key.isNullOrEmpty()) "Key" else "Key (leave empty to keep the saved one)", key) { key = it }
        Caption("Choose a provider with a free plan. Costs, if any, are between you and the provider. The key is encrypted on this phone and is not part of a backup.")
        FlowButtons {
            Button(enabled = model.isNotBlank(), onClick = {
                val clean = BackendClient.cleanUrl(url)
                if (clean == null) message = "Enter a full https:// address." else {
                    val settings = AiSettings(anthropic, clean, model.trim(), key.trim().ifEmpty { if (clean == saved?.url) saved.key else "" })
                    message = "Testing…"
                    scope.launch {
                        message = try {
                            withContext(Dispatchers.IO) { PhoneAi(settings).complete("Answer with one word.", "Say ready.") }
                            store.save(settings); key = ""
                            "Connected. The test question was answered."
                        } catch (e: BackendException) {
                            "Not saved. ${e.message}"
                        }
                    }
                }
            }) { Text(tr("Test and save")) }
            if (saved != null) TextButton(onClick = { store.clear(); message = "Removed." }) { Text(tr("Remove"), color = Palette.Coral) }
        }
    }
}
