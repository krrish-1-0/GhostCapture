# GhostCapture — Phase 1 Codebase Audit (`AUDIT.md`)

**Date:** 2027-01-02  
**Project Path:** `C:\Users\kapta\Downloads\Archives\GhostCapture`  
**Version Audited:** `1.1.3` (`versionCode = 5`)  
**Application ID:** `com.ghostcapture.app` (debug: `com.ghostcapture.app.debug`)

---

## 1. Framework, Platforms & Build Configuration

- **Platform:** Android only (`minSdk = 29` / Android 10, `targetSdk = 36` / Android 16, `compileSdk = 37`, minor `2`).
- **Framework & Stack:** Native Kotlin (`2.5.0`), Android Gradle Plugin (`9.5.3`), Jetpack Compose (BOM `2026.12.00`), Material 3, AndroidX Lifecycle + ViewModel (`2.11.1`), DataStore Preferences (`1.3.0`), Coroutines (`1.11.0`), Coil 3 (`3.7.0` with `coil-video`), Media3 ExoPlayer (`1.11.2`).
- **16 KB Page-Size Compliance:** Enabled (`jniLibs.useLegacyPackaging = false`).
- **Release Minification:** Enabled (`isMinifyEnabled = true`, `isShrinkResources = true`).
- **Library Freshness:** All libraries in `gradle/libs.versions.toml` are current (2026/2027 releases); no deprecated/legacy support libraries.
- **Runtime / Emulator Note:** No Android emulator is installed in the local Android SDK and `adb devices` has no connected device; live runtime screenshots and cold-start timing could not be captured during Phase 1 and are logged as open in `PROGRESS.md`.

---

## 2. Complete Feature & Asset Inventory (Must Preserve 100%)

### Screens & Surfaces
1. **Capture (`HomeScreen`)**:
   - Conditional in-app Update Banner (release notes, download progress bar, Retry / Download & Install).
   - Hero Cockpit Card: live floating-dot mini preview, status pill (`REC MM:SS` pulsing / `Active • X%` / `Setup Needed` / `Standby`), master Ghost Trigger switch, primary `Record` / `Stop Rec` CTA, secondary `Quick Shot` CTA.
   - Setup Checklist Card: tracks 5 permissions (`Display Over Other Apps`, `Instant Screenshot Service`, `Unrestricted Battery`, `Internal Audio Capture`, `Notifications`); collapses into an expandable "All permissions active" card once all 5 are granted.
   - Gestures & Android OS Guardrails row opening a `ModalBottomSheet` explaining single tap, double tap, long-press drag, shake-to-stop, and OS/DRM/audio-opt-out limits.
2. **Gallery (`GalleryScreen`)**:
   - Filter segmented control (`All`, `Photos`, `Videos`).
   - Multi-select mode toggle (`SelectAll` / `Close`) + contextual action bar (`N selected`, Share, Delete).
   - Pull-to-refresh adaptive grid (`GridCells.Adaptive(minSize = 160.dp)`) with skeleton loading grid, error state with retry, and filter-specific empty states.
   - Full-screen `MediaPreviewDialog` (Coil `AsyncImage` for PNGs, Media3 `ExoPlayer` + `PlayerView` for MP4s, share & delete actions).
   - Destructive delete confirmation (`GhostConfirmDialog`) for single and batch deletes.
3. **Settings (`SettingsScreen`)**:
   - **Ghost Trigger**: Idle Opacity slider (0–80%, Ghost Zone 0–15% highlight, live preview box), Trigger Size slider (36–56dp), Dock Edge segmented buttons (`Left Edge` / `Right Edge`), `Keep Always On` toggle, `Haptic Feedback` toggle, `Locate Trigger on Screen` button.
   - **Recording**: Quality Presets (`Balanced · 720p 30`, `Crisp · 1080p 30`, `Smooth · 1080p 60`), collapsible Advanced Video section (Resolution `720p`/`1080p`/`Native`, Frame Rate `30`/`60 FPS`, Bitrate `6`/`10`/`16 Mbps`), `Internal Audio (AAC 48 kHz)` toggle, `Shake to Stop Recording` toggle + sensitivity slider (`1.8`–`4.2 G`).
   - **App & Updates**: Version label, privacy summary, Check for Updates / Download & Install with progress.
4. **System / Overlay / Modal Surfaces**:
   - `AccessibilityDisclosureDialog`: Prominent standalone disclosure before opening Accessibility Settings.
   - `Update Available` `AlertDialog` in `MainActivity`.
   - `ProjectionConsentActivity`: Translucent trampoline requesting Android 14+ single-use `MediaProjection` consent (with `MediaProjectionConfig.createConfigForDefaultDisplay()` and OEM fallback).
   - `OverlayService`: Persistent floating `WindowManager` trigger (single-tap screenshot, double-tap record/stop, long-press drag + edge snap + bottom dismiss `×` zone, locate pulse, red recording dot, auto-hide during screenshot and consent dialog).
   - `GhostTileService`: Quick Settings tile (`Ghost Trigger`, Always On / Off).

### Background Services & Receivers
- `OverlayService` (`foregroundServiceType="specialUse"`, `stopWithTask="false"`, `START_STICKY`)
- `RecordingService` (`foregroundServiceType="mediaProjection"`, `stopWithTask="false"`)
- `GhostAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`, `canTakeScreenshot="true"`, `canRetrieveWindowContent="false"`)
- `GhostTileService` (`BIND_QUICK_SETTINGS_TILE`)
- `OverlayRestartReceiver` (exported for `BOOT_COMPLETED` & `MY_PACKAGE_REPLACED` only)
- `InternalOverlayRestartReceiver` (non-exported for internal `AlarmManager` wake restarts)

### Permissions (11 Declared)
1. `SYSTEM_ALERT_WINDOW`
2. `FOREGROUND_SERVICE`
3. `FOREGROUND_SERVICE_MEDIA_PROJECTION`
4. `FOREGROUND_SERVICE_SPECIAL_USE`
5. `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
6. `RECEIVE_BOOT_COMPLETED`
7. `POST_NOTIFICATIONS`
8. `RECORD_AUDIO`
9. `VIBRATE`
10. `INTERNET`
11. `REQUEST_INSTALL_PACKAGES`

### External APIs & Endpoints
- Update manifest: `https://github.com/krrish-1-0/GhostCapture/raw/main/updates/version.json`
- APK downloads: `https://github.com/krrish-1-0/GhostCapture/releases/download/...` (validated prefix)

### Notifications (3 Channels)
- `ghost_overlay_channel` (LOW): Ongoing Ghost Trigger status + `Hide Trigger` action.
- `ghost_recording_channel` (DEFAULT, silent): Ongoing recording timer (`MM:SS`) + `Stop Recording` action.
- `ghost_alerts_channel` (HIGH): Enable/reconnect Accessibility prompt, Start Recording fallback prompt, Update Ready prompt, Resume Ghost Trigger prompt.

### Payments & Monetization
- None (0 ads, 0 IAPs, 0 analytics/trackers).

### Saved Data (Must Survive App Upgrade)
- **DataStore Preferences** (`ghost_capture_settings`): `idle_opacity`, `trigger_size_dp`, `snap_edge`, `trigger_y_fraction`, `keep_always_on`, `overlay_desired_active`, `haptic_feedback`, `recording_resolution`, `recording_fps`, `video_bitrate_mbps`, `capture_internal_audio`, `shake_to_stop`, `shake_threshold_g`, `a11y_disclosure_accepted`.
- **MediaStore**: `Pictures/Screenshots/GhostCapture_*.png`, `Movies/Recordings/GhostCapture_*.mp4`.
- **App Cache**: `cacheDir/updates/GhostCapture-*.apk`.

---

## 3. Defects, Risks & Improvement Opportunities

### UI / Design / Responsiveness
1. **No Light Mode Support:** `Theme.kt` only provides `GhostDarkColorScheme`, `GhostColors` is a hardcoded dark color singleton, and `MainActivity` forces `SystemBarStyle.dark(...)`. Every screen breaks in Light Mode.
2. **No Tablet / Landscape Adaptive Navigation:** `MainActivity` always renders a bottom `NavigationBar` regardless of screen width, and `HomeScreen`/`SettingsScreen` cards stretch uncomfortably wide on tablets or landscape displays.
3. **Preview Dialog Missing Media Details & Error State:** `MediaPreviewDialog` in `GalleryScreen.kt` shows only filename and media without resolution/size/date metadata, and does not surface an inline error if ExoPlayer fails to decode a corrupted/deleted MP4.

### Accessibility & Touch Targets
4. **Touch Targets < 48dp:** `FilterChip` items in `SettingsScreen.kt` use default height (~32dp), violating the 48dp minimum touch target standard. `OverlayService` allows `triggerSizeDp` down to 36dp without guaranteeing a 48dp touch hit area.
5. **Screen Reader (TalkBack) Gaps:**
   - `OverlayService` floating trigger `FrameLayout` lacks `contentDescription`.
   - `SettingsScreen` sliders (`Idle Opacity`, `Trigger Size`, `Shake Sensitivity`) lack explicit `contentDescription` / `stateDescription`.
   - `HomeScreen` master `Switch` lacks an explicit `contentDescription`.
   - `GalleryScreen` `MediaGridCard` lacks `onLongClickLabel` and selection `stateDescription` for TalkBack.

### State & Lifecycle Bugs
6. **Selection State Lost on Rotation:** In `GalleryScreen.kt`, `selectionMode` uses `rememberSaveable`, while `selectedKeys` uses `remember` — rotating the screen leaves `selectionMode = true` with `0 selected`.
7. **Uncommitted Working Tree Changes:** Git working tree currently has uncommitted local changes and an untracked `Microsoft/` folder; we must back up cleanly and work on a dedicated redesign branch.

### Security & Policy Risks
8. **HTTPS Downgrade Possible on Update Redirects:** `AppUpdater.openFollowingRedirects()` validates the initial `apkUrl` prefix (`https://github.com/krrish-1-0/GhostCapture`), but does **not** enforce `https://` on subsequent `Location` redirect hops. A compromised or MITM redirect could downgrade to `http://`.
9. **Google Play Store Policy Flag (`REQUEST_INSTALL_PACKAGES`):** In-app self-updating via GitHub APKs is fine for direct/GitHub sideload distribution, **not** permitted on Google Play (which requires Play In-App Updates and forbids `REQUEST_INSTALL_PACKAGES` for self-updaters). Must be flagged clearly before any Play Store submission.
