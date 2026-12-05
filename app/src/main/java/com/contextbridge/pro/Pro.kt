package com.contextbridge.pro

import android.util.Log
import com.contextbridge.BuildConfig
import com.contextbridge.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * ContextBridge Pro: a one-time unlock.
 *
 * - Play build: included in the purchase price.
 * - GitHub build: a Gumroad license key, verified once when entered (only the key and product ID are
 *   sent, to Gumroad). After that the unlock is stored locally and works offline.
 *
 * The source is open, so this is an honor system that makes paying easy, not DRM.
 */
object Pro {
    /** Whether Pro exists in this build at all. GitHub builds without a Gumroad product show no Pro UI. */
    val available: Boolean get() = BuildConfig.PRO_INCLUDED || BuildConfig.GUMROAD_PRODUCT_ID.isNotBlank()

    private val _unlocked = MutableStateFlow(BuildConfig.PRO_INCLUDED)
    val unlocked: StateFlow<Boolean> = _unlocked

    fun init(settings: SettingsStore) {
        _unlocked.value = BuildConfig.PRO_INCLUDED || settings.proUnlocked
    }

    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    /** Checks [key] with Gumroad. Returns null on success, otherwise a message for the user. */
    suspend fun activate(settings: SettingsStore, key: String): String? = withContext(Dispatchers.IO) {
        val license = key.trim()
        if (license.isEmpty()) return@withContext "Enter your license key."
        val body = FormBody.Builder()
            .add("product_id", BuildConfig.GUMROAD_PRODUCT_ID)
            .add("license_key", license)
            .build()
        val request = Request.Builder().url("https://api.gumroad.com/v2/licenses/verify").post(body).build()
        try {
            client.newCall(request).execute().use { resp ->
                val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                val purchase = json.optJSONObject("purchase")
                when {
                    !json.optBoolean("success") -> json.optString("message").ifBlank { "That license key was not found." }
                    purchase == null -> "Unexpected reply from Gumroad. Try again later."
                    purchase.optBoolean("refunded") || purchase.optBoolean("chargebacked") ->
                        "This purchase was refunded, so the key is no longer valid."
                    else -> {
                        settings.proKey = license
                        settings.proUnlocked = true
                        _unlocked.value = true
                        null
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("CtxBridge", "License check failed", e)
            "Could not reach Gumroad. Check your connection and try again."
        }
    }
}
