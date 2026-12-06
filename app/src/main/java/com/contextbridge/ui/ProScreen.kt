package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contextbridge.BuildConfig
import com.contextbridge.pro.Pro
import com.contextbridge.settings.SettingsStore
import kotlinx.coroutines.launch

/** What Pro adds, how to buy it (GitHub build) and where to enter the license key. */
@Composable
fun ProScreen(settings: SettingsStore, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val unlocked by Pro.unlocked.collectAsState()
    var key by remember { mutableStateOf(settings.proKey) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Screen("ContextBridge Pro", onBack = nav::back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (unlocked) "Pro is active. Thank you for supporting ContextBridge."
                else "One-time unlock. No subscription, no account.",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            SectionCard("What you get") {
                StatusLine(true, "Unlock the max capture speed possible, with high accuracy")
                StatusLine(true, "Color themes: Teal, Rose, Amber, Forest and pure black dark mode")
                StatusLine(true, "Handoff styles: Concise, Detailed, Code-focused")
                StatusLine(true, "Custom instructions for every handoff prompt")
                StatusLine(true, "Export all captures as one Markdown file")
                StatusLine(true, "Support an independent, ad-free, open-source app")
                Text("Capturing chats and writing handoff prompts stay free.", style = MaterialTheme.typography.bodySmall)
            }
            if (!unlocked && !BuildConfig.PRO_INCLUDED) {
                SectionCard("Get Pro", MaterialTheme.colorScheme.primaryContainer) {
                    Text("Buy a license key on Gumroad, then paste it here. The key is checked once with Gumroad; " +
                        "nothing else is sent.", style = MaterialTheme.typography.bodySmall)
                    if (BuildConfig.GUMROAD_URL.isNotBlank()) {
                        Button(onClick = { openUrl(ctx, BuildConfig.GUMROAD_URL) }) { Text("Buy Pro") }
                    }
                    OutlinedTextField(
                        value = key, onValueChange = { key = it; error = null }, label = { Text("License key") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = !checking && key.isNotBlank(), onClick = {
                        checking = true
                        scope.launch {
                            error = Pro.activate(settings, key)
                            checking = false
                            if (error == null) toast(ctx, "Pro unlocked")
                        }
                    }) { Text(if (checking) "Checking..." else "Activate") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
