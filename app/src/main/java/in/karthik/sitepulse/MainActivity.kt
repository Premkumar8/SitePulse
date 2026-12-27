package `in`.karthik.sitepulse

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import `in`.karthik.sitepulse.data.CheckResult
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.CheckRunner
import `in`.karthik.sitepulse.data.DoctorReport
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.work.CheckScheduler
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.VaultEntry
import `in`.karthik.sitepulse.data.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Navy = Color(0xFF11283E)
private val Mint = Color(0xFF7AF1D1)
private val Emerald = Color(0xFF00A67E)
private val Red = Color(0xFFD9473F)
private val Amber = Color(0xFFE08A1E)

class MainActivity : FragmentActivity() {
    private val store by lazy { SiteStore(this) }
    private val runner = CheckRunner()
    private val vault by lazy { VaultStore(this) }
    private val settingsPrefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    private fun vaultLockMode(): String = settingsPrefs.getString("vault_lock", "off") ?: "off"

    private fun setVaultLockMode(mode: String) {
        settingsPrefs.edit().putString("vault_lock", mode).apply()
    }

    /** Runs onSuccess straight away when the lock is off, otherwise asks for fingerprint or phone PIN. */
    private fun unlockVault(onSuccess: () -> Unit, onError: (String) -> Unit) {
        val mode = vaultLockMode()
        if (mode == "off") {
            onSuccess()
            return
        }
        val authenticators = if (mode == "pin") {
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onError(if (mode == "pin") "Set a screen lock PIN on this phone first." else "Add a fingerprint on this phone first.")
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
            },
        )
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock login vault")
            .setAllowedAuthenticators(authenticators)
        if (mode != "pin") builder.setNegativeButtonText("Cancel")
        prompt.authenticate(builder.build())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CheckScheduler.schedule(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Navy, surface = Color(0xFF1A3450))) {
                SitePulseApp()
            }
        }
    }

    @Composable
    private fun SitePulseApp() {
        var tab by remember { mutableIntStateOf(0) }
        var sites by remember { mutableStateOf(store.sites()) }
        var results by remember { mutableStateOf(sites.associate { it.url to store.latest(it.url) }) }
        var checking by remember { mutableStateOf(false) }

        fun runChecks() {
            if (checking) return
            checking = true
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { sites.forEach { runner.run(store, it) } }
                results = sites.associate { it.url to store.latest(it.url) }
                checking = false
            }
        }

        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF0E2236)) {
                    listOf(
                        "Dashboard" to Icons.Filled.Dashboard,
                        "Websites" to Icons.Filled.Language,
                        "Cloud" to Icons.Filled.Cloud,
                        "AI Agent" to Icons.Filled.AutoAwesome,
                        "Settings" to Icons.Filled.Settings,
                    ).forEachIndexed { index, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    0 -> DashboardScreen(sites, results, checking, ::runChecks, onOpen = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) })
                    1 -> WebsitesScreen(
                        sites = sites,
                        results = results,
                        onAdd = { site ->
                            store.saveSites(sites + site)
                            sites = store.sites()
                            results = sites.associate { it.url to store.latest(it.url) }
                        },
                        onRemove = { site ->
                            store.saveSites(sites.filter { it.url != site.url })
                            sites = store.sites()
                            results = sites.associate { it.url to store.latest(it.url) }
                        },
                        onCheck = { site ->
                            lifecycleScope.launch {
                                withContext(Dispatchers.IO) { runner.run(store, site) }
                                results = sites.associate { it.url to store.latest(it.url) }
                            }
                        },
                        onOpen = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                    )
                    2 -> NotConnectedScreen("Cloud", "Oracle Cloud and Vercel details appear here once their accounts are connected.")
                    3 -> NotConnectedScreen("AI Agent", "The AI assistant needs an AI provider. Connect one to start asking questions.")
                    else -> SettingsScreen(
                        onOpenGithub = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun DashboardScreen(
        sites: List<Site>,
        results: Map<String, CheckResult?>,
        checking: Boolean,
        onCheck: () -> Unit,
        onOpen: (String) -> Unit,
    ) {
        val pageCount = sites.size + 1
        val pagerState = rememberPagerState(pageCount = { pageCount })
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
                if (page == 0) {
                    SnapshotPage(sites, results, checking, onCheck)
                } else {
                    val site = sites[page - 1]
                    SiteStatusPage(site, results[site.url], onOpen)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pageCount) { i ->
                    val active = pagerState.currentPage == i
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (active) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) Mint else Color(0xFF3F5A73))
                    )
                }
            }
        }
    }

    @Composable
    private fun SnapshotPage(
        sites: List<Site>,
        results: Map<String, CheckResult?>,
        checking: Boolean,
        onCheck: () -> Unit,
    ) {
        val seen = results.values.filterNotNull()
        val down = seen.count { !it.ok }
        val up = seen.count { it.ok }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("Site Pulse", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text(
                                when {
                                    seen.isEmpty() -> "No results yet"
                                    down > 0 -> "$down site${if (down == 1) "" else "s"} need attention"
                                    else -> "All checks passed"
                                },
                                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("$up passed  ·  $down failed  ·  ${sites.size} sites", color = Color(0xFFB0C4D6), fontSize = 13.sp)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = onCheck, enabled = !checking) {
                                Text(if (checking) "Checking…" else "Check all now")
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("All sites", fontSize = 13.sp, color = Color(0xFF9FB3C6))
                }
            }
            items(sites, key = { it.url }) { site ->
                val r = results[site.url]
                val color = statusColor(r)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                        Text(site.name, fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 15.sp, maxLines = 2)
                        Text(
                            when {
                                r == null -> "Not checked yet"
                                r.ok -> "Up · ${r.responseMs} ms"
                                else -> "Down · ${r.message}"
                            },
                            color = color, fontSize = 12.sp, maxLines = 2,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun VaultCard(siteUrl: String) {
        var tick by remember { mutableIntStateOf(0) }
        val entry = remember(siteUrl, tick) { runCatching { vault.get(siteUrl) }.getOrNull() }
        var editing by remember { mutableStateOf(false) }
        var revealed by remember { mutableStateOf(false) }
        var vaultError by remember { mutableStateOf<String?>(null) }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Login vault", fontSize = 13.sp, color = Color(0xFF9FB3C6))
                if (entry == null) {
                    Text("No login saved for this site.", color = Color(0xFFB0C4D6), fontSize = 13.sp)
                    OutlinedButton(onClick = { editing = true }) { Text("Add login") }
                } else {
                    Text("Username: ${entry.username}", color = Color.White, fontSize = 14.sp)
                    Text("Password: " + if (revealed) entry.password else "••••••••", color = Color.White, fontSize = 14.sp)
                    if (entry.note.isNotBlank()) Text(entry.note, color = Color(0xFFB0C4D6), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            if (revealed) revealed = false
                            else unlockVault({ revealed = true; vaultError = null }, { vaultError = it })
                        }) { Text(if (revealed) "Hide" else "Reveal") }
                        OutlinedButton(onClick = {
                            unlockVault({ editing = true; vaultError = null }, { vaultError = it })
                        }) { Text("Edit") }
                        TextButton(onClick = { vault.delete(siteUrl); revealed = false; tick++ }) { Text("Delete", color = Red) }
                    }
                    vaultError?.let { Text(it, color = Red, fontSize = 12.sp) }
                }
            }
        }
        if (editing) VaultEditDialog(
            initial = entry,
            onDismiss = { editing = false },
            onSave = { e -> vault.save(siteUrl, e); editing = false; revealed = false; tick++ },
        )
    }

    @Composable
    private fun VaultEditDialog(initial: VaultEntry?, onDismiss: () -> Unit, onSave: (VaultEntry) -> Unit) {
        var username by remember { mutableStateOf(initial?.username ?: "") }
        var password by remember { mutableStateOf(initial?.password ?: "") }
        var note by remember { mutableStateOf(initial?.note ?: "") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Login for this site") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username or email") }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (username.isNotBlank() && password.isNotBlank()) onSave(VaultEntry(username.trim(), password, note.trim()))
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }

    @Composable
    private fun SiteStatusPage(site: Site, result: CheckResult?, onOpen: (String) -> Unit) {
        val history = remember(site.url, result) { store.history(site.url) }
        val doctor = remember(site.url, result) { store.latestDoctorReport(site.url) }
        val color = statusColor(result)
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(site.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(site.url, fontSize = 12.sp, color = Color(0xFF9FB3C6))
            doctor?.let { DoctorCard(it) }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when {
                                result == null -> "Not checked yet"
                                result.ok -> "Online"
                                else -> "Offline"
                            },
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color,
                        )
                    }
                    Text(
                        when {
                            result == null -> "Press Check on the Websites screen to start."
                            result.ok -> "HTTP ${result.httpCode ?: "200"} · ${result.responseMs} ms"
                            else -> result.message
                        },
                        color = Color(0xFFB0C4D6), fontSize = 13.sp,
                    )
                    result?.let {
                        Text("Last checked " + java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.ENGLISH).format(java.util.Date(it.checkedAt)), color = Color(0xFF9FB3C6), fontSize = 12.sp)
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Last ${history.size} checks", fontSize = 13.sp, color = Color(0xFF9FB3C6))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        history.forEach { h ->
                            Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(h)))
                        }
                        if (history.isEmpty()) Text("No history yet", color = Color(0xFF9FB3C6), fontSize = 13.sp)
                    }
                }
            }
            VaultCard(site.url)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpen(site.url) }) { Text("Open site") }
                site.workflowUrl?.let { wf ->
                    OutlinedButton(onClick = { onOpen(wf) }) { Text("Run on GitHub") }
                }
            }
        }
    }

    private fun statusColor(r: CheckResult?): Color = when {
        r == null -> Color(0xFF7D93A8)
        r.ok -> Emerald
        else -> Red
    }

    @Composable
    private fun StatusRow(name: String, url: String, result: CheckResult?) {
        val color = when {
            result == null -> Color(0xFF7D93A8)
            result.ok -> Emerald
            else -> Red
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).then(Modifier)) {
                    Surface(color = color, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxSize()) {}
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(url, fontSize = 12.sp, color = Color(0xFF9FB3C6))
                }
                Text(
                    when {
                        result == null -> "Pending"
                        result.ok -> "${result.responseMs} ms"
                        else -> result.message
                    },
                    color = color, fontSize = 13.sp,
                )
            }
        }
    }

    @Composable
    private fun WebsitesScreen(
        sites: List<Site>,
        results: Map<String, CheckResult?>,
        onAdd: (Site) -> Unit,
        onRemove: (Site) -> Unit,
        onCheck: (Site) -> Unit,
        onOpen: (String) -> Unit,
    ) {
        var adding by remember { mutableStateOf(false) }
        var selected by remember { mutableStateOf<Site?>(null) }

        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Websites", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                    Button(onClick = { adding = true }) { Text("Add site") }
                }
            }
            items(sites, key = { it.url }) { site ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().clickable { selected = site },
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(site.name, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text(site.url, fontSize = 12.sp, color = Color(0xFF9FB3C6))
                        val last = results[site.url]
                        if (last != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (last.ok) "Passed · ${last.responseMs} ms" else "Failed · ${last.message}",
                                color = if (last.ok) Emerald else Red, fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        if (adding) AddSiteDialog(
            onDismiss = { adding = false },
            onAdd = { site -> onAdd(site); adding = false },
        )

        selected?.let { site ->
            AlertDialog(
                onDismissRequest = { selected = null },
                title = { Text(site.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(site.url, fontSize = 13.sp)
                        val history = remember(site.url, results[site.url]) { store.history(site.url) }
                        Text("Last ${history.size} checks: " + history.joinToString("") { if (it.ok) "●" else "○" }, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onCheck(site); selected = null }) { Text("Check now") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { onOpen(site.url) }) { Text("Open") }
                        site.workflowUrl?.let { wf ->
                            TextButton(onClick = { onOpen(wf) }) { Text("Run on GitHub") }
                        }
                        TextButton(onClick = { onRemove(site); selected = null }) { Text("Remove", color = Red) }
                    }
                },
            )
        }
    }

    @Composable
    private fun AddSiteDialog(onDismiss: () -> Unit, onAdd: (Site) -> Unit) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Add website") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS address") }, singleLine = true)
                    error?.let { Text(it, color = Red, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = url.trim()
                    if (!clean.startsWith("https://") || clean.length <= "https://".length) {
                        error = "Enter a valid https:// address"
                    } else {
                        onAdd(Site(url = clean, name = name.ifBlank { clean.removePrefix("https://") }))
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }

    @Composable
    private fun NotConnectedScreen(title: String, message: String) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Not connected", fontWeight = FontWeight.SemiBold, color = Amber)
                    Text(message, color = Color(0xFFB0C4D6))
                    Button(onClick = {}, enabled = false) { Text("Set up (coming in a later phase)") }
                }
            }
        }
    }

    @Composable
    private fun SettingsScreen(onOpenGithub: (String) -> Unit) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            var lockMode by remember { mutableStateOf(vaultLockMode()) }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Login vault lock", fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Ask before showing or editing a saved password.", color = Color(0xFFB0C4D6), fontSize = 13.sp)
                    listOf("off" to "Off", "fingerprint" to "Fingerprint", "pin" to "Phone PIN").forEach { (value, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                setVaultLockMode(value)
                                lockMode = value
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = lockMode == value, onClick = {
                                setVaultLockMode(value)
                                lockMode = value
                            })
                            Text(label, color = Color.White)
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GitHub workflows", fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Open the Actions pages for the AM, LeadAI and Eagle workflows.", color = Color(0xFFB0C4D6))
                    TextButton(onClick = { onOpenGithub("https://github.com/eaglegroupit-lgtm/AM/actions") }) { Text("AM workflows") }
                    TextButton(onClick = { onOpenGithub("https://github.com/Premkumar8/LeadAI/actions") }) { Text("LeadAI workflows") }
                    TextButton(onClick = { onOpenGithub("https://github.com/Premkumar8/Eagle/actions") }) { Text("Eagle workflows") }
                }
            }
        }
    }

    @Composable
    private fun DoctorCard(report: DoctorReport) {
        val accent = when (report.state) {
            HealthState.HEALTHY -> Color(0xFF34D399)
            HealthState.SLOW, HealthState.AUTH_REQUIRED -> Color(0xFFFBBF24)
            HealthState.DEGRADED, HealthState.DOWN -> Color(0xFFF87171)
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A3450)), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Website Doctor", fontSize = 13.sp, color = Color(0xFF9FB3C6))
                Text(report.headline, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = accent)
                report.findings.forEach { f ->
                    Text(
                        (if (f.healthy) "✓ " else "✗ ") + f.component + " — " + f.detail,
                        fontSize = 13.sp,
                        color = if (f.healthy) Color(0xFFB0C4D6) else Color(0xFFFCA5A5),
                    )
                }
            }
        }
    }
}
