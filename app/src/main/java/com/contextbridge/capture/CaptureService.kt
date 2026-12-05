package com.contextbridge.capture

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.contextbridge.BuildConfig
import com.contextbridge.model.KnownApps
import com.contextbridge.model.Message
import com.contextbridge.model.Transcript
import com.contextbridge.model.TranscriptStore
import com.contextbridge.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * Reads the chat on screen, but only after the user taps "Capture" on the floating overlay.
 * Accessibility events are ignored unless a capture is running, and then only used as a
 * "UI has settled after scrolling" signal. Nothing is read in the background.
 */
class CaptureService : AccessibilityService() {

    companion object {
        const val TAG = "CtxBridge"
        private const val DEBUG_SHOW = "com.contextbridge.debug.SHOW"
        private const val DEBUG_PROBE = "com.contextbridge.debug.PROBE"
        private const val DEBUG_CAPTURE = "com.contextbridge.debug.CAPTURE"
        private const val DEBUG_CANCEL = "com.contextbridge.debug.CANCEL"
        private const val BRAND = 0xFF6366F1.toInt()

        /** Set while the service is connected; the app uses it to show the overlay. */
        @Volatile
        var instance: CaptureService? = null
            private set

        /** The user wants the panel shown. Survives the system re-binding the service. */
        @Volatile
        private var overlayWanted = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val config = CaptureConfig()
    var roleStrategy: RoleStrategy = DefaultRoleStrategy()

    // Overlay views
    private var overlay: View? = null
    private lateinit var statusText: TextView
    private lateinit var probeBtn: TextView
    private lateinit var captureBtn: TextView
    private lateinit var cancelBtn: TextView
    private lateinit var openBtn: TextView
    private var lastSavedId = 0L

    /** Debug builds only: lets developers drive a capture over adb (see README). */
    private val debugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Debug command: ${intent.action}")
            when (intent.action) {
                DEBUG_SHOW -> showOverlay()
                DEBUG_PROBE -> probe()
                DEBUG_CAPTURE -> startCapture()
                DEBUG_CANCEL -> cancelCapture()
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        Log.i(TAG, "Service connected")
        if (overlayWanted) showOverlay() // the system re-bound us; restore the panel
        if (BuildConfig.DEBUG) {
            val filter = IntentFilter().apply { listOf(DEBUG_SHOW, DEBUG_PROBE, DEBUG_CAPTURE, DEBUG_CANCEL).forEach(::addAction) }
            ContextCompat.registerReceiver(this, debugReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        CaptureState.update { it.copy(serviceConnected = true, message = "Service connected") }
    }

    /**
     * Events are not needed: the capture loop polls the list's position until a scroll has settled,
     * which is more reliable than content-changed events (they arrive before animations finish).
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = cancelCapture()

    override fun onDestroy() {
        Log.i(TAG, "Service destroyed")
        instance = null
        if (BuildConfig.DEBUG) runCatching { unregisterReceiver(debugReceiver) }
        removeOverlay()
        scope.cancel()
        CaptureState.update { it.copy(serviceConnected = false, running = false) }
        super.onDestroy()
    }

    // ---------------------------------------------------------------- overlay

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** A rounded, flat button (plain Views keep the overlay free of Compose lifecycle plumbing). */
    private fun pill(label: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(fg)
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(bg) }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) }
    }

    /**
     * Shows the floating control panel (TYPE_ACCESSIBILITY_OVERLAY: no extra permission).
     * Drag it by its title row.
     */
    fun showOverlay() {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val lp = WindowManager.LayoutParams(
            dp(196),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(8); y = dp(120) }

        val title = TextView(this).apply {
            text = "ContextBridge  ✕"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(2))
        }
        statusText = TextView(this).apply {
            setTextColor(0xCCFFFFFF.toInt()); textSize = 12f
            text = "Open a chat, scroll to the latest message, then tap Capture."
        }
        captureBtn = pill("Capture chat", BRAND, Color.WHITE) { startCapture() }
        probeBtn = pill("Check this screen", 0x33FFFFFF, Color.WHITE) { probe() }
        cancelBtn = pill("Cancel", 0xFFDC2626.toInt(), Color.WHITE) { cancelCapture() }.apply { visibility = View.GONE }
        openBtn = pill("Open result", Color.WHITE, BRAND) { openApp() }.apply { visibility = View.GONE }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xF01E1B4B.toInt()) }
            elevation = dp(8).toFloat()
            listOf(title, statusText, captureBtn, probeBtn, cancelBtn, openBtn).forEach(::addView)
        }
        // Tap the title to hide; drag it to move the panel.
        title.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0f; var startY = 0f; var lpX = 0; var lpY = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { startX = e.rawX; startY = e.rawY; lpX = lp.x; lpY = lp.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - startX; val dy = e.rawY - startY
                        if (moved || dx * dx + dy * dy > dp(6) * dp(6)) {
                            moved = true
                            lp.x = lpX - dx.toInt() // gravity END: x grows leftward
                            lp.y = lpY + dy.toInt()
                            runCatching { wm.updateViewLayout(panel, lp) }
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) hideOverlay()
                }
                return true
            }
        })
        wm.addView(panel, lp)
        overlay = panel
        overlayWanted = true
        CaptureState.update { it.copy(overlayVisible = true) }
        Log.d(TAG, "Overlay shown")
    }

    /** Hides the panel at the user's request. */
    fun hideOverlay() {
        overlayWanted = false
        removeOverlay()
    }

    private fun removeOverlay() {
        overlay?.let { runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } }
        overlay = null
        CaptureState.update { it.copy(overlayVisible = false) }
    }

    private fun setOverlay(status: String, running: Boolean, done: Boolean = false) {
        if (overlay == null) return
        statusText.text = status
        probeBtn.visibility = if (running) View.GONE else View.VISIBLE
        captureBtn.visibility = if (running) View.GONE else View.VISIBLE
        cancelBtn.visibility = if (running) View.VISIBLE else View.GONE
        openBtn.visibility = if (done) View.VISIBLE else View.GONE
    }

    /** Opens the app on the newest capture. */
    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TRANSCRIPT_ID, lastSavedId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
    }

    // ---------------------------------------------------------------- capture

    /** The foreground app window (never our own app or overlay). */
    private fun targetRoot(): AccessibilityNodeInfo? {
        val appWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val w = appWindows.firstOrNull { it.isFocused } ?: appWindows.firstOrNull { it.isActive } ?: appWindows.firstOrNull()
        val root = w?.root ?: rootInActiveWindow
        return root?.takeIf { it.packageName?.toString() != packageName }
    }

    /** Checks target app + scrollable node without reading any message text. */
    private fun probe() {
        val root = targetRoot()
        val pkg = root?.packageName?.toString()
        val found = root?.let { NodeReader.findScrollable(it) != null }
        Log.i(TAG, "Probe: package=$pkg scrollable=$found")
        val name = pkg?.let { KnownApps.label(this, it) }
        val msg = when {
            root == null -> "No app window found. Open a chat first."
            found != true -> "$name: no scrollable chat found on this screen."
            else -> "$name: ready. Tap Capture chat."
        }
        CaptureState.update { it.copy(targetPackage = pkg, scrollableFound = found, message = msg) }
        setOverlay(msg, running = false)
    }

    private fun startCapture() {
        if (job?.isActive == true) return
        job = scope.launch { runCapture() }
    }

    private fun cancelCapture() {
        if (job?.isActive == true) {
            Log.i(TAG, "Capture cancelled by user")
            job?.cancel()
        }
    }

    private suspend fun runCapture() {
        val stitcher = Stitcher()
        var pkg: String? = null
        var result = "Done"
        Log.i(TAG, "Capture started")
        CaptureState.update { it.copy(running = true, captured = 0, message = "Capturing...") }
        setOverlay("Capturing... keep this screen open.", running = true)
        try {
            var scrolls = 0
            var lastLayout: List<String>? = null
            var retried = false
            var scroll: AccessibilityNodeInfo? = null
            var profile = AppProfile()
            while (true) {
                coroutineContext.ensureActive()
                // Reuse the list node (refresh is much cheaper than searching the whole window).
                if (scroll?.refresh() != true) {
                    val root = targetRoot()
                    if (root == null) { result = "No target app window"; break }
                    pkg = root.packageName?.toString()
                    profile = AppProfile.forPackage(pkg)
                    scroll = NodeReader.findScrollable(root)
                }
                if (scroll == null) {
                    result = if (scrolls == 0) "No scrollable list found" else "List disappeared; stopped"
                    break
                }
                val container = Rect().also(scroll::getBoundsInScreen)
                val raw = NodeReader.readItems(scroll, profile)
                if (scrolls == 0) {
                    CaptureState.update { it.copy(targetPackage = pkg, scrollableFound = true) }
                    if (raw.isEmpty()) { result = "No readable text (secure window or custom-drawn UI?)"; break }
                }

                // After a scroll the rows must have moved. If not, the screen has not updated yet:
                // re-read once after a pause rather than scrolling past an unread screen. If it still
                // has not moved, the list cannot scroll further.
                // Fingerprint = bounds + text per row (a single tall row can keep the same top edge).
                val layout = raw.map { "${it.textBounds.toShortString()}#${it.text.hashCode()}" }
                if (scrolls > 0 && layout == lastLayout) {
                    if (!retried) { retried = true; delay(config.staleRetryMs); continue }
                    Log.i(TAG, "Top reached: content stopped moving"); break
                }
                retried = false
                lastLayout = layout

                if (BuildConfig.DEBUG || scrolls == 0) NodeReader.logStructure(raw)
                val roles = roleStrategy.assign(raw, container)
                val page = raw.flatMapIndexed { i, row -> row.paragraphs.map { Stitcher.Item(roles[i], it) } }
                val added = stitcher.addOlderPage(page)
                Log.d(TAG, "Page $scrolls: ${raw.size} rows, +$added new, total ${stitcher.size}")
                CaptureState.update { it.copy(captured = stitcher.size) }
                setOverlay("Reading... ${stitcher.size} blocks so far", running = true)
                if (stitcher.size >= config.maxItems || scrolls >= config.maxScrolls) {
                    result = "Stopped at hard cap"; Log.w(TAG, result); break
                }

                // Speed-up: some apps (ChatGPT) expose a tall message's off-screen text. Everything
                // between the topmost text read and the viewport is then already captured, so scroll
                // past it several screens at once without reading (each scroll moves about one screen).
                val covered = container.top - (raw.firstOrNull()?.textBounds?.top ?: container.top)
                val steps = (covered / container.height().coerceAtLeast(1)).coerceIn(1, config.maxSkipScreens)
                val before = NodeReader.fingerprint(scroll)
                var done = 0
                while (done < steps && NodeReader.scrollUp(scroll)) {
                    done++
                    if (done < steps) delay(config.skipDelayMs)
                }
                if (done == 0) { Log.i(TAG, "Top reached: scroll action failed"); break }
                if (steps > 1) Log.d(TAG, "Skipped $done screens of already-read text")
                scrolls += done
                awaitScrollSettled(scroll, before)
            }
        } catch (e: CancellationException) {
            result = "Cancelled"
        } catch (e: Exception) {
            Log.e(TAG, "Capture failed", e)
            result = "Error: ${e.message}"
        } finally {
            val count = saveTranscript(pkg, stitcher)
            val msg = if (count > 0) "$result: $count messages captured." else "$result."
            Log.i(TAG, msg)
            CaptureState.update { it.copy(running = false, captured = count, message = msg) }
            setOverlay(msg, running = false, done = count > 0)
        }
    }

    /**
     * Waits until the list has moved away from [before] and then stopped moving (Compose animates
     * accessibility scrolls). Reading mid-animation would let the next scroll skip unread content.
     */
    private suspend fun awaitScrollSettled(scroll: AccessibilityNodeInfo, before: String) {
        var prev = before
        var stableFor = 0
        val deadline = System.currentTimeMillis() + config.maxSettleMs
        while (System.currentTimeMillis() < deadline) {
            delay(config.pollMs)
            val cur = NodeReader.fingerprint(scroll)
            stableFor = if (cur == prev) stableFor + 1 else 0
            if (cur != before && stableFor >= config.stablePolls) return
            prev = cur
        }
        Log.d(TAG, "Settle timeout")
    }

    /** Builds messages (merging consecutive same-role rows) and stores them. Returns message count. */
    private fun saveTranscript(pkg: String?, stitcher: Stitcher): Int {
        val items = stitcher.result()
        if (items.isEmpty()) return 0
        val roles = roleStrategy.refine(items.map { it.role })
        val messages = mutableListOf<Message>()
        items.forEachIndexed { i, item ->
            val role = roles[i]
            val last = messages.lastOrNull()
            // Items are paragraphs; consecutive paragraphs from the same speaker form one message.
            if (last != null && last.role == role) {
                // List markers ("•", "3.") are separate text nodes; keep them on the item's line.
                val sep = if (NodeReader.LIST_MARKER.matches(last.text.substringAfterLast('\n'))) " " else "\n"
                messages[messages.lastIndex] = last.copy(text = last.text + sep + item.text)
            } else {
                messages += Message(role, item.text, messages.size)
            }
        }
        val t = Transcript(pkg ?: "unknown", System.currentTimeMillis(), messages)
        TranscriptStore.save(this, t)
        lastSavedId = t.id
        return messages.size
    }
}
