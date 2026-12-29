package com.ghostcapture.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ghostcapture.app.capture.ProjectionConsentActivity
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.overlay.OverlayService
import com.ghostcapture.app.service.GhostAccessibilityService
import com.ghostcapture.app.service.RecordingService
import com.ghostcapture.app.ui.components.AccessibilityDisclosureDialog
import com.ghostcapture.app.ui.screens.GalleryScreen
import com.ghostcapture.app.ui.screens.HomeScreen
import com.ghostcapture.app.ui.screens.PermissionSummary
import com.ghostcapture.app.ui.screens.SettingsScreen
import com.ghostcapture.app.ui.theme.GhostCaptureTheme
import com.ghostcapture.app.update.AppUpdater
import com.ghostcapture.app.update.UpdateInfo
import com.ghostcapture.app.util.PermissionHelper
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.launch

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Control", Icons.Outlined.Home),
    GALLERY("Gallery", Icons.Outlined.PhotoLibrary),
    SETTINGS("Settings", Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {

    private var permissionRefreshTick by mutableIntStateOf(0)

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionRefreshTick++
    }

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionRefreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAutoStartOverlayIntent(intent)

        val settingsRepo = (application as GhostCaptureApp).settingsRepository

        setContent {
            GhostCaptureTheme {
                GhostCaptureRoot(
                    settingsRepo = settingsRepo,
                    permissionRefreshTick = permissionRefreshTick,
                    readPermissions = { readPermissionSummary() },
                    onOpenOverlaySettings = ::openOverlaySettings,
                    onRequestNotifications = ::requestNotificationPermission,
                    onRequestAudio = ::requestAudioPermission,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onRequestBatteryUnrestricted = ::requestUnrestrictedBattery
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoStartOverlayIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshTick++
    }

    private fun handleAutoStartOverlayIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_AUTO_START_OVERLAY, false) == true) {
            if (PermissionHelper.canDrawOverlays(this)) {
                OverlayService.start(applicationContext)
            }
            intent.removeExtra(EXTRA_AUTO_START_OVERLAY)
        }
    }

    private fun readPermissionSummary(): PermissionSummary {
        return PermissionSummary(
            canDrawOverlays = PermissionHelper.canDrawOverlays(this),
            hasNotifications = PermissionHelper.hasNotificationsPermission(this),
            hasRecordAudio = PermissionHelper.hasRecordAudioPermission(this),
            isAccessibilityConnected = PermissionHelper.isAccessibilityServiceConnected(),
            isAccessibilityEnabledInSettings = PermissionHelper.isAccessibilityServiceEnabledInSettings(this),
            isIgnoringBatteryOptimizations = PermissionHelper.isIgnoringBatteryOptimizations(this)
        )
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runSafely { startActivity(intent) }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!PermissionHelper.hasNotificationsPermission(this)) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun requestAudioPermission() {
        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun openAccessibilitySettings() {
        runSafely { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    @SuppressLint("BatteryLife")
    private fun requestUnrestrictedBattery() {
        if (PermissionHelper.isIgnoringBatteryOptimizations(this)) return
        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )
        runCatching {
            startActivity(directIntent)
        }.onFailure {
            runSafely {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    companion object {
        const val EXTRA_AUTO_START_OVERLAY = "extra_auto_start_overlay"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GhostCaptureRoot(
    settingsRepo: com.ghostcapture.app.data.SettingsRepository,
    permissionRefreshTick: Int,
    readPermissions: () -> PermissionSummary,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAudio: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val runtime by CaptureRuntimeState.state.collectAsStateWithLifecycle()
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = GhostSettings())

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var showA11yDisclosure by remember { mutableStateOf(false) }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var updateDownloadError by remember { mutableStateOf<String?>(null) }
    var readyUpdateApk by remember { mutableStateOf<java.io.File?>(null) }
    var pendingInstallFile by remember { mutableStateOf<java.io.File?>(null) }

    val permissions = remember(permissionRefreshTick, runtime.isAccessibilityConnected) {
        readPermissions()
    }

    // Auto-resume APK install immediately after the user grants "Install unknown apps"
    LaunchedEffect(permissionRefreshTick) {
        val apkFile = pendingInstallFile
        if (apkFile != null && apkFile.exists() && context.packageManager.canRequestPackageInstalls()) {
            pendingInstallFile = null
            runSafely { AppUpdater.installApk(context, apkFile) }
        }
    }

    // Auto-restore Always-On overlay on app launch if user left it active
    LaunchedEffect(settings.keepAlwaysOn, settings.overlayDesiredActive, permissions.canDrawOverlays) {
        if (settings.keepAlwaysOn &&
            settings.overlayDesiredActive &&
            permissions.canDrawOverlays &&
            !runtime.isOverlayActive
        ) {
            runSafely { OverlayService.start(context.applicationContext) }
        }
    }

    val launchApkInstall: (java.io.File) -> Unit = { apkFile ->
        val started = AppUpdater.installApk(context, apkFile)
        if (!started) {
            pendingInstallFile = apkFile
            CaptureRuntimeState.postStatus("Allow \"Install unknown apps\" — install will resume automatically when you return.")
        }
    }

    val handleInstallUpdate: (UpdateInfo) -> Unit = { info ->
        val cached = readyUpdateApk?.takeIf { it.exists() } ?: AppUpdater.getCachedApk(context, info.versionName)
        if (cached != null) {
            readyUpdateApk = cached
            updateDownloadError = null
            launchApkInstall(cached)
        } else if (downloadProgress == null) {
            scope.launch {
                updateDownloadError = null
                downloadProgress = 0f
                AppUpdater.downloadApk(
                    context = context,
                    apkUrl = info.apkUrl,
                    versionName = info.versionName,
                    onProgress = { p -> downloadProgress = p }
                ).onSuccess { apkFile ->
                    downloadProgress = null
                    readyUpdateApk = apkFile
                    launchApkInstall(apkFile)
                }.onFailure { err ->
                    downloadProgress = null
                    updateDownloadError = err.message ?: "Download failed"
                    CaptureRuntimeState.postStatus("Update download failed: ${err.message ?: "error"}")
                }
            }
        }
    }

    // Forced automatic in-app update: checks on launch, auto-downloads (reusing cache), and auto-launches installer
    LaunchedEffect(Unit) {
        AppUpdater.checkForUpdate().onSuccess { info ->
            updateInfo = info
            if (info.isNewerThanCurrent) {
                val cached = AppUpdater.getCachedApk(context, info.versionName)
                if (cached != null) {
                    readyUpdateApk = cached
                    launchApkInstall(cached)
                } else {
                    updateDownloadError = null
                    downloadProgress = 0f
                    AppUpdater.downloadApk(
                        context = context,
                        apkUrl = info.apkUrl,
                        versionName = info.versionName,
                        onProgress = { p -> downloadProgress = p }
                    ).onSuccess { apkFile ->
                        downloadProgress = null
                        readyUpdateApk = apkFile
                        launchApkInstall(apkFile)
                    }.onFailure { err ->
                        downloadProgress = null
                        updateDownloadError = err.message ?: "Download failed"
                    }
                }
            }
        }
    }

    LaunchedEffect(runtime.lastStatusMessage) {
        val msg = runtime.lastStatusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            CaptureRuntimeState.clearStatus()
        }
    }

    val handleOpenAccessibilitySetup: () -> Unit = {
        if (settings.accessibilityDisclosureAccepted) {
            onOpenAccessibilitySettings()
        } else {
            showA11yDisclosure = true
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (currentTab) {
                            MainTab.HOME -> "GhostCapture"
                            MainTab.GALLERY -> "Captures"
                            MainTab.SETTINGS -> "Settings"
                        }
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors()
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.HOME -> HomeScreen(
                    runtime = runtime,
                    settings = settings,
                    permissions = permissions,
                    updateInfo = updateInfo,
                    downloadProgress = downloadProgress,
                    onInstallUpdate = handleInstallUpdate,
                    onToggleOverlay = { enable ->
                        if (enable) {
                            if (PermissionHelper.canDrawOverlays(context)) {
                                scope.launch { settingsRepo.setOverlayDesiredActive(true) }
                                OverlayService.start(context)
                            } else {
                                onOpenOverlaySettings()
                            }
                        } else {
                            scope.launch { settingsRepo.setOverlayDesiredActive(false) }
                            OverlayService.stop(context)
                        }
                    },
                    onQuickScreenshot = {
                        // Never request MediaProjection screen-recording consent for a screenshot
                        val handled = GhostAccessibilityService.requestScreenshot { _, msg ->
                            CaptureRuntimeState.postStatus(msg)
                        }
                        if (!handled) {
                            CaptureRuntimeState.postStatus(
                                "Enable Instant Screenshot in Accessibility Settings for 1-tap screenshots."
                            )
                            handleOpenAccessibilitySetup()
                        }
                    },
                    onToggleRecording = {
                        if (runtime.isRecording) {
                            RecordingService.requestStop(context)
                        } else {
                            ProjectionConsentActivity.launchForRecording(context)
                        }
                    },
                    onRequestOverlayPermission = onOpenOverlaySettings,
                    onRequestNotificationsPermission = onRequestNotifications,
                    onRequestAudioPermission = onRequestAudio,
                    onRequestAccessibility = handleOpenAccessibilitySetup,
                    onRequestBatteryUnrestricted = onRequestBatteryUnrestricted
                )

                MainTab.GALLERY -> GalleryScreen(
                    mediaChangeCounter = runtime.mediaChangeCounter,
                    onStatusMessage = { msg -> CaptureRuntimeState.postStatus(msg) }
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    isOverlayActive = runtime.isOverlayActive,
                    updateInfo = updateInfo,
                    isCheckingUpdate = isCheckingUpdate,
                    downloadProgress = downloadProgress,
                    onCheckForUpdate = {
                        scope.launch {
                            isCheckingUpdate = true
                            AppUpdater.checkForUpdate()
                                .onSuccess { info ->
                                    updateInfo = info
                                    val msg = if (info.isNewerThanCurrent) {
                                        "Update v${info.versionName} is available!"
                                    } else {
                                        "You are on the latest version (v${BuildConfig.VERSION_NAME})."
                                    }
                                    CaptureRuntimeState.postStatus(msg)
                                }
                                .onFailure { err ->
                                    CaptureRuntimeState.postStatus("Update check failed: ${err.message ?: "offline"}")
                                }
                            isCheckingUpdate = false
                        }
                    },
                    onInstallUpdate = handleInstallUpdate,
                    onIdleOpacityChange = { v -> scope.launch { settingsRepo.setIdleOpacity(v) } },
                    onTriggerSizeChange = { dp -> scope.launch { settingsRepo.setTriggerSizeDp(dp) } },
                    onSnapEdgeChange = { edge -> scope.launch { settingsRepo.setSnapEdge(edge) } },
                    onKeepAlwaysOnChange = { enabled -> scope.launch { settingsRepo.setKeepAlwaysOn(enabled) } },
                    onLocateTrigger = {
                        if (PermissionHelper.canDrawOverlays(context)) {
                            OverlayService.locate(context)
                            CaptureRuntimeState.postStatus("Flashing Ghost Trigger on screen.")
                        } else {
                            onOpenOverlaySettings()
                        }
                    },
                    onHapticsChange = { enabled -> scope.launch { settingsRepo.setHapticFeedback(enabled) } },
                    onResolutionChange = { res -> scope.launch { settingsRepo.setRecordingResolution(res) } },
                    onFpsChange = { fps -> scope.launch { settingsRepo.setRecordingFps(fps) } },
                    onBitrateChange = { mbps -> scope.launch { settingsRepo.setVideoBitrateMbps(mbps) } },
                    onInternalAudioChange = { enabled -> scope.launch { settingsRepo.setCaptureInternalAudio(enabled) } },
                    onShakeToStopChange = { enabled -> scope.launch { settingsRepo.setShakeToStop(enabled) } },
                    onShakeThresholdChange = { g -> scope.launch { settingsRepo.setShakeThresholdG(g) } }
                )
            }
        }
    }

    val forcedUpdate = updateInfo?.takeIf { it.isNewerThanCurrent }
    if (forcedUpdate != null) {
        val cachedApk = readyUpdateApk?.takeIf { it.exists() }
            ?: AppUpdater.getCachedApk(context, forcedUpdate.versionName)
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            title = { Text("Updating GhostCapture to v${forcedUpdate.versionName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (forcedUpdate.releaseNotes.isNotBlank()) {
                        Text(forcedUpdate.releaseNotes)
                    }
                    when {
                        downloadProgress != null -> {
                            LinearProgressIndicator(
                                progress = { (downloadProgress ?: 0f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Downloading update automatically… ${((downloadProgress ?: 0f) * 100).roundToInt()}%")
                        }
                        cachedApk != null -> {
                            Text("Update downloaded inside the app. Tap Install Now to apply v${forcedUpdate.versionName}.")
                        }
                        updateDownloadError != null -> {
                            Text("Download paused (${updateDownloadError}). Tap Retry to continue.")
                        }
                        else -> {
                            Text("Preparing update v${forcedUpdate.versionName}…")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = downloadProgress == null,
                    onClick = { handleInstallUpdate(forcedUpdate) }
                ) {
                    Text(
                        when {
                            downloadProgress != null -> "Downloading…"
                            cachedApk != null -> "Install Now"
                            else -> "Retry Update"
                        }
                    )
                }
            }
        )
    }

    if (showA11yDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                showA11yDisclosure = false
                scope.launch { settingsRepo.setAccessibilityDisclosureAccepted(true) }
                onOpenAccessibilitySettings()
            },
            onDecline = {
                showA11yDisclosure = false
                scope.launch { settingsRepo.setAccessibilityDisclosureAccepted(false) }
                CaptureRuntimeState.postStatus("Accessibility permission is required for 1-tap screenshots without screen-sharing popups.")
            }
        )
    }
}
