package `in`.karthik.sitepulse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.AD_TEMPLATES
import `in`.karthik.sitepulse.creative.AdSize
import `in`.karthik.sitepulse.creative.ImageFormat
import `in`.karthik.sitepulse.creative.PortfolioPdf
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.creative.SlideRenderer
import `in`.karthik.sitepulse.creative.VideoMaker
import `in`.karthik.sitepulse.data.Decks
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Product
import `in`.karthik.sitepulse.data.Project
import `in`.karthik.sitepulse.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PortfolioScreen(marketing: MarketingStore, sites: SiteStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var projects by remember { mutableStateOf(marketing.projects()) }
    var editing by remember { mutableStateOf<Project?>(null) }

    editing?.let { project ->
        BackHandler { editing = null }
        ProjectEditor(project, sites, onCancel = { editing = null }, onDelete = {
            marketing.saveProjects(projects.filter { it.id != project.id }); projects = marketing.projects(); editing = null
        }) { saved ->
            marketing.saveProjects(if (projects.any { it.id == saved.id }) projects.map { if (it.id == saved.id) saved else it } else listOf(saved) + projects)
            projects = marketing.projects()
            editing = null
        }
        return
    }

    fun share(chosen: List<Project>, name: String) = scope.launch {
        val now = System.currentTimeMillis()
        val bytes = withContext(Dispatchers.Default) { PortfolioPdf.create(chosen.map { it to it.measured(sites, now) }, marketing.company) }
        Sharing.file(context, "$name.pdf", bytes, "application/pdf")
    }

    FormPage("Portfolio", onBack) {
        Caption("Finished work, as a PDF for new customers. A customer's name is printed only if you confirm that they allowed it.")
        Button(onClick = { editing = Project("w${System.currentTimeMillis()}", "") }) { Text(tr("Add a project")) }
        if (projects.size > 1) OutlinedButton(onClick = { share(projects, "portfolio") }) { Text(tr("Share all as PDF")) }
        projects.forEach { p ->
            Panel {
                PanelTitle(p.title)
                Caption(listOf(p.shownCustomer, p.year).filter { it.isNotBlank() }.joinToString(", "))
                if (!p.mayName && p.customer.isNotBlank()) BodyText("The name stays hidden", Palette.Emerald)
                if (p.result.isNotBlank()) BodyText(p.result)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { share(listOf(p), "case-study") }) { Text(tr("Share case study")) }
                    TextButton(onClick = { editing = p }) { Text(tr("Edit")) }
                }
            }
        }
        if (projects.isEmpty()) BodyText("No projects yet.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectEditor(project: Project, sites: SiteStore, onCancel: () -> Unit, onDelete: () -> Unit, onSave: (Project) -> Unit) {
    var p by remember { mutableStateOf(project) }
    var error by remember { mutableStateOf<String?>(null) }
    FormPage(if (project.title.isEmpty()) "Add a project" else "Edit project", onCancel) {
        Field("Title, such as Digital menu", p.title) { p = p.copy(title = it) }
        Field("Customer (stays on this phone)", p.customer) { p = p.copy(customer = it) }
        SwitchRow("The customer allowed me to use their name", p.mayName) { p = p.copy(mayName = it) }
        if (!p.mayName) Field("Shown instead, such as A restaurant in Bari", p.description) { p = p.copy(description = it) }
        LongField("What was the problem?", p.problem) { p = p.copy(problem = it) }
        LongField("What did you do?", p.solution) { p = p.copy(solution = it) }
        LongField("What is better now? Only facts you can prove", p.result) { p = p.copy(result = it) }
        Field("Year", p.year) { p = p.copy(year = it) }
        Caption("Print measured uptime and speed of")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = p.siteUrl.isBlank(), onClick = { p = p.copy(siteUrl = "") }, label = { Text(tr("None")) })
            sites.sites().forEach { s -> FilterChip(selected = p.siteUrl == s.url, onClick = { p = p.copy(siteUrl = s.url) }, label = { Text(s.name) }) }
        }
        if (p.siteUrl.isNotBlank()) Caption(p.measured(sites, System.currentTimeMillis()) ?: "Not enough checks yet, so nothing is printed.")
        error?.let { BodyText(it, Palette.Coral) }
        Button(onClick = {
            val leaks = p.leaks()
            error = when {
                p.title.isBlank() -> "Enter a title."
                leaks.isNotEmpty() -> "The customer's name is still in: ${leaks.joinToString()}. Remove it there, or confirm that you may use it."
                else -> null
            }
            if (error == null) onSave(p.copy(title = p.title.trim(), customer = p.customer.trim(), description = p.description.trim(), problem = p.problem.trim(), solution = p.solution.trim(), result = p.result.trim(), year = p.year.trim()))
        }) { Text(tr("Save")) }
        if (project.title.isNotEmpty()) TextButton(onClick = onDelete) { Text(tr("Delete project"), color = Palette.Coral) }
    }
}

/** A carousel for social media or a presentation for a customer meeting, made from the software catalogue. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlidesScreen(product: Product, marketing: MarketingStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val company = remember { marketing.company }
    val projects = remember { marketing.projects() }
    var carousel by remember { mutableStateOf(true) }
    var template by remember { mutableStateOf(AD_TEMPLATES.first()) }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var previews by remember { mutableStateOf<List<ImageBitmap>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<String?>(null) }
    val size = if (carousel) AdSize.PORTRAIT else AdSize.WIDE
    val slides = remember(carousel, chosen) { if (carousel) Decks.carousel(product, company) else Decks.presentation(product, company, projects.filter { it.id in chosen }) }

    LaunchedEffect(slides, template) {
        previews = null
        previews = withContext(Dispatchers.Default) {
            slides.map { slide ->
                val full = SlideRenderer.image(slide, company.name, template, size)
                android.graphics.Bitmap.createScaledBitmap(full, size.width / 3, size.height / 3, true).also { full.recycle() }.asImageBitmap()
            }
        }
    }

    FormPage("Slides for ${product.name}", onBack) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = carousel, onClick = { carousel = true }, label = { Text(tr("Carousel for Instagram")) })
            FilterChip(selected = !carousel, onClick = { carousel = false }, label = { Text(tr("Presentation")) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            previews?.forEachIndexed { i, image -> Image(image, contentDescription = "Slide ${i + 1}: ${slides.getOrNull(i)?.headline}", contentScale = ContentScale.Fit, modifier = Modifier.height(if (carousel) 300.dp else 170.dp).aspectRatio(image.width.toFloat() / image.height)) }
                ?: CircularProgressIndicator()
        }
        Caption("${slides.size} slides, written from your software catalogue.")
        Button(enabled = !busy, onClick = {
            scope.launch {
                busy = true
                if (carousel) {
                    val files = withContext(Dispatchers.Default) {
                        slides.mapIndexed { i, s -> "slide-${i + 1}.png" to SlideRenderer.image(s, company.name, template, size).let { image -> Sharing.encode(image, ImageFormat.PNG).also { image.recycle() } } }
                    }
                    Sharing.files(context, files, "image/png")
                } else Sharing.file(context, "presentation.pdf", withContext(Dispatchers.Default) { SlideRenderer.pdf(slides, company.name, template) }, "application/pdf")
                busy = false
            }
        }) { Text(if (busy) "Working…" else if (carousel) "Share ${slides.size} pictures" else "Share PDF") }
        if (carousel) {
            OutlinedButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; video = "Making the video…"
                    video = try {
                        val file = withContext(Dispatchers.IO) { java.io.File(context.cacheDir, "share").apply { mkdirs() }.let { java.io.File(it, "reel.mp4") } }
                        val info = withContext(Dispatchers.Default) { VideoMaker.create(Decks.forVideo(slides), company.name, template, file) { p -> video = "Making the video… ${(p * 100).toInt()}%" } }
                        Sharing.existing(context, file, "video/mp4")
                        "Video ready: ${info.seconds} s, ${info.width}×${info.height}, ${info.bytes / 1024} KB, without sound."
                    } catch (e: VideoMaker.Failed) {
                        e.message
                    }
                    busy = false
                }
            }) { Text(tr("Share as video")) }
            video?.let { BodyText(it) }
        }
        if (product.features.isEmpty()) BodyText("Add the features of this software first. Without them the slides stay general.", Palette.Amber)
        if (!carousel && projects.isNotEmpty()) {
            Caption("Show finished projects")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                projects.forEach { p -> FilterChip(selected = p.id in chosen, onClick = { chosen = if (p.id in chosen) chosen - p.id else chosen + p.id }, label = { Text(p.title) }) }
            }
        }
        Caption("Template")
        ScrollRow { AD_TEMPLATES.forEach { FilterChip(selected = template == it, onClick = { template = it }, label = { Text(it.name) }) } }
    }
}
