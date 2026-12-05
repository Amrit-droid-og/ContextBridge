package com.contextbridge.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.contextbridge.llm.ProviderType

/** Settings, including the API keys, stored with EncryptedSharedPreferences (Keystore-backed). */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = try {
        open(context)
    } catch (e: Exception) {
        // The Keystore key can be lost (e.g. after a device restore). Start fresh instead of crashing.
        Log.w("CtxBridge", "Encrypted settings unreadable; resetting", e)
        context.deleteSharedPreferences(FILE)
        open(context)
    }

    private fun open(context: Context) = EncryptedSharedPreferences.create(
        context,
        FILE,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var provider: ProviderType
        get() = runCatching { ProviderType.valueOf(prefs.getString("provider", null)!!) }.getOrDefault(ProviderType.GEMINI)
        set(v) = prefs.edit().putString("provider", v.name).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit().putBoolean("onboarded", v).apply()

    // Key and model are stored per provider so switching providers keeps each one's values.
    fun apiKey(p: ProviderType): String = prefs.getString("key_${p.name}", "").orEmpty()
    fun model(p: ProviderType): String = prefs.getString("model_${p.name}", null) ?: p.defaultModel

    fun hasKey(): Boolean = apiKey(provider).isNotBlank()

    fun save(p: ProviderType, apiKey: String, model: String) {
        prefs.edit()
            .putString("provider", p.name)
            .putString("key_${p.name}", apiKey.trim())
            .putString("model_${p.name}", model.trim().ifEmpty { p.defaultModel })
            .apply()
    }

    private companion object {
        const val FILE = "secure_settings"
    }
}
