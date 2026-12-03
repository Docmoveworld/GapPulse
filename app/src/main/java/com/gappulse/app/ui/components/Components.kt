package com.gappulse.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gappulse.app.ui.theme.GapTheme

/** Small rounded label: category, funding, velocity... */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, letterSpacing = 0.5.sp)
    }
}

/** Text link with a full 48dp touch target (accessibility minimum). */
@Composable
fun LinkText(text: String, color: Color, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(end = 8.dp),
    ) {
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Tappable pill for filters and options. 48dp min height: the touch-target minimum. */
@Composable
fun SelectPill(
    text: String,
    selected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = GapTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(if (selected) color else colors.card, RoundedCornerShape(50))
            .border(1.dp, if (selected) color else colors.border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            color = if (selected) colors.onAccent else colors.textMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Big thumb button with a squish on press for tactile feedback. */
@Composable
fun BigActionButton(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    height: Int = 64,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, label = "press-scale")
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.3f),
            disabledContentColor = content.copy(alpha = 0.5f),
        ),
        modifier = modifier
            .height(height.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Text(text, fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

/**
 * Text with a subtle "lead anchor": the first words are bolder and brighter,
 * giving the eye a landing point. Turned off in COMPACT mode.
 */
@Composable
fun AnchoredText(
    text: String,
    color: Color,
    style: TextStyle,
    maxLines: Int,
    anchor: Boolean,
    anchorWords: Int = 2,
    anchorColor: Color = color,
    modifier: Modifier = Modifier,
) {
    val annotated: AnnotatedString = if (!anchor) {
        AnnotatedString(text)
    } else {
        val words = text.split(' ')
        val head = words.take(anchorWords).joinToString(" ")
        val tail = text.removePrefix(head)
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = anchorColor)) { append(head) }
            append(tail)
        }
    }
    Text(
        text = annotated,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Shared empty / error / loading message block. */
@Composable
fun CenterMessage(
    title: String,
    body: String,
    actionLabel: String? = null,
    actionColor: Color = GapTheme.colors.teal,
    onAction: (() -> Unit)? = null,
) {
    val colors = GapTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(body, color = colors.textMuted, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            BigActionButton(
                text = actionLabel,
                container = actionColor,
                content = colors.onAccent,
                modifier = Modifier.fillMaxWidth(0.8f),
                height = 56,
                onClick = onAction,
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = GapTheme.colors.textMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        modifier = modifier,
    )
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun sourceLabel(source: String): String = when {
    source == "sample" -> "SAMPLE"
    source == "arxiv" -> "arXiv"
    source == "github" -> "GitHub"
    source == "hn" -> "Hacker News"
    source == "lobsters" -> "Lobsters"
    source == "patentsview" -> "USPTO"
    source.startsWith("rss:") -> source.removePrefix("rss:")
    else -> source
}
