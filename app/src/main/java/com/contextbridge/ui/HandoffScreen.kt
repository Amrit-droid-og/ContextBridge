package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.contextbridge.handoff.AppHandoff
import com.contextbridge.model.KnownApps
import com.contextbridge.model.TranscriptStore

/** Shows the finished handoff prompt with Copy, Share and "Open in" shortcuts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HandoffScreen(id: Long, nav: Nav) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val all by TranscriptStore.all.collectAsState()
    val prompt = all.firstOrNull { it.id == id }?.handoff
    Screen("Handoff prompt", onBack = nav::back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (prompt == null) { Text("No handoff prompt yet."); return@Column }
            Text("~${approxTokens(prompt.length)} · ${prompt.length} characters. Paste it as the first message in any AI.",
                style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { clipboard.setText(AnnotatedString(prompt)); toast(ctx, "Prompt copied") }) { Text("Copy") }
                OutlinedButton(onClick = { AppHandoff.sendText(ctx, prompt, null) }) { Text("Share") }
            }
            Text("Open in", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KnownApps.ALL.forEach { app ->
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(prompt)) // fallback if the app ignores shared text
                        if (!AppHandoff.sendText(ctx, prompt, app)) toast(ctx, "${app.label} is not installed")
                    }) { Text(app.label) }
                }
            }
            SectionCard {
                SelectionContainer {
                    Text(prompt, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
