package com.gappulse.app.ui.vault

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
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
import com.gappulse.app.domain.model.ReadingMode
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.ui.components.BigActionButton
import com.gappulse.app.ui.components.CenterMessage
import com.gappulse.app.ui.components.Pill
import com.gappulse.app.ui.components.SelectPill
import com.gappulse.app.ui.components.gapFieldColors
import com.gappulse.app.ui.components.shareText
import com.gappulse.app.ui.theme.GapTheme
import com.gappulse.app.ui.theme.accentFor
import com.gappulse.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(vm: VaultViewModel, snackbar: SnackbarHostState) {
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = GapTheme.colors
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

    // 1-tap export: the system "save as" sheet, then we write the file. No storage permission needed.
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.JSON.mime)
    ) { uri -> if (uri != null) scope.launch { writeExport(context, vm, uri, ExportFormat.JSON) } }
    val mdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.MARKDOWN.mime)
    ) { uri -> if (uri != null) scope.launch { writeExport(context, vm, uri, ExportFormat.MARKDOWN) } }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Gap Vault", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("${state.gaps?.size ?: 0} saved", color = colors.textMuted, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectPill("⇩ JSON", selected = false, color = colors.indigo) {
                    jsonLauncher.launch(vm.exportFileName(ExportFormat.JSON))
                }
                SelectPill("⇩ MD", selected = false, color = colors.indigo) {
                    mdLauncher.launch(vm.exportFileName(ExportFormat.MARKDOWN))
                }
            }
        }

        val gaps = state.gaps
        val mixable = (gaps?.count { !it.isMashup } ?: 0) >= 2
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BigActionButton(
                text = "+ QUICK GAP",
                container = colors.amber,
                content = colors.onAccent,
                height = 56,
                enabled = !state.mixMode,
                modifier = Modifier.weight(1f),
            ) { vm.onIntent(VaultIntent.OpenQuick) }
            BigActionButton(
                text = if (state.mixMode) "PICK 2 · ${state.selected.size}/2 ✕" else "[ MIX 2 GAPS ]",
                container = if (state.mixMode) colors.cardRaised else colors.indigo,
                content = if (state.mixMode) colors.indigo else colors.onAccent,
                enabled = mixable,
                height = 56,
                modifier = Modifier.weight(1.2f),
            ) { vm.onIntent(VaultIntent.ToggleMixMode) }
        }
        if (!mixable && gaps != null && gaps.isNotEmpty()) {
            Text(
                "Save one more gap to unlock mashups.",
                color = colors.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }

        // Personal domain / fit filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectPill("ALL FITS", selected = state.fitFilter == null, color = colors.text) {
                vm.onIntent(VaultIntent.SetFitFilter(null))
            }
            FitTag.entries.forEach { fit ->
                SelectPill(fit.label, selected = state.fitFilter == fit, color = colors.amber) {
                    vm.onIntent(VaultIntent.SetFitFilter(fit))
                }
            }
        }

        when {
            gaps == null -> CenterMessage("Opening your vault…", "")
            gaps.isEmpty() -> CenterMessage(
                title = "Your vault is empty",
                body = "Tap GAP! on any signal card, or + QUICK GAP to type or dictate one.",
            )
            state.visible.isEmpty() -> CenterMessage(
                title = "Nothing tagged ${state.fitFilter?.label ?: ""}",
                body = "Tag gaps with this fit, or switch back to ALL FITS.",
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.visible, key = { it.id }) { gap ->
                    GapCard(
                        gap = gap,
                        mixMode = state.mixMode,
                        selected = gap.id in state.selected,
                        onSelect = { vm.onIntent(VaultIntent.Select(gap)) },
                        onNote = { vm.onIntent(VaultIntent.UpdateNote(gap.id, it)) },
                        onFit = { vm.onIntent(VaultIntent.ToggleFit(gap, it)) },
                        onDelete = { vm.onIntent(VaultIntent.Delete(gap.id)) },
                    )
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

@Composable
private fun GapCard(
    gap: Gap,
    mixMode: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onNote: (String) -> Unit,
    onFit: (FitTag) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = GapTheme.colors
    val scannable = GapTheme.reading == ReadingMode.SCANNABLE
    val accent = if (gap.isMashup) colors.indigo else colors.accentFor(gap.category)
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(22.dp)
    var note by remember(gap.id) { mutableStateOf(gap.note) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.indigo else colors.border, shape)
            .then(if (mixMode) Modifier.clickable(onClick = onSelect) else Modifier)
            .padding(if (scannable) 18.dp else 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Pill(if (gap.isMashup) "MASHUP" else gap.category.label, accent)
                gap.fundingTag?.let { Pill(it, colors.amber) }
                if (mixMode && selected) Pill("✓ PICKED", colors.indigo)
            }
            if (!mixMode) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete gap", tint = colors.textMuted)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            gap.title,
            color = colors.text,
            fontSize = if (scannable) 19.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (gap.gapClue.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(gap.gapClue, color = colors.textMuted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(140) },
            singleLine = true,
            enabled = !mixMode,
            placeholder = { Text("1-line startup idea…") },
            colors = gapFieldColors(colors.amber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (note != gap.note) onNote(note)
                focusManager.clearFocus()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focus -> if (!focus.isFocused && note != gap.note) onNote(note) },
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FitTag.entries.forEach { fit ->
                SelectPill(fit.label, selected = fit.label in gap.tags, color = colors.amber) { onFit(fit) }
            }
        }
    }
}

/** Quick 1-line capture. The mic uses Android's built-in speech recognizer when the phone has one. */
@Composable
private fun QuickCaptureDialog(
    draft: QuickDraft,
    onText: (String) -> Unit,
    onToggleFit: (FitTag) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onVoiceUnavailable: () -> Unit,
) {
    val colors = GapTheme.colors
    val currentText by rememberUpdatedState(draft.text)
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) onText("$currentText $spoken".trim())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Quick gap", color = colors.amber, fontWeight = FontWeight.Black) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = onText,
                        maxLines = 3,
                        placeholder = { Text("What's broken, for whom?") },
                        colors = gapFieldColors(colors.amber),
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
                        modifier = Modifier.size(56.dp),
                    ) {
                        Text("🎤", fontSize = 24.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Fit", color = colors.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FitTag.entries.forEach { fit ->
                        SelectPill(fit.label, selected = fit in draft.fits, color = colors.amber) { onToggleFit(fit) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = draft.text.isNotBlank()) {
                Text("SAVE", color = colors.amber, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.textMuted) }
        },
    )
}

@Composable
private fun RemixDialog(
    remix: Remix,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onCopied: () -> Unit,
) {
    val colors = GapTheme.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("🔀 ${remix.title}", color = colors.indigo, fontWeight = FontWeight.Black, maxLines = 2) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(remix.pitch, color = colors.text, fontSize = 15.sp, lineHeight = 21.sp)
                Spacer(Modifier.height(12.dp))
                Text("PROMPT", color = colors.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    remix.prompt,
                    color = colors.textMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.cardRaised, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(remix.prompt))
                        onCopied()
                    }) { Text("COPY PROMPT", color = colors.indigo, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { runCatching { shareText(context, remix.prompt) } }) {
                        Text("SHARE", color = colors.indigo, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text("SAVE MASHUP", color = colors.amber, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = colors.textMuted) }
        },
    )
}
