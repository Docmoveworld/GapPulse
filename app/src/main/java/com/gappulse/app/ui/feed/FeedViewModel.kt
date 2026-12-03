package com.gappulse.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gappulse.app.AppContainer
import com.gappulse.app.data.local.UserPrefs
import com.gappulse.app.data.remote.NetworkMonitor
import com.gappulse.app.domain.model.SyncOutcome
import com.gappulse.app.domain.model.SyncTrigger
import com.gappulse.app.data.repository.LedgerRepository
import com.gappulse.app.data.repository.SignalRepository
import com.gappulse.app.data.repository.VaultRepository
import com.gappulse.app.domain.model.FeedFilter
import com.gappulse.app.domain.model.Horizon
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.model.SignalStatus
import com.gappulse.app.domain.model.SyncStatus
import com.gappulse.app.domain.scoring.TextUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- MVI contract

sealed interface FeedItem {
    val key: String

    data class SignalCard(val signal: Signal) : FeedItem {
        override val key: String get() = "s:${signal.id}"
    }

    data class RemixCard(val remix: Remix, val slot: Int) : FeedItem {
        override val key: String get() = "r:$slot:${remix.a.id}:${remix.b.id}"
    }
}

data class PredictDraft(val signalId: String, val hook: String, val claim: String)

data class NoteDraft(val gapId: Long, val title: String, val text: String)

data class FeedState(
    val filter: FeedFilter = FeedFilter.ALL,
    /** null while the first page is loading. */
    val items: List<FeedItem>? = null,
    val combo: Int = 0,
    val bestCombo: Int = 0,
    val newCount: Int = 0,
    val sync: SyncStatus = SyncStatus.Idle(0),
    /** For the sync/cache badge. */
    val online: Boolean = true,
    val lastSuccessAt: Long = 0L,
    /** AI mode on (a Groq key is set). */
    val aiOn: Boolean = false,
    val predictDraft: PredictDraft? = null,
    val noteDraft: NoteDraft? = null,
)

sealed interface FeedIntent {
    data class SetFilter(val filter: FeedFilter) : FeedIntent
    data class Skip(val signal: Signal) : FeedIntent
    data class SaveGap(val signal: Signal) : FeedIntent
    data class OpenPredict(val signal: Signal) : FeedIntent
    data class EditPredictClaim(val claim: String) : FeedIntent
    data class ConfirmPredict(val horizon: Horizon) : FeedIntent
    data object DismissPredict : FeedIntent
    data class OpenNote(val gapId: Long, val title: String) : FeedIntent
    data class EditNote(val text: String) : FeedIntent
    data object ConfirmNote : FeedIntent
    data object DismissNote : FeedIntent
    data class SaveRemix(val remix: Remix) : FeedIntent
    data object SkipRemix : FeedIntent
    data object Refresh : FeedIntent
    data object ShowNew : FeedIntent
    data class PageSettled(val page: Int) : FeedIntent
    /** Detail page opened: ask the AI to rewrite this card now if it hasn't yet. */
    data class DetailOpened(val signal: Signal) : FeedIntent
}

sealed interface FeedEffect {
    data class Message(val text: String) : FeedEffect
    data class GapSaved(val gapId: Long, val title: String) : FeedEffect
    data object ScrollToTop : FeedEffect
}

// ---------------------------------------------------------------- ViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(
    private val signals: SignalRepository,
    private val vault: VaultRepository,
    private val ledger: LedgerRepository,
    private val prefs: UserPrefs,
    private val appScope: CoroutineScope,
    network: NetworkMonitor,
) : ViewModel() {

    private val sessionStart = System.currentTimeMillis()

    private val filter = MutableStateFlow(FeedFilter.ALL)
    /** Items fetched after this wait behind the "new signals" banner, so the pager never jumps. */
    private val cutoff = MutableStateFlow(0L)
    private val limit = MutableStateFlow(PAGE_SIZE)
    private val remixes = MutableStateFlow<List<Remix>>(emptyList())
    private val predictDraft = MutableStateFlow<PredictDraft?>(null)
    private val noteDraft = MutableStateFlow<NoteDraft?>(null)
    private val combo = MutableStateFlow(0)

    private var lastActionAt = 0L
    private var comboResetJob: Job? = null
    private var lastSignalCount = 0
    private var lastItemCount = 0

    private val _effects = Channel<FeedEffect>(Channel.BUFFERED)
    val effects: Flow<FeedEffect> = _effects.receiveAsFlow()

    private val signalsFlow: Flow<List<Signal>?> =
        combine(filter, cutoff, limit) { f, c, l -> Triple(f, c, l) }
            .flatMapLatest { (f, c, l) ->
                if (c == 0L) flowOf<List<Signal>?>(null) else signals.observeFeed(f, sessionStart, c, l)
            }
            .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val newCountFlow: Flow<Int> =
        cutoff.flatMapLatest { c -> if (c == 0L) flowOf(0) else signals.observeNewSince(c) }

    private val itemsFlow: Flow<List<FeedItem>?> = combine(signalsFlow, remixes) { list, mixes ->
        if (list == null) {
            null
        } else {
            interleave(list, mixes).also {
                lastSignalCount = list.size
                lastItemCount = it.size
            }
        }
    }

    private val baseState: Flow<FeedState> =
        combine(itemsFlow, filter, newCountFlow, combo, prefs.bestCombo) { items, f, n, c, best ->
            FeedState(filter = f, items = items, newCount = n, combo = c, bestCombo = best)
        }

    val state: StateFlow<FeedState> =
        combine(
            baseState,
            signals.syncStatus,
            predictDraft,
            noteDraft,
            combine(signals.lastSuccessAt, network.online, prefs.groqApiKey) { last, online, key ->
                Triple(last, online, key.isNotBlank())
            },
        ) { base, sync, pd, nd, cache ->
            base.copy(
                sync = sync,
                predictDraft = pd,
                noteDraft = nd,
                lastSuccessAt = cache.first,
                online = cache.second,
                aiOn = cache.third,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedState())

    init {
        viewModelScope.launch {
            signals.ensureSeeded()
            applyNewCutoff()
            // Staleness check: only hit the network on launch if the last good sync is > 4 h old.
            if (signals.isStale()) appScope.launch { signals.sync(SyncTrigger.LAUNCH) }
        }
        // If the feed is empty and fresh items land, show them straight away (no banner needed).
        viewModelScope.launch {
            combine(signalsFlow, newCountFlow) { list, n -> list != null && list.isEmpty() && n > 0 }
                .filter { it }
                .collect { applyNewCutoff() }
        }
    }

    fun onIntent(intent: FeedIntent) {
        when (intent) {
            is FeedIntent.SetFilter -> {
                if (intent.filter == filter.value) return
                filter.value = intent.filter
                limit.value = PAGE_SIZE
                _effects.trySend(FeedEffect.ScrollToTop)
            }

            is FeedIntent.Skip -> viewModelScope.launch {
                signals.markStatus(intent.signal.id, SignalStatus.SKIPPED)
                bumpCombo()
            }

            is FeedIntent.SaveGap -> viewModelScope.launch {
                val result = vault.saveFromSignal(intent.signal)
                signals.markStatus(intent.signal.id, SignalStatus.GAPPED)
                bumpCombo()
                if (result.alreadySaved) {
                    _effects.send(FeedEffect.Message("Already in your Gap Vault"))
                } else {
                    _effects.send(FeedEffect.GapSaved(result.gapId, intent.signal.hook))
                }
            }

            is FeedIntent.OpenPredict -> predictDraft.value = PredictDraft(
                signalId = intent.signal.id,
                hook = intent.signal.hook,
                claim = "${TextUtils.clip(intent.signal.hook, 80)} becomes a real market",
            )

            is FeedIntent.EditPredictClaim ->
                predictDraft.value = predictDraft.value?.copy(claim = intent.claim.take(200))

            is FeedIntent.ConfirmPredict -> {
                val draft = predictDraft.value ?: return
                if (draft.claim.isBlank()) return
                predictDraft.value = null
                viewModelScope.launch {
                    ledger.add(draft.claim, intent.horizon, draft.signalId)
                    signals.markStatus(draft.signalId, SignalStatus.PREDICTED)
                    bumpCombo()
                    _effects.send(FeedEffect.Message("Bet logged · resolves in ${intent.horizon.label}"))
                }
            }

            FeedIntent.DismissPredict -> predictDraft.value = null

            is FeedIntent.OpenNote -> noteDraft.value = NoteDraft(intent.gapId, intent.title, "")

            is FeedIntent.EditNote -> noteDraft.value = noteDraft.value?.copy(text = intent.text.take(140))

            FeedIntent.ConfirmNote -> {
                val draft = noteDraft.value ?: return
                noteDraft.value = null
                if (draft.text.isBlank()) return
                viewModelScope.launch {
                    vault.updateNote(draft.gapId, draft.text)
                    _effects.send(FeedEffect.Message("Note saved"))
                }
            }

            FeedIntent.DismissNote -> noteDraft.value = null

            is FeedIntent.SaveRemix -> viewModelScope.launch {
                val result = vault.saveRemix(intent.remix)
                bumpCombo()
                _effects.send(
                    FeedEffect.Message(if (result.alreadySaved) "Mashup already saved" else "Mashup saved to Vault")
                )
            }

            FeedIntent.SkipRemix -> bumpCombo()

            FeedIntent.Refresh -> appScope.launch {
                val outcome = signals.sync(SyncTrigger.MANUAL)
                _effects.trySend(FeedEffect.Message(refreshMessage(outcome)))
            }

            FeedIntent.ShowNew -> viewModelScope.launch {
                applyNewCutoff()
                _effects.send(FeedEffect.ScrollToTop)
            }

            is FeedIntent.DetailOpened -> {
                if (!intent.signal.aiEnriched) appScope.launch { signals.enrichOne(intent.signal.id) }
            }

            is FeedIntent.PageSettled -> {
                val nearEnd = intent.page >= lastItemCount - PREFETCH_DISTANCE
                if (nearEnd && lastSignalCount >= limit.value) limit.value += PAGE_SIZE
            }
        }
    }

    private fun refreshMessage(o: SyncOutcome): String = when {
        o.skipped -> "Already syncing…"
        o.nothingToDo && o.cooledDown.isNotEmpty() ->
            "Fresh enough: sources refreshed under 30 min ago. Showing cache."
        o.nothingToDo -> "Sources are paused after rate limits. Showing cache."
        o.allFailed -> "Couldn't reach sources. Showing cache."
        else -> buildString {
            append(if (o.newCount == 1) "1 new signal" else "${o.newCount} new signals")
            if (o.cooledDown.isNotEmpty()) append(" · ${o.cooledDown.size} on cooldown")
            if (o.paused.isNotEmpty()) append(" · ${o.paused.size} paused")
            if (o.failedSources.isNotEmpty()) append(" · ${o.failedSources.size} failed")
        }
    }

    private suspend fun applyNewCutoff() {
        remixes.value = vault.remixSuggestions(MAX_REMIX_CARDS)
        limit.value = PAGE_SIZE
        cutoff.value = System.currentTimeMillis()
    }

    /** Combo Streak: each action within COMBO_WINDOW of the last one adds to the combo. */
    private fun bumpCombo() {
        val now = System.currentTimeMillis()
        val next = if (now - lastActionAt <= COMBO_WINDOW_MS) combo.value + 1 else 1
        lastActionAt = now
        combo.value = next
        prefs.reportCombo(next)
        comboResetJob?.cancel()
        comboResetJob = viewModelScope.launch {
            delay(COMBO_WINDOW_MS)
            combo.value = 0
        }
    }

    private fun interleave(list: List<Signal>, mixes: List<Remix>): List<FeedItem> {
        if (mixes.isEmpty()) return list.map { FeedItem.SignalCard(it) }
        val out = ArrayList<FeedItem>(list.size + list.size / REMIX_EVERY + 1)
        var slot = 0
        list.forEachIndexed { index, signal ->
            out += FeedItem.SignalCard(signal)
            if ((index + 1) % REMIX_EVERY == 0 && slot < mixes.size) {
                out += FeedItem.RemixCard(mixes[slot], slot)
                slot++
            }
        }
        return out
    }

    companion object {
        private const val PAGE_SIZE = 40
        private const val PREFETCH_DISTANCE = 8
        private const val REMIX_EVERY = 6
        private const val MAX_REMIX_CARDS = 5
        private const val COMBO_WINDOW_MS = 20_000L

        fun factory(c: AppContainer) = viewModelFactory {
            initializer {
                FeedViewModel(
                    signals = c.signalRepository,
                    vault = c.vaultRepository,
                    ledger = c.ledgerRepository,
                    prefs = c.prefs,
                    appScope = c.applicationScope,
                    network = c.network,
                )
            }
        }
    }
}
