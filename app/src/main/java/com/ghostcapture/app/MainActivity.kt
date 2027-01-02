package com.ghostcapture.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ghostcapture.app.capture.ProjectionConsentActivity
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.data.ThemeMode
import com.ghostcapture.app.overlay.OverlayService
import com.ghostcapture.app.service.GhostAccessibilityService
import com.ghostcapture.app.service.RecordingService
import com.ghostcapture.app.ui.components.AccessibilityDisclosureDialog
import com.ghostcapture.app.ui.screens.GalleryScreen
import com.ghostcapture.app.ui.screens.HomeScreen
import com.ghostcapture.app.ui.screens.PermissionSummary
import com.ghostcapture.app.ui.screens.SettingsScreen
import com.ghostcapture.app.ui.theme.GhostCaptureTheme
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostSpacing
import com.ghostcapture.app.ui.theme.GhostTheme
import com.ghostcapture.app.update.AppUpdater
import com.ghostcapture.app.util.PermissionHelper
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Capture", Icons.Filled.Home, Icons.Outlined.Home),
    GALLERY("Gallery", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
    SETTINGS("Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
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

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            GhostCaptureTheme(darkTheme = darkTheme) {
                GhostCaptureRoot(
                    permissionRefreshTick = permissionRefreshTick,
                    readPermissions = { readPermissionSummary() },
                    onMinimizeForScreenshot = { moveTaskToBack(true) },
                    onOpenOverlaySettings = ::openOverlaySettings,
                    onRequestNotifications = ::requestNotificationPermission,
                    onRequestAudio = ::requestAudioPermission,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onRequestBatteryUnrestricted = ::requestUnrestrictedBattery,
                    vm = vm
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
            "package:$packageName".toUri()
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
            "package:$packageName".toUri()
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
    permissionRefreshTick: Int,
    readPermissions: () -> PermissionSummary,
    onMinimizeForScreenshot: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAudio: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    vm: MainViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = GhostTheme.colors
    val useNavigationRail = LocalConfiguration.current.screenWidthDp >= 600

    val runtime by CaptureRuntimeState.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()

    var currentTabName by rememberSaveable { mutableStateOf(MainTab.HOME.name) }
    val currentTab = MainTab.entries.firstOrNull { it.name == currentTabName } ?: MainTab.HOME
    var showA11yDisclosure by rememberSaveable { mutableStateOf(false) }

    val permissions = remember(permissionRefreshTick, runtime.isAccessibilityConnected) {
        readPermissions()
    }

    LaunchedEffect(permissionRefreshTick) {
        vm.resumePendingInstallIfPermitted(context)
    }

    LaunchedEffect(settings.keepAlwaysOn, settings.overlayDesiredActive, permissions.canDrawOverlays) {
        if (settings.keepAlwaysOn &&
            settings.overlayDesiredActive &&
            permissions.canDrawOverlays &&
            !runtime.isOverlayActive
        ) {
            runSafely { OverlayService.start(context.applicationContext) }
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
        containerColor = colors.bgCanvas,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (currentTab) {
                                MainTab.HOME -> "GhostCapture"
                                MainTab.GALLERY -> "Gallery"
                                MainTab.SETTINGS -> "Settings"
                            }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.bgCanvas,
                        titleContentColor = colors.textPrimary
                    )
                )
                HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useNavigationRail) {
                Column {
                    HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
                    NavigationBar(
                        containerColor = colors.surfaceDefault,
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTabName = tab.name },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.textPrimary,
                                    selectedTextColor = colors.textPrimary,
                                    indicatorColor = colors.surfaceElevated,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = colors.surfaceDefault,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(Modifier.weight(1f))
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTabName = tab.name },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = colors.textPrimary,
                                selectedTextColor = colors.textPrimary,
                                indicatorColor = colors.surfaceElevated,
                                unselectedIconColor = colors.textMuted,
                                unselectedTextColor = colors.textMuted
                            )
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
                VerticalDivider(color = colors.borderSubtle, thickness = 1.dp)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                val contentModifier = if (currentTab == MainTab.GALLERY) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                }

                Box(modifier = contentModifier) {
                    when (currentTab) {
                        MainTab.HOME -> HomeScreen(
                            runtime = runtime,
                            settings = settings,
                            permissions = permissions,
                            updateInfo = updateState.updateInfo,
                            downloadProgress = updateState.downloadProgress,
                            downloadError = updateState.downloadError,
                            onInstallUpdate = { info -> vm.installOrDownloadUpdate(context, info) },
                            onToggleOverlay = { enable -> vm.toggleOverlay(context, enable, onOpenOverlaySettings) },
                            onQuickScreenshot = {
                                if (!GhostAccessibilityService.isConnected) {
                                    CaptureRuntimeState.postStatus(
                                        "Enable Instant Screenshot in Accessibility Settings for 1-tap screenshots."
                                    )
                                    handleOpenAccessibilitySetup()
                                } else {
                                    onMinimizeForScreenshot()
                                    scope.launch {
                                        delay(450L)
                                        val handled = GhostAccessibilityService.requestScreenshot { _, msg ->
                                            CaptureRuntimeState.postStatus(msg)
                                        }
                                        if (!handled) {
                                            CaptureRuntimeState.postStatus(
                                                "Instant Screenshot service disconnected. Re-enable in Accessibility Settings."
                                            )
                                        }
                                    }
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
                            updateInfo = updateState.updateInfo,
                            isCheckingUpdate = updateState.isCheckingUpdate,
                            downloadProgress = updateState.downloadProgress,
                            downloadError = updateState.downloadError,
                            onCheckForUpdate = { vm.checkForUpdateManually() },
                            onInstallUpdate = { info -> vm.installOrDownloadUpdate(context, info) },
                            onThemeModeChange = vm::setThemeMode,
                            onIdleOpacityChange = vm::setIdleOpacity,
                            onTriggerSizeChange = vm::setTriggerSizeDp,
                            onSnapEdgeChange = vm::setSnapEdge,
                            onKeepAlwaysOnChange = vm::setKeepAlwaysOn,
                            onLocateTrigger = {
                                if (PermissionHelper.canDrawOverlays(context)) {
                                    OverlayService.locate(context)
                                    CaptureRuntimeState.postStatus("Flashing Ghost Trigger on screen.")
                                } else {
                                    onOpenOverlaySettings()
                                }
                            },
                            onHapticsChange = vm::setHapticFeedback,
                            onResolutionChange = vm::setRecordingResolution,
                            onFpsChange = vm::setRecordingFps,
                            onBitrateChange = vm::setVideoBitrateMbps,
                            onInternalAudioChange = vm::setCaptureInternalAudio,
                            onShakeToStopChange = vm::setShakeToStop,
                            onShakeThresholdChange = vm::setShakeThresholdG
                        )
                    }
                }
            }
        }
    }

    val availableUpdate = updateState.updateInfo?.takeIf {
        it.isNewerThanCurrent && !updateState.dialogDismissed
    }
    if (availableUpdate != null) {
        val cachedApk = updateState.readyApk?.takeIf { it.exists() }
            ?: AppUpdater.getCachedApk(context, availableUpdate.versionName)
        val progress = updateState.downloadProgress
        AlertDialog(
            onDismissRequest = vm::dismissUpdateDialog,
            containerColor = colors.surfaceDefault,
            title = {
                Text(
                    text = "Update Available: v${availableUpdate.versionName}",
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md)) {
                    if (availableUpdate.releaseNotes.isNotBlank()) {
                        Text(availableUpdate.releaseNotes, color = colors.textSecondary)
                    }
                    when {
                        progress != null && progress < 0f -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Downloading update…", color = colors.textPrimary)
                        }
                        progress != null -> {
                            val p = progress.coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { p },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Downloading update… ${(p * 100).roundToInt()}%", color = colors.textPrimary)
                        }
                        cachedApk != null -> {
                            Text(
                                "Update downloaded. Tap Install Now to apply v${availableUpdate.versionName}.",
                                color = colors.textPrimary
                            )
                        }
                        updateState.downloadError != null -> {
                            Text(
                                "Download paused (${updateState.downloadError}). Tap Retry or dismiss to continue.",
                                color = colors.textPrimary
                            )
                        }
                        else -> {
                            Text("Ready to download v${availableUpdate.versionName}.", color = colors.textPrimary)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = vm::dismissUpdateDialog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Later")
                }
            },
            confirmButton = {
                Button(
                    enabled = progress == null,
                    shape = RoundedCornerShape(GhostRadii.Control),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { vm.installOrDownloadUpdate(context, availableUpdate) }
                ) {
                    Text(
                        when {
                            progress != null -> "Downloading…"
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
                vm.setAccessibilityDisclosureAccepted(true)
                onOpenAccessibilitySettings()
            },
            onDecline = {
                showA11yDisclosure = false
                vm.setAccessibilityDisclosureAccepted(false)
                CaptureRuntimeState.postStatus("Accessibility permission is required for 1-tap screenshots without screen-sharing popups.")
            }
        )
    }
}
