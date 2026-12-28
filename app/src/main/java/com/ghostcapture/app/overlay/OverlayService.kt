package com.ghostcapture.app.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ghostcapture.app.GhostCaptureApp
import com.ghostcapture.app.MainActivity
import com.ghostcapture.app.R
import com.ghostcapture.app.capture.ProjectionConsentActivity
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.data.EdgeSide
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.service.GhostAccessibilityService
import com.ghostcapture.app.service.RecordingService
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.HapticsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Lightweight floating Ghost Trigger overlay using classic Android Views & WindowManager.
 *
 * Design rules from Technical Blueprint:
 * - TYPE_APPLICATION_OVERLAY without FLAG_SECURE (FLAG_SECURE produces a black box in MediaProjection!).
 * - Configurable 0%–100% idle opacity (recommended 0–15% Ghost Mode); even at 0% (Color.TRANSPARENT),
 *   the small 40dp × 40dp docked target still captures taps cleanly without blocking vertical Reels swipes.
 * - Single tap (GestureDetector.onSingleTapConfirmed): hides overlay for 2 frames -> screenshot -> haptic buzz.
 * - Double tap: starts/stops continuous recording with double haptic pulse; stays at 0% opacity while recording.
 * - Long press + drag: raises opacity to <= 80% (Android 12+ Untrusted Touch compliant) to reposition
 *   or drag onto bottom dismiss zone.
 */
class OverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var triggerContainer: FrameLayout
    private lateinit var triggerDot: View
    private lateinit var triggerParams: WindowManager.LayoutParams

    private var dismissZoneView: FrameLayout? = null
    private var dismissZoneParams: WindowManager.LayoutParams? = null

    private var currentSettings = GhostSettings()
    private var isDragging = false
    private var isHoveringDismiss = false
    private var isCapturingScreenshot = false
    private var isOverlayAttached = false

    private var dragStartRawX = 0f
    private var dragStartRawY = 0f
    private var dragStartWinX = 0
    private var dragStartWinY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopOverlayAndSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            CaptureRuntimeState.postStatus("Overlay permission required to show Ghost Trigger.")
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()

        if (!isOverlayAttached) {
            createAndAttachOverlay()
            observeStateFlows()
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildOverlayNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachOverlay() {
        val sizePx = dpToPx(currentSettings.triggerSizeDp)
        val screenBounds = windowManager.maximumWindowMetrics.bounds
        val initialX = if (currentSettings.snapEdge == EdgeSide.LEFT) {
            dpToPx(4)
        } else {
            screenBounds.width() - sizePx - dpToPx(4)
        }
        val initialY = (screenBounds.height() * currentSettings.triggerYFraction).roundToInt()

        triggerParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // IMPORTANT: Never add FLAG_SECURE! Keep non-focusable so underlying apps stay interactive.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        triggerContainer = FrameLayout(this).apply {
            // Transparent hit area ensures taps register even when idleOpacity == 0%
            setBackgroundColor(Color.TRANSPARENT)
        }

        triggerDot = View(this).apply {
            background = buildTriggerDrawable()
        }
        val dotMargin = dpToPx(4)
        val dotLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ).apply {
            setMargins(dotMargin, dotMargin, dotMargin, dotMargin)
        }
        triggerContainer.addView(triggerDot, dotLp)

        val gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (!isDragging) {
                        handleSingleTapScreenshot()
                    }
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (!isDragging) {
                        handleDoubleTapRecordToggle()
                    }
                    return true
                }

                override fun onLongPress(e: MotionEvent) {
                    beginDragMode(e.rawX, e.rawY)
                }
            }
        )

        triggerContainer.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (isDragging) {
                        updateDragPosition(event.rawX, event.rawY)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) {
                        finishDragMode()
                    }
                }
            }
            true
        }

        windowManager.addView(triggerContainer, triggerParams)
        isOverlayAttached = true
        CaptureRuntimeState.setOverlayActive(true)
        applyVisualOpacity()
    }

    private fun observeStateFlows() {
        val app = application as GhostCaptureApp
        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                val sizeChanged = settings.triggerSizeDp != currentSettings.triggerSizeDp
                val edgeChanged = settings.snapEdge != currentSettings.snapEdge
                currentSettings = settings
                if (isOverlayAttached && !isDragging) {
                    if (sizeChanged) {
                        val sizePx = dpToPx(settings.triggerSizeDp)
                        triggerParams.width = sizePx
                        triggerParams.height = sizePx
                    }
                    if (edgeChanged || sizeChanged) {
                        val bounds = windowManager.maximumWindowMetrics.bounds
                        triggerParams.x = if (settings.snapEdge == EdgeSide.LEFT) {
                            dpToPx(4)
                        } else {
                            bounds.width() - triggerParams.width - dpToPx(4)
                        }
                        runCatching { windowManager.updateViewLayout(triggerContainer, triggerParams) }
                    }
                    applyVisualOpacity()
                }
            }
        }

        serviceScope.launch {
            CaptureRuntimeState.state.collectLatest {
                if (isOverlayAttached && !isDragging && !isCapturingScreenshot) {
                    applyVisualOpacity()
                }
            }
        }
    }

    private fun applyVisualOpacity() {
        if (!isOverlayAttached) return
        val isRecording = CaptureRuntimeState.state.value.isRecording
        val maxAllowed = getSystemMaxObscuringOpacity()

        val targetAlpha = when {
            isCapturingScreenshot -> 0f
            isDragging -> CaptureMath.clampObscuringAlpha(0.80f, maxAllowed)
            isRecording -> 0f // Invisible during recording so it never appears in the MP4
            else -> currentSettings.idleOpacity.coerceIn(0f, 1f)
        }
        triggerDot.alpha = targetAlpha
    }

    private fun handleSingleTapScreenshot() {
        if (isCapturingScreenshot) return
        isCapturingScreenshot = true

        // Hide overlay for 1–2 frames so it never appears in the screenshot
        triggerContainer.visibility = View.INVISIBLE

        triggerContainer.postOnAnimation {
            triggerContainer.postOnAnimation {
                val handledByA11y = GhostAccessibilityService.requestScreenshot { success, message ->
                    mainHandler.post {
                        restoreAfterScreenshot(success, message)
                    }
                }
                if (!handledByA11y) {
                    // Fallback: MediaProjection + ImageReader single-frame capture
                    mainHandler.postDelayed({
                        isCapturingScreenshot = false
                        if (isOverlayAttached) {
                            triggerContainer.visibility = View.VISIBLE
                            applyVisualOpacity()
                        }
                    }, 350L)
                    ProjectionConsentActivity.launchForScreenshot(applicationContext)
                }
            }
        }
    }

    private fun restoreAfterScreenshot(success: Boolean, message: String) {
        isCapturingScreenshot = false
        if (isOverlayAttached) {
            triggerContainer.visibility = View.VISIBLE
            applyVisualOpacity()
        }
        if (success && currentSettings.hapticFeedback) {
            HapticsHelper.singlePulse(applicationContext)
        }
        CaptureRuntimeState.postStatus(message)
    }

    private fun handleDoubleTapRecordToggle() {
        val isRecording = CaptureRuntimeState.state.value.isRecording
        if (isRecording) {
            RecordingService.requestStop(applicationContext)
        } else {
            if (currentSettings.hapticFeedback) {
                HapticsHelper.doublePulse(applicationContext)
            }
            ProjectionConsentActivity.launchForRecording(applicationContext)
        }
    }

    private fun beginDragMode(rawX: Float, rawY: Float) {
        isDragging = true
        isHoveringDismiss = false
        dragStartRawX = rawX
        dragStartRawY = rawY
        dragStartWinX = triggerParams.x
        dragStartWinY = triggerParams.y

        if (currentSettings.hapticFeedback) {
            HapticsHelper.dragTick(applicationContext)
        }
        applyVisualOpacity()
        showDismissZone()
    }

    private fun updateDragPosition(rawX: Float, rawY: Float) {
        val bounds = windowManager.maximumWindowMetrics.bounds
        val newX = (dragStartWinX + (rawX - dragStartRawX).roundToInt())
            .coerceIn(0, (bounds.width() - triggerParams.width).coerceAtLeast(0))
        val newY = (dragStartWinY + (rawY - dragStartRawY).roundToInt())
            .coerceIn(0, (bounds.height() - triggerParams.height).coerceAtLeast(0))

        triggerParams.x = newX
        triggerParams.y = newY
        runCatching { windowManager.updateViewLayout(triggerContainer, triggerParams) }

        val centerX = newX + triggerParams.width / 2f
        val centerY = newY + triggerParams.height / 2f
        val dismissCenterX = bounds.width() / 2f
        val dismissCenterY = bounds.height() - dpToPx(88).toFloat()
        val dist = hypot((centerX - dismissCenterX).toDouble(), (centerY - dismissCenterY).toDouble())
        val hovering = dist < dpToPx(64)

        if (hovering != isHoveringDismiss) {
            isHoveringDismiss = hovering
            if (hovering && currentSettings.hapticFeedback) {
                HapticsHelper.dragTick(applicationContext)
            }
            updateDismissZoneStyle(hovering)
        }
    }

    private fun finishDragMode() {
        val shouldDismiss = isHoveringDismiss
        isDragging = false
        isHoveringDismiss = false
        hideDismissZone()

        if (shouldDismiss) {
            CaptureRuntimeState.postStatus("Ghost Trigger dismissed.")
            stopOverlayAndSelf()
            return
        }

        // Snap cleanly to nearest left or right edge
        val bounds = windowManager.maximumWindowMetrics.bounds
        val centerX = triggerParams.x + triggerParams.width / 2
        val snapEdge = if (centerX < bounds.width() / 2) EdgeSide.LEFT else EdgeSide.RIGHT
        val edgeMargin = dpToPx(4)
        triggerParams.x = if (snapEdge == EdgeSide.LEFT) {
            edgeMargin
        } else {
            bounds.width() - triggerParams.width - edgeMargin
        }
        runCatching { windowManager.updateViewLayout(triggerContainer, triggerParams) }

        val yFraction = (triggerParams.y.toFloat() / bounds.height().coerceAtLeast(1))
            .coerceIn(0.05f, 0.90f)
        val app = application as GhostCaptureApp
        serviceScope.launch {
            app.settingsRepository.setTriggerPosition(snapEdge, yFraction)
        }
        applyVisualOpacity()
    }

    private fun showDismissZone() {
        if (dismissZoneView != null) return
        val sizePx = dpToPx(64)
        val maxAllowed = getSystemMaxObscuringOpacity()

        val zone = FrameLayout(this).apply {
            background = buildDismissDrawable(highlighted = false)
            alpha = CaptureMath.clampObscuringAlpha(0.78f, maxAllowed)
            addView(
                TextView(this@OverlayService).apply {
                    text = "×"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                    gravity = Gravity.CENTER
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dpToPx(56)
        }

        dismissZoneView = zone
        dismissZoneParams = params
        runCatching { windowManager.addView(zone, params) }
    }

    private fun updateDismissZoneStyle(highlighted: Boolean) {
        dismissZoneView?.apply {
            background = buildDismissDrawable(highlighted)
            scaleX = if (highlighted) 1.18f else 1.0f
            scaleY = if (highlighted) 1.18f else 1.0f
        }
    }

    private fun hideDismissZone() {
        dismissZoneView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        dismissZoneView = null
        dismissZoneParams = null
    }

    private fun buildTriggerDrawable(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#7C83FF"))
            setStroke(dpToPx(2), Color.parseColor("#E2E8F0"))
        }
    }

    private fun buildDismissDrawable(highlighted: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (highlighted) Color.parseColor("#EF4444") else Color.parseColor("#991B1B"))
            setStroke(dpToPx(2), Color.WHITE)
        }
    }

    private fun getSystemMaxObscuringOpacity(): Float {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val im = getSystemService(InputManager::class.java)
            im?.maximumObscuringOpacityForTouch ?: 0.8f
        } else {
            0.8f
        }
    }

    private fun buildOverlayNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_OVERLAY)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("Ghost Trigger active")
            .setContentText("Single tap: screenshot • Double tap: record • Long press: move")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Hide Trigger", stopIntent)
            .build()
    }

    private fun stopOverlayAndSelf() {
        hideDismissZone()
        if (isOverlayAttached) {
            runCatching { windowManager.removeView(triggerContainer) }
            isOverlayAttached = false
        }
        CaptureRuntimeState.setOverlayActive(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        hideDismissZone()
        if (isOverlayAttached) {
            runCatching { windowManager.removeView(triggerContainer) }
            isOverlayAttached = false
        }
        CaptureRuntimeState.setOverlayActive(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        const val ACTION_START = "com.ghostcapture.overlay.START"
        const val ACTION_STOP = "com.ghostcapture.overlay.STOP"

        fun start(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
