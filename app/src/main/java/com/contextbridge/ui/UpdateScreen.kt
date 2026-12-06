package com.contextbridge.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.contextbridge.update.Updater
import kotlinx.coroutines.launch

/** Shown instead of the app while an update is required. It updates by itself, or with one tap. */
@Composable
fun UpdateScreen(state: Updater.State) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick by UiSignals.resumeTick.collectAsState()
    val canInstall = remember(tick) { Updater.canInstall(ctx) }
    var autoStarted by rememberSaveable { mutableStateOf(false) }
    var waitingForPermission by rememberSaveable { mutableStateOf(false) }
    val version = when (state) {
        is Updater.State.Required -> state.version
        is Updater.State.Downloading -> state.version
        is Updater.State.Installing -> state.version
        is Updater.State.Failed -> state.version
        Updater.State.Idle -> ""
    }

    fun start() = scope.launch { Updater.update(ctx) }
    fun allowInstalls() {
        waitingForPermission = true
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
        }
    }

    // Update by itself: right away if installs are allowed, or as soon as the user comes back having allowed them.
    LaunchedEffect(state, canInstall) {
        if (state is Updater.State.Required && canInstall && (!autoStarted || waitingForPermission)) {
            autoStarted = true; waitingForPermission = false; start()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
            Text("Update required", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "ContextBridge $version is available. Update to keep using the app. Your captures, settings and Pro stay.",
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
            )
            when (state) {
                is Updater.State.Downloading -> {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading... ${(state.progress * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                }
                is Updater.State.Installing -> {
                    CircularProgressIndicator()
                    Text("Installing... If Android asks, tap Update.", textAlign = TextAlign.Center)
                }
                is Updater.State.Failed -> {
                    Text(state.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    Button(onClick = { if (canInstall) start() else allowInstalls() }, Modifier.fillMaxWidth()) { Text("Try again") }
                    TextButton(onClick = { openUrl(ctx, Updater.pageUrl(ctx)) }) { Text("Download from the website instead") }
                }
                else -> if (canInstall) {
                    Button(onClick = { start() }, Modifier.fillMaxWidth()) { Text("Update now") }
                } else {
                    Text("One-time step: let ContextBridge install its own updates. After that, updates install by themselves.",
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { allowInstalls() }, Modifier.fillMaxWidth()) { Text("Allow and update") }
                }
            }
            TextButton(onClick = { openUrl(ctx, Updater.pageUrl(ctx)) }) { Text("What's new") }
        }
    }
}
