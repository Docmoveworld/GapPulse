package com.gappulse.app.ui.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.Hairline
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.components.Tag
import com.gappulse.app.ui.components.TagRow
import com.gappulse.app.ui.theme.GapTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FMT = DateTimeFormatter.ofPattern("h:mm a · d MMM yyyy", Locale.getDefault())

/**
 * Full-screen post page, like opening a post on X: back bar, header, full headline, photo,
 * the whole text, then the gap / startup angle / twist, metrics and "Read full article".
 * Sticky Skip / Predict / Save gap at the bottom. Back returns to the same card.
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
    val c = GapTheme.colors
    val comfy = GapTheme.reading == ReadingMode.SCANNABLE
    val bodySize = if (comfy) 17 else 15
    val bodyLine = if (comfy) 26 else 22

    Surface(color = c.canvas, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(53.dp).padding(horizontal = 4.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = c.text)
                }
                Spacer(Modifier.width(12.dp))
                Text("Post", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Hairline()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(14.dp))
                PostHeader(signal)
                Spacer(Modifier.height(14.dp))
                Text(
                    signal.title,
                    color = c.text,
                    fontSize = if (comfy) 24.sp else 21.sp,
                    lineHeight = if (comfy) 31.sp else 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (signal.imageUrl != null) {
                    Spacer(Modifier.height(14.dp))
                    SignalMedia(signal, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }

                if (aiWriting) {
                    Spacer(Modifier.height(14.dp))
                    Text("✨ Writing an AI summary…", color = c.accent, fontSize = 15.sp)
                }

                if (signal.aiEnriched) {
                    Section("Summary", signal.summary, bodySize, bodyLine, badge = "✨ AI")
                    Section("From the source", signal.body, bodySize, bodyLine, muted = true)
                } else {
                    Section("The story", signal.body.ifBlank { signal.summary }.ifBlank { signal.gapClue }, bodySize, bodyLine)
                }
                Section(
                    "The gap",
                    signal.gapClue,
                    bodySize,
                    bodyLine,
                    badge = if (signal.gapScore >= 70) "Urgent" else null,
                    badgeColor = c.danger,
                )
                Section("Startup angle", signal.hypothesis, bodySize, bodyLine)
                Section("12-month twist", signal.twist, bodySize, bodyLine, boxed = true)

                val tags = listOfNotNull(signal.fundingTag) + signal.tags.take(6)
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    TagRow {
                        signal.fundingTag?.let { Tag(it, dot = c.success, textColor = c.text) }
                        signal.tags.take(6).forEach { Tag("#$it") }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    Instant.ofEpochMilli(signal.publishedAt).atZone(ZoneId.systemDefault()).format(DATE_FMT),
                    color = c.textMuted,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(12.dp))
                Hairline()
                MetricsRow(signal)
                Spacer(Modifier.height(10.dp))
                Hairline()
                Spacer(Modifier.height(16.dp))
                PillButton(
                    text = "Read full article ↗",
                    kind = ButtonKind.Outline,
                    modifier = Modifier.fillMaxWidth(),
                    height = 48,
                    onClick = onReadFull,
                )
                Spacer(Modifier.height(24.dp))
            }

            // Sticky actions
            Hairline()
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.canvas)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                PillButton("Skip", ButtonKind.Ghost, Modifier.weight(0.9f), 48, onClick = onSkip)
                PillButton("Predict", ButtonKind.Outline, Modifier.weight(1.1f), 48, onClick = onPredict)
                PillButton("Save gap", ButtonKind.Primary, Modifier.weight(1.2f), 48, onClick = onGap)
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    text: String,
    size: Int,
    line: Int,
    badge: String? = null,
    badgeColor: Color? = null,
    muted: Boolean = false,
    boxed: Boolean = false,
) {
    if (text.isBlank()) return
    val c = GapTheme.colors
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Text(badge, color = badgeColor ?: c.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(Modifier.height(6.dp))
    val body = @Composable {
        Text(
            text,
            color = if (muted) c.textMuted else c.text,
            fontSize = size.sp,
            lineHeight = line.sp,
        )
    }
    if (boxed) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(c.raised, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) { body() }
    } else {
        body()
    }
}
