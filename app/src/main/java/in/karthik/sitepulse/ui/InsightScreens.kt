package `in`.karthik.sitepulse.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.ReportPdf
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.CampaignAnalytics
import `in`.karthik.sitepulse.data.Currency
import `in`.karthik.sitepulse.data.Ideas
import `in`.karthik.sitepulse.data.MarketResearch
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Money
import `in`.karthik.sitepulse.data.OpportunityAgent
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.Proof
import `in`.karthik.sitepulse.data.ResearchStore
import `in`.karthik.sitepulse.data.ResultStore
import `in`.karthik.sitepulse.data.SalesStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

@Composable
fun CampaignAnalyticsScreen(marketing: MarketingStore, sales: SalesStore, onClose: () -> Unit) {
    val context = LocalContext.current
    val results = remember { ResultStore(PrefsKeyValueStore(context, "campaign_results")) }
    val campaigns = remember { CampaignAnalytics.campaigns(marketing, results, sales) }
    val channels = remember { CampaignAnalytics.channels(marketing, results, sales) }
    val trend = remember { CampaignAnalytics.trend(sales, System.currentTimeMillis()) }
    FormPage("Campaign analytics", onClose) {
        Caption("From your campaigns, the numbers you copied from each app, and your lead list. Missing numbers stay missing.")
        Panel {
            PanelTitle("What the numbers say")
            CampaignAnalytics.findings(campaigns, channels).forEach { BodyText("• $it") }
        }
        Panel {
            PanelTitle("New leads per week")
            if (trend.all { it == 0 }) BodyText("No new leads in the last 8 weeks.")
            else BarChart(trend.mapIndexed { i, n -> Bar(if (i == trend.lastIndex) "This week" else "${trend.lastIndex - i} weeks ago", n.toLong(), "$n leads") }, "New leads per week, oldest first: ${trend.joinToString()}")
        }
        if (channels.isNotEmpty()) Panel {
            PanelTitle("Channels")
            channels.forEach { c ->
                BodyText("${c.channel}: ${c.leads} leads, ${c.won} won", Palette.Strong)
                if (c.views + c.clicks + c.posts > 0) Caption("${c.posts} posts, ${c.views} views, ${c.clicks} clicks" + (c.clickRate?.let { ", %.1f%% clicked".format(Locale.ENGLISH, it) } ?: ""))
            }
        }
        campaigns.forEach { c ->
            Panel {
                PanelTitle(c.name)
                BodyText("${c.posted} of ${c.planned} planned texts posted")
                BodyText("${c.views} views → ${c.clicks} clicks → ${c.leads} leads → ${c.demos} demos → ${c.won} won")
                if (c.wonValue.isNotEmpty()) BodyText("Won: ${c.wonValue.joinToString()}", Palette.Emerald)
                Caption(c.lastPost?.let { "Newest posted text was planned for ${formatTime(it)}" } ?: "Nothing posted yet")
            }
        }
        if (campaigns.isEmpty()) BodyText("There is no campaign yet.")
        else Button(onClick = { Sharing.file(context, "campaigns.csv", ("\uFEFF" + CampaignAnalytics.csv(campaigns)).toByteArray(), "text/csv") }) { Text(tr("Share as a table")) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpportunityScreen(marketing: MarketingStore, sales: SalesStore, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ResearchStore(PrefsKeyValueStore(context, "research")) }
    val agents = remember { AgentStore(PrefsKeyValueStore(context, "agents")) }
    var version by remember { mutableStateOf(0) }
    val counts = remember(version) { store.counts() }
    val rate = remember(version) { store.dayRate }
    val list = remember(version) { OpportunityAgent.rank(marketing.products(), sales.leads(), counts, System.currentTimeMillis()) }
    val known = remember(version) { marketing.products().map { it.id }.toSet() }
    var open by remember { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf(counts.firstOrNull()?.place ?: "") }
    var amount by remember { mutableStateOf(rate?.let { (it.minor / 100).toString() } ?: "") }
    var currency by remember { mutableStateOf(rate?.currency ?: Currency.INR) }
    var progress by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    FormPage("Business ideas", onClose) {
        BodyText(Ideas.NOTE, Palette.Amber)
        Panel {
            PanelTitle("Research a city")
            Caption("Counts the possible buyers of these ideas on OpenStreetMap. Takes about a minute. Only the city and the trade are sent, and nobody is contacted.")
            Field("City, in its local spelling", place) { place = it }
            Button(enabled = progress == null && place.isNotBlank(), onClick = {
                val trades = OpportunityAgent.TRADES
                if (MarketResearch.query(place, trades.first()) == null) message = "Enter only the name of the city."
                else if (!agents.mayRun(Agent.OPPORTUNITY)) message = "Opportunity Research is switched off under AI Agents."
                else scope.launch {
                    message = null
                    var done = 0
                    for ((i, trade) in trades.withIndex()) {
                        progress = "Counting ${trade.label.lowercase()}, ${i + 1} of ${trades.size}"
                        try { store.add(countOnMap(place, trade)); done++; version++ } catch (e: IOException) { /* The free service is often busy. The rest is still worth asking. */ }
                        delay(2000) // The service is run by volunteers.
                    }
                    progress = null
                    message = if (done == trades.size) "Counted ${done} trades in ${place.trim()}." else "Counted $done of ${trades.size} trades. OpenStreetMap was busy for the others, so try again later."
                    agents.log(AgentRun(Agent.OPPORTUNITY, System.currentTimeMillis(), done > 0, message!!, "You"))
                }
            }) { Text(tr("Count the buyers")) }
            progress?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Caption(it) }
            message?.let { BodyText(it) }
        }
        Panel {
            PanelTitle("Your price")
            Field("What one working day must bring in", amount, number = true) { amount = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Currency.entries.forEach { c -> FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c.name) }) }
                OutlinedButton(onClick = { store.dayRate = Money.parse(amount)?.takeIf { it > 0 }?.let { Money(it, currency) }; version++ }) { Text(tr("Save")) }
            }
        }
        list.forEach { o ->
            val idea = o.idea
            Panel(onClick = { open = if (open == idea.name) null else idea.name }) {
                PanelTitle(idea.name)
                BodyText("${o.score} of 100" + if (o.hasEvidence) "" else ", an estimate only", if (o.hasEvidence) Palette.Emerald else Palette.Muted)
                Caption("Next: ${o.next}")
                if (open != idea.name) return@Panel
                o.reasons.forEach { r -> BodyText("+${r.points}  ${r.text} (${r.proof.label.lowercase()})", if (r.proof == Proof.ESTIMATE) Palette.Muted else Palette.Body) }
                BodyText("For: ${idea.industry}")
                BodyText("Problem: ${idea.problem}")
                BodyText("Solution: ${idea.solution}")
                BodyText("You can reuse: ${idea.reuse}")
                BodyText("Income: ${idea.earning}")
                BodyText(OpportunityAgent.price(idea, rate) ?: "Enter your day rate above for a price.")
                Caption("First steps")
                idea.firstSteps.forEachIndexed { i, step -> BodyText("${i + 1}. $step") }
                Caption("First message")
                BodyText(OpportunityAgent.pitch(idea))
                val product = Ideas.product(idea)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (product.id in known) Caption("In your software list")
                    else OutlinedButton(onClick = { marketing.saveProducts(marketing.products() + product); version++ }) { Text(tr("Add to my software")) }
                    TextButton(onClick = { Sharing.text(context, OpportunityAgent.pitch(idea)) }) { Text(tr("Share the message")) }
                }
            }
        }
        Button(onClick = { Sharing.file(context, "business-ideas.pdf", ReportPdf.create("Business ideas", Ideas.NOTE, OpportunityAgent.report(list, rate) + "\n\n" + MarketResearch.NOTE), "application/pdf") }) { Text(tr("Share as PDF")) }
        Caption(MarketResearch.NOTE)
    }
}
