package com.ghostcapture.app.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.service.RecordingService

/**
 * Translucent trampoline Activity that requests a fresh single-use MediaProjection token
 * (mandatory on Android 14+) and immediately forwards the result to [RecordingService].
 */
class ProjectionConsentActivity : ComponentActivity() {

    private var mode: String = MODE_RECORD

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        CaptureRuntimeState.setConsentDialogActive(false)
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val action = if (mode == MODE_SCREENSHOT) {
                RecordingService.ACTION_FALLBACK_SCREENSHOT
            } else {
                RecordingService.ACTION_START_RECORDING
            }
            val serviceIntent = Intent(this, RecordingService::class.java).apply {
                this.action = action
                putExtra(RecordingService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(RecordingService.EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            CaptureRuntimeState.postStatus("Screen capture consent cancelled.")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_RECORD

        // Guard against duplicate recording launch
        if (mode == MODE_RECORD && CaptureRuntimeState.state.value.isRecording) {
            finish()
            return
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            CaptureRuntimeState.postStatus("MediaProjection unavailable on this device.")
            finish()
            return
        }

        // On Android 14+ (API 34+), pre-select Entire Screen via default display config
        // with a safe fallback for non-standard OEM ROMs.
        val captureIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                projectionManager.createScreenCaptureIntent(
                    MediaProjectionConfig.createConfigForDefaultDisplay()
                )
            }.getOrElse {
                projectionManager.createScreenCaptureIntent()
            }
        } else {
            projectionManager.createScreenCaptureIntent()
        }

        // Hide floating overlay while system consent dialog is visible to prevent Untrusted Touch blocks
        CaptureRuntimeState.setConsentDialogActive(true)
        runCatching {
            consentLauncher.launch(captureIntent)
        }.onFailure { err ->
            CaptureRuntimeState.setConsentDialogActive(false)
            CaptureRuntimeState.postStatus("Could not open screen capture prompt: ${err.message ?: "error"}")
            finish()
        }
    }

    override fun onDestroy() {
        CaptureRuntimeState.setConsentDialogActive(false)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val MODE_RECORD = "mode_record"
        const val MODE_SCREENSHOT = "mode_screenshot"

        fun launchForRecording(context: Context) {
            if (CaptureRuntimeState.state.value.isRecording) return
            val intent = Intent(context, ProjectionConsentActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_RECORD)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }

        fun launchForScreenshot(context: Context) {
            val intent = Intent(context, ProjectionConsentActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_SCREENSHOT)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }
    }
}
