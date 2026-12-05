package com.contextbridge.llm

import com.contextbridge.model.Transcript

/**
 * Turns a transcript into a handoff prompt. Long transcripts are map-reduced:
 * each chunk is condensed to notes, then the notes are merged into the final brief.
 */
class Summarizer(
    private val llm: LlmProvider,
    /** Extra instruction from the chosen [HandoffStyle]; empty for the default. */
    private val style: String = "",
    private val chunkTokens: Int = 12_000,
) {
    private val finalSystem = FINAL_SYSTEM + styleRule(style)

    suspend fun handoffPrompt(t: Transcript, onProgress: (String) -> Unit): String {
        val chunks = chunk(t.toPlainText())
        val brief = if (chunks.size == 1) {
            onProgress("Writing handoff brief...")
            llm.complete(finalSystem, "Conversation transcript:\n\n${chunks[0]}")
        } else {
            val notes = chunks.mapIndexed { i, c ->
                onProgress("Summarizing part ${i + 1} of ${chunks.size}...")
                llm.complete(MAP_SYSTEM, "Part ${i + 1} of ${chunks.size} of the transcript:\n\n$c")
            }
            onProgress("Merging ${notes.size} parts...")
            val merged = notes.mapIndexed { i, n -> "### Notes for part ${i + 1}\n$n" }.joinToString("\n\n")
            llm.complete(finalSystem, "Chronological notes from consecutive parts of one conversation:\n\n$merged")
        }
        return PREFIX + brief.trim() + SUFFIX
    }

    /** Splits on message boundaries using ~4 characters per token; oversized messages are hard-split. */
    private fun chunk(text: String): List<String> {
        val maxChars = chunkTokens * 4
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (block in text.split("\n\n[")) {
            val piece = if (current.isEmpty() && chunks.isEmpty()) block else "\n\n[$block"
            if (current.length + piece.length > maxChars && current.isNotEmpty()) {
                chunks += current.toString(); current.clear()
            }
            current.append(piece)
            while (current.length > maxChars) {
                chunks += current.substring(0, maxChars); current.delete(0, maxChars)
            }
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks.ifEmpty { listOf("") }
    }

    companion object {
        /** Appended to the brief rules when a style is chosen. */
        fun styleRule(style: String): String = if (style.isBlank()) "" else "\nStyle for this brief: ${style.trim()}"

        private const val MAP_SYSTEM = """You condense one part of a long conversation between a user and an AI assistant.
Write dense notes, in order, covering: goals, decisions made (and why), work done, problems and fixes, open questions, and the user's stated preferences.
Copy code, file names, identifiers, commands, numbers and constraints VERBATIM. Do not invent anything. Output notes only."""

        /** Brief structure and rules, shared by the API path and the "Send to AI app" path. */
        const val BRIEF_SPEC = """Use exactly these markdown sections:
## 1. Project / goal
## 2. Key decisions
## 3. Current state
## 4. Open tasks / next steps
## 5. Important details (verbatim)
## 6. User preferences and style
Rules: be specific and complete but concise. In section 5 copy code, names, numbers, commands and constraints exactly as written. Prefer the latest state when things changed during the conversation. Do not invent facts; write "unknown" if something is missing."""

        private const val FINAL_SYSTEM = "You write a handoff brief so a different AI assistant can continue an " +
            "ongoing conversation without the original history.\n" + BRIEF_SPEC + "\nOutput only the brief."

        const val PREFIX = "Here is the context of an ongoing conversation. Continue from where it left off. " +
            "Do not restart or re-explain settled points; pick up with the open tasks.\n\n---\n\n"
        const val SUFFIX = "\n\n---\n\nConfirm briefly that you have the context, then continue with the next step."
    }
}

/** Handoff prompt styles. Balanced is free; the others are part of Pro. */
enum class HandoffStyle(val label: String, val pro: Boolean, val instruction: String) {
    BALANCED("Balanced", false, ""),
    CONCISE("Concise", true, "keep it short, at most about 250 words, only what is needed to continue."),
    DETAILED("Detailed", true, "be thorough: include every decision, its reason, and all relevant details."),
    CODE("Code-focused", true, "focus on code: files, functions, current code state, errors, commands and the next code change. Copy code exactly."),
    CUSTOM("Custom", true, ""),
}
