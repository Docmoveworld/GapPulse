package com.gappulse.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gappulse.app.domain.model.LedgerStats
import com.gappulse.app.domain.model.Outcome
import com.gappulse.app.domain.model.Prediction
import com.gappulse.app.ui.components.BigActionButton
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Pill
import com.gappulse.app.ui.components.SectionLabel
import com.gappulse.app.ui.theme.GapTheme

@Composable
fun LedgerScreen(vm: LedgerViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = GapTheme.colors
    val haptics = LocalHapticFeedback.current

    Column(Modifier.fillMaxSize()) {
        Text(
            "Prediction Ledger",
            color = colors.text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 10.dp),
        )
        StatsRow(state.stats)
        Spacer(Modifier.height(12.dp))

        val active = state.active
        when {
            active == null -> CenterMessage("Loading bets…", "")
            active.isEmpty() && state.resolved.isEmpty() -> CenterMessage(
                title = "No bets yet",
                body = "Tap PREDICT on any signal and pick 3M, 6M or 1Y. Come back to call HIT or MISS and train your instincts.",
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { SectionLabel("ACTIVE BETS · ${active.size}", Modifier.padding(start = 4.dp, top = 4.dp)) }
                if (active.isEmpty()) {
                    item {
                        Text(
                            "Nothing open. Go place a bet.",
                            color = colors.textMuted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
                items(active, key = { it.id }) { p ->
                    ActiveBetCard(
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
                }
                if (state.resolved.isNotEmpty()) {
                    item { SectionLabel("RESOLVED · ${state.resolved.size}", Modifier.padding(start = 4.dp, top = 12.dp)) }
                    items(state.resolved, key = { "r${it.id}" }) { p -> ResolvedRow(p) }
                }
            }
        }
    }
}

@Composable
private fun StatsRow(stats: LedgerStats) {
    val colors = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StatTile(
            label = "HIT RATE",
            value = stats.hitRatePercent?.let { "$it%" } ?: "–",
            sub = if (stats.resolved == 0) "no calls yet" else "${stats.hits} of ${stats.resolved}",
            color = colors.teal,
            modifier = Modifier.weight(1.3f),
        )
        StatTile(
            label = "ACTIVE",
            value = stats.open.toString(),
            sub = if (stats.overdue > 0) "${stats.overdue} due" else "on the clock",
            color = if (stats.overdue > 0) colors.coral else colors.text,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = "RESOLVED",
            value = stats.resolved.toString(),
            sub = "${stats.hits} hit · ${stats.misses} miss",
            color = colors.text,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, sub: String, color: Color, modifier: Modifier) {
    val colors = GapTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape)
            .padding(12.dp),
    ) {
        SectionLabel(label)
        Spacer(Modifier.height(4.dp))
        Text(value, color = color, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Text(sub, color = colors.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActiveBetCard(p: Prediction, onHit: () -> Unit, onMiss: () -> Unit, onExtend: () -> Unit) {
    val colors = GapTheme.colors
    val shape = RoundedCornerShape(22.dp)
    val daysLeft = ((p.dueAt - System.currentTimeMillis()) / 86_400_000L).toInt()
    val overdue = daysLeft < 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(1.dp, if (overdue) colors.coral.copy(alpha = 0.6f) else colors.border, shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(p.horizon.label, colors.teal)
            Pill(
                when {
                    overdue -> "DUE · call it"
                    daysLeft == 0 -> "due today"
                    else -> "${daysLeft}d left"
                },
                if (overdue || daysLeft == 0) colors.coral else colors.textMuted,
            )
            if (p.extendCount > 0) Pill("extended x${p.extendCount}", colors.textMuted)
        }
        Spacer(Modifier.height(10.dp))
        Text(p.claim, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp, maxLines = 3)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BigActionButton("HIT", colors.teal, colors.onAccent, Modifier.weight(1f), 52, onClick = onHit)
            BigActionButton("MISS", colors.cardRaised, colors.coral, Modifier.weight(1f), 52, onClick = onMiss)
            BigActionButton("EXTEND", colors.cardRaised, colors.indigo, Modifier.weight(1.2f), 52, onClick = onExtend)
        }
    }
}

@Composable
private fun ResolvedRow(p: Prediction) {
    val colors = GapTheme.colors
    val hit = p.outcome == Outcome.HIT
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (hit) "✓" else "✗", color = if (hit) colors.teal else colors.coral, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(12.dp))
        Text(p.claim, color = colors.textMuted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(p.horizon.label, color = colors.textMuted, fontSize = 12.sp)
    }
}
