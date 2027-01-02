# GhostCapture — Phase 3 Redesign & Engineering Plan (`PLAN.md`)

**Date:** 2027-01-02  
**Branch Strategy:** Back up current workspace, then work on new git branch `redesign/v1.2-polish`.  
**Compatibility Guarantee:** Same `applicationId` (`com.ghostcapture.app`), same DataStore file & existing preference keys, same MediaStore naming/paths, zero new permissions, zero breaking changes to existing user data.

---

## 1. Prioritized Roadmap (Ranked by User Benefit)

| Priority | Change | User Benefit |
|---|---|---|
| **P0** | **Full Light & Dark Mode Design System (`LocalGhostColors` + `ThemeMode`: System / Light / Dark)** | Makes the app crisp and readable in daylight as well as low light; updates edge-to-edge system bars dynamically. |
| **P0** | **Adaptive Layout (`NavigationRail` on >=600dp tablets/landscape + centered `720dp` max content width)** | Eliminates stretched cards on tablets/landscape phones and aligns with Material 3 adaptive guidance. |
| **P0** | **48dp+ Touch Targets & Full TalkBack Accessibility** | Fixes `<48dp` filter chips, ensures >=48dp overlay hit target, adds `contentDescription`/`stateDescription`/semantic headings across all screens and the floating trigger. |
| **P1** | **Security Hardening in `AppUpdater.kt`** | Enforces `https://` on every redirect hop (prevents HTTP downgrade attacks) and rejects non-HTTPS URLs cleanly with unit tests. |
| **P1** | **Gallery Reliability & UX Upgrades** | Fixes rotation bug losing `selectedKeys`, adds ExoPlayer playback error state + retry in `MediaPreviewDialog`, adds capture metadata footer (resolution, size, date/time, storage folder). |
| **P1** | **Offline & Network State Clarity** | Adds graceful offline handling & clear user-facing status for update checks without noisy failures. |
| **P2** | **Visual Craft & Icon Polish** | Uses filled vs. outlined navigation icons for selected/unselected tabs per Material 3, adds clean `App Theme` segmented selector in Settings, and expands unit test coverage. |

---

## 2. Design System Architecture

- Replace static dark-only `GhostColors` singleton with a theme-aware `GhostColorPalette` provided via `LocalGhostColors = staticCompositionLocalOf { DarkGhostColors }`, exposed cleanly through `GhostTheme.colors`.
- **Dark Palette ("Obsidian Carbon"):** Canvas `#09090B`, Surface `#121215`, Elevated `#1C1C21`, Border Subtle `#27272A`, Border Strong `#3F3F46`, Text Primary `#FAFAFA`, Text Secondary `#A1A1AA`, Text Muted `#71717A`, Accent `#3B82F6`, Record `#EF4444`, Success `#22C55E`, Warning `#F59E0B`.
- **Light Palette ("Porcelain Slate"):** Canvas `#F8FAFC`, Surface `#FFFFFF`, Elevated `#F1F5F9`, Border Subtle `#E2E8F0`, Border Strong `#CBD5E1`, Text Primary `#0F172A`, Text Secondary `#475569`, Text Muted `#64748B`, Accent `#2563EB`, Accent Container `#DBEAFE`, On Accent Container `#1E3A8A`, Record `#DC2626`, Record Subtle `#FEE2E2`, Success `#16A34A`, Success Subtle `#DCFCE7`, Warning `#D97706`, Warning Subtle `#FEF3C7`.
- **Typography & Spacing:** Keep 8pt spacing scale (`GhostSpacing`), tabular numerals (`tnum`) for timers/percentages/file sizes, and crisp `GhostRadii` (`12dp`/`16dp`/`24dp`/`999dp`).

---

## 3. Screen-by-Screen Redesign Details

1. **Navigation Shell (`MainActivity.kt`)**:
   - Inspect `LocalConfiguration.current.screenWidthDp >= 600`.
   - Compact: Bottom `NavigationBar` with filled selected icons / outlined unselected icons.
   - Medium/Expanded: Leading `NavigationRail` with centered items + `VerticalDivider`, content centered with `widthIn(max = 760.dp)` for Home/Settings and full adaptive grid for Gallery.
   - Dynamically update `enableEdgeToEdge` `SystemBarStyle` when resolved dark/light theme changes.
2. **Capture (`HomeScreen.kt`)**:
   - Theme-aware surfaces, borders, and contrast in both Light and Dark mode.
   - Semantic `heading()` on section headers, explicit `contentDescription` on Ghost Trigger master `Switch`, live dot preview description.
   - Preserve all 5 setup checklist items, collapsible all-granted state, Quick Shot, Record/Stop, and Gestures & OS Guardrails bottom sheet.
3. **Gallery (`GalleryScreen.kt`)**:
   - Fix `selectedKeys` persistence across configuration changes using `rememberSaveable` (`List<String>` / `Set` saver).
   - Add TalkBack `onLongClickLabel` and selection `stateDescription` on `MediaGridCard`.
   - Enhance `MediaPreviewDialog`: add ExoPlayer `onPlayerError` fallback UI with Retry, and add a clean bottom metadata bar showing resolution (`W × H`), file size, and formatted capture date.
4. **Settings (`SettingsScreen.kt`)**:
   - Add **Appearance** card (`ThemeMode`: System / Light / Dark) persisted in DataStore (`theme_mode`, default `SYSTEM`).
   - Upgrade all `FilterChip` controls to `heightIn(min = 48.dp)` for comfortable 48dp+ touch targets.
   - Add TalkBack `contentDescription` & `stateDescription` to all three sliders (`Idle Opacity`, `Trigger Size`, `Shake Sensitivity`).
5. **Floating Overlay (`OverlayService.kt`)**:
   - Add `contentDescription` on `triggerContainer` for TalkBack accessibility.
   - Ensure the invisible touch target container is always at least `48dp × 48dp` while scaling the inner visible `triggerDot` to the user's chosen `triggerSizeDp` (36–56dp).
6. **Updater (`AppUpdater.kt`)**:
   - Enforce `https://` scheme validation helper (`isAllowedHttpsUrl`) on initial URL and every HTTP redirect hop, with dedicated unit tests.
