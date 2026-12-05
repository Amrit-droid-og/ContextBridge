package com.contextbridge.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contextbridge.capture.CaptureService
import com.contextbridge.capture.CaptureState
import com.contextbridge.model.TranscriptStore
import com.contextbridge.settings.SettingsStore

/**
 * Interactive first-run guide. Each step checks its own status live, so users see exactly
 * what is left to do. Re-open it any time from Settings.
 */
@Composable
fun GuideScreen(settings: SettingsStore, nav: Nav) {
    val ctx = LocalContext.current
    val status by CaptureState.status.collectAsState()
    val captures by TranscriptStore.all.collectAsState()
    val tick by UiSignals.resumeTick.collectAsState()
    val enabled = remember(tick, status.serviceConnected) { status.serviceConnected || isServiceEnabled(ctx) }
    var methodChosen by rememberSaveable { mutableStateOf(settings.hasKey()) }
    var showDisclosure by remember { mutableStateOf(false) }

    val steps = listOf(enabled, status.overlayVisible || captures.isNotEmpty(), captures.isNotEmpty(), methodChosen)
    val doneCount = steps.count { it }
    val finish = { settings.onboarded = true; nav.reset("home") }

    Screen("Welcome", onBack = if (nav.canGoBack) nav::back else null) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Move any AI chat to any other AI.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("ContextBridge reads a long conversation from an app like Claude, ChatGPT or DeepSeek and turns it into one " +
                "prompt you can paste into a different AI, so you never have to start over.")
            LinearProgressIndicator(progress = { doneCount / 4f }, modifier = Modifier.fillMaxWidth())
            Text("$doneCount of 4 steps done", style = MaterialTheme.typography.labelMedium)

            Step(1, "Turn on ContextBridge in Accessibility", enabled) {
                Text("Android only lets an app read another app's screen through Accessibility. ContextBridge reads text " +
                    "only when you tap Capture, never in the background.")
                if (!enabled) {
                    Button(onClick = {
                        if (settings.disclosureAccepted) openAccessibilitySettings(ctx) else showDisclosure = true
                    }) { Text("Open Accessibility settings") }
                    Text("Find ContextBridge (it may be under \"Downloaded apps\"), switch it on, then come back here.",
                        style = MaterialTheme.typography.bodySmall)
                    if (Build.VERSION.SDK_INT >= 33) {
                        Text("Switch greyed out? Android blocks this for apps installed outside an app store until you allow it: " +
                            "App info → ⋮ menu → Allow restricted settings.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { openAppInfo(ctx) }) { Text("Open App info") }
                    }
                }
            }
            Step(2, "Show the floating capture button", status.overlayVisible || captures.isNotEmpty()) {
                Text("A small panel floats over other apps. Drag it by its title; tap the title to hide it.")
                Button(enabled = status.serviceConnected, onClick = { CaptureService.instance?.showOverlay() }) {
                    Text(if (status.overlayVisible) "Button is showing" else "Show capture button")
                }
            }
            Step(3, "Capture a chat", captures.isNotEmpty()) {
                Text("Open the conversation in your AI app and scroll to the newest message. Tap \"Capture chat\" and keep the " +
                    "screen on while it scrolls up and reads everything (a few seconds for most chats).")
                Text("Works with Claude, ChatGPT and DeepSeek; many other chat apps work too.", style = MaterialTheme.typography.bodySmall)
            }
            Step(4, "Choose how to write the handoff prompt", methodChosen) {
                Text("• No key: send the chat to an AI app you are signed into (Gemini, ChatGPT...). It writes the prompt with your account.")
                Text("• Your API key: ContextBridge writes it in-app with Gemini (free tier), OpenAI, Anthropic or OpenRouter.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { methodChosen = true }) { Text("Use an AI app") }
                    OutlinedButton(onClick = { methodChosen = true; nav.go("settings") }) { Text("Add API key") }
                }
            }

            SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                Text("Private by design", fontWeight = FontWeight.SemiBold)
                Text("Captures stay on your phone. No accounts, no servers, no analytics. Text only leaves your phone when " +
                    "you send it to the AI you choose.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { nav.go("privacy") }) { Text("Read the privacy policy") }
            }
            Button(onClick = finish, modifier = Modifier.fillMaxWidth()) {
                Text(if (doneCount == 4) "Finish" else "Skip for now")
            }
        }
    }
    if (showDisclosure) DisclosureDialog(
        onAgree = { showDisclosure = false; settings.disclosureAccepted = true; openAccessibilitySettings(ctx) },
        onDismiss = { showDisclosure = false },
    )
}

/** Shown before the user turns on the Accessibility service (required by Google Play, good practice anyway). */
@Composable
private fun DisclosureDialog(onAgree: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("How ContextBridge uses Accessibility") },
    text = {
        Text("ContextBridge uses the Accessibility service to read the text of the chat on your screen and to scroll it, " +
            "only after you tap \"Capture chat\". It does not read anything else, does not run in the background and " +
            "takes no screenshots. The captured text is stored only on this phone and is sent only to an AI app or " +
            "provider you choose. ContextBridge does not collect or share any data with us.")
    },
    confirmButton = { TextButton(onClick = onAgree) { Text("Agree and continue") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("No thanks") } },
)

@Composable
private fun Step(number: Int, title: String, done: Boolean, content: @Composable () -> Unit) {
    SectionCard(container = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (done) "✓" else "$number", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (!done || number == 2) content()
    }
}
