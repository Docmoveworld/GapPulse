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
 * Monochrome design system, X (Twitter) "Lights out" style.
 *
 * Rules:
 *  - Black canvas, near-white text, grey hairlines. No coloured surfaces, no coloured buttons.
 *  - One accent (blue) for links, active tabs, focus and the AI badge.
 *  - Colour otherwise appears only as small category dots and success/danger states.
 *  - Primary action = white pill with black text. Secondary = outlined pill. Tertiary = text only.
 */
@Immutable
data class GapColors(
    val canvas: Color,
    /** Card / list surface. Same as canvas in the black theme; separation comes from hairlines. */
    val surface: Color,
    /** Raised surfaces: dialogs, inputs, placeholders, pressed states. */
    val raised: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val success: Color,
    val danger: Color,
    val warning: Color,
    /** Fill of the primary (white) button. */
    val primary: Color,
    val onPrimary: Color,
    val onAccent: Color,
)

/** Standard: true black with soft white text, the X default dark look. */
val StandardColors = GapColors(
    canvas = Color(0xFF000000),
    surface = Color(0xFF000000),
    raised = Color(0xFF16181C),
    border = Color(0xFF2F3336),
    borderStrong = Color(0xFF536471),
    text = Color(0xFFE7E9EA),
    textMuted = Color(0xFF71767B),
    accent = Color(0xFF1D9BF0),
    success = Color(0xFF00BA7C),
    danger = Color(0xFFF4212E),
    warning = Color(0xFFFFD400),
    primary = Color(0xFFEFF3F4),
    onPrimary = Color(0xFF0F1419),
    onAccent = Color(0xFFFFFFFF),
)

/** High contrast: brighter text and stronger hairlines for bright light. */
val HighContrastColors = StandardColors.copy(
    raised = Color(0xFF1C1F23),
    border = Color(0xFF45494D),
    borderStrong = Color(0xFF8B98A5),
    text = Color(0xFFF7F9F9),
    textMuted = Color(0xFFA7B1BA),
    primary = Color(0xFFFFFFFF),
)

/** Small category dot colour. The only place categories get colour. */
fun GapColors.dotFor(category: Category): Color = when (category) {
    Category.QUANTUM_AI -> Color(0xFF7856FF)
    Category.AI_CODE -> accent
    Category.CUSTOMER_AI -> Color(0xFF1DA1F2)
    Category.DEFENSE_AI -> danger
    Category.MARKET -> success
    Category.PATENT -> Color(0xFFF91880)
    Category.FORUM -> Color(0xFFFF7A00)
    Category.STARTUP_GAP -> warning
}

val LocalGapColors = staticCompositionLocalOf { StandardColors }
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
    val c = if (contrast == ContrastMode.HIGH) HighContrastColors else StandardColors
    val scheme = darkColorScheme(
        primary = c.primary,
        onPrimary = c.onPrimary,
        secondary = c.accent,
        onSecondary = c.onAccent,
        tertiary = c.accent,
        onTertiary = c.onAccent,
        background = c.canvas,
        onBackground = c.text,
        surface = c.surface,
        onSurface = c.text,
        surfaceVariant = c.raised,
        onSurfaceVariant = c.textMuted,
        surfaceContainerLowest = c.canvas,
        surfaceContainerLow = c.canvas,
        surfaceContainer = c.canvas,
        surfaceContainerHigh = c.raised,
        surfaceContainerHighest = c.raised,
        outline = c.border,
        outlineVariant = c.border,
        error = c.danger,
        onError = c.onAccent,
    )
    CompositionLocalProvider(
        LocalGapColors provides c,
        LocalReadingMode provides reading,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}
