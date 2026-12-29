package com.ghostcapture.app.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.ghostcapture.app.GhostCaptureApp
import com.ghostcapture.app.MainActivity
import com.ghostcapture.app.R
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.overlay.OverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores the Always-On Ghost Trigger after Recents swipe, process death, device reboot, or app update.
 * Because the app holds SYSTEM_ALERT_WINDOW, Android exempts it from background FGS start restrictions;
 * if an OEM or Android 15+ BOOT_COMPLETED rule still blocks the start, a one-tap resume notification is posted.
 */
class OverlayRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_RESTART_OVERLAY &&
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        if (!Settings.canDrawOverlays(context)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? GhostCaptureApp ?: return@launch
                val settings = app.settingsRepository.settingsFlow.first()
                if (!settings.keepAlwaysOn) return@launch
                if (action == ACTION_RESTART_OVERLAY && !settings.overlayDesiredActive) return@launch
                if (CaptureRuntimeState.state.value.isOverlayActive) return@launch

                runCatching {
                    OverlayService.start(context.applicationContext)
                }.onFailure {
                    postResumeNotification(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postResumeNotification(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val resumeIntent = PendingIntent.getActivity(
            context,
            30,
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_AUTO_START_OVERLAY, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, GhostCaptureApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("Resume Ghost Trigger")
            .setContentText("Tap to restore your always-on Ghost Trigger overlay.")
            .setAutoCancel(true)
            .setContentIntent(resumeIntent)
            .build()
        nm.notify(2099, notif)
    }

    companion object {
        const val ACTION_RESTART_OVERLAY = "com.ghostcapture.action.RESTART_OVERLAY"
    }
}
