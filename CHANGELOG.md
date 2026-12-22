# Changelog

## 2.2.37

Release. 2.2.33 to 2.2.36 were test builds and were not published; their changes are listed below. In short, since 2.2.32: a preview mode in Settings, a glass style for the bar, and a lower maximum touch area.

### Changed

- The preview is now only about the bar's look and feel. The Update section was moved out of the preview; it is still in Settings → Safety & app.

### Permission changes

None. The same 14 permissions as 2.2.32 (checked by CI on every release build).

### Known limitations

- The same as 2.2.32 (see below).
- The glass style blurs what is behind the bar only on Android 12 and later, only while the bar is straight, and only when the system allows blur (it can be off in battery saver, on some devices, or in developer options). Otherwise the bar shows the frosted color with a thin line of light on the edge, without blur.

## 2.2.36

Test build, not published.

### Changed

- **Touch area:** the maximum touch area around the bar is now 24dp (was 60dp), so a wide touch area can no longer cover the apps around the bar. If you had set more than 24dp, it is set to 24dp when you open the app.
- **Preview:** the whole preview is in one frame, and while you slide along the preview bar the large preview appears above it as on the real bar (only when Large preview is on).
- **Preview:** bar direction, the driving lock and language were moved out of the preview. They are still in Settings.
- **Preview:** the cancellation notice ("Released outside the bar, so nothing opens") is shown on its own line below the guide sentence again, and only for a cancellation. It clears when you touch the bar again or after 5 seconds.

## 2.2.35

Test build, not published.

### Changed

- The guide sentence in the preview is now one fixed sentence ("This is a test, so no app will open.").

## 2.2.34

Test build, not published.

### Added

- **Preview** (on the app's home screen, between How to use and Settings): a working copy of your bar stays on screen while you change its settings, so size, color, glass style and touch feel can be checked on the spot instead of going back to another app. The settings are the same as in Settings; a change in one place is a change in both. In the preview, tapping an app does not open it. To grab and move the bar, or change its length and bend, use the real bar on your screen.

## 2.2.33

Test build, not published.

### Added

- **Glass look** (Settings → Bar look → Color inside the bar, below the swatches): the chosen color becomes frosted glass with a thin line of light on the edge, the color swatches switch to how they look in glass, and what is behind the bar is blurred and shows through (see Known limitations under 2.2.37).

## 2.2.32

Release. 2.2.26 to 2.2.31 were test builds and were not published; their changes are listed below. In short, since 2.2.25: a set of fixes to how the bar behaves when you move it to an edge, layout presets, and a way to reset settings to default.

### If you are updating from 2.2.12

- The default way the bar glides to the center is now “Lively”; see 2.2.25 below for how to get the 2.2.12 motion back. Your apps, layout and other settings stay.

### Changed

- **Layout presets are now on the app's home screen**, in their own card below "Add a Quick Settings tile". Tap, long-press and the labels work as in 2.2.31. They are no longer in Settings → Bar look → Position and shape.
- Presets saved in 2.2.31 are kept.

### Permission changes

None. The same 14 permissions as 2.2.25 (checked by CI on every release build).

### Known limitations

- The same as 2.2.23 (see below).
- On Android 12 and earlier, the bar can still disappear or shift for a moment when you grab it or when it sticks to an edge (the fixes in 2.2.27 and 2.2.28 need Android 13 or later).

## 2.2.31

Test build, not published.

### Added

- **Layout presets:** three slots that remember the bar's position, direction, length and bend. Tap an empty slot to save the current layout; tap a saved slot to switch to it; long-press to overwrite it or empty it. Each slot shows a label such as "Horizontal" or "Vertical・snapped right". (Moved to the home screen in 2.2.32.)
- **Reset settings to default** (Settings → Safety & app → Troubleshooting): after a confirmation, size, color, feel, position, shape and the other settings go back to how they were when installed. Your apps and their order, layout presets and language are kept.

## 2.2.30

Test build, not published.

### Fixed

- A bent vertical bar on the left or right edge no longer stays flat at both ends with a bulge in the middle; the whole arc gets evenly shallower (the same fix as 2.2.29, for the side edges).
- When you carry a bar from the bottom to a side edge (or from a side to the bottom) and it turns, pushing further into the edge now keeps straightening it until it is straight. Before, it stopped part way until you let go and grabbed it again.

## 2.2.29

Test build, not published.

### Fixed

- A bent horizontal bar on the bottom edge no longer stays flat at both ends with a bulge in the middle; the whole arc gets evenly shallower along the edge. Pushing in further still straightens it.

## 2.2.28

Test build, not published.

### Fixed

- The bar no longer disappears for a moment when you start or finish moving it (Android 13 and later).
- When the bar turns between horizontal and vertical, the bend it remembered for that direction is now kept to a size that suits the edge. A deep arc made in older versions no longer comes back as a large bulge in the middle.

## 2.2.27

Test build, not published.

### Fixed

- After the bar sticks to an edge (and when you grab it), it no longer slides away for a moment and comes back. Android was animating the move of the bar's window; this is now turned off (Android 13 and later).

## 2.2.26

Test build, not published.

### Fixed

- **Carrying the bar to an edge where it turns:** when you move a vertical bar to the bottom edge, or a horizontal bar to the left or right edge, it now shows the turned shape while you are still moving it, and that shape is kept when you let go. It no longer bends into an L shape at the edge and gets stuck there. The end of the bar folds into a corner only when the bar is already stuck to its own edge.
- **The Edit circle:** when your finger reaches the Edit circle, the bar no longer jumps back to where it was before you grabbed it; it stays under your finger. Releasing on the circle enters edit mode with the bar where you released it. While your finger is on the circle, the circle is drawn above the bar so you can see it light up.

## 2.2.25

Prepared as the first release from this repository, but not published; 2.2.32 is published instead. 2.2.3 to 2.2.24 were test builds and were not published. The changes since 2.2.12 are listed under 2.2.23 below (new features end there); 2.2.24 only changed the update address, and 2.2.25 only changes how problems are reported.

### If you are updating from 2.2.12 — the glide changes

- **The default way the bar glides to the center is now “Lively”.** 2.2.12 had no such setting, so after you install 2.2.25 over 2.2.12 the bar uses Lively: it follows your swipe's momentum and swings slightly past before settling. To get the 2.2.12 motion back: Settings → Touch feel → Scrolling feel → Gliding to the center → **Classic**.
- Your apps, layout and other settings stay.

### Changed

- **Reporting problems:** problem reports are now received as [Issues](../../issues) in this repository. Report a problem (Settings → Safety & app → Troubleshooting) shows an **Open an issue on GitHub** button and says where reports go; Copy and Share work as before. The note that called this a pre-release version is gone.
- No features were added or changed compared with 2.2.24.

### Permission changes

None. The same 14 permissions as 2.2.24, 2.2.23 and 2.2.12 (checked by CI on every release build).

### Known limitations

- The same as 2.2.23 (see below).

## 2.2.24

Test build, not published. It only changed the update address; see 2.2.25 above for the change of the default glide when updating from 2.2.12.

### Changed

- **Update address:** the update check (and the link in Report a problem) now looks at this repository under its new name, `otoritan-dev/tracedock`. Future updates are published here.
- This version exists only for that change of address. No features were added or changed compared with 2.2.23.

### Permission changes

None. The same 14 permissions as 2.2.23 and 2.2.12 (checked by CI on every release build).

### Known limitations

- The same as 2.2.23 (see below).

## 2.2.23

Test build, not published. This section lists the changes since 2.2.12; the 2.2.12 section below describes everything up to then. No permission changes. For the change of the default glide when updating from 2.2.12, see 2.2.25 above.

### Added

- **Home switch** on the bar: goes to the home screen. No extra permission. Add it like the other device switches.
- **Gliding to the center** (Settings → Touch feel → Scrolling feel): Classic, Calm, Smooth or Lively (default Lively). Calm, Smooth and Lively keep the speed of your swipe when you let go. The app that opens is always the one in the center when you let go.
- **Swipe multiplier** (×1.0, ×1.4, ×1.8, ×2.2; default ×1.0, the original motion) on top of the swipe sensitivity, for the carousel.
- **Bring tapped apps to the center** (default on): tapping an app that is not in the center first brings it to the center; it opens when you tap it again or swipe and let go. Turn it off to open the tapped app right where it is.
- **Wrap around at the ends** (default off): in the carousel, the first app follows the last one so you can keep swiping round.

### Changed

- **Settings are grouped into three screens:** Bar look, Touch feel, and Safety & app (driving lock, language, updates, troubleshooting, about). **Report a problem** is now under Safety & app → Troubleshooting, and the update settings under Safety & app → Updates.
- **Moving the bar in edit mode:** a small move handle sits on the edge of the bar, in the middle, on the side away from where the apps open. It does not cover any app, works in every shape (carousel or not, portrait or landscape, against an edge or floating), and the system back gesture at the screen edge no longer takes it. The knobs at both ends still change the length and curve.
- **Snapping to an edge:** the bar now sticks to the edge from the point that touched it first and settles along the edge smoothly, instead of jumping. The ends line up when the bar turns to match an edge.
- While you carry the bar across the screen, the side the apps open toward no longer flips at the middle; it is decided by where you let go.
- In the app picker, the device switches are shown in one compact row.

### Permission changes

None. The same 14 permissions as 2.2.12 (checked by CI on every release build).

### Known limitations

- When you go back from the TraceDock app to the home screen, the bar reappears once Android has finished the switch; with gesture navigation this can take up to about a second.

## 2.2.12

Test build, not published. This section sums up everything from the 2.2.3 test build to 2.2.12.

### Added

- Floating app-switcher bar: slide and release to launch, long-press to move, drop on the edit spot to edit. Up to 10 apps, carousel when they do not fit, adjustable length and arc, any screen edge, portrait and landscape.
- The bar snaps to the screen edges and bends along them; pressing further into the edge straightens it. When you let go right at an edge, the bar turns to match that edge.
- Length and curve are remembered separately for portrait and landscape. The first time the bar is turned, it starts straight.
- Look of the bar: size, spacing, band color, fading when unused (how faint and after how many seconds).
- Touch reach setting (how far outside the bar a finger still counts) and swipe sensitivity for the carousel.
- Setup wizard (language first, one setting per screen, manufacturer-specific background-activity paths).
- Quick Settings tiles (start/stop the bar, rain/glove mode).
- Rain / glove mode.
- Optional lock while driving (Activity Recognition, through Google Play services).
- Device switches on the bar: flashlight, **screen brightness** (Auto → 30% → 60% → 100%), and the Wi-Fi, Internet and Volume panels.
- Share settings by QR code.
- **Report a problem** (Settings → Behavior & more): prepares a text you copy or share yourself, with removable device details and an optional swipe record. The app sends nothing.
- **Update check**: when a newer release is published here, the home screen shows a notice; tap Install to download it from GitHub and install it over the current version. Checked when you open the app, at most every 12 hours, and by hand in Settings. The automatic check can be turned off; then TraceDock connects only when you tap “Check now”, or “Install” on a new version it already found.
- English, Japanese, Simplified Chinese, Korean and Spanish.

### Fixed (since the 2.2.3 test build)

- Icons at the ends of the bar no longer get cut off; icons shrink to fit inside the band.
- No jump or flicker while resizing or moving the bar in edit mode.
- Fast swipes launch the app under the finger more reliably.
- The bar hides while a TraceDock screen is open and comes back when you leave it.
- When you swipe from a TraceDock screen to the home screen, the bar comes back as soon as Android finishes the switch (TraceDock no longer adds its own wait).
- Choosing or removing apps while the bar is stopped no longer starts the bar.

### Permission changes

First release, so every permission is new. The full list (14, checked by CI on every release build):

- `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `VIBRATE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- `QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS` (app list)
- `ACTIVITY_RECOGNITION`, and `com.google.android.gms.permission.ACTIVITY_RECOGNITION` on Android 8–9 (only used when the driving lock is turned on)
- `INTERNET` — only for the update check (GitHub releases, HTTPS only)
- `REQUEST_INSTALL_PACKAGES` — to hand a downloaded update to Android's installer
- `WRITE_SETTINGS` — only for the brightness switch; Android asks you to allow it the first time you use the switch
- No network-state permissions (`ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`).

### Known limitations

- When you go back from the TraceDock app to the home screen, the bar takes about 1–1.5 seconds to reappear.

### Install notes

- New install. Test builds made before this release may be signed with a different key and cannot be updated in place. To keep your apps and layout: in the test build, open “Share settings by QR” and take a screenshot of the QR; uninstall the test build; install this release; then “Receive settings by QR” → choose the screenshot. (Language is not included in the QR; choose it again.)
