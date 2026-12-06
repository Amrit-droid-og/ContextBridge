package com.contextbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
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
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
    val code = remember { Pro.installCode(ctx) }
    val pending by Pro.pendingKey.collectAsState()

    fun activate() {
        checking = true
        scope.launch {
            error = Pro.activate(settings, key, code)
            checking = false
            if (error == null) toast(ctx, "Pro unlocked")
        }
    }

    // Opened from an "Activate Pro" link: fill in the key and activate straight away.
    LaunchedEffect(pending) {
        pending?.let { key = it; Pro.pendingKey.value = null; if (!unlocked) activate() }
    }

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
            if (!unlocked && !BuildConfig.PRO_INCLUDED && Pro.upiAvailable) {
                SectionCard("Get Pro with UPI · \u20B9${BuildConfig.UPI_PRICE}", MaterialTheme.colorScheme.primaryContainer) {
                    Text("1. Pay \u20B9${BuildConfig.UPI_PRICE} to ${BuildConfig.UPI_ID} from any UPI app.",
                        style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { payUpi(ctx, code) }) { Text("Pay with UPI") }
                        OutlinedButton(onClick = { copy(ctx, BuildConfig.UPI_ID); toast(ctx, "UPI ID copied") }) { Text("Copy UPI ID") }
                    }
                    Text("2. Email us the 12-digit UPI reference number (UTR) from your payment receipt. " +
                        "Your key arrives by email within a few minutes.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { emailForKey(ctx, code) }) { Text("Email me my key") }
                    Text("3. Tap \"Activate Pro\" in the reply, or paste the key below.", style = MaterialTheme.typography.bodyMedium)
                    Text("Your install code: $code", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
            if (!unlocked && !BuildConfig.PRO_INCLUDED) {
                SectionCard(if (Pro.upiAvailable) "Have a key?" else "Get Pro",
                    if (Pro.upiAvailable) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer) {
                    if (BuildConfig.GUMROAD_URL.isNotBlank()) {
                        Text("Outside India? Buy a license key on Gumroad, then paste it here.", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { openUrl(ctx, BuildConfig.GUMROAD_URL) }) { Text("Buy on Gumroad") }
                    }
                    OutlinedTextField(
                        value = key, onValueChange = { key = it; error = null }, label = { Text("License key") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = !checking && key.isNotBlank(), onClick = ::activate) { Text(if (checking) "Checking..." else "Activate") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

/** Opens the buyer's UPI app with the UPI ID, amount and a note carrying the install code. */
private fun payUpi(ctx: Context, code: String) {
    val uri = Uri.Builder().scheme("upi").authority("pay")
        .appendQueryParameter("pa", BuildConfig.UPI_ID)
        .appendQueryParameter("pn", "ContextBridge")
        .appendQueryParameter("am", BuildConfig.UPI_PRICE + ".00")
        .appendQueryParameter("cu", "INR")
        .appendQueryParameter("tn", "ContextBridge Pro $code")
        .build()
    try {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        toast(ctx, "No UPI app found. Copy the UPI ID and pay from any UPI app.")
    }
}

/** Opens an email to the support address with the install code filled in. */
private fun emailForKey(ctx: Context, code: String) {
    val subject = "ContextBridge Pro key request"
    val body = "Install code: $code\n" +
        "UPI reference number (12 digits): \n\n" +
        "I paid \u20B9${BuildConfig.UPI_PRICE} to ${BuildConfig.UPI_ID}.\n" +
        "(Leave the install code as it is. Your key is emailed back automatically.)"
    val uri = Uri.parse("mailto:${BuildConfig.SUPPORT_EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
    val intent = Intent(Intent.ACTION_SENDTO, uri)
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.SUPPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, body)
    try { ctx.startActivity(intent) } catch (e: ActivityNotFoundException) {
        copy(ctx, BuildConfig.SUPPORT_EMAIL)
        toast(ctx, "No email app found. Address copied: ${BuildConfig.SUPPORT_EMAIL}")
    }
}

private fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ContextBridge", text))
}
