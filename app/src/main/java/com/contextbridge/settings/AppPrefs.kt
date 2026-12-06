package com.contextbridge.settings

import android.content.Context
import android.content.SharedPreferences

/** How much of a chat a capture reads, newest first. */
enum class CaptureScope(val label: String) { ALL("Whole chat"), LAST_N("Last messages"), KEYWORD("Back to a keyword") }

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Accent colors. Indigo is free; the others are part of Pro. */
enum class AccentTheme(val label: String, val pro: Boolean) {
    INDIGO("Indigo", false), TEAL("Teal", true), ROSE("Rose", true), AMBER("Amber", true), FOREST("Forest", true),
}

/**
 * Non-secret preferences (capture options, theme, overlay position) in plain SharedPreferences, so
 * the capture service can read them instantly. Secrets live in [SettingsStore].
 */
class AppPrefs(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    var scope: CaptureScope
        get() = runCatching { CaptureScope.valueOf(p.getString("scope", null)!!) }.getOrDefault(CaptureScope.ALL)
        set(v) = p.edit().putString("scope", v.name).apply()
    var lastN: Int
        get() = p.getInt("last_n", 20)
        set(v) = p.edit().putInt("last_n", v).apply()
    var keyword: String
        get() = p.getString("keyword", "").orEmpty()
        set(v) = p.edit().putString("keyword", v).apply()

    /** Scroll to the newest message before reading, so users don't have to. */
    var jumpToNewest: Boolean
        get() = p.getBoolean("jump_newest", true)
        set(v) = p.edit().putBoolean("jump_newest", v).apply()
    var autoOpen: Boolean
        get() = p.getBoolean("auto_open", false)
        set(v) = p.edit().putBoolean("auto_open", v).apply()
    var vibrate: Boolean
        get() = p.getBoolean("vibrate", true)
        set(v) = p.edit().putBoolean("vibrate", v).apply()
    var autoCopyPrompt: Boolean
        get() = p.getBoolean("auto_copy", true)
        set(v) = p.edit().putBoolean("auto_copy", v).apply()
    var accent: AccentTheme
        get() = runCatching { AccentTheme.valueOf(p.getString("accent", null)!!) }.getOrDefault(AccentTheme.INDIGO)
        set(v) = p.edit().putString("accent", v.name).apply()

    /** Pure black backgrounds in dark mode (Pro). */
    var amoled: Boolean
        get() = p.getBoolean("amoled", false)
        set(v) = p.edit().putBoolean("amoled", v).apply()

    /** UPI reference number of a payment still waiting for its Pro key. */
    var pendingRef: String
        get() = p.getString("pending_ref", "").orEmpty()
        set(v) = p.edit().putString("pending_ref", v).apply()

    var theme: ThemeMode
        get() = runCatching { ThemeMode.valueOf(p.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        set(v) = p.edit().putString("theme", v.name).apply()

    /** Floating panel position, remembered between sessions (-1 = default). */
    var overlayX: Int
        get() = p.getInt("overlay_x", -1)
        set(v) = p.edit().putInt("overlay_x", v).apply()
    var overlayY: Int
        get() = p.getInt("overlay_y", -1)
        set(v) = p.edit().putInt("overlay_y", v).apply()

    /** One-line description of the current capture scope, for the overlay and settings. */
    fun scopeSummary(): String = when (scope) {
        CaptureScope.ALL -> "whole chat"
        CaptureScope.LAST_N -> "last $lastN messages"
        CaptureScope.KEYWORD -> if (keyword.isBlank()) "whole chat" else "back to \"${keyword.take(20)}\""
    }
}
