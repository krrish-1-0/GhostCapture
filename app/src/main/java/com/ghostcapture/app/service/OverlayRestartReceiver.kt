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
 * Exported BroadcastReceiver strictly for system-originated BOOT_COMPLETED and MY_PACKAGE_REPLACED
 * broadcasts. Does NOT accept custom restart actions from external apps.
 */
class OverlayRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        handleOverlayRestoreAsync(
            receiver = this,
            context = context,
            requireDesiredActive = false
        )
    }

    companion object {
        const val ACTION_RESTART_OVERLAY = "com.ghostcapture.action.RESTART_OVERLAY"

        internal fun handleOverlayRestoreAsync(
            receiver: BroadcastReceiver,
            context: Context,
            requireDesiredActive: Boolean
        ) {
            if (!Settings.canDrawOverlays(context)) return
            val pendingResult = receiver.goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val app = context.applicationContext as? GhostCaptureApp ?: return@launch
                    val settings = app.settingsRepository.settingsFlow.first()
                    if (!settings.keepAlwaysOn) return@launch
                    if (requireDesiredActive && !settings.overlayDesiredActive) return@launch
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
    }
}

/**
 * Non-exported BroadcastReceiver strictly for internal AlarmManager wake-restarts scheduled by
 * [OverlayService], preventing external apps from spoofing ACTION_RESTART_OVERLAY.
 */
class InternalOverlayRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != OverlayRestartReceiver.ACTION_RESTART_OVERLAY) return
        OverlayRestartReceiver.handleOverlayRestoreAsync(
            receiver = this,
            context = context,
            requireDesiredActive = true
        )
    }
}
