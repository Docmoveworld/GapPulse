package com.gappulse.app.ui.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gappulse.app.domain.model.Category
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

private val CardShape = RoundedCornerShape(26.dp)

private val SLIDE_NAMES = listOf("The story", "The gap", "12-month twist")

/**
 * Inshorts-style card:
 *  - picture header (or a colour header when the source has no picture)
 *  - headline + source line
 *  - 3 slides you swipe left/right through: THE STORY · THE GAP · 12-MONTH TWIST
 *  - tap anywhere on the text to open the full detail page
 *  - three big thumb buttons
 * Swiping up/down still moves to the next card.
 */
@Composable
fun SignalCardView(
    signal: Signal,
    onOpen: () -> Unit,
    onSkip: () -> Unit,
    onPredict: () -> Unit,
    onGap: () -> Unit,
) {
    val colors = GapTheme.colors
    val scannable = GapTheme.reading == ReadingMode.SCANNABLE
    val accent = colors.accentFor(signal.category)
    val slides = rememberPagerState(pageCount = { SLIDE_NAMES.size })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(CardShape)
            .background(colors.card)
            .border(1.dp, colors.border, CardShape),
    ) {
        SignalHeader(
            signal = signal,
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (scannable) 0.34f else 0.27f)
                .clickable(onClick = onOpen),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (scannable) 0.66f else 0.73f)
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Text(
                signal.hook,
                color = colors.text,
                fontSize = if (scannable) 22.sp else 19.sp,
                lineHeight = if (scannable) 28.sp else 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpen),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                metaLine(signal),
                color = colors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))

            HorizontalPager(
                state = slides,
                pageSpacing = 16.dp,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onOpen),
                ) {
                    when (page) {
                        0 -> StorySlide(signal, accent, scannable)
                        1 -> GapSlide(signal, scannable)
                        else -> TwistSlide(signal)
                    }
                }
            }

            SlideIndicator(current = slides.currentPage, accent = accent)
            Spacer(Modifier.height(10.dp))

            val buttonHeight = if (scannable) 60 else 54
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                BigActionButton("SKIP", colors.cardRaised, colors.textMuted, Modifier.weight(1f), buttonHeight, onClick = onSkip)
                BigActionButton("PREDICT", colors.teal, colors.onAccent, Modifier.weight(1.3f), buttonHeight, onClick = onPredict)
                BigActionButton("GAP!", colors.amber, colors.onAccent, Modifier.weight(1.1f), buttonHeight, onClick = onGap)
            }
        }
    }
}

private fun metaLine(signal: Signal): String {
    val parts = mutableListOf(sourceLabel(signal.source), ageLabel(signal.publishedAt), "⚡ ${signal.velocity}")
    statusText(signal.status)?.let { parts += it }
    return parts.joinToString(" · ")
}

@Composable
private fun SlideLabel(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun StorySlide(signal: Signal, accent: Color, scannable: Boolean) {
    val colors = GapTheme.colors
    SlideLabel("THE STORY", accent)
    AnchoredText(
        text = signal.summary.ifBlank { signal.body }.ifBlank { signal.gapClue },
        color = colors.text.copy(alpha = 0.88f),
        anchorColor = colors.text,
        style = TextStyle(
            fontSize = if (scannable) 16.sp else 15.sp,
            lineHeight = if (scannable) 24.sp else 21.sp,
        ),
        maxLines = if (scannable) 7 else 9,
        anchor = scannable,
    )
}

@Composable
private fun GapSlide(signal: Signal, scannable: Boolean) {
    val colors = GapTheme.colors
    val urgent = signal.gapScore >= 70
    SlideLabel(if (urgent) "THE GAP · URGENT BOTTLENECK" else "THE GAP", if (urgent) colors.coral else colors.amber)
    Text(
        signal.gapClue,
        color = colors.text,
        fontSize = if (scannable) 17.sp else 15.sp,
        lineHeight = if (scannable) 24.sp else 21.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(12.dp))
    SlideLabel("STARTUP ANGLE", colors.amber)
    Text(
        signal.hypothesis,
        color = colors.amber,
        fontSize = if (scannable) 15.sp else 14.sp,
        lineHeight = 21.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TwistSlide(signal: Signal) {
    val colors = GapTheme.colors
    var revealed by rememberSaveable(signal.id) { mutableStateOf(false) }
    SlideLabel("12-MONTH GAP TWIST", colors.indigo)
    Text(
        "Where does the opportunity move if this trend keeps going?",
        color = colors.textMuted,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    Spacer(Modifier.height(10.dp))
    TwistReveal(
        revealed = revealed,
        label = "Tap to reveal the twist",
        body = signal.twist,
        accent = colors.indigo,
        maxLines = 5,
        onToggle = { revealed = !revealed },
    )
}

/** Dots + the current slide's name, so it's always clear where you are. */
@Composable
private fun SlideIndicator(current: Int, accent: Color) {
    val colors = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SLIDE_NAMES.indices.forEach { i ->
            Box(
                Modifier
                    .padding(end = 5.dp)
                    .size(width = if (i == current) 18.dp else 6.dp, height = 6.dp)
                    .background(if (i == current) accent else colors.border, RoundedCornerShape(3.dp))
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            SLIDE_NAMES[current.coerceIn(0, SLIDE_NAMES.lastIndex)],
            color = colors.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (current < SLIDE_NAMES.lastIndex) "swipe ← · tap to read" else "tap to read more",
            color = colors.textMuted,
            fontSize = 12.sp,
        )
    }
}

/**
 * Picture header shared by the card and the detail page. Shows the source's image when it has one;
 * otherwise a colour gradient with a big category symbol. Pills sit on a dark scrim at the bottom.
 */
@Composable
fun SignalHeader(signal: Signal, modifier: Modifier = Modifier) {
    val colors = GapTheme.colors
    val accent = colors.accentFor(signal.category)
    Box(
        modifier = modifier.background(
            Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), colors.cardRaised, colors.card))
        ),
    ) {
        Text(
            categorySymbol(signal.category),
            fontSize = 56.sp,
            color = accent,
            modifier = Modifier.align(Alignment.Center),
        )
        if (signal.imageUrl != null) {
            AsyncImage(
                model = signal.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        // Bottom scrim so pills stay readable on any photo.
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, colors.card.copy(alpha = 0.85f))))
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Pill(signal.category.label, accent)
            signal.fundingTag?.let { Pill(it, colors.amber) }
            signal.sector?.let { Pill(it, colors.text) }
            if (signal.aiEnriched) Pill("✨ AI", colors.indigo)
        }
    }
}

private fun categorySymbol(category: Category): String = when (category) {
    Category.QUANTUM_AI -> "⚛"
    Category.AI_CODE -> "⌨"
    Category.CUSTOMER_AI -> "💬"
    Category.DEFENSE_AI -> "🛡"
    Category.MARKET -> "💰"
    Category.PATENT -> "📜"
    Category.FORUM -> "🗣"
    Category.STARTUP_GAP -> "🧩"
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
        val h = if (scannable) 60 else 54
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
            Text(body, color = colors.text, fontSize = 15.sp, lineHeight = 21.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        } else {
            Text("✦ $label", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

fun statusText(status: SignalStatus): String? = when (status) {
    SignalStatus.NEW -> null
    SignalStatus.SKIPPED -> "skipped"
    SignalStatus.GAPPED -> "✓ in vault"
    SignalStatus.PREDICTED -> "✓ bet logged"
}
