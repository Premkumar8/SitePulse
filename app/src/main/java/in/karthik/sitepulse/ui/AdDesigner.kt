package `in`.karthik.sitepulse.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.AD_TEMPLATES
import `in`.karthik.sitepulse.creative.AdContent
import `in`.karthik.sitepulse.creative.AdFont
import `in`.karthik.sitepulse.creative.AdRenderer
import `in`.karthik.sitepulse.creative.AdSize
import `in`.karthik.sitepulse.creative.ImageFormat
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.CampaignWriter
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ACCENTS = listOf<Int?>(null) + listOf("#34D399", "#FACC15", "#F87171", "#60A5FA", "#F472B6", "#FB923C", "#0F766E", "#1D4ED8", "#B91C1C").map { android.graphics.Color.parseColor(it) }

/** Large photos are scaled down while loading, so they cannot fill the phone's memory. */
internal fun loadPicture(context: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val largest = maxOf(info.size.width, info.size.height)
        if (largest > 1600) decoder.setTargetSize((info.size.width * 1600L / largest).toInt().coerceAtLeast(1), (info.size.height * 1600L / largest).toInt().coerceAtLeast(1))
    }
}.getOrNull()

@Composable
fun AdDesigner(product: Product?, company: Company, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var template by remember { mutableStateOf(AD_TEMPLATES.first()) }
    var size by remember { mutableStateOf(AdSize.SQUARE) }
    var qr by remember { mutableStateOf(false) }
    var content by remember {
        mutableStateOf(
            AdContent(
                brand = company.name, headline = product?.name ?: "Your headline", subline = product?.problem ?: "One sentence about the customer's problem.",
                points = product?.features?.take(3) ?: emptyList(), price = "", button = "Book a free demo", contact = listOf(company.phone, company.email).filter { it.isNotBlank() }.joinToString("  ·  "),
            )
        )
    }
    val link = product?.link?.takeIf { it.isNotBlank() }?.let { CampaignWriter.tracked(it, "poster", product.name) }
        ?: CampaignWriter.whatsApp(company, content.headline) ?: company.website.takeIf { it.startsWith("https://") }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(template, size, content, qr, link) {
        delay(250) // waits until typing pauses
        preview = withContext(Dispatchers.Default) { AdRenderer.render(template, content.copy(qrLink = if (qr) link.orEmpty() else ""), size) }
    }

    val picture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val image = withContext(Dispatchers.IO) { loadPicture(context, uri) }
            if (image == null) message = "This picture could not be opened." else content = content.copy(picture = image)
        }
    }
    val logo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val image = withContext(Dispatchers.IO) { loadPicture(context, uri) }
            if (image == null) message = "This logo could not be opened." else content = content.copy(logo = image)
        }
    }

    FormPage("Advertisement designer", onBack) {
        val shown = preview
        if (shown == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else Image(shown.asImageBitmap(), contentDescription = "Preview of the advertisement", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp))
        ScrollRow { ImageFormat.entries.forEach { format ->
            Button(enabled = shown != null, onClick = {
                scope.launch {
                    val bytes = withContext(Dispatchers.Default) { Sharing.encode(shown!!, format) }
                    Sharing.file(context, "${content.headline.take(30)}-${size.width}x${size.height}.${format.extension}", bytes, format.mime)
                }
            }) { Text("Share ${format.name}") }
        } }
        message?.let { BodyText(it, Palette.Amber) }
        Caption("Template")
        ScrollRow { AD_TEMPLATES.forEach { FilterChip(selected = template == it, onClick = { template = it }, label = { Text(it.name) }) } }
        Caption("Size")
        ScrollRow { AdSize.entries.forEach { FilterChip(selected = size == it, onClick = { size = it }, label = { Text("${it.label}, ${it.width}×${it.height}") }) } }
        Caption("Highlight colour")
        ScrollRow { ACCENTS.forEach { color ->
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Color(color ?: template.accent))
                    .border(if (content.accent == color) 3.dp else 1.dp, if (content.accent == color) Palette.Strong else Palette.Idle, CircleShape)
                    .clickable(role = Role.RadioButton) { content = content.copy(accent = color) }
                    .semantics { contentDescription = if (color == null) "Colour of the template" else "Highlight colour ${ACCENTS.indexOf(color)}"; selected = content.accent == color }
            )
        } }
        Caption("Font")
        ScrollRow { AdFont.entries.forEach { FilterChip(selected = content.font == it, onClick = { content = content.copy(font = it) }, label = { Text(it.label) }) } }
        Field("Business name", content.brand) { content = content.copy(brand = it) }
        Field("Headline", content.headline) { content = content.copy(headline = it) }
        LongField("Text", content.subline) { content = content.copy(subline = it) }
        LongField("Points, one per line", content.points.joinToString("\n")) { content = content.copy(points = it.lines()) }
        Field("Price (optional)", content.price) { content = content.copy(price = it) }
        Field("Button text", content.button) { content = content.copy(button = it) }
        Field("Contact line", content.contact) { content = content.copy(contact = it) }
        if (link == null) Caption("For a QR code, add a web page to the software or a phone number with country code to your business.")
        else SwitchRow("QR code to ${if (link.startsWith("https://wa.me")) "your WhatsApp" else "the web page"}", qr) { qr = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (content.picture == null) picture.launch("image/*") else content = content.copy(picture = null) }) { Text(tr(if (content.picture == null) "Add picture" else "Remove picture")) }
            OutlinedButton(onClick = { if (content.logo == null) logo.launch("image/*") else content = content.copy(logo = null) }) { Text(tr(if (content.logo == null) "Add logo" else "Remove logo")) }
        }
        if (content.picture != null) SwitchRow("Show the picture on a phone", content.phone) { content = content.copy(phone = it) }
        Caption("Use only screenshots you may show in public, without customer data.")
    }
}

@Composable
internal fun ScrollRow(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
