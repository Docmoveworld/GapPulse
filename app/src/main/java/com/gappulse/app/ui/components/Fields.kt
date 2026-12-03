package com.gappulse.app.ui.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gappulse.app.ui.theme.GapTheme

@Composable
fun gapFieldColors(accent: Color): TextFieldColors {
    val c = GapTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.text,
        unfocusedTextColor = c.text,
        focusedBorderColor = accent,
        unfocusedBorderColor = c.border,
        cursorColor = accent,
        focusedLabelColor = accent,
        unfocusedLabelColor = c.textMuted,
        focusedPlaceholderColor = c.textMuted,
        unfocusedPlaceholderColor = c.textMuted,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
    )
}

/** "now", "5h", "3d" */
fun ageLabel(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
    val hours = (now - epochMillis) / 3_600_000L
    return when {
        hours < 1 -> "now"
        hours < 48 -> "${hours}h"
        else -> "${hours / 24}d"
    }
}
