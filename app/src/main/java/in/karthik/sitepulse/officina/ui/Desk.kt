package `in`.karthik.sitepulse.officina.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import `in`.karthik.sitepulse.officina.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** What every page needs: the data, the language, saving, pictures and the way to other apps. */
class Desk(val context: Context, val demo: Boolean, val italian: Boolean, val garage: Garage, private val nav: MutableList<String>, private val shown: (Garage) -> Unit, private val message: (String) -> Unit, val leave: () -> Unit, val reload: () -> Unit, val restyle: () -> Unit) {
    val now: LocalDateTime = LocalDateTime.now(); val today: LocalDate = now.toLocalDate()
    fun t(it: String, en: String) = if (italian) it else en
    fun euro(cents: Long) = Texts.euro(cents, italian)
    fun say(text: String) = message(text)
    fun say(e: Refused) = message(e.text(italian))

    fun go(page: String) { nav += page }
    /** Opens a main page and forgets the way there. */
    fun start(page: String) { nav.clear(); nav += "home"; if (page != "home") nav += page }
    fun back() { if (nav.size > 1) nav.removeAt(nav.lastIndex) }
    fun replace(page: String) { nav[nav.lastIndex] = page }

    /** True if it was saved. Otherwise the person has read why not. */
    fun save(change: (Garage) -> Garage): Boolean = try { shown(Workshop.db(context, demo).change(change)); true } catch (e: Refused) { say(e); false }

    private val pictures by lazy { Workshop.pictures(context, demo) }
    fun picture(name: String): ByteArray? = pictures.get(name)
    fun keep(bytes: ByteArray): String? = try { pictures.put(bytes) } catch (e: Refused) { say(e); null }
    fun keep(b: Bitmap): String? = keep(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())

    val brand get() = BRANDS.getOrElse(garage.settings.color) { BRANDS[0] }.second.let { c -> android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()) }
    fun papers() = Papers(garage, brand, picture(garage.settings.logo), ::picture)

    /** Other apps are never reached from the demo. */
    private fun outside(): Boolean { if (demo) say(t("Modalità demo: qui non viene inviato o aperto nulla.", "Demo mode: nothing is sent or opened here.")); return !demo }
    private fun open(i: Intent): Boolean = try { context.startActivity(i); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    fun share(name: String, type: String, bytes: ByteArray, text: String = "") {
        if (!outside()) return
        val folder = File(context.cacheDir, "share").apply { mkdirs() }; folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
        val file = File(folder, name.replace(Regex("[^A-Za-z0-9._-]"), "-")).apply { writeBytes(bytes) }; val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name.substringBeforeLast('.')).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text); send.clipData = ClipData.newRawUri(name, uri)
        open(Intent.createChooser(send, name))
    }
    /** Opens WhatsApp with the text. The workshop reads it and presses send itself. */
    fun whatsApp(phone: String, text: String): Boolean {
        if (!outside()) return false
        val uri = Uri.Builder().scheme("whatsapp").authority("send").appendQueryParameter("phone", phone.filter(Char::isDigit)).appendQueryParameter("text", text).build()
        return listOf("com.whatsapp.w4b", "com.whatsapp").any { open(Intent(Intent.ACTION_VIEW, uri).setPackage(it)) }.also { if (!it) say(t("WhatsApp non è installato su questo telefono.", "WhatsApp is not installed on this phone.")) }
    }
    fun call(phone: String) { if (phone.isEmpty()) say(t("Manca il telefono.", "The phone number is missing.")) else if (outside() && !open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))) say(t("Questo telefono non può chiamare.", "This device cannot make calls.")) }
    fun email(to: String, subject: String, text: String): Boolean = outside() && open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to))).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)).also { if (!it) say(t("Nessuna app per le email.", "There is no email app.")) }

    companion object {
        /** A photo small enough to keep hundreds of them, turned the right way up. */
        fun shrink(bytes: ByteArray, most: Int = 1280): ByteArray? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o); if (o.outWidth <= 0) return null
            var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= most) n *= 2
            val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = n }) ?: return null
            val turn = runCatching { android.media.ExifInterface(bytes.inputStream()).rotationDegrees() }.getOrDefault(0); val k = minOf(1f, most.toFloat() / maxOf(b.width, b.height))
            val m = android.graphics.Matrix().apply { postScale(k, k); postRotate(turn.toFloat()) }
            return ByteArrayOutputStream().also { Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true).compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
        }
        private fun android.media.ExifInterface.rotationDegrees() = when (getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180; 6 -> 90; 8 -> 270; else -> 0 }
    }
}

/** The workshop has its own full screen, its own look and its own language. It could become an app of its own. */
class OfficinaActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false); private var left = 0L; private var asking = false
    private val first = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(); Reminders.schedule(this)
        if (savedInstanceState == null) first.value = intent.getStringExtra(PAGE)
        unlocked = !Workshop.locked(this)
        setContent { OfficinaApp(first, unlocked, ::unlock, ::finish) }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); intent.getStringExtra(PAGE)?.let { first.value = it } }
    override fun onStop() { super.onStop(); left = System.currentTimeMillis() }
    override fun onStart() { super.onStart(); if (Workshop.locked(this)) { if (left > 0 && System.currentTimeMillis() - left > 60_000) unlocked = false; if (!unlocked) unlock() } else unlocked = true }

    private fun unlock() {
        if (asking) return
        val it = Workshop.italian(this)
        if (BiometricManager.from(this).canAuthenticate(LOCK) != BiometricManager.BIOMETRIC_SUCCESS) { unlocked = true; return }
        asking = true
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; unlocked = true }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { asking = false }
        }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(if (it) "Apri l'officina" else "Open the workshop").setAllowedAuthenticators(LOCK).build())
    }
    companion object { const val PAGE = "page"; const val LOCK = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL }
}

private sealed interface Loaded { data object Busy : Loaded; data class Ready(val garage: Garage) : Loaded; data class Failed(val why: Refused) : Loaded }

@Composable
private fun OfficinaApp(first: MutableState<String?>, unlocked: Boolean, unlock: () -> Unit, leave: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var demo by remember { mutableStateOf(Workshop.demo(context)) }; var italian by remember { mutableStateOf(Workshop.italian(context)) }; var look by remember { mutableStateOf(Workshop.look(context)) }; var round by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<Loaded>(Loaded.Busy) }; var message by remember { mutableStateOf<String?>(null) }
    val nav = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf("home") }
    LaunchedEffect(demo, round) {
        state = Loaded.Busy
        state = withContext(Dispatchers.IO) { try { Loaded.Ready(Workshop.db(context, demo).read().let { g -> if (demo && (!g.settings.demo || g.jobsOn(LocalDate.now()).isEmpty())) Workshop.resetDemo(context) else g }) } catch (e: Refused) { Loaded.Failed(e) } }
    }
    LaunchedEffect(first.value) { first.value?.let { nav.clear(); nav += "home"; if (it != "home") nav += it; first.value = null } }
    fun refresh() { val d = Workshop.demo(context); italian = Workshop.italian(context); look = Workshop.look(context); if (d != demo) { nav.clear(); nav += "home"; state = Loaded.Busy; demo = d } else round++ }
    val ready = (state as? Loaded.Ready)?.garage
    OfficinaTheme(ready?.settings?.color ?: 0, look) {
        val dark = isDark; val window = (context as? android.app.Activity)?.window
        SideEffect { if (window != null) androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            fun t(it: String, en: String) = if (italian) it else en
            when {
                !unlocked -> Column(Modifier.fillMaxSize().safeDrawingPadding(), Arrangement.Center, Alignment.CenterHorizontally) { Empty(Icons.Filled.Lock, t("L'officina è bloccata.", "The workshop is locked."), t("Sblocca", "Unlock"), unlock); TextButton(leave) { Text("‹ Site Pulse") } }
                state is Loaded.Busy -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state is Loaded.Failed -> Rescue(context, italian, (state as Loaded.Failed).why, leave) { round++ }
                ready != null -> {
                    val desk = remember(ready, italian, demo) { Desk(context, demo, italian, ready, nav, { state = Loaded.Ready(it) }, { message = it }, leave, ::refresh, { italian = Workshop.italian(context); look = Workshop.look(context) }) }
                    Frame(desk, nav)
                }
            }
            message?.let { AlertDialog({ message = null }, { TextButton({ message = null }) { Text("OK") } }, text = { Text(it) }) }
        }
    }
}

/** If the database does not open, the copies that the phone made are offered. Nothing is deleted. */
@Composable
private fun Rescue(context: Context, italian: Boolean, why: Refused, leave: () -> Unit, again: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    fun t(it: String, en: String) = if (italian) it else en
    var problem by remember { mutableStateOf<String?>(null) }; var chosen by remember { mutableStateOf<String?>(null) }
    TextButton(leave) { Text("‹ Site Pulse") }; Head(t("L'archivio non si apre", "The database cannot be opened")); Body(why.text(italian))
    Button(again) { Text(t("Riprova", "Try again")) }
    val days = remember { Workshop.snapshots(context) }
    if (days.isNotEmpty()) { Head(t("Copie automatiche su questo telefono", "Automatic copies on this phone")); days.forEach { d -> OutlinedButton({ chosen = d }) { Text(Texts.day(d)) } } }
    Small(t("In alternativa ripristina un backup di Site Pulse da Altro > Backup.", "Or restore a Site Pulse backup under More > Backup."))
    problem?.let { Body(it, bad) }
    chosen?.let { d -> Ask(t("Ripristinare la copia del ${Texts.day(d)}?", "Restore the copy of ${Texts.day(d)}?"), t("Sostituisce l'archivio che non si apre.", "It replaces the database that cannot be opened."), t("Ripristina", "Restore"), t("Chiudi", "Close"), true, { chosen = null }) { chosen = null; try { Workshop.restore(context, Workshop.openSnapshot(context, d)); again() } catch (e: Refused) { problem = e.text(italian) } } }
}

private val MAIN = listOf("home", "calendar", "board", "clients", "more")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Frame(d: Desk, nav: List<String>) {
    val page = nav.last(); val main = page in MAIN; val holder = rememberSaveableStateHolder(); var menu by remember { mutableStateOf(false) }
    BackHandler(nav.size > 1) { d.back() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar({ Column { Text(title(d, page), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge); if (page == "home") Small(Texts.long(d.today, d.italian).replaceFirstChar { it.uppercase() }) } },
                    navigationIcon = { if (page == "home") IconButton(d.leave) { Icon(Icons.Filled.Close, d.t("Torna a Site Pulse", "Back to Site Pulse")) } else IconButton({ d.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, d.t("Indietro", "Back")) } },
                    actions = { if (main) { IconButton({ d.go("assistant") }) { Icon(Icons.Filled.Mic, d.t("Assistente", "Assistant")) }; IconButton({ d.go("search") }) { Icon(Icons.Filled.Search, d.t("Cerca", "Search")) } } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background), windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                if (d.demo) Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary) { Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(d.t("DEMO • dati inventati", "DEMO • invented data"), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp); TextButton({ d.start("demo") }) { Text(d.t("Gestisci", "Manage"), color = MaterialTheme.colorScheme.onSecondary) } } }
            }
        },
        bottomBar = {
            if (main) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                listOf(Triple("home", d.t("Oggi", "Today"), Icons.Filled.Speed), Triple("calendar", d.t("Agenda", "Calendar"), Icons.Filled.CalendarMonth), Triple("board", d.t("Lavori", "Jobs"), Icons.Filled.CarRepair), Triple("clients", d.t("Clienti", "Customers"), Icons.Filled.Groups), Triple("more", d.t("Altro", "More"), Icons.Filled.Apps)).forEach { (p, name, icon) ->
                    NavigationBarItem(page == p, { d.start(p) }, { Icon(icon, null) }, label = { val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale; Text(name, maxLines = 1, softWrap = false, fontSize = (12f * minOf(scale, 1.1f) / scale).sp, letterSpacing = 0.sp) })
                }
            }
        },
        floatingActionButton = {
            if (main && page != "more" && Tour.step.intValue < 0) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (menu) listOf(Triple("book", d.t("Appuntamento", "Appointment"), Icons.Filled.Event), Triple("walkin", d.t("Auto arrivata ora", "Car arrived now"), Icons.Filled.Login), Triple("car", d.t("Veicolo", "Vehicle"), Icons.Filled.DirectionsCar), Triple("client", d.t("Cliente", "Customer"), Icons.Filled.PersonAdd)).forEach { (p, name, icon) ->
                    ExtendedFloatingActionButton({ Text(name) }, { Icon(icon, name) }, { menu = false; d.go("$p/new") }, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface)
                }
                FloatingActionButton({ menu = !menu }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Icon(if (menu) Icons.Filled.Close else Icons.Filled.Add, d.t("Aggiungi", "Add")) }
            }
        }) { pad ->
        LaunchedEffect(page) { menu = false }
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize().imePadding()) { holder.SaveableStateProvider("${nav.size}|$page") { Page(d, page.split('/')) }; if (d.demo) TourCard(d, page, Modifier.align(Alignment.BottomCenter)) }
    }
}

private fun title(d: Desk, page: String): String = page.split('/').let { p -> when (p[0]) {
    "home" -> d.garage.settings.name.ifEmpty { "Officina" }; "calendar" -> d.t("Agenda", "Calendar"); "board" -> d.t("Lavori", "Jobs"); "clients" -> d.t("Clienti", "Customers"); "more" -> d.t("Altro", "More"); "search" -> d.t("Cerca", "Search"); "assistant" -> d.t("Assistente", "Assistant")
    "client" -> if (p[1] == "new") d.t("Nuovo cliente", "New customer") else if (p.size > 2) d.t("Modifica cliente", "Edit customer") else d.t("Scheda cliente", "Customer"); "car" -> if (p[1] == "new") d.t("Nuovo veicolo", "New vehicle") else if (p.size > 2) d.t("Modifica veicolo", "Edit vehicle") else d.t("Scheda veicolo", "Vehicle")
    "book" -> d.t("Appuntamento", "Appointment"); "walkin" -> d.t("Auto arrivata ora", "Car arrived now"); "job", "card" -> d.t("Scheda lavoro", "Job card"); "lines" -> d.t("Manodopera e ricambi", "Labour and parts"); "finish" -> d.t("Lavoro finito", "Job finished"); "quote" -> d.t("Nuovo preventivo", "New quotation"); "docs" -> d.t("Preventivi e documenti", "Quotations and documents"); "doc" -> d.t("Documento", "Document")
    "money" -> d.t("Conti", "Finances"); "expense" -> d.t("Spesa", "Cost"); "unpaid" -> d.t("Da incassare", "Unpaid"); "stock" -> d.t("Magazzino", "Parts"); "part" -> d.t("Ricambio", "Part"); "order" -> d.t("Ordine", "Order"); "ideas" -> d.t("Clienti da seguire", "Customers to follow up"); "draft" -> d.t("Messaggio", "Message"); "templates" -> d.t("Testi dei messaggi", "Message texts"); "dues" -> d.t("Scadenze", "Due dates")
    "settings" -> d.t("La mia officina", "My workshop"); "backup" -> "Backup"; "demo" -> d.t("Officina demo", "Demo workshop"); "slides" -> d.t("Presentazione", "Presentation"); "waiting" -> d.t("Lista d'attesa", "Waiting list"); "about" -> d.t("Informazioni", "About"); else -> "Officina" } }

@Composable
private fun Page(d: Desk, p: List<String>) { val id = p.getOrElse(1) { "" }; val more = p.getOrElse(2) { "" }; val g = d.garage
    // Something that was deleted meanwhile leads back instead of to an error.
    fun <T> there(list: List<T>, test: (T) -> Boolean) = id == "new" || list.any(test)
    val exists = when (p[0]) { "client" -> there(g.clients) { it.id == id }; "car" -> there(g.cars) { it.id == id }; "job", "lines", "finish", "card" -> there(g.jobs) { it.id == id }; "book" -> there(g.jobs) { it.id == id }; "doc" -> there(g.docs) { it.id == id }; "part" -> there(g.parts) { it.id == id }; "order" -> there(g.orders) { it.id == id }; "expense" -> there(g.expenses) { it.id == id }; else -> true }
    if (!exists) { LaunchedEffect(p) { d.back() }; return }
    when (p[0]) {
        "home" -> HomePage(d); "calendar" -> CalendarPage(d); "board" -> BoardPage(d); "clients" -> ClientsPage(d); "more" -> MorePage(d); "search" -> SearchPage(d); "assistant" -> AssistantPage(d, id)
        "client" -> if (id == "new") ClientForm(d, null) else if (more == "edit") ClientForm(d, g.client(id)) else ClientPage(d, g.client(id)); "car" -> if (id == "new") CarForm(d, null, more) else if (more == "edit") CarForm(d, g.car(id), "") else CarPage(d, g.car(id))
        "book" -> BookForm(d, g.jobs.firstOrNull { it.id == id }, more, p.getOrElse(3) { "" }, p.getOrElse(4) { "" }); "walkin" -> WalkInForm(d, more); "job" -> JobPage(d, g.job(id)); "card" -> CardPage(d, g.job(id)); "lines" -> LinesForm(d, g.job(id)); "finish" -> FinishForm(d, g.job(id)); "quote" -> QuoteForm(d, more, p.getOrElse(3) { "" }, p.getOrElse(4) { "" })
        "docs" -> DocsPage(d); "doc" -> DocPage(d, g.doc(id)); "money" -> MoneyPage(d); "expense" -> ExpenseForm(d, g.expenses.firstOrNull { it.id == id }); "unpaid" -> UnpaidPage(d); "stock" -> StockPage(d); "part" -> PartPage(d, g.parts.firstOrNull { it.id == id }, more); "order" -> OrderPage(d, g.orders.firstOrNull { it.id == id })
        "ideas" -> IdeasPage(d); "draft" -> DraftPage(d, p); "templates" -> TemplatesPage(d); "dues" -> DuesPage(d, id); "settings" -> SettingsPage(d); "backup" -> BackupPage(d); "demo" -> DemoPage(d); "slides" -> SlidesPage(d); "waiting" -> WaitingPage(d); "about" -> AboutPage(d)
        else -> HomePage(d)
    }
}

/** A scrolling page with the usual margins and room for the round button. */
@Composable
fun Sheet(content: LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
