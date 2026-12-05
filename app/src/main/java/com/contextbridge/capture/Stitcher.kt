package com.contextbridge.capture

import com.contextbridge.model.Role

/**
 * Stitches pages read while scrolling upward into one ordered list.
 *
 * Dedupe uses the *sequence* of normalized texts where pages overlap, not text alone,
 * so a short message like "ok" that legitimately appears twice is kept twice.
 */
class Stitcher {
    data class Item(val role: Role, val text: String) {
        /** Normalized for matching: case, whitespace and a leading list marker (it may be cut off at a screen edge). */
        val key: String = text.lowercase().replace(WS, " ").trim().replace(MARKER_PREFIX, "")
    }

    private var items: List<Item> = emptyList()
    val size get() = items.size
    fun result(): List<Item> = items

    /** Adds a page that sits *above* (older than) everything so far. Returns the number of new items. */
    fun addOlderPage(page: List<Item>): Int {
        val before = items.size
        items = if (items.isEmpty()) page else merge(page, items)
        return items.size - before
    }

    /**
     * Finds the longest run where the bottom of [page] equals the top of [acc].
     *
     * Items at a screen edge are unreliable (partly clipped tables, list markers, blocks some apps
     * reorder when clipped), so up to [MAX_EDGE_TRIM] items may be ignored at the page's bottom edge
     * and at the top edge of what was read before. Overlaps of a single item need non-trivial text,
     * so short items like "1." or "ok" are never mistaken for an overlap. No overlap at all means
     * the scroll moved exactly one screen, so the page is simply prepended.
     */
    private fun merge(page: List<Item>, acc: List<Item>): List<Item> {
        var best: Triple<Int, Int, Int>? = null // pageTrim, accTrim, k
        for (pageTrim in 0..MAX_EDGE_TRIM) for (accTrim in 0..MAX_EDGE_TRIM) {
            val p = page.dropLast(pageTrim)
            val a = acc.drop(accTrim)
            for (k in minOf(p.size, a.size) downTo 1) {
                if (k <= (best?.third ?: 0)) break
                if (k == 1) {
                    val minLen = if (pageTrim + accTrim == 0) MIN_SINGLE_OVERLAP else MIN_TRIMMED_SINGLE_OVERLAP
                    if (p.last().key.length < minLen) continue
                }
                if (p.takeLast(k).map { it.key } == a.take(k).map { it.key }) { best = Triple(pageTrim, accTrim, k); break }
            }
        }
        val (pageTrim, accTrim, k) = best ?: run {
            android.util.Log.d("CtxBridge", "No overlap between pages (exact one-screen scroll, or skipped content)")
            if (com.contextbridge.BuildConfig.DEBUG) {
                android.util.Log.d("CtxBridge", "  page tail: " + page.takeLast(3).map { it.key.take(40) })
                android.util.Log.d("CtxBridge", "  acc head:  " + acc.take(3).map { it.key.take(40) })
            }
            return page + acc
        }
        // Same items: keep whichever copy is fuller (e.g. the one that still has its "1." marker).
        val p = page.dropLast(pageTrim)
        val overlap = p.takeLast(k).zip(acc.drop(accTrim).take(k)) { x, y -> if (x.text.length > y.text.length) x else y }
        // Ignored edge items are usually clipped copies of content the other side holds in full; drop
        // those, but keep any that are unique (e.g. a short message sitting right at the screen edge).
        val accHead = acc.take(accTrim).filterNot { isCopyIn(it, page) }    // was above the overlap
        val pageTail = page.takeLast(pageTrim).filterNot { isCopyIn(it, acc) } // was below the overlap
        return p.dropLast(k) + accHead + overlap + pageTail + acc.drop(accTrim + k)
    }

    private fun isCopyIn(item: Item, others: List<Item>): Boolean = others.any { o ->
        o.key == item.key ||
            (item.key.length >= MIN_SINGLE_OVERLAP && o.key.length >= MIN_SINGLE_OVERLAP &&
                (o.key.contains(item.key) || item.key.contains(o.key)))
    }

    private companion object {
        const val MAX_EDGE_TRIM = 2
        const val MIN_SINGLE_OVERLAP = 12
        const val MIN_TRIMMED_SINGLE_OVERLAP = 40
        val WS = Regex("\\s+")
        val MARKER_PREFIX = Regex("^(•|-|\\*|\\d+[.)])\\s+")
    }
}
