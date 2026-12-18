# Changelog

## 2.2.12

First release published from this repository. (2.2.3 to 2.2.11 were test builds and were not published; their changes are included here.)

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
