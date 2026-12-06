package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.contextbridge.BuildConfig
import com.contextbridge.llm.HandoffGenerator
import com.contextbridge.llm.ProviderType
import com.contextbridge.model.TranscriptStore
import com.contextbridge.pro.Pro
import com.contextbridge.settings.AppPrefs
import com.contextbridge.settings.CaptureScope
import com.contextbridge.settings.ThemeMode
import com.contextbridge.settings.AccentTheme
import androidx.compose.runtime.collectAsState
import com.contextbridge.settings.SettingsStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: SettingsStore, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf(settings.provider) }
    var key by remember(provider) { mutableStateOf(settings.apiKey(provider)) }
    var model by remember(provider) { mutableStateOf(settings.model(provider)) }
    var showKey by remember { mutableStateOf(false) }
    var testResult by remember(provider) { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    val proUnlocked by Pro.unlocked.collectAsState()
    val prefs = remember { AppPrefs(ctx) }
    var captureScope by remember { mutableStateOf(prefs.scope) }
    var lastN by remember { mutableStateOf(prefs.lastN) }
    var keyword by remember { mutableStateOf(prefs.keyword) }
    var jump by remember { mutableStateOf(prefs.jumpToNewest) }
    var autoOpen by remember { mutableStateOf(prefs.autoOpen) }
    var vibrate by remember { mutableStateOf(prefs.vibrate) }
    var autoCopy by remember { mutableStateOf(prefs.autoCopyPrompt) }
    var theme by remember { mutableStateOf(prefs.theme) }
    var accent by remember { mutableStateOf(prefs.accent) }
    var amoled by remember { mutableStateOf(prefs.amoled) }

    Screen("Settings", onBack = nav::back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard("Capture") {
                Text("How much to read, starting from the newest message.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CaptureScope.entries.forEach { s ->
                        FilterChip(selected = s == captureScope, onClick = { captureScope = s; prefs.scope = s }, label = { Text(s.label) })
                    }
                }
                when (captureScope) {
                    CaptureScope.LAST_N -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 50, 100).forEach { n ->
                            FilterChip(selected = n == lastN, onClick = { lastN = n; prefs.lastN = n }, label = { Text("$n messages") })
                        }
                    }
                    CaptureScope.KEYWORD -> OutlinedTextField(
                        value = keyword, onValueChange = { keyword = it; prefs.keyword = it },
                        label = { Text("Stop at the message containing") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Reads upward until this word or phrase appears, and starts the capture there.") },
                    )
                    CaptureScope.ALL -> Unit
                }
                SwitchRow("Go to the newest message first", jump) { jump = it; prefs.jumpToNewest = it }
                SwitchRow("Open the result when done", autoOpen) { autoOpen = it; prefs.autoOpen = it }
                SwitchRow("Vibrate when done", vibrate) { vibrate = it; prefs.vibrate = it }
                SwitchRow("Copy new handoff prompts automatically", autoCopy) { autoCopy = it; prefs.autoCopyPrompt = it }
                Text("Tip: add the \"Capture button\" tile to Quick Settings, or long-press the app icon, to show the button from anywhere. " +
                    "Tap \"Stop and keep\" during a capture to keep what was read; \"Resume capture\" continues later.",
                    style = MaterialTheme.typography.bodySmall)
            }
            SectionCard("Your API key (optional)") {
                Text("Only needed to write handoff prompts inside ContextBridge. Without a key, use \"Send to an AI app\".",
                    style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderType.entries.forEach { p ->
                        FilterChip(selected = p == provider, onClick = { provider = p }, label = { Text(p.label) })
                    }
                }
                Text(provider.note, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { openUrl(ctx, provider.keyUrl) }) { Text("Get a ${provider.label} key →") }
                OutlinedTextField(
                    value = key, onValueChange = { key = it; testResult = null }, label = { Text("API key") }, singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") } },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model, onValueChange = { model = it; testResult = null }, label = { Text("Model") }, singleLine = true,
                    supportingText = { Text("Default: ${provider.defaultModel}") }, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { settings.save(provider, key, model); toast(ctx, "Saved") }) { Text("Save") }
                    OutlinedButton(enabled = key.isNotBlank() && !testing, onClick = {
                        testing = true; testResult = "Testing..."
                        scope.launch {
                            testResult = try {
                                "✓ Works. Reply: " + HandoffGenerator.testKey(provider, key.trim(), model.trim().ifEmpty { provider.defaultModel })
                            } catch (e: Exception) {
                                "✗ ${e.message}"
                            }
                            testing = false
                        }
                    }) { Text("Test key") }
                }
                testResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text("Stored encrypted on this phone and sent only to ${provider.label}.", style = MaterialTheme.typography.bodySmall)
            }
            if (Pro.available) SectionCard("ContextBridge Pro") {
                Text(if (proUnlocked) "Active. Thank you." else "Max capture speed, color themes, handoff styles and more. One-time unlock.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { nav.go("pro") }) { Text(if (proUnlocked) "View Pro" else "See Pro") }
            }
            if (BuildConfig.DONATE_URL.isNotBlank()) SectionCard("Support development") {
                Text("ContextBridge is free and has no ads. A tip keeps it maintained.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { openUrl(ctx, BuildConfig.DONATE_URL) }) { Text("Leave a tip") }
            }
            SectionCard("Help & privacy") {
                TextButton(onClick = { nav.go("guide") }) { Text("Setup guide") }
                TextButton(onClick = { nav.go("privacy") }) { Text("Privacy policy") }
                TextButton(onClick = { openUrl(ctx, Links.ISSUES) }) { Text("Report a problem / request an app") }
            }
            SectionCard("Appearance") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(selected = m == theme, onClick = { theme = m; prefs.theme = m; UiSignals.theme.value = m },
                            label = { Text(m.label) })
                    }
                }
                if (Pro.available) {
                    Text("Accent color", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentTheme.entries.forEach { a ->
                            val locked = a.pro && !proUnlocked
                            FilterChip(selected = a == accent && !locked, onClick = {
                                if (locked) nav.go("pro") else { accent = a; prefs.accent = a; UiSignals.accent.value = a }
                            }, label = { Text(if (locked) "${a.label} (Pro)" else a.label) })
                        }
                    }
                    SwitchRow(if (proUnlocked) "Pure black dark mode" else "Pure black dark mode (Pro)", amoled && proUnlocked) {
                        if (!proUnlocked) nav.go("pro") else { amoled = it; prefs.amoled = it; UiSignals.amoled.value = it }
                    }
                }
            }
            SectionCard("Data") {
                OutlinedButton(onClick = { confirmWipe = true }) { Text("Delete all captures") }
            }
            SectionCard("About") {
                Text("ContextBridge ${BuildConfig.VERSION_NAME} · MIT license · no servers, no analytics.",
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { openUrl(ctx, Links.REPO) }) { Text("Source code on GitHub") }
            }
        }
    }

    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false },
        title = { Text("Delete all captures?") },
        text = { Text("Every captured chat and generated prompt is removed from this phone.") },
        confirmButton = {
            TextButton(onClick = { confirmWipe = false; TranscriptStore.deleteAll(ctx); toast(ctx, "All captures deleted") }) { Text("Delete all") }
        },
        dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Cancel") } },
    )
}
