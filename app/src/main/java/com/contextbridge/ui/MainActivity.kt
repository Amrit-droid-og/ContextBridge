package com.contextbridge.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.contextbridge.BuildConfig
import com.contextbridge.update.Updater
import kotlinx.coroutines.launch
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
import com.contextbridge.capture.CaptureService
import com.contextbridge.settings.AppPrefs
import com.contextbridge.settings.SettingsStore
import com.contextbridge.ui.theme.ContextBridgeTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    companion object {
        /** Opens a transcript directly (used by the overlay's "Open result"). */
        const val EXTRA_TRANSCRIPT_ID = "transcript_id"
        const val ACTION_SHOW_BUTTON = "com.contextbridge.action.SHOW_BUTTON"
        const val ACTION_LAST_CAPTURE = "com.contextbridge.action.LAST_CAPTURE"
    }

    private val openRequest = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(this)
        TranscriptStore.init(this)
        AppPrefs(this).let { UiSignals.theme.value = it.theme; UiSignals.accent.value = it.accent; UiSignals.amoled.value = it.amoled }
        com.contextbridge.pro.Pro.init(this, settings)
        Updater.init(this)
        preferHighRefreshRate(window, if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay)
        handleIntent(intent)
        setContent {
            val theme by UiSignals.theme.collectAsState()
            val accent by UiSignals.accent.collectAsState()
            val amoled by UiSignals.amoled.collectAsState()
            val pro by com.contextbridge.pro.Pro.unlocked.collectAsState()
            // Pro looks fall back to the default if Pro is not active.
            ContextBridgeTheme(theme, accent.takeIf { pro || !it.pro } ?: com.contextbridge.settings.AccentTheme.INDIGO, amoled && pro) {
                val update by Updater.state.collectAsState()
                // A newer version is out: nothing else can be used until it is installed.
                if (update != Updater.State.Idle) UpdateScreen(update) else App(settings, openRequest)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        UiSignals.resumeTick.value++
        CaptureService.instance?.setAppInFront(true)
        window.decorView.post {
            requestTopFrameRate(window.decorView, if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay)
        }
        lifecycleScope.launch { Updater.check(this@MainActivity) }
    }

    override fun onPause() {
        CaptureService.instance?.setAppInFront(false)
        super.onPause()
    }

    private fun handleIntent(intent: Intent?) {
        // Debug builds only: test updates against a local server (adb shell am start ... --es update_base http://127.0.0.1:8765).
        if (BuildConfig.DEBUG) intent?.getStringExtra("update_base")?.let { Updater.setDebugBase(this, it.ifBlank { null }) }
        when (intent?.action) {
            // App-icon shortcuts.
            ACTION_SHOW_BUTTON -> {
                val service = CaptureService.instance
                if (service != null) { service.showOverlay(); moveTaskToBack(true); return }
                toast(this, "Turn on ContextBridge in Accessibility first")
            }
            ACTION_LAST_CAPTURE -> TranscriptStore.all.value.firstOrNull()?.let { openRequest.value = it.id }
        }
        intent?.getLongExtra(EXTRA_TRANSCRIPT_ID, 0L)?.takeIf { it > 0 }?.let { openRequest.value = it }
        // "Activate Pro" link from the key email: contextbridge://pro?key=CB1.xxx
        intent?.data?.takeIf { it.scheme == "contextbridge" && it.host == "pro" }?.getQueryParameter("key")
            ?.let { com.contextbridge.pro.Pro.pendingKey.value = it }
    }
}

/** Minimal string-route back stack: "home", "guide", "settings", "privacy", "pro", "transcript/<id>", "handoff/<id>". */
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
        // Opened from the floating panel's "Open result": start on that capture, without a home-screen flash.
        val pending = openRequest.value
        if (pending != null) { openRequest.value = null; mutableStateListOf("home", "transcript/$pending") }
        else mutableStateListOf(if (settings.onboarded) "home" else "guide")
    }
    val nav = remember(stack) { Nav(stack) }
    val request by openRequest.collectAsState()
    val proKeyLink by com.contextbridge.pro.Pro.pendingKey.collectAsState()
    LaunchedEffect(proKeyLink) { if (proKeyLink != null) nav.go("pro") }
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
        route == "pro" -> ProScreen(settings, nav)
        route.startsWith("transcript/") -> TranscriptScreen(id, settings, nav)
        route.startsWith("handoff/") -> HandoffScreen(id, nav)
        else -> HomeScreen(nav)
    }
}
