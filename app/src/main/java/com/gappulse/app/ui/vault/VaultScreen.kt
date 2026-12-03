package com.gappulse.app.ui.vault

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gappulse.app.data.export.ExportFormat
import com.gappulse.app.domain.model.FitTag
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.ui.components.ButtonKind
import com.gappulse.app.ui.components.Caption
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Dot
import com.gappulse.app.ui.components.GapDialog
import com.gappulse.app.ui.components.Hairline
import com.gappulse.app.ui.components.PillButton
import com.gappulse.app.ui.components.SelectPill
import com.gappulse.app.ui.components.Tag
import com.gappulse.app.ui.components.UnderlineTabs
import com.gappulse.app.ui.components.ageLabel
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.components.shareText
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.theme.dotFor
import com.gappulse.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(vm: VaultViewModel, snackbar: SnackbarHostState) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = GapTheme.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }
    }

    // Export: the system "save as" sheet, then we write the file. No storage permission needed.
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.JSON.mime)
    ) { uri -> if (uri != null) scope.launch { writeExport(context, vm, uri, ExportFormat.JSON) } }
    val mdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.MARKDOWN.mime)
    ) { uri -> if (uri != null) scope.launch { writeExport(context, vm, uri, ExportFormat.MARKDOWN) } }

    val gaps = state.gaps
    val mixable = (gaps?.count { !it.isMashup } ?: 0) >= 2

    Column(Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Gap Vault", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("${gaps?.size ?: 0} saved", color = c.textMuted, fontSize = 13.sp)
            }
            TextButton(onClick = { jsonLauncher.launch(vm.exportFileName(ExportFormat.JSON)) }) {
                Text("Export JSON", color = c.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            TextButton(onClick = { mdLauncher.launch(vm.exportFileName(ExportFormat.MARKDOWN)) }) {
                Text("MD", color = c.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                text = "Quick gap",
                kind = ButtonKind.Primary,
                height = 40,
                enabled = !state.mixMode,
                modifier = Modifier.weight(1f),
            ) { vm.onIntent(VaultIntent.OpenQuick) }
            PillButton(
                text = if (state.mixMode) "Cancel · ${state.selected.size}/2" else "Mix 2 gaps",
                kind = ButtonKind.Outline,
                height = 40,
                enabled = mixable,
                modifier = Modifier.weight(1f),
            ) { vm.onIntent(VaultIntent.ToggleMixMode) }
        }
        when {
            state.mixMode -> Caption(
                "Tap two gaps to combine them.",
                Modifier.padding(start = 16.dp, bottom = 6.dp),
            )
            !mixable && gaps != null && gaps.isNotEmpty() -> Caption(
                "Save one more gap to unlock mashups.",
                Modifier.padding(start = 16.dp, bottom = 6.dp),
            )
        }

        // Fit filter tabs
        val fitTabs = listOf<FitTag?>(null) + FitTag.entries
        UnderlineTabs(
            labels = fitTabs.map { it?.label ?: "All" },
            selected = fitTabs.indexOf(state.fitFilter),
            onSelect = { vm.onIntent(VaultIntent.SetFitFilter(fitTabs[it])) },
        )

        when {
            gaps == null -> CenterMessage("Loading", "")
            gaps.isEmpty() -> CenterMessage(
                title = "No gaps yet",
                body = "Tap Save gap on any post, or Quick gap to type or dictate one.",
            )
            state.visible.isEmpty() -> CenterMessage(
                title = "Nothing in ${state.fitFilter?.label ?: "this tab"}",
                body = "Tag a gap with this fit, or switch back to All.",
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.visible, key = { it.id }) { gap ->
                    GapRow(
                        gap = gap,
                        mixMode = state.mixMode,
                        selected = gap.id in state.selected,
                        onSelect = { vm.onIntent(VaultIntent.Select(gap)) },
                        onNote = { vm.onIntent(VaultIntent.UpdateNote(gap.id, it)) },
                        onFit = { vm.onIntent(VaultIntent.ToggleFit(gap, it)) },
                        onDelete = { vm.onIntent(VaultIntent.Delete(gap.id)) },
                    )
                    Hairline()
                }
            }
        }
    }

    state.remix?.let { remix ->
        RemixDialog(
            remix = remix,
            onSave = { vm.onIntent(VaultIntent.SaveRemix) },
            onDismiss = { vm.onIntent(VaultIntent.DismissRemix) },
            onCopied = { vm.notify("Prompt copied") },
        )
    }
    state.quick?.let { draft ->
        QuickCaptureDialog(
            draft = draft,
            onText = { vm.onIntent(VaultIntent.QuickText(it)) },
            onToggleFit = { vm.onIntent(VaultIntent.QuickToggleFit(it)) },
            onSave = { vm.onIntent(VaultIntent.SaveQuick) },
            onDismiss = { vm.onIntent(VaultIntent.DismissQuick) },
            onVoiceUnavailable = { vm.notify("No speech service found. Use your keyboard's mic key instead.") },
        )
    }
}

private suspend fun writeExport(context: Context, vm: VaultViewModel, uri: Uri, format: ExportFormat) {
    try {
        val text = vm.buildExport(format)
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri) ?: error("Can't open file")
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
        vm.notify("Exported ${format.extension.uppercase()}")
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("export_failed", e, "format" to format)
        vm.notify("Export failed: ${e.message ?: "unknown error"}")
    }
}

/** One saved gap as a list row, X-style: dot + category · age, bold title, clue, note, fit chips. */
@Composable
private fun GapRow(
    gap: Gap,
    mixMode: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onNote: (String) -> Unit,
    onFit: (FitTag) -> Unit,
    onDelete: () -> Unit,
) {
    val c = GapTheme.colors
    val focusManager = LocalFocusManager.current
    var note by remember(gap.id) { mutableStateOf(gap.note) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) c.raised else c.canvas)
            .drawBehind {
                // Selection rail on the left edge
                if (selected) drawRect(color = c.accent, size = Size(3.dp.toPx(), size.height))
            }
            .then(if (mixMode) Modifier.clickable(onClick = onSelect) else Modifier),
    ) {
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (gap.isMashup) c.warning else c.dotFor(gap.category))
                Spacer(Modifier.width(8.dp))
                Text(
                    (if (gap.isMashup) "Mashup" else gap.category.label.lowercase().replaceFirstChar { it.uppercase() }) +
                        " · " + ageLabel(gap.createdAt),
                    color = c.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (mixMode && selected) Text("✓ Picked", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (!mixMode) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete gap", tint = c.textMuted)
                    }
                }
            }
            Text(
                gap.title,
                color = c.text,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (gap.gapClue.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(gap.gapClue, color = c.text, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            gap.fundingTag?.let {
                Spacer(Modifier.height(8.dp))
                Tag(it, dot = c.success, textColor = c.text)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(140) },
                singleLine = true,
                enabled = !mixMode,
                placeholder = { Text("Your 1-line startup idea…") },
                colors = gapFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (note != gap.note) onNote(note)
                    focusManager.clearFocus()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focus -> if (!focus.isFocused && note != gap.note) onNote(note) },
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FitTag.entries.forEach { fit ->
                    SelectPill(fit.label, selected = fit.label in gap.tags) { onFit(fit) }
                }
            }
        }
    }
}

/** Quick 1-line capture. The mic uses Android's built-in speech recogniser when available. */
@Composable
private fun QuickCaptureDialog(
    draft: QuickDraft,
    onText: (String) -> Unit,
    onToggleFit: (FitTag) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onVoiceUnavailable: () -> Unit,
) {
    val c = GapTheme.colors
    val currentText by rememberUpdatedState(draft.text)
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) onText("$currentText $spoken".trim())
    }

    GapDialog(
        title = "Quick gap",
        onDismiss = onDismiss,
        confirm = { PillButton("Save", ButtonKind.Primary, height = 40, enabled = draft.text.isNotBlank(), onClick = onSave) },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.text, fontWeight = FontWeight.Bold) } },
    ) {
        Caption("What's broken, and for whom? One line is enough.")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft.text,
                onValueChange = onText,
                maxLines = 3,
                placeholder = { Text("e.g. Robotics labs can't debug sim-to-real drift") },
                colors = gapFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say the gap in one line")
                    try {
                        voiceLauncher.launch(intent)
                    } catch (e: ActivityNotFoundException) {
                        onVoiceUnavailable()
                    }
                },
                modifier = Modifier.size(52.dp),
            ) {
                Text("🎤", fontSize = 22.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Caption("Fit")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FitTag.entries.forEach { fit ->
                SelectPill(fit.label, selected = fit in draft.fits) { onToggleFit(fit) }
            }
        }
    }
}

@Composable
private fun RemixDialog(
    remix: Remix,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onCopied: () -> Unit,
) {
    val c = GapTheme.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    GapDialog(
        title = remix.title,
        onDismiss = onDismiss,
        confirm = { PillButton("Save mashup", ButtonKind.Primary, height = 40, onClick = onSave) },
        dismiss = { TextButton(onClick = onDismiss) { Text("Close", color = c.text, fontWeight = FontWeight.Bold) } },
    ) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Text(remix.pitch, color = c.text, fontSize = 16.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(14.dp))
            Caption("Prompt for any AI assistant")
            Spacer(Modifier.height(6.dp))
            Text(
                remix.prompt,
                color = c.text,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.raised, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            )
            Row {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(remix.prompt))
                    onCopied()
                }) { Text("Copy prompt", color = c.accent, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { runCatching { shareText(context, remix.prompt) } }) {
                    Text("Share", color = c.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
