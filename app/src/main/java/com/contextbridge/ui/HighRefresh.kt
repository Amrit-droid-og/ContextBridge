package com.contextbridge.ui

import android.os.Build
import android.view.Display
import android.view.View
import android.view.ViewGroup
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

/**
 * Android 15+ lowers apps to its "normal" rate (often 60 Hz) unless a view asks for more. Asks for the
 * display's top rate on every view under [root], so scrolling and animations run at 120/144 Hz.
 */
fun requestTopFrameRate(root: View, display: Display?) {
    if (Build.VERSION.SDK_INT < 35) return
    val rate = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: return
    val set = runCatching { View::class.java.getMethod("setRequestedFrameRate", Float::class.javaPrimitiveType) }.getOrNull() ?: return
    fun walk(v: View) {
        runCatching { set.invoke(v, rate) }
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
    }
    walk(root)
}
