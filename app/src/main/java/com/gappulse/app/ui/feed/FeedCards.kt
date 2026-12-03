package com.gappulse.app.ui.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.model.Signal
import com.gappulse.app.domain.model.SignalStatus
import com.gappulse.app.ui.components.AnchoredText
import com.gappulse.app.ui.components.Avatar
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.LinkText
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.components.Tag
import com.gappulse.app.ui.components.TagRow
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.sourceLabel
import com.gappulse.app.ui.components.sourceMonogram
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.theme.dotFor

private val CardShape = RoundedCornerShape(20.dp)
private val MediaShape = RoundedCornerShape(16.dp)

private val SLIDE_NAMES = listOf("The story", "The gap", "12-month twist")

/**
 * A signal as an X-style post, one per screen:
 *  avatar + source + time · bold headline · picture (only if the source has one)
 *  · 3 swipeable slides (story / gap / twist) · quiet metrics row · Skip / Predict / Save gap.
 * Tap the headline, picture or text to open the full page.
 */
@Composable
fun SignalCardView(
    signal: Signal,
    onOpen: () -> Unit,
    onSkip: () -> Unit,
    onPredict: () -> Unit,
    onGap: () -> Unit,
) {
    val c = GapTheme.colors
    val comfy = GapTheme.reading == ReadingMode.SCANNABLE
    val slides = rememberPagerState(pageCount = { SLIDE_NAMES.size })
    val hasImage = signal.imageUrl != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(CardShape)
            .background(c.surface)
            .border(1.dp, c.border, CardShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        PostHeader(signal)
        Spacer(Modifier.height(10.dp))
        Text(
            signal.hook,
            color = c.text,
            fontSize = if (comfy) 21.sp else 18.sp,
            lineHeight = if (comfy) 27.sp else 23.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = onOpen),
        )
        Spacer(Modifier.height(12.dp))

        if (hasImage) {
            SignalMedia(
                signal,
                Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .clickable(onClick = onOpen),
            )
            Spacer(Modifier.height(12.dp))
        }

        HorizontalPager(
            state = slides,
            pageSpacing = 20.dp,
            modifier = Modifier.fillMaxWidth().weight(if (hasImage) 0.58f else 1f),
        ) { page ->
            Column(Modifier.fillMaxSize().clickable(onClick = onOpen)) {
                when (page) {
                    0 -> StorySlide(signal, comfy)
                    1 -> GapSlide(signal, comfy)
                    else -> TwistSlide(signal, comfy)
                }
            }
        }

        SlideIndicator(current = slides.currentPage)
        MetricsRow(signal)
        Spacer(Modifier.height(10.dp))

        val h = if (comfy) 48 else 44
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PillButton("Skip", ButtonKind.Ghost, Modifier.weight(0.9f), h, onClick = onSkip)
            PillButton("Predict", ButtonKind.Outline, Modifier.weight(1.1f), h, onClick = onPredict)
            PillButton("Save gap", ButtonKind.Primary, Modifier.weight(1.2f), h, onClick = onGap)
        }
    }
}

/** Avatar · Source · time, with the category and AI badge underneath, like a post header. */
@Composable
fun PostHeader(signal: Signal) {
    val c = GapTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(sourceMonogram(signal.source), c.dotFor(signal.category))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sourceLabel(signal.source),
                    color = c.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    " · ${ageLabel(signal.publishedAt)}",
                    color = c.textMuted,
                    fontSize = 15.sp,
                    maxLines = 1,
                )
            }
            Text(
                listOfNotNull(signal.category.label.lowercase().replaceFirstChar { it.uppercase() }, signal.sector)
                    .joinToString(" · "),
                color = c.textMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (signal.aiEnriched) Tag("✨ AI", textColor = c.accent)
    }
}

/** Rounded media like an X post photo. Only rendered when the source supplied an image. */
@Composable
fun SignalMedia(signal: Signal, modifier: Modifier = Modifier) {
    val c = GapTheme.colors
    Box(
        modifier = modifier
            .clip(MediaShape)
            .background(c.raised)
            .border(1.dp, c.border, MediaShape),
    ) {
        AsyncImage(
            model = signal.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun SlideLabel(text: String, color: Color = GapTheme.colors.textMuted) {
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun StorySlide(signal: Signal, comfy: Boolean) {
    val c = GapTheme.colors
    SlideLabel("The story")
    AnchoredText(
        text = signal.summary.ifBlank { signal.body }.ifBlank { signal.gapClue },
        color = c.text,
        style = TextStyle(fontSize = if (comfy) 16.sp else 15.sp, lineHeight = if (comfy) 23.sp else 20.sp),
        maxLines = if (comfy) 8 else 10,
        anchor = comfy,
    )
}

@Composable
private fun GapSlide(signal: Signal, comfy: Boolean) {
    val c = GapTheme.colors
    val urgent = signal.gapScore >= 70
    Row(verticalAlignment = Alignment.CenterVertically) {
        SlideLabel("The gap")
        if (urgent) {
            Spacer(Modifier.width(8.dp))
            Text("Urgent", color = c.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Text(
        signal.gapClue,
        color = c.text,
        fontSize = if (comfy) 16.sp else 15.sp,
        lineHeight = if (comfy) 23.sp else 20.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(14.dp))
    SlideLabel("Startup angle")
    Text(
        signal.hypothesis,
        color = c.text,
        fontSize = if (comfy) 16.sp else 15.sp,
        lineHeight = if (comfy) 23.sp else 20.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
    if (signal.fundingTag != null) {
        Spacer(Modifier.height(12.dp))
        TagRow { Tag(signal.fundingTag, dot = c.success, textColor = c.text) }
    }
}

@Composable
private fun TwistSlide(signal: Signal, comfy: Boolean) {
    val c = GapTheme.colors
    var revealed by rememberSaveable(signal.id) { mutableStateOf(false) }
    SlideLabel("12-month twist")
    Text(
        "Where does the opportunity move if this trend holds?",
        color = c.text,
        fontSize = if (comfy) 16.sp else 15.sp,
        lineHeight = if (comfy) 23.sp else 20.sp,
    )
    Spacer(Modifier.height(12.dp))
    TwistReveal(
        revealed = revealed,
        label = "Reveal the twist",
        body = signal.twist,
        maxLines = 5,
        onToggle = { revealed = !revealed },
    )
}

/** Small dots + current slide name. */
@Composable
private fun SlideIndicator(current: Int) {
    val c = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SLIDE_NAMES.indices.forEach { i ->
            Box(
                Modifier
                    .padding(end = 5.dp)
                    .size(6.dp)
                    .background(if (i == current) c.text else c.border, CircleShape)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            SLIDE_NAMES[current.coerceIn(0, SLIDE_NAMES.lastIndex)],
            color = c.textMuted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (current < SLIDE_NAMES.lastIndex) "Swipe for more" else "Tap to read",
            color = c.textMuted,
            fontSize = 13.sp,
        )
    }
}

/** Quiet stats row, like the counts under a post. */
@Composable
fun MetricsRow(signal: Signal) {
    val c = GapTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Metric("⚡", signal.velocity, "momentum")
        Metric("✦", signal.novelty, "novelty")
        Metric("◎", signal.gapScore, "gap")
        Spacer(Modifier.weight(1f))
        statusText(signal.status)?.let {
            Text(it, color = if (signal.status == SignalStatus.SKIPPED) c.textMuted else c.success, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Metric(icon: String, value: Int, label: String) {
    val c = GapTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$icon ", color = c.textMuted, fontSize = 13.sp)
        Text("$value", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(" $label", color = c.textMuted, fontSize = 13.sp)
    }
}

/** Occasional card that mashes two saved gaps together. */
@Composable
fun RemixCardView(
    remix: Remix,
    onSkip: () -> Unit,
    onSave: () -> Unit,
    onCopyPrompt: () -> Unit,
) {
    val c = GapTheme.colors
    val comfy = GapTheme.reading == ReadingMode.SCANNABLE
    var revealed by rememberSaveable(remix.a.id, remix.b.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(CardShape)
            .background(c.surface)
            .border(1.dp, c.border, CardShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar("⇄", c.warning)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Gap mashup", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("From two gaps in your vault", color = c.textMuted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            remix.title,
            color = c.text,
            fontSize = if (comfy) 21.sp else 18.sp,
            lineHeight = if (comfy) 27.sp else 23.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Text(remix.pitch, color = c.text, fontSize = 16.sp, lineHeight = 23.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        GapLine("A", remix.a.title)
        GapLine("B", remix.b.title)
        Spacer(Modifier.height(14.dp))
        TwistReveal(
            revealed = revealed,
            label = "Show the AI prompt",
            body = remix.prompt,
            maxLines = 9,
            onToggle = { revealed = !revealed },
        )
        if (revealed) LinkText("Copy prompt", c.accent, onCopyPrompt)
        Spacer(Modifier.weight(1f))
        val h = if (comfy) 48 else 44
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PillButton("Skip", ButtonKind.Ghost, Modifier.weight(1f), h, onClick = onSkip)
            PillButton("Save mashup", ButtonKind.Primary, Modifier.weight(2f), h, onClick = onSave)
        }
    }
}

@Composable
private fun GapLine(label: String, text: String) {
    val c = GapTheme.colors
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text("$label  ", color = c.textMuted, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(text, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Curiosity hook: hidden until tapped. */
@Composable
fun TwistReveal(
    revealed: Boolean,
    label: String,
    body: String,
    maxLines: Int = 3,
    onToggle: () -> Unit,
) {
    val c = GapTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.raised)
            .border(1.dp, c.border, shape)
            .clickable(onClick = onToggle)
            .defaultMinSize(minHeight = 48.dp)
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        if (revealed) {
            Text(body, color = c.text, fontSize = 15.sp, lineHeight = 21.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        } else {
            Text(label, color = c.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

fun statusText(status: SignalStatus): String? = when (status) {
    SignalStatus.NEW -> null
    SignalStatus.SKIPPED -> "Skipped"
    SignalStatus.GAPPED -> "✓ Saved"
    SignalStatus.PREDICTED -> "✓ Predicted"
}
