package com.contextbridge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Share
import com.contextbridge.handoff.AppHandoff
import com.contextbridge.pro.Pro
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contextbridge.capture.CaptureService
import com.contextbridge.capture.CaptureState
import com.contextbridge.model.KnownApps
import com.contextbridge.model.Transcript
import com.contextbridge.model.TranscriptStore
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val status by CaptureState.status.collectAsState()
    val captures by TranscriptStore.all.collectAsState()
    val tick by UiSignals.resumeTick.collectAsState()
    val enabled = remember(tick, status.serviceConnected) { status.serviceConnected || isServiceEnabled(ctx) }

    val proUnlocked by Pro.unlocked.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val apps = remember(captures) { captures.map { it.sourcePackage }.distinct() }
    val shown = captures.filter { (appFilter == null || it.sourcePackage == appFilter) && it.matches(query) }
    Screen("ContextBridge", actions = {
        if (Pro.available && captures.isNotEmpty()) IconButton(onClick = {
            if (!proUnlocked) nav.go("pro")
            else if (!AppHandoff.exportAll(ctx, captures)) toast(ctx, "No app to share with")
        }) { Icon(Icons.Filled.Share, contentDescription = "Export all captures") }
        IconButton(onClick = { nav.go("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (!enabled || !status.serviceConnected) {
                    SectionCard("Finish setup", MaterialTheme.colorScheme.primaryContainer) {
                        Text("Turn on ContextBridge in Accessibility to start capturing chats.")
                        Button(onClick = { nav.go("guide") }) { Text("Open setup guide") }
                    }
                } else {
                    SectionCard("Ready to capture", MaterialTheme.colorScheme.primaryContainer) {
                        Text("Show the floating button, open a chat in Claude, ChatGPT, DeepSeek or another AI app, then tap " +
                            "\"Capture chat\".")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (status.overlayVisible) {
                                OutlinedButton(onClick = { CaptureService.instance?.hideOverlay() }) { Text("Hide button") }
                            } else {
                                Button(onClick = { CaptureService.instance?.showOverlay() }) { Text("Show capture button") }
                            }
                        }
                        if (status.running) Text("Capturing... ${status.captured} blocks", style = MaterialTheme.typography.bodySmall)
                        else if (status.message != "Idle" && status.message != "Service connected") {
                            Text(status.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (Pro.available && !proUnlocked) item { ProBanner { nav.go("pro") } }
            item {
                Text("Your captures", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp))
            }
            if (captures.isEmpty()) item {
                Text("Nothing captured yet. Captures are stored only on this phone.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (captures.size >= 2) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search captures") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") } },
                    )
                    if (apps.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = appFilter == null, onClick = { appFilter = null }, label = { Text("All") })
                        apps.forEach { pkg ->
                            FilterChip(selected = appFilter == pkg, onClick = { appFilter = if (appFilter == pkg) null else pkg },
                                label = { Text(KnownApps.label(ctx, pkg), maxLines = 1) })
                        }
                    }
                }
            }
            if (captures.isNotEmpty() && shown.isEmpty()) item {
                Text("No captures match.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.id }) { t -> CaptureCard(t) { nav.go("transcript/${t.id}") } }
            item {
                TextButton(onClick = { nav.go("privacy") }) { Text("Private by design: nothing leaves your phone unless you send it") }
            }
        }
    }
}

@Composable
private fun CaptureCard(t: Transcript, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t.title?.takeIf { it.isNotBlank() } ?: KnownApps.label(ctx, t.sourcePackage),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(t.messages.firstOrNull()?.text?.take(90)?.replace('\n', ' ').orEmpty(), maxLines = 2,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                (if (t.title.isNullOrBlank()) "" else KnownApps.label(ctx, t.sourcePackage) + " · ") +
                    "${t.messages.size} messages · ~${approxTokens(t.charCount)} · " +
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t.capturedAt)) +
                    (if (t.handoff != null) " · handoff ready" else "") + (if (t.partial) " · partial" else ""),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
