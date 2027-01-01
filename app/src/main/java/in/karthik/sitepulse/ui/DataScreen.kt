package `in`.karthik.sitepulse.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import `in`.karthik.sitepulse.data.Backup
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/** Saves and restores the app's data as one file in a place the user chooses. */
@Composable
fun DataScreen(onRestored: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = remember { PrefsKeyValueStore(context, "backup_info") }
    var last by remember { mutableStateOf(info.get("last")?.toLongOrNull()) }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    val business = remember { `in`.karthik.sitepulse.work.OfficeVault.used(context) || `in`.karthik.sitepulse.officina.Workshop.filled(context) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = withContext(Dispatchers.IO) {
                try {
                    val now = System.currentTimeMillis()
                    val text = Backup.create(`in`.karthik.sitepulse.work.OfficeVault.stores(context), password, now)
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                    // Read back from the place where it was saved, so "saved" is a checked fact.
                    val copy = context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
                    Backup.read(copy, password)
                    info.put("last", now.toString())
                    last = now
                    "Backup saved and checked."
                } catch (e: IOException) {
                    "The file could not be written."
                } catch (e: `in`.karthik.sitepulse.data.OfficeRefused) {
                    e.message
                } catch (e: Backup.Unreadable) {
                    "The saved file is not complete. Try another place."
                }
            }
            busy = false
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = null
            val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } }.getOrNull() }
            try {
                if (text == null) message = "The file could not be opened." else { Backup.needsPassword(text); opened = text }
            } catch (e: Backup.Unreadable) {
                message = e.message
            }
        }
    }

    FormPage("Backup", onClose) {
        BodyText("Contains websites, checks, results, incidents, leads, quotations, clients, invoices, documents, garage customers and cars, campaigns and settings.")
        Caption("Saved logins and the backend connection are not included. They are locked to this phone. After a restore on a new phone, enter the logins again and pair the backend again.")
        Panel {
            PanelTitle("Save a backup")
            BodyText(last?.let { "Last backup ${formatTime(it)}" } ?: "No backup yet", if (last == null) Palette.Amber else Palette.Body)
            PasswordField("Password (recommended)", password) { password = it }
            if (business && password.length < 8) BodyText("Choose a password with at least 8 characters. The backup contains data of your customers.", Palette.Amber)
            else if (password.isEmpty()) Caption("Without a password, everybody who gets the file can read your leads.")
            else Caption("Nobody can open the file without this password. It cannot be recovered.")
            Button(enabled = !busy && (!business || password.length >= 8), onClick = { save.launch("site-pulse-backup-${LocalDate.now()}.json") }) { Text(tr(if (busy) "Working…" else "Save backup")) }
        }
        Panel {
            PanelTitle("Restore a backup")
            Caption("Replaces the data in this app with the data in the file.")
            OutlinedButton(enabled = !busy, onClick = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) { Text(tr("Choose file")) }
        }
        message?.let { Panel { BodyText(it, Palette.Amber) } }
    }

    opened?.let { text ->
        val locked = remember(text) { Backup.needsPassword(text) }
        var secret by remember(text) { mutableStateOf("") }
        var problem by remember(text) { mutableStateOf<String?>(null) }
        var sure by remember(text) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) opened = null },
            title = { Text(tr("Replace the data in this app?")) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(tr("Everything listed above is replaced by the backup. This cannot be undone, so save a backup of the current data first if you need it."))
                    if (locked) PasswordField("Password of this backup", secret) { secret = it }
                    problem?.let { BodyText(it, Palette.Coral) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && (!locked || secret.isNotEmpty()), onClick = {
                    busy = true
                    scope.launch {
                        problem = withContext(Dispatchers.IO) {
                            try {
                                val stores = Backup.read(text, secret)
                                val written = `in`.karthik.sitepulse.work.OfficeVault.restore(context, stores, sure)
                                if (written) null else "The phone could not store the data. Is the storage full?"
                            } catch (e: Backup.Unreadable) {
                                e.message
                            } catch (e: `in`.karthik.sitepulse.data.OfficeRefused) {
                                sure = true
                                e.message
                            }
                        }
                        busy = false
                        if (problem == null) { opened = null; onRestored() }
                    }
                }) { Text(tr("Replace"), color = Palette.Coral) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { opened = null }) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
)
