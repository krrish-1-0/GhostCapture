package com.ghostcapture.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil3.ImageLoader
import coil3.video.VideoFrameDecoder
import com.ghostcapture.app.data.SettingsRepository

class GhostCaptureApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(applicationContext)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val overlayChannel = NotificationChannel(
            CHANNEL_OVERLAY,
            "Ghost Trigger Overlay",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating Ghost Trigger active over full-screen apps."
            setShowBadge(false)
        }

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            "Screen Recording",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Active screen recording status and quick Stop control."
            setSound(null, null)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Capture Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Important capture prompts and quick actions."
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(overlayChannel, recordingChannel, alertsChannel)
        )
    }

    companion object {
        const val CHANNEL_OVERLAY = "ghost_overlay_channel"
        const val CHANNEL_RECORDING = "ghost_recording_channel"
        const val CHANNEL_ALERTS = "ghost_alerts_channel"
    }
}
