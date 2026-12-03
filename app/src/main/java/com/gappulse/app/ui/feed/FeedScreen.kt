package com.gappulse.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextOverflow
import com.gappulse.app.data.repository.SignalRepository
import com.gappulse.app.domain.model.FeedFilter
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.domain.model.Horizon
import com.gappulse.app.domain.model.SyncStatus
import com.gappulse.app.ui.components.BigActionButton
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Pill
import com.gappulse.app.ui.components.SelectPill
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.theme.GapColors
import com.gappulse.app.ui.theme.GapTheme
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(
    vm: FeedViewModel,
    snackbar: SnackbarHostState,
    onOpenSettings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = GapTheme.colors
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val pagerState = rememberPagerState(pageCount = { state.items?.size ?: 0 })

    // Which card is open in the full-screen detail page (survives rotation).
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val openSignal = openId?.let { id ->
        state.items?.firstNotNullOfOrNull { (it as? FeedItem.SignalCard)?.signal?.takeIf { s -> s.id == id } }
    }

    // One-shot effects: snackbars and scroll commands.
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                is FeedEffect.Message -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(effect.text, duration = SnackbarDuration.Short)
                }
                is FeedEffect.GapSaved -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(
                        message = "Gap saved to Vault",
                        actionLabel = "ADD NOTE",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        vm.onIntent(FeedIntent.OpenNote(effect.gapId, effect.title))
                    }
                }
                FeedEffect.ScrollToTop -> {
                    if (pagerState.pageCount > 0) pagerState.scrollToPage(0) else Unit
                }
            }
        }
    }

    // Pagination: tell the VM where we are; it grows the window before we hit the end.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { vm.onIntent(FeedIntent.PageSettled(it)) }
    }

    fun advance(from: Int) {
        scope.launch {
            if (from + 1 < pagerState.pageCount) pagerState.animateScrollToPage(from + 1)
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        FeedHeader(
            state = state,
            onRefresh = { vm.onIntent(FeedIntent.Refresh) },
            onSettings = onOpenSettings,
        )
        FilterRow(selected = state.filter, colors = colors) { vm.onIntent(FeedIntent.SetFilter(it)) }
        StatusRow(state, colors)
        if (state.newCount > 0) {
            Text(
                "↑ ${state.newCount} new signals · tap to load",
                color = colors.onAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .background(colors.teal, RoundedCornerShape(14.dp))
                    .clickable { vm.onIntent(FeedIntent.ShowNew) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val items = state.items
            when {
                items == null -> CenterMessage("Loading signals…", "Reading your offline library.")
                items.isEmpty() -> EmptyFeed(
                    state = state,
                    onRefresh = { vm.onIntent(FeedIntent.Refresh) },
                    onOpenSettings = onOpenSettings,
                )
                else -> VerticalPager(
                    state = pagerState,
                    key = { index -> items.getOrNull(index)?.key ?: "idx-$index" },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (val item = items.getOrNull(page)) {
                        is FeedItem.SignalCard -> SignalCardView(
                            signal = item.signal,
                            onSkip = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.onIntent(FeedIntent.Skip(item.signal))
                                advance(page)
                            },
                            onPredict = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onIntent(FeedIntent.OpenPredict(item.signal))
                            },
                            onGap = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onIntent(FeedIntent.SaveGap(item.signal))
                                advance(page)
                            },
                            onOpen = { openId = item.signal.id },
                        )
                        is FeedItem.RemixCard -> RemixCardView(
                            remix = item.remix,
                            onSkip = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.onIntent(FeedIntent.SkipRemix)
                                advance(page)
                            },
                            onSave = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.onIntent(FeedIntent.SaveRemix(item.remix))
                                advance(page)
                            },
                            onCopyPrompt = {
                                clipboard.setText(AnnotatedString(item.remix.prompt))
                                scope.launch { snackbar.showSnackbar("Prompt copied", duration = SnackbarDuration.Short) }
                            },
                        )
                        null -> Unit
                    }
                }
            }
        }
    }

    // Full-screen "read more" page on top of the feed.
    if (openSignal != null) {
        LaunchedEffect(openSignal.id) {
            if (state.aiOn) vm.onIntent(FeedIntent.DetailOpened(openSignal))
        }
        SignalDetail(
            signal = openSignal,
            aiWriting = state.aiOn && !openSignal.aiEnriched,
            onClose = { openId = null },
            onReadFull = { runCatching { uriHandler.openUri(openSignal.url) } },
            onSkip = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                vm.onIntent(FeedIntent.Skip(openSignal))
                openId = null
                advance(pagerState.currentPage)
            },
            onPredict = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.onIntent(FeedIntent.OpenPredict(openSignal))
            },
            onGap = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.onIntent(FeedIntent.SaveGap(openSignal))
            },
        )
    }
    }

    state.predictDraft?.let { draft ->
        PredictDialog(
            draft = draft,
            onClaim = { vm.onIntent(FeedIntent.EditPredictClaim(it)) },
            onPick = { horizon ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                val page = pagerState.currentPage
                vm.onIntent(FeedIntent.ConfirmPredict(horizon))
                openId = null
                advance(page)
            },
            onDismiss = { vm.onIntent(FeedIntent.DismissPredict) },
        )
    }
    state.noteDraft?.let { draft ->
        NoteDialog(
            draft = draft,
            onText = { vm.onIntent(FeedIntent.EditNote(it)) },
            onSave = { vm.onIntent(FeedIntent.ConfirmNote) },
            onDismiss = { vm.onIntent(FeedIntent.DismissNote) },
        )
    }
}

@Composable
private fun FeedHeader(state: FeedState, onRefresh: () -> Unit, onSettings: () -> Unit) {
    val colors = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("GapPulse", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(10.dp))
        when {
            state.combo >= 2 -> Pill("🔥 x${state.combo} COMBO", colors.amber)
            state.bestCombo > 0 -> Pill("BEST x${state.bestCombo}", colors.textMuted)
        }
        Spacer(Modifier.weight(1f))
        val running = state.sync is SyncStatus.Running
        IconButton(onClick = onRefresh, enabled = !running) {
            if (running) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.teal, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh signals", tint = colors.textMuted)
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Display settings", tint = colors.textMuted)
        }
    }
}

private fun filterColor(filter: FeedFilter, c: GapColors): Color = when (filter) {
    FeedFilter.ALL -> c.text
    FeedFilter.QUANTUM_AI -> c.teal
    FeedFilter.AI_CODE -> c.indigo
    FeedFilter.MARKET -> c.amber
    FeedFilter.PATENTS -> c.coral
    FeedFilter.FORUMS -> c.indigo
    FeedFilter.GAPS -> c.amber
}

@Composable
private fun FilterRow(selected: FeedFilter, colors: GapColors, onSelect: (FeedFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FeedFilter.entries.forEach { f ->
            SelectPill(f.label, selected = f == selected, color = filterColor(f, colors)) { onSelect(f) }
        }
    }
}

/**
 * Sync / cache status badge. The feed always renders from Room; this tells you how fresh it is.
 * SYNCING (indigo) · LIVE (teal, < 4 h) · CACHED (amber, older or sample data) · OFFLINE (coral)
 */
@Composable
private fun StatusRow(state: FeedState, colors: GapColors) {
    val now = System.currentTimeMillis()
    val last = state.lastSuccessAt
    val age = if (last > 0) ageLabel(last, now).let { if (it == "now") "just now" else "$it ago" } else null
    val (label, color) = when {
        state.sync is SyncStatus.Running -> "● SYNCING" to colors.indigo
        !state.online -> "● OFFLINE · CACHED" to colors.coral
        age == null -> "● CACHED · SAMPLE DATA" to colors.amber
        now - last < SignalRepository.STALE_AFTER_MS -> "● LIVE · $age" to colors.teal
        else -> "● CACHED · $age" to colors.amber
    }
    val detail: String? = when (val s = state.sync) {
        is SyncStatus.Failed -> "Sources unreachable. Showing saved signals."
        is SyncStatus.Done -> if (s.failedSources.isEmpty()) null else "${s.failedSources.joinToString()} unavailable"
        else -> if (!state.online) "Everything still works offline." else null
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill(label, color)
        if (detail != null) {
            Text(
                detail,
                color = colors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyFeed(state: FeedState, onRefresh: () -> Unit, onOpenSettings: () -> Unit) {
    val colors = GapTheme.colors
    when {
        state.filter == FeedFilter.PATENTS -> CenterMessage(
            title = "No patent signals yet",
            body = "Live patents need a free PatentsView API key. Add it in Settings, then refresh.",
            actionLabel = "OPEN SETTINGS",
            actionColor = colors.coral,
            onAction = onOpenSettings,
        )
        state.sync is SyncStatus.Failed -> CenterMessage(
            title = "Can't reach sources",
            body = "You're offline or the feeds are down. Everything you saved still works.",
            actionLabel = "TRY AGAIN",
            onAction = onRefresh,
        )
        state.sync is SyncStatus.Running -> CenterMessage("Pulling fresh signals…", "This takes a few seconds.")
        else -> CenterMessage(
            title = "You've cleared this lane",
            body = "No unseen signals here. Pull fresh ones or switch filters.",
            actionLabel = "PULL FRESH SIGNALS",
            onAction = onRefresh,
        )
    }
}

@Composable
private fun PredictDialog(
    draft: PredictDraft,
    onClaim: (String) -> Unit,
    onPick: (Horizon) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GapTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("PREDICT", color = colors.teal, fontWeight = FontWeight.Black, letterSpacing = 1.sp) },
        text = {
            Column {
                Text("I predict…", color = colors.textMuted, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = draft.claim,
                    onValueChange = onClaim,
                    maxLines = 3,
                    colors = gapFieldColors(colors.teal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text("…within:", color = colors.textMuted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Horizon.entries.forEach { h ->
                        BigActionButton(
                            text = h.label,
                            container = colors.teal,
                            content = colors.onAccent,
                            modifier = Modifier.weight(1f),
                            height = 56,
                            enabled = draft.claim.isNotBlank(),
                        ) { onPick(h) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.textMuted) }
        },
    )
}

@Composable
private fun NoteDialog(
    draft: NoteDraft,
    onText: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GapTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("1-line idea", color = colors.amber, fontWeight = FontWeight.Black) },
        text = {
            Column {
                Text(draft.title, color = colors.textMuted, fontSize = 13.sp, maxLines = 2)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.text,
                    onValueChange = onText,
                    singleLine = true,
                    placeholder = { Text("e.g. Sell this as an API to robotics labs") },
                    colors = gapFieldColors(colors.amber),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text("SAVE NOTE", color = colors.amber, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Skip", color = colors.textMuted) }
        },
    )
}
