# GhostCapture — Complete Architecture, Audit Log & AI Handoff Guide

> **Purpose of this README**: This document is the single source of truth for **GhostCapture** so any developer or AI assistant continuing work on this repository has the exact architecture, root-cause bug fixes, invariants, build/test commands, and release workflow needed to stay 100% consistent without re-introducing fixed bugs.

---

## 1. Project Identity & Current State

- **App Name**: GhostCapture
- **Package / Application ID**: `com.ghostcapture.app` (debug builds use `com.ghostcapture.app.debug`)
- **Current Version**: `v1.1.3` (`versionCode = 5`, `versionName = "1.1.3"`)
- **Repository**: `https://github.com/krrish-1-0/GhostCapture` (default branch: `main`)
- **Local Project Path**: `C:\Users\kapta\Downloads\Archives\GhostCapture`
- **Local Latest APK Copy**: `C:\Users\kapta\Downloads\GhostCapture-v1.1.3.apk`
- **Active GitHub Release**: `v1.1.3` (older releases are deleted when a new version is published so only the latest release appears)

### Toolchain & Dependencies (`gradle/libs.versions.toml`, `app/build.gradle.kts`)
- **SDK**: `compileSdk = 37` (`compileSdkMinor = 2`), `minSdk = 29` (Android 10), `targetSdk = 36` (Android 16)
- **AGP / Kotlin**: AGP `9.5.3`, Kotlin `2.5.0` (Compose compiler plugin)
- **Java**: `JavaVersion.VERSION_17`
- **UI**: Jetpack Compose BOM `2026.12.00`, Material 3 (`1.5.0`), Material Icons Extended, Navigation Compose `2.10.2`, Activity Compose `1.13.1`, Lifecycle `2.11.1`
- **Storage / Media**: DataStore Preferences `1.3.0`, Coroutines `1.11.0`, Coil 3 (`3.7.0`, `coil-compose` + `coil-video`), AndroidX Media3 (`1.11.2`, ExoPlayer + UI)
- **Packaging**: 16 KB page-size alignment compliant (`jniLibs.useLegacyPackaging = false`)
- **Tests**: JUnit 4 (`4.13.2`), AndroidX Test Ext (`1.2.1`), Espresso (`3.7.0`)

---

## 2. Core Product Behavior & Non-Negotiable Invariants

Any future change **must preserve** all of the following behaviors:

### A. Floating Ghost Trigger Overlay (`OverlayService`)
- Renders a lightweight native Android `View` (`FrameLayout` + circular `GradientDrawable`) via `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` with:
  - `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN` (so touches outside the dot pass normally to underlying apps while the dot itself remains interactive).
  - **NEVER add `FLAG_SECURE`** to the overlay or consent activity.
- **Always-in-Background 4-Layer Persistence** (survives closing `MainActivity` and Recents swipes on aggressive OEMs like Samsung OneUI, Xiaomi HyperOS/MIUI, Realme/Oppo ColorOS, Vivo):
  1. `android:stopWithTask="false"` on `OverlayService` and `RecordingService` in `AndroidManifest.xml`, plus `START_STICKY`.
  2. Persisted `overlayDesiredActive` boolean in `SettingsRepository` (set to `true` when started; set to `false` **only** when the user explicitly stops it via the Home toggle, Quick Settings tile, notification **Hide Trigger**, or dragging onto the bottom `×` dismiss zone).
  3. Dual staggered `AlarmManager.setAndAllowWhileIdle` wake-restarts (`600 ms` and `2500 ms`) scheduled in both `onTaskRemoved()` and unexpected `onDestroy()` targeting `OverlayRestartReceiver` (`ACTION_RESTART_OVERLAY`), plus a brief `runLocatePulse()` on `onTaskRemoved()`. Both alarms are cancelled cleanly in `onStartCommand()` and on explicit stop.
  4. `GhostAccessibilityService.onServiceConnected()` watchdog: if an OEM kills the process on Recents swipe and Android rebinds Accessibility, `onServiceConnected()` automatically restarts `OverlayService` when `keepAlwaysOn && overlayDesiredActive && Settings.canDrawOverlays(...)`.
- **Android 12+ Untrusted Touch Compliance**: All obscuring/dragging/recording alpha values are clamped via `CaptureMath.clampObscuringAlpha()` against `InputManager.maximumObscuringOpacityForTouch` (max `0.8f`).
- **Positioning**: Long-press + drag snaps to left/right edge, persists `snapEdge` and `triggerYFraction` in DataStore, restores saved position on startup, and re-clamps on screen rotation (`onConfigurationChanged`).

### B. One Tap = Instant Zero-Popup Screenshot
- Triggered on `GestureDetector.SimpleOnGestureListener.onSingleTapConfirmed` (never fires during a double tap).
- **Never requests `MediaProjection` ("Share your screen") permission.** Screenshots use `GhostAccessibilityService.takeScreenshot()` (API 30+) or `GLOBAL_ACTION_TAKE_SCREENSHOT` (API 29) exclusively.
- If Accessibility is off or paused by Android, shows a Toast + 1-tap notification to Accessibility Settings instead of popping up a screen-sharing prompt.
- Hides `triggerContainer` (`View.INVISIBLE`) for **2 animation frames** (`postOnAnimation` nested twice) before capturing so the floating button never appears in the screenshot, guarded by a **3-second watchdog** (`screenshotWatchdogRunnable`) so the button can never get stuck invisible.
- Saves PNGs to `Pictures/Screenshots` via `MediaRepository.saveScreenshotBitmap()` with `DATE_TAKEN`, `WIDTH`, `HEIGHT`, explicit `out.flush()`, and `IS_PENDING = 0` so images appear immediately and open cleanly in Gallery.
- **Never auto-opens a share sheet** after capturing a screenshot or video. Sharing is strictly manual from the **Gallery** tab.

### C. Two Taps = Screen Recording (Video + Internal Audio)
- Triggered on `GestureDetector.SimpleOnGestureListener.onDoubleTapEvent` on `MotionEvent.ACTION_UP` with a **600 ms debounce** (`lastDoubleTapElapsedMs`) so a double tap never triggers a screenshot on tap 1 and never launches duplicate consent prompts.
- Launches `ProjectionConsentActivity` (`launchMode="singleTop"`, `excludeFromRecents="true"`, `onNewIntent()` + `consentLaunched` guard).
- **Respects Android 14+ security**: Requests fresh single-use `MediaProjection` consent per recording session (pre-configured for Entire Screen). Never attempts to bypass, cache, or fake consent tokens.
- Includes a **1.2-second BAL fallback watchdog** (`recordingLaunchWatchdogRunnable`): if an OEM silently blocks background activity launch from the overlay, posts a high-priority 1-tap notification (`CHANNEL_ALERTS`) to open the consent prompt.
- While recording is active, the floating trigger switches to a **visible red recording indicator** (`#EF4444` with white stroke) so recording state is unmistakable and easy to stop (double-tap trigger, shake-to-stop, or notification **Stop** action).
- **Encoding & MP4 Integrity (`MediaProjectionRecorder.kt`, `RecordingService.kt`, `CaptureMath.kt`, `MediaRepository.kt`)**:
  - `RecordingService` runs `MediaProjectionRecorder.start()` on `Dispatchers.IO` (never blocks main thread).
  - Unifies Surface video (`CLOCK_MONOTONIC`) and `AudioRecord` timestamps onto a zero-based strictly monotonic timeline via `CaptureMath.rebaseMonotonicPtsUs()` to prevent A/V desync and muxer corruption.
  - Video/audio drain loops keep draining until `BUFFER_FLAG_END_OF_STREAM` (with bounded 2 s / 1.5 s safety deadlines after stop) so trailing frames and MP4 moov atoms flush cleanly.
  - Automatic hardware H.264 encoder fallback to `720p @ 30 fps / 6 Mbps` if the user's selected resolution/bitrate is rejected by the device codec.
  - `MediaRepository.finalizeRecording()` checks `statSize > 0`, writes `SIZE` and `DURATION` metadata, publishes to `Movies/Recordings`, and deletes empty/corrupt MediaStore rows instead of leaving unplayable files.

### D. Forced In-App Auto-Updater (`AppUpdater.kt`, `MainActivity.kt`, `OverlayService.kt`)
- Manifest path: `/raw/main/updates/version.json` on the GitHub repo (fetched with `?_t=<timestamp>` cache-buster, UTF-8 BOM stripped, explicit redirect loop handling HTTP `301/302/303/307/308`).
- **Cached APK Reuse**: `AppUpdater.getCachedApk()` checks `cacheDir/updates/GhostCapture-<versionName>.apk` (`>= 1 MB`) and reuses it directly — never re-downloads an already-fetched APK.
- **Atomic Download**: Downloads to `.apk.tmp`, verifies size, and renames to `.apk`.
- **Forced In-App Modal (`MainActivity.kt`)**: When `latest_version > BuildConfig.VERSION_CODE`, opens a non-dismissible `AlertDialog` (`dismissOnBackPress = false`, `dismissOnClickOutside = false`), automatically downloads the update with a live progress bar, and automatically launches Android's Package Installer via `FileProvider` (`res/xml/file_paths.xml` -> `<cache-path name="apk_updates" path="updates/" />`).
- **Auto-Resume After Permission**: If `"Install unknown apps"` is not yet granted, opens `ACTION_MANAGE_UNKNOWN_APP_SOURCES` and automatically resumes `installApk()` when returning to `MainActivity`.
- **Background Pre-Download (`OverlayService.kt`)**: Checks for updates on overlay startup on `Dispatchers.IO`, pre-downloads new APKs silently in the background, and posts a high-priority **"GhostCapture vX.Y.Z Ready"** notification.
- **Android OS Limitation**: Non-root sideloaded apps still require 1 final user tap on Android's system **Update / Install** button.

---

## 3. Complete File Map

### App Core & UI
- `app/src/main/AndroidManifest.xml` — Permissions, `MainActivity`, `ProjectionConsentActivity` (`singleTop`), `OverlayService` (`specialUse`, `stopWithTask="false"`), `RecordingService` (`mediaProjection`, `stopWithTask="false"`), `GhostAccessibilityService`, `GhostTileService`, `OverlayRestartReceiver`, and `FileProvider`.
- `app/src/main/java/com/ghostcapture/app/GhostCaptureApp.kt` — App singleton `SettingsRepository`, lazy singleton Coil `imageLoader` (with `VideoFrameDecoder.Factory()`), and notification channels (`CHANNEL_OVERLAY`, `CHANNEL_RECORDING`, `CHANNEL_ALERTS` at `IMPORTANCE_HIGH`).
- `app/src/main/java/com/ghostcapture/app/MainActivity.kt` — Root Compose scaffold (`Control`, `Gallery`, `Settings` tabs), permission launchers, remembered Accessibility disclosure flow, overlay auto-restore on launch, and forced in-app auto-updater dialog + auto-resume installer.
- `app/src/main/java/com/ghostcapture/app/ui/screens/HomeScreen.kt` — Hero Ghost Trigger toggle, quick screenshot/record buttons, `HomeUpdateBannerCard`, Zero-Popup Accessibility banner (distinguishing live connected vs. OS-paused vs. off), gesture guide, permissions checklist, and OS guardrails card.
- `app/src/main/java/com/ghostcapture/app/ui/screens/GalleryScreen.kt` — MediaStore gallery for `GhostCapture_*` screenshots and MP4 recordings using the app-wide singleton `imageLoader`, ExoPlayer video preview, delete, and manual-only Share (`runSafely`).
- `app/src/main/java/com/ghostcapture/app/ui/screens/SettingsScreen.kt` — Opacity/size sliders (Material 3 1.5.0 `rememberSliderState`), dock edge, Keep Always On toggle, Locate Trigger pulse, haptics, resolution/FPS/bitrate, internal audio, shake-to-stop, and manual update checker.
- `app/src/main/java/com/ghostcapture/app/ui/components/AccessibilityDisclosureDialog.kt` — Prominent Google Play compliant Accessibility disclosure shown once until accepted.
- `app/src/main/java/com/ghostcapture/app/ui/theme/Theme.kt` — Material 3 theme and brand colors (`GhostIndigo`, `GhostGreen`, `GhostRed`).

### Overlay, Capture & Services
- `app/src/main/java/com/ghostcapture/app/overlay/OverlayService.kt` — Persistent floating Ghost Trigger, single/double-tap & long-press drag handling, 2-frame screenshot hide + 3 s watchdog, red recording indicator, BAL fallback notification, dual-alarm self-restart, and background update pre-download.
- `app/src/main/java/com/ghostcapture/app/service/GhostAccessibilityService.kt` — Zero-popup screenshot capture (`takeScreenshot` API 30+, `GLOBAL_ACTION_TAKE_SCREENSHOT` API 29), guarded `captureExecutor`, and `onServiceConnected()` overlay auto-restore watchdog.
- `app/src/main/java/com/ghostcapture/app/service/RecordingService.kt` — `mediaProjection` foreground service running `MediaProjectionRecorder` on `Dispatchers.IO`, live timer notification with Stop action, `ShakeDetector`, and Toast feedback.
- `app/src/main/java/com/ghostcapture/app/service/OverlayRestartReceiver.kt` — Handles `ACTION_RESTART_OVERLAY`, `BOOT_COMPLETED`, and `MY_PACKAGE_REPLACED` to restore `OverlayService` (with 1-tap notification fallback if blocked).
- `app/src/main/java/com/ghostcapture/app/service/GhostTileService.kt` — Quick Settings tile to toggle Ghost Trigger from any app (uses `PendingIntent` on API 34+).
- `app/src/main/java/com/ghostcapture/app/capture/ProjectionConsentActivity.kt` — Transparent `singleTop` trampoline for Android 14+ single-use MediaProjection recording consent.
- `app/src/main/java/com/ghostcapture/app/capture/MediaProjectionRecorder.kt` — `MediaProjection` + `VirtualDisplay` + `MediaCodec` (H.264/AAC) + `AudioPlaybackCaptureConfiguration` + `MediaMuxer` engine with PTS rebasing, EOS drain, and 720p fallback.
- `app/src/main/java/com/ghostcapture/app/capture/ShakeDetector.kt` — Accelerometer shake-to-stop listener.

### Data, Updater & Utilities
- `app/src/main/java/com/ghostcapture/app/data/SettingsRepository.kt` — DataStore preferences (`idleOpacity`, `triggerSizeDp`, `snapEdge`, `triggerYFraction`, `keepAlwaysOn`, `overlayDesiredActive`, `hapticFeedback`, recording settings, `accessibilityDisclosureAccepted`).
- `app/src/main/java/com/ghostcapture/app/data/CaptureRuntimeState.kt` — Process-wide `StateFlow<CaptureStatusSnapshot>` for overlay, recording, Accessibility, consent dialog, status messages, and media refresh counter.
- `app/src/main/java/com/ghostcapture/app/data/MediaRepository.kt` — MediaStore read/write/delete for `Pictures/Screenshots` (PNG) and `Movies/Recordings` (MP4) with size/duration verification.
- `app/src/main/java/com/ghostcapture/app/update/AppUpdater.kt` — Redirect-safe, BOM-safe, cache-busted update checker, atomic APK downloader with cache reuse, and `FileProvider` installer launcher.
- `app/src/main/java/com/ghostcapture/app/util/CaptureMath.kt` — 16-px dimension alignment, resolution scaling, `rebaseMonotonicPtsUs`, Android 12+ opacity clamping, filename/duration/size formatting.
- `app/src/main/java/com/ghostcapture/app/util/DisplayCompat.kt` — Android 10–16 display bounds & density helper.
- `app/src/main/java/com/ghostcapture/app/util/PermissionHelper.kt` — Overlay, Notifications, Record Audio, Battery Optimization, and split Accessibility checks (`isAccessibilityServiceConnected()` vs. `isAccessibilityServiceEnabledInSettings()`).
- `app/src/main/java/com/ghostcapture/app/util/HapticsHelper.kt` — Single/double/drag haptic pulses.
- `app/src/main/java/com/ghostcapture/app/util/SafeRun.kt` — `inline fun runSafely(block: () -> Unit)` helper to satisfy Kotlin 2.5.0's unused-return-value checker.

### Tests & Release Metadata
- `app/src/test/java/com/ghostcapture/app/CaptureMathTest.kt` — 8 unit tests (dimension alignment, scaling, PTS zero-basing & strict monotonicity, opacity clamping, duration & filename formatting).
- `app/src/test/java/com/ghostcapture/app/CaptureRuntimeStateTest.kt` — 4 unit tests (overlay/Accessibility flags, recording duration reset on stop, consent/status lifecycle, monotonic media counter).
- `updates/version.json` — In-app updater manifest (must stay UTF-8 **without BOM**).
- `app/src/main/res/xml/file_paths.xml` — Exposes `cache-path` `updates/` to `FileProvider`.
- `app/src/main/res/xml/accessibility_service_config.xml` — Minimal Accessibility config (`canTakeScreenshot="true"`, `canRetrieveWindowContent="false"`).

---

## 4. Audit & Fix History (v1.1.0 → v1.1.3)

- **v1.1.0 (`d49e1d7`)**: Always-On Ghost Trigger upgrades (Quick Settings Tile, `OverlayRestartReceiver`, Unrestricted Battery setup, rotation re-clamping, Locate Trigger pulse), Android 10–16 `DisplayCompat` & FGS `onTimeout`, updated Gradle/Kotlin 2.5.0/Compose BOM 2026.12.00 dependencies.
- **v1.1.1 (`7988751`)**: Complete bug-fix audit — removed `MediaProjection` fallback from 1-tap screenshots (fixed repeated "Share your screen" popups), added `stopWithTask="false"` and `FLAG_NOT_TOUCH_MODAL`, added 3 s screenshot watchdog and visible red recording indicator, switched double-tap to debounced `ACTION_UP` + BAL fallback notification, fixed A/V PTS timestamp mismatch via `rebaseMonotonicPtsUs`, fixed premature encoder drain-loop exit, added 720p encoder fallback and MP4 non-zero size verification, moved `RecordingService` start onto `Dispatchers.IO`, remembered Accessibility disclosure acceptance, switched `GalleryScreen` to singleton `imageLoader`, fixed `GhostTileService` Android 14+ lint error and `local.properties` escape, and expanded unit tests to 12/12.
- **v1.1.2 (`9fcdb1d`)**: Fixed floating popup disappearing when swiping app from Recents — added persisted `overlayDesiredActive`, `AlarmManager` restart in `onTaskRemoved`/`onDestroy`, `ACTION_RESTART_OVERLAY` in `OverlayRestartReceiver`, `GhostAccessibilityService.onServiceConnected()` overlay restore watchdog, `HomeUpdateBannerCard`, BOM-free `updates/version.json`, and auto-resume APK install after granting "Install unknown apps".
- **v1.1.3 (`af146bf`, `19463ba`)**: Added forced non-dismissible in-app auto-update modal with automatic background APK download + cached APK reuse + auto-launch installer, silent background pre-download in `OverlayService` with tap-to-install notification, explicit redirect loop (`301/302/303/307/308`) in `AppUpdater`, and dual staggered `AlarmManager` restart (`600 ms` + `2500 ms`) + locate pulse on task removal.

---

## 5. Strict Engineering Rules & Gotchas for Any AI

1. **Do NOT split `OverlayService` into a separate process (`android:process=":overlay"`)** without refactoring `CaptureRuntimeState` and `GhostAccessibilityService.instance` to IPC — both are in-process singletons.
2. **Kotlin 2.5.0 Unused Return Value Checker**: Never write bare `runCatching { ... }` when ignoring the `Result` — use `runSafely { ... }` from `SafeRun.kt` to keep 0 compiler warnings.
3. **Material 3 1.5.0 Slider**: Use `rememberSliderState(value, steps, range)` with positional 3rd argument (not named `valueRange`).
4. **No UTF-8 BOMs**: Never write UTF-8 BOMs into `.kt` files or `updates/version.json` (PowerShell `Set-Content -Encoding UTF8` in Windows PowerShell 5.1 adds a BOM; use `System.Text.UTF8Encoding($false)` or UTF-8-no-BOM file tools).
5. **`local.properties` Escaping**: Keep `sdk.dir=C\:\\Users\\kapta\\AppData\\Local\\Android\\Sdk` (escaped colon) so `lintDebug` passes `PropertyEscape` with 0 errors.
6. **Never Claim Physical-Device Testing Unless `adb` Verified It**: Clearly distinguish automated Gradle unit-test/lint/build verification from real-device verification.
7. **Do Not Commit Local Scratch Files**: Never commit `local.properties` (gitignored), `CONTINUE_AUDIT_README.md`, or temporary folders like `Microsoft/`.

---

## 6. Build, Test, Lint & GitHub Release Runbook

### Local Verification (Run Before Every Release)
```powershell
cd C:\Users\kapta\Downloads\Archives\GhostCapture
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon --console=plain
```
*(If running inside a sandbox where `C:\Users\kapta\.gradle` is read-only, set `$env:GRADLE_USER_HOME="$env:HOME\.gradle"`, `$env:GRADLE_RO_DEP_CACHE='C:\Users\kapta\.gradle\caches'`, `$env:ANDROID_USER_HOME="$env:HOME\.android"`, and invoke the cached `gradle.bat` with `--offline`.)*

Expected baseline:
- `testDebugUnitTest`: **12 / 12 passed** (`CaptureMathTest` = 8, `CaptureRuntimeStateTest` = 4)
- `lintDebug`: **0 errors**
- `assembleDebug`: **0 errors, 0 Kotlin compiler warnings** → `app\build\outputs\apk\debug\app-debug.apk`

### Publishing a New Release (e.g., `vX.Y.Z`)
1. Bump `versionCode` (+1) and `versionName` (`"X.Y.Z"`) in `app/build.gradle.kts`.
2. Update `updates/version.json` (UTF-8 **no BOM**) with matching `latest_version`, `version_name`, `apk_url` (GitHub release download path `releases/download/vX.Y.Z/GhostCapture-vX.Y.Z.apk`), and `release_notes`.
3. Rebuild and verify: `testDebugUnitTest`, `lintDebug`, `assembleDebug`.
4. Copy `app\build\outputs\apk\debug\app-debug.apk` to `C:\Users\kapta\Downloads\GhostCapture-vX.Y.Z.apk` and delete older `GhostCapture-v*.apk` files from `Downloads`.
5. Commit tracked changes and push to `origin main`.
6. Create the GitHub Release first using `--notes-file` (avoids PowerShell quote splitting), then upload the APK with `--clobber` (run in background for ~74 MB upload):
   ```powershell
   gh release create vX.Y.Z --title "GhostCapture vX.Y.Z" --notes-file $notesFile
   gh release upload vX.Y.Z "C:\Users\kapta\Downloads\GhostCapture-vX.Y.Z.apk" --clobber
   ```
7. Delete the superseded GitHub release and tag (`gh release delete vOLD --yes --cleanup-tag`) so only the latest release is visible.
8. Verify with `gh release list` and `gh release view vX.Y.Z --json tagName,name,url,assets`.

---

## 7. Required On-Device Permissions & Android OS Limits

- **Display over other apps (`SYSTEM_ALERT_WINDOW`)**: Required for the floating trigger and grants background FGS restart exemption.
- **Accessibility Service (`GhostCapture`)**: Required for zero-popup 1-tap screenshots and acts as a process-rebind watchdog after Recents swipe.
- **Battery: Unrestricted**: Prevents OEM battery optimizers from killing background services.
- **Notifications (`POST_NOTIFICATIONS`) & Microphone (`RECORD_AUDIO`)**: Required for Android 13+ foreground status/stop controls and internal audio capture.
- **Install Unknown Apps (`REQUEST_INSTALL_PACKAGES`)**: One-time toggle for direct in-app APK updates.
- **OS Guardrails**: Android 14+ enforces 1-tap MediaProjection consent per recording session; `FLAG_SECURE` apps (banking/DRM) render black frames at the OS level; apps setting `allowAudioPlaybackCapture="false"` record video without internal audio.
