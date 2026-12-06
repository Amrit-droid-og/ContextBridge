package com.contextbridge.model

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.DateFormat
import java.util.Date

private val WS = Regex("\\s+")

enum class Role(val label: String) { USER("User"), AI("AI"), UNKNOWN("Unknown") }

data class Message(val role: Role, val text: String, val index: Int)

data class Transcript(
    val sourcePackage: String,
    val capturedAt: Long,
    val messages: List<Message>,
    /** Last handoff prompt generated from this transcript, if any. */
    val handoff: String? = null,
    /** Name the user gave this capture, if any. */
    val title: String? = null,
    /** How long the capture took (0 = unknown). */
    val durationMs: Long = 0,
    /** Stopped early (by the user or a capture limit), so older messages may be missing. */
    val partial: Boolean = false,
) {
    val id: Long get() = capturedAt
    val charCount: Int get() = messages.sumOf { it.text.length }
    val wordCount: Int get() = messages.sumOf { m -> m.text.split(WS).count { it.isNotEmpty() } }

    /** Title if set, else the first words of the first message. */
    fun displayTitle(): String = title?.takeIf { it.isNotBlank() }
        ?: messages.firstOrNull()?.text?.replace('\n', ' ')?.take(60).orEmpty().ifEmpty { "Untitled capture" }

    fun matches(query: String): Boolean = query.isBlank() ||
        title.orEmpty().contains(query, ignoreCase = true) || messages.any { it.text.contains(query, ignoreCase = true) }

    /** Copy without the message at [index], re-numbered. The old handoff no longer matches, so it is kept as is. */
    fun withoutMessage(index: Int): Transcript =
        copy(messages = messages.filter { it.index != index }.mapIndexed { i, m -> m.copy(index = i) })

    /** Plain-text form used for "copy raw" and as LLM input. */
    fun toPlainText(): String = messages.joinToString("\n\n") { "[${it.role.label}] ${it.text}" }

    /** Markdown export. */
    fun toMarkdown(appLabel: String): String = buildString {
        append("# ").append(title?.takeIf { it.isNotBlank() } ?: "Conversation from $appLabel").append("\n\n")
        append("_Captured ").append(DateFormat.getDateTimeInstance().format(Date(capturedAt)))
        append(" with ContextBridge_\n\n")
        messages.forEach { append("### ").append(it.role.label).append("\n\n").append(it.text).append("\n\n") }
    }
}

/**
 * Capture history: one JSON file per transcript in app-private storage (filesDir/transcripts).
 * Nothing is synced or uploaded.
 */
object TranscriptStore {
    private const val DIR = "transcripts"
    private val _all = MutableStateFlow<List<Transcript>>(emptyList())
    val all: StateFlow<List<Transcript>> = _all

    @Volatile
    private var loaded = false

    fun get(id: Long): Transcript? = _all.value.firstOrNull { it.id == id }

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        val dir = dir(context)
        // Migrate the single file used by v0.1 prototypes.
        File(context.filesDir, "transcript.json").takeIf { it.exists() }?.let { it.renameTo(File(dir, "legacy.json")) }
        _all.value = dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { fromJson(JSONObject(f.readText())) }.onFailure { Log.w("CtxBridge", "Bad file ${f.name}", it) }.getOrNull() }
            .sortedByDescending { it.capturedAt }
        loaded = true
    }

    fun save(context: Context, t: Transcript) {
        init(context)
        File(dir(context), "${t.id}.json").writeText(toJson(t).toString())
        _all.update { list -> (list.filter { it.id != t.id } + t).sortedByDescending { it.capturedAt } }
    }

    fun delete(context: Context, id: Long) {
        File(dir(context), "$id.json").delete()
        _all.update { list -> list.filter { it.id != id } }
    }

    /** Deletes several captures at once. */
    fun deleteMany(context: Context, ids: Collection<Long>) {
        val set = ids.toSet()
        set.forEach { File(dir(context), "$it.json").delete() }
        _all.update { list -> list.filter { it.id !in set } }
    }

    fun deleteAll(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
        File(context.cacheDir, "share").deleteRecursively()
        _all.value = emptyList()
    }

    private fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    private fun toJson(t: Transcript): JSONObject {
        val msgs = JSONArray()
        t.messages.forEach { msgs.put(JSONObject().put("role", it.role.name).put("text", it.text).put("index", it.index)) }
        return JSONObject().put("sourcePackage", t.sourcePackage).put("capturedAt", t.capturedAt)
            .put("messages", msgs).put("handoff", t.handoff ?: JSONObject.NULL)
            .put("title", t.title ?: JSONObject.NULL).put("durationMs", t.durationMs).put("partial", t.partial)
    }

    private fun fromJson(json: JSONObject): Transcript {
        val arr = json.getJSONArray("messages")
        val msgs = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Message(Role.valueOf(o.getString("role")), o.getString("text"), o.getInt("index"))
        }
        val handoff = if (json.isNull("handoff")) null else json.optString("handoff")
        val title = if (json.isNull("title")) null else json.optString("title")
        return Transcript(json.getString("sourcePackage"), json.getLong("capturedAt"), msgs, handoff,
            title, json.optLong("durationMs"), json.optBoolean("partial"))
    }
}
