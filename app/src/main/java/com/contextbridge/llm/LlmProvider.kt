package com.contextbridge.llm

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A chat-completion backend. One implementation per provider. */
interface LlmProvider {
    suspend fun complete(system: String, user: String): String
}

class LlmException(message: String) : Exception(message)

/** Supported BYOK providers. [keyUrl] is where users create a key; [note] is shown in Settings. */
enum class ProviderType(val label: String, val defaultModel: String, val keyUrl: String, val note: String) {
    GEMINI("Gemini", "gemini-2.5-flash", "https://aistudio.google.com/apikey",
        "Free tier available. Sign in with your Google account and create a key in AI Studio. 1M-token context."),
    OPENAI("OpenAI", "gpt-4o-mini", "https://platform.openai.com/api-keys", "Paid, billed per use."),
    ANTHROPIC("Anthropic", "claude-sonnet-5-5", "https://console.anthropic.com/settings/keys", "Paid, billed per use."),
    OPENROUTER("OpenRouter", "openrouter/auto", "https://openrouter.ai/keys", "One key for many models, some of them free."),
}

fun createProvider(type: ProviderType, apiKey: String, model: String): LlmProvider = when (type) {
    ProviderType.GEMINI -> GeminiProvider(apiKey, model)
    ProviderType.OPENAI -> OpenAiCompatibleProvider("https://api.openai.com/v1", apiKey, model)
    ProviderType.OPENROUTER -> OpenAiCompatibleProvider("https://openrouter.ai/api/v1", apiKey, model)
    ProviderType.ANTHROPIC -> AnthropicProvider(apiKey, model)
}

/** Shared HTTP client: JSON POST with retry + exponential backoff on 429 / 5xx / network errors. */
internal object Http {
    private const val MAX_RETRIES = 4
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    suspend fun postJson(url: String, headers: Map<String, String>, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            var backoffMs = 1000L
            for (attempt in 0..MAX_RETRIES) {
                val req = Request.Builder().url(url)
                    .apply { headers.forEach { (k, v) -> header(k, v) } }
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                var waitMs = backoffMs
                try {
                    client.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) return@withContext JSONObject(text)
                        val retryable = resp.code == 429 || resp.code >= 500
                        if (!retryable || attempt == MAX_RETRIES) {
                            // Gemini, OpenAI, Anthropic and OpenRouter all put a readable reason in error.message.
                            val reason = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()
                            throw LlmException("HTTP ${resp.code}: ${reason ?: text.take(400)}")
                        }
                        resp.header("Retry-After")?.toLongOrNull()?.let { waitMs = it * 1000 }
                        Log.w("CtxBridge", "HTTP ${resp.code}, retrying in ${waitMs}ms")
                    }
                } catch (e: IOException) {
                    if (attempt == MAX_RETRIES) throw LlmException("Network error: ${e.message}")
                    Log.w("CtxBridge", "Network error (${e.message}), retrying in ${waitMs}ms")
                }
                delay(waitMs)
                backoffMs *= 2
            }
            throw LlmException("Retries exhausted")
        }
}

/** OpenAI Chat Completions format; also used for OpenRouter. */
class OpenAiCompatibleProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
) : LlmProvider {
    override suspend fun complete(system: String, user: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        val json = Http.postJson("$baseUrl/chat/completions", mapOf("Authorization" to "Bearer $apiKey"), body)
        return json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }
}

/** Anthropic Messages API. */
class AnthropicProvider(private val apiKey: String, private val model: String) : LlmProvider {
    override suspend fun complete(system: String, user: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 8192)
            .put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
        val headers = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
        val json = Http.postJson("https://api.anthropic.com/v1/messages", headers, body)
        val content = json.getJSONArray("content")
        return (0 until content.length()).map { content.getJSONObject(it) }
            .filter { it.optString("type") == "text" }
            .joinToString("") { it.getString("text") }
    }
}

/** Google Gemini generateContent API. */
class GeminiProvider(private val apiKey: String, private val model: String) : LlmProvider {
    override suspend fun complete(system: String, user: String): String {
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", user)))))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val json = Http.postJson(url, mapOf("x-goog-api-key" to apiKey), body)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            throw LlmException("Gemini returned no candidates: ${json.toString().take(300)}")
        }
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
    }
}
