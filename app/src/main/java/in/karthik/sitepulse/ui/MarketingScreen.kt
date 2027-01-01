package `in`.karthik.sitepulse.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.BeforeAfter
import `in`.karthik.sitepulse.creative.ImageFormat
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.AiSettingsStore
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.ChannelResult
import `in`.karthik.sitepulse.data.PhoneAi
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.ResultStore
import `in`.karthik.sitepulse.data.Asset
import `in`.karthik.sitepulse.data.AssetStatus
import `in`.karthik.sitepulse.data.AssetType
import `in`.karthik.sitepulse.data.Campaign
import `in`.karthik.sitepulse.data.CampaignWriter
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Language
import `in`.karthik.sitepulse.data.MarketingAdvice
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Product
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface Page {
    data object Home : Page
    data class EditProduct(val product: Product?) : Page
    data class Market(val product: Product) : Page
    data class Show(val campaignId: String) : Page
    data class Design(val product: Product?) : Page
    data object MyCompany : Page
    data object Leads : Page
    data class Business(val start: String) : Page
    data object Opportunities : Page
    data object Analytics : Page
    data class Social(val text: String?) : Page
    data class Posts(val prompt: String) : Page
    data object Portfolio : Page
    data object SalesNumbers : Page
    data object Research : Page
    data object BeforeAfter : Page
    data class Results(val campaign: Campaign) : Page
    data class News(val product: Product) : Page
    data class Slides(val product: Product) : Page
}

/** Everything here stays on the phone until the user shares it. */
@Composable
fun MarketingScreen(marketing: MarketingStore, sales: SalesStore, sites: SiteStore, backend: BackendStore, start: String?, onStarted: () -> Unit, onConnect: () -> Unit) {
    var page by remember { mutableStateOf(firstPage(start, marketing)) }
    LaunchedEffect(Unit) { onStarted() }
    var version by remember { mutableStateOf(0) }
    val home: () -> Unit = { page = Page.Home; version += 1 }
    if (page != Page.Home && page !is Page.Business) BackHandler(onBack = home)

    when (val now = page) {
        Page.Home -> MarketingHome(marketing, sales, version) { page = it }
        is Page.EditProduct -> ProductEditor(now.product, onCancel = home, onDelete = {
            marketing.saveProducts(marketing.products().filter { it.id != now.product?.id })
            home()
        }) { saved ->
            val all = marketing.products()
            marketing.saveProducts(if (all.any { it.id == saved.id }) all.map { if (it.id == saved.id) saved else it } else all + saved)
            home()
        }
        is Page.Market -> CampaignForm(now.product, marketing.company, onCancel = home) { campaign ->
            marketing.saveCampaign(campaign)
            page = Page.Show(campaign.id)
        }
        is Page.Show -> CampaignPage(now.campaignId, marketing, onBack = home, onDesign = { page = Page.Design(it) }, onResults = { page = Page.Results(it) }, onPlan = { page = Page.Social(it) })
        is Page.Social -> SocialScreen(backend, now.text, onConnect, onWrite = { page = Page.Posts("") }, home)
        is Page.Posts -> PostWriterScreen(marketing, backend, now.prompt, onSaved = { page = Page.Social(null) }, home)
        Page.Analytics -> CampaignAnalyticsScreen(marketing, sales, home)
        is Page.Results -> ResultsScreen(now.campaign) { page = Page.Show(now.campaign.id) }
        Page.SalesNumbers -> SalesDataScreen(home)
        Page.Research -> ResearchScreen(home)
        Page.BeforeAfter -> BeforeAfterScreen(marketing.company, home)
        is Page.Design -> AdDesigner(now.product, marketing.company, onBack = home)
        Page.MyCompany -> OfficeScreen(marketing, sales, sites, "company", onLeads = { page = Page.Leads }, onClose = home)
        Page.Portfolio -> PortfolioScreen(marketing, sites, home)
        is Page.News -> AnnouncementScreen(now.product, marketing.company, home)
        is Page.Slides -> SlidesScreen(now.product, marketing, home)
        Page.Opportunities -> OpportunityScreen(marketing, sales, home)
        Page.Leads -> LeadsScreen(sales, marketing, onBack = home)
        is Page.Business -> OfficeScreen(marketing, sales, sites, now.start, onLeads = { page = Page.Leads }, onClose = home)
    }
}

/** The assistant can continue at a place such as "ads:qr-menu". Anything unknown opens the start page. */
private fun firstPage(start: String?, marketing: MarketingStore): Page {
    val id = start?.substringAfter(':', "").orEmpty()
    return when (start?.substringBefore(':')) {
        "leads" -> Page.Leads
        "office" -> Page.Business(id)
        "ideas" -> Page.Opportunities
        "ads" -> Page.Design(marketing.products().firstOrNull { it.id == id })
        "campaign" -> if (marketing.campaigns().any { it.id == id }) Page.Show(id) else Page.Home
        "social" -> Page.Social(null)
        "posts" -> Page.Posts(id)
        else -> Page.Home
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketingHome(marketing: MarketingStore, sales: SalesStore, version: Int, onOpen: (Page) -> Unit) {
    val products = remember(version) { marketing.products() }
    val campaigns = remember(version) { marketing.campaigns() }
    val company = remember(version) { marketing.company }
    val numbers = remember(version) { sales.numbers() }
    val advice = remember(version) { MarketingAdvice.from(marketing, sales, System.currentTimeMillis()) }
    val due = remember(version) { sales.due(System.currentTimeMillis()).size }
    val context = androidx.compose.ui.platform.LocalContext.current
    val broken = remember(version) { `in`.karthik.sitepulse.work.OfficeVault.sales(context).broken }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Marketing") }
        if (company.name.isBlank() || company.phone.isBlank()) item {
            Panel(onClick = { onOpen(Page.MyCompany) }) {
                BodyText("Add your business name and phone number first. They appear on posts, ads and quotations.", Palette.Amber)
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Business("home")) }) {
                PanelTitle("My business")
                Caption("Clients, invoices, payments, projects and support in one place.")
            }
        }
        item {
            Panel(onClick = { context.startActivity(android.content.Intent(context, `in`.karthik.sitepulse.officina.ui.OfficinaActivity::class.java)) }) {
                PanelTitle("Promemoria Officina")
                Caption("Garage • Service reminders, bookings and income")
            }
        }
        item { AdvicePanel(advice) }
        if (broken) item { Panel { BodyText("Your leads cannot be opened on this phone. Nothing was deleted. Restore a backup under More > Backup.", Palette.Coral) } }
        item {
            Panel(onClick = { onOpen(Page.Leads) }) {
                PanelTitle("Leads and quotations")
                BodyText("${numbers.open} open, ${numbers.won} won, ${numbers.lost} lost")
                if (due > 0) BodyText("$due follow-up${if (due == 1) " is" else "s are"} due", Palette.Amber)
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Posts("")) }) {
                PanelTitle("Posts from one sentence")
                Caption("Your AI writes them for LinkedIn, Facebook and Instagram, with a picture. You approve.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Social(null)) }) {
                PanelTitle("Social media")
                Caption("Plan posts, look at the preview and approve them.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Analytics) }) {
                PanelTitle("Campaign analytics")
                Caption("Which campaign and which channel bring customers?")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Design(null)) }) {
                PanelTitle("Advertisement designer")
                Caption("Posters, stories and banners from 15 templates. Works offline and is free.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Portfolio) }) {
                PanelTitle("Portfolio and case studies")
                Caption("Show finished work to new customers.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.BeforeAfter) }) {
                PanelTitle("Before and after")
                Caption("Show a customer what you improved.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.SalesNumbers) }) {
                PanelTitle("Sales numbers")
                Caption("Totals and trends from a CSV export.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Opportunities) }) {
                PanelTitle("Business ideas")
                Caption("What you could sell next, compared with your software, your leads and public counts.")
            }
        }
        item {
            Panel(onClick = { onOpen(Page.Research) }) {
                PanelTitle("Market research")
                Caption("How many businesses in a city have no website yet?")
            }
        }
        item { Caption("Software you sell") }
        items(products, key = { it.id }) { product ->
            Panel {
                PanelTitle(product.name)
                Caption("For ${product.audience.lowercase()}")
                BodyText(if (product.features.isEmpty()) "No confirmed features yet, so texts stay general." else product.features.joinToString("\n") { "✓ $it" })
                if (product.planned.isNotEmpty()) Caption("Planned, not in any advertisement: ${product.planned.joinToString()}")
                Button(onClick = { onOpen(Page.Market(product)) }) { Text(tr("Market this software")) }
                FlowRow {
                    TextButton(onClick = { onOpen(Page.Slides(product)) }) { Text(tr("Slides and carousel")) }
                    TextButton(onClick = { onOpen(Page.News(product)) }) { Text(tr("What is new")) }
                    TextButton(onClick = { onOpen(Page.EditProduct(product)) }) { Text(tr("Edit")) }
                }
            }
        }
        item { OutlinedButton(onClick = { onOpen(Page.EditProduct(null)) }) { Text(tr("Add software")) } }
        item { Caption(if (campaigns.isEmpty()) "No campaigns yet" else "Campaigns") }
        items(campaigns, key = { it.id }) { campaign ->
            Panel(onClick = { onOpen(Page.Show(campaign.id)) }) {
                PanelTitle(campaign.productName)
                Caption("${campaign.audience}${if (campaign.place.isBlank()) "" else ", ${campaign.place}"}, ${campaign.days} days")
                val counts = campaign.assets.groupingBy { it.status }.eachCount()
                BodyText(AssetStatus.entries.filter { it in counts }.joinToString(", ") { "${counts[it]} ${it.label.lowercase()}" })
            }
        }
        item { TextButton(onClick = { onOpen(Page.MyCompany) }) { Text(tr("My business details")) } }
    }
}

@Composable
fun FormPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(tr("Back")) }
        ScreenTitle(title)
        content()
    }
}

@Composable
fun LongField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(tr(label)) }, minLines = 3, modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun ProductEditor(product: Product?, onCancel: () -> Unit, onDelete: () -> Unit, onSave: (Product) -> Unit) {
    var name by remember { mutableStateOf(product?.name ?: "") }
    var audience by remember { mutableStateOf(product?.audience ?: "") }
    var problem by remember { mutableStateOf(product?.problem ?: "") }
    var features by remember { mutableStateOf(product?.features?.joinToString("\n") ?: "") }
    var link by remember { mutableStateOf(product?.link ?: "") }
    var planned by remember { mutableStateOf(product?.planned?.joinToString("\n") ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage(if (product == null) "Add software" else "Edit software", onCancel) {
        Field("Name", name) { name = it }
        Field("Who buys it", audience) { audience = it }
        LongField("Which problem does it solve?", problem) { problem = it }
        LongField("Features that work today, one per line", features) { features = it }
        Caption("Campaigns repeat these as facts. Do not name a client or show a client's brand without permission.")
        LongField("Planned features, one per line", planned) { planned = it }
        Caption("Only a list for you. Move a line up when it works.")
        Field("Web page for customers (optional)", link) { link = it }
        error?.let { BodyText(it, Palette.Coral) }
        Button(onClick = {
            when {
                name.isBlank() || audience.isBlank() || problem.isBlank() -> error = "Fill in the name, the buyer and the problem."
                link.isNotBlank() && !link.trim().startsWith("https://") -> error = "The web page must start with https://"
                else -> onSave(Product(product?.id ?: "p${System.currentTimeMillis()}", name.trim(), audience.trim(), problem.trim(),
                    features.lines().map { it.trim() }.filter { it.isNotEmpty() }, link.trim(),
                    planned.lines().map { it.trim() }.filter { it.isNotEmpty() }))
            }
        }) { Text(tr("Save")) }
        if (product != null) TextButton(onClick = onDelete) { Text(tr("Remove from the catalogue"), color = Palette.Coral) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignForm(product: Product, company: Company, onCancel: () -> Unit, onCreate: (Campaign) -> Unit) {
    var audience by remember { mutableStateOf(product.audience) }
    var place by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var platforms by remember { mutableStateOf(SOCIAL) }
    var languages by remember { mutableStateOf(listOf(Language.ENGLISH)) }
    var days by remember { mutableStateOf(30) }
    FormPage("Market ${product.name}", onCancel) {
        Field("Who should see it", audience) { audience = it }
        Field("City or region (optional)", place) { place = it }
        Field("Country (optional)", country) { country = it }
        Caption("Where you post")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AssetType.FACEBOOK to "Facebook", AssetType.INSTAGRAM to "Instagram", AssetType.LINKEDIN to "LinkedIn").forEach { (type, name) ->
                FilterChip(selected = type in platforms, onClick = { platforms = if (type in platforms) (platforms - type).ifEmpty { platforms } else platforms + type }, label = { Text(name) })
            }
        }
        Caption("Languages")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Language.entries.forEach { l ->
                FilterChip(selected = l in languages, onClick = { languages = if (l in languages) (languages - l).ifEmpty { languages } else languages + l }, label = { Text(l.label) })
            }
        }
        if (languages != listOf(Language.ENGLISH)) Caption("Let somebody who speaks the language read the texts before you post them. Features appear exactly as you entered them.")
        Caption("Duration")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(14, 30, 60).forEach { FilterChip(selected = days == it, onClick = { days = it }, label = { Text("$it days") }) }
        }
        BodyText("Budget: 0. The campaign uses only your own accounts and contacts.")
        Button(onClick = { onCreate(CampaignWriter.create(product, company, audience.trim(), listOf(place.trim(), country.trim()).filter { it.isNotEmpty() }.joinToString(", "), languages, days, System.currentTimeMillis(), platforms)) }) { Text(tr("Prepare campaign")) }
        Caption("You get a strategy, up to 25 posts on a calendar, video scripts, a brochure text, a landing page, a sales pitch and follow-up messages. All are drafts from templates that you check first.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignPage(id: String, marketing: MarketingStore, onBack: () -> Unit, onDesign: (Product?) -> Unit, onResults: (Campaign) -> Unit, onPlan: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var aiMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var campaign by remember { mutableStateOf(marketing.campaigns().firstOrNull { it.id == id }) }
    var filter by remember { mutableStateOf<AssetType?>(null) }
    var editing by remember { mutableStateOf<Asset?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val c = campaign ?: return
    val product = marketing.products().firstOrNull { it.id == c.productId }
    val ai = remember { AiSettingsStore(context).load() }

    fun change(asset: Asset) {
        val next = c.copy(assets = c.assets.map { if (it.id == asset.id) asset else it })
        marketing.saveCampaign(next)
        campaign = next
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text(tr("Back")) } }
        item { ScreenTitle(c.productName) }
        item { Caption("Site Pulse never posts by itself. Approve a text, share it to the app you want, then mark it as posted.") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text(tr("All")) })
                AssetType.entries.filter { type -> c.assets.any { it.type == type } }.forEach {
                    FilterChip(selected = filter == it, onClick = { filter = it }, label = { Text(it.label) })
                }
            }
        }
        item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onDesign(product) }) { Text(tr("Design a poster for this")) }
            OutlinedButton(onClick = { onResults(c) }) { Text(tr("Results")) }
        } }
        aiMessage?.let { m -> item { BodyText(m, Palette.Amber) } }
        items(c.assets.filter { filter == null || it.type == filter }, key = { it.id }) { asset ->
            Panel {
                PanelTitle(asset.type.label)
                Caption(
                    (if (asset.day == 0) "" else "Day ${asset.day}, " + date(c.startedAt, asset.day) + ", ") + asset.language.label + ", " + asset.status.label.lowercase()
                )
                BodyText(if (asset.type == AssetType.LANDING) "A complete web page (HTML). Share it as a file and upload it to any web host." else asset.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (asset.status == AssetStatus.DRAFT || asset.status == AssetStatus.REJECTED) Button(onClick = { change(asset.copy(status = AssetStatus.APPROVED)) }) { Text(tr("Approve")) }
                    if (asset.status == AssetStatus.APPROVED || asset.status == AssetStatus.POSTED) Button(onClick = {
                        if (asset.type == AssetType.LANDING) Sharing.file(context, "${c.productName}.html", asset.text.toByteArray(), "text/html") else Sharing.text(context, asset.text)
                    }) { Text(tr("Share")) }
                    if (asset.status == AssetStatus.APPROVED && asset.day > 0) OutlinedButton(onClick = { change(asset.copy(status = AssetStatus.POSTED)) }) { Text(tr("Mark as posted")) }
                    if (asset.status == AssetStatus.APPROVED && asset.type in SOCIAL) OutlinedButton(onClick = { onPlan(asset.text) }) { Text(tr("Plan this post")) }
                    OutlinedButton(onClick = { editing = asset }) { Text(tr("Edit")) }
                    if (product != null && asset.type !in FIXED) TextButton(onClick = { change(CampaignWriter.rewrite(asset, product, marketing.company, c)) }) { Text(tr("Another version")) }
                    if (ai != null && asset.type != AssetType.LANDING) TextButton(onClick = {
                        aiMessage = "Asking your AI provider…"
                        scope.launch { aiMessage = improve(context, asset) { change(it) } }
                    }) { Text(tr("Improve with AI")) }
                    if (asset.status == AssetStatus.DRAFT) TextButton(onClick = { change(asset.copy(status = AssetStatus.REJECTED)) }) { Text(tr("Reject")) }
                }
            }
        }
        item { TextButton(onClick = { deleting = true }) { Text(tr("Delete campaign"), color = Palette.Coral) } }
    }

    editing?.let { asset ->
        var text by remember(asset.id) { mutableStateOf(asset.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${asset.type.label.lowercase()}") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, minLines = 6, maxLines = 14) },
            // An edited text has to be approved again.
            confirmButton = { TextButton(onClick = { change(asset.copy(text = text, status = AssetStatus.DRAFT)); editing = null }) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Cancel")) } },
        )
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(tr("Delete this campaign?")) },
        text = { Text(tr("Its texts are removed from this phone. This cannot be undone.")) },
        confirmButton = { TextButton(onClick = { marketing.deleteCampaign(id); onBack() }) { Text(tr("Delete"), color = Palette.Coral) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(tr("Cancel")) } },
    )
}

/** The new text is a draft again, and it is refused when it contains numbers that nobody entered. */
private suspend fun improve(context: android.content.Context, asset: Asset, save: (Asset) -> Unit): String? {
    val store = AiSettingsStore(context)
    val settings = store.load() ?: return "Connect an AI provider under More first."
    if (!store.take(System.currentTimeMillis() / 86_400_000)) return "Today's limit of ${AiSettingsStore.DAILY} AI requests is reached."
    return try {
        // Contact lines stay on the phone, and are added again below.
        val (contact, text) = asset.text.lines().partition { line -> PhoneAi.clean(line) != line || "https://" in line }
        val answer = withContext(Dispatchers.IO) {
            PhoneAi(settings).complete(
                "Improve this ${asset.type.label.lowercase()} in ${asset.language.label}. Keep the language, the facts and the length. Add no numbers, customer names, quotes or promises. Answer only with the text.",
                text.joinToString("\n"),
            )
        }
        val invented = PhoneAi.inventedNumbers(asset.text, answer)
        if (invented.isNotEmpty()) return "The AI added numbers that you did not enter (${invented.joinToString()}), so the text was not used."
        save(asset.copy(text = (listOf(answer) + contact).joinToString("\n"), status = AssetStatus.DRAFT))
        "New draft ready. Read it before you approve it."
    } catch (e: BackendException) {
        e.message
    }
}

@Composable
private fun ResultsScreen(campaign: Campaign, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { ResultStore(PrefsKeyValueStore(context, "campaign_results")) }
    var results by remember { mutableStateOf(store.of(campaign.id)) }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage("Results", onBack) {
        Caption("${campaign.productName}. Copy the numbers from the statistics of each app. Site Pulse has no access to your social accounts.")
        if (results.isNotEmpty()) Panel { BodyText(ResultStore.conclusion(results)) }
        error?.let { BodyText(it, Palette.Coral) }
        ResultStore.CHANNELS.forEach { channel ->
            val r = results.firstOrNull { it.channel == channel }
            var posts by remember { mutableStateOf(r?.posts?.toString() ?: "") }
            var views by remember { mutableStateOf(r?.views?.toString() ?: "") }
            var clicks by remember { mutableStateOf(r?.clicks?.toString() ?: "") }
            var leads by remember { mutableStateOf(r?.leads?.toString() ?: "") }
            Panel {
                PanelTitle(channel)
                r?.let { x -> Caption(listOfNotNull(x.clickRate?.let { "%.1f%% of views clicked".format(Locale.ENGLISH, it) }, x.leadRate?.let { "%.1f%% of clicks asked".format(Locale.ENGLISH, it) }).joinToString(", ")) }
                Field("Posts", posts, number = true) { posts = it }
                Field("Views", views, number = true) { views = it }
                Field("Clicks or messages", clicks, number = true) { clicks = it }
                Field("Enquiries", leads, number = true) { leads = it }
                Button(onClick = {
                    val new = ChannelResult(channel, posts.toIntOrNull() ?: 0, views.toIntOrNull() ?: 0, clicks.toIntOrNull() ?: 0, leads.toIntOrNull() ?: 0)
                    error = ResultStore.problem(new)
                    if (error == null) { store.save(campaign.id, new); results = store.of(campaign.id) }
                }) { Text(tr("Save")) }
            }
        }
    }
}

@Composable
private fun BeforeAfterScreen(company: Company, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var before by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var after by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var second by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0.5f) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { loadPicture(context, uri) }?.let { if (second) after = it else before = it } }
    }
    FormPage("Before and after", onBack) {
        Caption("Choose two pictures of the same page. Use only pictures that the customer allows you to show.")
        FlowRowButtons {
            OutlinedButton(onClick = { second = false; pick.launch("image/*") }) { Text(tr(if (before == null) "Choose before" else "Change before")) }
            OutlinedButton(onClick = { second = true; pick.launch("image/*") }) { Text(tr(if (after == null) "Choose after" else "Change after")) }
        }
        val old = before; val new = after
        if (old != null && new != null) {
            Slider(value = position, onValueChange = { position = it })
            Box(Modifier.fillMaxWidth()) {
                Image(new.asImageBitmap(), contentDescription = "After", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                Image(old.asImageBitmap(), contentDescription = "Before", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().drawWithContent {
                    clipRect(right = size.width * position) { this@drawWithContent.drawContent() }
                })
            }
            Button(onClick = {
                scope.launch {
                    val bytes = withContext(Dispatchers.Default) { Sharing.encode(BeforeAfter.render(old, new, company.name), ImageFormat.PNG) }
                    Sharing.file(context, "before-after.png", bytes, "image/png")
                }
            }) { Text(tr("Share both as one picture")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

private val SOCIAL = setOf(AssetType.FACEBOOK, AssetType.INSTAGRAM, AssetType.LINKEDIN)

/** Only one version of these exists. */
private val FIXED = setOf(AssetType.STRATEGY, AssetType.PERSONAS, AssetType.BROCHURE, AssetType.LANDING, AssetType.PITCH)

private fun date(start: Long, day: Int): String =
    Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).plusDays(day - 1L).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
