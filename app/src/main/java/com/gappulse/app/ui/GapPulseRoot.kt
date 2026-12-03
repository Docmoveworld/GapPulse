package com.gappulse.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gappulse.app.AppContainer
import com.gappulse.app.data.ai.GroqEnricher
import com.gappulse.app.domain.model.ContrastMode
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.SourceHealth
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.Caption
import com.gappulse.app.ui.components.Dot
import com.gappulse.app.ui.components.Hairline
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.components.SectionLabel
import com.gappulse.app.ui.components.SelectPill
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.feed.FeedScreen
import com.gappulse.app.ui.feed.FeedViewModel
import com.gappulse.app.ui.ledger.LedgerScreen
import com.gappulse.app.ui.ledger.LedgerViewModel
import com.gappulse.app.ui.theme.GapPulseTheme
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.vault.VaultScreen
import com.gappulse.app.ui.vault.VaultViewModel
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val selectedIcon: ImageVector, val icon: ImageVector) {
    FEED("Feed", Icons.Filled.Home, Icons.Outlined.Home),
    VAULT("Gap Vault", Icons.Filled.Star, Icons.Outlined.Star),
    LEDGER("Predictions", Icons.Filled.DateRange, Icons.Outlined.DateRange),
}

@Composable
fun GapPulseRoot(container: AppContainer) {
    val contrast by container.prefs.contrast.collectAsStateWithLifecycle()
    val reading by container.prefs.reading.collectAsStateWithLifecycle()

    GapPulseTheme(contrast = contrast, reading = reading) {
        val c = GapTheme.colors
        var tab by rememberSaveable { mutableStateOf(Tab.FEED) }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }

        // Activity-scoped ViewModels: state survives tab switches and rotation.
        val feedVm: FeedViewModel = viewModel(factory = FeedViewModel.factory(container))
        val vaultVm: VaultViewModel = viewModel(factory = VaultViewModel.factory(container))
        val ledgerVm: LedgerViewModel = viewModel(factory = LedgerViewModel.factory(container))

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = c.canvas,
                snackbarHost = {
                    // X-style blue toast
                    SnackbarHost(snackbar) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = c.accent,
                            contentColor = c.onAccent,
                            actionColor = c.onAccent,
                        )
                    }
                },
                bottomBar = {
                    Column {
                        Hairline()
                        NavigationBar(containerColor = c.canvas, tonalElevation = 0.dp) {
                            Tab.entries.forEach { t ->
                                val selected = tab == t
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { tab = t },
                                    icon = {
                                        Icon(
                                            if (selected) t.selectedIcon else t.icon,
                                            contentDescription = t.label,
                                        )
                                    },
                                    alwaysShowLabel = false,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = c.text,
                                        unselectedIconColor = c.textMuted,
                                        indicatorColor = Color.Transparent,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        Tab.FEED -> FeedScreen(feedVm, snackbar, onOpenSettings = { showSettings = true })
                        Tab.VAULT -> VaultScreen(vaultVm, snackbar)
                        Tab.LEDGER -> LedgerScreen(ledgerVm)
                    }
                }
            }

            if (showSettings) {
                SettingsScreen(
                    container = container,
                    contrast = contrast,
                    reading = reading,
                    onClose = { showSettings = false },
                )
            }
        }
    }
}

/** Full-screen settings, X-style: back bar, grouped sections separated by hairlines. */
@Composable
private fun SettingsScreen(
    container: AppContainer,
    contrast: ContrastMode,
    reading: ReadingMode,
    onClose: () -> Unit,
) {
    val c = GapTheme.colors
    val prefs = container.prefs
    val savedPatents by prefs.patentsApiKey.collectAsStateWithLifecycle()
    var patentsKey by remember { mutableStateOf(savedPatents) }
    val savedAlex by prefs.openAlexApiKey.collectAsStateWithLifecycle()
    var alexKey by remember { mutableStateOf(savedAlex) }
    val savedGroqKey by prefs.groqApiKey.collectAsStateWithLifecycle()
    val savedGroqModel by prefs.groqModel.collectAsStateWithLifecycle()
    var groqKey by remember { mutableStateOf(savedGroqKey) }
    var groqModel by remember { mutableStateOf(savedGroqModel) }
    var aiResult by remember { mutableStateOf<String?>(null) }
    var aiTesting by remember { mutableStateOf(false) }
    val healthVersion by container.signalRepository.healthVersion.collectAsStateWithLifecycle()
    val health = remember(healthVersion) { container.signalRepository.sourceHealth() }
    val scope = rememberCoroutineScope()

    fun saveKeys() {
        if (patentsKey != savedPatents) prefs.setPatentsApiKey(patentsKey)
        if (alexKey != savedAlex) prefs.setOpenAlexApiKey(alexKey)
        if (groqKey != savedGroqKey || groqModel != savedGroqModel) prefs.setGroq(groqKey, groqModel)
    }

    val close = {
        saveKeys()
        onClose()
    }
    BackHandler(onBack = close)

    Surface(color = c.canvas, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(53.dp).padding(horizontal = 4.dp),
            ) {
                IconButton(onClick = close) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = c.text)
                }
                Spacer(Modifier.width(12.dp))
                Text("Settings", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Hairline()

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Group("Display") {
                    Caption("Contrast")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectPill("Standard", contrast == ContrastMode.CALM) { prefs.setContrast(ContrastMode.CALM) }
                        SelectPill("High contrast", contrast == ContrastMode.HIGH) { prefs.setContrast(ContrastMode.HIGH) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Caption("Reading style")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectPill("Comfortable", reading == ReadingMode.SCANNABLE) { prefs.setReading(ReadingMode.SCANNABLE) }
                        SelectPill("Compact", reading == ReadingMode.COMPACT) { prefs.setReading(ReadingMode.COMPACT) }
                    }
                    Caption("Comfortable uses larger type and more spacing. Compact fits more on screen.")
                }

                Group("AI summaries") {
                    Caption(
                        "Add a free Groq key (console.groq.com → API Keys) and the best new posts get an AI-written " +
                            "summary, gap, startup angle and twist. Without a key, the app uses its offline rules.",
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = groqKey,
                        onValueChange = { groqKey = it.trim(); aiResult = null },
                        singleLine = true,
                        label = { Text("Groq API key") },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = gapFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = groqModel,
                        onValueChange = { groqModel = it.trim() },
                        singleLine = true,
                        label = { Text("Model (optional)") },
                        placeholder = { Text(GroqEnricher.DEFAULT_MODELS.first()) },
                        colors = gapFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = if (aiTesting) "Testing…" else "Save and test",
                            kind = ButtonKind.Primary,
                            height = 40,
                            enabled = groqKey.isNotBlank() && !aiTesting,
                        ) {
                            prefs.setGroq(groqKey, groqModel)
                            aiTesting = true
                            aiResult = null
                            scope.launch {
                                aiResult = container.signalRepository.testAi()
                                aiTesting = false
                            }
                        }
                        if (savedGroqKey.isNotBlank()) {
                            PillButton("Turn off", ButtonKind.Outline, height = 40) {
                                groqKey = ""
                                prefs.setGroq("", groqModel)
                                aiResult = "AI summaries are off."
                            }
                        }
                    }
                    aiResult?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = if (it.startsWith("✗")) c.danger else c.success, fontSize = 14.sp)
                    }
                }

                Group("Data sources") {
                    Caption("Optional free keys. Stored only on this phone.")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = patentsKey,
                        onValueChange = { patentsKey = it.trim() },
                        singleLine = true,
                        label = { Text("PatentsView API key") },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = gapFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Caption("USPTO patent filings. Without it, patent news still comes from IPWatchdog.")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = alexKey,
                        onValueChange = { alexKey = it.trim() },
                        singleLine = true,
                        label = { Text("OpenAlex API key") },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = gapFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Caption("Research papers. Works without a key on a small daily budget.")
                }

                Group("Source health") {
                    Caption("Updates every 6–8 hours. Manual refresh skips sources checked in the last 30 minutes.")
                    Spacer(Modifier.height(4.dp))
                    health.forEach { h ->
                        SourceHealthRow(h) { container.signalRepository.resumeSource(h.name) }
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp)) {
        SectionLabel(title)
        Spacer(Modifier.height(10.dp))
        content()
    }
    Hairline()
}

@Composable
private fun SourceHealthRow(h: SourceHealth, onResume: () -> Unit) {
    val c = GapTheme.colors
    val now = System.currentTimeMillis()
    val paused = h.pausedUntil > now
    val (status, dot) = when {
        !h.enabled -> "Off · needs a key" to c.border
        paused -> "Paused for ${((h.pausedUntil - now) / 60_000L).coerceAtLeast(1)} min" to c.danger
        h.consecutiveFailures > 0 -> "Failing (${h.consecutiveFailures} in a row)" to c.warning
        h.lastSuccessAt > 0 -> "OK · ${ageLabel(h.lastSuccessAt, now)} ago" to c.success
        else -> "Not checked yet" to c.border
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(dot, 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(status, color = c.textMuted, fontSize = 13.sp)
        }
        if (paused) PillButton("Resume", ButtonKind.Outline, height = 36, onClick = onResume)
    }
}
