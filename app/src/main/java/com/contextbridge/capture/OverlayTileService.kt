package com.contextbridge.capture

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.contextbridge.ui.MainActivity

/** Quick Settings tile: shows or hides the floating capture button from anywhere. */
class OverlayTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        val service = CaptureService.instance
        if (service == null) {
            // Not set up yet: open the app (the setup guide explains the Accessibility step).
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION") startActivityAndCollapse(intent)
            }
            return
        }
        service.toggleOverlay()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = when {
            CaptureService.instance == null -> Tile.STATE_UNAVAILABLE
            CaptureState.status.value.overlayVisible -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
