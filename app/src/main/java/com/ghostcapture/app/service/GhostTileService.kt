package com.ghostcapture.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ghostcapture.app.MainActivity
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.overlay.OverlayService

/**
 * Quick Settings Tile letting users toggle the Always-On Ghost Trigger from any app.
 */
class GhostTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            launchSetupActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }

        if (CaptureRuntimeState.state.value.isOverlayActive) {
            OverlayService.stop(applicationContext)
        } else {
            OverlayService.start(applicationContext)
        }
        syncTileState()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchSetupActivity(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    10,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val active = CaptureRuntimeState.state.value.isOverlayActive
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Ghost Trigger"
        tile.subtitle = if (active) "Always On" else "Off"
        tile.updateTile()
    }
}
