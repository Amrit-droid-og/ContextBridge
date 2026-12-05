package com.contextbridge.model

import android.content.Context

/** AI chat apps ContextBridge knows by name. Used for labels and as "send to" targets. */
object KnownApps {
    data class App(val label: String, val packageName: String)

    val CLAUDE = App("Claude", "com.anthropic.claude")
    val CHATGPT = App("ChatGPT", "com.openai.chatgpt")
    val GEMINI = App("Gemini", "com.google.android.apps.bard")
    val DEEPSEEK = App("DeepSeek", "com.deepseek.chat")

    val ALL = listOf(CLAUDE, CHATGPT, GEMINI, DEEPSEEK)

    /** Friendly name for a package: known apps first, then the installed app's label. */
    fun label(context: Context, pkg: String): String =
        ALL.firstOrNull { it.packageName == pkg }?.label
            ?: runCatching {
                @Suppress("DEPRECATION") // the flags overload needs API 33
                context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() }
            }.getOrDefault(pkg)
}
