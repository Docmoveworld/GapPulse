package com.gappulse.app.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gappulse.app.AppContainer
import com.gappulse.app.data.export.ExportFormat
import com.gappulse.app.data.export.Exporter
import com.gappulse.app.data.repository.VaultRepository
import com.gappulse.app.domain.model.FitTag
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.remix.RemixGenerator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickDraft(val text: String = "", val fits: Set<FitTag> = emptySet())

data class VaultState(
    /** All gaps (null while loading). */
    val gaps: List<Gap>? = null,
    /** Gaps after the fit-tag filter. */
    val visible: List<Gap> = emptyList(),
    val fitFilter: FitTag? = null,
    val mixMode: Boolean = false,
    val selected: List<Long> = emptyList(),
    val remix: Remix? = null,
    val quick: QuickDraft? = null,
)

sealed interface VaultIntent {
    data class SetFitFilter(val fit: FitTag?) : VaultIntent
    data object ToggleMixMode : VaultIntent
    data class Select(val gap: Gap) : VaultIntent
    data object DismissRemix : VaultIntent
    data object SaveRemix : VaultIntent
    data class UpdateNote(val id: Long, val note: String) : VaultIntent
    data class ToggleFit(val gap: Gap, val fit: FitTag) : VaultIntent
    data class Delete(val id: Long) : VaultIntent
    data object OpenQuick : VaultIntent
    data class QuickText(val text: String) : VaultIntent
    data class QuickToggleFit(val fit: FitTag) : VaultIntent
    data object SaveQuick : VaultIntent
    data object DismissQuick : VaultIntent
}

class VaultViewModel(
    private val vault: VaultRepository,
    private val exporter: Exporter,
) : ViewModel() {

    private val fitFilter = MutableStateFlow<FitTag?>(null)
    private val mixMode = MutableStateFlow(false)
    private val selected = MutableStateFlow<List<Long>>(emptyList())
    private val remix = MutableStateFlow<Remix?>(null)
    private val quick = MutableStateFlow<QuickDraft?>(null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val mixState = combine(mixMode, selected, remix) { m, s, r -> Triple(m, s, r) }

    val state: StateFlow<VaultState> =
        combine(vault.observeGaps(), fitFilter, mixState, quick) { gaps, fit, mix, q ->
            VaultState(
                gaps = gaps,
                visible = if (fit == null) gaps else gaps.filter { fit.label in it.tags },
                fitFilter = fit,
                mixMode = mix.first,
                selected = mix.second,
                remix = mix.third,
                quick = q,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultState())

    fun onIntent(intent: VaultIntent) {
        when (intent) {
            is VaultIntent.SetFitFilter -> fitFilter.value = intent.fit

            VaultIntent.ToggleMixMode -> {
                mixMode.value = !mixMode.value
                selected.value = emptyList()
            }

            is VaultIntent.Select -> {
                if (!mixMode.value) return
                val current = selected.value
                val next = if (intent.gap.id in current) current - intent.gap.id else current + intent.gap.id
                if (next.size == 2) {
                    val gaps = state.value.gaps.orEmpty()
                    val a = gaps.firstOrNull { it.id == next[0] }
                    val b = gaps.firstOrNull { it.id == next[1] }
                    if (a != null && b != null) remix.value = RemixGenerator.remix(a, b)
                    mixMode.value = false
                    selected.value = emptyList()
                } else {
                    selected.value = next
                }
            }

            VaultIntent.DismissRemix -> remix.value = null

            VaultIntent.SaveRemix -> {
                val r = remix.value ?: return
                remix.value = null
                viewModelScope.launch {
                    val result = vault.saveRemix(r)
                    _messages.send(if (result.alreadySaved) "Mashup already saved" else "Mashup saved")
                }
            }

            is VaultIntent.UpdateNote -> viewModelScope.launch { vault.updateNote(intent.id, intent.note) }

            is VaultIntent.ToggleFit -> viewModelScope.launch {
                val label = intent.fit.label
                val tags = intent.gap.tags
                vault.setTags(intent.gap.id, if (label in tags) tags - label else tags + label)
            }

            is VaultIntent.Delete -> viewModelScope.launch {
                vault.delete(intent.id)
                _messages.send("Gap removed")
            }

            VaultIntent.OpenQuick -> quick.value = QuickDraft(fits = setOfNotNull(fitFilter.value))

            is VaultIntent.QuickText -> quick.value = quick.value?.copy(text = intent.text.take(280))

            is VaultIntent.QuickToggleFit -> quick.value = quick.value?.let { q ->
                q.copy(fits = if (intent.fit in q.fits) q.fits - intent.fit else q.fits + intent.fit)
            }

            VaultIntent.SaveQuick -> {
                val q = quick.value ?: return
                if (q.text.isBlank()) return
                quick.value = null
                viewModelScope.launch {
                    vault.quickCapture(q.text, q.fits.toList())
                    _messages.send("Gap captured")
                }
            }

            VaultIntent.DismissQuick -> quick.value = null
        }
    }

    fun exportFileName(format: ExportFormat): String = exporter.suggestedFileName(format)

    suspend fun buildExport(format: ExportFormat): String = exporter.export(format)

    fun notify(message: String) {
        _messages.trySend(message)
    }

    companion object {
        fun factory(c: AppContainer) = viewModelFactory {
            initializer { VaultViewModel(c.vaultRepository, c.exporter) }
        }
    }
}
