package com.gappulse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.gappulse.app.domain.model.Category
import com.gappulse.app.domain.model.ContrastMode
import com.gappulse.app.domain.model.ReadingMode

/**
 * Warm Obsidian + low-glare accents.
 * Semantic accents: amber = gaps & funding, teal = quantum-AI & bets,
 * coral = urgent bottlenecks / patents / defense, indigo = AI/code, forums & mashups.
 */
@Immutable
data class GapColors(
    val canvas: Color,
    val card: Color,
    val cardRaised: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val amber: Color,
    val teal: Color,
    val coral: Color,
    val indigo: Color,
    val onAccent: Color,
)

/** CALM: the base low-glare palette. */
val CalmColors = GapColors(
    canvas = Color(0xFF111318),
    card = Color(0xFF181C24),
    cardRaised = Color(0xFF202530),
    border = Color(0xFF28303F),
    text = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    amber = Color(0xFFFBBF24),
    teal = Color(0xFF2DD4BF),
    coral = Color(0xFFFB7185),
    indigo = Color(0xFF818CF8),
    onAccent = Color(0xFF111318),
)

/** HIGH: darker canvas, brighter secondary text and accents, stronger borders. Still no pure white. */
val HighColors = GapColors(
    canvas = Color(0xFF0B0D11),
    card = Color(0xFF161A22),
    cardRaised = Color(0xFF222837),
    border = Color(0xFF3B4559),
    text = Color(0xFFF8FAFC),
    textMuted = Color(0xFFCBD5E1),
    amber = Color(0xFFFCD34D),
    teal = Color(0xFF5EEAD4),
    coral = Color(0xFFFDA4AF),
    indigo = Color(0xFFA5B4FC),
    onAccent = Color(0xFF0B0D11),
)

fun GapColors.accentFor(category: Category): Color = when (category) {
    Category.QUANTUM_AI -> teal
    Category.AI_CODE, Category.CUSTOMER_AI, Category.FORUM -> indigo
    Category.DEFENSE_AI, Category.PATENT -> coral
    Category.MARKET, Category.STARTUP_GAP -> amber
}

val LocalGapColors = staticCompositionLocalOf { CalmColors }
val LocalReadingMode = staticCompositionLocalOf { ReadingMode.SCANNABLE }

object GapTheme {
    val colors: GapColors
        @Composable @ReadOnlyComposable get() = LocalGapColors.current
    val reading: ReadingMode
        @Composable @ReadOnlyComposable get() = LocalReadingMode.current
}

@Composable
fun GapPulseTheme(
    contrast: ContrastMode,
    reading: ReadingMode,
    content: @Composable () -> Unit,
) {
    val c = if (contrast == ContrastMode.HIGH) HighColors else CalmColors
    val scheme = darkColorScheme(
        primary = c.teal,
        onPrimary = c.onAccent,
        secondary = c.indigo,
        onSecondary = c.onAccent,
        tertiary = c.amber,
        onTertiary = c.onAccent,
        background = c.canvas,
        onBackground = c.text,
        surface = c.card,
        onSurface = c.text,
        surfaceVariant = c.cardRaised,
        onSurfaceVariant = c.textMuted,
        surfaceContainerLowest = c.canvas,
        surfaceContainerLow = c.card,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.cardRaised,
        surfaceContainerHighest = c.cardRaised,
        outline = c.border,
        outlineVariant = c.border,
        error = c.coral,
        onError = c.onAccent,
    )
    CompositionLocalProvider(
        LocalGapColors provides c,
        LocalReadingMode provides reading,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}
