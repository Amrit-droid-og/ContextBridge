package com.contextbridge.ui

import android.view.Display
import android.view.Window
import android.view.WindowManager

/**
 * The display mode with the highest refresh rate at the current resolution (120 Hz, 144 Hz...), or null.
 * Some phones keep apps at 60 Hz unless they ask; Android still caps it at the user's refresh-rate setting.
 */
fun highRefreshModeId(display: Display?): Int? {
    val current = display?.mode ?: return null
    return display.supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate }
        ?.takeIf { it.refreshRate > current.refreshRate || it.modeId != current.modeId }
        ?.modeId
}

fun preferHighRefreshRate(window: Window, display: Display?) {
    highRefreshModeId(display)?.let { id -> window.attributes = window.attributes.apply { preferredDisplayModeId = id } }
}

fun WindowManager.LayoutParams.preferHighRefreshRate(display: Display?) {
    highRefreshModeId(display)?.let { preferredDisplayModeId = it }
}
