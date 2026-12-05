package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** In-app copy of PRIVACY.md. Keep the two in sync. */
@Composable
fun PrivacyScreen(nav: Nav) {
    val ctx = LocalContext.current
    val sections = listOf(
        "Summary" to "ContextBridge has no servers, no accounts, no analytics and no ads. Your chats stay on your phone. " +
            "Text leaves the phone only when you send it to an AI provider or app you choose.",
        "What is read" to "The Accessibility service reads the text of the chat on screen only after you tap \"Capture chat\". " +
            "It ignores everything else, never runs in the background, and never takes screenshots. " +
            "\"Check this screen\" reads only the app name and whether a scrollable list exists.",
        "What is stored" to "Captures and generated prompts are saved in the app's private storage on this phone. " +
            "Delete one capture from its screen, or all of them in Settings. Uninstalling removes everything.",
        "Your API key" to "Stored encrypted with Android's Keystore (EncryptedSharedPreferences) and excluded from backups. " +
            "It is sent only to the provider it belongs to.",
        "What leaves your phone" to "Only what you explicitly send: (1) with an API key, the transcript goes directly to the provider " +
            "you selected (Google Gemini, OpenAI, Anthropic or OpenRouter) over HTTPS; (2) with \"Send to AI app\", the transcript " +
            "is handed to the app you pick through Android's share system. Their privacy policies apply to what you send them.",
        "Pro license" to "If you activate Pro in the GitHub version, your license key and the product ID are sent once to " +
            "Gumroad to check the purchase. Nothing else is sent. The Google Play version needs no key.",
        "Permissions" to "Accessibility (to read the chat you capture) and Internet (only for API calls you start). Nothing else.",
        "Open source" to "The full source code is public under the MIT license, so anyone can verify these claims.",
    )
    Screen("Privacy policy", onBack = nav::back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sections.forEach { (title, body) ->
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { openUrl(ctx, "${Links.REPO}/blob/main/PRIVACY.md") }) { Text("Full policy on GitHub") }
        }
    }
}
