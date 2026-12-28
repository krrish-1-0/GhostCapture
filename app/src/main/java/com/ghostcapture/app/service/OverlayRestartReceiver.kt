package com.ghostcapture.app.service

import com.ghostcapture.app.util.runSafely
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.ghostcapture.app.GhostCaptureApp
import com.ghostcapture.app.MainActivity
import com.ghostcapture.app.R
import com.ghostcapture.app.overlay.OverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores the Always-On Ghost Trigger after device reboot or app update when enabled.
 * Respects Android 15+ FGS_BOOT_COMPLETED_RESTRICTIONS by posting a one-tap resume
 * notification on API 35+ rather than risking ForegroundServiceStartNotAllowedException.
 */
class OverlayRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        if (!Settings.canDrawOverlays(context)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? GhostCaptureApp ?: return@launch
                val settings = app.settingsRepository.settingsFlow.first()
                if (!settings.keepAlwaysOn) return@launch

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    postResumeNotification(context)
                } else {
                    runSafely { OverlayService.start(context.applicationContext) }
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
}
