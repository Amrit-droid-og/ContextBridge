package com.contextbridge.capture

import android.graphics.Rect
import com.contextbridge.model.Role

/**
 * Decides who wrote each item. Pluggable so per-app adapters (e.g. one keyed on known
 * view IDs of a specific chat app) can be added later.
 */
interface RoleStrategy {
    /** Assigns a role to each item of one page. [container] is the list's screen bounds. */
    fun assign(items: List<RawItem>, container: Rect): List<Role>

    /** Optional pass over the whole stitched transcript. */
    fun refine(roles: List<Role>): List<Role> = roles
}

/** View-ID hints first, then horizontal alignment (user bubbles usually hug the right edge). */
class DefaultRoleStrategy : RoleStrategy {
    private val userHints = listOf("user", "outgoing", "sent", "self", "human")
    private val aiHints = listOf("assistant", "bot", "incoming", "received", "model", "ai_")

    override fun assign(items: List<RawItem>, container: Rect): List<Role> =
        items.map { idHint(it.viewId) ?: fromBounds(it.textBounds, container) }

    /** If right-aligned user messages exist, the remaining uncertain (full-width) items are likely the AI. */
    override fun refine(roles: List<Role>): List<Role> =
        if (Role.USER in roles) roles.map { if (it == Role.UNKNOWN) Role.AI else it } else roles

    private fun idHint(id: String?): Role? {
        val s = id?.substringAfter(":id/")?.lowercase() ?: return null
        return when {
            userHints.any { it in s } -> Role.USER
            aiHints.any { it in s } -> Role.AI
            else -> null
        }
    }

    private fun fromBounds(b: Rect, c: Rect): Role {
        val w = c.width().coerceAtLeast(1)
        val leftGap = b.left - c.left
        val rightGap = c.right - b.right
        return when {
            // Claude app: user text starts ~15% in (x=168/1080); AI text at ~5% (x=60), or ~11% when
            // only list items (x=117) are visible. Both end ~5% from the right. See docs/FINDINGS.md.
            leftGap > w * 0.13 && leftGap > rightGap * 1.5 -> Role.USER
            rightGap > w * 0.15 && rightGap > leftGap * 2 -> Role.AI
            else -> Role.UNKNOWN
        }
    }
}
