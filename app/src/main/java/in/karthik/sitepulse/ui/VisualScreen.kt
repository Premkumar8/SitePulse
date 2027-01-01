package `in`.karthik.sitepulse.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.Inspection
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val VIEWS = listOf("oneplus7" to "OnePlus 7", "mobile_390" to "Mobile", "tablet_768" to "Tablet", "desktop_1440" to "Desktop")

/** Real browser inspections of one website, run through the backend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualScreen(site: Site, store: SiteStore, backend: BackendStore, onClose: () -> Unit, onConnect: () -> Unit) {
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    var siteId by remember { mutableStateOf<Int?>(null) }
    var view by remember { mutableStateOf("oneplus7") }
    var history by remember { mutableStateOf<List<Inspection>>(emptyList()) }
    var selected by remember { mutableStateOf<Inspection?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                work()
            } catch (e: BackendException) {
                message = e.message
            } finally {
                busy = false
            }
        }
    }

    suspend fun reload(id: Int) {
        history = withContext(Dispatchers.IO) { client!!.inspections(id) }
    }

    LaunchedEffect(Unit) {
        if (client != null) run {
            val id = withContext(Dispatchers.IO) { client.sites().firstOrNull { it.url == site.url }?.id }
            siteId = id
            if (id != null) reload(id)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { if (selected != null) selected = null else onClose() }) { Text(tr("Back")) }
        ScreenTitle("Visual inspection")
        Caption(site.name)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Panel { BodyText(it, Palette.Amber) } }

        val open = selected
        when {
            client == null -> Panel {
                BodyText("Visual inspections run through your cloud backend, so that the inspector's password is never stored on this phone. Connect the backend first.")
                Button(onClick = onConnect) { Text(tr("Connect the backend")) }
            }
            open != null -> InspectionDetail(client, open, busy) {
                run {
                    withContext(Dispatchers.IO) { client.approveBaseline(open.id) }
                    siteId?.let { reload(it) }
                    selected = history.firstOrNull { it.id == open.id }
                    message = "This is now the approved screenshot for this screen size."
                }
            }
            else -> {
                Panel {
                    PanelTitle("Screen size")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VIEWS.forEach { (id, label) -> FilterChip(selected = view == id, onClick = { view = id }, label = { Text(label) }) }
                    }
                    Caption("Required text: " + (store.profile(site).expectedHomepageText ?: "none. Set it under Edit checks."))
                    Button(enabled = !busy, onClick = {
                        run {
                            // Sending the site first makes the inspection use the checks saved on this phone.
                            val result = withContext(Dispatchers.IO) {
                                client.inspect(client.saveSite(site, store.profile(site)).id.also { siteId = it }, view)
                            }
                            reload(siteId!!)
                            selected = result
                        }
                    }) { Text(tr(if (busy) "Working…" else "Inspect now")) }
                }
                Caption(if (history.isEmpty()) "No inspections yet" else "Inspection history")
                history.forEach { item ->
                    Panel(onClick = { selected = item }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Dot(resultColor(item.state))
                            BodyText("${resultLabel(item.state)}, ${viewLabel(item.view)}, ${formatTime(item.at)}")
                        }
                        Caption("Reason: ${item.reason}" + if (item.isBaseline) ", approved screenshot" else "")
                    }
                }
            }
        }
    }
}

private fun viewLabel(id: String) = VIEWS.firstOrNull { it.first == id }?.second ?: id
private fun resultColor(state: String) = when (state) {
    "PASS" -> Palette.Emerald
    "FAIL" -> Palette.Coral
    else -> Palette.Amber
}
private fun resultLabel(state: String) = when (state) {
    "PASS" -> "Passed"
    "FAIL" -> "Failed"
    else -> "Could not finish"
}

@Composable
private fun InspectionDetail(client: BackendClient, item: Inspection, busy: Boolean, onApprove: () -> Unit) {
    Panel {
        BodyText("${resultLabel(item.state)}, ${viewLabel(item.view)}, ${formatTime(item.at)}", resultColor(item.state))
        if (item.findings.isEmpty() && item.state == "PASS") BodyText("No problems found.")
        item.findings.forEach { BodyText("${it.component}: ${it.detail}", if (it.critical) Palette.Coral else Palette.Amber) }
        item.changed?.let { BodyText("${(it * 100).roundToInt()}% of the page differs from the approved screenshot.") }
        item.sha256?.let { Caption("Screenshot hash ${it.take(16)}…") }
    }
    if (!item.hasImage) {
        Panel { BodyText("No image is available. The inspector server returned only a hash. It needs the update described in visual-inspector/README.md.") }
        return
    }
    var mode by remember(item.id) { mutableStateOf("current") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = mode == "current", onClick = { mode = "current" }, label = { Text(tr("Screenshot")) })
        if (item.hasBaseline) FilterChip(selected = mode == "compare", onClick = { mode = "compare" }, label = { Text(tr("Before and after")) })
        if (item.hasDiff) FilterChip(selected = mode == "diff", onClick = { mode = "diff" }, label = { Text(tr("Changes")) })
    }
    when (mode) {
        "compare" -> CompareSlider(client, item.id)
        else -> RemoteImage(client, item.id, mode)
    }
    if (item.state == "PASS" && !item.isBaseline) {
        OutlinedButton(onClick = onApprove, enabled = !busy) { Text(tr("Approve as the correct look")) }
        Caption("Later inspections are compared with the approved screenshot.")
    }
}

private class LoadedImage(val image: ImageBitmap?, val error: String?)

@Composable
private fun loadImage(client: BackendClient, id: Int, kind: String): LoadedImage? {
    var loaded by remember(id, kind) { mutableStateOf<LoadedImage?>(null) }
    LaunchedEffect(id, kind) {
        loaded = withContext(Dispatchers.IO) {
            try {
                val bytes = client.image(id, kind)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                LoadedImage(bitmap?.asImageBitmap(), if (bitmap == null) "The image could not be read" else null)
            } catch (e: BackendException) {
                LoadedImage(null, e.message)
            }
        }
    }
    return loaded
}

@Composable
private fun RemoteImage(client: BackendClient, id: Int, kind: String) {
    val loaded = loadImage(client, id, kind)
    when {
        loaded == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        loaded.image == null -> BodyText(loaded.error.orEmpty(), Palette.Coral)
        else -> Image(
            loaded.image,
            contentDescription = if (kind == "diff") "Page with the changes marked in red" else "Screenshot of the page",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CompareSlider(client: BackendClient, id: Int) {
    val before = loadImage(client, id, "baseline")
    val after = loadImage(client, id, "current")
    var position by remember { mutableFloatStateOf(0.5f) }
    val old = before?.image
    val new = after?.image
    if (old == null || new == null) {
        val error = before?.error ?: after?.error
        if (error != null) BodyText(error, Palette.Coral) else LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    Slider(value = position, onValueChange = { position = it })
    Caption("Left: approved. Right: this inspection.")
    Box(Modifier.fillMaxWidth()) {
        Image(new, contentDescription = "This inspection", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
        Image(
            old, contentDescription = "Approved screenshot", contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().drawWithContent {
                clipRect(right = size.width * position) { this@drawWithContent.drawContent() }
            },
        )
    }
}
