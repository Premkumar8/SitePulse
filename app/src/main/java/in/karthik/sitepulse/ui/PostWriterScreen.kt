package `in`.karthik.sitepulse.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.AD_TEMPLATES
import `in`.karthik.sitepulse.creative.AdContent
import `in`.karthik.sitepulse.creative.AdRenderer
import `in`.karthik.sitepulse.creative.AdSize
import `in`.karthik.sitepulse.creative.ImageFormat
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.AiSettingsStore
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.CommandParser
import `in`.karthik.sitepulse.data.Language
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Network
import `in`.karthik.sitepulse.data.PhoneAi
import `in`.karthik.sitepulse.data.PostOrder
import `in`.karthik.sitepulse.data.PostWriter
import `in`.karthik.sitepulse.data.Product
import `in`.karthik.sitepulse.data.SocialState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** One written idea on the screen. [at] is when it should go out, [picture] is what is sent with it. */
private data class Draft(val texts: Map<Network, String>, val left: List<String>, val picture: Bitmap, val at: Long)

/** One sentence in, finished drafts out. Saving them posts nothing: each still needs the approval under Social media. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostWriterScreen(marketing: MarketingStore, backend: BackendStore, firstPrompt: String, onSaved: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    val products = remember { marketing.products() }
    val company = remember { marketing.company }
    var prompt by remember { mutableStateOf(firstPrompt) }
    var chosen by remember { mutableStateOf<Product?>(null) }
    var byHand by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(Language.ENGLISH) }
    var networks by remember { mutableStateOf(Network.entries.toSet()) }
    var ideas by remember { mutableStateOf(3) }
    var drafts by remember { mutableStateOf<List<Draft>>(emptyList()) }
    var social by remember { mutableStateOf<SocialState?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var photoFor by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { client?.let { c -> social = ask { c.social() }.first } }
    // The sentence usually names the software. A tap on another one wins.
    val product = if (byHand) chosen else CommandParser.findProduct(" ${prompt.lowercase()} ", products)
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) { loadPicture(context, uri) }?.let { image -> drafts = drafts.mapIndexed { i, d -> if (i == photoFor) d.copy(picture = image) else d } }
        }
    }
    fun change(index: Int, network: Network, text: String?) {
        drafts = drafts.mapIndexed { i, d -> if (i != index) d else d.copy(texts = if (text == null) d.texts - network else d.texts + (network to text)) }.filter { it.texts.isNotEmpty() || it.left.isNotEmpty() }
    }

    fun write() {
        val store = AiSettingsStore(context)
        val settings = store.load()
        if (settings == null) { message = "Connect an AI provider under More first. Google Gemini has a free plan."; return }
        busy = "Writing…"; message = null
        scope.launch {
            val posts = social?.posts.orEmpty().filter { it.stats.isNotEmpty() }.map { p -> p.text to p.stats.values.sumOf { it.first + it.second } }
            val order = PostOrder(prompt, product, company, language, networks, ideas, PostWriter.liked(posts))
            val day = System.currentTimeMillis() / 86_400_000
            try {
                val written = withContext(Dispatchers.IO) {
                    val ai = PhoneAi(settings)
                    var asked = 0L
                    val writer = PostWriter { system, user ->
                        if (!store.take(day)) throw BackendException("Today's limit of ${AiSettingsStore.DAILY} AI requests is reached.")
                        // Free plans count requests per minute.
                        Thread.sleep((asked + 4000 - System.currentTimeMillis()).coerceIn(0, 4000))
                        asked = System.currentTimeMillis()
                        ai.complete(system, user, json = true)
                    }
                    writer.write(order) { busy = "Writing idea ${it + 1} of $ideas…" }.also { done -> writer.stopped?.let { message = "Only ${done.size} of $ideas ideas were written. $it" } }
                }
                val days = PostWriter.days(ideas)
                drafts = withContext(Dispatchers.Default) {
                    written.mapIndexed { i, idea ->
                        val content = AdContent(company.name, idea.headline, idea.subline, emptyList(), "", "", listOf(company.phone, company.website.removePrefix("https://")).filter { it.isNotBlank() }.joinToString("  ·  "))
                        Draft(
                            idea.texts, idea.dropped.map { (n, why) -> "${n.label} left out: ${why.joinToString("; ")}" }, AdRenderer.render(PICTURES[i % PICTURES.size], content, AdSize.PORTRAIT),
                            LocalDate.now().plusDays(days[i].toLong()).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                        )
                    }
                }
            } catch (e: BackendException) {
                message = e.message
            }
            busy = null
        }
    }

    fun save() {
        busy = "Saving…"; message = null
        scope.launch {
            var saved = 0
            var problem: String? = null
            for (draft in drafts) for ((network, text) in draft.texts) {
                if (problem != null) break
                val accounts = social?.accounts.orEmpty().filter { it.network == network.id }.map { it.id }
                val picture = withContext(Dispatchers.Default) { Sharing.encode(draft.picture, ImageFormat.JPG) }
                val (done, wrong) = ask { client!!.saveSocialPost(null, text, accounts, draft.at, picture, false) }
                if (done != null) { saved++; drafts = drafts.map { if (it === draft || it.at == draft.at) it.copy(texts = it.texts - network) else it } } else problem = wrong
            }
            drafts = drafts.filter { it.texts.isNotEmpty() }
            busy = null
            if (problem == null) onSaved() else message = "$saved saved. The others are still here. $problem"
        }
    }

    FormPage("Posts from one sentence", onClose) {
        LongField("What should the posts be about?", prompt) { prompt = it }
        Caption("Example: Post about my QR menu for restaurants in Bari. Add your offer or date here, because the AI may not invent any.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            products.forEach { p -> FilterChip(selected = product?.id == p.id, onClick = { chosen = if (product?.id == p.id) null else p; byHand = true }, label = { Text(p.name) }) }
        }
        Caption(if (product == null) "No software chosen. The AI then knows only your sentence." else "The AI gets the confirmed features of ${product.name}.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Language.entries.forEach { l -> FilterChip(selected = language == l, onClick = { language = l }, label = { Text(l.label) }) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Network.entries.forEach { n -> FilterChip(selected = n in networks, onClick = { networks = if (n in networks) (networks - n).ifEmpty { networks } else networks + n }, label = { Text(n.label) }) }
            listOf(1, 3, 5).forEach { n -> FilterChip(selected = ideas == n, onClick = { ideas = n }, label = { Text(if (n == 1) "1 idea" else "$n ideas") }) }
        }
        Button(enabled = busy == null && prompt.trim().length >= 5, onClick = { write() }) { Text(tr("Write the posts")) }
        Caption("Your sentence and the features are sent to your AI provider. Phone numbers and email addresses are removed first.")
        busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Caption(it) }
        message?.let { BodyText(it, Palette.Amber) }
        drafts.forEachIndexed { i, draft ->
            Panel {
                PanelTitle("Idea ${i + 1}, ${formatTime(draft.at)}")
                Image(draft.picture.asImageBitmap(), contentDescription = "Picture of idea ${i + 1}", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { photoFor = i; photo.launch("image/*") }) { Text(tr("Use my own photo")) }
                draft.texts.forEach { (network, text) ->
                    LongField(network.label, text) { change(i, network, it) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            // Most apps take the picture and drop the text, so the text also goes to the clipboard.
                            context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Post", text))
                            message = "The text is copied. Paste it next to the picture."
                            scope.launch { Sharing.file(context, "post-${network.id}.jpg", withContext(Dispatchers.Default) { Sharing.encode(draft.picture, ImageFormat.JPG) }, "image/jpeg") }
                        }) { Text(tr("Share by hand")) }
                        TextButton(onClick = { change(i, network, null) }) { Text(tr("Remove"), color = Palette.Coral) }
                    }
                }
                draft.left.forEach { Caption(it) }
            }
        }
        val count = drafts.sumOf { it.texts.size }
        if (count > 0) {
            BodyText("Read every text. An AI can sound sure and still be wrong.", Palette.Amber)
            if (client == null) Caption("Connect the backend to plan and post them automatically. Until then, share them by hand.")
            else {
                Button(enabled = busy == null, onClick = { save() }) { Text("${tr("Save as drafts")} ($count)") }
                Caption("Saving posts nothing. You approve them on the next page.")
            }
        }
    }
}

private val PICTURES = listOf("Midnight", "Warm paper", "Diagonal blue", "Emerald card", "Charcoal and gold").map { name -> AD_TEMPLATES.first { it.name == name } }
