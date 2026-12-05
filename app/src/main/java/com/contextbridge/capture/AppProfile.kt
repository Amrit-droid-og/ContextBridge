package com.contextbridge.capture

/**
 * Per-app tweaks for reading a chat app's accessibility tree. Most apps work with the default;
 * add an entry when one does not. docs/FINDINGS.md records how each entry was derived.
 */
data class AppProfile(
    /** Treat clickable-but-not-long-clickable nodes as UI chrome and skip them. */
    val skipClickable: Boolean = true,
    /** Extra text that is UI chrome in this app (status lines, chips). */
    val chromeText: List<Regex> = emptyList(),
    /**
     * Cross message boundaries with a slow finger-like swipe instead of the accessibility scroll.
     * ChatGPT lays out a long reply as empty for a moment; a fast scroll passes straight over it and
     * the reply is skipped. A slow swipe gives it time to appear. Inside a tall, already laid-out
     * message the fast scroll is still used.
     */
    val slowSwipe: Boolean = false,
) {
    companion object {
        private val DEFAULT = AppProfile()

        private val PROFILES = mapOf(
            "com.openai.chatgpt" to AppProfile(slowSwipe = true),
            // DeepSeek's user bubbles are clickable but not long-clickable, so keep clickable content
            // and drop its status lines instead.
            "com.deepseek.chat" to AppProfile(
                skipClickable = false,
                chromeText = listOf(Regex("^Thought for .+"), Regex("^\\d+ web pages?$"), Regex("^Searched .+")),
            ),
        )

        fun forPackage(pkg: String?): AppProfile = PROFILES[pkg] ?: DEFAULT
    }
}
