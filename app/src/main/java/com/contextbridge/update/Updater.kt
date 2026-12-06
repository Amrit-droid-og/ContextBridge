package com.contextbridge.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.contextbridge.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Required updates for the GitHub build. On every app start (and when the app comes back, at most every
 * 15 minutes) it asks GitHub for the latest release. If it is newer, the app is blocked until it is updated:
 * the APK is downloaded, checked (same package, newer version, signed with the same key as this app) and
 * installed with Android's package installer. From the second update on, Android 12+ installs it without
 * asking, because ContextBridge is then the app that installed itself.
 *
 * The latest version is read from the github.com redirect of /releases/latest (not the API, whose limit of
 * 60 calls an hour is shared by everyone behind the same mobile-network address). Release assets must be
 * named ContextBridge-vX.Y.Z.apk.
 */
object Updater {
    sealed interface State {
        data object Idle : State
        data class Required(val version: String, val tag: String) : State
        data class Downloading(val version: String, val progress: Float) : State
        data class Installing(val version: String) : State
        data class Failed(val version: String, val tag: String, val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private const val TAG = "CtxBridge"
    private const val PREFS = "updates"
    private const val CHECK_EVERY_MS = 15 * 60 * 1000L
    private const val DEFAULT_BASE = "https://github.com/Amrit-droid-og/ContextBridge"
    private val TAG_RE = Regex("""v\d+(\.\d+){1,3}""")
    private var lastCheck = 0L

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
        .build()

    val enabled: Boolean get() = BuildConfig.SELF_UPDATE

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Where releases come from. Debug builds check only when a test server was set (debug intent extra). */
    private fun base(context: Context): String? =
        if (BuildConfig.DEBUG) prefs(context).getString("debug_base", null) else DEFAULT_BASE

    fun setDebugBase(context: Context, url: String?) {
        if (BuildConfig.DEBUG) prefs(context).edit().putString("debug_base", url).putString("latest", null).apply()
    }

    /** True if an update is known to be required (also works offline and in the capture service). */
    fun required(context: Context): Boolean {
        if (!enabled) return false
        val known = prefs(context).getString("latest", null) ?: return false
        return isNewer(known, BuildConfig.VERSION_NAME)
    }

    /** Restores the saved state at start, so the block shows at once, even without internet. */
    fun init(context: Context) {
        if (!enabled || _state.value != State.Idle) return
        val tag = prefs(context).getString("latest", null) ?: return
        if (isNewer(tag, BuildConfig.VERSION_NAME)) _state.value = State.Required(tag.removePrefix("v"), tag)
    }

    /** Asks GitHub for the latest release; [force] skips the 15-minute wait. */
    suspend fun check(context: Context, force: Boolean = false) {
        if (!enabled) return
        val base = base(context) ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < CHECK_EVERY_MS) return
        lastCheck = now
        val tag = withContext(Dispatchers.IO) {
            runCatching {
                client.newCall(Request.Builder().url("$base/releases/latest").head().build()).execute().use { resp ->
                    resp.header("Location")?.substringAfterLast("/tag/", "")?.takeIf { TAG_RE.matches(it) }
                }
            }.onFailure { Log.w(TAG, "Update check failed: ${it.message}") }.getOrNull()
        } ?: return
        prefs(context).edit().putString("latest", tag).apply()
        val s = _state.value
        if (isNewer(tag, BuildConfig.VERSION_NAME)) {
            if (s is State.Idle || s is State.Required || s is State.Failed) _state.value = State.Required(tag.removePrefix("v"), tag)
        } else if (s is State.Required || s is State.Failed) {
            _state.value = State.Idle
        }
    }

    /** True once the user has let ContextBridge install updates (Android's "Install unknown apps"). */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun pageUrl(context: Context): String = "${base(context) ?: DEFAULT_BASE}/releases/latest"

    /** Downloads, checks and installs the required version. */
    suspend fun update(context: Context) {
        val (version, tag) = when (val s = _state.value) {
            is State.Required -> s.version to s.tag
            is State.Failed -> s.version to s.tag
            else -> return
        }
        val base = base(context) ?: return
        val app = context.applicationContext
        try {
            _state.value = State.Downloading(version, 0f)
            val apk = download(app, "$base/releases/download/$tag/ContextBridge-$tag.apk") {
                _state.value = State.Downloading(version, it)
            }
            verify(app, apk)
            _state.value = State.Installing(version)
            install(app, apk)
        } catch (e: Exception) {
            Log.w(TAG, "Update failed", e)
            _state.value = State.Failed(version, tag, e.message ?: "Update failed")
        }
    }

    /** Called with the installer's answer. */
    fun installFailed(message: String) {
        val version = (_state.value as? State.Installing)?.version ?: return
        _state.value = State.Failed(version, "v$version", message)
    }

    private suspend fun download(context: Context, url: String, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "update.apk")
        var next = url
        // Follow GitHub's redirect to its download server ourselves, https only.
        repeat(5) {
            require(next.startsWith("https://") || BuildConfig.DEBUG) { "Insecure download address" }
            client.newCall(Request.Builder().url(next).build()).execute().use { resp ->
                if (resp.isRedirect) { next = resp.header("Location") ?: error("Bad redirect"); return@use }
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty download")
                val total = body.contentLength().takeIf { it > 0 }
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total != null) onProgress(done.toFloat() / total)
                        }
                    }
                }
                return@withContext out
            }
        }
        error("Too many redirects")
    }

    /** The APK must be ContextBridge, newer than this app and signed with the same key. */
    private fun verify(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val new = pm.getPackageArchiveInfo(apk.path, flags) ?: error("The download is not a valid app")
        val mine = pm.getPackageInfo(context.packageName, flags)
        if (new.packageName != context.packageName) error("The download is a different app")
        if (versionCode(new) <= versionCode(mine)) error("The download is not newer than this version")
        if (certs(new).isEmpty() || certs(new) != certs(mine)) error("The download is not signed by ContextBridge")
    }

    private fun versionCode(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()

    private fun certs(p: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else @Suppress("DEPRECATION") p.signatures
        return sigs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            val intent = Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_INSTALL_STATUS)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }

    /** True if version [a] ("v0.6.1" or "0.6.1") is newer than [b]. */
    fun isNewer(a: String, b: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
