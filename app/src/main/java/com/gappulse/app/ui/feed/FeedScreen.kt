package com.gappulse.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gappulse.app.data.repository.SignalRepository
import com.gappulse.app.domain.model.FeedFilter
import com.gappulse.app.domain.model.Horizon
import com.gappulse.app.domain.model.SyncStatus
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.Caption
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Dot
import com.gappulse.app.ui.components.GapDialog
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.components.UnderlineTabs
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.theme.GapColors
import com.gappulse.app.ui.theme.GapTheme
import kotlinx.coroutines.launch

private fun FeedFilter.tabLabel(): String = when (this) {
    FeedFilter.ALL -> "For you"
    FeedFilter.QUANTUM_AI -> "Quantum AI"
    FeedFilter.AI_CODE -> "AI & code"
    FeedFilter.MARKET -> "Market"
    FeedFilter.PATENTS -> "Patents"
    FeedFilter.FORUMS -> "Forums"
    FeedFilter.GAPS -> "Gaps"
}

@Composable
fun FeedScreen(
    vm: FeedViewModel,
    snackbar: SnackbarHostState,
    onOpenSettings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = GapTheme.colors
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
                        message = "Saved to your Gap Vault",
                        actionLabel = "Add note",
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
            val filters = FeedFilter.entries
            UnderlineTabs(
                labels = filters.map { it.tabLabel() },
                selected = filters.indexOf(state.filter),
                onSelect = { vm.onIntent(FeedIntent.SetFilter(filters[it])) },
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                val items = state.items
                when {
                    items == null -> CenterMessage("Loading", "Reading your offline library.")
                    items.isEmpty() -> EmptyFeed(
                        state = state,
                        onRefresh = { vm.onIntent(FeedIntent.Refresh) },
                        onOpenSettings = onOpenSettings,
                    )
                    else -> VerticalPager(
                        state = pagerState,
                        key = { index -> items.getOrNull(index)?.key ?: "idx-$index" },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        when (val item = items.getOrNull(page)) {
                            is FeedItem.SignalCard -> SignalCardView(
                                signal = item.signal,
                                onOpen = { openId = item.signal.id },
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

                // Floating "new posts" pill, like X.
                if (state.newCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .background(c.accent, CircleShape)
                            .clickable { vm.onIntent(FeedIntent.ShowNew) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            "↑  ${state.newCount} new",
                            color = c.onAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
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

/** Title, freshness line, combo, refresh and settings. */
@Composable
private fun FeedHeader(state: FeedState, onRefresh: () -> Unit, onSettings: () -> Unit) {
    val c = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GapPulse", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                if (state.combo >= 2) {
                    Spacer(Modifier.width(10.dp))
                    Text("🔥 ${state.combo}", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            StatusLine(state, c)
        }
        val running = state.sync is SyncStatus.Running
        IconButton(onClick = onRefresh, enabled = !running) {
            if (running) {
                CircularProgressIndicator(Modifier.size(18.dp), color = c.text, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = c.text)
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.text)
        }
    }
}

/**
 * One quiet line telling you how fresh the feed is. The dot carries the state:
 * green live · yellow cached · red offline · blue syncing.
 */
@Composable
private fun StatusLine(state: FeedState, c: GapColors) {
    val now = System.currentTimeMillis()
    val last = state.lastSuccessAt
    val age = if (last > 0) ageLabel(last, now).let { if (it == "now") "just now" else "$it ago" } else null
    val (label, dot) = when {
        state.sync is SyncStatus.Running -> "Updating…" to c.accent
        !state.online -> "Offline · showing saved posts" to c.danger
        age == null -> "Sample posts · pull to update" to c.warning
        now - last < SignalRepository.STALE_AFTER_MS -> "Live · updated $age" to c.success
        else -> "Cached · updated $age" to c.warning
    }
    val extra = (state.sync as? SyncStatus.Done)?.failedSources?.takeIf { it.isNotEmpty() }
        ?.let { " · ${it.size} source${if (it.size > 1) "s" else ""} down" }.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Dot(dot)
        Spacer(Modifier.width(6.dp))
        Text(label + extra, color = c.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmptyFeed(state: FeedState, onRefresh: () -> Unit, onOpenSettings: () -> Unit) {
    when {
        state.filter == FeedFilter.PATENTS -> CenterMessage(
            title = "No patents yet",
            body = "Patent news arrives with the next update. For USPTO filings, add a free PatentsView key in Settings.",
            actionLabel = "Open settings",
            onAction = onOpenSettings,
        )
        state.sync is SyncStatus.Failed -> CenterMessage(
            title = "Can't reach sources",
            body = "You're offline or the feeds are down. Everything you saved still works.",
            actionLabel = "Try again",
            onAction = onRefresh,
        )
        state.sync is SyncStatus.Running -> CenterMessage("Updating", "This takes a few seconds.")
        else -> CenterMessage(
            title = "You're all caught up",
            body = "Nothing new in this tab. Pull fresh posts or switch tabs.",
            actionLabel = "Refresh",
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
    val c = GapTheme.colors
    GapDialog(
        title = "Make a prediction",
        onDismiss = onDismiss,
        confirm = {},
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.text, fontWeight = FontWeight.Bold) } },
    ) {
        Caption("Edit the claim, then pick when you think it'll come true.")
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = draft.claim,
            onValueChange = onClaim,
            maxLines = 3,
            colors = gapFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Horizon.entries.forEach { h ->
                PillButton(
                    text = h.label,
                    kind = if (h == Horizon.M6) ButtonKind.Primary else ButtonKind.Outline,
                    modifier = Modifier.weight(1f),
                    height = 48,
                    enabled = draft.claim.isNotBlank(),
                ) { onPick(h) }
            }
        }
    }
}

@Composable
private fun NoteDialog(
    draft: NoteDraft,
    onText: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = GapTheme.colors
    GapDialog(
        title = "Add a 1-line idea",
        onDismiss = onDismiss,
        confirm = { PillButton("Save", ButtonKind.Primary, height = 40, onClick = onSave) },
        dismiss = { TextButton(onClick = onDismiss) { Text("Skip", color = c.text, fontWeight = FontWeight.Bold) } },
    ) {
        Caption(draft.title)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = draft.text,
            onValueChange = onText,
            singleLine = true,
            placeholder = { Text("e.g. Sell this as an API to robotics labs") },
            colors = gapFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

