package `in`.karthik.sitepulse

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import `in`.karthik.sitepulse.data.Agent
import `in`.karthik.sitepulse.data.AgentRun
import `in`.karthik.sitepulse.data.AgentStore
import `in`.karthik.sitepulse.data.AlertStore
import `in`.karthik.sitepulse.data.AppLanguage
import `in`.karthik.sitepulse.data.BackendClient
import `in`.karthik.sitepulse.data.BackendStore
import `in`.karthik.sitepulse.data.CheckRunner
import `in`.karthik.sitepulse.data.DoctorReport
import `in`.karthik.sitepulse.data.HealthState
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.BusinessHealth
import `in`.karthik.sitepulse.data.DomainNames
import `in`.karthik.sitepulse.data.RenewalStore
import `in`.karthik.sitepulse.data.SpeedStore
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.Site
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.data.VaultEntry
import `in`.karthik.sitepulse.data.VaultStore
import `in`.karthik.sitepulse.data.Wake
import `in`.karthik.sitepulse.ui.*
import `in`.karthik.sitepulse.work.AlertAlarm
import `in`.karthik.sitepulse.work.AlertPoller
import `in`.karthik.sitepulse.work.BriefingWorker
import `in`.karthik.sitepulse.work.CheckScheduler
import `in`.karthik.sitepulse.work.DemoRecording
import `in`.karthik.sitepulse.work.LiveWatchService
import `in`.karthik.sitepulse.work.Notifier
import `in`.karthik.sitepulse.work.Push
import `in`.karthik.sitepulse.work.StatusWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Navy get() = Palette.Navy
private val Mint get() = Palette.Mint
private val Red get() = Palette.Coral
private val Amber get() = Palette.Amber

class MainActivity : FragmentActivity() {
    private val store by lazy { SiteStore(this) }
    private val runner = CheckRunner()
    private val vault by lazy { VaultStore(this) }
    private val backend by lazy { BackendStore(this) }
    private val alerts by lazy { AlertStore(PrefsKeyValueStore(this, "alerts")) }
    private val agents by lazy { AgentStore(PrefsKeyValueStore(this, "agents")) }
    private val marketing by lazy { MarketingStore(PrefsKeyValueStore(this, "marketing")) }
    private val sales by lazy { SalesStore(`in`.karthik.sitepulse.work.OfficeVault.sales(this)) }
    private val renewals by lazy { RenewalStore(PrefsKeyValueStore(this, "renewals")) }
    private val speeds by lazy { SpeedStore(PrefsKeyValueStore(this, "speed")) }
    private val chat = mutableStateListOf<ChatLine>()
    private val settingsPrefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    /** Set when a notification opens the app, so the matching incident is shown first. */
    private var requestedIncident by mutableStateOf<String?>(null)
    private var cloudOpen by mutableStateOf(false)
    private var alertsOpen by mutableStateOf(false)
    private var githubOpen by mutableStateOf(false)
    private var dataOpen by mutableStateOf(false)
    private var healthOpen by mutableStateOf(false)
    private var businessAsked by mutableStateOf(false)
    private var demoOpen by mutableStateOf(false)
    private var measuring by mutableStateOf<Site?>(null)
    private var tool by mutableStateOf<String?>(null)
    private var mapSite by mutableStateOf<Site?>(null)
    private var marketingStart by mutableStateOf<String?>(null)
    private var checkingSecurity by mutableStateOf<Site?>(null)
    private var journeySite by mutableStateOf<Site?>(null)
    private var closedAppOpen by mutableStateOf(false)
    private var incidentsOpen by mutableStateOf(false)
    private var themeMode by mutableStateOf(ThemeMode.DARK)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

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
        marketing.upgrade()
        appLanguage = AppLanguage.entries.firstOrNull { it.name == settingsPrefs.getString("language", null) } ?: AppLanguage.ENGLISH
        themeMode = ThemeMode.entries.firstOrNull { it.name == settingsPrefs.getString("theme", null) } ?: ThemeMode.DARK
        store.correctAddress(SiteStore.OLD_LEADAI_URL, SiteStore.LEADAI_URL)
        vault.move(SiteStore.OLD_LEADAI_URL, SiteStore.LEADAI_URL)
        CheckScheduler.schedule(this, store.intervalMinutes)
        BriefingWorker.schedule(this, agents.briefingHour)
        Notifier.createChannels(this)
        AlertAlarm.noticeForceStop(this)
        AlertAlarm.schedule(this)
        LiveWatchService.keep(this)
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(this)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (savedInstanceState == null) follow(intent)
        setContent {
            SitePulseTheme(themeMode) {
                val dark = Palette.dark
                SideEffect {
                    window.statusBarColor = Palette.Navy.toArgb()
                    window.navigationBarColor = Palette.NavyDeep.toArgb()
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                SitePulseApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AlertPoller.appOnScreen = true
        val app = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            if (backend.connection() == null) return@launch
            AlertPoller.poll(app, Wake.OPENED)
            AlertAlarm.schedule(app)
            backend.connection()?.let { Push.register(app, BackendClient(it)) }
        }
    }

    override fun onStop() {
        AlertPoller.appOnScreen = false
        DemoRecording.appLeft()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        requestedIncident = intent.getStringExtra(Notifier.EXTRA_INCIDENT_ID)
        if (intent.getBooleanExtra(Notifier.EXTRA_OPEN_CLOUD, false)) cloudOpen = true
    }

    private fun open(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun SitePulseApp() {
        var tab by remember { mutableIntStateOf(0) }
        var version by remember { mutableIntStateOf(0) }
        val sites = remember(version) { store.sites() }
        val reports = remember(version) { sites.associate { it.url to store.latestDoctorReport(it.url) } }
        val incidents = remember(version) { store.incidents() }
        var checking by remember { mutableStateOf(setOf<String>()) }
        var editing by remember { mutableStateOf<Site?>(null) }
        var inspecting by remember { mutableStateOf<Site?>(null) }
        val pager = rememberPagerState(pageCount = { sites.size + 1 })
        val scope = rememberCoroutineScope()

        fun check(targets: List<Site>) {
            val waiting = targets.filter { it.url !in checking }
            if (waiting.isEmpty()) return
            checking = checking + waiting.map { it.url }
            lifecycleScope.launch {
                val checks = runner.runAll(store, waiting) { done -> Notifier.notifyChange(this@MainActivity, done) }
                val working = checks.count { it.report.state.usable }
                agents.log(AgentRun(Agent.DOCTOR, System.currentTimeMillis(), checks.isNotEmpty(), "$working of ${checks.size} websites work", "You"))
                checking = checking - waiting.map { it.url }.toSet()
                StatusWidget.refresh(this@MainActivity)
                version++
            }
        }

        fun showSite(url: String) {
            val index = sites.indexOfFirst { it.url == url }
            if (index >= 0) {
                tab = 0
                scope.launch { pager.scrollToPage(index + 1) }
            }
        }

        LaunchedEffect(requestedIncident) {
            if (requestedIncident != null) {
                version++
                incidentsOpen = true
            }
        }

        val siteBeingEdited = editing
        val siteBeingInspected = inspecting
        if (cloudOpen) {
            FullScreen(onBack = { cloudOpen = false }) { CloudScreen(store, backend, onClose = { cloudOpen = false }) }
            return
        }
        tool?.let { open ->
            val close = { tool = null }
            val connect = { tool = null; cloudOpen = true }
            FullScreen(onBack = close) {
                when (open) {
                    "quotas" -> QuotaScreen(close)
                    "reports" -> ReportsScreen(close)
                    "time" -> TimeMachineScreen(store, backend, close)
                    "ai" -> AiSettingsScreen(close)
                    "accounts" -> CloudAccountsScreen(backend, connect, close)
                    else -> DeveloperScreen(backend, connect, close)
                }
            }
            return
        }
        mapSite?.let { site ->
            FullScreen(onBack = { mapSite = null }) { DependencyScreen(site, store, backend, reports[site.url]) { mapSite = null } }
            return
        }
        checkingSecurity?.let { site ->
            FullScreen(onBack = { checkingSecurity = null }) { SecurityScreen(site) { checkingSecurity = null } }
            return
        }
        journeySite?.let { site ->
            FullScreen(onBack = { journeySite = null }) { JourneyScreen(site) { journeySite = null } }
            return
        }
        if (closedAppOpen) {
            FullScreen(onBack = { closedAppOpen = false }) {
                ClosedAppScreen(backend, alerts, onConnect = { closedAppOpen = false; cloudOpen = true }, onClose = { closedAppOpen = false })
            }
            return
        }
        if (dataOpen) {
            FullScreen(onBack = { dataOpen = false }) {
                DataScreen(onClose = { dataOpen = false }, onRestored = {
                    dataOpen = false
                    chat.clear()
                    CheckScheduler.schedule(this, store.intervalMinutes)
                    BriefingWorker.schedule(this, agents.briefingHour, changed = true)
                    StatusWidget.refresh(this)
                    recreate()
                })
            }
            return
        }
        if (demoOpen) {
            FullScreen(onBack = { demoOpen = false }) { DemoScreen(onClose = { demoOpen = false }) }
            return
        }
        if (healthOpen) {
            FullScreen(onBack = { healthOpen = false }) {
                val areas = remember(version) {
                    val domains = sites.mapNotNull { DomainNames.registered(it.url) }.distinct().mapNotNull { d -> renewals.record(d)?.expiresAt?.let { d to it } }.toMap()
                    BusinessHealth.areas(store, sales, marketing, domains, PrefsKeyValueStore(this, "backup_info").get("last")?.toLongOrNull(), System.currentTimeMillis())
                }
                BusinessScreen(areas, onClose = { healthOpen = false })
            }
            return
        }
        measuring?.let { site ->
            FullScreen(onBack = { measuring = null }) { SpeedScreen(site, speeds, onClose = { measuring = null }) }
            return
        }
        if (incidentsOpen) {
            val close = { incidentsOpen = false; requestedIncident = null }
            FullScreen(onBack = close) { IncidentsScreen(incidents, requestedIncident, store, onOpenSite = { close(); showSite(it) }) }
            return
        }
        if (githubOpen) {
            FullScreen(onBack = { githubOpen = false }) { GitHubScreen(agents, onOpenUrl = ::open, onClose = { githubOpen = false }) }
            return
        }
        if (alertsOpen) {
            FullScreen(onBack = { alertsOpen = false }) {
                NotificationsScreen(
                    alerts, sites,
                    onOpen = { alert ->
                        alertsOpen = false
                        when {
                            alert.incidentId != null -> { requestedIncident = alert.incidentId; incidentsOpen = true }
                            alert.siteUrl != null -> showSite(alert.siteUrl)
                            alert.source == "Backend" -> cloudOpen = true
                        }
                    },
                    onClose = { alertsOpen = false },
                )
            }
            return
        }
        if (siteBeingEdited != null) {
            FullScreen(onBack = { editing = null }) {
                ProfileEditor(
                    profile = store.profile(siteBeingEdited),
                    onSave = {
                        store.saveProfile(siteBeingEdited, it)
                        editing = null
                        version++
                        check(listOf(siteBeingEdited))
                    },
                    onCancel = { editing = null },
                )
            }
            return
        }
        if (siteBeingInspected != null) {
            FullScreen(onBack = { inspecting = null }) {
                VisualScreen(siteBeingInspected, store, backend, onClose = { inspecting = null }, onConnect = { cloudOpen = true })
            }
            return
        }

        BackHandler(enabled = tab != 0 || pager.currentPage != 0) {
            tab = 0
            scope.launch { pager.scrollToPage(0) }
        }

        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Palette.NavyDeep) {
                    listOf(
                        "Home" to Icons.Filled.Dashboard,
                        "Websites" to Icons.Filled.Language,
                        "AI Agents" to Icons.Filled.AutoAwesome,
                        "Marketing" to Icons.Filled.Campaign,
                        "More" to Icons.Filled.Settings,
                    ).forEachIndexed { index, (label, icon) ->
                        val open = incidents.count { it.active }
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = {
                                BadgedBox(badge = { if (index == 0 && open > 0) Badge { Text("$open") } }) {
                                    Icon(icon, contentDescription = null)
                                }
                            },
                            label = {
                                // Five labels share the width, so they grow only a little with the text size of the phone.
                                val scale = LocalDensity.current.fontScale
                                Text(tr(label), fontSize = (11f * minOf(scale, 1.15f) / scale).sp, maxLines = 1, softWrap = false)
                            },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                LaunchedEffect(businessAsked) { if (businessAsked) { tab = 3; businessAsked = false } }
                when (tab) {
                    0 -> HomeScreen(pager, sites, reports, checking, onCheck = ::check, onShow = ::showSite, onEdit = { editing = it }, onInspect = { inspecting = it }, onChanged = { version++ })
                    1 -> WebsitesScreen(
                        sites = sites,
                        reports = reports,
                        onAdd = { site ->
                            store.saveSites(sites + site)
                            version++
                        },
                        onRemove = { site ->
                            store.saveSites(sites.filter { it.url != site.url })
                            version++
                        },
                        onShow = ::showSite,
                    )
                    2 -> AgentsScreen(store, agents, backend, chat, onShowSite = ::showSite, onOpen = { marketingStart = it; tab = 3 }, onChanged = { version++ })
                    3 -> MarketingScreen(marketing, sales, store, backend, marketingStart, onStarted = { marketingStart = null }, onConnect = { cloudOpen = true })
                    else -> SettingsScreen(onOpenGithub = ::open)
                }
            }
        }
    }

    @Composable
    private fun FullScreen(onBack: () -> Unit, content: @Composable () -> Unit) {
        BackHandler(onBack = onBack)
        Surface(color = Navy, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.safeDrawingPadding()) { content() }
        }
    }

    private fun shownState(report: DoctorReport?): HealthState =
        report?.displayState(System.currentTimeMillis(), store.intervalMinutes) ?: HealthState.UNKNOWN

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun HomeScreen(
        pager: PagerState,
        sites: List<Site>,
        reports: Map<String, DoctorReport?>,
        checking: Set<String>,
        onCheck: (List<Site>) -> Unit,
        onShow: (String) -> Unit,
        onEdit: (Site) -> Unit,
        onInspect: (Site) -> Unit,
        onChanged: () -> Unit,
    ) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                val site = sites.getOrNull(page - 1)
                if (site == null) {
                    SnapshotPage(sites, reports, checking, onCheck = { onCheck(sites) }, onShow = onShow)
                } else {
                    SitePage(site, reports[site.url], site.url in checking, onCheck = { onCheck(listOf(site)) }, onEdit = { onEdit(site) }, onInspect = { onInspect(site) }, onChanged = onChanged)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clearAndSetSemantics { contentDescription = "Page ${pager.currentPage + 1} of ${sites.size + 1}. Swipe for the next website" },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(sites.size + 1) { i ->
                    val active = pager.currentPage == i
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (active) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) Mint else Palette.Faint)
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SnapshotPage(
        sites: List<Site>,
        reports: Map<String, DoctorReport?>,
        checking: Set<String>,
        onCheck: () -> Unit,
        onShow: (String) -> Unit,
    ) {
        val states = sites.map { shownState(reports[it.url]) }
        val failing = states.count { it.measurable && !it.usable }
        val working = states.count { it.measurable && it.usable }
        val notMeasured = states.size - failing - working
        PullToRefreshBox(isRefreshing = checking.isNotEmpty(), onRefresh = onCheck, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScreenTitle("Site Pulse", Modifier.weight(1f))
                        val unread = alerts.unread()
                        IconButton(onClick = { alertsOpen = true }) {
                            BadgedBox(badge = { if (unread > 0) Badge { Text("$unread") } }) {
                                Icon(Icons.Filled.Notifications, contentDescription = "Notifications", tint = Palette.Strong)
                            }
                        }
                    }
                    Panel {
                        Text(
                            when {
                                failing > 0 -> "$failing site${if (failing == 1) " needs" else "s need"} attention"
                                working == 0 -> "No current results"
                                notMeasured > 0 -> "$working working, $notMeasured not measured"
                                else -> "All sites are working"
                            }.let(::tr),
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.Strong,
                        )
                        Caption("$working working, $failing failing, $notMeasured not measured")
                        Button(onClick = onCheck, enabled = checking.isEmpty()) {
                            Text(if (checking.isEmpty()) tr("Check everything") else "Checking ${checking.size}…")
                        }
                    }
                    val open = store.incidents().count { it.active }
                    Panel(onClick = { incidentsOpen = true }) {
                        BodyText(if (open == 0) "Incidents: none open" else "Incidents: $open open", if (open == 0) Palette.Body else Palette.Coral)
                    }
                    Panel(onClick = { marketingStart = "office:home"; businessAsked = true }) { BodyText("My business") }
                    Panel(onClick = { startActivity(Intent(this@MainActivity, `in`.karthik.sitepulse.officina.ui.OfficinaActivity::class.java)) }) { BodyText("Officina") }
                    Panel(onClick = { healthOpen = true }) { BodyText("Business health") }
                    Caption("All sites")
                }
            }
            items(sites, key = { it.url }) { site ->
                val report = reports[site.url]
                val state = shownState(report)
                Panel(onClick = { onShow(site.url) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(stateColor(state))
                        Spacer(Modifier.weight(1f))
                        report?.score?.let { Caption("$it") }
                    }
                    Text(site.name, fontWeight = FontWeight.SemiBold, color = Palette.Strong, fontSize = 15.sp, maxLines = 2)
                    Text(
                        when {
                            site.url in checking -> "Checking…"
                            state == HealthState.HEALTHY && report != null -> "Healthy, ${report.responseMs} ms"
                            state == HealthState.DEGRADED || state == HealthState.DOWN -> report?.headline?.substringAfter(" — ") ?: state.label
                            else -> state.label
                        },
                        color = stateColor(state), fontSize = 12.sp, maxLines = 2,
                    )
                }
            }
        }
        }
    }

    @Composable
    private fun SitePage(
        site: Site,
        report: DoctorReport?,
        checking: Boolean,
        onCheck: () -> Unit,
        onEdit: () -> Unit,
        onInspect: () -> Unit,
        onChanged: () -> Unit,
    ) {
        val history = remember(site.url, report) { store.history(site.url) }
        val uptime = remember(site.url, report) { store.uptime(site.url) }
        val now = System.currentTimeMillis()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScreenTitle(site.name)
            Caption(site.url)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCheck, enabled = !checking) { Text(tr(if (checking) "Checking…" else "Check now")) }
                OutlinedButton(onClick = onInspect) { Text(tr("Visual inspection")) }
            }
            if (report == null) Panel { BodyText("Not checked yet.") } else DoctorPanel(report, shownState(report))
            report?.diagnosis?.let { diagnosis ->
                Panel {
                    PanelTitle("Diagnosis")
                    DiagnosisLines(diagnosis)
                }
            }
            UptimePanel(uptime, now)
            Panel(onClick = { measuring = site }) {
                PanelTitle("Page speed")
                Caption(speeds.history(site.url).lastOrNull()?.let { "Loaded after ${it.loadMs / 1000.0} s on ${formatTime(it.at)}" } ?: "Not measured yet")
            }
            Panel(onClick = { mapSite = site }) {
                PanelTitle("Dependency map")
                Caption("Everything this website needs, and what is broken.")
            }
            Panel(onClick = { checkingSecurity = site }) {
                PanelTitle("Security check")
                Caption("Encryption, safety settings, and secrets published by mistake.")
            }
            Panel(onClick = { journeySite = site }) {
                PanelTitle("Visitor tests")
                Caption("Checks that a visitor can reach what they came for.")
            }
            DomainPanel(site.url, renewals)
            Panel {
                Caption(if (history.isEmpty()) "No check history yet" else "Last ${history.size} checks")
                val spoken = "${history.count { it.ok }} of ${history.size} checks passed"
                Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    history.forEach { h ->
                        Box(Modifier.size(9.dp).clip(CircleShape).background(if (h.ok) Palette.Emerald else Red))
                    }
                }
                if (history.size > 1) BarChart(history.map { Bar(formatTime(it.checkedAt), it.responseMs, "${it.responseMs} ms, ${if (it.ok) "worked" else it.message}", if (it.ok) null else Red) }, "Response times. $spoken")
            }
            MaintenancePanel(site, now, onChanged)
            VaultCard(site.url)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open(site.url) }) { Text(tr("Open site")) }
                OutlinedButton(onClick = onEdit) { Text(tr("Edit checks")) }
            }
            site.workflowUrl?.let { wf -> OutlinedButton(onClick = { open(wf) }) { Text(tr("Run on GitHub")) } }
        }
    }

    @Composable
    private fun MaintenancePanel(site: Site, now: Long, onChanged: () -> Unit) {
        val profile = store.profile(site)
        fun set(until: Long) {
            store.saveProfile(site, store.profile(site).copy(maintenanceUntil = until))
            onChanged()
        }
        Panel {
            PanelTitle("Maintenance")
            if (profile.inMaintenance(now)) {
                BodyText("No new incidents or alerts until ${formatTime(profile.maintenanceUntil)}.", Amber)
                OutlinedButton(onClick = { set(0) }) { Text(tr("End maintenance")) }
            } else {
                Caption("Pause alerts while you work on this site.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 4, 24).forEach { hours ->
                        OutlinedButton(onClick = { set(System.currentTimeMillis() + hours * 3_600_000L) }) { Text("$hours h") }
                    }
                }
            }
        }
    }

    @Composable
    private fun WebsitesScreen(
        sites: List<Site>,
        reports: Map<String, DoctorReport?>,
        onAdd: (Site) -> Unit,
        onRemove: (Site) -> Unit,
        onShow: (String) -> Unit,
    ) {
        var adding by remember { mutableStateOf(false) }
        var removing by remember { mutableStateOf<Site?>(null) }

        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle("Websites", Modifier.weight(1f))
                    Button(onClick = { adding = true }) { Text(tr("Add site")) }
                }
            }
            items(sites, key = { it.url }) { site ->
                val state = shownState(reports[site.url])
                Panel(onClick = { onShow(site.url) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(site.name, fontWeight = FontWeight.SemiBold, color = Palette.Strong)
                            Caption(site.url)
                            Text(state.label, color = stateColor(state), fontSize = 13.sp)
                        }
                        IconButton(onClick = { removing = site }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove ${site.name}", tint = Palette.Muted)
                        }
                    }
                }
            }
        }

        if (adding) AddSiteDialog(
            existing = sites.map { it.url }.toSet(),
            onDismiss = { adding = false },
            onAdd = { site -> onAdd(site); adding = false },
        )

        removing?.let { site ->
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text("Remove ${site.name}?") },
                text = { Text(tr("Site Pulse stops checking it. The website itself is not affected.")) },
                confirmButton = { TextButton(onClick = { onRemove(site); removing = null }) { Text(tr("Remove"), color = Red) } },
                dismissButton = { TextButton(onClick = { removing = null }) { Text(tr("Cancel")) } },
            )
        }
    }

    @Composable
    private fun AddSiteDialog(existing: Set<String>, onDismiss: () -> Unit, onAdd: (Site) -> Unit) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("Add website")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("Name")) }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(tr("HTTPS address")) }, singleLine = true)
                    error?.let { Text(it, color = Red, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = url.trim()
                    if (!clean.startsWith("https://") || clean.length <= "https://".length) {
                        error = "Enter a valid https:// address"
                    } else if (clean in existing) {
                        error = "This address is already on the list"
                    } else {
                        onAdd(Site(url = clean, name = name.ifBlank { clean.removePrefix("https://") }))
                    }
                }) { Text(tr("Add")) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
        )
    }

    @Composable
    private fun VaultCard(siteUrl: String) {
        var tick by remember { mutableIntStateOf(0) }
        val entry = remember(siteUrl, tick) { runCatching { vault.get(siteUrl) }.getOrNull() }
        var editing by remember { mutableStateOf(false) }
        var revealed by remember { mutableStateOf(false) }
        var vaultError by remember { mutableStateOf<String?>(null) }
        Card(colors = CardDefaults.cardColors(containerColor = Palette.Panel), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Login vault"), fontSize = 13.sp, color = Palette.Muted)
                if (entry == null) {
                    Text(tr("No login saved for this site."), color = Palette.Body, fontSize = 13.sp)
                    OutlinedButton(onClick = { editing = true }) { Text(tr("Add login")) }
                } else {
                    Text("Username: ${entry.username}", color = Palette.Strong, fontSize = 14.sp)
                    Text("Password: " + if (revealed) entry.password else "••••••••", color = Palette.Strong, fontSize = 14.sp)
                    if (entry.note.isNotBlank()) Text(entry.note, color = Palette.Body, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            if (revealed) revealed = false
                            else unlockVault({ revealed = true; vaultError = null }, { vaultError = it })
                        }) { Text(tr(if (revealed) "Hide" else "Reveal")) }
                        OutlinedButton(onClick = {
                            unlockVault({ editing = true; vaultError = null }, { vaultError = it })
                        }) { Text(tr("Edit")) }
                        TextButton(onClick = { vault.delete(siteUrl); revealed = false; tick++ }) { Text(tr("Delete"), color = Red) }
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
            title = { Text(tr("Login for this site")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(tr("Username or email")) }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text(tr("Password")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(tr("Note (optional)")) })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (username.isNotBlank() && password.isNotBlank()) onSave(VaultEntry(username.trim(), password, note.trim()))
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
        )
    }

    @Composable
    private fun SettingsScreen(onOpenGithub: (String) -> Unit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenTitle("More")
            Panel(onClick = { cloudOpen = true }) {
                PanelTitle("Cloud backend")
                Caption("Monitoring while this phone is off, visual inspections, recovery approvals and the emergency stop.")
            }
            Panel(onClick = { alertsOpen = true }) {
                PanelTitle("Notifications")
                Caption("Alert history, quiet hours and settings per website.")
            }
            Panel(onClick = { closedAppOpen = true }) {
                PanelTitle("Alerts with the app closed")
                Caption("Test them, and see whether Android delays them.")
            }
            listOf(
                Triple("reports", "Reports", "Your briefings, to read again or share as PDF."),
                Triple("time", "Time machine", "What worked at an earlier moment?"),
                Triple("accounts", "Cloud accounts", "Vercel, Supabase and GitHub, and checks after each update."),
                Triple("developer", "AI developer", "Suggests code changes that you approve."),
                Triple("quotas", "Free plan limits", "Warns before a free service stops."),
                Triple("ai", "AI provider", "Optional, with your own account."),
            ).forEach { (id, title, text) -> Panel(onClick = { tool = id }) { PanelTitle(title); Caption(text) } }
            Panel(onClick = { dataOpen = true }) {
                PanelTitle("Backup")
                Caption("Save your websites, leads and campaigns in a file, or restore them.")
            }
            Panel(onClick = { demoOpen = true }) {
                PanelTitle("Demo for customers")
                Caption("Shows the app with invented websites. Your own data stays hidden.")
            }
            Panel(onClick = { githubOpen = true }) {
                PanelTitle("GitHub and app updates")
                Caption("Workflow runs, commits, and new versions of Site Pulse.")
            }
            MonitoringSettings(store)
            Panel {
                PanelTitle("Appearance")
                Column(Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        ChoiceRow(mode.label, themeMode == mode) { themeMode = mode; settingsPrefs.edit().putString("theme", mode.name).apply() }
                    }
                }
            }
            Panel {
                PanelTitle("Language")
                Column(Modifier.selectableGroup()) {
                    AppLanguage.entries.forEach { l -> ChoiceRow(l.label, appLanguage == l) { appLanguage = l; settingsPrefs.edit().putString("language", l.name).apply() } }
                }
                Caption("Menus, buttons and alerts are translated. Results with numbers and technical details stay in English.")
            }
            RetentionPanel()
            Panel {
                PanelTitle("About")
                BodyText("Site Pulse, build ${remember { packageManager.getPackageInfo(packageName, 0).longVersionCode }}")
                OutlinedButton(onClick = { githubOpen = true }) { Text(tr("Check for updates")) }
            }
            var lockMode by remember { mutableStateOf(vaultLockMode()) }
            Panel {
                PanelTitle("Login vault lock")
                Caption("Ask before showing or editing a saved password.")
                Column(Modifier.selectableGroup()) {
                    listOf("off" to "Off", "fingerprint" to "Fingerprint", "pin" to "Phone PIN").forEach { (value, label) ->
                        ChoiceRow(label, lockMode == value) { setVaultLockMode(value); lockMode = value }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Palette.Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("GitHub workflows"), fontWeight = FontWeight.SemiBold, color = Palette.Strong)
                    Text(tr("Open the Actions pages for the AM, LeadAI and Eagle workflows."), color = Palette.Body)
                    TextButton(onClick = { onOpenGithub("https://github.com/eaglegroupit-lgtm/AM/actions") }) { Text(tr("AM workflows")) }
                    TextButton(onClick = { onOpenGithub("https://github.com/Premkumar8/LeadAI/actions") }) { Text(tr("LeadAI workflows")) }
                    TextButton(onClick = { onOpenGithub("https://github.com/Premkumar8/Eagle/actions") }) { Text(tr("Eagle workflows")) }
                }
            }
        }
    }
}
