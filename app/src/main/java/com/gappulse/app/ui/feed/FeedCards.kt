package com.gappulse.app.ui.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.model.SignalStatus
import com.gappulse.app.ui.components.AnchoredText
import com.gappulse.app.ui.components.BigActionButton
import com.gappulse.app.ui.components.LinkText
import com.gappulse.app.ui.components.Pill
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.sourceLabel
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.theme.accentFor

private val CardShape = RoundedCornerShape(28.dp)

/**
 * One snap card: category + funding + velocity pills, bold hook, 2-line gap clue,
 * one-line hypothesis, tap-to-reveal 12-month twist, and three big thumb buttons.
 */
@Composable
fun SignalCardView(
    signal: Signal,
    onSkip: () -> Unit,
    onPredict: () -> Unit,
    onGap: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = GapTheme.colors
    val scannable = GapTheme.reading == ReadingMode.SCANNABLE
    val accent = colors.accentFor(signal.category)
    var revealed by rememberSaveable(signal.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(CardShape)
            .background(colors.card)
            .border(1.dp, colors.border, CardShape)
            .padding(if (scannable) 22.dp else 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(signal.category.label, accent)
            signal.fundingTag?.let { Pill(it, colors.amber) }
            signal.sector?.let { Pill(it, colors.textMuted) }
            Pill("⚡ ${signal.velocity}", if (signal.velocity >= 70) colors.teal else colors.textMuted)
            if (signal.gapScore >= 70) Pill("BOTTLENECK", colors.coral)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${sourceLabel(signal.source)} · ${ageLabel(signal.publishedAt)}",
            color = colors.textMuted,
            fontSize = 12.sp,
        )

        Spacer(Modifier.weight(1f))

        Text(
            signal.hook,
            color = colors.text,
            fontSize = if (scannable) 26.sp else 21.sp,
            lineHeight = if (scannable) 32.sp else 26.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(if (scannable) 14.dp else 8.dp))

        // Gap clue with an accent rail on the left: the "where it hurts" line.
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accent.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(10.dp))
            AnchoredText(
                text = signal.gapClue,
                color = colors.textMuted,
                anchorColor = colors.text,
                style = TextStyle(
                    fontSize = if (scannable) 17.sp else 15.sp,
                    lineHeight = if (scannable) 24.sp else 20.sp,
                ),
                maxLines = if (scannable) 2 else 3,
                anchor = scannable,
            )
        }
        Spacer(Modifier.height(if (scannable) 12.dp else 8.dp))
        AnchoredText(
            text = signal.hypothesis,
            color = colors.amber.copy(alpha = 0.9f),
            anchorColor = colors.amber,
            style = TextStyle(fontSize = if (scannable) 16.sp else 14.sp, lineHeight = 21.sp),
            maxLines = 2,
            anchor = scannable,
        )
        Spacer(Modifier.height(12.dp))

        TwistReveal(
            revealed = revealed,
            label = "Tap to reveal the 12-month gap twist",
            body = signal.twist,
            accent = colors.indigo,
            onToggle = { revealed = !revealed },
        )

        if (!scannable && signal.tags.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                signal.tags.take(4).joinToString("  ") { "#$it" },
                color = colors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LinkText("↗ open source", colors.teal, onOpen)

        Spacer(Modifier.weight(1f))

        statusText(signal.status)?.let {
            Text(it, color = colors.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
        }
        val buttonHeight = if (scannable) 64 else 56
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BigActionButton("SKIP", colors.cardRaised, colors.textMuted, Modifier.weight(1f), buttonHeight, onClick = onSkip)
            BigActionButton("PREDICT", colors.teal, colors.onAccent, Modifier.weight(1.3f), buttonHeight, onClick = onPredict)
            BigActionButton("GAP!", colors.amber, colors.onAccent, Modifier.weight(1.1f), buttonHeight, onClick = onGap)
        }
    }
}

/** Occasional card in the feed that mashes two saved gaps together. */
@Composable
fun RemixCardView(
    remix: Remix,
    onSkip: () -> Unit,
    onSave: () -> Unit,
    onCopyPrompt: () -> Unit,
) {
    val colors = GapTheme.colors
    val scannable = GapTheme.reading == ReadingMode.SCANNABLE
    var revealed by rememberSaveable(remix.a.id, remix.b.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(CardShape)
            .background(colors.card)
            .border(1.5.dp, colors.indigo.copy(alpha = 0.6f), CardShape)
            .padding(if (scannable) 22.dp else 16.dp),
    ) {
        Pill("🔀 2-GAP MASHUP", colors.indigo)
        Spacer(Modifier.weight(1f))
        Text(
            remix.title,
            color = colors.text,
            fontSize = if (scannable) 26.sp else 21.sp,
            lineHeight = if (scannable) 32.sp else 26.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        Text(remix.pitch, color = colors.textMuted, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        GapLine("A", remix.a.title, colors.amber)
        GapLine("B", remix.b.title, colors.amber)
        Spacer(Modifier.height(12.dp))
        TwistReveal(
            revealed = revealed,
            label = "Tap to see the AI prompt",
            body = remix.prompt,
            accent = colors.indigo,
            maxLines = 9,
            onToggle = { revealed = !revealed },
        )
        if (revealed) LinkText("COPY PROMPT", colors.indigo, onCopyPrompt)
        Spacer(Modifier.weight(1f))
        val h = if (scannable) 64 else 56
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BigActionButton("SKIP", colors.cardRaised, colors.textMuted, Modifier.weight(1f), h, onClick = onSkip)
            BigActionButton("SAVE MASHUP", colors.indigo, colors.onAccent, Modifier.weight(2f), h, onClick = onSave)
        }
    }
}

@Composable
private fun GapLine(label: String, text: String, color: Color) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text("$label ", color = color, fontWeight = FontWeight.Black, fontSize = 14.sp)
        Text(text, color = GapTheme.colors.textMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Curiosity hook: hidden until tapped. */
@Composable
fun TwistReveal(
    revealed: Boolean,
    label: String,
    body: String,
    accent: Color,
    maxLines: Int = 3,
    onToggle: () -> Unit,
) {
    val colors = GapTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (revealed) accent.copy(alpha = 0.12f) else colors.cardRaised)
            .border(1.dp, accent.copy(alpha = if (revealed) 0.5f else 0.25f), shape)
            .clickable(onClick = onToggle)
            .defaultMinSize(minHeight = 48.dp)
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (revealed) {
            Text(body, color = colors.text, fontSize = 14.sp, lineHeight = 20.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        } else {
            Text("✦ $label", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun statusText(status: SignalStatus): String? = when (status) {
    SignalStatus.NEW -> null
    SignalStatus.SKIPPED -> "SKIPPED"
    SignalStatus.GAPPED -> "✓ SAVED TO GAP VAULT"
    SignalStatus.PREDICTED -> "✓ BET LOGGED"
}
