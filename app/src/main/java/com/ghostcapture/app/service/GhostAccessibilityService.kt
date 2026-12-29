package com.ghostcapture.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.data.MediaRepository
import java.util.concurrent.Executors

/**
 * AccessibilityService providing zero-popup single-tap screenshots on Android 11+ (API 30+),
 * with GLOBAL_ACTION_TAKE_SCREENSHOT fallback on Android 10 (API 29).
 *
 * Google Play Compliance:
 * - Does NOT set isAccessibilityTool="true".
 * - Does NOT inspect or read any window content (canRetrieveWindowContent="false").
 * - Activated only after explicit user consent via the prominent in-app disclosure.
 */
class GhostAccessibilityService : AccessibilityService() {

    private val captureExecutor = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        CaptureRuntimeState.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: GhostCapture never reads screen text or UI hierarchy.
    }

    override fun onInterrupt() {
        // No ongoing speech or feedback to interrupt.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        CaptureRuntimeState.setAccessibilityConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        CaptureRuntimeState.setAccessibilityConnected(false)
        captureExecutor.shutdownNow()
        super.onDestroy()
    }

    fun captureScreenNow(onResult: (success: Boolean, message: String) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (captureExecutor.isShutdown) {
                onResult(false, "Screenshot service is restarting. Please tap again.")
                return
            }
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    captureExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hardwareBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            var hardwareBitmap: Bitmap? = null
                            var softwareBitmap: Bitmap? = null
                            try {
                                hardwareBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                if (hardwareBitmap == null) {
                                    onResult(false, "Screenshot buffer unavailable.")
                                    return
                                }
                                softwareBitmap = hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                if (softwareBitmap == null) {
                                    onResult(false, "Failed to decode screenshot bitmap.")
                                    return
                                }
                                val savedUri = MediaRepository.saveScreenshotBitmap(
                                    applicationContext,
                                    softwareBitmap
                                )
                                if (savedUri != null) {
                                    onResult(true, "Screenshot saved to Pictures/Screenshots")
                                } else {
                                    onResult(false, "Could not save screenshot to Gallery.")
                                }
                            } catch (e: Exception) {
                                onResult(false, "Screenshot error: ${e.message ?: "unknown"}")
                            } finally {
                                softwareBitmap?.recycle()
                                hardwareBitmap?.recycle()
                                hardwareBuffer.close()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            val msg = when (errorCode) {
                                ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
                                    "Please wait a moment between screenshots (OS rate limit)."
                                ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
                                    "Blocked by protected window (FLAG_SECURE)."
                                ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
                                    "Accessibility screenshot permission not active."
                                else ->
                                    "Screenshot failed (code $errorCode)."
                            }
                            onResult(false, msg)
                        }
                    }
                )
            } catch (e: Exception) {
                onResult(false, "Screenshot failed: ${e.message ?: "service busy"}")
            }
        } else {
            val ok = performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            onResult(
                ok,
                if (ok) "Screenshot saved to Pictures/Screenshots" else "Could not trigger system screenshot."
            )
        }
    }

    companion object {
        @Volatile
        private var instance: GhostAccessibilityService? = null

        val isConnected: Boolean
            get() = instance != null

        fun requestScreenshot(onResult: (success: Boolean, message: String) -> Unit): Boolean {
            val svc = instance ?: return false
            svc.captureScreenNow(onResult)
            return true
        }
    }
}
