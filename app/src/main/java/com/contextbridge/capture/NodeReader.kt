package com.contextbridge.capture

import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import com.contextbridge.BuildConfig

/**
 * One row (direct child of the list) read from the screen.
 * [paragraphs] holds each text node's full text, top to bottom. Text nodes are the stitching unit:
 * Compose drops off-screen children of a partly visible row, so whole rows differ between pages,
 * but a single text node always carries its full text.
 */
data class RawItem(
    val paragraphs: List<String>,
    val className: String,
    val viewId: String?,
    val rowBounds: Rect,
    val textBounds: Rect,
) {
    val text: String get() = paragraphs.joinToString("\n")
}

/** Stateless helpers for reading the accessibility node tree. */
object NodeReader {
    private const val TAG = "CtxBridge"

    /** Classes that are UI chrome rather than message content. */
    private val CHROME_CLASSES = listOf("Button", "ImageButton", "EditText", "CheckBox", "Switch", "ToggleButton")

    /** Known footer/disclaimer text that is not part of the conversation. */
    private val CHROME_TEXT = listOf(Regex("(?i)\\bcan make mistakes\\b"))

    /**
     * Finds the main scrollable node: the largest node that is scrollable or offers scroll-backward.
     * Largest-area wins so that small horizontal scrollers (e.g. code blocks) are ignored.
     */
    fun findScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        val r = Rect()
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            val canScrollBack = n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD }
            if (n.isScrollable || canScrollBack) {
                n.getBoundsInScreen(r)
                val area = r.width().toLong() * r.height()
                if (area > bestArea) { best = n; bestArea = area }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        best?.let { Log.d(TAG, "Scrollable: ${it.className} id=${it.viewIdResourceName} area=$bestArea") }
        return best
    }

    /**
     * Reads the visible rows of [scroll], top to bottom. Each direct child of the list
     * becomes one item; its paragraphs are its descendant text nodes.
     */
    fun readItems(scroll: AccessibilityNodeInfo, profile: AppProfile = AppProfile()): List<RawItem> {
        // Skip clickable chrome (action bars, chips, buttons) unless the app's profile says not to.
        // If that leaves nothing, the bubbles themselves are clickable: read everything.
        if (!profile.skipClickable) return readItems(scroll, false, profile)
        return readItems(scroll, true, profile).ifEmpty { readItems(scroll, false, profile) }
    }

    private fun readItems(scroll: AccessibilityNodeInfo, skipClickable: Boolean, profile: AppProfile): List<RawItem> {
        // Rows are the list's direct children. Only a classic ScrollView wraps them in one container;
        // a lazy list with a single child just has one (long) message on screen, so don't unwrap it.
        val isScrollView = scroll.className?.toString()?.endsWith("ScrollView") == true
        val container = if (isScrollView && scroll.childCount == 1) scroll.getChild(0) ?: scroll else scroll
        val items = mutableListOf<RawItem>()
        for (i in 0 until container.childCount) {
            val child = container.getChild(i) ?: continue
            rowOf(child, skipClickable, profile)?.let(items::add)
        }
        // A list with no row children may expose text directly on the container.
        if (items.isEmpty()) rowOf(container, skipClickable, profile)?.let(items::add)
        return items.sortedBy { it.textBounds.top }
    }

    private fun rowOf(node: AccessibilityNodeInfo, skipClickable: Boolean, profile: AppProfile): RawItem? {
        val found = mutableListOf<Pair<String, Rect>>()
        val bounds = Rect()
        collectText(node, found, bounds, Filter(skipClickable, CHROME_TEXT + profile.chromeText), inClickable = false)
        if (found.isEmpty()) return null
        // Tree order is not always screen order (DeepSeek), so sort paragraphs top-to-bottom, then left-to-right.
        val parts = attachListMarkers(found).sortedWith(compareBy({ it.second.top }, { it.second.left })).map { it.first }
        val rowBounds = Rect().also(node::getBoundsInScreen)
        return RawItem(parts, node.className?.toString().orEmpty(), node.viewIdResourceName, rowBounds, bounds)
    }

    /** A list marker on its own, e.g. "•", "-", "3." or "2)". */
    val LIST_MARKER = Regex("""^\s*(•|-|\*|\d+[.)])\s*$""")

    /**
     * Some apps draw list markers ("1.", "•") as separate text nodes. At a screen edge the marker can be
     * visible while its item text is not (or the reverse), which breaks page overlap matching. So prefix
     * each marker to the text on its line, and drop markers whose text is not on screen.
     */
    private fun attachListMarkers(found: List<Pair<String, Rect>>): List<Pair<String, Rect>> {
        val (markers, texts) = found.partition { LIST_MARKER.matches(it.first) }
        if (markers.isEmpty()) return found
        val out = texts.toMutableList()
        for ((m, mr) in markers) {
            val i = out.indexOfFirst { (_, r) -> r.left >= mr.left && mr.centerY() in r.top..r.bottom }
            if (i >= 0) out[i] = (m.trim() + " " + out[i].first) to out[i].second
        }
        return out
    }

    private class Filter(val skipClickable: Boolean, val chromeText: List<Regex>)

    /**
     * Recursively collects text, skipping chrome. contentDescription is used only for leaves
     * outside any clickable element (inside one it is an icon label such as "Copy").
     */
    private fun collectText(n: AccessibilityNodeInfo, out: MutableList<Pair<String, Rect>>, bounds: Rect, f: Filter, inClickable: Boolean) {
        // Chrome (buttons, chips) is clickable but not long-clickable; message bubbles are long-clickable
        // (Claude, ChatGPT, Gemini all follow this), so keep those.
        if (isChrome(n) || (f.skipClickable && n.isClickable && !n.isLongClickable)) return
        val text = n.text?.toString()?.trim()
        val r = Rect().also(n::getBoundsInScreen)
        if (!text.isNullOrEmpty()) {
            if (f.chromeText.none { it.containsMatchIn(text) }) {
                out += text to r
                bounds.union(r)
            }
            return // a node with text (TextView / merged Compose node) already holds its children's text
        }
        val cd = n.contentDescription?.toString()?.trim()
        val cls = n.className?.toString().orEmpty()
        val clickable = inClickable || n.isClickable
        if (!cd.isNullOrEmpty() && n.childCount == 0 && !clickable && !cls.contains("Image")) {
            out += cd to r
            bounds.union(r)
        }
        for (i in 0 until n.childCount) n.getChild(i)?.let { collectText(it, out, bounds, f, clickable) }
    }

    private fun isChrome(n: AccessibilityNodeInfo): Boolean {
        if (n.isEditable) return true
        val cls = n.className?.toString().orEmpty().substringAfterLast('.')
        return cls in CHROME_CLASSES
    }

    /** Scrolls toward older messages. Falls back to ACTION_SCROLL_UP when backward is not offered. */
    /** Debug: how the list describes itself (collection info, actions, item indexes). */
    fun logListInfo(scroll: AccessibilityNodeInfo) {
        val ci = scroll.collectionInfo
        Log.d("CtxBridge", "List: class=${scroll.className} collection=${ci?.let { "${it.rowCount}x${it.columnCount}" }} " +
            "actions=${scroll.actionList.map { it.label ?: it.id.toString() }}")
        for (i in 0 until minOf(scroll.childCount, 12)) {
            val c = scroll.getChild(i) ?: continue
            val item = c.collectionItemInfo
            Log.d("CtxBridge", "  child $i item=${item?.let { "row ${it.rowIndex}" }} clickable=${c.isClickable} long=${c.isLongClickable}")
        }
    }

    /** Whether the list still offers scrolling toward older messages. */
    fun canScrollUp(scroll: AccessibilityNodeInfo): Boolean {
        scroll.refresh()
        return scroll.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD || it.id == AccessibilityAction.ACTION_SCROLL_UP.id }
    }

    /** Scrolls toward newer messages. */
    fun scrollDown(scroll: AccessibilityNodeInfo): Boolean {
        if (scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        return scroll.performAction(AccessibilityAction.ACTION_SCROLL_DOWN.id)
    }

    fun scrollUp(scroll: AccessibilityNodeInfo): Boolean {
        if (scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return true
        return scroll.performAction(AccessibilityAction.ACTION_SCROLL_UP.id)
    }

    /**
     * Cheap position fingerprint of the list: each row's bounds plus its first text node's bounds
     * (a tall, clipped row keeps its own bounds while its content scrolls). Used to wait until a
     * scroll animation has finished before reading.
     */
    fun fingerprint(scroll: AccessibilityNodeInfo): String {
        if (!scroll.refresh()) return ""
        val sb = StringBuilder()
        val r = Rect()
        for (i in 0 until minOf(scroll.childCount, 8)) {
            val row = scroll.getChild(i) ?: continue
            row.getBoundsInScreen(r); sb.append(r.toShortString())
            var n: AccessibilityNodeInfo? = row
            var depth = 0
            while (n != null && n.text.isNullOrEmpty() && depth++ < 12) n = if (n.childCount > 0) n.getChild(0) else null
            n?.getBoundsInScreen(r)?.also { sb.append('/').append(r.toShortString()) }
            sb.append(';')
        }
        return sb.toString()
    }

    /** Logs the row structure of a page; useful for filling in docs/FINDINGS.md. */
    fun logStructure(items: List<RawItem>) {
        items.forEachIndexed { i, it ->
            val preview = if (BuildConfig.DEBUG) " \"${it.text.take(30).replace('\n', ' ')}\"" else ""
            Log.d(TAG, "  row $i: ${it.className} id=${it.viewId} row=${it.rowBounds.toShortString()} " +
                "text=${it.textBounds.toShortString()} paras=${it.paragraphs.size} len=${it.text.length}$preview")
        }
    }
}
