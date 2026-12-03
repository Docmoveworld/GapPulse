package com.gappulse.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gappulse.app.domain.model.LedgerStats
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.Caption
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Hairline
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.theme.GapTheme

@Composable
fun LedgerScreen(vm: LedgerViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = GapTheme.colors
    val haptics = LocalHapticFeedback.current

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)) {
            Text("Predictions", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            StatsLine(state.stats)
        }
        Hairline()

        val active = state.active
        when {
            active == null -> CenterMessage("Loading", "")
            active.isEmpty() && state.resolved.isEmpty() -> CenterMessage(
                title = "No predictions yet",
                body = "Tap Predict on any post and pick 3M, 6M or 1Y. Come back to call it, and watch your hit rate.",
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { ListHeading("Active", active.size) }
                if (active.isEmpty()) {
                    item { Caption("Nothing open right now.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                }
                items(active, key = { it.id }) { p ->
                    ActiveRow(
                        p = p,
                        onHit = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.onIntent(LedgerIntent.Hit(p.id))
                        },
                        onMiss = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.onIntent(LedgerIntent.Miss(p.id))
                        },
                        onExtend = { vm.onIntent(LedgerIntent.Extend(p.id)) },
                    )
                    Hairline()
                }
                if (state.resolved.isNotEmpty()) {
                    item { ListHeading("Resolved", state.resolved.size) }
                    items(state.resolved, key = { "r${it.id}" }) { p ->
                        ResolvedRow(p)
                        Hairline()
                    }
                }
            }
        }
    }
}

/** Profile-style stats: bold number, muted label. */
@Composable
private fun StatsLine(stats: LedgerStats) {
    val c = GapTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Stat(stats.hitRatePercent?.let { "$it%" } ?: "–", "hit rate", c.text)
        Stat("${stats.open}", "active", c.text)
        Stat("${stats.hits}", "hits", c.text)
        Stat("${stats.misses}", "misses", c.text)
        if (stats.overdue > 0) Stat("${stats.overdue}", "due", c.danger)
    }
}

@Composable
private fun Stat(value: String, label: String, valueColor: Color) {
    val c = GapTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(value) }
            withStyle(SpanStyle(color = c.textMuted)) { append(" $label") }
        },
        fontSize = 15.sp,
    )
}

@Composable
private fun ListHeading(title: String, count: Int) {
    val c = GapTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
    ) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(8.dp))
        Text("$count", color = c.textMuted, fontSize = 15.sp)
    }
}

@Composable
private fun ActiveRow(p: Prediction, onHit: () -> Unit, onMiss: () -> Unit, onExtend: () -> Unit) {
    val c = GapTheme.colors
    val daysLeft = ((p.dueAt - System.currentTimeMillis()) / 86_400_000L).toInt()
    val due = when {
        daysLeft < 0 -> "Due · time to call it"
        daysLeft == 0 -> "Due today"
        else -> "$daysLeft days left"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.horizon.label, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                " · $due" + if (p.extendCount > 0) " · extended ${p.extendCount}×" else "",
                color = if (daysLeft <= 0) c.danger else c.textMuted,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(p.claim, color = c.text, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, maxLines = 3)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PillButton("Hit", ButtonKind.Primary, Modifier.weight(1f), 40, onClick = onHit)
            PillButton("Miss", ButtonKind.Outline, Modifier.weight(1f), 40, onClick = onMiss)
            PillButton("Extend", ButtonKind.Ghost, Modifier.weight(1f), 40, onClick = onExtend)
        }
    }
}

@Composable
private fun ResolvedRow(p: Prediction) {
    val c = GapTheme.colors
    val hit = p.outcome == Outcome.HIT
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (hit) "✓" else "✕", color = if (hit) c.success else c.danger, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Text(
            p.claim,
            color = c.text,
            fontSize = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(p.horizon.label, color = c.textMuted, fontSize = 13.sp)
    }
}
