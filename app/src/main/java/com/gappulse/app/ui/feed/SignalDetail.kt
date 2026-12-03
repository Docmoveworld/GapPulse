package com.gappulse.app.ui.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.ui.components.BigActionButton
import com.gappulse.app.ui.components.Pill
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.sourceLabel
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.theme.accentFor

/**
 * Full-screen "read more" page for one signal: big picture, full title, the whole text,
 * the gap, startup angle and 12-month twist, plus "Read full article" and the same actions.
 * Back (gesture, button or arrow) returns to the same card.
 */
@Composable
fun SignalDetail(
    signal: Signal,
    aiWriting: Boolean,
    onClose: () -> Unit,
    onReadFull: () -> Unit,
    onSkip: () -> Unit,
    onPredict: () -> Unit,
    onGap: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val colors = GapTheme.colors
    val scannable = GapTheme.reading == ReadingMode.SCANNABLE
    val accent = colors.accentFor(signal.category)
    val bodySize = if (scannable) 17.sp else 15.sp
    val bodyLine = if (scannable) 27.sp else 22.sp

    Surface(color = colors.canvas, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box {
                    SignalHeader(signal, Modifier.fillMaxWidth().height(230.dp))
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .padding(10.dp)
                            .background(colors.canvas.copy(alpha = 0.7f), CircleShape),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.text)
                    }
                }

                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        signal.title,
                        color = colors.text,
                        fontSize = if (scannable) 26.sp else 22.sp,
                        lineHeight = if (scannable) 33.sp else 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        listOfNotNull(
                            sourceLabel(signal.source),
                            ageLabel(signal.publishedAt),
                            statusText(signal.status),
                            if (signal.aiEnriched) "✨ AI-written" else null,
                        ).joinToString(" · "),
                        color = colors.textMuted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Pill("⚡ momentum ${signal.velocity}", if (signal.velocity >= 70) colors.teal else colors.textMuted)
                        Pill("✦ novelty ${signal.novelty}", colors.indigo)
                        Pill("gap ${signal.gapScore}", if (signal.gapScore >= 70) colors.coral else colors.amber)
                    }

                    if (aiWriting) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "✨ AI is writing a better summary… (a few seconds)",
                            color = colors.indigo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (signal.aiEnriched) {
                        Section(
                            title = "THE STORY · AI SUMMARY",
                            color = accent,
                            text = signal.summary,
                            textColor = colors.text,
                            size = bodySize.value,
                            line = bodyLine.value,
                        )
                        Section(
                            title = "FROM THE SOURCE",
                            color = colors.textMuted,
                            text = signal.body,
                            textColor = colors.text.copy(alpha = 0.85f),
                            size = bodySize.value,
                            line = bodyLine.value,
                        )
                    } else {
                        Section(
                            title = "THE STORY",
                            color = accent,
                            text = signal.body.ifBlank { signal.summary }.ifBlank { signal.gapClue },
                            textColor = colors.text,
                            size = bodySize.value,
                            line = bodyLine.value,
                        )
                    }
                    Section(
                        title = if (signal.gapScore >= 70) "THE GAP · URGENT BOTTLENECK" else "THE GAP",
                        color = if (signal.gapScore >= 70) colors.coral else colors.amber,
                        text = signal.gapClue,
                        textColor = colors.text,
                        size = bodySize.value,
                        line = bodyLine.value,
                        bold = true,
                    )
                    Section(
                        title = "STARTUP ANGLE",
                        color = colors.amber,
                        text = signal.hypothesis,
                        textColor = colors.amber,
                        size = bodySize.value,
                        line = bodyLine.value,
                    )
                    Section(
                        title = "12-MONTH GAP TWIST",
                        color = colors.indigo,
                        text = signal.twist,
                        textColor = colors.text,
                        size = bodySize.value,
                        line = bodyLine.value,
                        boxed = true,
                    )
                    if (signal.tags.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            signal.tags.take(8).joinToString("   ") { "#$it" },
                            color = colors.textMuted,
                            fontSize = 13.sp,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    BigActionButton(
                        text = "READ FULL ARTICLE ↗",
                        container = colors.cardRaised,
                        content = colors.teal,
                        modifier = Modifier.fillMaxWidth(),
                        height = 56,
                        onClick = onReadFull,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Sticky actions, same as on the card.
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                BigActionButton("SKIP", colors.cardRaised, colors.textMuted, Modifier.weight(1f), 58, onClick = onSkip)
                BigActionButton("PREDICT", colors.teal, colors.onAccent, Modifier.weight(1.3f), 58, onClick = onPredict)
                BigActionButton("GAP!", colors.amber, colors.onAccent, Modifier.weight(1.1f), 58, onClick = onGap)
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    color: Color,
    text: String,
    textColor: Color,
    size: Float,
    line: Float,
    bold: Boolean = false,
    boxed: Boolean = false,
) {
    if (text.isBlank()) return
    Spacer(Modifier.height(22.dp))
    Text(title, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
    Spacer(Modifier.height(8.dp))
    val body = @Composable {
        Text(
            text,
            color = textColor,
            fontSize = size.sp,
            lineHeight = line.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
    if (boxed) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) { body() }
    } else {
        body()
    }
}
