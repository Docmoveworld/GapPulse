package com.gappulse.app.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gappulse.app.AppContainer
import com.gappulse.app.data.repository.LedgerRepository
import com.gappulse.app.domain.model.LedgerStats
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LedgerState(
    val active: List<Prediction>? = null,
    val resolved: List<Prediction> = emptyList(),
    val stats: LedgerStats = LedgerStats(0, 0, 0, 0),
)

sealed interface LedgerIntent {
    data class Hit(val id: Long) : LedgerIntent
    data class Miss(val id: Long) : LedgerIntent
    data class Extend(val id: Long) : LedgerIntent
}

class LedgerViewModel(private val ledger: LedgerRepository) : ViewModel() {

    val state: StateFlow<LedgerState> = ledger.observe()
        .map { all ->
            val now = System.currentTimeMillis()
            val active = all.filter { it.outcome == Outcome.OPEN }
            val resolved = all.filter { it.outcome != Outcome.OPEN }.sortedByDescending { it.resolvedAt ?: 0L }
            LedgerState(
                active = active,
                resolved = resolved,
                stats = LedgerStats(
                    open = active.size,
                    hits = resolved.count { it.outcome == Outcome.HIT },
                    misses = resolved.count { it.outcome == Outcome.MISS },
                    overdue = active.count { it.dueAt < now },
                ),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerState())

    fun onIntent(intent: LedgerIntent) {
        viewModelScope.launch {
            when (intent) {
                is LedgerIntent.Hit -> ledger.resolve(intent.id, hit = true)
                is LedgerIntent.Miss -> ledger.resolve(intent.id, hit = false)
                is LedgerIntent.Extend -> ledger.extend(intent.id)
            }
        }
    }

    companion object {
        fun factory(c: AppContainer) = viewModelFactory {
            initializer { LedgerViewModel(c.ledgerRepository) }
        }
    }
}
