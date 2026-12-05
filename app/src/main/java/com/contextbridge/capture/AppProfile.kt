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
) {
    companion object {
        private val DEFAULT = AppProfile()

        private val PROFILES = mapOf(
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
