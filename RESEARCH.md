# GhostCapture — Phase 2 Competitive & Guidelines Research (`RESEARCH.md`)

**Date:** 2027-01-02

---

## 1. Best-in-Class Android Screen Recorders & User Complaints

### Comparable Apps Studied
- **AZ Screen Recorder / XRecorder / Mobizen** (mainstream Play Store leaders)
- **ADV Screen Recorder / ScreenCam / Record You** (lightweight / open-source favorites)
- **Built-in Android / iOS Screen Recorders**

### Top User Complaints (Opportunities for GhostCapture)
1. **Ads, Forced Watermarks & Paywalled Basics:** Users on Reddit repeatedly complain about ad-packed recorders, forced watermarks, and paywalled 1080p/60fps controls, praising ad-free, watermark-free tools like ADV Screen Recorder, ScreenCam, and Record You.
   - Source: [Which screen recording app is best for android? (r/androidapps)](https://www.reddit.com/r/androidapps/comments/1ieeyso/which_screen_recording_app_is_best_for_android/)
   - Source: [The best screen recorder for Android with audio? (r/screenrecorders)](https://www.reddit.com/r/screenrecorders/comments/1o73h9q/the_best_screen_recorder_for_android_with_audio/)
   - Source: [Most recommended screen recording app? (r/androidapps)](https://www.reddit.com/r/androidapps/comments/13eqaxd/most_recommended_screen_recording_app/)
2. **Audio/Video Desync & OS Update Breakage:** Users report game audio going out of sync and recorders breaking after Android OS updates. GhostCapture already has monotonic PTS rebasing and hardware fallback; we should keep that rock-solid and surface clear status/error feedback.
3. **Intrusive Floating Controls:** Users want an iOS-like minimal experience without cluttered floating toolbars blocking full-screen video/games. GhostCapture's 0–15% Ghost Zone dot is a major differentiator.
4. **Confusing Permissions Setup:** Android 14–16 requires multiple separate permissions (Overlay, Accessibility, Notifications, Audio, Battery Optimization, per-session MediaProjection consent). Clear, non-jargon progressive setup checklists reduce abandonment.

---

## 2. Current Android Design & Adaptive Layout Guidelines

- **Light & Dark Theme Support:** Material 3 recommends supporting both Light and Dark color schemes via `isSystemInDarkTheme()` (plus optional user override) and semantic theme tokens rather than hardcoded hex colors, maintaining WCAG AA+ contrast.
  - Source: [Material Design 3 in Compose — Android Developers](https://developer.android.com/develop/ui/compose/designsystems/material3)
- **Adaptive Navigation (`NavigationBar` vs `NavigationRail`):**
  - Compact width (`< 600dp`): Bottom `NavigationBar`.
  - Medium / Expanded width (`>= 600dp`, tablets, foldables, landscape phones): Persistent leading `NavigationRail` with centered items and constrained content width for readability.
  - Selected destinations should use filled icons + active indicator pill; labels must remain concise and never truncate.
  - Source: [Navigation rail – Material Design 3](https://m3.material.io/components/navigation-rail/guidelines)
  - Source: [Build adaptive navigation | Adaptive Apps — Android Developers](https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation)
- **Touch Targets & Accessibility:** Minimum `48dp x 48dp` interactive targets, clear TalkBack `contentDescription` / `stateDescription` / semantic roles, and readable typography scaling.

---

## 3. Current Google Play Store Policy Rules

1. **Foreground Services (`specialUse` & `mediaProjection`):**
   - Apps targeting Android 14+ must declare exact foreground service types and matching permissions (`FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`), provide a Play Console declaration describing user impact, and submit a demo video showing user initiation.
   - Source: [Understanding foreground service and full-screen intent requirements — Play Console Help](https://support.google.com/googleplay/android-developer/answer/16965181?hl=en-AE)
2. **AccessibilityService API:**
   - Must NOT set `isAccessibilityTool="true"` unless the app's primary purpose is disability support.
   - Must show a prominent, standalone in-app disclosure with affirmative user consent (Agree / Decline) before directing users to Accessibility Settings, and submit a demo video showing both consent and decline flows.
   - GhostCapture's `AccessibilityDisclosureDialog` + `canRetrieveWindowContent="false"` already aligns with this policy.
   - Source: [Use of the AccessibilityService API — Play Console Help](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)
   - Source: [Permissions and APIs that Access Sensitive Information — Google Help](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en)
3. **`REQUEST_INSTALL_PACKAGES` (Self-Updating APKs):**
   - Google Play **prohibits** apps from self-updating outside Google Play using `REQUEST_INSTALL_PACKAGES`. Permitted uses are limited to browsers, file managers, messaging with attachments, enterprise MDM, backup/restore, and device migration.
   - Therefore, GhostCapture's GitHub APK updater is suitable for **direct/GitHub distribution only**; a Play Store release would require removing `REQUEST_INSTALL_PACKAGES` and using Google Play In-App Updates instead.
   - Source: [Use of the REQUEST_INSTALL_PACKAGES permission — Play Console Help](https://support.google.com/googleplay/android-developer/answer/12085295?hl=en)
   - Source: [REQUEST_INSTALL_PACKAGES: Who Can Use It — OnTesters](https://ontesters.com/play-console-errors/request-install-packages-permission)
