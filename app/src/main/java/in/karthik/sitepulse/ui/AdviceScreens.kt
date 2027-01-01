package `in`.karthik.sitepulse.ui

import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.Advice
import `in`.karthik.sitepulse.data.Announcement
import `in`.karthik.sitepulse.data.BackendException
import `in`.karthik.sitepulse.data.Catalogue
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.GitHubClient
import `in`.karthik.sitepulse.data.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AdvicePanel(advice: List<Advice>) {
    if (advice.isEmpty()) return
    Panel {
        PanelTitle("What to do next")
        advice.take(3).forEach {
            BodyText(it.title, Palette.Strong)
            Caption(it.reason)
        }
    }
}

/** Writes "what is new" for customers from the latest changes in the code, or from the user's own lines. */
@Composable
fun AnnouncementScreen(product: Product, company: Company, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = Catalogue.REPOS[product.id]
    var found by remember { mutableStateOf<List<String>?>(if (repo == null) emptyList() else null) }
    var problem by remember { mutableStateOf(if (repo == null) "The code of this software is private or unknown here. Write the news yourself." else null) }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var news by remember { mutableStateOf("") }
    var text by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repo) {
        if (repo != null) try {
            found = withContext(Dispatchers.IO) { Announcement.candidates(GitHubClient().commits(repo, 30)) }.take(12)
        } catch (e: BackendException) {
            problem = e.message
            found = emptyList()
        }
    }

    FormPage("What is new in ${product.name}", onBack) {
        Caption("Choose what matters to customers, then say it in their words.")
        problem?.let { BodyText(it, Palette.Amber) }
        val lines = found
        if (lines == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        lines?.forEach { line ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(line in chosen, role = Role.Checkbox) { on ->
                    chosen = if (on) chosen + line else chosen - line
                    news = if (on) (news.trimEnd() + "\n" + line).trim() else news.lines().filter { it.trim() != line }.joinToString("\n")
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = line in chosen, onCheckedChange = null)
                Text(line, color = Palette.Strong, modifier = Modifier.padding(start = 12.dp))
            }
        }
        LongField("News, one per line", news) { news = it }
        Button(enabled = news.isNotBlank(), onClick = { text = Announcement.write(product, company, news.lines()) }) { Text(tr("Write announcement")) }
        text?.let { ready ->
            Panel { BodyText(ready, Palette.Strong) }
            OutlinedButton(onClick = { Sharing.text(context, ready) }) { Text(tr("Share")) }
        }
    }
}
