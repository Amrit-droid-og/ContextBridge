package com.contextbridge.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import com.contextbridge.model.TranscriptStore
import com.contextbridge.settings.SettingsStore
import com.contextbridge.ui.theme.ContextBridgeTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    companion object {
        /** Opens a transcript directly (used by the overlay's "Open result"). */
        const val EXTRA_TRANSCRIPT_ID = "transcript_id"
    }

    private val openRequest = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(this)
        TranscriptStore.init(this)
        handleIntent(intent)
        setContent { ContextBridgeTheme { App(settings, openRequest) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        UiSignals.resumeTick.value++
    }

    private fun handleIntent(intent: Intent?) {
        intent?.getLongExtra(EXTRA_TRANSCRIPT_ID, 0L)?.takeIf { it > 0 }?.let { openRequest.value = it }
    }
}

/** Minimal string-route back stack: "home", "guide", "settings", "privacy", "transcript/<id>", "handoff/<id>". */
class Nav(private val stack: SnapshotStateList<String>) {
    val route: String get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    fun go(route: String) { if (stack.last() != route) stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun reset(route: String) { stack.clear(); stack.add(route) }
}

@Composable
fun App(settings: SettingsStore, openRequest: MutableStateFlow<Long?>) {
    val stack = rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() })) {
        mutableStateListOf(if (settings.onboarded) "home" else "guide")
    }
    val nav = remember(stack) { Nav(stack) }
    val request by openRequest.collectAsState()
    LaunchedEffect(request) {
        request?.let { id -> nav.reset("home"); nav.go("transcript/$id"); openRequest.value = null }
    }
    BackHandler(enabled = nav.canGoBack) { nav.back() }

    val route = nav.route
    val id = route.substringAfter('/', "").toLongOrNull() ?: 0L
    when {
        route == "guide" -> GuideScreen(settings, nav)
        route == "settings" -> SettingsScreen(settings, nav)
        route == "privacy" -> PrivacyScreen(nav)
        route.startsWith("transcript/") -> TranscriptScreen(id, settings, nav)
        route.startsWith("handoff/") -> HandoffScreen(id, nav)
        else -> HomeScreen(nav)
    }
}
