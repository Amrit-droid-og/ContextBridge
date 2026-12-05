package com.contextbridge.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.contextbridge.llm.HandoffStyle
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

    /** Shown once before Accessibility is turned on (Google Play "prominent disclosure"). */
    var disclosureAccepted: Boolean
        get() = prefs.getBoolean("disclosure_accepted", false)
        set(v) = prefs.edit().putBoolean("disclosure_accepted", v).apply()

    var handoffStyle: HandoffStyle
        get() = runCatching { HandoffStyle.valueOf(prefs.getString("handoff_style", null)!!) }.getOrDefault(HandoffStyle.BALANCED)
        set(v) = prefs.edit().putString("handoff_style", v.name).apply()

    var customStyle: String
        get() = prefs.getString("custom_style", "").orEmpty()
        set(v) = prefs.edit().putString("custom_style", v.trim()).apply()

    var proKey: String
        get() = prefs.getString("pro_key", "").orEmpty()
        set(v) = prefs.edit().putString("pro_key", v).apply()

    var proUnlocked: Boolean
        get() = prefs.getBoolean("pro_unlocked", false)
        set(v) = prefs.edit().putBoolean("pro_unlocked", v).apply()

    /** Extra instruction for the handoff prompt, from the chosen style (Pro styles fall back when locked). */
    fun styleInstruction(proUnlocked: Boolean): String {
        val s = handoffStyle.takeIf { !it.pro || proUnlocked } ?: HandoffStyle.BALANCED
        return if (s == HandoffStyle.CUSTOM) customStyle else s.instruction
    }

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
