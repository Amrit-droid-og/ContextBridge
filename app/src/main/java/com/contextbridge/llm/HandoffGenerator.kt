package com.contextbridge.llm

import android.content.Context
import android.util.Log
import com.contextbridge.model.TranscriptStore
import com.contextbridge.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Runs BYOK handoff generation outside any single screen, so leaving the screen does not
 * cancel a long map-reduce run. One job at a time.
 */
object HandoffGenerator {
    data class State(
        val transcriptId: Long,
        val running: Boolean,
        val progress: String = "",
        val error: String? = null,
        val done: Boolean = false,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state

    fun start(context: Context, settings: SettingsStore, transcriptId: Long) {
        if (job?.isActive == true) return
        val t = TranscriptStore.get(transcriptId) ?: return
        val p = settings.provider
        val app = context.applicationContext
        _state.value = State(transcriptId, running = true, progress = "Starting...")
        job = scope.launch {
            try {
                val style = settings.styleInstruction(com.contextbridge.pro.Pro.unlocked.value)
                val prompt = Summarizer(createProvider(p, settings.apiKey(p), settings.model(p)), style)
                    .handoffPrompt(t) { _state.value = State(transcriptId, running = true, progress = it) }
                TranscriptStore.save(app, t.copy(handoff = prompt))
                _state.value = State(transcriptId, running = false, done = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.value = State(transcriptId, running = false, error = "Cancelled")
            } catch (e: Exception) {
                Log.w("CtxBridge", "Handoff generation failed", e)
                _state.value = State(transcriptId, running = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun cancel() = job?.cancel()

    /** Clears a finished state once the UI has acted on it. */
    fun consume() { if (_state.value?.running == false) _state.value = null }

    /** Sends a tiny request to check the key/model. Returns the reply text. */
    suspend fun testKey(type: ProviderType, key: String, model: String): String =
        createProvider(type, key, model).complete("Reply with the single word OK.", "ping").trim().take(60)
}
