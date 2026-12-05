package com.contextbridge.handoff

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.contextbridge.llm.Summarizer
import com.contextbridge.model.KnownApps
import com.contextbridge.model.Transcript
import java.io.File

/** Sharing with other apps: no-key handoff via an AI app, finished prompts, and file exports. */
object AppHandoff {
    /** Short message for the app's input box (some apps, e.g. Gemini, drop it and keep only the file). */
    const val SHORT_PROMPT = "Follow the instructions at the top of the attached file."

    /** Goes at the top of the shared file, so the app sees it even if it drops the share text. */
    private val INSTRUCTIONS = "INSTRUCTIONS: Below is the transcript of a conversation between me and an AI assistant " +
        "(each message starts with [User], [AI] or [Unknown]). Write a handoff prompt so that a different AI " +
        "can continue this conversation without the original history.\n" + Summarizer.BRIEF_SPEC +
        "\nStart the prompt with: \"" + Summarizer.PREFIX.substringBefore("\n").trim() + "\"" +
        "\nPut the whole prompt in ONE code block that opens and closes with four backticks (````), " +
        "so that code blocks inside it (```) do not break it and I can copy it in one tap."

    /**
     * No-key handoff: sends the transcript (instructions at the top of the file) to an AI app,
     * which writes the handoff prompt with the user's own account there. [app] null = share sheet.
     */
    fun summarizeWithApp(context: Context, t: Transcript, app: KnownApps.App?, style: String = ""): Boolean {
        val file = writeShareFile(context, "conversation-transcript.txt",
            INSTRUCTIONS + Summarizer.styleRule(style) + "\n\n===== TRANSCRIPT =====\n\n" + t.toPlainText())
        return shareFile(context, file, "text/plain", SHORT_PROMPT, app, "Send transcript to")
    }

    /** Exports the transcript as a Markdown file through the share sheet. */
    fun exportMarkdown(context: Context, t: Transcript, appLabel: String): Boolean {
        val file = writeShareFile(context, "conversation-${t.id}.md", t.toMarkdown(appLabel))
        return shareFile(context, file, "text/markdown", null, null, "Export transcript")
    }

    /** Pro: exports every capture as one Markdown file through the share sheet. */
    fun exportAll(context: Context, all: List<Transcript>): Boolean {
        val md = all.joinToString("\n\n---\n\n") { it.toMarkdown(KnownApps.label(context, it.sourcePackage)) }
        val file = writeShareFile(context, "contextbridge-captures.md", md)
        return shareFile(context, file, "text/markdown", null, null, "Export all captures")
    }

    /** Sends finished text (the handoff prompt) to an app's input box. [app] null = share sheet. */
    fun sendText(context: Context, text: String, app: KnownApps.App?): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return start(context, send, app, "Share handoff prompt")
    }

    private fun writeShareFile(context: Context, name: String, content: String): File {
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        return File(dir, name).apply { writeText(content) }
    }

    private fun shareFile(context: Context, file: File, mime: String, text: String?, app: KnownApps.App?, title: String): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (text != null) send.putExtra(Intent.EXTRA_TEXT, text)
        send.clipData = ClipData.newRawUri(file.name, uri) // lets the read grant reach the target
        return start(context, send, app, title)
    }

    private fun start(context: Context, send: Intent, app: KnownApps.App?, title: String): Boolean {
        val intent = app?.let { send.setPackage(it.packageName) } ?: Intent.createChooser(send, title)
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Log.i("CtxBridge", "Shared with ${app?.label ?: "chooser"}")
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("CtxBridge", "${app?.label} not installed")
            false
        }
    }
}
