package `in`.karthik.sitepulse.officina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.officina.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import java.io.File

// ---- camera ----

/** Takes a picture with the phone's own camera app, or opens the gallery. Site Pulse itself needs no camera permission. */
class Camera(val shoot: () -> Unit, val choose: () -> Unit)

@Composable
fun rememberCamera(d: Desk, most: Int = 1280, done: (ByteArray) -> Unit): Camera {
    val context = d.context; val file = remember { File(File(context.cacheDir, "share").apply { mkdirs() }, "camera.jpg") }
    fun take(bytes: ByteArray?) { val small = bytes?.let { Desk.shrink(it, most) }; if (small == null) d.say(d.t("La foto non si apre.", "The photo cannot be opened.")) else done(small) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) { val b = runCatching { file.readBytes() }.getOrNull(); file.delete(); take(b) } else file.delete() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) take(runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()) }
    return Camera({ try { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", file)) } catch (e: android.content.ActivityNotFoundException) { d.say(d.t("Questo telefono non ha una fotocamera.", "This device has no camera.")) } }, { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
}

object Scan {
    /** The plates in a picture, best first. Runs on the phone. */
    fun plates(bytes: ByteArray, done: (List<String>) -> Unit) { val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return done(emptyList()); val r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS); r.process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { done(Plate.find(it.text)) }.addOnFailureListener { done(emptyList()) }.addOnCompleteListener { r.close() } }

    fun barcode(bytes: ByteArray): String? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let(::barcode)
    fun barcode(first: Bitmap): String? {
        var b = first
        repeat(2) { n ->
            if (n == 1) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(90f) }, true)
            val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            try { return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(DecodeHintType.TRY_HARDER to true)).text } catch (e: ReaderException) { /* turned picture next */ }
        }
        return null
    }
}

@Composable
private fun Source(d: Desk, title: String, camera: Camera, close: () -> Unit) = AlertDialog(close, { TextButton(close) { Text(d.t("Chiudi", "Close")) } }, title = { Text(title) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Button({ close(); camera.shoot() }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(d.t("Fotocamera", "Camera")) }; OutlinedButton({ close(); camera.choose() }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text(d.t("Galleria", "Gallery")) } } })

@Composable
fun Photos(d: Desk, title: String, names: List<String>, change: (List<String>) -> Unit) {
    var ask by remember { mutableStateOf(false) }; var open by remember { mutableStateOf<String?>(null) }; val now by rememberUpdatedState(names)
    val camera = rememberCamera(d) { b -> d.keep(b)?.let { change(now + it) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Head(title, action = if (names.size < 12) d.t("Aggiungi foto", "Add photo") else null) { ask = true }
        if (names.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { names.forEach { n -> Photo(remember(n) { d.picture(n) }, title, missing = d.t("Non su questo telefono", "Not on this phone")) { open = n } } }
    }
    if (ask) Source(d, title, camera) { ask = false }
    open?.let { n -> val b = remember(n) { d.picture(n)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }; AlertDialog({ open = null }, { TextButton({ open = null }) { Text(d.t("Chiudi", "Close")) } }, dismissButton = { TextButton({ open = null; change(names - n) }) { Text(d.t("Elimina foto", "Delete photo"), color = bad) } }, text = { if (b != null) androidx.compose.foundation.Image(b, title, Modifier.fillMaxWidth()) else Text(d.t("La foto è nel backup completo dell'officina.", "The photo is in the complete workshop backup.")) }) }
}

// ---- customers ----

@Composable
private fun ClientTile(d: Desk, c: Client) { val g = d.garage; val debt = g.balance(c.id)
    Tile(onClick = { d.go("client/${c.id}") }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Text(c.name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }, fontFamily = Narrow, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Strong(c.name); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { g.carsOf(c.id).forEach { PlateTag(it.plate) } } }; if (debt > 0) Text(d.euro(debt), color = bad, fontWeight = FontWeight.Bold)
    } } }

@Composable
fun ClientsPage(d: Desk) { val g = d.garage; var words by remembered("")
    Sheet {
        item { Field(d.t("Nome, telefono o targa", "Name, phone or plate"), words, trailing = { Icon(Icons.Filled.Search, null) }) { words = it } }; item { Small(d.t("${g.clients.size} clienti, ${g.cars.size} veicoli", "${g.clients.size} customers, ${g.cars.size} vehicles")) }
        val list = g.find(words); if (list.isEmpty()) item { Empty(Icons.Filled.PersonSearch, if (g.clients.isEmpty()) d.t("Ancora nessun cliente.", "No customers yet.") else d.t("Nessun cliente trovato.", "No customer found."), d.t("Nuovo cliente", "New customer")) { d.go("client/new") } }; items(list, key = { it.id }) { ClientTile(d, it) }
    } }

@Composable
fun SearchPage(d: Desk) { val g = d.garage; var words by remembered(""); val camera = rememberCamera(d, 1800) { b -> Scan.plates(b) { l -> if (l.isEmpty()) d.say(d.t("Nessuna targa leggibile nella foto.", "No readable plate in the photo.")) else words = l.firstOrNull { p -> g.cars.any { it.plate == p } } ?: l.first() } }; var ask by remember { mutableStateOf(false) }
    Sheet {
        item { Field(d.t("Nome, telefono, targa o documento", "Name, phone, plate or document"), words, trailing = { IconButton({ ask = true }) { Icon(Icons.Filled.PhotoCamera, d.t("Leggi targa", "Read plate")) } }) { words = it } }
        if (words.length > 1) { val people = g.find(words); val docs = g.docs.filter { it.number.contains(words, true) }.take(5); items(people.take(20), key = { it.id }) { ClientTile(d, it) }; items(docs, key = { it.id }) { DocTile(d, it) }; if (people.isEmpty() && docs.isEmpty()) item { Empty(Icons.Filled.SearchOff, d.t("Nessun risultato.", "No results."), d.t("Nuovo cliente", "New customer")) { d.go("client/new") } } }
    }
    if (ask) Source(d, d.t("Leggi targa", "Read plate"), camera) { ask = false } }

@Composable
fun ClientForm(d: Desk, old: Client?) {
    val id = rememberSaveable { old?.id ?: Texts.id() }; var name by remembered(old?.name.orEmpty()); var phone by remembered(old?.phone.orEmpty()); var email by remembered(old?.email.orEmpty()); var address by remembered(old?.address.orEmpty()); var tax by remembered(old?.taxId.orEmpty()); var vat by remembered(old?.vatId.orEmpty()); var note by remembered(old?.note.orEmpty())
    var consent by rememberedFlag(old?.consent ?: false); var marketing by rememberedFlag(old?.marketing ?: false); var seen by remembered("")
    Sheet {
        item { Field(d.t("Nome e cognome o azienda", "Full name or company"), name) { name = it } }; item { Field(d.t("Telefono, per esempio +39 333…", "Phone, such as +39 333…"), phone, keys = KeyboardType.Phone) { phone = it; if (it.filter(Char::isDigit) != old?.phone?.filter(Char::isDigit)) { consent = false; marketing = false } } }
        // A new number may belong to another person, who has to agree again.
        item { Tile { Strong(d.t("Consensi", "Consent")); Toggle(d.t("Promemoria di scadenze", "Due-date reminders"), consent, d.t("Il cliente ha accettato di ricevere promemoria su WhatsApp", "The customer agreed to get reminders on WhatsApp")) { consent = it }; Toggle(d.t("Promozioni e recensioni", "Promotions and reviews"), marketing, d.t("Consenso separato, non obbligatorio", "Separate and voluntary consent")) { marketing = it } } }
        item { Field("Email", email, keys = KeyboardType.Email) { email = it } }; item { Field(d.t("Indirizzo", "Address"), address, max = 200) { address = it } }; item { Field("Codice Fiscale", tax, max = 16) { tax = it.uppercase() } }; item { Field("Partita IVA", vat, max = 13) { vat = it } }; item { Field(d.t("Note", "Notes"), note, lines = 2, max = 1000) { note = it } }
        item { Button({ val c = (old ?: Client(id, "")).copy(name = name, phone = phone, email = email, address = address, taxId = tax, vatId = vat, note = note, consent = consent, marketing = marketing); val mark = name + phone; val sure = seen == mark; seen = mark; if (d.save { it.saveClient(c, d.today, sure) }) { if (old == null) d.replace("car/new/$id") else d.back() } }, Modifier.fillMaxWidth()) { Text(if (old == null) d.t("Salva e aggiungi l'auto", "Save and add the car") else d.t("Salva cliente", "Save customer")) } }
    }
}

@Composable
fun ClientPage(d: Desk, c: Client) {
    val g = d.garage; val jobs = g.jobsOfClient(c.id); val debt = g.balance(c.id); var delete by remember { mutableStateOf(false) }; var forget by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf(false) }; val camera = rememberCamera(d, 800) { b -> d.keep(b)?.let { n -> d.save { it.saveClient(it.client(c.id).copy(photo = n), d.today, true) } } }
    Sheet {
        item { Tile {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Photo(remember(c.photo) { d.picture(c.photo) }, c.name, Modifier.size(64.dp), d.t("Foto", "Photo")) { ask = true }; Column(Modifier.weight(1f)) { Text(c.name, style = MaterialTheme.typography.headlineSmall); if (c.phone.isNotEmpty()) Body(c.phone); if (c.email.isNotEmpty()) Small(c.email) } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilledTonalButton({ d.call(c.phone) }) { Icon(Icons.Filled.Call, null); Spacer(Modifier.width(6.dp)); Text(d.t("Chiama", "Call")) }; FilledTonalButton({ d.go("draft//${c.id}/${g.carsOf(c.id).firstOrNull()?.id.orEmpty()}") }) { Icon(Icons.Filled.Chat, null); Spacer(Modifier.width(6.dp)); Text("WhatsApp") }; OutlinedButton({ d.go("client/${c.id}/edit") }) { Text(d.t("Modifica", "Edit")) } }
            listOf(c.address, if (c.taxId.isEmpty()) "" else "C.F. ${c.taxId}", if (c.vatId.isEmpty()) "" else "P.IVA ${c.vatId}", c.note).filter { it.isNotEmpty() }.forEach { Small(it) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip(if (c.consent) d.t("Promemoria: sì", "Reminders: yes") else d.t("Promemoria: no", "Reminders: no"), if (c.consent) good else soft); Chip(if (c.marketing) d.t("Promozioni: sì", "Promotions: yes") else d.t("Promozioni: no", "Promotions: no"), if (c.marketing) good else soft) }
            if (c.consent && c.consentOn.isNotEmpty()) Small(d.t("Consenso dal ", "Consent since ") + Texts.day(c.consentOn)); if (debt > 0) Pair2(d.t("Da pagare", "To pay"), d.euro(debt), true, bad)
        } }
        item { Head(d.t("Veicoli", "Vehicles"), action = d.t("Aggiungi", "Add")) { d.go("car/new/${c.id}") } }; items(g.carsOf(c.id), key = { it.id }) { a -> Tile(onClick = { d.go("car/${a.id}") }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PlateTag(a.plate); Body(a.name, modifier = Modifier.weight(1f)); if (a.km > 0) Small("${a.km} km") } } }
        item { Head(d.t("Visite (${jobs.count { it.stage.done }})", "Visits (${jobs.count { it.stage.done }})")) }; if (jobs.isEmpty()) item { Small(d.t("Ancora nessuna visita", "No visits yet")) }; items(jobs.take(30), key = { it.id }) { JobTile(d, it) }
        val mails = g.messagesOf(c.id); item { Head(d.t("Comunicazioni", "Communication")) }; if (mails.isEmpty()) item { Small(d.t("Ancora nessun messaggio", "No messages yet")) }; items(mails.take(20), key = { it.id }) { MessageTile(d, it) }
        item { Row { TextButton({ delete = true }) { Text(d.t("Elimina cliente", "Delete customer"), color = bad) }; TextButton({ forget = true }) { Text(d.t("Rendi anonimo", "Make anonymous"), color = bad) } } }
    }
    if (ask) Source(d, d.t("Foto del cliente", "Customer's photo"), camera) { ask = false }
    if (delete) Ask(d.t("Eliminare ${c.name}?", "Delete ${c.name}?"), d.t("Si eliminano anche veicoli, appuntamenti e messaggi. I clienti con pagamenti o documenti si possono solo rendere anonimi.", "Vehicles, appointments and messages are deleted too. Customers with payments or documents can only be made anonymous."), d.t("Sì, elimina", "Yes, delete"), "No", true, { delete = false }) { delete = false; d.save { it.deleteClient(c.id) } }
    if (forget) Ask(d.t("Rendere anonimo ${c.name}?", "Make ${c.name} anonymous?"), d.t("Nome, telefono, targhe, foto e messaggi vengono cancellati per sempre. Restano gli importi e i documenti già emessi.", "Name, phone, plates, photos and messages are deleted for good. The amounts and issued documents stay."), d.t("Sì, cancella i dati", "Yes, delete the data"), "No", true, { forget = false }) { forget = false; d.save { it.forget(c.id) } }
}

// ---- vehicles ----

private val FUELS = listOf("Benzina", "Diesel", "GPL", "Metano", "Ibrida", "Elettrica")

@Composable
fun CarForm(d: Desk, old: Car?, clientId: String) {
    val g = d.garage; val id = rememberSaveable { old?.id ?: Texts.id() }; var client by remembered(old?.clientId ?: clientId); var words by remembered(""); var plate by remembered(old?.plate.orEmpty()); var brand by remembered(old?.brand.orEmpty()); var model by remembered(old?.model.orEmpty()); var year by remembered(old?.year?.takeIf { it > 0 }?.toString().orEmpty()); var registered by remembered(old?.registered?.takeIf { it.isNotEmpty() }?.let(Texts::day).orEmpty())
    var vin by remembered(old?.vin.orEmpty()); var fuel by remembered(old?.fuel.orEmpty()); var km by remembered(old?.km?.takeIf { it > 0 }?.toString().orEmpty()); var note by remembered(old?.note.orEmpty()); val works = Work.entries.filter { it.hasDue }; val dates = works.map { w -> remembered(old?.due(w)?.date?.takeIf { it.isNotEmpty() }?.let(Texts::day).orEmpty()) }; val kms = works.map { w -> remembered(old?.due(w)?.km?.takeIf { it > 0 }?.toString().orEmpty()) }
    var ask by remember { mutableStateOf(false) }; var found by remember { mutableStateOf(listOf<String>()) }; var all by rememberedFlag(old != null)
    val camera = rememberCamera(d, 1800) { b -> Scan.plates(b) { l -> when (l.size) { 0 -> d.say(d.t("Nessuna targa leggibile nella foto. Scrivila a mano.", "No readable plate in the photo. Please type it.")); 1 -> plate = l[0]; else -> found = l } } }
    Sheet {
        val owner = g.clients.firstOrNull { it.id == client }
        item { if (owner != null) Tile(onClick = if (old == null) { { client = "" } } else null) { Small(d.t("Proprietario", "Owner")); Strong(owner.name) } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Field(d.t("Cerca cliente", "Search customer"), words) { words = it }; g.find(words).take(6).forEach { c -> Tile(onClick = { client = c.id }) { Strong(c.name); Small(c.phone) } }; TextButton({ d.replace("client/new") }) { Text(d.t("+ Nuovo cliente", "+ New customer")) } } }
        item { Field(d.t("Targa", "Number plate"), plate, max = 12, trailing = { IconButton({ ask = true }) { Icon(Icons.Filled.PhotoCamera, d.t("Leggi targa", "Read plate")) } }) { plate = it.uppercase() } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(d.t("Marca", "Make"), brand, Modifier.weight(1f)) { brand = it }; Field(d.t("Modello", "Model"), model, Modifier.weight(1f)) { model = it } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(d.t("Anno", "Year"), year, Modifier.weight(1f), KeyboardType.Number, max = 4) { year = it.filter(Char::isDigit) }; Field(d.t("Chilometri", "Kilometres"), km, Modifier.weight(1f), KeyboardType.Number, max = 7) { km = it.filter(Char::isDigit) } } }
        item { Choices(FUELS, fuel, { it }) { fuel = if (fuel == it) "" else it } }
        item { Head(d.t("Scadenze", "Due dates"), action = if (all) null else d.t("Tutte", "All")) { all = true } }
        works.forEachIndexed { i, w -> if (all || w == Work.SERVICE || w == Work.INSPECTION) item(key = w.name) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { DateField(w.name(d.italian), dates[i].value, Modifier.weight(1.5f)) { dates[i].value = it }; if (w != Work.INSURANCE && w != Work.INSPECTION) Field(d.t("a km", "at km"), kms[i].value, Modifier.weight(1f), KeyboardType.Number, max = 7) { kms[i].value = it.filter(Char::isDigit) } } } }
        if (all) { item { DateField(d.t("Prima immatricolazione", "First registration"), registered) { registered = it } }; item { Field(d.t("Telaio (VIN)", "VIN"), vin, max = 17) { vin = it.uppercase() } }; item { Field(d.t("Note", "Notes"), note, lines = 2, max = 1000) { note = it } } }
        item { Button({
            val typed = dates.map { Texts.typed(it.value) }; val reg = Texts.typed(registered)
            if (client.isEmpty()) d.say(d.t("Scegli il proprietario.", "Choose the owner.")) else if (null in typed || reg == null) d.say(d.t("Controlla le date: gg/mm/aaaa.", "Check the dates: dd/mm/yyyy.")) else {
                val dues = works.mapIndexed { i, w -> w to Due(typed[i]!!, kms[i].value.toLongOrNull() ?: 0).let { n -> if (old?.due(w)?.key == n.key) old.due(w) else n } }.toMap()
                if (d.save { it.saveCar((old ?: Car(id, client, "")).copy(plate = plate, brand = brand, model = model, year = year.toIntOrNull() ?: 0, registered = reg, vin = vin, fuel = fuel, km = km.toLongOrNull() ?: 0, note = note, dues = dues), d.today) }) { if (old == null) d.replace("car/$id") else d.back() }
            }
        }, Modifier.fillMaxWidth()) { Text(d.t("Salva veicolo", "Save vehicle")) } }
    }
    if (ask) Source(d, d.t("Leggi targa", "Read plate"), camera) { ask = false }
    if (found.isNotEmpty()) AlertDialog({ found = emptyList() }, { TextButton({ found = emptyList() }) { Text(d.t("Chiudi", "Close")) } }, title = { Text(d.t("Quale targa?", "Which plate?")) }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { found.forEach { p -> PlateTag(p, Modifier.clickable { plate = p; found = emptyList() }, big = true) } } })
}

@Composable
fun CarPage(d: Desk, a: Car) {
    val g = d.garage; val c = g.owner(a); val jobs = g.jobsOf(a.id); var delete by remember { mutableStateOf(false) }; val due = g.reminders(d.today).filter { it.car.id == a.id }
    Sheet {
        item { Tile { Row(verticalAlignment = Alignment.CenterVertically) { PlateTag(a.plate, big = true); Spacer(Modifier.weight(1f)); OutlinedButton({ d.go("car/${a.id}/edit") }) { Text(d.t("Modifica", "Edit")) } }
            if (a.name.isNotEmpty()) Text(a.name + if (a.year > 0) " (${a.year})" else "", style = MaterialTheme.typography.headlineSmall); Body(c.name, MaterialTheme.colorScheme.primary, Modifier.clickable { d.go("client/${c.id}") })
            listOf(if (a.km > 0) "${a.km} km" else "", a.fuel, if (a.vin.isEmpty()) "" else "VIN ${a.vin}", if (a.registered.isEmpty()) "" else d.t("Immatricolata ", "Registered ") + Texts.day(a.registered), a.note).filter { it.isNotEmpty() }.forEach { Small(it) } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ d.go("book/new/${a.id}") }, Modifier.weight(1f)) { Text(d.t("Prenota", "Book")) }; OutlinedButton({ d.go("walkin/new/${a.id}") }, Modifier.weight(1f)) { Text(d.t("È qui ora", "It is here now")) } } }
        item { Head(d.t("Scadenze", "Due dates")) }; if (due.isEmpty()) item { Small(d.t("Nessuna scadenza salvata", "No due dates saved")) }
        items(due, key = { it.work.name }) { r ->
            Tile(edge = if (r.state == ReminderState.OVERDUE) bad else if (r.state == ReminderState.LATER) good else warn) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(workIcon(r.work), null, tint = soft); Strong(r.work.name(d.italian), Modifier.weight(1f)); Small(r.state.name(d.italian)) }
                Text(listOf(if (r.due.date.isEmpty()) "" else Texts.day(r.due.date), if (r.due.km == 0L) "" else "${r.due.km} km").filter { it.isNotEmpty() }.joinToString(" / "), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (r.state != ReminderState.BOOKED && r.state != ReminderState.LATER) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (r.work.bookable) FilledTonalButton({ d.go("book/new/${a.id}/${r.work}") }) { Text(d.t("Prenota", "Book")) }; if (c.consent) OutlinedButton({ d.go("draft/${Templates.forWork(r.work)}/${c.id}/${a.id}///${r.work}") }) { Text("WhatsApp") } }
                    if (c.consent) Toggle(d.t("Messaggio inviato", "Message sent"), a.told(r.work)) { y -> d.save { it.tell(a.id, r.work, y) } } }
            }
        }
        item { Photos(d, d.t("Foto del veicolo", "Vehicle photos"), a.photos) { l -> d.save { it.saveCar(it.car(a.id).copy(photos = l), d.today) } } }
        item { Head(d.t("Libretto digitale", "Digital service history")) }; if (jobs.isEmpty()) item { Small(d.t("Ancora nessun lavoro", "No jobs yet")) }
        items(jobs, key = { it.id }) { j -> Tile(onClick = { d.go("job/${j.id}") }, edge = stageColor(j.stage)) { Row { Strong(j.work.name(d.italian), Modifier.weight(1f)); Small(Texts.day(j.readyOn.ifEmpty { j.starts })) }; Small(listOf(j.stage.name(d.italian), if (j.km > 0) "${j.km} km" else "", if (g.total(j).gross > 0) d.euro(g.total(j).gross) else "").filter { it.isNotEmpty() }.joinToString(" • ")); (j.diagnosis.ifEmpty { j.issue }).takeIf { it.isNotEmpty() }?.let { Body(it) } } }
        if (a.kmLog.size > 1) item { Tile { Strong(d.t("Chilometri nel tempo", "Mileage history")); a.kmLog.sortedByDescending { it.on }.take(8).forEach { Pair2(Texts.day(it.on), "${it.km} km") } } }
        item { TextButton({ delete = true }) { Text(d.t("Elimina veicolo", "Delete vehicle"), color = bad) } }
    }
    if (delete) Ask(d.t("Eliminare ${a.plate}?", "Delete ${a.plate}?"), d.t("Si eliminano anche i suoi appuntamenti. Un veicolo con pagamenti o documenti non si può eliminare.", "Its appointments are deleted too. A vehicle with payments or documents cannot be deleted."), d.t("Sì, elimina", "Yes, delete"), "No", true, { delete = false }) { delete = false; d.save { it.deleteCar(a.id) } }
}

// ---- parts ----

@Composable
fun StockPage(d: Desk) {
    val g = d.garage; var words by remembered(""); var tab by rememberSaveable { mutableIntStateOf(0) }; var ask by remember { mutableStateOf(false) }; var supplier by remember { mutableStateOf<Supplier?>(null) }
    val camera = rememberCamera(d, 1600) { b -> val code = Scan.barcode(b); if (code == null) d.say(d.t("Nessun codice a barre leggibile.", "No readable barcode.")) else { val p = g.parts.firstOrNull { it.code == code }; if (p != null) d.go("part/${p.id}") else d.go("part/new/$code") } }
    Sheet {
        item { Choices(listOf(0, 1, 2), tab, { listOf(d.t("Ricambi", "Parts"), d.t("Ordini", "Orders"), d.t("Fornitori", "Suppliers"))[it] }) { tab = it } }
        when (tab) {
            0 -> {
                item { Field(d.t("Nome o codice", "Name or code"), words, trailing = { IconButton({ ask = true }) { Icon(Icons.Filled.QrCodeScanner, d.t("Scansiona codice", "Scan barcode")) } }) { words = it } }; item { Button({ d.go("part/new") }, Modifier.fillMaxWidth()) { Text(d.t("Nuovo ricambio", "New part")) } }
                val low = g.low().map { it.id }.toSet(); val list = g.parts.filter { Texts.fold(it.name).contains(Texts.fold(words)) || it.code.contains(words) }.sortedWith(compareBy({ it.id !in low }, { it.name }))
                if (list.isEmpty()) item { Empty(Icons.Filled.Inventory2, d.t("Nessun ricambio.", "No parts.")) }
                items(list, key = { it.id }) { p -> Tile(onClick = { d.go("part/${p.id}") }, edge = if (p.id in low) bad else good) { Row { Strong(p.name, Modifier.weight(1f)); Text(Texts.amount(g.stock(p.id), d.italian), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (p.id in low) bad else MaterialTheme.colorScheme.onSurface) }; Small(listOf(p.code, d.t("Vendita ", "Sale ") + Texts.unit(p.sell, d.italian), if (p.shelf.isEmpty()) "" else d.t("Scaffale ", "Shelf ") + p.shelf, if (p.id in low) d.t("Da riordinare", "Reorder") else "").filter { it.isNotEmpty() }.joinToString(" • ")) } }
            }
            1 -> { item { Button({ d.go("order/new") }, Modifier.fillMaxWidth()) { Text(d.t("Nuovo ordine", "New order")) } }; if (g.orders.isEmpty()) item { Empty(Icons.Filled.LocalShipping, d.t("Nessun ordine.", "No orders.")) }; items(g.orders.sortedByDescending { it.on + it.seq }, key = { it.id }) { o -> Tile(onClick = { d.go("order/${o.id}") }) { Row { Strong(o.number, Modifier.weight(1f)); Small(o.state.name(d.italian)) }; Small("${g.suppliers.firstOrNull { it.id == o.supplierId }?.name.orEmpty()} • ${Texts.day(o.on)} • ${o.lines.size} ${d.t("ricambi", "parts")}") } } }
            else -> { item { Button({ supplier = Supplier(Texts.id(), "") }, Modifier.fillMaxWidth()) { Text(d.t("Nuovo fornitore", "New supplier")) } }; items(g.suppliers, key = { it.id }) { s -> Tile(onClick = { supplier = s }) { Strong(s.name); Small(listOf(s.phone, s.email).filter { it.isNotEmpty() }.joinToString(" • ")) } } }
        }
    }
    if (ask) Source(d, d.t("Scansiona codice", "Scan barcode"), camera) { ask = false }
    supplier?.let { s -> var name by remembered(s.name); var phone by remembered(s.phone); var email by remembered(s.email); Ask(d.t("Fornitore", "Supplier"), "", d.t("Salva", "Save"), d.t("Chiudi", "Close"), close = { supplier = null }, content = { Field(d.t("Nome", "Name"), name) { name = it }; Field(d.t("Telefono", "Phone"), phone, keys = KeyboardType.Phone) { phone = it }; Field("Email", email, keys = KeyboardType.Email) { email = it } }) { if (d.save { it.saveSupplier(s.copy(name = name, phone = phone, email = email)) }) supplier = null } }
}

@Composable
fun PartPage(d: Desk, old: Part?, code0: String = "") {
    val g = d.garage; val id = rememberSaveable { old?.id ?: Texts.id() }; var name by remembered(old?.name.orEmpty()); var code by remembered(old?.code ?: code0); var buy by remembered(old?.buy?.takeIf { it > 0 }?.let(Texts::field).orEmpty()); var sell by remembered(old?.sell?.takeIf { it > 0 }?.let(Texts::field).orEmpty()); var least by remembered(old?.least?.takeIf { it > 0 }?.let { Texts.amount(it) }.orEmpty()); var shelf by remembered(old?.shelf.orEmpty()); var start by remembered(""); var supplier by remembered(old?.supplierId.orEmpty()); var count by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf(false) }
    val camera = rememberCamera(d, 1600) { b -> Scan.barcode(b)?.let { code = it } ?: d.say(d.t("Nessun codice a barre leggibile.", "No readable barcode.")) }
    Sheet {
        if (old != null) item { Tile { Small(d.t("Disponibili", "In stock")); Text(Texts.amount(g.stock(old.id), d.italian), style = MaterialTheme.typography.displaySmall); OutlinedButton({ count = true }) { Text(d.t("Correggi giacenza", "Correct stock")) } } }
        item { Field(d.t("Nome", "Name"), name) { name = it } }; item { Field(d.t("Codice a barre", "Barcode"), code, max = 60, trailing = { IconButton({ ask = true }) { Icon(Icons.Filled.QrCodeScanner, d.t("Scansiona codice", "Scan barcode")) } }) { code = it } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(d.t("Acquisto senza IVA", "Purchase without IVA"), buy, Modifier.weight(1f), KeyboardType.Decimal, max = 12) { buy = it }; Field(d.t("Vendita senza IVA", "Sale without IVA"), sell, Modifier.weight(1f), KeyboardType.Decimal, max = 12) { sell = it } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(d.t("Scorta minima", "Minimum stock"), least, Modifier.weight(1f), KeyboardType.Decimal, max = 9) { least = it }; if (old == null) Field(d.t("Giacenza ora", "Stock now"), start, Modifier.weight(1f), KeyboardType.Decimal, max = 9) { start = it } else Field(d.t("Scaffale", "Shelf"), shelf, Modifier.weight(1f)) { shelf = it } } }
        if (g.suppliers.isNotEmpty()) item { Strong(d.t("Fornitore", "Supplier")); Choices(g.suppliers.map { it.id }, supplier, { s -> g.suppliers.first { it.id == s }.name }) { supplier = it } }
        item { Button({ val b = Texts.price(buy.ifEmpty { "0" }); val s = Texts.price(sell.ifEmpty { "0" }); val l = Texts.qty(least.ifEmpty { "0" }); val q = Texts.qty(start.ifEmpty { "0" }); if (b == null || s == null || l == null || q == null) d.say(d.t("Controlla prezzi e quantità.", "Check prices and quantities.")) else if (d.save { it.savePart((old ?: Part(id, "", vat = it.settings.vat)).copy(name = name, code = code, buy = b, sell = s, least = l, shelf = shelf, supplierId = supplier), if (old == null) q else null, LocalDateTime.now()) }) d.back() }, Modifier.fillMaxWidth()) { Text(d.t("Salva ricambio", "Save part")) } }
        if (old != null) { item { Head(d.t("Movimenti", "Stock history")) }; items(g.moves.filter { it.partId == old.id }.sortedByDescending { it.at }.take(50), key = { it.id }) { m -> val j = g.jobs.firstOrNull { it.id == m.ref }; Row(Modifier.fillMaxWidth().then(if (j != null) Modifier.clickable { d.go("job/${j.id}") } else Modifier)) { Column(Modifier.weight(1f)) { Body(m.why.name(d.italian) + if (j != null) " • ${g.car(j.carId).plate}" else ""); Small(Texts.moment(m.at) + if (m.note.isEmpty()) "" else " • ${m.note}") }; Text((if (m.qty > 0) "+" else "") + Texts.amount(m.qty, d.italian), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (m.qty > 0) good else bad) } }; item { TextButton({ if (d.save { it.deletePart(old.id) }) Unit }) { Text(d.t("Elimina ricambio", "Delete part"), color = bad) } } }
    }
    if (ask) Source(d, d.t("Scansiona codice", "Scan barcode"), camera) { ask = false }
    if (count && old != null) { var q by remembered(""); var why by remembered(""); Ask(d.t("Correggi giacenza", "Correct stock"), d.t("Quanti ce ne sono davvero? La differenza resta nello storico.", "How many are really there? The difference stays in the history."), d.t("Salva", "Save"), d.t("Chiudi", "Close"), close = { count = false }, content = { Field(d.t("Quantità contata", "Counted quantity"), q, keys = KeyboardType.Decimal, max = 9) { q = it }; Field(d.t("Motivo", "Reason"), why) { why = it } }) { val n = Texts.qty(q); if (n == null) d.say(d.t("Controlla la quantità.", "Check the quantity.")) else if (d.save { it.count(old.id, n, why, LocalDateTime.now()) }) count = false } }
}

@Composable
fun OrderPage(d: Desk, old: Order?) {
    val g = d.garage; val id = rememberSaveable { old?.id ?: Texts.id() }; var supplier by remembered(old?.supplierId ?: g.suppliers.firstOrNull()?.id.orEmpty()); val qty = remember { mutableStateMapOf<String, String>().apply { if (old != null) old.lines.forEach { put(it.partId, Texts.amount(it.qty)) } else g.low().forEach { put(it.id, Texts.amount(maxOf(1_000, it.least * 2 - g.stock(it.id)))) } } }; val draft = old == null || old.state == OrderState.DRAFT; var receive by remember { mutableStateOf(false) }
    Sheet {
        if (old != null) item { Tile { Strong(old.number); Small("${old.state.name(d.italian)} • ${Texts.day(old.on)}"); Pair2(d.t("Totale senza IVA", "Total without IVA"), d.euro(Money.totals(old.lines.map { Line("x", it.qty, it.cost) }).net), true) } }
        if (draft) { if (g.suppliers.isEmpty()) item { Body(d.t("Prima aggiungi un fornitore in Magazzino.", "First add a supplier under Parts."), bad) } else item { Strong(d.t("Fornitore", "Supplier")); Choices(g.suppliers.map { it.id }, supplier, { s -> g.suppliers.first { it.id == s }.name }) { supplier = it } }; if (old == null && g.low().isNotEmpty()) item { Small(d.t("I ricambi sotto scorta sono già inseriti.", "Parts below the minimum are already filled in.")) }
            items(g.parts.sortedBy { it.id !in qty }, key = { it.id }) { p -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Column(Modifier.weight(1f)) { Body(p.name); Small(d.t("Disponibili ", "In stock ") + Texts.amount(g.stock(p.id), d.italian)) }; Field(d.t("Q.tà", "Qty"), qty[p.id].orEmpty(), Modifier.width(110.dp), KeyboardType.Decimal, max = 9) { if (it.isEmpty()) qty.remove(p.id) else qty[p.id] = it } } }
            item { Button({ val lines = qty.map { (p, q) -> Texts.qty(q)?.let { OrderLine(p, it, g.part(p).buy) } }; if (null in lines) d.say(d.t("Controlla le quantità.", "Check the quantities.")) else if (d.save { it.order(id, supplier, lines.filterNotNull().filter { l -> l.qty > 0 }, d.today) }) d.replace("order/$id") }, Modifier.fillMaxWidth()) { Text(d.t("Salva ordine", "Save order")) } }
        } else items(old!!.lines, key = { it.partId }) { l -> Pair2("${Texts.amount(l.qty, d.italian)} × ${g.part(l.partId).name}", Texts.unit(l.cost, d.italian)) }
        if (old != null && old.state != OrderState.RECEIVED && old.state != OrderState.CANCELLED) item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({ d.share("${old.number.replace(Regex("[ /]"), "-")}.pdf", "application/pdf", Papers.pdf { d.papers().order(old, it) }); if (!d.demo && old.state == OrderState.DRAFT) d.save { it.orderState(old.id, OrderState.SENT) } }, Modifier.fillMaxWidth()) { Text(d.t("Condividi ordine in PDF", "Share order as PDF")) }; Button({ receive = true }, Modifier.fillMaxWidth()) { Text(d.t("Merce arrivata", "Parts received")) }; TextButton({ d.save { it.orderState(old.id, OrderState.CANCELLED) } }) { Text(d.t("Annulla ordine", "Cancel order"), color = bad) } } }
    }
    if (receive && old != null) Ask(d.t("Merce arrivata?", "Parts received?"), d.t("Le quantità entrano in magazzino e il costo va tra le spese da pagare.", "The quantities go into stock and the cost becomes an open supplier cost."), d.t("Conferma", "Confirm"), d.t("Chiudi", "Close"), close = { receive = false }) { receive = false; d.save { it.receive(old.id, LocalDateTime.now(), it.settings.vat.takeIf { v -> v > 0 } ?: 2_200) } }
}
