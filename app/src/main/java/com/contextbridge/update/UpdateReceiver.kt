package com.contextbridge.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.contextbridge.ui.MainActivity

/** Gets the package installer's answer, and reopens the app once it has been updated. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_INSTALL_STATUS -> when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
                // Android wants the user to confirm (first update, or "Install unknown apps" still off): show its dialog.
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                PackageInstaller.STATUS_SUCCESS -> Log.i("CtxBridge", "Update installed")
                PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.installFailed("The update was cancelled. Tap Try again.")
                else -> Updater.installFailed(
                    intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.let { "Couldn't install the update ($it)." }
                        ?: "Couldn't install the update (code $status).",
                )
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> runCatching {
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.contextbridge.update.INSTALL_STATUS"
    }
}
