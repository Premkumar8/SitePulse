package `in`.karthik.sitepulse.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import `in`.karthik.sitepulse.creative.ImageFormat
import `in`.karthik.sitepulse.creative.Sharing
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.SocialPost
import `in`.karthik.sitepulse.data.SocialState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

private val NETWORKS = listOf("facebook" to "Facebook Page", "instagram" to "Instagram", "linkedin" to "LinkedIn")

/** Accounts, drafts, preview and approval. The backend sends a post only if it is approved exactly as shown here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialScreen(backend: BackendStore, firstText: String?, onConnect: () -> Unit, onWrite: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { backend.connection()?.let { BackendClient(it) } }
    var state by remember { mutableStateOf<SocialState?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(firstText?.let { emptyPost(it) }) }
    var approving by remember { mutableStateOf<List<SocialPost>>(emptyList()) }

    suspend fun load() {
        val (found, problem) = ask { client!!.social() }
        if (found != null) state = found
        if (problem != null) message = problem
    }
    fun work(action: () -> String?) { busy = true; message = null; scope.launch { val (done, problem) = ask { action() }; load(); message = problem ?: done; busy = false } }
    LaunchedEffect(Unit) { if (client != null) load() }

    val current = editing
    if (client != null && current != null) {
        PostEditor(current, state, onCancel = { editing = null }) { text, accounts, at, picture, keep ->
            editing = null
            work { client.saveSocialPost(current.id.takeIf { it > 0 }, text, accounts, at, picture, keep); "Saved as a draft. Nothing is posted before you approve it." }
        }
        return
    }

    FormPage("Social media", onClose) {
        Caption("Write, look at the preview, approve. Only then can a post be sent, at the time you chose.")
        if (client == null) {
            BodyText("Planned posts need your cloud backend. Without it you can share each text from a campaign by hand.")
            Button(onClick = onConnect) { Text(tr("Connect the backend")) }
            return@FormPage
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { BodyText(it, Palette.Amber) }
        val s = state ?: return@FormPage
        if (!s.live) Panel { BodyText("Publishing is switched off on your backend. You can prepare and approve posts, but nothing is sent.", Palette.Amber) }
        Panel {
            PanelTitle("Accounts")
            if (s.accounts.isEmpty()) BodyText("No account is connected.")
            s.accounts.forEach { a ->
                BodyText("${a.name}, ${NETWORKS.firstOrNull { it.first == a.network }?.second ?: a.network}" + (a.expiresAt?.let { ". Access until ${formatTime(it)}" } ?: ""))
                TextButton(enabled = !busy, onClick = { work { client.disconnectSocial(a.id); "Disconnected. The backend deleted its access." } }) { Text("${tr("Disconnect")} ${a.name}") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NETWORKS.forEach { (id, name) ->
                    OutlinedButton(enabled = !busy && s.ready[id] == true, onClick = {
                        scope.launch {
                            val (url, problem) = ask { client.connectSocial(id) }
                            // Only the network's own login page may be opened from here.
                            if (url != null && Uri.parse(url).host in setOf("www.facebook.com", "www.linkedin.com")) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            message = problem ?: "Sign in on the page of the network. Then come back and tap Refresh."
                        }
                    }) { Text(name) }
                }
            }
            if (s.ready.values.any { !it }) Caption("A grey network needs your own free developer app on the backend first. The steps are in docs/SOCIAL_SETUP.md.")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onWrite) { Text(tr("Write with AI")) }
            OutlinedButton(onClick = { editing = emptyPost("") }) { Text(tr("Write a post")) }
            OutlinedButton(enabled = !busy, onClick = { work { null } }) { Text(tr("Refresh")) }
            if (s.posts.any { it.status == "SENT" || it.status == "PARTLY" }) OutlinedButton(enabled = !busy, onClick = { work { client.refreshSocialStats().joinToString("\n").ifEmpty { "Likes and comments are up to date." } } }) { Text(tr("Update numbers")) }
        }
        // Only drafts that are complete and still in the future. Each approval stands for exactly what is shown below.
        val complete = s.posts.filter { it.status == "DRAFT" && it.problems.isEmpty() && it.publishAt > System.currentTimeMillis() }
        if (complete.size > 1) Button(enabled = !busy, onClick = { approving = complete }) { Text("${tr("Review drafts one by one")} (${complete.size})") }
        s.posts.forEach { post ->
            val names = post.accounts.map { id -> s.accounts.firstOrNull { it.id == id }?.name ?: "a removed account" }
            Panel {
                PanelTitle(statusLabel(post.status))
                Caption((if (names.isEmpty()) "No account chosen" else "For ${names.joinToString()}") + ", ${formatTime(post.publishAt)}")
                BodyText(post.text, Palette.Strong)
                if (post.hasImage) PostPicture(client, post)
                post.problems.forEach { BodyText(it, Palette.Amber) }
                post.waitingFor?.let { Caption("Waiting: $it") }
                post.results.forEach { (id, error) -> val name = s.accounts.firstOrNull { it.id == id }?.name ?: id; BodyText(if (error == null) "$name: sent" else "$name: $error", if (error == null) Palette.Emerald else Palette.Coral) }
                post.stats.forEach { (id, n) -> BodyText("${s.accounts.firstOrNull { it.id == id }?.name ?: id}: ${n.first} likes, ${n.second} comments") }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (post.status == "DRAFT") Button(enabled = !busy && post.problems.isEmpty(), onClick = { approving = listOf(post) }) { Text(tr("Approve")) }
                    if (post.status == "APPROVED" || post.status == "QUEUED") Button(enabled = !busy, onClick = { work { client.withdrawSocialPost(post.id); "Stopped. It is a draft again." } }) { Text(tr("Stop this post")) }
                    if (post.status in setOf("DRAFT", "APPROVED", "FAILED")) {
                        OutlinedButton(enabled = !busy, onClick = { editing = post }) { Text(tr("Edit")) }
                        OutlinedButton(onClick = { Sharing.text(context, post.text) }) { Text(tr("Share by hand")) }
                        TextButton(enabled = !busy, onClick = { work { client.markSocialPost(post.id); null } }) { Text(tr("I posted it myself")) }
                    }
                    if (post.status != "SENDING") TextButton(enabled = !busy, onClick = { work { client.deleteSocialPost(post.id); null } }) { Text(tr("Delete"), color = Palette.Coral) }
                }
            }
        }
    }
    // Each post is approved on its own, also when several wait. The next one appears after an answer to this one.
    if (approving.isNotEmpty()) {
        val post = approving.first()
        val rest = approving.drop(1)
        fun line(p: SocialPost) = "${p.accounts.mapNotNull { id -> state?.accounts?.firstOrNull { it.id == id }?.name }.joinToString()} on ${formatTime(p.publishAt)}"
        AlertDialog(
            onDismissRequest = { approving = emptyList() },
            title = { Text(tr("Approve this post?") + if (rest.isEmpty()) "" else " (${rest.size} more after it)") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("It goes to ${line(post)}, publicly, with exactly the text${if (post.hasImage) " and picture" else ""} shown. Any later change needs a new approval.")
                    if (post.accounts.any { ":buffer:" in it }) Text("\nAfter your approval it is handed to Buffer at once and waits there for its time.")
                    Text("\n${post.text}")
                    if (post.hasImage) PostPicture(client!!, post)
                }
            },
            confirmButton = { TextButton(onClick = {
                approving = rest
                work { "Approved. Waiting: ${client!!.approveSocialPost(post).waitingFor ?: "the next check of the backend"}" }
            }) { Text(tr("Approve")) } },
            dismissButton = { Row { if (rest.isNotEmpty()) TextButton(onClick = { approving = rest }) { Text(tr("Skip")) }; TextButton(onClick = { approving = emptyList() }) { Text(tr("Cancel")) } } },
        )
    }
}

private fun emptyPost(text: String) = SocialPost(0, text, emptyList(), LocalDateTime.now().plusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), "DRAFT", false, "", emptyList(), null, emptyMap(), emptyMap())

internal fun statusLabel(status: String) = when (status) {
    "DRAFT" -> "Draft"
    "APPROVED" -> "Approved, not sent yet"
    "SENDING" -> "Interrupted. Check on the network whether it exists"
    "SENT" -> "Sent"
    "PARTLY" -> "Sent to some accounts"
    "BY_HAND" -> "Posted by you"
    // Accepted by a scheduling service such as Buffer. That is not the same as visible on the network.
    "QUEUED", "SCHEDULED" -> "Waiting at the scheduling service, not published yet"
    "CANCELLED", "CANCELED" -> "Cancelled, not published"
    "FAILED" -> "Could not be sent"
    // A newer backend may know more states. Calling them a failure would invite a second post.
    else -> "State: ${status.lowercase()}. Look at the network before you post it again"
}

@Composable
private fun PostPicture(client: BackendClient, post: SocialPost) {
    var picture by remember(post.fingerprint) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(post.fingerprint) { mutableStateOf(false) }
    LaunchedEffect(post.fingerprint) {
        picture = ask { client.socialPicture(post.id) }.first?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        failed = picture == null
    }
    picture?.let { Image(it.asImageBitmap(), contentDescription = "Picture of this post", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth()) }
    if (failed) BodyText("The picture could not be loaded. Do not approve before you see it.", Palette.Coral)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostEditor(post: SocialPost, state: SocialState?, onCancel: () -> Unit, onSave: (String, List<String>, Long, ByteArray?, Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(post.text) }
    var accounts by remember { mutableStateOf(post.accounts) }
    var at by remember { mutableStateOf(LocalDateTime.ofInstant(Instant.ofEpochMilli(post.publishAt), ZoneId.systemDefault())) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var keep by remember { mutableStateOf(post.hasImage) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { loadPicture(context, uri) }?.let { picture = it; keep = false } }
    }
    val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    FormPage(if (post.id == 0) "New post" else "Edit post", onCancel) {
        LongField("Text of the post", text) { text = it }
        Caption("${text.length} characters. Instagram allows 2,200, LinkedIn 3,000.")
        val known = state?.accounts.orEmpty()
        if (known.isEmpty()) Caption("No account is connected yet. You can still save the draft and share it by hand.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            known.forEach { a -> FilterChip(selected = a.id in accounts, onClick = { accounts = if (a.id in accounts) accounts - a.id else accounts + a.id }, label = { Text(a.name) }) }
        }
        BodyText("When: ${formatTime(millis)}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { DatePickerDialog(context, { _, y, m, d -> at = at.withYear(y).withDayOfMonth(1).withMonth(m + 1).withDayOfMonth(d) }, at.year, at.monthValue - 1, at.dayOfMonth).show() }) { Text(tr("Change day")) }
            OutlinedButton(onClick = { TimePickerDialog(context, { _, h, m -> at = at.withHour(h).withMinute(m) }, at.hour, at.minute, true).show() }) { Text(tr("Change time")) }
            OutlinedButton(onClick = { pick.launch("image/*") }) { Text(tr(if (picture == null && !keep) "Add a picture" else "Change picture")) }
            if (picture != null || keep) TextButton(onClick = { picture = null; keep = false }) { Text(tr("Remove picture")) }
        }
        picture?.let { Image(it.asImageBitmap(), contentDescription = "Chosen picture", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth()) }
        if (keep) Caption("The saved picture stays.")
        Caption("The backend looks every 15 minutes, so a post can go out up to 15 minutes later.")
        Button(enabled = text.isNotBlank(), onClick = {
            scope.launch {
                val bytes = picture?.let { withContext(Dispatchers.Default) { Sharing.encode(it, ImageFormat.JPG) } }
                onSave(text.trim(), accounts, millis, bytes, keep)
            }
        }) { Text(tr("Save draft")) }
    }
}
