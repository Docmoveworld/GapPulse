package com.gappulse.app.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import com.gappulse.app.domain.model.SourceHealth
import com.gappulse.app.ui.components.ageLabel
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import com.gappulse.app.AppContainer
import com.gappulse.app.data.ai.GroqEnricher
import kotlinx.coroutines.launch
import com.gappulse.app.domain.model.ContrastMode
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.ui.components.SectionLabel
import com.gappulse.app.ui.components.SelectPill
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.feed.FeedScreen
import com.gappulse.app.ui.feed.FeedViewModel
import com.gappulse.app.ui.ledger.LedgerScreen
import com.gappulse.app.ui.ledger.LedgerViewModel
import com.gappulse.app.ui.theme.GapPulseTheme
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.vault.VaultScreen
import com.gappulse.app.ui.vault.VaultViewModel

private enum class Tab(val label: String, val icon: ImageVector) {
    FEED("Feed", Icons.Filled.Home),
    VAULT("Gap Vault", Icons.Filled.Star),
    LEDGER("Ledger", Icons.Filled.DateRange),
}

@Composable
fun GapPulseRoot(container: AppContainer) {
    val contrast by container.prefs.contrast.collectAsStateWithLifecycle()
    val reading by container.prefs.reading.collectAsStateWithLifecycle()

    GapPulseTheme(contrast = contrast, reading = reading) {
        val colors = GapTheme.colors
        var tab by rememberSaveable { mutableStateOf(Tab.FEED) }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }

        // Activity-scoped ViewModels: state survives tab switches and rotation.
        val feedVm: FeedViewModel = viewModel(factory = FeedViewModel.factory(container))
        val vaultVm: VaultViewModel = viewModel(factory = VaultViewModel.factory(container))
        val ledgerVm: LedgerViewModel = viewModel(factory = LedgerViewModel.factory(container))

        Scaffold(
            containerColor = colors.canvas,
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = colors.cardRaised,
                        contentColor = colors.text,
                        actionColor = colors.amber,
                    )
                }
            },
            bottomBar = {
                NavigationBar(containerColor = colors.card, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, fontWeight = FontWeight.SemiBold) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onAccent,
                                selectedTextColor = colors.teal,
                                indicatorColor = colors.teal,
                                unselectedIconColor = colors.textMuted,
                                unselectedTextColor = colors.textMuted,
                            ),
                        )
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
            SettingsDialog(
                container = container,
                contrast = contrast,
                reading = reading,
                onDismiss = { showSettings = false },
            )
        }
    }
}

@Composable
private fun SettingsDialog(
    container: AppContainer,
    contrast: ContrastMode,
    reading: ReadingMode,
    onDismiss: () -> Unit,
) {
    val colors = GapTheme.colors
    val savedKey by container.prefs.patentsApiKey.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf(savedKey) }
    val savedAlexKey by container.prefs.openAlexApiKey.collectAsStateWithLifecycle()
    var alexKey by remember { mutableStateOf(savedAlexKey) }
    val healthVersion by container.signalRepository.healthVersion.collectAsStateWithLifecycle()
    val health = remember(healthVersion) { container.signalRepository.sourceHealth() }
    val savedGroqKey by container.prefs.groqApiKey.collectAsStateWithLifecycle()
    val savedGroqModel by container.prefs.groqModel.collectAsStateWithLifecycle()
    var groqKey by remember { mutableStateOf(savedGroqKey) }
    var groqModel by remember { mutableStateOf(savedGroqModel) }
    var aiTestResult by remember { mutableStateOf<String?>(null) }
    var aiTesting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Display & sources", color = colors.text, fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                SectionLabel("CONTRAST")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectPill("CALM", contrast == ContrastMode.CALM, colors.teal) {
                        container.prefs.setContrast(ContrastMode.CALM)
                    }
                    SelectPill("HIGH", contrast == ContrastMode.HIGH, colors.teal) {
                        container.prefs.setContrast(ContrastMode.HIGH)
                    }
                }
                Text(
                    "CALM lowers glare for long sessions. HIGH sharpens text in bright light.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.height(16.dp))
                SectionLabel("READING STYLE")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectPill("SCANNABLE", reading == ReadingMode.SCANNABLE, colors.indigo) {
                        container.prefs.setReading(ReadingMode.SCANNABLE)
                    }
                    SelectPill("COMPACT", reading == ReadingMode.COMPACT, colors.indigo) {
                        container.prefs.setReading(ReadingMode.COMPACT)
                    }
                }
                Text(
                    "SCANNABLE: big type, lead anchors, more air. COMPACT: denser cards with tags.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.height(16.dp))
                SectionLabel("AI SUMMARIES · GROQ (FREE)")
                Text(
                    "Paste a free key from console.groq.com → API Keys. The AI rewrites the best new cards " +
                        "(summary, gap, startup angle, twist). Without a key, the offline rules are used.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                OutlinedTextField(
                    value = groqKey,
                    onValueChange = { groqKey = it.trim(); aiTestResult = null },
                    singleLine = true,
                    label = { Text("Groq API key (gsk_…)") },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = gapFieldColors(colors.indigo),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = groqModel,
                    onValueChange = { groqModel = it.trim() },
                    singleLine = true,
                    label = { Text("Model (optional)") },
                    placeholder = { Text(GroqEnricher.DEFAULT_MODELS.first()) },
                    colors = gapFieldColors(colors.indigo),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = groqKey.isNotBlank() && !aiTesting,
                        onClick = {
                            container.prefs.setGroq(groqKey, groqModel)
                            aiTesting = true
                            aiTestResult = "Testing…"
                            scope.launch {
                                aiTestResult = container.signalRepository.testAi()
                                aiTesting = false
                            }
                        },
                    ) { Text("SAVE & TEST", color = colors.indigo, fontWeight = FontWeight.Bold) }
                    if (savedGroqKey.isNotBlank()) {
                        TextButton(onClick = {
                            groqKey = ""
                            container.prefs.setGroq("", groqModel)
                            aiTestResult = "AI mode off"
                        }) { Text("REMOVE", color = colors.textMuted) }
                    }
                }
                aiTestResult?.let {
                    Text(
                        it,
                        color = if (it.startsWith("✗")) colors.coral else colors.teal,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                SectionLabel("PATENTS (OPTIONAL)")
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.trim() },
                    singleLine = true,
                    label = { Text("PatentsView API key") },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = gapFieldColors(colors.coral),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Free key from the USPTO PatentsView service desk. Stored only on this phone. " +
                        "Empty = PatentsView skipped; patent/IP news still flows.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = alexKey,
                    onValueChange = { alexKey = it.trim() },
                    singleLine = true,
                    label = { Text("OpenAlex API key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    colors = gapFieldColors(colors.teal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Works without a key on a small daily budget. A free key from openalex.org gives 10x more.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )

                Spacer(Modifier.height(16.dp))
                SectionLabel("SOURCE HEALTH")
                Text(
                    "Auto sync every 6-8 h. Manual refresh skips sources fetched in the last 30 min.",
                    color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                health.forEach { h ->
                    SourceHealthRow(h) { container.signalRepository.resumeSource(h.name) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (key != savedKey) container.prefs.setPatentsApiKey(key)
                if (alexKey != savedAlexKey) container.prefs.setOpenAlexApiKey(alexKey)
                if (groqKey != savedGroqKey || groqModel != savedGroqModel) container.prefs.setGroq(groqKey, groqModel)
                onDismiss()
            }) { Text("DONE", color = colors.teal, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun SourceHealthRow(h: SourceHealth, onResume: () -> Unit) {
    val colors = GapTheme.colors
    val now = System.currentTimeMillis()
    val paused = h.pausedUntil > now
    val (status, color) = when {
        !h.enabled -> "needs API key" to colors.textMuted
        paused -> "paused ${((h.pausedUntil - now) / 60_000L).coerceAtLeast(1)} min" to colors.coral
        h.consecutiveFailures > 0 -> "failing (${h.consecutiveFailures})" to colors.amber
        h.lastSuccessAt > 0 -> "ok · ${ageLabel(h.lastSuccessAt, now)}" to colors.teal
        else -> "not synced yet" to colors.textMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.name, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(status, color = color, fontSize = 12.sp)
        }
        if (paused) {
            TextButton(onClick = onResume) { Text("RESUME", color = colors.indigo, fontWeight = FontWeight.Bold) }
        }
    }
}
