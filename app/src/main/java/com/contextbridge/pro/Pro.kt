package com.contextbridge.pro

import android.content.Context
import android.content.Intent
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import android.provider.Settings
import android.util.Log
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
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
 * - GitHub build, UPI: the buyer pays by UPI and emails the payment reference. A Google Apps Script
 *   checks the payment and replies with a key signed for that install ("CB1.<signature>"). The app
 *   checks the signature offline with the public key; nothing is sent anywhere.
 * - GitHub build, Gumroad: a Gumroad license key, verified once when entered (only the key and
 *   product ID are sent, to Gumroad). After that the unlock is stored locally and works offline.
 *
 * The source is open, so this is an honor system that makes paying easy, not DRM.
 */
object Pro {
    /** Whether Pro exists in this build at all. GitHub builds without a Gumroad product show no Pro UI. */
    val available: Boolean get() = BuildConfig.PRO_INCLUDED || BuildConfig.GUMROAD_PRODUCT_ID.isNotBlank() || upiAvailable

    /** UPI purchase is configured: a UPI ID, a support mailbox for key requests and the public key. */
    val upiAvailable: Boolean
        get() = BuildConfig.UPI_ID.isNotBlank() && BuildConfig.LICENSE_PUBLIC_KEY.isNotBlank() &&
            (BuildConfig.SUPPORT_EMAIL.isNotBlank() || keyServiceAvailable)

    /** The Apps Script web app that confirms a payment and returns the key at once (no email needed). */
    val keyServiceAvailable: Boolean get() = BuildConfig.KEY_SERVICE_URL.isNotBlank()

    sealed interface KeyResult {
        data class Key(val key: String) : KeyResult
        data object Pending : KeyResult
        data class Error(val message: String) : KeyResult
    }

    /**
     * Asks the key service for this install's key. Sends only the install code and the UPI reference
     * number. Pending means the payment email has not arrived yet; ask again a little later.
     */
    suspend fun requestKey(code: String, ref: String): KeyResult = withContext(Dispatchers.IO) {
        val url = BuildConfig.KEY_SERVICE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("code", code)?.addQueryParameter("ref", ref)?.build()
            ?: return@withContext KeyResult.Error("Key service is not set up.")
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull() ?: return@use KeyResult.Pending
                when (json.optString("status")) {
                    "ok" -> json.optString("key").takeIf { it.startsWith(KEY_PREFIX) }?.let { KeyResult.Key(it) } ?: KeyResult.Pending
                    "error" -> KeyResult.Error(json.optString("message").ifBlank { "The payment could not be confirmed." })
                    else -> KeyResult.Pending
                }
            }
        } catch (e: Exception) {
            Log.w("CtxBridge", "Key request failed", e)
            KeyResult.Pending // offline for a moment; keep trying
        }
    }

    data class UpiResult(val success: Boolean, val ref: String?, val raw: String)

    /** Reads what the UPI app returned after a payment. */
    fun parseUpiResult(data: Intent?): UpiResult {
        val raw = data?.getStringExtra("response")
            ?: data?.extras?.keySet()?.joinToString("&") { "$it=${data.extras?.get(it)}" }
            ?: ""
        return parseUpiResponse(raw)
    }

    /** "txnId=..&responseCode=00&Status=SUCCESS&txnRef=..&ApprovalRefNo=123456789012" → success and the 12-digit reference. */
    fun parseUpiResponse(raw: String): UpiResult {
        val fields = raw.split("&").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i).trim().lowercase() to part.substring(i + 1).trim()
        }.toMap()
        val status = fields["status"].orEmpty()
        val success = status.equals("success", true) || (status.isBlank() && fields["responsecode"] == "00")
        val ref = listOf("approvalrefno", "txnref", "txnid").firstNotNullOfOrNull { k ->
            fields[k]?.filter(Char::isDigit)?.takeIf { it.length == 12 }
        }
        return UpiResult(success, ref, raw)
    }

    /** Set by an "Activate Pro" link; the Pro screen picks it up and activates it. */
    val pendingKey = MutableStateFlow<String?>(null)

    private const val KEY_PREFIX = "CB1."
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no I, O, 0, 1

    /**
     * A code for this install, shown to the buyer and put in their key request. Derived from the
     * app-scoped Android ID, so it survives reinstalls on the same phone (the emailed key keeps working)
     * but differs per phone. Only a hash is shown, never the ID itself.
     */
    fun installCode(context: Context): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        return codeFor(id)
    }

    fun codeFor(seed: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest("contextbridge-install:$seed".toByteArray())
        val chars = (0 until 10).map { i ->
            val bit = i * 5
            val v = (((hash[bit / 8].toInt() and 0xFF) shl 8) or (hash[bit / 8 + 1].toInt() and 0xFF)) shr (11 - bit % 8) and 31
            CODE_ALPHABET[v]
        }.joinToString("")
        return chars.take(5) + "-" + chars.drop(5)
    }

    /**
     * True if [key] is a valid signed key for install [code], checked offline. [publicKeysB64] may list
     * several keys separated by commas, so the signing key can change without breaking keys already sold.
     */
    fun verifySigned(publicKeysB64: String, code: String, key: String): Boolean {
        val sig = runCatching { Base64.getUrlDecoder().decode(key.trim().removePrefix(KEY_PREFIX)) }.getOrNull() ?: return false
        return publicKeysB64.split(',').map(String::trim).filter(String::isNotEmpty).any { pubB64 ->
            runCatching {
                val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubB64)))
                Signature.getInstance("SHA256withRSA").run {
                    initVerify(pub)
                    update("CB1|$code".toByteArray())
                    verify(sig)
                }
            }.getOrDefault(false)
        }
    }

    /** Pulls a key out of pasted text or a link (…#key=CB1.xxx / …?key=CB1.xxx). */
    fun extractKey(text: String): String {
        val t = text.trim()
        return Regex("""CB1\.[A-Za-z0-9_-]{100,}""").find(t)?.value ?: t
    }

    private val _unlocked = MutableStateFlow(BuildConfig.PRO_INCLUDED)
    val unlocked: StateFlow<Boolean> = _unlocked

    /**
     * Restores the unlock at start-up. A signed key is checked again every time (offline), so turning on
     * the stored "unlocked" flag by hand does nothing without a valid key for this phone.
     */
    fun init(context: Context, settings: SettingsStore) {
        if (BuildConfig.PRO_INCLUDED) { _unlocked.value = true; return }
        val code = installCode(context)
        val backup = backupPrefs(context)
        val key = settings.proKey
        var ok = when {
            !settings.proUnlocked -> false
            key.startsWith(KEY_PREFIX) -> verifySigned(BuildConfig.LICENSE_PUBLIC_KEY, code, key)
            else -> key.isNotBlank() && BuildConfig.GUMROAD_PRODUCT_ID.isNotBlank() // Gumroad keys were checked online
        }
        if (ok && key.startsWith(KEY_PREFIX)) {
            // Keep a plain copy (useless on any other phone), so Pro survives losing the encrypted store.
            if (backup.getString(BACKUP_KEY, null) != key) backup.edit().putString(BACKUP_KEY, key).apply()
        } else if (!ok) {
            // Encrypted store lost or reset (restore, Keystore problem): bring Pro back from the copy.
            val saved = backup.getString(BACKUP_KEY, null).orEmpty()
            if (saved.startsWith(KEY_PREFIX) && verifySigned(BuildConfig.LICENSE_PUBLIC_KEY, code, saved)) {
                settings.proKey = saved
                ok = true
            }
        }
        if (settings.proUnlocked != ok) settings.proUnlocked = ok
        _unlocked.value = ok
    }

    private const val BACKUP_KEY = "pro_key"
    private fun backupPrefs(context: Context) = context.getSharedPreferences("pro_backup", Context.MODE_PRIVATE)

    /** Activations allowed per key (each reinstall counts as one). */
    private const val MAX_ACTIVATIONS = 5

    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    private fun unlock(settings: SettingsStore, license: String) {
        settings.proKey = license
        settings.proUnlocked = true
        _unlocked.value = true
    }

    /** Reads Gumroad's verify reply. Returns null if the license is good, otherwise a message for the user. */
    fun checkReply(body: String): String? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return "Unexpected reply from Gumroad. Try again later."
        val purchase = json.optJSONObject("purchase")
        return when {
            !json.optBoolean("success") -> json.optString("message").ifBlank { "That license key was not found." }
            purchase == null -> "Unexpected reply from Gumroad. Try again later."
            purchase.optBoolean("refunded") || purchase.optBoolean("chargebacked") || purchase.optBoolean("disputed") ->
                "This purchase was refunded, so the key is no longer valid."
            !purchase.isNull("subscription_cancelled_at") || !purchase.isNull("subscription_failed_at") ->
                "This subscription has ended, so the key is no longer valid."
            json.optInt("uses") > MAX_ACTIVATIONS ->
                "This key has been activated on too many devices. Contact support if you need more."
            else -> null
        }
    }

    /** Checks [key] with Gumroad. Returns null on success, otherwise a message for the user. */
    suspend fun activate(context: Context, settings: SettingsStore, key: String): String? = withContext(Dispatchers.IO) {
        val installCode = installCode(context)
        val license = extractKey(key)
        if (license.isEmpty()) return@withContext "Enter your license key."
        if (license.startsWith(KEY_PREFIX)) {
            return@withContext if (BuildConfig.LICENSE_PUBLIC_KEY.isNotBlank() && verifySigned(BuildConfig.LICENSE_PUBLIC_KEY, installCode, license)) {
                unlock(settings, license); backupPrefs(context).edit().putString(BACKUP_KEY, license).apply(); null
            } else "This key is not valid for this phone. Keys work only on the phone whose install code was in the request."
        }
        if (BuildConfig.GUMROAD_PRODUCT_ID.isBlank()) return@withContext "That doesn't look like a ContextBridge key. Paste the whole key from the email."
        val body = FormBody.Builder()
            .add("product_id", BuildConfig.GUMROAD_PRODUCT_ID)
            .add("license_key", license)
            .build()
        val request = Request.Builder().url("https://api.gumroad.com/v2/licenses/verify").post(body).build()
        try {
            client.newCall(request).execute().use { resp ->
                checkReply(resp.body?.string().orEmpty()) ?: run { unlock(settings, license); null }
            }
        } catch (e: Exception) {
            Log.w("CtxBridge", "License check failed", e)
            "Could not reach Gumroad. Check your connection and try again."
        }
    }
}
