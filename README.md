# GhostCapture — Ghost-Overlay Screenshot & Screen Recorder

Native Android (Kotlin + Jetpack Compose + Material 3) utility featuring a near-invisible floating trigger over full-screen video apps (such as Reels): **single tap** for instant screenshots, **double tap** for continuous screen recording with internal audio.

## Technical Specifications

- **Language & UI**: 100% Native Kotlin, Jetpack Compose + Material 3 (Android 16 edge-to-edge), classic Android `View` for the lightweight floating trigger overlay.
- **SDK Targets**: `minSdk = 29` (Android 10), `targetSdk = 36` (Android 16), `compileSdk = 36`.
- **16 KB Page-Size Alignment**: `useLegacyPackaging = false` enabled for Android 15+/16+ compliance.
- **Scoped Storage**: Saves PNGs to `Pictures/Screenshots` and MP4s to `Movies/Recordings` via `MediaStore` with zero storage permissions (`READ_MEDIA_*` is intentionally omitted).

## Architecture

1. **Ghost Trigger (`OverlayService`)**:
   - `TYPE_APPLICATION_OVERLAY` without `FLAG_SECURE` (avoids black boxes in `MediaProjection`).
   - Configurable 0%–100% idle opacity (default 8%, Ghost Zone 0–15%).
   - `GestureDetector`:
     - **Single Tap (`onSingleTapConfirmed`)**: Hides trigger for 2 frames, captures screenshot, fires single haptic buzz.
     - **Double Tap (`onDoubleTap`)**: Starts/stops recording with double haptic pulse; trigger stays at 0% opacity during recording.
     - **Long Press + Drag**: Raises opacity to <= 80% (Android 12+ Untrusted Touch compliant) to snap to left/right edge or drop onto the bottom dismiss zone.
2. **Single-Tap Screenshot Engine**:
   - Primary (API 30+): `GhostAccessibilityService.takeScreenshot()` -> `HardwareBuffer` -> PNG via `MediaStore`.
   - API 29 fallback: `GLOBAL_ACTION_TAKE_SCREENSHOT`.
   - Declined/disabled fallback: `ProjectionConsentActivity` -> `MediaProjection` + `ImageReader`.
3. **Double-Tap Recorder + Internal Audio (`RecordingService` + `MediaProjectionRecorder`)**:
   - `foregroundServiceType="mediaProjection"` with fresh single-use consent (`MediaProjectionConfig.createConfigForDefaultDisplay()` on API 34+).
   - Registers `MediaProjection.Callback` with `onStop()` before `createVirtualDisplay()` for crash-safe MP4 finalization on screen lock or Android 15 QPR1+ status chip tap.
   - Real-time H.264 `MediaCodec` (Surface) + `AudioPlaybackCaptureConfiguration` (`USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN`) AAC `MediaCodec` + `MediaMuxer`.
   - Optional accelerometer **Shake-to-Stop** (`ShakeDetector`) and notification Stop action.
4. **In-App Gallery & Settings**:
   - Scoped `MediaStore` viewer with Coil thumbnails, Media3 ExoPlayer video playback, quick Share, and Delete.
   - DataStore-backed settings for opacity, trigger size, edge snap, haptics, resolution, FPS, bitrate, internal audio, and shake sensitivity.

## Build & Run

```powershell
cd C:\Users\kapta\Downloads\Archives\GhostCapture
.\gradlew.bat testDebugUnitTest assembleDebug
```

Debug APK output:
`app\build\outputs\apk\debug\app-debug.apk`
