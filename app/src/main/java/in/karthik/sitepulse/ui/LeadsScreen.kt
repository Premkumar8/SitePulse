package `in`.karthik.sitepulse.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.QuotePdf
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.CampaignAnalytics
import `in`.karthik.sitepulse.data.Currency
import `in`.karthik.sitepulse.data.Lead
import `in`.karthik.sitepulse.data.LeadNote
import `in`.karthik.sitepulse.data.LeadScore
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Money
import `in`.karthik.sitepulse.data.Quote
import `in`.karthik.sitepulse.data.QuoteItem
import `in`.karthik.sitepulse.data.QuoteType
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.Stage
import java.time.LocalDate
import java.time.ZoneId

private sealed interface LeadPage {
    data object Pipeline : LeadPage
    data class Edit(val lead: Lead?) : LeadPage
    data class Quoting(val lead: Lead) : LeadPage
}

private fun plain(minor: Long) = java.math.BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()

/** Nine in the morning, some days from now. */
private fun morning(days: Long) = LocalDate.now().plusDays(days).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
fun LeadsScreen(sales: SalesStore, marketing: MarketingStore, onBack: () -> Unit) {
    var page by remember { mutableStateOf<LeadPage>(LeadPage.Pipeline) }
    if (page != LeadPage.Pipeline) BackHandler { page = LeadPage.Pipeline }
    when (val now = page) {
        LeadPage.Pipeline -> Pipeline(sales, marketing, onBack) { page = LeadPage.Edit(it) }
        is LeadPage.Edit -> LeadEditor(now.lead, sales, marketing, onBack = { page = LeadPage.Pipeline }, onQuote = { page = LeadPage.Quoting(it) })
        is LeadPage.Quoting -> QuoteEditor(now.lead, sales, marketing) { page = LeadPage.Edit(sales.leads().first { it.id == now.lead.id }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pipeline(sales: SalesStore, marketing: MarketingStore, onBack: () -> Unit, onOpen: (Lead?) -> Unit) {
    val context = LocalContext.current
    val leads = remember { sales.leads() }
    val quotes = remember { sales.quotes() }
    val numbers = remember { sales.numbers() }
    var stage by remember { mutableStateOf<Stage?>(null) }
    val now = System.currentTimeMillis()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text(tr("Back")) } }
        item { ScreenTitle("Leads") }
        item {
            Panel {
                BodyText("Won: " + numbers.wonValue.joinToString(" + ").ifEmpty { "nothing yet" })
                BodyText("Open: " + numbers.openValue.joinToString(" + ").ifEmpty { "no values entered" })
                Caption(numbers.conversion?.let { "$it% of closed leads were won" } ?: "The success rate appears after ${SalesStore.MIN_CLOSED} closed leads")
            }
        }
        item { Button(onClick = { onOpen(null) }) { Text(tr("Add lead")) } }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = stage == null, onClick = { stage = null }, label = { Text("All ${leads.size}") })
                Stage.entries.forEach { s ->
                    val n = leads.count { it.stage == s }
                    if (n > 0) FilterChip(selected = stage == s, onClick = { stage = s }, label = { Text("${s.label} $n") })
                }
            }
        }
        val shown = leads.filter { stage == null || it.stage == stage }
            .sortedWith(compareByDescending<Lead> { it.stage.open }.thenBy { it.followUpAt ?: Long.MAX_VALUE }.thenByDescending { LeadScore.score(it, now) })
        if (shown.isEmpty()) item { Panel { BodyText("No leads here yet. Add everyone who asks about your software.") } }
        items(shown, key = { it.id }) { lead ->
            Panel(onClick = { onOpen(lead) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PanelTitle(lead.name + if (lead.business.isBlank()) "" else ", ${lead.business}")
                }
                BodyText(lead.stage.label + (if (lead.value > 0) ", ${Money(lead.value, lead.currency)}" else "") + if (lead.stage.open) ", score ${LeadScore.score(lead, now)}" else "")
                lead.followUpAt?.let { BodyText("Follow up ${formatTime(it)}", if (it <= now) Palette.Amber else Palette.Body) }
            }
        }
        if (quotes.isNotEmpty()) item { Caption("Quotations") }
        items(quotes, key = { it.number }) { quote ->
            Panel {
                PanelTitle("${quote.number}, ${quote.customer}")
                BodyText("${quote.type.title}, ${Money(quote.total, quote.currency)}" + if (quote.monthly) " per month" else "")
                OutlinedButton(onClick = { Sharing.file(context, "${quote.number}.pdf", QuotePdf.create(quote, marketing.company), "application/pdf") }) { Text(tr("Share PDF")) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadEditor(original: Lead?, sales: SalesStore, marketing: MarketingStore, onBack: () -> Unit, onQuote: (Lead) -> Unit) {
    val context = LocalContext.current
    var lead by remember { mutableStateOf(original ?: Lead("l${System.currentTimeMillis()}", "", createdAt = System.currentTimeMillis())) }
    var value by remember { mutableStateOf(if (lead.value == 0L) "" else plain(lead.value)) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun save(): Lead? {
        val amount = if (value.isBlank()) 0L else Money.parse(value)
        error = when {
            lead.name.isBlank() -> "Enter a name."
            amount == null -> "Enter the value as a number, such as 25000."
            else -> null
        }
        if (error != null) return null
        val now = System.currentTimeMillis()
        val notes = if (note.isBlank()) lead.notes else lead.notes + LeadNote(now, note.trim())
        return sales.saveLead(lead.copy(name = lead.name.trim(), value = amount!!, notes = notes), now).also { lead = it; note = "" }
    }

    fun start(intent: Intent) = try { context.startActivity(intent) } catch (e: ActivityNotFoundException) { error = "No app on this phone can do this." }

    FormPage(if (original == null) "New lead" else "Lead", onBack) {
        Field("Name", lead.name) { lead = lead.copy(name = it) }
        Field("Business", lead.business) { lead = lead.copy(business = it) }
        Field("Phone with country code", lead.phone) { lead = lead.copy(phone = it) }
        Field("Email", lead.email) { lead = lead.copy(email = it) }
        Caption("Interested in")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            marketing.products().forEach { p -> FilterChip(selected = lead.product == p.name, onClick = { lead = lead.copy(product = p.name) }, label = { Text(p.name) }) }
        }
        Caption("How did they find you?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampaignAnalytics.SOURCES.forEach { s -> FilterChip(selected = lead.channel == s, onClick = { lead = lead.copy(channel = if (lead.channel == s) "" else s) }, label = { Text(s) }) }
        }
        val campaigns = remember { marketing.campaigns().take(6) }
        if (campaigns.isNotEmpty()) {
            Caption("Which campaign brought them?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campaigns.forEach { c -> FilterChip(selected = lead.campaignId == c.id, onClick = { lead = lead.copy(campaignId = if (lead.campaignId == c.id) "" else c.id) }, label = { Text("${c.productName}, ${formatTime(c.startedAt).substringBeforeLast(' ')}") }) }
            }
        }
        LongField("What does the customer need?", lead.need) { lead = lead.copy(need = it) }
        Caption("Stage")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stage.entries.forEach { s -> FilterChip(selected = lead.stage == s, onClick = { lead = lead.copy(stage = s) }, label = { Text(s.label) }) }
        }
        Field("Expected value", value, number = true) { value = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Currency.entries.forEach { c -> FilterChip(selected = lead.currency == c, onClick = { lead = lead.copy(currency = c) }, label = { Text(c.name) }) }
        }
        Caption("Remind me to follow up" + (lead.followUpAt?.let { ": ${formatTime(it)}" } ?: ""))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1L to "Tomorrow", 3L to "3 days", 7L to "1 week", 14L to "2 weeks").forEach { (days, label) ->
                FilterChip(selected = lead.followUpAt == morning(days), onClick = { lead = lead.copy(followUpAt = morning(days)) }, label = { Text(label) })
            }
            if (lead.followUpAt != null) TextButton(onClick = { lead = lead.copy(followUpAt = null) }) { Text(tr("No reminder")) }
        }
        LongField("Add a note", note) { note = it }
        error?.let { BodyText(it, Palette.Coral) }
        Button(onClick = { if (save() != null) onBack() }) { Text(tr("Save")) }

        if (original != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { save()?.let(onQuote) }) { Text(tr("Write quotation")) }
                if (lead.phone.isNotBlank()) OutlinedButton(onClick = { start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(lead.phone)))) }) { Text(tr("Call")) }
                OutlinedButton(onClick = {
                    start(
                        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, "Demo: ${lead.product.ifBlank { "software" }} for ${lead.name}")
                            .putExtra(CalendarContract.Events.DESCRIPTION, lead.need)
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, morning(1) + 2 * 3_600_000L)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, morning(1) + 2 * 3_600_000L + 30 * 60_000L)
                    )
                }) { Text(tr("Plan demo")) }
            }
            Panel {
                PanelTitle("Why the score is ${LeadScore.score(lead, System.currentTimeMillis())}")
                LeadScore.reasons(lead, System.currentTimeMillis()).forEach { (reason, points) -> BodyText((if (points > 0) "+" else "−") + "${kotlin.math.abs(points)}  $reason") }
            }
            if (lead.notes.isNotEmpty()) Panel {
                PanelTitle("History")
                lead.notes.reversed().forEach { BodyText("${formatTime(it.at)}  ${it.text}") }
            }
            TextButton(onClick = { deleting = true }) { Text(tr("Delete lead"), color = Palette.Coral) }
        }
        Caption("Leads are stored only on this phone.")
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete ${lead.name}?") },
        text = { Text(tr("The lead, its notes and its quotations are removed. This cannot be undone.")) },
        confirmButton = { TextButton(onClick = { sales.deleteLead(lead.id); onBack() }) { Text(tr("Delete"), color = Palette.Coral) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(tr("Cancel")) } },
    )
}

private class ItemDraft { var description by mutableStateOf(""); var quantity by mutableStateOf("1"); var price by mutableStateOf("") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuoteEditor(lead: Lead, sales: SalesStore, marketing: MarketingStore, onDone: () -> Unit) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(QuoteType.WEBSITE) }
    var currency by remember { mutableStateOf(lead.currency) }
    val items = remember { mutableStateListOf(ItemDraft()) }
    var tax by remember { mutableStateOf("0") }
    var monthly by remember { mutableStateOf(false) }
    var valid by remember { mutableStateOf("30") }
    var terms by remember { mutableStateOf("50% at the start, 50% on delivery.\nChanges beyond this quotation are priced separately.") }
    var error by remember { mutableStateOf<String?>(null) }

    val parsed = items.map { d ->
        val price = Money.parse(d.price)
        val quantity = d.quantity.toIntOrNull()?.takeIf { it in 1..9999 }
        if (d.description.isBlank() || price == null || quantity == null) null else QuoteItem(d.description.trim(), quantity, price)
    }
    val taxRate = Money.parse(tax)?.toInt()?.takeIf { it <= 10_000 }

    FormPage("Quotation for ${lead.name}", onDone) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuoteType.entries.forEach { t ->
                FilterChip(selected = type == t, onClick = { type = t; monthly = t == QuoteType.MAINTENANCE || t == QuoteType.SAAS }, label = { Text(t.title) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Currency.entries.forEach { c -> FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c.name) }) }
        }
        items.forEach { item ->
            Panel {
                Field("Description", item.description) { item.description = it }
                Field("Quantity", item.quantity, number = true) { item.quantity = it }
                Field("Price each", item.price, number = true) { item.price = it }
                if (items.size > 1) TextButton(onClick = { items.remove(item) }) { Text(tr("Remove")) }
            }
        }
        OutlinedButton(onClick = { items.add(ItemDraft()) }) { Text(tr("Add line")) }
        Field("Tax in %", tax, number = true) { tax = it }
        SwitchRow("Price per month", monthly) { monthly = it }
        Field("Valid for days", valid, number = true) { valid = it }
        LongField("Terms", terms) { terms = it }
        val ready = parsed.filterNotNull()
        if (ready.isNotEmpty() && taxRate != null) {
            val draft = Quote("", "", "", type, ready, currency, taxRate, monthly, 0, "", 0)
            BodyText("Total ${Money(draft.total, currency)}", Palette.Emerald)
        }
        if (marketing.company.name.isBlank()) BodyText("Your business name is missing. Add it under Marketing > My business details.", Palette.Amber)
        error?.let { BodyText(it, Palette.Coral) }
        Button(onClick = {
            val days = valid.toIntOrNull()?.takeIf { it in 1..365 }
            error = when {
                parsed.any { it == null } -> "Each line needs a description, a quantity and a price."
                taxRate == null -> "Enter the tax as a percentage, such as 18."
                days == null -> "Enter how many days the quotation is valid, from 1 to 365."
                else -> null
            }
            if (error == null) {
                val now = System.currentTimeMillis()
                val customer = lead.name + if (lead.business.isBlank()) "" else ", ${lead.business}"
                val quote = Quote(sales.nextNumber(LocalDate.now().year), lead.id, customer, type, ready, currency, taxRate!!, monthly, days!!, terms.trim(), now)
                sales.addQuote(quote)
                sales.saveLead(lead.copy(stage = if (lead.stage.open && lead.stage < Stage.PROPOSAL) Stage.PROPOSAL else lead.stage, notes = lead.notes + LeadNote(now, "Quotation ${quote.number}: ${Money(quote.total, currency)}")), now)
                Sharing.file(context, "${quote.number}.pdf", QuotePdf.create(quote, marketing.company), "application/pdf")
                onDone()
            }
        }) { Text(tr("Save and share PDF")) }
        Caption("You are responsible for prices, tax and terms. This is not a tax invoice.")
    }
}
