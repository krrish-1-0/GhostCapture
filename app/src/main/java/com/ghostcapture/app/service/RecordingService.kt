package com.ghostcapture.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.ghostcapture.app.GhostCaptureApp
import com.ghostcapture.app.MainActivity
import com.ghostcapture.app.R
import com.ghostcapture.app.capture.MediaProjectionRecorder
import com.ghostcapture.app.capture.ShakeDetector
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.HapticsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground Service (foregroundServiceType="mediaProjection") handling:
 * Continuous H.264 + AAC internal-audio screen recording with crash-safe MP4 finalization.
 */
class RecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recorder: MediaProjectionRecorder? = null
    private var shakeDetector: ShakeDetector? = null
    private var timerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_RECORDING -> handleStartRecording(intent)
            ACTION_STOP_RECORDING -> handleStopRecording()
            ACTION_FALLBACK_SCREENSHOT -> handleFallbackScreenshot(intent)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ FGS timeout safety: cleanly finalize the MP4 before stopping
        handleStopRecording()
    }

    private fun handleStartRecording(intent: Intent) {
        if (recorder != null) return

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData = extractResultData(intent)
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            CaptureRuntimeState.postStatus("Missing screen capture permission.")
            stopSelf()
            return
        }

        // Android 14+ requires calling startForeground() with MEDIA_PROJECTION type BEFORE getMediaProjection()
        startForegroundCompat(
            NOTIFICATION_ID,
            buildRecordingNotification(0L)
        )

        serviceScope.launch {
            val app = application as GhostCaptureApp
            val settings = app.settingsRepository.settingsFlow.first()

            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = runCatching {
                projectionManager?.getMediaProjection(resultCode, resultData)
            }.getOrNull()

            if (projection == null) {
                val msg = "Could not initialize screen recorder."
                CaptureRuntimeState.postStatus(msg)
                Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
                stopForegroundAndSelf()
                return@launch
            }

            val engine = MediaProjectionRecorder(
                context = applicationContext,
                mediaProjection = projection,
                settings = settings,
                onStoppedExternally = { _, message ->
                    serviceScope.launch {
                        cleanupAfterRecording(settings.hapticFeedback, message)
                    }
                }
            )

            // Start MediaCodec / AudioRecord / MediaStore on IO thread so UI never stalls
            val startResult = withContext(Dispatchers.IO) {
                engine.start()
            }
            if (startResult.isFailure) {
                val msg = "Recording failed to start: ${startResult.exceptionOrNull()?.message ?: "unknown"}"
                CaptureRuntimeState.postStatus(msg)
                Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
                stopForegroundAndSelf()
                return@launch
            }

            recorder = engine
            CaptureRuntimeState.setRecording(true, 0L)
            CaptureRuntimeState.postStatus("Recording started.")
            Toast.makeText(applicationContext, "Recording started", Toast.LENGTH_SHORT).show()
            if (settings.hapticFeedback) {
                HapticsHelper.doublePulse(applicationContext)
            }

            if (settings.shakeToStop) {
                shakeDetector = ShakeDetector(
                    context = applicationContext,
                    thresholdG = settings.shakeThresholdG,
                    onShakeDetected = {
                        serviceScope.launch { handleStopRecording() }
                    }
                ).also { it.start() }
            }

            timerJob?.cancel()
            timerJob = serviceScope.launch {
                var elapsedSec = 0L
                val nm = getSystemService(NotificationManager::class.java)
                while (isActive && recorder != null) {
                    CaptureRuntimeState.updateRecordingDuration(elapsedSec)
                    nm?.notify(NOTIFICATION_ID, buildRecordingNotification(elapsedSec))
                    delay(1000L)
                    elapsedSec++
                }
            }
        }
    }

    private fun handleStopRecording() {
        val activeRecorder = recorder ?: run {
            stopForegroundAndSelf()
            return
        }
        recorder = null

        serviceScope.launch(Dispatchers.IO) {
            val app = application as GhostCaptureApp
            val settings = app.settingsRepository.settingsFlow.first()
            val (_, message) = activeRecorder.stopAndFinalize()
            launch(Dispatchers.Main.immediate) {
                cleanupAfterRecording(settings.hapticFeedback, message)
            }
        }
    }

    private fun handleFallbackScreenshot(intent: Intent) {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData = extractResultData(intent)
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return
        }

        startForegroundCompat(
            NOTIFICATION_ID,
            buildFallbackScreenshotNotification()
        )

        serviceScope.launch {
            val app = application as GhostCaptureApp
            val settings = app.settingsRepository.settingsFlow.first()
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = runCatching {
                projectionManager?.getMediaProjection(resultCode, resultData)
            }.getOrNull()

            if (projection == null) {
                CaptureRuntimeState.postStatus("Screenshot capture failed to start.")
                stopForegroundAndSelf()
                return@launch
            }

            MediaProjectionRecorder.captureSingleFrameScreenshot(
                context = applicationContext,
                mediaProjection = projection
            ) { success, message ->
                serviceScope.launch(Dispatchers.Main.immediate) {
                    if (success && settings.hapticFeedback) {
                        HapticsHelper.singlePulse(applicationContext)
                    }
                    CaptureRuntimeState.postStatus(message)
                    Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                    stopForegroundAndSelf()
                }
            }
        }
    }

    private fun cleanupAfterRecording(hapticsEnabled: Boolean, message: String) {
        timerJob?.cancel()
        timerJob = null
        shakeDetector?.stop()
        shakeDetector = null
        recorder = null
        CaptureRuntimeState.setRecording(false)
        CaptureRuntimeState.postStatus(message)
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        if (hapticsEnabled) {
            HapticsHelper.doublePulse(applicationContext)
        }
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                id,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(id, notification)
        }
    }

    private fun buildRecordingNotification(elapsedSec: Long): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingService::class.java).apply { action = ACTION_STOP_RECORDING },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("Recording screen • ${CaptureMath.formatDuration(elapsedSec)}")
            .setContentText("Double-tap ghost trigger, shake, or tap Stop to finish.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Recording", stopIntent)
            .build()
    }

    private fun buildFallbackScreenshotNotification(): Notification {
        return NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("Capturing screenshot…")
            .setOngoing(true)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun extractResultData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        shakeDetector?.stop()
        recorder?.stopAndFinalize()
        CaptureRuntimeState.setRecording(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 2002
        const val ACTION_START_RECORDING = "com.ghostcapture.action.START_RECORDING"
        const val ACTION_STOP_RECORDING = "com.ghostcapture.action.STOP_RECORDING"
        const val ACTION_FALLBACK_SCREENSHOT = "com.ghostcapture.action.FALLBACK_SCREENSHOT"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun requestStop(context: Context) {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_STOP_RECORDING
            }
            context.startService(intent)
        }
    }
}
