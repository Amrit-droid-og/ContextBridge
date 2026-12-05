package com.contextbridge.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.contextbridge.settings.AppPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contextbridge.handoff.AppHandoff
import com.contextbridge.llm.HandoffGenerator
import com.contextbridge.model.KnownApps
import com.contextbridge.model.Message
import com.contextbridge.model.Role
import com.contextbridge.model.TranscriptStore
import com.contextbridge.settings.SettingsStore
import com.contextbridge.llm.HandoffStyle
import com.contextbridge.pro.Pro
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranscriptScreen(id: Long, settings: SettingsStore, nav: Nav) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val all by TranscriptStore.all.collectAsState()
    val gen by HandoffGenerator.state.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val prefs = remember { AppPrefs(ctx) }
    val proUnlocked by Pro.unlocked.collectAsState()
    var style by remember { mutableStateOf(settings.handoffStyle) }
    var custom by remember { mutableStateOf(settings.customStyle) }
    val t = all.firstOrNull { it.id == id }
    if (t == null) {
        Screen("Capture", onBack = nav::back) { pad -> Text("This capture was deleted.", Modifier.padding(pad).padding(16.dp)) }
        return
    }
    val appLabel = KnownApps.label(ctx, t.sourcePackage)
    val myGen = gen?.takeIf { it.transcriptId == id }
    LaunchedEffect(myGen?.done) {
        if (myGen?.done == true) {
            HandoffGenerator.consume()
            TranscriptStore.get(id)?.handoff?.takeIf { prefs.autoCopyPrompt }?.let {
                clipboard.setText(AnnotatedString(it)); toast(ctx, "Prompt copied")
            }
            nav.go("handoff/$id")
        }
    }
    val shown = if (query.isBlank()) t.messages else t.messages.filter { it.text.contains(query, ignoreCase = true) }

    Screen(t.title?.takeIf { it.isNotBlank() } ?: appLabel, onBack = nav::back, actions = {
        IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
            Icon(Icons.Filled.Search, contentDescription = "Search in this capture")
        }
        IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = "Rename") }
        IconButton(onClick = { if (!AppHandoff.exportMarkdown(ctx, t, appLabel)) toast(ctx, "No app to share with") }) {
            Icon(Icons.Filled.Share, contentDescription = "Export as Markdown")
        }
        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete capture") }
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "${t.messages.size} messages · ${t.wordCount} words · ~${approxTokens(t.charCount)}" +
                        (if (t.durationMs > 0) " · read in ${(t.durationMs + 500) / 1000}s" else ""),
                    style = MaterialTheme.typography.labelLarge,
                )
                if (t.partial) Text("Stopped early, so older messages are not included. Use \"Resume capture\" on the floating " +
                    "button to read further.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Long-press a message to copy or remove it.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (searching) item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search this capture") },
                    supportingText = { if (query.isNotBlank()) Text("${shown.size} of ${t.messages.size} messages match") },
                )
            }
            item {
                SectionCard("Make a handoff prompt", MaterialTheme.colorScheme.primaryContainer) {
                    if (Pro.available) {
                        Text("Style", fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HandoffStyle.entries.forEach { s ->
                                FilterChip(
                                    selected = s == style,
                                    onClick = { if (s.pro && !proUnlocked) nav.go("pro") else { style = s; settings.handoffStyle = s } },
                                    label = { Text(if (s.pro && !proUnlocked) "${s.label} (Pro)" else s.label) },
                                )
                            }
                        }
                        if (style == HandoffStyle.CUSTOM && proUnlocked) OutlinedTextField(
                            value = custom, onValueChange = { custom = it; settings.customStyle = it },
                            label = { Text("Custom instructions") }, placeholder = { Text("e.g. Write it in Spanish, focus on the budget") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HorizontalDivider()
                    }
                    Text("No API key", fontWeight = FontWeight.SemiBold)
                    Text("Send the chat to an AI app you are signed into. It writes the prompt with your account. " +
                        "If its text box is empty, paste (already copied) and send.", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf(KnownApps.GEMINI, KnownApps.CHATGPT, KnownApps.CLAUDE, KnownApps.DEEPSEEK) + null).forEach { app ->
                            OutlinedButton(onClick = {
                                clipboard.setText(AnnotatedString(AppHandoff.SHORT_PROMPT))
                                if (!AppHandoff.summarizeWithApp(ctx, t, app, settings.styleInstruction(proUnlocked))) toast(ctx, "${app?.label} is not installed")
                            }) { Text(app?.label ?: "Other...") }
                        }
                    }
                    HorizontalDivider()
                    Text("With your API key", fontWeight = FontWeight.SemiBold)
                    if (!settings.hasKey()) {
                        Text("Free option: a Gemini key from Google AI Studio.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { nav.go("settings") }) { Text("Add API key") }
                    } else {
                        val p = settings.provider
                        Text("${p.label} · ${settings.model(p)}. The chat is sent only to ${p.label}.",
                            style = MaterialTheme.typography.bodySmall)
                        if (myGen?.running == true) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(myGen.progress, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = { HandoffGenerator.cancel() }) { Text("Cancel") }
                            }
                        } else {
                            Button(enabled = gen?.running != true, onClick = { HandoffGenerator.start(ctx, settings, id) }) {
                                Text("Generate handoff prompt")
                            }
                        }
                        myGen?.error?.let { Text("Failed: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (t.handoff != null) {
                        TextButton(onClick = { nav.go("handoff/$id") }) { Text("View last handoff prompt") }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Transcript", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { clipboard.setText(AnnotatedString(t.toPlainText())); toast(ctx, "Transcript copied") }) {
                        Text("Copy raw")
                    }
                }
            }
            items(shown, key = { it.index }) { m ->
                MessageBubble(m,
                    onCopy = { clipboard.setText(AnnotatedString(m.text)); toast(ctx, "Message copied") },
                    onRemove = { TranscriptStore.save(ctx, t.withoutMessage(m.index)); toast(ctx, "Message removed") })
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(t.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename capture") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text(appLabel) }) },
            confirmButton = {
                TextButton(onClick = { renaming = false; TranscriptStore.save(ctx, t.copy(title = name.trim().ifEmpty { null })) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this capture?") },
        text = { Text("It is removed from this phone. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; TranscriptStore.delete(ctx, id); nav.back() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/** Chat-style bubble: user on the right, AI on the left. Long messages collapse; long-press for copy/remove. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(m: Message, onCopy: () -> Unit, onRemove: () -> Unit) {
    var expanded by rememberSaveable(m.index) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val long = m.text.length > 1200
    val user = m.role == Role.USER
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (user) colors.primaryContainer else colors.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = if (user) 320.dp else 600.dp)
                .combinedClickable(onClick = { if (long) expanded = !expanded }, onLongClick = { menu = true }),
        ) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Copy message") }, onClick = { menu = false; onCopy() })
                DropdownMenuItem(text = { Text("Remove from capture") }, onClick = { menu = false; onRemove() })
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(m.role.label, style = MaterialTheme.typography.labelMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
                Text(if (long && !expanded) m.text.take(1200) + "…" else m.text, style = MaterialTheme.typography.bodyMedium)
                if (long) Text(if (expanded) "Show less" else "Show more", style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
        }
    }
}
