package com.contextbridge.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.contextbridge.BuildConfig
import com.contextbridge.pro.Pro
import com.contextbridge.settings.AppPrefs
import com.contextbridge.settings.SettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Brand gradient used by the Pro banner and header, independent of the chosen accent. */
val ProGradient = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF0D9488)))

private val PRICE get() = "₹${BuildConfig.UPI_PRICE.ifBlank { "99" }}"

private val benefits = listOf(
    "Max speed" to "Unlock the max capture speed possible, with high accuracy",
    "Color themes" to "Teal, Rose, Amber, Forest and a pure black dark mode",
    "Handoff styles" to "Concise, Detailed and Code-focused prompts",
    "Custom instructions" to "Tell every handoff prompt what to focus on, in any language",
    "Export everything" to "All your captures in one Markdown file",
    "Support the app" to "Keep ContextBridge independent, ad-free and open source",
)

/** Home-screen banner inviting the user to get Pro. */
@Composable
fun ProBanner(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ProGradient).padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ContextBridge Pro", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Max capture speed, color themes, handoff styles and more.", color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF3730A3))) {
                    Text("Get Pro · $PRICE", fontWeight = FontWeight.SemiBold)
                }
                Text("One-time. Yours forever.", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** What Pro adds, a one-tap UPI purchase that unlocks by itself, and a place to paste a key. */
@Composable
fun ProScreen(settings: SettingsStore, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { AppPrefs(ctx) }
    val unlocked by Pro.unlocked.collectAsState()
    val pending by Pro.pendingKey.collectAsState()
    val code = remember { Pro.installCode(ctx) }

    var key by remember { mutableStateOf("") }
    var ref by remember { mutableStateOf(prefs.pendingRef) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(prefs.pendingRef.isNotBlank() && Pro.keyServiceAvailable) }
    var showKeyField by remember { mutableStateOf(false) }

    fun activate(k: String) {
        busy = true
        scope.launch {
            message = Pro.activate(settings, k, code)
            busy = false
            if (message == null) { prefs.pendingRef = ""; toast(ctx, "Pro unlocked. Enjoy!") }
        }
    }

    /** Payment done: get the key automatically if the key service is set up, otherwise by email. */
    fun paid(reference: String) {
        ref = reference
        prefs.pendingRef = reference
        message = null
        if (Pro.keyServiceAvailable) waiting = true else emailForKey(ctx, code, reference)
    }

    val upiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val r = Pro.parseUpiResult(result.data)
        when {
            r.success && r.ref != null -> paid(r.ref)
            r.success -> message = "Payment done. Enter the 12-digit UPI reference number from your receipt below."
            result.resultCode == Activity.RESULT_CANCELED && r.raw.isEmpty() ->
                message = "If you paid, enter the 12-digit UPI reference number from your receipt below."
            else -> message = "The payment didn't go through. You can try again, or pay $PRICE to ${BuildConfig.UPI_ID} from any UPI app."
        }
    }

    // Waiting for the key service to confirm the payment: ask every 15 s for up to 10 minutes.
    LaunchedEffect(waiting, ref) {
        if (!waiting || ref.isBlank()) return@LaunchedEffect
        repeat(40) {
            when (val r = Pro.requestKey(code, ref)) {
                is Pro.KeyResult.Key -> { waiting = false; activate(r.key); return@LaunchedEffect }
                is Pro.KeyResult.Error -> { waiting = false; message = r.message; return@LaunchedEffect }
                Pro.KeyResult.Pending -> delay(15_000)
            }
        }
        waiting = false
        message = "Still waiting for the payment to show up. Tap \"Check again\" in a few minutes, or get the key by email."
    }

    // Opened from an "Activate Pro" link: activate straight away.
    LaunchedEffect(pending) { pending?.let { Pro.pendingKey.value = null; key = it; if (!unlocked) activate(it) } }

    Screen("ContextBridge Pro", onBack = nav::back) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ProGradient).padding(22.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (unlocked) "Pro is active" else "Get more from every handoff", color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(if (unlocked) "Thank you for supporting ContextBridge. Everything below is unlocked."
                        else "One payment of $PRICE. No subscription, no account, yours forever.",
                        color = Color.White.copy(alpha = 0.9f))
                }
            }

            // Benefits
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    benefits.forEach { (title, text) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp).padding(top = 2.dp))
                            Column {
                                Text(title, fontWeight = FontWeight.SemiBold)
                                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text("Capturing chats and writing handoff prompts stay free.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (!unlocked && !BuildConfig.PRO_INCLUDED) {
                if (Pro.upiAvailable) {
                    when {
                        waiting -> Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                CircularProgressIndicator(Modifier.size(28.dp))
                                Column {
                                    Text("Confirming your payment...", fontWeight = FontWeight.SemiBold)
                                    Text("Usually under a minute. Pro unlocks by itself; you can leave this screen.",
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        else -> {
                            Button(onClick = { payUpi(ctx, code)?.let { upiLauncher.launch(it) } }, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().height(56.dp)) {
                                Text("Pay $PRICE with UPI", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("Opens GPay, PhonePe, Paytm or any UPI app. Pro unlocks right after you pay.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

                    // Fallback: paid some other way, or the UPI app didn't report back.
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Already paid?", fontWeight = FontWeight.SemiBold)
                            Text("Pay $PRICE to ${BuildConfig.UPI_ID} from any UPI app, then enter the 12-digit UPI reference " +
                                "number (UTR) from the receipt.", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(value = ref, onValueChange = { ref = it.filter(Char::isDigit).take(12); message = null },
                                label = { Text("UPI reference number") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = ref.length == 12 && !waiting, onClick = { paid(ref) }) {
                                    Text(if (Pro.keyServiceAvailable) "Unlock Pro" else "Email me my key")
                                }
                                TextButton(onClick = { copy(ctx, BuildConfig.UPI_ID); toast(ctx, "UPI ID copied") }) { Text("Copy UPI ID") }
                            }
                            if (Pro.keyServiceAvailable && BuildConfig.SUPPORT_EMAIL.isNotBlank() && ref.length == 12) {
                                TextButton(onClick = { emailForKey(ctx, code, ref) }) { Text("Get the key by email instead") }
                            }
                        }
                    }
                }

                if (BuildConfig.GUMROAD_URL.isNotBlank()) {
                    OutlinedButton(onClick = { openUrl(ctx, BuildConfig.GUMROAD_URL) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (Pro.upiAvailable) "Outside India? Buy on Gumroad" else "Buy Pro on Gumroad")
                    }
                }

                // Paste a key (from the email or Gumroad).
                if (!showKeyField && Pro.upiAvailable) {
                    TextButton(onClick = { showKeyField = true }) { Text("I have a key") }
                } else {
                    OutlinedTextField(value = key, onValueChange = { key = it; message = null }, label = { Text("License key") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && key.isNotBlank(), onClick = { activate(key) }) { Text(if (busy) "Checking..." else "Activate") }
                }
                if (!Pro.upiAvailable) message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                Text("Install code: $code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            ProQuestions(ctx)
        }
    }
}

private val questions = listOf(
    "Is it really one-time?" to "Yes. Pay once and keep Pro forever on this phone. Nothing renews.",
    "Where is the UPI reference number?" to "In your UPI app's payment details: 12 digits, called UTR, UPI Ref No. " +
        "or UPI transaction ID. Bank SMS show it too.",
    "I reinstalled the app" to "Enter the same reference number under \"Already paid?\" and Pro comes back.",
    "I got a new phone" to "Keys work on the phone that bought them. Email us with the reference number and the " +
        "new phone's install code (bottom of this screen).",
    "Is it safe?" to "You pay in your own UPI app; ContextBridge never sees your bank details or PIN. To unlock, it " +
        "sends only the install code and the payment's reference number.",
)

@Composable
private fun ProQuestions(ctx: Context) {
    var open by remember { mutableStateOf<Int?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Questions", fontWeight = FontWeight.SemiBold)
            questions.forEachIndexed { i, (q, a) ->
                TextButton(onClick = { open = if (open == i) null else i }, modifier = Modifier.fillMaxWidth()) {
                    Text(q, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
                }
                if (open == i) Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { openUrl(ctx, "${Links.REPO}/blob/main/docs/PRO.md") }) { Text("Full guide") }
                if (BuildConfig.SUPPORT_EMAIL.isNotBlank()) OutlinedButton(onClick = {
                    openUrl(ctx, "mailto:${BuildConfig.SUPPORT_EMAIL}?subject=${Uri.encode("ContextBridge Pro help")}")
                }) { Text("Email us") }
            }
        }
    }
}

/** The UPI payment intent: UPI ID, amount, and a note with the install code. Null if no UPI app is installed. */
private fun payUpi(ctx: Context, code: String): Intent? {
    val uri = Uri.Builder().scheme("upi").authority("pay")
        .appendQueryParameter("pa", BuildConfig.UPI_ID)
        .appendQueryParameter("pn", "ContextBridge")
        .appendQueryParameter("am", BuildConfig.UPI_PRICE + ".00")
        .appendQueryParameter("cu", "INR")
        .appendQueryParameter("tn", "ContextBridge Pro $code")
        .build()
    val intent = Intent(Intent.ACTION_VIEW, uri)
    if (intent.resolveActivity(ctx.packageManager) == null &&
        ctx.packageManager.queryIntentActivities(intent, 0).isEmpty()) {
        copy(ctx, BuildConfig.UPI_ID)
        toast(ctx, "No UPI app found. UPI ID copied: ${BuildConfig.UPI_ID}")
        return null
    }
    return Intent.createChooser(intent, "Pay with")
}

/** Opens an email to the support address with the install code and reference number filled in. */
private fun emailForKey(ctx: Context, code: String, ref: String) {
    if (BuildConfig.SUPPORT_EMAIL.isBlank()) return
    val subject = "ContextBridge Pro key request"
    val body = "Install code: $code\n" +
        "UPI reference number (12 digits): $ref\n\n" +
        "I paid $PRICE to ${BuildConfig.UPI_ID}.\n" +
        "(Just send this email. Your key is emailed back automatically within a few minutes.)"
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
