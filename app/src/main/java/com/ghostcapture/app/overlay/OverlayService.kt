package com.ghostcapture.app.overlay

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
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
import com.ghostcapture.app.service.GhostTileService
import com.ghostcapture.app.service.InternalOverlayRestartReceiver
import com.ghostcapture.app.service.OverlayRestartReceiver
import com.ghostcapture.app.service.RecordingService
import com.ghostcapture.app.update.AppUpdater
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.DisplayCompat
import com.ghostcapture.app.util.HapticsHelper
import com.ghostcapture.app.util.PermissionHelper
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Persistent floating Ghost Trigger overlay using classic Android Views & WindowManager.
 *
 * - Runs independently of MainActivity as a foreground service (`stopWithTask="false"`, `START_STICKY`).
 * - Single tap (`onSingleTapConfirmed`): hides trigger for 2 frames -> instant zero-popup screenshot via
 *   [GhostAccessibilityService] (never requests MediaProjection screen-recording permission).
 * - Double tap (`onDoubleTapEvent` on ACTION_UP): starts/stops screen recording cleanly without triggering
 *   a screenshot on the first tap, with a visible red recording indicator while active.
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
    private var hasLoadedSettingsOnce = false
    private var isDragging = false
    private var isHoveringDismiss = false
    private var isCapturingScreenshot = false
    private var isLocatePulsing = false
    private var isOverlayAttached = false
    private var isRecordingStyleApplied = false
    private var isUserExplicitStop = false
    private var lastDoubleTapElapsedMs = 0L

    private var dragStartRawX = 0f
    private var dragStartRawY = 0f
    private var dragStartWinX = 0
    private var dragStartWinY = 0

    private val locateFadeRunnable = Runnable {
        if (!isOverlayAttached) return@Runnable
        isLocatePulsing = false
        val targetAlpha = computeVisualAlpha()
        applyWindowAlpha(targetAlpha)
        triggerDot.animate()
            .alpha(targetAlpha)
            .setDuration(350L)
            .start()
    }

    private val screenshotWatchdogRunnable = Runnable {
        if (isCapturingScreenshot) {
            isCapturingScreenshot = false
            if (isOverlayAttached && !CaptureRuntimeState.state.value.isConsentDialogActive) {
                triggerContainer.visibility = View.VISIBLE
                applyVisualOpacity()
            }
        }
    }

    private val recordingLaunchWatchdogRunnable = Runnable {
        val state = CaptureRuntimeState.state.value
        if (!state.isRecording && !state.isConsentDialogActive) {
            postStartRecordingFallbackNotification()
            showToast("Tap the GhostCapture notification to start recording.")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopOverlayAndSelf(userExplicit = true)
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            CaptureRuntimeState.postStatus("Overlay permission required to show Ghost Trigger.")
            isUserExplicitStop = true
            stopSelf()
            return START_NOT_STICKY
        }

        isUserExplicitStop = false
        cancelScheduledRestart()
        startForegroundCompat()
        persistOverlayDesiredState(true)

        if (!isOverlayAttached) {
            createAndAttachOverlay()
            observeStateFlows()
            runLocatePulse()
            requestQuickSettingsTileSync()
            checkAndPreloadUpdateInBackground()
        } else if (intent?.action == ACTION_LOCATE) {
            runLocatePulse()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isOverlayAttached || isDragging) return
        reclampAndSnapPosition()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the Always-On Ghost Trigger alive when the user closes or swipes GhostCapture from Recents.
        if (!isUserExplicitStop && currentSettings.keepAlwaysOn && Settings.canDrawOverlays(this)) {
            runSafely { startForegroundCompat() }
            runLocatePulse()
            scheduleOverlayRestart(delayMs = 600L, requestCode = RESTART_REQUEST_CODE)
            scheduleOverlayRestart(delayMs = 2500L, requestCode = RESTART_BACKUP_REQUEST_CODE)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopOverlayAndSelf()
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
        val touchSizePx = dpToPx(maxOf(currentSettings.triggerSizeDp, MIN_TOUCH_TARGET_DP))
        val visualDotPx = dpToPx((currentSettings.triggerSizeDp - 8).coerceAtLeast(24))
        val screenBounds = DisplayCompat.getDisplayBounds(this)
        val initialX = computeSnappedX(currentSettings.snapEdge, screenBounds.width(), touchSizePx)
        val rawY = (screenBounds.height() * currentSettings.triggerYFraction).roundToInt()
        val initialY = clampY(rawY, screenBounds.height(), touchSizePx)
        val maxAllowed = getSystemMaxObscuringOpacity()

        triggerParams = WindowManager.LayoutParams(
            touchSizePx,
            touchSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // IMPORTANT: Never add FLAG_SECURE! Keep non-focusable & non-touch-modal so underlying apps work normally.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            // Strict Android 12–16 Untrusted Touch compliance at the WindowManager level
            alpha = CaptureMath.clampObscuringAlpha(0.80f, maxAllowed)
        }

        triggerContainer = FrameLayout(this).apply {
            // Transparent 48dp+ hit area ensures reliable taps even when idleOpacity == 0%
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Ghost Capture trigger. Single tap for screenshot, double tap to record, long press to move."
        }

        triggerDot = View(this).apply {
            background = buildTriggerDrawable(recording = false)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val dotLp = FrameLayout.LayoutParams(visualDotPx, visualDotPx, Gravity.CENTER)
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

                override fun onDoubleTapEvent(e: MotionEvent): Boolean {
                    // Fire on ACTION_UP of the second tap so the finger is lifted cleanly
                    // before launching MediaProjection consent, and debounce duplicate events.
                    if (!isDragging && e.actionMasked == MotionEvent.ACTION_UP) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastDoubleTapElapsedMs > 600L) {
                            lastDoubleTapElapsedMs = now
                            handleDoubleTapRecordToggle()
                        }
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
        applyVisualAppearance()
    }

    private fun observeStateFlows() {
        val app = application as GhostCaptureApp
        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                val sizeChanged = settings.triggerSizeDp != currentSettings.triggerSizeDp
                val edgeChanged = settings.snapEdge != currentSettings.snapEdge
                val yChanged = abs(settings.triggerYFraction - currentSettings.triggerYFraction) > 0.005f
                val isInitialLoad = !hasLoadedSettingsOnce
                hasLoadedSettingsOnce = true
                currentSettings = settings
                if (isOverlayAttached && !isDragging) {
                    if (sizeChanged) {
                        val touchSizePx = dpToPx(maxOf(settings.triggerSizeDp, MIN_TOUCH_TARGET_DP))
                        val visualDotPx = dpToPx((settings.triggerSizeDp - 8).coerceAtLeast(24))
                        triggerParams.width = touchSizePx
                        triggerParams.height = touchSizePx
                        triggerDot.layoutParams = FrameLayout.LayoutParams(visualDotPx, visualDotPx, Gravity.CENTER)
                    }
                    if (isInitialLoad || edgeChanged || sizeChanged || yChanged) {
                        reclampAndSnapPosition()
                    }
                    if (!isLocatePulsing) {
                        applyVisualAppearance()
                    }
                }
            }
        }

        serviceScope.launch {
            CaptureRuntimeState.state.collectLatest { state ->
                if (!isOverlayAttached) return@collectLatest
                if (state.isConsentDialogActive || state.isRecording) {
                    mainHandler.removeCallbacks(recordingLaunchWatchdogRunnable)
                }
                if (state.isConsentDialogActive) {
                    triggerContainer.visibility = View.INVISIBLE
                } else if (!isCapturingScreenshot) {
                    triggerContainer.visibility = View.VISIBLE
                    if (!isDragging && !isLocatePulsing) {
                        applyVisualAppearance()
                    }
                }
            }
        }
    }

    private fun runLocatePulse() {
        if (!isOverlayAttached || isDragging || isCapturingScreenshot) return
        if (CaptureRuntimeState.state.value.isRecording || CaptureRuntimeState.state.value.isConsentDialogActive) return

        mainHandler.removeCallbacks(locateFadeRunnable)
        triggerDot.animate().cancel()
        isLocatePulsing = true
        val maxAllowed = getSystemMaxObscuringOpacity()
        val pulseAlpha = CaptureMath.clampObscuringAlpha(0.65f, maxAllowed)
        applyWindowAlpha(pulseAlpha)
        triggerDot.alpha = pulseAlpha
        mainHandler.postDelayed(locateFadeRunnable, 700L)
    }

    private fun computeVisualAlpha(): Float {
        val isRecording = CaptureRuntimeState.state.value.isRecording
        val maxAllowed = getSystemMaxObscuringOpacity()

        return when {
            isCapturingScreenshot -> 0f
            isDragging -> CaptureMath.clampObscuringAlpha(0.80f, maxAllowed)
            // Keep a clear, unmistakable red recording indicator visible while recording
            isRecording -> CaptureMath.clampObscuringAlpha(0.75f, maxAllowed)
            // Enforce Android 12–16 Untrusted Touch cap even for user-selected idle opacity
            else -> CaptureMath.clampObscuringAlpha(currentSettings.idleOpacity, maxAllowed)
        }
    }

    /**
     * Keeps WindowManager.LayoutParams.alpha strictly <= systemMaxObscuringOpacity so Android 12–16
     * never rejects touches under Untrusted Touch rules, while keeping a >= 0.01f floor so OEMs still
     * deliver taps to the hit area when idleOpacity == 0%.
     */
    private fun applyWindowAlpha(visualAlpha: Float) {
        if (!isOverlayAttached) return
        val maxAllowed = getSystemMaxObscuringOpacity()
        val safeWindowAlpha = CaptureMath.clampObscuringAlpha(maxOf(visualAlpha, 0.01f), maxAllowed)
        if (abs(triggerParams.alpha - safeWindowAlpha) > 0.005f) {
            triggerParams.alpha = safeWindowAlpha
            runSafely { windowManager.updateViewLayout(triggerContainer, triggerParams) }
        }
    }

    private fun applyVisualAppearance() {
        if (!isOverlayAttached) return
        val isRecording = CaptureRuntimeState.state.value.isRecording
        if (isRecording != isRecordingStyleApplied) {
            isRecordingStyleApplied = isRecording
            triggerDot.background = buildTriggerDrawable(recording = isRecording)
        }
        applyVisualOpacity()
    }

    private fun applyVisualOpacity() {
        if (!isOverlayAttached) return
        triggerDot.animate().cancel()
        val alpha = computeVisualAlpha()
        applyWindowAlpha(alpha)
        triggerDot.alpha = alpha
    }

    private fun reclampAndSnapPosition() {
        val bounds = DisplayCompat.getDisplayBounds(this)
        triggerParams.x = computeSnappedX(currentSettings.snapEdge, bounds.width(), triggerParams.width)
        val rawY = (bounds.height() * currentSettings.triggerYFraction).roundToInt()
        triggerParams.y = clampY(rawY, bounds.height(), triggerParams.height)
        runSafely { windowManager.updateViewLayout(triggerContainer, triggerParams) }
    }

    private fun computeSnappedX(edge: EdgeSide, boundsWidth: Int, viewWidth: Int): Int {
        val edgeMargin = dpToPx(4)
        return if (edge == EdgeSide.LEFT) {
            edgeMargin
        } else {
            (boundsWidth - viewWidth - edgeMargin).coerceAtLeast(edgeMargin)
        }
    }

    private fun clampY(rawY: Int, boundsHeight: Int, viewHeight: Int): Int {
        val topSafe = dpToPx(36)
        val bottomSafe = dpToPx(48)
        val minY = topSafe.coerceAtMost((boundsHeight - viewHeight).coerceAtLeast(0))
        val maxY = (boundsHeight - viewHeight - bottomSafe).coerceAtLeast(minY)
        return rawY.coerceIn(minY, maxY)
    }

    private fun handleSingleTapScreenshot() {
        if (isCapturingScreenshot) return

        // Never request MediaProjection screen-recording consent for a single-tap screenshot.
        if (!GhostAccessibilityService.isConnected) {
            val enabledInSettings = PermissionHelper.isAccessibilityServiceEnabledInSettings(this)
            val msg = if (enabledInSettings) {
                "Instant Screenshot service paused by Android. Toggle it off & on in Accessibility Settings."
            } else {
                "Enable GhostCapture Instant Screenshot in Accessibility Settings for 1-tap screenshots."
            }
            CaptureRuntimeState.postStatus(msg)
            showToast(msg)
            postEnableAccessibilityNotification(enabledInSettings)
            return
        }

        isCapturingScreenshot = true
        mainHandler.removeCallbacks(locateFadeRunnable)
        isLocatePulsing = false

        // Hide overlay for 2 animation frames so it never appears in the screenshot
        triggerContainer.visibility = View.INVISIBLE
        mainHandler.removeCallbacks(screenshotWatchdogRunnable)
        mainHandler.postDelayed(screenshotWatchdogRunnable, 3000L)

        triggerContainer.postOnAnimation {
            triggerContainer.postOnAnimation {
                val handledByA11y = GhostAccessibilityService.requestScreenshot { success, message ->
                    mainHandler.post {
                        restoreAfterScreenshot(success, message)
                    }
                }
                if (!handledByA11y) {
                    restoreAfterScreenshot(
                        false,
                        "Instant Screenshot service disconnected. Re-enable in Accessibility Settings."
                    )
                }
            }
        }
    }

    private fun restoreAfterScreenshot(success: Boolean, message: String) {
        mainHandler.removeCallbacks(screenshotWatchdogRunnable)
        isCapturingScreenshot = false
        if (isOverlayAttached && !CaptureRuntimeState.state.value.isConsentDialogActive) {
            triggerContainer.visibility = View.VISIBLE
            applyVisualAppearance()
        }
        if (success && currentSettings.hapticFeedback) {
            HapticsHelper.singlePulse(applicationContext)
        }
        CaptureRuntimeState.postStatus(message)
        showToast(message)
    }

    private fun handleDoubleTapRecordToggle() {
        val isRecording = CaptureRuntimeState.state.value.isRecording
        if (isRecording) {
            RecordingService.requestStop(applicationContext)
        } else {
            if (currentSettings.hapticFeedback) {
                HapticsHelper.doublePulse(applicationContext)
            }
            mainHandler.removeCallbacks(recordingLaunchWatchdogRunnable)
            val launched = ProjectionConsentActivity.launchForRecording(applicationContext)
            if (launched) {
                // If an OEM blocks background activity launch silently, surface a 1-tap notification fallback
                mainHandler.postDelayed(recordingLaunchWatchdogRunnable, 1200L)
            } else {
                postStartRecordingFallbackNotification()
                showToast("Tap the GhostCapture notification to start recording.")
            }
        }
    }

    private fun postEnableAccessibilityNotification(alreadyEnabledInSettings: Boolean) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val settingsIntent = PendingIntent.getActivity(
            this,
            31,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = if (alreadyEnabledInSettings) {
            "Reconnect Instant Screenshot Service"
        } else {
            "Enable Instant Screenshots"
        }
        val text = if (alreadyEnabledInSettings) {
            "Tap to open Accessibility Settings and toggle GhostCapture off and on."
        } else {
            "Tap to enable GhostCapture Instant Screenshot (zero screen-sharing popups)."
        }
        val notif = NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(settingsIntent)
            .build()
        nm.notify(ALERT_A11Y_NOTIFICATION_ID, notif)
    }

    private fun postStartRecordingFallbackNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val recordPendingIntent = PendingIntent.getActivity(
            this,
            32,
            ProjectionConsentActivity.createRecordingIntent(applicationContext),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("Start Screen Recording")
            .setContentText("Tap to confirm Android's screen recording prompt.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(recordPendingIntent)
            .build()
        nm.notify(ALERT_RECORD_NOTIFICATION_ID, notif)
    }

    private fun checkAndPreloadUpdateInBackground() {
        serviceScope.launch(Dispatchers.IO) {
            AppUpdater.checkForUpdate().onSuccess { info ->
                if (!info.isNewerThanCurrent) return@onSuccess
                AppUpdater.downloadApk(
                    context = applicationContext,
                    apkUrl = info.apkUrl,
                    versionName = info.versionName,
                    onProgress = {}
                ).onSuccess {
                    postUpdateReadyNotification(info.versionName)
                }
            }
        }
    }

    private fun postUpdateReadyNotification(versionName: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val openPendingIntent = PendingIntent.getActivity(
            this,
            33,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, GhostCaptureApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_ghost_notif)
            .setContentTitle("GhostCapture v$versionName Ready")
            .setContentText("Update pre-downloaded in background — tap to install now.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .build()
        nm.notify(ALERT_UPDATE_NOTIFICATION_ID, notif)
    }

    private fun showToast(message: String) {
        mainHandler.post {
            runSafely {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun beginDragMode(rawX: Float, rawY: Float) {
        mainHandler.removeCallbacks(locateFadeRunnable)
        isLocatePulsing = false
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
        val bounds = DisplayCompat.getDisplayBounds(this)
        val newX = (dragStartWinX + (rawX - dragStartRawX).roundToInt())
            .coerceIn(0, (bounds.width() - triggerParams.width).coerceAtLeast(0))
        val newY = (dragStartWinY + (rawY - dragStartRawY).roundToInt())
            .coerceIn(0, (bounds.height() - triggerParams.height).coerceAtLeast(0))

        triggerParams.x = newX
        triggerParams.y = newY
        runSafely { windowManager.updateViewLayout(triggerContainer, triggerParams) }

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
            stopOverlayAndSelf(userExplicit = true)
            return
        }

        // Snap cleanly to nearest left or right edge and clamp Y away from system bars
        val bounds = DisplayCompat.getDisplayBounds(this)
        val centerX = triggerParams.x + triggerParams.width / 2
        val snapEdge = if (centerX < bounds.width() / 2) EdgeSide.LEFT else EdgeSide.RIGHT
        triggerParams.x = computeSnappedX(snapEdge, bounds.width(), triggerParams.width)
        triggerParams.y = clampY(triggerParams.y, bounds.height(), triggerParams.height)
        runSafely { windowManager.updateViewLayout(triggerContainer, triggerParams) }

        val yFraction = (triggerParams.y.toFloat() / bounds.height().coerceAtLeast(1))
            .coerceIn(0.05f, 0.90f)
        val app = application as GhostCaptureApp
        serviceScope.launch {
            app.settingsRepository.setTriggerPosition(snapEdge, yFraction)
        }
        applyVisualAppearance()
    }

    private fun showDismissZone() {
        if (dismissZoneView != null) return
        val sizePx = dpToPx(64)
        val maxAllowed = getSystemMaxObscuringOpacity()

        val zone = FrameLayout(this).apply {
            background = buildDismissDrawable(highlighted = false)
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
            // Strict Android 12–16 Untrusted Touch compliance: set obscuring opacity on WindowManager.LayoutParams
            alpha = CaptureMath.clampObscuringAlpha(0.78f, maxAllowed)
        }

        dismissZoneView = zone
        dismissZoneParams = params
        runSafely { windowManager.addView(zone, params) }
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
            runSafely { windowManager.removeView(view) }
        }
        dismissZoneView = null
        dismissZoneParams = null
    }

    private fun buildTriggerDrawable(recording: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (recording) {
                setColor(Color.parseColor("#EF4444"))
                setStroke(dpToPx(3), Color.WHITE)
            } else {
                setColor(Color.parseColor("#3B82F6"))
                setStroke(dpToPx(2), Color.parseColor("#FAFAFA"))
            }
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

    private fun requestQuickSettingsTileSync() {
        runSafely {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, GhostTileService::class.java)
            )
        }
    }

    private fun persistOverlayDesiredState(active: Boolean) {
        val app = application as? GhostCaptureApp ?: return
        serviceScope.launch {
            runSafely { app.settingsRepository.setOverlayDesiredActive(active) }
        }
    }

    private fun buildRestartPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(applicationContext, InternalOverlayRestartReceiver::class.java).apply {
            action = OverlayRestartReceiver.ACTION_RESTART_OVERLAY
        }
        return PendingIntent.getBroadcast(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun scheduleOverlayRestart(delayMs: Long, requestCode: Int = RESTART_REQUEST_CODE) {
        runSafely {
            val am = getSystemService(AlarmManager::class.java) ?: return@runSafely
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAt,
                buildRestartPendingIntent(requestCode)
            )
        }
    }

    private fun cancelScheduledRestart() {
        runSafely {
            val am = getSystemService(AlarmManager::class.java) ?: return@runSafely
            am.cancel(buildRestartPendingIntent(RESTART_REQUEST_CODE))
            am.cancel(buildRestartPendingIntent(RESTART_BACKUP_REQUEST_CODE))
        }
    }

    private fun stopOverlayAndSelf(userExplicit: Boolean = false) {
        if (userExplicit) {
            isUserExplicitStop = true
            cancelScheduledRestart()
            persistOverlayDesiredState(false)
        }
        mainHandler.removeCallbacks(locateFadeRunnable)
        mainHandler.removeCallbacks(screenshotWatchdogRunnable)
        mainHandler.removeCallbacks(recordingLaunchWatchdogRunnable)
        isLocatePulsing = false
        isCapturingScreenshot = false
        hideDismissZone()
        if (isOverlayAttached) {
            runSafely { windowManager.removeView(triggerContainer) }
            isOverlayAttached = false
        }
        CaptureRuntimeState.setOverlayActive(false)
        requestQuickSettingsTileSync()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val shouldAutoRestart = !isUserExplicitStop &&
            currentSettings.keepAlwaysOn &&
            Settings.canDrawOverlays(this)
        mainHandler.removeCallbacks(locateFadeRunnable)
        mainHandler.removeCallbacks(screenshotWatchdogRunnable)
        mainHandler.removeCallbacks(recordingLaunchWatchdogRunnable)
        isLocatePulsing = false
        isCapturingScreenshot = false
        hideDismissZone()
        if (isOverlayAttached) {
            runSafely { windowManager.removeView(triggerContainer) }
            isOverlayAttached = false
        }
        CaptureRuntimeState.setOverlayActive(false)
        requestQuickSettingsTileSync()
        if (shouldAutoRestart) {
            scheduleOverlayRestart(delayMs = 600L, requestCode = RESTART_REQUEST_CODE)
            scheduleOverlayRestart(delayMs = 2500L, requestCode = RESTART_BACKUP_REQUEST_CODE)
        }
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
        private const val MIN_TOUCH_TARGET_DP = 48
        const val NOTIFICATION_ID = 2001
        private const val RESTART_REQUEST_CODE = 2050
        private const val RESTART_BACKUP_REQUEST_CODE = 2051
        private const val ALERT_A11Y_NOTIFICATION_ID = 2101
        private const val ALERT_RECORD_NOTIFICATION_ID = 2102
        private const val ALERT_UPDATE_NOTIFICATION_ID = 2103
        const val ACTION_START = "com.ghostcapture.overlay.START"
        const val ACTION_STOP = "com.ghostcapture.overlay.STOP"
        const val ACTION_LOCATE = "com.ghostcapture.overlay.LOCATE"

        fun start(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun locate(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_LOCATE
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
