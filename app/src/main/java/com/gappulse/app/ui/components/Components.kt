package com.gappulse.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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

/** Button hierarchy. One Primary per area; everything else Outline or Ghost. */
enum class ButtonKind { Primary, Outline, Ghost, Accent }

/** X-style pill button: fully rounded, bold sentence-case label, subtle press feedback. */
@Composable
fun PillButton(
    text: String,
    kind: ButtonKind,
    modifier: Modifier = Modifier,
    height: Int = 44,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = GapTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    val (container, content) = when (kind) {
        ButtonKind.Primary -> c.primary to c.onPrimary
        ButtonKind.Accent -> c.accent to c.onAccent
        ButtonKind.Outline, ButtonKind.Ghost -> Color.Transparent to c.text
    }
    val borderMod = if (kind == ButtonKind.Outline) {
        Modifier.border(1.dp, if (enabled) c.borderStrong else c.border, CircleShape)
    } else {
        Modifier
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = if (kind == ButtonKind.Ghost) c.textMuted else content,
            disabledContainerColor = if (container == Color.Transparent) Color.Transparent else container.copy(alpha = 0.4f),
            disabledContentColor = content.copy(alpha = 0.4f),
        ),
        modifier = modifier
            .height(height.dp)
            .then(borderMod)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Small round dot, the only colour coding in the UI. */
@Composable
fun Dot(color: Color, size: Int = 6) {
    Box(Modifier.size(size.dp).background(color, CircleShape))
}

/** Quiet outlined tag: "$34M Series A", "Chips", "✨ AI". */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, dot: Color? = null, textColor: Color? = null) {
    val c = GapTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .border(1.dp, c.border, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        if (dot != null) {
            Dot(dot)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = textColor ?: c.textMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Option chip (settings, fit tags). Selected = white pill, otherwise outlined. 48dp touch target. */
@Composable
fun SelectPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = GapTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .padding(vertical = 6.dp)
            .background(if (selected) c.primary else Color.Transparent, CircleShape)
            .border(1.dp, if (selected) c.primary else c.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            color = if (selected) c.onPrimary else c.text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** X-style tab strip: bold label + short accent underline for the active tab, hairline below. */
@Composable
fun UnderlineTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = GapTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            labels.forEachIndexed { i, label ->
                val active = i == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onSelect(i) }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        label,
                        color = if (active) c.text else c.textMuted,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .width(if (active) 36.dp else 0.dp)
                            .height(4.dp)
                            .background(if (active) c.accent else Color.Transparent, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        Hairline()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = GapTheme.colors.border)
}

/** Round "avatar" for a source: a monogram on a raised circle with a small category dot. */
@Composable
fun Avatar(monogram: String, dot: Color, size: Int = 40) {
    val c = GapTheme.colors
    Box(Modifier.size(size.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size.dp).background(c.raised, CircleShape).border(1.dp, c.border, CircleShape),
        ) {
            Text(monogram, color = c.text, fontSize = (size * 0.4f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(12.dp)
                .background(c.canvas, CircleShape)
                .padding(2.dp)
                .background(dot, CircleShape)
        )
    }
}

/** Text link with a full 48dp touch target. */
@Composable
fun LinkText(text: String, color: Color, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(end = 8.dp),
    ) {
        Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Text with a subtle "lead anchor": the first words are a little bolder,
 * giving the eye a landing point. Off in Compact mode.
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
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = anchorColor)) { append(head) }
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

/** Shared empty / error / loading block. */
@Composable
fun CenterMessage(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = GapTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        if (body.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(body, color = c.textMuted, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            PillButton(actionLabel, ButtonKind.Primary, height = 48, onClick = onAction)
        }
    }
}

/** Section heading inside lists and settings: sentence case, bold, no shouting. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = GapTheme.colors.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier)
}

/** Small muted caption under labels and fields. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, color = GapTheme.colors.textMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = modifier)
}

/** Dialog shell: black, hairline border, 16dp corners, bold title. */
@Composable
fun GapDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = GapTheme.colors
    val shape = RoundedCornerShape(16.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shape,
        containerColor = c.canvas,
        tonalElevation = 0.dp,
        modifier = Modifier.border(1.dp, c.border, shape),
        title = { Text(title, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) },
        text = { Column(content = content) },
        confirmButton = confirm,
        dismissButton = dismiss,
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
    source == "sample" -> "Sample"
    source == "arxiv" -> "arXiv"
    source == "openalex" -> "OpenAlex"
    source == "github" -> "GitHub"
    source == "github-issues" -> "GitHub Issues"
    source == "github-release" -> "GitHub Releases"
    source == "hn" -> "Hacker News"
    source == "lobsters" -> "Lobsters"
    source == "patentsview" -> "USPTO"
    source.startsWith("rss:") -> source.removePrefix("rss:")
    else -> source
}

/** Two-letter monogram for a source avatar. */
fun sourceMonogram(source: String): String {
    val label = sourceLabel(source).replace(Regex("[^A-Za-z0-9 ]"), " ").trim()
    val words = label.split(' ').filter { it.isNotBlank() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
        words.isNotEmpty() -> words[0].take(2).replaceFirstChar { it.uppercase() }
        else -> "?"
    }
}

/** Horizontal row that scrolls when tags overflow. */
@Composable
fun TagRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
