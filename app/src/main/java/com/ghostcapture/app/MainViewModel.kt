package com.ghostcapture.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ghostcapture.app.data.CaptureRuntimeState
import com.ghostcapture.app.data.EdgeSide
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.data.ThemeMode
import com.ghostcapture.app.overlay.OverlayService
import com.ghostcapture.app.update.AppUpdater
import com.ghostcapture.app.update.UpdateInfo
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    val updateInfo: UpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val downloadProgress: Float? = null,
    val downloadError: String? = null,
    val readyApk: File? = null,
    val pendingInstallApk: File? = null,
    val dialogDismissed: Boolean = false
)

/**
 * Shared application ViewModel isolating update orchestration and settings mutations
 * from Compose UI screens.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = (application as GhostCaptureApp).settingsRepository

    val settings: StateFlow<GhostSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GhostSettings()
    )

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    init {
        checkForUpdateOnLaunch()
    }

    private fun checkForUpdateOnLaunch() {
        viewModelScope.launch {
            AppUpdater.checkForUpdate().onSuccess { info ->
                _updateState.update { it.copy(updateInfo = info) }
                if (info.isNewerThanCurrent) {
                    val ctx = getApplication<Application>()
                    val cached = AppUpdater.getCachedApk(ctx, info.versionName)
                    if (cached != null) {
                        _updateState.update { it.copy(readyApk = cached) }
                    } else {
                        downloadUpdateInternal(ctx, info, autoInstall = false)
                    }
                }
            }
        }
    }

    fun checkForUpdateManually() {
        if (_updateState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _updateState.update { it.copy(isCheckingUpdate = true) }
            AppUpdater.checkForUpdate()
                .onSuccess { info ->
                    _updateState.update {
                        it.copy(
                            updateInfo = info,
                            isCheckingUpdate = false,
                            dialogDismissed = if (info.isNewerThanCurrent) false else it.dialogDismissed
                        )
                    }
                    val msg = if (info.isNewerThanCurrent) {
                        "Update v${info.versionName} is available!"
                    } else {
                        "You are on the latest version (v${BuildConfig.VERSION_NAME})."
                    }
                    CaptureRuntimeState.postStatus(msg)
                }
                .onFailure { err ->
                    _updateState.update { it.copy(isCheckingUpdate = false) }
                    CaptureRuntimeState.postStatus("Update check failed: ${AppUpdater.formatNetworkError(err)}")
                }
        }
    }

    fun dismissUpdateDialog() {
        _updateState.update { it.copy(dialogDismissed = true) }
    }

    fun installOrDownloadUpdate(context: Context, info: UpdateInfo) {
        val current = _updateState.value
        val cached = current.readyApk?.takeIf { it.exists() }
            ?: AppUpdater.getCachedApk(context, info.versionName)
        if (cached != null) {
            _updateState.update { it.copy(readyApk = cached, downloadError = null) }
            launchApkInstall(context, cached)
            return
        }
        if (current.downloadProgress == null) {
            viewModelScope.launch {
                downloadUpdateInternal(context, info, autoInstall = true)
            }
        }
    }

    fun resumePendingInstallIfPermitted(context: Context) {
        val apkFile = _updateState.value.pendingInstallApk ?: return
        if (apkFile.exists() && context.packageManager.canRequestPackageInstalls()) {
            _updateState.update { it.copy(pendingInstallApk = null) }
            runSafely { AppUpdater.installApk(context, apkFile) }
        }
    }

    private suspend fun downloadUpdateInternal(
        context: Context,
        info: UpdateInfo,
        autoInstall: Boolean
    ) {
        _updateState.update { it.copy(downloadError = null, downloadProgress = 0f) }
        AppUpdater.downloadApk(
            context = context,
            apkUrl = info.apkUrl,
            versionName = info.versionName,
            onProgress = { p -> _updateState.update { it.copy(downloadProgress = p) } }
        ).onSuccess { apkFile ->
            _updateState.update { it.copy(downloadProgress = null, readyApk = apkFile, downloadError = null) }
            if (autoInstall) {
                launchApkInstall(context, apkFile)
            }
        }.onFailure { err ->
            val msg = AppUpdater.formatNetworkError(err)
            _updateState.update { it.copy(downloadProgress = null, downloadError = msg) }
            if (autoInstall) {
                CaptureRuntimeState.postStatus("Update download failed: $msg")
            }
        }
    }

    private fun launchApkInstall(context: Context, apkFile: File) {
        val started = AppUpdater.installApk(context, apkFile)
        if (!started) {
            _updateState.update { it.copy(pendingInstallApk = apkFile) }
            CaptureRuntimeState.postStatus(
                "Allow \"Install unknown apps\" — install will resume automatically when you return."
            )
        }
    }

    fun setOverlayDesiredActive(active: Boolean) {
        viewModelScope.launch { settingsRepo.setOverlayDesiredActive(active) }
    }

    fun toggleOverlay(context: Context, enable: Boolean, onNeedPermission: () -> Unit) {
        if (enable) {
            if (com.ghostcapture.app.util.PermissionHelper.canDrawOverlays(context)) {
                setOverlayDesiredActive(true)
                OverlayService.start(context)
            } else {
                onNeedPermission()
            }
        } else {
            setOverlayDesiredActive(false)
            OverlayService.stop(context)
        }
    }

    fun setIdleOpacity(v: Float) = viewModelScope.launch { settingsRepo.setIdleOpacity(v) }
    fun setTriggerSizeDp(dp: Int) = viewModelScope.launch { settingsRepo.setTriggerSizeDp(dp) }
    fun setSnapEdge(edge: EdgeSide) = viewModelScope.launch { settingsRepo.setSnapEdge(edge) }
    fun setKeepAlwaysOn(enabled: Boolean) = viewModelScope.launch { settingsRepo.setKeepAlwaysOn(enabled) }
    fun setHapticFeedback(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHapticFeedback(enabled) }
    fun setRecordingResolution(res: RecordingResolution) = viewModelScope.launch { settingsRepo.setRecordingResolution(res) }
    fun setRecordingFps(fps: Int) = viewModelScope.launch { settingsRepo.setRecordingFps(fps) }
    fun setVideoBitrateMbps(mbps: Int) = viewModelScope.launch { settingsRepo.setVideoBitrateMbps(mbps) }
    fun setCaptureInternalAudio(enabled: Boolean) = viewModelScope.launch { settingsRepo.setCaptureInternalAudio(enabled) }
    fun setShakeToStop(enabled: Boolean) = viewModelScope.launch { settingsRepo.setShakeToStop(enabled) }
    fun setShakeThresholdG(g: Float) = viewModelScope.launch { settingsRepo.setShakeThresholdG(g) }
    fun setAccessibilityDisclosureAccepted(accepted: Boolean) =
        viewModelScope.launch { settingsRepo.setAccessibilityDisclosureAccepted(accepted) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
}
