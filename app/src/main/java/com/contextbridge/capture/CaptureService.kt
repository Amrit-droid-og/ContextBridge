package com.contextbridge.capture

import com.contextbridge.ui.preferHighRefreshRate
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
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
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.contextbridge.BuildConfig
import com.contextbridge.settings.SettingsStore
import com.contextbridge.pro.Pro
import com.contextbridge.settings.AppPrefs
import com.contextbridge.settings.CaptureScope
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
        private const val DEBUG_RESUME = "com.contextbridge.debug.RESUME"
        private const val DEBUG_RESET_PRO = "com.contextbridge.debug.RESET_PRO"
        private const val BRAND = 0xFF6366F1.toInt()
        private const val JUMP_BURST = 5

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
    private var config = CaptureConfig.FAST
    var roleStrategy: RoleStrategy = DefaultRoleStrategy()

    // Overlay views
    private var overlay: View? = null
    private lateinit var statusText: TextView
    private lateinit var probeBtn: TextView
    private lateinit var captureBtn: TextView
    private lateinit var stopBtn: TextView
    private lateinit var resumeBtn: TextView
    private lateinit var openBtn: TextView
    private var overlayParams: WindowManager.LayoutParams? = null
    private val prefs by lazy { AppPrefs(this) }

    // Last capture, kept so a stopped capture can be resumed.
    private var lastSavedId = 0L
    private var lastStitcher: Stitcher? = null
    private var lastPkg: String? = null
    private var lastDurationMs = 0L
    private var canResume = false

    /** Debug builds only: lets developers drive a capture over adb (see README). */
    private val debugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Debug command: ${intent.action}")
            when (intent.action) {
                DEBUG_SHOW -> showOverlay()
                DEBUG_PROBE -> probe()
                DEBUG_CAPTURE -> {
                    // Optional extras for testing limits: --es scope LAST_N --ei n 4 / --es scope KEYWORD --es keyword x
                    intent.getStringExtra("scope")?.let { prefs.scope = CaptureScope.valueOf(it) }
                    if (intent.hasExtra("n")) prefs.lastN = intent.getIntExtra("n", 20)
                    intent.getStringExtra("keyword")?.let { prefs.keyword = it }
                    // --es speed FAST|STANDARD forces a capture speed for timing tests
                    debugSpeed = intent.getStringExtra("speed")
                    startCapture()
                }
                DEBUG_RESUME -> startCapture(resume = true)
                DEBUG_RESET_PRO -> {
                    // Debug builds only: lock Pro again to test buying it.
                    SettingsStore(this@CaptureService).run { proUnlocked = false; proKey = "" }
                    getSharedPreferences("pro_backup", MODE_PRIVATE).edit().clear().apply()
                    prefs.pendingRef = ""
                    Pro.init(this@CaptureService, SettingsStore(this@CaptureService))
                    Log.i(TAG, "Pro reset for testing")
                }
                DEBUG_CANCEL -> cancelCapture()
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        Log.i(TAG, "Service connected")
        Pro.init(this, SettingsStore(this))
        if (overlayWanted) showOverlay() // the system re-bound us; restore the panel
        if (BuildConfig.DEBUG) {
            val filter = IntentFilter().apply { listOf(DEBUG_SHOW, DEBUG_PROBE, DEBUG_CAPTURE, DEBUG_CANCEL, DEBUG_RESUME, DEBUG_RESET_PRO).forEach(::addAction) }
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

    private val wm get() = getSystemService(WINDOW_SERVICE) as WindowManager

    fun toggleOverlay() = if (overlay != null) hideOverlay() else showOverlay()

    /**
     * Shows the floating control panel (TYPE_ACCESSIBILITY_OVERLAY: no extra permission).
     * Drag it by its title row; it remembers where you left it.
     */
    fun showOverlay() {
        if (overlay != null) return
        val lp = WindowManager.LayoutParams(
            dp(196),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = prefs.overlayX.takeIf { it >= 0 } ?: dp(8)
            y = prefs.overlayY.takeIf { it >= 0 } ?: dp(120)
            preferHighRefreshRate(getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY))
        }
        overlayParams = lp

        val title = TextView(this).apply {
            text = "ContextBridge  ✕"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(2))
        }
        statusText = TextView(this).apply { setTextColor(0xCCFFFFFF.toInt()); textSize = 12f }
        captureBtn = pill("Capture chat", BRAND, Color.WHITE) { startCapture() }
        probeBtn = pill("Check this screen", 0x33FFFFFF, Color.WHITE) { probe() }
        stopBtn = pill("Stop and keep", 0xFFDC2626.toInt(), Color.WHITE) { stopCapture() }
        resumeBtn = pill("Resume capture", 0x33FFFFFF, Color.WHITE) { startCapture(resume = true) }
        openBtn = pill("Open result", Color.WHITE, BRAND) { openApp() }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xF01E1B4B.toInt()) }
            elevation = dp(8).toFloat()
            listOf(title, statusText, captureBtn, resumeBtn, probeBtn, stopBtn, openBtn).forEach(::addView)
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
                            lp.x = (lpX - dx.toInt()).coerceAtLeast(0) // gravity END: x grows leftward
                            lp.y = (lpY + dy.toInt()).coerceAtLeast(0)
                            runCatching { wm.updateViewLayout(panel, lp) }
                        }
                    }
                    MotionEvent.ACTION_UP -> if (moved) { prefs.overlayX = lp.x; prefs.overlayY = lp.y } else hideOverlay()
                }
                return true
            }
        })
        wm.addView(panel, lp)
        com.contextbridge.ui.requestTopFrameRate(panel, getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY))
        overlay = panel
        overlayWanted = true
        setOverlay(if (job?.isActive == true) "Capturing..." else idleText(), running = job?.isActive == true, done = lastSavedId != 0L)
        CaptureState.update { it.copy(overlayVisible = true) }
        Log.d(TAG, "Overlay shown")
    }

    private fun idleText() = "Open a chat, then tap Capture. Reads: ${prefs.scopeSummary()}."

    /**
     * Steps the panel aside while ContextBridge's own screens are open (it would cover them), and
     * brings it back afterwards. Unlike [hideOverlay], this keeps the user's choice to show it.
     */
    fun setAppInFront(inFront: Boolean) {
        overlay?.visibility = if (inFront) View.GONE else View.VISIBLE
    }

    /** Hides the panel at the user's request. */
    fun hideOverlay() {
        overlayWanted = false
        removeOverlay()
    }

    private fun removeOverlay() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        CaptureState.update { it.copy(overlayVisible = false) }
    }

    private fun setOverlay(status: String, running: Boolean, done: Boolean = false) {
        if (overlay == null) return
        statusText.text = status
        probeBtn.visibility = if (running) View.GONE else View.VISIBLE
        captureBtn.visibility = if (running) View.GONE else View.VISIBLE
        stopBtn.visibility = if (running) View.VISIBLE else View.GONE
        resumeBtn.visibility = if (!running && canResume) View.VISIBLE else View.GONE
        openBtn.visibility = if (done && !running) View.VISIBLE else View.GONE
    }

    /** Keeps the screen on while a capture runs (a screen timeout would stop it). */
    private fun setKeepScreenOn(on: Boolean) {
        val panel = overlay ?: return
        val lp = overlayParams ?: return
        lp.flags = if (on) lp.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            else lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
        runCatching { wm.updateViewLayout(panel, lp) }
    }

    private fun buzz() {
        if (!prefs.vibrate) return
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        runCatching { v?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE)) }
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
        setOverlay(msg, running = false, done = lastSavedId != 0L)
    }

    /** [resume] continues the last stopped capture upward and updates the same saved capture. */
    private fun startCapture(resume: Boolean = false) {
        if (job?.isActive == true) return
        if (com.contextbridge.update.Updater.required(this)) {
            // A required update is out: send the user to the app, which installs it.
            android.widget.Toast.makeText(this, "Update ContextBridge to keep capturing", android.widget.Toast.LENGTH_LONG).show()
            startActivity(Intent(this, com.contextbridge.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        job = scope.launch { runCapture(resume && canResume) }
    }

    /** Stops the running capture; everything read so far is saved and can be resumed. */
    private fun stopCapture() {
        if (job?.isActive == true) {
            Log.i(TAG, "Capture stopped by user")
            job?.cancel()
        }
    }

    private fun cancelCapture() = stopCapture()

    /** Capture limit chosen in the app; resumed captures have none. */
    private data class Limit(val lastN: Int? = null, val keyword: String? = null)

    private fun currentLimit(): Limit = when (prefs.scope) {
        CaptureScope.ALL -> Limit()
        CaptureScope.LAST_N -> Limit(lastN = prefs.lastN.coerceAtLeast(1))
        CaptureScope.KEYWORD -> Limit(keyword = prefs.keyword.trim().takeIf { it.isNotEmpty() })
    }

    private var debugSpeed: String? = null

    private suspend fun runCapture(resume: Boolean) {
        // Pro gets the fastest speed. Free capture is paced a little slower, but only when Pro can be bought.
        val fast = when (debugSpeed) { "FAST" -> true; "STANDARD" -> false; else -> Pro.unlocked.value || !Pro.available }
        config = if (fast) CaptureConfig.FAST else CaptureConfig.STANDARD
        Log.i(TAG, "Capture speed: ${if (fast) "fast (Pro)" else "standard"}")
        val stitcher = if (resume) lastStitcher ?: Stitcher() else Stitcher()
        val limit = if (resume) Limit() else currentLimit()
        val started = System.currentTimeMillis()
        var pkg: String? = if (resume) lastPkg else null
        var result = "Done"
        var stoppedEarly = false
        var save = true
        Log.i(TAG, if (resume) "Capture resumed" else "Capture started (${prefs.scopeSummary()})")
        CaptureState.update { it.copy(running = true, captured = stitcher.size, message = "Capturing...") }
        setOverlay("Capturing... keep this screen open.", running = true)
        setKeepScreenOn(true)
        try {
            if (!resume && prefs.jumpToNewest) jumpToNewest()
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
                    val found = root.packageName?.toString()
                    if (resume && found != lastPkg) { result = "Open the same chat to resume"; save = false; break }
                    pkg = found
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
                    if (BuildConfig.DEBUG) NodeReader.logListInfo(scroll)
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
                val secs = (System.currentTimeMillis() - started) / 1000
                setOverlay("Reading... ${stitcher.size} blocks, ${secs}s", running = true)

                // Capture limits: enough messages, or the keyword has been reached.
                if (limit.lastN != null && messageRuns(stitcher.result()) > limit.lastN) {
                    result = "Got the last ${limit.lastN} messages"; stoppedEarly = true; break
                }
                if (limit.keyword != null && keywordMessageComplete(stitcher.result(), limit.keyword)) {
                    result = "Found \"${limit.keyword.take(20)}\""; stoppedEarly = true; break
                }
                if (stitcher.size >= config.maxItems || scrolls >= config.maxScrolls) {
                    result = "Stopped at hard cap"; stoppedEarly = true; Log.w(TAG, result); break
                }

                // Speed-up: some apps (ChatGPT) expose a tall message's off-screen text. Everything
                // between the topmost text read and the viewport is then already captured, so scroll
                // past it several screens at once without reading (each scroll moves about one screen).
                val covered = container.top - (raw.firstOrNull()?.textBounds?.top ?: container.top)
                val screens = covered / container.height().coerceAtLeast(1)
                val before = NodeReader.fingerprint(scroll)
                var done = 0
                if (profile.slowSwipe && screens < 1) {
                    // Near a message boundary: swipe slowly so the previous message is laid out in time.
                    if (swipeDown(container)) done = 1
                    else if (NodeReader.scrollUp(scroll)) done = 1
                    if (done == 1 && !NodeReader.canScrollUp(scroll) && NodeReader.fingerprint(scroll) == before) done = 0
                } else {
                    val steps = screens.coerceIn(1, config.maxSkipScreens)
                    while (done < steps && NodeReader.scrollUp(scroll)) {
                        done++
                        if (done < steps) delay(config.skipDelayMs)
                    }
                }
                if (done == 0) { Log.i(TAG, "Top reached: scroll action failed"); break }
                if (done > 1) Log.d(TAG, "Skipped $done screens of already-read text")
                scrolls += done
                awaitScrollSettled(scroll, before)
                if (config.paceMs > 0) delay(config.paceMs)
            }
        } catch (e: CancellationException) {
            result = "Stopped"; stoppedEarly = true
        } catch (e: Exception) {
            Log.e(TAG, "Capture failed", e)
            result = "Error: ${e.message}"; stoppedEarly = true
        } finally {
            setKeepScreenOn(false)
            val duration = System.currentTimeMillis() - started + (if (resume) lastDurationMs else 0)
            val count = if (save) saveTranscript(pkg, stitcher, limit, stoppedEarly, resume, duration) else 0
            if (save) { lastStitcher = stitcher; lastPkg = pkg; lastDurationMs = duration }
            canResume = save && stoppedEarly && count > 0 || (!save && canResume)
            val msg = when {
                count > 0 -> "$result: $count messages captured." + if (canResume) " Resume to read older ones." else ""
                else -> "$result."
            }
            Log.i(TAG, msg)
            CaptureState.update { it.copy(running = false, captured = count, message = msg) }
            setOverlay(msg, running = false, done = count > 0)
            if (count > 0) {
                buzz()
                if (prefs.autoOpen) openApp()
            }
        }
    }

    /**
     * Drags the list down by [CaptureConfig.swipeFraction] of its height (revealing older messages),
     * slowly, then holds the finger still so the list does not fling. Returns false if rejected.
     */
    private suspend fun swipeDown(area: Rect): Boolean {
        val x = area.exactCenterX()
        val startY = area.top + area.height() * 0.25f
        val endY = startY + area.height() * config.swipeFraction
        val drag = GestureDescription.StrokeDescription(Path().apply { moveTo(x, startY); lineTo(x, endY) }, 0, config.swipeMs, true)
        if (!dispatch(GestureDescription.Builder().addStroke(drag).build())) return false
        val hold = drag.continueStroke(Path().apply { moveTo(x, endY); lineTo(x, endY + 1) }, 0, config.swipeHoldMs, false)
        return dispatch(GestureDescription.Builder().addStroke(hold).build())
    }

    private suspend fun dispatch(g: GestureDescription): Boolean = suspendCancellableCoroutine { cont ->
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(d: GestureDescription) { if (cont.isActive) cont.resume(false) }
        }, null)
        if (!ok && cont.isActive) cont.resume(false)
    }

    /**
     * True once a paragraph containing [keyword] has been read and its whole message too, i.e. a
     * different speaker's message has been read above it.
     */
    private fun keywordMessageComplete(items: List<Stitcher.Item>, keyword: String): Boolean {
        val hit = items.indexOfFirst { it.text.contains(keyword, ignoreCase = true) }
        if (hit < 0) return false
        val firstTurnEnd = items.indexOfFirst { it.role != items.first().role }
        return firstTurnEnd in 1..hit
    }

    /** Number of speaker turns in [items] (a message is a run of same-role paragraphs). */
    private fun messageRuns(items: List<Stitcher.Item>): Int =
        items.zipWithNext().count { (a, b) -> a.role != b.role } + if (items.isEmpty()) 0 else 1

    /** Scrolls down to the newest message before reading, a few screens at a time. */
    private suspend fun jumpToNewest() {
        val scroll = targetRoot()?.let(NodeReader::findScrollable) ?: return
        setOverlay("Going to the newest message...", running = true)
        repeat(config.maxScrolls / JUMP_BURST) {
            coroutineContext.ensureActive()
            val before = NodeReader.fingerprint(scroll)
            var moved = 0
            while (moved < JUMP_BURST && NodeReader.scrollDown(scroll)) { moved++; delay(config.skipDelayMs) }
            if (moved == 0 || !awaitScrollSettled(scroll, before)) return
        }
    }

    /**
     * Waits until the list has moved away from [before] and then stopped moving (Compose animates
     * accessibility scrolls). Reading mid-animation would let the next scroll skip unread content.
     * Returns false if the list never moved.
     */
    private suspend fun awaitScrollSettled(scroll: AccessibilityNodeInfo, before: String): Boolean {
        var prev = before
        var stableFor = 0
        val deadline = System.currentTimeMillis() + config.maxSettleMs
        while (System.currentTimeMillis() < deadline) {
            delay(config.pollMs)
            val cur = NodeReader.fingerprint(scroll)
            stableFor = if (cur == prev) stableFor + 1 else 0
            if (cur != before && stableFor >= config.stablePolls) return true
            prev = cur
        }
        Log.d(TAG, "Settle timeout")
        return prev != before
    }

    /** Builds messages (merging consecutive same-role rows), applies the limit and stores them. Returns message count. */
    private fun saveTranscript(
        pkg: String?, stitcher: Stitcher, limit: Limit, partial: Boolean, resume: Boolean, durationMs: Long,
    ): Int {
        val items = stitcher.result()
        if (items.isEmpty()) return 0
        val roles = roleStrategy.refine(items.map { it.role })
        var messages = mutableListOf<Message>()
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
        // Limits: drop the (possibly partial) older messages beyond what was asked for.
        limit.lastN?.let { n -> if (messages.size > n) messages = messages.takeLast(n).toMutableList() }
        limit.keyword?.let { k ->
            val from = messages.indexOfFirst { it.text.contains(k, ignoreCase = true) }
            if (from > 0) messages = messages.drop(from).toMutableList()
        }
        messages = messages.mapIndexed { i, m -> m.copy(index = i) }.toMutableList()
        val previous = if (resume) TranscriptStore.get(lastSavedId) else null
        val t = Transcript(
            sourcePackage = pkg ?: "unknown",
            capturedAt = previous?.capturedAt ?: System.currentTimeMillis(),
            messages = messages,
            title = previous?.title,
            durationMs = durationMs,
            partial = partial,
        )
        TranscriptStore.save(this, t)
        lastSavedId = t.id
        return messages.size
    }
}
